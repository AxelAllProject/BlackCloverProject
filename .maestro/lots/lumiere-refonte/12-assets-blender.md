---
type: report
title: Lot lumiere-refonte — volumes, textures et sons Blender
created: 2026-12-02
tags:
  - blender
  - assets
  - lumiere
  - patry
related:
  - '[[00-cahier-des-charges]]'
  - '[[05-references]]'
  - '[[11-competences]]'
  - '[[GUIDE_01_ULTIMES_CINEMATIQUES]]'
---

# Lot `lumiere-refonte` — assets Blender

Rédigé par le rôle Blender le 2026-12-02, à partir de [[05-references]] et de
[[11-competences]]. Rôle **concerné** d'après [[00-cahier-des-charges]].
Aucun fichier Java modifié, rien de commité par ce rôle.

## Commande de régénération

Depuis la racine du dépôt :

```
/Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P tools/cinematic/build_light_technique_assets.py
```

Sans argument, le script fait tout. On peut limiter aux parties voulues :
`-- meshes textures sounds declare`. Il est déterministe (graines fixes) : deux
passes de `meshes textures` donnent des fichiers identiques au bit près
(vérifié par `md5`). Le script **échoue** (assertion) si un maillage dépasse son
budget, si le pire cas à l'écran dépasse 4 000 triangles, si une texture n'est
pas un carré en puissance de deux ≤ 256, ou si un `.ogg` manque au moment de
la déclaration. Blender 5.3.0, aucune dépendance nouvelle (numpy et `aud` sont
fournis avec Blender).

MCP `blender` : non utilisé. La ligne de commande est la voie de production et
a suffi.

## Fichiers créés ou modifiés

| Chemin | État |
| --- | --- |
| `tools/cinematic/build_light_technique_assets.py` | créé — script unique de génération |
| `blockbench/blender/light_techniques.blend` | créé — source des 9 maillages (un objet `light_<nom>` par maillage) |
| `src/main/resources/assets/blackclover/cinematic/light/*.json` | créés — 9 maillages |
| `src/main/resources/assets/blackclover/textures/cinematic/light/*.png` | créés — 3 textures |
| `src/main/resources/assets/blackclover/sounds/light/*.ogg` | créés — 12 sons |
| `src/main/resources/assets/blackclover/sounds.json` | **modifié** — 12 clés `light.*` ajoutées en fin de fichier ; les 8 clés `judgment.*` sont intactes (108 lignes ajoutées, 0 retirée) |

Aucun asset existant (`cinematic/judgment_*`, `cinematic/flash_*`,
`textures/cinematic/*.png`, `sounds/judgment/`, modèles de
`tools/create_patry_assets.py`) n'est touché.

## Maillages

Format : `{"stride": 7, "triangles": [x, y, z, nx, ny, nz, glow]}`, triangulé,
Blender Z → Minecraft Y, −Y → Z, comme `judgment_arrow.json`. Chaque volume
est **normalisé** (longueur ou diamètre 1) : l'échelle en blocs ci-dessous est
appliquée au rendu. `glow` vaut 1 au cœur et descend sur les bords et les
coques de halo ; la couleur reste au code.

| Fichier | Tri. | Échelle en jeu | Orientation et contenu | Technique |
| --- | ---: | --- | --- | --- |
| `swords_blade.json` | 108 | ×2 (lame de 2 blocs) | Pointe à l'origine, poignée vers +Y. Lame à section losange aplatie, **trois gardes** horizontales (丰) dont la largeur décroît vers la pointe | Épées |
| `impact_star.json` | 48 | ×0,8 à ×1,6 | Étoile à quatre branches dans le plan horizontal, +Y = normale de la surface touchée (deux pointes courtes sur la normale pour qu'elle ait du volume vue de côté) | Épées (et réutilisable pour l'éclair) |
| `whip_segment.json` | 48 | X/Z ×0,15–0,25, Y × longueur du segment (1,5) | Tronçon de y = 0 à y = 1, cœur à 6 côtés (glow 1) + gaine de halo (glow 0,35). Le rendu en enchaîne 10 sur la courbe en S | Fouet |
| `whip_handle.json` | 96 | ×1,5 | Manche qui naît dans le poing, base à l'origine, pointe en +Y | Fouet |
| `orb.json` | 100 | ×0,5 (éclair) ; ×0,3 → 0,9 (sphère du rayon) | Icosphère dense (glow 1) + coque de halo facettée (glow 0,3). **Partagée** par l'éclair et le rayon, conformément à la règle « effets communs d'abord » | Éclair, Rayon |
| `flash_drop.json` | 140 | ×0,5 à ×1,2 en longueur | Goutte : partie ronde à l'origine, pointe vers +Y (la visée). Remplace l'orbe pendant les 2 ticks de goutte | Éclair |
| `shaft_column.json` | 64 | X/Z ×2,6 (×0,3 au filet, puis filament), Y × 44 | Trois coques concentriques : filament (r 0,12, glow 1), corps (0,30, glow 0,7), halo (0,50, glow 0,25), ouvertes aux deux bouts | Rayon |
| `heal_pearl.json` | 20 | ×0,12 | Icosaèdre, instancié en essaim | Soin |
| `rubble.json` | 12 | ×0,2 à ×0,5 | Éclat irrégulier, glow 0 (couleur poussière `#9C8B74` au code), rotation et échelle tirées d'une graine | Gravats des 4 attaques |

