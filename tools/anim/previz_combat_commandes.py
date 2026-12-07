"""Previsualisation des clips de combat du GUIDE_04 (Assaut, Projection, garde d'esquive).

    Blender -b blockbench/blender/physical_combat.blend --python tools/anim/previz_combat_commandes.py \
        -- [--render <dossier>] [--only <style>/<clip>,...]

Repart du rig de physical_combat.blend (memes os, memes cibles de main, meme repere de lame),
efface son animation, pose les nouveaux clips et enregistre blockbench/blender/combat_commandes.blend.
Avec --render, rend chaque tick de chaque clip (camera trois-quarts et profil) pour les planches.

Reperes du rig (unites : pixels Minecraft, 16 par bloc ; le personnage regarde vers -Y) :
  - root.location : y < 0 avance, z < 0 flechit, z > 0 decolle ;
  - rotations (degres) : X > 0 penche en avant, Z > 0 tourne le buste vers sa gauche ;
  - jambes : rotation X < 0 porte la jambe en avant ;
  - mains : position de la cible que vise le bras (epaule droite en (-5, 0, 22), gauche en (5, 0, 22)) ;
  - lame (YXZ) : X = -elevation (0 horizontale vers l'avant, -90 vers le haut), Z = azimut
    (< 0 vers la droite), Y = inclinaison du tranchant.
"""
import bisect
import math
import sys
from pathlib import Path

import bpy
from mathutils import Euler, Vector

FPS_TICK = 6            # 120 images par seconde, 20 ticks par seconde
GAP = 2                 # ticks vides entre deux clips
SWORD_PARTS = ["Lame", "Garde", "Poignée", "Pommeau", "Pointe", "Tranchant"]
OUTPUT = Path(bpy.data.filepath).with_name("combat_commandes.blend")
HAND_TARGETS = {"right": "Main droite • garde et trajectoire", "left": "Main gauche • contrepoids"}
BLADE = "Lame • azimut, élévation et inclinaison"
FEET = {"right": "Pied droit • appui", "left": "Pied gauche • appui"}

# --- poses de base -----------------------------------------------------------------------------
# Mains (hr, hl) : centre du poing dans le repere du buste au repos (epaule droite (-5, 0, 22), bras de
# 8 px : 4 jusqu'au coude, 4 jusqu'au poing). Plus pres que 8 px de l'epaule, le coude plie : 7 px le plie
# d'environ 60 degres, 6 px de 80, 5 px de 100. Au-dela, la portee est ramenee sous 7,85 px (voir REACH_MAX) :
# aucune pose ne verrouille le bras, mais une garde ou une preparation doit placer la main a 7 px ou moins.
# Coudes (pr, pl) : point vers lequel le coude part, meme repere. Lame : orientation dans ce repere.

# Jambes (legR, legL) : orientation de la cuisse comme avant ; le pied tombe la ou irait une jambe tendue,
# puis l'IK plie le genou. Au sol, le pied reste pose : s'accroupir plie les genoux. fR / fL forcent la
# position du pied (repere du root, au repos) ; kR / kL : point vers lequel le genou part (repere du bassin).
LEGS = dict(fR=None, fL=None, kR=(-2.5, -14, 7), kL=(2.5, -14, 7))

SWORD = dict(root=(0, 0, -3.5), pelvis=(4, 0, -10), body=(14, 0, -14), head=(-12, 0, 12),
             legR=(-18, 24, 0), legL=(20, -24, 0), hr=(-6.5, -5, 18), hl=(9, -2, 16.5),
             pr=(-12, 2, 14), pl=(12, 2, 12), blade=(35, 0, -50), scale=1, spin=0, flip=0, **LEGS)
FISTS = dict(root=(0, 0, -3), pelvis=(2, 0, -16), body=(8, 0, -24), head=(-6, 0, 22),
             legR=(18, 20, 0), legL=(-16, -20, 0), hr=(-3, -6.5, 25.5), hl=(2.5, -8, 25),
             pr=(-7, -3, 8), pl=(7, -3, 8), blade=(-52, 0, 0), scale=1, spin=0, flip=0, **LEGS)
BASE = {"sword": SWORD, "fists": FISTS}


def P(style, **over):
    pose = dict(BASE[style])
    pose.update(over)
    return pose


def ahead(pose, dy):
    """Meme pose, avancee de dy (y < 0) : l'enchainement gagne du terrain coup apres coup."""
    x, y, z = pose["root"]
    return dict(pose, root=(x, y + dy, z))


# --- clips -------------------------------------------------------------------------------------
# Chaque clip : (nom, duree en ticks, ticks de contact, [(tick, pose), ...]).

