"""Rebuild the original Patry texture atlases and editable Blockbench sources."""

from pathlib import Path
from uuid import uuid5, NAMESPACE_URL
import base64
import json
import math
import struct
import zlib

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/blackclover"
FACES = ("north", "south", "east", "west", "up", "down")
PALETTE = {
    "skin": (215, 176, 146), "shade": (176, 129, 111), "nose": (228, 195, 163),
    "hair": (248, 245, 238), "hair_dark": (182, 177, 182), "hair_mid": (222, 220, 224),
    "black": (31, 26, 37), "fold": (58, 48, 63), "edge": (116, 95, 106),
    "white": (237, 231, 210), "cream": (193, 182, 160), "trim": (165, 107, 43),
    "amber": (251, 177, 49), "gold": (255, 219, 105), "core": (255, 251, 206),
    "ink": (52, 37, 46), "rune": (130, 81, 52), "shadow": (120, 75, 32),
    "maroon": (110, 31, 42), "ruby": (157, 47, 59), "brass": (192, 138, 30),
    "halo": (255, 243, 176), "ember": (232, 154, 44), "aura": (255, 247, 226),
}
GLOWING = ("gold", "core", "halo")
TILE = 8
ATLAS = 64
# Motifs et symboles remplaces par les formes de Patry (create_patry_forms.py) ; vides pour la base.
DESIGNS = {}
SYMBOLS = {}


def uid(name):
    return str(uuid5(NAMESPACE_URL, f"blackclover/patry/{name}"))


def save_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def png(rows):
    def chunk(kind, payload):
        return struct.pack("!I", len(payload)) + kind + payload + struct.pack("!I", zlib.crc32(kind + payload))

    header = struct.pack("!2I5B", len(rows[0]), len(rows), 8, 6, 0, 0, 0)
    image = b"".join(b"\0" + bytes(channel for pixel in row for channel in pixel) for row in rows)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(image)) + chunk(b"IEND", b"")


def texture():
    rows = [[(0, 0, 0, 0)] * ATLAS for _ in range(ATLAS)]
    glow = [row.copy() for row in rows]
    tiles = {}
    designs = {name: [[name] * TILE for _ in range(TILE)] for name in PALETTE}
    designs["face"] = [list(row) for row in (
        "hhhshhhh", "ssssssss", "msmssmsm", "sigiigis",
        "smsnnsms", "msmssmsm", "sssiisss", "vssssssv",
    )]
    designs["cover"] = [list(row) for row in (
        "tttttttt", "tbbbbbbt", "tbgbgbbt", "tbggggbt",
        "tbbggbbt", "tbgbgbbt", "tbbbbbbt", "tttttttt",
    )]
    designs["pages"] = [list(row) for row in (
        "cccccccc", "cwwwwwwc", "cwtwttwc", "cwwwwwwc",
        "cwttwtwc", "cwwwwwwc", "cwttttwc", "cccccccc",
    )]
    designs["leaves"] = [list(row) for row in (
        "wwwwwwww", "cccccccc", "wwwwwwww", "cccccccc",
        "wwwwwwww", "cccccccc", "wwwwwwww", "cccccccc",
    )]
    designs["binding"] = [list(row) for row in (
        "tttttttt", "gggggggg", "tttttttt", "tttttttt",
        "gggggggg", "tttttttt", "tttttttt", "gggggggg",
    )]
    symbols = dict(h="hair_mid", s="skin", m="rune", i="ink", g="gold", n="nose",
                   v="shade", t="trim", b="black", c="cream", w="white")
    for name, design in DESIGNS.items():
        designs[name] = [list(row) for row in design]
    symbols.update(SYMBOLS)
    for index, (name, design) in enumerate(designs.items()):
        x, y = index % (ATLAS // TILE) * TILE, index // (ATLAS // TILE) * TILE
        tiles[name] = [x, y]
        for dy, row in enumerate(design):
            for dx, color in enumerate(row):
                key = symbols.get(color, color)
                rgb = PALETTE[key]
                if name in ("hair", "hair_mid", "black", "white") and (dx * 3 + dy + dx * dy) % 7 == 2:
                    rgb = tuple(max(0, value - 8) for value in rgb)
                pixel = (*rgb, 255)
                rows[y + dy][x + dx] = pixel
                if key in GLOWING:
                    glow[y + dy][x + dx] = pixel
    return png(rows), png(glow), tiles


def rig(name, parts, animations, folder, bounds=(4, 4, (0, 1, 0))):
    diffuse, emissive, tiles = texture()
    texture_file = ASSETS / "textures" / folder / f"{name}.png"
    texture_file.parent.mkdir(parents=True, exist_ok=True)
    texture_file.write_bytes(diffuse)
    if folder == "entity":
        texture_file.with_name(f"{name}_glowmask.png").write_bytes(emissive)
    bones, groups, cubes, outliner = [], [], [], {}
    for entry in parts:
        bone_name, parent, pivot, shapes = entry[:4]
        turn = entry[4] if len(entry) > 4 else None
        bone = {"name": bone_name, "pivot": pivot}
        if turn:
            bone["rotation"] = turn
        bone["cubes"] = []
        if parent:
            bone["parent"] = parent
        bones.append(bone)
        group = uid(f"{name}/{bone_name}")
        groups.append(dict(name=bone_name, uuid=group, origin=[-pivot[0], *pivot[1:]],
                           rotation=mirror(turn) if turn else [0, 0, 0],
                           export=True, visibility=True, children=[]))
        tree = outliner[bone_name] = {"uuid": group, "isOpen": False, "children": []}
        if parent:
            outliner[parent]["children"].append(tree)
        for label, origin, size, material, front, spin, centre, faces in shapes:
            mesh_id = uid(f"{name}/{bone_name}/{label}")
            bedrock_uv, bb_uv = {}, {}
            for face in FACES:
                key = material
                if faces and face in faces:
                    key = faces[face]
                elif face == "north" and front:
                    key = front
                x, y = tiles[key]
                bedrock_uv[face] = {"uv": [x, y], "uv_size": [TILE, TILE]}
                swapped = {"east": "west", "west": "east"}.get(face, face)
                bb_uv[swapped] = {"uv": [x, y, x + TILE, y + TILE], "texture": 0}
            shape = dict(origin=trim(origin), size=trim(size), uv=bedrock_uv)
            anchor = [-pivot[0], *pivot[1:]]
            if spin:
                shape["rotation"] = spin
                shape["pivot"] = trim(centre or [a + b / 2 for a, b in zip(origin, size)])
                anchor = trim([-shape["pivot"][0], *shape["pivot"][1:]])
            bone["cubes"].append(shape)
            start = trim([-origin[0] - size[0], *origin[1:]])
            element = dict(name=label, box_uv=False, type="cube", uuid=mesh_id, export=True,
                           origin=anchor, faces=bb_uv, **{
                               "from": start, "to": trim([a + b for a, b in zip(start, size)]),
                           })
            if spin:
                element["rotation"] = mirror(spin)
            cubes.append(element)
            tree["children"].append(mesh_id)
    geometry = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": f"geometry.{name}", "texture_width": ATLAS, "texture_height": ATLAS,
                        "visible_bounds_width": bounds[0], "visible_bounds_height": bounds[1],
                        "visible_bounds_offset": list(bounds[2])},
        "bones": bones,
    }]}
    save_json(ASSETS / "geo" / f"{name}.geo.json", geometry)
    clips, bb_clips = {}, []
    for clip_name, loop, seconds, tracks in animations:
        key = f"animation.{clip_name}"
        clip = {"animation_length": seconds, "bones": {}}
        if loop:
            clip["loop"] = True
        clips[key] = clip
        animators = {}
        bb_clips.append(dict(uuid=uid(f"{name}/{key}"), name=key, loop="loop" if loop else "once",
                             length=seconds, snapping=20, animators=animators))
        for bone_name, channel, poses in tracks:
            clip["bones"].setdefault(bone_name, {})[channel] = {str(time): value for time, value in poses}
            animator = animators.setdefault(uid(f"{name}/{bone_name}"),
                                            dict(name=bone_name, type="bone", keyframes=[]))
            for time, value in poses:
                animator["keyframes"].append(dict(
                    channel=channel, time=time, interpolation="linear",
                    uuid=uid(f"{name}/{clip_name}/{bone_name}/{channel}/{time}"),
                    data_points=[dict(zip("xyz", map(str, value)))]))
    if clips:
        save_json(ASSETS / "animations" / f"{name}.animation.json",
                  {"format_version": "1.8.0", "animations": clips})
    save_json(ROOT / "blockbench" / f"{name}.bbmodel", dict(
        meta=dict(format_version="5.0", model_format="bedrock", box_uv=False), name=name, model_identifier=name,
        resolution=dict(width=ATLAS, height=ATLAS), elements=cubes, groups=groups, outliner=[outliner["root"]],
        textures=[dict(name=f"{name}.png", id="0", uuid=uid(f"{name}/texture"), width=ATLAS, height=ATLAS,
                       uv_width=ATLAS, uv_height=ATLAS, internal=True, visible=True,
                       source="data:image/png;base64," + base64.b64encode(diffuse).decode())],
        animations=bb_clips))


