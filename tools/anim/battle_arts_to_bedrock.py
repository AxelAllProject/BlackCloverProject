"""Clips d'epee tires de Battle Arts (styles Ronin et Duelliste) vers les os du modele du jeu.

    python3 tools/anim/battle_arts_to_bedrock.py [--source references/combat/battle_arts]

Source : Forixaim, Epic Fight Battle Arts, https://github.com/Forixaim/Epic-Fight-Battle-Styles,
dossiers `src/main/resources/assets/battle_arts/animmodels/animations/battle_style/advanced/<style>/<arme>`,
copies dans `references/combat/battle_arts/<style>_<arme>/` (ronin_uchigatana, ronin_tachi, duelist_sword).
Les animations de Forixaim sont sous licence CC-BY-SA : les clips produits ici en derivent et restent
sous CC-BY-SA, avec ce credit (voir docs/technique/ANIMATION_LIBRARIES.md).

Format lu : JSON Epic Fight « attributes ». L'armature est dans le fichier (`armature.hierarchy`, matrices
locales de repos en lignes). Chaque image d'une articulation donne loc, rot (quaternion w, x, y, z) et sca,
appliques apres la matrice de repos locale. L'espace est celui du rig : X a droite du personnage, Y devant,
Z en haut, en blocs. Le squelette a les proportions du joueur vanilla (epaule, coude, poignet, genou).

Sorties, dans la convention de `client/render/CombatAnimations` (memes formules que
`export_combat_commandes.py`, deja validees en jeu) :
  - `rotation` / `position` : membre redresse vers son extremite, pour les rigs a un cube par membre ;
  - `rotation_bent`, `bend`, `position_bent` : haut du membre et pliage du coude ou du genou pour bendy-lib ;
  - `weapon` : lame relative au bras redresse (`rotation`) et a l'avant-bras plie (`rotation_bent`).
Le deplacement horizontal du bassin est retire : le serveur avance le corps.
"""
import argparse
import json
from math import acos, atan2, degrees, sqrt
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BATTLE_ARTS = ROOT / "references/combat/battle_arts"
SOURCE = BATTLE_ARTS / "ronin_uchigatana"
OUTPUT = ROOT / "src/main/resources/assets/blackclover/animations/sword_battle_arts.animation.json"
PX = 16.0
CREDITS = ("Derived from Forixaim's Battle Arts animations (https://github.com/Forixaim/Epic-Fight-Battle-Styles), "
           "Ronin (uchigatana, tachi) and Duelist (sword) styles, licensed CC BY-SA (Forixaim's assets). Retargeted to the vanilla player model by "
           "tools/anim/battle_arts_to_bedrock.py; this file is shared under the same license.")

# creneau du jeu -> (style/clip source, contact en secondes ou None pour le milieu de la trainee,
#                    debut en secondes, courbe de temps du jeu). Le contact est le premier contact du serveur.
# Melange de styles : coupes variees en hauteur et en rythme, Quadsting pour les quatre contacts de l'Assaut.
# Ecarte : duelist_sword/shooting_star (la vrille, sans hauteur, se lit comme une chute au sol).
# Debut a 1/60 s : la premiere image de ces clips est une pose parasite (lame a 149 degres de la suivante pour
# auto1, 52 pour flash_cleave, 39 pour le Tachi), lue en jeu comme un saut au depart du coup.
CLIPS = {
    "horizontal": ("ronin_uchigatana/auto1", None, 1 / 60, 1.4),  # degaine accroupi, coupe a plat
    "reverse": ("duelist_sword/auto2", None, 0, 1.4),             # revers ample, bras tendu
    "diagonal": ("ronin_tachi/auto1", None, 1 / 60, 1.4),         # armee haute, coupe en diagonale
    "circular": ("ronin_tachi/innate", .40, 1 / 60, 1.2),         # rafale de coupes dans tous les sens
    "cleave": ("ronin_uchigatana/flash_cleave", None, 1 / 60, 1.4),  # coupe eclair qui traverse
    "assault": ("duelist_sword/quadsting", None, .30, 1.0),       # quatre estocs en fente, recales (RETIME)
    "projection": ("duelist_sword/auto3", None, 0, 1.4),          # coupe montante qui souleve
}

