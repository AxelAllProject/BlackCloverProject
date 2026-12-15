"""Forme de Lucifero : la puissance entiere de son demi-corps (ch. 324, docs/gameplay/LUCIFERO.md, section 12).

Derive le modele `lucifero_full` du modele de base (blockbench/lucifero.bbmodel et son export geo) sans toucher a
ses os : le jeu lui fait rejouer les clips de `lucifero.animation.json`. Ce qui change, d'apres le manga :
- cornes epaissies ;
- pointes aux epaules et aux coudes ;
- troisieme oeil lumineux, sans iris, au milieu du front ;
- robe raccourcie au haut des cuisses (les lambeaux de l'ourlet tombent).
La texture et le masque emissif sont ceux du corps de base : les pointes reprennent le noir des cornes et l'oeil le
bleu des iris, deja lumineux dans le masque.

    python3 tools/create_lucifero_forms.py
"""

from copy import deepcopy
import hashlib
import json
from pathlib import Path
import shutil
import uuid

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/blackclover"
NAME = "lucifero_full"

HORNS = ("horn_right", "horn_right_tip", "horn_left", "horn_left_tip")
HORN_INFLATE = .28
# Noir des cornes (pointe de corne du modele de base) et bleu des iris (masque emissif).
HORN_UV = (43, 83)
IRIS_UV = (4, 13)
ROBE = ("robe_front", "robe_back")
ROBE_LENGTH = 5.6
ROBE_UV_HEIGHT = 6


def uid(seed):
    return str(uuid.UUID(hashlib.md5(f"{NAME}/{seed}".encode()).hexdigest()))


def faces(front=HORN_UV, size=(1, 1)):
    """UV par face : tout en noir de corne, sauf la face avant (`north`) si on la donne."""
    plain = {"uv": list(HORN_UV), "uv_size": list(size)}
    return {side: dict(plain) for side in ("east", "south", "west", "up", "down")} | {
        "north": {"uv": list(front), "uv_size": list(size)}}


def spike(origin, size, pivot=None, rotation=None, front=HORN_UV):
    cube = {"origin": list(origin), "size": list(size), "uv": faces(front)}
    if pivot is not None:
        cube["pivot"] = list(pivot)
        cube["rotation"] = list(rotation)
    return cube


def mirror(cube):
    """Le meme cube de l'autre cote (x oppose)."""
    other = deepcopy(cube)
    other["origin"][0] = -(cube["origin"][0] + cube["size"][0])
    if "pivot" in cube:
        other["pivot"][0] = -cube["pivot"][0]
        rx, ry, rz = cube["rotation"]
        other["rotation"] = [rx, -ry, -rz]
    return other


def shoulder_spikes():
    """Trois pointes sur le haut de l'epaule droite, penchees vers l'exterieur ; celle du milieu plus haute."""
    cubes = []
    for z, height in ((-1.1, 2.4), (0.0, 3.4), (1.1, 2.4)):
        pivot = (-7.9, 23.2, z)
        cubes.append(spike((-8.5, 23.0, z - .6), (1.2, height, 1.2), pivot, (0, 0, 28)))
        cubes.append(spike((-8.25, 23.0 + height, z - .35), (.7, height * .8, .7), pivot, (0, 0, 28)))
    return cubes


def elbow_spikes():
    """Une pointe a l'arriere du coude droit, couchee vers le haut."""
    pivot = (-7.0, 16.8, 1.45)
    return [spike((-7.6, 16.2, 1.3), (1.2, 1.2, 2.4), pivot, (-25, 0, 0)),
            spike((-7.35, 16.45, 3.65), (.7, .7, 2.2), pivot, (-25, 0, 0))]


def third_eye():
    """Troisieme oeil au milieu du front, lumineux et sans iris."""
    return [spike((-.8, 29.2, -3.6), (1.6, 1.0, .5), front=IRIS_UV)]


def derive_geo(geo):
    geo = deepcopy(geo)
    body = geo["minecraft:geometry"][0]
    body["description"]["identifier"] = f"geometry.{NAME}"
    bones = {bone["name"]: bone for bone in body["bones"]}
    for name in HORNS:
        for cube in bones[name]["cubes"]:
            cube["inflate"] = HORN_INFLATE
    for name in ROBE:
        for cube in bones[name]["cubes"]:
            top = cube["origin"][1] + cube["size"][1]
            cube["size"][1] = ROBE_LENGTH
            cube["origin"][1] = top - ROBE_LENGTH
            for face in cube["uv"].values():
                face["uv_size"][1] = ROBE_UV_HEIGHT
    bones["robe_hem"]["cubes"] = []
    added = {
        "arm_right": shoulder_spikes(), "forearm_right": elbow_spikes(), "head": third_eye(),
    }
    added["arm_left"] = [mirror(cube) for cube in added["arm_right"]]
    added["forearm_left"] = [mirror(cube) for cube in added["forearm_right"]]
    for name, cubes in added.items():
        bones[name].setdefault("cubes", []).extend(cubes)
    return geo, added


