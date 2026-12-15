#!/usr/bin/env python3
"""Tenues des mages sans nom (PROGRESSION.md, section 7), sans dependance et sans image source.

Ecrit dans textures/entity/mage/ :
  <id>_<variante>.png  peau de joueur 64x64 (bras larges), trois variantes de visage, de cheveux et de teinte ;
  <id>_gear.png        pieces en volume de MageGearLayer (cape, col, epaulieres, pans, capuche, grimoire).

Les emblemes (trefle, losange, pique, oeil sous un soleil) sont dessines ici, pixel par pixel : aucun motif n'est repris
de l'oeuvre. Le decoupage des pieces en volume est partage avec MageGearLayer.java : les changer ensemble.

Usage : python3 tools/make_mage_outfits.py
"""
import random
import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/blackclover/textures/entity/mage"
CLEAR = (0, 0, 0, 0)

# ------------------------------------------------------------------ outils


def rgb(value):
    return (value >> 16 & 255, value >> 8 & 255, value & 255)


def shade(color, factor):
    """Au-dela de 1, la couleur tire vers une lumiere chaude ; en dessous, vers une ombre froide."""
    r, g, b = color
    if factor >= 1:
        t = min(1, factor - 1)
        return tuple(int(c + (w - c) * t) for c, w in zip(color, (255, 246, 222)))
    return int(r * factor), int(g * (factor + (1 - factor) * .04)), int(min(255, b * (factor + (1 - factor) * .14)))


class Canvas:
    def __init__(self, seed):
        self.px = [[CLEAR] * 64 for _ in range(64)]
        self.rng = random.Random(seed)

    def set(self, x, y, color, factor=1.0):
        if 0 <= x < 64 and 0 <= y < 64:
            self.px[y][x] = (*shade(color, factor), 255)

    def clear(self, x, y):
        self.px[y][x] = CLEAR

    def save(self, name):
        rows = b"".join(b"\0" + b"".join(bytes(p) for p in row) for row in self.px)
        chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / f"{name}.png").write_bytes(
            b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 64, 64, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))


