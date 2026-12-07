"""Poses de depart de l'enchainement au katana de Yami, ecrites dans blockbench/yami_sukehiro.bbmodel.

    python3 tools/anim/yami_katana_poses.py [--force] [--json <dossier>] [nom ...]

Une fois ecrits, les clips katana_* appartiennent a Blockbench : on les retouche a la main, puis
tools/anim/make_yami_clips.py les exporte (marqueur BLOCKBENCH). Ce script refuse donc de remplacer
un clip deja present sans --force : relance-le seulement pour repartir des poses ci-dessous.
--json ecrit aussi, par clip, le fichier lu par l'outil de previsualisation Blockbench (risky_eval).

Chaque cle donne la main du sabre et la direction de la lame dans le repere de la racine (+X a droite
du personnage, +Y en haut, -Z devant) ; un petit solveur en deduit epaule, coude et poignet, et le
tranchant suit le mouvement de la lame. Les rotations sont celles de Blockbench : M = Rz Ry Rx, en
degres, appliquees telles quelles. Instants en ticks (20 par seconde).

Reperes du rig : l'os leg_left est du cote +X, c'est la jambe droite du personnage (rleg ci-dessous).
"""
import json
import sys
import uuid
from math import asin, atan2, cos, degrees, pi, radians, sin, sqrt
from pathlib import Path

BODY = (0.0, 13.0, 0.0)
SHOULDER = (5.0, 23.0, 0.0)
U = (2.0, -5.5, 0.0)            # epaule -> coude, repere du bras
V = (0.0, -5.8, -0.6)           # coude -> poignet (pivot weapon), repere de l'avant-bras
BLADE = (0.0, 2.42, -25.6)      # pivot weapon -> pointe, repere de l'arme
EDGE0 = (0.0, -1.0, 0.0)        # tranchant au repos


def add(a, b): return tuple(x + y for x, y in zip(a, b))
def sub(a, b): return tuple(x - y for x, y in zip(a, b))
def mul(a, s): return tuple(x * s for x in a)
def dot(a, b): return sum(x * y for x, y in zip(a, b))
def cross(a, b): return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
def norm(a): return sqrt(dot(a, a))
def unit(a):
    n = norm(a)
    return mul(a, 1 / n) if n > 1e-9 else a


def mat(rx, ry, rz):
    """Rz Ry Rx, degres."""
    x, y, z = radians(rx), radians(ry), radians(rz)
    cx, sx, cy, sy, cz, sz = cos(x), sin(x), cos(y), sin(y), cos(z), sin(z)
    X = ((1, 0, 0), (0, cx, -sx), (0, sx, cx))
    Y = ((cy, 0, sy), (0, 1, 0), (-sy, 0, cy))
    Z = ((cz, -sz, 0), (sz, cz, 0), (0, 0, 1))
    return mm(Z, mm(Y, X))


def mm(a, b): return tuple(tuple(sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)) for i in range(3))
def mv(a, v): return tuple(sum(a[i][k] * v[k] for k in range(3)) for i in range(3))
def tr(a): return tuple(tuple(a[j][i] for j in range(3)) for i in range(3))


def basis(a, b):
    """Base orthonormee (colonnes) : premier axe a, second dans le plan (a, b)."""
    e1 = unit(a)
    e2 = unit(sub(b, mul(e1, dot(b, e1))))
    e3 = cross(e1, e2)
    return tuple(tuple((e1, e2, e3)[j][i] for j in range(3)) for i in range(3))


def align(a, b, c, d):
    """Rotation qui envoie a sur c, et le plan (a, b) sur le plan (c, d)."""
    return mm(basis(c, d), tr(basis(a, b)))


def angles(m, near=(0, 0, 0)):
    """Angles Blockbench (Rz Ry Rx) de m, au plus pres de near."""
    sb = -m[2][0]
    b = asin(max(-1, min(1, sb)))
    if abs(cos(b)) > 1e-6:
        a = atan2(m[2][1], m[2][2])
        c = atan2(m[1][0], m[0][0])
    else:
        a, c = atan2(-m[1][2], m[1][1]), 0
    best = None
    for p in ((a, b, c), (a + pi, pi - b, c + pi)):
        v = [degrees(x) for x in p]
        v = [x + 360 * round((n - x) / 360) for x, n in zip(v, near)]
        gap = sum(abs(x - n) for x, n in zip(v, near))
        if best is None or gap < best[0]:
            best = gap, v
    return [round(x, 2) + 0.0 for x in best[1]]


