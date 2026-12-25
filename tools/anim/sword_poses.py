"""Coups d'epee communs a tous les personnages, poses a la main (combo, Assaut, Projection).

    python3 tools/anim/sword_poses.py                         ecrit les clips du jeu
    python3 tools/anim/sword_poses.py --preview <dossier> [coup ...]   planches de controle (Blender en tache de fond)

Le combo est un seul mouvement : la fin d'un coup est l'armement du suivant, car le jeu enchaine deux ticks apres le
contact. Degaine de gauche a droite, taille descendante vers la gauche, montante vers la droite, vrille, fendant saute.
Reperes et unites : voir pose_rig.py. Contacts et durees : CombatStyle.SWORD et CombatAction.
"""
import argparse
import json
import subprocess
from pathlib import Path

import battle_arts_to_bedrock as ba
from pose_rig import PoseRig

ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "src/main/resources/assets/blackclover/animations/sword_strikes.animation.json"
# Les clips sont poses a la cadence du serveur : vitesse 1, relevee seulement avec la cadence du personnage.
PLAYBACK_RATE = 1.25
BLENDER = "/Applications/Blender.app/Contents/MacOS/Blender"

# Garde : genoux flechis, pied droit devant, lame vers l'adversaire.
GUARD = dict(pel=(0, 0, -.07), hips=(14, 0, 0), chest=(22, 8, 0), head=(0, 4, 0), spin=(0, 0), grip=(1,),
             rh=(.16, .42, 1.02), bl=(-.05, .9, .42), ed=(0, .4, -.9), lh=(-.05, .35, 1.0),
             rf=(.16, .22, 0, -8), lf=(-.2, -.26, 0, 35), rp=(.7, -.4, -.7), lp=(-.7, -.4, -.7))


# Bras droit croise devant le buste ou leve : le coude sort devant et en bas. Avec la direction par defaut (derriere), la
# main passait presque a l'oppose et le coude changeait de cote en une image, au contact meme du fendant.
CROSSED = (.5, .6, -.5)


def P(lift=0.0, **over):
    """Pose complete ; `lift` souleve tout le corps (saut)."""
    p = dict(GUARD)
    p.update(over)
    if lift:
        for n in ("pel", "rh", "lh", "rf", "lf"):
            v = list(p[n])
            v[2] += lift
            p[n] = tuple(v)
    return p


HORIZONTAL = [
    # Degaine eclair : ramasse sur la hanche gauche, la main libre tient le fourreau, puis tout s'ouvre a droite.
    (0, P(pel=(-.02, -.10, -.16), hips=(28, 8, 0), chest=(58, 26, 0), head=(4, 6, 0), grip=(0,), rh=(-.22, .30, .98),
          bl=(-.62, -.76, -.16), ed=(-.5, .5, .5), lh=(-.42, .02, .86), rf=(.14, .20, 0, -5), lf=(-.18, -.38, 0, 50))),
    (2.4, P(pel=(-.03, -.12, -.23), hips=(34, 10, 0), chest=(68, 31, 0), head=(4, 6, 0), grip=(0,), rh=(-.27, .25, .92),
            bl=(-.60, -.79, -.14), ed=(-.5, .5, .5), lh=(-.45, -.02, .82), rf=(.14, .20, 0, -5), lf=(-.18, -.40, 0, 50))),
    (3.4, P(pel=(0, .06, -.24), hips=(4, 10, 0), chest=(34, 26, 0), head=(0, 6, 0), grip=(0,), rh=(-.16, .56, 1.02),
            bl=(-.93, .36, .02), ed=(.36, .93, 0), lh=(-.50, -.12, .86), rf=(.16, .46, .06, -5), lf=(-.18, -.44, 0, 50))),
    (4, P(pel=(.02, .16, -.25), hips=(-16, 8, 0), chest=(-6, 20, 4), head=(0, 4, 0), grip=(0,), rh=(.24, .74, 1.16),
          bl=(.06, 1, .06), ed=(1, 0, .1), lh=(-.54, -.22, .92), rf=(.18, .60, 0, -5), lf=(-.18, -.48, 0, 50))),
    (4.7, P(pel=(.02, .20, -.26), hips=(-30, 8, 0), chest=(-52, 14, 8), head=(-6, 4, 0), grip=(0,), rh=(.84, .20, 1.32),
            bl=(.95, .10, .22), ed=(.1, -1, .1), lh=(-.50, -.10, 1.02), rf=(.18, .62, 0, -5), lf=(-.18, -.50, 0, 50))),
    (5.8, P(pel=(.02, .21, -.25), hips=(-36, 7, 0), chest=(-74, 10, 9), head=(-12, 3, 0), grip=(0,), rh=(.68, -.40, 1.42),
            bl=(.30, -.93, .22), ed=(-.95, -.3, .1), lh=(-.42, .10, 1.06), rf=(.18, .62, 0, -5), lf=(-.18, -.50, 0, 50))),
    (7.5, P(pel=(.02, .21, -.24), hips=(-37, 7, 0), chest=(-77, 9, 9), head=(-12, 3, 0), grip=(0,), rh=(.64, -.45, 1.44),
            bl=(.22, -.95, .24), ed=(-.95, -.3, .1), lh=(-.40, .13, 1.06), rf=(.18, .62, 0, -5), lf=(-.18, -.50, 0, 50))),
    (14, P()),
]

