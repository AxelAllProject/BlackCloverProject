"""Clips de combat de Yami : une seule source de poses, trois sorties.

    python3 tools/anim/make_yami_clips.py [--check]

  - animations/yami_sukehiro.animation.json : clips GeckoLib, sur le rig de Yami ;
  - animations/yami_player.animation.json   : memes clips pour Player Animator, au format
    « baked » de CombatAnimations (os a plat, impact_progress, prefixe animation.combat.) ;
  - blockbench/yami_sukehiro.bbmodel        : memes clips GeckoLib, pour que la source suive.

Les clips deja presents dans les fichiers sont conserves. Les instants sont en ticks.

Un clip dont les cles valent BLOCKBENCH est anime a la main dans le .bbmodel : son animation
Blockbench fait foi et n'est jamais reecrite ; le script l'echantillonne pour les deux autres sorties.

Reperes. Les directions d'une pose sont (s, u, f) : s vers le cote du sabre, u vers le haut,
f vers l'avant, dans l'espace du personnage (torse non compris). Le rig de Yami porte le sabre
a gauche, le joueur a droite : GeckoLib et Player Animator lisent les fichiers Bedrock en miroir
l'un de l'autre, donc les memes angles servent des deux cotes.
"""
import json
import re
import sys
import uuid
from math import acos, asin, atan2, cos, degrees, pi, radians, sin, sqrt
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ANIMATIONS = ROOT / "src/main/resources/assets/blackclover/animations"
GECKO = ANIMATIONS / "yami_sukehiro.animation.json"
PLAYER = ANIMATIONS / "yami_player.animation.json"
SOURCE = ROOT / "blockbench/yami_sukehiro.bbmodel"
TICK = 0.05
STEP = TICK / 4            # pas d'echantillonnage : un quart de tick, chaque contact tombe sur une cle
ITEM_TILT = radians(10)    # l'objet tenu pointe 10 degres plus bas que l'os weapon au repos


# --- quaternions (w, x, y, z), espace de rendu GeckoLib : +X droite, +Y haut, -Z avant ---------

def qmul(a, b):
    return (a[0] * b[0] - a[1] * b[1] - a[2] * b[2] - a[3] * b[3],
            a[0] * b[1] + a[1] * b[0] + a[2] * b[3] - a[3] * b[2],
            a[0] * b[2] - a[1] * b[3] + a[2] * b[0] + a[3] * b[1],
            a[0] * b[3] + a[1] * b[2] - a[2] * b[1] + a[3] * b[0])


def conj(q):
    return q[0], -q[1], -q[2], -q[3]


def turn(q, v):
    return qmul(qmul(q, (0, *v)), conj(q))[1:]


def axis(i, angle):
    v = [0, 0, 0]
    v[i] = sin(angle / 2)
    return (cos(angle / 2), *v)


def euler(x, y, z):
    """Angles Bedrock en degres, dans l'ordre de GeckoLib : Rz(z) Ry(-y) Rx(-x)."""
    return qmul(qmul(axis(2, radians(z)), axis(1, radians(-y))), axis(0, radians(-x)))


def bedrock(q, near):
    """Angles Bedrock de q, au plus pres des precedents : aucune cle ne fait un tour inutile."""
    w, x, y, z = q
    pitch = atan2(2 * (w * x + y * z), 1 - 2 * (x * x + y * y))
    yaw = asin(max(-1, min(1, 2 * (w * y - z * x))))
    roll = atan2(2 * (w * z + x * y), 1 - 2 * (y * y + z * z))
    best = None
    for p, a, r in ((pitch, yaw, roll), (pitch + pi, pi - yaw, roll + pi)):
        angles = [-degrees(p), -degrees(a), degrees(r)]
        angles = [v + 360 * round((n - v) / 360) for v, n in zip(angles, near)]
        gap = sum(abs(v - n) for v, n in zip(angles, near))
        if best is None or gap < best[0]:
            best = gap, angles
    return best[1]


def slerp(a, b, t):
    d = sum(i * j for i, j in zip(a, b))
    if d < 0:
        b, d = tuple(-i for i in b), -d
    if d > .9995:
        q = tuple(i + (j - i) * t for i, j in zip(a, b))
    else:
        o = acos(d)
        q = tuple((sin((1 - t) * o) * i + sin(t * o) * j) / sin(o) for i, j in zip(a, b))
    n = sqrt(sum(i * i for i in q))
    return tuple(i / n for i in q)


def unit(v):
    n = sqrt(sum(i * i for i in v))
    return tuple(i / n for i in v)


def cross(a, b):
    return a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]


def space(v):
    """(cote du sabre, haut, avant) vers l'espace de rendu."""
    return unit((-v[0], v[1], -v[2]))


def aim(direction):
    """Plus courte rotation du bras pendant vers une direction."""
    down = (0, -1, 0)
    w = 1 + sum(i * j for i, j in zip(down, direction))
    if w < 1e-6:
        return axis(0, pi)
    q = (w, *cross(down, direction))
    n = sqrt(sum(i * i for i in q))
    return tuple(i / n for i in q)


