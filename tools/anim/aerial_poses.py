"""Bonds et Plongeon communs a tous les personnages, poses a la main (GUIDE_02, section 6.1 bis).

    python3 tools/anim/aerial_poses.py                              ecrit les clips du jeu
    python3 tools/anim/aerial_poses.py --preview <dossier> [clip ...]   planches de controle (Blender)

Reperes et unites : pose_rig.py. Durees et contacts : CombatAction.PLUNGE, Reaction.LEAP et Reaction.BACKFLIP (Java). Le
serveur deplace le corps : les clips n'ajoutent ni hauteur ni avancee, seulement la silhouette.
"""
import argparse
import json
from pathlib import Path

import battle_arts_to_bedrock as ba
import sword_poses
from pose_rig import SHOULDER, PoseRig, add, app
from sword_poses import CROSSED, P

OUTPUT = sword_poses.ROOT / "src/main/resources/assets/blackclover/animations/aerial_combat.animation.json"
AIR = dict(rf=(.18, .12, .26, -5), lf=(-.18, -.34, .30, 10))


def A(rl=None, ll=None, **o):
    """Pose dont les mains sont donnees depuis l'epaule, dans le repere du buste (droite, devant, haut) : quand le corps
    bascule ou se renverse, le bras garde sa forme. Bras tendu a .57, replie a .30."""
    chest, neck = PoseRig.torso(o.get("pel", (0, 0, -.07)), o["chest"])
    for name, side, local in (("rh", 1, rl), ("lh", -1, ll)):
        if local:
            o[name] = add(neck, app(chest, (SHOULDER[0] * side + local[0], local[1], SHOULDER[2] + local[2])))
    o.setdefault("grip", (0,))
    return P(**o)


def leap(sword):
    # Envol : appui, corps lance penche en avant bras en arriere, puis genou monte et arme au sommet, l'autre main vise.
    trail = dict(bl=(.30, -.92, -.10), ed=(.2, -.2, -.9))
    top = dict(pel=(0, .06, .04), hips=(-10, -6, 0), chest=(-26, -8, 0), head=(0, 12, 0), rl=(.24, -.30, .20), ll=(-.02, .50, .06),
               bl=(.34, -.70, .62), ed=(.3, .6, .5), rf=(.18, .32, .48, -5), lf=(-.18, -.36, .30, 10))
    return [
        (0, A(pel=(0, -.02, -.24), hips=(0, 18, 0), chest=(0, 32, 0), head=(0, -10, 0), rl=(.14, -.26, -.38), ll=(-.14, -.26, -.38),
              rf=(.16, .18, 0, -5), lf=(-.18, -.24, 0, 15), **trail)),
        (2, A(pel=(0, .10, .02), hips=(0, 26, 0), chest=(0, 36, 0), head=(0, -16, 0), rl=(.18, -.40, -.32), ll=(-.18, -.40, -.32),
              rf=(.14, .02, .08, -5), lf=(-.18, -.50, .08, 10), **trail)),
        (6, A(pel=(0, .08, .04), hips=(4, 14, 0), chest=(6, 20, 0), head=(0, -2, 0), rl=(.26, -.38, -.18), ll=(-.20, .30, -.20),
              rf=(.18, .28, .42, -5), lf=(-.18, -.44, .28, 10), **trail)),
        (12, A(**top)), (15, A(**top)),
    ]


def backflip(sword):
    # Rupture : un appui sec, salto arriere groupe, reception basse, une main au sol, la lame ecartee.
    side = dict(bl=(.80, -.52, .08), ed=(.2, .3, -.9))
    low = dict(pel=(0, .02, -.36), hips=(12, 22, 0), chest=(16, 40, 0), head=(0, -22, 0), rl=(.42, -.20, .10), ll=(.04, .22, -.50), spin=(0, -360),
               rf=(.22, .36, 0, -8), lf=(-.24, -.44, 0, 40), **side)
    return [
        (0, A(pel=(0, .02, -.26), hips=(8, 18, 0), chest=(10, 22, 0), head=(0, 2, 0), rl=(.20, .02, -.38), ll=(-.08, .20, -.36), spin=(0, 0),
              rf=(.18, .22, 0, -8), lf=(-.18, -.20, 0, 20), **side)),
        (2, A(pel=(0, -.04, .04), hips=(0, -14, 0), chest=(0, -18, 0), head=(0, -6, 0), rl=(.32, .06, .06), ll=(-.28, .10, .20), spin=(0, -40),
              rf=(.16, .22, .10, -5), lf=(-.16, .06, .08, 10), **side)),
        (4.5, A(pel=(0, 0, .02), hips=(0, 6, 0), chest=(0, 24, 0), head=(0, 14, 0), rl=(.28, .18, -.22), ll=(-.20, .28, -.22), spin=(0, -150),
                rf=(.16, .30, .46, -5), lf=(-.16, .24, .42, 5), **side)),
        (7.5, A(pel=(0, 0, .02), hips=(0, 8, 0), chest=(0, 26, 0), head=(0, 10, 0), rl=(.32, .08, -.20), ll=(-.24, .24, -.22), spin=(0, -285),
                rf=(.16, .28, .40, -5), lf=(-.16, .14, .34, 10), **side)),
        (10, A(pel=(0, .02, -.12), hips=(10, 16, 0), chest=(12, 28, 0), head=(0, -10, 0), rl=(.40, -.14, .04), ll=(-.10, .28, -.34), spin=(0, -360),
               rf=(.20, .34, .06, -8), lf=(-.22, -.34, .04, 35), **side)),
        (12, A(**low)), (14, A(**low)),
    ]