# Lecture en jeu (cle `playback_rate`, client/CombatClient) : clip lu a vitesse constante, au plus a ce multiple
# de sa vitesse d'origine (rehausse avec la cadence du personnage). Une preparation plus longue que le contact du
# serveur est entamee en cours de route au lieu d'etre accelere. Ancienne lecture : courbe x^time_snap, jusqu'a
# 3,7 fois la vitesse de l'animateur et des gels en pleine coupe (docs/guides/GUIDE_02_COMBAT_DYNAMIQUE.md, 3.4 ter).
PLAYBACK_RATE = 1.25
# Clip recale a l'export sur plusieurs contacts du serveur : sa vitesse suit exactement la cadence du coup.
RETIMED_RATE = 4.0

# Recalage temporel d'un clip a plusieurs contacts : (instant source, instant du clip produit) en secondes.
# Assaut : les quatre estocs de Quadsting (pointe la plus rapide vers l'avant aux images 32, 42, 51 et 69, plus
# deux images pour l'extension) tombent sur les contacts du serveur (ticks 5, 12, 19 et 31, CombatAction.ASSAULT).
# Chaque estoc garde sa vitesse d'origine sur cinq images ; les retraits entre eux sont etires.
def _thrusts(peaks, contacts, half=2 / 60, lead=2 / 60):
    anchors = []
    for peak, contact in zip(peaks, contacts):
        anchors += [(peak + lead - half, contact - half), (peak + lead + half, contact + half)]
    return anchors


# Vitesse maximale de la lame, en degres par image a 60 i/s : quelques images des clips de Forixaim font tourner
# la main de 60 a 150 degres d'un coup (coupe eclair), lues en jeu comme un saut. Seules ces images sont etirees,
# a vitesse continue ; les poses ne changent pas, le contact suit.
BLADE_LIMIT = 45.0
# Torsion d'un bras ou d'une jambe : au plus 20 degres par image vers celle de la source (continuous_twist).
TWIST_STEP = 20 * 3.141592653589793 / 180
# Pliage du coude au-dela duquel l'axe du pli est maintenu (radians, 140 degres).
FOLDED = 140 * 3.141592653589793 / 180

RETIME = {
    "assault": _thrusts([32 / 60, 42 / 60, 51 / 60, 69 / 60], [5 / 20, 12 / 20, 19 / 20, 31 / 20]),
}

# Espace du rig (X droite, Y devant, Z haut) -> espace « Blender » des exports existants (X gauche,
# Y derriere, Z haut), puis la matrice TO_MODEL de export_combat_commandes.py.
TO_MODEL = ((-1, 0, 0), (0, 0, -1), (0, -1, 0))
DOWN = (0.0, 0.0, -1.0)


# ------------------------------------------------------------------ algebre
def mul(a, b):
    return tuple(tuple(sum(a[r][k] * b[k][c] for k in range(3)) for c in range(3)) for r in range(3))


def tr(a):
    return tuple(tuple(a[c][r] for c in range(3)) for r in range(3))


def app(m, v):
    return tuple(sum(m[r][k] * v[k] for k in range(3)) for r in range(3))


def sub(a, b):
    return tuple(x - y for x, y in zip(a, b))


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def scale(a, s):
    return tuple(x * s for x in a)


def dot(a, b):
    return sum(x * y for x, y in zip(a, b))


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def norm(a):
    return sqrt(dot(a, a))


def unit(a):
    n = norm(a)
    return tuple(x / n for x in a) if n > 1e-9 else (0.0, 0.0, 0.0)


def axis_angle(axis, angle):
    x, y, z = unit(axis)
    from math import cos, sin
    c, s, t = cos(angle), sin(angle), 1 - cos(angle)
    return ((t * x * x + c, t * x * y - s * z, t * x * z + s * y),
            (t * x * y + s * z, t * y * y + c, t * y * z - s * x),
            (t * x * z - s * y, t * y * z + s * x, t * z * z + c))


def swing(a, b):
    """Plus petite rotation qui amene la direction a sur la direction b."""
    a, b = unit(a), unit(b)
    axis = cross(a, b)
    if norm(axis) < 1e-9:
        if dot(a, b) > 0:
            return ((1, 0, 0), (0, 1, 0), (0, 0, 1))
        other = (1, 0, 0) if abs(a[0]) < .9 else (0, 1, 0)
        return axis_angle(cross(a, other), 3.141592653589793)
    return axis_angle(axis, atan2(norm(axis), dot(a, b)))


