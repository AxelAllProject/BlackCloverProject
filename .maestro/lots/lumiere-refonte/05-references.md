---
type: research
title: Lot lumiere-refonte — ce que montre l'animé (5 techniques de Patry)
created: 2026-12-02
tags:
  - references
  - lumiere
  - patry
related:
  - '[[demande]]'
  - '[[00-cahier-des-charges]]'
  - '[[ULTIME_JUGEMENT]]'
  - '[[GUIDE_01_ULTIMES_CINEMATIQUES]]'
---

# Lot `lumiere-refonte` — références

> **Demande à l'utilisateur.** Aucun dossier `references/combat/patry/<technique>/`
> n'existe. Le fouet, l'éclair et les épées ont pu être relevés dans l'épisode
> local « Yami vs Licht Let Loose ». En revanche, **le Rayon du châtiment divin
> et le Rayon de soin n'apparaissent dans aucune vidéo du poste**.
> Pour chiffrer le rayon sur la source, déposer un extrait de l'épisode 35
> (Gauche renvoie le rayon avec son miroir) dans
> `references/combat/patry/light_shaft_of_divine_punishment/`. Pour le soin,
> déposer un extrait de l'épisode 34 (Licht se soigne) dans
> `references/combat/patry/healing_ray_of_light/`. En attendant, ces deux
> sections s'appuient sur des sources écrites et sur une vidéo de substitution,
> et le disent.

## Méthode et sources

### Vidéos locales découpées

Images extraites avec `tools/refs/extract_frames.py`. ffmpeg est absent du poste, donc le script a utilisé Blender 5.3 en arrière-plan. Il a fonctionné à chaque fois. Les images sont rangées sous `.maestro/playbooks/Working/frames_*`. J'ai assemblé les planches avec un petit script Blender temporaire, hors dépôt.

| Commande | Passage | Ce qu'on y voit |
| --- | --- | --- |
| `python3 tools/refs/extract_frames.py "references/combat/anime/Yami vs Licht Let Loose!  Black Clover.mp4" --fps 1 --width 320` | YL, tout l'épisode (143 s) | Repérage |
| `… "Yami vs Licht Let Loose!  Black Clover.mp4" --fps 6 --start 0:43 --end 1:00 --width 320` | YL 0:43–1:00 | **Fouet**, puis **éclair** (orbes et faisceaux) |
| `… "Yami vs Licht Let Loose!  Black Clover.mp4" --fps 4 --start 1:36 --end 2:23 --width 320` | YL 1:36–2:23 | Épée de lumière au corps à corps, coups de fouet, voile blanc |
| `… "Licht Rampage!  Black Clover.mp4" --fps 4 --start 2:13 --end 2:22 --width 480` | LR 2:13–2:22 | Colonne de lumière qui tombe du ciel (substitut du rayon) |

Planches existantes (24 images régulières, `references/combat/extraits/`) :

- `5_variantes_magiques/01_pluie_epees_lumiere_ville` (US 59–75) ;
- `5_variantes_magiques/02_licht_epees_lumiere` (YL 14–31) ;
- `5_variantes_magiques/03_licht_barrage_lumiere` (YL 76–95) ;
- `4_aerien_vitesse/05_asta_licht_dash_aerien` (LR 133–142).

En tout, **sept planches et quatre images seules** ont été ouvertes.

Le « Licht » de « Yami vs Licht » et de « Ultimate Speed » est Patry déguisé : cheveux blancs, marque rouge, grimoire à trèfle doré. C'est donc la bonne source pour les quatre techniques offensives. Dans « Licht Rampage », le vrai Licht manie la magie d'épée. **La colonne de lumière de LR 2:15 n'a pas de lanceur à l'image et je ne l'attribue pas** : elle ne sert que de modèle de forme et de rythme.

### Sources écrites, consultées le 2026-12-02

blackclover.fandom.com répondait HTTP 402 à toute lecture directe. Les faits ci-dessous viennent des extraits de ces pages renvoyés par le moteur de recherche, pas d'une lecture complète. Ce qui n'a pas pu être recoupé est marqué **[non vérifié]**.

