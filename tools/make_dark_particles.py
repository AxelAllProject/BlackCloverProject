#!/usr/bin/env python3
"""Textures 16x16 et descripteurs des particules de tenebres (sans dependance)."""
import json, math, random, struct, zlib
from pathlib import Path

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/blackclover"
BLACK, DEEP, VIOLET, PALE = (6, 3, 12), (38, 14, 74), (139, 61, 255), (214, 184, 255)


def png(name, pixel):
    rows = b"".join(b"\0" + b"".join(bytes(pixel(x, y)) for x in range(16)) for y in range(16))
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 6, 0, 0, 0))
    data += chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b"")
    (ASSETS / "textures/particle" / f"{name}.png").write_bytes(data)


def polygon(points):
    """Eclat convexe : noir, lisere violet sur le bord, arete claire d'un seul cote."""
    def pixel(x, y):
        px, py = x + .5, y + .5
        inside = min(((bx - ax) * (py - ay) - (by - ay) * (px - ax)) / math.hypot(bx - ax, by - ay)
                     for (ax, ay), (bx, by) in zip(points, points[1:] + points[:1]))
        if inside < 0:
            return (0, 0, 0, 0)
        if inside < 1.1:
            return (*(PALE if px + py < 13 else VIOLET), 255)
        return (*(DEEP if inside < 2.1 else BLACK), 255)
    return pixel


def wisp():
    rng = random.Random(7)
    blobs = [(8 + rng.uniform(-3, 3), 8 + rng.uniform(-3, 3), rng.uniform(2.5, 4.5)) for _ in range(6)]
    def pixel(x, y):
        d = sum(math.exp(-((x + .5 - cx) ** 2 + (y + .5 - cy) ** 2) / (r * r)) for cx, cy, r in blobs)
        edge = max(0, 1 - math.hypot(x - 7.5, y - 7.5) / 7.8)
        a = min(1, d * .75) * min(1, edge * 2)
        return (*(BLACK if a > .55 else DEEP), int(225 * a))
    return pixel


def streak(x, y):
    core = max(0, 1 - abs(x - 7.5) / 2.4) * max(0, 1 - abs(y - 7.5) / 8) ** .7
    return (*(PALE if core > .62 else VIOLET), int(255 * min(1, core * 1.5)))


png("dark_shard_0", polygon([(7, 0), (13, 6), (9, 16), (4, 9)]))
png("dark_shard_1", polygon([(2, 4), (14, 1), (11, 9), (6, 14)]))
png("dark_wisp", wisp())
png("dark_streak", streak)
for name, sprites in {"dark_shard": ["dark_shard_0", "dark_shard_1"], "dark_wisp": ["dark_wisp"],
                      "dark_streak": ["dark_streak"]}.items():
    (ASSETS / "particles" / f"{name}.json").write_text(
        json.dumps({"textures": [f"blackclover:{s}" for s in sprites]}, indent=2) + "\n")
