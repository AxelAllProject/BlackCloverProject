"""Grimoire classique a trois feuilles, commun aux PNJ nommes non jouables (docs/gameplay/PREMIERS_BOSS.md).

Un seul modele : la couverture est en cuir clair et le jeu la teinte a la couleur de la magie de son porteur
(os `cover_*`, voir `ClientRenderers.TintedBook`). Pages, coins et trefle gardent leurs couleurs. Les clips `idle`,
`open`, `pages` et `close` sont ceux que lit `FloatingGrimoireEntity`.

Usage : python3 tools/make_classic_grimoire.py
"""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from boss_kit import box, bone, build, clip, tone  # noqa: E402

NAME = "classic_grimoire"
LEATHER = ("leather", (214, 212, 216))
DARK = ("leather", (150, 148, 156))
BRASS = ("metal", (196, 158, 84))
PAPER = ("flat", (236, 226, 200))
EDGE = ("pages", (226, 214, 186))
RIBBON = ("cloth", (200, 198, 206))


def cover(art):
    """Filet en creux tout autour et quadrillage discret : un livre ordinaire, sans embleme de personnage."""
    for x in range(1, art.w - 1):
        art.dim(x, 1, .62)
        art.dim(x, art.h - 2, .62)
    for y in range(1, art.h - 1):
        art.dim(1, y, .62)
        art.dim(art.w - 2, y, .62)
    for y in range(3, art.h - 3):
        for x in range(3, art.w - 3):
            if (x + y) % 4 == 0 or (x - y) % 4 == 0:
                art.dim(x, y, .90)


def writing(art):
    ink = (96, 78, 70)
    for y in range(3, art.h - 2, 2):
        stop = art.w - 3 - (y * 5) % 4
        for x in range(2, stop):
            if (x * 3 + y) % 7:
                art.put(x, y, ink if (x + y) % 3 else tone(ink, 1.25))


def board(z, out, hinge):
    """Plat de couverture ; `out` : cote visible du livre ferme."""
    face = "north" if out < 0 else "south"
    return [box("plat", [0, 0, z], [7, 10, .4], LEATHER, art={face: cover})]


def trims(z, label):
    corners = []
    for i, (x, y) in enumerate(((5.7, -.12), (5.7, 8.82), (-.1, -.12), (-.1, 8.82))):
        corners.append(box(f"{label} coin {i + 1}", [x, y, z], [1.4, 1.3, .6], BRASS))
    return corners


def clover(z):
    """Trois feuilles en coeur et une tige : le trefle le plus courant du royaume."""
    out = [box("tige", [3.35, 2.3, z], [.4, 2.0, .25], BRASS, turn=[0, 0, 10], pivot=[3.5, 4.2, z]),
           box("coeur du trefle", [3.2, 4.35, z - .08], [.7, .7, .3], BRASS)]
    for i, (x, y, turn) in enumerate(((3.55, 6.0, 0), (2.15, 4.35, 55), (4.95, 4.35, -55))):
        out += [box(f"feuille {i + 1} a", [x - 1.05, y - .75, z], [1.15, 1.5, .25], BRASS, turn=[0, 0, turn + 18], pivot=[x, y, z]),
                box(f"feuille {i + 1} b", [x - .1, y - .75, z], [1.15, 1.5, .25], BRASS, turn=[0, 0, turn - 18], pivot=[x, y, z])]
    return out


def book():
    sides = {"east": EDGE, "up": EDGE, "down": EDGE}
    bones = [
        bone("root", None, [0, 0, 0], []),
        bone("book", "root", [0, 0, 0], []),
        bone("cover_spine", "book", [0, 0, 0], [
            box("dos", [-.45, 0, -1.4], [.45, 10, 2.8], LEATHER),
            box("nerf 1", [-.6, 1.6, -1.45], [.5, .6, 2.9], DARK), box("nerf 2", [-.6, 4.7, -1.45], [.5, .6, 2.9], DARK),
            box("nerf 3", [-.6, 7.8, -1.45], [.5, .6, 2.9], DARK)]),
        bone("back", "book", [0, 0, 0], [box("pages", [.2, .35, .06], [6.35, 9.3, .95], PAPER, faces=sides, art={"north": writing}),
                                         *trims(.92, "dos")]),
        bone("cover_back", "back", [0, 0, 0], board(1.0, 1, 0)),
        bone("front", "book", [0, 0, 0], [box("pages", [.2, .35, -1.01], [6.35, 9.3, .95], PAPER, faces=sides, art={"south": writing}),
                                          *trims(-1.52, "face"), *clover(-1.62)]),
        bone("cover_front", "front", [0, 0, 0], board(-1.4, -1, 0)),
        bone("strap", "cover_back", [7, 5, 0], [box("marque-page", [2.4, -1.5, .1], [.8, 1.9, .2], RIBBON)]),
    ]
    for i, z in enumerate((-.09, -.02, .05)):
        bones.append(bone(f"page_{i + 1}", "book", [.3, 0, 0], [
            box("feuille", [.4, .7, z], [6.0, 8.7, .05], PAPER, art={"north": writing, "south": writing})]))
    z = [0, 0, 0]
    clips = [
        clip("idle", 2.0, True, book=[(0, [0, -8, -4]), (1, [0, 7, 4]), (2, [0, -8, -4])]),
        clip("open", .35, front=[(0, z), (.35, [0, 155, 0])], page_3=[(0, z), (.35, [0, 24, 0])]),
        clip("pages", 1.4, True, front=[(0, [0, 155, 0]), (.75, [0, 147, 0]), (1.4, [0, 155, 0])],
             page_3=[(0, [0, 24, 0]), (.4, [0, 150, 0]), (1.4, [0, 150, 0])],
             page_2=[(0, z), (.5, [0, 6, 0]), (.95, [0, 148, 0]), (1.4, [0, 148, 0])],
             page_1=[(0, z), (1.0, [0, 4, 0]), (1.4, [0, 96, 0])]),
        clip("close", .35, front=[(0, [0, 155, 0]), (.35, z)], page_1=[(0, [0, 96, 0]), (.35, z)],
             page_2=[(0, [0, 148, 0]), (.35, z)], page_3=[(0, [0, 150, 0]), (.35, z)]),
    ]
    build(NAME, bones, clips, folder="item", width=64, bounds=(2, 2, (0, .5, 0)))


if __name__ == "__main__":
    book()