- https://blackclover.fandom.com/wiki/Light_Sword_of_Judgment
- https://blackclover.fandom.com/wiki/Bright_Judgment_Whip
- https://blackclover.fandom.com/wiki/Heaven-Splitting_Flash
- https://blackclover.fandom.com/wiki/Light_Shaft_of_Divine_Punishment
- https://blackclover.fandom.com/wiki/Healing_Ray_of_Light
- https://blackclover.fandom.com/wiki/Arrows_of_Judgment (comparaison)
- https://blackclover.fandom.com/wiki/Yami_Sukehiro_vs._Licht ; https://blackclover.fandom.com/wiki/Episode_34 ; https://blackclover.fandom.com/wiki/Episode_35 ; https://blackclover.fandom.com/wiki/Chapter_48 ; https://blackclover.fandom.com/wiki/Chapter_50 ; https://blackclover.fandom.com/wiki/Chapter_199 ; https://blackclover.fandom.com/wiki/Julius_Novachrono_vs._Patolli
- https://zh.moegirl.org.cn/%E5%B8%95%E7%89%B9%E9%87%8C (fiche Patry, forme des épées)
- https://gamerch.com/bcgame/84134 (jeu *Black Clover M* : le rayon y est l'ultime de ce personnage)

**Les cinq identifiants du mod correspondent tous à des sorts canoniques de Patry.** Aucun nom n'est inventé :

| Identifiant | Nom wiki (EN) | Nom officiel VIZ | Japonais | Première apparition |
| --- | --- | --- | --- | --- |
| `light_sword_of_judgment` | Light Sword of Judgment | Light Swords of Conviction | 断罪の光剣 | ch. 47, ép. 34 ; repris ch. 143, ép. 92 contre Julius |
| `bright_judgment_whip` | Bright Judgment Whip | Light Whip of Judgment | 裁きの光鞭 | ch. 48, ép. 34 ; repris ch. 143–146, ép. 92–93 |
| `heaven_splitting_flash` | Heaven-Splitting Flash | Sky-Rending Flash | 裂天の閃光 | *Quartet Knights* ch. 8 ; manga principal **[non vérifié]** |
| `light_shaft_of_divine_punishment` | Light Shaft of Divine Punishment | — | 神罰の光芒 | ch. 50, ép. 35 ; repris ch. 198–199, ép. 115–116 |
| `healing_ray_of_light` | Healing Ray of Light | Healing Light Particles | 癒しの光粒 | probablement ch. 48, ép. 34 **[non vérifié]** |

Aucun nom français officiel n'a été trouvé. Les libellés français du mod restent donc la référence.

### Conventions de mesure

1 s = 20 ticks et 1 bloc = 1 m. Les vidéos sont à 23,98 images/s. Avec un échantillonnage à 6 images/s, la précision est de ±0,17 s, soit **±4 ticks**. À 4 images/s, elle est de ±5 ticks.

L'animé étire le temps : gros plans, regards, plans de coupe. Les durées ci-dessous sont celles **de l'action visible à l'écran**. La colonne « en jeu » donne la traduction que je retiens. L'arbitrage final revient au PM.

Les échelles sont estimées par comparaison au corps : un adulte fait environ 1,8 m, un bras environ 0,7 m, une main environ 0,2 m. Elles s'appuient aussi sur la largeur de la rue et la hauteur des murs dans US 59–75.

---

## 1. `light_sword_of_judgment` — Épées du jugement de lumière

**Sources** : planches YL 14–31 et YL 76–95, US 59–75, repérage YL à 1 image/s (0:22–0:24, 1:16–1:23) et wiki.

### Déroulé

