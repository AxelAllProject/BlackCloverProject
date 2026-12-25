"""Gestes de sort communs a tous les personnages, poses a la main : la main gauche lance, la droite garde l'arme.

    python3 tools/anim/cast_poses.py                          ecrit les clips du jeu
    python3 tools/anim/cast_poses.py --preview <dossier> [geste ...]   planches de controle (Blender)

Reperes et unites : pose_rig.py. Durees et contacts : CastGesture (Java). L'effet du sort part au tick 0 ou presque :
chaque geste commence deja arme et frappe en deux a quatre ticks. `charge` se tient, la pose tenue au quart de la sortie.
"""
import argparse
import json
from pathlib import Path

import battle_arts_to_bedrock as ba
import sword_poses
from pose_rig import PoseRig
from sword_poses import P

OUTPUT = sword_poses.ROOT / "src/main/resources/assets/blackclover/animations/cast_gestures.animation.json"
# Repos : les bras redescendent le long du corps, l'arme basse sur le cote.
REST = dict(pel=(0, 0, -.03), hips=(0, 0, 0), chest=(0, 2, 0), head=(0, 0, 0), grip=(0,), rh=(.42, .10, .88), bl=(.10, .80, -.55),
            ed=(0, -.5, -.8), lh=(-.42, .08, .86), rf=(.14, .02, 0, -8), lf=(-.14, -.02, 0, 8))


def C(**over):
    p = dict(REST)
    p.update(over)
    return P(**p)


PUSH = [
    # Paume lancee : l'epaule gauche part de derriere, tout le corps se deroule dans le bras.
    (0, C(pel=(0, -.06, -.12), hips=(22, 4, 0), chest=(34, 8, 0), head=(4, 4, 0), rh=(.30, .44, 1.12), bl=(-.30, .75, -.45),
          lh=(-.40, -.10, 1.16), rf=(.18, .16, 0, -8), lf=(-.18, -.24, 0, 40))),
    (1.2, C(pel=(0, -.08, -.16), hips=(26, 5, 0), chest=(42, 10, 0), head=(4, 4, 0), rh=(.24, .48, 1.12), bl=(-.35, .75, -.45),
            lh=(-.40, -.18, 1.18), rf=(.18, .16, 0, -8), lf=(-.18, -.22, .04, 36))),
    (3, C(pel=(0, .14, -.18), hips=(-26, 6, 0), chest=(-40, 10, 0), head=(0, 4, 0), rh=(.52, -.16, 1.04), bl=(.42, -.75, -.40),
          lh=(-.12, 1.00, 1.40), rf=(.20, -.30, 0, -48), lf=(-.16, .44, 0, 4))),
    (4.2, C(pel=(0, .18, -.20), hips=(-32, 6, 0), chest=(-52, 12, 0), head=(-4, 4, 0), rh=(.48, -.28, 1.06), bl=(.36, -.80, -.38),
            lh=(-.04, 1.10, 1.40), rf=(.20, -.34, 0, -50), lf=(-.16, .46, 0, 4))),
    (7, C(pel=(0, .17, -.19), hips=(-31, 6, 0), chest=(-50, 11, 0), head=(-4, 4, 0), rh=(.48, -.26, 1.05), bl=(.36, -.80, -.38),
          lh=(-.05, 1.07, 1.40), rf=(.20, -.34, 0, -50), lf=(-.16, .46, 0, 4))),
    (13, C()),
]

SWEEP = [
    # Revers : la main part de la hanche opposee et ouvre un demi-cercle devant lui.
    (0, C(pel=(.02, .02, -.14), hips=(-22, 6, 0), chest=(-40, 14, 0), head=(-4, 4, 0), rh=(.50, -.20, 1.00), bl=(.40, -.75, -.45),
          lh=(.20, .52, 1.06), rf=(.20, -.22, 0, -40), lf=(-.18, .24, 0, 6))),
    (1.2, C(pel=(.03, .02, -.18), hips=(-28, 8, 0), chest=(-52, 18, 0), head=(-4, 4, 0), rh=(.46, -.28, 1.00), bl=(.34, -.80, -.45),
            lh=(.28, .46, 1.02), rf=(.20, -.22, 0, -40), lf=(-.18, .24, 0, 6))),
    (3, C(pel=(0, .10, -.16), hips=(6, 4, 0), chest=(6, 8, 0), head=(0, 4, 0), rh=(.62, -.10, 1.04), bl=(.60, -.50, -.45),
          lh=(-.34, .66, 1.30), rf=(.20, -.24, 0, -40), lf=(-.18, .36, 0, 10))),
    (4.2, C(pel=(-.02, .12, -.16), hips=(26, 2, 0), chest=(44, 2, -4), head=(8, 2, 0), rh=(.40, .44, 1.02), bl=(.30, .55, -.70),
            lh=(-.78, .06, 1.46), rf=(.20, -.24, 0, -40), lf=(-.18, .38, 0, 14))),
    (7, C(pel=(-.02, .12, -.15), hips=(28, 2, 0), chest=(48, 1, -5), head=(8, 2, 0), rh=(.38, .46, 1.02), bl=(.26, .58, -.70),
          lh=(-.76, -.02, 1.48), rf=(.20, -.24, 0, -40), lf=(-.18, .38, 0, 14))),
    (14, C()),
]

