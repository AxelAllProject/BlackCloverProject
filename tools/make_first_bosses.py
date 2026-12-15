"""Premiers boss de l'histoire : Revchi, Heath Grice, Lotus Whomalt et Mars (docs/gameplay/PREMIERS_BOSS.md), puis ceux de
l'attaque de la capitale, Catherine, Valtos, Sally et Rades (docs/gameplay/ATTAQUE_CAPITALE.md).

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
from boss_kit import box, bone, build, cast, clip, flip, locomotion, mix, tone  # noqa: E402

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


def midnight_sun(art, cy=9):
    """Embleme de l'Oeil du Soleil de minuit, dans un soleil de huit rayons."""
    cx = art.w // 2 - 1
    ray, rim, dark = (176, 138, 62), (62, 92, 132), (34, 46, 70)
    for x, y in ((0, -7), (0, 7), (-7, 0), (7, 0), (-5, -5), (5, -5), (-5, 5), (5, 5)):
        art.line(cx + x * .62, cy + y * .62, cx + x, cy + y, ray)
    for x in range(-4, 5):
        h = round((1 - (x / 4.6) ** 2) * 3)
        art.put(cx + x, cy - h, rim)
        art.put(cx + x, cy + h, rim)
    art.rect(cx - 1, cy - 1, 3, 3, (96, 150, 204))
    art.rect(cx, cy - 1, 1, 3, dark)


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


# ------------------------------------------------------------------ Heath Grice

def heath():
    skin = ("skin", (226, 200, 182))
    hair = ("hair", (150, 178, 204))
    robe = ("cloth", (226, 222, 208))
    inner = ("cloth", (66, 82, 108))
    trim_ = ("flat", (96, 138, 176))
    sash = ("cloth", (74, 104, 142))
    glove = ("cloth", (48, 56, 74))
    boot = ("leather", (62, 66, 80))
    gold = ("metal", (204, 166, 84))
    dial = ("flat", (238, 236, 224))

    colours = dict(b=(120, 146, 172), w=(236, 238, 240), i=(84, 136, 184), p=(28, 40, 60), l=(96, 88, 104), s=(196, 166, 152),
                   m=(156, 112, 106), k=(86, 116, 156), g=(206, 176, 160))
    visage = face([
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "..bbbb....bbbb..",
        "................",
        "..llll....llll..",
        "..wipw....wipw..",
        "...k........k...",
        "...k...ss...k...",
        "................",
        "................",
        ".....mmmmm......",
        "......ggg.......",
    ], colours)

    eye = midnight_sun

    def hem(art):
        for x in range(art.w):
            art.put(x, art.h - 2, (96, 138, 176))
            if x % 4 == 1:
                art.put(x, art.h - 4, (150, 180, 206))

    def seam(art):
        for y in range(art.h):
            art.put(art.w - 1, y, (96, 138, 176))

    edge = {"north": hem, "south": hem, "east": hem, "west": hem}
    body = [
        box("torse", [-4.1, 12.6, -2.2], [8.2, 11.2, 4.4], robe, art={"south": eye}),
        box("plastron", [-1.7, 13.2, -2.5], [3.4, 10.0, .5], inner),
        box("lisere droit", [-2.2, 13.2, -2.62], [.6, 10.2, .5], trim_),
        box("lisere gauche", [1.6, 13.2, -2.62], [.6, 10.2, .5], trim_),
        box("ceinture", [-4.45, 11.8, -2.7], [8.9, 2.1, 5.4], sash),
        box("noeud", [2.2, 7.6, -2.75], [1.5, 4.6, .6], sash, turn=[0, 0, -6], pivot=[3, 12, -2]),
        box("cou", [-1.7, 22.8, -1.6], [3.4, 1.7, 3.2], skin),
        # Col montant fendu devant : la silhouette de Heath.
        box("col dos", [-4.2, 22.6, 1.5], [8.4, 4.0, 1.1], robe, turn=[-8, 0, 0], pivot=[0, 22.6, 2]),
        box("col droit", [-4.4, 22.6, -2.1], [1.2, 3.6, 4.4], robe, turn=[0, 0, 8], pivot=[-4, 22.6, 0]),
        box("col gauche", [3.2, 22.6, -2.1], [1.2, 3.6, 4.4], robe, turn=[0, 0, -8], pivot=[4, 22.6, 0]),
        box("col lisere", [-4.3, 26.3, 1.15], [8.6, .6, 1.1], trim_, turn=[-8, 0, 0], pivot=[0, 22.6, 2]),
        box("epaule droite", [-6.0, 21.2, -2.5], [3.4, 2.5, 5.0], robe, turn=[0, 0, 10], pivot=[-4, 22, 0]),
        box("epaule gauche", [2.6, 21.2, -2.5], [3.4, 2.5, 5.0], robe, turn=[0, 0, -10], pivot=[4, 22, 0]),
        # Il consulte sa montre avant chaque combat : elle pend a la ceinture, chaine comprise.
        *links("chaine de montre", [-1.4, 16.2, -2.85], [-.34, -.62, 0], 6, (.35, .7, .3), gold, [0, 0, -28]),
        box("montre", [-4.5, 10.4, -3.1], [1.9, 1.9, .7], gold),
        box("cadran", [-4.2, 10.7, -3.2], [1.3, 1.3, .3], dial),
        box("couronne", [-3.75, 12.2, -3.0], [.5, .6, .5], gold),
    ]
    cape = [box("pelerine", [-5.0, 12.4, 2.3], [10.0, 10.6, .8], robe, art={"south": eye, }, faces={"north": inner}),
            box("pelerine bas", [-5.2, 4.2, 2.35], [10.4, 8.4, .7], robe, art={"south": hem}, faces={"north": inner})]
    head = [
        box("tete", [-3.95, 24, -3.75], [7.9, 8.0, 7.5], skin, art=visage),
        box("nez", [-.5, 26.6, -4.25], [1.0, 1.8, .7], skin),
        box("oreille droite", [-4.35, 26.8, -.6], [.6, 1.9, 1.4], skin),
        box("oreille gauche", [3.75, 26.8, -.6], [.6, 1.9, 1.4], skin),
        # Cheveux plaques vers l'arriere, front degage, une seule meche rebelle.
        box("calotte", [-4.2, 30.4, -3.95], [8.4, 2.1, 8.2], hair),
        box("vague 1", [-4.3, 31.0, -4.2], [3.0, 2.2, 8.4], hair, turn=[6, 0, 8], pivot=[-3, 31, 4]),
        box("vague 2", [-1.4, 31.4, -4.4], [3.0, 2.2, 8.6], hair, turn=[7, 0, 0], pivot=[0, 31, 4]),
        box("vague 3", [1.5, 31.0, -4.1], [2.8, 2.1, 8.3], hair, turn=[6, 0, -8], pivot=[3, 31, 4]),
        box("nuque", [-4.1, 24.2, 2.45], [8.2, 7.0, 1.7], hair),
        box("pointe nuque 1", [-3.8, 22.4, 2.6], [2.4, 2.6, 1.6], hair, turn=[-14, 0, 6], pivot=[-2.6, 25, 3]),
        box("pointe nuque 2", [-1.0, 21.8, 2.7], [2.2, 3.0, 1.6], hair, turn=[-16, 0, 0], pivot=[0, 25, 3]),
        box("pointe nuque 3", [1.5, 22.5, 2.6], [2.4, 2.5, 1.6], hair, turn=[-14, 0, -6], pivot=[2.6, 25, 3]),
        box("tempe droite", [-4.25, 27.4, -3.0], [.7, 4.0, 5.4], hair),
        box("tempe gauche", [3.55, 27.4, -3.0], [.7, 4.0, 5.4], hair),
        box("meche", [1.0, 28.6, -4.5], [.8, 3.2, .7], hair, turn=[0, 0, -20], pivot=[1.4, 32, -4]),
    ]
    cuffs = [box("manche large", [-7.6, 10.8, -2.3], [4.1, 4.4, 4.6], robe, art=edge),
             box("manche haut", [-7.4, 14.8, -2.0], [3.7, 4.4, 4.0], robe)]
    skirt = [box("pan de robe", [-4.35, 2.4, -2.55], [4.4, 9.8, 5.1], robe, art={**edge, "north": lambda a: (hem(a), seam(a))})]
    bones = [bone("root", None, [0, 0, 0], []), bone("body", "root", [0, 13, 0], body),
             bone("cape", "body", [0, 23, 2.3], cape), bone("head", "body", [0, 24, 0], head),
             *arms(robe, inner, glove, cuffs, flip(cuffs), spread=4), *legs(inner, boot, 4.2, width=3.5, extra=skirt)]
    clips = locomotion(["cape"], stride=20, swing=12, lean=2) + [
        # D'une main, sans hate : les trois crocs partent au claquement de doigts.
        cast("ice_fang", 1.35, .6, arm_right=([-150, 0, 26], [-92, 6, 4]), arm_left=([-8, 0, -6], [-14, 0, -10]),
             body=([-4, 12, 0], [4, -10, 0]), head=([-4, -8, 0], [2, 8, 0]), cape=([5, 0, 0], [16, 0, 0])),
        cast("ice_shield", .8, .22, arm_right=([-40, 0, 10], [-90, -14, 0]), arm_left=([-40, 0, -10], [-90, 14, 0]),
             body=([-3, 0, 0], [5, 0, 0]), head=([0, 0, 0], [6, 0, 0]), cape=([4, 0, 0], [20, 0, 0])),
        cast("ice_burial", 1.7, .95, arm_right=([-172, 0, 18], [-28, 0, 22]), arm_left=([-172, 0, -18], [-28, 0, -22]),
             body=([-9, 0, 0], [16, 0, 0]), head=([-16, 0, 0], [8, 0, 0]), cape=([2, 0, 0], [34, 0, 0])),
    ]
    build("heath_grice", bones, clips)


