"""Sons de Lucifero : l'ultime Gravite du Roi demon et les six sorts de gravite.

Lancer depuis la racine :
  /Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P tools/cinematic/build_devil_king_assets.py [-- ultimate spells]
Tout est procedural et deterministe (numpy + module aud de Blender pour l'Ogg Vorbis) : aucun fichier tiers.
Les maillages de l'ultime (singularite, disque, pans de terrain) sont construits par le client a partir de la
timeline et des vrais blocs arraches : ils n'ont pas de fichier.

Sorties :
- sounds/devil_king/<rise|finger|singularity|tear|silence|collapse|impact|aftermath>.ogg, cales sur
  DevilKingTimeline (0, 30, 50, 80, 140, 160, 162, 200) ;
- sounds/gravity/<finger|crush|singularity|implode|reversal_lift|reversal_slam|ring|fist|fist_impact|charge|
  aura|entrance|descend>.ogg ; aura boucle sans couture.
A remplacer par des enregistrements sous les memes noms si on en trouve.
"""
import math
import os
import sys

import numpy as np

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES = os.path.join(ROOT, "src/main/resources/assets/blackclover/sounds")
ULT = os.path.join(RES, "devil_king")
SPELL = os.path.join(RES, "gravity")
for d in (ULT, SPELL):
    os.makedirs(d, exist_ok=True)

SR = 44100


# ---------------------------------------------------------------- outils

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


def noise(rng, n):
    return rng.standard_normal(n)


def place(dst, src, at):
    """Ajoute src dans dst a partir de l'echantillon at (tronque)."""
    at = int(at)
    if at >= len(dst):
        return
    end = min(len(dst), at + len(src))
    dst[at:end] += src[:end - at]


def choir(t, root, rng, vowel=(600, 1040, 2250), voices=5, spread=9):
    """Choeur grave a formants : dents de scie desaccordees filtrees par trois resonances."""
    sig = np.zeros(len(t))
    for i in range(voices):
        det = root * 2 ** (rng.normal(0, spread) / 1200)
        vib = 1 + .004 * np.sin(math.tau * (4.6 + rng.uniform(-.4, .4)) * t + rng.uniform(0, 6))
        phase = np.cumsum(det * vib) / SR
        sig += 2 * (phase % 1) - 1
    out = np.zeros(len(t))
    for f, a in zip(vowel, (1, .55, .25)):
        out += bandpass(sig, f * .82, f * 1.18) * a
    return out


def rocks(rng, sec, density, lo=500, hi=6000, size=(400, 2600)):
    """Craquements de roche et eclats : rafales de bruit courtes, aleatoires."""
    n = int(sec * SR)
    sig = np.zeros(n)
    for _ in range(int(density * sec)):
        length = int(rng.uniform(*size))
        burst = noise(rng, length) * np.exp(-np.arange(length) / (length / 5))
        place(sig, burst * rng.uniform(.2, 1), rng.uniform(0, n - 1))
    return bandpass(sig, lo, hi)


def boom(sec, f0=70, f1=20, decay=1.2, curve=.35):
    t = t_axis(sec)
    return sweep(f0, f1, sec, curve) * env(t, .006, decay)


def write(folder, name, sig, gain=.92, fade=.05, loop=False):
    import aud
    sig = np.asarray(sig, dtype=np.float64)
    sig = sig / (np.max(np.abs(sig)) + 1e-9) * gain
    if not loop:
        k = int(fade * SR)
        sig[-k:] *= np.linspace(1, 0, k)
    data = np.ascontiguousarray(np.tanh(sig * 1.15)[:, None].astype(np.float32))
    sound = aud.Sound.buffer(data, SR)
    sound.write(os.path.join(folder, name + ".ogg"), SR, 1, aud.FORMAT_S16, aud.CONTAINER_OGG, aud.CODEC_VORBIS, 160000)
    print("son", os.path.basename(folder) + "/" + name, round(len(sig) / SR, 2), "s")


def looped(sig, overlap):
    """Rend un son bouclable : la fin est fondue dans le debut."""
    k = int(overlap * SR)
    head, body, tail = sig[:k], sig[k:-k], sig[-k:]
    ramp = np.linspace(0, 1, k)
    return np.concatenate([tail * (1 - ramp) + head * ramp, body])


# ---------------------------------------------------------------- ultime

