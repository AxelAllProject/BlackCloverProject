---
type: report
title: Lot yami-tenebres — modèle, katana et formes de ténèbres
created: 2026-11-30
tags:
  - lot
  - yami
  - blockbench
related:
  - '[[00-cahier-des-charges]]'
  - '[[demande]]'
---

# Lot `yami-tenebres` — modèle

Construit dans Blockbench 5.2.3 par le serveur MCP, exporté par ses codecs. **Aucun fichier Java
modifié, aucune compilation, aucun lancement du jeu.** Q2 : défaut du cahier des charges appliqué.

## À lire avant l'étape Animation

**`arm_right` de Yami est le bras gauche à l'écran.** Le visage regarde -Z ; la droite du
personnage est donc en X négatif dans le `.geo.json`. Julius (-6) et Patry (-5,1) suivent cette
convention ; Yami a `arm_right` en **+5** (comme Nacht, Zenon et Licht). Ce défaut est antérieur au
lot et C23 fige les pivots : rien n'est retourné.

- `weapon` est sous `arm_right`, comme demandé : Yami tient la lame **de la main gauche visible**.
  Le fourreau est à la hanche droite visible. L'ensemble est cohérent, mais inversé.
- Un clip partagé (`physical_combat`) joué tel quel est faux sur ce rig. Il faut le miroir déjà
  utilisé par `CombatPlayerModel.mirror` : garder X, inverser Y et Z des rotations, et inverser X
  des positions. Les noms d'os restent les mêmes.
- **Choix à confirmer (PM, réversible)** : garder ce rig gaucher, ou retourner Yami (modèle ou
  rendu) avant d'écrire les clips. Sans réponse, les clips GeckoLib de Yami sont écrits pour ce rig.

## Fichiers

Modifiés :

| Fichier | Changement |
| --- | --- |
| `blockbench/yami_sukehiro.bbmodel` | +4 os, +14 cubes ; `hilt` et `guard` passent sous `katana_hilt` ; boîte visible alignée sur celle du `.geo.json` |
| `geo/yami_sukehiro.geo.json` | Export de la source |
| `blockbench/textures/yami_sukehiro.png` et `textures/entity/yami_sukehiro.png` | Rectangle (0,96)–(127,127) peint, auparavant transparent |

Créés :

| Modèle | Source | Exports |
| --- | --- | --- |
| Objet katana | `blockbench/yami_katana.bbmodel` (Java Block/Item) | `models/item/yami_katana.json`, `textures/item/yami_katana.png` (128 × 128) |
| Traînée | `blockbench/dark_trail.bbmodel` | `geo/`, `animations/`, `textures/entity/dark_trail.*` |
| Fente | `blockbench/dark_rift.bbmodel` | `geo/`, `animations/`, `textures/entity/dark_rift.*` |
| Impact / sphère (entité `dark_effect`) | `blockbench/dark_effect.bbmodel` | `geo/`, `animations/`, `textures/entity/dark_effect.*` |

Chemins d'export sous `src/main/resources/assets/blackclover/`. Textures des sorts : 64 × 64, UV
logique 64 × 64 ; copies dans `blockbench/textures/`. Captures dans `blockbench/captures/` :
`yami_sukehiro_katana.png`, `yami_katana.png`, `dark_trail.png`, `dark_rift.png`, `dark_effect.png`.
Aucun autre `.bbmodel` n'est touché. `animations/yami_sukehiro.animation.json` est intact.

## Os de Yami

```text
root
├── body
│   ├── head
│   ├── arm_right                 pivot [5, 23, 0]
│   │   └── weapon          NOUVEAU  pivot [7, 11.7, -0.6]   lame dégainée, 14 cubes
│   │       ├── blade_base  NOUVEAU  pivot [7, 11.7, -5.1]   vide, attache
│   │       └── blade_tip   NOUVEAU  pivot [7, 14.12, -26.2] vide, attache
│   ├── arm_left
│   └── katana                    pivot [-4.7, 12.5, 0]      fourreau
│       └── katana_hilt     NOUVEAU  même pivot, poignée et garde rengainées
├── leg_right
└── leg_left
```

Pivots en coordonnées `.geo.json` (X opposé à celui affiché par Blockbench).

- Rendu : montrer `weapon` **ou** `katana_hilt`, jamais les deux (C29). Par défaut les deux sont
  visibles : le code doit masquer `weapon` hors combat. `katana` reste toujours visible.