class Box:
    """Faces d'un cube de modele Minecraft depliees en (u, v)."""

    def __init__(self, canvas, u, v, w, h, d):
        self.c, self.w, self.h, self.d = canvas, w, h, d
        self.rects = {
            "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}

    def dot(self, face, x, y, color, factor=1.0):
        u, v, w, h = self.rects[face]
        if 0 <= x < w and 0 <= y < h:
            self.c.set(u + x, v + y, color, factor)

    def erase(self, face, x, y):
        u, v, w, h = self.rects[face]
        if 0 <= x < w and 0 <= y < h:
            self.c.clear(u + x, v + y)

    def wrap(self, y):
        """Pixels d'une ligne horizontale qui fait le tour du cube."""
        for face in ("right", "front", "left", "back"):
            for x in range(self.rects[face][2]):
                yield face, x, y

    def cloth(self, color, rows=None, grain=.05, fold=.10, caps=True):
        """Tissu : plis verticaux, bas plus sombre, flancs dans l'ombre."""
        rows = range(self.h) if rows is None else rows
        folds = [self.c.rng.uniform(-fold, fold) for _ in range(16)]
        light = {"front": 1.0, "back": .9, "right": .84, "left": .84}
        for y in rows:
            for face, x, _ in self.wrap(y):
                f = light[face] + folds[(x * 2 + len(face)) % 16] + self.c.rng.uniform(-grain, grain) - .14 * y / max(1, self.h)
                self.dot(face, x, y, color, f)
        if caps:
            for face, f in (("top", 1.06), ("bottom", .62)):
                for x in range(self.rects[face][2]):
                    for y in range(self.rects[face][3]):
                        self.dot(face, x, y, color, f + self.c.rng.uniform(-grain, grain))

    def band(self, y, color, factor=1.0):
        for face, x, row in self.wrap(y):
            self.dot(face, x, row, color, factor * (.86 if face in ("right", "left") else 1))

    def motif(self, face, x, y, rows, palette):
        """Petit dessin en caracteres ; l'espace laisse le fond."""
        for dy, row in enumerate(rows):
            for dx, key in enumerate(row):
                if key != " ":
                    color, factor = palette[key]
                    self.dot(face, x + dx, y + dy, color, factor)


class Skin:
    def __init__(self, seed):
        c = self.c = Canvas(seed)
        self.head, self.hat = Box(c, 0, 0, 8, 8, 8), Box(c, 32, 0, 8, 8, 8)
        self.body, self.jacket = Box(c, 16, 16, 8, 12, 4), Box(c, 16, 32, 8, 12, 4)
        self.arms = [Box(c, 40, 16, 4, 12, 4), Box(c, 32, 48, 4, 12, 4)]
        self.sleeves = [Box(c, 40, 32, 4, 12, 4), Box(c, 48, 48, 4, 12, 4)]
        self.legs = [Box(c, 0, 16, 4, 12, 4), Box(c, 16, 48, 4, 12, 4)]
        self.pants = [Box(c, 0, 32, 4, 12, 4), Box(c, 0, 48, 4, 12, 4)]


# ------------------------------------------------------------------ visages et cheveux

SKINS = [rgb(0xE8B98F), rgb(0xC98F62), rgb(0x8A5A3B), rgb(0xF2CDAE)]


def face(s, skin, iris, brow, mouth=True, scar=False, stubble=None, stern=True):
    h = s.head
    h.cloth(skin, grain=.018, fold=.0)
    for y in range(8):
        for x in range(8):
            h.dot("front", x, y, skin, 1.04 - .05 * abs(x - 3.5) / 3.5 - (.07 if y == 7 else 0))
    for x, inner in ((1, 2), (6, 5)):
        h.dot("front", x, 4, rgb(0xF6F3EC))
        h.dot("front", inner, 4, iris)
        h.dot("front", x, 3, brow)
        h.dot("front", inner, 3, brow, .85 if stern else 1.15)
        h.dot("front", x, 5, skin, .88)
        h.dot("front", inner, 5, skin, .93)
    h.dot("front", 3, 5, skin, .9)
    h.dot("front", 4, 5, skin, .86)
    if mouth:
        h.dot("front", 3, 6, skin, .66)
        h.dot("front", 4, 6, skin, .66)
    if stubble:
        for x in range(1, 7):
            h.dot("front", x, 7, stubble, .95 if x % 2 else 1.08)
        for x in (1, 2, 5, 6):
            h.dot("front", x, 6, stubble, 1.1)
        for side, xs in (("right", (6, 7)), ("left", (0, 1))):
            for x in xs:
                h.dot(side, x, 6, stubble)
                h.dot(side, x, 7, stubble)
    if scar:
        for x, y in ((6, 2), (6, 5), (5, 6)):
            h.dot("front", x, y, rgb(0xB4604E))


def hair(s, color, style):
    """crop : court ; long : jusqu'aux epaules ; wild : meches ; swept : plaque en arriere."""
    h, over, rng = s.head, s.hat, s.c.rng
    strand = lambda x, y: .9 + .16 * ((x * 3 + y) % 4 == 0) - .12 * ((x + y * 2) % 5 == 0) + rng.uniform(-.04, .04)
    for x in range(8):
        for y in range(8):
            h.dot("top", x, y, color, 1.08 * strand(x, y))
            over.dot("top", x, y, color, 1.14 * strand(x, y + 1))
    back = {"crop": 5, "long": 8, "wild": 6, "swept": 6}[style]
    side = {"crop": 3, "long": 8, "wild": 5, "swept": 4}[style]
    for x in range(8):
        for y in range(back):
            h.dot("back", x, y, color, strand(x, y) * (1 - .03 * y))
        for y in range(side):
            h.dot("right", x, y, color, .9 * strand(x, y))
            h.dot("left", x, y, color, .9 * strand(x, y))
        if style in ("wild", "long"):
            for y in range(back - (x % 3 if style == "wild" else 0)):
                over.dot("back", x, y, color, 1.05 * strand(x + 1, y))
            for y in range(side - (x * 5 % 4 if style == "wild" else 0)):
                if style == "long" and (x > 5 or x < 1) and y > 5:
                    continue
                over.dot("right", x, y, color, .96 * strand(x, y + 2))
                over.dot("left", 7 - x, y, color, .96 * strand(x, y + 2))
        else:
            for y in range(2):
                over.dot("back", x, y, color, 1.05 * strand(x, y))
                over.dot("right", x, y, color, .96 * strand(x, y))
                over.dot("left", x, y, color, .96 * strand(x, y))
    fringe = {"crop": (2, 1, 2, 1, 1, 2, 1, 2), "long": (4, 3, 2, 1, 1, 2, 3, 4), "wild": (3, 1, 2, 3, 1, 2, 1, 3),
              "swept": (2, 1, 1, 1, 1, 1, 1, 2)}[style]
    for x, depth in enumerate(fringe):
        for y in range(depth):
            h.dot("front", x, y, color, strand(x, y))
            if style != "swept" or y == 0:
                over.dot("front", x, y, color, 1.1 * strand(x, y))


# ------------------------------------------------------------------ vetements

LEATHER, STEEL, GOLD, DARK = rgb(0x5B3E28), rgb(0x9AA4B2), rgb(0xD9A93C), rgb(0x2A2530)


def dress(s, top, sleeve, trousers, boots, belt=LEATHER, buckle=GOLD, gloves=None, skin=SKINS[0], cuff=None, boot_rows=5):
    s.body.cloth(top)
    s.body.band(9, belt, .95)
    s.body.band(10, belt, .75)
    for x in (3, 4):
        s.body.dot("front", x, 9, buckle, 1.12)
        s.body.dot("front", x, 10, buckle, .85)
    for arm in s.arms:
        arm.cloth(sleeve)
        hand = gloves or skin
        for y in (10, 11):
            arm.band(y, hand, 1 if y == 10 else .88)
        for x in range(4):
            for y in range(4):
                arm.dot("bottom", x, y, hand, .8)
        arm.band(9, cuff or sleeve, 1.05 if cuff else .72)
        if gloves:
            arm.band(8, gloves, 1.06)
    for leg in s.legs:
        leg.cloth(trousers)
        leg.cloth(boots, rows=range(12 - boot_rows, 12), caps=False)
        leg.band(12 - boot_rows, boots, 1.2)
        for x in range(4):
            for y in range(4):
                leg.dot("bottom", x, y, boots, .5)


CLUB = [" a ", "aaa", " a ", " b "]
TREFOIL = [" aa ", " aa ", "aaaa", "aabb", " b  "]
LOZENGE = ["  a  ", " aab ", "aaabb", " abb ", "  b  "]
PIKE = ["  a  ", " aaa ", "aaabb", "aabbb", "  a  ", " aab "]


def clover(s, variant, top, trim, trousers, boots, plate, hairs, name):
    skin = SKINS[(variant + (1 if name == "senior" else 0)) % 4]
    dress(s, top, rgb(0xE9E2D0), trousers, boots, skin=skin, cuff=trim, gloves=LEATHER if plate else None)
    # Tunique croisee bordee, chemise claire au col.
    for y in range(9):
        s.body.dot("front", 3 if y < 4 else 4, y, trim, 1.0 - .03 * y)
    for x in (2, 3, 4, 5):
        s.body.dot("front", x, 0, rgb(0xF3EEE0))
    s.body.dot("front", 3, 1, rgb(0xF3EEE0), .95)
    s.body.dot("front", 4, 1, rgb(0xF3EEE0), .9)
    for box in s.sleeves:  # manches larges, en volume
        box.cloth(top, rows=range(0, 5), caps=False)
        box.band(4, trim)
        for x in range(4):
            for y in range(4):
                box.dot("top", x, y, top, 1.08)
    if plate:
        # Demi-plastron d'acier pour le superieur, gorgerin pour l'intermediaire.
        for y in range(1, 4 if name == "intermediate" else 7):
            for x in range(1, 7):
                s.jacket.dot("front", x, y, STEEL, 1.18 - .06 * y - .05 * abs(x - 2.5))
                s.jacket.dot("back", x, y, STEEL, 1.0 - .05 * y)
        for x in range(1, 7):
            s.jacket.dot("front", x, 4 if name == "intermediate" else 7, trim)
        if name == "senior":
            s.jacket.motif("front", 2, 2, TREFOIL, {"a": (GOLD, 1.15), "b": (GOLD, .8)})
    else:
        s.body.motif("front", 5, 3, CLUB, {"a": (trim, 1.1), "b": (trim, .8)})
    face(s, skin, rgb((0x3C7A4C, 0x3A5F9E, 0x6A4626)[variant]), hairs[variant][0], stern=name != "junior",
         stubble=hairs[variant][0] if name == "senior" and variant == 1 else None)
    hair(s, *hairs[variant])


def bandit(s, variant):
    skin = SKINS[(1, 0, 2)[variant]]
    rags = rgb((0x6E5638, 0x5A5B45, 0x6B4A3C)[variant])
    scarf = rgb((0xA33A2B, 0x3F5E6E, 0xB07A2A)[variant])
    dress(s, rags, rags, rgb(0x453A2F), rgb(0x33271D), buckle=rgb(0x8C8C86), skin=skin, boot_rows=4)
    rng = s.c.rng
    # Chemise ouverte, coutures grossieres, pieces rapportees, une manche arrachee.
    for y in range(5):
        for x in range(3 - (y < 3), 5 + (y < 3)):
            s.body.dot("front", x, y, skin, 1.0 - .04 * y)
    for x, y in ((1, 6), (2, 7), (6, 5), (5, 8), (1, 2)):
        s.body.dot("front", x, y, rags, .58)
    for x in range(2, 5):
        for y in range(3, 6):
            s.body.dot("back", x, y, shade(rags, 1.25), 1 if (x + y) % 2 else .86)
    for y in range(9 if variant != 1 else 5, 4, -1):
        s.arms[0].band(y, skin, 1.0 - .01 * y)
    for y in (6, 8):
        s.arms[0].band(y, rgb(0xD8CDB4), .95)
    for leg in s.legs:
        for _ in range(5):
            leg.dot(rng.choice(("front", "left", "right")), rng.randrange(4), rng.randrange(1, 7), rgb(0x2E261F))
        leg.dot("front", 1 + variant % 2, 4, skin, .9)
    # Baudrier en travers du torse.
    for y in range(9):
        x = y * 7 // 8
        s.jacket.dot("front", x, y, LEATHER, 1.1)
        s.jacket.dot("front", x + 1, y, LEATHER, .8)
        s.jacket.dot("back", 7 - x, y, LEATHER, 1.0)
        s.jacket.dot("back", 6 - x, y, LEATHER, .8)
    brow = rgb((0x2B1D14, 0x6B4423, 0x15100D)[variant])
    face(s, skin, rgb(0x3A2A1C), brow, scar=variant != 1, stubble=brow if variant != 2 else None)
    hair(s, brow, ("wild", "crop", "swept")[variant])
    if variant == 1:  # foulard sur le nez
        for y in (5, 6, 7):
            for face_name, x, _ in s.hat.wrap(y):
                s.hat.dot(face_name, x, y, scarf, (1.05 if y == 5 else .88) * (1 if (x + y) % 3 else .85))
    else:  # bandana noue
        for y in (1, 2):
            for face_name, x, _ in s.hat.wrap(y):
                s.hat.dot(face_name, x, y, scarf, (1.1 if y == 1 else .85) * (1 if (x * 2 + y) % 5 else .78))
        for x, y in ((3, 3), (4, 3), (2, 4), (4, 4), (2, 5)):
            s.hat.dot("back", x, y, scarf, .9)


def scout(s, variant):
    skin = SKINS[(3, 0, 1)[variant]]
    coat, trim = rgb((0x3A2F52, 0x2F3550, 0x43304A)[variant]), rgb(0xAEB9D6)
    dress(s, coat, shade(coat, .86), rgb(0x23202E), rgb(0x1A1720), belt=rgb(0x1A1720), buckle=trim, gloves=DARK, skin=skin, boot_rows=6)
    # Veste croisee a boutons d'argent, brassards lies, pique brode.
    for y in range(9):
        s.body.dot("front", 2, y, trim, .62)
        if y % 2 == 1:
            s.body.dot("front", 1, y, trim, 1.1)
            s.body.dot("front", 6, y, trim, .95)
    s.body.motif("back", 1, 1, PIKE, {"a": (trim, 1.0), "b": (trim, .78)})
    for arm in s.arms:
        for y in (5, 7):
            arm.band(y, trim, .55)
    for leg in s.legs:
        leg.band(3, DARK, 1.2)
    for box in s.pants:
        box.cloth(coat, rows=range(0, 3), caps=False)
    face(s, skin, rgb((0x7A8FD0, 0x8C6FC0, 0x4E6C8A)[variant]), rgb(0x1D1822))
    hair(s, rgb((0xC9CCD8, 0x2B2433, 0x7B2F3B)[variant]), ("crop", "wild", "swept")[variant])
    if variant != 2:  # masque de froid
        for y in (5, 6, 7):
            for face_name, x, _ in s.hat.wrap(y):
                if face_name != "back":
                    s.hat.dot(face_name, x, y, rgb(0x262130), 1.25 if y == 5 else .95)


def captain(s, variant):
    skin = SKINS[(0, 3, 2)[variant]]
    coat, red = rgb(0x1C1825), rgb((0x9C2E46, 0x5A3A93, 0x9A6A24)[variant])
    silver = rgb(0xC6CCD8)
    dress(s, coat, coat, rgb(0x15121B), rgb(0x100D14), belt=red, buckle=silver, gloves=rgb(0x0F0C13), skin=skin, cuff=silver, boot_rows=7)
    # Plastron noir a nervures d'argent, pique au coeur.
    for y in range(0, 9):
        for x in range(8):
            s.jacket.dot("front", x, y, rgb(0x2D2838), 1.22 - .07 * y - .05 * abs(x - 2.5))
    for y in range(0, 9):
        s.jacket.dot("front", 0, y, silver, .9)
        s.jacket.dot("front", 7, y, silver, .75)
    for x in range(1, 7):
        s.jacket.dot("front", x, 8, silver, .8)
    s.jacket.motif("front", 1, 1, PIKE, {"a": (red, 1.25), "b": (red, .95)})
    for box in s.sleeves:
        box.cloth(rgb(0x2D2838), rows=range(5, 9), caps=False)
        box.band(5, silver)
        box.band(8, silver, .8)
    for box in s.pants:
        box.cloth(rgb(0x2D2838), rows=range(5, 9), caps=False)
        box.band(5, silver, .9)
    face(s, skin, red, rgb(0x15101A), scar=variant == 1, stubble=rgb(0x2A2028) if variant == 2 else None)
    hair(s, rgb((0x15101A, 0xD9D4DE, 0x4B2A1C)[variant]), ("swept", "long", "wild")[variant])


def guard(s, variant):
    skin = SKINS[(1, 0, 3)[variant]]
    cyan, plate = rgb((0x4FC5D6, 0x5FA0E6, 0x62D3A8)[variant]), rgb(0x8D97A6)
    dress(s, rgb(0x3B4250), rgb(0x3B4250), rgb(0x333844), plate, belt=rgb(0x2A2E38), buckle=cyan, gloves=plate, skin=skin, boot_rows=6)
    # Armure : plaques segmentees, losange de cristal serti.
    for y in range(0, 9):
        for x in range(8):
            edge = y in (3, 6)
            s.jacket.dot("front", x, y, plate, .72 if edge else 1.22 - .05 * abs(x - 2) - .03 * y)
            s.jacket.dot("back", x, y, plate, .62 if edge else .98 - .03 * y)
        for side in ("right", "left"):
            for x in range(4):
                s.jacket.dot(side, x, y, plate, .7 if y in (3, 6) else .86)
    for x in range(8):
        for y in range(4):
            s.jacket.dot("top", x, y, plate, 1.1)
    s.jacket.motif("front", 2, 1, LOZENGE, {"a": (cyan, 1.3), "b": (cyan, .85)})
    for box in s.sleeves:
        box.cloth(plate, rows=range(5, 11), caps=False, fold=.04)
        box.band(5, plate, 1.25)
        box.band(8, cyan, .9)
    for box in s.pants:
        box.cloth(plate, rows=range(4, 12), caps=False, fold=.04)
        box.band(4, plate, 1.25)
        box.dot("front", 1, 5, cyan, 1.15)
        box.dot("front", 2, 5, cyan, .9)
    brow = rgb((0x5A3A20, 0x1C1A1E, 0xB98B4A)[variant])
    face(s, skin, cyan, brow, stubble=brow if variant != 1 else None)
    hair(s, brow, "crop")
    # Casque ouvert : bandeau, protege-joues et arete de cristal.
    helm = s.hat
    for x in range(8):
        for y in range(8):
            helm.dot("top", x, y, plate, 1.12 - .05 * abs(x - 3.5))
            helm.dot("back", x, y, plate, .95 - .03 * y)
            helm.dot("right", x, y, plate, .86 - .02 * y)
            helm.dot("left", x, y, plate, .86 - .02 * y)
            if y < 2:
                helm.dot("front", x, y, plate, 1.2 - .1 * y)
        helm.dot("front", x, 2, plate, .6)
    for y in range(3, 8):
        helm.erase("front", 0, y)
        for x in ((0, 7) if y < 7 else (0, 1, 6, 7)):
            helm.dot("front", x, y, plate, 1.05 - .03 * y)
    for y in range(8):
        for x in (3, 4):
            helm.dot("top", x, y, cyan, 1.15 if x == 3 else .85)
    for y in range(3):
        helm.dot("front", 3, y, cyan, 1.25)
        helm.dot("front", 4, y, cyan, .9)


def ice_disciple(s, variant):
    skin = SKINS[(3, 0, 3)[variant]]
    coat, frost = rgb((0x47678A, 0x3E5577, 0x5C7C93)[variant]), rgb(0xDCEFFB)
    dress(s, coat, shade(coat, .9), rgb(0x2E3C50), rgb(0x24303F), belt=rgb(0x2A3647), buckle=frost, gloves=rgb(0x2A3647), skin=skin, cuff=frost, boot_rows=6)
    # Long manteau boutonne d'os, givre qui monte de l'ourlet et des manches.
    for y in range(9):
        s.body.dot("front", 4, y, coat, .62)
        if y % 3 == 1:
            s.body.dot("front", 3, y, frost, 1.1)
            s.body.dot("front", 5, y, frost, .85)
    for box in (*s.arms, *s.legs):
        for name in ("front", "back", "left", "right"):
            for x in range(4):
                if box.c.rng.random() < .55:
                    box.dot(name, x, 8 if box in s.arms else 5, frost, .92)
                if box.c.rng.random() < .25:
                    box.dot(name, x, 7 if box in s.arms else 4, frost, .8)
    # Flocon brode au dos.
    s.body.motif("back", 1, 2, ["  a  ", "a a a", " aaa ", "a a a", "  a  "], {"a": (frost, .95)})
    for leg in s.legs:
        leg.band(6, rgb(0xE9E4DA), 1.05)
    face(s, skin, rgb(0x7FC4E8), rgb((0xB9CBDA, 0x38465C, 0x8A97A8)[variant]))
    hair(s, rgb((0xD4E4F0, 0x38465C, 0x7C93AD)[variant]), ("long", "wild", "crop")[variant])


def hooded(s, variant):
    skin = SKINS[(0, 1, 2)[variant]]
    robe, gold = rgb((0xE6DFCE, 0xD8D2C8, 0xEAE2D4)[variant]), rgb(0xB98A32)
    under = rgb((0x4A3D52, 0x3B4652, 0x54403A)[variant])
    dress(s, robe, robe, under, rgb(0x2D2630), belt=gold, buckle=under, gloves=rgb(0x2D2630), skin=skin, cuff=gold, boot_rows=4)
    # Robe a large bande centrale ; soleil couche sur un oeil, brode au dos et au coeur.
    for y in range(9):
        for x in (3, 4):
            s.body.dot("front", x, y, under, 1.05 - .02 * y)
        s.body.dot("front", 2, y, gold, .95)
        s.body.dot("front", 5, y, gold, .8)
    s.body.motif("back", 1, 1, [" a a a", "a    a", "  bb  ", " bccb ", "  bb  "], {"a": (gold, 1.1), "b": (gold, .85), "c": (under, .9)})
    for box in s.sleeves:
        box.cloth(robe, rows=range(0, 9), caps=False)
        box.band(8, gold)
        box.band(7, robe, .75)
    for box in s.pants:
        box.cloth(robe, rows=range(0, 8), caps=False)
        box.band(7, gold, .9)
    face(s, skin, gold, rgb(0x2B2230))
    hair(s, rgb((0x2B2230, 0x7A4B26, 0x9E9AA4)[variant]), "crop")
    # Ombre de la capuche sur le front, masque de tissu : seuls les yeux se voient.
    for x in range(8):
        for y in (0, 1, 2):
            s.head.dot("front", x, y, shade(under, .6), 1 - .05 * y)
        for y in (5, 6, 7):
            s.head.dot("front", x, y, under, 1.0 - .08 * (y - 5))
    for x in (1, 6):
        s.head.dot("front", x, 4, rgb(0xF2E6C0))
    for x in (0, 3, 4, 7):
        s.head.dot("front", x, 4, skin, .62)
        s.head.dot("front", x, 3, shade(under, .6))
    for part in ("top", "front", "back", "right", "left"):  # la capuche en volume remplace la coiffe
        for x in range(8):
            for y in range(8):
                s.hat.erase(part, x, y)


# ------------------------------------------------------------------ morts de Rades (docs/gameplay/ATTAQUE_CAPITALE.md)

DEAD_SKINS = [rgb(0x8E9C84), rgb(0x7F8C78), rgb(0x9AA090)]
WRAITH_EYE = rgb(0xA8F0C8)
DIGITS = {1: [" a", "aa", " a", " a", "aaa"], 2: ["aa ", "  a", " a ", "a  ", "aaa"], 3: ["aa ", "  a", " a ", "  a", "aa "],
          4: ["a a", "a a", "aaa", "  a", "  a"]}


def dead_face(s, skin):
    """Visage creuse, yeux vides ou luit la magie de Rades, bouche cousue."""
    face(s, skin, WRAITH_EYE, shade(skin, .55), mouth=False)
    for x in (1, 2, 5, 6):
        s.head.dot("front", x, 4, WRAITH_EYE, 1.05 if x in (2, 5) else .7)
        s.head.dot("front", x, 5, shade(skin, .6))
    for x in range(2, 6):
        s.head.dot("front", x, 6, rgb(0x3A2E2A), 1 if x % 2 else .7)


def rags(s, cloth, holes=.18):
    """Trous dans les vetements : la peau morte apparait dessous."""
    for box in (s.body, *s.arms, *s.legs):
        for name in ("front", "back", "left", "right"):
            u, v, w, h = box.rects[name]
            for x in range(w):
                for y in range(h):
                    if box.c.rng.random() < holes:
                        box.dot(name, x, y, s.dead_skin, .8 + box.c.rng.uniform(-.1, .1))


def undead(s, variant):
    skin = s.dead_skin = DEAD_SKINS[variant]
    cloth = rgb((0x5A4E3E, 0x3F4A52, 0x6A5046)[variant])
    dress(s, cloth, shade(cloth, .9), rgb((0x3E3830, 0x2E3238, 0x4A3A30)[variant]), skin, belt=rgb(0x3A2E26), buckle=rgb(0x6E6458),
          skin=skin, boot_rows=2)
    rags(s, cloth)
    # Terre sur les jambes et les mains : ils sortent du sol.
    for leg in s.legs:
        for face_, x, y in list(leg.wrap(10)) + list(leg.wrap(11)):
            leg.dot(face_, x, y, rgb(0x4A3A2A), .9)
    dead_face(s, skin)
    hair(s, rgb((0x4A4038, 0x2E2A2A, 0x7A746A)[variant]), ("wild", "crop", "long")[variant])


def corpse(s, number):
    """Mort numerote : il garde la tenue de sa vie d'avant, et son numero peint sur la poitrine."""
    skin = s.dead_skin = DEAD_SKINS[number % 3]
    tops = {0: 0x4A4A52, 1: 0x2E3E5C, 2: 0x5C2E3A, 3: 0x3E5236, 4: 0x22222A}
    top = rgb(tops[number])
    dress(s, top, shade(top, .9), rgb(0x2A282E), rgb(0x1E1C20), belt=rgb(0x3A2E26), buckle=rgb(0xB0A890), gloves=None, skin=skin,
          cuff=rgb(0xB0A890), boot_rows=5)
    rags(s, top, holes=.08)
    if number in DIGITS:
        s.body.motif("front", 2, 2, DIGITS[number], {"a": (rgb(0xD8D2BC), 1.0)})
        s.body.motif("back", 2, 2, DIGITS[number], {"a": (rgb(0xD8D2BC), .9)})
    dead_face(s, skin)
    hair(s, rgb((0x5E5660, 0x2A2A30, 0xA8A098, 0x4A3226, 0x1A1A1E)[number]), ("crop", "swept", "long", "wild", "crop")[number])
    # Coutures de Rades autour du cou et des poignets.
    for box, y in ((s.body, 0), (s.arms[0], 9), (s.arms[1], 9)):
        for face_, x, row in box.wrap(y):
            if x % 2 == 0:
                box.dot(face_, x, row, rgb(0x2A1E1E), 1)


# ------------------------------------------------------------------ pieces en volume


def gear(name, seed, cloth, lining, trim, length=0, emblem=None, palette=None, ragged=False, stripe=None, fur=None,
         metal=None, gem=None, hood=None, skirt=None, hem=1):
    c = Canvas(seed)
    rng = c.rng
    if length:
        cape = Box(c, 0, 0, 11, 20, 1)
        folds = [.08 * ((x * 5) % 4 - 1.5) / 1.5 for x in range(11)]
        for y in range(length):
            low = y / length
            for x in range(11):
                cape.dot("back", x, y, cloth, 1.04 + folds[x] - .2 * low + rng.uniform(-.03, .03))
                cape.dot("front", x, y, lining, .8 + folds[10 - x] - .15 * low)
            cape.dot("right", 0, y, trim, .9)
            cape.dot("left", 0, y, trim, .9)
            if not ragged:
                cape.dot("back", 0, y, trim, 1.0)
                cape.dot("back", 10, y, trim, .85)
        for x in range(11):
            cape.dot("top", x, 0, trim)
            if not ragged:
                for k in range(hem):
                    cape.dot("back", x, length - 1 - k, trim, 1.05 - .15 * k)
        if stripe:
            for y in range(length - 4, length - 2):
                for x in range(1, 10):
                    cape.dot("back", x, y, stripe, 1.0)
        if emblem:
            cape.motif("back", (11 - len(emblem[0])) // 2, 3, emblem, palette)
        if fur:
            for x in range(11):
                for y in range(3):
                    cape.dot("back", x, y, fur, 1.1 - .12 * y + rng.uniform(-.14, .1))
        if ragged:  # ourlet dechire, trous, raccommodages
            for x in range(11):
                for y in range(length - (x * 7 % 5), length):
                    cape.erase("back", x, y)
                    cape.erase("front", x, y)
            for x, y in ((2, 4), (3, 4), (8, 3)):
                cape.erase("back", x, y)
                cape.erase("front", x, y)
            for x, y in ((5, 2), (6, 2), (5, 3), (6, 3)):
                cape.dot("back", x, y, trim, 1.05 if (x + y) % 2 else .8)
            for y in range(length):
                cape.erase("right", 0, y)
                cape.erase("left", 0, y)
        # Dessous du bas : la tranche de la cape.
    collar = Box(c, 24, 0, 9, 3, 6)
    base = fur or metal or cloth
    for y in range(3):
        for f, x, _ in collar.wrap(y):
            grain = rng.uniform(-.16, .1) if fur else rng.uniform(-.02, .02)
            collar.dot(f, x, y, trim if y == 0 and not fur else base, 1.08 - .1 * y + grain)
    for f in ("front",):  # ouverture du col devant
        for x in (3, 4, 5):
            collar.erase(f, x, 0)
        collar.erase(f, 4, 1)
    plate = Box(c, 0, 22, 5, 4, 5)
    shell = metal or cloth
    for y in range(4):
        for f, x, _ in plate.wrap(y):
            plate.dot(f, x, y, trim if y == 3 else shell, (1.1 if y == 3 else 1.2 - .12 * y) * (.9 if f in ("front", "back") else 1.05))
    for x in range(5):
        for y in range(5):
            plate.dot("top", x, y, gem if gem and x in (2,) else shell, 1.28 - .06 * abs(x - 2) - .05 * abs(y - 2))
    if gem:
        for f in ("right", "left", "front", "back"):
            plate.dot(f, 2, 1, gem, 1.25)
            plate.dot(f, 2, 2, gem, .9)
    for u in (24, 44):
        pan = Box(c, u, 10, 9, 8, 1)
        tone = skirt or cloth
        for y in range(8):
            for x in range(9):
                edge = x in (0, 8) or y == 7
                split = x == 4 and y > 2
                for f in ("front", "back"):
                    pan.dot(f, x, y, trim if edge else tone, (.95 if edge else 1.02 - .02 * y + .05 * ((x * 3) % 3 - 1)) * (.6 if split else 1))
            pan.dot("right", 0, y, trim, .8)
            pan.dot("left", 0, y, trim, .8)
        if metal and not length:  # tassettes du garde
            for y in (2, 5):
                for x in range(9):
                    pan.dot("front", x, y, tone, .6)
                    pan.dot("back", x, y, tone, .6)
    if hood:
        cowl = Box(c, 0, 32, 8, 8, 8)
        cowl.cloth(hood, grain=.03, fold=.06)
        for y in range(8):
            for x in range(8):
                opening = 1 <= x <= 6 and y >= 1 or y == 7
                if opening:
                    cowl.erase("front", x, y)
                cowl.erase("bottom", x, y)
        for x in range(8):
            cowl.dot("front", x, 0, trim, 1.05)
        for y in range(1, 8):
            for x in (0, 7):
                cowl.dot("front", x, y, trim, 1.0 - .03 * y)
            cowl.dot("right", 7, y, trim, .85)
            cowl.dot("left", 0, y, trim, .85)
        for x in (3, 4):
            for y in range(8):
                cowl.dot("top", x, y, hood, .86)
                cowl.dot("back", x, y, hood, .8)
    # Grimoire en gris : MageGearLayer le teinte par l'element. Plats a liseres, tranche presque blanche.
    for x in range(32, 44):
        for y in range(32, 42):
            c.set(x, y, (205, 205, 205), 1)
    for y in range(36, 41):
        for x in range(32, 36):
            c.set(x, y, (235, 235, 235) if x in (32, 35) or y in (36, 40) else (190, 190, 190))
    for x, y in ((33, 38), (34, 38)):
        c.set(x, y, (255, 255, 255))
    c.save(f"{name}_gear")


def main():
    junior = [(rgb(0x8A5A2B), "crop"), (rgb(0xD9B15A), "wild"), (rgb(0x2A1F1A), "long")]
    middle = [(rgb(0x2C2430), "wild"), (rgb(0xB5502F), "swept"), (rgb(0xC9BFA8), "long")]
    senior = [(rgb(0xD8D3C6), "swept"), (rgb(0x4A2E1C), "crop"), (rgb(0x1E2436), "long")]
    makers = {
        "road_bandit": bandit, "spade_scout": scout, "spade_captain": captain, "diamond_guard": guard,
        "ice_disciple": ice_disciple, "eye_hooded_mage": hooded,
        "clover_knight": lambda s, v: clover(s, v, rgb(0x3E7A58), rgb(0xE6CF86), rgb(0x57483A), LEATHER, False, junior, "junior"),
        "clover_knight_intermediate": lambda s, v: clover(s, v, rgb(0x1F6A78), rgb(0xD6DEE4), rgb(0x3A3F4A), rgb(0x3F2E24), True, middle, "intermediate"),
        "clover_knight_senior": lambda s, v: clover(s, v, rgb(0x27356A), GOLD, rgb(0x2B2E3B), rgb(0x2E2420), True, senior, "senior"),
    }
    for index, (name, make) in enumerate(makers.items()):
        for variant in range(3):
            skin = Skin(1000 * index + variant)
            make(skin, variant)
            skin.c.save(f"{name}_{variant}")
    # Morts de Rades : trois corps de la masse, et les numerotes (0 : corps leve sans numero).
    for variant in range(3):
        skin = Skin(20_000 + variant)
        undead(skin, variant)
        skin.c.save(f"rades_undead_{variant}")
    for number in range(5):
        skin = Skin(21_000 + number)
        corpse(skin, number)
        skin.c.save(f"rades_corpse_{number}")
    gold = {"a": (GOLD, 1.12), "b": (GOLD, .8)}
    cream, silver = rgb(0xE6CF86), rgb(0xD6DEE4)
    gear("road_bandit", 1, rgb(0x5E4A33), rgb(0x3E3226), rgb(0x8A7650), 10, ragged=True)
    gear("clover_knight", 2, rgb(0x2F6348), rgb(0xD9CFB4), cream, 11, TREFOIL, {"a": (cream, 1.05), "b": (cream, .78)})
    gear("clover_knight_intermediate", 3, rgb(0x18586A), rgb(0xB9C6CC), silver, 15, TREFOIL, {"a": (silver, 1.1), "b": (silver, .78)}, hem=2)
    gear("clover_knight_senior", 4, rgb(0x1E2A58), rgb(0x8E2F3A), GOLD, 19, TREFOIL, gold, stripe=rgb(0xB98A32), metal=STEEL, skirt=rgb(0x27356A), hem=1)
    gear("spade_scout", 5, rgb(0x2E2543), rgb(0x1C1828), rgb(0x8E98B8), 13, hood=rgb(0x2E2543))
    red = rgb(0x9C2E46)
    gear("spade_captain", 6, rgb(0x17131F), rgb(0x7A2238), rgb(0xC6CCD8), 20, ["     "] + PIKE, {"a": (red, 1.3), "b": (red, 1.0)},
         fur=rgb(0x6B6478), metal=rgb(0x2D2838), gem=red, skirt=rgb(0x1C1825))
    gear("diamond_guard", 7, rgb(0x3B4250), rgb(0x2A2E38), rgb(0xB9C4D2), metal=rgb(0x8D97A6), gem=rgb(0x57CBDD), skirt=rgb(0x7D8797))
    frost = rgb(0xDCEFFB)
    gear("ice_disciple", 8, rgb(0x3B5675), rgb(0x9DB8CC), frost, 16, fur=rgb(0xE6EEF2), skirt=rgb(0x47678A), hem=2)
    gear("eye_hooded_mage", 9, rgb(0xE2DAC8), rgb(0x4A3D52), rgb(0xB98A32), 20,
         ["a  a  a", " a a a ", "       ", "  bbb  ", " bcccb ", "  bbb  "], {"a": (rgb(0xB98A32), 1.1), "b": (rgb(0xB98A32), .85), "c": (rgb(0x4A3D52), 1)},
         hood=rgb(0xE2DAC8), skirt=rgb(0xDCD4C2))
    gear("rades_undead", 10, rgb(0x4A4036), rgb(0x2E2822), rgb(0x6A5E50), 9, ragged=True, skirt=rgb(0x3E3830))
    gear("rades_corpse", 11, rgb(0x2A2C34), rgb(0x1E2A24), rgb(0x8FE0B4), 14, ragged=True, skirt=rgb(0x2A282E), hem=1)


if __name__ == "__main__":
    main()