def ultimate():
    rng = np.random.default_rng(666)

    # 0. Montee : sub qui gonfle, choeur grave, vent, six battements d'ailes un a un (4,8 s).
    sec = 4.8
    t = t_axis(sec)
    sub = sweep(26, 41, sec, .7) * np.minimum(1, t / 1.5)
    voices = choir(t, 55, rng, (420, 820, 2400)) * np.minimum(1, t / 2.2) * .8
    wind = bandpass(noise(rng, len(t)), 180, 1400) * (.25 + .35 * np.minimum(1, t / 3)) * (1 + .4 * np.sin(math.tau * .7 * t))
    wings = np.zeros(len(t))
    for i in range(6):
        w = t_axis(.5)
        flap = bandpass(noise(rng, len(w)), 90, 900) * np.sin(math.pi * np.minimum(1, w / .5)) ** 2
        flap += sweep(110, 50, .5, .6) * env(w, .03, .15) * .7
        place(wings, flap * (.6 + .08 * i), (.25 + i * .32) * SR)
    sig = sub * 1.2 + voices + wind + wings
    write(ULT, "rise", reverb(sig * np.minimum(1, (sec - t) / 1.), 2.8, .4, 1))

    # 30. Index leve : tout se tait ; un claquement sec, un tintement glace, puis la pression tombe (3 s).
    sec = 3.
    t = t_axis(sec)
    tick = bandpass(noise(rng, len(t)), 1500, 7000) * env(t, .0005, .012) * 1.2
    glass = sum(np.sin(math.tau * f * t + rng.uniform(0, 6)) * a for f, a in ((1975, 1), (2963, .55), (4410, .3), (6020, .15)))
    glass *= env(t, .002, .9) * .45
    press = np.zeros(len(t))
    w = t_axis(2.2)
    thud = sweep(64, 22, 2.2, .3) * env(w, .01, .8) * 1.5 + lowpass(noise(rng, len(w)), 140) * env(w, .02, .6)
    place(press, thud, .38 * SR)
    write(ULT, "finger", reverb(tick + glass + press, 2.6, .45, 2, 6500))

    # 50. Singularite : aspiration a l'envers, puis pulsations graves de plus en plus rapprochees (4,8 s).
    sec = 4.8
    t = t_axis(sec)
    suck = bandpass(noise(rng, len(t)), 300, 4000) * np.where(t < .7, (t / .7) ** 3, np.exp(-(t - .7) / .08))
    pulses = np.zeros(len(t))
    at, gap = .7, .62
    while at < sec - .2:
        w = t_axis(.7)
        p = sweep(58, 30, .7, .4) * env(w, .01, .22) + lowpass(noise(rng, len(w)), 220) * env(w, .005, .1) * .5
        place(pulses, p * (.55 + .45 * at / sec), at * SR)
        at += gap
        gap = max(.12, gap * .86)
    hum = (np.sin(math.tau * 36 * t) + .5 * np.sin(math.tau * 72.4 * t)) * np.minimum(1, np.maximum(0, t - .7) / 2) * .5
    whine = sweep(180, 900, sec, 1.6) * np.minimum(1, t / sec) ** 2 * .12
    write(ULT, "singularity", reverb(suck * 1.2 + pulses * 1.3 + hum + whine, 2.4, .4, 3))

    # 80. Arrachement : le sol craque et se dechire, roche qui gronde et monte (4 s).
    sec = 4.
    t = t_axis(sec)
    crack = rocks(rng, sec, 70, 400, 7000) * (.5 + .5 * np.minimum(1, t / 1.5))
    grind = bandpass(noise(rng, len(t)), 60, 420) * (1 + .6 * np.sin(math.tau * 7 * t) * np.sin(math.tau * 1.3 * t)) * .9
    rise = sweep(40, 75, sec, .8) * .7 * np.minimum(1, t / .6)
    snaps = np.zeros(len(t))
    for i in range(9):
        w = t_axis(.8)
        place(snaps, boom(.8, 120, 40, .2) + bandpass(noise(rng, len(w)), 800, 5000) * env(w, .001, .05), rng.uniform(0, sec - .8) * SR)
    write(ULT, "tear", reverb(crack + grind + rise + snaps * .8, 2.4, .35, 4))

    # 140. Tension : la sphere avale tout, sifflement qui s'eteint, coeur qui bat dans le vide (2,4 s).
    sec = 2.4
    t = t_axis(sec)
    inhale = bandpass(noise(rng, len(t)), 600, 9000) * np.exp(-t / .35) * .8
    tone = sweep(1400, 380, sec, .5) * np.exp(-t / .6) * .25
    heart = np.zeros(len(t))
    for at in (.75, 1.05, 1.75, 2.05):
        w = t_axis(.35)
        place(heart, np.sin(math.tau * 42 * w) * env(w, .004, .07), at * SR)
    write(ULT, "silence", reverb(inhale + tone + heart * .9, 2.6, .5, 5, 3000), gain=.7)

    # 160. Chute : rugissement bref qui tombe vers le sol, de plus en plus grave et fort, coupe net par l'impact (0,5 s).
    sec = .5
    t = t_axis(sec)
    roar = bandpass(noise(rng, len(t)), 90, 2600) * (t / sec) ** 1.6
    drop = sweep(260, 40, sec, .8) * (t / sec) ** 1.2 * .9
    sub = np.sin(math.tau * 30 * t) * (t / sec) ** 3
    write(ULT, "collapse", (roar + drop + sub) * np.where(t > sec - .03, (sec - t) / .03, 1), fade=.01)

    # 162. Impact : detonation enorme, sub qui plonge, craquement de la croute, pluie de debris (7 s).
    sec = 7.
    t = t_axis(sec)
    blast = bandpass(noise(rng, len(t)), 40, 9000) * env(t, .002, .18) * 1.6
    sub = boom(sec, 62, 16, 2.2, .3) * 2.2
    body = lowpass(noise(rng, len(t)), 110) * env(t, .05, 2.4) * 1.3
    crust = rocks(rng, 2.5, 120, 300, 8000)
    debris = rocks(rng, sec, 34, 900, 7000, (200, 900)) * np.clip((t - .8) / 1.5, 0, 1) * np.exp(-np.maximum(0, t - 2.5) / 2)
    sig = blast + sub + body + debris * .7
    place(sig, crust * env(t_axis(2.5), .05, .9), .1 * SR)
    write(ULT, "impact", reverb(sig, 4.5, .4, 7, 3800))

    # 200. Bilan : vent sur le cratere, grondements lointains, choeur sombre qui s'eteint (5,5 s).
    sec = 5.5
    t = t_axis(sec)
    wind = bandpass(noise(rng, len(t)), 150, 1100) * (.5 + .3 * np.sin(math.tau * .35 * t)) * .7
    rumble = np.zeros(len(t))
    for at in (.4, 1.9, 3.3):
        w = t_axis(1.8)
        place(rumble, lowpass(noise(rng, len(w)), 90) * env(w, .2, .6) + boom(1.8, 50, 24, .7) * .6, at * SR)
    voices = choir(t, 49, rng, (380, 760, 2300), 6) * env(t, 1.2, 2.2) * .7
    pebbles = rocks(rng, sec, 14, 1500, 7000, (150, 500)) * np.exp(-t / 2.5) * .5
    write(ULT, "aftermath", reverb((wind + rumble + voices + pebbles) * np.minimum(1, (sec - t) / 1.5), 3.2, .45, 8))