# ------------------------------------------------------------------ Lotus Whomalt

def lotus():
    skin = ("skin", (214, 176, 148))
    hair = ("hair", (62, 54, 60))
    coat = ("cloth", (58, 62, 74))
    lining = ("cloth", (96, 84, 108))
    shirt = ("cloth", (36, 36, 44))
    fur = ("fur", (176, 172, 168))
    boot = ("leather", (44, 40, 44))
    belt = ("leather", (92, 66, 48))
    gold = ("metal", (190, 154, 86))
    gem = ("crystal", (120, 196, 214))

    colours = dict(b=(58, 50, 56), l=(70, 50, 48), w=(236, 232, 226), i=(96, 84, 108), s=(186, 146, 120), m=(128, 76, 70),
                   h=(54, 46, 52), r=(178, 132, 108))
    # Paupieres tombantes, yeux mi-clos et sourire en coin : il a toujours l'air de somnoler.
    visage = face([
        "................",
        "................",
        "................",
        "................",
        "................",
        "...bb......bb...",
        ".bb..b....b..bb.",
        "................",
        ".llll......llll.",
        ".lwil......liwl.",
        "..ss........ss..",
        "......s..s......",
        ".....hhhhhh.....",
        "....h.mmmm.hm...",
        ".......hh.......",
        "......hhhh......",
    ], colours)

    def scar(art):
        """Grande balafre en travers du torse nu, recousue."""
        pale, deep = (238, 204, 184), (170, 112, 98)
        for y in range(3, art.h - 3):
            x = round(art.w - 3 - (art.w - 5) * (y - 3) / (art.h - 7))
            art.put(x, y, deep)
            art.put(x + 1, y, pale)
            if y % 4 == 1:
                art.put(x - 1, y, deep)
                art.put(x + 2, y, deep)
        for y in range(5, art.h, 5):
            art.dim(art.w // 2, y, .88)

    def lozenge(art):
        """Losange du Royaume du Diamant dans le dos."""
        cx, cy = art.w // 2, 10
        for r, colour in ((6, (150, 122, 70)), (4, (72, 76, 90)), (3, (124, 186, 202))):
            for y in range(-r, r + 1):
                half = (r - abs(y)) * .72
                for x in range(-round(half), round(half) + 1):
                    art.put(cx + x, cy + y, colour)

    def hem(art):
        for x in range(art.w):
            art.put(x, art.h - 2, (124, 106, 78))

    def folds(art):
        for x in range(2, art.w, 4):
            for y in range(art.h // 3, art.h - 2):
                art.dim(x, y, .84)
        hem(art)

    edge = {"north": hem, "south": hem, "east": hem, "west": hem}
    body = [
        box("torse", [-4.0, 12.6, -2.1], [8.0, 11.2, 4.2], skin, art={"north": scar}, faces={"south": coat, "east": coat, "west": coat}),
        # Manteau ouvert : deux pans devant, jamais fermes.
        box("pan droit", [-4.5, 12.0, -2.75], [2.1, 11.4, 5.0], coat, turn=[0, 5, 0], pivot=[-4.5, 18, 2]),
        box("pan gauche", [2.4, 12.0, -2.75], [2.1, 11.4, 5.0], coat, turn=[0, -5, 0], pivot=[4.5, 18, 2]),
        box("revers droit", [-2.75, 12.4, -3.0], [.8, 10.4, .6], lining, turn=[0, 0, -4], pivot=[-2.4, 12, -3]),
        box("revers gauche", [1.95, 12.4, -3.0], [.8, 10.4, .6], lining, turn=[0, 0, 4], pivot=[2.4, 12, -3]),
        box("ceinture", [-4.2, 11.6, -2.4], [8.4, 1.8, 4.8], belt),
        box("boucle", [-1.1, 11.4, -2.8], [2.2, 2.2, .6], gold),
        box("pierre", [-.5, 12.0, -3.05], [1.0, 1.0, .4], gem),
        box("cou", [-1.8, 22.8, -1.7], [3.6, 1.8, 3.4], skin),
        # Grand col de fourrure : la silhouette vient de la.
        box("fourrure dos", [-5.4, 21.6, .9], [10.8, 4.0, 2.7], fur, turn=[-10, 0, 0], pivot=[0, 22, 2]),
        box("fourrure droite", [-6.2, 21.3, -2.9], [3.5, 3.1, 5.6], fur, turn=[0, 0, 14], pivot=[-4, 22, 0]),
        box("fourrure gauche", [2.7, 21.3, -2.9], [3.5, 3.1, 5.6], fur, turn=[0, 0, -14], pivot=[4, 22, 0]),
        box("fourrure pan droit", [-4.4, 17.4, -3.5], [1.9, 5.4, 1.4], fur, turn=[0, 0, 8], pivot=[-3.4, 22, -3]),
        box("fourrure pan gauche", [2.5, 17.4, -3.5], [1.9, 5.4, 1.4], fur, turn=[0, 0, -8], pivot=[3.4, 22, -3]),
        box("chaine pendentif", [-.9, 20.2, -2.45], [1.8, .4, .3], gold),
        box("pendentif", [-.6, 18.7, -2.6], [1.2, 1.2, .5], gem, turn=[0, 0, 45], pivot=[0, 19.3, -2.4]),
    ]
    cape = [box("manteau dos", [-5.0, 11.8, 2.1], [10.0, 10.8, .9], coat, art={"south": lozenge}, faces={"north": lining}),
            box("manteau bas", [-5.3, 3.0, 2.15], [10.6, 9.0, .8], coat, art={"south": folds}, faces={"north": lining})]
    head = [
        box("tete", [-3.9, 24, -3.75], [7.8, 8.0, 7.5], skin, art=visage),
        box("nez", [-.6, 26.0, -4.35], [1.2, 2.2, .8], skin),
        box("oreille droite", [-4.3, 26.6, -.6], [.6, 1.9, 1.4], skin),
        box("oreille gauche", [3.7, 26.6, -.6], [.6, 1.9, 1.4], skin),
        box("bouc", [-.9, 22.9, -4.1], [1.8, 1.7, 1.0], hair),
        # Cheveux ondules mi-longs, raie au milieu, qui tombent en vagues de chaque cote du visage.
        box("calotte", [-4.3, 30.6, -3.95], [8.6, 2.2, 8.3], hair),
        box("raie droite", [-4.7, 30.2, -4.5], [4.5, 2.2, 4.0], hair, turn=[0, 0, 13], pivot=[-.2, 32, -2]),
        box("raie gauche", [.2, 30.2, -4.5], [4.5, 2.2, 4.0], hair, turn=[0, 0, -13], pivot=[.2, 32, -2]),
        box("vague haute droite", [-5.0, 27.4, -4.1], [1.3, 3.9, 4.2], hair, turn=[0, 0, -8], pivot=[-4.4, 31, -2]),
        box("vague haute gauche", [3.7, 27.4, -4.1], [1.3, 3.9, 4.2], hair, turn=[0, 0, 8], pivot=[4.4, 31, -2]),
        box("vague basse droite", [-5.2, 24.2, -3.7], [1.4, 3.8, 3.6], hair, turn=[0, 0, 11], pivot=[-4.6, 28, -2]),
        box("vague basse gauche", [3.8, 24.2, -3.7], [1.4, 3.8, 3.6], hair, turn=[0, 0, -11], pivot=[4.6, 28, -2]),
        box("cote droit", [-4.7, 24.0, -.2], [.9, 7.2, 4.4], hair),
        box("cote gauche", [3.8, 24.0, -.2], [.9, 7.2, 4.4], hair),
        box("nuque", [-4.5, 23.4, 2.7], [9.0, 8.2, 1.7], hair),
        box("ondulation 1", [-4.9, 22.2, 2.9], [3.2, 2.6, 1.9], hair, turn=[-18, 0, 8], pivot=[-3, 24, 3]),
        box("ondulation 2", [-1.6, 21.7, 3.0], [3.2, 3.0, 1.9], hair, turn=[-20, 0, 0], pivot=[0, 24, 3]),
        box("ondulation 3", [1.7, 22.2, 2.9], [3.2, 2.6, 1.9], hair, turn=[-18, 0, -8], pivot=[3, 24, 3]),
    ]
    cuff = [box("manche", [-7.5, 11.2, -2.15], [3.9, 5.4, 4.3], coat, art=edge),
            box("fourrure poignet", [-7.7, 10.4, -2.35], [4.3, 1.5, 4.7], fur),
            box("bague", [-6.95, 9.9, -1.65], [.9, .6, .5], gold)]
    skirt = [box("pan de manteau", [-4.6, 3.6, -1.6], [1.5, 9.0, 4.2], coat, art=edge, turn=[0, 0, -3], pivot=[-4, 12, 0])]
    bones = [bone("root", None, [0, 0, 0], []), bone("body", "root", [0, 13, 0], body),
             bone("cape", "body", [0, 22.4, 2.3], cape), bone("head", "body", [0, 24, 0], head),
             *arms(coat, coat, skin, cuff, flip(cuff), spread=6), *legs(shirt, boot, 5.4, extra=skirt)]
    clips = locomotion(["cape"], stride=24, swing=14, lean=4) + [
        # Geste mou du poignet, comme on chasse une mouche.
        cast("smoke_bind", .95, .42, arm_right=([-70, 0, 46], [-96, -16, 0]), arm_left=([6, 0, -6], [10, 0, -10]),
             body=([-3, 14, 0], [5, -14, 0]), head=([4, -10, -5], [0, 12, 5]), cape=([6, 0, 0], [18, 0, 0])),
        # Il ouvre les bras et souffle.
        cast("smoke_cloud", 1.4, .7, arm_right=([-60, 0, 8], [-52, 0, 62]), arm_left=([-60, 0, -8], [-52, 0, -62]),
             body=([10, 0, 0], [-8, 0, 0]), head=([16, 0, 0], [-14, 0, 0]), cape=([4, 0, 0], [28, 0, 0])),
        cast("smoke_retreat", .7, .25, arm_right=([-40, 0, 20], [-118, -22, 0]), arm_left=([-20, 0, -20], [24, 0, -34]),
             body=([6, 0, 0], [-14, 10, 0]), head=([0, 0, 0], [8, -10, 0]), cape=([10, 0, 0], [52, 0, 0])),
    ]
    build("lotus_whomalt", bones, clips)


# ------------------------------------------------------------------ Mars

def mars():
    skin = ("skin", (222, 204, 192))
    hair = ("hair", (214, 218, 226))
    suit = ("cloth", (40, 42, 54))
    coat = ("cloth", (222, 222, 226))
    navy = ("cloth", (46, 62, 104))
    silver = ("metal", (168, 176, 190))
    boot = ("leather", (54, 56, 70))
    glove = ("leather", (48, 50, 64))
    gem = ("crystal", (92, 222, 210), "glow")
    ore = ("crystal", (128, 214, 216), "glow")
    pale = ("crystal", (196, 240, 242), "glow")

    colours = dict(b=(176, 180, 192), l=(92, 84, 96), e=(126, 238, 228), w=(214, 252, 248), s=(190, 166, 156), m=(150, 116, 112),
                   c=(150, 92, 88), k=(70, 52, 56))
    # Regard vide et lumineux ; une couture descend du front a la machoire, a gauche.
    visage = face([
        "................",
        "................",
        "................",
        "................",
        "..........kck...",
        "...........c....",
        "..bbbb....kck...",
        "...........c....",
        "..llll....llll..",
        "..eewe....ewee..",
        "...ss.....kck...",
        "...........c....",
        ".......ss.kck...",
        "...........c....",
        ".....mmmmm.c....",
        "................",
    ], colours, "ew")

    def seams(art):
        """Coutures d'argent de la combinaison, autour de la pierre."""
        line = (150, 158, 176)
        cx = art.w // 2
        for y in range(art.h):
            art.put(cx - 1 - max(0, 5 - abs(y - 9)), y, line)
            art.put(cx + max(0, 5 - abs(y - 9)), y, line)
        for x in range(2, art.w - 2):
            if x % 3:
                art.put(x, art.h - 5, (104, 110, 130))

    def border(art):
        for x in range(art.w):
            art.put(x, art.h - 2, (46, 62, 104))
            art.put(x, art.h - 3, (150, 158, 176))

    def back(art):
        """Losange de Diamond, en bleu sur le blanc."""
        cx, cy = art.w // 2, 11
        for r, colour in ((7, (46, 62, 104)), (5, (222, 222, 226)), (3, (92, 200, 196))):
            for y in range(-r, r + 1):
                half = round((r - abs(y)) * .72)
                for x in range(-half, half + 1):
                    art.put(cx + x, cy + y, colour)

    edge = {"north": border, "south": border, "east": border, "west": border}
    body = [
        box("torse", [-3.9, 12.6, -2.0], [7.8, 11.2, 4.0], suit, art={"north": seams}),
        # La pierre greffee : c'est elle qui lui donne sa seconde magie.
        box("pierre torse", [-1.2, 17.8, -2.75], [2.4, 2.4, 1.1], gem, turn=[0, 0, 45], pivot=[0, 19, -2.2]),
        box("griffe haute", [-.5, 20.6, -2.5], [1.0, 1.3, .7], silver),
        box("griffe basse", [-.5, 16.1, -2.5], [1.0, 1.3, .7], silver),
        box("manteau droit", [-4.4, 12.2, -2.45], [2.0, 11.3, 4.7], coat),
        box("manteau gauche", [2.4, 12.2, -2.45], [2.0, 11.3, 4.7], coat),
        box("bord droit", [-2.6, 12.2, -2.65], [.6, 11.2, .6], navy),
        box("bord gauche", [2.0, 12.2, -2.65], [.6, 11.2, .6], navy),
        box("ceinture", [-4.15, 11.5, -2.35], [8.3, 1.8, 4.7], navy),
        box("boucle", [-.9, 11.5, -2.75], [1.8, 1.8, .6], silver),
        box("cou", [-1.6, 22.8, -1.5], [3.2, 1.8, 3.0], suit),
        box("col dos", [-3.6, 23.0, 1.3], [7.2, 2.6, 1.0], coat, turn=[-10, 0, 0], pivot=[0, 23, 2]),
        box("col droit", [-4.1, 23.0, -2.2], [1.1, 2.4, 4.1], coat, turn=[0, 0, 12], pivot=[-3.6, 23, 0]),
        box("col gauche", [3.0, 23.0, -2.2], [1.1, 2.4, 4.1], coat, turn=[0, 0, -12], pivot=[3.6, 23, 0]),
    ]
    cape = [box("manteau dos", [-4.7, 11.8, 2.0], [9.4, 11.0, .9], coat, art={"south": back}, faces={"north": navy}),
            box("pan dos droit", [-5.0, 2.6, 2.05], [4.8, 9.4, .8], coat, art={"south": border}, faces={"north": navy}, turn=[0, 0, -3], pivot=[-2, 12, 2]),
            box("pan dos gauche", [.2, 2.6, 2.05], [4.8, 9.4, .8], coat, art={"south": border}, faces={"north": navy}, turn=[0, 0, 3], pivot=[2, 12, 2])]
    head = [
        box("tete", [-3.9, 24, -3.75], [7.8, 8.0, 7.5], skin, art=visage),
        box("nez", [-.45, 26.6, -4.2], [.9, 1.7, .7], skin),
        box("oreille droite", [-4.3, 26.7, -.6], [.6, 1.8, 1.4], skin),
        box("oreille gauche", [3.7, 26.7, -.6], [.6, 1.8, 1.4], skin),
        box("pierre front", [-.85, 29.6, -4.35], [1.7, 1.7, .9], gem, turn=[0, 0, 45], pivot=[0, 30.4, -4]),
        # Cheveux blancs en bataille : des meches courtes qui partent dans tous les sens.
        box("calotte", [-4.2, 30.6, -3.8], [8.4, 2.2, 8.0], hair),
        box("meche front 1", [-4.5, 28.6, -4.6], [1.8, 3.8, 1.6], hair, turn=[-8, 0, 12], pivot=[-3.4, 32, -4]),
        box("meche front 2", [-2.7, 30.0, -4.9], [1.7, 2.8, 1.6], hair, turn=[-12, 0, -14], pivot=[-1.8, 32, -4]),
        box("meche front 3", [1.0, 29.8, -4.9], [1.7, 3.0, 1.6], hair, turn=[-12, 0, 16], pivot=[1.8, 32, -4]),
        box("meche front 4", [2.7, 28.4, -4.6], [1.8, 4.0, 1.6], hair, turn=[-8, 0, -12], pivot=[3.4, 32, -4]),
        box("epi 1", [-4.0, 31.6, -3.0], [2.4, 3.4, 2.4], hair, turn=[14, 0, 26], pivot=[-2.8, 32, -2]),
        box("epi 2", [-1.0, 32.0, -3.4], [2.2, 3.4, 2.2], hair, turn=[-16, 0, -6], pivot=[0, 32, -2]),
        box("epi 3", [1.8, 31.6, -2.6], [2.4, 3.2, 2.4], hair, turn=[8, 0, -28], pivot=[3, 32, -2]),
        box("epi 4", [-2.8, 31.4, .6], [2.4, 3.6, 2.6], hair, turn=[-34, 0, 14], pivot=[-1.6, 32, 2]),
        box("epi 5", [.6, 31.4, .4], [2.4, 3.8, 2.6], hair, turn=[-30, 0, -16], pivot=[1.8, 32, 2]),
        box("epi 6", [-1.2, 30.6, 2.4], [2.4, 3.4, 2.4], hair, turn=[-62, 0, 0], pivot=[0, 31, 3]),
        box("tempe droite", [-4.6, 26.8, -2.8], [.9, 4.8, 5.0], hair),
        box("tempe gauche", [3.7, 26.8, -2.8], [.9, 4.8, 5.0], hair),
        box("nuque", [-4.1, 25.6, 2.85], [8.2, 5.4, 1.6], hair),
        box("pointe nuque 1", [-4.0, 23.6, 2.8], [2.3, 2.8, 1.6], hair, turn=[-16, 0, 14], pivot=[-2.8, 26, 3]),
        box("pointe nuque 2", [-1.2, 23.0, 2.9], [2.3, 3.2, 1.6], hair, turn=[-20, 0, 0], pivot=[0, 26, 3]),
        box("pointe nuque 3", [1.7, 23.6, 2.8], [2.3, 2.8, 1.6], hair, turn=[-16, 0, -14], pivot=[2.8, 26, 3]),
    ]
    sleeve = [box("manche", [-7.45, 17.2, -2.0], [3.8, 5.6, 4.0], coat, art=edge),
              box("brassard", [-7.35, 11.4, -1.95], [3.6, 2.8, 3.9], silver)]
    left = flip(sleeve) + [
        box("spaliere", [3.6, 21.2, -2.5], [4.6, 2.2, 5.0], silver, turn=[0, 0, -10], pivot=[5, 22, 0]),
        box("spaliere basse", [5.6, 19.0, -2.4], [2.6, 2.6, 4.8], silver, turn=[0, 0, -6], pivot=[6, 21, 0]),
        box("pierre epaule", [6.6, 22.0, -.8], [1.5, 1.5, 1.6], gem, turn=[0, 0, 35], pivot=[7.3, 22.7, 0])]
    # Epee de cristal, tenue pointe en avant dans l'axe du poing.
    sword = [
        box("poignee", [-6.0, 9.75, -2.7], [.9, .9, 3.8], glove),
        box("pommeau", [-6.2, 9.55, 1.0], [1.3, 1.3, .9], gem),
        box("garde", [-7.5, 9.6, -3.4], [3.9, 1.2, .8], silver),
        box("garde droite", [-8.1, 9.7, -4.4], [1.0, 1.0, 1.7], ore, turn=[0, 24, 0], pivot=[-7.4, 10.2, -3.2]),
        box("garde gauche", [-3.8, 9.7, -4.4], [1.0, 1.0, 1.7], ore, turn=[0, -24, 0], pivot=[-3.7, 10.2, -3.2]),
        box("lame", [-6.7, 9.85, -15.4], [2.3, .7, 12.2], ore),
        box("arete", [-5.95, 9.6, -16.2], [.8, 1.2, 12.8], pale),
        box("lame pointe", [-6.3, 9.88, -18.0], [1.5, .64, 2.7], pale),
        box("eclat 1", [-7.2, 9.9, -10.4], [1.1, .6, 3.4], ore, turn=[0, 13, 0], pivot=[-6.6, 10.2, -7]),
        box("eclat 2", [-5.0, 9.9, -13.2], [1.1, .6, 3.0], ore, turn=[0, -13, 0], pivot=[-5, 10.2, -10])]
    skirt = [box("pan avant", [-4.5, 4.0, -2.2], [1.7, 8.2, 4.3], coat, art=edge, turn=[0, 0, -2], pivot=[-4, 12, 0]),
             box("genouillere", [-3.6, 5.4, -2.5], [3.2, 2.0, .9], silver)]
    # Armure de cristal : ces os ne sont dessines que pendant le sort.
    plate = [
        box("cuirasse droite", [-4.9, 13.6, -3.3], [3.5, 9.0, 1.2], ore, turn=[0, 12, -5], pivot=[-3, 18, -3]),
        box("cuirasse gauche", [1.4, 13.6, -3.3], [3.5, 9.0, 1.2], ore, turn=[0, -12, 5], pivot=[3, 18, -3]),
        box("pointe droite", [-5.0, 12.2, -3.7], [1.6, 5.4, 1.2], pale, turn=[6, 0, 16], pivot=[-4, 14, -3]),
        box("pointe gauche", [3.4, 12.2, -3.7], [1.6, 5.4, 1.2], pale, turn=[6, 0, -16], pivot=[4, 14, -3]),
        box("dos", [-4.4, 14.0, 2.9], [8.8, 8.8, 1.1], ore),
        box("gorgerin", [-3.4, 22.4, -3.3], [6.8, 1.6, 1.3], pale),
        box("crete dos 1", [-3.4, 18.0, 3.6], [1.8, 6.6, 1.6], pale, turn=[-34, 0, 16], pivot=[-2.4, 19, 4]),
        box("crete dos 2", [1.6, 18.0, 3.6], [1.8, 6.6, 1.6], pale, turn=[-34, 0, -16], pivot=[2.4, 19, 4]),
    ]
    guard = [
        box("epauliere", [-8.2, 20.2, -2.9], [4.6, 3.6, 5.8], ore, turn=[0, 0, 14], pivot=[-5.6, 22, 0]),
        box("pic epaule 1", [-8.4, 22.4, -1.9], [1.7, 4.6, 1.7], pale, turn=[0, 0, 34], pivot=[-7, 23, -1]),
        box("pic epaule 2", [-7.6, 22.6, .4], [1.5, 3.8, 1.5], pale, turn=[-14, 0, 20], pivot=[-7, 23, 1]),
        box("gantelet", [-7.9, 10.8, -2.6], [4.7, 4.8, 5.2], ore),
        box("pic coude", [-8.6, 14.0, .2], [1.5, 3.6, 1.5], pale, turn=[-18, 0, 26], pivot=[-7.4, 14.6, 1]),
    ]
    greave = [box("jambiere", [-4.3, 1.6, -3.0], [4.4, 5.6, 5.4], ore),
              box("pic genou", [-2.9, 6.4, -3.7], [1.6, 3.4, 1.4], pale, turn=[12, 0, 0], pivot=[-2, 7, -3])]
    bones = [bone("root", None, [0, 0, 0], []), bone("body", "root", [0, 13, 0], body),
             bone("cape", "body", [0, 22.4, 2.2], cape), bone("head", "body", [0, 24, 0], head),
             *arms(coat, suit, glove, sleeve, left, spread=5), *legs(suit, boot, 5.8, extra=skirt),
             bone("weapon", "arm_right", [-5.55, 10.2, -.6], sword),
             bone("crystal_body", "body", [0, 18, 0], plate),
             bone("crystal_right", "arm_right", [-5.1, 21.6, 0], guard), bone("crystal_left", "arm_left", [5.1, 21.6, 0], flip(guard)),
             bone("crystal_leg_right", "leg_right", [-1.9, 12.6, 0], greave), bone("crystal_leg_left", "leg_left", [1.9, 12.6, 0], flip(greave))]
    clips = locomotion(["cape"], stride=25, swing=15, lean=3) + [
        # Il plante la lame dans le sol, les pics filent devant lui.
        cast("crystal_spikes", 1.15, .7, arm_right=([-150, 0, 14], [-34, 0, -6]), arm_left=([-28, 0, -20], [16, 0, -22]),
             body=([-10, 12, 0], [22, -8, 0]), head=([-6, 0, 0], [-14, 6, 0]), weapon=([0, 0, 0], [62, 0, 0]), cape=([4, 0, 0], [30, 0, 0])),
        # La lame geante : levee a deux mains, puis abattue.
        cast("crystal_harpe", 1.5, 1.0, arm_right=([-176, 0, 10], [-52, 0, 8]), arm_left=([-172, 0, -22], [-54, 24, -4]),
             body=([-14, 0, 0], [20, 0, 0]), head=([-12, 0, 0], [-10, 0, 0]), weapon=([-12, 0, 0], [0, 0, 0]), cape=([0, 0, 0], [40, 0, 0])),
        cast("crystal_armor", .95, .45, arm_right=([-46, 34, 10], [-6, 0, 48]), arm_left=([-46, -34, -10], [-6, 0, -48]),
             body=([14, 0, 0], [-8, 0, 0]), head=([20, 0, 0], [-10, 0, 0]), cape=([6, 0, 0], [22, 0, 0])),
        # Main sur la pierre : il s'accorde un instant, c'est le moment de le frapper.
        clip("phoenix_flame", 1.9, arm_left=[(0, [0, 0, 0]), (.3, [-64, 42, 0]), (1.45, [-64, 42, 0]), (1.6, [-20, 0, -60]), (1.9, [0, 0, 0])],
             arm_right=[(0, [0, 0, 0]), (.3, [10, 0, 16]), (1.45, [10, 0, 20]), (1.6, [0, 0, 56]), (1.9, [0, 0, 0])],
             body=[(0, [0, 0, 0]), (.3, [12, 0, 0]), (1.45, [10, 0, 0]), (1.6, [-10, 0, 0]), (1.9, [0, 0, 0])],
             head=[(0, [0, 0, 0]), (.3, [18, 0, 0]), (1.45, [14, 0, 0]), (1.6, [-14, 0, 0]), (1.9, [0, 0, 0])]),
    ]
    build("mars", bones, clips, glowmask=True, bounds=(4, 3.5, (0, 1.25, 0)))


# ------------------------------------------------------------------ Attaque de la capitale (docs/gameplay/ATTAQUE_CAPITALE.md)

def eye_hood(robe, trim_, inner):
    """Capuche rabattue sur les epaules des mages de l'Oeil, et pelerine marquee du soleil de minuit."""
    def hem(art):
        for x in range(art.w):
            art.put(x, art.h - 2, trim_[1])
    hood = [box("capuche dos", [-4.6, 21.4, 1.6], [9.2, 4.4, 2.2], robe, turn=[-18, 0, 0], pivot=[0, 22.6, 2]),
            box("capuche droite", [-5.0, 21.6, -1.6], [1.4, 2.6, 3.6], robe, turn=[0, 0, 18], pivot=[-4, 22.6, 0]),
            box("capuche gauche", [3.6, 21.6, -1.6], [1.4, 2.6, 3.6], robe, turn=[0, 0, -18], pivot=[4, 22.6, 0])]
    cape = [box("pelerine", [-5.0, 12.2, 2.3], [10.0, 10.6, .8], robe, art={"south": midnight_sun}, faces={"north": inner}),
            box("pelerine bas", [-5.2, 3.6, 2.35], [10.4, 8.6, .7], robe, art={"south": hem}, faces={"north": inner})]
    return hood, cape, hem


def rades():
    """Rades Spirito : necromancien maigre, visage recousu, yeux d'un vert de feu follet, manteau de l'Oeil use."""
    skin = ("skin", (206, 196, 186))
    hair = ("hair", (54, 46, 70))
    robe = ("cloth", (70, 74, 82))
    inner = ("cloth", (34, 32, 40))
    trim_ = ("flat", (126, 196, 162))
    strap = ("leather", (52, 40, 36))
    bandage = ("cloth", (214, 206, 186))
    boot = ("leather", (40, 36, 40))
    bone_ = ("flat", (216, 210, 190))

    colours = dict(b=(50, 42, 62), d=(118, 96, 120), e=(146, 236, 186), k=(24, 30, 28), s=(178, 164, 156), m=(110, 74, 80),
                   t=(140, 70, 76), w=(236, 230, 220))
    # Cernes profonds, pupilles vertes qui luisent dans le noir, et la couture qui lui barre le visage.
    visage = face([
        "................",
        "................",
        "................",
        "................",
        "................",
        "..bbb......bbb..",
        "................",
        "..kkkk....kkkk..",
        "..kewk....kwek..",
        "..dddd....dddd..",
        ".t.t.t.t........",
        "t.t.t.t.ss......",
        "................",
        "....mmmmmmm.....",
        "......t.t.......",
        "................",
    ], colours, glow="e")

    def ribs(art):
        """Cotes peintes a la craie sur le plastron : il porte la mort sur lui."""
        for y in range(3, art.h - 4, 3):
            art.line(1, y, art.w // 2 - 1, y + 1, bone_[1])
            art.line(art.w - 2, y, art.w // 2, y + 1, bone_[1])
        art.rect(art.w // 2 - 1, 2, 2, art.h - 6, bone_[1])

    hood, cape, hem = eye_hood(robe, trim_, inner)
    edge = {"north": hem, "south": hem, "east": hem, "west": hem}
    body = [
        box("torse", [-3.8, 12.6, -2.0], [7.6, 11.2, 4.0], robe, faces={"north": inner}, art={"north": ribs}),
        box("bretelle droite", [-3.4, 13.0, -2.35], [1.1, 10.6, .5], strap, turn=[0, 0, -22], pivot=[-2, 18, -2]),
        box("bretelle gauche", [2.3, 13.0, -2.35], [1.1, 10.6, .5], strap, turn=[0, 0, 22], pivot=[2, 18, -2]),
        box("ceinture", [-4.1, 11.6, -2.4], [8.2, 1.8, 4.8], strap),
        box("crane", [-1.2, 10.6, -3.1], [2.4, 2.2, 1.0], bone_),
        box("cou", [-1.6, 22.8, -1.5], [3.2, 1.8, 3.0], skin),
        *hood,
    ]
    head = [
        box("tete", [-3.8, 24, -3.6], [7.6, 8.0, 7.2], skin, art=visage),
        box("nez", [-.5, 26.4, -4.1], [1.0, 1.8, .6], skin),
        box("oreille droite", [-4.2, 26.6, -.6], [.6, 1.9, 1.4], skin),
        box("oreille gauche", [3.6, 26.6, -.6], [.6, 1.9, 1.4], skin),
        # Cheveux en bataille, une longue meche qui tombe sur l'oeil gauche.
        box("calotte", [-4.2, 30.4, -3.9], [8.4, 2.3, 8.2], hair),
        box("epi 1", [-4.0, 31.6, -2.4], [2.4, 2.6, 2.4], hair, turn=[-20, 0, 24], pivot=[-3, 32, -1]),
        box("epi 2", [-.9, 32.2, -1.0], [2.2, 2.8, 2.4], hair, turn=[-24, 0, -6], pivot=[0, 32, 0]),
        box("epi 3", [1.8, 31.6, -2.0], [2.4, 2.4, 2.4], hair, turn=[-14, 0, -26], pivot=[3, 32, -1]),
        box("epi 4", [-1.6, 31.4, 1.6], [3.2, 2.6, 2.6], hair, turn=[30, 0, 0], pivot=[0, 32, 2]),
        box("meche", [.6, 26.8, -4.4], [2.8, 4.4, .8], hair, turn=[0, 0, -10], pivot=[1.6, 31, -4]),
        box("nuque", [-4.1, 24.6, 2.4], [8.2, 6.6, 1.6], hair),
        box("tempe droite", [-4.3, 26.8, -3.2], [.8, 4.2, 6.0], hair),
        box("tempe gauche", [3.5, 26.8, -3.2], [.8, 4.2, 6.0], hair),
    ]
    # Bras droit bande jusqu'a l'epaule : c'est la main qui leve les morts.
    wraps = [box("bandage", [-7.4, 11.4, -1.95], [3.6, 10.8, 3.9], bandage, art={"north": lambda a: [a.line(0, y, a.w - 1, y + 2, (170, 160, 140)) for y in range(0, a.h, 3)]})]
    cuff = [box("manche", [-7.5, 15.0, -2.1], [3.9, 6.8, 4.2], robe, art=edge)]
    skirt = [box("pan de manteau", [-4.3, 2.8, -2.3], [4.2, 9.8, 4.6], robe, art=edge, turn=[0, 0, -3], pivot=[-4, 12, 0])]
    bones = [bone("root", None, [0, 0, 0], []), bone("body", "root", [0, 13, 0], body),
             bone("cape", "body", [0, 22.6, 2.3], cape), bone("head", "body", [0, 24, 0], head),
             *arms(robe, robe, skin, wraps, flip(cuff), spread=5), *legs(inner, boot, 5.0, width=3.5, extra=skirt)]
    clips = locomotion(["cape"], stride=22, swing=10, lean=6) + [
        # Doigt tendu vers la cible : le spectre part de la main bandee.
        cast("wraith_spectre", 1.2, .55, arm_right=([-110, 30, 20], [-92, -4, 0]), arm_left=([0, 0, -8], [10, 0, -14]),
             body=([-4, 16, 0], [6, -12, 0]), head=([-6, -10, 0], [4, 8, 0]), cape=([4, 0, 0], [16, 0, 0])),
        # Paumes vers le sol, il appuie : les mains sortent sous la cible.
        cast("dead_hands", 1.3, .72, arm_right=([-100, 0, 18], [-40, 0, 14]), arm_left=([-100, 0, -18], [-40, 0, -14]),
             body=([-8, 0, 0], [18, 0, 0]), head=([-10, 0, 0], [16, 0, 0]), cape=([2, 0, 0], [26, 0, 0])),
        # Bras leves, doigts ouverts : il tire ses morts hors de terre.
        cast("raise_the_dead", 1.6, .96, arm_right=([-30, 0, 40], [-168, 0, 26]), arm_left=([-30, 0, -40], [-168, 0, -26]),
             body=([12, 0, 0], [-14, 0, 0]), head=([20, 0, 0], [-24, 0, 0]), cape=([4, 0, 0], [34, 0, 0])),
    ]
    build("rades_spirito", bones, clips, glowmask=True)


def valtos():
    """Valtos : silhouette longue et calme, echarpe jusqu'au nez, manteau sombre double de violet."""
    skin = ("skin", (218, 188, 164))
    hair = ("hair", (40, 46, 70))
    coat = ("cloth", (44, 46, 64))
    lining = ("cloth", (112, 86, 168))
    scarf = ("cloth", (194, 188, 176))
    trim_ = ("flat", (156, 124, 232))
    glove = ("leather", (30, 30, 40))
    boot = ("leather", (34, 34, 44))
    silver = ("metal", (178, 182, 196))

    colours = dict(b=(36, 40, 60), l=(60, 56, 72), w=(232, 230, 236), i=(132, 104, 204), p=(22, 18, 34), s=(196, 166, 144))
    # Il ne montre que ses yeux, mi-clos, toujours un peu ennuyes.
    visage = face([
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "..bbbb....bbbb..",
        "................",
        "..llll....llll..",
        "..wipw....wpiw..",
        "................",
        "........s.......",
        "................",
        "................",
        "................",
        "................",
    ], colours)

    def gates(art):
        """Trois anneaux violets brodes dans le dos : les portes de sa magie."""
        for cx, cy, r in ((art.w // 2, 8, 4), (art.w // 2 - 5, 15, 2), (art.w // 2 + 5, 15, 2)):
            for k in range(24):
                a = k * 6.283 / 24
                art.put(cx + round(r * __import__("math").cos(a)), cy + round(r * __import__("math").sin(a)), trim_[1])

    def hem(art):
        for x in range(art.w):
            art.put(x, art.h - 2, trim_[1])

    edge = {"north": hem, "south": hem, "east": hem, "west": hem}
    body = [
        box("torse", [-4.0, 12.6, -2.1], [8.0, 11.2, 4.2], coat),
        box("fermeture", [-.4, 12.8, -2.4], [.8, 10.6, .4], silver),
        box("ceinture", [-4.2, 11.6, -2.4], [8.4, 1.6, 4.8], glove),
        box("cou", [-1.7, 22.8, -1.6], [3.4, 1.8, 3.2], skin),
        # Echarpe enroulee haut : elle cache la bouche, un pan flotte dans le dos.
        box("echarpe", [-4.4, 22.4, -2.8], [8.8, 3.6, 5.8], scarf),
        box("pan d'echarpe", [-3.8, 14.6, 2.2], [2.4, 8.4, .7], scarf, turn=[12, 0, -6], pivot=[-2.6, 23, 2.4]),
        box("epaule droite", [-6.2, 21.0, -2.6], [3.6, 2.6, 5.2], coat, turn=[0, 0, 12], pivot=[-4, 22, 0]),
        box("epaule gauche", [2.6, 21.0, -2.6], [3.6, 2.6, 5.2], coat, turn=[0, 0, -12], pivot=[4, 22, 0]),
    ]
    cape = [box("manteau dos", [-5.0, 11.6, 2.1], [10.0, 10.8, .9], coat, art={"south": gates}, faces={"north": lining}),
            box("manteau bas", [-5.4, .8, 2.15], [10.8, 11.0, .8], coat, art={"south": hem}, faces={"north": lining})]
    head = [
        box("tete", [-3.9, 24, -3.7], [7.8, 8.0, 7.4], skin, art=visage),
        box("echarpe haute", [-4.1, 24.0, -4.0], [8.2, 2.6, 7.9], scarf),
        box("oreille droite", [-4.3, 26.8, -.6], [.6, 1.9, 1.4], skin),
        box("oreille gauche", [3.7, 26.8, -.6], [.6, 1.9, 1.4], skin),
        # Cheveux lisses tires en arriere, deux longues meches devant les oreilles.
        box("calotte", [-4.2, 30.6, -3.9], [8.4, 2.0, 8.2], hair),
        box("arriere", [-4.1, 25.0, 2.5], [8.2, 7.2, 1.7], hair),
        box("queue", [-1.0, 18.6, 3.2], [2.0, 7.2, 1.4], hair, turn=[10, 0, 0], pivot=[0, 26, 3.4]),
        box("meche droite", [-4.5, 24.4, -2.8], [.9, 7.4, 1.6], hair),
        box("meche gauche", [3.6, 24.4, -2.8], [.9, 7.4, 1.6], hair),
        box("frange", [-3.6, 29.8, -4.3], [7.2, 1.4, 1.0], hair),
    ]
    cuff = [box("manche", [-7.5, 11.0, -2.1], [3.9, 5.6, 4.2], coat, art=edge),
            box("revers", [-7.6, 10.6, -2.2], [4.1, .8, 4.4], lining)]
    skirt = [box("pan de manteau", [-4.5, 1.0, -2.6], [4.5, 11.0, 5.2], coat, art=edge, turn=[0, 0, -2], pivot=[-4, 12, 0])]
    bones = [bone("root", None, [0, 0, 0], []), bone("body", "root", [0, 13, 0], body),
             bone("cape", "body", [0, 22.4, 2.3], cape), bone("head", "body", [0, 24, 0], head),
             *arms(coat, coat, glove, cuff, flip(cuff), spread=4), *legs(coat, boot, 5.6, width=3.5, extra=skirt)]
    clips = locomotion(["cape"], stride=22, swing=8, lean=1) + [
        # Deux doigts leves, sans regarder : une porte s'ouvre ailleurs.
        cast("gate_shot", 1.0, .45, arm_right=([-60, 0, 20], [-118, -10, 10]), arm_left=([4, 0, -6], [8, 0, -8]),
             body=([0, 10, 0], [0, -6, 0]), head=([0, -6, 0], [-4, 4, 0]), cape=([3, 0, 0], [12, 0, 0])),
        # Il ouvre les deux mains en cercle : cinq portes autour de la cible.
        cast("gate_barrage", 1.4, .8, arm_right=([-90, 0, 30], [-80, 0, 80]), arm_left=([-90, 0, -30], [-80, 0, -80]),
             body=([6, 0, 0], [-6, 0, 0]), head=([6, 0, 0], [-10, 0, 0]), cape=([4, 0, 0], [26, 0, 0])),
        # Pas de cote dans sa porte : bras croises, il disparait.
        cast("gate_step", .5, .16, arm_right=([-40, 30, 30], [-60, 40, 46]), arm_left=([-40, -30, -30], [-60, -40, -46]),
             body=([4, 0, 0], [8, 30, 0]), head=([0, 0, 0], [0, -20, 0]), cape=([10, 0, 0], [40, 0, 0])),
    ]
    build("valtos", bones, clips)


def sally():
    """Sally : petite chercheuse aux couettes lilas, lunettes rondes sur le front, blouse tachee de gelee."""
    skin = ("skin", (236, 210, 192))
    hair = ("hair", (196, 172, 222))
    coat = ("cloth", (232, 232, 226))
    inner = ("cloth", (76, 66, 92))
    gel = ("crystal", (120, 214, 104))
    glass = ("crystal", (176, 226, 236))
    frame = ("metal", (150, 120, 76))
    boot = ("leather", (88, 70, 60))
    stocking = ("cloth", (58, 50, 70))

    colours = dict(b=(150, 120, 176), l=(70, 50, 70), w=(250, 248, 244), i=(110, 196, 96), p=(30, 40, 26), s=(214, 180, 166),
                   m=(176, 92, 100), r=(240, 170, 170))
    # Grands yeux ronds et grand sourire : tout l'interesse, l'adversaire surtout.
    visage = face([
        "................",
        "................",
        "................",
        "................",
        "................",
        "..bb........bb..",
        "................",
        "..llll....llll..",
        ".lwiil....liiwl.",
        ".lwppl....lppwl.",
        "..llll....llll..",
        ".rr....ss....rr.",
        "................",
        "....mmmmmmmm....",
        ".....m....m.....",
        "......mmmm......",
    ], colours)

    def stains(art):
        """Taches de gelee verte sur la blouse."""
        import random as _r
        rnd = _r.Random(art.w * 31 + art.h)
        for _ in range(max(2, art.w * art.h // 40)):
            x, y = rnd.randrange(art.w), rnd.randrange(art.h)
            for dx, dy in ((0, 0), (1, 0), (0, 1), (-1, 0), (0, 2)):
                art.put(x + dx, y + dy, (120, 214, 104))

    def hem(art):
        for x in range(art.w):
            art.put(x, art.h - 2, (186, 186, 180))

    edge = {"north": stains, "south": stains, "east": hem, "west": hem}
    body = [
        box("torse", [-3.7, 12.6, -1.9], [7.4, 10.8, 3.8], inner),
        box("blouse droite", [-4.2, 11.0, -2.4], [3.6, 12.6, 4.8], coat, art={"north": stains}),
        box("blouse gauche", [.6, 11.0, -2.4], [3.6, 12.6, 4.8], coat, art={"north": stains}),
        box("blouse dos", [-4.2, 11.0, .4], [8.4, 12.6, 2.0], coat, art={"south": stains}),
        box("fiole", [2.0, 12.2, -2.9], [1.0, 2.0, 1.0], gel),
        box("cou", [-1.5, 22.6, -1.4], [3.0, 1.8, 2.8], skin),
        box("col droit", [-4.0, 22.2, -2.6], [3.0, 1.6, 1.4], coat, turn=[0, 0, 14], pivot=[-2, 23, -2]),
        box("col gauche", [1.0, 22.2, -2.6], [3.0, 1.6, 1.4], coat, turn=[0, 0, -14], pivot=[2, 23, -2]),
    ]
    cape = [box("blouse bas", [-4.6, 2.6, 2.0], [9.2, 9.0, .7], coat, art={"south": stains, "north": hem})]
    head = [
        box("tete", [-3.9, 24, -3.7], [7.8, 7.8, 7.4], skin, art=visage),
        box("nez", [-.4, 26.4, -4.0], [.8, 1.2, .5], skin),
        box("oreille droite", [-4.3, 26.6, -.6], [.6, 1.8, 1.4], skin),
        box("oreille gauche", [3.7, 26.6, -.6], [.6, 1.8, 1.4], skin),
        box("calotte", [-4.2, 30.2, -3.9], [8.4, 2.3, 8.2], hair),
        box("frange", [-4.0, 29.0, -4.3], [8.0, 1.8, 1.2], hair),
        box("arriere", [-4.1, 24.4, 2.5], [8.2, 7.4, 1.6], hair),
        box("tempe droite", [-4.3, 25.6, -3.0], [.8, 5.0, 5.6], hair),
        box("tempe gauche", [3.5, 25.6, -3.0], [.8, 5.0, 5.6], hair),
        # Deux couettes hautes qui retombent jusqu'aux epaules.
        box("couette droite", [-7.4, 22.0, -.8], [2.4, 8.6, 2.4], hair, turn=[0, 0, -14], pivot=[-5, 30, 0]),
        box("couette gauche", [5.0, 22.0, -.8], [2.4, 8.6, 2.4], hair, turn=[0, 0, 14], pivot=[5, 30, 0]),
        box("noeud droit", [-5.6, 29.4, -1.0], [1.6, 1.6, 2.8], inner),
        box("noeud gauche", [4.0, 29.4, -1.0], [1.6, 1.6, 2.8], inner),
        # Lunettes de laboratoire relevees sur le front.
        box("sangle", [-4.35, 30.2, -4.1], [8.7, .8, 8.4], frame),
        box("verre droit", [-3.4, 29.6, -4.7], [2.6, 2.2, .8], glass),
        box("verre gauche", [.8, 29.6, -4.7], [2.6, 2.2, .8], glass),
    ]
    cuff = [box("manche", [-7.6, 10.6, -2.2], [4.1, 6.4, 4.4], coat, art=edge)]
    legs_extra = [box("chaussette", [-3.8, 4.6, -1.95], [3.4, 2.0, 3.9], stocking)]
    bones = [bone("root", None, [0, 0, 0], []), bone("body", "root", [0, 13, 0], body),
             bone("cape", "body", [0, 22.4, 2.3], cape), bone("head", "body", [0, 24, 0], head),
             *arms(coat, coat, skin, cuff, flip(cuff), spread=6), *legs(skin, boot, 4.6, width=3.3, extra=legs_extra)]
    clips = locomotion(["cape"], stride=30, swing=26, lean=4) + [
        # Lancer par en dessous, comme une balle : la salamandre gluante.
        cast("sticky_salamander", 1.0, .46, arm_right=([40, 0, 20], [-120, 0, 8]), arm_left=([-20, 0, -10], [20, 0, -16]),
             body=([10, 14, 0], [-8, -12, 0]), head=([4, -10, 0], [-4, 8, 0]), cape=([4, 0, 0], [20, 0, 0])),
        # Deux mains vers le sol : la flaque s'etend sous la cible.
        cast("gel_pool", 1.2, .64, arm_right=([-60, 0, 14], [-30, 0, 30]), arm_left=([-60, 0, -14], [-30, 0, -30]),
             body=([-4, 0, 0], [16, 0, 0]), head=([-4, 0, 0], [20, 0, 0]), cape=([2, 0, 0], [24, 0, 0])),
        # Bras serres, elle se recroqueville dans sa coque.
        cast("gel_shell", .8, .3, arm_right=([-30, 20, 10], [-70, 50, 20]), arm_left=([-30, -20, -10], [-70, -50, -20]),
             body=([6, 0, 0], [16, 0, 0]), head=([4, 0, 0], [14, 0, 0]), cape=([4, 0, 0], [12, 0, 0])),
    ]
    build("sally", bones, clips)


def catherine():
    """Catherine : sorciere au visage trop lisse, longs cheveux gris cendre, grand chapeau et robe lie-de-vin."""
    skin = ("skin", (232, 214, 204))
    hair = ("hair", (178, 172, 168))
    dress = ("cloth", (88, 36, 52))
    dark = ("cloth", (36, 26, 34))
    lace = ("flat", (210, 196, 180))
    boot = ("leather", (40, 30, 34))
    gold = ("metal", (176, 140, 78))
    ember = ("crystal", (236, 120, 54))

    colours = dict(b=(120, 112, 110), l=(40, 28, 36), w=(240, 236, 232), i=(170, 70, 60), s=(210, 180, 170), m=(150, 40, 60),
                   d=(196, 170, 164))
    # Regard en amande, levres sombres, sourire qui ne monte pas aux yeux.
    visage = face([
        "................",
        "................",
        "................",
        "................",
        "................",
        "..bbbb....bbbb..",
        "................",
        ".lllll....lllll.",
        "..lwil....liwl..",
        "...dd......dd...",
        "................",
        ".......s........",
        "................",
        ".....mmmmmm.....",
        "......mmmm......",
        "................",
    ], colours)

    def ash_hem(art):
        """Bas de robe brule : il part en cendre."""
        for x in range(art.w):
            depth = 2 + (x * 7) % 4
            for y in range(art.h - depth, art.h):
                art.put(x, y, (70, 64, 62) if (x + y) % 3 else (120, 112, 108))

    edge = {"north": ash_hem, "south": ash_hem, "east": ash_hem, "west": ash_hem}
    body = [
        box("corsage", [-3.8, 12.6, -2.0], [7.6, 11.2, 4.0], dress),
        box("lacage", [-.9, 13.0, -2.3], [1.8, 8.6, .4], lace),
        box("ceinture", [-4.0, 12.2, -2.3], [8.0, 1.4, 4.6], dark),
        box("broche", [-.8, 21.2, -2.5], [1.6, 1.6, .5], ember),
        box("cou", [-1.4, 22.8, -1.4], [2.8, 1.8, 2.8], skin),
        box("col", [-4.0, 22.0, -2.3], [8.0, 1.6, 4.6], lace),
        # Jupe longue qui s'evase : la silhouette de sorciere vient d'elle et du chapeau.
        box("jupe", [-4.8, 3.2, -2.9], [9.6, 9.6, 5.8], dress, art=edge),
    ]
    cape = [box("cheveux dos", [-4.4, 8.4, 2.0], [8.8, 16.0, 1.4], hair)]
    head = [
        box("tete", [-3.8, 24, -3.6], [7.6, 8.0, 7.2], skin, art=visage),
        box("nez", [-.4, 26.6, -4.0], [.8, 1.6, .5], skin),
        box("calotte", [-4.2, 30.4, -3.9], [8.4, 2.0, 8.2], hair),
        box("tempe droite", [-4.4, 23.0, -3.2], [.9, 8.4, 6.6], hair),
        box("tempe gauche", [3.5, 23.0, -3.2], [.9, 8.4, 6.6], hair),
        box("nuque", [-4.2, 22.4, 2.4], [8.4, 9.2, 1.6], hair),
        box("raie", [-3.8, 29.6, -4.2], [3.4, 1.6, 1.0], hair, turn=[0, 0, 10], pivot=[-.4, 31, -4]),
        # Grand chapeau pointu a large bord, la pointe qui retombe en arriere.
        box("bord", [-7.6, 31.8, -7.4], [15.2, .8, 15.0], dark),
        box("cone 1", [-4.6, 32.6, -4.4], [9.2, 3.2, 8.8], dark),
        box("ruban", [-4.75, 32.6, -4.55], [9.5, 1.0, 9.1], dress),
        box("cone 2", [-3.4, 35.6, -3.0], [6.8, 3.0, 6.6], dark, turn=[-8, 0, 0], pivot=[0, 35.6, 0]),
        box("cone 3", [-2.2, 38.2, -1.2], [4.4, 2.8, 4.4], dark, turn=[-22, 0, 0], pivot=[0, 38, 0]),
        box("pointe", [-1.1, 40.0, 1.6], [2.2, 2.6, 2.2], dark, turn=[-44, 0, 0], pivot=[0, 40, 1]),
    ]
    sleeve = [box("manche evasee", [-7.9, 9.8, -2.4], [4.4, 5.6, 4.8], dress, art=edge),
              box("bague", [-6.9, 9.9, -1.6], [.9, .6, .5], gold)]
    bones = [bone("root", None, [0, 0, 0], []), bone("body", "root", [0, 13, 0], body),
             bone("cape", "body", [0, 23.6, 2.2], cape), bone("head", "body", [0, 24, 0], head),
             *arms(dress, dress, skin, sleeve, flip(sleeve[:1]), spread=5), *legs(dark, boot, 3.6, width=3.4)]
    clips = locomotion(["cape"], stride=18, swing=10, lean=2) + [
        # Souffle sur sa paume : la cendre maudite part vers la cible.
        cast("cursed_ash", 1.1, .52, arm_right=([-100, -30, 0], [-90, 10, 0]), arm_left=([0, 0, -6], [6, 0, -10]),
             body=([4, 14, 0], [-4, -10, 0]), head=([10, -14, 0], [-4, 6, 0]), cape=([4, 0, 0], [14, 0, 0])),
        # Bras ouverts vers le ciel : il pleut de la cendre.
        cast("ash_fall", 1.5, .86, arm_right=([-40, 0, 30], [-160, 0, 40]), arm_left=([-40, 0, -30], [-160, 0, -40]),
             body=([6, 0, 0], [-12, 0, 0]), head=([10, 0, 0], [-26, 0, 0]), cape=([4, 0, 0], [30, 0, 0])),
        # Main tendue, doigts crispes : elle tire la jeunesse de sa proie et la garde.
        clip("youth_drain", 2.2, arm_right=[(0, [0, 0, 0]), (.3, [-96, 0, 6]), (1.7, [-92, 0, 4]), (1.9, [-20, 0, 20]), (2.2, [0, 0, 0])],
             arm_left=[(0, [0, 0, 0]), (.3, [-40, 40, 0]), (1.7, [-44, 44, 0]), (1.9, [0, 0, -10]), (2.2, [0, 0, 0])],
             body=[(0, [0, 0, 0]), (.3, [-6, 10, 0]), (1.7, [-10, 12, 0]), (1.9, [6, 0, 0]), (2.2, [0, 0, 0])],
             head=[(0, [0, 0, 0]), (.3, [-4, -8, 0]), (1.7, [-10, -8, 0]), (1.9, [-18, 0, 0]), (2.2, [0, 0, 0])]),
    ]
    build("catherine", bones, clips, bounds=(3, 4, (0, 1.4, 0)))


BOSSES = dict(revchi=revchi, heath_grice=heath, lotus_whomalt=lotus, mars=mars,
              catherine=catherine, valtos=valtos, sally=sally, rades_spirito=rades)

if __name__ == "__main__":
    for name in sys.argv[1:] or BOSSES:
        BOSSES[name]()