REVERSE = [
    # Taille descendante a deux mains, de l'epaule droite vers la hanche gauche, pas du pied gauche.
    (0, P(pel=(.03, .02, -.10), hips=(-30, 0, 0), chest=(-60, -4, 6), head=(-8, 3, 0), rh=(.42, -.14, 1.66),
          bl=(.34, -.72, .60), ed=(.3, .7, .6), rf=(.20, .30, 0, -30), lf=(-.16, -.30, 0, 25))),
    (2.4, P(pel=(.04, -.02, -.06), hips=(-36, -2, 0), chest=(-70, -10, 8), head=(-8, 3, 0), rh=(.40, -.20, 1.76),
            bl=(.26, -.76, .58), ed=(.3, .7, .6), rf=(.20, .28, 0, -30), lf=(-.16, -.30, .02, 25))),
    (3.4, P(rp=CROSSED, pel=(.02, .12, -.12), hips=(0, 6, 0), chest=(-24, 10, 2), head=(0, 4, 0), rh=(.42, .42, 1.66),
            bl=(.52, .42, .74), ed=(-.4, .8, -.4), rf=(.20, .06, 0, -30), lf=(-.16, .24, .08, 10))),
    (4, P(rp=CROSSED, pel=(0, .22, -.22), hips=(18, 12, 0), chest=(14, 26, -4), head=(0, 4, 0), rh=(.06, .78, 1.12),
          bl=(-.10, .98, .06), ed=(-.6, .1, -.8), rf=(.22, -.18, 0, -38), lf=(-.18, .54, 0, 8))),
    (4.7, P(rp=CROSSED, pel=(-.02, .26, -.28), hips=(34, 14, 0), chest=(54, 34, -8), head=(6, 4, 0), rh=(-.32, .56, .80),
            bl=(-.84, .30, -.38), ed=(-.4, -.6, -.6), rf=(.22, -.34, 0, -42), lf=(-.18, .58, 0, 8))),
    (5.8, P(rp=CROSSED, pel=(-.02, .27, -.29), hips=(40, 14, 0), chest=(70, 36, -9), head=(10, 4, 0), rh=(-.42, .34, .80),
            bl=(-.76, -.54, -.26), ed=(.4, -.7, -.4), rf=(.22, -.36, 0, -42), lf=(-.18, .58, 0, 8))),
    (7.5, P(rp=CROSSED, pel=(-.02, .27, -.28), hips=(41, 14, 0), chest=(72, 36, -9), head=(10, 4, 0), rh=(-.43, .31, .82),
            bl=(-.72, -.60, -.24), ed=(.4, -.7, -.4), rf=(.22, -.36, 0, -42), lf=(-.18, .58, 0, 8))),
    (14, P()),
]