def continuous_twist(candidate, previous, max_step):
    """Rotation de membre `candidate` tournee sur l'axe du membre (DOWN au repos) au plus pres de `previous`,
    puis ramenee vers sa propre torsion d'au plus `max_step` radians : la direction du membre ne change pas, sa
    torsion ne saute plus quand l'epaule, le coude et la main sont presque alignes (direction mal definie)."""
    if previous is None:
        return candidate
    a = mul(tr(previous), candidate)
    k = ((0.0, -DOWN[2], DOWN[1]), (DOWN[2], 0.0, -DOWN[0]), (-DOWN[1], DOWN[0], 0.0))
    ak = mul(a, k)
    closest = atan2(ak[0][0] + ak[1][1] + ak[2][2], a[0][0] + a[1][1] + a[2][2] - dot(DOWN, app(a, DOWN)))
    twist = closest + max(-max_step, min(max_step, -closest))
    return mul(candidate, axis_angle(DOWN, twist)) if abs(twist) > 1e-9 else candidate


def quat(w, x, y, z):
    return ((1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)),
            (2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)),
            (2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)))


def to_quat(m):
    """Quaternion (w, x, y, z) d'une matrice de rotation."""
    t = m[0][0] + m[1][1] + m[2][2]
    if t > 0:
        r = sqrt(1 + t) * 2
        return (r / 4, (m[2][1] - m[1][2]) / r, (m[0][2] - m[2][0]) / r, (m[1][0] - m[0][1]) / r)
    i = max(range(3), key=lambda k: m[k][k])
    j, k = (i + 1) % 3, (i + 2) % 3
    r = sqrt(1 + m[i][i] - m[j][j] - m[k][k]) * 2
    q = [0.0, 0.0, 0.0, 0.0]
    q[0] = (m[k][j] - m[j][k]) / r
    q[1 + i] = r / 4
    q[1 + j] = (m[j][i] + m[i][j]) / r
    q[1 + k] = (m[k][i] + m[i][k]) / r
    return tuple(q)


def slerp_matrix(a, b, u):
    from math import sin
    qa, qb = to_quat(a), to_quat(b)
    d = sum(x * y for x, y in zip(qa, qb))
    if d < 0:
        qb, d = tuple(-x for x in qb), -d
    if d > .9995:
        q = tuple(x + (y - x) * u for x, y in zip(qa, qb))
    else:
        theta = acos(d)
        q = tuple((sin((1 - u) * theta) * x + sin(u * theta) * y) / sin(theta) for x, y in zip(qa, qb))
    n = sqrt(sum(x * x for x in q))
    return quat(*(x / n for x in q))


def euler_xyz(m, previous=None):
    """Euler « XYZ » de mathutils (R = Rz . Ry . Rx) ; la branche la plus proche de la precedente."""
    sy = max(-1.0, min(1.0, -m[2][0]))
    y = __import__("math").asin(sy)
    if abs(sy) < .9999:
        x = atan2(m[2][1], m[2][2])
        z = atan2(m[1][0], m[0][0])
    else:
        x = atan2(-m[1][2], m[1][1])
        z = 0.0
    candidates = [(x, y, z)]
    pi = 3.141592653589793
    candidates.append((x + pi, pi - y, z + pi))
    out = []
    for c in candidates:
        if previous is None:
            out.append(c)
            continue
        out.append(tuple(v + round((p - v) / (2 * pi)) * 2 * pi for v, p in zip(c, previous)))
    if previous is None:
        return out[0]
    return min(out, key=lambda c: sum((v - p) ** 2 for v, p in zip(c, previous)))


def matrix_local(m):
    """Ancien format Epic Fight : matrice locale complete, en lignes, repos compris. Reorthonormee."""
    x = unit((m[0], m[4], m[8]))
    y = (m[1], m[5], m[9])
    y = unit(sub(y, scale(x, dot(x, y))))
    z = cross(x, y)
    return tuple(tuple(c[r] for c in (x, y, z)) for r in range(3)), (m[3], m[7], m[11])


# ------------------------------------------------------------------ lecture
def biped_armature(folder):
    """Armature d'un clip qui ne l'embarque pas : un autre clip du dossier, sinon celui du style Ronin."""
    for candidate in sorted(folder.glob("*.json")) + sorted(SOURCE.glob("*.json")):
        armature = json.loads(candidate.read_text(encoding="utf-8")).get("armature")
        if armature:
            return armature
    raise ValueError("aucune armature Armatures.BIPED pres de " + str(folder))