def plunge(sword):
    """Suspension, bras arme en arriere et l'autre main qui vise (0-5), bascule tete en avant, frappe au tick 9, reception basse."""
    if sword:
        high = dict(rl=(.26, -.32, .22), ll=(-.02, .50, .04), bl=(.36, -.72, .58), ed=(.3, .6, .5))
        fall = dict(rp=CROSSED, rl=(-.06, .20, .44), ll=(.10, .38, .20), bl=(.06, -.10, .98), ed=(0, 1, .1))
        strike = dict(rp=CROSSED, rh=(.08, .86, .98), bl=(0, .96, -.22), ed=(0, -.2, -.95), grip=(1,))
        after = dict(rp=CROSSED, rh=(.04, .88, .56), bl=(-.02, .88, -.44), ed=(0, -.4, -.9), grip=(1,))
        guard = [(18, P(pel=(0, .14, -.18), hips=(10, 12, 0), chest=(18, 20, 0), head=(0, 0, 0), rh=(.10, .62, .98), rf=(.18, .40, 0, -8),
                        lf=(-.20, -.34, 0, 35))), (24, P())]
        turn = 0
    else:
        # Poing : direct plonge, tout le poids du corps derriere ; le bras gauche vise puis tire en arriere.
        high = dict(rl=(.22, -.34, .06), ll=(-.02, .52, .02))
        fall = dict(rl=(.20, -.36, .14), ll=(.02, .54, -.04))
        strike = dict(rl=(-.10, .54, -.12), ll=(-.12, .06, -.34))
        after = dict(rl=(-.12, .46, -.30), ll=(-.14, .02, -.34))
        # Le poing passe a l'exterieur de l'epaule : par le plus court, le bras se retournait en une image.
        swing = dict(rl=(.38, .04, .16), ll=(-.10, .28, -.24))
        guard = [(18, A(pel=(0, .14, -.18), hips=(10, 10, 0), chest=(20, 16, 0), head=(0, 0, 0), rl=(-.12, .34, -.10), ll=(.06, .36, -.04),
                        rf=(.18, .40, 0, -8), lf=(-.20, -.34, 0, 35))),
                 (24, A(chest=(22, 8, 0), rl=(-.12, .32, -.12), ll=(.06, .36, -.06)))]
        turn = 1
    down = dict(rf=(.22, .56, 0, -8), lf=(-.24, -.50, .02, 35))
    return [
        (0, A(pel=(0, .06, .04), hips=(-10, -6, 0), chest=(-26, -8, 0), head=(0, 12, 0), rf=(.18, .32, .48, -5), lf=(-.18, -.36, .30, 10), **high)),
        (2.5, A(pel=(0, .08, .04), hips=(-14, -14, 0), chest=(-40, -18, 0), head=(4, 16, 0), rf=(.18, .30, .50, -5), lf=(-.18, -.46, .36, 10), **high)),
        (5, A(pel=(0, .10, .04), hips=(-14, -6, 0), chest=(-44, -10, 0), head=(4, 6, 0), rf=(.18, .22, .48, -5), lf=(-.18, -.52, .42, 10), **high)),
        (7.4, A(pel=(0, .16, .04), hips=(-6, 26, 0), chest=(-14 - 22 * turn, 34, 0), head=(0, -4, 0), rf=(.18, -.14, .26, -5), lf=(-.18, -.58, .42, 10), **fall)),
        *([] if sword else [(8.2, A(pel=(0, .19, -.12), hips=(8, 23, 0), chest=(-2, 38, 0), head=(0, -3, 0), rf=(.19, .20, .13, -6),
                                  lf=(-.20, -.50, .21, 22), **swing))]),
        (9, A(pel=(0, .22, -.28), hips=(10 + 14 * turn, 20, 0), chest=(6 + 40 * turn, 42, 0), head=(0, -2, 0), rf=(.20, .52, 0, -8), lf=(-.22, -.42, 0, 35), **strike)),
        (10, A(pel=(0, .24, -.36), hips=(10 + 16 * turn, 18 + 4 * turn, 0), chest=(8 + 44 * turn, 38 + 10 * turn, 0), head=(0, -4, 0), **down, **after)),
        (14, A(pel=(0, .24, -.36), hips=(10 + 16 * turn, 17 + 4 * turn, 0), chest=(9 + 43 * turn, 36 + 10 * turn, 0), head=(0, -6, 0), **down, **after)),
    ] + guard


