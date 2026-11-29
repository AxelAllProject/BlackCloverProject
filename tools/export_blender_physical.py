"""Export the original physical actions from blockbench/blender/physical_combat.blend."""

from pathlib import Path
import sys

import bpy

sys.dont_write_bytecode = True
sys.path.insert(0, str(Path(__file__).resolve().parent))
from export_blender_sword import CLIPS, ROOT, sample_clip, write_clips

OUTPUT = ROOT / "src/main/resources/assets/blackclover/animations/physical_combat.animation.json"


def export():
    scene = bpy.context.scene
    rig = bpy.data.objects["Combat Rig"]
    original = scene.frame_current
    clips = {}
    try:
        sword_markers = [scene.timeline_markers[label].frame for _, label in CLIPS]
        sword_markers.append(scene.timeline_markers["Fin"].frame)
        for (name, label), start, end in zip(CLIPS, sword_markers, sword_markers[1:]):
            contact = scene.timeline_markers[f"Impact · {label}"].frame
            clips[f"animation.combat.sword.{name}"] = sample_clip(scene, rig, start, contact, end)

        for marker in scene.timeline_markers:
            if not marker.name.startswith("Action · "):
                continue
            _, style, name = marker.name.split(" · ")
            contact = scene.timeline_markers[f"Contact · {style} · {name}"].frame
            end = scene.timeline_markers[f"Sortie · {style} · {name}"].frame
            if not marker.frame < contact < end:
                raise ValueError(f"Invalid contact time for {style}/{name}")
            clips[f"animation.combat.{style}.{name}"] = sample_clip(scene, rig, marker.frame, contact, end)

        if len(clips) != 23:
            raise ValueError(f"Expected five sword clips, twelve actions and six reactions, found {len(clips)}")
        write_clips(OUTPUT, clips)
        print(f"Exported {len(clips)} physical combat clips to {OUTPUT}")
    finally:
        scene.frame_set(original)


if __name__ == "__main__":
    export()
