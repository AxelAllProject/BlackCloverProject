"""Assets du Jugement (ultime de lumiere) : textures, fleche colossale et sons.

Lancer depuis la racine :
  Blender -b --factory-startup -P tools/cinematic/build_judgment_assets.py [-- arrow colossus ...]
Tout est procedural et deterministe : aucun fichier tiers.
"""
import json
import math
import os
import sys

import aud
import bmesh
import bpy
import numpy as np

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES = os.path.join(ROOT, "src/main/resources/assets/blackclover")
TEX = os.path.join(RES, "textures/cinematic")
SND = os.path.join(RES, "sounds/judgment")
MESH = os.path.join(RES, "cinematic")
for d in (TEX, SND, MESH):
    os.makedirs(d, exist_ok=True)


def save(name, value):
    """Masque lumineux : blanc, l'intensite est dans l'alpha."""
    size = value.shape[0]
    rgba = np.ones((size, size, 4), np.float32)
    rgba[..., 3] = np.clip(value, 0, 1)
    img = bpy.data.images.new(name, size, size, alpha=True)
    img.colorspace_settings.name = "sRGB"
    img.alpha_mode = "STRAIGHT"
    img.pixels.foreach_set(rgba.ravel())
    img.filepath_raw = os.path.join(TEX, name + ".png")
    img.file_format = "PNG"
    img.save()


def grid(size):
    a = (np.arange(size) + .5) / size * 2 - 1
    x, y = np.meshgrid(a, a)
    return x, y, np.hypot(x, y), np.arctan2(y, x)


def line(distance, width, glow=0.):
    core = np.clip(1.5 - distance / width, 0, 1)
    return np.maximum(core, glow * np.exp(-(distance / (width * 5)) ** 1.2)) if glow else core


def segment(x, y, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    t = np.clip(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy), 0, 1)
    return np.hypot(x - ax - t * dx, y - ay - t * dy)


def polygon(x, y, n, step, radius, phase=0.):
    out = np.full_like(x, 9)
    for i in range(n):
        a, b = phase + math.tau * i / n, phase + math.tau * (i + step) / n
        out = np.minimum(out, segment(x, y, radius * math.cos(a), radius * math.sin(a),
                                      radius * math.cos(b), radius * math.sin(b)))
    return out


def runes(x, y, r, a, inner, outer, count, seed):
    """Bande de runes inventees : traits sur une petite grille, propres a chaque case."""
    rng = np.random.default_rng(seed)
    out = np.zeros_like(x)
    cell = math.tau / count
    index = np.floor((a + math.pi) / cell).astype(int) % count
    u = (((a + math.pi) / cell) % 1 - .5) * 2
    v = (r - inner) / (outer - inner) * 2 - 1
    aspect = cell * (inner + outer) / 2 / (outer - inner)
    band = (np.abs(v) < .95)
    nodes = [(-.5, -.75), (.5, -.75), (-.5, 0), (.5, 0), (-.5, .75), (.5, .75), (0, -.75), (0, .75), (0, 0)]
    for i in range(count):
        where = band & (index == i)
        if not where.any():
            continue
        uu, vv = u[where], v[where]
        best = np.full_like(uu, 9)
        stem = rng.choice([-.5, 0., .5])
        best = np.minimum(best, segment(uu * aspect, vv, stem * aspect, -.75, stem * aspect, .75))
        for _ in range(rng.integers(2, 4)):
            p, q = rng.choice(len(nodes), 2, replace=False)
            best = np.minimum(best, segment(uu * aspect, vv, nodes[p][0] * aspect, nodes[p][1],
                                            nodes[q][0] * aspect, nodes[q][1]))
        out[where] = line(best, .13)
    return out


