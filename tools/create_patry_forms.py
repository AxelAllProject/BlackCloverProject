"""Formes de Patry : elfe noir, protecteur d'Elysia et leurs grimoires.

Derive les modeles de create_patry_assets.py (memes os, memes cotes) : seules changent les couleurs, quelques
pieces de tenue et la couverture du livre. Les clips sont ceux de patry.animation.json, que le jeu relit tel quel ;
ils sont recopies dans les .bbmodel pour rester modifiables dans Blockbench.

    python3 tools/create_patry_forms.py
"""

from copy import deepcopy
import json
import math

import create_patry_assets as base
from create_patry_assets import cube, rig, uid, ROOT

PALETTE, GLOWING = dict(base.PALETTE), base.GLOWING


def swap(parts, bones, colors):
    """Change la matiere des pieces de ces os (tous si None), motif de face compris."""
    for index, entry in enumerate(parts):
        if bones is not None and entry[0] not in bones:
            continue
        shapes = [(label, origin, size, colors.get(material, material), colors.get(front, front), spin, centre, faces)
                  for label, origin, size, material, front, spin, centre, faces in entry[3]]
        parts[index] = (*entry[:3], shapes, *entry[4:])


def shapes(parts, bone):
    return next(entry[3] for entry in parts if entry[0] == bone)


def drop(parts, bone, *labels):
    kept = shapes(parts, bone)
    kept[:] = [shape for shape in kept if shape[0] not in labels]


def build(name, parts, palette, glowing, designs, symbols, folder, bounds):
    base.PALETTE.clear()
    base.PALETTE.update(PALETTE | palette)
    base.GLOWING = glowing
    base.DESIGNS.clear()
    base.DESIGNS.update(designs)
    base.SYMBOLS.clear()
    base.SYMBOLS.update(symbols)
    source = "patry" if folder == "entity" else "light_grimoire"
    rig(name, parts, [] if folder == "entity" else base.book_animations, folder, bounds)
    if folder != "entity":
        return
    # Les clips du modele de base, rebranches sur les os de la forme.
    target = ROOT / "blockbench" / f"{name}.bbmodel"
    model = json.loads(target.read_text(encoding="utf-8"))
    known = {group["name"] for group in model["groups"]}
    clips = json.loads((ROOT / "blockbench" / f"{source}.bbmodel").read_text(encoding="utf-8"))["animations"]
    for clip in clips:
        clip["uuid"] = uid(f"{name}/{clip['name']}")
        clip["animators"] = {uid(f"{name}/{bone['name']}"): bone for bone in clip["animators"].values()
                             if bone["name"] in known}
    model["animations"] = clips
    base.save_json(target, model)


# --- Elfe noir ---------------------------------------------------------------
DARK = {
    "skin": (112, 92, 94), "shade": (78, 62, 68), "nose": (130, 108, 108), "rune": (28, 20, 26),
    "hair": (229, 226, 224), "hair_mid": (198, 194, 201), "hair_dark": (148, 142, 152),
    "robe": (44, 39, 50), "robe_deep": (27, 23, 32), "black": (19, 16, 22), "fold": (24, 20, 28), "edge": (70, 58, 66),
    "white": (64, 56, 66), "maroon": (116, 20, 32), "ruby": (206, 36, 44), "brass": (198, 146, 44),
    "gold": (255, 222, 120), "void": (8, 6, 10), "rim": (255, 246, 214),
}
DARK_GLOW = ("gold", "rim")
DARK_FACE = ("hhhshhhh", "ssssssss", "mmmssmmm", "skksskks", "skgnngks", "smssssms", "sssiisss", "vssssssv")
DARK_DESIGNS = {
    "face": DARK_FACE,
    # Peau fendue : la lumiere passe par les fissures.
    "cracked": ("sssrssss", "ssrrsssv", "ssrssmss", "srrsmmss", "ssrmssss", "sssrrsss", "vssmrsss", "sssssrss"),
}
DARK_SYMBOLS = dict(k="void", r="rim", d="robe_deep", o="robe")

dark = deepcopy(base.patry)
swap(dark, {"body", "robe_skirt", "sleeve_right", "sleeve_left"}, {"hair": "robe", "hair_dark": "robe_deep"})
swap(dark, {"arm_right", "arm_left"}, {"skin": "cracked"})
swap(dark, {"mantle"}, {"maroon": "robe_deep"})
swap(dark, {"sword"}, {"core": "void", "gold": "rim", "trim": "void"})
# Manteau en lambeaux : cinq bandes inegales, une par feuille du grimoire.
for index, (x, drop_, width) in enumerate(((-4.6, 6.2, 1.7), (-2.75, 3.6, 1.6), (-.95, 5.1, 1.9), (1.15, 2.9, 1.6), (2.95, 5.7, 1.7))):
    turn, hinge = [0, 0, (index - 2) * 2.2], [x + width / 2, 7.2, 3.6]
    shapes(dark, "mantle").append(cube(f"lambeau {index + 1}", [x, 7.4 - drop_, 3.46], [width, drop_, .4], "fold",
                                       rotation=turn, pivot=hinge))
    shapes(dark, "mantle").append(cube(f"lisere {index + 1}", [x + .15, 7.4 - drop_ - .12, 3.48], [width - .3, .34, .42], "gold",
                                       rotation=turn, pivot=hinge))
