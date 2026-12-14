"""Icone 18 x 18 de l'effet Mana scelle : deux maillons fermes devant une goutte de mana.

Usage : python3 tools/make_effect_icons.py
"""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from boss_kit import ASSETS, png  # noqa: E402

ROWS = [
    "..................", "........b.........", ".......bBb........", "......bBwb........", "......bBBBb.......", ".....bBwBBBb......",
    "..ddddddBBBddddd..", ".dLLLLLLdBdLLLLLd.", ".dLsddddLdLdddsLd.", ".dLd...dLLLd..dLd.", ".dLd...dLLLd..dLd.", ".dsLddddLdLddddsd.",
    ".dssssssdBdsssssd.", "..ddddddBBBddddd..", ".....bBBBBBBb.....", "......bBBBBb......", ".......bbbb.......", "..................",
]
COLOURS = {"b": (30, 74, 128), "B": (70, 150, 226), "w": (206, 236, 255), "d": (34, 36, 46), "L": (206, 212, 224), "s": (128, 136, 152)}

path = ASSETS / "textures/mob_effect/mana_seal.png"
path.parent.mkdir(parents=True, exist_ok=True)
path.write_bytes(png([[(*COLOURS[c], 255) if c in COLOURS else (0, 0, 0, 0) for c in row] for row in ROWS]))
print(path.name)
