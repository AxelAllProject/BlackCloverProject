"""Petit atelier des PNJ nommes : pieces peintes face par face, atlas, geometrie Bedrock, clips et source Blockbench.

Chaque piece a sa propre surface dans l'atlas (deux pixels par unite), peinte par une matiere : drap plisse, cuir
cousu, metal, cheveux, peau, cristal. Un motif peut s'ajouter sur une face : visage, cicatrice, embleme. Rien n'est
importe : aucune image source.

Le geo GeckoLib regarde vers -Z et place le cote droit du personnage en X negatif ; Blockbench inverse X.
Utilise par `make_first_bosses.py` et `make_classic_grimoire.py`.
"""

from pathlib import Path
from uuid import uuid5, NAMESPACE_URL
import base64
import json
import math
import random
import struct
import zlib

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/blackclover"
FACES = ("north", "south", "east", "west", "up", "down")
DENSITY = 2
LIGHT = dict(north=1.0, south=.93, east=.86, west=.86, up=1.13, down=.62)


# ------------------------------------------------------------------ couleurs et surfaces

def tone(rgb, factor):
    """Ombre qui refroidit, lumiere qui rechauffe : une simple multiplication donne des gris sales."""
    if factor <= 1:
        cold = (.94, .95, 1.08)
        return tuple(max(0, min(255, round(c * factor * (1 + (k - 1) * (1 - factor))))) for c, k in zip(rgb, cold))
    rise = min(1, factor - 1)
    return tuple(min(255, round(c + (w - c) * rise)) for c, w in zip(rgb, (255, 250, 236)))


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


class Art:
    """Une face a peindre, origine en haut a gauche."""

    def __init__(self, w, h):
        self.w, self.h = w, h
        self.rows = [[(0, 0, 0, 0)] * w for _ in range(h)]
        self.glow = {}

    def put(self, x, y, rgb, glow=False):
        x, y = int(x), int(y)
        if 0 <= x < self.w and 0 <= y < self.h:
            self.rows[y][x] = (*rgb[:3], 255)
            self.glow.pop((x, y), None)
            if glow:
                self.glow[(x, y)] = (*rgb[:3], 255)

    def get(self, x, y):
        return self.rows[max(0, min(self.h - 1, int(y)))][max(0, min(self.w - 1, int(x)))][:3]

    def dim(self, x, y, factor):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.put(x, y, tone(self.get(x, y), factor))

    def rect(self, x, y, w, h, rgb, glow=False):
        for dy in range(h):
            for dx in range(w):
                self.put(x + dx, y + dy, rgb, glow)

    def line(self, x0, y0, x1, y1, rgb, glow=False):
        steps = max(1, round(max(abs(x1 - x0), abs(y1 - y0))))
        for i in range(steps + 1):
            t = i / steps
            self.put(round(x0 + (x1 - x0) * t), round(y0 + (y1 - y0) * t), rgb, glow)

    def stamp(self, x, y, rows, colours, glow=""):
        """Dessin en lettres ; '.' et ' ' laissent la matiere."""
        for dy, row in enumerate(rows):
            for dx, key in enumerate(row):
                if key in colours:
                    self.put(x + dx, y + dy, colours[key], key in glow)