| Phase | Animé (s) | Animé (ticks) | En jeu (ticks) | Observation |
| --- | --- | --- | --- | --- |
| Armement | ≈ 0,8 à 2,4 | 16–48 | 6–8 | Les épées naissent en l'air autour et au-dessus du lanceur. Elles apparaissent par grappes de 2 ou 3 et leur nombre monte jusqu'à environ 12 (YL 76–80) |
| Tenue | ≈ 0,5 | 10 | 3–4 | Les épées flottent, pointe vers la cible, et tremblent légèrement |
| Décharge | ≈ 0,2 par épée | 4 | 2–3 par épée | Chaque épée part en ligne droite et laisse un **trait long et fin**. Le tir est soit en salve quasi simultanée (US), soit en chapelet (YL 14–31) |
| Impact | 1 à 2 images | 2–4 | 2 | Éclat en **étoile à quatre branches**, d'à peu près la hauteur d'un homme (YL 23,2). Sur un mur, le trait perce, une gerbe de briques jaillit et un nuage de poussière se forme (US 59,7–60,3) |
| Retombée | ≈ 1 | 20 | 10–15 | Poussière brun clair et blocs de 0,3 à 0,5 m qui retombent. Le trait s'efface en moins de 0,3 s |

### Échelle

- **Épée** : 1,5 à 2,5 m de long, avec 3 ou 4 gardes transversales. C'est le « 丰 » décrit par Moegirl. Je retiens **2 blocs**.
- **Nombre** : 5 sont visibles au plus serré (YL 13–16). On en compte 10 à 16 en barrage (YL 76–81). La ville d'US en montre 8 à 12 en éventail. Je retiens **8 épées** pour une technique de base. Le mod en tire 5 aujourd'hui.
- **Portée** : en US, les traits dépassent la longueur d'une rue de plusieurs maisons, soit plus de 40 m. Je retiens **32–40 blocs**, la portée actuelle est de 30.

### Destruction

- **Ce qui casse** : la pierre de taille et la brique. En US, le mur de rempart est **percé de part en part**.
- **Comment** : un trou net à l'entrée, une gerbe de blocs à la sortie, puis de la poussière. Il n'y a pas de cratère large : chaque épée fait **un petit cratère de perforation**.
- **Combien de temps** : l'impact est instantané (moins de 2 images) et la poussière retombe en 1 s environ.
- **Ce qu'il reste** : un trou par épée. Plusieurs épées sur la même zone font une **brèche criblée**.
- **Traduction** : un `crater` de rayon 1,5–2 et de profondeur 1,5–2 par épée qui touche le décor. Le mod fait 1,8 × 1,2 aujourd'hui. Il faudrait éventuellement une courte perforation, longue de 2–3 blocs dans l'axe, pour rendre le mur percé.

### Palette

