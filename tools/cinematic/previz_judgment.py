"""Previsualisation du Jugement : memes temps et memes plans que JudgmentTimeline / JudgmentCamera.

  Blender -b --factory-startup -P tools/cinematic/previz_judgment.py -- [sortie.mp4]
"""
import json
import math
import os
import random
import sys

import bpy
from mathutils import Vector, Quaternion

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES = os.path.join(ROOT, "src/main/resources/assets/blackclover")
OUT = sys.argv[-1] if sys.argv[-1].endswith(".mp4") else os.path.join(ROOT, "output/previz/jugement.mp4")
R, H, RISE, DIST = 24., 40., 15., 18.
FIRMAMENT, SILENCE, RAIN, COLOSSUS, DROP, IMPACT, CLOSE, END = 24, 56, 64, 96, 108, 116, 126, 160

bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
col = scene.collection
rng = random.Random(4)


def clamp(v): return max(0., min(1., v))
def ramp(t, a, b): return clamp((t - a) / (b - a))
def smooth(x): return x * x * (3 - 2 * x)
def mix(a, b, k): return a + (b - a) * k


def emissive(name, color, strength, tex=None):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    em = nt.nodes.new("ShaderNodeEmission")
    em.inputs[0].default_value = (*color, 1)
    em.inputs[1].default_value = strength
    m["em"] = em.name
    if tex:
        im = nt.nodes.new("ShaderNodeTexImage")
        im.image = bpy.data.images.load(os.path.join(RES, "textures/cinematic", tex + ".png"))
        mul = nt.nodes.new("ShaderNodeMath")
        mul.operation = "MULTIPLY"
        mul.inputs[1].default_value = strength
        tr = nt.nodes.new("ShaderNodeBsdfTransparent")
        add = nt.nodes.new("ShaderNodeAddShader")
        nt.links.new(im.outputs["Alpha"], mul.inputs[0])
        nt.links.new(mul.outputs[0], em.inputs[1])
        nt.links.new(em.outputs[0], add.inputs[0])
        nt.links.new(tr.outputs[0], add.inputs[1])
        nt.links.new(add.outputs[0], out.inputs[0])
        m.surface_render_method = "BLENDED"
        m["gain"] = mul.name
    else:
        nt.links.new(em.outputs[0], out.inputs[0])
    return m


def gain(m, v): m.node_tree.nodes[m["gain"] if "gain" in m else m["em"]].inputs[1].default_value = v


def plane(name, mat, size=1):
    me = bpy.data.meshes.new(name)
    s = size
    me.from_pydata([(-s, -s, 0), (s, -s, 0), (s, s, 0), (-s, s, 0)], [], [(0, 1, 2, 3)])
    uv = me.uv_layers.new()
    for i, c in enumerate(((0, 0), (1, 0), (1, 1), (0, 1))):
        uv.data[i].uv = c
    me.materials.append(mat)
    ob = bpy.data.objects.new(name, me)
    col.objects.link(ob)
    return ob


def boxes(name, items, mat):
    v, f = [], []
    for (x, y, z, sx, sy, sz) in items:
        b = len(v)
        for dz in (0, 1):
            for dx, dy in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                v.append((x + dx * sx / 2, y + dy * sy / 2, z + dz * sz))
        f += [tuple(b + i for i in q) for q in ((0, 3, 2, 1), (4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7))]
    me = bpy.data.meshes.new(name)
    me.from_pydata(v, [], f)
    me.materials.append(mat)
    ob = bpy.data.objects.new(name, me)
    col.objects.link(ob)
    return ob


def diffuse(name, color):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    m.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (*color, 1)
    m.node_tree.nodes["Principled BSDF"].inputs["Roughness"].default_value = .95
    return m