def blade(direction, edge):
    """Orientation de la lame ; au repos elle pointe vers -Z, tranchant vers -Y."""
    z = tuple(-i for i in space(direction))
    e = space(edge)
    d = sum(i * j for i, j in zip(e, z))
    y = tuple(-(i - d * j) for i, j in zip(e, z))
    y = unit(y)
    x = cross(y, z)
    m = ((x[0], y[0], z[0]), (x[1], y[1], z[1]), (x[2], y[2], z[2]))
    t = m[0][0] + m[1][1] + m[2][2]
    if t > 0:
        s = sqrt(t + 1) * 2
        return s / 4, (m[2][1] - m[1][2]) / s, (m[0][2] - m[2][0]) / s, (m[1][0] - m[0][1]) / s
    i = max(range(3), key=lambda k: m[k][k])
    j, k = (i + 1) % 3, (i + 2) % 3
    s = sqrt(1 + m[i][i] - m[j][j] - m[k][k]) * 2
    q = [0, 0, 0, 0]
    q[0] = (m[k][j] - m[j][k]) / s
    q[1 + i] = s / 4
    q[1 + j] = (m[j][i] + m[i][j]) / s
    q[1 + k] = (m[k][i] + m[i][k]) / s
    return tuple(q)


# --- poses ------------------------------------------------------------------------------------

def pose(body=(0, 0, 0), head=(0, 0, 0), arm=(.06, -1, .02), off=(-.06, -1, .02),
         cut=((0, -.3, 1), (0, -1, -.3)), legs=((0, 0), (0, 0)), crouch=0):
    """body : (penche en avant, epaule du sabre en arriere, penche du cote du sabre) en degres.
    head : idem mais dans l'espace du personnage, en plus du regard.
    legs : (avant, ecart) de la jambe cote sabre, puis de l'autre."""
    trunk = euler(body[0], -body[1], body[2])
    back = conj(trunk)
    arm_q = qmul(back, qmul(aim_trunk(trunk, arm), (1, 0, 0, 0)))
    off_q = qmul(back, aim_trunk(trunk, off))
    hand = qmul(trunk, arm_q)
    (sf, so), (of, oo) = legs
    return {"body": trunk, "head": qmul(back, euler(head[0], -head[1], head[2])),
            "arm_right": arm_q, "arm_left": off_q, "weapon": qmul(conj(hand), blade(*cut)),
            "leg_right": euler(-sf, 0, -so), "leg_left": euler(-of, 0, oo), "crouch": crouch}


def aim_trunk(trunk, direction):
    """Vise une direction du personnage en gardant la torsion du torse dans l'epaule."""
    local = turn(conj(trunk), space(direction))
    return qmul(trunk, aim(local))


def lerp_pose(a, b, t):
    def mix(k):
        if k == "crouch":
            return a[k] + (b[k] - a[k]) * t
        if k == "weapon_scale":
            return tuple(i + (j - i) * t for i, j in zip(a[k], b[k]))
        return slerp(a[k], b[k], t)
    return {k: mix(k) for k in a}


EASE = {
    "lin": lambda t: t,
    "out": lambda t: 1 - (1 - t) ** 3,          # part vite, se pose : armement
    "in": lambda t: t ** 3,                     # accelere jusqu'au choc
    "soft": lambda t: t * t * (3 - 2 * t),      # reprise d'appui
}

NEUTRAL = pose()

# Lame tenue derriere la hanche, tranchant vers l'exterieur.
SLASH_BACK = dict(arm=(.72, -.6, -.42), cut=((.3, -.12, -1), (1, 0, .3)))
MOON_HIGH = dict(arm=(-.2, .55, .8), off=(.45, .5, .75), cut=((0, 1, 0), (0, 0, 1)))
MOON_LOW = dict(arm=(-.38, -.28, .9), off=(.45, -.3, .85), cut=((0, 1, .04), (0, -.04, 1)))
# Garde haute a deux mains, lame couchee vers l'arriere.
HIGH = dict(body=(-9, 4, 0), head=(3, 0, 0), arm=(-.3, .9, .28), off=(.38, .87, .3),
            cut=((0, .62, -.78), (0, .78, .62)), legs=((-24, 4), (24, 4)))
# Sabre tendu devant, pointe vers la cible, a mi-hauteur : le debut de la lente montee de l'ultime.
RAISE_MID = dict(body=(-2, 2, 0), head=(2, 0, 0), arm=(-.32, .3, .9), off=(.38, .26, .9),
                 cut=((0, .3, .95), (0, .95, -.3)), legs=((-24, 4), (24, 4)))
# Lame dressee presque verticale au-dessus de la tete, a deux mains : l'aura de l'ultime s'y concentre.
AURA_HOLD = dict(body=(-7, 3, 0), head=(4, 0, 0), arm=(-.28, .93, .22), off=(.36, .9, .24),
                 cut=((0, .93, -.36), (0, .36, .93)), legs=((-24, 4), (24, 4)))
HIGH_BACK = dict(body=(-18, 10, 0), head=(6, 0, 0), arm=(-.22, .95, -.16), off=(.36, .92, -.05),
                 cut=((.08, -.5, -.86), (0, .86, -.5)), legs=((-28, 4), (20, 4)))
CLEAVE = dict(body=(36, -8, 0), head=(12, 0, 0), arm=(-.35, -.72, .6), off=(.34, -.74, .58),
              cut=((0, -.5, .87), (0, -.87, -.5)), legs=((-40, 5), (42, 5)))
CLEAVE_END = dict(body=(39, -9, 0), head=(14, 0, 0), arm=(-.34, -.8, .5), off=(.34, -.82, .48),
                  cut=((0, -.62, .78), (0, -.78, -.62)), legs=((-42, 5), (43, 5)))
DODGE = pose(body=(-6, 72, 10), head=(0, 0, 4), arm=(.35, -.9, -.2), off=(-.25, -.95, .2),
             cut=((.1, -.3, 1), (0, -1, -.3)), legs=((-20, 8), (22, 8)), crouch=.4)