def sword_clips():
    # Reference : video de demonstration d'armes du 2 decembre 2026, decoupee image par image
    # (passages 59-65 s). Poses retenues : garde en V renverse (jambes tres ecartees, lame et bras
    # libre pointes vers le sol de part et d'autre), bras opposes (le bras libre part a l'oppose de la
    # lame), fente en estoc buste penche, tour sur soi bras ouverts, coup montant qui part de la lame
    # trainee au sol, vol rasant, salto avant la frappe au sol.
    # Tout est dans le repere du buste : rotation du buste = pelvis Z + body Z, la lame s'oriente
    # par rapport a lui (azimut 0 = droit devant la poitrine).
    s = "sword"
    g = P(s)
    stance = P(s, root=(0, 0, -4), pelvis=(4, 0, -24), body=(16, 0, -32), head=(-14, 0, 28),
               legR=(-20, 26, 0), legL=(24, -26, 0), hr=(-9, -3, 15), hl=(9, -5, 16), blade=(38, 0, -65))
    wind_r = dict(root=(0, 0, -3.4), body=(6, 0, -50), pelvis=(2, 0, -25), head=(-4, 0, 35),
                  hr=(-9, 3, 22), pr=(-12, 5, 14), hl=(7, -8.5, 21), blade=(0, 0, -150))
    sweep = dict(root=(0, -3, -3.6), body=(12, 0, 45), pelvis=(3, 0, 22), head=(-10, 0, -32),
                 legR=(-34, 18, 0), legL=(28, -18, 0), hr=(-3, -9, 21), pr=(-10, -2, 12),
                 hl=(10, 5, 19), blade=(2, 0, 35))
    sweep_end = dict(sweep, body=(10, 0, 60), pelvis=(3, 0, 28), head=(-8, 0, -42), hr=(1, -8.5, 20),
                     hl=(10, 6, 18), blade=(6, 0, 60))
    b1_coil = dict(wind_r, root=(0, 0.4, -3.8), body=(8, 0, -56), pelvis=(3, 0, -28), head=(-6, 0, 40),
                   hr=(-9.5, 3.5, 22.5), blade=(-4, 0, -160))
    b1_follow = dict(sweep, root=(0, -3.4, -3.8), body=(14, 0, 62), pelvis=(4, 0, 28), head=(-10, 0, -44),
                     hr=(-0.5, -5, 19), pr=(-8, -4, 14), hl=(10, 5, 18), blade=(10, 0, 85))
    b1_hold = dict(b1_follow, root=(0, -3.5, -4), body=(14, 0, 58), pelvis=(4, 0, 26), head=(-10, 0, -40),
                   hr=(-0.5, -5.2, 19.2), blade=(12, 0, 80))
    b1_recoil = dict(root=(0, -1.5, -3.6), body=(14, 0, 10), pelvis=(4, 0, 2), head=(-12, 0, -6),
                     legR=(-22, 22, 0), legL=(24, -22, 0), hr=(-4, -5.5, 18.5), pr=(-11, 0, 14),
                     hl=(9, -1, 17), blade=(25, 0, 10))
    # Coup de base 2 : la lame repart basse a gauche, devant le corps, main au milieu du buste (coude plie), puis
    # remonte en diagonale vers le haut a droite ; le bras se replie au-dessus de l'epaule droite.
    b2_wind = dict(root=(0, -1, -4.2), body=(18, 0, 48), pelvis=(4, 0, 24), head=(-14, 0, -34),
                   hr=(-2, -4.5, 17.5), pr=(-10, -2, 14), hl=(9, 2, 17), pl=(12, 4, 12), blade=(10, 0, 88))
    b2_coil = dict(b2_wind, root=(0, -0.6, -4.6), body=(20, 0, 54), pelvis=(5, 0, 27), head=(-16, 0, -38),
                   hr=(-2.5, -3.5, 17.5), blade=(14, 0, 98))
    # Coup de base 3 : la main recule a la hanche droite (coude replie), le bras libre vise la cible,
    # estoc en fente, puis la main revient devant le ventre avant la garde.
    b3_retract = dict(root=(0, -3, -4), body=(18, 0, -6), pelvis=(4, 0, -4), head=(-14, 0, 4),
                      legR=(-30, 20, 0), legL=(30, -20, 0), hr=(-5.5, -5.5, 19.5), pr=(-11, 0, 14),
                      hl=(9, 0, 17), blade=(5, 0, -15))
    wind_l = dict(root=(0, -1, -4), body=(18, 0, 45), pelvis=(4, 0, 22), head=(-14, 0, -32), hr=(1, -6, 13),
                  pr=(-9, -2, 20), hl=(10, 3, 16), blade=(40, 0, 55))
    rise = dict(root=(0, -2.5, -2.6), body=(-2, 0, -40), pelvis=(0, 0, -20), head=(2, 0, 30),
                legR=(-30, 14, 0), legL=(26, -14, 0), hr=(-9, -5, 28), hl=(9, -3, 15), blade=(-60, 0, -15))
    rise_end = dict(rise, body=(-4, 0, -55), pelvis=(0, 0, -26), head=(4, 0, 40), hr=(-10, -2, 29),
                    blade=(-85, 0, -40))
    b2_follow = dict(rise_end, root=(0, -3, -2.8), body=(-4, 0, -62), pelvis=(0, 0, -30), head=(4, 0, 44),
                     hr=(-8.5, -1, 27), pr=(-13, 2, 20), hl=(8, -3, 17), blade=(-105, 0, -70))
    b2_hold = dict(b2_follow, root=(0, -3, -3), body=(-2, 0, -58), pelvis=(0, 0, -28), head=(2, 0, 42),
                   hr=(-8.3, -1.2, 26.8), blade=(-100, 0, -66))
    b2_recoil = dict(root=(0, -1.5, -3.6), body=(12, 0, -28), pelvis=(3, 0, -14), head=(-10, 0, 20),
                     legR=(-22, 22, 0), legL=(24, -22, 0), hr=(-6, -4.5, 19), pr=(-12, 1, 14),
                     hl=(9, -1.5, 17), blade=(0, 0, -40))
    # Armee de l'estoc : main a la hanche droite, coude derriere, lame a plat sur le flanc droit (hors du
    # buste, qui fait 8 px de large), pointe vers l'avant ; la main libre garde devant, coude plie.
    pull = dict(root=(0, 1, -3.2), body=(6, 0, -24), pelvis=(2, 0, -12), head=(-4, 0, 20), hr=(-7, 2.5, 17),
                pr=(-10, 8, 16), hl=(4, -6, 20), pl=(11, 0, 14), blade=(0, 0, 6))
    b3_coil = dict(pull, root=(0, 1.6, -3.8), body=(8, 0, -30), pelvis=(3, 0, -15), head=(-6, 0, 24),
                   hr=(-7, 3, 16.5), hl=(4, -6.5, 20.5), blade=(1, 0, 8))
    thrust = dict(root=(0, -4, -4.5), body=(30, 0, 5), pelvis=(6, 0, 2), head=(-24, 0, -4),
                  legR=(-45, 10, 0), legL=(40, -10, 0), hr=(-3, -8, 27), pr=(-9, -2, 14),
                  hl=(9, 4, 18), pl=(12, 3, 12), blade=(-38, 0, -7))
    thrust_hold = dict(thrust, body=(28, 0, 5), hr=(-3, -7.5, 26.5), hl=(9, 4.5, 18.5), blade=(-36, 0, -7))
    landing = dict(root=(0, 0, -5), pelvis=(6, 0, -12), body=(30, 0, -20), head=(-24, 0, 16),
                   legR=(-26, 24, 0), legL=(30, -24, 0), hr=(-8, -3, 16), hl=(8.5, -3.5, 15.5), blade=(30, 0, -90))
    # Lame levee a deux mains, coudes ouverts et plies : les mains devant le front et la lame dressee a la
    # verticale (couchee en arriere, elle traverserait la tete).
    overhead = dict(hr=(-1.5, -5, 26.5), hl=(0.5, -5, 26.5), pr=(-11, -1, 20), pl=(11, -1, 20))
    tuck = dict(body=(22, 0, 0), pelvis=(8, 0, 0), head=(-18, 0, 0), legR=(-50, 6, 0), legL=(-42, -6, 0), fR=(-2.2, 1.5, 6), fL=(2.2, 1, 6.5),
                kR=(-3, -14, 18), kL=(3, -14, 18),
                blade=(-95, 0, 0), **overhead)
    slam = dict(root=(0, -9, -6), body=(42, 0, 0), pelvis=(8, 0, 0), head=(-36, 0, 0), legR=(-30, 22, 0),
                legL=(30, -22, 0), hr=(-1.5, -9, 24), hl=(1, -9, 24), pr=(-12, 0, 20), pl=(12, 0, 20),
                blade=(-15, 0, 0))
    flight = dict(root=(0, -2, 6), flip=65, body=(5, 0, 0), head=(-40, 0, 0), legR=(22, 6, 0), legL=(34, -6, 0),
                  fR=(-2.5, 6, 3), fL=(2.5, 3, 2),
                  hr=(-8, 5, 16), hl=(8, 5, 16), blade=(10, 0, -175))
    spread = dict(hr=(-13, -2, 21), hl=(13, -2, 21), pr=(-12, 6, 14), pl=(12, 6, 14))
    rising_low = dict(root=(0, 1.5, -5), body=(26, 0, -45), pelvis=(5, 0, -22), head=(-20, 0, 32),
                      legR=(-16, 22, 0), legL=(34, -22, 0), hr=(-9, 3, 14), hl=(9, -6, 18), blade=(40, 0, -100))
    rising = dict(root=(0, -3, 5), body=(-16, 0, 30), pelvis=(-2, 0, 14), head=(12, 0, -22),
                  legR=(-40, 8, 0), legL=(10, -8, 0), fR=(-1.9, -4, 6.5), kR=(-2.5, -14, 16),
                  hr=(-1, -6, 30), pr=(-12, 0, 18), hl=(10, 5, 15),
                  blade=(-75, 0, 10))
    # Degainage (iai) : main sur la poignee, l'autre tient le fourreau ; la lame sort en un eclair,
    # le fourreau recule (saya-biki), coup de fouet pour chasser le sang (chiburi), puis garde.
    iai = P(s, root=(0, 0, -5), pelvis=(6, 0, -6), body=(18, 0, 18), head=(-14, 0, -16),
            legR=(-24, 26, 0), legL=(26, -26, 0), hr=(-0.5, -5, 16), pr=(-10, -2, 13),
            hl=(1.5, -3, 15), pl=(11, -1, 13), blade=(20, 0, 153))
    # charge : le corps s'abaisse, mais buste et bassin ne bougent pas l'un par rapport a l'autre (la lame
    # reste dans le fourreau) ; seul le pouce pousse la garde (koiguchi)
    iai_load = dict(iai, root=(0, 0.6, -6.2), head=(-20, 0, -22), hr=(-0.7, -5.4, 15.9), hl=(1.6, -3.3, 15))
    draw_pull = dict(iai_load, root=(0, -1.5, -5.6), body=(20, 0, 10), head=(-16, 0, -10),
                     hr=(-4, -8.5, 18), pr=(-12, -1, 14), hl=(3.5, -0.5, 14.5), blade=(16, 0, 140))
    draw_cut = dict(root=(0, -6, -5.5), pelvis=(4, 0, -26), body=(12, 0, -48), head=(-8, 0, 40),
                    legR=(-42, 14, 0), legL=(38, -14, 0), hr=(-12, -3, 21), pr=(-12, 4, 14),
                    hl=(6, 3, 14), pl=(12, 4, 13), blade=(0, 0, -80))
    zanshin = dict(draw_cut, body=(10, 0, -56), pelvis=(3, 0, -30), head=(-6, 0, 46), hr=(-12.5, -1, 22),
                   hl=(6.5, 3.5, 14.5), blade=(-6, 0, -108))
    chiburi = dict(draw_cut, root=(0, -6, -4.8), body=(16, 0, -40), head=(-12, 0, 32), hr=(-11, -5, 16.5),
                   blade=(48, 0, -70), hl=(8, -1, 15))
    # Repos sur l'epaule : la lame remonte en arc par la droite et se pose a plat sur l'epaule.
    relax = dict(root=(0, 0, -1.5), pelvis=(2, 0, -10), body=(4, 0, -15), head=(-2, 0, 10),
                 legR=(-8, 12, 0), legL=(10, -12, 0), hr=(-8, -4, 15), blade=(60, 0, -30), hl=(8, -1, 14))
    swing = dict(relax, root=(0, 0, -1.2), body=(0, 0, -25), head=(0, 0, 18), hr=(-10, -3, 22),
                 pr=(-13, 2, 15), blade=(-80, 0, -60))
    shoulder = dict(root=(0.8, 0, -1), pelvis=(0, 0, -6), body=(-4, 0, -10), head=(4, 0, 16),
                    legR=(-6, 14, 0), legL=(4, -8, 0), hr=(-4.7, -4.45, 22.5), pr=(-12, -4, 14),
                    hl=(6, 0, 15), pl=(13, 3, 18), blade=(-26, 0, -174))
    # valeurs trouvees par recherche sur le rig : la lame passe 0,5 px au-dessus du haut de l'epaule,
    # 1,6 px a cote de la tete, et sa pointe monte de 16 degres derriere
    breathe = dict(shoulder, root=(0.8, 0, -1.3), body=(-6, 0, -12), head=(6, 0, 22), hr=(-4.7, -4.45, 22.3),
                   blade=(-25, 0, -174))
    lift = dict(shoulder, root=(0, 0, -2), body=(4, 0, -22), head=(-2, 0, 14), hr=(-8, -4, 26),
                pr=(-13, 0, 16), blade=(-70, 0, -120), hl=(8, -2, 16))
    return [
        ("degainage", 14, [5], [
            (0, iai), (3, iai_load), (4, draw_pull), (5, P(s, **draw_cut)), (7, P(s, **zanshin)),
            (9, P(s, **dict(zanshin, body=(10, 0, -54), blade=(-4, 0, -104)))), (10, P(s, **chiburi)),
            (11, P(s, **dict(chiburi, blade=(50, 0, -68)))), (14, g),
        ]),
        # Rythme cale sur la video de reference (references/combat/INDEX.md, extraits 14 et 15) : preparation
        # 4 ticks, frappe 2 ticks, pose tenue 4 ticks (arret a l'impact compris), retour en garde 2 ticks.
        # Coup de base 1 : armee longue (le coude se replie, la lame part loin derriere et s'enroule encore),
        # balayage bras presque tendu au contact, lame tenue en fin d'arc, puis retour en garde coude plie.
        ("base_1", 11.5, [6], [(0, g), (2.4, P(s, **wind_r)), (4, P(s, **b1_coil)), (6, P(s, **sweep)),
                               (7.2, P(s, **b1_follow)), (9.5, P(s, **b1_hold)), (11.5, g)]),
        ("base_2", 11.5, [6], [(0, g), (2.4, P(s, **b2_wind)), (4, P(s, **b2_coil)), (6, P(s, **rise)),
                               (7.2, P(s, **b2_follow)), (9.5, P(s, **b2_hold)), (11.5, g)]),
        # Estoc : tenu bras tendu comme dans la reference, puis la main revient devant le ventre.
        ("base_3", 11.5, [6], [(0, g), (2.4, P(s, **pull)), (4, P(s, **b3_coil)), (6, P(s, **thrust)),
                               (8.6, P(s, **thrust_hold)), (10.2, P(s, **b3_retract)), (11.5, g)]),
        # Enchainement des trois coups de base (reference, pas joue en jeu) : 7 ticks par coup comme les coupes
        # enchainees de la video ; la fin d'un coup sert d'elan au suivant, sans garde.
        ("base_enchaine", 26, [6, 13, 20], [
            (0, g), (2.4, P(s, **wind_r)), (4, P(s, **b1_coil)), (6, P(s, **sweep)), (7.2, P(s, **b1_follow)),
            (9, ahead(P(s, **b1_hold), -1)), (11, ahead(P(s, **b2_coil), -2)), (13, ahead(P(s, **rise), -2)),
            (14.2, ahead(P(s, **b2_follow), -2)), (16, ahead(P(s, **b2_hold), -3)), (18, ahead(P(s, **b3_coil), -4)),
            (20, ahead(P(s, **thrust), -4)), (22, ahead(P(s, **thrust_hold), -4)), (24, ahead(P(s, **b3_retract), -4)),
            (26, ahead(g, -4)),
        ]),
        ("assault_dash", 4, [1], [
            (0, g),
            (1, P(s, root=(0, 0, -5), body=(30, 0, -10), head=(-26, 0, 8), legR=(-34, 16, 0), legL=(34, -16, 0),
                  hr=(-9, 4, 15), hl=(9, 3, 15), blade=(12, 0, -168))),
            (2, P(s, **dict(flight, root=(0, -8, 6)))),
            (4, P(s, **dict(flight, root=(0, -24, 6)))),
        ]),
        # Rythme de la reference : environ 7 ticks entre deux coups (pose tenue, preparation, frappe de 2
        # ticks), saut d'environ 8 ticks en l'air, pose finale tenue 4 ticks.
        ("assault", 37.5, [5, 11.5, 18, 29.5], [
            (0, P(s, **landing)),
            # Les trois coups reprennent ceux du clic gauche (armee enroulee, contact, lame tenue, repli qui
            # prepare le suivant).
            (2.5, P(s, **wind_r)),
            (3.8, P(s, **b1_coil)),
            (5, P(s, **sweep)),
            (6.4, P(s, **dict(b1_follow, root=(0, -3.4, -3.8)))),
            (7.4, P(s, **dict(b1_hold, root=(0, -3.5, -4)))),
            (9.5, P(s, **dict(b2_coil, root=(0, -3.4, -4.4)))),
            (11.5, P(s, **dict(rise, root=(0, -4, -2.6)))),
            (12.6, P(s, **dict(b2_follow, root=(0, -4, -2.8)))),
            (13.8, P(s, **dict(b2_hold, root=(0, -4, -3)))),
            # Tour complet sur soi : la main revient pres du corps, lame a droite, puis le bras s'ouvre pendant
            # le tour et la lame balaie le cercle a hauteur de taille ; le bras libre reste plie contre le buste.
            (15.8, P(s, root=(0, -4, -3.6), body=(8, 0, -44), pelvis=(2, 0, -22), head=(-6, 0, 32),
                     hr=(-9, 1, 19), pr=(-12, 4, 14), hl=(5, -5, 19), pl=(11, 0, 14), blade=(0, 0, -100))),
            (18, P(s, root=(0, -5, -3.2), spin=300, body=(10, 0, 10), pelvis=(2, 0, 5), head=(-8, 0, -8),
                   legR=(-24, 20, 0), legL=(24, -20, 0), blade=(0, 0, -85),
                   **dict(spread, hl=(4, -5, 20), pl=(11, 0, 14)))),
            (19, P(s, root=(0, -5, -3.4), spin=360, body=(12, 0, 20), pelvis=(2, 0, 10), head=(-10, 0, -14),
                   legR=(-24, 20, 0), legL=(24, -20, 0), blade=(2, 0, -60),
                   hr=(-10, -4, 20.5), pr=(-12, 2, 14), hl=(5, -5, 20), pl=(11, 0, 14))),
            # Saut, salto avant, frappe au sol a deux mains.
            (20.5, P(s, root=(0, -5, -5), spin=360, body=(26, 0, 0), head=(-20, 0, 0), legR=(-26, 20, 0),
                     legL=(28, -20, 0), blade=(-100, 0, 0), **overhead)),
            (21.5, P(s, root=(0, -6, 10), spin=360, flip=40, **tuck)),
            (23.5, P(s, root=(0, -7, 14), spin=360, flip=150, **tuck)),
            (25.5, P(s, root=(0, -8, 12), spin=360, flip=270, **tuck)),
            (27.5, P(s, root=(0, -9, 5), spin=360, flip=345, **dict(tuck, body=(0, 0, 0), legR=(-30, 10, 0), legL=(-10, -10, 0), fR=None, fL=None,
                                                                    kR=LEGS["kR"], kL=LEGS["kL"], blade=(-100, 0, 0)))),
            (29.5, P(s, spin=360, flip=360, **slam)),
            (33.5, P(s, spin=360, flip=360, **dict(slam, root=(0, -9, -5.5), body=(38, 0, 0), blade=(-10, 0, 0),
                                                 hr=(-2.5, -6.5, 21), hl=(0.5, -6.5, 21)))),
            (37.5, dict(g, spin=360, flip=360)),
        ]),
        ("projection", 16, [7], [
            (0, g),
            (4, P(s, **rising_low)),
            (6, P(s, **dict(rising_low, root=(0, 1.7, -5.3), body=(28, 0, -47), blade=(42, 0, -102)))),
            (7, P(s, **rising)),
            (9, P(s, **dict(rising, root=(0, -3.5, 10), body=(-24, 0, 45), pelvis=(-3, 0, 20), head=(18, 0, -32),
                            legR=(-50, 8, 0), legL=(-20, -8, 0), hr=(0, -3, 31), blade=(-135, 0, 10)))),
            (12, P(s, **dict(rising, root=(0, -3.5, 4), body=(-8, 0, 35), pelvis=(-1, 0, 16), head=(6, 0, -26),
                             legR=(-36, 8, 0), legL=(-6, -8, 0), hr=(-1, -5, 29), blade=(-115, 0, 15)))),
            (14, P(s, root=(0, -3.5, -4.2), body=(22, 0, 10), pelvis=(4, 0, 4), head=(-18, 0, -8),
                   legR=(-28, 22, 0), legL=(30, -22, 0), hr=(-5, -8, 16), hl=(10, 4, 15), blade=(25, 0, 26))),
            (16, g),
        ]),
        ("evade_stance", 20, [10], [
            (0, stance),
            (10, dict(stance, root=(0, 0, -3.5), head=(-12, 0, 26), hr=(-9, -3, 15.5), hl=(9, -5, 16.5))),
            (20, stance),
        ]),
        ("evade", 8, [2], [
            (0, stance),
            (1, dict(stance, root=(0, 0, -4.6), body=(22, 0, -32), scale=.05)),
            (2, P(s, root=(0, 0, -5.6), pelvis=(6, 0, -24), body=(30, 0, -34), head=(-24, 0, 28),
                  legR=(-24, 30, 0), legL=(30, -30, 0), hr=(-10, -2, 14), hl=(10, -5, 12), blade=(40, 0, -80))),
            (5, P(s, root=(0, 0, -4.4), pelvis=(5, 0, -24), body=(20, 0, -32), head=(-16, 0, 28),
                  legR=(-22, 28, 0), legL=(26, -28, 0), hr=(-9, -3, 15), hl=(9, -5, 14), blade=(38, 0, -68))),
            (8, stance),
        ]),
        ("repos_epaule", 12, [], [
            (0, g), (3, P(s, **relax)), (6, P(s, **swing)), (8, P(s, **shoulder)),
            (9, P(s, **dict(shoulder, hr=(-4.7, -4.45, 23.2), blade=(-30, 0, -174)))), (12, P(s, **shoulder)),
        ]),
        ("epaule_attente", 24, [], [(0, P(s, **shoulder)), (12, P(s, **breathe)), (24, P(s, **shoulder))]),
        ("retour_garde", 8, [4], [
            (0, P(s, **shoulder)), (2, P(s, **lift)),
            (4, P(s, **dict(SWORD, root=(0, -1, -4.2), body=(16, 0, -18), blade=(42, 0, -56)))), (8, g),
        ]),
        ("block", 6, [1], [
            # Lame a plat devant le visage, la main libre soutient le plat.
            (0, stance),
            (1, P(s, root=(0, 2, -3), pelvis=(-2, 0, -6), body=(-8, 0, -6), head=(6, 0, 6),
                  legR=(-12, 22, 0), legL=(30, -22, 0), hr=(-6, -6.5, 30.5), pr=(-13, -1, 20),
                  hl=(3, -6.5, 31.5), pl=(12, -1, 20), blade=(-22, 0, 82))),
            (3, P(s, root=(0, 1.6, -3.2), pelvis=(-1, 0, -8), body=(-4, 0, -10), head=(4, 0, 10),
                  legR=(-14, 22, 0), legL=(28, -22, 0), hr=(-6, -6.5, 30), pr=(-13, -1, 20),
                  hl=(3, -6.5, 31), pl=(12, -1, 20), blade=(-24, 0, 82))),
            (6, stance),
        ]),
    ]


