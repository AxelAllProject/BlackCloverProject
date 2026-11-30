"""Volumes 3D du pas eclair (contre-teleportation, dash instantane), modelises par script dans Blender.

/Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P tools/cinematic/build_flashstep_assets.py

Ecrit deux maillages dans assets/blackclover/cinematic/, au format des maillages du Jugement
({"stride": 7, "triangles": [x, y, z, nx, ny, nz, lueur, ...]}, axes de Minecraft), et leurs sources .blend :
- flash_streak.json : le sillage, de z = 0 (depart, effile) a z = 1 (arrivee, large). Une tige d'energie, trois
  lames torsadees qui s'enroulent autour et des eclats cristallins semes le long du trajet. Le client l'etire
  entre les deux points et le fait tourner sur son axe.
- flash_burst.json : l'eclat d'arrivee, rayon 1. Des pointes cristallines rayonnantes et un anneau fin.
"""
import json
import math
import os
import random

import bmesh
import bpy

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
MESH = os.path.join(ROOT, "src/main/resources/assets/blackclover/cinematic")
BLEND = os.path.join(ROOT, "blockbench/blender")
os.makedirs(MESH, exist_ok=True)
os.makedirs(BLEND, exist_ok=True)


def export(bm, glow, name):
    """Triangule, ecrit le JSON (Blender Z -> Minecraft Y, Blender -Y -> Minecraft Z) et garde la source .blend."""
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bmesh.ops.triangulate(bm, faces=bm.faces)
    flat = []
    for face in bm.faces:
        n = face.normal
        for v in face.verts:
            flat += [round(v.co.x, 5), round(v.co.z, 5), round(-v.co.y, 5),
                     round(n.x, 3), round(n.z, 3), round(-n.y, 3), round(v[glow], 3)]
    with open(os.path.join(MESH, name + ".json"), "w") as f:
        json.dump({"stride": 7, "triangles": flat}, f, separators=(",", ":"))
    mesh = bpy.data.meshes.new(name)
    bm.to_mesh(mesh)
    bm.free()
    bpy.context.scene.collection.objects.link(bpy.data.objects.new(name, mesh))
    print(name, len(flat) // 21, "triangles")


def ring(bm, glow, center_y, radius, sides, g, offset=0.0, squash=1.0):
    """Cercle de sommets perpendiculaire a l'axe du sillage (axe Blender -Y)."""
    verts = []
    for i in range(sides):
        a = math.tau * i / sides + offset
        v = bm.verts.new((math.cos(a) * radius, center_y, math.sin(a) * radius * squash))
        v[glow] = g
        verts.append(v)
    return verts


def bridge(bm, a, b):
    n = len(a)
    for i in range(n):
        j = (i + 1) % n
        bm.faces.new((a[i], a[j], b[j], b[i]))


def streak():
    bm = bmesh.new()
    glow = bm.verts.layers.float.new("glow")
    steps, sides = 28, 8

    # Tige d'energie : un fuseau qui part d'un fil et s'epaissit vers l'arrivee, ou le corps reparait.
    rings = []
    for s in range(steps + 1):
        t = s / steps
        radius = .018 + .15 * t ** 1.6
        rings.append(ring(bm, glow, -t, radius, sides, 1.0, offset=t * 1.3))
    for s in range(steps):
        bridge(bm, rings[s], rings[s + 1])
    tip = bm.verts.new((0, 0, 0))
    tip[glow] = 1.0
    for i in range(sides):
        bm.faces.new((tip, rings[0][(i + 1) % sides], rings[0][i]))
    cap = bm.verts.new((0, -1.02, 0))
    cap[glow] = 1.0
    for i in range(sides):
        bm.faces.new((rings[-1][i], rings[-1][(i + 1) % sides], cap))

    # Trois lames torsadees : un tour et quart autour de la tige, de plus en plus larges vers l'arrivee.
    for blade in range(3):
        phase = math.tau * blade / 3
        inner, outer = [], []
        for s in range(steps + 1):
            t = s / steps
            a = phase + t * math.tau * 1.25
            r = .05 + .3 * t ** 1.25
            width = .015 + .1 * t
            for radius, store, g in ((r - width, inner, .35), (r + width, outer, .7)):
                v = bm.verts.new((math.cos(a) * radius, -t, math.sin(a) * radius))
                v[glow] = g * (.4 + .6 * t)
                store.append(v)
        # Epaisseur : une face de chaque cote, legerement decalees, pour un volume vu sous tous les angles.
        for s in range(steps):
            bm.faces.new((inner[s], outer[s], outer[s + 1], inner[s + 1]))

    # Eclats cristallins semes le long du trajet, comme arraches au passage.
    rng = random.Random(7)
    for k in range(14):
        t = .08 + .86 * k / 13 + rng.uniform(-.03, .03)
        a = rng.uniform(0, math.tau)
        r = .08 + .28 * t + rng.uniform(0, .08)
        length = .05 + .1 * t
        width = .012 + .022 * t
        cx, cz = math.cos(a) * r, math.sin(a) * r
        # Bipyramide a quatre pans, couchee le long du trajet et legerement inclinee vers l'exterieur.
        lean = rng.uniform(.2, .5)
        head = bm.verts.new((cx + math.cos(a) * length * lean, -t + length, cz + math.sin(a) * length * lean))
        tail = bm.verts.new((cx - math.cos(a) * length * lean * .5, -t - length * .6, cz - math.sin(a) * length * lean * .5))
        head[glow] = 1.0
        tail[glow] = .6
        waist = []
        for i in range(4):
            b = a + math.tau * i / 4 + math.pi / 4
            v = bm.verts.new((cx + math.cos(b) * width, -t, cz + math.sin(b) * width))
            v[glow] = .85
            waist.append(v)
        for i in range(4):
            j = (i + 1) % 4
            bm.faces.new((head, waist[i], waist[j]))
            bm.faces.new((tail, waist[j], waist[i]))
    export(bm, glow, "flash_streak")


def burst():
    bm = bmesh.new()
    glow = bm.verts.layers.float.new("glow")
    rng = random.Random(11)
    # Pointes cristallines rayonnantes, surtout horizontales et vers le haut : le sol arrete le reste.
    spikes = 12
    for k in range(spikes):
        yaw = math.tau * k / spikes + rng.uniform(-.15, .15)
        pitch = rng.uniform(-.15, .75)
        direction = (math.cos(yaw) * math.cos(pitch), math.sin(yaw) * math.cos(pitch), math.sin(pitch))
        length = rng.uniform(.65, 1.0)
        base = .12
        width = rng.uniform(.035, .06)
        # Base et repere local de la pointe.
        dx, dy, dz = direction
        side = (-dy, dx, 0)
        norm = math.hypot(side[0], side[1]) or 1
        side = (side[0] / norm, side[1] / norm, 0)
        up = (dy * side[2] - dz * side[1], dz * side[0] - dx * side[2], dx * side[1] - dy * side[0])
        root = bm.verts.new((dx * base, dy * base, dz * base))
        root[glow] = .9
        tip = bm.verts.new((dx * length, dy * length, dz * length))
        tip[glow] = 1.0
        mid = .35 * length
        waist = []
        for i in range(4):
            a = math.tau * i / 4
            ox = (side[0] * math.cos(a) + up[0] * math.sin(a)) * width
            oy = (side[1] * math.cos(a) + up[1] * math.sin(a)) * width
            oz = (side[2] * math.cos(a) + up[2] * math.sin(a)) * width
            v = bm.verts.new((dx * mid + ox, dy * mid + oy, dz * mid + oz))
            v[glow] = .7
            waist.append(v)
        for i in range(4):
            j = (i + 1) % 4
            bm.faces.new((tip, waist[i], waist[j]))
            bm.faces.new((root, waist[j], waist[i]))
    # Anneau fin a mi-hauteur, comme une onde de choc figee.
    sides = 40
    inner, outer, top = [], [], []
    for i in range(sides):
        a = math.tau * i / sides
        for radius, z, store, g in ((.82, 0, inner, .45), (1.0, 0, outer, .9), (.91, .035, top, .7)):
            v = bm.verts.new((math.cos(a) * radius, math.sin(a) * radius, z))
            v[glow] = g
            store.append(v)
    for i in range(sides):
        j = (i + 1) % sides
        bm.faces.new((inner[i], top[i], top[j], inner[j]))
        bm.faces.new((top[i], outer[i], outer[j], top[j]))
        bm.faces.new((outer[i], inner[i], inner[j], outer[j]))
    export(bm, glow, "flash_burst")


bpy.ops.wm.read_factory_settings(use_empty=True)
streak()
burst()
bpy.ops.wm.save_as_mainfile(filepath=os.path.join(BLEND, "flash_step.blend"), compress=True)