class Rig:
    def __init__(self, path, mirror=False):
        # mirror : clip vu dans un miroir (gauche et droite echanges), pour les coups de poing.
        self.mirror = mirror
        data = json.loads(Path(path).read_text(encoding="utf-8"))
        self.rest, self.parent = {}, {}

        def walk(node, parent):
            m = node["transform"]
            self.rest[node["name"]] = (((m[0], m[1], m[2]), (m[4], m[5], m[6]), (m[8], m[9], m[10])),
                                       (m[3], m[7], m[11]))
            self.parent[node["name"]] = parent
            for child in node.get("children", []):
                walk(child, node["name"])

        # Certains clips n'embarquent pas l'armature : c'est la meme pour tout le style (Armatures.BIPED).
        armature = data.get("armature") or biped_armature(Path(path).parent)
        for node in armature["hierarchy"]:
            walk(node, None)
        self.tracks = {joint["name"]: joint for joint in data["animation"]}
        self.length = max(joint["time"][-1] for joint in data["animation"])
        self.times = data["animation"][0]["time"]

    def local(self, name, time, posed=True):
        rest_r, rest_t = self.rest[name]
        track = self.tracks.get(name) if posed else None
        if track is None:
            return rest_r, rest_t
        times, frames = track["time"], track["transform"]
        if time <= times[0]:
            f = frames[0]
        elif time >= times[-1]:
            f = frames[-1]
        else:
            f = None
        if isinstance(f, list):
            return matrix_local(f)
        if f is None:
            hi = next(i for i, t in enumerate(times) if t >= time)
            lo = hi - 1
            u = (time - times[lo]) / (times[hi] - times[lo])
            a, b = frames[lo], frames[hi]
            if isinstance(a, list):
                return matrix_local([p + (r - p) * u for p, r in zip(a, b)])
            q = [p + (r - p) * u for p, r in zip(a["rot"], b["rot"])] if dot(a["rot"], b["rot"]) >= 0 else \
                [p + (-r - p) * u for p, r in zip(a["rot"], b["rot"])]
            n = sqrt(sum(v * v for v in q))
            f = {"rot": [v / n for v in q], "loc": [p + (r - p) * u for p, r in zip(a["loc"], b["loc"])]}
        r = quat(*f["rot"])
        return mul(rest_r, r), add(app(rest_r, f["loc"]), rest_t)

    def world_between_frames(self, time):
        """Pose entre deux images a 60 i/s, chaque os interpole dans le monde (orientation par slerp, position par la
        chaine) : interpoler les rotations locales fait tournoyer la lame quand un os de la chaine saute une image
        avant un autre (bras puis lame, dans le tour du Tachi)."""
        frame = time * 60
        first = int(frame)
        u = frame - first
        if u < 1e-6 or first / 60 >= self.length:
            return self.world(time)
        a, b = self.world(first / 60), self.world(min(self.length, (first + 1) / 60))
        out = {}

        def get(name):
            if name in out:
                return out[name]
            rotation = slerp_matrix(a[name][0], b[name][0], u)
            parent = self.parent[name]
            if parent is None:
                position = tuple(x + (y - x) * u for x, y in zip(a[name][1], b[name][1]))
            else:
                # Decalage de l'os dans le repere de son parent, interpole, puis replace sous le parent interpole.
                offsets = [app(tr(w[parent][0]), sub(w[name][1], w[parent][1])) for w in (a, b)]
                offset = tuple(x + (y - x) * u for x, y in zip(*offsets))
                pr, pt = get(parent)
                position = add(app(pr, offset), pt)
            out[name] = (rotation, position)
            return out[name]

        for name in self.rest:
            get(name)
        return out

    def world(self, time, posed=True):
        out = {}

        def get(name):
            if name in out:
                return out[name]
            r, t = self.local(name, time, posed)
            parent = self.parent[name]
            if parent is not None:
                pr, pt = get(parent)
                r, t = mul(pr, r), add(app(pr, t), pt)
            out[name] = (r, t)
            return out[name]

        for name in self.rest:
            get(name)
        if not self.mirror:
            return out
        # Symetrie par le plan X = 0 du rig : M r M et M t, avec M = diag(-1, 1, 1).
        flip = {"_R": "_L", "_L": "_R"}
        return {name[:-2] + flip[name[-2:]] if name[-2:] in flip else name:
                (tuple(tuple(-v if (i == 0) != (j == 0) else v for j, v in enumerate(row)) for i, row in enumerate(r)),
                 (-t[0], t[1], t[2]))
                for name, (r, t) in out.items()}