def surface(material, face, w, h, seed):
    kind, rgb = material[:2]
    rnd = random.Random(seed)
    art = Art(w, h)
    base = LIGHT[face]
    side = face not in ("up", "down")
    columns = [rnd.uniform(-1, 1) for _ in range(w)]
    phase = rnd.uniform(0, 6.28)
    facets = [(rnd.uniform(0, w), rnd.uniform(0, h), rnd.uniform(-.24, .16)) for _ in range(max(1, round(w * h / 26)))] if kind == "crystal" else []
    for y in range(h):
        low = y / max(1, h - 1)
        for x in range(w):
            f = base
            grain = rnd.uniform(-1, 1)
            if kind == "cloth":
                # Plis larges, plus marques vers le bas, et un ourlet.
                if side:
                    f += math.sin(x * .95 + phase + math.sin(y * .35) * .5) * (.035 + .075 * low) - .10 * low + .05
                f += grain * .022
                if side and h > 6 and y == h - 1:
                    f *= .80
            elif kind == "leather":
                f += grain * .045 + (.05 - .12 * low if side else 0)
                if min(x, w - 1 - x) == 0 and w > 4:
                    f *= .84
            elif kind == "metal":
                f += .30 * math.exp(-((x / max(1, w - 1) - .3) ** 2) * 18) - .16 * low + grain * .02
                if min(x, w - 1 - x, y, h - 1 - y) == 0 and min(w, h) > 2:
                    f *= .80
            elif kind == "hair":
                if side:
                    f += columns[x] * .13 + .10 - .26 * low + grain * .025
                    if (x * 7 + seed) % 5 == 0 and .1 < low < .55:
                        f += .14
                else:
                    f += columns[x] * .10 + grain * .02
            elif kind == "skin":
                f += (.04 - .10 * low if side else 0) + grain * .010
            elif kind == "fur":
                f += grain * .17 + (.06 - .16 * low if side else 0)
            elif kind == "crystal":
                # Eclats plats aux aretes claires : chaque pixel prend la valeur de la facette la plus proche.
                near = sorted(((x - fx) ** 2 + ((y - fy) * .6) ** 2, shade) for fx, fy, shade in facets)
                f += near[0][1]
                if len(near) > 1 and near[1][0] ** .5 - near[0][0] ** .5 < .75:
                    f += .26
                if min(x, w - 1 - x) == 0:
                    f += .12
            elif kind == "pages":
                f += grain * .02
                if side and y % 2:
                    f *= .86
            else:
                f += grain * .012
            glow = kind == "crystal" and len(material) > 2 and material[2] == "glow"
            art.put(x, y, tone(rgb, f), glow)
    return art


# ------------------------------------------------------------------ pieces

def box(label, origin, size, material, turn=None, pivot=None, art=None, faces=None):
    """`art` : {face: fonction(surface)} ; `faces` : {face: autre matiere}."""
    return dict(label=label, origin=list(origin), size=list(size), material=material, turn=turn, pivot=pivot,
                art=art or {}, faces=faces or {})


def bone(name, parent, pivot, cubes, turn=None):
    return dict(name=name, parent=parent, pivot=list(pivot), cubes=cubes, turn=turn)


def flip(cubes):
    """Meme piece de l'autre cote du corps."""
    out = []
    for c in cubes:
        d = dict(c, origin=[-c["origin"][0] - c["size"][0], *c["origin"][1:]])
        if c["turn"]:
            d["turn"] = [c["turn"][0], -c["turn"][1], -c["turn"][2]]
        if c["pivot"]:
            d["pivot"] = [-c["pivot"][0], *c["pivot"][1:]]
        swap = {"east": "west", "west": "east"}
        d["faces"] = {swap.get(k, k): v for k, v in c["faces"].items()}
        d["art"] = {swap.get(k, k): v for k, v in c["art"].items()}
        out.append(d)
    return out


def trim(values):
    return [round(v + 0.0, 4) for v in values]


def mirror(angles):
    """Blockbench garde X, Bedrock inverse Y et Z avec l'axe X."""
    return trim([angles[0], -angles[1], -angles[2]])


def png(rows):
    def chunk(kind, payload):
        return struct.pack("!I", len(payload)) + kind + payload + struct.pack("!I", zlib.crc32(kind + payload))

    header = struct.pack("!2I5B", len(rows[0]), len(rows), 8, 6, 0, 0, 0)
    image = b"".join(b"\0" + bytes(channel for pixel in row for channel in pixel) for row in rows)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(image, 9)) + chunk(b"IEND", b"")