# Ultime : main sur la poignee, sabre au fourreau du cote gauche, lame couchee vers l'arriere (iai).
GRIP = dict(body=(10, -22, -2), head=(6, 18, 0), arm=(-.62, -.62, .48), off=(-.5, -.7, .5),
            cut=((.22, -.28, -.93), (0, -.96, .29)), legs=((-26, 7), (24, 7)), crouch=.6)
# Fin de l'ultime : lame basse le long de la jambe, epaules relachees (« See ya »).
SHEATHE = dict(body=(4, 6, 0), head=(-2, -10, 0), arm=(.25, -.95, .15), off=(-.1, -1, .05),
               cut=((.1, -.98, .15), (0, -.15, -.98)), legs=((-8, 4), (8, 4)))
KI = dict(body=(17, -14, -2), arm=(-.7, -.68, .34), off=(-.5, -.84, -.2),
          cut=((-.1, -.2, 1), (0, -1, -.2)), legs=((-20, 6), (18, 6)))

# Katana hors combat (GUIDE_04, « Katana ») : degainage, repos sur l'epaule, retour en garde.
# Degainage : main du sabre en travers sur la poignee, lame rangee le long de la hanche opposee,
# pointe vers l'arriere, tranchant en haut ; l'autre main tient l'entree du fourreau.
IAI = dict(body=(16, -18, 0), head=(4, 0, 0), arm=(-.45, -.8, .4), off=(.1, -.9, .4),
           cut=((-.35, -.3, -.88), (0, 1, 0)), legs=((-24, 6), (26, 6)), crouch=.5)
IAI_LOAD = {**IAI, "body": (20, -22, 0), "head": (6, 0, 0), "crouch": .8}
IAI_PULL = {**IAI_LOAD, "body": (17, -12, 0), "arm": (-.3, -.6, .75), "off": (.05, -.85, .2),
            "cut": ((-.3, -.22, -.93), (0, 1, 0))}
# L'eclair balaie tout l'avant vers le cote du sabre ; le fourreau part en arriere avec l'autre main.
IAI_CUT = dict(body=(10, 40, 0), head=(2, 0, 0), arm=(.85, -.05, .5), off=(-.3, -.8, -.5),
               cut=((.9, 0, .4), (.4, 0, -.9)), legs=((-40, 5), (38, 5)), crouch=.5)
ZANSHIN = {**IAI_CUT, "body": (9, 48, 0), "arm": (.9, .05, .3), "cut": ((.95, .05, -.25), (.25, 0, .95))}
CHIBURI = {**IAI_CUT, "body": (14, 30, 0), "arm": (.7, -.6, .35), "cut": ((.6, -.7, .35), (0, -.45, -.9)),
           "off": (-.2, -.9, -.1), "crouch": .3}
# Repos : bras leve devant, lame couchee sur l'epaule du sabre, pointe vers l'arriere et un peu basse,
# tranchant en haut ; l'autre main sur la hanche, le corps se laisse aller en arriere.
RELAX = dict(body=(2, 10, 0), arm=(.1, -1, .1), cut=((.15, -.95, .25), (0, .26, .97)), legs=((-8, 4), (6, 4)))
SWING = dict(body=(0, 20, -4), head=(-2, 0, 0), arm=(.7, .3, .5), cut=((.15, .98, .1), (0, -.1, .99)),
             legs=((-8, 4), (6, 4)))
SHOULDER = dict(body=(-4, 12, 2), head=(-4, 0, 0), arm=(.1, .45, .88), off=(-.55, -.8, -.1),
                cut=((.06, -.12, -.99), (0, .99, -.12)), legs=((-6, 4), (4, 6)))
SHOULDER_UP = {**SHOULDER, "arm": (.1, .5, .86), "cut": ((.06, -.18, -.98), (0, .98, -.18))}
BREATHE = {**SHOULDER, "body": (-6, 12, 2), "head": (-6, 0, 0), "arm": (.1, .43, .89)}
LIFT = dict(body=(4, 20, 0), arm=(.4, .8, .45), cut=((.3, .6, -.75), (0, .78, .62)), legs=((-14, 5), (12, 5)))


def breathe(base, start, end, every):
    """Respiration lente du torse, sabre leve : il se gonfle et se tasse, l'aura monte ; aucun hasard."""
    keys, t, up = [], start, True
    while t < end - 1e-6:
        k = 2.2 if up else -.6
        keys.append((t, pose(**{**base, "body": (base["body"][0] - k, base["body"][1], base["body"][2]),
                                "head": (base["head"][0] - k * .6, base["head"][1], base["head"][2])}), "soft"))
        up, t = not up, t + every
    return keys


def tremble(base, ticks, amplitude, start, every):
    """Tremblement bref du torse et de la lame, d'amplitude croissante ; aucun hasard."""
    keys = []
    sign, t = 1, start
    while t < ticks - 1e-6:
        k = amplitude((t - start) / (ticks - start)) * sign
        keys.append((t, pose(**{**base, "body": (base["body"][0] + k * .5, base["body"][1] + k, base["body"][2]),
                                "cut": ((base["cut"][0][0] + k * .02, base["cut"][0][1] + abs(k) * .008,
                                         base["cut"][0][2]), base["cut"][1])}), "lin"))
        sign, t = -sign, t + every
    return keys


# Temps de l'ultime, recopies de magic/dark/DimensionTimeline.java : les garder egaux.
D_RAISE, D_GATHER, D_SILENCE, D_SLASH, D_IMPACT, D_RELEASE = 34, 62, 100, 112, 148, 206

