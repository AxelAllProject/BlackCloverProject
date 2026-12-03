"""Assets de la Taillade dimensionnelle des tenebres (ultime de Yami) : maillages et sons.

Lancer depuis la racine :
  /Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P tools/cinematic/build_dimension_assets.py [-- meshes sounds]
Tout est procedural et deterministe : aucun fichier tiers. Source : blockbench/blender/dimension_slash.blend.

Maillages, au format des maillages du Jugement ({"stride": 7, "triangles": [x, y, z, nx, ny, nz, g, ...]},
axes de Minecraft : x a droite, y en haut, z vers l'avant, c'est-a-dire de Yami vers sa cible). Le plan de la
coupe est x = 0.
- dimension_half.json : une moitie (x >= 0) de la sphere de la dimension, rayon 1. Surface noueuse aux veines
  sombres ; g = lueur (veines ~0,3, face de coupe 0,7 a 1). Le client dessine l'autre moitie en miroir.
- dimension_crack.json : la fissure blanche sur la sphere, dans le plan x = 0, du sommet (g = 0) jusqu'en bas
  (g = 1), devant et derriere, avec quelques fourches. g sert de progression : le client revele la fissure
  de haut en bas en ne dessinant que les triangles dont g est atteint ; x porte la largeur du trait.
- dimension_tear.json : une dechirure du ciel, ruban dentele vertical dans le plan z = 0, de y = 0 (g = 0) a
  y = -1 (g = 1), avec des fourches. g sert aussi de progression.
"""
import json
import math
import os
import sys

import bmesh
import bpy
import numpy as np

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES = os.path.join(ROOT, "src/main/resources/assets/blackclover")
MESH = os.path.join(RES, "cinematic")
SND = os.path.join(RES, "sounds/dimension")
BLEND = os.path.join(ROOT, "blockbench/blender")
for d in (MESH, SND, BLEND):
    os.makedirs(d, exist_ok=True)


# ---------------------------------------------------------------- maillages

def hash3(x, y, z, seed):
    n = math.sin(x * 127.1 + y * 311.7 + z * 74.7 + seed * 19.19) * 43758.5453
    return n - math.floor(n)


def noise3(x, y, z, seed):
    """Bruit de valeur lisse, deterministe, de -1 a 1."""
    ix, iy, iz = math.floor(x), math.floor(y), math.floor(z)
    fx, fy, fz = x - ix, y - iy, z - iz
    sx, sy, sz = (f * f * (3 - 2 * f) for f in (fx, fy, fz))
    total = 0.
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (sx if dx else 1 - sx) * (sy if dy else 1 - sy) * (sz if dz else 1 - sz)
                total += w * hash3(ix + dx, iy + dy, iz + dz, seed)
    return total * 2 - 1


def fbm(x, y, z, seed, octaves=4):
    total, amp, freq = 0., .5, 1.
    for i in range(octaves):
        total += amp * noise3(x * freq, y * freq, z * freq, seed + i * 7)
        amp *= .5
        freq *= 2.1
    return total