DIAGONAL = [
    # Montante : tres bas a gauche, la lame rase le sol, puis tout le corps se deplie vers le haut a droite.
    (0, P(pel=(-.02, .02, -.24), hips=(34, 12, 0), chest=(66, 36, -8), head=(8, 2, 0), rh=(-.38, .22, .80),
          bl=(-.74, -.58, -.28), ed=(.3, .3, -.9), rf=(.18, .34, 0, -10), lf=(-.22, -.24, 0, 35))),
    (3, P(pel=(-.04, -.02, -.32), hips=(40, 14, 0), chest=(76, 40, -10), head=(8, 0, 0), rh=(-.40, .14, .74),
          bl=(-.70, -.66, -.22), ed=(.3, .3, -.9), rf=(.18, .34, 0, -10), lf=(-.22, -.26, 0, 35))),
    (4.3, P(pel=(0, .10, -.26), hips=(10, 10, 0), chest=(36, 26, -4), head=(0, 0, 0), rh=(-.06, .60, .86),
            bl=(-.50, .74, -.44), ed=(.7, .6, .3), rf=(.18, .42, 0, -10), lf=(-.22, -.28, 0, 35))),
    (5, P(pel=(.02, .18, -.08), hips=(-10, 2, 0), chest=(-4, 4, 4), head=(0, -4, 0), rh=(.26, .72, 1.34),
          bl=(.12, .90, .42), ed=(.6, -.3, .8), rf=(.18, .46, 0, -10), lf=(-.20, -.28, .03, 35))),
    (5.7, P(pel=(.03, .20, .10), hips=(-24, -4, 0), chest=(-42, -12, 8), head=(-4, -8, 0), grip=(.6,), rh=(.54, .30, 1.86),
            bl=(.42, .22, .88), ed=(.3, -.9, .2), lh=(-.30, .30, 1.45), rf=(.18, .46, .04, -10), lf=(-.18, -.22, .12, 35))),
    (6.8, P(pel=(.03, .20, .12), hips=(-30, -6, 0), chest=(-60, -16, 10), head=(-8, -8, 0), grip=(0,), rh=(.52, -.06, 1.94),
            bl=(.36, -.60, .70), ed=(-.1, -.8, -.6), lh=(-.42, .34, 1.36), rf=(.18, .44, .05, -10), lf=(-.18, -.20, .14, 35))),
    (8.5, P(pel=(.03, .20, .02), hips=(-31, -5, 0), chest=(-62, -14, 10), head=(-8, -6, 0), grip=(0,), rh=(.52, -.10, 1.84),
            bl=(.36, -.64, .66), ed=(-.1, -.8, -.6), lh=(-.42, .32, 1.28), rf=(.18, .44, 0, -10), lf=(-.18, -.20, 0, 35))),
    (16, P()),
]

