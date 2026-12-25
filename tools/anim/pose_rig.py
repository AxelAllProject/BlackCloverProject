"""Petit rig de pose pour les coups d'epee communs : bassin, buste, deux mains, deux pieds et lame.

Chaque coup est une liste de cles posees a la main (tools/anim/sword_poses.py). Entre deux cles, on interpole les
intentions (main, lame, pieds), jamais les angles des os ; coudes et genoux sont resolus a chaque image. Le resultat a
la forme de `battle_arts_to_bedrock.Rig` (monde des articulations a un instant donne) : `convert` l'exporte tel quel.

Espace : X a droite du personnage, Y devant, Z en haut, en blocs, pieds au sol a z = 0. Angles en degres :
lacet positif vers la gauche, tangage positif vers l'avant, roulis positif vers la droite. Temps en ticks.
"""
from math import acos, cos, pi, radians, sin, sqrt

from battle_arts_to_bedrock import add, app, axis_angle, cross, dot, mul, norm, quat, scale, sub, swing, to_quat, tr, unit

I = ((1.0, 0.0, 0.0), (0.0, 1.0, 0.0), (0.0, 0.0, 1.0))
HIP_Z = .76
REST = {
    "Root": (0, 0, HIP_Z), "Chest": (0, 0, 1.114), "Head": (0, 0, 1.514),
    "Thigh_R": (.125, 0, HIP_Z), "Leg_R": (.125, 0, .385), "Thigh_L": (-.125, 0, HIP_Z), "Leg_L": (-.125, 0, .385),
    "Arm_R": (.375, 0, 1.394), "Hand_R": (.375, 0, 1.094), "Tool_R": (.375, 0, .822),
    "Arm_L": (-.375, 0, 1.394), "Hand_L": (-.375, 0, 1.094), "Tool_L": (-.375, 0, .822),
}
UPPER_ARM, FOREARM, THIGH, SHIN = .30, .272, .375, .375
NECK, SHOULDER = .754, (.375, 0.0, -.12)
# bendy-lib etire le membre en tan(pli / 2) : au-dela, la manche part en lance (planche du 16 decembre 2026).
MAX_FOLD = 108.0
GRIP = .17              # ecart entre les deux mains sur la poignee


def rx(a): return axis_angle((1, 0, 0), radians(a))
def ry(a): return axis_angle((0, 1, 0), radians(a))
def rz(a): return axis_angle((0, 0, 1), radians(a))


def orient(yaw, pitch=0.0, roll=0.0):
    return mul(rz(yaw), mul(rx(-pitch), ry(roll)))


def frame_of(blade, edge):
    """Orientation de l'arme : +Y le long de la lame, -Z vers le tranchant."""
    y = unit(blade)
    z = scale(edge, -1)
    z = sub(z, scale(y, dot(z, y)))
    if norm(z) < 1e-4:
        z = cross((1, 0, 0), y)
    z = unit(z)
    x = cross(y, z)
    return tuple((x[r], y[r], z[r]) for r in range(3))


def shortest(length_a, length_b, fold):
    return sqrt(length_a ** 2 + length_b ** 2 + 2 * length_a * length_b * cos(radians(fold)))


def limb(origin, target, a, b, pole):
    """Deux os vers `target` : (coude, bout atteint). `pole` : cote vers lequel le coude ou le genou sort."""
    reach = sub(target, origin)
    d = max(shortest(a, b, MAX_FOLD), min((a + b) * .9995, norm(reach)))
    line = unit(reach)
    side = sub(pole, scale(line, dot(pole, line)))
    side = unit(side) if norm(side) > 1e-5 else unit(cross(line, (1, 0, 0)))
    c = (a * a + d * d - b * b) / (2 * a * d)
    s = sqrt(max(0.0, 1 - c * c))
    return add(origin, add(scale(line, a * c), scale(side, a * s))), add(origin, scale(line, d))


def bone(direction, front):
    """Orientation d'un membre qui pend le long de -Z au repos : -Z sur `direction`, +Y au plus pres de `front`."""
    z = scale(unit(direction), -1)
    y = sub(front, scale(z, dot(front, z)))
    y = unit(y) if norm(y) > 1e-5 else unit(cross(z, (1, 0, 0)))
    x = cross(y, z)
    return tuple((x[r], y[r], z[r]) for r in range(3))


# ------------------------------------------------------------------ interpolation
def cubic(times, values, t):
    """Hermite cubique a tangentes monotones par composante : arcs souples, aucune cle depassee."""
    if t <= times[0]: return values[0]
    if t >= times[-1]: return values[-1]
    i = max(k for k in range(len(times) - 1) if times[k] <= t)
    h = times[i + 1] - times[i]
    u = (t - times[i]) / h
    out = []
    for c in range(len(values[0])):
        slope = lambda k: (values[k + 1][c] - values[k][c]) / (times[k + 1] - times[k])

        def tangent(k):
            if k == 0 or k == len(times) - 1: return 0.0
            p, n = slope(k - 1), slope(k)
            return 0.0 if p * n <= 0 else 2 * p * n / (p + n)
        a, b = values[i][c], values[i + 1][c]
        out.append((2 * u ** 3 - 3 * u ** 2 + 1) * a + (u ** 3 - 2 * u ** 2 + u) * h * tangent(i)
                   + (3 * u ** 2 - 2 * u ** 3) * b + (u ** 3 - u ** 2) * h * tangent(i + 1))
    return tuple(out)