class Builder:
    """Sommets donnes en axes de Minecraft, ranges en axes de Blender (x, -z, y)."""

    def __init__(self, name):
        self.name = name
        self.bm = bmesh.new()
        self.glow = self.bm.verts.layers.float.new("glow")

    def vert(self, p, g):
        v = self.bm.verts.new((p[0], -p[2], p[1]))
        v[self.glow] = g
        return v

    def face(self, *verts):
        try:
            self.bm.faces.new(verts)
        except ValueError:
            pass

    def export(self, recalc=True):
        if recalc:
            bmesh.ops.recalc_face_normals(self.bm, faces=self.bm.faces)
        bmesh.ops.triangulate(self.bm, faces=self.bm.faces)
        flat = []
        for f in self.bm.faces:
            n = f.normal
            for v in f.verts:
                flat += [round(v.co.x, 5), round(v.co.z, 5), round(-v.co.y, 5),
                         round(n.x, 3), round(n.z, 3), round(-n.y, 3), round(v[self.glow], 3)]
        with open(os.path.join(MESH, self.name + ".json"), "w") as f:
            json.dump({"stride": 7, "triangles": flat}, f, separators=(",", ":"))
        mesh = bpy.data.meshes.new(self.name)
        self.bm.to_mesh(mesh)
        self.bm.free()
        bpy.context.scene.collection.objects.link(bpy.data.objects.new(self.name, mesh))
        print(self.name, len(flat) // 21, "triangles")


def half():
    """Demi-sphere x >= 0 : surface noueuse, veines, et face de coupe legerement creusee et lumineuse."""
    b = Builder("dimension_half")
    lat, lon = 30, 30
    rows = []
    for i in range(lat + 1):
        theta = math.pi * i / lat                     # du sommet (0) au bas (pi)
        row = []
        for j in range(lon + 1):
            phi = -math.pi / 2 + math.pi * j / lon     # demi-tour : x >= 0
            d = (math.sin(theta) * math.cos(phi), math.cos(theta), math.sin(theta) * math.sin(phi))
            # Le bord (phi = +-90 degres) reste exactement dans le plan x = 0 : les moities se rejoignent.
            edge = j in (0, lon) or i in (0, lat)
            bump = 0 if edge else .07 * fbm(d[0] * 2.3, d[1] * 2.3, d[2] * 2.3, 3) - .03 * abs(noise3(d[0] * 6, d[1] * 6, d[2] * 6, 9))
            r = 1 + bump
            ridge = 1 - abs(fbm(d[0] * 3.1, d[1] * 3.1, d[2] * 3.1, 21, 3)) * 3.2
            vein = max(0., min(1., ridge)) ** 3 * .32 + .04
            p = (d[0] * r, d[1] * r, d[2] * r)
            if edge:
                p = (0 if j in (0, lon) else p[0], p[1], p[2])
            row.append(b.vert(p, vein))
        rows.append(row)
    for i in range(lat):
        for j in range(lon):
            b.face(rows[i][j], rows[i + 1][j], rows[i + 1][j + 1], rows[i][j + 1])
    # Face de coupe : disque dans le plan x = 0, creuse vers l'interieur de la moitie.
    rings, sides = 8, 60
    center = b.vert((0.18, 0, 0), 1.0)
    discs = []
    for k in range(1, rings + 1):
        rr = k / rings
        ring = []
        for s in range(sides):
            a = math.tau * s / sides
            depth = .18 * (1 - rr * rr)
            jag = 0 if k == rings else .02 * noise3(math.cos(a) * 4, math.sin(a) * 4, rr * 3, 41)
            ring.append(b.vert((depth, math.cos(a) * (rr + jag), math.sin(a) * (rr + jag)), 1 - .32 * rr))
        discs.append(ring)
    for s in range(sides):
        b.face(center, discs[0][(s + 1) % sides], discs[0][s])
    for k in range(rings - 1):
        for s in range(sides):
            b.face(discs[k][s], discs[k][(s + 1) % sides], discs[k + 1][(s + 1) % sides], discs[k + 1][s])
    b.export()


def ribbon(b, points, widths, normal_of, progress):
    """Ruban le long d'une polyligne : largeur dans la direction donnee par normal_of(i)."""
    left, right = [], []
    for i, p in enumerate(points):
        side = normal_of(i)
        w = widths[i]
        left.append(b.vert(tuple(p[k] - side[k] * w for k in range(3)), progress[i]))
        right.append(b.vert(tuple(p[k] + side[k] * w for k in range(3)), progress[i]))
    for i in range(len(points) - 1):
        b.face(left[i], right[i], right[i + 1], left[i + 1])


def crack():
    """Fissure sur la sphere : grand cercle du plan x = 0, en zigzag, avec des fourches."""
    b = Builder("dimension_crack")
    rng = np.random.default_rng(5)
    for front in (-1, 1):
        n = 70
        pts, widths, prog = [], [], []
        zig = 0.
        for i in range(n + 1):
            t = i / n
            theta = math.pi * t
            if i % 3 == 0:
                zig = rng.uniform(-.045, .045)
            r = 1.025
            # Le zigzag deplace le trait le long de x (tangent a la sphere sur ce cercle).
            pts.append((zig, math.cos(theta) * r, front * math.sin(theta) * r))
            widths.append(.012 + .012 * abs(math.sin(t * 23 + front)) + .01 * (1 - abs(2 * t - 1)))
            prog.append(t)
        ribbon(b, pts, widths, lambda i: (1, 0, 0), prog)
        # Fourches : courts traits qui partent du trait principal et s'effilent.
        for f in range(9):
            i0 = int(rng.uniform(.08, .92) * n)
            side = rng.choice([-1, 1])
            length = rng.uniform(.08, .22)
            steps = 6
            bp, bw, bg = [], [], []
            for s in range(steps + 1):
                k = s / steps
                theta = math.pi * i0 / n + k * length * rng.uniform(.4, .9) * (1 if f % 2 else -1)
                x = pts[i0][0] + side * k * length
                r = 1.02
                yz = math.sqrt(max(0, r * r - x * x))
                bp.append((x, math.cos(theta) * yz, front * math.sin(theta) * yz))
                bw.append(.009 * (1 - k) + .002)
                bg.append(min(1, prog[i0] + k * .06))
            ribbon(b, bp, bw, lambda i: (0, 1, 0) if abs(bp[i][1]) < .7 else (0, 0, 1), bg)
    b.export(recalc=False)


def tear():
    """Dechirure du ciel : ruban dentele vertical, double face, de haut (g = 0) en bas (g = 1)."""
    b = Builder("dimension_tear")
    rng = np.random.default_rng(13)

    def strand(x0, y0, length, width, g0, depth):
        n = max(6, int(length * 40))
        pts, widths, prog = [], [], []
        x = x0
        for i in range(n + 1):
            t = i / n
            if i % 2 == 0:
                x += rng.uniform(-.05, .05) * length
            pts.append((x, y0 - t * length, 0))
            # Fente : large au milieu, effilee aux bouts, dentelee.
            widths.append(width * (math.sin(math.pi * min(1, t * 1.15)) ** .6 + .05) * rng.uniform(.55, 1.15))
            prog.append(min(1, g0 + t * length))
        ribbon(b, pts, widths, lambda i: (1, 0, 0), prog)
        if depth < 2:
            for _ in range(2 if depth == 0 else 1):
                i0 = int(rng.uniform(.2, .8) * n)
                sub = length * rng.uniform(.25, .45)
                strand(pts[i0][0], pts[i0][1], sub, width * .45, prog[i0], depth + 1)

    strand(0, 0, 1, .055, 0, 0)
    b.export(recalc=False)


def meshes():
    for obj in list(bpy.data.objects):
        bpy.data.objects.remove(obj)
    half()
    crack()
    tear()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(BLEND, "dimension_slash.blend"), compress=True)