# nom -> (duree en ticks, tick de repere, boucle, cles (tick, pose, courbe d'arrivee))
# Cles d'un clip anime a la main dans le .bbmodel (voir from_blockbench).
BLOCKBENCH = "blockbench"
# Clips propres au rig de Yami : pas de version Player Animator.
GECKO_ONLY = set()
# Combo au clic, Assaut et Projection au katana : animes dans Blockbench sur le rig de Yami, ils deviennent aussi les
# clips d'epee de tous les personnages (animation.combat.sword.<coup>, GUIDE_04). Le fichier joueur est lu apres
# combat_commandes, il le remplace donc. Leur rythme est deja dans les cles : courbe de temps lineaire.
SHARED_SWORD = {"katana_horizontal", "katana_reverse", "katana_diagonal", "katana_circular", "katana_cleave",
                "katana_assault", "katana_projection"}

CLIPS = {
    "dark_cloaked_slash": (14, 5, False, [
        (0, NEUTRAL, "lin"),
        (1.5, pose(body=(14, 44, 6), head=(2, 0, 0), off=(-.3, -.35, .9), legs=((-26, 4), (24, 3)), **SLASH_BACK), "out"),
        (4, pose(body=(16, 50, 8), head=(2, 0, 0), off=(-.25, -.4, .9), legs=((-30, 4), (36, 3)), **SLASH_BACK), "lin"),
        (4.5, pose(body=(18, 18, 4), head=(2, 0, 0), off=(-.6, -.6, .3), arm=(.95, -.28, .12),
                   cut=((.95, -.04, .25), (-.25, 0, .95)), legs=((-34, 4), (36, 3))), "in"),
        (5, pose(body=(21, -18, 0), head=(3, 0, 0), off=(-.75, -.6, -.2), arm=(.25, -.14, .95),
                 cut=((.1, 0, 1), (-1, 0, .1)), legs=((-38, 4), (36, 3))), "lin"),
        (6, pose(body=(20, -48, -6), head=(3, 0, 0), off=(-.7, -.6, -.5), arm=(-.62, -.2, .7),
                 cut=((-1, -.04, .12), (-.12, 0, -1)), legs=((-39, 4), (37, 3))), "out"),
        (8, pose(body=(19, -56, -8), head=(3, 0, 0), off=(-.66, -.66, -.5), arm=(-.75, -.26, .58),
                 cut=((-.92, -.1, -.35), (.35, 0, -.92)), legs=((-38, 4), (36, 3))), "out"),
        (14, NEUTRAL, "soft"),
    ]),
    # Death Thrust (ep. 166) : estoc du cote du sabre, anime a la main dans Blockbench (voir BLOCKBENCH).
    "death_thrust": (22, 9, False, BLOCKBENCH),
    # Enchainement au katana du rendu de Yami : un clip par etape du combo d'epee (CombatStyle.SWORD), meme duree
    # et meme tick de contact que la technique. Animes dans Blockbench, lus par YamiKatanaClips.
    "katana_horizontal": (10, 4, False, BLOCKBENCH),
    "katana_reverse": (10, 4, False, BLOCKBENCH),
    "katana_diagonal": (12, 5, False, BLOCKBENCH),
    "katana_circular": (12, 6, False, BLOCKBENCH),
    "katana_cleave": (16, 8, False, BLOCKBENCH),
    # Assaut (X) et Projection (W) du GUIDE_04, memes durees et premiers contacts que CombatAction.
    "katana_assault": (41, 5, False, BLOCKBENCH),
    "katana_projection": (18, 7, False, BLOCKBENCH),
    "ki_perception": (12, 4, False, [
        (0, NEUTRAL, "lin"),
        (4, pose(**KI), "out"),
        (9, pose(**{**KI, "body": (18, -15, -2)}), "lin"),
        (12, NEUTRAL, "soft"),
    ]),
    "ki_perception_dodge": (8, 2, False, [
        (0, NEUTRAL, "lin"), (2, DODGE, "out"), (5, DODGE, "lin"), (8, NEUTRAL, "soft"),
    ]),
    # Les ticks 0 a 2 sont ceux de l'esquive : on peut passer de l'un a l'autre sans saut.
    "ki_perception_riposte": (10, 4, False, [
        (0, NEUTRAL, "lin"), (2, DODGE, "out"),
        (3, pose(body=(4, 56, 8), head=(0, 0, 0), arm=(.75, .45, -.3), off=(-.4, -.75, .4),
                 cut=((.5, .7, -.3), (-.2, .4, .9)), legs=((-26, 5), (28, 5))), "out"),
        (4, pose(body=(18, -20, -2), head=(2, 0, 0), arm=(-.05, -.12, 1), off=(-.65, -.6, -.3),
                 cut=((-.12, .05, 1), (-.75, -.65, 0)), legs=((-32, 4), (34, 4))), "in"),
        (5.5, pose(body=(22, -46, -6), head=(2, 0, 0), arm=(-.6, -.55, .6), off=(-.65, -.65, -.4),
                   cut=((-.8, -.5, .35), (-.5, -.3, -.8)), legs=((-33, 4), (34, 4))), "out"),
        (10, NEUTRAL, "soft"),
    ]),
    "black_hole": (18, 8, False, [
        (0, NEUTRAL, "lin"),
        (4, pose(body=(4, -34, 0), head=(0, 0, 0), arm=(.5, -.85, .15), off=(-.6, -.5, -.6),
                 cut=((.45, -.35, .8), (.2, -.9, -.35)), legs=((-18, 5), (14, 5))), "out"),
        (6, pose(body=(5, -38, 0), head=(0, 0, 0), arm=(.5, -.86, .1), off=(-.55, -.4, -.7),
                 cut=((.45, -.35, .8), (.2, -.9, -.35)), legs=((-20, 5), (16, 5))), "lin"),
        (8, pose(body=(15, 40, 4), head=(2, 0, 0), arm=(.45, -.86, -.3), off=(.12, .06, 1),
                 cut=((.3, -.35, -.9), (.6, -.75, .3)), legs=((-30, 5), (30, 5))), "in"),
        (10, pose(body=(17, 44, 4), head=(3, 0, 0), arm=(.45, -.86, -.32), off=(.14, .04, 1),
                  cut=((.3, -.35, -.9), (.6, -.75, .3)), legs=((-31, 5), (31, 5))), "lin"),
        (11.5, pose(body=(11, 18, 2), head=(3, 0, 0), arm=(.42, -.9, -.15), off=(.25, -.45, .85),
                    cut=((.3, -.45, -.8), (.6, -.75, .3)), legs=((-28, 5), (28, 5))), "out"),
        (18, NEUTRAL, "soft"),
    ]),
    "black_moon": (28, 16, False, [
        (0, NEUTRAL, "lin"),
        (5, pose(body=(-10, 0, 0), head=(-8, 0, 0), legs=((-10, 6), (8, 6)), **MOON_HIGH), "out"),
        (8, pose(body=(-11, 0, 0), head=(-9, 0, 0), legs=((-10, 6), (8, 6)), **MOON_HIGH), "lin"),
        (15, pose(body=(5, 0, 0), head=(0, 0, 0), legs=((-20, 8), (22, 8)),
                  **{**MOON_LOW, "arm": (-.36, -.08, .95), "off": (.43, -.1, .9)}), "soft"),
        (16, pose(body=(13, 0, 0), head=(4, 0, 0), legs=((-27, 9), (27, 9)), **MOON_LOW), "in"),
        (19, pose(body=(13, 0, 0), head=(4, 0, 0), legs=((-27, 9), (27, 9)), **MOON_LOW), "lin"),
        (23, pose(body=(6, 10, 2), head=(0, 0, 0), arm=(.4, -.9, .1), off=(-.25, -.95, .1),
                  cut=((.3, -.4, .85), (.2, -.9, -.4)), legs=((-16, 6), (14, 6))), "soft"),
        (28, NEUTRAL, "soft"),
    ]),
    "dimension_slash_charge": (40, 20, "hold_on_last_frame", [
        (0, NEUTRAL, "lin"),
        (7, pose(**HIGH), "out"),
        *tremble(HIGH, 40, lambda p: .4 + 1.6 * p, 9, 1),
        (40, pose(**HIGH), "lin"),
    ]),
    "dimension_slash_hold": (8, 4, True, [
        (0, pose(**HIGH), "lin"), *tremble(HIGH, 8, lambda p: 2, 1, 1), (8, pose(**HIGH), "lin"),
    ]),
    # Cinematique de l'ultime, calee sur DimensionTimeline (constantes D_* plus haut). Le clip enchaine sur la
    # derniere image de la charge (HIGH). Le sabre se leve lentement, l'aura monte longtemps, puis le coup tombe.
    "dimension_slash_ultimate": (D_RELEASE, D_SLASH, False, [
        (0, pose(**HIGH), "lin"),
        (8, pose(**GRIP), "soft"),
        *[(t, pose(**{**GRIP, "body": (GRIP["body"][0] + (1.2 if i % 2 else 0), GRIP["body"][1], GRIP["body"][2])}), "soft")
          for i, t in enumerate(range(14, D_RAISE, 6))],
        (D_RAISE, pose(**GRIP), "lin"),
        # Le sabre sort lentement devant lui, pointe vers la cible, puis monte au-dessus de la tete.
        (D_RAISE + 12, pose(**RAISE_MID), "soft"),
        (D_RAISE + 24, pose(**HIGH), "soft"),
        (D_GATHER, pose(**AURA_HOLD), "soft"),
        # L'aura monte, lame dressee au-dessus de la tete, bien visible : le torse respire lentement, puis
        # tremble de plus en plus vite jusqu'au silence. L'armement en arriere ne vient qu'au dernier moment.
        *breathe(AURA_HOLD, D_GATHER + 4, D_SILENCE - 8, 8),
        *tremble(AURA_HOLD, D_SLASH - 8, lambda p: .3 + 1.9 * p, D_SILENCE - 8, 1),
        (D_SLASH - 8, pose(**AURA_HOLD), "lin"),
        (D_SLASH - 6, pose(**HIGH_BACK), "out"),
        (D_SLASH - 4, pose(**{**HIGH_BACK, "body": (-21, 11, 0)}), "lin"),
        (D_SLASH - 2.5, pose(**{**HIGH, "body": (-8, 6, 0), "legs": ((-30, 4), (34, 4))}), "in"),
        (D_SLASH - 1.2, pose(body=(14, 0, 0), head=(6, 0, 0), arm=(-.36, .5, .8), off=(.4, .46, .8),
                             cut=((0, .85, .5), (0, -.5, .85)), legs=((-34, 5), (40, 4))), "lin"),
        (D_SLASH, pose(**CLEAVE), "lin"),
        (D_SLASH + 3, pose(**CLEAVE_END), "out"),
        (D_IMPACT + 14, pose(**{**CLEAVE_END, "body": (37, -8, 0)}), "lin"),
        (D_IMPACT + 30, pose(**SHEATHE), "soft"),
        (D_RELEASE, NEUTRAL, "soft"),
    ]),
    "dimension_slash": (26, 10, False, [
        (0, pose(**HIGH), "lin"),
        (4.5, pose(**HIGH_BACK), "out"),
        (8.5, pose(**{**HIGH_BACK, "body": (-20, 11, 0)}), "lin"),
        (9, pose(**{**HIGH, "body": (-8, 6, 0), "legs": ((-30, 4), (34, 4))}), "in"),
        (9.5, pose(body=(14, 0, 0), head=(6, 0, 0), arm=(-.36, .5, .8), off=(.4, .46, .8),
                   cut=((0, .85, .5), (0, -.5, .85)), legs=((-34, 5), (40, 4))), "lin"),
        (10, pose(**CLEAVE), "lin"),
        (11, pose(**CLEAVE_END), "out"),
        (16, pose(**CLEAVE_END), "lin"),
        (20, pose(body=(16, 8, 2), head=(4, 0, 0), arm=(.3, -.9, .3), off=(-.1, -.95, .25),
                  cut=((.2, -.5, .85), (0, -.85, -.5)), legs=((-26, 5), (26, 5))), "soft"),
        (26, NEUTRAL, "soft"),
    ]),
    # Tick de repere : l'eclair du degainage, la lame posee sur l'epaule, l'arrivee en garde.
    "katana_draw": (14, 5, False, [
        (0, pose(**IAI), "lin"),
        (3, pose(**IAI_LOAD), "soft"),
        (4, pose(**IAI_PULL), "in"),
        (5, pose(**IAI_CUT), "in"),
        (7, pose(**ZANSHIN), "out"),
        (9, pose(**{**ZANSHIN, "body": (9, 46, 0)}), "lin"),
        (10, pose(**CHIBURI), "in"),
        (11, pose(**{**CHIBURI, "arm": (.7, -.62, .33)}), "lin"),
        (14, NEUTRAL, "soft"),
    ]),
    "katana_shoulder": (12, 8, False, [
        (0, NEUTRAL, "lin"),
        (3, pose(**RELAX), "soft"),
        (6, pose(**SWING), "out"),
        (8, pose(**SHOULDER), "in"),
        (9, pose(**SHOULDER_UP), "out"),
        (12, pose(**SHOULDER), "soft"),
    ]),
    "katana_shoulder_idle": (24, 12, True, [
        (0, pose(**SHOULDER), "lin"), (12, pose(**BREATHE), "soft"), (24, pose(**SHOULDER), "soft"),
    ]),
    "katana_ready": (8, 4, False, [
        (0, pose(**SHOULDER), "lin"),
        (2, pose(**LIFT), "out"),
        (4, NEUTRAL, "in"),
        (8, NEUTRAL, "lin"),
    ]),
}


