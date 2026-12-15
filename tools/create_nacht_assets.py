"""Modeles, textures et clips qui manquaient a Nacht (docs/gameplay/NACHT.md, section 2).

    python3 tools/create_nacht_assets.py            ecrit geo, textures, animations et sources .bbmodel

Les six corps de Nacht (nacht_faust, nacht_unite_*) sont dessines dans Blockbench par tools/blockbench/*.js : ce script
n'y ecrit que les clips. Le corps a quatre demons garde ici ses clips ; ses cubes et sa texture ne sont plus ecrits. Espace des modeles : celui de
Blockbench, en pixels, le personnage regarde vers -Z, sa droite est vers +X. Aucune dependance.
"""

from pathlib import Path
from uuid import uuid5, NAMESPACE_URL
import base64
import json
import math
import struct
import zlib

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/blackclover"
SOURCES = ROOT / "blockbench"
FACES = ("north", "east", "south", "west", "up", "down")
SIZE, CELL = 256, 32


def uid(*parts):
    return str(uuid5(NAMESPACE_URL, "blackclover/nacht/" + "/".join(map(str, parts))))


# ------------------------------------------------------------------------------------------------ png

def png(rows):
    def chunk(kind, payload):
        return struct.pack("!I", len(payload)) + kind + payload + struct.pack("!I", zlib.crc32(kind + payload))

    header = struct.pack("!2I5B", len(rows[0]), len(rows), 8, 6, 0, 0, 0)
    image = b"".join(b"\0" + bytes(c for pixel in row for c in pixel) for row in rows)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(image, 9)) + chunk(b"IEND", b"")


