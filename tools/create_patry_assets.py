"""Rebuild the original Patry texture atlases and editable Blockbench sources."""

from pathlib import Path
from uuid import uuid5, NAMESPACE_URL
import base64
import json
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
}
TILE = 8
ATLAS = 64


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
    symbols = dict(h="hair_mid", s="skin", m="rune", i="ink", g="gold", n="nose",
                   v="shade", t="trim", b="black", c="cream", w="white")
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
                if key in ("gold", "core"):
                    glow[y + dy][x + dx] = pixel
    return png(rows), png(glow), tiles


def rig(name, parts, animations, folder):
    diffuse, emissive, tiles = texture()
    texture_file = ASSETS / "textures" / folder / f"{name}.png"
    texture_file.parent.mkdir(parents=True, exist_ok=True)
    texture_file.write_bytes(diffuse)
    if folder == "entity":
        texture_file.with_name(f"{name}_glowmask.png").write_bytes(emissive)
    bones, groups, cubes, outliner = [], [], [], {}
    for bone_name, parent, pivot, shapes in parts:
        bone = {"name": bone_name, "pivot": pivot, "cubes": []}
        if parent:
            bone["parent"] = parent
        bones.append(bone)
        group = uid(f"{name}/{bone_name}")
        groups.append(dict(name=bone_name, uuid=group, origin=[-pivot[0], *pivot[1:]], rotation=[0, 0, 0],
                           export=True, visibility=True, children=[]))
        tree = outliner[bone_name] = {"uuid": group, "isOpen": False, "children": []}
        if parent:
            outliner[parent]["children"].append(tree)
        for label, origin, size, material, front in shapes:
            mesh_id = uid(f"{name}/{bone_name}/{label}")
            bedrock_uv, bb_uv = {}, {}
            for face in FACES:
                key = front if face == "north" and front else material
                x, y = tiles[key]
                bedrock_uv[face] = {"uv": [x, y], "uv_size": [TILE, TILE]}
                swapped = {"east": "west", "west": "east"}.get(face, face)
                bb_uv[swapped] = {"uv": [x, y, x + TILE, y + TILE], "texture": 0}
            bone["cubes"].append(dict(origin=origin, size=size, uv=bedrock_uv))
            start = [-origin[0] - size[0], *origin[1:]]
            cubes.append(dict(name=label, box_uv=False, type="cube", uuid=mesh_id, export=True,
                              origin=[-pivot[0], *pivot[1:]], faces=bb_uv, **{
                                  "from": start, "to": [a + b for a, b in zip(start, size)],
                              }))
            tree["children"].append(mesh_id)
    geometry = {"format_version": "1.12.0", "minecraft:geometry": [{
        "description": {"identifier": f"geometry.{name}", "texture_width": ATLAS, "texture_height": ATLAS,
                        "visible_bounds_width": 4, "visible_bounds_height": 4, "visible_bounds_offset": [0, 1, 0]},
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
    save_json(ASSETS / "animations" / f"{name}.animation.json", {"format_version": "1.8.0", "animations": clips})
    save_json(ROOT / "blockbench" / f"{name}.bbmodel", dict(
        meta=dict(format_version="5.0", model_format="bedrock", box_uv=False), name=name, model_identifier=name,
        resolution=dict(width=ATLAS, height=ATLAS), elements=cubes, groups=groups, outliner=[outliner["root"]],
        textures=[dict(name=f"{name}.png", id="0", uuid=uid(f"{name}/texture"), width=ATLAS, height=ATLAS,
                       uv_width=ATLAS, uv_height=ATLAS, internal=True, visible=True,
                       source="data:image/png;base64," + base64.b64encode(diffuse).decode())],
        animations=bb_clips))


def cube(label, origin, size, material, front=None):
    return label, origin, size, material, front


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
        cube("robes", [-3.8, 12, -2.1], [7.6, 10, 4.2], "black"),
        cube("broad collar", [-4.3, 20.8, -2.5], [8.6, 1.8, 5], "white"),
        cube("front wrap", [-3.5, 12.4, -2.45], [7, 8.5, .45], "white"),
        cube("fold", [-1.8, 13.5, -2.62], [.55, 6.9, .23], "cream"),
        cube("sash", [-3.9, 12.2, -2.6], [7.8, 1.15, .6], "fold"),
        cube("medallion", [-.65, 19, -2.68], [1.3, 1.4, .35], "trim"),
        cube("sun clasp", [-.35, 19.35, -2.83], [.7, .7, .22], "gold"),
    ]),
    ("mantle", "body", [0, 21, 2], [
        cube("mantle top", [-4.5, 14, 2.05], [9, 7.5, .52], "cream"),
        cube("mantle tail", [-4.15, 7.3, 2.22], [8.3, 7.1, .47], "white"),
        cube("mantle hem", [-4.15, 7.3, 2.63], [8.3, .7, .18], "cream"),
    ]),
    ("head", "body", [0, 22, 0], [
        cube("face", [-3.7, 22, -3.25], [7.4, 7, 6.5], "skin", "face"),
        cube("white crown", [-4, 27.8, -3.52], [8, 2.5, 7.3], "hair"),
        cube("swept crown", [-2.9, 29.8, -2.5], [5.5, 1.05, 5.8], "hair"),
        cube("fringe right", [-3.8, 26.2, -3.7], [1.2, 2.4, .7], "hair_mid"),
        cube("fringe center", [-2.6, 27.1, -3.75], [2.7, 1.7, .74], "hair"),
        cube("fringe left", [1.5, 26.75, -3.56], [2.25, 1.9, .61], "hair"),
        cube("long rear hair", [-3.65, 18, 2.46], [7.3, 11, 1.65], "hair_mid"),
        cube("rear hair tips", [-3, 16.7, 2.82], [5.8, 2, 1.25], "hair_dark"),
        cube("left ear", [3.6, 24, -.45], [1.7, 1.32, 1.3], "skin"),
        cube("left ear point", [4.87, 24.85, -.43], [1, .78, 1.08], "nose"),
        cube("right ear", [-5.3, 24, -.45], [1.7, 1.32, 1.3], "skin"),
        cube("right ear point", [-5.87, 24.85, -.43], [1, .78, 1.08], "nose"),
    ]),
    ("arm_right", "body", [-5.1, 20.6, 0], [
        cube("right sleeve", [-7.2, 13, -1.8], [3.4, 8.8, 3.6], "black"),
        cube("right cuff", [-7.23, 12.3, -1.83], [3.46, 1.38, 3.66], "white"),
        cube("right hand", [-6.9, 10.5, -1.52], [2.8, 2.05, 3.04], "skin"),
    ]),
    ("arm_left", "body", [5.1, 20.6, 0], [
        cube("left sleeve", [3.8, 13, -1.8], [3.4, 8.8, 3.6], "black"),
        cube("left cuff", [3.77, 12.3, -1.83], [3.46, 1.38, 3.66], "white"),
        cube("left hand", [4.1, 10.5, -1.52], [2.8, 2.05, 3.04], "skin"),
    ]),
    ("leg_right", "root", [-1.9, 12.6, 0], [
        cube("right trouser", [-3.7, 3.3, -1.8], [3.55, 9.4, 3.6], "black"),
        cube("right boot", [-3.72, 0, -2.57], [3.59, 3.7, 4.43], "fold"),
    ]),
    ("leg_left", "root", [1.9, 12.6, 0], [
        cube("left trouser", [.15, 3.3, -1.8], [3.55, 9.4, 3.6], "black"),
        cube("left boot", [.13, 0, -2.57], [3.59, 3.7, 4.43], "fold"),
    ]),
    ("sword", "arm_right", [-5.55, 11.7, -.65], [
        cube("light grip", [-6.03, 11.35, -2.62], [.96, 1, 3.34], "trim"),
        cube("crossguard", [-7.1, 11.3, -3.45], [3.1, 1.1, .8], "gold"),
        cube("luminous core", [-5.98, 11.5, -15.2], [.86, .58, 12.4], "core"),
        cube("edge", [-6.55, 11.58, -12], [1.96, .4, 8.5], "gold"),
        cube("blade tip", [-5.8, 11.6, -16.6], [.5, .34, 2.2], "core"),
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
    ("arrows_of_judgment", False, 3.25, [
        rotation("arm_left", (0, zero), (.34, [-160, 0, -14]), (1.2, [-117, 0, -56]), (1.58, [-76, 0, -65]), (3.25, zero)),
        rotation("arm_right", (0, zero), (.34, [-146, 0, 18]), (1.2, [-108, 0, 56]), (1.58, [-66, 0, 65]), (3.25, zero)),
        rotation("mantle", (0, zero), (.35, [42, 0, 0]), (1.6, [23, 0, -12]), (2.3, [32, 0, 10]), (3.25, zero)),
    ]),
]
book = [
    ("root", None, [0, 0, 0], []),
    ("book", "root", [0, 0, 0], [cube("leather spine", [-.33, 0, -1.2], [.65, 10, 2.4], "trim")]),
    ("back", "book", [0, 0, 0], [
        cube("back cover", [0, 0, .95], [7, 10, .3], "cover"),
        cube("right leaves", [.23, .35, .05], [6.45, 9.3, .91], "pages"),
    ]),
    ("front", "book", [0, 0, 0], [
        cube("four-leaf seal", [0, 0, -1.22], [7, 10, .3], "cover"),
        cube("left leaves", [.23, .35, -.92], [6.45, 9.3, .92], "pages"),
    ]),
]
book_animations = [
    ("idle", True, 2., [rotation("book", (0, [0, -8, -4]), (1, [0, 7, 4]), (2, [0, -8, -4]))]),
    ("open", False, .35, [rotation("front", (0, zero), (.35, [0, 155, 0]))]),
    ("pages", True, 1.4, [rotation("front", (0, [0, 155, 0]), (.75, [0, 147, 0]), (1.4, [0, 155, 0]))]),
    ("close", False, .35, [rotation("front", (0, [0, 155, 0]), (.35, zero))]),
]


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
    rig("patry", patry, animations, "entity")
    rig("light_grimoire", book, book_animations, "item")
    item_texture()
    save_json(ASSETS / "models/item/light_sword.json", {
        "parent": "minecraft:item/handheld", "textures": {"layer0": "blackclover:item/light_sword"},
    })
    save_json(ASSETS / "models/item/patry_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})