# --- clips animes dans Blockbench ----------------------------------------------------------------

def spline(points, t):
    """THREE.SplineCurve.getPoint(t).y : Catmull-Rom uniforme, comme Blockbench."""
    p = (len(points) - 1) * t
    i = min(int(p), len(points) - 2)
    w = p - i
    p0, p1 = points[max(i - 1, 0)], points[i]
    p2, p3 = points[min(i + 1, len(points) - 1)], points[min(i + 2, len(points) - 1)]
    v0, v1 = (p2 - p0) * .5, (p3 - p1) * .5
    return (2 * p1 - 2 * p2 + v0 + v1) * w ** 3 + (-3 * p1 + 3 * p2 - 2 * v0 - v1) * w ** 2 + v0 * w + p1


def channel_at(frames, time):
    """Valeur d'un canal Blockbench a un instant, selon les regles de BoneAnimator.interpolate."""
    if not frames:
        return [0.0, 0.0, 0.0]
    frames = sorted(frames, key=lambda f: f["time"])
    value = lambda f: [float(f["data_points"][0][a] or 0) for a in "xyz"]
    before = [f for f in frames if f["time"] < time]
    after = [f for f in frames if f["time"] >= time]
    before, after = before[-1] if before else None, after[0] if after else None
    if before and abs(before["time"] - time) < 1 / 1200:
        return value(before)
    if after and abs(after["time"] - time) < 1 / 1200 or not before:
        return value(after)
    if not after or before["interpolation"] == "step":
        return value(before)
    t = (time - before["time"]) / (after["time"] - before["time"])
    kinds = before["interpolation"], after["interpolation"]
    if kinds[0] == "linear" and kinds[1] in ("linear", "step"):
        return [a + (b - a) * t for a, b in zip(value(before), value(after))]
    if "catmullrom" not in kinds:
        raise ValueError("interpolation Blockbench non geree : %s" % (kinds,))
    i = frames.index(before)
    chain = ([frames[i - 1]] if i > 0 else []) + [before, after] + ([frames[i + 2]] if i + 2 < len(frames) else [])
    u = (t + (1 if i > 0 else 0)) / (len(chain) - 1)
    return [spline([value(f)[a] for f in chain], u) for a in range(3)]