def cube(label, origin, size, material, front=None, rotation=None, pivot=None, faces=None):
    return label, origin, size, material, front, rotation, pivot, faces


def mirror(angles):
    """Blockbench stocke l'axe X inverse par rapport a la geometrie Bedrock."""
    return trim([angles[0], -angles[1], -angles[2]])


def trim(values):
    """Arrondit les coordonnees calculees pour garder des fichiers lisibles."""
    return [round(value + 0.0, 4) for value in values]


def ring(label, count, radius, centre, size, material, alternate=None):
    """Anneau horizontal (plan XZ) de petits paves orientes vers le centre."""
    shapes = []
    for index in range(count):
        angle = index * 360 / count
        radians = math.radians(angle)
        x = centre[0] + math.cos(radians) * radius
        z = centre[2] + math.sin(radians) * radius
        shapes.append(cube(f"{label} {index + 1}",
                           [x - size[0] / 2, centre[1] - size[1] / 2, z - size[2] / 2], size,
                           alternate if alternate and index % 2 else material,
                           rotation=[0, -angle, 0], pivot=[x, centre[1], z]))
    return shapes


def ring_z(label, count, radius, z, size, material):
    """Anneau vertical (plan XY) autour de l'axe Z."""
    shapes = []
    for index in range(count):
        angle = index * 360 / count
        radians = math.radians(angle)
        x, y = math.cos(radians) * radius, math.sin(radians) * radius
        shapes.append(cube(f"{label} {index + 1}",
                           [x - size[0] / 2, y - size[1] / 2, z - size[2] / 2], size, material,
                           rotation=[0, 0, angle], pivot=[x, y, z]))
    return shapes


def frame(label, half, thickness, z, depth, material):
    """Cadre carre evide, perpendiculaire a l'axe Z."""
    return [
        cube(f"{label} haut", [-half, half - thickness, z], [half * 2, thickness, depth], material),
        cube(f"{label} bas", [-half, -half, z], [half * 2, thickness, depth], material),
        cube(f"{label} gauche", [-half, -half + thickness, z], [thickness, half * 2 - thickness * 2, depth], material),
        cube(f"{label} droite", [half - thickness, -half + thickness, z], [thickness, half * 2 - thickness * 2, depth], material),
    ]


def rotation(bone, *keys):
    return bone, "rotation", keys


def motion(name, seconds, pose):
    return name, False, seconds, [
        rotation(bone, (0, [0, 0, 0]), (round(seconds * .22, 2), prep),
                 (round(seconds * .61, 2), action), (seconds, [0, 0, 0]))
        for bone, (prep, action) in pose.items()
    ]