# ---------------------------------------------------------------- sons
SR = 44100


def t_axis(sec):
    return np.arange(int(sec * SR)) / SR


def lowpass(sig, cutoff):
    spec = np.fft.rfft(sig)
    f = np.fft.rfftfreq(len(sig), 1 / SR)
    return np.fft.irfft(spec / (1 + (f / cutoff) ** 4), len(sig))


def bandpass(sig, lo, hi):
    return lowpass(sig, hi) - lowpass(sig, lo)


def reverb(sig, sec, mix, seed, tone=4200):
    rng = np.random.default_rng(seed)
    n = int(sec * SR)
    ir = rng.standard_normal(n) * np.exp(-np.arange(n) / SR * 6.2 / sec)
    ir = lowpass(ir, tone)
    ir /= np.sqrt((ir ** 2).sum())
    size = len(sig) + n
    wet = np.fft.irfft(np.fft.rfft(sig, size) * np.fft.rfft(ir, size), size)
    dry = np.zeros(size)
    dry[:len(sig)] = sig
    return dry * (1 - mix) + wet * mix


def sweep(f0, f1, sec, curve=1.):
    t = t_axis(sec)
    f = f0 * (f1 / f0) ** ((t / sec) ** curve)
    return np.sin(np.cumsum(f) / SR * math.tau)


def env(t, attack, decay):
    return np.minimum(1, t / max(attack, 1e-4)) * np.exp(-np.maximum(0, t - attack) / decay)


def write(name, sig, gain=.92, fade=.04):
    import aud
    sig = sig / np.max(np.abs(sig)) * gain
    k = int(fade * SR)
    sig[-k:] *= np.linspace(1, 0, k)
    data = np.ascontiguousarray(np.tanh(sig * 1.15)[:, None].astype(np.float32))
    sound = aud.Sound.buffer(data, SR)
    sound.write(os.path.join(SND, name + ".ogg"), SR, 1, aud.FORMAT_S16, aud.CONTAINER_OGG, aud.CODEC_VORBIS, 160000)
    print("son", name, round(len(sig) / SR, 2), "s")