class Atlas:
    """Rangement par etageres, les faces les plus hautes d'abord, avec un pixel de garde."""

    def __init__(self, arts, width):
        self.width = width
        self.places = {}
        x = y = shelf = 0
        for key, art in sorted(arts.items(), key=lambda item: (-item[1].h, -item[1].w, item[0])):
            if x + art.w + 1 > width:
                x, y, shelf = 0, y + shelf, 0
            self.places[key] = (x, y)
            x += art.w + 1
            shelf = max(shelf, art.h + 1)
        self.height = 64
        while self.height < y + shelf:
            self.height *= 2
        self.rows = [[(0, 0, 0, 0)] * width for _ in range(self.height)]
        self.glow = [[(0, 0, 0, 0)] * width for _ in range(self.height)]
        for key, art in arts.items():
            px, py = self.places[key]
            for dy, row in enumerate(art.rows):
                for dx, pixel in enumerate(row):
                    self.rows[py + dy][px + dx] = pixel
            for (dx, dy), pixel in art.glow.items():
                self.glow[py + dy][px + dx] = pixel


def save_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")


def build(name, bones, clips, folder="entity", width=256, glowmask=False, bounds=(3, 3.5, (0, 1.25, 0))):
    """Ecrit geo, animations, texture et source Blockbench du modele `name`."""
    def uid(path):
        return str(uuid5(NAMESPACE_URL, f"blackclover/{name}/{path}"))

    arts = {}
    for b in bones:
        for c in b["cubes"]:
            sx, sy, sz = (max(1, round(v * DENSITY)) for v in c["size"])
            sizes = dict(north=(sx, sy), south=(sx, sy), east=(sz, sy), west=(sz, sy), up=(sx, sz), down=(sx, sz))
            for face in FACES:
                key = f"{b['name']}/{c['label']}/{face}"
                if key in arts:
                    raise ValueError("piece en double : " + key)
                art = surface(c["faces"].get(face, c["material"]), face, *sizes[face], zlib.crc32(key.encode()))
                if face in c["art"]:
                    c["art"][face](art)
                arts[key] = art
    atlas = Atlas(arts, width)

    geo_bones, groups, elements, tree = [], [], [], {}
    for b in bones:
        out = {"name": b["name"], "pivot": trim(b["pivot"]), "cubes": []}
        if b["parent"]:
            out["parent"] = b["parent"]
        if b["turn"]:
            out["rotation"] = b["turn"]
        geo_bones.append(out)
        group = uid(b["name"])
        groups.append(dict(name=b["name"], uuid=group, origin=trim([-b["pivot"][0], *b["pivot"][1:]]),
                           rotation=mirror(b["turn"]) if b["turn"] else [0, 0, 0], export=True, visibility=True, children=[]))
        node = tree[b["name"]] = {"uuid": group, "isOpen": False, "children": []}
        if b["parent"]:
            tree[b["parent"]]["children"].append(node)
        for c in b["cubes"]:
            uv, bb = {}, {}
            for face in FACES:
                key = f"{b['name']}/{c['label']}/{face}"
                x, y = atlas.places[key]
                art = arts[key]
                uv[face] = {"uv": [x, y], "uv_size": [art.w, art.h]}
                bb[{"east": "west", "west": "east"}.get(face, face)] = {"uv": [x, y, x + art.w, y + art.h], "texture": 0}
            shape = {"origin": trim(c["origin"]), "size": trim(c["size"]), "uv": uv}
            anchor = [-b["pivot"][0], *b["pivot"][1:]]
            if c["turn"]:
                shape["rotation"] = c["turn"]
                shape["pivot"] = trim(c["pivot"] or [a + s / 2 for a, s in zip(c["origin"], c["size"])])
                anchor = [-shape["pivot"][0], *shape["pivot"][1:]]
            out["cubes"].append(shape)
            start = trim([-c["origin"][0] - c["size"][0], *c["origin"][1:]])
            element = dict(name=c["label"], box_uv=False, type="cube", uuid=uid(b["name"] + "/" + c["label"]), export=True,
                           origin=trim(anchor), faces=bb,
                           **{"from": start, "to": trim([a + s for a, s in zip(start, c["size"])])})
            if c["turn"]:
                element["rotation"] = mirror(c["turn"])
            elements.append(element)
            node["children"].append(element["uuid"])

    texture = png(atlas.rows)
    target = ASSETS / "textures" / folder / f"{name}.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(texture)
    if glowmask:
        target.with_name(f"{name}_glowmask.png").write_bytes(png(atlas.glow))
    save_json(ASSETS / "geo" / f"{name}.geo.json", {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": f"geometry.{name}", "texture_width": atlas.width, "texture_height": atlas.height,
                        "visible_bounds_width": bounds[0], "visible_bounds_height": bounds[1],
                        "visible_bounds_offset": list(bounds[2])},
        "bones": geo_bones}]})

    animations, bb_clips = {}, []
    for clip in clips:
        key = "animation." + clip["name"]
        out = {"animation_length": clip["length"], "bones": {}}
        if clip["loop"]:
            out["loop"] = True
        animations[key] = out
        animators = {}
        for bone_name, channel, poses in clip["tracks"]:
            out["bones"].setdefault(bone_name, {})[channel] = {str(t): list(v) for t, v in poses}
            animator = animators.setdefault(uid(bone_name), dict(name=bone_name, type="bone", keyframes=[]))
            for t, v in poses:
                animator["keyframes"].append(dict(
                    channel=channel, time=t, interpolation="linear", uuid=uid(f"{key}/{bone_name}/{channel}/{t}"),
                    data_points=[dict(zip("xyz", map(str, v)))]))
        bb_clips.append(dict(uuid=uid(key), name=key, loop="loop" if clip["loop"] else "once", length=clip["length"],
                             snapping=20, animators=animators))
    save_json(ASSETS / "animations" / f"{name}.animation.json", {"format_version": "1.8.0", "animations": animations})
    save_json(ROOT / "blockbench" / f"{name}.bbmodel", dict(
        meta=dict(format_version="5.0", model_format="bedrock", box_uv=False), name=name, model_identifier=name,
        resolution=dict(width=atlas.width, height=atlas.height), elements=elements, groups=groups,
        outliner=[tree[b["name"]] for b in bones if not b["parent"]],
        textures=[dict(name=f"{name}.png", id="0", uuid=uid("texture"), width=atlas.width, height=atlas.height,
                       uv_width=atlas.width, uv_height=atlas.height, internal=True, visible=True,
                       source="data:image/png;base64," + base64.b64encode(texture).decode())],
        animations=bb_clips))
    print(f"{name}: {len(bones)} os, {len(elements)} pieces, atlas {atlas.width} x {atlas.height}, {len(clips)} clips")