patry = [
    ("root", None, [0, 0, 0], []),
    ("body", "root", [0, 13, 0], [
        cube("black 1", [-3.8, 12, -2.1], [7.6, 10, 4.2], "black"),
        cube("hair 1", [-4.35, 20.75, -2.55], [8.7, 1.9, 5.1], "hair"),
        cube("hair 2", [-4.05, 22.4, .6], [8.1, 4.6, 2.1], "hair", rotation=[-13, 0, 0], pivot=[0, 22.4, 1.6]),
        cube("hair dark 1", [-4.05, 22.3, .45], [8.1, .75, 2.2], "hair_dark", rotation=[-13, 0, 0], pivot=[0, 22.4, 1.6]),
        cube("hair 3", [-3.62, 12.4, -2.46], [2.7, 4.6, .5], "hair"),
        cube("hair 4", [.92, 12.4, -2.46], [2.7, 4.6, .5], "hair"),
        cube("hair 5", [-3.62, 12.4, 1.98], [7.24, 4.6, .5], "hair"),
        cube("hair 6", [-4.1, 12.4, -2.1], [.5, 4.6, 4.2], "hair"),
        cube("hair 7", [3.6, 12.4, -2.1], [.5, 4.6, 4.2], "hair"),
        cube("brass 1", [-3.66, 16.9, -2.5], [7.32, .35, 5], "brass"),
        cube("brass 2", [-4.12, 16.9, -2.52], [.42, .35, 5.04], "brass"),
        cube("brass 3", [3.7, 16.9, -2.52], [.42, .35, 5.04], "brass"),
        cube("brass 4", [-3.66, 20.6, -2.5], [7.32, .5, 5], "brass"),
        cube("brass 5", [-.75, 19.4, -2.7], [1.5, 1.1, .38], "brass"),
        cube("gold 1", [-.42, 19.6, -2.84], [.84, .7, .24], "gold"),
        cube("brass 6", [-.75, 18.1, -2.7], [1.5, 1.1, .38], "brass"),
        cube("gold 2", [-.42, 18.3, -2.84], [.84, .7, .24], "gold"),
        cube("brass 7", [-.75, 16.8, -2.7], [1.5, 1.1, .38], "brass"),
        cube("gold 3", [-.42, 17, -2.84], [.84, .7, .24], "gold"),
        cube("fold 1", [-3.95, 12.15, -2.62], [7.9, 1.25, .62], "fold"),
        cube("fold 2", [-3.95, 12.15, 1.98], [7.9, 1.25, .62], "fold"),
        cube("gold 4", [-1.6, 12, -2.78], [3.2, 1.6, .3], "gold"),
        cube("ruby 1", [-.45, 12.35, -2.9], [.9, .9, .22], "ruby"),
        cube("maroon 1", [2.1, 6.4, -2.72], [.7, 5.9, .7], "maroon"),
        cube("maroon 2", [2.95, 7.9, -2.66], [.62, 4.4, .62], "maroon"),
        cube("gold 5", [2.05, 5.5, -2.77], [.8, 1, .8], "gold"),
        cube("gold 6", [2.9, 7, -2.71], [.72, .95, .72], "gold"),
    ]),
    ("robe_skirt", "body", [0, 12.5, 0], [
        cube("hair 1", [-4.15, 7.2, -2.45], [8.3, 5.6, 4.9], "hair"),
        cube("hair 2", [-4.75, 3.4, -2.95], [9.5, 4, 5.9], "hair"),
        cube("hair 3", [-5.3, 2.3, -3.35], [10.6, 1.25, 6.7], "hair"),
        cube("maroon 1", [-5.36, 1.4, -3.41], [10.72, .95, 6.82], "maroon"),
        cube("brass 1", [-5.38, 2.3, -3.43], [10.76, .42, 6.86], "brass"),
        cube("black 1", [-1.5, 1.6, -3.5], [3, 6, .55], "black"),
    ]),
    ("mantle", "body", [0, 21, 2], [
        cube("fold 1", [-4.5, 14, 2.05], [9, 7.5, .52], "fold"),
        cube("fold 2", [-4.15, 7.3, 2.22], [8.3, 7.1, .47], "fold"),
        cube("brass 1", [-4.15, 7.3, 2.63], [8.3, .7, .18], "brass"),
        cube("maroon 1", [-4.2, 6.9, 2.2], [8.4, .85, .52], "maroon"),
        cube("brass 2", [-4.2, 7.75, 2.24], [8.4, .35, .5], "brass"),
    ]),
    ("head", "body", [0, 22, 0], [
        cube("skin 1", [-3.7, 22, -3.25], [7.4, 7, 6.5], "skin", "face"),
        cube("hair 1", [-4, 27.8, -3.52], [8, 2.5, 7.3], "hair"),
        cube("hair mid 1", [-3.8, 26.2, -3.7], [1.2, 2.4, .7], "hair_mid"),
        cube("hair 2", [-2.6, 27.1, -3.75], [2.7, 1.7, .74], "hair"),
        cube("hair 3", [1.5, 26.75, -3.56], [2.25, 1.9, .61], "hair"),
        cube("hair mid 2", [-3.65, 18, 2.46], [7.3, 11, 1.65], "hair_mid"),
        cube("hair dark 1", [-3, 16.7, 2.82], [5.8, 2, 1.25], "hair_dark"),
        cube("skin 2", [3.6, 24, -.45], [1.7, 1.32, 1.3], "skin"),
        cube("nose 1", [4.87, 24.85, -.43], [1, .78, 1.08], "nose"),
        cube("skin 3", [-5.3, 24, -.45], [1.7, 1.32, 1.3], "skin"),
        cube("nose 2", [-5.87, 24.85, -.43], [1, .78, 1.08], "nose"),
        cube("hair 4", [-2.75, 29.8, -2.3], [2.3, 1.35, 5.3], "hair"),
        cube("hair 5", [.45, 29.8, -2.3], [2.3, 1.35, 5.3], "hair"),
        cube("gold 1", [-.45, 29.9, -2], [.9, 1.15, 4.7], "gold"),
        cube("gold 2", [-3.95, 26.85, -3.5], [7.9, 1.05, .42], "gold"),
        cube("gold 3", [-4, 26.8, -1.2], [.55, 1.15, 2.6], "gold"),
        cube("gold 4", [3.45, 26.8, -1.2], [.55, 1.15, 2.6], "gold"),
        cube("gold 5", [-.55, 26.1, -3.72], [1.1, 2.9, .3], "gold"),
        cube("gold 6", [-1.75, 27.2, -3.72], [3.5, .95, .3], "gold"),
        cube("ruby 1", [-.45, 27.35, -3.9], [.9, .9, .26], "ruby"),
        cube("gold 7", [-3.1, 27.9, -3.55], [.8, .95, .35], "gold"),
        cube("gold 8", [2.3, 27.9, -3.55], [.8, .95, .35], "gold"),
        cube("gold 9", [-5.3, 21.9, -.42], [.75, 2.3, .75], "gold"),
        cube("gold 10", [-5.55, 20.3, -.62], [1.25, 1.7, 1.15], "gold"),
        cube("ruby 2", [-5.35, 20.75, -.78], [.85, .85, .28], "ruby"),
        cube("gold 11", [4.55, 21.9, -.42], [.75, 2.3, .75], "gold"),
        cube("gold 12", [4.3, 20.3, -.62], [1.25, 1.7, 1.15], "gold"),
        cube("ruby 3", [4.5, 20.75, -.78], [.85, .85, .28], "ruby"),
    ]),
    ("braid_right", "head", [-3.2, 27, -1], [
        cube("gold 1", [-3.65, 26, -3.7], [1.5, 1.1, 1.5], "gold"),
        cube("hair mid 1", [-3.485, 23.1, -3.675], [1.45, 2.98, 1.45], "hair_mid"),
        cube("hair dark 1", [-3.72, 20.2, -3.53], [1.36, 2.98, 1.36], "hair_dark"),
        cube("hair mid 2", [-3.395, 17.3, -3.385], [1.27, 2.98, 1.27], "hair_mid"),
        cube("hair dark 2", [-3.63, 14.4, -3.24], [1.18, 2.98, 1.18], "hair_dark"),
        cube("gold 2", [-3.5, 13.6, -3.15], [1.2, .9, 1.2], "gold"),
        cube("hair dark 3", [-3.35, 12.55, -3], [.9, 1.1, .9], "hair_dark"),
        cube("gold 3", [-5.15, 25.3, -3.25], [1.5, 1.1, 1.5], "gold"),
        cube("hair mid 3", [-4.985, 22.4, -3.225], [1.45, 2.98, 1.45], "hair_mid"),
        cube("hair dark 4", [-5.22, 19.5, -3.02], [1.36, 2.98, 1.36], "hair_dark"),
        cube("hair mid 4", [-4.895, 16.6, -2.815], [1.27, 2.98, 1.27], "hair_mid"),
        cube("hair dark 5", [-5.13, 13.7, -2.61], [1.18, 2.98, 1.18], "hair_dark"),
        cube("gold 4", [-5, 12.9, -2.46], [1.2, .9, 1.2], "gold"),
        cube("hair dark 6", [-4.85, 11.85, -2.31], [.9, 1.1, .9], "hair_dark"),
    ]),
    ("braid_left", "head", [3.2, 27, -1], [
        cube("gold 1", [2.15, 26, -3.7], [1.5, 1.1, 1.5], "gold"),
        cube("hair mid 1", [2.035, 23.1, -3.675], [1.45, 2.98, 1.45], "hair_mid"),
        cube("hair dark 1", [2.36, 20.2, -3.53], [1.36, 2.98, 1.36], "hair_dark"),
        cube("hair mid 2", [2.125, 17.3, -3.385], [1.27, 2.98, 1.27], "hair_mid"),
        cube("hair dark 2", [2.45, 14.4, -3.24], [1.18, 2.98, 1.18], "hair_dark"),
        cube("gold 2", [2.3, 13.6, -3.15], [1.2, .9, 1.2], "gold"),
        cube("hair dark 3", [2.45, 12.55, -3], [.9, 1.1, .9], "hair_dark"),
        cube("gold 3", [3.65, 25.3, -3.25], [1.5, 1.1, 1.5], "gold"),
        cube("hair mid 3", [3.535, 22.4, -3.225], [1.45, 2.98, 1.45], "hair_mid"),
        cube("hair dark 4", [3.86, 19.5, -3.02], [1.36, 2.98, 1.36], "hair_dark"),
        cube("hair mid 4", [3.625, 16.6, -2.815], [1.27, 2.98, 1.27], "hair_mid"),
        cube("hair dark 5", [3.95, 13.7, -2.61], [1.18, 2.98, 1.18], "hair_dark"),
        cube("gold 4", [3.8, 12.9, -2.46], [1.2, .9, 1.2], "gold"),
        cube("hair dark 6", [3.95, 11.85, -2.31], [.9, 1.1, .9], "hair_dark"),
    ]),
    ("arm_right", "body", [-5.1, 20.6, 0], [
        cube("black 1", [-7.2, 11, -1.8], [3.4, 10.8, 3.6], "black"),
        cube("white 1", [-7.23, 10.3, -1.83], [3.46, 1.38, 3.66], "white"),
        cube("skin 1", [-6.9, 7.7, -1.52], [2.8, 2.05, 3.04], "skin"),
    ], [0, 0, -6]),
    ("sleeve_right", "arm_right", [-5.3, 20.9, 0], [
        cube("hair 1", [-8, 21.3, -2.35], [4.3, 1.15, 4.7], "hair"),
        cube("hair 2", [-7.45, 14.8, -2], [3.2, 6.7, 4], "hair"),
        cube("hair 3", [-8.25, 12.6, -2.55], [4.25, 2.4, 5.1], "hair"),
        cube("hair 4", [-9.05, 11, -3.05], [5.35, 1.8, 6.1], "hair"),
        cube("maroon 1", [-9.15, 10.1, -3.15], [5.5, 1, 6.3], "maroon"),
        cube("brass 1", [-9.25, 9.6, -3.2], [5.65, .6, 6.4], "brass"),
        cube("black 1", [-9.05, 9.1, -3.05], [5.35, .55, 6.1], "black"),
    ]),
    ("arm_left", "body", [5.1, 20.6, 0], [
        cube("black 1", [3.8, 11, -1.8], [3.4, 10.8, 3.6], "black"),
        cube("white 1", [3.77, 10.3, -1.83], [3.46, 1.38, 3.66], "white"),
        cube("skin 1", [4.1, 7.7, -1.52], [2.8, 2.05, 3.04], "skin"),
    ], [0, 0, 6]),
    ("sleeve_left", "arm_left", [5.3, 20.9, 0], [
        cube("hair 1", [3.7, 21.3, -2.35], [4.3, 1.15, 4.7], "hair"),
        cube("hair 2", [4.25, 14.8, -2], [3.2, 6.7, 4], "hair"),
        cube("hair 3", [4, 12.6, -2.55], [4.25, 2.4, 5.1], "hair"),
        cube("hair 4", [3.7, 11, -3.05], [5.35, 1.8, 6.1], "hair"),
        cube("maroon 1", [3.65, 10.1, -3.15], [5.5, 1, 6.3], "maroon"),
        cube("brass 1", [3.6, 9.6, -3.2], [5.65, .6, 6.4], "brass"),
        cube("black 1", [3.7, 9.1, -3.05], [5.35, .55, 6.1], "black"),
    ]),
    ("leg_right", "root", [-1.9, 12.6, 0], [
        cube("black 1", [-3.7, 3.3, -1.8], [3.55, 9.4, 3.6], "black"),
        cube("fold 1", [-3.72, 0, -2.57], [3.59, 3.7, 4.43], "fold"),
    ]),
    ("leg_left", "root", [1.9, 12.6, 0], [
        cube("black 1", [.15, 3.3, -1.8], [3.55, 9.4, 3.6], "black"),
        cube("fold 1", [.13, 0, -2.57], [3.59, 3.7, 4.43], "fold"),
    ]),
    ("sword", "arm_right", [-5.55, 9.7, -.65], [
        cube("trim 1", [-6.03, 9.35, -2.62], [.96, 1, 3.34], "trim"),
        cube("gold 1", [-7.1, 9.3, -3.45], [3.1, 1.1, .8], "gold"),
        cube("core 1", [-5.98, 9.5, -15.2], [.86, .58, 12.4], "core"),
        cube("gold 2", [-6.55, 9.58, -12], [1.96, .4, 8.5], "gold"),
        cube("core 2", [-5.8, 9.6, -16.6], [.5, .34, 2.2], "core"),
    ]),
]
zero = [0, 0, 0]
animations = [
    ("idle", True, 2.4, [rotation("mantle", (0, [3, 0, 1]), (1.2, [6, 0, -2]), (2.4, [3, 0, 1]))]),
    ("walk", True, .6, [
        rotation("leg_left", (0, [28, 0, 0]), (.3, [-28, 0, 0]), (.6, [28, 0, 0])),
        rotation("leg_right", (0, [-28, 0, 0]), (.3, [28, 0, 0]), (.6, [-28, 0, 0])),
        rotation("arm_left", (0, [-21, 0, -7]), (.3, [23, 0, -7]), (.6, [-21, 0, -7])),
        rotation("arm_right", (0, [22, 0, 7]), (.3, [-22, 0, 7]), (.6, [22, 0, 7])),
        rotation("mantle", (0, [15, 0, -3]), (.3, [19, 0, 3]), (.6, [15, 0, -3])),
    ]),
    ("air", True, .7, [
        rotation("leg_left", (0, [-20, 0, -8]), (.7, [-20, 0, -8])),
        rotation("leg_right", (0, [22, 0, 5]), (.7, [22, 0, 5])),
        rotation("mantle", (0, [21, 0, 3]), (.35, [35, 0, -3]), (.7, [21, 0, 3])),
    ]),
    motion("dash", .32, {"body": ([14, 0, 0], [27, 0, 0]), "mantle": ([35, 0, 0], [64, 0, 0]),
                        "arm_right": ([22, 0, 13], [42, 0, 13]), "leg_left": ([-30, 0, 0], [-48, 0, 0])}),
    # Clips provisoires : tools/anim/light_technique_poses.py ecrit les cinq techniques (lot lumiere-refonte).
    # Le relancer apres ce script.
    motion("light_sword_of_judgment", .7, {
        "arm_left": ([-48, 0, -45], [-84, -10, -24]), "mantle": ([8, 0, -8], [24, 0, 6])}),
    motion("bright_judgment_whip", .38, {
        "arm_left": ([-76, 18, -70], [-81, -35, 16]), "body": ([0, 29, 5], [8, -41, -5]),
        "mantle": ([15, 0, 13], [35, 0, -16])}),
    motion("heaven_splitting_flash", .95, {
        "arm_left": ([-113, 0, -27], [-82, 0, -62]), "arm_right": ([-35, 0, 18], [-54, 0, 55]),
        "mantle": ([12, 0, 2], [25, 0, -8])}),
    ("light_shaft_of_divine_punishment", False, 1.45, [
        rotation("body", (0, zero), (.23, [-14, 0, 0]), (1.1, [-14, 0, 0]), (1.17, [14, 0, 0]), (1.45, zero)),
        rotation("arm_left", (0, zero), (.23, [-67, 19, 20]), (1.1, [-67, 19, 20]), (1.17, [-86, 0, -10]), (1.45, zero)),
        rotation("arm_right", (0, zero), (.23, [-67, -19, -20]), (1.1, [-67, -19, -20]), (1.17, [-86, 0, 10]), (1.45, zero)),
        rotation("mantle", (0, zero), (1.1, [17, 0, 0]), (1.2, [50, 0, 0]), (1.45, zero)),
    ]),
    motion("healing_ray_of_light", 1.75, {
        "arm_left": ([-36, -16, 23], [-38, -16, 26]), "body": ([8, 0, 0], [11, 0, 0]),
        "head": ([17, 0, 0], [10, 0, 0])}),
    # Clip provisoire : tools/cinematic/judgment_poses.py ecrit la choregraphie de l'ultime. Le relancer apres ce script.
    ("arrows_of_judgment", False, 3.25, [
        rotation("arm_left", (0, zero), (.34, [-160, 0, -14]), (1.2, [-117, 0, -56]), (1.58, [-76, 0, -65]), (3.25, zero)),
        rotation("arm_right", (0, zero), (.34, [-146, 0, 18]), (1.2, [-108, 0, 56]), (1.58, [-66, 0, 65]), (3.25, zero)),
        rotation("mantle", (0, zero), (.35, [42, 0, 0]), (1.6, [23, 0, -12]), (2.3, [32, 0, 10]), (3.25, zero)),
    ]),
]
book = [
    ("root", None, [0, 0, 0], []),
    ("book", "root", [0, 0, 0], [
        cube("binding 1", [-.4, -.2, -1.35], [.8, 10.4, 2.7], "binding"),
        cube("gold 1", [-.45, .6, -1.4], [.9, .5, 2.8], "gold"),
        cube("gold 2", [-.45, 8.9, -1.4], [.9, .5, 2.8], "gold"),
        cube("maroon 1", [.25, 9.9, -.35], [1.1, .35, .7], "maroon"),
        cube("maroon 2", [.45, 6.2, -.3], [.5, 3.8, .6], "maroon"),
        cube("gold 3", [.4, 5.4, -.35], [.6, .9, .7], "gold"),
    ]),
    ("back", "book", [0, 0, 0], [
        cube("white 1", [0, 0, 1], [7, 10, .3], "white"),
        cube("pages 1", [.3, .35, .08], [6.3, 9.3, .9], "pages", faces={"east": "leaves", "up": "leaves", "down": "leaves"}),
        cube("brass 1", [.5, .5, 1.3], [6.1, .4, .16], "brass"),
        cube("brass 2", [.5, 9.1, 1.3], [6.1, .4, .16], "brass"),
        cube("brass 3", [.5, .5, 1.3], [.4, 9, .16], "brass"),
        cube("brass 4", [6.2, .5, 1.3], [.4, 9, .16], "brass"),
        cube("gold 1", [6.65, -.12, .96], [.42, 10.24, .38], "gold"),
        cube("gold 2", [6.35, -.2, 1.3], [.9, .9, .2], "gold"),
        cube("gold 3", [6.35, 9.3, 1.3], [.9, .9, .2], "gold"),
        cube("gold 4", [-.05, -.2, 1.3], [.8, .8, .2], "gold"),
        cube("gold 5", [-.05, 9.4, 1.3], [.8, .8, .2], "gold"),
    ]),
    ("front", "book", [0, 0, 0], [
        cube("white 1", [0, 0, -1.3], [7, 10, .3], "white"),
        cube("pages 1", [.3, .35, -.98], [6.3, 9.3, .9], "pages", faces={"east": "leaves", "up": "leaves", "down": "leaves"}),
        cube("brass 1", [.5, .5, -1.46], [6.1, .4, .16], "brass"),
        cube("brass 2", [.5, 9.1, -1.46], [6.1, .4, .16], "brass"),
        cube("brass 3", [.5, .5, -1.46], [.4, 9, .16], "brass"),
        cube("brass 4", [6.2, .5, -1.46], [.4, 9, .16], "brass"),
        cube("gold 1", [6.65, -.12, -1.34], [.42, 10.24, .38], "gold"),
        cube("gold 2", [6.35, -.2, -1.46], [.9, .9, .2], "gold"),
        cube("gold 3", [6.35, 9.3, -1.46], [.9, .9, .2], "gold"),
        cube("gold 4", [-.05, -.2, -1.46], [.8, .8, .2], "gold"),
        cube("gold 5", [-.05, 9.4, -1.46], [.8, .8, .2], "gold"),
        cube("gold 6", [2, 5.3, -1.58], [1.4, 1.4, .22], "gold"),
        cube("gold 7", [3.6, 5.3, -1.58], [1.4, 1.4, .22], "gold"),
        cube("gold 8", [2, 3.7, -1.58], [1.4, 1.4, .22], "gold"),
        cube("gold 9", [3.6, 3.7, -1.58], [1.4, 1.4, .22], "gold"),
        cube("brass 5", [3.15, 4.85, -1.66], [.7, .7, .26], "brass"),
        cube("gold 10", [3.35, 2.15, -1.58], [.3, 1.65, .2], "gold"),
    ]),
    ("page_1", "book", [.3, 0, 0], [
        cube("pages 1", [.4, .7, -.09], [6.05, 8.7, .05], "pages"),
    ]),
    ("page_2", "book", [.3, 0, 0], [
        cube("pages 1", [.4, .7, -.02], [6.05, 8.7, .05], "pages"),
    ]),
    ("page_3", "book", [.3, 0, 0], [
        cube("pages 1", [.4, .7, .05], [6.05, 8.7, .05], "pages"),
    ]),
]
book_animations = [
    ("idle", True, 2., [rotation("book", (0, [0, -8, -4]), (1, [0, 7, 4]), (2, [0, -8, -4]))]),
    ("open", False, .35, [
        rotation("front", (0, zero), (.35, [0, 155, 0])),
        rotation("page_3", (0, zero), (.35, [0, 24, 0])),
    ]),
    ("pages", True, 1.4, [
        rotation("front", (0, [0, 155, 0]), (.75, [0, 147, 0]), (1.4, [0, 155, 0])),
        rotation("page_3", (0, [0, 24, 0]), (.4, [0, 150, 0]), (1.4, [0, 150, 0])),
        rotation("page_2", (0, zero), (.5, [0, 6, 0]), (.95, [0, 148, 0]), (1.4, [0, 148, 0])),
        rotation("page_1", (0, zero), (1., [0, 4, 0]), (1.4, [0, 96, 0])),
    ]),
    ("close", False, .35, [
        rotation("front", (0, [0, 155, 0]), (.35, zero)),
        rotation("page_1", (0, [0, 96, 0]), (.35, zero)),
        rotation("page_2", (0, [0, 148, 0]), (.35, zero)),
        rotation("page_3", (0, [0, 150, 0]), (.35, zero)),
    ]),
]