### Budget à l'écran (pire cas, compté par le script)

| Technique | Instances simultanées | Triangles |
| --- | --- | ---: |
| Épées | 8 lames + 8 étoiles + 24 gravats | 1 536 |
| Fouet | 10 segments + 1 manche + 18 gravats | 792 |
| Éclair | 5 orbes + 5 gouttes + 15 gravats | 1 380 |
| Rayon | 1 sphère + 1 colonne + 30 gravats | 524 |
| Soin | 24 perles | 480 |

Pire cas : **1 536 triangles** (épées), sous le plafond de 4 000 fixé dans le
script. Deux lancers d'épées superposés restent à ~3 100. Pas de
simplification à demander. Les nombres de gravats sont **une proposition du
rôle Blender** (la conception ne les fixe pas) ; de même, le nombre de perles
du soin (**24**) n'est pas chiffré dans [[11-competences]] : c'est un choix
Blender, révisable par le VFX.

## Textures

Blanches, intensité dans l'alpha, 256 × 256 (puissance de deux, sous la
limite). Les maillages n'ont pas d'UV : ces textures servent aux couches
**posées dans le monde** (pas de sprite face caméra).

| Fichier | Taille | Usage |
| --- | --- | --- |
| `textures/cinematic/light/ring.png` | 256² | Onde au sol, posée à plat : `RING` 2,4 du rayon, `RING` 1,6 de l'effondrement du fouet. Anneau net à r = 0,82, bord intérieur doux, 24 crans |
| `textures/cinematic/light/scorch.png` | 256² | Sillon brûlé le long de la tranchée du rayon : u en travers, v en longueur, à répéter en v |
| `textures/cinematic/light/fan.png` | 256² | Éventail de poussière des entailles du fouet, plan vertical fixe le long de la paroi, origine en bas au centre, ouverture 70° |

Les textures déjà en production (`textures/cinematic/glow.png`, `beam.png`,
`dust.png`, `shard.png`) restent disponibles pour le halo, les traits et la
poussière ; je ne les ai pas dupliquées.

## Sons

Synthèse numpy, mono 44,1 kHz, Ogg Vorbis 128 kb/s via `aud`. Durées calées
sur la table « Son » de [[05-references]] (qui est une **proposition**, non un
relevé : personne n'a écouté l'animé). La durée indiquée inclut la queue de
réverbération.

