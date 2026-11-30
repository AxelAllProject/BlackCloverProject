"""Derive les clips du prototype de bibliotheque d'animations depuis nos propres sources.

Le prototype doit demontrer la chaine complete (fichier -> registre Epic Fight ->
declenchement par le moteur -> rendu) sans importer d'asset tiers. Les trois clips
produits viennent donc des quatre dashs Black Clover deja presents dans le depot,
recadres sur les budgets en ticks que `CombatAction` impose au serveur :

    garde     12 ticks  <- appui bas du dash avant, pose tenue
    recul      5 ticks  <- amorce du dash arriere (Reaction.RECOIL)
    projection 10 ticks <- dash arriere complet, etire (Reaction.LAUNCHED)

Ce sont des remplacants structurels, pas du contenu final : ils valident les budgets,
le registre et le declenchement. Le contenu definitif passera par
`mixamo_to_epicfight.py` ou par un pack sous licence compatible.

    py -3 tools/anim/make_prototype_clips.py [--check]
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from ef_clip import TICK, Clip, angle_between  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
MOBILITY = ROOT / "src/main/resources/assets/blackclover/animmodels/animations/biped/mobility"
COMBAT = ROOT / "src/main/resources/assets/blackclover/animmodels/animations/biped/combat"
MANIFEST = ROOT / "src/main/resources/assets/blackclover/anim/bindings.json"
# Concentration de la frappe. 1 = lecture lineaire, au-dela la vitesse au contact est
# multipliee d'autant de part et d'autre. Epic Fight lisant un clip a vitesse constante,
# cette courbe est cuite dans le fichier.
SNAP = 2.5

# slot -> clip, tel que le moteur le nomme : CombatAction.animation(style, slot).
BINDINGS = [
    ("fists.guard", "biped/combat/guard", 12),
    ("sword.guard", "biped/combat/guard", 12),
    ("fists.recoil", "biped/combat/recoil", 5),
    ("sword.recoil", "biped/combat/recoil", 5),
    ("fists.launched", "biped/combat/launched", 10),
    ("sword.launched", "biped/combat/launched", 10),
]


def peak_time(clip: Clip, joint: str) -> float:
    """Temps ou l'articulation s'ecarte le plus de sa pose de depart."""
    track = clip._joint(joint)
    first = track["transform"][0]
    best, when = -1.0, 0.0
    for time, frame in zip(track["time"], track["transform"]):
        span = angle_between(first, frame)
        if span > best:
            best, when = span, time
    return when


def build() -> list[tuple[Path, Clip, str]]:
    forward = Clip.load(MOBILITY / "dash_forward.json")
    backward = Clip.load(MOBILITY / "dash_backward.json")

    # Garde : l'appui bas du dash avant, pris a son amplitude maximale de torse puis tenu.
    # La courbe de temps ramene l'entree en garde sur les deux premiers ticks, le reste tient.
    stance = peak_time(forward, "Torso")
    guard = forward.hold(stance, 12 * TICK, settle=3 * TICK) \
                   .warped(12 * TICK, contact=2 / 12, snap=SNAP, source_contact=3 / 12)

    # Recul : l'amorce du dash arriere, ramenee sur les 5 ticks de Reaction.RECOIL.
    # Le contact tombe au tick 1 : secousse immediate, puis reprise d'appui lente.
    recoil_peak = peak_time(backward, "Torso")
    recoil = backward.window(0.0, recoil_peak, seconds=5 * TICK) \
                     .warped(5 * TICK, contact=.2, snap=SNAP)

    # Projection : le dash arriere complet etire sur les 10 ticks de Reaction.LAUNCHED.
    launched = backward.warped(10 * TICK, contact=.1, snap=SNAP)

    notes = [
        "garde      source=dash_forward pose a %.3fs, approche %d ticks, contact 2/12" % (stance, 3),
        "recul      source=dash_backward fenetre 0-%.3fs, contact 1/5" % recoil_peak,
        "projection source=dash_backward duree complete %.3fs, contact 1/10" % backward.length,
    ]
    for note in notes:
        print("  " + note)
    return [
        (COMBAT / "guard.json", guard, "garde"),
        (COMBAT / "recoil.json", recoil, "recul"),
        (COMBAT / "launched.json", launched, "projection"),
    ]


def write_manifest() -> None:
    MANIFEST.parent.mkdir(parents=True, exist_ok=True)
    data = {
        "_comment": "Table slot -> clip Epic Fight. Genere par tools/anim/make_prototype_clips.py.",
        "bindings": [{"slot": slot, "clip": clip, "ticks": ticks} for slot, clip, ticks in BINDINGS],
    }
    MANIFEST.write_text(json.dumps(data, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


def main(argv: list[str]) -> int:
    check = "--check" in argv
    produced = build()
    failures = 0
    for path, clip, label in produced:
        if check:
            if not path.exists():
                print("MANQUANT %s" % path.relative_to(ROOT))
                failures += 1
                continue
            current = json.loads(path.read_text(encoding="utf-8"))
            expected = json.loads(_dump(clip))
            if current != expected:
                print("DIVERGENT %s" % path.relative_to(ROOT))
                failures += 1
            else:
                print("OK        %s (%s, %.1f ticks)" % (path.relative_to(ROOT), label, clip.length / TICK))
        else:
            clip.save(path)
            print("ecrit     %s (%s, %.1f ticks, %d poses)"
                  % (path.relative_to(ROOT), label, clip.length / TICK, len(clip.joints[0]["time"])))
    if not check:
        write_manifest()
        print("ecrit     %s (%d liaisons)" % (MANIFEST.relative_to(ROOT), len(BINDINGS)))
    return 1 if failures else 0


def _dump(clip: Clip) -> str:
    import tempfile

    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / "clip.json"
        clip.save(path)
        return path.read_text(encoding="utf-8")


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
