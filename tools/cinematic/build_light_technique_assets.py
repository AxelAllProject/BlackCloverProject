"""Assets des cinq techniques de lumiere de Patry (lot lumiere-refonte) : volumes, textures, sons.

Lancer depuis la racine du depot :
  /Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup \
      -P tools/cinematic/build_light_technique_assets.py [-- meshes textures sounds declare]
Sans argument : tout. Procedural et deterministe (graines fixes), aucun fichier tiers.

Sorties :
  assets/blackclover/cinematic/light/<nom>.json       maillages {stride: 7, triangles: [x,y,z,nx,ny,nz,glow]}
  assets/blackclover/textures/cinematic/light/<nom>.png  masques blancs, intensite dans l'alpha
  assets/blackclover/sounds/light/<nom>.ogg           sons mono 44,1 kHz Ogg Vorbis
  assets/blackclover/sounds.json                      cles light.<technique>.<phase> ajoutees (fusion)
  blockbench/blender/light_techniques.blend           source de tous les maillages

Conventions des maillages : axe Blender Z -> Minecraft Y, -Y -> Z. Chaque volume est normalise
(longueur ou diametre 1) ; le rendu applique l'echelle en blocs donnee dans BUDGET.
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
MESH = os.path.join(RES, "cinematic/light")
TEX = os.path.join(RES, "textures/cinematic/light")
SND = os.path.join(RES, "sounds/light")
BLEND = os.path.join(ROOT, "blockbench/blender/light_techniques.blend")
for d in (MESH, TEX, SND, os.path.dirname(BLEND)):
    os.makedirs(d, exist_ok=True)

# Instances simultanees au pire, par technique (d'apres 11-competences.md) et plafond du lot.
# Le soin n'a pas de nombre de perles fixe dans la conception : 24 est la proposition Blender.
ON_SCREEN = {
    "swords": {"swords_blade": 8, "impact_star": 8, "rubble": 24},
    "whip": {"whip_segment": 10, "whip_handle": 1, "rubble": 18},
    "flash": {"orb": 5, "flash_drop": 5, "rubble": 15},
    "shaft": {"orb": 1, "shaft_column": 1, "rubble": 30},
    "heal": {"heal_pearl": 24},
}
SCREEN_BUDGET = 4000  # triangles simultanes par lancer, au-dela on simplifie avant le VFX
MESH_BUDGET = {"swords_blade": 200, "impact_star": 48, "whip_segment": 48, "whip_handle": 120,
               "orb": 400, "flash_drop": 160, "shaft_column": 160, "heal_pearl": 20, "rubble": 24}


# ---------------------------------------------------------------- maillages
class Builder:
    def __init__(self):
        self.bm = bmesh.new()
        self.glow = self.bm.verts.layers.float.new("glow")

    def vert(self, co, g):
        v = self.bm.verts.new(co)
        v[self.glow] = g
        return v

    def ring(self, h, rad, sides, g, twist=0., sx=1., sy=1.):
        return [self.vert((rad * sx * math.cos(math.tau * i / sides + twist),
                           rad * sy * math.sin(math.tau * i / sides + twist), h), g) for i in range(sides)]

    def bridge(self, lo, hi):
        n = len(lo)
        for i in range(n):
            self.bm.faces.new((lo[i], lo[(i + 1) % n], hi[(i + 1) % n], hi[i]))

    def cone(self, apex, ring, outward=True):
        n = len(ring)
        for i in range(n):
            a, b = ring[i], ring[(i + 1) % n]
            self.bm.faces.new((apex, b, a) if outward else (apex, a, b))

    def lathe(self, profile, sides, twist=0., sx=1., sy=1.):
        """profile : [(h, rayon, glow)] ; rayon 0 = sommet ferme."""
        rings = []
        for h, rad, g in profile:
            rings.append(self.vert((0, 0, h), g) if rad == 0 else self.ring(h, rad, sides, g, twist, sx, sy))
        for lo, hi in zip(rings, rings[1:]):
            if isinstance(lo, list) and isinstance(hi, list):
                self.bridge(lo, hi)
            elif isinstance(lo, list):
                self.cone(hi, lo, False)
            elif isinstance(hi, list):
                self.cone(lo, hi, True)

    def bar(self, center, half, g_core, g_edge, taper=1.):
        """Barre de garde le long de X : pleine au centre, section reduite de taper aux deux bouts."""
        cx, cy, cz = center
        hx, hy, hz = half
        rings = []
        for x, k, g in ((-hx, taper, g_edge), (0., 1., g_core), (hx, taper, g_edge)):
            rings.append([self.vert((cx + x, cy + sy * hy * k, cz + sz * hz * k), g)
                          for sy, sz in ((-1, -1), (1, -1), (1, 1), (-1, 1))])
        for lo, hi in zip(rings, rings[1:]):
            self.bridge(lo, hi)
        self.bm.faces.new(rings[0][::-1])
        self.bm.faces.new(rings[-1])

    def icosphere(self, radius, subdiv, g):
        res = bmesh.ops.create_icosphere(self.bm, subdivisions=subdiv, radius=radius)
        for v in res["verts"]:
            v[self.glow] = g
        return res["verts"]

    def finish(self, name, jitter=None):
        bm = self.bm
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
        bmesh.ops.triangulate(bm, faces=bm.faces)
        flat = []
        for face in bm.faces:
            n = face.normal
            for v in face.verts:
                flat += [round(v.co.x, 5), round(v.co.z, 5), round(-v.co.y, 5),
                         round(n.x, 3), round(n.z, 3), round(-n.y, 3), round(v[self.glow], 3)]
        with open(os.path.join(MESH, name + ".json"), "w") as f:
            json.dump({"stride": 7, "triangles": flat}, f, separators=(",", ":"))
        mesh = bpy.data.meshes.new("light_" + name)
        bm.to_mesh(mesh)
        bm.free()
        obj = bpy.data.objects.new("light_" + name, mesh)
        bpy.context.scene.collection.objects.link(obj)
        tris = len(flat) // 21
        assert tris <= MESH_BUDGET[name], f"{name}: {tris} triangles > budget {MESH_BUDGET[name]}"
        return tris


def swords_blade():
    """Lame 丰 : pointe a l'origine, poignee en +Y, longueur 1 (2 blocs en jeu). Lame a section losange,
    trois gardes horizontales de largeur decroissante vers la pointe."""
    b = Builder()
    # Section losange : 4 cotes, aplatie (sy) pour lire une lame et non une aiguille.
    b.lathe([(0, 0, 1.), (.10, .030, 1.), (.30, .050, .95), (.56, .052, .9), (.86, .040, .8),
             (.88, .028, .7), (.97, .026, .6), (1., 0, .5)], 4, 0., 1., .45)
    for h, half_width in ((.58, .20), (.68, .15), (.78, .10)):
        b.bar((0, 0, h), (half_width, .018, .022), 1., .85, .55)
    return b.finish("swords_blade")


def impact_star():
    """Etoile a quatre branches, volume fixe au point d'impact : 4 pointes dans le plan XZ (Blender XY),
    2 pointes courtes sur la normale. Diametre 1. +Y Minecraft = normale de la surface."""
    b = Builder()
    center = b.vert((0, 0, 0), 1.)
    spikes = [((1, 0, 0), .5), ((-1, 0, 0), .5), ((0, 1, 0), .5), ((0, -1, 0), .5), ((0, 0, 1), .22), ((0, 0, -1), .12)]
    for (dx, dy, dz), length in spikes:
        tip = b.vert((dx * length, dy * length, dz * length), 1.)
        # Base carree de la pointe, perpendiculaire a la direction.
        axis = np.array((dx, dy, dz), float)
        ref = np.array((0, 0, 1.)) if abs(dz) < .5 else np.array((1., 0, 0))
        u = np.cross(axis, ref)
        u /= np.linalg.norm(u)
        w = np.cross(axis, u)
        base = [b.vert(tuple(axis * .04 + (u * math.cos(a) + w * math.sin(a)) * .05), .8)
                for a in (0, math.pi / 2, math.pi, 3 * math.pi / 2)]
        b.cone(tip, base, False)
        for i in range(4):
            b.bm.faces.new((center, base[i], base[(i + 1) % 4]))
    return b.finish("impact_star")


def whip_segment():
    """Troncon de ligne du fouet : de y=0 a y=1, diametre 1 (le rendu met 0,15-0,25 bloc en travers et
    la longueur du segment, 1,5 bloc). Coeur plein a 6 cotes + gaine de halo a faible glow."""
    b = Builder()
    core = [(0., .30, 1.), (.5, .32, 1.), (1., .30, 1.)]
    halo = [(0., .50, .35), (.5, .52, .35), (1., .50, .35)]
    for profile, twist in ((core, 0.), (halo, math.pi / 6)):
        rings = [b.ring(h, r, 6, g, twist) for h, r, g in profile]
        for lo, hi in zip(rings, rings[1:]):
            b.bridge(lo, hi)
    return b.finish("whip_segment")


def whip_handle():
    """Manche de lumiere qui nait dans le poing : tige de 1 (1,5 bloc), bout arrondi, renflement de prise."""
    b = Builder()
    b.lathe([(0, 0, .7), (.02, .035, .8), (.08, .055, .9), (.22, .060, .95), (.30, .045, 1.),
             (.70, .030, 1.), (.96, .020, 1.), (1., 0, 1.)], 8)
    return b.finish("whip_handle")


def orb():
    """Orbe partagee : orbes de l'eclair (0,5 bloc) et sphere tenue du rayon (0,9 bloc). Diametre 1.
    Coeur dense (glow 1) et coque de halo (glow 0,3) legerement facettee."""
    b = Builder()
    b.icosphere(.34, 2, 1.)
    b.icosphere(.50, 1, .3)
    return b.finish("orb")


def flash_drop():
    """Goutte de l'eclair : la partie ronde a l'origine, la pointe vers +Y (la visee), longueur 1."""
    b = Builder()
    prof = []
    for k in range(9):
        t = k / 8
        # Demi-sphere arriere, puis effilement en pointe.
        if t <= .35:
            a = t / .35 * math.pi / 2
            prof.append((.25 - .25 * math.cos(a), .25 * math.sin(a), 1.))
        else:
            s = (t - .35) / .65
            prof.append((.25 + .75 * s, .25 * (1 - s) ** 1.6, 1. - .3 * s))
    prof[0] = (0., 0, 1.)
    prof[-1] = (1., 0, .7)
    b.lathe(prof, 10)
    return b.finish("flash_drop")


def shaft_column():
    """Colonne du chatiment divin : y=0 a y=1, diametre total 1 (2,6 blocs en jeu, longueur 44).
    Trois coques : filament blanc (glow 1), corps (0,7) et halo (0,25). Ouvertes aux extremites :
    le rendu pose l'orbe a la base et l'etoile au point d'impact."""
    b = Builder()
    for rad, g, sides, twist in ((.12, 1., 8, 0.), (.30, .7, 12, math.pi / 12), (.50, .25, 12, 0.)):
        rings = [b.ring(h, rad, sides, g, twist) for h in (0., 1.)]
        b.bridge(rings[0], rings[1])
    return b.finish("shaft_column")