# ------------------------------------------------------------------ clips

def ease(poses, steps=3):
    """Interpolation adoucie, echantillonnee : le clip reste lisible dans Blockbench et fluide en jeu."""
    out = []
    for (t0, a), (t1, b) in zip(poses, poses[1:]):
        for i in range(steps):
            k = i / steps
            s = k * k * (3 - 2 * k)
            out.append((round(t0 + (t1 - t0) * k, 3), trim([x + (y - x) * s for x, y in zip(a, b)])))
    out.append((poses[-1][0], trim(poses[-1][1])))
    return out


def clip(name, length, loop=False, **bones):
    """`os=[(temps, [x, y, z]), ...]` ; un suffixe `_pos` donne une position au lieu d'une rotation."""
    tracks = []
    for key, poses in bones.items():
        channel = "position" if key.endswith("_pos") else "rotation"
        tracks.append((key.removesuffix("_pos"), channel, ease(poses)))
    return dict(name=name, length=length, loop=loop, tracks=tracks)


def cast(name, length, hit, **poses):
    """Geste de sort : `os=(armement, frappe)`, repos aux deux bouts. `hit` : instant de la frappe."""
    zero = [0, 0, 0]
    return clip(name, length, **{key: [(0, zero), (round(hit * .62, 3), prep), (hit, action),
                                       (round(hit + (length - hit) * .4, 3), action), (length, zero)]
                                 for key, (prep, action) in poses.items()})