# --- Constructions de sorts -------------------------------------------------
# Un modele par technique de `LightMagic`, nomme comme l'identifiant du sort.
# Les six partagent la meme planche de couleurs que Patry.

light_sword_of_judgment = [
    ("root", None, [0, 0, 0], []),
    ("hilt", "root", [0, 0, 1], [
        cube("garde", [-3.4, -.55, -1.4], [6.8, 1.1, 1.5], "gold"),
        cube("quillons", [-3.9, -.3, -1.2], [7.8, .6, 1.1], "brass"),
        cube("poignee", [-.6, -.6, -.2], [1.2, 1.2, 3.6], "brass"),
        cube("pommeau", [-.8, -.8, 3.2], [1.6, 1.6, 1.6], "gold"),
        cube("aile droite", [-2.6, -.18, -3.6], [1.5, .36, 2.4], "core", rotation=[0, 26, 0]),
        cube("aile gauche", [1.1, -.18, -3.6], [1.5, .36, 2.4], "core", rotation=[0, -26, 0]),
    ]),
    ("blade", "hilt", [0, 0, 0], [
        cube("ame", [-.45, -.25, -25.5], [.9, .5, 25.5], "core"),
        cube("corps", [-.95, -.45, -21], [1.9, .9, 21], "gold"),
        cube("meplat", [-1.7, -.22, -15], [3.4, .44, 15], "ember"),
        cube("pointe", [-.3, -.16, -27.4], [.6, .32, 2.1], "halo"),
    ]),
]