RAISE = [
    # Appel du ciel : ramasse, puis tout le corps se deplie jusqu'au bout des doigts.
    (0, C(pel=(0, .02, -.24), hips=(12, 14, 0), chest=(24, 30, 0), head=(0, 6, 0), rh=(.36, .42, .82), bl=(.10, .70, -.60),
          lh=(-.30, .48, .84), rf=(.18, .20, 0, -10), lf=(-.18, -.24, 0, 30))),
    (1.4, C(pel=(0, .02, -.29), hips=(14, 16, 0), chest=(28, 35, 0), head=(0, 8, 0), rh=(.36, .44, .78), bl=(.10, .70, -.60),
            lh=(-.30, .50, .78), rf=(.18, .20, 0, -10), lf=(-.18, -.24, 0, 30))),
    (4, C(pel=(0, .08, 0), hips=(-8, -4, 0), chest=(-18, -12, 4), head=(0, -14, 0), rh=(.70, -.02, 1.02), bl=(.60, -.10, -.75),
          lh=(-.28, .16, 1.94), rf=(.18, .20, 0, -20), lf=(-.18, -.20, .05, 20))),
    (5.5, C(pel=(0, .08, .01), hips=(-10, -6, 0), chest=(-22, -17, 5), head=(0, -18, 0), rh=(.72, -.08, 1.06), bl=(.62, -.20, -.72),
            lh=(-.26, .06, 1.97), rf=(.18, .20, 0, -20), lf=(-.18, -.20, .06, 20))),
    (10, C(pel=(0, .08, 0), hips=(-10, -5, 0), chest=(-21, -15, 5), head=(0, -17, 0), rh=(.71, -.06, 1.05), bl=(.62, -.18, -.72),
           lh=(-.26, .08, 1.95), rf=(.18, .20, 0, -20), lf=(-.18, -.20, .04, 20))),
    (17, C()),
]

SLAM = [
    # Paume au sol : bras leve, puis il tombe sur le genou et plaque la main devant lui.
    (0, C(pel=(0, 0, .02), hips=(14, -4, 0), chest=(26, -10, 0), head=(0, 4, 0), rh=(.44, .30, 1.10), bl=(.10, .80, -.40),
          lh=(-.28, .06, 1.92), rf=(.18, -.10, 0, -20), lf=(-.18, .10, .06, 5))),
    (1.4, C(pel=(0, -.02, .05), hips=(16, -8, 0), chest=(30, -16, 0), head=(0, 6, 0), rh=(.46, .26, 1.14), bl=(.10, .80, -.30),
            lh=(-.30, -.06, 1.94), rf=(.18, -.10, .02, -20), lf=(-.18, .16, .14, 5))),
    (4, C(pel=(0, .10, -.34), hips=(-10, 24, 0), chest=(-20, 54, 0), head=(0, -8, 0), rh=(.72, .28, .98), bl=(.50, -.75, .20),
          lh=(-.16, 1.06, .20), rf=(.20, -.44, .02, -20), lf=(-.22, .44, 0, 8))),
    (5, C(pel=(0, .12, -.37), hips=(-12, 26, 0), chest=(-24, 58, 0), head=(0, -12, 0), rh=(.72, .22, 1.04), bl=(.46, -.80, .26),
          lh=(-.15, 1.07, .14), rf=(.20, -.46, .02, -20), lf=(-.22, .44, 0, 8))),
    (10, C(pel=(0, .12, -.36), hips=(-12, 26, 0), chest=(-24, 57, 0), head=(0, -12, 0), rh=(.72, .22, 1.02), bl=(.46, -.80, .24),
           lh=(-.15, 1.07, .15), rf=(.20, -.46, .02, -20), lf=(-.22, .44, 0, 8))),
    (18, C()),
]