def retime(keys, marks):
    """Recale les temps des cles par morceaux : marks = [(ancien, nouveau), ...], extremites comprises."""
    out = []
    for t, pose in keys:
        for (a, na), (b, nb) in zip(marks, marks[1:]):
            if a <= t <= b:
                out.append((na if t == a else nb if t == b else na + (t - a) * (nb - na) / (b - a), pose))
                break
    return out


BASE_MARKS = [(0, 0), (3, 6), (8, 11.5)]


def fists_clips():
    # Memes principes que l'epee : postures basses et ecartees, bras opposes (le poing qui ne frappe
    # pas revient au menton ou a la hanche), tout le corps derriere le coup. Repere du buste : la
    # rotation du buste vise, le poing part droit devant son epaule.
    s = "fists"
    g = P(s)
    stance = P(s, root=(0, 0, -4), pelvis=(4, 0, -22), body=(14, 0, -30), head=(-12, 0, 26),
               legR=(22, 24, 0), legL=(-20, -24, 0), hr=(-3, -6.5, 25), hl=(3, -8, 24.5))
    jab_wind = dict(body=(8, 0, -18), hl=(3.5, -6, 24.5))
    jab = dict(root=(0, -1.8, -3.2), body=(10, 0, -34), pelvis=(2, 0, -20), head=(-8, 0, 30),
               legR=(24, 20, 0), legL=(-26, -20, 0), hl=(5, -9, 24), pl=(9, -2, 14), hr=(-3, -6.5, 25.5))
    cross_wind = dict(body=(8, 0, -34), pelvis=(2, 0, -22), hr=(-3.5, -5.5, 25), hl=(2.5, -7.5, 25))
    cross = dict(root=(0, -2.8, -3.4), body=(14, 0, 26), pelvis=(3, 0, 12), head=(-12, 0, -22),
                 legR=(10, 18, 0), legL=(-28, -20, 0), hr=(-5, -9, 24), pr=(-9, -2, 14), hl=(2.5, -6.5, 25))
    hook_wind = dict(root=(0, 0, -3.4), body=(10, 0, -40), pelvis=(2, 0, -24), head=(-8, 0, 30),
                     hl=(5.5, -5.5, 23), pl=(11, 0, 14))
    hook = dict(root=(0, -1.6, -3.6), body=(12, 0, 30), pelvis=(3, 0, 14), head=(-10, 0, -24),
                legR=(26, 20, 0), legL=(-24, -20, 0), hl=(1, -5.5, 23.5), pl=(13, -2, 24))
    landing = dict(root=(0, 0, -6), pelvis=(8, 0, -14), body=(34, 0, -20), head=(-30, 0, 16),
                   legR=(24, 26, 0), legL=(-30, -26, 0), hr=(-7, -5, 10), pr=(-12, 2, 16), hl=(3, -7.5, 24))
    tuck = dict(body=(22, 0, 0), pelvis=(8, 0, 0), head=(-18, 0, 0), legR=(-50, 6, 0), legL=(-42, -6, 0), fR=(-2.2, 1.5, 6), fL=(2.2, 1, 6.5),
                kR=(-3, -14, 18), kL=(3, -14, 18),
                hr=(-3, -7, 13), hl=(3, -7, 13))
    overhead = dict(hr=(-1.5, -3, 31), hl=(1.5, -3, 31), pr=(-10, 0, 26), pl=(10, 0, 26))
    hammer = dict(root=(0, -7, -6.5), body=(44, 0, 0), pelvis=(8, 0, 0), head=(-38, 0, 0), legR=(30, 24, 0),
                  legL=(-30, -24, 0), hr=(-1, -10, 23), hl=(1, -10, 23), pr=(-10, 0, 20), pl=(10, 0, 20))
    flight = dict(root=(0, -2, 6), flip=65, body=(5, 0, 0), head=(-40, 0, 0), legR=(22, 6, 0), legL=(34, -6, 0),
                  fR=(-2.5, 6, 3), fL=(2.5, 3, 2),
                  hr=(-6, 5, 14), hl=(6, 5, 14))
    upper_low = dict(root=(0, 1.2, -5.4), body=(24, 0, -34), pelvis=(5, 0, -20), head=(-20, 0, 26),
                     legR=(24, 24, 0), legL=(-18, -24, 0), hr=(-5, -2.5, 15), pr=(-9, 5, 13), hl=(3, -7.5, 24.5))
    upper = dict(root=(0, -2.5, 5), body=(-16, 0, 22), pelvis=(-2, 0, 10), head=(12, 0, -16),
                 legR=(10, 8, 0), legL=(-36, -8, 0), fL=(1.9, -4, 6.5), kL=(2.5, -14, 16), hr=(-3.5, -6, 25.5), pr=(-6, -7, 13),
                 hl=(7, 2, 16), pl=(10, 6, 16))
    return [
        # Meme timing serveur que l'epee (12 ticks, contact au tick 6) : cles recalees en attendant que les
        # poings soient reposes.
        ("base_1", 11.5, [6], retime([(0, g), (2, P(s, **jab_wind)), (3, P(s, **jab)),
                                      (5, P(s, **dict(jab, hl=(4.5, -8, 24)))), (8, g)], BASE_MARKS)),
        ("base_2", 11.5, [6], retime([(0, g), (2, P(s, **cross_wind)), (3, P(s, **cross)),
                                      (5, P(s, **dict(cross, hr=(-4.5, -8, 24)))), (8, g)], BASE_MARKS)),
        ("base_3", 11.5, [6], retime([(0, g), (2, P(s, **hook_wind)), (3, P(s, **hook)),
                                      (5, P(s, **dict(hook, body=(12, 0, 38), hl=(-0.5, -5.5, 23.5)))), (8, g)], BASE_MARKS)),
        ("base_enchaine", 26, [6, 13, 20], retime([
            (0, g), (2, P(s, **jab_wind)), (3, P(s, **jab)), (4.5, P(s, **dict(jab, hl=(4.5, -8, 24)))),
            (5.5, ahead(P(s, **cross_wind), -1.5)), (6.5, ahead(P(s, **cross), -1.5)),
            (8, ahead(P(s, **dict(cross, hr=(-4.5, -8, 24))), -1.5)),
            (9, ahead(P(s, **hook_wind), -3)), (10, ahead(P(s, **hook), -3)),
            (12, ahead(P(s, **dict(hook, body=(12, 0, 38), hl=(-0.5, -5.5, 23.5))), -3)),
            (16, ahead(g, -3)),
        ], [(0, 0), (3, 6), (6.5, 13), (10, 20), (16, 26)])),
        ("assault_dash", 4, [1], [
            (0, g),
            (1, P(s, root=(0, 0, -5), body=(30, 0, -10), head=(-26, 0, 8), legR=(34, 16, 0), legL=(-34, -16, 0),
                  hr=(-6, 3, 15), hl=(6, 3, 15))),
            (2, P(s, **dict(flight, root=(0, -8, 6)))),
            (4, P(s, **dict(flight, root=(0, -24, 6)))),
        ]),
        # Recale sur le timing de l'Assaut a l'epee (CombatAction.ASSAULT est commun aux deux styles), en
        # attendant que les poings soient reposes.
        ("assault", 37.5, [5, 11.5, 18, 29.5], retime([
            # Reception en trois appuis, une main au sol, puis direct, croise et revers tournant.
            (0, P(s, **landing)),
            (2, P(s, **jab_wind)),
            (4, P(s, **jab)),
            (6, P(s, **dict(cross_wind, root=(0, -1.8, -3.2)))),
            (8, P(s, **dict(cross, root=(0, -4, -3.4)))),
            (10, P(s, root=(0, -4, -3.6), body=(10, 0, -45), pelvis=(2, 0, -24), head=(-8, 0, 34),
                   hr=(2, -5.5, 23), pr=(-6, -4, 12), hl=(3, -7, 24.5))),
            (12, P(s, root=(0, -5, -3.4), spin=300, body=(8, 0, 15), pelvis=(2, 0, 8), head=(-6, 0, -12),
                   legR=(24, 22, 0), legL=(-24, -22, 0), hr=(-12, -4, 23), hl=(3, -7, 24.5))),
            (13, P(s, root=(0, -5, -3.6), spin=360, body=(10, 0, 25), pelvis=(2, 0, 12), head=(-8, 0, -18),
                   legR=(24, 22, 0), legL=(-24, -22, 0), hr=(-11, -7, 23), hl=(3, -7, 24.5))),
            # Saut, salto, double marteau au sol.
            (14, P(s, root=(0, -5, -5.2), spin=360, body=(26, 0, 0), head=(-20, 0, 0), legR=(26, 22, 0),
                   legL=(-28, -22, 0), **overhead)),
            (15, P(s, root=(0, -6, 10), spin=360, flip=40, **tuck)),
            (16, P(s, root=(0, -7, 14), spin=360, flip=150, **tuck)),
            (17, P(s, root=(0, -8, 12), spin=360, flip=270, **tuck)),
            (18, P(s, root=(0, -8.5, 5), spin=360, flip=345, **dict(tuck, body=(-6, 0, 0), legR=(-30, 10, 0), legL=(-10, -10, 0), fR=None, fL=None,
                                                                    kR=LEGS["kR"], kL=LEGS["kL"], **overhead))),
            (19, P(s, spin=360, flip=360, **hammer)),
            (23, P(s, spin=360, flip=360, **dict(hammer, root=(0, -7, -6), body=(40, 0, 0)))),
            (27, dict(g, spin=360, flip=360)),
        ], [(0, 0), (4, 5), (8, 11.5), (12, 18), (19, 29.5), (27, 37.5)])),
        ("projection", 16, [7], [
            # Uppercut : accroupi tres bas, le poing part de la hanche, l'autre revient a la hanche.
            (0, g),
            (4, P(s, **upper_low)),
            (6, P(s, **dict(upper_low, root=(0, 1.4, -5.7), body=(26, 0, -36), hr=(-5, -2, 14.5)))),
            (7, P(s, **upper)),
            (9, P(s, **dict(upper, root=(0, -3, 10), body=(-22, 0, 28), pelvis=(-3, 0, 13), head=(16, 0, -20),
                            legR=(-10, 8, 0), legL=(-46, -8, 0), hr=(-3, -6, 27)))),
            (12, P(s, **dict(upper, root=(0, -3, 4), body=(-8, 0, 20), pelvis=(-1, 0, 10), head=(6, 0, -14),
                             legR=(0, 8, 0), legL=(-30, -8, 0), hr=(-3, -6.5, 25)))),
            (14, P(s, root=(0, -3, -4.4), body=(20, 0, -10), pelvis=(4, 0, -6), head=(-16, 0, 8),
                   legR=(26, 24, 0), legL=(-26, -24, 0))),
            (16, g),
        ]),
        ("evade_stance", 20, [10], [
            (0, stance),
            (10, dict(stance, root=(0, 0, -3.5), head=(-10, 0, 24), hr=(-3, -6.5, 25.6), hl=(3, -8, 25.2))),
            (20, stance),
        ]),
        ("evade", 8, [2], [
            (0, stance),
            (1, dict(stance, root=(0, 0, -4.8), body=(22, 0, -30), scale=.05)),
            (2, P(s, root=(0, 0, -6), pelvis=(8, 0, -22), body=(32, 0, -32), head=(-28, 0, 26),
                  legR=(26, 30, 0), legL=(-28, -30, 0), hr=(-3, -6.5, 24.5), hl=(7, -4, 9), pl=(12, 2, 16))),
            (5, P(s, root=(0, 0, -4.6), pelvis=(5, 0, -22), body=(20, 0, -30), head=(-16, 0, 26),
                  legR=(24, 26, 0), legL=(-22, -26, 0), hr=(-3, -6.5, 25), hl=(4, -7.5, 22))),
            (8, stance),
        ]),
        ("block", 6, [1], [
            # Avant-bras dresses et croises devant le visage, coudes en bas devant.
            (0, stance),
            (1, P(s, root=(0, 2, -3.2), pelvis=(-2, 0, -8), body=(-8, 0, -8), head=(4, 0, 8),
                  legR=(30, 22, 0), legL=(-14, -22, 0), hr=(-0.5, -6.5, 27.5), hl=(0.5, -7, 27),
                  pr=(-4, -9, 14), pl=(4, -9, 14))),
            (3, P(s, root=(0, 1.6, -3.3), pelvis=(-1, 0, -10), body=(-4, 0, -12), head=(3, 0, 12),
                  legR=(28, 22, 0), legL=(-16, -22, 0), hr=(-0.5, -6.5, 27), hl=(0.5, -7, 26.5),
                  pr=(-4, -9, 14), pl=(4, -9, 14))),
            (6, stance),
        ]),
    ]