# ------------------------------------------------------------------ conversion
def to_model(m):
    return mul(mul(TO_MODEL, m), tr(TO_MODEL))


def vector(values):
    return [round(v, 4) + 0.0 for v in values]


def write(tracks, angles, name, rotation, key, channel="rotation"):
    value = euler_xyz(to_model(rotation), angles.get((name, channel)))
    angles[(name, channel)] = value
    x, y, z = map(degrees, value)
    tracks[name].setdefault(channel, {})[key] = vector((x, -y, -z))


def position(tracks, name, delta, key, channel="position"):
    x, y, z = app(TO_MODEL, scale(delta, PX))
    tracks[name].setdefault(channel, {})[key] = vector((-x, -y, z))


LIMBS = {
    # os du jeu: (articulation du haut, articulation du coude/genou, extremite)
    "arm_right": ("Arm_R", "Hand_R", "Tool_R"),
    "arm_left": ("Arm_L", "Hand_L", "Tool_L"),
    "leg_right": ("Thigh_R", "Leg_R", None),
    "leg_left": ("Thigh_L", "Leg_L", None),
}
LEG_LENGTH = .75  # hanche -> semelle du modele du jeu, en blocs


def tip(world, rest_world, limb):
    upper, lower, end = LIMBS[limb]
    if end is not None:
        return world[end][1]
    # Pas d'articulation de pied : le tibia garde sa longueur de repos.
    length = norm(sub(rest_world[upper][1], rest_world[lower][1]))
    return add(world[lower][1], app(world[lower][0], app(tr(rest_world[lower][0]), (0.0, 0.0, -length))))


def monotone(points):
    """Interpolation cubique monotone (Fritsch-Carlson) par des points (x, y) croissants : vitesse continue."""
    xs = [p[0] for p in points]
    ys = [p[1] for p in points]
    n = len(points)
    slopes = [(ys[i + 1] - ys[i]) / (xs[i + 1] - xs[i]) for i in range(n - 1)]
    tangents = [slopes[0]] + [0.0 if a * b <= 0 else 2 * a * b / (a + b) for a, b in zip(slopes, slopes[1:])] + [slopes[-1]]

    def f(x):
        if x <= xs[0]:
            return ys[0] + (x - xs[0]) * tangents[0]
        if x >= xs[-1]:
            return ys[-1] + (x - xs[-1]) * tangents[-1]
        i = max(k for k in range(n - 1) if xs[k] <= x)
        h = xs[i + 1] - xs[i]
        t = (x - xs[i]) / h
        return ((2 * t ** 3 - 3 * t ** 2 + 1) * ys[i] + (t ** 3 - 2 * t ** 2 + t) * h * tangents[i]
                + (-2 * t ** 3 + 3 * t ** 2) * ys[i + 1] + (t ** 3 - t ** 2) * h * tangents[i + 1])
    return f


def rotation_angle(a, b):
    """Angle en degres de la rotation qui mene la matrice a a la matrice b."""
    m = mul(b, tr(a))
    return degrees(acos(max(-1.0, min(1.0, (m[0][0] + m[1][1] + m[2][2] - 1) / 2))))


LIMITED = ("Chest", "Arm_R", "Hand_R", "Tool_R", "Arm_L", "Hand_L")


def fold(world, upper, lower, end):
    """Angle du coude en degres : 0 bras tendu."""
    a, b = unit(sub(world[lower][1], world[upper][1])), unit(sub(world[end][1], world[lower][1]))
    return degrees(acos(max(-1.0, min(1.0, dot(a, b)))))


def speed_limited(rig, start, last, limit):
    """Points (instant produit, instant source) qui etirent les images ou le buste, un bras, une main ou la lame
    tourne de plus de `limit` degres."""
    step, parts = 1 / 60, 6
    points, out = [(0.0, start)], 0.0
    t = start
    while t < last - 1e-9:
        nxt = min(last, t + step)
        # Vitesse la plus forte dans l'image, mesuree sur la pose interpolee que le clip produit montrera.
        turn, w = 0.0, rig.world_between_frames(t)
        for k in range(1, parts + 1):
            n = rig.world_between_frames(t + (nxt - t) * k / parts)
            change = max(rotation_angle(w[b][0], n[b][0]) for b in LIMITED)
            # Pliage du coude, mesure sur les positions.
            change = max([change] + [abs(fold(n, *j) - fold(w, *j)) for j in (LIMBS["arm_right"], LIMBS["arm_left"])])
            turn, w = max(turn, change * parts), n
        out += (nxt - t) * max(1.0, turn / limit)
        points.append((out, nxt))
        t = nxt
    return points