def elbow_for(d):
    """Pli du coude (Rx, degres) pour une distance epaule-poignet d."""
    def reach(e):
        r = radians(e)
        w = add(U, (0, V[1] * cos(r) - V[2] * sin(r), V[1] * sin(r) + V[2] * cos(r)))
        return norm(w)
    lo, hi = 0.0, 160.0
    if d >= reach(lo):
        return lo, reach(lo)
    if d <= reach(hi):
        return hi, reach(hi)
    for _ in range(60):
        mid = (lo + hi) / 2
        if reach(mid) > d:
            lo = mid
        else:
            hi = mid
    return (lo + hi) / 2, d


def solve_arm(body_rot, hand, blade, edge, pole, near=None):
    """Bras droit : main visee (repere racine), direction de lame, tranchant, direction du coude.

    Retourne (arm_right, forearm_right, weapon, erreur de portee en pixels, cosinus entre pole et axe epaule-main)."""
    near = near or {}
    B = mat(*body_rot)
    Bi = tr(B)
    h = add(mv(Bi, sub(hand, BODY)), BODY)          # repere du buste
    bl = mv(Bi, blade)
    ed = mv(Bi, edge)
    po = mv(Bi, pole)
    t = sub(h, SHOULDER)
    e, got = elbow_for(norm(t))
    r = radians(e)
    rv = (0, V[1] * cos(r) - V[2] * sin(r), V[1] * sin(r) + V[2] * cos(r))
    c = add(U, rv)
    A = align(c, U, t, po)
    F = mat(e, 0, 0)
    AF = mm(A, F)
    W = align(BLADE, EDGE0, mv(tr(AF), bl), mv(tr(AF), ed))
    arm = angles(A, near.get("arm_right", (0, 0, 0)))
    weapon = angles(W, near.get("weapon", (0, 0, 0)))
    return arm, [round(e, 2), 0.0, 0.0], weapon, round(norm(t) - got, 2), dot(unit(t), unit(po))


def fk_tip(body_rot, arm, fore, weapon):
    B = mat(*body_rot)
    A = mat(*arm)
    F = mat(*fore)
    Wm = mat(*weapon)
    elbow = add(SHOULDER, mv(A, U))
    wrist = add(elbow, mv(mm(A, F), V))
    tip = add(wrist, mv(mm(mm(A, F), Wm), BLADE))
    world = lambda p: add(mv(B, sub(p, BODY)), BODY)
    return world(wrist), world(tip)


# --- poses ---------------------------------------------------------------------------------------

# Garde de Yami : une main, lame basse vers l'adversaire, pied droit devant, epaule droite avancee.
G = dict(body=(-6, 22, 0), hand=(3.5, 15.5, -8.5), blade=(.1, -.25, -1), pole=(1, -1, .3),
         la=(-10, 0, -16), lf=(35, 0, 0), rleg=(16, -15, 4), lleg=(-14, 20, -4))


def P(**over):
    p = dict(G)
    p.update(over)
    return p


# Rythme de chaque coup, d'apres les references : armement lisible, puis courte attente (l'anticipation),
# coupe eclair en 1 a 1,5 tick (segments marques CUT : cles denses, interpolation lineaire, la vitesse vient de
# l'espacement des cles), pose figee juste apres le contact, et retour en souplesse. Le contact du serveur ne
# bouge pas ; le combo enchaine des recoveryCancelTicks (2) apres le contact, la pose figee y est donc visible.
# Main libre en contrepoids : devant a l'armement, rejetee en arriere pendant la coupe.
CUT = "cut"

# Effets de style anime, appliques a toutes les coupes par expand() et keys() :
# - LEAD : les hanches, les jambes et la main libre partent un quart de tick avant le bras (le buste mene, la lame
#   suit) ; la main et la lame gardent le chemin des cles.
# - OVER / SETTLE : la derniere cle d'une coupe depasse sa pose de OVER (part du dernier segment), puis la pose
#   voulue revient SETTLE tick plus tard : la lame lancee se fige d'un leger rebond au lieu de s'arreter net.
# - SMEAR : lame etiree dans sa longueur (et un peu amincie) quand la pointe depasse SMEAR_FROM pixels par tick,
#   jusqu'a SMEAR de plus a SMEAR_FULL ; c'est l'image etiree des animes, une a deux images par coupe. La traine
#   suit l'os blade_tip, donc s'allonge avec.
LEAD = .25
OVER, SETTLE = .22, .7
SMEAR, SMEAR_FROM, SMEAR_FULL = .4, 50.0, 115.0
LEAD_KEYS = ("body", "rleg", "lleg", "la", "lf")