CIRCULAR = [
    # Vrille : il s'enroule a droite, part sur le pied avant, un tour complet lame tendue, coupe a plat au passage.
    (0, P(pel=(.02, .02, -.14), hips=(-34, 6, 0), chest=(-64, 12, 4), head=(-14, 4, 0), grip=(0,), spin=(0, 0), rh=(.62, -.26, 1.34),
          bl=(.44, -.88, .12), ed=(.8, .4, 0), lh=(-.36, .40, 1.20), rf=(.20, .26, 0, -40), lf=(-.18, -.26, 0, 20))),
    (2, P(pel=(.02, .04, -.24), hips=(-42, 8, 0), chest=(-74, 18, 4), head=(-10, 4, 0), grip=(0,), spin=(8, 0), rh=(.58, -.34, 1.18),
          bl=(.36, -.92, .06), ed=(.8, .4, 0), lh=(-.34, .42, 1.12), rf=(.20, .26, 0, -40), lf=(-.18, -.26, 0, 20))),
    (3.6, P(pel=(0, .10, -.06), hips=(-6, 4, 0), chest=(-30, 14, 10), head=(20, 4, 0), grip=(0,), spin=(118, 0), rh=(.76, .10, 1.24),
            bl=(.92, .10, .06), ed=(-.1, 1, 0), lh=(-.60, .06, 1.24), rf=(.10, .10, .08, 0), lf=(-.24, -.30, .28, 10))),
    (5, P(pel=(0, .14, -.08), hips=(2, 6, 0), chest=(-22, 16, 8), head=(16, 4, 0), grip=(0,), spin=(280, 0), rh=(.76, .30, 1.18),
          bl=(.92, .36, .02), ed=(-.4, 1, 0), lh=(-.60, .02, 1.20), rf=(.14, .16, 0, 0), lf=(-.30, -.36, .16, 20))),
    (6, P(pel=(0, .18, -.26), hips=(10, 10, 0), chest=(4, 22, 0), head=(0, 4, 0), grip=(0,), spin=(352, 0), rh=(.30, .74, 1.06),
          bl=(.14, .98, 0), ed=(-1, .1, 0), lh=(-.62, -.10, 1.06), rf=(.20, .40, 0, -8), lf=(-.26, -.44, 0, 45))),
    (6.8, P(pel=(0, .20, -.31), hips=(24, 12, 0), chest=(46, 26, -6), head=(4, 4, 0), grip=(0,), spin=(362, 0), rh=(-.22, .70, .98),
            bl=(-.90, .40, -.04), ed=(-.4, -.9, 0), lh=(-.56, -.24, 1.02), rf=(.20, .44, 0, -8), lf=(-.26, -.48, 0, 45))),
    (8, P(pel=(0, .20, -.32), hips=(30, 12, 0), chest=(64, 28, -8), head=(6, 4, 0), grip=(0,), spin=(360, 0), rh=(-.42, .46, .98),
          bl=(-.86, -.42, -.02), ed=(.4, -.9, 0), lh=(-.52, -.28, 1.0), rf=(.20, .44, 0, -8), lf=(-.26, -.48, 0, 45))),
    (9.5, P(pel=(0, .20, -.30), hips=(30, 12, 0), chest=(65, 28, -8), head=(6, 4, 0), grip=(0,), spin=(360, 0), rh=(-.42, .44, 1.0),
            bl=(-.84, -.46, -.02), ed=(.4, -.9, 0), lh=(-.52, -.26, 1.0), rf=(.20, .44, 0, -8), lf=(-.26, -.48, 0, 45))),
    (16, P(spin=(360, 0))),
]


