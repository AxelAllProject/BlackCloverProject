"""Importe un FBX Mixamo, le recible sur l'armature Epic Fight et exporte un clip JSON.

Chaine complete, en une commande Blender sans interface :

    blender -b blockbench/blender/epicfight_ground_dashes.blend --python-exit-code 1 \
        --python tools/anim/mixamo_to_epicfight.py -- \
        --fbx <dossier>/Boxing.fbx --name biped/combat/jab --ticks 6 \
        --addon <dossier de l'add-on Blender Epic Fight>

Le reciblage pose des contraintes Copy Rotation sur les os du rig Epic Fight, cibles
sur les os Mixamo correspondants, puis cuit l'action sur la plage du FBX et la recadre
sur le budget en ticks demande par `CombatStyle` ou `CombatAction`. L'export reutilise
l'add-on Blender d'Epic Fight, comme `tools/export_epicfight_dash.py` : l'add-on reste
une installation locale du poste de travail, il n'est pas redistribue par ce depot.

Les aides de flexion (`Knee_*`, `Elbow_*`) et les points d'attache (`Tool_*`) ne recoivent
aucune contrainte : Epic Fight les derive du reste de la chaine.

Licence des sources : Mixamo autorise l'usage des animations dans un projet, y compris
commercial, mais pas la rediffusion des fichiers d'origine. Un clip exporte ici est une
pose recible sur notre propre armature ; verifier les conditions Adobe en vigueur avant
de publier le resultat. Voir docs/technique/ANIMATION_LIBRARIES.md.

Non valide contre un FBX Mixamo reel dans ce depot : la premiere importation doit etre
controlee visuellement avant d'etre retenue.
"""
from __future__ import annotations

import argparse
import importlib.util
import json
import sys
from pathlib import Path

import bpy

ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "src/main/resources/assets/blackclover/animmodels/animations"
RIG = "Dash Rig"
FPS = 20.0

# os Epic Fight -> os Mixamo. Arm_* est le bras, Hand_* l'avant-bras qui porte l'objet.
BONE_MAP = {
    "Root": "mixamorig:Hips",
    "Torso": "mixamorig:Spine",
    "Chest": "mixamorig:Spine2",
    "Head": "mixamorig:Head",
    "Shoulder_R": "mixamorig:RightShoulder",
    "Arm_R": "mixamorig:RightArm",
    "Hand_R": "mixamorig:RightForeArm",
    "Shoulder_L": "mixamorig:LeftShoulder",
    "Arm_L": "mixamorig:LeftArm",
    "Hand_L": "mixamorig:LeftForeArm",
    "Thigh_R": "mixamorig:RightUpLeg",
    "Leg_R": "mixamorig:RightLeg",
    "Thigh_L": "mixamorig:LeftUpLeg",
    "Leg_L": "mixamorig:LeftLeg",
}
# Seule la racine suit la translation : le deplacement reel reste pilote par le serveur.
TRANSLATED = {"Root"}


def import_fbx(path: Path) -> bpy.types.Object:
    before = set(bpy.data.objects)
    bpy.ops.import_scene.fbx(filepath=str(path), automatic_bone_orientation=True)
    created = [obj for obj in set(bpy.data.objects) - before if obj.type == "ARMATURE"]
    if len(created) != 1:
        raise ValueError("attendu une armature dans %s, trouve %d" % (path.name, len(created)))
    source = created[0]
    if not source.animation_data or not source.animation_data.action:
        raise ValueError("%s ne porte aucune action" % path.name)
    return source