STRIKES = {
    # 1. Coupe horizontale de droite a gauche, armee haut derriere l'epaule droite.
    "katana_horizontal": (10, 4, [
        (0, G),
        (2.2, P(body=(-2, -58, -4), hand=(10, 20, 4), blade=(.4, .2, 1), pole=(.3, -1, 1),
                la=(40, 0, -30), lf=(60, 0, 0), rleg=(8, -15, 4), lleg=(-18, 20, -4))),
        (3.2, P(body=(-1, -64, -5), hand=(10.5, 20.5, 4.5), blade=(.45, .22, 1), pole=(.3, -1, 1),
                la=(45, 0, -28), lf=(65, 0, 0), rleg=(6, -15, 4), lleg=(-18, 20, -4))),
        (3.7, P(body=(-6, -25, 0), hand=(11, 18.5, -5), blade=(1, 0, -.2), pole=(.3, -1, .6),
                la=(0, 0, -40), lf=(40, 0, 0), rleg=(28, -12, 5), lleg=(-28, 18, -5)), CUT),
        (4, P(body=(-12, 15, 4), hand=(3, 18, -12), blade=(.05, -.05, -1), pole=(.6, -1, .3),
              la=(-30, 0, -55), lf=(30, 0, 0), rleg=(40, -10, 6), lleg=(-34, 15, -5)), CUT),
        (4.3, P(body=(-13, 45, 7), hand=(-5, 18, -9), blade=(-.95, 0, -.35), pole=(.4, -1, -.2),
                la=(-45, 0, -65), lf=(25, 0, 0), rleg=(42, -10, 6), lleg=(-35, 15, -5)), CUT),
        (4.8, P(body=(-12, 60, 8), hand=(-7.5, 18.5, -4), blade=(-.7, .05, .7), pole=(.2, -1, -.4),
                la=(-50, 0, -70), lf=(25, 0, 0), rleg=(42, -10, 6), lleg=(-35, 15, -5)), CUT),
        (6.5, P(body=(-11, 64, 8), hand=(-8, 19, -3), blade=(-.65, .08, .75), pole=(.2, -1, -.4),
                la=(-48, 0, -68), lf=(28, 0, 0), rleg=(41, -10, 6), lleg=(-34, 15, -5))),
        (10, G),
    ]),
    # 2. Revers de gauche a droite : arme bas sur la hanche gauche, buste tourne, traverse et finit a droite.
    "katana_reverse": (10, 4, [
        (0, G),
        (2.2, P(body=(-3, 60, 6), hand=(-5, 16, -4), blade=(-.75, -.05, .65), pole=(.3, -1, -.3),
                la=(30, 0, -25), lf=(90, 0, 0), rleg=(12, -15, 4), lleg=(-16, 20, -4))),
        (3.2, P(body=(-2, 66, 7), hand=(-5.5, 16.5, -3.5), blade=(-.7, -.02, .7), pole=(.3, -1, -.3),
                la=(32, 0, -24), lf=(95, 0, 0), rleg=(10, -15, 4), lleg=(-16, 20, -4))),
        (3.7, P(body=(-7, 35, 2), hand=(-4, 18, -8.2), blade=(-.95, .02, -.3), pole=(.5, -1, -.2),
                la=(5, 0, -40), lf=(60, 0, 0), rleg=(28, -12, 5), lleg=(-26, 18, -4)), CUT),
        (4, P(body=(-11, 0, -4), hand=(4, 19, -10.6), blade=(.1, .05, -1), pole=(.8, -1, .2),
              la=(-20, 0, -55), lf=(40, 0, 0), rleg=(38, -10, 6), lleg=(-32, 15, -5)), CUT),
        (4.3, P(body=(-11, -30, -7), hand=(10, 20, -7), blade=(.9, .15, -.35), pole=(.6, -1, .6),
                la=(-40, 0, -65), lf=(35, 0, 0), rleg=(40, -10, 6), lleg=(-34, 15, -5)), CUT),
        (4.8, P(body=(-9, -52, -8), hand=(11.5, 21, -1), blade=(.75, .2, .6), pole=(.6, -1, .8),
                la=(-48, 0, -72), lf=(30, 0, 0), rleg=(40, -10, 6), lleg=(-34, 15, -5)), CUT),
        (6.5, P(body=(-8, -56, -8), hand=(11.5, 21.5, 0), blade=(.7, .25, .65), pole=(.6, -1, .8),
                la=(-46, 0, -70), lf=(32, 0, 0), rleg=(39, -10, 6), lleg=(-33, 15, -5))),
        (10, G),
    ]),
    # 3. Coupe montante (kiri-age) : accroupi, lame basse derriere la droite, remonte devant et finit haut a gauche.
    "katana_diagonal": (12, 5, [
        (0, G),
        # Ramene la lame par le cote du sabre avant de la coucher derriere : sinon la pointe raclerait le sol.
        (1.3, P(body=(-10, -15, -2), hand=(10, 15.5, -3), blade=(.95, -.15, .1), pole=(.5, -1, .5),
                la=(20, 0, -25), lf=(60, 0, 0), rleg=(22, -12, 5), lleg=(-24, 18, -5))),
        (2.6, P(body=(-14, -50, -6), hand=(9, 13.5, 3), blade=(.5, -.26, .82), pole=(1, -.2, .7),
                la=(35, 0, -25), lf=(80, 0, 0), rleg=(30, -12, 5), lleg=(-30, 18, -5))),
        (4.1, P(body=(-15, -56, -7), hand=(9.5, 13.5, 3.5), blade=(.52, -.25, .82), pole=(1, -.2, .7),
                la=(38, 0, -24), lf=(85, 0, 0), rleg=(32, -12, 5), lleg=(-32, 18, -5))),
        (4.6, P(body=(-10, -20, 0), hand=(9, 16, -5), blade=(.85, -.2, -.5), pole=(.6, -1, .5),
                la=(10, 0, -40), lf=(55, 0, 0), rleg=(36, -12, 5), lleg=(-30, 18, -5)), CUT),
        (5, P(body=(-4, 15, 6), hand=(4, 20, -11), blade=(.1, .4, -.9), pole=(.9, -.6, .2),
              la=(-25, 0, -55), lf=(35, 0, 0), rleg=(38, -10, 6), lleg=(-30, 15, -5)), CUT),
        (5.35, P(body=(2, 40, 10), hand=(-3, 25, -8), blade=(-.5, .75, -.4), pole=(.6, -.6, -.6),
                 la=(-45, 0, -70), lf=(30, 0, 0), rleg=(34, -10, 6), lleg=(-28, 15, -5)), CUT),
        (5.9, P(body=(5, 52, 12), hand=(-5, 28, -4), blade=(-.45, .85, .3), pole=(.2, -.6, -1),
                la=(-55, 0, -75), lf=(30, 0, 0), rleg=(30, -10, 6), lleg=(-26, 15, -5)), CUT),
        (8, P(body=(5, 55, 12), hand=(-5.5, 28.5, -3.5), blade=(-.42, .86, .32), pole=(.2, -.6, -1),
              la=(-52, 0, -74), lf=(32, 0, 0), rleg=(29, -10, 6), lleg=(-25, 15, -5))),
        (12, G),
    ]),
    # 4. Tour complet sur la droite, lame tendue : s'enroule a gauche, puis tourne de plus en plus vite.
    "katana_circular": (12, 6, [
        (0, G),
        (2, P(spin=30, body=(-10, 50, 8), hand=(-6, 15, -5), blade=(-.7, -.15, .5), pole=(.4, -1, -.3),
              la=(30, 0, -30), lf=(80, 0, 0), rleg=(24, -15, 4), lleg=(-24, 20, -4))),
        # La lame repasse devant avant de partir a droite : deux directions opposees ne se melangent pas.
        (2.5, P(spin=8, body=(-9, 30, 4), hand=(2, 17, -9), blade=(-.25, -.05, -1), pole=(.5, -1, 0),
                la=(10, 0, -50), lf=(50, 0, 0), rleg=(18, -10, 4), lleg=(-18, 12, -4)), CUT),
        (3, P(spin=-20, lift=.5, body=(-8, 10, 0), hand=(9, 18, -8), blade=(.9, 0, -.4), pole=(.3, -1, .4),
              la=(-10, 0, -70), lf=(25, 0, 0), rleg=(14, -5, 3), lleg=(-12, 5, -3)), CUT),
        (4, P(spin=-85, lift=1.5, body=(-8, -8, 0), hand=(11, 19, -3), blade=(1, 0, -.15), pole=(0, -1, .5),
              la=(-10, 0, -80), lf=(15, 0, 0), rleg=(8, 0, 3), lleg=(-6, 0, -3)), CUT),
        (5, P(spin=-165, lift=1.5, body=(-8, -8, 0), hand=(11, 19, -3), blade=(1, 0, -.15), pole=(0, -1, .5),
              la=(-10, 0, -80), lf=(15, 0, 0), rleg=(8, 0, 3), lleg=(-6, 0, -3)), CUT),
        (6, P(spin=-315, body=(-12, 8, 0), hand=(9, 18, -7), blade=(.85, 0, -.5), pole=(.3, -1, .4),
              la=(-15, 0, -65), lf=(25, 0, 0), rleg=(36, -10, 6), lleg=(-32, 15, -5)), CUT),
        (6.8, P(spin=-345, body=(-12, 35, 6), hand=(-3, 18, -10), blade=(-.45, -.05, -.9), pole=(.5, -1, 0),
                la=(-40, 0, -65), lf=(30, 0, 0), rleg=(38, -10, 6), lleg=(-34, 15, -5)), CUT),
        (9, P(spin=-350, body=(-11, 40, 7), hand=(-4.5, 18, -9), blade=(-.55, -.05, -.83), pole=(.5, -1, 0),
              la=(-42, 0, -66), lf=(32, 0, 0), rleg=(37, -10, 6), lleg=(-33, 15, -5))),
        (12, P(spin=-360)),
    ]),
    # 5. Fendant saute : s'accroupit, bondit lame derriere la tete, reste suspendu, puis s'abat d'un coup.
    "katana_cleave": (16, 8, [
        (0, G),
        # Ramasse la lame par le cote du sabre : sans cette cle, elle passerait sous le sol. Le tranchant
        # tourne par l'arriere, du bas (garde) vers le haut (lame derriere la tete).
        (1.5, P(body=(-12, 0, 0), hand=(9, 15.5, -3), blade=(.92, -.12, .1), pole=(1, -.4, .5), edge=(0, 0, 1),
                la=(-20, 0, -18), lf=(45, 0, 0), rleg=(30, -12, 5), lleg=(-26, 18, -5))),
        (2.6, P(body=(-18, -22, 0), hand=(8, 15, 6), blade=(.25, -.22, 1), pole=(1, 0, -.3), edge=(0, 1, 0),
                la=(-40, 0, -20), lf=(55, 0, 0), rleg=(40, -10, 5), lleg=(-36, 15, -5))),
        # Elan : bras leve sur le cote, lame couchee derriere, avant de passer au-dessus de la tete.
        (3.4, P(lift=2.5, body=(-2, -18, 0), hand=(10, 24, 4), blade=(.35, .2, 1), pole=(.2, -1, -.3),
                la=(-90, 0, -25), lf=(40, 0, 0), rleg=(50, -8, 5), lleg=(-10, 12, -5))),
        (4.2, P(lift=5.5, body=(10, -12, 0), hand=(4, 31, 2), blade=(0, .45, 1), pole=(1, .2, .3),
                la=(-150, 0, -25), lf=(30, 0, 0), rleg=(65, -5, 4), lleg=(25, 10, -4))),
        (5.6, P(lift=6.5, body=(14, -10, 0), hand=(4, 31.5, 3), blade=(0, .3, 1), pole=(1, .2, .3),
                la=(-160, 0, -28), lf=(25, 0, 0), rleg=(70, -5, 4), lleg=(30, 10, -4))),
        (7.2, P(lift=5, body=(12, -8, 0), hand=(4, 31, 2.5), blade=(0, .25, 1), pole=(1, .2, .3),
                la=(-155, 0, -28), lf=(25, 0, 0), rleg=(60, -5, 4), lleg=(20, 10, -4))),
        (7.6, P(lift=3, body=(-8, 2, 0), hand=(3, 30, -7), blade=(0, .95, -.3), pole=(1, 0, .3),
                la=(-100, 0, -40), lf=(30, 0, 0), rleg=(50, -5, 5), lleg=(-10, 10, -4)), CUT),
        (8, P(body=(-32, 10, 0), hand=(1, 16, -12), blade=(0, -.42, -.9), pole=(.8, -1, 0),
              la=(-45, 0, -55), lf=(40, 0, 0), rleg=(48, -10, 6), lleg=(-42, 15, -5)), CUT),
        (8.5, P(body=(-36, 12, 0), hand=(0, 13.5, -12), blade=(0, -.34, -.94), pole=(.6, -1, 0),
                la=(-55, 0, -58), lf=(35, 0, 0), rleg=(48, -10, 6), lleg=(-43, 15, -5)), CUT),
        (10.5, P(body=(-34, 12, 0), hand=(0, 13, -12), blade=(.05, -.34, -.94), pole=(.6, -1, 0), edge=(0, -.94, .34),
                 la=(-52, 0, -56), lf=(35, 0, 0), rleg=(47, -10, 6), lleg=(-42, 15, -5))),
        # Final : il se redresse, fait tourner la lame sur le cote d'un coup de poignet, et la pose sur l'epaule,
        # dos de la lame sur l'epaule et tranchant en l'air : la pose de Yami au repos, tenue jusqu'a la fin du clip.
        (11.7, P(body=(-6, 20, 0), hand=(10, 21, -6), blade=(1, .6, 0), pole=(.6, -1, .4), edge=(0, 0, -1),
                 la=(-15, 0, -30), lf=(30, 0, 0), rleg=(14, -12, 4), lleg=(-12, 16, -4))),
        (12.5, P(body=(6, 12, -3), hand=(6.5, 22, -5), blade=(.12, .3, 1), pole=(1, -1, -.3), edge=(0, 1, -.3),
                 la=(0, 0, -14), lf=(20, 0, 0), rleg=(9, -14, 4), lleg=(-6, 18, -4))),
        (13.3, P(body=(4, 10, -3), hand=(6.5, 23, -5), blade=(.15, .35, 1), pole=(1, -1, -.3), edge=(0, 1, -.35),
                 la=(0, 0, -12), lf=(18, 0, 0), rleg=(8, -14, 4), lleg=(-6, 18, -4))),
        (16, P(body=(3, 10, -3), hand=(6.5, 23.2, -5), blade=(.15, .36, 1), pole=(1, -1, -.3), edge=(0, 1, -.36),
               la=(0, 0, -12), lf=(18, 0, 0), rleg=(8, -14, 4), lleg=(-6, 18, -4))),
    ]),
}


