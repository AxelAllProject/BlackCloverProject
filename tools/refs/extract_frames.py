"""Decouper une video de reference en images lisibles par un agent.

Un agent ne regarde pas une video : il ouvre des images. Ce script extrait un
extrait de `references/combat/...` en PNG numerotes, que les roles Maestro
References, Animation et VFX peuvent lire un par un.

Deux moteurs, essayes dans cet ordre :

1. **ffmpeg**, s'il est dans le PATH ;
2. **Blender en arriere-plan** (sequenceur video), qui embarque ses propres
   decodeurs. C'est le chemin utilise sur ce poste, ou ffmpeg n'est pas
   installe. Blender est cherche dans le PATH, dans la variable
   d'environnement `BLENDER`, puis dans `/Applications/Blender.app` (macOS) et
   sous `C:\\Program Files\\Blender Foundation` (Windows).

Usage, avec le Python du systeme :

    py tools/refs/extract_frames.py references/combat/<perso>/<comp>/clip.mp4 --fps 4

Options : `--fps` (images par seconde extraites), `--start` et `--end`
(secondes, `mm:ss` ou `hh:mm:ss`), `--out` (dossier de sortie, par defaut
`frames/` a cote de la video), `--width` (largeur en pixels), `--limit`
(nombre maximum d'images), `--engine` (`auto`, `ffmpeg`, `blender`).

Le script se relance lui-meme sous Blender quand il en a besoin. On peut aussi
l'appeler directement :

    & "C:\\Program Files\\Blender Foundation\\Blender 5.3\\blender.exe" -b \\
        --factory-startup -P tools/refs/extract_frames.py -- <memes arguments>

Rien n'est ecrit dans le depot : `references/` est ignore par Git, seul son
`README.md` est versionne.
"""

from __future__ import annotations

import argparse
import os
import shutil
import subprocess
import sys
from pathlib import Path

VIDEO_SUFFIXES = {".mp4", ".mkv", ".webm", ".mov", ".avi", ".m4v", ".gif"}


def parse_timecode(value: str | None) -> float | None:
    """Accepte `12`, `1:30` et `01:02:03`, en secondes."""
    if value is None:
        return None
    parts = value.strip().split(":")
    if not all(parts):
        raise argparse.ArgumentTypeError(f"code temporel invalide : {value}")
    try:
        numbers = [float(part) for part in parts]
    except ValueError as error:
        raise argparse.ArgumentTypeError(f"code temporel invalide : {value}") from error
    seconds = 0.0
    for number in numbers:
        seconds = seconds * 60.0 + number
    return seconds


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description="Extraire des images d'une video de reference.",
        epilog="Sans ffmpeg, le travail est confie a Blender en arriere-plan.",
    )
    parser.add_argument("video", type=Path, help="fichier video a decouper")
    parser.add_argument("--fps", type=float, default=2.0, help="images extraites par seconde (defaut : 2)")
    parser.add_argument("--start", type=parse_timecode, default=None, help="debut de l'extrait")
    parser.add_argument("--end", type=parse_timecode, default=None, help="fin de l'extrait")
    parser.add_argument("--out", type=Path, default=None, help="dossier de sortie (defaut : frames/ a cote de la video)")
    parser.add_argument("--width", type=int, default=960, help="largeur des images en pixels (defaut : 960)")
    parser.add_argument("--limit", type=int, default=120, help="nombre maximum d'images (defaut : 120)")
    parser.add_argument(
        "--engine",
        choices=("auto", "ffmpeg", "blender"),
        default="auto",
        help="moteur d'extraction (defaut : auto)",
    )
    return parser


def resolve_output(args: argparse.Namespace) -> Path:
    return (args.out or args.video.parent / "frames").resolve()


def find_blender() -> Path | None:
    from_env = os.environ.get("BLENDER")
    if from_env and Path(from_env).is_file():
        return Path(from_env)
    in_path = shutil.which("blender")
    if in_path:
        return Path(in_path)
    for app in (Path("/Applications/Blender.app"), Path.home() / "Applications/Blender.app"):
        binary = app / "Contents/MacOS/Blender"
        if binary.is_file():
            return binary
    for root in (
        Path(r"C:\Program Files\Blender Foundation"),
        Path(r"C:\Program Files (x86)\Blender Foundation"),
    ):
        if not root.is_dir():
            continue
        candidates = sorted(root.glob("Blender */blender.exe"), reverse=True)
        if candidates:
            return candidates[0]
    return None


# --------------------------------------------------------------------------- #
# ffmpeg
# --------------------------------------------------------------------------- #


def run_ffmpeg(ffmpeg: str, args: argparse.Namespace, out_dir: Path) -> int:
    command = [ffmpeg, "-hide_banner", "-loglevel", "error", "-y"]
    if args.start:
        command += ["-ss", f"{args.start:.3f}"]
    if args.end is not None:
        start = args.start or 0.0
        command += ["-t", f"{max(0.0, args.end - start):.3f}"]
    command += ["-i", str(args.video)]
    command += ["-vf", f"fps={args.fps},scale={args.width}:-2"]
    command += ["-frames:v", str(args.limit)]
    command += [str(out_dir / "frame_%04d.png")]
    print("ffmpeg :", " ".join(command[-6:]))
    return subprocess.run(command, check=False).returncode