# --- pose et cles --------------------------------------------------------------------------------

def rad(v):
    return tuple(math.radians(a) for a in v)


WAIST = 12              # le salto tourne autour de la taille, pas des pieds


HIP = {"right": Vector((-1.9, 0, 0)), "left": Vector((1.9, 0, 0))}


def feet(pose):
    """Position des pieds dans le repere du root. Au sol (pas de salto en cours), semelle sur le sol."""
    rz = pose["root"][2]
    grounded = pose["flip"] % 360 == 0 and rz <= .5
    pelvis = Euler(rad(pose["pelvis"]), "XZY").to_matrix()
    out = {}
    for side, leg, forced in (("right", "legR", "fR"), ("left", "legL", "fL")):
        if pose[forced] is not None:
            out[side] = Vector(pose[forced])
            continue
        thigh = Euler(rad(pose[leg]), "XYZ").to_matrix()
        foot = Vector((0, 0, 12)) + pelvis @ (HIP[side] + thigh @ Vector((0, 0, -12)))
        if grounded:
            foot.z = -rz
        out[side] = foot
    return out


def apply(rig, empties, pose):
    bones = rig.pose.bones
    rx, ry, rz = pose["root"]
    flip = math.radians(pose["flip"])
    bones["root"].location = (rx, ry + WAIST * math.sin(flip), rz + WAIST - WAIST * math.cos(flip))
    bones["root"].scale = (pose["scale"],) * 3
    bones["root"].rotation_euler = (flip, 0, math.radians(pose["spin"]))
    for name in ("pelvis", "body", "head"):
        bones[name].rotation_euler = rad(pose[name])
    for side, foot in feet(pose).items():
        empties["f" + side[0]].location = foot
    empties["kr"].location = pose["kR"]
    empties["kl"].location = pose["kL"]
    empties["hr"].location = pose["hr"]
    empties["hl"].location = pose["hl"]
    empties["blade"].rotation_euler = rad(pose["blade"])
    empties["pr"].location = pose["pr"]
    empties["pl"].location = pose["pl"]


def lerp(a, b, u):
    if a is None or b is None:
        return a if u < .5 else b
    if isinstance(a, tuple):
        return tuple(x + (y - x) * u for x, y in zip(a, b))
    return a + (b - a) * u


def insert(rig, empties, frame):
    bones = rig.pose.bones
    bones["root"].keyframe_insert("location", frame=frame)
    bones["root"].keyframe_insert("scale", frame=frame)
    bones["root"].keyframe_insert("rotation_euler", frame=frame)
    for name in ("pelvis", "body", "head"):
        bones[name].keyframe_insert("rotation_euler", frame=frame)
    empties["hr"].keyframe_insert("location", frame=frame)
    empties["hl"].keyframe_insert("location", frame=frame)
    empties["blade"].keyframe_insert("rotation_euler", frame=frame)
    empties["pr"].keyframe_insert("location", frame=frame)
    empties["pl"].keyframe_insert("location", frame=frame)
    for key in ("fr", "fl", "kr", "kl"):
        empties[key].keyframe_insert("location", frame=frame)


ELBOW_Z = 18            # coude au milieu du bras (le bras va de 12 a 24 au repos, epaule en 22)
FIST_Z = 14             # centre du poing : bout de la chaine IK, la ou la cible de main se place
OVERLAP = .7            # les deux moities du bras se chevauchent au coude : pas de trou quand il plie


def setup_elbows(rig):
    """Coupe chaque bras en bras + avant-bras et le pilote par IK depuis le buste.

    Les cibles de main, les reperes de coude et le repere de lame sont accroches a l'os body : leurs
    coordonnees restent celles du repos (epaule droite en (-5, 0, 22)) et suivent le buste quand il
    tourne, se penche ou fait un salto. Une cible plus proche que la longueur du bras plie le coude.
    """
    rig.data.pose_position = "REST"
    bpy.context.view_layer.update()
    children = [o for o in bpy.data.objects if o.parent == rig]
    saved = {o: o.matrix_world.copy() for o in children}

    bpy.context.view_layer.objects.active = rig
    bpy.ops.object.mode_set(mode="EDIT")
    edit = rig.data.edit_bones
    for side, sign in (("right", -1), ("left", 1)):
        arm = edit[f"arm_{side}"]
        x = 5.5 * sign
        arm.tail, arm.roll = (x, 0, ELBOW_Z), 0
        fore = edit.new(f"forearm_{side}")
        fore.head, fore.tail, fore.roll = (x, 0, ELBOW_Z), (x, 0, FIST_Z), 0
        fore.parent, fore.use_connect = arm, True
    edit["weapon"].parent = edit["forearm_right"]
    bpy.ops.object.mode_set(mode="OBJECT")
    for obj, world in saved.items():      # un os raccourci deplace ses enfants : on les remet en place
        obj.matrix_world = world
    bpy.context.view_layer.update()

    for side in ("right", "left"):
        split_limb(rig, children, f"arm_{side}", f"forearm_{side}", ELBOW_Z)

    for name in HAND_TARGETS.values():
        chest_space(bpy.data.objects[name], rig)
    chest_space(bpy.data.objects[BLADE], rig)
    bones = rig.pose.bones
    poles = {}
    for side in ("right", "left"):
        for c in list(bones[f"arm_{side}"].constraints):
            bones[f"arm_{side}"].constraints.remove(c)
        pole = bpy.data.objects.new(f"Coude {side} • direction", None)
        bpy.context.scene.collection.objects.link(pole)
        pole.empty_display_size = 1.5
        chest_space(pole, rig)
        ik = bones[f"forearm_{side}"].constraints.new("IK")
        ik.target = bpy.data.objects[HAND_TARGETS[side]]
        ik.pole_target = pole
        ik.chain_count = 2
        poles[side] = (pole, ik)
    rig.data.pose_position = "POSE"
    calibrate_poles(rig, poles)
    return {side: pole for side, (pole, ik) in poles.items()}


def split_limb(rig, children, upper, lower, cut):
    """Coupe les maillages de l'os `upper` a la hauteur `cut` (repos) : le bas passe a l'os `lower`."""
    for obj in [o for o in children if o.parent_bone == upper and o.type == "MESH"]:
        world = [obj.matrix_world @ v.co for v in obj.data.vertices]
        low, high = min(v.z for v in world), max(v.z for v in world)
        if high <= cut + OVERLAP:
            reparent(obj, rig, lower)
        elif low < cut - OVERLAP:
            part = obj.copy()
            part.data = obj.data.copy()
            part.name = obj.name + " · bas"
            for c in obj.users_collection:
                c.objects.link(part)
            clamp(obj, lambda w: (w.x, w.y, max(w.z, cut - OVERLAP)))
            cx = sum(v.x for v in world) / len(world)
            cy = sum(v.y for v in world) / len(world)
            # moitie basse un rien plus fine : le chevauchement ne scintille pas quand le membre est tendu
            clamp(part, lambda w: (cx + (w.x - cx) * .96, cy + (w.y - cy) * .96, min(w.z, cut + OVERLAP)))
            reparent(part, rig, lower)


KNEE_Z = 6              # genou au milieu de la jambe (0 a 12 au repos, hanche en 12)