- `weapon` a une rotation nulle : bras pendant, lame vers -Z (l'avant), tranchant vers -Y, comme
  l'os `sword` de Patry. Longueur de lame : environ 21 pixels de modèle.
- `blade_base` et `blade_tip` servent à tendre une traînée ; un os GeckoLib vide donne sa position.
- Texture de la lame (UV logiques) : acier (0,24,16,26), fil (0,26,16,28), tressage (16,24,24,32),
  garde (24,24,28,28), laiton (28,24,32,28). Reste libre : à droite de X=32 et sous Y=32.

## Modèles de sort

Centre à l'origine, pointés vers -Z, entité non tournée : même contrat que `LightEffectEntity`.
Le nom de fichier est la valeur à passer à `BCGeoModel`. `SCALE` et `STRETCH` restent possibles.

| Modèle | Os animés | Encombrement à l'échelle 1 | Cubes | Clips (durée) |
| --- | --- | --- | --- | --- |
| `dark_trail` | `crescent` (`core`, `rim`, `wisps`), `shards` | croissant horizontal, environ 3,2 blocs de large, sommet à 0,8 bloc devant | 61 | `animation.idle` (0,6 s, boucle), `animation.slash` (0,3 s) |
| `dark_rift` | `tear` (`core`, `rim`), `cracks`, `shards`, `smoke` | déchirure verticale, 3,7 blocs de haut, environ 2 de large | 68 | `animation.open` (0,35 s), `animation.idle` (1 s, boucle), `animation.close` (0,4 s) |
| `dark_effect` | `core`, `halo`, `spikes`, `shards` | noyau de 0,75 bloc, halo de 1,4, pointes jusqu'à 1,2 bloc du centre | 108 | `animation.idle` (2 s, boucle), `animation.burst` (0,4 s) |

- Tous ont un os `root` vide. Pour une entaille verticale ou diagonale, tourner `root` de
  `dark_trail` autour de Z.
- Temps forts : `slash` et `burst` culminent à 0,1 s (2 ticks), `open` à 0,2 s (4 ticks), après
  0,1 s d'un simple filet. Ce sont des animations d'objet : l'instant de contact des sorts reste
  fixé par `11-competences.md`.
- Les clips d'un coup gardent leur dernière image : l'entité doit disparaître à ce moment.
- `dark_effect` sert à la fois d'impact (`burst`) et de sphère (`idle`).
- **Type de rendu (VFX / Dev)** : `entityTranslucentEmissive`, utilisé par la lumière, est à
  vérifier avant réemploi : s'il n'écrit pas la profondeur, le liseré violet passera devant le
  noyau noir. Piste : `entityTranslucent` en pleine lumière. Les parties semi-transparentes
  (`wisps`, `smoke`) sont les dernières de la hiérarchie.

## Objet `yami_katana`

16 cubes, dont deux pour la pointe. Lame selon +Y, tranchant vers -X, sans rotation de cube. Affichages calculés
à partir de ceux de `item/handheld` (mains, sol, inventaire, cadre, tête). Le modèle ne dépend
d'aucun parent : l'enregistrement Java de l'objet reste à faire.

## Grimoire `yami_grimoire`

Vérifié, **non modifié** (`git diff` vide sur les quatre fichiers). Sept os identiques entre source
et export : `root`, `book`, `front_half`, `back_half`, `page_1`, `page_2`, `page_3` ; 22 cubes des
deux côtés. `animation.idle` (4 s), `animation.open` (2 s), `animation.pages` (1,2 s) et
`animation.close` (0,6 s) ne référencent que des os existants. Les trois copies de la texture
(source, `blockbench/textures`, `textures/item`) sont identiques. Rendu en jeu non vérifié.

## Contrôles exécutés (statiques)

- Huit os d'origine : nom, parent, pivot et rotation identiques à `9dc50fc`. Les cubes de `katana`
  et de `katana_hilt` réunis sont ceux de l'ancien `katana`.
- Les 39 cubes d'origine ont mêmes dimensions, rotations et UV. Les quatre clips de la source sont
  identiques.
- Texture : aucun pixel visible modifié hors du rectangle annoncé, qui était transparent.
- Modèles de sort : mêmes os dans la source et l'export, UV dans 0–64, clips sans os inconnu, et
  trois copies de texture identiques pour chaque modèle d'entité.
- Vus dans Blockbench : les cinq captures, plus `open` à 0,2 s, `burst` à 0,15 s et `slash` à 0,1 s.

## Non vérifié

- **Rien n'a été vu en jeu** : chargement par GeckoLib 4.8.6, transparence, nuit, distance, FPS.
- Le katana dans la main en animation, et les intersections avec la cape ou les jambes.
- Les affichages de l'objet (première et troisième personne, main gauche, inventaire).
- Les boucles `idle` et `animation.close` n'ont pas été regardées en mouvement.
- L'échelle de chaque modèle par rapport aux portées, qui attendent `11-competences.md`.
