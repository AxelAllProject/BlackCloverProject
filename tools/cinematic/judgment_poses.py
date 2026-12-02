"""Choregraphie des Fleches du jugement, en secondes, rotations Bedrock en degres.

Ecrit le clip `animation.arrows_of_judgment` de Patry (GeckoLib et source Blockbench) et le clip
du joueur `judgment_player.animation.json` (lu par JudgmentPlayerAnimation). Les temps suivent
JudgmentTimeline : ascension 0, firmament 1.2, silence 2.8, pluie 3.2, colossale 6.8, impact 7.8,
liberation 10.5. La main qui lance est le bras gauche de Patry, la main droite du joueur.

  python3 tools/cinematic/judgment_poses.py
"""
import json
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/blackclover"
LENGTH = 10.8
Z = [0, 0, 0]

# Choregraphie ecrite sur l'ancien minutage (colossale a 4.8 s) puis recalee : apres la pluie, +2 s ;
# la pose d'apres l'impact tient jusqu'a la liberation.
def _shift(keys):
    out = []
    for t, v in keys:
        if t <= 3.6:
            out.append((t, v))
        elif t < 6.6:
            out.append((round(t + 2.0, 2), v))
        elif t < 7.6:
            out.append((10.0, v))
        else:
            out.append((LENGTH, v))
    # La pose de la pluie tient jusqu'a la fleche colossale.
    held = [v for t, v in out if t <= 3.6][-1]
    return sorted(out + [(6.4, held)])


POSES = {
    # Bras du sort : leve vers le sceau, abaisse dans le silence, jete vers le sol, releve pour la colossale.
    "arm_left": [(0, Z), (.3, [-45, 0, -22]), (1.0, [-170, 0, -10]), (2.6, [-176, 0, -6]), (2.95, [-150, 0, -12]),
                 (3.2, [-58, 0, -6]), (3.6, [-62, 0, -8]), (4.7, [-80, 0, -10]), (5.1, [-178, 0, -8]),
                 (5.65, [-176, 0, -6]), (5.8, [-38, 0, -8]), (6.6, [-30, 0, -14]), (7.6, Z)],
    "arm_right": [(0, Z), (.6, [18, 0, 38]), (2.8, [14, 0, 42]), (3.2, [30, 0, 58]), (5.8, [26, 0, 64]),
                  (6.6, [12, 0, 30]), (7.6, Z)],
    "body": [(0, Z), (1.0, [-9, 0, 0]), (2.8, [-11, 0, 0]), (3.2, [11, 0, 0]), (5.1, [-6, 0, 0]),
             (5.8, [15, 0, 0]), (6.6, [5, 0, 0]), (7.6, Z)],
    "head": [(0, Z), (1.0, [-26, 0, 0]), (2.8, [-24, 0, 0]), (3.2, [18, 0, 0]), (5.1, [-20, 0, 0]),
             (5.8, [22, 0, 0]), (7.6, Z)],
    "leg_left": [(0, Z), (1.0, [14, 0, -5]), (6.6, [12, 0, -5]), (7.6, Z)],
    "leg_right": [(0, Z), (1.0, [-7, 0, 6]), (3.2, [-14, 0, 6]), (6.6, [-6, 0, 4]), (7.6, Z)],
}
PATRY_ONLY = {
    "mantle": [(0, Z), (.5, [56, 0, 0]), (1.5, [30, 0, -6]), (2.8, [26, 0, 6]), (3.2, [62, 0, 0]),
               (4.2, [34, 0, 0]), (5.8, [72, 0, 0]), (6.6, [30, 0, 0]), (7.6, Z)],
    "robe_skirt": [(0, Z), (1.0, [9, 0, 0]), (3.2, [18, 0, 0]), (5.8, [22, 0, 0]), (7.6, Z)],
}


POSES = {bone: _shift(keys) for bone, keys in POSES.items()}
PATRY_ONLY = {bone: _shift(keys) for bone, keys in PATRY_ONLY.items()}


def clip(tracks):
    return {"animation_length": LENGTH,
            "bones": {bone: {"rotation": {str(t): v for t, v in keys}} for bone, keys in tracks.items()}}


def save(path, data):
    # Meme mise en forme que tools/create_patry_assets.py : les diffs restent lisibles.
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def main():
    patry = {**POSES, **PATRY_ONLY}
    path = ASSETS / "animations/patry.animation.json"
    data = json.loads(path.read_text())
    data["animations"]["animation.arrows_of_judgment"] = clip(patry)
    save(path, data)
    save(ASSETS / "animations/judgment_player.animation.json",
         {"format_version": "1.8.0", "animations": {"animation.judgment": clip(POSES)}})
    # Source Blockbench de Patry : meme clip, pour qu'une retouche dans l'editeur parte de la version jouee.
    bb_path = ROOT / "blockbench/patry.bbmodel"
    model = json.loads(bb_path.read_text())
    bones = {g["name"]: g["uuid"] for g in model.get("groups", []) if isinstance(g, dict)}
    animators = {}
    for bone, keys in patry.items():
        if bone not in bones:
            continue
        animators[bones[bone]] = {"name": bone, "type": "bone", "keyframes": [
            {"channel": "rotation", "time": t, "interpolation": "linear",
             "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, f"blackclover/patry/arrows_of_judgment/{bone}/rotation/{t}")),
             "data_points": [dict(zip("xyz", map(str, v)))]} for t, v in keys]}
    old = next((a for a in model.get("animations", []) if a.get("name") == "animation.arrows_of_judgment"), {})
    entry = {"uuid": old.get("uuid", str(uuid.uuid4())),
             "name": "animation.arrows_of_judgment", "loop": "once", "length": LENGTH, "snapping": 20,
             "animators": animators}
    clips = model.get("animations", [])
    index = next((i for i, a in enumerate(clips) if a.get("name") == "animation.arrows_of_judgment"), len(clips))
    model["animations"] = clips[:index] + [entry] + clips[index + 1:]
    save(bb_path, model)
    print("judgment poses written", len(animators), "bones in Blockbench")


if __name__ == "__main__":
    main()