def read_png(path):
    data = path.read_bytes()
    at, idat, palette, alpha = 8, b"", None, b""
    while at < len(data):
        length = struct.unpack("!I", data[at:at + 4])[0]
        kind, body = data[at + 4:at + 8], data[at + 8:at + 8 + length]
        if kind == b"IHDR":
            width, height, depth, color = struct.unpack("!2I2B", body[:10])
        elif kind == b"IDAT":
            idat += body
        elif kind == b"PLTE":
            palette = [tuple(body[i:i + 3]) for i in range(0, len(body), 3)]
        elif kind == b"tRNS":
            alpha = body
        at += length + 12
    assert depth == 8, path
    step = {6: 4, 2: 3, 3: 1}[color]
    raw, stride, rows, last = zlib.decompress(idat), width * step, [], bytearray(width * step)
    for y in range(height):
        mode, line = raw[y * (stride + 1)], bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride):
            a = line[i - step] if i >= step else 0
            b, c = last[i], last[i - step] if i >= step else 0
            p = a + b - c
            paeth = a if abs(p - a) <= abs(p - b) and abs(p - a) <= abs(p - c) else b if abs(p - b) <= abs(p - c) else c
            line[i] = (line[i] + (0, a, b, (a + b) // 2, paeth)[mode]) & 255
        last = line
        if color == 6:
            rows.append([tuple(line[i:i + 4]) for i in range(0, stride, 4)])
        elif color == 2:
            rows.append([tuple(line[i:i + 3]) + (255,) for i in range(0, stride, 3)])
        else:
            rows.append([palette[v] + (alpha[v] if v < len(alpha) else 255,) for v in line])
    return rows


# ------------------------------------------------------------------------------------------------ matieres

INK, NIGHT, DUSK, EDGE = (9, 10, 16), (17, 18, 27), (32, 35, 48), (143, 166, 200)


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def noise(x, y, seed=0):
    n = (x * 374761393 + y * 668265263 + seed * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1103515245) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 1023) / 1023


def framed(base, light, dark, width=2):
    """Arete claire en haut, sombre en bas : la lecture des volumes des quatre Unions."""
    def paint(x, y):
        if y < width * 2:
            return light
        if y >= CELL - width * 2:
            return dark
        return base(x, y)
    return paint


def streaks(dark, lit, gap=7, seed=1):
    def paint(x, y):
        stripe = (x + int(3 * noise(x // gap, 0, seed))) % gap < 2 and y > 4 + 16 * noise(x // gap, 1, seed)
        return lit if stripe else dark
    return paint


def flat(color, seed=3, amount=.06):
    return lambda x, y: mix(color, (0, 0, 0) if noise(x // 4, y // 4, seed) < .5 else (255, 255, 255), amount)


def brick(x, y):
    row = y // 8
    return INK if y % 8 == 7 or (x + (row % 2) * 8) % 16 == 15 else mix((52, 54, 72), (74, 77, 98), noise(x // 16, row, 5))


def shield(x, y):
    """Plaque du bouclier d'Equus : cadre gris, fond noir, eclats blancs."""
    if min(x, y, 31 - x, 31 - y) < 3:
        return (92, 95, 112)
    marks = ((10, 6, 14, 14), (14, 10, 18, 22), (18, 18, 22, 27), (8, 8, 10, 13), (22, 5, 24, 12))
    if any(a <= x < c and b <= y < d for a, b, c, d in marks):
        return (198, 200, 208)
    return (24, 27, 36)


def horn(x, y):
    return mix((26, 26, 34), (66, 68, 84), .9 if y % 8 < 2 else .25 * noise(x // 4, y // 4, 7))


def feather(x, y):
    shade = mix(NIGHT, DUSK, .7 if (x // 4) % 2 else .1)
    return EDGE if y > 27 and (x // 4) % 2 else shade


def stripes(x, y):
    return (222, 222, 226) if (y // 5 + (x < 16) * (x // 5) + (x >= 16) * ((31 - x) // 5)) % 2 else (24, 24, 32)


def blade(x, y):
    if y < 4 or y >= 28:
        return EDGE
    return mix(INK, DUSK, .5 + .5 * math.sin(x * .5 + y * .9) if 12 < y < 20 else .1)


def runes(x, y):
    glyphs = ("10110", "11010", "01101", "10011", "11101")
    column, row = (x - 4) // 5, (y - 3) // 5
    if not (0 <= column < 5 and 0 <= row < 5) or (y - 3) % 5 == 4 or (x - 4) % 5 == 4:
        return (30, 32, 44)
    lit = glyphs[row][column] == "1" and ((x - 4) % 5 in (0, 1) or (y - 3) % 5 == (row + column) % 4)
    return (150, 190, 232) if lit else (30, 32, 44)


def stone(x, y):
    crack = abs((x * 2 + y + int(6 * noise(y // 4, 3, 9))) % 31 - 15) < 1
    return INK if crack else mix((26, 27, 37), (48, 50, 66), noise(x // 4, y // 4, 11))


# Nom -> (case de la texture 8x8, matiere, emissif). Les cases 0 a 23 sont celles de la texture de Canis.
TILES = {
    "shadow": (24, framed(streaks(INK, NIGHT), DUSK, (4, 4, 8)), False),
    "cloth": (25, framed(streaks(NIGHT, DUSK, 9, 4), (60, 66, 86), INK), False),
    "rim": (26, framed(streaks(INK, NIGHT), EDGE, INK, 1), False),
    "shield": (27, shield, False),
    "steel": (28, framed(flat((104, 108, 126)), (152, 156, 174), (58, 60, 74)), False),
    "horn": (29, horn, False),
    "bone": (30, framed(flat((206, 200, 184)), (232, 228, 214), (140, 134, 120)), False),
    "brick": (31, brick, False),
    "feather": (32, feather, False),
    "stripes": (33, stripes, False),
    "crimson": (34, framed(flat((128, 34, 48)), (170, 58, 70), (72, 16, 28)), False),
    "blade": (35, blade, False),
    "runes": (36, runes, True),
    "stone": (37, framed(stone, (66, 70, 90), INK), False),
    "maw": (38, flat((36, 8, 16)), False),
    "eye_ice": (39, flat((158, 206, 255), 3, .02), True),
    "eye_red": (40, flat((240, 52, 58), 3, .02), True),
    "eye_gold": (41, flat((250, 196, 64), 3, .02), True),
    "eye_teal": (42, flat((92, 226, 208), 3, .02), True),
}


def uv(tile):
    cell = TILES[tile][0] if isinstance(tile, str) else tile
    return cell % 8 * 8, cell // 8 * 8


def atlas(base=None):
    rows = [list(row) for row in base] if base else [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    glow = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for cell, paint, lit in TILES.values():
        for y in range(CELL):
            for x in range(CELL):
                px, py = cell % 8 * CELL + x, cell // 8 * CELL + y
                color = tuple(paint(x, y)) + (255,)
                rows[py][px] = color
                if lit and (cell != TILES["runes"][0] or color[2] > 200):
                    glow[py][px] = color
    return rows, glow


# ------------------------------------------------------------------------------------------------ modele

class Model:
    def __init__(self, name, bounds=(3, 3.5)):
        self.name, self.bounds, self.bones, self.clips, self.base = name, bounds, {}, {}, None
        self.bone("root", None, (0, 0, 0))

    def bone(self, name, parent, pivot, rotation=(0, 0, 0)):
        self.bones[name] = {"parent": parent, "pivot": pivot, "rotation": rotation, "cubes": []}
        return name

    def cube(self, bone, start, end, tile, rotation=None, origin=None, faces=None):
        low, high = zip(*[(min(a, b), max(a, b)) for a, b in zip(start, end)])
        centre = tuple((a + b) / 2 for a, b in zip(low, high))
        tiles = {face: uv((faces or {}).get(face, tile)) + (8, 8) for face in FACES}
        self.bones[bone]["cubes"].append({"from": low, "to": high, "uv": tiles, "rotation": rotation,
                                          "origin": origin or centre, "name": f"{bone}_{len(self.bones[bone]['cubes'])}"})

    def pair(self, bone, start, end, tile, rotation=None, origin=None, faces=None, sides=None):
        """Le cube et son reflet. {@code sides} : os de droite (+X) et de gauche."""
        right, left = sides or (bone, bone)
        self.cube(right, start, end, tile, rotation, origin, faces)
        flip = lambda p: (-p[0], p[1], p[2])
        self.cube(left, flip(start), flip(end), tile, rotation and (rotation[0], -rotation[1], -rotation[2]),
                  origin and flip(origin), faces)

    def chain(self, bone, points, sizes, tile, mirror=False):
        """Suite de cubes le long de points : cornes, queues, doigts."""
        for i in range(len(points) - 1):
            a, b = points[i], points[i + 1]
            s = sizes[i] / 2
            start = tuple(min(p, q) - s * (1 if axis != 1 else .4) for axis, (p, q) in enumerate(zip(a, b)))
            end = tuple(max(p, q) + s * (1 if axis != 1 else .4) for axis, (p, q) in enumerate(zip(a, b)))
            (self.pair if mirror else self.cube)(bone, start, end, tile)

    def clip(self, name, length, keys, loop=None):
        """keys : os -> {"rotation" | "position" | "scale": [(temps, (x, y, z)), ...]}, deja en signes GeckoLib."""
        self.clips[name] = (length, loop, keys)

    # -------------------------------------------------------------------------------------- ecriture

    def write(self):
        geo = {"format_version": "1.12.0", "minecraft:geometry": [{
            "description": {"identifier": f"geometry.{self.name}", "texture_width": 64, "texture_height": 64,
                            "visible_bounds_width": self.bounds[0], "visible_bounds_height": self.bounds[1],
                            "visible_bounds_offset": [0, self.bounds[1] / 2, 0]},
            "bones": [self.geo_bone(name, bone) for name, bone in self.bones.items()]}]}
        save(ASSETS / f"geo/{self.name}.geo.json", geo)
        rows, glow = atlas(self.base)
        (ASSETS / f"textures/entity/{self.name}.png").write_bytes(png(rows))
        (ASSETS / f"textures/entity/{self.name}_glowmask.png").write_bytes(png(glow))
        save(ASSETS / f"animations/{self.name}.animation.json",
             {"format_version": "1.8.0", "animations": {f"animation.{k}": bedrock(*v) for k, v in self.clips.items()}})
        save(SOURCES / f"{self.name}.bbmodel", self.bbmodel(rows))

    def write_clips(self):
        """Clips seulement, pour un corps redessine dans Blockbench : export GeckoLib et source .bbmodel."""
        save(ASSETS / f"animations/{self.name}.animation.json",
             {"format_version": "1.8.0", "animations": {f"animation.{k}": bedrock(*v) for k, v in self.clips.items()}})
        source = SOURCES / f"{self.name}.bbmodel"
        model = json.loads(source.read_text(encoding="utf-8"))
        bones = {g["name"]: g["uuid"] for g in model["groups"]}
        model["animations"] = [blockbench(self.name, clip, *value, bones) for clip, value in self.clips.items()]
        source.write_text(json.dumps(model, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")

    @staticmethod
    def geo_bone(name, bone):
        out = {"name": name}
        if bone["parent"]:
            out["parent"] = bone["parent"]
        x, y, z = bone["pivot"]
        out["pivot"] = clean([-x, y, z])
        if any(bone["rotation"]):
            rx, ry, rz = bone["rotation"]
            out["rotation"] = clean([-rx, -ry, rz])
        if bone["cubes"]:
            out["cubes"] = []
            for cube in bone["cubes"]:
                low, high = cube["from"], cube["to"]
                item = {"origin": clean([-high[0], low[1], low[2]]), "size": clean([b - a for a, b in zip(low, high)])}
                if cube["rotation"] and any(cube["rotation"]):
                    rx, ry, rz = cube["rotation"]
                    ox, oy, oz = cube["origin"]
                    item["pivot"], item["rotation"] = clean([-ox, oy, oz]), clean([-rx, -ry, rz])
                item["uv"] = {face: {"uv": [u, v], "uv_size": [w, h]} if face not in ("up", "down")
                              else {"uv": [u + w, v + h], "uv_size": [-w, -h]} for face, (u, v, w, h) in cube["uv"].items()}
                out["cubes"].append(item)
        return out

    def bbmodel(self, rows):
        elements, groups, nodes, roots = [], [], {}, []
        for name, bone in self.bones.items():
            key = uid(self.name, name)
            groups.append({"name": name, "uuid": key, "export": True, "visibility": True, "origin": clean(bone["pivot"]),
                           "rotation": clean(bone["rotation"]), "color": 0, "children": [], "isOpen": False})
            nodes[name] = {"uuid": key, "isOpen": False, "children": []}
            (nodes[bone["parent"]]["children"] if bone["parent"] else roots).append(nodes[name])
            for cube in bone["cubes"]:
                cube_key = uid(self.name, name, cube["name"])
                elements.append({"name": cube["name"], "type": "cube", "uuid": cube_key, "box_uv": False, "export": True,
                                 "from": clean(cube["from"]), "to": clean(cube["to"]), "autouv": 0, "color": 0,
                                 "origin": clean(cube["origin"]), "rotation": clean(cube["rotation"] or (0, 0, 0)),
                                 "faces": {face: {"uv": [u, v, u + w, v + h], "texture": 0}
                                           for face, (u, v, w, h) in cube["uv"].items()}})
                nodes[name]["children"].append(cube_key)
        return {"meta": {"format_version": "5.0", "model_format": "bedrock", "box_uv": False}, "name": self.name,
                "model_identifier": self.name, "visible_box": [self.bounds[0], self.bounds[1], self.bounds[1] / 2],
                "resolution": {"width": 64, "height": 64}, "elements": elements, "groups": groups, "outliner": roots,
                "textures": [{"name": f"{self.name}.png", "id": "0", "width": SIZE, "height": SIZE, "uv_width": 64,
                              "uv_height": 64, "uuid": uid(self.name, "texture"), "visible": True, "internal": True,
                              "source": "data:image/png;base64," + base64.b64encode(png(rows)).decode()}],
                "animations": [blockbench(self.name, k, *v, {n: uid(self.name, n) for n in self.bones})
                               for k, v in self.clips.items()]}


def clean(values):
    return [int(v) if float(v).is_integer() else round(v, 3) for v in values]


def save(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")


def stamp(time):
    return f"{time:.4f}".rstrip("0").rstrip(".") if not float(time).is_integer() else f"{time:.1f}"


def bedrock(length, loop, keys):
    out = {"loop": True} if loop else {}
    out["animation_length"] = length
    out["bones"] = {bone: {channel: {stamp(t): {"post": clean(v), "lerp_mode": "catmullrom"} for t, v in frames}
                           for channel, frames in channels.items()} for bone, channels in keys.items()}
    return out


def blockbench(model, name, length, loop, keys, bones):
    """Blockbench garde les signes de son espace : x et y des rotations, x des positions y sont inverses."""
    sign = {"rotation": (-1, -1, 1), "position": (-1, 1, 1), "scale": (1, 1, 1)}
    animators = {}
    for bone, channels in keys.items():
        frames = [{"channel": channel, "uuid": uid(model, name, bone, channel, t), "time": t, "color": -1,
                   "interpolation": "catmullrom",
                   "data_points": [dict(zip("xyz", (str(c) for c in clean([a * b for a, b in zip(v, sign[channel])]))))]}
                  for channel, track in channels.items() for t, v in track]
        animators[bones[bone]] = {"name": bone, "type": "bone", "keyframes": frames}
    return {"uuid": uid(model, name), "name": f"animation.{name}", "loop": "loop" if loop else "once", "override": False,
            "length": length, "snapping": 20, "animators": animators}


# ------------------------------------------------------------------------------------------------ clips des corps

def pose(body=(0, 0, 0), right=(0, 0, 0), left=(0, 0, 0), head=(0, 0, 0), leg_r=(0, 0, 0), leg_l=(0, 0, 0),
         drop=0.0, slide=0.0, weapon=None):
    """Pose du personnage, cotes reels. Bras et jambes : (leve vers l'avant, tourne vers l'interieur, ecarte).
    Buste et tete : (penche vers l'avant, tourne vers sa gauche, incline)."""
    return {"body": body, "right": right, "left": left, "head": head, "leg_r": leg_r, "leg_l": leg_l,
            "drop": drop, "slide": slide, "weapon": weapon}


def humanoid(frames, crossed=True, loop=False):
    """Suite (temps, pose) vers les pistes d'os. {@code crossed} : les os de Nacht nommes a l'envers."""
    names = {"right": "arm_left", "left": "arm_right", "leg_r": "leg_left", "leg_l": "leg_right"} if crossed \
        else {"right": "arm_right", "left": "arm_left", "leg_r": "leg_right", "leg_l": "leg_left"}
    keys = {}
    for t, p in frames:
        for part in ("body", "head", "right", "left", "leg_r", "leg_l"):
            a, b, c = p[part]
            if part in ("body", "head"):
                value = (a, -b, c)
            else:
                side = 1 if part in ("right", "leg_r") else -1
                value = (-a, -b * side, c * side)
            keys.setdefault(names.get(part, part), {}).setdefault("rotation", []).append((t, value))
        keys.setdefault("root", {}).setdefault("position", []).append((t, (0, p["drop"], p["slide"])))
        if p["weapon"]:
            keys.setdefault("weapon", {}).setdefault("rotation", []).append((t, p["weapon"]))
    return frames[-1][0], loop, keys


REST = pose(right=(0, 0, 3), left=(0, 0, 3))
KNEEL = dict(leg_r=(-58, 0, 0), leg_l=(62, 0, 0), drop=-5.5)
CLAW = dict(right=(66, 12, 34), left=(66, 12, 34))


def spell_clips():
    """Un clip par sort, cale sur les ticks de ShadowCombat et de FourDevilsTimeline."""
    slash = lambda side, t: (t, pose((18, 34 * side, 0), **{"right" if side > 0 else "left": (84, 40, -8),
                                                           "left" if side > 0 else "right": (-34, 0, 26)},
                                     leg_r=(-24 * side, 0, 4), leg_l=(24 * side, 0, 4), drop=-1.5))
    charge = [(0, REST), (.5, pose((10, 0, 0), (24, 0, 22), (24, 0, 22), (16, 0, 0), drop=-1)),
              (2, pose((-4, 0, 0), (34, 0, 44), (34, 0, 44), (-8, 0, 0)))]
    return {
        # Tick 5 : sous l'ombre ; tick 8 : derriere la cible, griffes devant.
        "shadow_dive": humanoid([(0, REST), (.1, pose((20, 0, 0), (40, 0, 14), (40, 0, 14), (10, 0, 0), (-30, 0, 4), (34, 0, 4), -4)),
                                 (.25, pose((34, 0, 0), (60, 0, 10), (60, 0, 10), (20, 0, 0), (-40, 0, 4), (44, 0, 4), -34)),
                                 (.4, pose((30, 0, 0), (70, 0, 10), (-30, 0, 20), (10, 0, 0), (-40, 0, 4), (44, 0, 4), -30)),
                                 (.55, pose((14, -26, 0), (118, 10, 6), (-34, 0, 24), (0, 18, 0), (-30, 0, 4), (32, 0, 4), -2)),
                                 (.7, pose((22, 20, 0), (46, 34, 0), (-20, 0, 24), (0, -14, 0), (-28, 0, 4), (30, 0, 4), -2)),
                                 (1, REST)]),
        # Tick 7 : la paume touche le sol.
        "shadow_bind": humanoid([(0, REST), (.2, pose((-10, -12, 0), (136, 0, 14), (20, 0, 26), (-6, 0, 0))),
                                 (.35, pose((40, 8, 0), (52, 6, 4), (-28, 0, 30), (-24, 0, 0), **KNEEL)),
                                 (.8, pose((40, 8, 0), (52, 6, 4), (-28, 0, 30), (-24, 0, 0), **KNEEL)), (1.1, REST)]),
        # Tick 8 : il ecarte les deux battants de la porte.
        "shadow_corridor": humanoid([(0, REST), (.2, pose((8, 0, 0), (86, 26, -6), (86, 26, -6), (6, 0, 0))),
                                     (.35, pose((8, 0, 0), (88, 28, -8), (88, 28, -8), (6, 0, 0))),
                                     (.5, pose((-6, 0, 0), (84, -34, 34), (84, -34, 34), (-6, 0, 0))),
                                     (.9, pose((-6, 0, 0), (80, -36, 38), (80, -36, 38), (-6, 0, 0))), (1.2, REST)]),
        # Tick 10 : main au sol ; tick 44 : il se releve et les mains relachent.
        "dark_garden_invitation": humanoid([(0, REST), (.25, pose((-8, 0, 0), (120, 0, 20), (120, 0, 20), (-14, 0, 0))),
                                            (.5, pose((44, 0, 0), (54, 8, 6), (54, 8, 6), (-26, 0, 0), **KNEEL)),
                                            (1.8, pose((46, 0, 0), (56, 8, 6), (56, 8, 6), (-26, 0, 0), **KNEEL)),
                                            (2.2, pose((-14, 0, 0), (148, 0, 26), (148, 0, 26), (-22, 0, 0))),
                                            (2.6, pose((-10, 0, 0), (140, 0, 28), (140, 0, 28), (-18, 0, 0))), (3, REST)]),
        # Tick 10 : la lumiere s'eteint.
        "dark_prison_hunting_ground": humanoid([(0, REST), (.25, pose((22, 0, 0), (78, 56, -10), (78, 56, -10), (26, 0, 0), drop=-1)),
                                                (.45, pose((24, 0, 0), (80, 58, -12), (80, 58, -12), (28, 0, 0), drop=-1)),
                                                (.6, pose((-12, 0, 0), (40, -10, 74), (40, -10, 74), (-18, 0, 0))),
                                                (1, pose((-10, 0, 0), (34, -10, 70), (34, -10, 70), (-14, 0, 0))), (1.4, REST)]),
        # Tick 8 : hurlement, la meute sort.
        "unite_canis": humanoid([(0, REST), (.2, pose((28, 0, 0), (50, 0, 8), (50, 0, 8), (24, 0, 0), (-26, 0, 8), (26, 0, 8), -3)),
                                 (.4, pose((-18, 0, 0), (-24, 0, 48), (-24, 0, 48), (-48, 0, 0), (-8, 0, 8), (8, 0, 8))),
                                 (.8, pose((-20, 0, 0), (-28, 0, 52), (-28, 0, 52), (-52, 0, 0), (-8, 0, 8), (8, 0, 8))), (1.1, REST)]),
        # Tick 6 : depart de la ruee ; tick 18 : arret.
        "unite_equus": humanoid([(0, REST), (.2, pose((-8, 0, 0), (84, 46, -6), (84, 46, -6), (8, 0, 0), (-14, 0, 6), (14, 0, 6))),
                                 (.35, pose((36, 0, 0), (92, 50, -8), (92, 50, -8), (-18, 0, 0), (-40, 0, 4), (44, 0, 4), -2)),
                                 (.85, pose((34, 0, 0), (92, 50, -8), (92, 50, -8), (-18, 0, 0), (42, 0, 4), (-38, 0, 4), -2)),
                                 (1, pose((10, 0, 0), (70, -20, 40), (70, -20, 40), (0, 0, 0), (-16, 0, 8), (18, 0, 8), -1)), (1.3, REST)]),
        # Ticks 4, 8, 12, 16 et 20 : cinq griffes.
        "unite_felis": humanoid([(0, REST)] + [slash(1 if i % 2 == 0 else -1, .2 + .2 * i) for i in range(5)] + [(1.4, REST)]),
        # Tick 12 : le cri part.
        "unite_gallus": humanoid([(0, REST), (.3, pose((-14, 0, 0), (20, 0, 66), (20, 0, 66), (-22, 0, 0))),
                                  (.55, pose((-18, 0, 0), (10, 0, 84), (10, 0, 84), (-30, 0, 0))),
                                  (.65, pose((22, 0, 0), (-30, 0, 62), (-30, 0, 62), (-16, 0, 0), (-22, 0, 4), (24, 0, 4), -1)),
                                  (1.3, pose((20, 0, 0), (-30, 0, 64), (-30, 0, 64), (-18, 0, 0), (-22, 0, 4), (24, 0, 4), -1)), (1.6, REST)]),
        # Tick 10 : les deux moities se ferment ; il reste debout, mains jointes, jusqu'au sceau (tick 100).
        "monument_of_atonement": humanoid([(0, REST), (.25, pose((-6, 0, 0), (60, -20, 60), (60, -20, 60), (-6, 0, 0))),
                                           (.5, pose((6, 0, 0), (84, 40, -10), (84, 40, -10), (14, 0, 0))),
                                           (4.8, pose((8, 0, 0), (86, 42, -10), (86, 42, -10), (18, 0, 0))),
                                           (5.1, pose((-8, 0, 0), (60, -16, 44), (60, -16, 44), (-6, 0, 0))), (5.5, REST)]),
        "unite_four_devils_charge": humanoid(charge),
        # FourDevilsTimeline : 1,5 s ombre, 4 s plongeon, 5,5 s epee, 7 s taille, 8,5 s libre.
        "unite_four_devils": humanoid([
            (0, pose((-4, 0, 0), (34, 0, 44), (34, 0, 44), (-8, 0, 0), weapon=(0, 0, 0))),
            (.6, pose((40, 0, 0), (56, 8, 6), (56, 8, 6), (-26, 0, 0), **KNEEL, weapon=(0, 0, 0))),
            (1.6, pose((40, 0, 0), (56, 8, 6), (56, 8, 6), (-26, 0, 0), **KNEEL, weapon=(0, 0, 0))),
            (2.4, pose((-12, 0, 0), (110, -20, 50), (110, -20, 50), (-30, 0, 0), weapon=(0, 0, 0))),
            (3.8, pose((-16, 0, 0), (118, -20, 56), (118, -20, 56), (-36, 0, 0), weapon=(0, 0, 0))),
            (4.4, pose((26, 0, 0), (70, 60, -14), (70, 60, -14), (34, 0, 0), drop=-2, weapon=(0, 0, 0))),
            (5.1, pose((28, 0, 0), (72, 62, -16), (72, 62, -16), (38, 0, 0), drop=-2, weapon=(0, 0, 0))),
            (5.4, pose((-14, 0, 0), (30, 0, 70), (30, 0, 70), (-16, 0, 0), weapon=(0, 0, 0))),
            (5.9, pose((0, -10, 0), (96, 0, 8), (10, 0, 30), (0, 8, 0), weapon=(0, 0, 0))),
            (6.5, pose((-6, -52, 0), (96, -46, 12), (40, 30, 0), (0, 44, 0), (-20, 0, 8), (24, 0, 8), -1.5, weapon=(84, 0, 0))),
            (6.9, pose((-4, -60, 0), (96, -54, 12), (44, 34, 0), (0, 50, 0), (-22, 0, 8), (26, 0, 8), -2, weapon=(84, 0, 0))),
            (7.0, pose((10, -4, 0), (90, 6, 4), (-10, 0, 30), (-8, 4, 0), (24, 0, 8), (-26, 0, 8), -2, weapon=(84, 0, 0))),
            (7.1, pose((16, 56, 0), (80, 62, -10), (-30, 0, 40), (-8, -40, 0), (34, 0, 8), (-34, 0, 8), -3, weapon=(84, 0, 0))),
            (7.8, pose((16, 60, 0), (78, 66, -10), (-30, 0, 42), (-8, -44, 0), (34, 0, 8), (-34, 0, 8), -3, weapon=(84, 0, 0))),
            (8.5, pose(right=(0, 0, 8), left=(0, 0, 8), weapon=(28, 0, 0)))]),
    }


def locomotion(crossed=True):
    """Air et dash corriges : les originaux rejettent le buste en arriere et les bras au-dessus du dos."""
    air = lambda a: pose((8, 0, 0), (-26 - a, 0, 26 + a), (-26 - a, 0, 26 + a), (-6, 0, 0), (18, 0, 4), (-14 - a, 0, 4))
    return {
        "air": humanoid([(0, air(0)), (1, air(6)), (2, air(0))], crossed, True),
        "dash": humanoid([(0, REST), (.12, pose((34, 0, 0), (-52, 0, 16), (-52, 0, 16), (-26, 0, 0), (-34, 0, 2), (30, 0, 2), -1)),
                          (.6, pose((28, 0, 0), (-44, 0, 16), (-44, 0, 16), (-22, 0, 0), (-28, 0, 2), (24, 0, 2)))], crossed),
    }


# ------------------------------------------------------------------------------------------------ modeles

def canis_body(model):
    """Os et cubes de l'Union Canis, sans la coiffe, la cape courte ni la queue."""
    source = json.loads((SOURCES / "nacht_unite_canis.bbmodel").read_text(encoding="utf-8"))
    groups, cubes = {g["uuid"]: g for g in source["groups"]}, {e["uuid"]: e for e in source["elements"]}

    def walk(nodes, parent):
        for node in nodes:
            group = groups[node["uuid"]]
            name = group["name"]
            if name in ("tail", "ponytail"):
                continue
            if name != "root":
                model.bone(name, parent, tuple(group["origin"]))
            for child in node["children"]:
                if not isinstance(child, str):
                    continue
                cube = cubes[child]
                if cube["name"].startswith(("cape", "crest", "face_slit", "head_shell", "hilt", "scabbard")):
                    continue
                tiles = {f: (v["uv"][0], v["uv"][1], v["uv"][2] - v["uv"][0], v["uv"][3] - v["uv"][1]) for f, v in cube["faces"].items()}
                model.bones[name]["cubes"].append({"from": tuple(cube["from"]), "to": tuple(cube["to"]), "uv": tiles, "rotation": None,
                                                   "origin": tuple(cube["origin"]), "name": cube["name"]})
            walk([c for c in node["children"] if isinstance(c, dict)], name)

    walk(source["outliner"], None)
    model.base = read_png(ASSETS / "textures/entity/nacht_unite_canis.png")


def four():
    m = Model("nacht_unite_four", (6, 4.5))
    canis_body(m)
    # Coiffe : le visage reste nu, la calotte porte un bandeau d'os, huit cornes en eventail.
    m.cube("head", (-3.8, 29.2, -3.8), (3.8, 31.6, 3.9), "rim")
    m.cube("head", (-3.8, 24, -1.6), (3.8, 29.4, 3.9), "shadow")
    m.pair("head", (3.3, 24.2, -3.7), (3.9, 29.4, -1.4), "rim")
    m.cube("head", (-4, 29, -4.1), (4, 30, -3.6), "bone")
    m.cube("head", (-.6, 28.2, -4.3), (.6, 31.4, -3.7), "bone")
    m.pair("head", (.9, 26.9, -3.55), (2.3, 27.6, -3.35), "eye_ice")
    horns = (((1.6, 31.4, -2.6), (2.2, 34, -3.4), (2.8, 37, -3.2), (3, 40.2, -2)),
             ((3, 31, -1), (4.8, 33.2, -1.4), (6.4, 36, -1), (7, 39.4, .4)),
             ((3.6, 29.6, .8), (6.2, 31, .8), (8.6, 33.4, 1.4), (9.8, 36.6, 2.8)),
             ((3.6, 27.6, 2.4), (6.4, 27.8, 3), (9.2, 29.2, 4), (11, 32, 5.4)))
    for points in horns:
        m.chain("head", points, (1.7, 1.3, .8), "horn", mirror=True)
        tip = points[-1]
        m.pair("head", tuple(a - .35 for a in tip), tuple(a + .35 + (.9 if i == 1 else 0) for i, a in enumerate(tip)), "bone")
    m.chain("head", ((0, 28, 3.6), (0, 25, 5.4), (0, 20, 6.6), (0, 14, 7)), (2, 1.8, 1.3), "shadow")
    # Epaulieres et col de plumes : Equus et Gallus.
    m.pair(None, (4.3, 21.4, -2.8), (9.2, 24.6, 2.8), "brick", sides=("arm_left", "arm_right"))
    m.pair(None, (5, 24.4, -2.2), (8.8, 25.4, 2.2), "steel", sides=("arm_left", "arm_right"))
    for i in range(7):
        a = math.radians(-120 + 40 * i)
        x, z = 4.6 * math.sin(a), 3.4 * math.cos(a) + .6
        m.cube("body", (x - 1, 23, z - .5), (x + 1, 26.2, z + .5), "feather", (12, math.degrees(a), 0))
    # Longue cape, trois pans qui s'evasent jusqu'au sol.
    m.bone("cape", "body", (0, 24, 2.8))
    m.bone("cape_low", "cape", (0, 13, 4.4))
    m.cube("cape", (-6.6, 13, 2.8), (6.6, 24, 3.9), "rim", (-5, 0, 0), (0, 24, 3))
    m.pair("cape", (5.8, 12, -1.6), (7, 23.4, 3.6), "cloth", (0, 0, 3), (6.4, 23.4, 1))
    m.cube("cape_low", (-8.4, 5, 3.6), (8.4, 13.6, 4.8), "cloth", (-6, 0, 0), (0, 13, 4.2))
    m.cube("cape_low", (-10.4, .4, 4.6), (10.4, 6, 5.8), "rim", (-9, 0, 0), (0, 6, 5))
    for i in range(6):
        x = -9.6 + i * 3.5
        m.cube("cape_low", (x, -1.6 + (i % 2) * .9, 5.4), (x + 2, 1, 6.4), "shadow")
    # Quatre boucliers sur ses flancs, jamais devant le visage ; l'os parent les fait tourner pendant les sorts.
    m.bone("shields", "root", (0, 0, 0))
    for i in range(4):
        angle = (62, 122, 238, 298)[i]
        name = m.bone(f"shield_{i + 1}", "shields", (0, 16, 0), (0, angle, 0))
        m.cube(name, (-4.4, 7, -17), (4.4, 25, -15.2), "shield")
        m.cube(name, (-3, 25, -16.8), (-1.2, 26.8, -15.4), "brick")
        m.cube(name, (-.9, 25, -16.8), (.9, 27.6, -15.4), "brick")
        m.cube(name, (1.2, 25, -16.8), (3, 26.8, -15.4), "brick")
        m.cube(name, (-3, 4.4, -16.8), (3, 7, -15.4), "steel")
        m.cube(name, (-1.4, 2.4, -16.6), (1.4, 4.4, -15.6), "steel")
        m.cube(name, (-1.5, 13.6, -17.8), (1.5, 18.4, -17), "steel")
    # Grande epee d'ombre, dans la main droite (os arm_left), lame vers l'avant.
    m.bone("weapon", "arm_left", (6.6, 11.6, -.4))
    m.cube("weapon", (6, 11, -3.4), (7.2, 12.2, 4.6), "horn")
    m.cube("weapon", (5.8, 10.6, 4.4), (7.4, 12.6, 6), "steel")
    m.cube("weapon", (5.8, 8, -4.6), (7.4, 15.2, -3.2), "steel")
    m.cube("weapon", (5.9, 9.2, -6.4), (7.3, 14, -4.4), "brick")
    m.cube("weapon", (6.15, 9, -28), (7.05, 14.2, -6), "blade")
    m.cube("weapon", (6.2, 9.8, -32), (7, 13.8, -28), "blade")
    m.cube("weapon", (6.25, 10.8, -35), (6.95, 13.2, -32), "blade")
    m.cube("weapon", (6.3, 11.6, -37), (6.9, 12.6, -35), "blade")
    sway = {"cape": {"rotation": [(0, (4, 0, 0)), (2.2, (8, 2, 0)), (4.5, (4, 0, 0))]},
            "cape_low": {"rotation": [(0, (4, 0, 0)), (2.6, (11, -2, 0)), (4.5, (4, 0, 0))]}}
    turn = lambda length, angle: {"rotation": [(0, (0, 0, 0)), (length, (0, angle, 0))],
                                  "position": [(0, (0, 0, 0)), (length / 2, (0, 1.2, 0)), (length, (0, 0, 0))]}
    hold = {"weapon": {"rotation": [(0, (28, 0, 0)), (4.5, (28, 0, 0))]}}
    length, _, keys = humanoid([(0, pose(right=(8, 0, 8), left=(0, 0, 6))), (2.25, pose((1, 0, 0), (10, 0, 10), (3, 0, 8), (1, 4, 0), drop=.2)),
                                (4.5, pose(right=(8, 0, 8), left=(0, 0, 6)))])
    m.clip("idle", length, keys | sway | hold | {"shields": turn(4.5, 0)}, True)
    stride = lambda s: pose((6, 0, 0), (-16 * s, 0, 8), (24 * s, 0, 6), (-4, 0, 0), (30 * s, 0, 0), (-30 * s, 0, 0))
    _, _, keys = humanoid([(0, stride(1)), (.5, stride(-1)), (1, stride(1))])
    blown = lambda a, n: {"cape": {"rotation": [(0, (a, 0, 0)), (n / 2, (a + 6, 0, 0)), (n, (a, 0, 0))]},
                          "cape_low": {"rotation": [(0, (a * .8, 0, 0)), (n / 2, (a * .8 - 6, 0, 0)), (n, (a * .8, 0, 0))]}}
    m.clip("walk", 1, keys | blown(18, 1) | {"weapon": {"rotation": [(0, (34, 0, 0)), (1, (34, 0, 0))]}, "shields": turn(1, 0)}, True)
    for name, (length, loop, keys) in locomotion().items():
        m.clip(name, length, keys | blown(34, length) | {"shields": turn(length, 0)}, loop)
    for name, (length, loop, keys) in spell_clips().items():
        extra = {} if "weapon" in keys else {"weapon": {"rotation": [(0, (28, 0, 0)), (length, (28, 0, 0))]}}
        m.clip(name, length, keys | blown(14, length) | extra | {"shields": turn(length, 90 * round(length / 1.5))}, loop)
    return m


def clone():
    """Clone de la meute : silhouette de Nacht, tete de chien."""
    m = Model("nacht_canis_clone")
    m.bone("body", "root", (0, 13, 0))
    m.bone("head", "body", (0, 24, 0))
    m.bone("jaw", "head", (0, 26, -2))
    m.bone("arm_right", "body", (4.6, 23, 0))
    m.bone("arm_left", "body", (-4.6, 23, 0))
    m.bone("tail", "body", (0, 13, 2))
    m.bone("leg_right", "root", (1.9, 13, 0))
    m.bone("leg_left", "root", (-1.9, 13, 0))
    arms, legs = ("arm_right", "arm_left"), ("leg_right", "leg_left")
    m.cube("body", (-4.2, 13, -2.1), (4.2, 24, 2.1), "shadow")
    m.cube("body", (-5, 20, -2.8), (5, 25, 3.2), "rim")
    m.cube("body", (-4.6, 14, -2.5), (4.6, 15.2, 2.5), "bone")
    for i in range(5):
        m.cube("body", (-3.8 + i * 1.7, 22.2, -3.6), (-2.9 + i * 1.7, 23.4, -2.6), "bone")
    m.cube("head", (-3.4, 24.4, -3), (3.4, 30.6, 3.8), "shadow")
    m.cube("head", (-2, 25.8, -8), (2, 28.6, -2.8), "rim")
    m.cube("head", (-1, 28, -8.5), (1, 29, -7), "horn")
    m.cube("jaw", (-1.7, 24.4, -7.2), (1.7, 25.6, -2.6), "shadow")
    for x in (-1.5, -.5, .5):
        m.cube("jaw", (x, 25.5, -7), (x + .6, 26.3, -6.4), "bone")
    m.pair("head", (1.4, 28.2, -3.3), (2.9, 29.3, -2.8), "eye_ice")
    m.pair("head", (1.5, 30.2, -1), (3.5, 34.2, .6), "rim", (0, 0, -8))
    m.pair("head", (2, 33.8, -.8), (3.2, 36, .3), "shadow", (0, 0, -8))
    m.pair("head", (3.2, 28, 0), (5, 30, 3.4), "cloth")
    m.pair(None, (4.6, 13, -1.8), (8.2, 23.4, 1.8), "shadow", sides=arms)
    m.pair(None, (4.4, 12.4, -2), (8.4, 15.6, 2), "cloth", sides=arms)
    for z in (-1.4, -.2, 1):
        m.pair(None, (5 + (z > 0) * .4, 9.6, z - .9), (6, 12.6, z), "bone", sides=arms)
    m.chain("tail", ((0, 14, 2.4), (0, 13, 5.4), (0, 15, 8.4), (0, 19, 10)), (2, 2.4, 1.4), "shadow")
    m.pair(None, (.1, 5, -1.9), (3.8, 13, 1.9), "shadow", sides=legs)
    m.pair(None, (.3, 0, -2.6), (3.6, 5.4, 1.8), "cloth", sides=legs)
    claw = lambda side, t: (t, pose((20, 30 * side, 0), **{"right" if side > 0 else "left": (96, 30, 0), "left" if side > 0 else "right": (-30, 0, 24)},
                                    leg_r=(-22 * side, 0, 2), leg_l=(22 * side, 0, 2)))
    body = lambda frames, loop=False: humanoid(frames, False, loop)


    def turned(frames, loop=False):
        length, looped, keys = body(frames, loop)
        return length, keys, looped

    guard = pose((16, 0, 0), (30, 0, 16), (30, 0, 16), (-12, 0, 0), (-12, 0, 4), (14, 0, 4), -.6)
    m.clip("idle", *turned([(0, guard), (.8, pose((18, 0, 0), (34, 0, 18), (34, 0, 18), (-12, 6, 0), (-12, 0, 4), (14, 0, 4), -.9)), (1.6, guard)], True))
    run = lambda s: pose((32, 0, 0), (-50 * s, 0, 10), (60 * s, 0, 10), (-24, 0, 0), (46 * s, 0, 0), (-46 * s, 0, 0), -1)
    m.clip("walk", *turned([(0, run(1)), (.25, run(-1)), (.5, run(1))], True))
    length, loop, keys = body([(0, guard), claw(1, .15), claw(1, .25), (.5, guard)])
    m.clip("attack", length, keys | {"jaw": {"rotation": [(0, (0, 0, 0)), (.15, (34, 0, 0)), (.5, (0, 0, 0))]}}, loop)
    return m


def tusks(m, bone, side, front, low, size=1.0):
    for i in range(3):
        m.pair(bone, (side, low - 2.6 * size, front + i * 1.8), (side + 1 * size, low, front + i * 1.8 + 1 * size), "bone")


def beast(name):
    """Buste geant d'un demon, sorti du sol : poitrail, cou, tete masquee, deux membres."""
    m = Model("nacht_beast_" + name, (6, 5))
    m.bone("body", "root", (0, 0, 0))
    m.bone("neck", "body", (0, 20, 0))
    m.bone("head", "neck", (0, 28, -2))
    m.bone("jaw", "head", (0, 28.5, -4))
    m.bone("arm_right", "body", (10, 18, 0))
    m.bone("arm_left", "body", (-10, 18, 0))
    arms = ("arm_right", "arm_left")
    m.cube("body", (-11, -4, -6), (11, 10, 8), "shadow")
    m.cube("body", (-10, 9, -7), (10, 21, 7), "rim")
    for i in range(9):
        a = math.radians(40 * i)
        m.cube("body", (12 * math.sin(a) - 2, -5, 9 * math.cos(a) - 1), (12 * math.sin(a) + 2, 4 + 3 * (i % 3), 9 * math.cos(a) + 1), "rim",
               (-14, math.degrees(a), 0))
    if name == "canis":
        m.cube("neck", (-6, 18, -5), (6, 28, 6), "cloth")
        for i in range(8):
            a = math.radians(45 * i)
            m.cube("neck", (7 * math.sin(a) - .9, 20, 6 * math.cos(a) - .9), (7 * math.sin(a) + .9, 22, 6 * math.cos(a) + .9), "bone", (0, math.degrees(a), 45))
        m.cube("neck", (-6.6, 20.2, -5.8), (6.6, 21.8, 6.8), "steel")
        m.chain("neck", ((0, 20, -6.4), (0, 16, -8), (0, 12, -8.4)), (1.4, 1.2), "steel")
        m.cube("head", (-6, 27, -6), (6, 37, 7), "shadow")
        m.cube("head", (-3.6, 29, -16), (3.6, 34, -5), "rim")
        m.cube("head", (-5, 33, -7), (5, 37.6, -5.4), "bone")
        m.cube("head", (-1.8, 33, -17), (1.8, 35, -14), "horn")
        m.pair("head", (1.8, 34, -7.6), (4.2, 36, -6.8), "eye_ice")
        m.pair("head", (3, 36.6, -1), (6.6, 45, 2), "rim", (0, 0, -12))
        m.pair("head", (4, 44, -.6), (6, 48, 1.2), "shadow", (0, 0, -12))
        m.pair("head", (5.6, 28, 0), (8.4, 34, 7), "cloth")
        m.chain("head", ((4.4, 36.6, -4), (6.6, 40, -5), (7.4, 45, -3.4)), (2, 1.3), "horn", mirror=True)
        m.cube("jaw", (-3.2, 26, -14.6), (3.2, 28.6, -4), "shadow")
        m.cube("jaw", (-2.4, 28.4, -13.6), (2.4, 28.8, -5), "maw")
        tusks(m, "head", 2.2, -15.4, 29.4)
    elif name == "equus":
        m.cube("body", (-12, 12, -8), (12, 23, 8), "brick")
        for i in range(5):
            m.cube("body", (-11.4 + i * 4.8, 23, -8), (-8.4 + i * 4.8, 26, -5), "brick")
        m.cube("neck", (-4.6, 20, -4), (4.6, 34, 6), "brick")
        for i in range(6):
            m.cube("neck", (-1, 20 + i * 3, 5), (1, 24 + i * 3, 9 - i * .3), "cloth")
        m.cube("head", (-4.6, 30, -6), (4.6, 39, 5), "brick")
        m.cube("head", (-3.6, 27, -17), (3.6, 34, -5), "steel")
        m.cube("head", (-4, 34, -13), (4, 37, -4), "brick")
        m.cube("head", (-3.2, 26.4, -18), (3.2, 30, -15.6), "shield")
        m.pair("head", (4.2, 33.4, -5), (4.9, 35.6, -2), "eye_teal")
        m.pair("head", (1.6, 33.8, -13.6), (3.8, 35.6, -12.8), "eye_teal")
        m.pair("head", (2, 39, 0), (4, 44, 2), "brick", (0, 0, -10))
        m.chain("head", ((3.6, 38, -3), (6.2, 41, -4.4), (7.4, 46, -3)), (2.2, 1.4), "horn", mirror=True)
        m.cube("jaw", (-3, 24.4, -15), (3, 27, -5), "steel")
    elif name == "felis":
        m.cube("neck", (-5, 18, -4), (5, 28, 5), "cloth")
        m.cube("neck", (-6, 20, -5.4), (6, 24, 6), "crimson")
        m.cube("head", (-7, 27, -7), (7, 38, 6), "shadow")
        m.cube("head", (-6, 28, -8.4), (6, 37, -6.8), "stripes")
        m.cube("head", (-3, 27.6, -10.4), (3, 31.4, -8), "stripes")
        m.cube("head", (-.9, 31, -10.8), (.9, 32.2, -9.8), "crimson")
        m.pair("head", (1.8, 32.8, -8.9), (5.2, 35, -8.2), "eye_red")
        m.pair("head", (2.6, 37.6, -3), (6.8, 43, 0), "rim", (0, 0, -10))
        m.pair("head", (4, 42.4, -2.6), (6.2, 46, -.6), "shadow", (0, 0, -10))
        m.chain("head", ((6.4, 35, -3), (10, 36, -1), (12, 33, 3), (11, 29, 6)), (2.4, 2, 1.2), "horn", mirror=True)
        for y in (29.4, 31):
            m.pair("head", (4.6, y, -9.4), (11, y + .4, -9), "bone", (0, 0, 6 if y > 30 else -6))
        m.cube("jaw", (-3.4, 25.6, -9), (3.4, 28, -4), "shadow")
        tusks(m, "head", 1.6, -9.8, 28)
    else:
        rooster(m)
    if name == "gallus":
        for i in range(5):
            m.pair(None, (10 + i * 4, 15 - i * 2.6, -1.4), (14.6 + i * 4, 22 + i * 1.6, 1.4), "cloth", sides=arms)
            m.pair(None, (10.4 + i * 4, 5 - i * 1.6, -1), (14 + i * 4, 16 - i * 2, 1), "feather", sides=arms)
    else:
        plate = {"canis": "shadow", "equus": "brick", "felis": "cloth"}[name]
        m.pair(None, (9.6, 8, -4), (16.6, 21, 4), plate, sides=arms)
        m.pair(None, (10.4, -1, -13), (16, 9.6, -1), plate, sides=arms)
        m.pair(None, (9.8, -2, -17), (16.6, 4.4, -10), "shield" if name == "equus" else "rim", sides=arms)
        if name != "equus":
            for i in range(3):
                m.pair(None, (10.2 + i * 2.2, -2, -20.4), (11.6 + i * 2.2, 1.2, -16.6), "bone", sides=arms)
    beast_clips(m, wings=name == "gallus")
    return m


def rooster(m):
    """Tete et poitrail de Walgner : masque, bec, haut-de-forme a plume."""
    m.cube("neck", (-5, 18, -4), (5, 28, 5), "feather")
    for i in range(10):
        a = math.radians(36 * i)
        m.cube("neck", (6.4 * math.sin(a) - 1.6, 17, 5.4 * math.cos(a) - .6), (6.4 * math.sin(a) + 1.6, 25, 5.4 * math.cos(a) + .6), "feather",
               (16, math.degrees(a), 0))
    m.cube("head", (-5, 27, -5), (5, 36, 5), "cloth")
    m.cube("head", (-4.4, 28, -6.2), (4.4, 35, -4.8), "steel")
    m.cube("head", (-2, 29, -11), (2, 32, -6), "bone")
    m.cube("head", (-1.3, 28.2, -13), (1.3, 30.8, -10.6), "bone")
    m.pair("head", (1.8, 32.2, -6.7), (4, 34.2, -6), "eye_gold")
    m.cube("head", (-8, 36, -8), (8, 37.4, 8), "shadow")
    m.cube("head", (-5.2, 37.2, -5.2), (5.2, 46, 5.2), "shadow")
    m.cube("head", (-5.5, 37.4, -5.5), (5.5, 39.6, 5.5), "crimson")
    m.chain("head", ((4.8, 39, 2), (7, 46, 3), (6, 52, 6)), (1.8, 1.4), "crimson")
    m.cube("jaw", (-1.6, 27, -10.4), (1.6, 28.6, -5), "bone")
    m.cube("jaw", (-1.2, 23, -7.4), (1.2, 27.4, -5.6), "crimson")


def beast_clips(m, wings):
    spread = (lambda a: ((0, 0, a), (0, 0, -a))) if wings else (lambda a: ((-a, 0, a * .4), (-a, 0, -a * .4)))
    still = spread(0)
    up, reach, fold = spread(46), spread(74), spread(-18)
    track = lambda frames: {"arm_right": {"rotation": [(t, p[0]) for t, p in frames]}, "arm_left": {"rotation": [(t, p[1]) for t, p in frames]}}
    # 2,5 s : elle monte, hurle ; puis 1,5 s : elle se courbe vers le centre et s'y verse.
    m.clip("rise", 4, {
        "root": {"position": [(0, (0, -52, 0)), (.9, (0, -6, 0)), (1.2, (0, 0, 0)), (2.6, (0, 0, 0)), (3.2, (0, -4, -8)), (4, (0, -50, -34))]},
        "body": {"rotation": [(0, (30, 0, 0)), (1.2, (-10, 0, 0)), (2.6, (-6, 0, 0)), (3.2, (34, 0, 0)), (4, (78, 0, 0))]},
        "neck": {"rotation": [(0, (40, 0, 0)), (1.2, (-16, 0, 0)), (1.7, (6, 0, 0)), (2.6, (4, 0, 0)), (3.4, (26, 0, 0)), (4, (30, 0, 0))]},
        "head": {"rotation": [(0, (30, 0, 0)), (1.2, (-30, 0, 0)), (1.7, (8, 0, 0)), (2.6, (4, 0, 0)), (4, (20, 0, 0))]},
        "jaw": {"rotation": [(0, (0, 0, 0)), (1.1, (6, 0, 0)), (1.35, (44, 0, 0)), (2.4, (40, 0, 0)), (2.8, (8, 0, 0)), (4, (30, 0, 0))]},
        **track([(0, still), (1.1, up), (1.5, reach), (2.6, up), (3.2, reach), (4, fold)])})


def rooster_shell():
    """Carapace du cri : le coq entier, queue en faucille, dresse autour de Nacht."""
    m = Model("nacht_rooster", (5, 4.5))
    m.bone("body", "root", (0, 8, 0))
    m.bone("neck", "body", (0, 20, 0))
    m.bone("head", "neck", (0, 28, -2))
    m.bone("jaw", "head", (0, 28.5, -4))
    m.bone("arm_right", "body", (9, 18, 0))
    m.bone("arm_left", "body", (-9, 18, 0))
    m.bone("plumes", "body", (0, 14, 7))
    m.cube("body", (-9, 4, -7), (9, 14, 8), "cloth")
    m.cube("body", (-8, 13, -6), (8, 21, 6), "rim")
    for i in range(4):
        m.cube("body", (-8 + i * 4, 3, -7.6), (-4.4 + i * 4, 10, -6.6), "feather")
    m.pair("body", (2.4, -.2, -2), (4.6, 5, .4), "bone")
    m.pair("body", (1.6, -.4, -5.6), (5.4, 1, 1.6), "bone")
    rooster(m)
    for i in range(4):
        m.pair(None, (9 + i * 3, 13 - i * 2, -1), (12.4 + i * 3, 21 + i, 1), "cloth", sides=("arm_right", "arm_left"))
        m.pair(None, (9.2 + i * 3, 4 - i, -.8), (12 + i * 3, 14 - i * 1.6, .8), "feather", sides=("arm_right", "arm_left"))
    for i, (x, tall) in enumerate(((-5, 24), (-2.4, 30), (0, 34), (2.4, 30), (5, 24))):
        m.chain("plumes", ((x * .5, 14, 7), (x, 14 + tall * .5, 13), (x * 1.3, 12 + tall * .8, 18), (x * 1.5, 8 + tall * .5, 22)),
                (2.6, 2.2, 1.4), "feather" if i % 2 else "cloth")
    wing = lambda a: {"arm_right": (0, 0, a), "arm_left": (0, 0, -a)}
    frames = ((0, -20), (.45, 10), (.6, 62), (1.3, 56), (1.6, -10))
    m.clip("cry", 1.6, {
        "root": {"scale": [(0, (.1, .05, .1)), (.35, (1, 1, 1)), (1.3, (1, 1, 1)), (1.6, (1, .05, 1))]},
        "neck": {"rotation": [(0, (30, 0, 0)), (.45, (26, 0, 0)), (.6, (-26, 0, 0)), (1.3, (-22, 0, 0)), (1.6, (20, 0, 0))]},
        "head": {"rotation": [(0, (20, 0, 0)), (.45, (16, 0, 0)), (.6, (-20, 0, 0)), (1.3, (-18, 0, 0)), (1.6, (10, 0, 0))]},
        "jaw": {"rotation": [(0, (0, 0, 0)), (.5, (0, 0, 0)), (.6, (46, 0, 0)), (1.3, (42, 0, 0)), (1.5, (0, 0, 0))]},
        **{bone: {"rotation": [(t, wing(a)[bone]) for t, a in frames]} for bone in ("arm_right", "arm_left")}})
    return m


def tomb():
    """Monument d'expiation : deux moities d'un tombeau noir et une stele a runes."""
    m = Model("nacht_tomb", (5, 5))
    m.bone("half_right", "root", (0, 0, 0))
    m.bone("half_left", "root", (0, 0, 0))
    m.bone("stele", "root", (0, 0, -19))
    sides = ("half_right", "half_left")
    for low, high, width, depth in ((-2, 5, 24, 21), (5, 9, 22, 19), (9, 38, 19, 16.4), (38, 42, 21, 18.4), (42, 46, 17, 15), (46, 51, 12, 10)):
        m.pair(None, (0, low, -depth), (width, high, depth), "stone", sides=sides)
    for z in (-13, -5, 3, 11):
        m.pair(None, (18.6, 11, z), (20.4, 36, z + 3), "horn", sides=sides)
    m.pair(None, (3, 12, -17.4), (15, 35, -16), "runes", sides=sides)
    m.pair(None, (3, 12, 16), (15, 35, 17.4), "runes", sides=sides)
    m.chain("half_right", ((15, 45, -10), (20, 52, -13), (20, 60, -10)), (3.4, 2.2), "horn")
    m.chain("half_left", ((-15, 45, -10), (-20, 52, -13), (-20, 60, -10)), (3.4, 2.2), "horn")
    m.cube("stele", (-7, -2, -23), (7, 32, -20), "rim")
    m.cube("stele", (-5.4, 4, -23.6), (5.4, 15, -22.8), "runes")
    m.cube("stele", (-5.4, 17, -23.6), (5.4, 28, -22.8), "runes")
    m.cube("stele", (-5, 32, -22.8), (5, 35, -20.2), "bone")
    m.cube("stele", (-1.2, 33, -23.4), (1.2, 41, -20.8), "bone")
    m.cube("stele", (-4, 36, -23.2), (4, 38.2, -21), "bone")
    apart = lambda s, d, y: (s * d, y, 0)
    half = lambda s: {"position": [(0, apart(s, 46, -56)), (.35, apart(s, 46, 0)), (.45, apart(s, 44, 2)), (.6, apart(s, 0, 0)),
                                   (4.9, apart(s, 0, 0)), (5.5, apart(s, 0, -70))]}
    m.clip("seal", 5.5, {"half_right": half(-1), "half_left": half(1),
                         "stele": {"position": [(0, (0, -60, 0)), (.6, (0, -60, 0)), (.85, (0, 2, 0)), (.95, (0, 0, 0)), (4.9, (0, 0, 0)), (5.5, (0, -70, 0))]}})
    return m


def hand():
    """Main d'ombre : avant-bras, paume et cinq doigts qui se referment."""
    m = Model("nacht_shadow_hand", (2.5, 3))
    m.bone("arm", "root", (0, 0, 0))
    m.bone("palm", "arm", (0, 20, 0))
    m.cube("arm", (-2.2, -8, -1.8), (2.2, 10, 1.8), "shadow")
    m.cube("arm", (-1.8, 9, -1.5), (1.8, 20, 1.5), "rim")
    m.pair("arm", (1.8, -4, -.6), (3.2, 6, .8), "cloth", (0, 0, -8))
    m.cube("palm", (-3.6, 19, -1.4), (3.6, 26, 1.6), "rim")
    for i, (x, tall) in enumerate(((-3, 6), (-1, 7.6), (1, 7.2), (3, 5.6))):
        low = m.bone(f"finger_{i}", "palm", (x, 25.6, 0))
        tip = m.bone(f"tip_{i}", low, (x, 25.6 + tall * .55, 0))
        m.cube(low, (x - .8, 25.4, -.9), (x + .8, 25.6 + tall * .55, .9), "shadow")
        m.cube(tip, (x - .6, 25.4 + tall * .55, -.7), (x + .6, 25.6 + tall, .7), "horn")
    m.bone("finger_4", "palm", (3.4, 21, 0))
    m.bone("tip_4", "finger_4", (6.2, 23, 0))
    m.cube("finger_4", (3, 20.4, -.9), (6.6, 22.4, .9), "shadow", (0, 0, 20))
    m.cube("tip_4", (5.4, 22.4, -.7), (6.8, 26, .7), "horn")
    fingers = lambda frames: {f"{part}_{i}": {"rotation": [(t, (a * (1 if part == "finger" else 1.2), 0, 0) if i < 4 else (0, 0, a * .5)) for t, a in frames]}
                              for part in ("finger", "tip") for i in range(5)}
    m.clip("grab", 1.6, {"root": {"position": [(0, (0, -34, 0)), (.25, (0, 0, 0)), (.9, (0, -2, 0)), (1.4, (0, -36, 0)), (1.6, (0, -38, 0))]},
                         "palm": {"rotation": [(0, (-30, 0, 0)), (.25, (-24, 0, 0)), (.5, (34, 0, 0)), (1.6, (40, 0, 0))]},
                         **fingers([(0, -12), (.25, -20), (.5, 58), (1.6, 62)])})
    m.clip("hold", 2, {"root": {"position": [(0, (0, -34, 0)), (.1, (0, -6, 0)), (.2, (0, -8, 0)), (1.8, (0, -8, 0)), (2, (0, -36, 0))]},
                       "palm": {"rotation": [(0, (-20, 0, 0)), (.2, (44, 0, 0)), (1, (40, 4, 0)), (2, (44, 0, 0))]},
                       **fingers([(0, -12), (.2, 54), (2, 60)])})
    return m


# ------------------------------------------------------------------------------------------------ corps d'origine

# Corps redessines dans Blockbench (tools/blockbench/nacht_unions.js) : le script n'ecrit plus que leurs clips.
HAND_MADE = {"nacht_unite_four"}
BODIES = ("nacht_faust", "nacht_unite_canis", "nacht_unite_equus", "nacht_unite_felis", "nacht_unite_gallus")


def extend(name):
    """Ajoute (ou remplace) les clips de sorts d'un corps existant, dans l'export et dans la source Blockbench."""
    path, source = ASSETS / f"animations/{name}.animation.json", SOURCES / f"{name}.bbmodel"
    clips = spell_clips() | locomotion()
    if name == "nacht_unite_gallus":
        length, loop, keys = clips["air"]
        beat = lambda s: {"rotation": [(0, (0, 0, 12 * s)), (1, (0, 0, 26 * s)), (2, (0, 0, 12 * s))]}
        clips["air"] = length, loop, keys | {"wing_right": beat(-1), "wing_left": beat(1)}
    data = json.loads(path.read_text(encoding="utf-8"))
    known = {b["name"] for b in json.loads((ASSETS / f"geo/{name}.geo.json").read_text())["minecraft:geometry"][0]["bones"]}
    clips = {k: (n, loop, {b: v for b, v in keys.items() if b in known}) for k, (n, loop, keys) in clips.items()}
    for clip, value in clips.items():
        data["animations"]["animation." + clip] = bedrock(*value)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    model = json.loads(source.read_text(encoding="utf-8"))
    bones = {g["name"]: g["uuid"] for g in model["groups"]}
    kept = [a for a in model["animations"] if a["name"].removeprefix("animation.") not in clips]
    model["animations"] = kept + [blockbench(name, clip, *value, bones) for clip, value in clips.items()]
    source.write_text(json.dumps(model, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")


def models():
    return [four(), clone(), *(beast(n) for n in ("canis", "equus", "felis", "gallus")), rooster_shell(), tomb(), hand()]


if __name__ == "__main__":
    for model in models():
        if model.name in HAND_MADE:
            model.write_clips()
            continue
        model.write()
        print(model.name, sum(len(b["cubes"]) for b in model.bones.values()), "cubes")
    for body in BODIES:
        extend(body)
