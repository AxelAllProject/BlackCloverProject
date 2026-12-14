"""Premiers boss de l'histoire : Revchi, Heath Grice, Lotus Whomalt et Mars (docs/gameplay/PREMIERS_BOSS.md).

Interpretations originales, dessinees ici sans image source. Un modele par personnage, sur le rig commun des PNJ
GeckoLib : `body`, `head`, `arm_right`, `arm_left`, `leg_right`, `leg_left`, pour que les coups partages
(`GeoCombatPose`) s'y jouent. Le grimoire est commun aux quatre : `make_classic_grimoire.py`.

Usage : python3 tools/make_first_bosses.py [nom...]
Produit `geo/`, `animations/`, `textures/entity/` et `blockbench/<nom>.bbmodel`. Blockbench n'est pas necessaire ;
une retouche faite dans Blockbench doit etre reportee ici, sinon la prochaine execution l'efface.
"""

import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from boss_kit import box, bone, build, cast, flip, locomotion, mix, tone  # noqa: E402

BLACK, WHITE = (24, 22, 28), (240, 240, 244)


def face(rows, colours, glow=""):
    return {"north": lambda art: art.stamp(0, 0, rows, colours, glow)}


def links(label, start, step, count, size=(1.0, 1.5, .5), material=None, turn=None):
    """Chaine de maillons : un sur deux tourne d'un quart de tour autour de la chaine."""
    out = []
    for i in range(count):
        centre = [s + d * i for s, d in zip(start, step)]
        wide = size if i % 2 == 0 else (size[2], size[1], size[0])
        out.append(box(f"{label} {i + 1}", [c - s / 2 for c, s in zip(centre, wide)], wide, material, turn=turn))
    return out


def legs(thigh, boot, boot_height, width=3.7, extra=None):
    """Jambe droite ; la gauche est son reflet. Pivot a la hanche, 12.6 unites au-dessus du sol."""
    right = [
        box("cuisse", [-3.75, boot_height - .4, -1.85], [width, 13 - boot_height, 3.7], thigh),
        box("botte", [-3.95, 0, -2.05], [width + .4, boot_height, 4.1], boot),
        box("pointe", [-3.85, 0, -3.35], [width + .2, 1.9, 1.5], boot),
    ] + (extra or [])
    return [bone("leg_right", "root", [-1.9, 12.6, 0], right), bone("leg_left", "root", [1.9, 12.6, 0], flip(right))]


def arms(upper, fore, hand, right_extra=None, left_extra=None, spread=5):
    """Bras droit et gauche, pivot a l'epaule ; l'avant-bras et la main restent dans l'axe : les clips n'ont pas de coude."""
    right = [
        box("bras", [-7.2, 16.4, -1.75], [3.3, 6.4, 3.5], upper),
        box("avant-bras", [-7.05, 11.6, -1.65], [3.0, 5.2, 3.3], fore),
        box("main", [-6.9, 9.3, -1.45], [2.7, 2.6, 2.9], hand),
    ]
    return [bone("arm_right", "body", [-5.1, 21.6, 0], right + (right_extra or []), [0, 0, -spread]),
            bone("arm_left", "body", [5.1, 21.6, 0], flip(right) + (left_extra or []), [0, 0, spread])]


# ------------------------------------------------------------------ Revchi

