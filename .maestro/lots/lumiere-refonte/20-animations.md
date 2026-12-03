---
type: report
title: Lot lumiere-refonte — animations des cinq techniques (rôle Animation)
created: 2026-12-02
tags:
  - animation
  - geckolib
  - lumiere
  - patry
related:
  - '[[11-competences]]'
  - '[[05-references]]'
  - '[[10-modele]]'
  - '[[00-cahier-des-charges]]'
---

# Lot `lumiere-refonte` — animations

Rédigé par le rôle Animation le 2026-12-02, à partir de [[11-competences]]
(déroulés en ticks), [[05-references]] (silhouettes, sphère tenue à deux
mains) et [[10-modele]] (Blockbench non applicable : rig de Patry inchangé).

## Moteur et périmètre

- **Moteur unique : GeckoLib**, contrôleur `actions` de `PatryEntity`, qui
  joue `animation.<id du sort>` (déclenché par `onSpellCast`, appelé par
  `SpellCaster.castNpc` **au tick 0 du sort**). Aucun clip Player Animator ni
  Epic Fight n'est touché ; aucun moteur n'est mélangé dans un clip.
- **Rotations seules** : aucune clé `position`, la racine (`root`) n'est jamais
  animée (pas de translation horizontale).
- **Raccords** : chaque clip part de la pose neutre au tick 0 et y revient à
  son dernier tick, comme les clips voisins (`idle`, `dash`, ultime). Le
  contrôleur `actions` fond en 1 tick.
- **Joueur : pas de clip.** Le joueur qui lance une technique de lumière n'a
  aujourd'hui aucune pose de sort (seul l'ultime a `judgment_player`, lu par
  `JudgmentPlayerAnimation`). En donner une demande du code client (Java), hors
  de ce rôle. Proposition au développeur Java : réutiliser le mécanisme de
  `JudgmentPlayerAnimation` avec ces mêmes clips (bras gauche de Patry → bras
  droit du joueur, comme le fait `tools/cinematic/judgment_poses.py`). C'est
  optionnel : rien dans le cahier des charges ne l'impose.

## Production

- Script : `tools/anim/light_technique_poses.py` (nouveau). Il réécrit les cinq
  clips dans `src/main/resources/assets/blackclover/animations/patry.animation.json`
  et dans la source `blockbench/patry.bbmodel`, sans toucher aux autres clips
  (vérifié : seules ces cinq entrées diffèrent de `HEAD`).
- Commandes :

  ```bash
  python3 tools/anim/light_technique_poses.py           # écrit et vérifie
  python3 tools/anim/light_technique_poses.py --check   # vérifie seulement
  ```

- Le contrôle (`--check`) vérifie : durée en ticks, os existants dans
  `geo/patry.geo.json`, absence de translation, départ et retour à la pose
  neutre, **une clé à chaque instant de contact**, et la même durée dans le
  `.bbmodel`. Lancé sur les anciens clips il échouait (51 erreurs) ; après
  écriture : « vérification réussie ».