def whip():
    """Lanieres chainees : chaque segment est un os, pour animer le claquement."""
    parts = [
        ("root", None, [0, 0, 0], []),
        ("grip", "root", [0, 0, 0], [
            cube("manche", [-.6, -.6, -.4], [1.2, 1.2, 3.2], "brass"),
            cube("pommeau", [-.75, -.75, 2.6], [1.5, 1.5, 1.2], "gold"),
        ]),
    ]
    parent, z = "grip", -.4
    for index in range(1, 9):
        width, length = 1.5 - index * .14, 4.6
        parts.append((f"segment_{index}", parent, [0, 0, z], [
            cube("maillon", [-width / 2, -width / 2, z - length], [width, width, length],
                 "core" if index % 2 else "gold"),
            cube("lueur", [-width / 2 - .18, -.1, z - length], [width + .36, .2, length], "halo"),
        ]))
        parent, z = f"segment_{index}", z - length
    parts.append(("tip", parent, [0, 0, z], [
        cube("dard", [-.35, -.35, z - 2.2], [.7, .7, 2.2], "gold"),
        cube("lame", [-.9, -.12, z - 3.6], [1.8, .24, 1.6], "core"),
        cube("pointe", [-.22, -.22, z - 4.6], [.44, .44, 1.1], "halo"),
    ]))
    return parts


