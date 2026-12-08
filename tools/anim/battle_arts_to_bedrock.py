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
CLIPS = {
    "horizontal": ("ronin_uchigatana/auto1", None, 0, 1.4),       # degaine accroupi, coupe a plat
    "reverse": ("duelist_sword/auto2", None, 0, 1.4),             # revers ample, bras tendu
    "diagonal": ("ronin_tachi/auto1", None, 1 / 60, 1.4),         # armee haute, coupe en diagonale
    "circular": ("ronin_tachi/innate", .40, 1 / 60, 1.2),         # rafale de coupes dans tous les sens
    "cleave": ("ronin_uchigatana/flash_cleave", None, 0, 1.4),    # coupe eclair qui traverse
    "assault": ("duelist_sword/quadsting", .62, 0, 1.0),          # quatre estocs en fente
    "projection": ("duelist_sword/auto3", None, 0, 1.4),          # coupe montante qui souleve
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


def quat(w, x, y, z):
    return ((1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)),
            (2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)),
            (2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)))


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


def convert(path, contact=None, trail=None, start=0.0, snap=1.0, stop=None, mirror=False):
    """Clip Epic Fight `path` lu de `start` a `stop` (sa fin si None), en secondes, au besoin en miroir.
    battle_arts_fists_to_bedrock.py en tire ainsi les morceaux de l'Assaut aux poings."""
    rig = Rig(path, mirror)
    rest = rig.world(0, posed=False)
    tracks = {b: {} for b in ("root", "body", "head", "arm_right", "arm_left", "leg_right", "leg_left", "weapon")}
    angles = {}
    root0 = rig.world(start)["Root"][1]
    step = 1 / 60
    length = (rig.length if stop is None else min(stop, rig.length)) - start
    count = int(round(length / step))
    for i in range(count + 1):
        key = "%.4f" % min(length, i * step)
        time = min(rig.length, start + i * step)
        w = rig.world(time)
        drift = sub(w["Root"][1], root0)
        drift = (drift[0], drift[1], 0.0)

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
            write(tracks, angles, limb, u, key, "rotation_bent")
            axis = cross(upper_dir, lower_dir)
            angle = atan2(norm(axis), dot(upper_dir, lower_dir))
            if norm(axis) < 1e-6:
                bend = (0.0, 0.0, 0.0)
                forearm[limb] = u
            else:
                forearm[limb] = mul(axis_angle(axis, angle), u)
                local = app(tr(u), unit(axis))
                bend = scale(app(TO_MODEL, local), degrees(angle))
            tracks[limb].setdefault("bend", {})[key] = vector(bend)
        blade = delta_r("Tool_R")
        write(tracks, angles, "weapon", mul(tr(straight["arm_right"]), blade), key)
        write(tracks, angles, "weapon", mul(tr(forearm["arm_right"]), blade), key, "rotation_bent")
    if contact is None:
        contact = (trail[0] + trail[1]) / 2 if trail else peak(rig)
    return {
        "animation_length": round(length, 4),
        "impact_progress": round((contact - start) / length, 6),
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
        clip, hit = convert(source / style / (name + ".json"), contact, trail, start, snap)
        clips["animation.combat.sword." + slot] = clip
        print("%-11s <- %-30s %5.1f ticks, contact %.2f s (%.3f)"
              % (slot, clip_name, clip["animation_length"] * 20, hit, clip["impact_progress"]))
    rows = ["    %s: %s" % (json.dumps(n), json.dumps(c, separators=(",", ":"))) for n, c in clips.items()]
    Path(args.out).write_text('{\n  "format_version": "1.8.0",\n  "credits": ' + json.dumps(CREDITS) + ',\n  "animations": {\n'
                              + ",\n".join(rows) + "\n  }\n}\n", encoding="utf-8")
    print("ecrit", args.out)


if __name__ == "__main__":
    main()