def from_blockbench(name, ticks):
    """Cles d'un clip anime dans le .bbmodel, un quart de tick a la fois. Les rotations Blockbench
    inversent X et Y des angles Bedrock ; la hauteur de la racine devient l'accroupissement."""
    source = json.loads(SOURCE.read_text(encoding="utf-8"))
    clip = next(a for a in source["animations"] if a["name"] == "animation." + name)
    tracks = {}
    for animator in clip["animators"].values():
        for f in animator.get("keyframes", []):
            tracks.setdefault((animator["name"], f["channel"]), []).append(f)
    keys = []
    for n in range(int(round(ticks * TICK / STEP)) + 1):
        tick = n * STEP / TICK
        p = {}
        for b in ROTATIONS + tuple(e for e in EXTRAS if (e, "rotation") in tracks):
            x, y, z = channel_at(tracks.get((b, "rotation")), tick * TICK)
            p[b] = euler(-x, -y, z)
        p["crouch"] = 0
        p["crouch"] = drop(p, YAMI) - channel_at(tracks.get(("root", "position")), tick * TICK)[1]
        if ("weapon", "scale") in tracks:
            # Lame etiree des coupes (image etiree des animes) : echelle de l'os weapon, rendu de Yami seulement.
            p["weapon_scale"] = tuple(channel_at(tracks[("weapon", "scale")], tick * TICK))
        keys.append((tick, p, "lin"))
    return keys