def flash():
    spikes = []
    for axis, (dx, dy) in enumerate(((1, 0), (-1, 0), (0, 1), (0, -1))):
        x = 2. if dx > 0 else (-5.4 if dx < 0 else -.35)
        y = 2. if dy > 0 else (-5.4 if dy < 0 else -.35)
        spikes.append(cube(f"dard {axis + 1}", [x, y, -.35],
                           [3.4 if dx else .7, 3.4 if dy else .7, .7], "ember"))
    spikes.append(cube("dard avant", [-.3, -.3, 2.], [.6, .6, 4.2], "halo"))
    spikes.append(cube("dard arriere", [-.3, -.3, -6.2], [.6, .6, 4.2], "halo"))
    return [
        ("root", None, [0, 0, 0], []),
        ("core", "root", [0, 0, 0], [
            cube("noyau", [-1.6, -1.6, -1.6], [3.2, 3.2, 3.2], "core"),
            cube("facette x", [-2.1, -1.2, -1.2], [4.2, 2.4, 2.4], "gold"),
            cube("facette y", [-1.2, -2.1, -1.2], [2.4, 4.2, 2.4], "gold"),
            cube("facette z", [-1.2, -1.2, -2.1], [2.4, 2.4, 4.2], "gold"),
            cube("coeur", [-.9, -.9, -.9], [1.8, 1.8, 1.8], "halo"),
        ]),
        ("spikes", "root", [0, 0, 0], spikes),
        ("halo", "root", [0, 0, 0], ring("eclat", 10, 4.6, [0, 0, 0], [1.1, .4, .4], "core", "gold")),
    ]