def sounds():
    rng = np.random.default_rng(31)
    # 1. Grondement : le monde vire au rouge. Sub qui monte, battements graves, souffle (4,2 s).
    sec = 4.2
    t = t_axis(sec)
    sub = sweep(32, 46, sec, .6) * np.minimum(1, t / 1.2)
    beat = np.sin(math.tau * 55 * t) * np.sin(math.tau * 55.7 * t) * .6
    air = lowpass(rng.standard_normal(len(t)), 380) * .5 * np.minimum(1, t / 2)
    write("rumble", reverb((sub + beat + air) * np.minimum(1, (sec - t) / .8), 2.2, .35, 1))
    # 2. Dechirure du ciel : craquements de tissu qui s'accelerent (1,8 s).
    sec = 1.8
    t = t_axis(sec)
    sig = np.zeros(len(t))
    pos = 0
    while pos < len(t) - 2000:
        size = int(rng.uniform(300, 1600))
        burst = rng.standard_normal(size) * np.exp(-np.arange(size) / (size / 4))
        sig[pos:pos + size] += burst * rng.uniform(.4, 1)
        pos += int(rng.uniform(400, 2600) * (1 - .7 * pos / len(t)))
    sig = bandpass(sig, 300, 5200) + lowpass(rng.standard_normal(len(t)), 150) * .4 * env(t, .3, 1.)
    write("tear", reverb(sig, 1.4, .3, 2))
    # 3. Tenebres qui jaillissent : souffle grave et filandreux (1,6 s).
    sec = 1.6
    t = t_axis(sec)
    sig = lowpass(rng.standard_normal(len(t)), 900) * env(t, .08, .5) + sweep(120, 48, sec, .5) * env(t, .02, .4) * .7
    write("surge", reverb(sig, 1.2, .3, 3))
    # 4. Silence : la lame tremble, tintement aigu et tenu (1,2 s).
    sec = 1.2
    t = t_axis(sec)
    sig = sum(np.sin(math.tau * f * t + rng.uniform(0, 6)) * a for f, a in ((2380, 1), (3570, .5), (5150, .25)))
    sig *= np.minimum(1, t / .5) * (1 + .3 * np.sin(math.tau * 9 * t)) * np.minimum(1, (sec - t) / .2)
    write("hum", reverb(sig * .6, 1.6, .5, 4, 7000))
    # 5. La sphere se forme : impact sourd, aspiration puis gonflement (2,4 s).
    sec = 2.4
    t = t_axis(sec)
    thump = sweep(90, 28, sec, .3) * env(t, .005, .5)
    swell = lowpass(rng.standard_normal(len(t)), 260) * env(t, .9, .9) * .8
    shing = sum(np.sin(math.tau * f * t) * a for f, a in ((1830, .5), (2760, .35), (4410, .2))) * env(t, .002, .25)
    write("form", reverb(thump * 1.4 + swell + shing, 2.4, .4, 5))
    # 6. Fissure : verre qui craque, aigu et sec, puis grondement (1,5 s).
    sec = 1.5
    t = t_axis(sec)
    clicks = np.zeros(len(t))
    for _ in range(46):
        at = int(abs(rng.normal(.12, .18)) * SR) % (len(t) - 600)
        clicks[at:at + 600] += rng.standard_normal(600) * np.exp(-np.arange(600) / 80) * rng.uniform(.3, 1)
    sig = bandpass(clicks, 1800, 9000) * 1.4 + lowpass(rng.standard_normal(len(t)), 120) * env(t, .1, .6) * .8
    write("crack", reverb(sig, 1.3, .3, 6, 8000))
    # 7. La sphere se fend : dechirure enorme, boum, queue grave (3,4 s).
    sec = 3.4
    t = t_axis(sec)
    rip = bandpass(rng.standard_normal(len(t)), 200, 3800) * env(t, .04, .35)
    boom = sweep(70, 22, sec, .35) * env(t, .01, 1.1) * 1.6
    tail = lowpass(rng.standard_normal(len(t)), 90) * env(t, .3, 1.4)
    write("split", reverb(rip + boom + tail, 3., .45, 7))
    # 8. La coupe touche : tranchant net, sifflement, puis souffle (2,2 s).
    sec = 2.2
    t = t_axis(sec)
    edge = sum(np.sin(math.tau * f * t + rng.uniform(0, 6)) * a for f, a in ((3120, 1), (4680, .6), (6240, .3)))
    edge *= env(t, .001, .35)
    whoosh = bandpass(rng.standard_normal(len(t)), 600, 6000) * env(t, .002, .12) * 1.2
    low = sweep(80, 30, sec, .4) * env(t, .01, .7)
    write("cut", reverb(edge + whoosh + low, 2.2, .4, 8, 9000))
    # 9. Colonnes de lumiere : accord scintillant qui monte et s'eteint (3,2 s).
    sec = 3.2
    t = t_axis(sec)
    sig = np.zeros(len(t))
    for f in (523.3, 659.3, 784, 1046.5, 1318.5):
        for _ in range(3):
            det = f * 2 ** (rng.normal(0, 8) / 1200)
            sig += np.sin(np.cumsum(np.full(len(t), det) * (1 + .002 * np.sin(math.tau * 5 * t))) / SR * math.tau)
    sig *= env(t, .6, 1.2) * (1 + .4 * np.sin(math.tau * 13 * t))
    write("pillars", reverb(sig * .5, 2.6, .55, 9, 7000))


if __name__ == "__main__":
    parts = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else ["meshes", "sounds"]
    for part in parts:
        globals()[part]()