# Terrain en blocs, creusable : le cratere est applique au mesh a l'impact.
grass, N = diffuse("grass", (.16, .24, .07)), 46
def height(x, y): return math.floor(1.6 * math.sin(x * .07) + 1.3 * math.cos(y * .09 + 1) + .9 * math.sin((x + y) * .13)) if math.hypot(x, y) > 10 else 0
cells = [(x, y) for x in range(-N, N) for y in range(-N, N)]
ground = boxes("ground", [(x * 1.5, y * 1.5, -8, 1.5, 1.5, 8 + height(x * 1.5, y * 1.5)) for x, y in cells], grass)
crater = boxes("crater", [(x * 1.5, y * 1.5, -14, 1.5, 1.5,
               14 + height(x * 1.5, y * 1.5) - (round(9 * math.sqrt(max(0, 1 - (math.hypot(x, y) * 1.5 / 14) ** 2))) if math.hypot(x, y) * 1.5 < 14 else 0))
               for x, y in cells], diffuse("scorched", (.11, .09, .07)))
trees = [(rng.uniform(-60, 60), rng.uniform(-60, 60)) for _ in range(70)]
trees = [(x, y) for x, y in trees if math.hypot(x, y) > 27 and math.hypot(x + DIST, y) > 8]
boxes("trunks", [(x, y, height(x, y), .9, .9, 4.5) for x, y in trees], diffuse("bark", (.12, .07, .03)))
boxes("leaves", [(x, y, height(x, y) + 3.2, 4.2, 4.2, 3) for x, y in trees], diffuse("leaf", (.06, .16, .04)))

# Licht.
hero = bpy.data.objects.new("hero", None)
col.objects.link(hero)
white, skin, hair = diffuse("robe", (.75, .74, .72)), diffuse("skin", (.65, .42, .30)), diffuse("hair", (.9, .9, .88))
for ob in (boxes("torso", [(0, 0, .72, .26, .5, .75), (0, -.13, 0, .24, .24, .72), (0, .13, 0, .24, .24, .72)], white),
           boxes("head", [(0, 0, 1.47, .48, .48, .46)], skin), boxes("hair", [(-.04, 0, 1.6, .56, .56, .38)], hair)):
    ob.parent = hero
arms = []
for side in (-1, 1):
    arm = boxes("arm", [(0, 0, -.70, .22, .22, .72)], white)
    arm.parent = hero
    arm.location = (0, side * .37, 1.42)
    arms.append(arm)

seal = [plane("seal_" + n, emissive("seal_" + n, (1, .74, .28), 4, "seal_" + n), 1) for n in ("outer", "mid", "core")]
feet = [plane("feet_" + n, emissive("feet_" + n, (1, .72, .25), 4, "seal_" + n), 1) for n in ("outer", "core", "mid")]
glyph = plane("glyph", emissive("glyph", (1, .62, .16), 3, "seal_outer"), R)
glyph.location.z = 2.6
halo = plane("halo", emissive("halo", (1, .82, .45), 3, "glow"), 1)
skyglow = plane("skyglow", emissive("skyglow", (1, .80, .42), 1, "glow"), 1)


def cone(name, length, radius, mat):
    v = [(0, 0, 0)] + [(radius * math.cos(i * math.tau / 6), radius * math.sin(i * math.tau / 6), length * .25) for i in range(6)] + [(0, 0, length)]
    f = [(0, i + 1, (i + 1) % 6 + 1) for i in range(6)] + [(7, (i + 1) % 6 + 1, i + 1) for i in range(6)]
    me = bpy.data.meshes.new(name)
    me.from_pydata(v, [], f)
    me.materials.append(mat)
    return me


shard_mat = emissive("shard", (1, .93, .72), 9)
shard_mesh = cone("shard", 1, .06, shard_mat)
tips = []
for i in range(520):
    rad = 38 * math.sqrt((i + .5) / 520)
    ang = i * 2.399963
    ob = bpy.data.objects.new("tip", shard_mesh)
    col.objects.link(ob)
    tips.append((ob, rad * math.cos(ang), rad * math.sin(ang), rng.uniform(4.5, 10), rng.random(), rng.uniform(.9, 1.4)))
drops = []
for i in range(300):
    ang, rad = rng.uniform(0, math.tau), R * math.sqrt(rng.random())
    ob = bpy.data.objects.new("drop", shard_mesh)
    col.objects.link(ob)
    drops.append((ob, rad * math.cos(ang), rad * math.sin(ang), RAIN + 2 + 42 * (i / 300), rng.uniform(5, 9)))