def revchi():
    skin = ("skin", (203, 160, 132))
    hair = ("hair", (58, 62, 60))
    shirt = ("cloth", (52, 50, 58))
    vest = ("leather", (98, 68, 48))
    strap = ("leather", (60, 42, 34))
    cloak = ("cloth", (46, 74, 70))
    lining = ("cloth", (32, 48, 50))
    trousers = ("cloth", (88, 82, 80))
    wraps = ("cloth", (150, 138, 118))
    boot = ("leather", (52, 40, 36))
    steel = ("metal", (150, 154, 164))
    brass = ("metal", (170, 132, 66))

    eyes = dict(b=(38, 40, 40), w=(226, 222, 208), i=(152, 118, 44), p=(26, 20, 18), s=(160, 116, 98), d=(134, 94, 84),
                x=(142, 84, 74), X=(168, 106, 92), m=(112, 66, 60), t=(206, 196, 178), g=(172, 136, 116))
    visage = face([
        "................",
        "................",
        "................",
        "...........x....",
        "...........X....",
        "...........x....",
        "..bbbb....bxbb..",
        "...bbbb..bbXb...",
        "...wipw..wixw...",
        "....dd...sdXs...",
        "...s..ss...xs...",
        "......ds...X....",
        ".....s..s.......",
        "..........mm....",
        "....mmmmttm.....",
        "...g..gggg..g...",
    ], eyes)

    def robe_badge(art):
        # Ce qui reste de la robe de chevalier : un ecusson arrache, coutures comprises.
        art.rect(4, 6, 6, 7, (34, 54, 54))
        for x, y in ((4, 6), (6, 5), (9, 6), (10, 9), (8, 13), (5, 13), (3, 10)):
            art.put(x, y, (186, 170, 130))
        art.line(5, 7, 8, 11, (70, 98, 90))

    def ragged(art):
        for x in range(art.w):
            cut = (x * 7 + x // 3 * 5) % 5
            for y in range(art.h - cut, art.h):
                art.rows[y][x] = (0, 0, 0, 0)

    torn = {"north": ragged, "south": ragged}
    chest_chain = links("bandouliere", [-3.3, 22.2, -2.75], [.78, -1.02, 0], 9, (.95, 1.35, .5), steel, [0, 0, 37])
    back_chain = links("bandouliere dos", [3.2, 22.0, 2.75], [-.78, -1.02, 0], 9, (.95, 1.35, .5), steel, [0, 0, -37])
    coil = [box(f"rouleau {i + 1}", [3.7 + (i % 2) * .25, 8.2 + i * .95, -1.5 + (i % 2) * .3], [1.0, .75, 3.0 - i * .2], steel)
            for i in range(4)]
    body = [
        box("torse", [-4.0, 17.2, -2.15], [8.0, 6.6, 4.3], shirt),
        box("taille", [-3.55, 12.4, -1.95], [7.1, 5.2, 3.9], shirt),
        box("gilet droit", [-4.15, 13.0, -2.45], [2.9, 10.4, 1.1], vest),
        box("gilet gauche", [1.25, 13.0, -2.45], [2.9, 10.4, 1.1], vest),
        box("gilet dos", [-4.15, 13.0, 1.35], [8.3, 10.4, 1.1], vest),
        box("ceinture", [-3.8, 12.0, -2.25], [7.6, 1.5, 4.5], strap),
        box("boucle", [-1.1, 11.8, -2.6], [2.2, 1.9, .5], brass),
        box("crochet", [3.4, 11.2, -.7], [.9, 1.4, 1.4], steel),
        box("cou", [-1.7, 22.8, -1.6], [3.4, 1.7, 3.2], skin),
        *chest_chain, *back_chain, *coil,
        box("col droit", [-4.6, 22.6, -2.2], [2.5, 3.1, 5.0], cloak, turn=[0, 0, 12], pivot=[-3.4, 22.6, 0]),
        box("col gauche", [2.1, 22.6, -2.2], [2.5, 3.1, 5.0], cloak, turn=[0, 0, -12], pivot=[3.4, 22.6, 0]),
        box("col dos", [-3.6, 22.6, 1.6], [7.2, 3.3, 1.3], cloak, turn=[-10, 0, 0], pivot=[0, 22.6, 2]),
        box("pan gilet droit", [-4.1, 9.4, -2.4], [2.7, 3.8, .9], vest),
        box("pan gilet gauche", [1.4, 9.8, -2.4], [2.7, 3.4, .9], vest),
    ]
    cape = [
        box("cape haut", [-5.1, 15.6, 2.35], [10.2, 8.2, .9], cloak, art={"south": robe_badge}, faces={"north": lining}),
        box("cape epaules", [-5.5, 21.4, -2.0], [11.0, 2.5, 4.9], cloak),
        box("cape bas", [-5.4, 7.4, 2.5], [10.8, 8.6, .8], cloak, faces={"north": lining}),
        box("lambeau 1", [-5.4, 3.0, 2.55], [3.2, 4.8, .7], cloak, art=torn, faces={"north": lining}),
        box("lambeau 2", [-2.0, 4.4, 2.6], [3.0, 3.4, .6], cloak, art=torn, faces={"north": lining}),
        box("lambeau 3", [1.4, 2.0, 2.55], [4.0, 5.8, .7], cloak, art=torn, faces={"north": lining}),
    ]
    head = [
        box("tete", [-3.95, 24, -3.75], [7.9, 8.0, 7.5], skin, art=visage),
        box("nez", [-.55, 26.7, -4.35], [1.1, 1.7, .8], skin),
        box("oreille droite", [-4.4, 26.8, -.6], [.6, 1.9, 1.4], skin),
        box("oreille gauche", [3.8, 26.8, -.6], [.6, 1.9, 1.4], skin),
        box("anneau", [-4.65, 26.1, -.2], [.4, 1.0, .7], brass),
        box("calotte", [-4.25, 30.3, -3.7], [8.5, 2.5, 8.0], hair),
        box("frange", [-4.15, 29.7, -4.15], [8.3, 2.4, 1.0], hair),
        box("nuque", [-4.2, 23.6, 1.6], [8.4, 7.4, 2.7], hair),
        box("tempe droite", [-4.3, 25.6, -2.6], [.9, 5.4, 4.6], hair),
        box("tempe gauche", [3.4, 27.2, -2.6], [.9, 3.8, 4.6], hair),
        # Longue meche grasse sur l'oeil droit : elle laisse la cicatrice visible de l'autre cote.
        box("meche longue", [-4.2, 25.2, -4.45], [2.2, 6.4, 1.0], hair, turn=[0, 0, 7], pivot=[-3.4, 31, -4]),
        box("meche milieu", [-2.3, 28.0, -4.6], [1.8, 3.8, 1.0], hair, turn=[0, 0, 14], pivot=[-1.4, 31, -4]),
        box("meche courte", [.6, 29.2, -4.4], [2.6, 2.4, .9], hair, turn=[0, 0, -16], pivot=[1.6, 31, -4]),
        box("epi 1", [-3.2, 31.8, -1.8], [2.2, 2.0, 3.6], hair, turn=[0, 0, 18], pivot=[-2, 32, 0]),
        box("epi 2", [.4, 32.0, -2.4], [2.4, 1.7, 4.2], hair, turn=[-12, 0, -12], pivot=[1.6, 32, 0]),
        box("epi 3", [-1.4, 31.2, 2.6], [3.4, 2.2, 2.6], hair, turn=[-30, 0, 0], pivot=[0, 32, 3]),
        box("queue", [-1.5, 20.4, 3.2], [3.0, 4.2, 1.5], hair, turn=[-8, 0, 0], pivot=[0, 24, 4]),
    ]
    coils = []
    for i, y in enumerate((11.9, 13.3, 14.7)):
        coils += [box(f"tour {i + 1}", [-7.35, y, -1.95], [3.6, .8, 3.9], steel, turn=[0, 0, 5 if i % 2 else -5], pivot=[-5.5, y, 0])]
    pendant = links("chaine pendante", [-5.5, 8.9, -.2], [0, -1.15, 0], 5, (.95, 1.5, .45), steel) + [
        box("pointe", [-6.0, 2.2, -.7], [1.0, 1.6, 1.0], steel), box("dard", [-5.75, 1.0, -.45], [.5, 1.4, .5], steel)]
    short = links("chaine pendante", [5.5, 8.9, -.2], [0, -1.15, 0], 3, (.95, 1.5, .45), steel)
    bones = [bone("root", None, [0, 0, 0], []), bone("body", "root", [0, 13, 0], body),
             bone("cape", "body", [0, 23, 2.4], cape), bone("head", "body", [0, 24, 0], head),
             *arms(shirt, wraps, skin, coils, flip(coils)),
             bone("chain_right", "arm_right", [-5.5, 9.6, -.2], pendant), bone("chain_left", "arm_left", [5.5, 9.6, -.2], short),
             *legs(trousers, boot, 6.6, extra=[box("bande", [-4.0, 6.2, -2.0], [3.9, 1.5, 4.0], wraps)])]
    clips = locomotion(["cape"]) + [
        # Le bras arme la chaine derriere l'epaule, la jette, puis la ramene a deux mains.
        clip_grab(),
        cast("chain_sweep", .95, .42, body=([6, 62, 0], [12, -58, 0]), arm_right=([-70, 0, 62], [-84, -20, 10]),
             arm_left=([-20, 0, -40], [24, 0, -44]), cape=([8, 0, -14], [30, 0, 18]), head=([0, -40, 0], [0, 34, 0])),
        cast("chain_snare", 1.15, .5, body=([-10, 0, 0], [30, 0, 0]), arm_right=([-168, 0, 12], [-46, 0, 12]),
             arm_left=([-168, 0, -12], [-46, 0, -12]), head=([-14, 0, 0], [10, 0, 0]), cape=([4, 0, 0], [44, 0, 0]),
             leg_right=([0, 0, 0], [-34, 0, 0]), leg_left=([0, 0, 0], [26, 0, 0])),
    ]
    build("revchi", bones, clips)


def clip_grab():
    from boss_kit import clip
    z = [0, 0, 0]
    return clip("chain_grab", 1.2,
                arm_right=[(0, z), (.28, [44, 0, 30]), (.42, [-98, 8, 2]), (.75, [-92, 4, 2]), (.95, [-40, 0, 26]), (1.2, z)],
                arm_left=[(0, z), (.28, [-52, 0, -8]), (.42, [18, 0, -30]), (.75, [-84, 20, 8]), (.95, [-30, 0, 0]), (1.2, z)],
                body=[(0, z), (.28, [0, 34, 0]), (.42, [12, -26, 0]), (.75, [10, -18, 0]), (.95, [-10, 22, 0]), (1.2, z)],
                head=[(0, z), (.28, [0, -26, 0]), (.42, [-6, 20, 0]), (.75, [-6, 14, 0]), (1.2, z)],
                cape=[(0, [4, 0, 0]), (.28, [10, 0, -8]), (.46, [42, 0, 8]), (.95, [12, 0, 0]), (1.2, [4, 0, 0])])


BOSSES = dict(revchi=revchi)

if __name__ == "__main__":
    for name in sys.argv[1:] or BOSSES:
        BOSSES[name]()