def heal_pearl():
    """Perle du soin, instanciee en essaim (24 au plus) : icosaedre, diametre 1 (0,12 bloc en jeu)."""
    b = Builder()
    b.icosphere(.5, 0, 1.)
    return b.finish("heal_pearl")


def rubble():
    """Eclat de gravat (glow 0 : couleur poussiere #9C8B74 par le code). Polyedre irregulier, diametre ~1.
    Le rendu varie rotation et echelle par graine serveur."""
    b = Builder()
    rng = np.random.default_rng(42)
    pts = []
    for i in range(8):
        z = 1 - 2 * (i + .5) / 8
        r = math.sqrt(1 - z * z)
        a = i * 2.39996
        k = rng.uniform(.75, 1.)
        pts.append((r * math.cos(a) * .5 * k, r * math.sin(a) * .5 * k, z * .38 * k))
    verts = [b.vert(p, 0.) for p in pts]
    bmesh.ops.convex_hull(b.bm, input=verts)
    # convex_hull peut laisser des sommets interieurs isoles : on les retire.
    loose = [v for v in b.bm.verts if not v.link_faces]
    bmesh.ops.delete(b.bm, geom=loose, context="VERTS")
    return b.finish("rubble")


MESHES = [swords_blade, impact_star, whip_segment, whip_handle, orb, flash_drop, shaft_column, heal_pearl, rubble]


