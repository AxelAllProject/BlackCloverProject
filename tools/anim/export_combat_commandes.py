"""Exporte les clips de combat du GUIDE_04 vers le jeu.

Depuis la racine du depot :
    Blender -b blockbench/blender/combat_commandes.blend --python-exit-code 1 \
        --python tools/anim/export_combat_commandes.py

Le rig de previsualisation plie coudes et genoux ; le modele du jeu n'a qu'un cube par membre. Chaque bras
est donc redresse vers le poing et chaque jambe vers le pied : le membre droit du jeu pointe la ou la main
ou la semelle arrivent. La lame garde sa rotation par rapport a ce bras redresse. Ce membre droit sert aux rigs GeckoLib (Yami, Patry).

Le modele vanilla plie coudes et genoux avec bendy-lib : chaque membre recoit aussi `rotation_bent` (le haut
du membre, aligne sur l'os), `bend` (le pliage de la moitie basse, voir `bent`) et, pour les jambes,
`position_bent` (la vraie hanche). La lame a sa propre `rotation_bent`, relative a l'avant-bras plie.

Le deplacement horizontal du root est retire : c'est le serveur qui avance le corps. Seul le vertical
(sauts, salto) reste dans le clip.
"""
import json
from math import atan2, degrees
from pathlib import Path
import sys

import bpy
from mathutils import Matrix, Vector

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "src/main/resources/assets/blackclover/animations/combat_commandes.animation.json"
TO_MODEL = Matrix(((1, 0, 0), (0, 0, -1), (0, 1, 0)))
BONES = ("root", "body", "head", "arm_right", "arm_left", "leg_right", "leg_left")
# Membre du jeu -> os qui porte son extremite dans le rig a coudes.
TIPS = {"arm_right": "forearm_right", "arm_left": "forearm_left", "leg_right": "shin_right", "leg_left": "shin_left"}
# Clips exportes : les poses de katana vivent dans yami_player, base_enchaine et assault_dash servent de reference.
CLIPS = ("base_1", "base_2", "base_3", "assault", "projection", "evade_stance", "evade", "block")
STYLES = ("fists", "sword")
LEGS = ("leg_right", "leg_left")
# Longueur d'une jambe du modele du jeu, en pixels : de la hanche a la semelle.
LEG_LENGTH = 12.0


def vector(values):
    return [round(value, 5) or 0 for value in values]


def straightened(rig, name):
    """Rotation du membre dans le repere de l'armature, redressee vers son extremite."""
    bone = rig.pose.bones[name]
    rotation = bone.matrix.to_3x3() @ bone.bone.matrix_local.to_3x3().inverted()
    tip = TIPS.get(name)
    if tip is None:
        return rotation
    end = rig.pose.bones[tip]
    joint = (bone.tail - bone.head).normalized()
    reach = end.tail - bone.head
    if reach.length < 1e-6:
        return rotation
    swing = joint.rotation_difference(reach.normalized()).to_matrix()
    return swing @ rotation


# Axe du membre vanilla au repos, dans l'armature : il pend tout droit.
DOWN = Vector((0, 0, -1))


def bent(rig, name):
    """Membre plie du modele vanilla : haut du membre, repere de la moitie basse pliee, et pliage.

    bendy-lib tourne la moitie basse du cube autour de son milieu, d'un angle donne autour d'un axe
    (cos a, 0, sin a) du repere local de la partie. Le pliage est exporte comme vecteur axe * angle, en degres,
    dans ce repere local : il s'interpole sans saut quand le membre se tend.
    """
    bone = rig.pose.bones[name]
    tip = rig.pose.bones[TIPS[name]]
    delta = bone.matrix.to_3x3() @ bone.bone.matrix_local.to_3x3().inverted()
    upper_dir = (bone.tail - bone.head).normalized()
    upper = (delta @ DOWN).rotation_difference(upper_dir).to_matrix() @ delta
    lower_dir = (tip.tail - tip.head).normalized()
    cross = upper_dir.cross(lower_dir)
    angle = atan2(cross.length, upper_dir.dot(lower_dir))
    if cross.length < 1e-6:
        return upper, upper, Vector((0, 0, 0))
    axis = cross.normalized()
    lower = Matrix.Rotation(angle, 3, axis) @ upper
    local = TO_MODEL @ (upper.inverted() @ axis) * degrees(angle)
    return upper, lower, local