# Fissure de lumiere dans le dos du manteau.
crack = ((1.2, 14.2), (.2, 12.6), (.9, 11.4), (-.7, 9.6), (-.1, 8.3), (-1.3, 6.4))
for index, ((x0, y0), (x1, y1)) in enumerate(zip(crack, crack[1:])):
    length = math.hypot(x1 - x0, y1 - y0)
    x, y = (x0 + x1) / 2, (y0 + y1) / 2
    shapes(dark, "mantle").append(cube(f"fissure {index + 1}", [x - .2, y - length / 2 - .1, 2.6], [.4, length + .2, .2], "rim",
                                       rotation=[0, 0, math.degrees(math.atan2(x0 - x1, y0 - y1)) * -1], pivot=[x, y, 2.7]))
# Epaules : eclats de lumiere noire qui percent le manteau, cernes d'un lisere clair.
for side in (-1, 1):
    for index, (reach, height, size) in enumerate(((4.9, 21.4, 5.2), (6.3, 21.2, 3.6))):
        x, z, name = side * reach, 1.5 + index * .6, f"{'droit' if side < 0 else 'gauche'} {index + 1}"
        turn = [-20, 0, -side * (20 + index * 13)]
        for label, width, depth, extra in (("eclat", .95, .8, 0), ("arete", 1.5, .3, .4)):
            shapes(dark, "body").append(cube(
                f"{label} {name}", [x - width / 2, height, z - depth / 2], [width, size + extra, depth],
                "void" if label == "eclat" else "rim", rotation=turn, pivot=[x, height, z]))

# --- Protecteur d'Elysia -----------------------------------------------------
ELYSIA = {
    "skin": (226, 190, 160), "shade": (190, 146, 124), "nose": (238, 208, 178), "rune": (196, 150, 122),
    "hair": (250, 248, 242), "hair_mid": (230, 229, 230), "hair_dark": (200, 198, 202),
    "robe": (242, 238, 224), "black": (96, 108, 98), "fold": (226, 220, 200), "edge": (170, 176, 158),
    "white": (238, 234, 220), "maroon": (118, 150, 112), "ruby": (86, 168, 132), "brass": (206, 164, 78),
    "gold": (255, 226, 138), "void": (14, 11, 16), "leaf": (148, 182, 132), "leaf_dark": (104, 140, 100),
}
ELYSIA_GLOW = ("core", "halo")
ELYSIA_DESIGNS = {
    # Vue de face, la colonne de droite est le cote gauche du personnage : sa sclere y reste noire.
    "face": ("hhhshhhh", "ssssssss", "ssssssss", "swgssgks", "swgnngks", "ssssssss", "sssiisss", "vssssssv"),
    # Bordure brodee de feuilles.
    "vine": ("llllllll", "eelleell", "leelleel", "lleellee", "eelleell", "leelleel", "lleellee", "llllllll"),
}
ELYSIA_SYMBOLS = dict(k="void", l="leaf", e="leaf_dark", i="shade")

elysia = deepcopy(base.patry)
swap(elysia, {"body", "robe_skirt", "sleeve_right", "sleeve_left"}, {"hair": "robe"})
swap(elysia, {"robe_skirt", "mantle", "sleeve_right", "sleeve_left"}, {"maroon": "vine"})
swap(elysia, {"mantle"}, {"fold": "robe"})
# Plus de plastron ni de rubans rouges : un col de feuilles et une etole.
drop(elysia, "body", "brass 5", "gold 1", "brass 6", "gold 2", "brass 7", "gold 3", "maroon 1", "maroon 2", "gold 5", "gold 6")
shapes(elysia, "body").extend([
    cube("etole droite", [-3.1, 5.2, -2.98], [1.5, 15.6, .34], "leaf"),
    cube("etole gauche", [1.6, 5.2, -2.98], [1.5, 15.6, .34], "leaf"),
    cube("bout droit", [-3.15, 4.6, -3.02], [1.6, .8, .42], "gold"),
    cube("bout gauche", [1.55, 4.6, -3.02], [1.6, .8, .42], "gold"),
    cube("broche", [-.8, 19.6, -2.82], [1.6, 1.6, .4], "gold", rotation=[0, 0, 45]),
    cube("pierre", [-.45, 19.95, -3.02], [.9, .9, .3], "ruby", rotation=[0, 0, 45]),
])
# Cheveux detaches a la place des tresses.
for side, bone in ((-1, "braid_right"), (1, "braid_left")):
    strands = []
    for index, (x, z, length, width) in enumerate(((3.75, -3.1, 9.5, 1.1), (4.0, -2.1, 11.5, 1.6), (4.1, -.5, 10.2, 1.5), (3.9, 1.0, 12., 1.6))):
        top = 27.2 - index * .25
        for step in range(2):
            size = length / 2
            shade = ("hair", "hair_mid")[step] if index % 2 == 0 else ("hair_mid", "hair_dark")[step]
            taper = width * (1 - .26 * step)
            strands.append(cube(f"meche {index + 1}.{step + 1}",
                                [side * x - taper / 2, top - size * (step + 1), z - taper / 2],
                                [taper, size + .1, taper], shade,
                                rotation=[0, 0, side * (2.5 + index)], pivot=[side * x, top, z]))
    for index, entry in enumerate(elysia):
        if entry[0] == bone:
            elysia[index] = (*entry[:3], strands, *entry[4:])