def leap(at, height=.55, flip=0, spin=0):
    """Fendant saute dont le contact tombe a `at` : ramasse, bond, suspension cambree, chute a deux mains, chiburi."""
    k = lambda dt, **o: (at + dt, P(spin=(spin, o.pop("turn", 0)), **o))
    return [
        k(-6.4, rp=CROSSED, pel=(0, .02, -.34), hips=(12, 16, 0), chest=(22, 40, 0), head=(0, -6, 0), rh=(.18, .72, .56), bl=(.10, .90, -.10),
          ed=(0, -.5, -.9), rf=(.18, .22, 0, -8), lf=(-.20, -.24, 0, 20)),
        k(-5, rp=CROSSED, lift=height * .45, turn=0, pel=(0, .10, .02), hips=(0, 0, 0), chest=(-4, 0, 0), head=(0, 4, 0), rh=(.14, .42, 1.76),
          bl=(.04, .20, .96), ed=(0, 1, -.2), rf=(.16, .08, .02, -5), lf=(-.18, -.26, .02, 15)),
        k(-3.4, rp=CROSSED, lift=height * .95, turn=flip * .28, pel=(0, .14, .04), hips=(-4, -14, 0), chest=(-8, -20, 0), head=(0, 12, 0), rh=(.12, .02, 1.98),
          bl=(.02, -.80, .52), ed=(0, .5, .8), rf=(.18, .16, .36, -5), lf=(-.18, -.42, .24, 10)),
        k(-2, rp=CROSSED, lift=height, turn=flip * .62, pel=(0, .16, .04), hips=(-4, -18, 0), chest=(-8, -26, 0), head=(0, 16, 0), rh=(.12, -.06, 1.96),
          bl=(.02, -.92, .28), ed=(0, .3, .9), rf=(.18, .10, .40, -5), lf=(-.18, -.46, .32, 10)),
        k(-.8, rp=CROSSED, lift=height * .55, turn=flip * .94, pel=(0, .18, .02), hips=(0, 0, 0), chest=(0, 2, 0), head=(0, 10, 0), rh=(.10, .44, 1.90),
          bl=(0, .24, .96), ed=(0, 1, -.2), rf=(.18, .34, .16, -5), lf=(-.18, -.30, .12, 15)),
        k(0, rp=CROSSED, turn=flip, pel=(0, .24, -.26), hips=(8, 18, 0), chest=(6, 40, 0), head=(0, 4, 0), rh=(.08, .86, .98), bl=(0, .96, -.22),
          ed=(0, -.2, -.95), rf=(.20, .56, 0, -8), lf=(-.22, -.40, 0, 35)),
        k(.7, rp=CROSSED, turn=flip, pel=(0, .27, -.35), hips=(10, 22, 0), chest=(8, 52, 0), head=(0, -2, 0), rh=(.04, .84, .66), bl=(-.02, .90, -.40),
          ed=(0, -.4, -.9), rf=(.20, .60, 0, -8), lf=(-.22, -.48, 0, 35)),
        k(3, rp=CROSSED, turn=flip, pel=(0, .27, -.35), hips=(10, 21, 0), chest=(9, 50, 0), head=(0, -4, 0), rh=(.04, .83, .68), bl=(-.02, .90, -.40),
          ed=(0, -.4, -.9), rf=(.20, .60, 0, -8), lf=(-.22, -.48, 0, 35)),
        # Chiburi : il se redresse et chasse le sang d'un revers sec vers le bas a droite.
        k(5.2, turn=flip, pel=(0, .16, -.14), hips=(4, 6, 0), chest=(16, 14, 0), head=(0, 4, 0), grip=(0,), rh=(-.02, .50, 1.22), bl=(-.70, .30, .62),
          ed=(.4, .6, .3), lh=(-.44, .16, 1.0), rf=(.20, .46, 0, -8), lf=(-.22, -.34, 0, 35)),
        k(6.4, turn=flip, pel=(0, .12, -.10), hips=(-10, 2, 0), chest=(-26, 6, 4), head=(0, 4, 0), grip=(0,), rh=(.68, .22, .98), bl=(.62, .52, -.56),
          ed=(.5, -.2, -.7), lh=(-.44, .10, .98), rf=(.20, .40, 0, -8), lf=(-.22, -.30, 0, 35)),
        k(9, turn=flip, pel=(0, .10, -.08), hips=(-10, 2, 0), chest=(-28, 5, 4), head=(0, 4, 0), grip=(0,), rh=(.66, .18, .98), bl=(.58, .56, -.56),
          ed=(.5, -.2, -.7), lh=(-.42, .10, .98), rf=(.20, .36, 0, -8), lf=(-.22, -.28, 0, 35)),
    ]


def part(keys, lo, hi, dt, spin=0):
    out = []
    for t, p in keys:
        if lo - 1e-6 <= t <= hi + 1e-6:
            p = dict(p)
            p["spin"] = (p["spin"][0] + spin, p["spin"][1])
            out.append((t + dt, p))
    return out


CLEAVE = [(0, leap(8)[0][1])] + leap(8) + [(20, P())]
# Assaut : degaine en ruee (5), taille descendante (12), vrille (19), puis bond en salto et fendant (31).
ASSAULT = ([(0, HORIZONTAL[0][1])] + part(HORIZONTAL, 2.4, 5.8, 1) + part(REVERSE, 2.4, 4.7, 8)
           + [(15, dict(CIRCULAR[1][1], spin=(8, 0)))] + part(CIRCULAR, 3.6, 8, 13) + leap(31, .95, 360, 360) + [(45, P(spin=(360, 360)))])
