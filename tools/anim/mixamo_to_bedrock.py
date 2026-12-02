"""Recible un mouvement Mixamo sur les os du modele vanilla, au format Bedrock.

Entree : le JSON produit par `dump_mixamo.py` (positions et orientations monde, image
par image). Sortie : un clip au format lu par `client/render/CombatAnimations`, avec la
meme convention que `tools/export_blender_fists.py`.

Pourquoi ne pas transferer les rotations locales : le repos Mixamo est une T-pose, celui
du modele vanilla a les bras le long du corps. Un delta local donnerait des bras
horizontaux. La methode retenue est donc mixte :

  membres  direction monde de l'os (epaule -> poignet, hanche -> cheville), ramenee dans
           le repere du personnage, puis rotation d'arc minimal depuis le repos vanilla.
           Immunise contre la difference de pose de repos.
  torse    delta d'orientation de Spine2, conjugue dans le repere du personnage.
  tete     idem avec l'os Head.
  racine   translation du bassin, mise a l'echelle du modele.

Le repere du personnage est reconstruit depuis le repos (epaule gauche - epaule droite,
bassin -> Spine2), donc aucune hypothese n'est faite sur la conversion d'axes du FBX.

La fenetre utile est detectee : l'effecteur le plus rapide donne l'instant de contact,
l'anticipation et la sortie sont bornees par la chute de vitesse. Le resultat est recadre
sur le budget en ticks du moteur, avec la courbe de temps de `ef_clip.warped`.

    py -3 tools/anim/mixamo_to_bedrock.py \
        --dump <dump_punching.json>=fists.jab --ticks 6 --impact-tick 2 \
        --out blockbench/blender/mixamo_preview.animation.json
"""
from __future__ import annotations

import argparse
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from retarget_ef_to_bedrock import TO_MODEL, euler_xyz, rot3_mul, rot3_t, write_clips  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_OUT = ROOT / "blockbench/blender/mixamo_preview.animation.json"

# Hauteur du modele vanilla, en unites de modele : jambes 12 + torse 12 + tete 8.
MODEL_HEIGHT = 32.0
# Direction au repos des membres du modele vanilla, dans le repere du personnage
# (X gauche, Y avant, Z haut) : ils pendent vers le bas.
LIMB_REST = (0.0, 0.0, -1.0)
# os cible -> (articulation de depart, articulation d'arrivee)
LIMBS = {
    "arm_right": ("RightArm", "RightHand"),
    "arm_left": ("LeftArm", "LeftHand"),
    "leg_right": ("RightUpLeg", "RightFoot"),
    "leg_left": ("LeftUpLeg", "LeftFoot"),
}
EFFECTORS = ("RightHand", "LeftHand", "RightFoot", "LeftFoot")


# ----------------------------------------------------------------- vecteurs 3D
def sub(a, b):
    return (a[0] - b[0], a[1] - b[1], a[2] - b[2])


def dot(a, b):
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def norm(a):
    return math.sqrt(dot(a, a))


def unit(a):
    n = norm(a)
    if n < 1e-9:
        raise ValueError("vecteur nul")
    return (a[0] / n, a[1] / n, a[2] / n)


def mat_vec(m, v):
    return tuple(dot(m[r], v) for r in range(3))


def frame(left, up):
    """Repere orthonorme direct dont les colonnes sont (gauche, avant, haut).

    Retourne la matrice en lignes, telle que frame^T transporte un vecteur monde
    dans le repere du personnage.
    """
    up = unit(up)
    left = unit(sub(left, tuple(dot(left, up) * c for c in up)))
    fwd = cross(up, left)
    # Lignes = axes du repere : le produit par un vecteur monde donne ses coordonnees locales.
    return [list(left), list(fwd), list(up)]


def arc_rotation(a, b):
    """Rotation d'arc minimal menant le vecteur unitaire a sur b."""
    c = max(-1.0, min(1.0, dot(a, b)))
    v = cross(a, b)
    s = norm(v)
    if s < 1e-9:
        if c > 0:
            return [[1, 0, 0], [0, 1, 0], [0, 0, 1]]
        # Demi-tour : n'importe quel axe perpendiculaire convient.
        axis = unit(cross(a, (1, 0, 0)) if abs(a[0]) < .9 else cross(a, (0, 1, 0)))
        x, y, z = axis
        return [[2 * x * x - 1, 2 * x * y, 2 * x * z],
                [2 * y * x, 2 * y * y - 1, 2 * y * z],
                [2 * z * x, 2 * z * y, 2 * z * z - 1]]
    x, y, z = v
    k = 1.0 / (1.0 + c)
    return [[1 - k * (y * y + z * z), -z + k * x * y, y + k * x * z],
            [z + k * x * y, 1 - k * (x * x + z * z), -x + k * y * z],
            [-y + k * x * z, x + k * y * z, 1 - k * (x * x + y * y)]]