def convert(path, contact=None, trail=None, start=0.0, snap=1.0, stop=None, mirror=False, retime=None, limit=None,
            twist=None, keep_drift=False):
    """Clip Epic Fight `path` lu de `start` a `stop` (sa fin si None), en secondes, au besoin en miroir.
    battle_arts_fists_to_bedrock.py en tire ainsi les morceaux de l'Assaut aux poings. `retime` : points
    (instant source, instant produit) ; le clip produit commence a `start` et finit a vitesse d'origine."""
    # sword_poses.py passe son propre rig (pose_rig.PoseRig), et garde l'elan du bassin (`keep_drift`).
    rig = path if hasattr(path, "world") else Rig(path, mirror)
    rest = rig.world(0, posed=False)
    tracks = {b: {} for b in ("root", "body", "head", "arm_right", "arm_left", "leg_right", "leg_left", "weapon")}
    angles = {}
    root0 = rig.world(start)["Root"][1]
    step = 1 / 60
    last = rig.length if stop is None else min(stop, rig.length)
    length = last - start
    source_time = None
    if retime:
        points = [(0.0, start)] + [(out, src) for src, out in retime]
        points.append((points[-1][0] + last - points[-1][1], last))
    elif limit:
        points = speed_limited(rig, start, last, limit)
    if retime or limit:
        source_time = monotone(points)
        length = points[-1][0]
    count = int(round(length / step))
    previous = {}
    for i in range(count + 1):
        key = "%.4f" % min(length, i * step)
        time = min(rig.length, start + i * step) if source_time is None else min(last, source_time(i * step))
        w = rig.world_between_frames(time) if twist and not mirror else rig.world(time)
        drift = sub(w["Root"][1], root0)
        drift = (0.0, 0.0, 0.0) if keep_drift else (drift[0], drift[1], 0.0)

        def delta_r(name):
            return mul(w[name][0], tr(rest[name][0]))

        def moved(name):
            return sub(sub(w[name][1], drift), rest[name][1])

        position(tracks, "root", (0.0, 0.0, w["Root"][1][2] - rest["Root"][1][2]), key)
        # Buste : orientation de Chest, cou (articulation Head) comme pivot du torse vanilla.
        write(tracks, angles, "body", delta_r("Chest"), key)
        position(tracks, "body", moved("Head"), key)
        write(tracks, angles, "head", delta_r("Head"), key)
        position(tracks, "head", moved("Head"), key)
        straight, forearm = {}, {}
        for limb, (upper, lower, _) in LIMBS.items():
            d = delta_r(upper)
            shoulder = w[upper][1]
            end = tip(w, rest, limb)
            elbow = w[lower][1]
            rest_dir = app(d, DOWN)
            # Membre droit : le cube pointe vers l'extremite.
            s = mul(swing(rest_dir, sub(end, shoulder)), d)
            if twist:
                s = continuous_twist(s, previous.get(limb), twist)
                previous[limb] = s
            straight[limb] = s
            write(tracks, angles, limb, s, key)
            hip = shoulder
            if limb.startswith("leg"):
                reach = sub(end, shoulder)
                if norm(reach) > 1e-6:
                    hip = sub(end, scale(unit(reach), LEG_LENGTH))
                position(tracks, limb, sub(sub(shoulder, drift), rest[upper][1]), key, "position_bent")
            position(tracks, limb, sub(sub(hip, drift), rest[upper][1]), key)
            # Membre plie : haut aligne sur l'os, pliage de la moitie basse en axe * angle local.
            upper_dir = unit(sub(elbow, shoulder))
            lower_dir = unit(sub(end, elbow))
            u = mul(swing(rest_dir, upper_dir), d)
            if twist:
                u = continuous_twist(u, previous.get(limb + "_bent"), twist)
                previous[limb + "_bent"] = u
            write(tracks, angles, limb, u, key, "rotation_bent")
            axis = cross(upper_dir, lower_dir)
            angle = atan2(norm(axis), dot(upper_dir, lower_dir))
            if norm(axis) < 1e-6:
                bend = (0.0, 0.0, 0.0)
                forearm[limb] = u
            else:
                local = app(tr(u), unit(axis))
                fold = previous.get(limb + "_fold")
                if twist and fold is not None and angle > 1.5708 and dot(local, fold) < 0:
                    # Coude replie au-dela de l'alignement : meme rotation, ecrite dans le sens du pliage precedent
                    # (theta autour de n = 360 - theta autour de -n). Sinon le pliage change de signe d'une cle a
                    # l'autre et son interpolation repasse par un bras tendu.
                    axis, angle, local = scale(axis, -1), 2 * 3.141592653589793 - angle, scale(local, -1)
                if twist and fold is not None and angle > FOLDED:
                    # Coude replie presque a fond : l'axe du pli n'est plus defini (avant-bras le long du bras) et
                    # tournait d'une cle a l'autre. Il garde l'axe precedent, d'autant plus que le pli est profond.
                    keep = min(1.0, (angle - FOLDED) / (3.141592653589793 - FOLDED))
                    local = unit(add(scale(local, 1 - keep), scale(fold, keep)))
                    axis = app(u, local)
                if twist:
                    previous[limb + "_fold"] = local
                forearm[limb] = mul(axis_angle(axis, angle), u)
                bend = scale(app(TO_MODEL, local), degrees(angle))
            tracks[limb].setdefault("bend", {})[key] = vector(bend)
        blade = delta_r("Tool_R")
        write(tracks, angles, "weapon", mul(tr(straight["arm_right"]), blade), key)
        write(tracks, angles, "weapon", mul(tr(forearm["arm_right"]), blade), key, "rotation_bent")
    if retime:
        # Contact : le premier estoc recale, en temps du clip produit.
        impact = (retime[0][1] + retime[1][1]) / 2 / length
        contact = start + impact * length
    else:
        if contact is None:
            contact = (trail[0] + trail[1]) / 2 if trail else peak(rig)
        out = contact - start
        if source_time is not None:
            low, high = 0.0, length
            for _ in range(60):
                out = (low + high) / 2
                low, high = (out, high) if source_time(out) < contact else (low, out)
        impact = out / length
    return {
        "animation_length": round(length, 4),
        "impact_progress": round(impact, 6),
        "time_snap": snap,
        "bones": tracks,
    }, contact


