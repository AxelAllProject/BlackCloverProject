"""Export the four ground dash actions using Epic Fight's Blender add-on."""
import importlib.util
import json
from pathlib import Path
import sys

import bpy

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "src/main/resources/assets/blackclover/animmodels/animations/biped/mobility"
ACTIONS = ("dash_forward", "dash_backward", "dash_left", "dash_right")


def export(addon):
    # Load only the export module, leaving the user's Blender preferences alone.
    spec = importlib.util.spec_from_file_location(
        "epicfight_export", addon / "compat.py", submodule_search_locations=[str(addon)]
    )
    exporter = importlib.util.module_from_spec(spec)
    sys.modules[spec.name] = exporter
    spec.loader.exec_module(exporter)

    rig = bpy.data.objects["Dash Rig"]
    bones = [bone.name for bone in rig.data.bones if bone.use_deform]
    scene = bpy.context.scene
    frame = scene.frame_current
    original = rig.animation_data.action
    OUTPUT.mkdir(parents=True, exist_ok=True)
    try:
        for name in ACTIONS:
            rig.animation_data.action = bpy.data.actions[name]
            tracks = exporter.export_animation(rig, bones, "MATRIX", bake=True)
            output = OUTPUT / f"{name}.json"
            output.write_text(json.dumps({"animation": tracks}, cls=exporter.NoIndentEncoder, indent=2) + "\n")
            print(f"Exported {len(tracks)} joints to {output}")
    finally:
        rig.animation_data.action = original
        scene.frame_set(frame)


if __name__ == "__main__":
    export(Path(sys.argv[sys.argv.index("--") + 1]))