def setup_knees(rig):
    """Coupe chaque jambe au genou ; une IK pose la semelle sur la cible de pied, le genou part devant."""
    rig.data.pose_position = "REST"
    bpy.context.view_layer.update()
    children = [o for o in bpy.data.objects if o.parent == rig]
    saved = {o: o.matrix_world.copy() for o in children}
    bpy.context.view_layer.objects.active = rig
    bpy.ops.object.mode_set(mode="EDIT")
    edit = rig.data.edit_bones
    for side, sign in (("right", -1), ("left", 1)):
        thigh = edit[f"leg_{side}"]
        x = 1.9 * sign
        # genou avance d'un rien : une chaine parfaitement droite ne sait pas de quel cote plier
        thigh.head, thigh.tail, thigh.roll = (x, 0, 12), (x, -.3, KNEE_Z), 0
        shin = edit.new(f"shin_{side}")
        shin.head, shin.tail, shin.roll = (x, -.3, KNEE_Z), (x, 0, 0), 0
        shin.parent, shin.use_connect = thigh, True
    bpy.ops.object.mode_set(mode="OBJECT")
    for obj, world in saved.items():
        obj.matrix_world = world
    bpy.context.view_layer.update()
    for side in ("right", "left"):
        split_limb(rig, children, f"leg_{side}", f"shin_{side}", KNEE_Z)

    bones = rig.pose.bones
    rigs = {}
    for side, label in (("right", "droit"), ("left", "gauche")):
        foot = bpy.data.objects.new(FEET[side], None)
        bpy.context.scene.collection.objects.link(foot)
        foot.empty_display_type, foot.empty_display_size = "CUBE", 1
        # pied dans le repere du monde : il reste plante pendant que le corps bouge
        knee = bpy.data.objects.new(f"Genou {label} • direction", None)
        bpy.context.scene.collection.objects.link(knee)
        knee.empty_display_size = 1.5
        chest_space(knee, rig, "pelvis")
        for c in list(bones[f"leg_{side}"].constraints):
            bones[f"leg_{side}"].constraints.remove(c)
        bones[f"leg_{side}"].rotation_euler = (0, 0, 0)
        bones[f"leg_{side}"].location = (0, 0, 0)
        ik = bones[f"shin_{side}"].constraints.new("IK")
        ik.target, ik.pole_target, ik.chain_count = foot, knee, 2
        rigs[side] = (foot, knee, ik)
    rig.data.pose_position = "POSE"
    for side, (foot, knee, ik) in rigs.items():
        sign = -1 if side == "right" else 1
        foot.location = (1.9 * sign, 3, 3)            # pied replie : genou bien plie
        knee.location = (2.5 * sign, -14, 7)          # genou devant
        calibrate(rig, ik, f"leg_{side}", f"shin_{side}", knee, f"genou {side}")
    return {side: (foot, knee) for side, (foot, knee, ik) in rigs.items()}


def calibrate(rig, ik, upper, lower, pole, label):
    """Choisit l'angle d'IK pour lequel l'articulation part vraiment vers son repere."""
    best = None
    for angle in range(-180, 180, 15):
        ik.pole_angle = math.radians(angle)
        bpy.context.view_layer.update()
        bones = rig.evaluated_get(bpy.context.evaluated_depsgraph_get()).pose.bones
        start = rig.matrix_world @ bones[upper].head
        joint = rig.matrix_world @ bones[lower].head
        end = rig.matrix_world @ bones[lower].tail
        axis = (end - start).normalized()
        out = joint - start
        out -= axis * out.dot(axis)
        want = pole.matrix_world.translation - start
        want -= axis * want.dot(axis)
        score = out.normalized().dot(want.normalized()) if out.length > .05 else -2
        if best is None or score > best[0]:
            best = (score, angle)
    ik.pole_angle = math.radians(best[1])
    print(f"{label} : pole_angle {best[1]} (alignement {best[0]:.3f})")


def calibrate_poles(rig, poles):
    for side, (pole, ik) in poles.items():
        sign = -1 if side == "right" else 1
        bpy.data.objects[HAND_TARGETS[side]].location = (2 * sign, -6, 21)   # poing devant le menton
        pole.location = (9 * sign, -2, 8)                                     # coude vers le bas, en dehors
        calibrate(rig, ik, f"arm_{side}", f"forearm_{side}", pole, f"coude {side}")


def chest_space(obj, rig, bone="body"):
    """Accroche obj a un os (body par defaut) ; location et rotation restent dans le repere du repos."""
    obj.parent, obj.parent_type, obj.parent_bone = rig, "BONE", bone
    obj.matrix_parent_inverse.identity()
    keep = obj.location.copy(), obj.rotation_euler.copy()
    obj.location, obj.rotation_euler = (0, 0, 0), (0, 0, 0)
    bpy.context.view_layer.update()
    obj.matrix_parent_inverse = obj.matrix_world.inverted()
    obj.location, obj.rotation_euler = keep


def reparent(obj, rig, bone):
    world = obj.matrix_world.copy()
    obj.parent_bone = bone
    obj.matrix_world = world


def clamp(obj, rule):
    inverse = obj.matrix_world.inverted()
    for v in obj.data.vertices:
        v.co = inverse @ Vector(rule(obj.matrix_world @ v.co))


# --- rythme, appuis, retard -------------------------------------------------------------------

HIT_STOP = .5           # ticks figes sur un coup d'enchainement : un accroc, pas un arret
HIT_STOP_BIG = 2        # coup final de l'Assaut, Projection : la seule vraie pause
PLANT = 4.5             # px : un pied plus proche que ca de son appui precedent reste plante
STEP_LIFT = 3           # hauteur du pied pendant un pas
STEP_TICKS = 1          # duree d'un pas
BLADE_LENGTH = 1.6      # lame allongee : environ un bloc
SNAP = 2.4              # vitesse d'arrivee au contact (x la pente moyenne) : le coup arrive lance puis se fige
WHIP = 1.7              # vitesse de depart apres l'arret : la suite repart en coup de fouet
# Decalage par partie du corps, en images (120 par seconde) : les hanches partent d'abord, puis le
# buste, le bras, et la lame arrive en dernier ; la tete et le bras libre suivent.
LEAD = {"pelvis": -3, "body": -1.5, "blade": 1, "head": 3, "hl": 3}
SHOULDER = {"hr": Vector((-5, 0, 22)), "hl": Vector((5, 0, 22))}
# Portee de la main (bras de 8,03 px). Une cible plus loin que le bras le verrouille tendu, et l'IK claque
# quand elle repasse sous la longueur du bras. Au-dela de REACH_SOFT, la distance est comprimee en douceur
# vers REACH_MAX : un coup au contact garde 25 a 30 degres de coude, rien n'est raide.
REACH_SOFT = 6.8
REACH_MAX = 7.85


def soft_reach(r):
    if r <= REACH_SOFT:
        return r
    span = REACH_MAX - REACH_SOFT
    return REACH_SOFT + span * math.tanh((r - REACH_SOFT) / span)


def big_hit(name, contacts, c):
    return (name == "assault" and c == contacts[-1]) or name == "projection"


def hold_for(name, contacts, c):
    hold = HIT_STOP_BIG if big_hit(name, contacts, c) else HIT_STOP
    return {"block": 1, "evade": 0, "evade_stance": 0, "degainage": 0, "retour_garde": 0}.get(name, hold)


def with_hit_stop(name, length, contacts, keys):
    """Tient la pose du contact (arret a l'impact) et decale la suite ; renvoie aussi le role des cles.

    Roles : strike (cle juste avant un contact : depart lent puis frappe seche), contact (tenu),
    hold (fin de l'arret : la suite part vite et ralentit), settle (retour en garde avec un leger
    depassement).
    """
    out, roles, shift, hits = [], {}, 0.0, []
    for i, (t, pose) in enumerate(keys):
        nt = t + shift
        out.append((nt, pose))
        if t not in contacts:
            continue
        hits.append(nt)
        hold = hold_for(name, contacts, t)
        if hold and i + 1 < len(keys):
            roles[nt] = "contact"
            out.append((nt + hold, dict(pose)))
            roles[nt + hold] = "hold"
            shift += hold
        else:
            roles[nt] = "hold"
    times = [t for t, _ in out]
    for a, b in zip(times, times[1:]):
        if b in hits and name not in ("evade_stance",):
            roles.setdefault(a, "strike")
    if len(times) > 2:
        roles.setdefault(times[-2], "settle")
    return length + shift, hits, out, roles


def spherical(p, shoulder, prev=None):
    """Main autour de l'epaule (rayon, azimut, elevation) : interpolee ainsi, elle decrit un arc."""
    d = Vector(p) - shoulder
    az = math.atan2(d.x, -d.y)
    if prev is not None:
        az += round((prev - az) / (2 * math.pi)) * 2 * math.pi
    return (d.length, az, math.atan2(d.z, math.hypot(d.x, d.y)))


def cartesian(v, shoulder):
    r, az, el = v
    return tuple(shoulder + Vector((r * math.cos(el) * math.sin(az), -r * math.cos(el) * math.cos(az),
                                    r * math.sin(el))))


class Motion:
    """Courbes continues d'un clip, canal par canal (Hermite monotone).

    Une pose de passage garde sa vitesse (pas d'arret a chaque cle) ; seuls les extremes s'arretent.
    Au contact, le coup arrive lance (SNAP) puis se fige ; apres l'arret il repart en fouet (WHIP).
    """

    def __init__(self, keys, roles):
        self.T = [t for t, _ in keys]
        self.chan = {}
        for name in keys[0][1]:
            vals = [pose[name] for _, pose in keys]
            if not isinstance(vals[0], (int, float, tuple)):
                continue
            if name in SHOULDER:
                out, az = [], None
                for v in vals:
                    r, a, el = spherical(v, SHOULDER[name], az)
                    out.append((soft_reach(r), a, el))
                    az = a
                vals = out
            if isinstance(vals[0], tuple):
                self.chan[name] = [self.curve(list(c), roles) for c in zip(*vals)]
            else:
                self.chan[name] = self.curve(vals, roles)

    def curve(self, V, roles):
        T, n = self.T, len(V)
        d = [(V[i + 1] - V[i]) / (T[i + 1] - T[i]) for i in range(n - 1)]
        m_in, m_out = [0.] * n, [0.] * n
        for i in range(1, n - 1):
            a, b = d[i - 1], d[i]
            m_in[i] = m_out[i] = 0. if a * b <= 0 else 2 / (1 / a + 1 / b)
        for i in range(n):
            role = roles.get(T[i])
            if role == "contact" and i > 0:
                m_in[i], m_out[i] = SNAP * d[i - 1], 0.
            elif role == "hold" and i < n - 1:
                m_in[i], m_out[i] = (SNAP * d[i - 1] if i > 0 and roles.get(T[i - 1]) != "contact" else 0.), WHIP * d[i]
        for i in range(n - 1):                      # pas de depassement : reste monotone
            if d[i] == 0:
                m_out[i] = m_in[i + 1] = 0.
                continue
            a, b = m_out[i] / d[i], m_in[i + 1] / d[i]
            if a < 0 or b < 0:
                m_out[i], m_in[i + 1] = max(0., a) * d[i], max(0., b) * d[i]
                a, b = max(0., a), max(0., b)
            if a * a + b * b > 9:
                k = 3 / math.hypot(a, b)
                m_out[i], m_in[i + 1] = m_out[i] * k, m_in[i + 1] * k
        return V, m_in, m_out

    def value(self, curve, t):
        V, m_in, m_out = curve
        T = self.T
        t = min(max(t, T[0]), T[-1])
        i = min(max(bisect.bisect_right(T, t) - 1, 0), len(T) - 2)
        h = T[i + 1] - T[i]
        u = (t - T[i]) / h
        u2, u3 = u * u, u * u * u
        return ((2 * u3 - 3 * u2 + 1) * V[i] + (u3 - 2 * u2 + u) * h * m_out[i]
                + (3 * u2 - 2 * u3) * V[i + 1] + (u3 - u2) * h * m_in[i + 1])

    def pose(self, t, lead):
        out = {}
        for name, c in self.chan.items():
            tt = t + lead.get(name, 0) / FPS_TICK
            v = tuple(self.value(x, tt) for x in c) if isinstance(c, list) else self.value(c, tt)
            out[name] = cartesian(v, SHOULDER[name]) if name in SHOULDER else v
        return out


def root_transform(pose):
    rx, ry, rz = pose["root"]
    flip = math.radians(pose["flip"])
    loc = Vector((rx, ry + WAIST * math.sin(flip), rz + WAIST - WAIST * math.cos(flip)))
    rot = Euler((flip, 0, math.radians(pose["spin"])), "XZY").to_matrix()
    return loc, rot, pose["scale"]


def grounded(pose):
    flip = (pose["flip"] + 180) % 360 - 180
    return abs(flip) < .5 and pose["root"][2] <= .5