def meshes():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    counts = {fn.__name__: fn() for fn in MESHES}
    bpy.context.preferences.filepaths.save_version = 0  # pas de .blend1 a chaque regeneration
    bpy.ops.wm.save_as_mainfile(filepath=BLEND, compress=True)
    for name, tris in counts.items():
        print(f"mesh {name}: {tris} triangles")
    worst = 0
    for tech, inst in ON_SCREEN.items():
        total = sum(counts[m] * n for m, n in inst.items())
        worst = max(worst, total)
        print(f"screen {tech}: {total} triangles")
        assert total <= SCREEN_BUDGET, f"{tech}: {total} > {SCREEN_BUDGET}"
    print(f"screen worst: {worst} triangles (budget {SCREEN_BUDGET})")
    return counts


# ---------------------------------------------------------------- textures
def save(name, value):
    """Masque lumineux : blanc, l'intensite est dans l'alpha. Carre, puissance de deux."""
    size = value.shape[0]
    assert size & (size - 1) == 0 and size <= 256
    rgba = np.ones((size, size, 4), np.float32)
    rgba[..., 3] = np.clip(value, 0, 1)
    img = bpy.data.images.new("light_" + name, size, size, alpha=True)
    img.colorspace_settings.name = "sRGB"
    img.alpha_mode = "STRAIGHT"
    img.pixels.foreach_set(rgba.ravel())
    img.filepath_raw = os.path.join(TEX, name + ".png")
    img.file_format = "PNG"
    img.save()
    print(f"texture {name}: {size}x{size}")