data = json.load(open(os.path.join(RES, "cinematic/judgment_colossus.json")))
tri = data["triangles"]
verts = [(tri[i], -tri[i + 2], tri[i + 1]) for i in range(0, len(tri), 7)]
me = bpy.data.meshes.new("colossus")
me.from_pydata(verts, [], [(i, i + 1, i + 2) for i in range(0, len(verts), 3)])
me.materials.append(emissive("colossus", (1, .86, .5), 5))
colossus = bpy.data.objects.new("colossus", me)
col.objects.link(colossus)

bpy.ops.mesh.primitive_uv_sphere_add(segments=48, ring_count=24, radius=1)
dome = bpy.context.object
dm = emissive("dome", (1, .85, .5), 1)
nt = dm.node_tree
tr, ms, lw = nt.nodes.new("ShaderNodeBsdfTransparent"), nt.nodes.new("ShaderNodeAddShader"), nt.nodes.new("ShaderNodeLayerWeight")
mu = nt.nodes.new("ShaderNodeMath"); mu.operation = "MULTIPLY"
nt.links.new(lw.outputs["Facing"], mu.inputs[0])
em = nt.nodes[dm["em"]]
nt.links.new(mu.outputs[0], em.inputs[1])
nt.links.new(em.outputs[0], ms.inputs[0]); nt.links.new(tr.outputs[0], ms.inputs[1])
nt.links.new(ms.outputs[0], [n for n in nt.nodes if n.type == "OUTPUT_MATERIAL"][0].inputs[0])
dm.surface_render_method = "BLENDED"
dm["gain"] = mu.name
dome.data.materials.append(dm)

rock = diffuse("rock", (.22, .17, .12))
debris = []
for i in range(90):
    ob = boxes("debris", [(0, 0, -.5, 1, 1, 1)], rock)
    ang, rad = rng.uniform(0, math.tau), 13 * math.sqrt(rng.random())
    debris.append((ob, rad * math.cos(ang), rad * math.sin(ang), rng.uniform(.4, 1.1), rng.uniform(.5, 1.25), Vector((rng.random(), rng.random(), rng.random())).normalized()))

sun = bpy.data.objects.new("sun", bpy.data.lights.new("sun", "SUN"))
sun.rotation_euler = (.6, .4, 0)
sky_light = bpy.data.objects.new("sky_light", bpy.data.lights.new("sky_light", "POINT"))
hero_light = bpy.data.objects.new("hero_light", bpy.data.lights.new("hero_light", "POINT"))
for ob in (sun, sky_light, hero_light):
    col.objects.link(ob)
sky_light.data.color = (1, .8, .5); hero_light.data.color = (1, .85, .6)
sky_light.data.shadow_soft_size = 8
world = bpy.data.worlds.new("w"); scene.world = world; world.use_nodes = True
bg = world.node_tree.nodes["Background"]
cam = bpy.data.objects.new("cam", bpy.data.cameras.new("cam"))
col.objects.link(cam)
scene.camera = cam
cam.data.sensor_fit = "VERTICAL"


def hero_at(t):
    z = RISE * smooth(ramp(t, 2, 30)) * (1 - smooth(ramp(t, 136, 158)))
    return Vector((-DIST, 0, height(-DIST, 0) + z + .18 * math.sin(t * .18) * ramp(t, 30, 40)))


def rot(v, deg): return Quaternion((0, 0, 1), math.radians(deg)) @ v


D, S, UP = Vector((1, 0, 0)), Vector((0, 1, 0)), Vector((0, 0, 1))


