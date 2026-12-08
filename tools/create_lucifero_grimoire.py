"""Grimoire de Lucifero (magie de gravite) : modele, clips, texture et source Blockbench.

Reprend la mecanique de `create_patry_assets.py` (meme rig, memes clips `idle`, `open`, `pages`, `close`,
lus par `FloatingGrimoireEntity` et le rendu du grimoire en main). Seuls la forme et la planche changent :
couverture d'obsidienne, embleme de gravite (anneau violet autour d'un coeur noir a l'iris bleu glace,
les yeux de Lucifero), coins et cornes d'os sur le dos, fermoir violet.

Usage : python3 tools/create_lucifero_grimoire.py
Produit `geo/`, `animations/` et `textures/item/gravity_grimoire.*`, et `blockbench/gravity_grimoire.bbmodel`.
Editer le grimoire ici, jamais dans les fichiers generes.
"""

import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import create_patry_assets as base  # noqa: E402

cube = base.cube
NAME = "gravity_grimoire"

PALETTE = {
    "void": (9, 7, 14), "obsidian": (27, 21, 36), "fold": (44, 34, 58), "edge": (70, 56, 92),
    "violet": (122, 62, 196), "lilac": (184, 138, 250), "ice": (132, 214, 255),
    "bone": (226, 219, 204), "bone_dark": (171, 162, 148),
    "paper": (196, 188, 200), "paper_dark": (150, 140, 160), "ink": (48, 30, 70), "blood": (120, 22, 38),
}


