"""Export the sword preview for a test client, without replacing any game assets.

Run from the project root:
    blender -b blockbench/blender/sword.blend --python-exit-code 1 --python tools/export_blender_sword.py
"""
import json
from math import degrees
from pathlib import Path
import sys

import bpy

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parent))
from export_blender_fists import BONES, ROOT, TO_MODEL, vector

OUTPUT = ROOT / "blockbench/blender/sword_preview.animation.json"
CLIPS = (
    ("horizontal", "Horizontale"),
    ("reverse", "Revers"),
    ("diagonal", "Diagonale"),
    ("circular", "Circulaire"),
    ("cleave", "Finisher"),
)


def export():
    scene = bpy.context.scene
    rig = bpy.data.objects["Combat Rig"]
    fps = scene.render.fps / scene.render.fps_base
    starts = [scene.timeline_markers[label].frame for _, label in CLIPS]
    ends = starts[1:] + [scene.timeline_markers["Fin"].frame]
    angles = {}
    original_frame = scene.frame_current
    clips = {}
    try:
        for (name, label), start, end in zip(CLIPS, starts, ends):
            contact = scene.timeline_markers["Impact · " + label].frame
            if not start < contact < end:
                raise ValueError(f"Invalid clip markers for {label}")
            tracks = {bone: {"position": {}} for bone in BONES}
            tracks["weapon"] = {}
            for bone in (*BONES[1:], "weapon"):
                tracks[bone]["rotation"] = {}
            for frame in range(start, end + 1):
                scene.frame_set(frame)
                key = f"{(frame - start) / fps:.6f}"
                for name_bone, channels in tracks.items():
                    bone = rig.pose.bones[name_bone]
                    rest = bone.bone.matrix_local
                    if "position" in channels:
                        x, y, z = TO_MODEL @ (bone.head - rest.translation)
                        channels["position"][key] = vector((-x, -y, z))
                    if "rotation" in channels:
                        rotation = bone.matrix.to_3x3() @ rest.to_3x3().inverted()
                        if name_bone == "weapon":
                            # Keep the wrist rotation in arm space. The held-item
                            # renderer already applies the shoulder transform.
                            arm = bone.parent
                            arm_rotation = arm.matrix.to_3x3() @ arm.bone.matrix_local.to_3x3().inverted()
                            rotation = arm_rotation.inverted() @ rotation
                        basis = TO_MODEL @ rotation @ TO_MODEL.transposed()
                        previous = angles.get(name_bone)
                        euler = basis.to_euler("XYZ", previous) if previous is not None else basis.to_euler("XYZ")
                        angles[name_bone] = euler
                        x, y, z = map(degrees, euler)
                        channels["rotation"][key] = vector((x, -y, -z))
            clips[f"animation.combat.sword.{name}"] = {
                "animation_length": (end - start) / fps,
                "impact_progress": (contact - start) / (end - start),
                "bones": tracks,
            }
    finally:
        scene.frame_set(original_frame)
    # Format each clip as a single JSON line so baked keys do not dominate a diff.
    rows = [f"    {json.dumps(name)}: {json.dumps(clip, separators=(',', ':'))}" for name, clip in clips.items()]
    OUTPUT.write_text(
        '{\n  "format_version": "1.8.0",\n  "animations": {\n'
        + ",\n".join(rows) + '\n  }\n}\n', encoding="utf-8"
    )
    print(f"Exported {len(clips)} preview sword clips at {fps:g} Hz to {OUTPUT}")


if __name__ == "__main__":
    export()