def plant_feet(sub):
    """Pieds dans le monde, image par image. Au sol, un pied reste plante ; quand le corps l'a trop
    distance, il fait un pas (leve, puis repose la ou le corps l'attend) au lieu de glisser."""
    for t, pose in sub:
        loc, rot, scale = root_transform(pose)
        for f, w in (("fR", "wR"), ("fL", "wL")):
            pose[w] = loc + rot @ (Vector(pose[f]) * scale)
            if grounded(pose) and pose[w].z < 1.5:
                pose[w].z = 0
    for side in ("wR", "wL"):
        plant = step = None
        for t, pose in sub:
            want = pose[side]
            if not grounded(pose) or want.z > 0:
                plant = step = None
                continue
            if plant is None:
                plant = want.copy()
            if step is None and (want - plant).length > PLANT:
                step = (t, plant.copy())
            if step:
                k = (t - step[0]) / STEP_TICKS
                if k < 1:
                    e = k * k * (3 - 2 * k)
                    pose[side] = step[1].lerp(want, e) + Vector((0, 0, STEP_LIFT * math.sin(math.pi * k)))
                    continue
                plant, step = want.copy(), None
            pose[side] = plant.copy()


def record(store, rig, empties, frame):
    """Note la valeur de chaque canal a cette image ; les courbes sont ecrites d'un coup a la fin."""
    bones = rig.pose.bones
    chans = [('pose.bones["root"].location', bones["root"].location),
             ('pose.bones["root"].scale', bones["root"].scale),
             ('pose.bones["root"].rotation_euler', bones["root"].rotation_euler)]
    chans += [(f'pose.bones["{n}"].rotation_euler', bones[n].rotation_euler) for n in ("pelvis", "body", "head")]
    for path, vec in chans:
        for i, v in enumerate(vec):
            store.setdefault((rig.name, path, i), {})[frame] = v
    for key, obj in empties.items():
        path = "rotation_euler" if key == "blade" else "location"
        for i, v in enumerate(getattr(obj, path)):
            store.setdefault((obj.name, path, i), {})[frame] = v


def write_curves(store, objects):
    for obj in objects:
        for fc in fcurves(obj):
            pts = store.get((obj.name, fc.data_path, fc.array_index))
            if not pts:
                continue
            frames = sorted(pts)
            fc.keyframe_points.clear()
            fc.keyframe_points.add(len(frames))
            fc.keyframe_points.foreach_set("co", [x for f in frames for x in (f, pts[f])])
            for kp in fc.keyframe_points:
                kp.interpolation = "LINEAR"
            fc.update()


def fcurves(obj):
    ad = obj.animation_data
    if not ad or not ad.action:
        return []
    act = ad.action
    if getattr(act, "fcurves", None):
        return list(act.fcurves)
    from bpy_extras import anim_utils
    bag = anim_utils.action_get_channelbag_for_slot(act, ad.action_slot)
    return list(bag.fcurves) if bag else []


SAYA = "Fourreau"
SAYA_PULL = 6            # px : le fourreau recule le long de son axe pendant le degainage


def make_saya(rig, empties, pose):
    """Fourreau a la hanche gauche, construit autour de la lame dans la pose de degainage, accroche au bassin.

    Ses coordonnees locales sont celles du monde dans cette pose : il epouse la lame rangee."""
    pose = dict(pose, **{"f" + k[0].upper(): tuple(v) for k, v in feet(pose).items()})
    apply(rig, empties, pose)
    bpy.context.view_layer.update()
    guard, tip = point("Garde"), point("Pointe")
    axis = (tip - guard).normalized()
    side = axis.cross(Vector((0, 0, 1))).normalized()
    up = side.cross(axis)
    mouth, end = guard + axis * .7, tip + axis * 1.2
    verts = [c + side * sx * .95 + up * sy * .65 for c in (mouth, end) for sx, sy in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
    faces = [(0, 1, 2, 3), (7, 6, 5, 4), (0, 4, 5, 1), (1, 5, 6, 2), (2, 6, 7, 3), (3, 7, 4, 0)]
    mesh = bpy.data.meshes.new(SAYA)
    mesh.from_pydata([tuple(v) for v in verts], [], faces)
    saya = bpy.data.objects.new(SAYA, mesh)
    bpy.context.scene.collection.objects.link(saya)
    saya.color = (.16, .07, .09, 1)            # laque sombre
    chest_space(saya, rig, "pelvis")
    if SAYA not in SWORD_PARTS:
        SWORD_PARTS.append(SAYA)
    return saya, axis


def lengthen_blade(rig):
    """Allonge la lame depuis la garde (la reference tient une lame d'un bloc et plus)."""
    rig.data.pose_position = "REST"
    bpy.context.view_layer.update()
    guard, tip = point("Garde"), point("Pointe")
    axis = (tip - guard).normalized()
    reach = (tip - guard).dot(axis) * (BLADE_LENGTH - 1)
    for name in ("Lame", "Tranchant", "Pointe"):
        obj = bpy.data.objects[name]
        inverse = obj.matrix_world.inverted()
        for v in obj.data.vertices:
            w = obj.matrix_world @ v.co
            along = (w - guard).dot(axis)
            grow = reach if name == "Pointe" else max(0, along) * (BLADE_LENGTH - 1)
            v.co = inverse @ (w + axis * grow)
    rig.data.pose_position = "POSE"


def build():
    scene = bpy.context.scene
    rig = bpy.data.objects["Combat Rig"]
    empties = {"hr": bpy.data.objects[HAND_TARGETS["right"]],
               "hl": bpy.data.objects[HAND_TARGETS["left"]],
               "blade": bpy.data.objects[BLADE]}
    for obj in list(empties.values()) + [rig]:
        obj.animation_data_clear()
    for bone in rig.pose.bones:
        bone.location, bone.scale = (0, 0, 0), (1, 1, 1)
        bone.rotation_euler = (0, 0, 0)
    lengthen_blade(rig)
    poles = setup_elbows(rig)
    empties["pr"], empties["pl"] = poles["right"], poles["left"]
    legs = setup_knees(rig)
    empties["fr"], empties["kr"] = legs["right"]
    empties["fl"], empties["kl"] = legs["left"]
    for obj in bpy.data.objects:
        if obj.name.startswith("Repère appui"):
            obj.animation_data_clear()
            obj.hide_render = obj.hide_viewport = True
    for action in list(bpy.data.actions):
        if action.users == 0:
            bpy.data.actions.remove(action)
    scene.timeline_markers.clear()
    target = Target()

    iai = next(keys[0][1] for name, _, _, keys in sword_clips() if name == "degainage")
    saya, saya_axis = make_saya(rig, empties, iai)
    sword = [bpy.data.objects[n] for n in SWORD_PARTS]
    layout = []
    store = {}
    tick = 0
    for style, clips in (("sword", sword_clips()), ("fists", fists_clips())):
        for name, length, contacts, keys in clips:
            start = tick * FPS_TICK
            for part in sword:
                part.hide_render = part.hide_viewport = style == "fists"
                part.keyframe_insert("hide_render", frame=start)
                part.keyframe_insert("hide_viewport", frame=start)
            keys = [(t, dict(pose, **{"f" + k[0].upper(): tuple(v) for k, v in feet(pose).items()}))
                    for t, pose in keys]
            length, contacts, keys, roles = with_hit_stop(name, length, contacts, keys)
            # le fourreau recule pendant que la lame sort, puis revient a sa place
            pulls = ((0, 0), (3, 0), (4, .7), (5, 1), (8, 1), (12, 0)) if name == "degainage" else ((0, 0),)
            for t, k in pulls:
                saya.location = saya_axis * SAYA_PULL * k
                saya.keyframe_insert("location", frame=start + t * FPS_TICK)
            motion = Motion(keys, roles)
            lead = {k: v for k, v in LEAD.items() if style == "sword" or k != "hl"}
            frames = round(length * FPS_TICK)
            sub = [(fr / FPS_TICK, motion.pose(fr / FPS_TICK, lead)) for fr in range(frames + 1)]
            plant_feet(sub)
            if not store:
                insert(rig, empties, start)          # cree les courbes ; remplies par write_curves
            for t, pose in sub:
                apply(rig, empties, pose)
                empties["fr"].location, empties["fl"].location = pose["wR"], pose["wL"]
                record(store, rig, empties, start + round(t * FPS_TICK))
            record(store, rig, empties, start + frames + GAP * FPS_TICK - 1)   # tenu jusqu'au clip suivant
            target.animate(style, name, start, length, contacts, roles, dict(keys))
            scene.timeline_markers.new(f"Action · {style} · {name}", frame=start)
            for i, c in enumerate(contacts):
                label = "Contact" if i == 0 else f"Contact {i + 1}"
                scene.timeline_markers.new(f"{label} · {style} · {name}", frame=round(start + c * FPS_TICK))
            scene.timeline_markers.new(f"Sortie · {style} · {name}", frame=round(start + length * FPS_TICK))
            layout.append((style, name, start, length, contacts, [t for t, _ in keys]))
            tick += math.ceil(length) + GAP
    write_curves(store, [rig] + list(empties.values()))
    scene.frame_start, scene.frame_end = 0, tick * FPS_TICK
    # trois-quarts plus de cote : la cible ne cache plus l'attaquant ; les deux dans le cadre
    aim = Vector((0, -10, 14))
    for name, where in (("Trois-quarts", (-62, -44, 34)), ("Profil", (-75, -10, 21))):
        cam = bpy.data.objects[name]
        cam.data.ortho_scale = 66
        cam.location = where
        cam.rotation_euler = (aim - cam.location).to_track_quat("-Z", "Y").to_euler()
    game_camera()
    rig.animation_data.action.name = "Commandes de combat"
    return layout


def game_camera():
    """Vue comme en jeu : troisieme personne, derriere l'epaule droite."""
    cam = bpy.data.objects.new("Vue jeu", bpy.data.cameras.new("Vue jeu"))
    bpy.context.scene.collection.objects.link(cam)
    cam.data.lens = 24
    cam.location = (-22, 64, 36)          # environ quatre blocs derriere, au-dessus de l'epaule droite
    cam.rotation_euler = (Vector((4, -14, 12)) - cam.location).to_track_quat("-Z", "Y").to_euler()


# --- mannequin cible -----------------------------------------------------------------------------

REACH = {"sword": -17, "fists": -13}     # distance du centre de la cible a l'attaquant au contact
DUMMY = (.78, .62, .38, 1)
FLASH = (.95, .18, .16, 1)


def box(name, size, centre, colour):
    import bmesh
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1)
    for v in bm.verts:
        v.co = Vector((v.co.x * size[0] + centre[0], v.co.y * size[1] + centre[1], v.co.z * size[2] + centre[2]))
    mesh = bpy.data.meshes.new(name)
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(obj)
    obj.color = colour
    return obj


