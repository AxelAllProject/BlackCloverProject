"""Recible un clip de l'armature Epic Fight vers les os du modele vanilla / GeckoLib.

Le squelette Epic Fight compte vingt articulations et des aides de flexion. Le modele
du joueur vanilla et nos rigs GeckoLib n'ont qu'un segment par membre. Ce script
resout la chaine Epic Fight en espace objet, puis ecrit la rotation et la translation
de chaque os cible dans la convention Bedrock utilisee par
`client/render/CombatAnimations` :

    rotation = TO_MODEL . (M_os . M_repos^-1) . TO_MODEL^T  ->  euler XYZ, degres, (x, -y, -z)
    position = TO_MODEL . (t_os - t_repos)                  ->  (-x, -y, z)

Cette conversion est reprise a l'identique de `tools/export_blender_fists.py` et
`tools/export_blender_sword.py`, deja utilises pour produire les clips de combat du
depot, y compris l'astuce du poignet exprime dans l'espace du bras.

Le script ne depend pas de Blender : il lit le repos de l'armature depuis
`ef_biped_rest.json`, extrait de `blockbench/blender/epicfight_ground_dashes.blend`
par `dump_ef_rest.py`. Regenerer ce fichier si le rig change.

    py -3 tools/anim/retarget_ef_to_bedrock.py \
        --clip biped/combat/guard=fists.guard,sword.guard \
        --clip biped/combat/recoil=fists.recoil,sword.recoil \
        --out src/main/resources/assets/blackclover/animations/retargeted.animation.json

Limite connue : la conversion est exacte au sens des matrices, mais le rendu final
depend du rig cible. Toute sortie doit etre validee visuellement en jeu avant d'etre
retenue ; le script n'a pas d'avis sur la lisibilite du mouvement.
"""
from __future__ import annotations

import argparse
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from ef_clip import TICK, Clip, angle_between  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
REST = Path(__file__).resolve().parent / "ef_biped_rest.json"
# Sortie d'apercu par defaut : le reciblage ne remplace aucun asset du jeu tant qu'il
# n'a pas ete valide visuellement. Copier le fichier dans
# `src/main/resources/assets/blackclover/animations/retargeted.animation.json` pour
# que `CombatAnimations` l'applique par-dessus les clips existants.
DEFAULT_OUT = ROOT / "blockbench/blender/retargeted_preview.animation.json"
CLIPS_DIR = ROOT / "src/main/resources/assets/blackclover/animmodels/animations"

# Changement de repere Blender -> Minecraft (Y vers le bas, avant -Z).
TO_MODEL = ((1, 0, 0), (0, 0, -1), (0, 1, 0))

# os Bedrock -> articulation Epic Fight. `body` prend Chest : la chaine objet porte
# deja Torso, et le modele vanilla n'a qu'un seul bloc de torse.
BONE_MAP = (
    ("root", "Root"),
    ("body", "Chest"),
    ("head", "Head"),
    ("arm_right", "Arm_R"),
    ("arm_left", "Arm_L"),
    ("leg_right", "Thigh_R"),
    ("leg_left", "Thigh_L"),
    ("weapon", "Hand_R"),
)
POSITIONED = {"root", "body", "head", "arm_right", "arm_left", "leg_right", "leg_left"}
ROTATED = {"body", "head", "arm_right", "arm_left", "leg_right", "leg_left", "weapon"}
# Le poignet est exprime dans l'espace du bras : le rendu de l'objet tenu applique deja l'epaule.
WRIST_PARENT = {"weapon": "Arm_R"}


# --------------------------------------------------------------- algebre lineaire
def mat_mul(a, b):
    return [sum(a[r * 4 + k] * b[k * 4 + c] for k in range(4)) for r in range(4) for c in range(4)]


def rot3(m):
    return [[m[0], m[1], m[2]], [m[4], m[5], m[6]], [m[8], m[9], m[10]]]


def rot3_mul(a, b):
    return [[sum(a[r][k] * b[k][c] for k in range(3)) for c in range(3)] for r in range(3)]


def rot3_t(a):
    return [[a[c][r] for c in range(3)] for r in range(3)]


def translation4(m):
    return (m[3], m[7], m[11])


def apply3(m, v):
    return tuple(sum(m[r][c] * v[c] for c in range(3)) for r in range(3))


def euler_xyz(m, previous=None):
    """Angles (x, y, z) tels que m = Rz(z) . Ry(y) . Rx(x), convention 'XYZ' de Blender.

    Deux solutions existent ; on retient celle qui reste la plus proche de la pose
    precedente, avec deroulement modulo 2*pi, pour eviter les sauts de representation.
    """
    sy = max(-1.0, min(1.0, -m[2][0]))
    y = math.asin(sy)
    candidates = [
        (math.atan2(m[2][1], m[2][2]), y, math.atan2(m[1][0], m[0][0])),
        (math.atan2(-m[2][1], -m[2][2]), math.pi - y, math.atan2(-m[1][0], -m[0][0])),
    ]
    if previous is None:
        return candidates[0]
    best, score = None, None
    for candidate in candidates:
        unwrapped = tuple(_unwrap(value, reference) for value, reference in zip(candidate, previous))
        distance = sum((value - reference) ** 2 for value, reference in zip(unwrapped, previous))
        if score is None or distance < score:
            best, score = unwrapped, distance
    return best