def texture():
    """Planche 64 x 64 en carreaux de 8 : un carreau uni par couleur, puis les motifs."""
    tile, atlas = base.TILE, base.ATLAS
    rows = [[(0, 0, 0, 0)] * atlas for _ in range(atlas)]
    designs = {name: [[name] * tile for _ in range(tile)] for name in PALETTE}
    # Couverture : obsidienne veinee, liseres violets tres sombres en diagonale (pierre de l'Underworld).
    designs["cover"] = [list(row) for row in (
        "oooofooo", "ooofoooo", "oofooooe", "ofoooofo",
        "foooofoo", "oooofooo", "oeofoooo", "oofooooo",
    )]
    designs["emblem"] = [list(row) for row in (
        "vvvvvvvv", "vlvvvvlv", "vvddddvv", "vvdiidvv",
        "vvdiidvv", "vvddddvv", "vlvvvvlv", "vvvvvvvv",
    )]
    designs["pages"] = [list(row) for row in (
        "PPPPPPPP", "PppppppP", "PpkpkkpP", "PppppppP",
        "PpkkpkpP", "PppppppP", "PpkkkkpP", "PPPPPPPP",
    )]
    designs["leaves"] = [list(row) for row in (
        "pppppppp", "PPPPPPPP", "pppppppp", "PPPPPPPP",
        "pppppppp", "PPPPPPPP", "pppppppp", "PPPPPPPP",
    )]
    # Dos : bandes d'os sur l'obsidienne, comme des vertebres.
    designs["spine"] = [list(row) for row in (
        "oooooooo", "bbbbbbbb", "BBBBBBBB", "oooooooo",
        "oooooooo", "bbbbbbbb", "BBBBBBBB", "oooooooo",
    )]
    designs["horn"] = [list(row) for row in (
        "bbbbbbbb", "bbbBbbbb", "bbbbbbbB", "bBbbbbbb",
        "bbbbbBbb", "bbbbbbbb", "BbbbbbBb", "bbbbbbbb",
    )]
    symbols = dict(o="obsidian", f="fold", e="edge", v="violet", l="lilac", d="void", i="ice",
                   P="paper_dark", p="paper", k="ink", b="bone", B="bone_dark")
    tiles = {}
    for index, (name, design) in enumerate(designs.items()):
        x, y = index % (atlas // tile) * tile, index // (atlas // tile) * tile
        tiles[name] = [x, y]
        for dy, row in enumerate(design):
            for dx, color in enumerate(row):
                rgb = PALETTE[symbols.get(color, color)]
                # Grain leger sur les aplats sombres, pour qu'ils ne paraissent pas en plastique.
                if name in ("obsidian", "void", "fold") and (dx * 5 + dy * 3 + dx * dy) % 7 == 3:
                    rgb = tuple(min(255, value + 7) for value in rgb)
                rows[y + dy][x + dx] = (*rgb, 255)
    image = base.png(rows)
    return image, image, tiles


def emblem(z, depth, prefix):
    """Embleme de gravite sur une couverture : anneau de douze plaques violettes, coeur noir, iris glace."""
    centre_x, centre_y, radius = 3.5, 5.2, 2.05
    shapes = []
    for index in range(12):
        angle = index * 30
        radians = math.radians(angle)
        x, y = centre_x + math.cos(radians) * radius, centre_y + math.sin(radians) * radius
        shapes.append(cube(f"{prefix} anneau {index + 1}", [x - .45, y - .22, z], [.9, .44, depth],
                           "lilac" if index % 3 == 0 else "violet", rotation=[0, 0, angle + 90],
                           pivot=[x, y, z + depth / 2]))
    shapes.append(cube(f"{prefix} coeur", [centre_x - 1.1, centre_y - 1.1, z], [2.2, 2.2, depth], "emblem"))
    shapes.append(cube(f"{prefix} iris", [centre_x - .35, centre_y - .35, z - .06 if z < 0 else z + .06],
                       [.7, .7, depth], "ice"))
    return shapes


def corners(z, depth, prefix):
    """Coins d'os aux quatre angles de la couverture."""
    return [
        cube(f"{prefix} coin 1", [6.2, -.2, z], [1, 1, depth], "bone"),
        cube(f"{prefix} coin 2", [6.2, 9.2, z], [1, 1, depth], "bone"),
        cube(f"{prefix} coin 3", [-.1, -.2, z], [.9, .9, depth], "bone_dark"),
        cube(f"{prefix} coin 4", [-.1, 9.3, z], [.9, .9, depth], "bone_dark"),
    ]


def cover(side):
    """Plat avant (z negatif) ou arriere : obsidienne, pages, filet violet, coins, embleme."""
    front = side == "front"
    plate_z = -1.3 if front else 1.0
    trim_z = -1.46 if front else 1.3
    pages_z = -.98 if front else .08
    shapes = [
        cube(f"{side} plat", [0, 0, plate_z], [7, 10, .3], "cover"),
        cube(f"{side} pages", [.3, .35, pages_z], [6.3, 9.3, .9], "pages",
             faces={"east": "leaves", "up": "leaves", "down": "leaves"}),
        cube(f"{side} filet haut", [.5, 9.1, trim_z], [6.1, .3, .16], "violet"),
        cube(f"{side} filet bas", [.5, .6, trim_z], [6.1, .3, .16], "violet"),
        cube(f"{side} filet dos", [.5, .6, trim_z], [.3, 8.8, .16], "violet"),
        cube(f"{side} filet tranche", [6.3, .6, trim_z], [.3, 8.8, .16], "violet"),
        cube(f"{side} tranche", [6.65, -.12, plate_z - .04], [.42, 10.24, .38], "edge"),
    ]
    shapes += corners(trim_z, .2, side)
    if front:
        shapes += emblem(-1.6, .24, side)
    else:
        # Au dos, un simple anneau grave, sans iris.
        shapes += [shape for shape in emblem(1.36, .2, side) if "iris" not in shape[0]]
    return shapes


book = [
    ("root", None, [0, 0, 0], []),
    ("book", "root", [0, 0, 0], [
        cube("dos", [-.4, -.2, -1.35], [.8, 10.4, 2.7], "spine"),
        cube("vertebre basse", [-.48, .5, -1.42], [.96, .5, 2.84], "bone"),
        cube("vertebre haute", [-.48, 8.9, -1.42], [.96, .5, 2.84], "bone"),
        # Deux cornes d'os qui sortent du haut du dos, inclinees vers l'exterieur.
        cube("corne avant", [-.35, 10, -1.25], [.7, 1.7, .7], "horn", rotation=[-24, 0, 0], pivot=[0, 10.2, -.9]),
        cube("pointe avant", [-.22, 11.4, -1.85], [.44, 1, .44], "bone_dark", rotation=[-40, 0, 0],
             pivot=[0, 11.5, -1.6]),
        cube("corne arriere", [-.35, 10, .55], [.7, 1.7, .7], "horn", rotation=[24, 0, 0], pivot=[0, 10.2, .9]),
        cube("pointe arriere", [-.22, 11.4, 1.41], [.44, 1, .44], "bone_dark", rotation=[40, 0, 0],
             pivot=[0, 11.5, 1.6]),
        # Fermoir violet, comme la languette des autres grimoires.
        cube("fermoir", [.25, 9.9, -.35], [1.1, .35, .7], "violet"),
        cube("sangle", [.45, 6.2, -.3], [.5, 3.8, .6], "blood"),
        cube("boucle", [.4, 5.4, -.35], [.6, .9, .7], "lilac"),
    ]),
    ("back", "book", [0, 0, 0], cover("back")),
    ("front", "book", [0, 0, 0], cover("front")),
    ("page_1", "book", [.3, 0, 0], [cube("page", [.4, .7, -.09], [6.05, 8.7, .05], "pages")]),
    ("page_2", "book", [.3, 0, 0], [cube("page", [.4, .7, -.02], [6.05, 8.7, .05], "pages")]),
    ("page_3", "book", [.3, 0, 0], [cube("page", [.4, .7, .05], [6.05, 8.7, .05], "pages")]),
]


if __name__ == "__main__":
    base.texture = texture
    base.rig(NAME, book, base.book_animations, "item", (3, 3.5, (0, 1.2, 0)))
    print("grimoire de Lucifero regenere :", NAME)
