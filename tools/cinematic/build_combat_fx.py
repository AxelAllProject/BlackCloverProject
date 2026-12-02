"""Volumes 3D des effets de combat communs a tous les personnages, modelises par script dans Blender.

/Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P tools/cinematic/build_combat_fx.py

Ecrit trois maillages dans assets/blackclover/cinematic/, au format des maillages du Jugement
({"stride": 7, "triangles": [x, y, z, nx, ny, nz, lueur, ...]}, axes de Minecraft), et leur source
blockbench/blender/combat_fx.blend :
- speed_lines.json : l'effet de vitesse de toutes les teleportations (esquive, contre-teleportation, dash
  instantane). Un faisceau de traits fins, de z = 0 (depart) a z = 1 (arrivee), sur la hauteur d'un corps
  (y de -0,85 a 0,85). Le client l'etire entre les deux points. Le meme pour tout le monde, sans couleur de magie.
- impact_burst.json : l'eclat d'un coup decisif, rayon 1, coup porte vers +z. Des eclats fins qui rayonnent,
  surtout vers l'avant et sur les cotes, un coeur et un anneau de choc autour de l'axe du coup.
- impact_wave.json : l'onde au sol sous un coup decisif, anneau plat de rayon 1 (y = 0).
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


def vert(bm, glow, x, y, z, g):
    """Sommet donne en axes de Minecraft (y vers le haut, z vers l'avant), range en axes de Blender."""
    v = bm.verts.new((x, -z, y))
    v[glow] = g
    return v


def export(bm, glow, name):
    """Triangule, ecrit le JSON (Blender Z -> Minecraft Y, Blender -Y -> Minecraft Z) et garde l'objet."""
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


def needle(bm, glow, start, end, width, side_a, side_b, g_tip=.55, g_mid=1.0):
    """Trait effile aux deux bouts, en croix (deux plans) pour garder du volume sous tous les angles."""
    mid = [(start[i] + end[i]) / 2 for i in range(3)]
    a = vert(bm, glow, *start, g_tip)
    b = vert(bm, glow, *end, g_tip)
    for side in (side_a, side_b):
        p = vert(bm, glow, *[mid[i] + side[i] * width for i in range(3)], g_mid)
        q = vert(bm, glow, *[mid[i] - side[i] * width for i in range(3)], g_mid)
        bm.faces.new((a, p, b, q))


def speed_lines():
    bm = bmesh.new()
    glow = bm.verts.layers.float.new("glow")
    rng = random.Random(5)
    # Traits repartis sur une ellipse a la taille d'un corps, decales le long du trajet : les plus longs au
    # centre, des traits courts et fins sur le pourtour.
    for k in range(13):
        a = math.tau * k / 13 + rng.uniform(-.2, .2)
        r = rng.uniform(.25, 1.0)
        x = math.cos(a) * .42 * r
        y = math.sin(a) * .85 * r
        start = rng.uniform(0, .3) + .15 * r
        end = rng.uniform(.65, 1.0)
        width = .022 + .03 * (1 - r)
        g = .6 + .4 * (1 - r)
        needle(bm, glow, (x, y, start), (x, y, end), width, (1, 0, 0), (0, 1, 0), g_tip=.35 * g, g_mid=g)
    export(bm, glow, "speed_lines")


def impact_burst():
    bm = bmesh.new()
    glow = bm.verts.layers.float.new("glow")
    rng = random.Random(13)
    # Eclats : directions tirees sur la sphere, poussees vers l'avant du coup.
    for k in range(22):
        while True:
            d = [rng.gauss(0, 1) for _ in range(3)]
            n = math.sqrt(sum(c * c for c in d))
            if n > 1e-3:
                break
        d = [c / n for c in d]
        d[2] += .55
        n = math.sqrt(sum(c * c for c in d))
        d = [c / n for c in d]
        length = rng.uniform(.6, 1.0)
        width = rng.uniform(.035, .065)
        # Deux axes perpendiculaires a l'eclat.
        helper = (0, 1, 0) if abs(d[1]) < .9 else (1, 0, 0)
        s1 = (d[1] * helper[2] - d[2] * helper[1], d[2] * helper[0] - d[0] * helper[2],
              d[0] * helper[1] - d[1] * helper[0])
        m = math.sqrt(sum(c * c for c in s1))
        s1 = tuple(c / m for c in s1)
        s2 = (d[1] * s1[2] - d[2] * s1[1], d[2] * s1[0] - d[0] * s1[2], d[0] * s1[1] - d[1] * s1[0])
        root = tuple(c * .1 for c in d)
        tip = tuple(c * length for c in d)
        # L'epaisseur est au tiers, pres du coeur : un eclat qui jaillit.
        a = vert(bm, glow, *root, 1.0)
        b = vert(bm, glow, *tip, .5)
        waist = [c * length * .3 for c in d]
        for side in (s1, s2):
            p = vert(bm, glow, *[waist[i] + side[i] * width for i in range(3)], .9)
            q = vert(bm, glow, *[waist[i] - side[i] * width for i in range(3)], .9)
            bm.faces.new((a, p, b, q))
    # Coeur : petite sphere tres lumineuse.
    rings, sides = 6, 10
    grid = []
    for i in range(1, rings):
        t = math.pi * i / rings
        grid.append([vert(bm, glow, math.sin(t) * math.cos(math.tau * j / sides) * .16,
                          math.sin(t) * math.sin(math.tau * j / sides) * .16, math.cos(t) * .16, 1.0)
                     for j in range(sides)])
    top = vert(bm, glow, 0, 0, .16, 1.0)
    bottom = vert(bm, glow, 0, 0, -.16, 1.0)
    for j in range(sides):
        k = (j + 1) % sides
        bm.faces.new((top, grid[0][j], grid[0][k]))
        bm.faces.new((bottom, grid[-1][k], grid[-1][j]))
        for i in range(len(grid) - 1):
            bm.faces.new((grid[i][j], grid[i + 1][j], grid[i + 1][k], grid[i][k]))
    # Anneau de choc discret autour de l'axe du coup, un peu en avant du coeur.
    sides = 36
    inner = [vert(bm, glow, math.cos(math.tau * i / sides) * .4, math.sin(math.tau * i / sides) * .4, .1, .1)
             for i in range(sides)]
    mid = [vert(bm, glow, math.cos(math.tau * i / sides) * .45, math.sin(math.tau * i / sides) * .45, .11, .6)
           for i in range(sides)]
    outer = [vert(bm, glow, math.cos(math.tau * i / sides) * .5, math.sin(math.tau * i / sides) * .5, .12, .1)
             for i in range(sides)]
    for i in range(sides):
        j = (i + 1) % sides
        bm.faces.new((inner[i], mid[i], mid[j], inner[j]))
        bm.faces.new((mid[i], outer[i], outer[j], mid[j]))
    export(bm, glow, "impact_burst")


def impact_wave():
    bm = bmesh.new()
    glow = bm.verts.layers.float.new("glow")
    sides = 48
    rings = [(.78, .0), (.93, 1.0), (1.0, .15)]
    verts = [[vert(bm, glow, math.cos(math.tau * i / sides) * r, 0, math.sin(math.tau * i / sides) * r, g)
              for i in range(sides)] for r, g in rings]
    for a, b in zip(verts, verts[1:]):
        for i in range(sides):
            j = (i + 1) % sides
            bm.faces.new((a[i], b[i], b[j], a[j]))
    export(bm, glow, "impact_wave")


bpy.ops.wm.read_factory_settings(use_empty=True)
speed_lines()
impact_burst()
impact_wave()
bpy.ops.wm.save_as_mainfile(filepath=os.path.join(BLEND, "combat_fx.blend"), compress=True)
