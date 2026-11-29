"""Export the Blender combat rig with evaluated, model-space transforms.

Open blockbench/blender/fists.blend from the command line and run this
script with Blender's --python option.
The vanilla model has independent cuboids, so parent rotations and positions
are resolved here, before Minecraft reads the JSON.
"""
import json
from math import degrees
from pathlib import Path

import bpy
from mathutils import Matrix, Vector

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "src/main/resources/assets/blackclover/animations/fists_blender.animation.json"
BONES = ("root", "body", "head", "arm_right", "arm_left", "leg_right", "leg_left")
# Coordinate change from Blender to Minecraft (Y down, front -Z).
TO_MODEL = Matrix(((1, 0, 0), (0, 0, -1), (0, 1, 0)))
CLIPS = (
    ("jab", "Direct"),
    ("hook", "Crochet"),
    ("kick", "Coup de pied"),
    ("uppercut", "Uppercut"),
    ("finisher", "Finisher"),
)


def vector(values):
    return [round(value, 5) or 0 for value in values]


def export():
    scene = bpy.context.scene
    rig = bpy.data.objects["Combat Rig"]
    fps = scene.render.fps / scene.render.fps_base
    ranges = [scene.timeline_markers[label].frame for _, label in CLIPS]
    ranges.append(scene.timeline_markers["Fin"].frame)
    original_frame = scene.frame_current
    animations = {}
    angles = {}
    try:
        for (name, label), start, end in zip(CLIPS, ranges, ranges[1:]):
            contact = scene.timeline_markers["Impact · " + label].frame
            if not start < contact < end:
                raise ValueError(f"Invalid clip markers for {label}")
            tracks = {bone: {"position": {}} for bone in BONES}
            for bone in BONES[1:]:
                tracks[bone]["rotation"] = {}
            for frame in range(start, end + 1):
                scene.frame_set(frame)
                key = f"{(frame - start) / fps:.6f}"
                for name_bone, channels in tracks.items():
                    bone = rig.pose.bones[name_bone]
                    rest = bone.bone.matrix_local
                    x, y, z = TO_MODEL @ (bone.head - rest.translation)
                    channels["position"][key] = vector((-x, -y, z))
                    if "rotation" not in channels:
                        continue
                    basis = TO_MODEL @ bone.matrix.to_3x3() @ rest.to_3x3().inverted() @ TO_MODEL.transposed()
                    previous = angles.get(name_bone)
                    rotation = basis.to_euler("XYZ", previous) if previous is not None else basis.to_euler("XYZ")
                    angles[name_bone] = rotation
                    x, y, z = map(degrees, rotation)
                    channels["rotation"][key] = vector((x, -y, -z))
            animations[f"animation.combat.fists.{name}"] = {
                "animation_length": (end - start) / fps,
                "impact_progress": (contact - start) / (end - start),
                "bones": tracks,
            }
    finally:
        scene.frame_set(original_frame)
    # Keep one line per track so an export remains reviewable and compact.
    lines = ['{', '  "format_version": "1.8.0",', '  "animations": {']
    for name, animation in animations.items():
        lines.extend((f'    "{name}": {{', f'      "animation_length": {animation["animation_length"]},',
                      f'      "impact_progress": {animation["impact_progress"]},', '      "bones": {'))
        for bone, channels in animation["bones"].items():
            lines.append(f'        "{bone}": {{')
            for channel, keys in channels.items():
                lines.append(f'          "{channel}": {json.dumps(keys, separators=(",", ":"))},')
            lines[-1] = lines[-1][:-1]
            lines.append('        },')
        lines[-1] = lines[-1][:-1]
        lines.extend(('      }', '    },'))
    lines[-1] = lines[-1][:-1]
    lines.extend(('  }', '}', ''))
    OUTPUT.write_text("\n".join(lines), encoding="utf-8")
    print(f"Exported {len(animations)} fist clips from {fps:g} Hz Blender poses to {OUTPUT}")


if __name__ == "__main__":
    export()