def part(name, lo, hi, dt, spin=0, lift=1.0):
    """Cles du coup name entre les instants lo et hi, decalees de dt ticks ; spin s'ajoute a la rotation de la
    racine, lift multiplie la hauteur des sauts."""
    out = []
    for e in STRIKES[name][2]:
        if lo - 1e-9 <= e[0] <= hi + 1e-9:
            p = dict(e[1])
            if spin:
                p["spin"] = p.get("spin", 0) + spin
            if "lift" in p:
                p["lift"] = p["lift"] * lift
            out.append((round(e[0] + dt, 3), p) + tuple(e[2:]))
    return out


# Techniques au clavier (GUIDE_04), memes durees et contacts que CombatAction. Elles enchainent les coups du combo,
# d'apres la video de reference (combat Minecraft enregistre avec OBS) : arrivee en ruee, revers, toupie, bond et
# fendant ecrase. (duree, contacts, cles)
COMBOS = {
    # Assaut (X) : l'approche (bond, dash ou teleportation) tient dans les cinq premiers ticks.
    "katana_assault": (41, (5, 12, 19, 31),
                       [(0, G)]
                       + part("katana_horizontal", 2.2, 6.5, 1)       # coupe en ruee, contact 5
                       + part("katana_reverse", 2.2, 4.8, 8)          # revers, contact 12
                       + part("katana_circular", 2, 9, 13)            # toupie, contact 19
                       + part("katana_cleave", 1.5, 16, 23, spin=-360, lift=1.6)    # bond et fendant, contact 31
                       + [(41, dict(STRIKES["katana_cleave"][2][-1][1], spin=-360))]),
    # Projection (W) : coupe montante appuyee, qui envoie la cible en l'air.
    "katana_projection": (18, (7,), [(0, G)] + part("katana_diagonal", 1.3, 8, 2) + [(18, G)]),
}