def run(sword):
    """Course de combat, un cycle de deux foulees : buste couche, bras en arriere, genoux hauts. Boucle sans raccord."""
    trail = dict(bl=(.42, -.88, .02), ed=(.2, -.2, -.9))
    lean = dict(head=(0, -26, 0))

    def step(pel, turn, rf, lf, sway):
        return A(pel=pel, hips=(turn, 26, 0), chest=(-turn * .8, 48, 0), rl=(.20, -.40 + sway, -.16), ll=(-.20, -.40 - sway, -.16),
                 rf=rf, lf=lf, **trail, **lean)
    contact = (step((0, .04, -.10), 12, (.10, .52, .04, 18), (-.10, -.46, .26, -60), .04),
               step((0, .04, -.10), -12, (.10, -.46, .26, -60), (-.10, .52, .04, 18), -.04))
    drive = (step((0, .04, -.05), 4, (.10, -.04, 0, 0), (-.10, .10, .36, -20), .02),
             step((0, .04, -.05), -4, (.10, .10, .36, -20), (-.10, -.04, 0, 0), -.02))
    push = (step((0, .06, .02), -8, (.10, -.56, .10, -45), (-.10, .44, .40, 0), -.02),
            step((0, .06, .02), 8, (.10, .44, .40, 0), (-.10, -.56, .10, -45), .02))
    return [(0, contact[0]), (1.8, drive[0]), (3.6, push[0]), (5, contact[1]), (6.8, drive[1]), (8.6, push[1]), (10, contact[0])]


CLIPS = {}
for style, sword in (("sword", True), ("fists", False)):
    CLIPS[style + ".leap"] = (leap(sword), 15, 6)
    CLIPS[style + ".backflip"] = (backflip(sword), 14, 7)
    CLIPS[style + ".run"] = (run(sword), 10, 5)
    CLIPS[style + ".plunge"] = (plunge(sword), 24, 9)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--preview", type=Path)
    parser.add_argument("--azimuth", default="35,90")
    parser.add_argument("names", nargs="*")
    args = parser.parse_args()
    if args.preview:
        sword_poses.STRIKES.update(CLIPS)
        sword_poses.preview(args.preview, args.names or list(CLIPS), [int(a) for a in args.azimuth.split(",")], step=1)
        return
    clips = {}
    for name, (keys, length, contact) in CLIPS.items():
        rig = PoseRig(keys, length)
        for warning in rig.warnings: print(name, warning)
        clip, _ = ba.convert(rig, contact=contact / 20, snap=1.0, twist=ba.TWIST_STEP, keep_drift=True)
        if name.endswith("plunge"):
            clip["playback_rate"] = sword_poses.PLAYBACK_RATE
        else:
            # Bond : le clip s'etire sur la duree du vol, a vitesse constante.
            clip.pop("playback_rate", None)
            clip["time_snap"] = 1
        if name.startswith("fists"): clip["bones"].pop("weapon", None)
        clips["animation.combat." + name] = clip
        print("%-14s %4.1f ticks, contact %.3f" % (name, clip["animation_length"] * 20, clip["impact_progress"]))
    rows = ["    %s: %s" % (json.dumps(n), json.dumps(c, separators=(",", ":"))) for n, c in clips.items()]
    OUTPUT.write_text('{\n  "format_version": "1.8.0",\n  "animations": {\n' + ",\n".join(rows) + "\n  }\n}\n", encoding="utf-8")
    print("ecrit", OUTPUT.relative_to(sword_poses.ROOT))


if __name__ == "__main__":
    main()
