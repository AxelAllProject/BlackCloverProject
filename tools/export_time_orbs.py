"""Export the textured Free-format Blockbench orbs for the client renderer."""

import base64
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/blackclover"
MODELS = ("chrono_offensive_orb", "chrono_flight_orb")


def export(name):
    project = json.loads((ROOT / "blockbench" / f"{name}.bbmodel").read_text(encoding="utf-8"))
    if project["meta"]["model_format"] != "free":
        raise ValueError(f"{name}: expected a Free Model project")

    texture, = project["textures"]
    header, encoded = texture["source"].split(",", 1)
    if header != "data:image/png;base64":
        raise ValueError(f"{name}: expected an embedded PNG")
    png = base64.b64decode(encoded, validate=True)
    width, height = project["resolution"]["width"], project["resolution"]["height"]

    # Both models are centered at the origin. Normalize against the outer sphere
    # so its in-game size still follows TimeEffectEntity.radius().
    shell = project["elements"][0]["vertices"].values()
    radius = max(math.hypot(*vertex) for vertex in shell)
    quads = []
    for mesh in project["elements"]:
        if mesh["type"] != "mesh" or any(mesh["origin"]) or any(mesh["rotation"]):
            raise ValueError(f"{name}: bake each mesh transform before export")
        for face in mesh["faces"].values():
            if face["texture"] != 0 or len(face["vertices"]) not in (3, 4):
                raise ValueError(f"{name}: expected a textured triangle or quad")
            quad = []
            for key in face["vertices"]:
                x, y, z = mesh["vertices"][key]
                u, v = face["uv"][key]
                quad.extend(round(value, 6) for value in (x/radius, y/radius, z/radius, u/width, v/height))
            # Forge's translucent render type takes quads. Repeat the last
            # vertex of a triangle to make the second triangle degenerate.
            if len(quad) == 15:
                quad.extend(quad[-5:])
            quads.append(quad)
    if not quads:
        raise ValueError(f"{name}: empty mesh")

    output = ASSETS / "time_orbs" / f"{name}.json"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(quads, separators=(",", ":")) + "\n", encoding="utf-8")
    (ASSETS / "textures/entity" / f"{name}_atlas.png").write_bytes(png)
    print(f"{name}: {len(quads)} faces")


if __name__ == "__main__":
    for model in MODELS:
        export(model)