class Target:
    """Mannequin d'entrainement : encaisse, recule, s'envole ; attaque pendant le bloc et l'esquive.

    Pivot a la taille (z = 12), regarde vers +Y (vers l'attaquant). Rotation X > 0 : bascule en arriere.
    """

    def __init__(self):
        self.root = bpy.data.objects.new("Cible • reactions", None)
        bpy.context.scene.collection.objects.link(self.root)
        self.root.rotation_mode = "XYZ"
        self.arm = bpy.data.objects.new("Cible • bras qui frappe", None)
        bpy.context.scene.collection.objects.link(self.arm)
        self.arm.parent = self.root
        self.arm.location = (-6, 0, 10)
        self.parts = [
            box("Cible tete", (8, 8, 8), (0, 0, 16), DUMMY),
            box("Cible corps", (8, 4, 12), (0, 0, 6), DUMMY),
            box("Cible bras gauche", (4, 4, 12), (6, 0, 4), DUMMY),
            box("Cible jambe droite", (4, 4, 12), (-2, 0, -6), DUMMY),
            box("Cible jambe gauche", (4, 4, 12), (2, 0, -6), DUMMY),
        ]
        for part in self.parts:
            part.parent = self.root
        punch = box("Cible bras droit", (4, 4, 12), (0, 0, -6), DUMMY)
        punch.parent = self.arm
        self.parts.append(punch)

    def key(self, frame, y, z=0., tilt=0., colour=DUMMY, arm=0., constant=False):
        self.root.location = (0, y, 12 + z)
        self.root.rotation_euler = (math.radians(tilt), 0, 0)
        self.arm.rotation_euler = (math.radians(arm), 0, 0)
        self.root.keyframe_insert("location", frame=frame)
        self.root.keyframe_insert("rotation_euler", frame=frame)
        self.arm.keyframe_insert("rotation_euler", frame=frame)
        for part in self.parts:
            part.color = colour
            part.keyframe_insert("color", frame=frame)

    def animate(self, style, name, start, length, contacts, roles, keys):
        end = start + (length + GAP) * FPS_TICK - 1
        f = lambda t: min(end, start + t * FPS_TICK)
        reach = REACH[style]
        if name == "assault_dash" or name in CALM:
            self.key(f(0), -30)
            self.key(end, -30)
            return
        if name == "evade_stance":
            self.key(f(0), reach - 4)
            self.key(f(length / 2), reach - 4, z=-.4)
            self.key(end, reach - 4)
            return
        if name in ("block", "evade"):
            # la cible attaque : elle arme, frappe la ou etait le joueur, puis se replace
            hit = 1 if name == "evade" else contacts[0]
            y = reach - 5                     # a distance de bras tendu : elle avance pour frapper
            self.key(f(0), y)
            self.key(f(max(0, hit - 1.5)), y + 1, tilt=10, arm=-35)
            self.key(f(hit), y + 3, tilt=-14, arm=90)
            self.key(f(hit + (1 if name == "block" else 2)), y + (1 if name == "block" else 3.5), tilt=4 if name == "block" else -18, arm=85)
            self.key(f(length), y, arm=0)
            self.key(end, y)
            return
        first = keys[contacts[0]]["root"][1] + reach
        self.key(f(0), first)
        for i, c in enumerate(contacts):
            nxt = contacts[i + 1] if i + 1 < len(contacts) else None
            y = keys[c]["root"][1] + reach - (6 if c == contacts[-1] and len(contacts) > 1 else 0)
            hold = next((t for t, r in roles.items() if r == "hold" and c < t <= c + 3), c)
            self.key(f(c) - 1, y)
            self.key(f(c), y + .5 * (-1), tilt=16, colour=FLASH)
            self.key(f(hold), y - .5, tilt=16, colour=FLASH)
            if big_hit(name, contacts, c):
                if name == "projection":
                    flight = ((3, -3, 22, 40), (6, -5, 34, 110), (9, -6, 33, 170), (12, -7, 12, 240),
                              (14, -8, -10, 270))
                else:
                    flight = ((3, -18, 9, 80), (7, -40, 14, 210), (11, -58, -4, 290), (13, -62, -10, 270))
                for dt, dy, z, tilt in flight:
                    self.key(f(hold + dt), y + dy, z=z, tilt=tilt, colour=FLASH if dt < 4 else DUMMY)
                self.key(end, y + flight[-1][1], z=-10, tilt=270)
            elif c != contacts[-1] and big_hit(name, contacts, contacts[-1]) and c == contacts[-2]:
                self.key(f(hold + 1.5), y - 6, tilt=30)
                self.key(f(hold + 4), y - 7, tilt=22)
            elif nxt is not None and hold + 4.5 > nxt - .5:
                # enchainement : pas le temps de se redresser, elle encaisse le suivant encore penchee
                self.key(f(min(hold + 1.5, (hold + nxt) / 2)), y - 3, tilt=24)
            else:
                self.key(f(hold + 1.5), y - 3, tilt=26)
                self.key(f(hold + 4.5), y - 3.5, tilt=0)
        if not big_hit(name, contacts, contacts[-1]):
            self.key(end, keys[contacts[-1]]["root"][1] + reach - 3.5)


# --- effets de previsualisation : trainees de lame et de poing, eclats aux contacts ---------------

DEFENSIVE = {"evade_stance", "evade", "block"}   # pas de trainee
FLOURISH = {"degainage", "retour_garde"}         # trainee sans eclats : la lame ne touche rien
CALM = {"degainage", "repos_epaule", "epaule_attente", "retour_garde"}   # cible a l'ecart
TRAIL_TICKS = 1.5        # trainee courte : elle suit la lame au lieu de dessiner tout le geste
TRAIL_SPEED = 1.0        # pixels par image : en dessous, pas de trainee
BURST_TICKS = 2
SPARK_TICKS = 3
DEBRIS_TICKS = 7
RING_TICKS = 5
SHAKE_TICKS = 3
SPARKS, DEBRIS = 14, 10
TRAIL_COLOUR = (.86, .92, 1, .26)    # voile translucide
TRAIL_EDGE = (1, 1, 1, .7)           # fin liseré qui suit la pointe
TRAIL_BAND = .38                     # part de la lame couverte, depuis la pointe
# Aura : flammes de mana communes a tous les personnages (neutres, sans couleur de magie).
AURA_LIFE = 14           # images de vie d'une flamme
AURA_OUTER = (.7, .85, 1, .32)
AURA_INNER = (1, 1, 1, .6)
GHOSTS = ((4, .22), (8, .14), (12, .07))   # images de retard et opacite des images fantomes
GHOST_COLOUR = (.78, .88, 1)
FAST = .45               # px par image du buste : au-dessus, images fantomes et lignes de vitesse
LINES, LINE_LIFE = 10, 5


def rig_child(obj):
    while obj:
        if obj.name == "Combat Rig":
            return True
        obj = obj.parent
    return False


def flame(base, axis, length, width, cam):
    """Langue de flamme tournee vers la camera : large au tiers, pointue au bout."""
    side = axis.cross(cam)
    side = side.normalized() if side.length > 1e-4 else Vector((1, 0, 0))
    mid = base + axis * length * .3
    return [base, mid - side * width / 2, base + axis * length, mid + side * width / 2]   # face a la camera


def point(name, along=None, toward=None):
    obj = bpy.data.objects[name]
    centre = sum((obj.matrix_world @ v.co for v in obj.data.vertices), Vector()) / len(obj.data.vertices)
    return centre


def mesh_object(name, colour):
    obj = bpy.data.objects.new(name, bpy.data.meshes.new(name))
    obj.color = colour
    bpy.context.scene.collection.objects.link(obj)
    return obj


def ring_mesh(inner=.82, segments=40):
    verts, faces = [], []
    for i in range(segments):
        a = 2 * math.pi * i / segments
        verts += [(math.cos(a), math.sin(a), 0), (math.cos(a) * inner, math.sin(a) * inner, 0)]
        j = (i + 1) % segments
        faces.append((2 * i, 2 * j, 2 * j + 1, 2 * i + 1))
    mesh = bpy.data.meshes.new("Onde")
    mesh.from_pydata(verts, [], faces)
    return mesh