def grid(size):
    a = (np.arange(size) + .5) / size * 2 - 1
    x, y = np.meshgrid(a, a)
    return x, y, np.hypot(x, y), np.arctan2(y, x)


def value_noise(size, seed, octaves=5):
    rng = np.random.default_rng(seed)
    out = np.zeros((size, size))
    for octave in range(octaves):
        n = 4 * 2 ** octave
        base = rng.random((n + 1, n + 1))
        t = np.linspace(0, n, size, endpoint=False)
        i, f = t.astype(int), t - t.astype(int)
        f = f * f * (3 - 2 * f)
        top = base[i][:, i] * (1 - f) + base[i][:, i + 1] * f
        bot = base[i + 1][:, i] * (1 - f) + base[i + 1][:, i + 1] * f
        out += (top * (1 - f[:, None]) + bot * f[:, None]) / 2 ** octave
    return (out - out.min()) / np.ptp(out)


def textures():
    x, y, r, a = grid(256)
    # Onde au sol (RING du rayon et du fouet) : anneau net, bord interieur doux, couche posee a plat.
    ring = np.exp(-((r - .82) / .05) ** 2) + .35 * np.exp(-((r - .70) / .14) ** 2) * (r < .82)
    ring *= .75 + .25 * np.cos(a * 24) ** 2
    save("ring", np.clip(ring * (r < 1), 0, 1))
    # Sillon brule le long de la tranchee du rayon (decal au sol, u en travers, v en longueur, tuilable en v).
    n = value_noise(256, 5)
    n = (n + np.roll(n[::-1], 0, axis=0)) / 2  # symetrie en v pour la tuile
    scorch = np.clip(1 - np.abs(x) ** 1.6, 0, 1) * (.55 + .45 * n)
    save("scorch", np.clip(scorch, 0, 1))
    # Eventail de poussiere des entailles du fouet : origine en bas au centre, ouverture de 70 degres.
    fy = (y + 1) / 2
    ang = np.arctan2(x, fy + 1e-6)
    fan = np.clip(1 - np.abs(ang) / math.radians(35), 0, 1) ** .7 * np.clip(fy, 0, 1) ** .6 * np.clip(1 - fy, 0, 1) ** .4
    save("fan", np.clip(fan * (.35 + .9 * value_noise(256, 9)), 0, 1))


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


