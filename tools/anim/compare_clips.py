"""Compare deux jeux de clips Bedrock a echantillonnage egal, tick par tick.

Les clips du depot n'ont pas la meme densite de cles : huit pour les poings, trente-sept
pour l'epee. Comparer des ecarts cle a cle fausserait le resultat. Ce script echantillonne
les deux sources au tick, convertit en quaternions avec la convention du lecteur, puis
mesure ce qui decrit un coup qui porte :

    vitesse    moyenne et pic de rotation, en degres par tick
    contraste  pic / moyenne : la frappe se detache-t-elle de son anticipation
    chaine     decalage entre le pic du torse et celui du bras, en ticks
               positif = les hanches partent avant le poing

    py -3 tools/anim/compare_clips.py <reference.json> <candidat.json> [slot ...]
"""
from __future__ import annotations

import json
import math
import sys
from pathlib import Path

TICKS = 20.0
BONES = ("body", "arm_right", "leg_right", "leg_left", "head", "weapon")


def load(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))["animations"]


def quat(values):
    """Convention du lecteur : vector() donne (x, -y, -z) en radians, puis rotationZYX(z, y, x)."""
    x, y, z = math.radians(values[0]), math.radians(-values[1]), math.radians(-values[2])
    cx, sx = math.cos(x / 2), math.sin(x / 2)
    cy, sy = math.cos(y / 2), math.sin(y / 2)
    cz, sz = math.cos(z / 2), math.sin(z / 2)
    return (cx * cy * cz + sx * sy * sz, sx * cy * cz - cx * sy * sz,
            cx * sy * cz + sx * cy * sz, cx * cy * sz - sx * sy * cz)


def angle(p, q):
    return math.degrees(2 * math.acos(min(1.0, abs(sum(a * b for a, b in zip(p, q))))))


def sample(track, time):
    items = sorted((float(t), v) for t, v in track.items())
    if time <= items[0][0]:
        return items[0][1]
    if time >= items[-1][0]:
        return items[-1][1]
    for (t0, a), (t1, b) in zip(items, items[1:]):
        if t1 >= time:
            f = (time - t0) / max(1e-9, t1 - t0)
            return [a[i] + (b[i] - a[i]) * f for i in range(3)]
    return items[-1][1]


def profile(clip, bone):
    """(moyenne, pic, contraste, instant du pic) au tick, en degres par tick."""
    track = clip["bones"].get(bone, {}).get("rotation")
    if not track:
        return None
    length = clip["animation_length"]
    steps = max(1, int(round(length * TICKS)))
    poses = [quat(sample(track, length * i / steps)) for i in range(steps + 1)]
    deltas = [angle(a, b) for a, b in zip(poses, poses[1:])]
    if not deltas:
        return None
    mean = sum(deltas) / len(deltas)
    peak = max(deltas)
    at = (deltas.index(peak) + .5) / steps * length
    return mean, peak, (peak / mean if mean else 0.0), at


def main(argv):
    if len(argv) < 3:
        print(__doc__)
        return 2
    ref, cand = load(argv[1]), load(argv[2])
    slots = argv[3:] or sorted(set(ref) & set(cand))
    print("%-22s %-10s %7s %7s %10s %12s" %
          ("clip", "source", "moy", "pic", "contraste", "chaine"))
    for slot in slots:
        key = slot if slot.startswith("animation.") else "animation.combat." + slot
        for label, source in (("reference", ref), ("candidat", cand)):
            clip = source.get(key)
            if not clip:
                continue
            arm = profile(clip, "arm_right")
            body = profile(clip, "body")
            chain = "%+.2f tick" % ((arm[3] - body[3]) * TICKS) if arm and body else "-"
            print("%-22s %-10s %7.1f %7.1f %9.2fx %12s" %
                  (key.split(".", 2)[2] if label == "reference" else "", label,
                   arm[0], arm[1], arm[2], chain))
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
