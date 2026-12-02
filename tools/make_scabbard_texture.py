"""Texture 32x32 du fourreau (client/render/ScabbardLayer), sans dependance.

    python3 tools/make_scabbard_texture.py

Rangees 0 a 15 : laque sombre du fourreau, avec un liseré plus clair et deux ligatures ;
rangees 16 a 31 : garnitures dorees (entree et bout). Les UV sont ceux de ScabbardLayer.
"""
import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/blackclover/textures/entity/scabbard.png"
LACQUER, SHINE, CORD = (52, 18, 24), (82, 32, 38), (22, 16, 20)
GOLD, GOLD_DARK = (196, 156, 70), (138, 102, 40)


def pixel(x, y):
    if y >= 16:
        return GOLD if (x + y) % 3 else GOLD_DARK
    if x in (9, 10, 23, 24):                  # ligatures du cordon, sur toute la hauteur des faces
        return CORD
    return SHINE if y % 8 == 1 else LACQUER


def png(width, height, rgba):
    rows = b"".join(b"\0" + bytes(c for x in range(width) for c in rgba(x, y) + (255,)) for y in range(height))
    chunk = lambda kind, data: struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))


if __name__ == "__main__":
    OUT.write_bytes(png(32, 32, pixel))
    print("ecrit", OUT.relative_to(Path(__file__).resolve().parents[1]))