class PoseRig:
    """Cles -> monde des articulations. `keys` : [(tick, pose)], pose complete (voir sword_poses.P)."""
    # Le mouvement part des hanches : elles devancent le buste, qui devance la main ; la lame traine (fouet du poignet).
    LEAD = {"hips": .45, "pel": .3, "rf": .35, "lf": .35, "chest": .22, "head": .1, "lh": .05, "blade": -.12}

    def __init__(self, keys, length):
        self.keys = keys
        self.length = length / 20
        self.times = [k[0] for k in keys]
        self.warnings = []
        self.series = {n: [tuple(float(v) for v in k[1][n]) for k in keys]
                       for n in ("pel", "hips", "chest", "head", "rf", "lf", "spin", "grip", "rp", "lp")}
        # Mains et lame dans le repere du buste : la rotation du buste entraine la coupe, et l'arc reste rond.
        self.hand = {"rh": [], "lh": []}
        self.blade = []
        for tick, p in keys:
            chest, neck = self.torso(p["pel"], p["chest"])
            for side, name in ((1, "rh"), (-1, "lh")):
                local = app(tr(chest), sub(p[name], add(neck, app(chest, (SHOULDER[0] * side, 0, SHOULDER[2])))))
                self.hand[name].append(local)
                if name == "rh" and not .30 < norm(local) < .66:
                    self.warnings.append("tick %.1f : main droite a %.2f de l'epaule" % (tick, norm(local)))
            q = to_quat(mul(tr(chest), frame_of(p["bl"], p["ed"])))
            if self.blade and sum(a * b for a, b in zip(q, self.blade[-1])) < 0:
                q = tuple(-v for v in q)
            self.blade.append(q)

    @staticmethod
    def torso(pel, chest):
        r = orient(*chest)
        return r, add((pel[0], pel[1], HIP_Z + pel[2]), app(r, (0, 0, NECK)))

    def at(self, name, t):
        return cubic(self.times, self.series[name], t + self.LEAD.get(name, 0))

    def reach(self, name, t):
        """Main interpolee en direction et en distance depuis l'epaule."""
        t += self.LEAD.get(name, 0)
        points = self.hand[name]
        p = cubic(self.times, points, t)
        d = cubic(self.times, [(norm(v),) for v in points], t)[0]
        return scale(unit(p), d)

    def world(self, time, posed=True):
        if not posed:
            return {n: (I, tuple(map(float, p))) for n, p in REST.items()}
        t = time * 20
        pel, hips, chest_a = self.at("pel", t), self.at("hips", t), self.at("chest", t)
        chest, neck = self.torso(pel, chest_a)
        pelvis = orient(*hips)
        root = (pel[0], pel[1], HIP_Z + pel[2])
        out = {"Root": (pelvis, root), "Chest": (chest, add(root, app(chest, (0, 0, .354)))),
               "Head": (orient(*self.at("head", t)), neck)}
        q = cubic(self.times, self.blade, t + self.LEAD["blade"])
        n = sqrt(sum(v * v for v in q))
        weapon = mul(chest, quat(*(v / n for v in q)))
        blade = app(weapon, (0, 1, 0))
        hand_r = None
        for side, s in (("R", 1), ("L", -1)):
            shoulder = add(neck, app(chest, (SHOULDER[0] * s, 0, SHOULDER[2])))
            target = add(shoulder, app(chest, self.reach("rh" if s > 0 else "lh", t)))
            if s < 0:
                grip = self.at("grip", t)[0]
                if grip > 1e-3:
                    hilt = sub(hand_r, scale(blade, GRIP))
                    target = add(scale(target, 1 - grip), scale(hilt, grip))
            # Omoplate : l'epaule suit un peu la main, surtout bras leve ou jete loin.
            pull = sub(target, shoulder)
            shoulder = add(shoulder, scale(unit(pull), .07 * max(0.0, min(1.0, (norm(pull) - .38) / .22))))
            pole = app(chest, self.at("rp" if s > 0 else "lp", t))
            elbow, end = limb(shoulder, target, UPPER_ARM, FOREARM, pole)
            if s > 0: hand_r = end
            front = cross((s, 0, 0), (0, 0, 1))
            front = app(chest, (0, 1, .15))
            out["Arm_" + side] = (bone(sub(elbow, shoulder), front), shoulder)
            out["Hand_" + side] = (bone(sub(end, elbow), front), elbow)
            out["Tool_" + side] = (weapon if s > 0 else out["Hand_L"][0], end)
        for side, s in (("R", 1), ("L", -1)):
            hip = add(root, app(pelvis, (.125 * s, 0, 0)))
            foot = self.at("rf" if s > 0 else "lf", t)
            toe = app(rz(foot[3]), (0, 1, 0))
            knee, end = limb(hip, foot[:3], THIGH, SHIN, add(toe, (0, 0, .25)))
            out["Thigh_" + side] = (bone(sub(knee, hip), toe), hip)
            out["Leg_" + side] = (bone(sub(end, knee), toe), knee)
        yaw, flip = self.at("spin", t)
        if abs(yaw) > 1e-6 or abs(flip) > 1e-6:
            # Vrille autour de l'axe du corps, salto autour du bassin.
            turn = mul(rz(yaw), rx(-flip))
            centre = add(root, (0, 0, .12))
            pivot = (centre[0], centre[1], centre[2])
            out = {n: (mul(turn, r), add(pivot, app(turn, sub(p, pivot)))) for n, (r, p) in out.items()}
        return out

    world_between_frames = world

    def tip(self, time, length=1.15):
        r, p = self.world(time)["Tool_R"]
        return add(p, app(r, (0, length, 0)))