# --------------------------------------------------------------------- source
class Motion:
    def __init__(self, path):
        data = json.loads(Path(path).read_text(encoding="utf-8"))
        self.fps = data["fps"]
        self.frames = data["frames"]
        self.rest = data["rest"]
        self.source = data["source"]
        rest = self.rest
        self.basis = frame(sub(rest["LeftShoulder"]["pos"], rest["RightShoulder"]["pos"]),
                           sub(rest["Spine2"]["pos"], rest["Hips"]["pos"]))
        height = rest["HeadTop_End"]["pos"][2]
        self.scale = MODEL_HEIGHT / height
        self.check_basis()

    def check_basis(self):
        b = self.basis
        det = dot(b[0], cross(b[1], b[2]))
        if abs(det - 1) > 1e-6:
            raise ValueError("repere du personnage non direct : det=%f" % det)
        for i in range(3):
            for j in range(3):
                expect = 1.0 if i == j else 0.0
                if abs(dot(b[i], b[j]) - expect) > 1e-6:
                    raise ValueError("repere du personnage non orthonorme")

    def local(self, vector):
        """Vecteur monde ramene dans le repere du personnage."""
        return mat_vec(self.basis, vector)

    def pos(self, index, joint):
        return self.frames[index][joint]["pos"]

    def rot(self, index, joint):
        flat = self.frames[index][joint]["rot"]
        return [flat[0:3], flat[3:6], flat[6:9]]

    def rest_rot(self, joint):
        flat = self.rest[joint]["rot"]
        return [flat[0:3], flat[3:6], flat[6:9]]

    # ------------------------------------------------------------- detection
    def speeds(self, joint):
        out = [0.0]
        for a, b in zip(self.frames, self.frames[1:]):
            out.append(norm(sub(b[joint]["pos"], a[joint]["pos"])) * self.fps)
        return out

    def strike(self, recovery=2.0):
        """(effecteur, image de contact, debut, fin) de la frappe detectee.

        La fin n'est pas prise a la chute de vitesse : un coup s'arrete net au contact,
        puis se retracte apres un temps mort. La sortie est donc dimensionnee en
        proportion de l'anticipation, ce qui capture la retraction.
        """
        best = None
        for joint in EFFECTORS:
            speed = self.speeds(joint)
            peak = max(speed)
            if best is None or peak > best[1]:
                best = (joint, peak, speed)
        joint, peak, speed = best
        fast = speed.index(peak)
        # Le contact est l'extension maximale depuis le bassin, juste apres le pic de vitesse.
        window = range(fast, min(len(self.frames), fast + int(.15 * self.fps) + 1))
        contact = max(window, key=lambda i: norm(sub(self.frames[i][joint]["pos"],
                                                     self.frames[i]["Hips"]["pos"])))
        floor = .15 * peak
        # On remonte depuis le pic de vitesse, pas depuis le contact : a l'extension maximale
        # le geste a deja decelere, donc partir du contact sortait de la boucle des la premiere
        # comparaison et donnait une fenetre de deux images. Les clips qui ne s'effondraient pas
        # sont inchanges : la remontee depuis le contact traversait deja le pic.
        start = fast
        while start > 0 and speed[start] > floor:
            start -= 1
        windup = max(1, contact - start)
        end = min(len(self.frames) - 1, contact + int(round(recovery * windup)))
        if end <= contact:
            raise ValueError("aucune sortie disponible apres le contact")
        return joint, contact, start, end


# ------------------------------------------------------------------ reciblage
def pose(motion, index):
    """Rotations (par os, matrice 3x3 dans le repere du personnage) et translation racine."""
    out = {}
    for bone, (head, tail) in LIMBS.items():
        direction = motion.local(unit(sub(motion.pos(index, tail), motion.pos(index, head))))
        rotation = arc_rotation(LIMB_REST, direction)
        # Verification : la rotation doit bien ramener le repos sur la direction visee.
        back = mat_vec(rotation, LIMB_REST)
        if max(abs(back[i] - direction[i]) for i in range(3)) > 1e-6:
            raise ValueError("arc invalide sur %s" % bone)
        out[bone] = rotation
    basis = motion.basis
    for bone, joint in (("body", "Spine2"), ("head", "Head"), ("weapon", "RightHand")):
        delta = rot3_mul(motion.rot(index, joint), rot3_t(motion.rest_rot(joint)))
        out[bone] = rot3_mul(rot3_mul(basis, delta), rot3_t(basis))
    # Le poignet est exprime dans l'espace du bras : le rendu de l'objet tenu applique
    # deja l'epaule, comme dans tools/export_blender_sword.py.
    out["weapon"] = rot3_mul(rot3_t(out["arm_right"]), out["weapon"])
    offset = motion.local(sub(motion.pos(index, "Hips"), motion.rest["Hips"]["pos"]))
    return out, tuple(c * motion.scale for c in offset)