shapes(elysia, "head").append(cube("chevelure", [-3.5, 12.2, 2.7], [7, 7, 1.2], "hair_mid"))
shapes(elysia, "head").append(cube("pointe chevelure", [-2.7, 10.4, 2.85], [5.4, 2, .9], "hair_dark"))
drop(elysia, "head", "hair dark 1")


# --- Grimoires ---------------------------------------------------------------
def leaves(count, radius, centre, size, material, z=-1.58, start=90, missing=None, label="feuille"):
    """Feuilles en losange disposees en couronne : lues d'un coup d'oeil, cinq ne se confondent pas avec quatre."""
    placed = []
    for index in range(count):
        angle = math.radians(start + index * 360 / count)
        x, y = centre[0] + math.cos(angle) * radius, centre[1] + math.sin(angle) * radius
        placed.append(cube(f"{label} {index + 1}", [x - size / 2, y - size / 2, z], [size, size, .24],
                           missing if index == 0 and missing else material,
                           rotation=[0, 0, math.degrees(angle) + 45], pivot=[x, y, z + .12]))
    return placed


CLOVER = ("gold 6", "gold 7", "gold 8", "gold 9", "brass 5", "gold 10")

dark_book = deepcopy(base.book)
drop(dark_book, "front", *CLOVER)
swap(dark_book, None, {"white": "robe_deep", "maroon": "void"})
swap(dark_book, {"front", "back"}, {"brass": "edge"})
shapes(dark_book, "front").extend(leaves(5, 1.5, (3.5, 5.5), 1.42, "gold"))
shapes(dark_book, "front").extend(leaves(5, 1.5, (3.5, 5.5), .74, "void", z=-1.7, label="creux"))
shapes(dark_book, "front").extend([
    cube("coeur", [3.15, 5.15, -1.74], [.7, .7, .3], "rim", rotation=[0, 0, 45]),
    cube("tige", [3.36, 2.1, -1.58], [.28, 1.9, .2], "gold"),
])
DARK_BOOK_DESIGNS = {
    "pages": ("dddddddd", "dooooood", "dogoggod", "dooooood", "dggoggod", "dooooood", "dggggood", "dddddddd"),
    "leaves": ("dddddddd", "oooooooo", "dddddddd", "oooooooo", "dddddddd", "gggggggg", "dddddddd", "oooooooo"),
    "binding": ("kkkkkkkk", "gggggggg", "kkkkkkkk", "kkkkkkkk", "gggggggg", "kkkkkkkk", "kkkkkkkk", "gggggggg"),
}

elysia_book = deepcopy(base.book)
drop(elysia_book, "front", *CLOVER)
swap(elysia_book, None, {"maroon": "leaf"})
# La cinquieme feuille reste, gravee et refermee.
shapes(elysia_book, "front").extend(leaves(5, 1.5, (3.5, 5.5), 1.42, "gold", start=-54, missing="edge"))
shapes(elysia_book, "front").extend([
    cube("coeur", [3.15, 5.15, -1.7], [.7, .7, .3], "leaf", rotation=[0, 0, 45]),
    cube("tige", [3.36, 2.1, -1.6], [.28, 1.9, .2], "gold"),
])

if __name__ == "__main__":
    build("patry_dark", dark, DARK, DARK_GLOW, DARK_DESIGNS, DARK_SYMBOLS, "entity", (5, 4.5, (0, 1.3, 0)))
    build("patry_elysia", elysia, ELYSIA, ELYSIA_GLOW, ELYSIA_DESIGNS, ELYSIA_SYMBOLS, "entity", (5, 4.5, (0, 1.3, 0)))
    build("light_grimoire_dark", dark_book, DARK, DARK_GLOW, DARK_BOOK_DESIGNS, DARK_SYMBOLS, "item", (3, 3, (0, 1, 0)))
    build("light_grimoire_elysia", elysia_book, ELYSIA, ELYSIA_GLOW, {}, ELYSIA_SYMBOLS, "item", (3, 3, (0, 1, 0)))