def shot(t):
    """Position, cible, champ vertical."""
    p = hero_at(t)
    if t < FIRMAMENT:
        k = smooth(t / FIRMAMENT)
        return p + rot(D, mix(-55, 25, k)) * mix(2.7, 6.5, k) + UP * mix(.9, -1.6, k), p + UP * mix(1.5, 2.2, k), mix(48, 62, k)
    if t < SILENCE:
        k = smooth(ramp(t, FIRMAMENT, SILENCE))
        return -D * mix(DIST + 17, DIST + 11, k) + S * mix(-11, -5, k) + UP * mix(6.5, 4, k), UP * mix(21, 25, k) - D * mix(6, 2, k), mix(78, 90, k)
    if t < RAIN:
        k = ramp(t, SILENCE, RAIN)
        return p + D * mix(2.5, 2.0, k) + S * .9 + UP * 1.35, p + UP * 1.55, mix(44, 38, k)
    if t < COLOSSUS + 4:
        k = smooth(ramp(t, RAIN, COLOSSUS + 4))
        return p - D * mix(7.5, 6.5, k) + S * 2.2 + UP * 3.2, UP * mix(8, 3, k), 72
    if t < CLOSE + 8:
        k = smooth(ramp(t, COLOSSUS + 4, CLOSE + 8))
        fall = ramp(t, COLOSSUS + 4, IMPACT)
        return S * mix(-46, -52, k) + D * mix(20, 12, k) + UP * mix(7, 13, k), UP * mix(27, 9, smooth(fall)), mix(70, 78, k)
    k = smooth(ramp(t, CLOSE + 8, END))
    return p - D * 4.5 + S * 1 + UP * 2.4, p + D * 8 + UP * mix(0, 1, k), 70