def bedrock(motion, ticks, impact_tick, snap, root_gain, weapon=False, frames_out=None):
    joint, contact, start, end = motion.strike()
    seconds = ticks / 20.0
    contact_phase = impact_tick / ticks
    source_phase = (contact - start) / max(1, end - start)
    source_phase = min(.9, max(.1, source_phase))
    count = frames_out or (int(round(seconds * 120)) + 1)

    def warp(phase):
        if phase <= contact_phase:
            return source_phase * (phase / contact_phase) ** snap
        x = (phase - contact_phase) / (1 - contact_phase)
        return source_phase + (1 - source_phase) * (1 - (1 - x) ** snap)

    # La translation est rapportee a la premiere image de la fenetre, pas a la T-pose :
    # le mouvement demarre deja en garde, et ce decalage constant ferait deriver le modele.
    origin = pose(motion, start)[1]
    bones = {b: {"rotation": {}, "position": {}} for b in
             ("body", "head", "arm_right", "arm_left", "leg_right", "leg_left")}
    bones["root"] = {"position": {}}
    if weapon:
        bones["weapon"] = {"rotation": {}}
    angles = {}
    for i in range(count):
        phase = i / (count - 1)
        src = start + (end - start) * min(1.0, max(0.0, warp(phase)))
        low = int(math.floor(src))
        high = min(len(motion.frames) - 1, low + 1)
        t = src - low
        rot_low, off_low = pose(motion, low)
        rot_high, off_high = pose(motion, high)
        key = "%.6f" % (seconds * phase)
        offset = tuple(a + (b - a) * t for a, b in zip(off_low, off_high)) if t else off_low
        offset = tuple((c - o) * root_gain for c, o in zip(offset, origin))
        x, y, z = mat_vec(TO_MODEL, offset)
        root_pos = _vector((-x, -y, z))
        for bone in bones:
            if bone == "root":
                bones[bone]["position"][key] = root_pos
                continue
            # Les os du modele vanilla suivent la racine : l'exporteur propage le meme offset.
            if "position" in bones[bone]:
                bones[bone]["position"][key] = root_pos
            rotation = _blend(rot_low[bone], rot_high[bone], t)
            basis = rot3_mul(rot3_mul(TO_MODEL, rotation), rot3_t(TO_MODEL))
            euler = euler_xyz(basis, angles.get(bone))
            angles[bone] = euler
            a, b, c = (math.degrees(v) for v in euler)
            bones[bone]["rotation"][key] = _vector((a, -b, -c))
    clip = {"animation_length": round(seconds, 6),
            "impact_progress": round(contact_phase, 6),
            # La courbe de temps est deja cuite ci-dessus : le client ne doit pas l'appliquer une seconde fois.
            "time_snap": 1,
            "bones": bones}
    info = {"effecteur": joint, "contact": contact, "fenetre": (start, end),
            "duree_source": round((end - start) / motion.fps, 3), "phase_source": round(source_phase, 3)}
    return clip, info


def _blend(a, b, t):
    if not t:
        return a
    # Interpolation composante par composante puis reorthonormalisation par Gram-Schmidt.
    m = [[a[r][c] + (b[r][c] - a[r][c]) * t for c in range(3)] for r in range(3)]
    col = lambda j: (m[0][j], m[1][j], m[2][j])
    x = unit(col(0))
    y = col(1)
    y = unit(sub(y, tuple(dot(y, x) * v for v in x)))
    z = cross(x, y)
    return [[x[0], y[0], z[0]], [x[1], y[1], z[1]], [x[2], y[2], z[2]]]


def _vector(values):
    return [round(v, 5) or 0 for v in values]


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--dump", action="append", required=True,
                        help="chemin_du_dump=slot[#gain_racine] ; slot = style.animation")
    parser.add_argument("--ticks", type=int, default=6)
    parser.add_argument("--impact-tick", type=int, default=2)
    parser.add_argument("--snap", type=float, default=2.5)
    parser.add_argument("--root-gain", type=float, default=1.0)
    parser.add_argument("--out", default=str(DEFAULT_OUT))
    args = parser.parse_args(argv[1:])
    if not 0 < args.impact_tick < args.ticks:
        parser.error("tick de contact hors du budget")

    clips = {}
    for spec in args.dump:
        path, _, slot = spec.partition("=")
        slot, _, gain = slot.partition("#")
        if not slot:
            parser.error("attendu dump=slot : %s" % spec)
        motion = Motion(path)
        clip, info = bedrock(motion, args.ticks, args.impact_tick, args.snap,
                             float(gain) if gain else args.root_gain,
                             weapon=slot.startswith("sword."))
        clips["animation.combat." + slot] = clip
        print("  %-18s effecteur=%-10s contact=%3d fenetre=%s (%.2fs) phase=%.2f -> %s"
              % (Path(path).stem, info["effecteur"], info["contact"], info["fenetre"],
                 info["duree_source"], info["phase_source"], slot))
    write_clips(Path(args.out), clips)
    print("ecrit %s (%d clips, %d ticks, contact %d)" % (args.out, len(clips), args.ticks, args.impact_tick))
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