def reverb(sig, sec, mix, seed, tone=5200):
    rng = np.random.default_rng(seed)
    n = int(sec * SR)
    ir = lowpass(rng.standard_normal(n) * np.exp(-np.arange(n) / SR * 6.2 / sec), tone)
    ir /= np.sqrt((ir ** 2).sum())
    size = len(sig) + n
    wet = np.fft.irfft(np.fft.rfft(sig, size) * np.fft.rfft(ir, size), size)
    dry = np.zeros(size)
    dry[:len(sig)] = sig
    return dry * (1 - mix) + wet * mix


def sweep(f0, f1, sec, curve=1.):
    t = t_axis(sec)
    return np.sin(np.cumsum(f0 * (f1 / f0) ** ((t / sec) ** curve)) / SR * math.tau)


def bell(freqs, sec, decay):
    t = t_axis(sec)
    return sum(np.sin(math.tau * f * m * t) * amp * np.exp(-t * decay * d)
               for f in freqs for m, amp, d in ((1, 1, 1), (2.76, .45, 1.6), (5.4, .2, 2.4)))


def write(name, sig, gain=.9, fade=.02):
    sig = sig / np.max(np.abs(sig)) * gain
    k = max(1, int(fade * SR))
    sig[-k:] *= np.linspace(1, 0, k)
    data = np.ascontiguousarray(np.tanh(sig * 1.15)[:, None].astype(np.float32))
    aud.Sound.buffer(data, SR).write(os.path.join(SND, name + ".ogg"), SR, 1, aud.FORMAT_S16,
                                     aud.CONTAINER_OGG, aud.CODEC_VORBIS, 128000)
    print(f"sound {name}: {len(sig) / SR:.2f} s")


# (cle sounds.json, fichier, distance d'attenuation) ; durees d'apres 05-references.md, section Son.
SOUNDS = [
    ("light.swords.arm", "swords_arm", 32), ("light.swords.fire", "swords_fire", 48),
    ("light.swords.impact", "swords_impact", 48),
    ("light.whip.arm", "whip_arm", 32), ("light.whip.crack", "whip_crack", 48),
    ("light.whip.collapse", "whip_collapse", 64),
    ("light.flash.charge", "flash_charge", 48), ("light.flash.beam", "flash_beam", 64),
    ("light.shaft.charge", "shaft_charge", 48), ("light.shaft.release", "shaft_release", 64),
    ("light.shaft.impact", "shaft_impact", 96),
    ("light.heal.chime", "heal_chime", 24),
]