def update(sc, *_):
    t = (sc.frame_current - 1) / 24 * 20
    p = hero_at(t)
    hero.location = p
    up = smooth(ramp(t, 4, 18)); down = smooth(ramp(t, RAIN - 3, RAIN + 1)); rest = smooth(ramp(t, 136, 150))
    a = -2.75 * up * (1 - down) - 1.35 * down * (1 - rest)
    arms[1].rotation_euler = (0, a, 0)
    arms[0].rotation_euler = (.5 * up * (1 - rest), -.45 * up * (1 - rest), 0)
    dark = smooth(ramp(t, 4, 34)) * (1 - smooth(ramp(t, 138, 160)))
    flash = max(0, 1 - abs(t - RAIN) / 3) * .8 + (1 - ramp(t, IMPACT, IMPACT + 12) if t >= IMPACT else 0) * 1.6
    day, night = (.42, .62, .95), (.05, .022, .008)
    amber = smooth(ramp(t, 0, 10)) * (1 - ramp(t, 12, 40))
    bg.inputs[0].default_value = tuple(mix(mix(day[i], (1, .52, .14)[i], amber * .7), night[i], dark) + flash * (.9, .8, .55)[i] for i in range(3)) + (1,)
    sun.data.energy = 3 * (1 - .95 * dark)
    open_ = smooth(ramp(t, FIRMAMENT, FIRMAMENT + 22)); shut = smooth(ramp(t, CLOSE, CLOSE + 26))
    for i, ob in enumerate(seal):
        ob.location = (0, 0, H + .4 * i)
        s = 34 * smooth(clamp(open_ * 1.5 - i * .2)) * (1 - shut)
        ob.scale = (max(s, .001),) * 3
        ob.rotation_euler = (0, 0, (1 if i % 2 else -1) * t * (.010 + .007 * i))
        gain(ob.data.materials[0], 5 * open_)
    feet_on = smooth(ramp(t, 2, 14)) * (1 - smooth(ramp(t, 134, 150)))
    for i, ob in enumerate(feet):
        ob.location = p + UP * (-.15 - .55 * i)
        ob.scale = (max(.001, (2.6, 1.9, 3.4)[i] * feet_on),) * 3
        ob.rotation_euler = (0, 0, (1 if i % 2 else -1) * t * .05)
    glyph.hide_render = not FIRMAMENT + 6 < t < IMPACT
    glyph.rotation_euler = (0, 0, t * .006)
    gain(glyph.data.materials[0], 3 * ramp(t, FIRMAMENT + 6, SILENCE))
    cp, target, fov = shot(t)
    to = (target - cp).normalized()
    q = to.to_track_quat("-Z", "Y")
    shake = (1 - ramp(t, IMPACT, IMPACT + 16)) * 1.1 if t >= IMPACT else (.12 if RAIN < t < COLOSSUS + 8 else 0)
    cam.location = cp + Vector([math.sin(t * f) * shake for f in (2.7, 3.3, 4.1)])
    cam.rotation_mode = "QUATERNION"
    cam.rotation_quaternion = q
    cam.data.angle = math.radians(fov)
    for ob, where, size, on in ((halo, p + UP * 1.1, 4.5 * feet_on, 1.4), (skyglow, Vector((0, 0, H)), 60 * open_ * (1 - shut), .8 + flash)):
        ob.location = where
        ob.rotation_mode = "QUATERNION"
        ob.rotation_quaternion = (cp - where).to_track_quat("Z", "Y")
        ob.scale = (max(.001, size),) * 3
        gain(ob.data.materials[0], on)
    sky_light.location = (0, 0, H - 6)
    sky_light.data.energy = 60000 * open_ * (1 - shut) + 400000 * flash
    hero_light.location = p + Vector((1.2, 0, 1.2)); hero_light.data.energy = 350 * feet_on
    for ob, x, y, length, seed, w in tips:
        k = smooth(ramp(t, FIRMAMENT + 8 + seed * 18, FIRMAMENT + 18 + seed * 18)) * (1 - smooth(ramp(t, CLOSE, CLOSE + 10)))
        ob.hide_render = k < .01
        ob.location = (x, y, H - length * k + .25 * math.sin(t * .15 + seed * 9))
        ob.scale = (w * 4, w * 4, max(.01, length * k))
    for ob, x, y, start, length in drops:
        k = (t - start) / 5
        ob.hide_render = not 0 <= k < 1.9
        ob.location = (x, y, mix(H - 4, 0, clamp(k) ** 1.5))
        fade = 1 if k < 1 else max(.05, 1 - (k - 1) / .9)
        ob.scale = (4.5 * fade, 4.5 * fade, length * (1.6 if k < 1 else 3 * fade))
    ck = smooth(ramp(t, COLOSSUS, DROP)); fall = ramp(t, DROP, IMPACT) ** 2
    colossus.hide_render = not COLOSSUS <= t < CLOSE + 4
    colossus.location = (0, 0, mix(mix(H + 2, H - 22, ck), -4, fall))
    size = 34 * (.35 + .65 * ck) * (1 - smooth(ramp(t, IMPACT + 4, CLOSE + 4)) * .999)
    colossus.scale = (size, size, 34 * (.35 + .65 * ck))
    colossus.rotation_euler = (0, 0, t * .12)
    ground.hide_render = t >= IMPACT; crater.hide_render = t < IMPACT
    dk = ramp(t, IMPACT, IMPACT + 22)
    dome.hide_render = not 0 < dk < 1
    dome.scale = (max(.01, 46 * (1 - (1 - dk) ** 3)),) * 3
    gain(dm, 7 * (1 - dk) ** 1.4)
    for ob, x, y, size, power, axis in debris:
        s = (t - IMPACT) / 20
        ob.hide_render = s < 0 or s > 2.2
        r0 = math.hypot(x, y) + .01
        ob.location = (x + x / r0 * 13 * power * s, y + y / r0 * 13 * power * s, 1 + 26 * power * s - 16 * s * s)
        ob.rotation_mode = "QUATERNION"; ob.rotation_quaternion = Quaternion(axis, s * 6)
        ob.scale = (size * (1 - ramp(s, 1.6, 2.2)) + .001,) * 3


bpy.app.handlers.frame_change_pre.append(update)
scene.render.engine = "BLENDER_EEVEE"
scene.eevee.taa_render_samples = 8
scene.render.resolution_x, scene.render.resolution_y = 854, 358
scene.render.fps = 24
scene.frame_start, scene.frame_end = 1, int(END / 20 * 24)
scene.view_settings.view_transform = "AgX"
if hasattr(scene.render.image_settings, "media_type"):
    scene.render.image_settings.media_type = "VIDEO"
scene.render.image_settings.file_format = "FFMPEG"
scene.render.ffmpeg.format = "MPEG4"
scene.render.ffmpeg.codec = "H264"
scene.render.ffmpeg.constant_rate_factor = "HIGH"
scene.render.filepath = OUT
update(scene)
bpy.ops.render.render(animation=True)
print("PREVIZ", OUT)