def sample(keys, tick):
    for (t0, a, _), (t1, b, curve) in zip(keys, keys[1:]):
        if tick <= t1 + 1e-9:
            return lerp_pose(a, b, EASE[curve](max(0, (tick - t0) / (t1 - t0))))
    return keys[-1][1]


# --- rigs, en pixels, espace de rendu ---------------------------------------------------------

YAMI = dict(waist=(0, 13, 0), arm_right=(-5, 23, 0), arm_left=(5, 23, 0), head=(0, 24, 0), leg=13)
# Bras du sabre a gauche aussi : c'est le miroir du joueur (voir l'en-tete).
STEVE = dict(waist=(0, 12, 0), arm_right=(-5, 22, 0), arm_left=(5, 22, 0), head=(0, 24, 0), leg=12)


def drop(p, rig):
    """Abaisse la racine pour que le pied le plus bas touche le sol. Jamais d'horizontale."""
    return rig["leg"] * (max(-turn(p[k], (0, -1, 0))[1] for k in ("leg_right", "leg_left")) - 1) - p["crouch"]


def joint(p, rig, name):
    w = rig["waist"]
    off = turn(p["body"], tuple(a - b for a, b in zip(rig[name], w)))
    return tuple(a + b for a, b in zip(w, off))


ROTATIONS = ("body", "head", "arm_right", "arm_left", "leg_right", "leg_left", "weapon")
# Coudes du modele de Yami (os forearm_*, pivot 5,5 pixels sous l'epaule) : seuls les clips animes dans Blockbench
# les plient. Le joueur n'a pas de coude : straighten() tend son bras vers la main de Yami.
ELBOWS = ("forearm_right", "forearm_left")
# Os facultatifs des clips Blockbench : coudes et rotation de la racine (tour complet du katana_circular).
EXTRAS = ELBOWS + ("root",)
ARM_REST = {"arm_right": ((-2, -11.3, -.6), (-2, -5.5, 0), (0, -5.8, -.6)),
            "arm_left": ((2, -11.3, 0), (2, -5.5, 0), (0, -5.8, 0))}  # epaule-main, epaule-coude, coude-main


def between(a, b):
    """Plus courte rotation de la direction a vers la direction b."""
    a, b = unit(a), unit(b)
    q = (1 + sum(i * j for i, j in zip(a, b)), *cross(a, b))
    if q[0] < 1e-6:
        return axis(0, pi)
    n = sqrt(sum(i * i for i in q))
    return tuple(i / n for i in q)


def straighten(p):
    """Bras rigide equivalent a un bras plie : il vise la main, l'arme garde son orientation absolue."""
    p = dict(p)
    for arm, fore in (("arm_right", "forearm_right"), ("arm_left", "forearm_left")):
        if fore not in p:
            continue
        rest, elbow, hand = ARM_REST[arm]
        forearm = p.pop(fore)
        bent = qmul(p[arm], forearm)
        target = turn(p[arm], tuple(e + h for e, h in zip(elbow, turn(forearm, hand))))
        straight = qmul(between(turn(p[arm], rest), target), p[arm])
        if arm == "arm_right":
            p["weapon"] = qmul(conj(straight), qmul(bent, p["weapon"]))
        p[arm] = straight
    return p


def simplify(track, tolerance, pinned):
    """Retire les cles que l'interpolation lineaire rend inutiles, sauf celle du contact."""
    items = list(track.items())
    keep, start = [0], 0
    while start < len(items) - 1:
        end = start + 1
        while end + 1 < len(items) and items[end][0] != pinned:
            t0, a = items[start]
            t1, b = items[end + 1]
            if any(abs(a[i] + (b[i] - a[i]) * (t - t0) / (t1 - t0) - v[i]) > tolerance
                   for t, v in items[start + 1:end + 1] for i in range(3)):
                break
            end += 1
        keep.append(end)
        start = end
    return {items[i][0]: items[i][1] for i in keep}


def bake(keys, ticks, flat, mark):
    tracks = {"root": {"position": {}}}
    bones = ROTATIONS + (() if flat else tuple(e for e in EXTRAS if e in keys[0][1]))
    for b in bones:
        tracks.setdefault(b, {})["rotation"] = {}
        if flat and b != "weapon":
            tracks[b]["position"] = {}
    scaled = not flat and "weapon_scale" in keys[0][1]
    if scaled:
        tracks["weapon"]["scale"] = {}
    previous = {b: [0, 0, 0] for b in bones}
    for n in range(int(round(ticks * TICK / STEP)) + 1):
        tick = n * STEP / TICK
        time = round(n * STEP, 4)
        p = sample(keys, tick)
        if flat:
            p = straighten(p)
        rig = STEVE if flat else YAMI
        down = drop(p, rig)
        tracks["root"]["position"][time] = [0, down, 0]
        if scaled:
            tracks["weapon"]["scale"][time] = list(p["weapon_scale"])
        for b in bones:
            q = p[b]
            if flat and b in ("head", "arm_right", "arm_left"):
                q = qmul(p["body"], q)
            if flat and b == "weapon":
                q = qmul(q, axis(0, ITEM_TILT))
            previous[b] = bedrock(q, previous[b])
            tracks[b]["rotation"][time] = previous[b]
            if flat and b != "weapon":
                rest = rig["head"] if b == "body" else rig.get(b)
                moved = rest and joint(p, rig, "head" if b == "body" else b)
                d = [m - r for m, r in zip(moved, rest)] if rest else [0, 0, 0]
                tracks[b]["position"][time] = [-d[0], d[1] + down, d[2]]
    bones = {}
    for b, channels in tracks.items():
        bones[b] = {}
        for name, track in channels.items():
            kept = simplify(track, .05 if name == "rotation" else .002 if name == "scale" else .01, round(mark * TICK, 3))
            bones[b][name] = {"%.4f" % t: [round(x, 3) + 0.0 for x in v] for t, v in kept.items()}
    return bones