def constrain(rig: bpy.types.Object, source: bpy.types.Object) -> list:
    added = []
    for joint, mixamo in BONE_MAP.items():
        if joint not in rig.pose.bones:
            raise KeyError("%s absent de %s" % (joint, rig.name))
        if mixamo not in source.pose.bones:
            print("  ignore %s : %s absent du FBX" % (joint, mixamo))
            continue
        bone = rig.pose.bones[joint]
        rotation = bone.constraints.new("COPY_ROTATION")
        rotation.target = source
        rotation.subtarget = mixamo
        rotation.target_space = "LOCAL_OWNER_ORIENT"
        rotation.owner_space = "LOCAL"
        added.append((bone, rotation))
        if joint in TRANSLATED:
            location = bone.constraints.new("COPY_LOCATION")
            location.target = source
            location.subtarget = mixamo
            location.use_offset = True
            location.target_space = "LOCAL_OWNER_ORIENT"
            location.owner_space = "LOCAL"
            added.append((bone, location))
    return added


def bake(rig: bpy.types.Object, start: int, end: int, name: str):
    bpy.ops.object.select_all(action="DESELECT")
    rig.select_set(True)
    bpy.context.view_layer.objects.active = rig
    bpy.ops.object.mode_set(mode="POSE")
    bpy.ops.pose.select_all(action="SELECT")
    bpy.ops.nla.bake(frame_start=start, frame_end=end, only_selected=True, visual_keying=True,
                     clear_constraints=True, clear_parents=False, use_current_action=False,
                     bake_types={"POSE"})
    bpy.ops.object.mode_set(mode="OBJECT")
    action = rig.animation_data.action
    action.name = name
    return action


def export(rig: bpy.types.Object, addon: Path, name: str, ticks: int, source_frames: int, fps: float):
    spec = importlib.util.spec_from_file_location(
        "epicfight_export", addon / "compat.py", submodule_search_locations=[str(addon)])
    exporter = importlib.util.module_from_spec(spec)
    sys.modules[spec.name] = exporter
    spec.loader.exec_module(exporter)
    bones = [bone.name for bone in rig.data.bones if bone.use_deform]
    tracks = exporter.export_animation(rig, bones, "MATRIX", bake=True)
    path = OUTPUT / (name + ".json")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps({"animation": tracks}, cls=exporter.NoIndentEncoder, indent=2) + "\n",
                    encoding="utf-8")
    print("exporte %d articulations vers %s" % (len(tracks), path))
    print("recadrage sur %d ticks : py -3 tools/anim/ef_clip.py report %s" % (ticks, path))
    return path


def retime(path: Path, ticks: int):
    """Recadre le clip exporte sur le budget du moteur, hors Blender."""
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    from ef_clip import TICK, Clip

    clip = Clip.load(path)
    before = clip.length
    clip.retimed(ticks * TICK).save(path)
    print("recadre %.3fs -> %.3fs (%d ticks)" % (before, ticks * TICK, ticks))


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--fbx", required=True, type=Path)
    parser.add_argument("--name", required=True, help="chemin du clip, ex. biped/combat/jab")
    parser.add_argument("--ticks", required=True, type=int, help="budget du moteur, en ticks")
    parser.add_argument("--addon", required=True, type=Path, help="dossier de l'add-on Blender Epic Fight")
    parser.add_argument("--keep", action="store_true", help="conserve l'armature Mixamo importee")
    args = parser.parse_args(argv[argv.index("--") + 1:] if "--" in argv else argv[1:])

    if args.ticks <= 0:
        parser.error("budget en ticks invalide")
    rig = bpy.data.objects[RIG]
    scene = bpy.context.scene
    source = import_fbx(args.fbx)
    frames = source.animation_data.action.frame_range
    start, end = int(frames[0]), int(frames[1])
    scene.frame_start, scene.frame_end = start, end
    print("source %s : images %d-%d a %g Hz" % (args.fbx.name, start, end, scene.render.fps))

    previous = rig.animation_data.action if rig.animation_data else None
    constrain(rig, source)
    bake(rig, start, end, "mixamo_" + args.name.replace("/", "_"))
    path = export(rig, args.addon, args.name, args.ticks, end - start, scene.render.fps)
    retime(path, args.ticks)

    if not args.keep:
        bpy.data.objects.remove(source, do_unlink=True)
    if previous is not None:
        rig.animation_data.action = previous
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
