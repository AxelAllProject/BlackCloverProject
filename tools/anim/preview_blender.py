"""Planche de controle d'un clip pose : une silhouette par instant, cote a cote, avec la trainee de la lame.

    /Applications/Blender.app/Contents/MacOS/Blender -b -P tools/anim/preview_blender.py -- <donnees.json> <sortie.png>

Les donnees viennent de `sword_poses.py --preview`. Vue : azimut en degres (0 de dos, 90 cote droit, 180 de face).
"""
import json
import sys
from math import cos, radians, sin

import bpy
from mathutils import Matrix, Vector

src, out = sys.argv[sys.argv.index("--") + 1:][:2]
data = json.load(open(src))
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
COLORS = {"skin": (.85, .6, .45), "shirt": (.30, .36, .48), "trim": (.75, .75, .8), "pants": (.10, .10, .14), "hair": (.05, .05, .06),
          "face": (.95, .72, .56), "steel": (.9, .95, 1), "hilt": (.5, .1, .1), "trail": (.35, .7, 1), "floor": (.22, .24, .27),
          "left": (.55, .30, .28)}
mats = {}
for n, c in COLORS.items():
    m = bpy.data.materials.new(n)
    m.diffuse_color = (*c, .45 if n == "trail" else 1)
    mats[n] = m


def box(lo, hi, matrix, mat):
    v = [Vector((x, y, z)) for x in (lo[0], hi[0]) for y in (lo[1], hi[1]) for z in (lo[2], hi[2])]
    me = bpy.data.meshes.new("b")
    me.from_pydata([matrix @ p for p in v], [], [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
    o = bpy.data.objects.new("b", me)
    o.data.materials.append(mats[mat])
    scene.collection.objects.link(o)


az = radians(data["azimuth"])
el = radians(data.get("elevation", 10))
view = Vector((-sin(az) * -1 * cos(el), -cos(az) * cos(el), sin(el)))
right = Vector((0, 0, 1)).cross(view).normalized()
up = view.cross(right)
cols, gap, row = data["cols"], data.get("gap", 2.3), data.get("row", 2.6)
n = len(data["frames"])
for i, f in enumerate(data["frames"]):
    at = right * ((i % cols) * gap) - up * ((i // cols) * row)
    place = Matrix.Translation(at)

    def M(name):
        r, p = f["joints"][name]
        return place @ Matrix.Translation(p) @ Matrix([[*r[0], 0], [*r[1], 0], [*r[2], 0], [0, 0, 0, 1]])
    box((-.25, -.125, -.35), (.25, .125, .4), M("Chest"), "shirt")
    box((-.05, .125, -.3), (.05, .135, .4), M("Chest"), "trim")
    h = M("Head")
    box((-.25, -.25, 0), (.25, .23, .5), h, "hair")
    box((-.2, .2, 0), (.2, .255, .36), h, "face")
    for s in "RL":
        c = "shirt" if s == "R" else "left"
        box((-.125, -.125, -.30), (.125, .125, .12), M("Arm_" + s), c)
        box((-.12, -.12, -.33), (.12, .12, .05), M("Hand_" + s), "skin")
        box((-.125, -.125, -.375), (.125, .125, .02), M("Thigh_" + s), "pants")
        box((-.12, -.12, -.375), (.12, .12, .04), M("Leg_" + s), "pants" if s == "R" else "left")
    w = M("Tool_R")
    box((-.03, -.22, -.03), (.03, .06, .03), w, "hilt")
    box((-.09, .06, -.06), (.09, .09, .06), w, "steel")
    box((-.012, .09, -.045), (.012, 1.15, .03), w, "steel")
    box((-.45, -.45, -.02), (.45, .45, 0), place, "floor")
    pts = f["trail"]
    if len(pts) > 1:
        me = bpy.data.meshes.new("t")
        vs = [Vector(p) + at for pair in pts for p in pair]
        me.from_pydata(vs, [], [(2 * k, 2 * k + 1, 2 * k + 3, 2 * k + 2) for k in range(len(pts) - 1)])
        o = bpy.data.objects.new("t", me)
        o.data.materials.append(mats["trail"])
        scene.collection.objects.link(o)
    tx = bpy.data.curves.new("x", "FONT")
    tx.body = f["label"]
    tx.size = .2
    o = bpy.data.objects.new("x", tx)
    o.matrix_world = Matrix.Translation(at + up * 2.05 - right * .9 + view * 3) @ Matrix((right, up, view)).transposed().to_4x4()
    o.data.materials.append(mats["hair"])
    scene.collection.objects.link(o)
rows = (n + cols - 1) // cols
cam = bpy.data.cameras.new("c")
cam.type = "ORTHO"
cam.ortho_scale = max(cols * gap, rows * row)
co = bpy.data.objects.new("c", cam)
mid = right * ((cols - 1) * gap / 2) - up * ((rows - 1) * row / 2) + up * 1.0
co.matrix_world = Matrix.Translation(mid + view * 60) @ Matrix((right, up, view)).transposed().to_4x4()
cam.clip_end = 200
scene.collection.objects.link(co)
scene.camera = co
scene.render.engine = "BLENDER_WORKBENCH"
sh = scene.display.shading
sh.light, sh.color_type, sh.show_cavity, sh.show_shadows = "STUDIO", "MATERIAL", True, False
sh.background_type = "VIEWPORT"
sh.background_color = (.45, .5, .56)
px = data.get("px", 230)
scene.render.resolution_x = int(cols * gap * px / 2.3)
scene.render.resolution_y = int(rows * row * px / 2.3)
scene.render.filepath = out
scene.render.image_settings.file_format = "PNG"
bpy.ops.render.render(write_still=True)