# --------------------------------------------------------------------------- #
# Blender, relance en arriere-plan
# --------------------------------------------------------------------------- #


def relaunch_under_blender(blender: Path, argv: list[str]) -> int:
    command = [
        str(blender),
        "-b",
        "--factory-startup",
        "-P",
        str(Path(__file__).resolve()),
        "--",
        *argv,
    ]
    print(f"Blender : {blender}")
    return subprocess.run(command, check=False).returncode


def new_movie_strip(editor, video: Path):
    """`sequences` jusqu'a Blender 4.x, `strips` a partir de la 5.0."""
    for holder in ("strips", "sequences"):
        collection = getattr(editor, holder, None)
        if collection is None:
            continue
        return collection.new_movie(name="reference", filepath=str(video), channel=1, frame_start=1)
    raise RuntimeError("API du sequenceur introuvable (ni strips ni sequences)")


def render_with_blender(args: argparse.Namespace, out_dir: Path) -> int:
    import bpy  # disponible uniquement sous Blender

    scene = bpy.context.scene
    editor = scene.sequence_editor_create()
    strip = new_movie_strip(editor, args.video)

    source_fps = float(getattr(strip, "fps", 0) or 0) or float(scene.render.fps)
    scene.render.fps = max(1, int(round(source_fps)))
    scene.render.fps_base = 1.0

    width = int(getattr(strip, "elements", [None])[0].orig_width) if getattr(strip, "elements", None) else 0
    height = int(strip.elements[0].orig_height) if getattr(strip, "elements", None) else 0
    if width and height:
        scene.render.resolution_x = args.width
        scene.render.resolution_y = max(2, int(round(args.width * height / width)))
    scene.render.resolution_percentage = 100

    # `duration` depuis Blender 5 ; `frame_final_duration` est deprecie et part en 6.0.
    duration = int(getattr(strip, "duration", 0) or strip.frame_final_duration)
    first = 1 + int(round((args.start or 0.0) * scene.render.fps))
    last = duration if args.end is None else 1 + int(round(args.end * scene.render.fps))
    first = max(1, min(first, duration))
    last = max(first, min(last, duration))
    step = max(1, int(round(scene.render.fps / max(0.01, args.fps))))
    if args.limit > 0:
        last = min(last, first + step * (args.limit - 1))

    scene.frame_start, scene.frame_end, scene.frame_step = first, last, step
    scene.render.use_sequencer = True
    if "media_type" in scene.render.image_settings.bl_rna.properties:
        scene.render.image_settings.media_type = "IMAGE"  # Blender 5 : sinon FFMPEG reste possible
    scene.render.image_settings.file_format = "PNG"
    scene.render.filepath = str(out_dir / "frame_")
    try:  # sans cela, l'etalonnage par defaut delave les references
        scene.view_settings.view_transform = "Standard"
    except TypeError:
        pass

    expected = len(range(first, last + 1, step))
    print(
        f"Blender : {args.video.name}, {source_fps:.2f} ips source, images {first}-{last} "
        f"par pas de {step} -> {expected} fichier(s) dans {out_dir}"
    )
    bpy.ops.render.render(animation=True)
    return 0


# --------------------------------------------------------------------------- #


def main() -> int:
    under_blender = "bpy" in sys.modules or Path(sys.executable).stem.lower().startswith("blender")
    argv = sys.argv[sys.argv.index("--") + 1 :] if "--" in sys.argv else sys.argv[1:]
    args = build_parser().parse_args(argv)

    args.video = args.video.resolve()
    if not args.video.is_file():
        print(f"Video introuvable : {args.video}", file=sys.stderr)
        return 2
    if args.video.suffix.lower() not in VIDEO_SUFFIXES:
        print(f"Extension inattendue ({args.video.suffix}), tentative quand meme.", file=sys.stderr)

    out_dir = resolve_output(args)
    out_dir.mkdir(parents=True, exist_ok=True)

    if under_blender:
        return render_with_blender(args, out_dir)

    ffmpeg = shutil.which("ffmpeg") if args.engine in ("auto", "ffmpeg") else None
    if ffmpeg:
        return run_ffmpeg(ffmpeg, args, out_dir)
    if args.engine == "ffmpeg":
        print("ffmpeg demande mais absent du PATH.", file=sys.stderr)
        return 3

    blender = find_blender()
    if blender is None:
        print(
            "Ni ffmpeg ni Blender trouves. Installer l'un des deux, ou passer "
            "le chemin de blender.exe dans la variable d'environnement BLENDER.",
            file=sys.stderr,
        )
        return 3
    return relaunch_under_blender(blender, argv)


if __name__ == "__main__":
    raise SystemExit(main())