def seal(size=1024):
    """Sceau du ciel, trois anneaux que le rendu fait tourner separement (un fichier par anneau)."""
    x, y, r, a = grid(size)
    px = 2 / size
    outer = np.zeros_like(r)
    for rad, w in ((.965, 3.2), (.93, 1.3), (.80, 1.6), (.785, 1.)):
        outer = np.maximum(outer, line(np.abs(r - rad), w * px, .30))
    outer = np.maximum(outer, runes(x, y, r, a, .81, .92, 56, 7))
    for k in range(8):
        ang = math.tau * k / 8
        d = np.abs(np.hypot(x - .965 * math.cos(ang), y - .965 * math.sin(ang)) - .03)
        outer = np.maximum(outer, line(d, 1.6 * px, .3))
    save("seal_outer", outer)

    mid = np.zeros_like(r)
    mid = np.maximum(mid, line(polygon(x, y, 12, 5, .76), 1.5 * px, .22))
    mid = np.maximum(mid, line(polygon(x, y, 8, 3, .76, math.pi / 8), 1.0 * px, .16))
    for rad, w in ((.765, 2.), (.53, 1.8), (.515, 1.)):
        mid = np.maximum(mid, line(np.abs(r - rad), w * px, .25))
    for k in range(12):
        ang = math.tau * k / 12
        cx, cy = .645 * math.cos(ang), .645 * math.sin(ang)
        rr = np.hypot(x - cx, y - cy)
        mid = np.where(rr < .075, mid * .12, mid)
        mid = np.maximum(mid, line(np.abs(rr - .07), 1.8 * px, .25))
        mid = np.maximum(mid, line(np.abs(rr - .045), 1. * px))
        star = polygon(x - cx, y - cy, 5, 2, .045, ang)
        mid = np.maximum(mid, line(star, 1. * px))
    save("seal_mid", mid)

    core = np.zeros_like(r)
    for rad, w in ((.50, 2.4), (.40, 1.2), (.385, 2.), (.16, 2.2), (.13, 1.)):
        core = np.maximum(core, line(np.abs(r - rad), w * px, .28))
    core = np.maximum(core, runes(x, y, r, a, .405, .49, 30, 19))
    core = np.maximum(core, line(polygon(x, y, 8, 3, .38), 1.8 * px, .25))
    # Epee de lumiere stylisee, quatre fois : rappel des lames du jugement.
    for k in range(4):
        ang = math.tau * k / 4
        c, s = math.cos(ang), math.sin(ang)
        u, v = x * c + y * s, -x * s + y * c
        blade = np.abs(v) - .030 * np.clip((.37 - u) / .2, 0, 1)
        core = np.maximum(core, np.where((u > .17) & (u < .37), np.clip(1 - blade / (2 * px), 0, 1) * .85, 0))
        core = np.maximum(core, line(segment(u, v, .18, -.06, .18, .06), 2.2 * px, .2))
    core = np.maximum(core, np.exp(-(r / .09) ** 2) * .9)
    save("seal_core", core)


def sprites():
    x, y, r, _ = grid(256)
    save("glow", np.clip(np.exp(-(r * 2.6) ** 2) * (1 - r ** 4), 0, 1) ** 1.05)
    # Halo a noyau dur et croisillon d'objectif.
    flare = np.exp(-(r * 7) ** 2) + .55 * np.exp(-np.abs(y) * 60 - np.abs(x) * 2.4) + .3 * np.exp(-np.abs(x) * 70 - np.abs(y) * 3.4)
    save("flare", np.clip(flare * np.clip(1.15 - r, 0, 1), 0, 1))
    # Trait de lumiere : v=1 (haut de texture) = pointe. u en travers.
    u, v = x, (y + 1) / 2
    body = np.clip(1 - np.abs(v - .42) / .58, 0, 1) ** .45
    # La pointe est effilee, la queue se dissout.
    half = np.where(v > .78, .20 * np.clip((1 - v) / .22, 0, 1) ** .8, .20 * np.clip(v / .78, 0, 1) ** .35)
    core = 1 / (1 + np.exp((np.abs(u) - half) * 60))
    halo = np.exp(-(np.abs(u) * 2.9) ** 1.4) * .42
    tail = np.clip(v / .55, 0, 1) ** 1.3
    save("shard", np.clip((core * tail + halo * tail) * body * np.clip(1 - np.abs(u) ** 6, 0, 1), 0, 1))
    # Colonne : uniforme dans la longueur, pour les rayons etires.
    beam = np.exp(-(np.abs(u) * 7) ** 2) + .45 * np.exp(-(np.abs(u) * 2.6) ** 2)
    save("beam", np.clip(beam * np.clip(1 - u ** 4, 0, 1), 0, 1))
    # Fumee / poussiere lumineuse.
    rng = np.random.default_rng(3)
    noise = np.zeros((256, 256))
    for octave in range(5):
        n = 4 * 2 ** octave
        base = rng.random((n + 1, n + 1))
        t = np.linspace(0, n, 256, endpoint=False)
        i, f = t.astype(int), t - t.astype(int)
        f = f * f * (3 - 2 * f)
        top = base[i][:, i] * (1 - f) + base[i][:, i + 1] * f
        bot = base[i + 1][:, i] * (1 - f) + base[i + 1][:, i + 1] * f
        noise += (top * (1 - f[:, None]) + bot * f[:, None]) / 2 ** octave
    noise = (noise - noise.min()) / np.ptp(noise)
    save("dust", np.clip((1 - r * 1.05) * 1.6, 0, 1) ** 1.2 * np.clip(noise * 1.6 - .35, 0, 1))
    # Plume effilee pour les motes qui retombent.
    fx, fy = x * 1.0, y
    width = .30 * np.sqrt(np.clip(1 - (fy * .95) ** 2, 0, 1)) * (1 - .35 * fy)
    feather = np.clip((width - np.abs(fx - .10 * fy ** 2)) * 26, 0, 1)
    barbs = .62 + .38 * np.sin((fy * 1.4 + np.abs(fx) * 2.4) * 55)
    feather = np.maximum(feather * barbs, line(np.abs(fx - .10 * fy ** 2), .018) * (np.abs(fy) < .97))
    save("feather", feather)


