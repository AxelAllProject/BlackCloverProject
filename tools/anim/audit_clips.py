"""Audit des clips Bedrock de combat : ou le mouvement manque."""
import json, sys
from pathlib import Path

ROOT = Path("src/main/resources/assets/blackclover/animations")
FILES = ["fists_blender.animation.json", "physical_combat.animation.json"]
COMBO = [("fists", n) for n in ("jab", "hook", "kick", "uppercut", "finisher")] + \
        [("sword", n) for n in ("horizontal", "reverse", "diagonal", "circular", "cleave")]
BONES = ["root", "body", "head", "arm_right", "arm_left", "leg_right", "leg_left", "weapon"]

clips = {}
for f in FILES:
    clips.update(json.loads((ROOT / f).read_text(encoding="utf-8"))["animations"])


def amp(track):
    """Amplitude crete a crete par axe, puis maximum."""
    if not track:
        return 0.0
    vals = list(track.values())
    return max(max(v[i] for v in vals) - min(v[i] for v in vals) for i in range(3))


def contrast(track):
    """Pic / moyenne de la variation entre cles consecutives."""
    if not track or len(track) < 3:
        return 0.0
    items = sorted(((float(t), v) for t, v in track.items()))
    deltas = []
    for (t0, a), (t1, b) in zip(items, items[1:]):
        dt = max(1e-6, t1 - t0)
        deltas.append(max(abs(b[i] - a[i]) for i in range(3)) / dt)
    mean = sum(deltas) / len(deltas)
    return max(deltas) / mean if mean else 0.0


print("%-24s %5s %6s %5s  %s" % ("clip", "duree", "impact", "cles", "amplitude par os (deg)"))
for style, name in COMBO:
    key = "animation.combat.%s.%s" % (style, name)
    clip = clips.get(key)
    if not clip:
        print("%-24s ABSENT" % key)
        continue
    bones = clip["bones"]
    keys = len(next(iter(bones.values())).get("rotation", bones[next(iter(bones))].get("position", {})))
    cells = []
    for b in BONES:
        rot = bones.get(b, {}).get("rotation")
        pos = bones.get(b, {}).get("position")
        if b == "root":
            moved = amp(pos)
            cells.append("root%s%.2f" % ("=" if moved < .01 else ":", moved))
        else:
            a = amp(rot)
            cells.append("%s%s%.0f" % (b.replace("_r", "_R").replace("_l", "_L")[:6],
                                       "=" if a < 2 else ":", a))
    print("%-24s %5.2f %6.2f %5d  %s" % (style + "." + name, clip["animation_length"],
                                         clip.get("impact_progress", -1), keys, " ".join(cells)))

print()
print("%-24s %s" % ("clip", "contraste de vitesse (pic/moyenne) par os"))
for style, name in COMBO:
    clip = clips.get("animation.combat.%s.%s" % (style, name))
    if not clip:
        continue
    bones = clip["bones"]
    cells = ["%s %.1fx" % (b[:6], contrast(bones.get(b, {}).get("rotation")))
             for b in ("body", "arm_right", "leg_right", "weapon")]
    print("%-24s %s" % (style + "." + name, "  ".join(cells)))