# --- .bbmodel -------------------------------------------------------------------------------------------------------

def to_element(cube):
    """Cube d'export Bedrock vers element Blockbench (x oppose, rotations x et y opposees)."""
    ox, oy, oz = cube["origin"]
    sx, sy, sz = cube["size"]
    element = {"from": [-(ox + sx), oy, oz], "to": [-ox, oy + sy, oz + sz]}
    if "pivot" in cube:
        px, py, pz = cube["pivot"]
        rx, ry, rz = cube["rotation"]
        element["origin"] = [-px, py, pz]
        element["rotation"] = [-rx, -ry, rz]
    element["faces"] = {side: {"uv": [face["uv"][0], face["uv"][1], face["uv"][0] + face["uv_size"][0],
                                      face["uv"][1] + face["uv_size"][1]], "texture": 0}
                        for side, face in cube["uv"].items()}
    return element


def close(a, b):
    return all(abs(x - y) < .02 for x, y in zip(a, b))


def derive_bbmodel(model, base_geo, added):
    model = deepcopy(model)
    model["name"] = NAME
    model["model_identifier"] = NAME
    groups = {group["name"]: group["uuid"] for group in model["groups"]}
    bones = {bone["name"]: bone for bone in base_geo["minecraft:geometry"][0]["bones"]}

    def find(cube):
        wanted = to_element(cube)
        return next(e for e in model["elements"] if close(e["from"], wanted["from"]) and close(e["to"], wanted["to"]))

    for name in HORNS:
        for cube in bones[name]["cubes"]:
            find(cube)["inflate"] = HORN_INFLATE
    for name in ROBE:
        for cube in bones[name]["cubes"]:
            element = find(cube)
            element["from"][1] = element["to"][1] - ROBE_LENGTH
            for face in element["faces"].values():
                if face.get("texture") is not None:
                    face["uv"][3] = face["uv"][1] + ROBE_UV_HEIGHT
    dropped = {find(cube)["uuid"] for cube in bones["robe_hem"]["cubes"]}
    model["elements"] = [e for e in model["elements"] if e["uuid"] not in dropped]

    template = next(e for e in model["elements"] if e["name"] != "")
    children = {}
    for bone, cubes in added.items():
        for index, cube in enumerate(cubes):
            element = deepcopy(template)
            element.pop("inflate", None)
            element.update({"name": f"{bone}_full_{index}", "origin": [0, 0, 0], "rotation": [0, 0, 0]})
            element.update(to_element(cube))
            element["uuid"] = uid(f"{bone}/{index}")
            model["elements"].append(element)
            children.setdefault(groups[bone], []).append(element["uuid"])

    def walk(nodes):
        kept = []
        for node in nodes:
            if isinstance(node, str):
                if node not in dropped:
                    kept.append(node)
                continue
            node["children"] = walk(node["children"]) + children.get(node["uuid"], [])
            kept.append(node)
        return kept

    model["outliner"] = walk(model["outliner"])
    for texture in model["textures"]:
        texture["name"] = f"{NAME}.png"
    return model


def main():
    geo_path = ASSETS / "geo" / "lucifero.geo.json"
    base_geo = json.loads(geo_path.read_text(encoding="utf-8"))
    geo, added = derive_geo(base_geo)
    (ASSETS / "geo" / f"{NAME}.geo.json").write_text(json.dumps(geo, indent=2) + "\n", encoding="utf-8")
    for suffix in ("", "_glowmask"):
        shutil.copyfile(ASSETS / "textures/entity" / f"lucifero{suffix}.png", ASSETS / "textures/entity" / f"{NAME}{suffix}.png")
    model = json.loads((ROOT / "blockbench" / "lucifero.bbmodel").read_text(encoding="utf-8"))
    (ROOT / "blockbench" / f"{NAME}.bbmodel").write_text(
        json.dumps(derive_bbmodel(model, base_geo, added), indent=1) + "\n", encoding="utf-8")
    print(f"{NAME}: {sum(len(c) for c in added.values())} cubes ajoutes")


if __name__ == "__main__":
    main()