def colossus():
    """Fleche colossale. Axe +Y = queue, pointe a l'origine. Hauteur totale 1 (mise a l'echelle au rendu)."""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bm = bmesh.new()
    glow = bm.verts.layers.float.new("glow")

    def lathe(profile, sides, twist=0., star=0.):
        rings = []
        for k, (h, rad, g) in enumerate(profile):
            ring = []
            for i in range(sides):
                ang = math.tau * i / sides + twist * k
                rr = rad * (1 - star * (i % 2))
                v = bm.verts.new((rr * math.cos(ang), rr * math.sin(ang), h))
                v[glow] = g
                ring.append(v)
            rings.append(ring)
        for lo, hi in zip(rings, rings[1:]):
            for i in range(sides):
                bm.faces.new((lo[i], lo[(i + 1) % sides], hi[(i + 1) % sides], hi[i]))

    # Pointe cristalline a huit aretes, puis hampe, garde, bague et queue.
    lathe([(0, .0005, 1.), (.07, .020, .95), (.18, .050, .8), (.26, .066, .72), (.30, .052, .85), (.325, .026, 1.)], 16, 0, .34)
    lathe([(.32, .020, 1.), (.45, .016, .8), (.66, .014, .7), (.86, .013, .55), (.99, .006, .3)], 12)
    for h, rad in ((.335, .060), (.365, .044), (.60, .030), (.80, .036), (.83, .026)):
        lathe([(h - .006, rad * .55, .9), (h, rad, 1.), (h + .006, rad * .55, .9)], 20)

    def plate(points, thickness, ang, g0, g1):
        """Lame plate (plume, garde) extrudee autour de l'axe."""
        c, s = math.cos(ang), math.sin(ang)
        n = len(points)
        tip = max(p[0] for p in points)
        faces = []
        for side in (-1, 1):
            ring = []
            for rad, h in points:
                off = side * thickness * (1 - .8 * rad / tip)
                v = bm.verts.new((rad * c - off * s, rad * s + off * c, h))
                v[glow] = g0 + (g1 - g0) * rad / tip
                ring.append(v)
            faces.append(ring)
        for i in range(1, n - 1):
            bm.faces.new((faces[0][0], faces[0][i + 1], faces[0][i]))
            bm.faces.new((faces[1][0], faces[1][i], faces[1][i + 1]))
        for i in range(n):
            j = (i + 1) % n
            bm.faces.new((faces[0][i], faces[0][j], faces[1][j], faces[1][i]))

    for k in range(4):
        ang = math.tau * k / 4
        # Garde en ailes : trois remiges par bras.
        for feather in range(4):
            root, length = .345 + feather * .012, .15 - feather * .022
            plate([(.015, root), (length * .55, root + .035 + feather * .012), (length, root + .10 + feather * .020),
                   (length * .62, root + .075 + feather * .014), (.018, root + .030)], .006, ang, .75, 1.)
        # Empennage.
        for feather in range(3):
            root, length = .80 + feather * .055, .085 - feather * .014
            plate([(.010, root), (length * .7, root + .050), (length, root + .115),
                   (length * .55, root + .085), (.010, root + .050)], .004, ang + math.pi / 4, .6, .95)

    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bmesh.ops.triangulate(bm, faces=bm.faces)
    flat = []
    for face in bm.faces:
        n = face.normal
        for v in face.verts:
            # Blender Z -> Minecraft Y.
            flat += [round(v.co.x, 5), round(v.co.z, 5), round(-v.co.y, 5),
                     round(n.x, 3), round(n.z, 3), round(-n.y, 3), round(v[glow], 3)]
    with open(os.path.join(MESH, "judgment_colossus.json"), "w") as f:
        json.dump({"stride": 7, "triangles": flat}, f, separators=(",", ":"))
    mesh = bpy.data.meshes.new("judgment_colossus")
    bm.to_mesh(mesh)
    bm.free()
    bpy.context.scene.collection.objects.link(bpy.data.objects.new("judgment_colossus", mesh))
    os.makedirs(os.path.join(ROOT, "blockbench/blender"), exist_ok=True)
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(ROOT, "blockbench/blender/judgment_colossus.blend"), compress=True)
    print("colossus triangles", len(flat) // 21)


# ---------------------------------------------------------------- sons
SR = 44100


def t_axis(sec):
    return np.arange(int(sec * SR)) / SR


def lowpass(sig, cutoff):
    """Passe-bas FFT doux ; cutoff constant."""
    spec = np.fft.rfft(sig)
    f = np.fft.rfftfreq(len(sig), 1 / SR)
    return np.fft.irfft(spec / (1 + (f / cutoff) ** 4), len(sig))


def bandpass(sig, lo, hi):
    return lowpass(sig, hi) - lowpass(sig, lo)


def reverb(sig, sec, mix, seed, tone=5200):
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


def write(name, sig, gain=.92, fade=.03):
    sig = sig / np.max(np.abs(sig)) * gain
    k = int(fade * SR)
    sig[-k:] *= np.linspace(1, 0, k)
    data = np.ascontiguousarray(np.tanh(sig * 1.15)[:, None].astype(np.float32))
    sound = aud.Sound.buffer(data, SR)
    sound.write(os.path.join(SND, name + ".ogg"), SR, 1, aud.FORMAT_S16, aud.CONTAINER_OGG, aud.CODEC_VORBIS, 160000)


def choir(freqs, sec, seed, bright=1.):
    rng = np.random.default_rng(seed)
    t = t_axis(sec)
    out = np.zeros_like(t)
    for f in freqs:
        for _ in range(5):
            det = f * 2 ** (rng.normal(0, 6) / 1200)
            vib = 1 + .004 * np.sin(math.tau * rng.uniform(4.4, 5.6) * t + rng.uniform(0, 6))
            ph = np.cumsum(det * vib) / SR * math.tau + rng.uniform(0, 6)
            for h in range(1, 9):
                fh = f * h
                formant = sum(math.exp(-((fh - c) / w) ** 2) * g for c, w, g in
                              ((620, 260, 1), (1050, 320, .6), (2600, 600, .22 * bright)))
                out += np.sin(ph * h) * (formant + .12) / h ** .8
    return out / np.max(np.abs(out))


def sounds():
    rng = np.random.default_rng(11)
    # 1. Ascension : sub + choeur qui gonfle + souffle montant (2,9 s).
    sec = 2.9
    t = t_axis(sec)
    env = (t / sec) ** 1.4
    sig = .55 * np.sin(math.tau * 41 * t) * np.minimum(1, t * 2) + .8 * choir([146.8, 220, 293.7, 440], sec, 1) * env
    sig += .35 * bandpass(rng.standard_normal(len(t)), 500, 5000) * env ** 2 * .6 + .16 * sweep(220, 1760, sec, 1.5) * env
    write("ascend", reverb(sig, 1.4, .34, 2), .8)
    # 2. Firmament : cloches de verre en cascade sur accord tenu (2,6 s).
    sec = 2.6
    t = t_axis(sec)
    sig = .6 * choir([293.7, 440, 587.3, 740], sec, 5, 1.6) * (.35 + .65 * t / sec)
    scale = [587.3, 740, 880, 1174.7, 1480, 1760, 2349.3, 2960]
    for i in range(46):
        start = int((i / 46) ** .75 * (sec - .35) * SR)
        f = scale[rng.integers(0, len(scale))]
        tt = t_axis(min(1.1, sec - start / SR))
        bell = sum(np.sin(math.tau * f * m * tt) * a * np.exp(-tt * d) for m, a, d in
                   ((1, 1, 5), (2.76, .5, 8), (5.4, .25, 12)))
        sig[start:start + len(tt)] += bell * (.05 + .10 * i / 46)
    sig += .5 * np.sin(math.tau * 36.7 * t) * (t / sec)
    write("firmament", reverb(sig, 1.8, .4, 6), .85)
    # 3. Silence : aspiration inversee, coupee net.
    sec = .42
    t = t_axis(sec)
    sig = bandpass(rng.standard_normal(len(t)), 250, 7000) * (t / sec) ** 3.2 + .5 * sweep(1400, 90, sec) * (t / sec) ** 2
    write("inhale", sig, .75, .004)
    # 4. Lancement : detonation seche + cri d'acier.
    sec = 1.6
    t = t_axis(sec)
    sig = 1.2 * np.sin(np.cumsum(38 + 120 * np.exp(-t * 18)) / SR * math.tau) * np.exp(-t * 3.2)
    sig += .7 * rng.standard_normal(len(t)) * np.exp(-t * 26) + .4 * sweep(5200, 700, sec, .6) * np.exp(-t * 5)
    write("release", reverb(sig, 1.5, .28, 9), .95)
    # 5. Chute d'une fleche (3 variantes) : sifflement descendant puis choc de cristal.
    for k in range(3):
        sec = 1.05
        t = t_axis(sec)
        hit = .34
        fall = np.where(t < hit, (t / hit) ** 2.2, np.exp(-(t - hit) * 30))
        whistle = np.sin(np.cumsum(np.interp(t, [0, hit, sec], [3800 + 500 * k, 1150 - 90 * k, 900])) / SR * math.tau)
        air = bandpass(rng.standard_normal(len(t)), 900, 6500)
        td = np.maximum(0, t - hit)
        on = t >= hit
        boom = np.sin(np.cumsum(np.where(on, 46 + 150 * np.exp(-td * 24), 0)) / SR * math.tau) * np.exp(-td * 8) * on
        crack = rng.standard_normal(len(t)) * np.exp(-td * 34) * on
        glass = sum(np.sin(math.tau * f * td) * np.exp(-td * 10) for f in (1870 + 160 * k, 3120, 4410 - 210 * k)) * on
        write(f"strike{k + 1}", reverb(.22 * whistle * fall + .45 * air * fall + 1.1 * boom + .55 * crack + .10 * glass, .8, .22, 20 + k), .9)
    # 6. Fleche colossale : grondement montant cale pour 0,9 s avant l'impact.
    sec = .95
    t = t_axis(sec)
    env = (t / sec) ** 2
    sig = env * (bandpass(rng.standard_normal(len(t)), 60, 2400) * 1.2 + .5 * sweep(900, 110, sec)) + .3 * choir([146.8, 155.6, 220], sec, 8) * env
    write("colossus_fall", sig, .85, .02)
    # 7. Impact final.
    sec = 4.2
    t = t_axis(sec)
    sig = 1.5 * np.sin(np.cumsum(26 + 95 * np.exp(-t * 7)) / SR * math.tau) * np.exp(-t * .95)
    sig += .9 * lowpass(rng.standard_normal(len(t)), 420) * 3 * np.exp(-t * 1.25) + .8 * rng.standard_normal(len(t)) * np.exp(-t * 14)
    for start in (.28, .55, .95, 1.4):
        td = np.maximum(0, t - start)
        sig += .35 * lowpass(rng.standard_normal(len(t)), 900) * 2 * np.exp(-td * 6) * (t > start)
    sig += .12 * choir([73.4, 110, 146.8, 220], sec, 14) * np.exp(-t * .8)
    write("colossus_impact", np.tanh(reverb(sig, 2.6, .25, 15, 2600) * 1.3), .98)
    # 8. Fermeture : accord qui se resorbe.
    sec = 2.2
    t = t_axis(sec)
    sig = choir([293.7, 440, 587.3], sec, 17, 1.3) * np.exp(-t * 1.6)
    for i, f in enumerate((2349, 1760, 1480, 1174.7, 880)):
        s = int(i * .13 * SR)
        tt = t[:len(t) - s]
        sig[s:] += .16 * np.sin(math.tau * f * tt) * np.exp(-tt * 4)
    write("closure", reverb(sig, 1.8, .45, 18), .6)


def arrow():
    """Fleche de la pluie : pointe cristalline, hampe fine, trois ailerons. Pointe a l'origine, queue en +Y,
    longueur 1. La trainee lumineuse est dessinee a part par le jeu (cylindre degrade)."""
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bm = bmesh.new()
    glow = bm.verts.layers.float.new("glow")

    def ring(h, rad, sides, g, twist=0.):
        out = []
        for i in range(sides):
            a = math.tau * i / sides + twist
            v = bm.verts.new((rad * math.cos(a), rad * math.sin(a), h))
            v[glow] = g
            out.append(v)
        return out

    def bridge(lo, hi):
        n = len(lo)
        for i in range(n):
            bm.faces.new((lo[i], lo[(i + 1) % n], hi[(i + 1) % n], hi[i]))

    tip = bm.verts.new((0, 0, 0))
    tip[glow] = 1.
    head = ring(.16, .055, 6, .95)
    neck = ring(.22, .016, 6, .9, math.pi / 6)
    for i in range(6):
        bm.faces.new((tip, head[(i + 1) % 6], head[i]))
    bridge(head, neck)
    shaft_top = ring(.92, .011, 6, .45, math.pi / 6)
    bridge(neck, shaft_top)
    cap = bm.verts.new((0, 0, .95))
    cap[glow] = .3
    for i in range(6):
        bm.faces.new((cap, shaft_top[i], shaft_top[(i + 1) % 6]))
    # Ailerons de lumiere, trois lames fines.
    for k in range(3):
        a = math.tau * k / 3
        c, s = math.cos(a), math.sin(a)
        pts = [(.012, .66, .7), (.085, .80, 1.), (.07, .95, .8), (.012, .90, .5)]
        for side in (-1, 1):
            vs = []
            for r, h, g in pts:
                off = side * .0035
                v = bm.verts.new((r * c - off * s, r * s + off * c, h))
                v[glow] = g
                vs.append(v)
            bm.faces.new(vs if side > 0 else vs[::-1])
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    bmesh.ops.triangulate(bm, faces=bm.faces)
    flat = []
    for face in bm.faces:
        n = face.normal
        for v in face.verts:
            flat += [round(v.co.x, 5), round(v.co.z, 5), round(-v.co.y, 5),
                     round(n.x, 3), round(n.z, 3), round(-n.y, 3), round(v[glow], 3)]
    with open(os.path.join(MESH, "judgment_arrow.json"), "w") as f:
        json.dump({"stride": 7, "triangles": flat}, f, separators=(",", ":"))
    mesh = bpy.data.meshes.new("judgment_arrow")
    bm.to_mesh(mesh)
    bm.free()
    bpy.context.scene.collection.objects.link(bpy.data.objects.new("judgment_arrow", mesh))
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(ROOT, "blockbench/blender/judgment_arrow.blend"), compress=True)
    print("arrow triangles", len(flat) // 21)


if __name__ == "__main__":
    # Sans argument : tous les assets. Sinon, la liste des parties a regenerer (seal sprites sounds colossus arrow).
    parts = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else ["seal", "sprites", "sounds", "colossus", "arrow"]
    for part in parts:
        globals()[part]()
