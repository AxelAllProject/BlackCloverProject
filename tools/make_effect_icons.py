"""Icones 18 x 18 des effets : Mana scelle (deux maillons fermes devant une goutte de mana) et Vieillissement (sablier).

Usage : python3 tools/make_effect_icons.py
"""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from boss_kit import ASSETS, png  # noqa: E402

SEAL = [
    "..................", "........b.........", ".......bBb........", "......bBwb........", "......bBBBb.......", ".....bBwBBBb......",
    "..ddddddBBBddddd..", ".dLLLLLLdBdLLLLLd.", ".dLsddddLdLdddsLd.", ".dLd...dLLLd..dLd.", ".dLd...dLLLd..dLd.", ".dsLddddLdLddddsd.",
    ".dssssssdBdsssssd.", "..ddddddBBBddddd..", ".....bBBBBBBb.....", "......bBBBBb......", ".......bbbb.......", "..................",
]
AGING = [
    "..................", "...gggggggggggg...", "...gGGGGGGGGGGg...", "....gggggggggg....", "....c........c....", "....c........c....",
    "....cSSSSSSSSc....", ".....cSSSSSSc.....", "......cSSSSc......", ".......cSSc.......", "......c.SS.c......", ".....c..SS..c.....",
    "....c...SS...c....", "....c..SSSS..c....", "....cSSSSSSSSc....", "....gggggggggg....", "...gGGGGGGGGGGg...", "...gggggggggggg...",
]
COLOURS = {"b": (30, 74, 128), "B": (70, 150, 226), "w": (206, 236, 255), "d": (34, 36, 46), "L": (206, 212, 224), "s": (128, 136, 152),
           "g": (92, 66, 30), "G": (214, 172, 92), "c": (112, 186, 214), "S": (120, 224, 250)}

for name, rows in (("mana_seal", SEAL), ("aging", AGING)):
    path = ASSETS / ("textures/mob_effect/%s.png" % name)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(png([[(*COLOURS[c], 255) if c in COLOURS else (0, 0, 0, 0) for c in row] for row in rows]))
    print(path.name)