def peak(rig):
    """Instant ou la pointe de la lame va le plus vite."""
    best, when, last = -1.0, rig.length / 2, None
    for i in range(int(rig.length * 60) + 1):
        t = i / 60
        r, p = rig.world(t)["Tool_R"]
        # La lame sort de Tool_R le long de son -Z local (pointe devant la main au repos).
        point = add(p, app(r, (0.0, 0.0, -1.0)))
        if last is not None and norm(sub(point, last)) > best:
            best, when = norm(sub(point, last)), t
        last = point
    return when


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--source", default=str(BATTLE_ARTS), help="dossier des styles Battle Arts telecharges")
    parser.add_argument("--out", default=str(OUTPUT))
    args = parser.parse_args()
    source = Path(args.source)
    clips = {}
    for slot, (clip_name, contact, start, snap) in CLIPS.items():
        style, name = clip_name.split("/")
        trail = None
        data = source / style / "data" / (name + ".json")
        if data.exists():
            effects = json.loads(data.read_text(encoding="utf-8")).get("trail_effects", [])
            if effects:
                trail = (effects[0]["start_time"], effects[0]["end_time"])
        clip, hit = convert(source / style / (name + ".json"), contact, trail, start, snap, retime=RETIME.get(slot),
                            limit=None if slot in RETIME else BLADE_LIMIT, twist=TWIST_STEP)
        clip["playback_rate"] = RETIMED_RATE if slot in RETIME else PLAYBACK_RATE
        clips["animation.combat.sword." + slot] = clip
        print("%-11s <- %-30s %5.1f ticks, contact %.2f s (%.3f)"
              % (slot, clip_name, clip["animation_length"] * 20, hit, clip["impact_progress"]))
    rows = ["    %s: %s" % (json.dumps(n), json.dumps(c, separators=(",", ":"))) for n, c in clips.items()]
    Path(args.out).write_text('{\n  "format_version": "1.8.0",\n  "credits": ' + json.dumps(CREDITS) + ',\n  "animations": {\n'
                              + ",\n".join(rows) + "\n  }\n}\n", encoding="utf-8")
    print("ecrit", args.out)


if __name__ == "__main__":
    main()