def shaft():
    parts = [
        ("root", None, [0, 0, 0], []),
        ("shaft", "root", [0, 0, 0], [
            cube("ame", [-1.6, -1.6, -62], [3.2, 3.2, 62], "core"),
            cube("gaine", [-2.6, -2.6, -58], [5.2, 5.2, 58], "gold"),
            cube("arete large", [-3.4, -.8, -52], [6.8, 1.6, 52], "ember"),
            cube("arete haute", [-.8, -3.4, -52], [1.6, 6.8, 52], "ember"),
            cube("pointe", [-1., -1., -66], [2., 2., 4.6], "halo"),
        ]),
        ("muzzle", "root", [0, 0, 0],
         frame("cercle interne", 4.6, .9, -2.4, 1.3, "gold")
         + frame("cercle median", 6.2, .8, -1.1, 1.3, "ember")
         + frame("cercle externe", 7.8, .7, .2, 1.1, "brass")),
    ]
    for index, z in enumerate((-14, -30, -46)):
        parts.append((f"ring_{index + 1}", "root", [0, 0, z],
                      ring_z("eclat", 12, 4.4, z, [1.3, .5, .5], "gold" if index % 2 else "core")))
    return parts


def healing():
    height = 22
    pillars = []
    for index, (x, z) in enumerate(((4.6, 4.6), (-4.6, 4.6), (4.6, -4.6), (-4.6, -4.6))):
        pillars.append(cube(f"colonne {index + 1}", [x - .45, 1., z - .45], [.9, 19.5, .9], "core"))
        pillars.append(cube(f"socle {index + 1}", [x - .7, .4, z - .7], [1.4, .8, 1.4], "gold"))
    feathers = []
    for index in range(6):
        angle = index * 60
        radians = math.radians(angle)
        x, z = math.cos(radians) * 5.2, math.sin(radians) * 5.2
        feathers.append(cube(f"plume {index + 1}", [x - 1.1, height - .2, z - .3], [2.2, .4, 3.4],
                             "aura", rotation=[0, -angle, 0], pivot=[x, height, z]))
    return [
        ("root", None, [0, 0, 0], []),
        ("halo", "root", [0, height, 0],
         ring("couronne", 14, 6.2, [0, height, 0], [1.3, .5, .5], "gold", "core")
         + ring("couronne interne", 14, 4.4, [0, height + .4, 0], [.9, .35, .35], "core")),
        ("feathers", "halo", [0, height, 0], feathers),
        ("pillars", "root", [0, 0, 0], pillars),
        ("rings", "root", [0, 0, 0],
         ring("anneau bas", 12, 5.6, [0, 4.5, 0], [1.2, .45, .45], "core", "gold")
         + ring("anneau median", 12, 5.6, [0, 11.5, 0], [1.2, .45, .45], "gold", "core")
         + ring("anneau haut", 12, 5.6, [0, 18, 0], [1.2, .45, .45], "core", "gold")),
        ("glyph", "root", [0, 0, 0],
         ring("cercle", 18, 7., [0, .25, 0], [1.4, .4, .4], "gold")
         + ring("cercle interne", 12, 4.6, [0, .25, 0], [1.1, .35, .35], "core")),
        ("motes", "root", [0, 0, 0], [
            cube("etincelle 1", [2.6, 3.2, -1.], [.7, .7, .7], "core"),
            cube("etincelle 2", [-3.1, 7.4, 1.4], [.6, .6, .6], "gold"),
            cube("etincelle 3", [1.2, 13., 2.8], [.5, .5, .5], "core"),
            cube("etincelle 4", [-1.8, 16.4, -2.6], [.6, .6, .6], "gold"),
        ]),
    ]