def locomotion(cape=None, stride=27, swing=20, lean=3):
    """Attente, marche et chute communes ; `cape` : os qui flottent derriere."""
    capes = cape or []
    idle = clip("idle", 3.2, True, body_pos=[(0, [0, 0, 0]), (1.6, [0, -.18, 0]), (3.2, [0, 0, 0])],
                arm_right=[(0, [1, 0, 3]), (1.6, [-2, 0, 5]), (3.2, [1, 0, 3])],
                arm_left=[(0, [-2, 0, -5]), (1.6, [1, 0, -3]), (3.2, [-2, 0, -5])],
                head=[(0, [0, 0, 0]), (1.6, [1.5, 0, 0]), (3.2, [0, 0, 0])],
                **{c: [(0, [3, 0, 0]), (1.6, [6, 0, 1.5]), (3.2, [3, 0, 0])] for c in capes})
    walk = clip("walk", .8, True,
                leg_right=[(0, [-stride, 0, 0]), (.4, [stride, 0, 0]), (.8, [-stride, 0, 0])],
                leg_left=[(0, [stride, 0, 0]), (.4, [-stride, 0, 0]), (.8, [stride, 0, 0])],
                arm_right=[(0, [swing, 0, 4]), (.4, [-swing, 0, 4]), (.8, [swing, 0, 4])],
                arm_left=[(0, [-swing, 0, -4]), (.4, [swing, 0, -4]), (.8, [-swing, 0, -4])],
                body=[(0, [lean, 3, 0]), (.4, [lean, -3, 0]), (.8, [lean, 3, 0])],
                body_pos=[(0, [0, 0, 0]), (.2, [0, .35, 0]), (.4, [0, 0, 0]), (.6, [0, .35, 0]), (.8, [0, 0, 0])],
                **{c: [(0, [17, 0, -2]), (.4, [21, 0, 2]), (.8, [17, 0, -2])] for c in capes})
    air = clip("air", .8, True, leg_right=[(0, [18, 0, 4]), (.8, [18, 0, 4])], leg_left=[(0, [-24, 0, -4]), (.8, [-24, 0, -4])],
               arm_right=[(0, [-12, 0, 24]), (.4, [-14, 0, 28]), (.8, [-12, 0, 24])],
               arm_left=[(0, [-12, 0, -24]), (.4, [-14, 0, -28]), (.8, [-12, 0, -24])],
               **{c: [(0, [34, 0, 2]), (.4, [44, 0, -2]), (.8, [34, 0, 2])] for c in capes})
    dash = clip("dash", .34, body=[(0, [0, 0, 0]), (.08, [20, 0, 0]), (.22, [24, 0, 0]), (.34, [0, 0, 0])],
                arm_right=[(0, [0, 0, 0]), (.08, [38, 0, 14]), (.22, [44, 0, 14]), (.34, [0, 0, 0])],
                arm_left=[(0, [0, 0, 0]), (.08, [38, 0, -14]), (.22, [44, 0, -14]), (.34, [0, 0, 0])],
                leg_left=[(0, [0, 0, 0]), (.08, [-40, 0, 0]), (.22, [-44, 0, 0]), (.34, [0, 0, 0])],
                leg_right=[(0, [0, 0, 0]), (.08, [30, 0, 0]), (.22, [34, 0, 0]), (.34, [0, 0, 0])],
                **{c: [(0, [10, 0, 0]), (.1, [58, 0, 0]), (.24, [62, 0, 0]), (.34, [10, 0, 0])] for c in capes})
    return [idle, walk, air, dash]