Voir le [tableau commun](#palette-commune-relevée). La lame a un cœur blanc, un liseré or pâle et une étoile d'impact blanc pur.

### Silhouette

**Une croix allongée à plusieurs barres (丰), suspendue pointe en avant, en grappe autour du lanceur.** Elle tient en basse résolution. C'est la silhouette la plus reconnaissable de Patry.

### Cadrage

Plan large en contre-plongée sur le lanceur entouré de ses épées, puis plan sur la cible quand les traits arrivent. US 59–75 alterne plongée sur la ville et plan au ras des toits.

---

## 2. `bright_judgment_whip` — Fouet du jugement

**Sources** : YL 0:43–1:00 à 6 images/s, YL 1:36–2:23 à 4 images/s et wiki (ch. 48, ép. 34). Le wiki dit que Patry « détruit une caverne en quelques secondes » et que le plafond s'effondre sur Asta et Yami.

### Déroulé

| Phase | Animé (s) | Animé (ticks) | En jeu (ticks) | Observation |
| --- | --- | --- | --- | --- |
| Armement | 45,3–46,7 ≈ 1,4 | 28 | 4–6 | Un **manche de lumière** naît dans le poing, en tige fine. Le grimoire est ouvert et luit |
| Coups de fouet | 46,8–51,2 ≈ 4,4 | 88 | 3 claquements de 6–8 ticks, soit 20–24 | **4 à 5 claquements distincts**. Chacun apparaît entier en une seule image (moins de 0,17 s), puis la ligne ondule et se replie. Le fouet ne vise pas un seul point : il **balaie la caverne** en zigzag, mur après mur |
| Impact | à chaque claquement | — | 1–2 | Là où la ligne touche la roche, une **gerbe de poussière en éventail** jaillit le long de la paroi. Elle reste visible 0,5 à 1 s (YL 48,5–50,5) |
| Effondrement | 51,8–52,8 ≈ 1 | 20 | 10–15 | Voile blanc plein écran, silhouettes noires de gravats, puis traits bleu-blanc obliques. C'est la caverne qui s'effondre |
| Retombée | 53–55 | 40 | 15–20 | Plan sombre et vide, poussière. Yami au sol |

### Échelle

- **Épaisseur** : très fine, à peu près un doigt sur le plan du poing (YL 45,5). Je retiens 0,15 à 0,25 bloc à l'écran. Pour la **zone de toucher**, je garde la largeur actuelle de ±0,5 bloc.
- **Longueur** : la ligne traverse toute la largeur de la caverne. Sur les plans larges, elle dépasse plusieurs fois la hauteur de Yami, soit 15–25 m. Je retiens **14–16 blocs**, contre 9 aujourd'hui.
- **Forme** : jamais droite. La ligne est en **S ou en vague longue**, faite de 2 ou 3 courbes, et peut se dédoubler (deux lignes parallèles sur YL 47).

### Destruction

- **Ce qui casse** : les parois et le plafond rocheux.
- **Comment** : chaque claquement **entaille** la paroi sur toute la longueur du contact, en tranchée superficielle, et projette de la poussière. Ce n'est pas un cratère ponctuel. L'accumulation des coups provoque un **effondrement**.
- **Combien de temps** : environ 4 s de coups, puis un effondrement en 1 s.
- **Ce qu'il reste** : une salle ouverte et des gravats au sol.
- **Traduction** : à chaque claquement, une `trench` courte et peu profonde le long de l'arc (largeur 1–1,5, profondeur 1–1,5, longueur égale à celle du contact). Le mod fait aujourd'hui un `crater` de 2,2 × 1,6 au premier bloc touché. On pourrait ajouter un `burst` modéré au dernier claquement pour l'effondrement, sans faire tomber de plafond de façon physique.

### Silhouette

**Une ligne d'or fine et très longue qui ondule et claque en S, partie d'un poing levé.** C'est le seul sort de lumière **courbe**. Il doit se distinguer des traits droits des épées et de l'éclair.

### Cadrage

Plan serré sur le manche et le grimoire, puis plans moyens où seule la ligne traverse le cadre en diagonale. La caméra suit la ligne. Le voile blanc final marque l'arrêt net.

---

## 3. `heaven_splitting_flash` — Éclair qui fend le ciel

**Sources** : YL 0:56,5–0:59,5 à 6 images/s et wiki. Le wiki dit que le lanceur « crée plusieurs orbes de lumière et tire un faisceau depuis chacune ». Le passage est identifié grâce à cette description : **aucun titre à l'écran ne le confirme**, mais la correspondance est forte.

### Déroulé

| Phase | Animé (s) | Animé (ticks) | En jeu (ticks) | Observation |
| --- | --- | --- | --- | --- |
| Armement | 56,5–57,5 ≈ 1 | 20 | 6–8 | La lumière se concentre sur la poitrine et le grimoire du lanceur, cadré de bas en haut |
| Déploiement | 57,5–58,2 ≈ 0,7 | 14 | 4–6 | **5 à 6 orbes** se détachent et se placent en arc autour et au-dessus du lanceur. Ils sont blancs, ronds et nets, avec un halo |
| Décharge | 58,2–58,7 ≈ 0,5 | 10 | 2–3 par orbe | Chaque orbe **s'étire en goutte** vers la cible, puis devient faisceau |
| Faisceau | 58,7–59,3 ≈ 0,6 | 12 | 3–5 par faisceau | **Bande large et droite**, très lumineuse, qui traverse le cadre en diagonale. Les faisceaux partent en léger décalé |
| Retombée | 59,3–59,5 | 4+ | 8–10 | Plan suivant : Yami touché. La poussière n'est pas visible faute de plan large |

### Échelle

- **Orbe** : environ la taille d'une tête, 0,3 à 0,5 m. Je retiens **0,5 bloc** de diamètre.
- **Disposition** : un arc de 3 à 4 m de large au-dessus des épaules. Le mod en a 3 sur 3,2 m aujourd'hui.
- **Faisceau** : environ 1 m d'épaisseur en plan moyen, nettement plus que la trace d'une épée. Je retiens une largeur de **0,8–1,2 bloc**, contre 0,34 aujourd'hui. La portée est hors champ ; je garde **36–40 blocs**.
- **Nombre** : je retiens **5 orbes**.

### Destruction

Le passage local ne montre pas l'impact sur le décor. D'après le wiki, le sort est tiré « sur le plafond du donjon » dans *Quartet Knights* ch. 8 **[non vérifié en image]**. Je propose, sans source visuelle, **un cratère par faisceau plus large que celui des épées** (rayon 2,5–3, profondeur 2). Le mod fait 2,6 × 2 aujourd'hui, ce qui est cohérent. Les points d'impact sont décalés et non superposés, pour lire « plusieurs coups ».

### Silhouette

**Une couronne d'orbes blancs au-dessus du lanceur, qui crachent chacun un faisceau droit et large.** Il faut que les orbes restent lisibles avant le tir : c'est le télégraphe, et c'est ce qui le distingue des épées.

---

## 4. `light_shaft_of_divine_punishment` — Rayon du châtiment divin

**Aucune vidéo locale ne montre ce sort.** Les sources sont le wiki (ch. 50, ép. 35 et ch. 198–199, ép. 115–116) et la colonne de lumière de LR 2:13–2:22 comme **modèle de forme et de rythme seulement**.

### Ce que disent les sources écrites

- Le lanceur **rassemble la lumière entre ses deux mains** en une grande sphère, puis la libère en **colonne trop rapide et trop large pour être esquivée**.
- La **charge est visible**. Dans l'épisode 115–116, Patry le charge **deux fois**.
- Le rayon **se renvoie avec une surface réfléchissante** : le miroir de Gauche à l'épisode 35, le renvoi par Asta et Yuno, puis le mercure de Nozel. Le mod a déjà `LightBeamEvent`, que le miroir peut intercepter : c'est fidèle.
- Dans le jeu mobile *Black Clover M*, c'est l'ultime de ce personnage. C'est le sort le plus lourd des cinq.

### Ce que montre la colonne de substitution (LR 2:15,1–2:17,5)

| Phase | Animé (s) | Animé (ticks) | Observation |
| --- | --- | --- | --- |
| Apparition | 2:15,1–2:15,4 ≈ 0,3 | 6 | Une colonne étroite et blanche tombe, avec un halo diffus de part et d'autre |
| Pleine puissance | 2:15,6–2:16,1 ≈ 0,5 | 10 | La colonne s'élargit jusqu'à remplir la moitié du cadre. Des **rochers d'environ 1 m** sont soulevés dans la lumière |
| Résidu | 2:16,4 ≈ 0,3 | 6 | Il ne reste qu'un **filament fin**, qui s'efface |
| Retombée | 2:16,6–2:17,5 ≈ 1 | 20 | Un **nuage de poussière brun clair** couvre le sol, des blocs sont projetés de côté. Ensuite, on voit des dalles soulevées et un sol fracturé |

Le **rythme** est à reprendre : filet, gonflement brutal, filament, poussière.

### Déroulé proposé (traduction, non observé sur Patry)

| Phase | En jeu (ticks) | Base |
| --- | --- | --- |
| Charge, sphère entre les mains | 24–28 | La charge actuelle est de 28 ticks (`builder.charge(28)`). Le wiki la décrit comme visible et longue |
| Décharge, la colonne gonfle | 4–6 | LR, apparition puis pleine puissance |
| Tenue à pleine largeur | 6–10 | LR 2:15,6–2:16,1 |
| Résidu, filament | 4–6 | LR 2:16,4 |
| Retombée, poussière | 15–20 | LR 2:16,6–2:17,5 |

### Échelle

« Trop large pour être esquivée » : en plan de substitution, la colonne fait environ 2–3 m de large quand elle est pleine. Je retiens **2,5–3 blocs de largeur** et **38–48 blocs de portée**. Le mod a une largeur de toucher de 1,2 et une portée de 38. La sphère de charge fait environ la largeur des épaules, soit **0,8–1 bloc**.

### Destruction

Le mod fait aujourd'hui une `trench` de 2,2 × 2,4 jusqu'au point d'impact, puis un `crater` de 4,5 × 3,5. Les sources vont dans ce sens : le rayon **laboure tout l'axe** et soulève des rochers. Je retiens **une tranchée continue de la largeur de la colonne** (2,5–3 × 2,5–3), terminée par le **plus gros cratère des cinq** (4,5–5 × 3,5–4). La destruction est étalée sur la phase de tenue, pas d'un coup. Ce choix est déduit et non observé.

### Silhouette

**Une colonne blanche, droite et épaisse, née d'une sphère tenue à deux mains.** C'est le seul sort à **deux mains** et à **charge tenue**. Il doit se lire comme le coup lourd du kit, très loin des traits fins.

---

## 5. `healing_ray_of_light` — Rayon de soin

**Aucune vidéo locale ne montre ce sort.** Le repérage complet de YL à 1 image/s n'a révélé aucun plan de soin. La seule source est le wiki : « la lumière sort de la main du lanceur et des **perles de lumière** se rassemblent autour de la blessure pendant qu'elle se referme ».

- **Phases** : je n'ai aucune durée observée. Proposition, à confirmer par le PM : apparition des perles en 6–10 ticks, soin continu sur la durée actuelle (35 ticks, avec un soin tous les 5 ticks de 10 à 35), puis dispersion en 6–8 ticks.
- **Échelle** : des perles de la taille d'une bille à celle d'une balle (0,05–0,15 m), en nuage serré autour du torse, sur environ 1 bloc de rayon. La main libre est tendue vers la blessure.
- **Destruction** : **aucune**, par décision du lot.
- **Silhouette** : **un essaim de petites perles dorées qui convergent vers le corps**, l'inverse visuel des sorts d'attaque, qui divergent du lanceur.
- **Lisibilité en combat** : le mod le classe `commitsCaster()` : le lanceur est immobilisé, ce qui en fait une fenêtre de punition lisible. L'adversaire doit voir clairement que Patry se soigne. Les perles et une lueur douce, sans éclat aveuglant, suffisent.

---

## Palette commune relevée

Prélevée à l'œil sur les images de YL (caverne, nuit) et de US (ville, crépuscule doré). Le jaune de la lumière ne varie pas d'une technique à l'autre : ce qui change, c'est la **proportion de blanc**.

| Couleur | Hex | Où |
| --- | --- | --- |
| Blanc pur | `#FFFFFF` | Noyau des faisceaux et de la colonne, étoile d'impact, voile blanc |
| Ivoire chaud | `#FFF1C9` | Halo proche, corps des épées. Déjà utilisé par l'ultime (`LightJudgment`, `screenFx`) |
| Or de la magie | `#FFD65A` | Liseré des lames, orbes, grimoire. Couleur déclarée de `LightMagic` |
| Or saturé | `#E9C23A` | **Ligne du fouet**, traînées fines sur fond sombre |
| Poussière | `#9C8B74` | Nuages de gravats, sol fracturé (YL, LR et US) |

Le fond des plans de caverne est un bleu-noir d'environ `#1B222B`. Il n'est pas à reproduire, mais il explique pourquoi l'or saturé ressort : en plein jour, il faudra plus de blanc.

## Son

**Non observé** : l'extraction ne produit que des images, et je n'ai pas écouté les pistes. Ce qui suit est une proposition fondée sur les sons déjà en place dans `LightCombat`, pas un relevé.

| Technique | Charge | Décharge | Impact |
| --- | --- | --- | --- |
| Épées | Tintement cristallin court, environ 0,3 s | Sifflement aigu, environ 0,2 s par épée (`TRIDENT_THROW` à hauteur haute, déjà en place) | Claquement cristallin (`AMETHYST_BLOCK_HIT`), puis éboulis |
| Fouet | Bourdonnement bref, environ 0,3 s | Claquement sec, moins de 0,1 s, par coup | Raclement de roche, environ 0,5 s |
| Éclair | Montée tonale, environ 0,5 s | Souffle large, environ 0,3 s par faisceau | Explosion moyenne |
| Rayon | Montée longue, 1,2–1,4 s | Grondement grave, environ 0,5 s | `GENERIC_EXPLODE` grave (déjà en place), éboulis longs, environ 1 s |
| Soin | Carillon doux | — | — |

## Ce qui ne passera pas en jeu

| Animé | Pourquoi ça ne passe pas | Traduction jouable | Ce qu'on perd |
| --- | --- | --- | --- |
| 10 à 16 épées par barrage, des dizaines en ville | Coût réseau et rendu, lecture confuse en duel | 8 épées, tir en chapelet de 2 ou 3 ticks | La sensation d'essaim infini |
| Fouet de 20 m ou plus qui balaie toute une caverne | Zone de toucher énorme, impossible à esquiver selon le GUIDE_03 | 14–16 blocs, 3 claquements | L'envergure |
| Caverne qui s'effondre | Une chute de blocs physique n'est ni bornée ni restaurable | Entailles en `trench` et `burst` final, poussière | La chute du plafond |
| Voile blanc plein écran (fouet, rayon) | Aveugle tous les joueurs proches, illisible en multijoueur | `screenFx` bref et localisé, comme l'ultime | Le choc visuel total |
| Rayon « impossible à esquiver » | Contredit la décision du lot (sorts esquivables selon le GUIDE_03) | Charge longue et visible : c'est elle qui donne la fenêtre d'esquive | La fatalité du coup |
| Mur percé de part en part | Une perforation profonde coûte cher et traverse trop | Cratère et courte perforation de 2–3 blocs | La traversée complète |
| Temps étiré (gros plans de 1 à 2 s) | Pas de caméra imposée hors ultime | Phases ramenées aux ticks « en jeu » | La dramatisation |

## Comparaison avec l'existant du mod

D'après la lecture de `magic/light/LightMagic.java` et `LightCombat.java` :

| Technique | Aujourd'hui | Écart avec la référence |
| --- | --- | --- |
| Épées | 5 lames en éventail, un trait toutes les 3 ticks, 30 blocs, `crater` 1,8 × 1,2 | Pas assez nombreuses. La forme 丰 à gardes multiples est à vérifier dans `LightEffectEntity`/`LightFx`. Il manque l'étoile d'impact |
| Fouet | 9 blocs en 8 segments, balayage unique, `crater` 2,2 × 1,6 au premier bloc | Trop court, un seul coup, ligne trop droite. La destruction devrait être une entaille le long de l'arc, pas un cratère ponctuel |
| Éclair | 3 orbes, faisceaux aux ticks 7, 12 et 17, largeur 0,34, `crater` 2,6 × 2 | Il en faut 5. Les faisceaux sont trop fins (environ 1 bloc dans l'animé). Il manque l'étirement en goutte |
| Rayon | Charge de 28 ticks, largeur 1,2, `trench` 2,2 × 2,4 et `crater` 4,5 × 3,5, `LightBeamEvent` pour le renvoi | La structure est déjà fidèle (charge, tranchée, renvoi). Il manque la largeur, la sphère entre deux mains et le rythme filet → gonflement → filament |
| Soin | 35 ticks, une orbe toutes les 5 ticks | Il manque les perles convergentes. Pour le reste, c'est cohérent |

Le sort le plus proche par la méthode est l'ultime `arrows_of_judgment` (`docs/gameplay/ULTIME_JUGEMENT.md`). Il reprend la même source (Ultimate Speed), la même palette (`#FFF1C9`) et la destruction par `Destruction`. Les cinq techniques doivent **s'en distinguer par l'échelle** : chacune vise une cible ou un axe, jamais une zone géante, et aucune ne déclenche la caméra cinématique du GUIDE_01. Celle-ci reste réservée à l'ultime. Le vocabulaire visuel (rafale puis arrêt net, terrain détruit en continu) vient de `docs/gameplay/COMBAT_DYNAMICS.md`, section « Référence visuelle ». Il s'applique ici surtout au fouet et au rayon.