| Clé `sounds.json` | Fichier | Durée | Atténuation | Description |
| --- | --- | ---: | ---: | --- |
| `light.swords.arm` | `light/swords_arm.ogg` | 0,80 s | 32 | Tintement cristallin court (3 cloches) |
| `light.swords.fire` | `light/swords_fire.ogg` | 0,22 s | 48 | Sifflement aigu, un par lame |
| `light.swords.impact` | `light/swords_impact.ogg` | 1,30 s | 48 | Claquement cristallin puis éboulis |
| `light.whip.arm` | `light/whip_arm.ogg` | 0,30 s | 32 | Bourdonnement bref |
| `light.whip.crack` | `light/whip_crack.ogg` | 0,44 s | 48 | Claquement sec (< 0,1 s d'attaque) |
| `light.whip.collapse` | `light/whip_collapse.ogg` | 1,25 s | 64 | Raclement de roche grave |
| `light.flash.charge` | `light/flash_charge.ogg` | 1,00 s | 48 | Montée tonale |
| `light.flash.beam` | `light/flash_beam.ogg` | 0,30 s | 64 | Souffle large, un par faisceau |
| `light.shaft.charge` | `light/shaft_charge.ogg` | 2,00 s | 48 | Montée longue (1,4 s utiles) |
| `light.shaft.release` | `light/shaft_release.ogg` | 1,45 s | 64 | Grondement grave et lacher |
| `light.shaft.impact` | `light/shaft_impact.ogg` | 2,30 s | 96 | Explosion grave, éboulis longs |
| `light.heal.chime` | `light/heal_chime.ogg` | 3,00 s | 24 | Carillon doux pentatonique |

Chaque entrée porte `"subtitle": "subtitles.blackclover.light.<technique>.<phase>"`.
**Pour le Développeur Java** : ces 12 clés de sous-titre doivent être ajoutées à
`fr_fr.json` et `en_us.json` (critère « chaque clé de langue nouvelle existe »),
et chaque son doit être enregistré comme `SoundEvent` sous la même clé. Tant
que ce n'est pas fait, les fichiers existent mais ne sont joués par rien.

## Ce que le VFX doit brancher

- Un chargeur de maillages au format de `JudgmentRenderer.mesh(...)` pour les
  chemins `cinematic/light/<nom>.json` (le format est identique : réutiliser ce
  lecteur, ne pas en écrire un second).
- **Épées** : 8 `swords_blade` orientés pointe vers la visée, une
  `impact_star` par point d'impact alignée sur la normale du bloc, gravats là où
  le décor est percé.
- **Fouet** : 10 `whip_segment` posés bout à bout sur la courbe en S, le
  `whip_handle` dans la main pendant l'armement, `fan.png` le long de chaque
  entaille, `ring.png` au cratère de l'effondrement.
- **Éclair** : 5 `orb` en couronne, remplacés par `flash_drop` pendant la
  goutte, pointe vers la visée.
- **Rayon** : `orb` entre les mains qui grossit pendant la charge, puis
  `shaft_column` étirée sur 44 blocs, gonflée de 0,3 à 2,6 en 4 ticks, puis
  réduite à son filament (on peut masquer les deux coques extérieures et ne
  garder que le cœur) ; `ring.png` à l'origine, `scorch.png` sur la tranchée.
- **Soin** : 24 `heal_pearl` qui convergent sur ~1 bloc de rayon puis se
  dispersent.

### Ce dont le VFX aura besoin du serveur

Les positions sont déjà dans les paquets décrits par [[11-competences]] (D5) :
origine et cap des lames (`spawn(SWORD, …)`), extrémités de chaque trait
(`TRAIL`/`RAY`), points d'impact (`IMPACT`), origine et direction du rayon
(`spawn(SHAFT, …)`). Il manque, si le VFX veut des gravats identiques pour tous
les joueurs : **une graine** par impact (dérivable de la position du bloc côté
client, sans paquet nouveau) et la **normale** de la face touchée pour
orienter l'étoile (déductible du sens du trait si le paquet ne la porte pas).
Les instants sont ceux de `cast.age`, déjà portés par la durée de vie des
entités.

## Limites

- **Rien n'a été vu en jeu.** Un rendu Workbench des 9 maillages a été fait
  (`.maestro/playbooks/Working/preview_light.png`, script
  `.maestro/playbooks/Working/preview_light.py`, fichiers de travail non
  versionnés) : les silhouettes (goutte, orbe, étoile, éclat, colonne, lame 丰,
  manche, segment) sont lisibles, mais ce rendu n'a ni glow, ni additif, ni
  couleur du jeu. La lisibilité à 20 blocs, en plein jour et de nuit, reste à
  juger à l'œil.
- Les **textures** n'ont pas été vues posées dans le monde.
- Les **sons** n'ont été écoutés par personne : seules les durées et la
  validité des fichiers sont vérifiées (le module `aud` les a écrits sans
  erreur). Le niveau relatif entre sons est à régler à l'oreille.
- Les nombres de gravats et de perles sont des propositions Blender, non des
  chiffres de la conception.
- La forme de la lame 丰 suit les images du lot ([[05-references]], section 1) ;
  la sphère et la colonne du rayon comme les perles du soin restent
  **provisoires**, faute de référence de Patry (risque 1 du cahier des
  charges).