# ---------------------------------------------------------------- sorts

def spells():
    rng = np.random.default_rng(1666)

    # Index du Roi : la cible est plaquee, coup sourd et compression (1,4 s).
    sec = 1.4
    t = t_axis(sec)
    sig = boom(sec, 90, 26, .35) * 1.4 + lowpass(noise(rng, len(t)), 300) * env(t, .003, .15)
    sig += bandpass(noise(rng, len(t)), 2000, 6000) * env(t, .0005, .01) * .8
    write(SPELL, "finger", reverb(sig, 1.4, .3, 11))

    # Pression du Roi demon : pression lourde et tenue, sol qui geint (3,2 s).
    sec = 3.2
    t = t_axis(sec)
    sig = lowpass(noise(rng, len(t)), 160) * (1 + .5 * np.sin(math.tau * 3 * t)) * env(t, .05, 2.)
    sig += boom(sec, 70, 30, .5) * 1.2 + rocks(rng, sec, 25, 300, 4000) * .5 * env(t, .3, 1.5)
    sig += np.sin(math.tau * 38 * t) * env(t, .2, 1.8) * .6
    write(SPELL, "crush", reverb(sig, 2., .35, 12))

    # Singularite : tourbillon qui file, souffle tournant (2 s).
    sec = 2.
    t = t_axis(sec)
    swirl = bandpass(noise(rng, len(t)), 200, 3000) * (1 + .7 * np.sin(math.tau * (6 + 8 * t) * t)) * env(t, .08, .8)
    sig = swirl + sweep(70, 110, sec, .5) * env(t, .05, .9) * .8
    write(SPELL, "singularity", reverb(sig, 1.3, .3, 13))

    # Implosion : aspiration puis claquement grave (1,6 s).
    sec = 1.6
    t = t_axis(sec)
    suck = bandpass(noise(rng, len(t)), 400, 5000) * np.where(t < .35, (t / .35) ** 3, 0)
    pop = np.zeros(len(t))
    place(pop, boom(1.2, 80, 22, .4) * 1.5 + lowpass(noise(rng, int(1.2 * SR)), 200) * env(t_axis(1.2), .002, .2), .35 * SR)
    write(SPELL, "implode", reverb(suck + pop, 1.6, .35, 14))

    # Renversement, montee : terre qui s'arrache et flotte, eclats suspendus (2,4 s).
    sec = 2.4
    t = t_axis(sec)
    sig = rocks(rng, sec, 50, 400, 6000) * (1 - .5 * t / sec) + sweep(40, 90, sec, .7) * .6 * np.minimum(1, t / .5)
    sig += sum(np.sin(math.tau * f * t + rng.uniform(0, 6)) for f in (880, 1320, 1760)) * env(t, .4, 1.4) * .06
    write(SPELL, "reversal_lift", reverb(sig, 2.2, .4, 15))

    # Renversement, chute : tout retombe, fracas (2 s).
    sec = 2.
    t = t_axis(sec)
    sig = boom(sec, 75, 20, .6) * 1.6
    sig = sig +np.concatenate([rocks(rng, 1.2, 120, 300, 8000), np.zeros(len(t) - int(1.2 * SR))]) * 1.1
    sig += lowpass(noise(rng, len(t)), 120) * env(t, .01, .6)
    write(SPELL, "reversal_slam", reverb(sig, 2., .35, 16))

    # Anneau de gravite : bourdonnement tournant, metal et effet Doppler (2,2 s).
    sec = 2.2
    t = t_axis(sec)
    wob = 1 + .03 * np.sin(math.tau * 5 * t)
    sig = sum(np.sin(np.cumsum(np.full(len(t), f) * wob) / SR * math.tau) * a for f, a in ((110, 1), (221, .5), (443, .25), (887, .12)))
    sig *= (1 + .5 * np.sin(math.tau * 5 * t)) * env(t, .15, 1.2)
    sig += bandpass(noise(rng, len(t)), 500, 2500) * (1 + np.sin(math.tau * 5 * t)) * .15 * env(t, .1, 1.)
    write(SPELL, "ring", reverb(sig, 1.6, .4, 17, 6000))

    # Poing, depart : attraction puis fouet d'air (0,8 s).
    sec = .8
    t = t_axis(sec)
    sig = bandpass(noise(rng, len(t)), 300, 5000) * np.sin(math.pi * t / sec) ** 3 + sweep(200, 80, sec) * env(t, .3, .1) * .5
    write(SPELL, "fist", reverb(sig, .8, .25, 18))

    # Poing, impact : coup massif, os et roche (1,4 s).
    sec = 1.4
    t = t_axis(sec)
    sig = boom(sec, 110, 30, .3) * 1.5 + bandpass(noise(rng, len(t)), 800, 8000) * env(t, .0008, .03) * 1.4
    sig += lowpass(noise(rng, len(t)), 250) * env(t, .002, .25)
    write(SPELL, "fist_impact", reverb(sig, 1.4, .3, 19))

    # Charge : grondement qui monte, sifflement qui se resserre (2,2 s).
    sec = 2.2
    t = t_axis(sec)
    sig = sweep(35, 70, sec, 1.) * np.minimum(1, t / .8) + sweep(300, 1500, sec, 1.5) * (t / sec) ** 2 * .18
    sig += bandpass(noise(rng, len(t)), 200, 1500) * (t / sec) * .4
    write(SPELL, "charge", reverb(sig, 1.5, .3, 20))

    # Aura : grondement grave en boucle, respiration lente (4 s, bouclable).
    sec = 4.6
    t = t_axis(sec)
    sig = np.sin(math.tau * 41 * t) * (1 + .3 * np.sin(math.tau * .5 * t)) + .4 * np.sin(math.tau * 61.5 * t)
    sig += lowpass(noise(rng, len(t)), 180) * .6 + choir(t, 41, rng, (350, 700, 2200), 4) * .25
    write(SPELL, "aura", looped(sig, .6), gain=.75, loop=True)

    # Apparition : le vide s'ouvre, encre qui coule, choeur et sub (4,2 s).
    sec = 4.2
    t = t_axis(sec)
    tear = bandpass(noise(rng, len(t)), 300, 4000) * env(t, .4, .6)
    drips = np.zeros(len(t))
    for _ in range(18):
        w = t_axis(.25)
        place(drips, np.sin(np.cumsum(np.linspace(900, 300, len(w))) / SR * math.tau) * env(w, .002, .05), rng.uniform(.4, 3.6) * SR)
    sig = tear + drips * .35 + choir(t, 46, rng, (450, 900, 2400)) * env(t, 1., 2.) * .7 + sweep(24, 38, sec) * np.minimum(1, t / 1.5)
    write(SPELL, "entrance", reverb(sig, 3., .45, 21))

    # Descente : souffle grave qui retombe (2 s).
    sec = 2.
    t = t_axis(sec)
    sig = bandpass(noise(rng, len(t)), 120, 1200) * np.sin(math.pi * t / sec) ** 2 + sweep(90, 40, sec, .7) * env(t, .3, .8) * .6
    write(SPELL, "descend", reverb(sig, 1.6, .35, 22))


if __name__ == "__main__":
    parts = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else ["ultimate", "spells"]
    for part in parts:
        globals()[part]()