PROJECTION = [(0, DIAGONAL[0][1])] + part(DIAGONAL, 3, 8.5, 2) + [(22, P())]

# creneau du jeu -> (cles, duree du clip, contact) en ticks. Le clip depasse le coup de quatre ticks : fondu de sortie.
STRIKES = {
    "horizontal": (HORIZONTAL, 14, 4), "reverse": (REVERSE, 14, 4), "diagonal": (DIAGONAL, 16, 5),
    "circular": (CIRCULAR, 16, 6), "cleave": (CLEAVE, 20, 8), "assault": (ASSAULT, 45, 5), "projection": (PROJECTION, 22, 7),
}


def preview(folder, names, azimuths=(35, 90), step=None):
    folder.mkdir(parents=True, exist_ok=True)
    for name in names:
        keys, length, contact = STRIKES[name]
        rig = PoseRig(keys, length)
        for w in rig.warnings: print(name, w)
        times, t = [], 0
        while t <= length + 1e-6:
            times.append(t)
            t += step or (.5 if contact - 2 <= t < contact + 2 else 1)
        frames = []
        for t in times:
            world = rig.world(t / 20)
            trail = []
            for k in range(13):
                u = max(0, t - 1.5 + k * .125)
                r, p = rig.world(u / 20)["Tool_R"]
                trail.append([ba.add(p, ba.app(r, (0, .45, 0))), ba.add(p, ba.app(r, (0, 1.15, 0)))])
            frames.append({"joints": world, "trail": trail, "label": "%.1f%s" % (t, " *" if abs(t - contact) < .01 else "")})
        low = min((rig.tip(i / 200)[2], i / 10) for i in range(int(length * 10) + 1))
        print("%-11s pointe la plus basse %.2f au tick %.1f" % (name, *low))
        for az in azimuths:
            data = folder / ("%s_%d.json" % (name, az))
            data.write_text(json.dumps({"frames": frames, "azimuth": az, "cols": 8, "row": 3.4 if name in ("cleave", "assault") else 2.6}))
            done = subprocess.run([BLENDER, "-b", "-P", str(Path(__file__).with_name("preview_blender.py")), "--", str(data),
                                   str(folder / ("%s_%d.png" % (name, az)))], capture_output=True, text=True)
            if "Error" in done.stderr or "Traceback" in done.stdout + done.stderr: print(done.stdout[-800:], done.stderr[-1500:])
            data.unlink()


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--preview", type=Path)
    parser.add_argument("--azimuth", default="35,90")
    parser.add_argument("names", nargs="*")
    args = parser.parse_args()
    names = args.names or list(STRIKES)
    if args.preview:
        preview(args.preview, names, [int(a) for a in args.azimuth.split(",")])
        return
    clips = {}
    for name, (keys, length, contact) in STRIKES.items():
        rig = PoseRig(keys, length)
        clip, _ = ba.convert(rig, contact=contact / 20, snap=1.0, twist=ba.TWIST_STEP, keep_drift=True)
        # Les contacts de l'Assaut suivent ceux du serveur a toute cadence.
        clip["playback_rate"] = ba.RETIMED_RATE if name == "assault" else PLAYBACK_RATE
        clips["animation.combat.sword." + name] = clip
        print("%-11s %4.1f ticks, contact %.3f" % (name, clip["animation_length"] * 20, clip["impact_progress"]))
    rows = ["    %s: %s" % (json.dumps(n), json.dumps(c, separators=(",", ":"))) for n, c in clips.items()]
    OUTPUT.write_text('{\n  "format_version": "1.8.0",\n  "animations": {\n' + ",\n".join(rows) + "\n  }\n}\n", encoding="utf-8")
    print("ecrit", OUTPUT.relative_to(ROOT))


if __name__ == "__main__":
    main()