def foot_y(pivot, rot):
    return pivot[1] + mv(mat(*rot), (0, -13, 0))[1]


def blend(a, b, w):
    out = {}
    for k in set(a) | set(b):
        if k == "edge" and not ("edge" in a and "edge" in b):
            continue                      # tranchant impose d'un seul cote : calcule entre les deux
        x, y = a.get(k, G.get(k, 0)), b.get(k, G.get(k, 0))
        if isinstance(x, tuple):
            out[k] = tuple(i + (j - i) * w for i, j in zip(x, y))
        else:
            out[k] = x + (y - x) * w
    out["blade"] = unit(tuple(i + (j - i) * w for i, j in zip(unit(a["blade"]), unit(b["blade"]))))
    return out


def expand(spec):
    """Cles intermediaires : la main et la lame y suivent un chemin voulu, pas l'interpolation des angles d'Euler.

    Segment ordinaire : une cle toutes les 0,4 tick, 3 au plus, en lissage cubique, interpolation Catmull-Rom. Segment CUT (coupe) : une
    cle par quart de tick, a vitesse constante, interpolation lineaire, bornes comprises ; la vitesse de la coupe
    vient de l'espacement des cles. Retourne [(instant, pose, lineaire)]."""
    spec = follow_through([(e[0], e[1], e[2] if len(e) > 2 else None) for e in spec])
    out = [[spec[0][0], spec[0][1], False]]
    for (t0, a, _), (t1, b, mode) in zip(spec, spec[1:]):
        cut = mode == CUT
        if cut:
            out[-1][2] = True
            n = max(1, round((t1 - t0) / .25)) - 1
        else:
            n = min(3, int((t1 - t0) // .4))
        for i in range(1, n + 1):
            w = i / (n + 1)
            out.append([round(t0 + (t1 - t0) * w, 3), blend(a, b, w if cut else w * w * (3 - 2 * w)), cut])
        out.append([t1, b, cut])
    return [tuple(e) for e in lead(out)]


def follow_through(spec):
    """Fin de chaque coupe : la derniere cle CUT depasse sa pose (OVER), qui revient SETTLE tick plus tard."""
    out = []
    for i, (t, p, mode) in enumerate(spec):
        nxt = spec[i + 1] if i + 1 < len(spec) else None
        if mode == CUT and nxt and nxt[2] != CUT and nxt[0] - t > SETTLE + .3:
            out.append((t, blend(spec[i - 1][1], p, 1 + OVER), CUT))
            out.append((round(t + SETTLE, 3), p, None))
        else:
            out.append((t, p, mode))
    return out


def lead(out):
    """Pendant une coupe, buste, jambes et main libre prennent la pose qu'ils auraient LEAD tick plus tard."""
    def at(t, k):
        for (t0, a, _), (t1, b, _) in zip(out, out[1:]):
            if t <= t1 + 1e-9:
                w = 0 if t1 == t0 else max(0, (t - t0) / (t1 - t0))
                return tuple(i + (j - i) * w for i, j in zip(a[k], b[k]))
        return out[-1][1][k]
    ends = {}
    run_end = None
    for i in range(len(out) - 1, -1, -1):
        if out[i][2]:
            run_end = out[i][0] if run_end is None else run_end
            ends[i] = run_end
        else:
            run_end = None
    shifted = [dict(e[1]) for e in out]
    for i, end in ends.items():
        for k in LEAD_KEYS:
            shifted[i][k] = at(min(out[i][0] + LEAD, end), k)
    return [[e[0], s, e[2]] for e, s in zip(out, shifted)]


def keys(name):
    if name in COMBOS:
        ticks, marks, spec = COMBOS[name]
    else:
        ticks, mark, spec = STRIKES[name]
        marks = (mark,)
    mark = marks[0]
    spec = expand(spec)
    blades = [unit(p["blade"]) for _, p, _ in spec]
    out, near, edge, tips = [], {}, None, []
    world = lambda i: mv(mat(0, spec[i][1].get("spin", 0), 0), blades[i])
    # Axe de chaque coupe, tire des cles qui encadrent son contact ; une cle suit l'axe du contact le plus proche.
    axes = []
    for m in marks:
        c = next(i for i, (t, _, _) in enumerate(spec) if abs(t - m) < 1e-6)
        axes.append((m, unit(cross(world(c - 1), world(c + 1)))))
    for i, (t, p, linear) in enumerate(spec):
        axis_cut = min(axes, key=lambda a: abs(a[0] - t))[1]
        # Tranchant : il mene la coupe. Axe de la coupe tire des cles qui encadrent le contact, dans le repere du
        # monde (le tour complet compte) ; le tranchant est perpendiculaire a cet axe et a la lame. Lame presque
        # dans l'axe : il garde son orientation precedente plutot que de faire tourner le poignet sur lui-meme.
        b = blades[i]
        spin_m = mat(0, p.get("spin", 0), 0)
        cut = cross(axis_cut, mv(spin_m, b))
        held = sub(edge, mul(b, dot(edge, b))) if edge else sub((0, -1, 0), mul(b, -b[1]))
        edge = unit(mv(tr(spin_m), cut)) if norm(cut) > .3 else unit(held)
        if "edge" in p:
            edge = unit(p["edge"])
        arm, fore, weapon, err, axis = solve_arm(p["body"], p["hand"], b, edge, unit(p["pole"]), near)
        if abs(axis) > .8:
            # Coude vise dans l'axe epaule-main : le plan du bras n'est plus defini et le bras tourne sur lui-meme.
            print("  %s t%s : pole dans l'axe epaule-main (%.2f), changer la direction du coude" % (name, t, axis),
                  file=sys.stderr)
        near = {"arm_right": arm, "weapon": weapon}
        if err > .3:
            print("  %s t%s : main hors de portee de %.1f px" % (name, t, err), file=sys.stderr)
        spin = p.get("spin", 0)
        down = -min(foot_y((-2, 13, 0), p["lleg"]), foot_y((2, 13, 0), p["rleg"]))
        root_y = round(down + p.get("lift", 0), 3)
        tip = fk_tip(p["body"], arm, fore, weapon)[1][1] + root_y
        if tip < .5:
            print("  %s t%s : pointe a %.1f px du sol" % (name, t, tip), file=sys.stderr)
        body = p["body"]
        facing = (body[1] + spin + 180) % 360 - 180          # un tour complet ramene le regard devant
        head = (round(-body[0] * .6 + 4, 2), round(max(-70, min(70, -facing * .85)), 2), 0)
        pose = {
            "root": {"position": [0, root_y, 0], "rotation": [0, spin, 0]},
            "body": {"rotation": list(body)},
            "head": {"rotation": list(head)},
            "arm_right": {"rotation": arm},
            "forearm_right": {"rotation": fore},
            "weapon": {"rotation": weapon},
            "arm_left": {"rotation": list(p["la"])},
            "forearm_left": {"rotation": list(p["lf"])},
            "leg_left": {"rotation": list(p["rleg"])},     # os du cote +X : jambe droite du personnage
            "leg_right": {"rotation": list(p["lleg"])},
        }
        out.append([round(t * .05, 4), "linear" if linear else "catmullrom", pose])
        tips.append(add(mv(mat(0, spin, 0), fk_tip(body, arm, fore, weapon)[1]), (0, root_y, 0)))
    # Lame etiree aux images les plus rapides de la coupe (SMEAR), mesuree sur la pointe dans le monde.
    peak = 0
    for i, (t, p, linear) in enumerate(spec):
        stretch = 0
        if linear and 0 < i < len(spec) - 1:
            speed = norm(sub(tips[i + 1], tips[i - 1])) / (spec[i + 1][0] - spec[i - 1][0])
            peak = max(peak, speed)
            stretch = SMEAR * max(0, min(1, (speed - SMEAR_FROM) / (SMEAR_FULL - SMEAR_FROM)))
        thin = round(1 - stretch * .45, 3)
        out[i][2]["weapon"]["scale"] = [thin, thin, round(1 + stretch, 3)]
    print("  %s : pointe au plus vite %.0f px/tick" % (name, peak), file=sys.stderr)
    return {"name": "animation." + name, "length": round(ticks * .05, 4), "mark": mark, "keys": out}



ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "blockbench/yami_sukehiro.bbmodel"


def write_bbmodel(clips, force):
    """Ajoute les clips au .bbmodel, au format d'animation de Blockbench 5, sans toucher au reste."""
    source = json.loads(SOURCE.read_text(encoding="utf-8"))
    ids = {g["name"]: g["uuid"] for g in source["groups"]}
    names = {c["name"] for c in clips}
    present = [a["name"] for a in source["animations"] if a["name"] in names]
    if present and not force:
        sys.exit("deja dans le .bbmodel, retouches a la main possibles (--force pour remplacer) : %s" % present)
    stable = lambda *parts: str(uuid.uuid5(uuid.NAMESPACE_URL, "blackclover/yami/katana/" + "/".join(map(str, parts))))
    kept = [a for a in source["animations"] if a["name"] not in names]
    for clip in clips:
        animators = {}
        for time, interp, pose in clip["keys"]:
            for bone, channels in pose.items():
                animator = animators.setdefault(ids[bone], {"name": bone, "type": "bone", "rotation_global": False,
                                                            "quaternion_interpolation": False, "keyframes": []})
                for channel, v in channels.items():
                    animator["keyframes"].append({
                        "channel": channel, "data_points": [dict(zip("xyz", ("%g" % (i + 0.0) for i in v)))],
                        "uuid": stable(clip["name"], bone, channel, time), "time": time, "color": -1,
                        "interpolation": interp})
        kept.append({"uuid": stable(clip["name"]), "name": clip["name"], "loop": "once", "override": False,
                     "length": clip["length"], "snapping": 80, "selected": False, "saved": False, "path": "",
                     "scope": 0, "anim_time_update": "", "blend_weight": "", "start_delay": "", "loop_delay": "",
                     "animators": animators})
    source["animations"] = kept
    SOURCE.write_text(json.dumps(source, separators=(",", ":"), ensure_ascii=False), encoding="utf-8")


def main():
    args = sys.argv[1:]
    force = "--force" in args
    out = None
    if "--json" in args:
        out = Path(args[args.index("--json") + 1])
        args = [a for a in args if a != str(out)]
    names = [a for a in args if not a.startswith("--")] or list(STRIKES) + list(COMBOS)
    clips = [keys(n) for n in names]
    if out:
        for clip in clips:
            (out / ("clip_%s.json" % clip["name"].split(".", 1)[1])).write_text(json.dumps(clip))
    write_bbmodel(clips, force)
    print("ecrits :", [c["name"] for c in clips])


if __name__ == "__main__":
    main()