BURST = [
    # Liberation autour de soi : bras croises sur la poitrine, puis tout s'ouvre d'un coup.
    (0, C(pel=(0, 0, -.18), hips=(0, 8, 0), chest=(0, 22, 0), head=(0, 12, 0), rh=(-.02, .44, 1.14), bl=(-.60, .30, .70), ed=(-.3, .8, -.3),
          lh=(.02, .50, 1.04), rf=(.18, .10, 0, -14), lf=(-.18, -.14, 0, 20))),
    (1.6, C(pel=(0, 0, -.24), hips=(0, 10, 0), chest=(0, 28, 0), head=(0, 14, 0), rh=(-.08, .46, 1.12), bl=(-.66, .30, .66), ed=(-.3, .8, -.3),
            lh=(.08, .52, 1.00), rf=(.18, .10, 0, -14), lf=(-.18, -.14, 0, 20))),
    (4, C(pel=(0, .04, -.10), hips=(0, -4, 0), chest=(0, -12, 0), head=(0, -8, 0), rh=(.84, .04, 1.36), bl=(.80, .20, .30), ed=(0, .8, -.4),
          lh=(-.84, .04, 1.36), rf=(.24, .14, 0, -22), lf=(-.24, -.16, 0, 26))),
    (5.2, C(pel=(0, .04, -.10), hips=(0, -6, 0), chest=(0, -17, 0), head=(0, -10, 0), rh=(.84, -.12, 1.40), bl=(.80, -.10, .40), ed=(0, .8, -.4),
            lh=(-.84, -.12, 1.40), rf=(.24, .14, 0, -22), lf=(-.24, -.16, 0, 26))),
    (9, C(pel=(0, .04, -.10), hips=(0, -6, 0), chest=(0, -15, 0), head=(0, -9, 0), rh=(.84, -.10, 1.38), bl=(.80, -.10, .38), ed=(0, .8, -.4),
          lh=(-.84, -.10, 1.38), rf=(.24, .14, 0, -22), lf=(-.24, -.16, 0, 26))),
    (16, C()),
]

CHARGE = [
    # Charge : appuis larges, main armee en arriere, pose tenue tant que la touche l'est.
    (0, C()),
    (5, C(pel=(0, -.05, -.18), hips=(22, 5, 0), chest=(36, 9, 0), head=(4, 4, 0), rh=(.28, .46, 1.12), bl=(-.30, .75, -.45),
          lh=(-.42, -.12, 1.16), rf=(.20, .24, 0, -8), lf=(-.20, -.28, 0, 42))),
    (8, C(pel=(0, -.08, -.21), hips=(25, 6, 0), chest=(41, 11, 0), head=(4, 4, 0), rh=(.24, .48, 1.12), bl=(-.34, .75, -.45),
          lh=(-.40, -.18, 1.18), rf=(.20, .24, 0, -8), lf=(-.20, -.28, 0, 42))),
    (17, C()),
]

GESTURES = {"push": (PUSH, 13, 3), "sweep": (SWEEP, 14, 3), "raise": (RAISE, 17, 4), "slam": (SLAM, 18, 4), "burst": (BURST, 16, 4),
            "charge": (CHARGE, 17, 5)}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--preview", type=Path)
    parser.add_argument("--azimuth", default="35,90")
    parser.add_argument("names", nargs="*")
    args = parser.parse_args()
    if args.preview:
        sword_poses.STRIKES.update(GESTURES)
        sword_poses.preview(args.preview, args.names or list(GESTURES), [int(a) for a in args.azimuth.split(",")])
        return
    clips = {}
    for name, (keys, length, contact) in GESTURES.items():
        clip, _ = ba.convert(PoseRig(keys, length), contact=contact / 20, snap=1.0, twist=ba.TWIST_STEP, keep_drift=True)
        if name == "charge":
            clip.pop("playback_rate", None)
            clip["hold_progress"] = .25
        else:
            clip["playback_rate"] = sword_poses.PLAYBACK_RATE
        clips["animation.combat.cast." + name] = clip
        print("%-7s %4.1f ticks, contact %.3f" % (name, clip["animation_length"] * 20, clip["impact_progress"]))
    rows = ["    %s: %s" % (json.dumps(n), json.dumps(c, separators=(",", ":"))) for n, c in clips.items()]
    OUTPUT.write_text('{\n  "format_version": "1.8.0",\n  "animations": {\n' + ",\n".join(rows) + "\n  }\n}\n", encoding="utf-8")
    print("ecrit", OUTPUT.relative_to(sword_poses.ROOT))


if __name__ == "__main__":
    main()
