"""Lecture, mesure et recadrage temporel des clips au format Epic Fight.

Un clip Epic Fight est un JSON {"animation": [{"name", "time"[], "transform"[16 x n]}]}.
Chaque `transform` est une matrice 4x4 locale en ligne majeure, dans le repere du parent.
Ce module ne travaille que dans le domaine temporel (retiming, fenetrage, maintien de
pose, inversion) et sur l'echantillonnage. Les transformations geometriques et le
reciblage entre squelettes restent la responsabilite de Blender.

Aucune dependance externe. Utilisable en bibliotheque ou en CLI :
    py -3 tools/anim/ef_clip.py report <clip.json> [...]
"""
from __future__ import annotations

import json
import math
import sys
from pathlib import Path

TICK = 1.0 / 20.0


class Clip:
    def __init__(self, joints):
        if not joints:
            raise ValueError("clip sans articulation")
        self.joints = joints

    # ---------------------------------------------------------------- lecture
    @classmethod
    def load(cls, path):
        data = json.loads(Path(path).read_text(encoding="utf-8"))
        joints = data["animation"]
        for joint in joints:
            times, frames = joint["time"], joint["transform"]
            if len(times) != len(frames):
                raise ValueError("%s: %d temps pour %d poses" % (joint["name"], len(times), len(frames)))
            if sorted(times) != list(times):
                raise ValueError("%s: temps non croissants" % joint["name"])
            for frame in frames:
                if len(frame) != 16:
                    raise ValueError("%s: matrice de %d valeurs" % (joint["name"], len(frame)))
        return cls(joints)

    def save(self, path):
        path = Path(path)
        path.parent.mkdir(parents=True, exist_ok=True)
        rows = []
        for joint in self.joints:
            times = ", ".join(_num(t) for t in joint["time"])
            poses = ",\n        ".join("[" + ", ".join(_num(v) for v in frame) + "]"
                                       for frame in joint["transform"])
            rows.append('    {\n      "name": %s,\n      "time": [%s],\n      "transform": [\n        %s\n      ]\n    }'
                        % (json.dumps(joint["name"]), times, poses))
        path.write_text('{\n  "animation": [\n' + ",\n".join(rows) + "\n  ]\n}\n", encoding="utf-8")

    # ---------------------------------------------------------------- mesures
    @property
    def length(self):
        return max(joint["time"][-1] for joint in self.joints)

    @property
    def names(self):
        return [joint["name"] for joint in self.joints]

    def sample(self, name, time):
        """Matrice a `time`, interpolee composante par composante entre deux poses baked."""
        joint = self._joint(name)
        times, frames = joint["time"], joint["transform"]
        if time <= times[0]:
            return list(frames[0])
        if time >= times[-1]:
            return list(frames[-1])
        high = next(i for i, t in enumerate(times) if t >= time)
        low = high - 1
        span = times[high] - times[low]
        t = 0.0 if span <= 0 else (time - times[low]) / span
        return [a + (b - a) * t for a, b in zip(frames[low], frames[high])]

    def rotation_span(self, name):
        """Plus grand ecart d'orientation local observe sur la piste, en degres."""
        joint = self._joint(name)
        first = joint["transform"][0]
        return max(angle_between(first, frame) for frame in joint["transform"])

    def report(self):
        lines = ["duree=%.4fs (%.1f ticks)  articulations=%d  poses=%d  pic a %.0f%%"
                 % (self.length, self.length / TICK, len(self.joints), len(self.joints[0]["time"]),
                    100 * self.peak_phase())]
        for name in self.names:
            mean, peak, ratio = self.velocity(name)
            lines.append("  %-12s amplitude max %6.1f deg   vitesse moy %5.1f pic %5.1f deg/tick  contraste %4.1fx"
                         % (name, self.rotation_span(name), mean, peak, ratio))
        return "\n".join(lines)

    # --------------------------------------------------------------- retiming
    def resampled(self, seconds, frames=None, start=0.0, end=None, warp=None):
        """Reechantillonne [start, end] du clip source sur `seconds`.

        Conserve la forme du mouvement et la cadence des poses. C'est la primitive
        utilisee par le reste du module : retimed, window, reversed_clip et warped s'y
        ramenent. `warp` est une fonction croissante de [0,1] dans [0,1] qui redistribue
        le temps : sans elle, la lecture est lineaire.
        """
        if seconds <= 0:
            raise ValueError("duree cible nulle")
        source_end = self.length if end is None else end
        if not 0 <= start < source_end <= self.length + 1e-6:
            raise ValueError("fenetre %s-%s hors du clip de %ss" % (start, source_end, self.length))
        span = source_end - start
        count = frames or len(self.joints[0]["time"])
        count = max(2, count)
        times = [seconds * i / (count - 1) for i in range(count)]
        joints = []
        for joint in self.joints:
            poses = []
            for t in times:
                phase = t / seconds
                if warp is not None:
                    phase = min(1.0, max(0.0, warp(phase)))
                poses.append(self.sample(joint["name"], start + span * phase))
            joints.append({"name": joint["name"], "time": list(times), "transform": poses})
        return Clip(joints)

    def retimed(self, seconds, frames=None):
        return self.resampled(seconds, frames)

    def warped(self, seconds, contact, snap=2.5, source_contact=None, frames=None):
        """Recadre le clip sur `seconds` en concentrant la frappe autour de `contact`.

        Epic Fight lit un clip a vitesse constante : un coup dont le contact tombe au
        milieu de la piste consacre la moitie de son budget a l'anticipation et l'autre
        a la sortie, ce qui se lit comme de la mollesse. Cette methode redistribue le
        temps sans toucher aux poses :

            avant le contact : x^snap        -> depart lent, acceleration vers la frappe
            apres le contact : 1-(1-x)^snap  -> sortie freinee

        `contact` est la progression du contact dans le clip produit, typiquement
        `impactTick / ticks` tel que le moteur l'impose. `source_contact` est l'instant
        correspondant dans la source, mesure par defaut au pic de mouvement. `snap` vaut
        1 pour une lecture lineaire ; au-dela, la vitesse a la frappe est multipliee
        d'autant de part et d'autre.
        """
        if not 0 < contact < 1:
            raise ValueError("contact hors de (0,1) : %s" % contact)
        if snap < 1:
            raise ValueError("snap inferieur a 1 : %s" % snap)
        source = self.peak_phase() if source_contact is None else source_contact
        if not 0 < source < 1:
            raise ValueError("contact source hors de (0,1) : %s" % source)

        def warp(phase):
            if phase <= contact:
                return source * (phase / contact) ** snap
            x = (phase - contact) / (1 - contact)
            return source + (1 - source) * (1 - (1 - x) ** snap)

        return self.resampled(seconds, frames, warp=warp)

    def peak_phase(self, joints=("Arm_R", "Hand_R", "Torso")):
        """Progression du plus grand ecart de pose observe, bornee dans (0,1)."""
        best, when = -1.0, self.length / 2
        for name in joints:
            try:
                track = self._joint(name)
            except KeyError:
                continue
            first = track["transform"][0]
            for time, frame in zip(track["time"], track["transform"]):
                span = angle_between(first, frame)
                if span > best:
                    best, when = span, time
        return min(.9, max(.1, when / self.length if self.length else .5))

    def velocity(self, joint, ticks=None):
        """Vitesse angulaire par tick sur une piste : (moyenne, pic, pic/moyenne).

        Le rapport pic/moyenne mesure le contraste de la frappe : plus il est haut, plus
        le coup se detache de son anticipation et de sa sortie.
        """
        track = self._joint(joint)
        steps = ticks or max(1, int(round(self.length / TICK)))
        samples = [self.sample(joint, self.length * i / steps) for i in range(steps + 1)]
        deltas = [angle_between(a, b) for a, b in zip(samples, samples[1:])]
        if not deltas:
            return 0.0, 0.0, 0.0
        mean = sum(deltas) / len(deltas)
        peak = max(deltas)
        return mean, peak, (peak / mean if mean else 0.0)

    def window(self, start, end, seconds=None, frames=None):
        target = seconds if seconds else (end - start)
        count = frames or max(2, int(round(target / TICK)) * 3 + 1)
        return self.resampled(target, count, start, end)

    def hold(self, at, seconds, settle=0.0):
        """Pose figee prise a `at`, tenue `seconds`. `settle` conserve l'approche depuis at-settle."""
        count = max(2, int(round(seconds / TICK)) * 2 + 1)
        times = [seconds * i / (count - 1) for i in range(count)]
        joints = []
        for joint in self.joints:
            poses = []
            for t in times:
                if settle > 0 and t < settle:
                    poses.append(self.sample(joint["name"], max(0.0, at - settle + t)))
                else:
                    poses.append(self.sample(joint["name"], at))
            joints.append({"name": joint["name"], "time": list(times), "transform": poses})
        return Clip(joints)

    def reversed_clip(self, seconds=None):
        source = self.length
        target = seconds or source
        count = len(self.joints[0]["time"])
        times = [target * i / (count - 1) for i in range(count)]
        joints = []
        for joint in self.joints:
            poses = [self.sample(joint["name"], source * (1 - t / target)) for t in times]
            joints.append({"name": joint["name"], "time": list(times), "transform": poses})
        return Clip(joints)

    def _joint(self, name):
        for joint in self.joints:
            if joint["name"] == name:
                return joint
        raise KeyError(name)


# ------------------------------------------------------------------ utilitaires
def _num(value):
    rounded = round(float(value), 6)
    return "0.0" if rounded == 0 else repr(rounded)


def angle_between(a, b):
    """Angle entre les parties rotationnelles de deux matrices 4x4 en ligne majeure."""
    # trace(Ra^T Rb) = 1 + 2 cos(theta) pour deux rotations pures.
    trace = 0.0
    for i in range(3):
        for k in range(3):
            trace += a[i * 4 + k] * b[i * 4 + k]
    cos = max(-1.0, min(1.0, (trace - 1.0) / 2.0))
    return math.degrees(math.acos(cos))


def translation(matrix):
    """Translation locale d'une matrice 4x4 en ligne majeure."""
    return (matrix[3], matrix[7], matrix[11])


def main(argv):
    if len(argv) < 3 or argv[1] != "report":
        print(__doc__)
        return 2
    for path in argv[2:]:
        print("== %s" % path)
        print(Clip.load(Path(path)).report())
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