def euler(basis, previous):
    return basis.to_euler("XYZ", previous) if previous is not None else basis.to_euler("XYZ")


def sample(scene, rig, start, contact, end):
    fps = scene.render.fps / scene.render.fps_base
    angles = {}
    tracks = {bone: {"position": {}} for bone in BONES}
    tracks["weapon"] = {}
    for bone in (*BONES[1:], "weapon"):
        tracks[bone]["rotation"] = {}
    scene.frame_set(start)
    root_start = rig.pose.bones["root"].head.copy()
    for frame in range(start, end + 1):
        scene.frame_set(frame)
        key = f"{(frame - start) / fps:.6f}"
        drift = rig.pose.bones["root"].head - root_start
        drift.z = 0
        arms = {}
        forearms = {}
        for name in BONES:
            bone = rig.pose.bones[name]
            rest = bone.bone.matrix_local
            head = bone.head
            if name in LEGS:
                # Jambe droite du jeu, sans genou : son pivot est place pour que son extremite tombe sur le pied
                # du rig. Sinon, quand le bassin descend, la jambe garde sa longueur et traverse le sol.
                foot = rig.pose.bones[TIPS[name]].tail
                reach = foot - bone.head
                if reach.length > 1e-6:
                    head = foot - reach.normalized() * LEG_LENGTH
            x, y, z = TO_MODEL @ (head - drift - rest.translation)
            tracks[name]["position"][key] = vector((-x, -y, z))
            if name in LEGS:
                x, y, z = TO_MODEL @ (bone.head - drift - rest.translation)
                tracks[name].setdefault("position_bent", {})[key] = vector((-x, -y, z))
            if name == "root":
                continue
            rotation = straightened(rig, name)
            arms[name] = rotation
            write(tracks, angles, name, rotation, key)
            if name in TIPS:
                upper, lower, bend = bent(rig, name)
                forearms[name] = lower
                write(tracks, angles, name, upper, key, "rotation_bent")
                tracks[name].setdefault("bend", {})[key] = vector(bend)
        weapon = rig.pose.bones["weapon"]
        rotation = weapon.matrix.to_3x3() @ weapon.bone.matrix_local.to_3x3().inverted()
        # Lame dans le repere du bras redresse : le rendu de l'objet tenu applique deja l'epaule.
        write(tracks, angles, "weapon", arms["arm_right"].inverted() @ rotation, key)
        write(tracks, angles, "weapon", forearms["arm_right"].inverted() @ rotation, key, "rotation_bent")
    return {
        "animation_length": (end - start) / fps,
        "impact_progress": (contact - start) / (end - start),
        # Rythme deja cuit image par image : pas de courbe de temps ajoutee par le jeu.
        "time_snap": 1,
        "bones": tracks,
    }


def write(tracks, angles, name, rotation, key, channel="rotation"):
    basis = TO_MODEL @ rotation @ TO_MODEL.transposed()
    value = euler(basis, angles.get((name, channel)))
    angles[(name, channel)] = value
    x, y, z = map(degrees, value)
    tracks[name].setdefault(channel, {})[key] = vector((x, -y, -z))


def export():
    scene = bpy.context.scene
    rig = bpy.data.objects["Combat Rig"]
    markers = {marker.name: marker.frame for marker in scene.timeline_markers}
    original = scene.frame_current
    clips = {}
    try:
        for style in STYLES:
            for name in CLIPS:
                start = markers[f"Action · {style} · {name}"]
                end = markers[f"Sortie · {style} · {name}"]
                contact = markers.get(f"Contact · {style} · {name}", (start + end) // 2)
                if not start < contact < end:
                    raise ValueError(f"Contact invalide pour {style}/{name}")
                clips[f"animation.combat.{style}.{name}"] = sample(scene, rig, start, contact, end)
        rows = [f"    {json.dumps(name)}: {json.dumps(clip, separators=(',', ':'))}" for name, clip in clips.items()]
        OUTPUT.write_text('{\n  "format_version": "1.8.0",\n  "animations": {\n'
                          + ",\n".join(rows) + "\n  }\n}\n", encoding="utf-8")
        print(f"EXPORT {len(clips)} clips -> {OUTPUT}")
        for name, clip in clips.items():
            print(f"CLIP {name} {clip['animation_length'] * 20:.1f} ticks impact {clip['impact_progress']:.3f}")
    finally:
        scene.frame_set(original)


if __name__ == "__main__":
    export()
