"""Extrait les positions et orientations monde d'un FBX Mixamo, image par image."""
import json
import sys

import bpy

JOINTS = [
    "Hips", "Spine", "Spine1", "Spine2", "Neck", "Head", "HeadTop_End",
    "LeftShoulder", "LeftArm", "LeftForeArm", "LeftHand",
    "RightShoulder", "RightArm", "RightForeArm", "RightHand",
    "LeftUpLeg", "LeftLeg", "LeftFoot", "LeftToeBase",
    "RightUpLeg", "RightLeg", "RightFoot", "RightToeBase",
]

args = sys.argv[sys.argv.index("--") + 1:]
fbx, out = args[0], args[1]

before = set(bpy.data.objects)
bpy.ops.import_scene.fbx(filepath=fbx, automatic_bone_orientation=True)
arms = [o for o in set(bpy.data.objects) - before if o.type == "ARMATURE"]
if len(arms) != 1:
    raise SystemExit("attendu une armature, trouve %d" % len(arms))
rig = arms[0]
action = rig.animation_data.action
scene = bpy.context.scene
start, end = (int(round(v)) for v in action.frame_range)
fps = scene.render.fps / scene.render.fps_base

present = [j for j in JOINTS if ("mixamorig:" + j) in rig.pose.bones]
missing = [j for j in JOINTS if j not in present]

world = rig.matrix_world
rest = {}
for j in present:
    m = world @ rig.data.bones["mixamorig:" + j].matrix_local
    rest[j] = {"pos": list(m.translation), "rot": [m[r][c] for r in range(3) for c in range(3)]}

frames = []
for frame in range(start, end + 1):
    scene.frame_set(frame)
    entry = {}
    for j in present:
        m = world @ rig.pose.bones["mixamorig:" + j].matrix
        entry[j] = {"pos": list(m.translation), "rot": [m[r][c] for r in range(3) for c in range(3)]}
    frames.append(entry)

json.dump({"source": fbx, "fps": fps, "start": start, "end": end,
           "missing": missing, "rest": rest, "frames": frames},
          open(out, "w", encoding="utf-8"))
print("DUMP ok joints=%d frames=%d fps=%g duree=%.3fs manquants=%s"
      % (len(present), len(frames), fps, (end - start) / fps, missing))