def sounds():
    rng = np.random.default_rng(23)
    # Epees : tintement cristallin court (0,3 s), sifflement aigu (0,2 s), claquement cristallin + eboulis.
    write("swords_arm", reverb(bell((1568, 2093, 2637), .3, 9) * (1 - np.exp(-t_axis(.3) * 300)), .5, .3, 1), .7)
    sec = .22
    t = t_axis(sec)
    write("swords_fire", .6 * sweep(5200, 2100, sec, .7) * np.exp(-t * 9) +
          .8 * bandpass(rng.standard_normal(len(t)), 2500, 9000) * np.sin(math.pi * t / sec), .8, .01)
    sec = .7
    t = t_axis(sec)
    crack = rng.standard_normal(len(t)) * np.exp(-t * 60)
    glass = bell((2349, 3520), sec, 7)
    rubble_noise = lowpass(rng.standard_normal(len(t)), 700) * 3 * np.exp(-np.maximum(0, t - .05) * 7) * (t > .05)
    write("swords_impact", reverb(.8 * crack + .25 * glass + .9 * rubble_noise, .6, .2, 2), .9)
    # Fouet : bourdonnement bref (0,3 s), claquement sec (< 0,1 s), raclement de roche (0,5 s).
    sec = .3
    t = t_axis(sec)
    hum = sum(np.sin(math.tau * f * t) / k for k, f in enumerate((220, 440, 660, 880), 1))
    write("whip_arm", hum * np.sin(math.pi * t / sec) ** .5 * (1 + .3 * np.sin(math.tau * 31 * t)), .65)
    sec = .09
    t = t_axis(sec)
    snap = rng.standard_normal(len(t)) * np.exp(-t * 90) + .6 * sweep(3200, 600, sec) * np.exp(-t * 50)
    write("whip_crack", reverb(snap, .35, .18, 3), .95, .005)
    sec = .55
    t = t_axis(sec)
    grind = bandpass(rng.standard_normal(len(t)), 120, 1800) * (1 + .8 * np.sign(np.sin(math.tau * 23 * t)))
    write("whip_collapse", reverb(grind * np.exp(-t * 3.2) + .7 * np.sin(math.tau * 52 * t) * np.exp(-t * 6),
                                  .7, .25, 4, 2400), .9)
    # Eclair : montee tonale (0,5 s), souffle large (0,3 s).
    sec = .5
    t = t_axis(sec)
    write("flash_charge", reverb(.7 * sweep(330, 1320, sec, 1.4) * (t / sec) +
                                 .3 * bell((1760,), sec, 2) * (t / sec) ** 2, .5, .3, 5), .7)
    sec = .3
    t = t_axis(sec)
    write("flash_beam", .9 * bandpass(rng.standard_normal(len(t)), 300, 6000) * np.exp(-t * 7) * (1 - np.exp(-t * 400)) +
          .5 * sweep(1800, 400, sec) * np.exp(-t * 9), .85)
    # Rayon : montee longue (1,4 s, bouclable a la charge), lacher (0,5 s grondement), impact (1 s, eboulis longs).
    sec = 1.4
    t = t_axis(sec)
    rise = .6 * sweep(110, 880, sec, 1.6) * (t / sec) + .4 * np.sin(math.tau * 55 * t) + \
        .3 * bandpass(rng.standard_normal(len(t)), 400, 4000) * (t / sec) ** 2
    write("shaft_charge", reverb(rise * np.minimum(1, t * 8), .6, .25, 6), .75, .05)
    sec = .55
    t = t_axis(sec)
    write("shaft_release", reverb(1.2 * np.sin(np.cumsum(40 + 110 * np.exp(-t * 14)) / SR * math.tau) * np.exp(-t * 4) +
                                  .6 * rng.standard_normal(len(t)) * np.exp(-t * 30) +
                                  .4 * sweep(4800, 900, sec, .6) * np.exp(-t * 6), .9, .25, 7), .95)
    sec = 1.1
    t = t_axis(sec)
    boom = 1.4 * np.sin(np.cumsum(30 + 90 * np.exp(-t * 8)) / SR * math.tau) * np.exp(-t * 2.2)
    debris = lowpass(rng.standard_normal(len(t)), 600) * 3 * np.exp(-t * 2.8)
    for start in (.18, .36, .6):
        td = np.maximum(0, t - start)
        debris += lowpass(rng.standard_normal(len(t)), 1000) * 1.5 * np.exp(-td * 9) * (t > start)
    write("shaft_impact", np.tanh(reverb(boom + .8 * debris + .7 * rng.standard_normal(len(t)) * np.exp(-t * 20),
                                         1.2, .25, 8, 2600) * 1.3), .98)
    # Soin : carillon doux (pentatonique, sans attaque seche).
    sec = 1.6
    t = t_axis(sec)
    sig = np.zeros_like(t)
    for i, f in enumerate((880, 1046.5, 1318.5, 1568, 1760)):
        s = int(i * .09 * SR)
        sig[s:] += bell((f,), sec - s / SR, 2.2) * (1 - np.exp(-t[:len(t) - s] * 60)) * (.8 - .1 * i)
    write("heal_chime", reverb(sig, 1.4, .45, 9), .55)


def declare():
    """Fusionne les cles light.* dans sounds.json sans toucher aux cles existantes."""
    path = os.path.join(RES, "sounds.json")
    data = {}
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
    for key, file, distance in SOUNDS:
        assert os.path.exists(os.path.join(SND, file + ".ogg")), f"son manquant : {file}"
        data[key] = {"subtitle": "subtitles.blackclover." + key,
                     "sounds": [{"name": "blackclover:light/" + file, "attenuation_distance": distance}]}
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
    print(f"sounds.json: {len(SOUNDS)} cles light.* declarees")


if __name__ == "__main__":
    parts = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else ["meshes", "textures", "sounds", "declare"]
    for part in parts:
        globals()[part]()