def build(flat):
    clips = {}
    for name, (ticks, mark, loop, keys) in CLIPS.items():
        if flat and name in GECKO_ONLY:
            continue
        clip = {}
        if loop:
            clip["loop"] = loop
        clip["animation_length"] = round(ticks * TICK, 3)
        if flat:
            clip["impact_progress"] = round(mark / ticks, 6)
        if keys == BLOCKBENCH:
            keys = from_blockbench(name, ticks)
        clip["bones"] = bake(keys, ticks, flat, mark)
        if flat and name in SHARED_SWORD:
            clip["time_snap"] = 1
            clips["animation.combat.sword." + name.removeprefix("katana_")] = clip
            continue
        clips[("animation.combat.dark." if flat else "animation.") + name] = clip
    return clips


def dump(data):
    """Une cle d'animation par ligne."""
    text = json.dumps(data, indent=2, ensure_ascii=False)
    return re.sub(r"\[\s+(-?[\d.e+-]+),\s+(-?[\d.e+-]+),\s+(-?[\d.e+-]+)\s+\]", r"[\1, \2, \3]", text) + "\n"


def blockbench(clips, source):
    ids = {g["name"]: g["uuid"] for g in source["groups"]}
    stable = lambda *parts: str(uuid.uuid5(uuid.NAMESPACE_URL, "blackclover/yami/" + "/".join(map(str, parts))))
    authored = {"animation." + n for n, c in CLIPS.items() if c[3] == BLOCKBENCH}
    kept = [a for a in source["animations"] if a["name"] not in clips or a["name"] in authored]
    for name, clip in clips.items():
        if name in authored:
            continue
        loop = clip.get("loop")
        animators = {}
        for bone, channels in clip["bones"].items():
            frames = []
            for channel, track in channels.items():
                for t, (x, y, z) in track.items():
                    # Blockbench inverse X et Y des rotations Bedrock, et X des positions.
                    v = (-x, -y, z) if channel == "rotation" else (-x, y, z)
                    frames.append({"channel": channel, "data_points": [dict(zip("xyz", ("%g" % (i + 0.0) for i in v)))],
                                   "uuid": stable(name, bone, channel, t), "time": float(t), "color": -1,
                                   "interpolation": "linear"})
            animators[ids[bone]] = {"name": bone, "type": "bone", "rotation_global": False,
                                    "quaternion_interpolation": False, "keyframes": frames}
        kept.append({"uuid": stable(name), "name": name,
                     "loop": "loop" if loop is True else "hold" if loop else "once", "override": False,
                     "length": clip["animation_length"], "snapping": 80, "selected": False, "saved": False,
                     "path": "", "scope": 0, "anim_time_update": "", "blend_weight": "", "start_delay": "",
                     "loop_delay": "", "animators": animators})
    source["animations"] = kept
    return json.dumps(source, separators=(",", ":"), ensure_ascii=False)


def only():
    """--only a,b : ne regenere que ces clips ; tous les autres restent octet pour octet."""
    for i, arg in enumerate(sys.argv):
        if arg == "--only" and i + 1 < len(sys.argv):
            return set(sys.argv[i + 1].split(","))
    return None


def merged_player(chosen):
    clips = build(True)
    if not chosen:
        return clips
    current = json.loads(PLAYER.read_text(encoding="utf-8"))["animations"]
    return {**{n: c for n, c in current.items() if n not in clips}, **clips}


def main():
    chosen = only()
    if chosen:
        global CLIPS
        CLIPS = {n: c for n, c in CLIPS.items() if n in chosen}
    gecko = build(False)
    current = json.loads(GECKO.read_text(encoding="utf-8"))
    for name in [n for n in gecko if n in current["animations"]]:
        del current["animations"][name]
    # Les clips d'origine restent octet pour octet : on insere apres le dernier.
    legacy = {n: c for n, c in current["animations"].items()}
    original = json.dumps({"format_version": current["format_version"], "animations": legacy}, indent=2)
    added = dump({"format_version": "", "animations": gecko})
    inner = added[added.index('"animations": {') + len('"animations": {'):].rsplit("}\n}", 1)[0].rstrip()
    head = original.rsplit("\n  }\n}", 1)[0]
    outputs = {
        GECKO: head + "," + inner + "\n  }\n}",
        PLAYER: dump({"format_version": "1.8.0", "animations": merged_player(chosen)}),
        SOURCE: blockbench(gecko, json.loads(SOURCE.read_text(encoding="utf-8"))),
    }
    stale = []
    for path, text in outputs.items():
        if not path.exists() or path.read_text(encoding="utf-8") != text:
            stale.append(path)
            if "--check" not in sys.argv:
                path.write_text(text, encoding="utf-8")
    print("a regenerer :" if "--check" in sys.argv else "ecrits :", [p.name for p in stale] or "aucun")
    return 1 if stale and "--check" in sys.argv else 0


if __name__ == "__main__":
    sys.exit(main())