arrows_of_judgment = [
    ("root", None, [0, 0, 0], []),
    ("arrow", "root", [0, 0, 0], [
        cube("hampe", [-.4, -.4, -12.], [.8, .8, 12.], "core"),
        cube("nervure", [-.7, -.18, -11.], [1.4, .36, 11.], "gold"),
        cube("pointe", [-.9, -.9, -15.4], [1.8, 1.8, 3.4], "gold"),
        cube("pointe fine", [-.6, -.6, -17.2], [1.2, 1.2, 1.9], "ember"),
        cube("eclat", [-.28, -.28, -18.6], [.56, .56, 1.5], "halo"),
    ]),
    ("fletching", "arrow", [0, 0, -.6], [
        cube("penne droite", [-2.1, -.15, -2.6], [2., .3, 2.6], "aura", rotation=[0, 18, 0]),
        cube("penne gauche", [.1, -.15, -2.6], [2., .3, 2.6], "aura", rotation=[0, -18, 0]),
        cube("penne basse", [-.15, -2.1, -2.6], [.3, 2., 2.6], "aura", rotation=[-18, 0, 0]),
        cube("penne haute", [-.15, .1, -2.6], [.3, 2., 2.6], "aura", rotation=[18, 0, 0]),
    ]),
]

SPELL_RIGS = {
    "light_sword_of_judgment": (light_sword_of_judgment, (4, 2, (0, 0, -.8))),
    "bright_judgment_whip": (whip(), (5, 2, (0, 0, -2.4))),
    "heaven_splitting_flash": (flash(), (2, 2, (0, 0, 0))),
    "light_shaft_of_divine_punishment": (shaft(), (10, 10, (0, 0, -2))),
    "healing_ray_of_light": (healing(), (3, 3, (0, .8, 0))),
    "arrows_of_judgment": (arrows_of_judgment, (3, 2, (0, 0, -.6))),
}


def item_texture():
    rows = [[(0, 0, 0, 0)] * 16 for _ in range(16)]
    for i in range(3, 15):
        x, y = i, 15 - i
        rows[y][x] = (*PALETTE["core"], 255)
        rows[y][x - 1] = (*PALETTE["gold"], 255)
        if x < 14:
            rows[y + 1][x] = (*PALETTE["amber"], 255)
    for x, y, color in [(1, 14, "gold"), (2, 13, "trim"), (3, 12, "trim"),
                        (3, 10, "gold"), (4, 11, "core"), (5, 12, "gold")]:
        rows[y][x] = (*PALETTE[color], 255)
    (ASSETS / "textures/item/light_sword.png").write_bytes(png(rows))


if __name__ == "__main__":
    rig("patry", patry, animations, "entity", (5, 4.5, (0, 1.3, 0)))
    rig("light_grimoire", book, book_animations, "item", (3, 3, (0, 1, 0)))
    for spell_name, (spell_parts, spell_bounds) in SPELL_RIGS.items():
        rig(spell_name, spell_parts, [], "entity", spell_bounds)
    item_texture()
    save_json(ASSETS / "models/item/light_sword.json", {
        "parent": "minecraft:item/handheld", "textures": {"layer0": "blackclover:item/light_sword"},
    })
    save_json(ASSETS / "models/item/patry_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})