def _unwrap(value, reference):
    while value - reference > math.pi:
        value -= 2 * math.pi
    while reference - value > math.pi:
        value += 2 * math.pi
    return value


# ----------------------------------------------------------------------- reciblage
class Rig:
    def __init__(self, path):
        data = json.loads(Path(path).read_text(encoding="utf-8"))
        self.bones = {bone["name"]: bone for bone in data["bones"]}
        self.name = data["rig"]

    def rest(self, joint):
        return self.bones[joint]["matrix_local"]

    def world(self, clip, joint, time, cache):
        if joint in cache:
            return cache[joint]
        local = clip.sample(joint, time)
        parent = self.bones[joint]["parent"]
        matrix = local if parent is None else mat_mul(self.world(clip, parent, time, cache), local)
        cache[joint] = matrix
        return matrix


def peak_progress(clip):
    """Instant de plus grande excursion du bras avant, rapporte a la duree, dans (0, 1)."""
    best, when = -1.0, clip.length / 2
    for joint in ("Arm_R", "Hand_R", "Torso"):
        try:
            track = clip._joint(joint)
        except KeyError:
            continue
        first = track["transform"][0]
        for time, frame in zip(track["time"], track["transform"]):
            span = angle_between(first, frame)
            if span > best:
                best, when = span, time
    progress = when / clip.length if clip.length else .5
    return min(.9, max(.1, progress))


def retarget(clip, rig, impact=None):
    times = clip.joints[0]["time"]
    tracks = {bone: {} for bone, _ in BONE_MAP}
    for bone, _ in BONE_MAP:
        if bone in POSITIONED:
            tracks[bone]["position"] = {}
        if bone in ROTATED:
            tracks[bone]["rotation"] = {}
    angles = {}
    for time in times:
        cache = {}
        key = "%.6f" % time
        for bone, joint in BONE_MAP:
            matrix = rig.world(clip, joint, time, cache)
            rest = rig.rest(joint)
            if bone in POSITIONED:
                delta = tuple(a - b for a, b in zip(translation4(matrix), translation4(rest)))
                x, y, z = apply3(TO_MODEL, delta)
                tracks[bone]["position"][key] = _vector((-x, -y, z))
            if bone not in ROTATED:
                continue
            rotation = rot3_mul(rot3(matrix), rot3_t(rot3(rest)))
            parent = WRIST_PARENT.get(bone)
            if parent:
                parent_rest = rig.rest(parent)
                parent_rotation = rot3_mul(rot3(rig.world(clip, parent, time, cache)), rot3_t(rot3(parent_rest)))
                rotation = rot3_mul(rot3_t(parent_rotation), rotation)
            basis = rot3_mul(rot3_mul(TO_MODEL, rotation), rot3_t(TO_MODEL))
            euler = euler_xyz(basis, angles.get(bone))
            angles[bone] = euler
            x, y, z = (math.degrees(value) for value in euler)
            tracks[bone]["rotation"][key] = _vector((x, -y, -z))
    return {
        "animation_length": round(clip.length, 6),
        "impact_progress": round(impact if impact else peak_progress(clip), 6),
        "bones": tracks,
    }


def _vector(values):
    return [round(value, 5) or 0 for value in values]


def write_clips(path, clips):
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    rows = ["    %s: %s" % (json.dumps(name), json.dumps(clip, separators=(",", ":")))
            for name, clip in clips.items()]
    path.write_text('{\n  "format_version": "1.8.0",\n  "animations": {\n'
                    + ",\n".join(rows) + "\n  }\n}\n", encoding="utf-8")


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--clip", action="append", required=True,
                        help="chemin/sans/extension=slot[,slot...][#impact] ; slot = style.animation")
    parser.add_argument("--out", default=str(DEFAULT_OUT))
    parser.add_argument("--rest", default=str(REST))
    parser.add_argument("--impact", type=float, default=None,
                        help="progression du contact dans (0,1) appliquee a tous les clips ; "
                             "par defaut le pic de mouvement mesure, surchargeable par clip avec #")
    args = parser.parse_args(argv[1:])

    rig = Rig(args.rest)
    clips = {}
    for spec in args.clip:
        source, _, slots = spec.partition("=")
        slots, _, impact = slots.partition("#")
        if not slots:
            parser.error("attendu chemin=slot : %s" % spec)
        contact = float(impact) if impact else args.impact
        if contact is not None and not 0 < contact < 1:
            parser.error("impact hors de (0,1) : %s" % spec)
        clip = Clip.load(CLIPS_DIR / (source + ".json"))
        baked = retarget(clip, rig, contact)
        for slot in slots.split(","):
            clips["animation.combat." + slot] = baked
        print("  %-26s %5.1f ticks -> %s (impact %.3f)"
              % (source, clip.length / TICK, ", ".join(slots.split(",")), baked["impact_progress"]))
    write_clips(Path(args.out), clips)
    print("ecrit %s (%d emplacements, rig %s)" % (args.out, len(clips), rig.name))
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