- `tools/create_patry_assets.py` réécrit les anciens clips s'il est relancé :
  un commentaire y renvoie désormais au nouveau script, à relancer après lui
  (même convention que l'ultime avec `judgment_poses.py`).
- Outils de reciblage de `tools/anim/` : **non utilisés** (pas de capture,
  poses écrites à la main), donc aucune fenêtre de reciblage n'a été retenue.

## Clips produits

Bras du sort = bras gauche de Patry (le droit tient l'épée). 1 tick = 0,05 s.

| Clip | Ancienne durée | Nouvelle durée | Contacts (ticks) calés sur `LightCombat` | Os animés |
| --- | --- | --- | --- | --- |
| `animation.light_sword_of_judgment` | 0,70 s (14 t) | **1,40 s (28 t)** | tirs 10, 12, …, 24 | arm_left, arm_right, body, head, mantle |
| `animation.bright_judgment_whip` | 0,38 s (7,6 t) | **1,40 s (28 t)** | claquements 5, 12, 19 | arm_left, arm_right, body, head, mantle, leg_left, leg_right |
| `animation.heaven_splitting_flash` | 0,95 s (19 t) | **1,50 s (30 t)** | faisceaux 14, 17, 20, 23, 26 | arm_left, arm_right, body, head, mantle |
| `animation.light_shaft_of_divine_punishment` | 1,45 s (29 t) | **2,25 s (45 t)** | libération 23, toucher 27 (t − R = 4, R = 23) | arm_left, arm_right, body, head, legs, mantle |
| `animation.healing_ray_of_light` | 1,75 s (35 t) | **2,10 s (42 t)** | soins 10, 15, 20, 25, 30, 35 | arm_left, arm_right, body, head, legs, mantle |

### 1. Épées du jugement (28 ticks)

- 0–7 : armement, bras gauche levé au-dessus de l'épaule (−152°), corps qui se
  cambre, tête levée.
- 7–9 : tenue, léger tremblement du bras (lames qui visent).
- 10 : lancer, bras tendu vers la cible (−82°), buste en avant.
- 10–24 : un coup de poignet tous les 2 ticks, un par lame (8 tirs).
- 24–28 : retour à la pose neutre.

### 2. Fouet du jugement (28 ticks)

- 0–4 : poing levé (le manche naît dans le poing), armé à gauche, buste tourné.
- 5 : fouetté gauche → droite (buste de +28° à −40° en lacet).
- 12 : fouetté droite → gauche (buste à +30°).
- 17 puis 19 : bras armé au-dessus de la tête, puis fouetté haut → bas (buste
  penché à +15°).
- 19–28 : tenue brève pendant l'effondrement, puis retour. Appui jambes écartées
  pendant tout le sort.

### 3. Éclair qui fend le ciel (30 ticks)

- 0–6 : mains ramenées devant la poitrine (la lumière se concentre), buste et
  tête penchés.
- 7–11 : les bras s'ouvrent en V au-dessus des épaules (couronne d'orbes).
- 14–26 : pose tenue, petit recul du buste à chaque faisceau.
- 27–30 : retour.

### 4. Rayon du châtiment divin (45 ticks, PNJ)

- 0–22 : sphère tenue à deux mains devant le torse, buste cambré (−15°),
  jambes en appui ; les mains s'écartent un peu à mesure que la sphère grossit.
- 23 : libération, les deux bras poussent en avant (−90°), buste en avant.
- 27 : toucher, recul maximal du buste (+18°), cape au plus haut.
- 23–34 : pose tenue 12 ticks.
- 35–45 : relâchée sur le filament et la retombée.
- **Joueur** : sans objet (pas de clip joueur, voir plus haut). Si le
  développeur Java en ajoute un, la charge du joueur a lieu dans `SpellCaster`
  et R = 0 : il faudra une version sans les 23 ticks de charge.

### 5. Rayon de soin (42 ticks)

- 0–6 : posture basse, main gauche ramenée sur le torse, tête inclinée.
- 6–35 : immobile, une respiration légère (bras et buste) à chaque pulsation,
  tous les 5 ticks, avec une clé sur chaque soin.
- 36–42 : retour sur la dispersion client des perles. Le serveur finit au
  tick 36 ; si le PNJ relance un sort entre-temps, GeckoLib coupe ce retour, ce
  qui est sans conséquence.
- Interruption par un dégât : le serveur arrête le sort mais **le clip
  continue** (GeckoLib n'est pas prévenu). À trancher par le développeur Java :
  soit l'accepter, soit déclencher `dash` ou un arrêt du contrôleur `actions`
  dans `stop`. Je ne l'impose pas.

## Contrôle visuel fait (Blockbench, hors jeu)

Le `.bbmodel` a été ouvert dans Blockbench 5.2.4 par le MCP, et 16 poses ont
été rendues dans la vue d'animation (ticks 7, 10 et 24 des épées ; 4, 5, 12
et 19 du fouet ; 6, 11 et 20 de l'éclair ; 14, 24, 27 et 34 du rayon, dont deux
de face ; 20 du soin). Le projet a été refermé sans enregistrement. Images de
travail : `.maestro/playbooks/Working/poses_lumiere.jpg` et
`Working/shaft_face_{14,27}.png` (non versionnées).

Constats :

- Les silhouettes attendues se lisent : bras armé puis tendu des épées, bras
  levés en V de l'éclair, poussée des deux bras du rayon au tick 27, posture
  basse du soin.
- **Point à juger** : pendant la charge du rayon (tick 14), de face, les mains
  paraissent **plus écartées que jointes** autour de la sphère. La pose
  reprend les angles de l'ancien clip (−67°, ±19°, ±20°). Si la sphère VFX
  (diamètre final en jeu) ne tient pas entre les mains, il faudra resserrer le
  lacet (Y) des deux bras.

## Ce qui n'a pas été vu tourner

**Aucun de ces clips n'a été observé en client.** Ils ne sont donc pas
validés. Le contrôle garantit les durées et les clés de contact, pas la
lisibilité en mouvement. Restent à voir en jeu :

1. Le mouvement entre les clés (interpolation linéaire), notamment les
   fouettés du fouet en 1 tick (4 → 5 et 11 → 12) : ils peuvent sauter plutôt
   que claquer.
2. La synchronisation réelle avec les effets : le clip part au tick du lancer
   côté serveur, mais il est reçu par le client avec la latence réseau (un ou
   deux ticks en solo).
3. Le rendu du contrôleur `actions` par-dessus `movement` (marche pendant le
   rayon ou le soin, alors que le sort est immobile).
4. La lisibilité des poses à distance de combat (10 à 20 blocs) et le
   comportement de la cape (`mantle`) avec ses fortes rotations.
5. La pose du joueur : il n'y en a aucune (voir « Moteur et périmètre »).

Aucun GameTest de mêlée n'est concerné : ces clips sont purement visuels et ne
déplacent aucun instant de contact côté serveur.