def setup_effects(layout):
    """Traine, aura, images fantomes, lignes de vitesse, eclats, debris, onde et secousse, a chaque image."""
    import random
    scene = bpy.context.scene
    parts = [o for o in scene.objects if o.type == "MESH" and rig_child(o)]
    local = {o.name: [v.co.copy() for v in o.data.vertices] for o in parts}
    faces = {o.name: [tuple(f.vertices) for f in o.data.polygons] for o in parts}
    rnd = random.Random(7)
    emitters = [(o.name, rnd.randrange(len(local[o.name])))
                for o in parts if o.name not in SWORD_PARTS for _ in range(3)]
    track, pose_at = {}, {}
    for frame in range(scene.frame_start, scene.frame_end + 1):
        scene.frame_set(frame)
        track[frame] = {"tip": point("Pointe"), "base": point("Garde"),
                        "fr": point("Poing right"), "fl": point("Poing left"), "chest": point("Torse")}
        pose_at[frame] = {o.name: o.matrix_world.copy() for o in parts if not o.hide_render}
    clip_at = {}
    for i, (style, name, start, length, contacts, keyed) in enumerate(layout):
        for f in range(start, int(start + (length + GAP) * FPS_TICK)):
            clip_at[f] = i
    for frame in track:
        prev = track[frame - 1] if clip_at.get(frame - 1) == clip_at.get(frame) else track[frame]
        track[frame]["vel"] = track[frame]["chest"] - prev["chest"]
    style_at, striking, hits = {}, set(), []
    for style, name, start, length, contacts, keyed in layout:
        for f in range(start, int(start + (length + GAP) * FPS_TICK)):
            style_at[f] = style
        for c in contacts:
            f = round(start + c * FPS_TICK)
            hold = hold_for(name, contacts, c)
            if name == "evade":
                continue
            if name in FLOURISH:
                striking.update(range(f - int(2 * FPS_TICK), f + int(2 * FPS_TICK)))
                continue
            if name == "block":
                at = (track[f]["fr"] + track[f]["fl"]) / 2 + Vector((0, -2, 0))
                hits.append(dict(f=f, at=at, push=Vector((0, 1, 0)), big=False, power=.6))
                continue
            striking.update(range(f - int(1.6 * FPS_TICK), f + int((hold + 1.2) * FPS_TICK)))
            key = "tip"
            if style == "fists":
                speed = {k: (track[f][k] - track[f - 3][k]).length for k in ("fr", "fl")}
                key = max(speed, key=speed.get)
            push = track[f][key] - track[f - 3][key]
            push = push.normalized() if push.length > .1 else Vector((0, -1, 0))
            big = big_hit(name, contacts, c)
            hits.append(dict(f=f, at=track[f][key] + push * 2, push=push, big=big, power=1.5 if big else .7))
    for hit in hits:                                 # directions des eclats et debris, tirees une fois
        rnd = random.Random(hit["f"])
        hit["sparks"] = [(hit["push"] * 1.3 + Vector([rnd.uniform(-1, 1) for _ in range(3)])).normalized()
                         for _ in range(SPARKS)]
        hit["debris"] = [(Vector((math.cos(a), math.sin(a), 0)), rnd.uniform(.6, 1.2), rnd.uniform(-8, 8))
                         for a in [rnd.uniform(0, 2 * math.pi) for _ in range(DEBRIS)]]

    power = {}
    for f in track:
        p = .45 + (.55 if f in striking else 0) + min(.6, track[f]["vel"].length * .6)
        for h in hits:
            if h["big"] and -12 <= f - h["f"] < 18:
                p += .5
        power[f] = min(p, 1.4)
    fast = {f for f in track if track[f]["vel"].length > FAST}     # ruee, vol, salto, tour : pas chaque coup

    aura = (mesh_object("Aura", AURA_OUTER), mesh_object("Aura coeur", AURA_INNER))
    ghosts = [mesh_object(f"Image fantome {d}", GHOST_COLOUR + (a,)) for d, a in GHOSTS]
    lines = mesh_object("Lignes de vitesse", (1, 1, 1, .5))
    trail = mesh_object("Trainee", TRAIL_COLOUR)
    edge = mesh_object("Trainee bord", TRAIL_EDGE)
    burst = bpy.data.objects.new("Eclat", star_mesh())
    burst.color = (1, .92, .55, 1)
    scene.collection.objects.link(burst)
    cube = bpy.data.meshes.new("Eclat losange")
    import bmesh
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1)
    bm.to_mesh(cube)
    bm.free()
    sparks = []
    for i in range(SPARKS):
        o = bpy.data.objects.new(f"Eclat {i}", cube)
        o.color = (1, 1, 1, 1) if i % 2 else (1, .82, .3, 1)
        scene.collection.objects.link(o)
        sparks.append(o)
    debris = []
    for i in range(DEBRIS):
        o = bpy.data.objects.new(f"Debris {i}", cube)
        o.color = (.42, .47, .53, 1)
        scene.collection.objects.link(o)
        debris.append(o)
    ring = bpy.data.objects.new("Onde au sol", ring_mesh())
    ring.color = (.92, .95, 1, 1)
    scene.collection.objects.link(ring)
    cams = [o for o in scene.objects if o.type == "CAMERA"]
    home = {c.name: c.location.copy() for c in cams}
    zoom = {c.name: (c.data.ortho_scale, c.data.lens) for c in cams}

    def fill(obj, verts, faces_):
        obj.data.clear_geometry()
        obj.data.from_pydata([tuple(v) for v in verts], [], faces_)
        obj.data.update()

    def draw_aura(f, cam):
        if style_at.get(f) is None:
            for o in aura:
                fill(o, [], [])
            return
        layers = ([], []), ([], [])
        for born in range(f - AURA_LIFE + 1, f + 1):
            if born not in pose_at or clip_at.get(born) != clip_at.get(f):
                continue
            r = random.Random(born * 31)
            count = round(2 + 4 * power[born])
            for _ in range(count):
                name, vi = emitters[r.randrange(len(emitters))]
                if name not in pose_at[born]:
                    continue
                age = (f - born) / AURA_LIFE
                start = pose_at[born][name] @ local[name][vi]
                rise = Vector((r.uniform(-.25, .25), r.uniform(-.25, .25), 1)).normalized()
                drift = -track[born]["vel"] * 4          # la flamme reste en arriere quand le corps file
                out = start - track[born]["chest"]
                out = Vector((out.x, out.y, 0)).normalized() * 1.5 if out.length > .1 else Vector()
                # derriere la silhouette (le corps la cache en partie) et poussee vers l'exterieur : un halo
                base = start + out + cam * 5 + rise * (r.uniform(6, 12) * age) + drift * age
                axis = (rise * 2 + drift * .4).normalized()
                size = power[born] * r.uniform(.8, 1.3) * (1 - age) ** .7
                for (verts, fcs), scale in zip(layers, (1, .5)):
                    n = len(verts)
                    verts += flame(base - cam * (.05 if scale < 1 else 0), axis, 8 * size * scale,
                                   2.8 * size * scale, cam)
                    fcs.append((n, n + 1, n + 2, n + 3))
        for o, (verts, fcs) in zip(aura, layers):
            fill(o, verts, fcs)

    def draw_ghosts(f):
        for obj, (d, _) in zip(ghosts, GHOSTS):
            g = f - d
            if f not in fast or g not in pose_at or clip_at.get(g) != clip_at.get(f) \
                    or (track[f]["chest"] - track[g]["chest"]).length < 2.5:
                fill(obj, [], [])
                continue
            verts, fcs = [], []
            for name, m in pose_at[g].items():
                n = len(verts)
                verts += [m @ v for v in local[name]]
                fcs += [tuple(n + i for i in face) for face in faces[name]]
            fill(obj, verts, fcs)

    def draw_lines(f, cam):
        verts, fcs = [], []
        for born in range(f - LINE_LIFE + 1, f + 1):
            v = track.get(born, {}).get("vel")
            if v is None or v.length < FAST * 1.6 or clip_at.get(born) != clip_at.get(f):
                continue
            r = random.Random(born * 17)
            axis = -v.normalized()
            side = axis.cross(Vector((0, 0, 1)))
            side = side.normalized() if side.length > 1e-3 else Vector((1, 0, 0))
            up = axis.cross(side)
            for _ in range(2):
                a = r.uniform(0, 2 * math.pi)
                age = (f - born) / LINE_LIFE
                centre = track[born]["chest"] + (side * math.cos(a) + up * math.sin(a)) * r.uniform(8, 16)
                centre += axis * (r.uniform(4, 10) + 30 * age)
                n = len(verts)
                verts += flame(centre, axis, r.uniform(14, 26) * (1 - age), .35, cam)
                fcs.append((n, n + 1, n + 2, n + 3))
        fill(lines, verts, fcs)

    def live(ticks):
        return [(h, (scene.frame_current - h["f"]) / (ticks * FPS_TICK)) for h in hits
                if 0 <= scene.frame_current - h["f"] < ticks * FPS_TICK]

    def draw(scene, depsgraph=None):
        f = scene.frame_current
        style = style_at.get(f)
        span = int(TRAIL_TICKS * FPS_TICK)
        cam = scene.camera.matrix_world.to_quaternion() @ Vector((0, 0, -1))
        body, rim = ([], []), ([], [])
        for key in (("tip",) if style == "sword" else ("fr", "fl")):
            frames = [g for g in range(f - span, f + 1) if g in track and style_at.get(g) == style and g in striking]
            for ga, gb in zip(frames, frames[1:]):
                if gb != ga + 1:
                    continue
                a, b = track[ga], track[gb]
                if (b[key] - a[key]).length < TRAIL_SPEED:
                    continue
                wa, wb = 1 - (f - ga) / span, 1 - (f - gb) / span       # 1 a la tete, 0 a la queue
                if key == "tip":
                    quads = ((body, TRAIL_BAND), (rim, .05))
                    shape = lambda w, s, A=a, B=b: (A["tip"], B["tip"], B["tip"].lerp(B["base"], s * wb),
                                                    A["tip"].lerp(A["base"], s * wa))
                else:
                    side = (b[key] - a[key]).cross(cam).normalized()
                    quads = ((body, 1.1), (rim, .2))
                    shape = lambda w, s, A=a[key], B=b[key], n=side: (A + n * s * wa, B + n * s * wb,
                                                                       B - n * s * wb, A - n * s * wa)
                for (verts, faces), size in quads:
                    lift = -cam * (.06 if verts is rim[0] else 0)
                    n = len(verts)
                    verts += [v + lift for v in shape(None, size)]
                    faces.append((n, n + 1, n + 2, n + 3))
        for obj, (verts, fcs) in ((trail, body), (edge, rim)):
            fill(obj, verts, fcs)
        draw_aura(f, cam)
        draw_ghosts(f)
        draw_lines(f, cam)

        now = live(BURST_TICKS)
        burst.hide_render = burst.hide_viewport = not now
        if now:
            h, k = now[-1]
            burst.location = h["at"]
            burst.scale = ((1 + 1.6 * k) * (1.3 if h["big"] else .8),) * 3
            burst.rotation_euler = (0, 0, k * 1.2)
        now = live(SPARK_TICKS)
        for i, o in enumerate(sparks):
            o.hide_render = o.hide_viewport = not now
            if now:
                h, k = now[-1]
                out = 1 - (1 - k) ** 3
                o.location = h["at"] + h["sparks"][i] * (1.5 + (17 if h["big"] else 10) * out)
                o.scale = ((.95 if h["big"] else .6) * (1 - k),) * 3
                o.rotation_euler = (.6 + i, .8, k * 3 + i)
        now = [(h, k) for h, k in live(DEBRIS_TICKS) if h["big"]]
        for i, o in enumerate(debris):
            o.hide_render = o.hide_viewport = not now
            if now:
                h, k = now[-1]
                d, size, spin = h["debris"][i]
                ground = Vector((h["at"].x, h["at"].y, 0))
                o.location = ground + d * (3 + 20 * k) + Vector((0, 0, max(0, 26 * k - 28 * k * k) + .6 * size))
                o.scale = (1.7 * size,) * 3
                o.rotation_euler = (spin * k, spin * .7 * k, spin * .4 * k)
        now = [(h, k) for h, k in live(RING_TICKS) if h["big"]]
        ring.hide_render = ring.hide_viewport = not now
        if now:
            h, k = now[-1]
            ring.location = (h["at"].x, h["at"].y, .15)
            r = 2 + 24 * (1 - (1 - k) ** 2)
            ring.scale = (r, r, 1)
        for c in cams:
            c.location = home[c.name]
            c.data.ortho_scale, c.data.lens = zoom[c.name]
        now = [(h, k) for h, k in live(RING_TICKS) if h["big"]]
        if now:                                      # coup final : la camera pousse vers l'impact
            h, k = now[-1]
            push = (1 - k) ** 2
            scene.camera.data.ortho_scale = zoom[scene.camera.name][0] * (1 - .1 * push)
            scene.camera.data.lens = zoom[scene.camera.name][1] * (1 + .12 * push)
        now = live(SHAKE_TICKS)
        if now:
            h, k = now[-1]
            amp = h["power"] * (1 - k) ** 2
            q = scene.camera.matrix_world.to_quaternion()
            scene.camera.location = home[scene.camera.name] + q @ Vector((math.sin(f * 2.7) * amp, math.cos(f * 3.9) * amp, 0))

    bpy.app.handlers.frame_change_post.append(draw)
    scene.render.use_lock_interface = True


def star_mesh():
    """Etoile a pointes : un icosaedre dont un sommet sur deux est tire vers l'exterieur."""
    import bmesh
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=1, radius=1)
    for i, v in enumerate(bm.verts):
        v.co *= 1.9 if i % 2 == 0 else .55
    mesh = bpy.data.meshes.new("Eclat")
    bm.to_mesh(mesh)
    bm.free()
    return mesh


def stamp(text, size=20):
    r = bpy.context.scene.render
    r.use_stamp = bool(text)
    for flag in ("use_stamp_date", "use_stamp_time", "use_stamp_render_time", "use_stamp_frame",
                 "use_stamp_camera", "use_stamp_lens", "use_stamp_scene", "use_stamp_filename",
                 "use_stamp_memory", "use_stamp_hostname", "use_stamp_marker", "use_stamp_frame_range"):
        setattr(r, flag, False)
    r.use_stamp_note = True
    r.stamp_note_text = text
    r.stamp_font_size = size


def render(layout, folder, only, ticks="all", cell=520):
    """Rend chaque tick (ou seulement les cles) des deux cameras, puis une planche par clip."""
    scene = bpy.context.scene
    folder = Path(folder)
    scene.render.resolution_x = scene.render.resolution_y = cell
    scene.render.image_settings.media_type = "IMAGE"
    scene.render.image_settings.file_format = "PNG"
    for style, name, start, length, contacts, keyed in layout:
        if only and f"{style}/{name}" not in only and style not in only:
            continue
        chosen = sorted(set(keyed) | set(contacts)) if ticks == "keys" else list(range(math.ceil(length) + 1))
        rows = []
        for camera in ("Trois-quarts", "Profil"):
            scene.camera = bpy.data.objects[camera]
            out = folder / f"{style}_{name}" / camera
            out.mkdir(parents=True, exist_ok=True)
            row = []
            for t in chosen:
                scene.frame_set(start + round(t * FPS_TICK))
                hit = any(abs(t - c) < .01 for c in contacts)
                label = f"t{int(t):02d}" if float(t).is_integer() else f"t{t:04.1f}"
                stamp(f"{name}  {label}{'  CONTACT' if hit else ''}")
                path = out / f"{label}{'c' if hit else '_'}.png"
                scene.render.filepath = str(path)
                bpy.ops.render.render(write_still=True)
                row.append(path)
            rows.append(row)
        sheet(rows, folder / f"{style}_{name}.png", cell)
    stamp("")


def sheet(rows, path, cell, cols=10):
    """Assemble les images (une rangee par camera, coupee tous les `cols` ticks) avec numpy."""
    import numpy as np
    bands = []
    for i in range(0, len(rows[0]), cols):
        for row in rows:
            tiles = []
            for p in row[i:i + cols]:
                img = bpy.data.images.load(str(p))
                px = np.array(img.pixels[:], dtype=np.float32).reshape(cell, cell, 4)
                bpy.data.images.remove(img)
                tiles.append(px)
            blank = np.tile(np.array([.13, .15, .18, 1], np.float32), (cell, cell, 1))
            tiles += [blank] * (min(cols, len(rows[0])) - len(tiles))
            bands.append(np.concatenate(tiles, axis=1))
    bands.reverse()                           # les pixels Blender partent du bas
    full = np.concatenate(bands, axis=0)
    h, w = full.shape[:2]
    out = bpy.data.images.new("planche", w, h, alpha=True)
    out.pixels.foreach_set(full.ravel())
    out.filepath_raw = str(path)
    out.file_format = "PNG"
    out.save()
    bpy.data.images.remove(out)


def video(path, speed, camera="Trois-quarts", size=(520, 520)):
    """Toute la frise, 60 images/s (une sur deux), nom du clip en surimpression."""
    scene = bpy.context.scene
    scene.camera = bpy.data.objects[camera]
    scene.render.resolution_x, scene.render.resolution_y = size
    scene.frame_step = 2
    scene.render.fps = int(60 * speed)
    scene.render.image_settings.media_type = "VIDEO"
    scene.render.image_settings.file_format = "FFMPEG"
    scene.render.ffmpeg.format = "MPEG4"
    scene.render.ffmpeg.codec = "H264"
    scene.render.use_stamp = True
    for flag in ("use_stamp_date", "use_stamp_time", "use_stamp_render_time", "use_stamp_frame",
                 "use_stamp_camera", "use_stamp_lens", "use_stamp_scene", "use_stamp_filename",
                 "use_stamp_memory", "use_stamp_hostname"):
        setattr(scene.render, flag, False)
    scene.render.use_stamp_marker = True
    scene.render.stamp_font_size = 22
    scene.render.filepath = str(path)
    bpy.ops.render.render(animation=True)


def main():
    argv = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    layout = build()
    bpy.ops.wm.save_as_mainfile(filepath=str(OUTPUT))
    print(f"Saved {len(layout)} clips to {OUTPUT}")
    for style, name, start, length, contacts, _ in layout:
        print(f"CLIP {style}/{name}: {length} ticks, contacts {contacts}")
    if "--render" in argv or "--video" in argv:
        setup_effects(layout)
    if "--render" in argv:
        only = set(argv[argv.index("--only") + 1].split(",")) if "--only" in argv else set()
        render(layout, argv[argv.index("--render") + 1], only, "keys" if "--keys" in argv else "all")
    if "--video" in argv:
        folder = Path(argv[argv.index("--video") + 1])
        video(folder / "combat_commandes_vitesse_reelle.mp4", 1)
        video(folder / "combat_commandes_ralenti.mp4", .5)
        video(folder / "combat_commandes_vue_jeu.mp4", 1, "Vue jeu", (960, 540))


main()
