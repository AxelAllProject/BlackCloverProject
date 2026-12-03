# Taillade dimensionnelle des ténèbres : l'ultime cinématique de Yami

`dimension_slash`, sixième sort de la magie des ténèbres, devient une cinématique d'environ dix secondes après sa charge. Yami saisit la poignée du katana. Le monde vire au rouge et le ciel se déchire. Il lève lentement le sabre, et son aura monte longuement : tourbillon de ténèbres au sol, flammes noires autour de lui, courants qui montent dans la lame, voile de ténèbres qui lèche et allonge le katana, ondes de plus en plus rapprochées. Tout se tait : l'aura est aspirée dans la lame, et une sphère de ténèbres géante enferme la cible au loin, c'est sa dimension. Vu de juste derrière lui, il l'abat d'un coup de sabre, qui laisse une traînée blanche. La sphère se fissure, blanchit, puis se fend en deux. La coupe file alors dans le sol jusqu'à la cible, qu'une ligne blanche verticale traverse, et des colonnes de lumière montent des coupes qui lacèrent la zone.

Référence : l'épisode de Black Clover fourni dans `references/combat/anime/Dark Magic Dark Cloaked Dimension Slash!  Black Clover.mp4`, de 1:15 à 1:52. La sphère qui se fend correspond à 1:35-1:39.

Pour refaire ce travail sur un autre ultime, voir [GUIDE_01_ULTIMES_CINEMATIQUES.md](../guides/GUIDE_01_ULTIMES_CINEMATIQUES.md). L'architecture est celle des Flèches du jugement ([ULTIME_JUGEMENT.md](ULTIME_JUGEMENT.md)).

## Déroulé

Tous les temps viennent de `magic/dark/DimensionTimeline`, partagé par le serveur et le client, ainsi que la montée de l'aura (`aura(t)`) et ses pulsations (`PULSES`). Ils comptent à partir du relâchement de la charge (40 ticks au plus, 20 au moins).

| Tick | Phase | Vidéo | Serveur | Client |
|---|---|---|---|---|
| 0 | Poignée | 1:15 | Cible verrouillée et entravée, Yami figé | Main sur la poignée ; plan par-dessus l'épaule, la cible au loin ; le monde vire au rouge |
| 16 | Déchirures | 1:19 | — | Le ciel se fend de déchirures noires ; plan large de côté, en contre-plongée |
| 34 | Sabre levé | 1:24-1:29 | — | Le sabre sort lentement devant Yami puis monte au-dessus de sa tête ; le voile de ténèbres prend la lame, le tourbillon naît à ses pieds ; contre-plongée de trois quarts face qui tourne autour de lui |
| 62 | Aura | 1:29-1:33 | — | Gros plan sur la lame levée : les langues noires la lèchent et l'allongent, les courants y entrent |
| 84 à 100 | Aura au plus haut | 1:29-1:33 | — | Plan large et bas de côté : flammes noires, tourbillon, ondes au sol à chaque pulsation (64, 76, 86, 93, 97), Yami respire puis tremble |
| 100 | Silence et sphère | 1:33-1:35 | — | Son coupé, l'aura est aspirée dans la lame, un fil blanc tremble sur le tranchant ; la sphère se forme autour de la cible ; plan juste derrière Yami, par-dessus l'épaule, la sphère au loin |
| 109 à 112 | Coup | 1:35-1:36 | — | Yami abat le sabre en trois ticks ; sa vraie lame trace une traînée blanche bordée de rouge |
| 113 à 118 | Fissure | 1:36-1:37 | — | La fissure court du sommet au bas de la sphère, qui blanchit ensuite dans un flash ; la caméra recule derrière Yami |
| 134 | Fente | 1:38-1:39 | La coupe principale part dans le sol | La sphère s'ouvre en deux moitiés, face de coupe blanche ; la coupe file, vue du ciel en oblique |
| 148 | Impact | 1:43-1:47 | Coup inesquivable sur la cible, puits sous elle, coupes secondaires | Ligne blanche qui traverse la cible ; plan de profil qui recule |
| 149 à 168 | Coupes | 1:48-1:51 | Onze coupes secondaires, l'une après l'autre | Colonnes blanches verticales qui montent de chaque coupe |
| 158 | Fin de course | 1:40-1:42 | La coupe atteint son bout | Plan aérien qui s'élève au-dessus de la tranchée |
| 206 | Libération | 1:52 | Yami est rendu au joueur | Yami se détourne ; la caméra rend la main |
| 228 | Fin | — | — | Derniers effets |

La sphère est centrée sur la cible, posée au sol, d'un rayon de 6,6 à 13,2 blocs selon la distance (`DimensionTimeline.sphereRadius`). Si la cible est trop proche, elle recule le long de la coupe pour laisser quatre blocs à Yami.

Les coupes sont physiques : leurs segments sont tirés de la même graine des deux côtés du réseau (`DimensionTimeline.slices`). Celles qu'on voit sont donc celles qui blessent et qui tranchent le terrain.

## Règles de jeu

- **Ciblage obligatoire** : à la fin de la charge, l'être visé par le réticule jusqu'à 64 blocs, sinon le plus proche de l'axe de visée dans un cône d'environ 7°, toujours en vue. Sans cible, le sort est refusé et rien n'est dépensé.
- **Coût** : 200 de mana et 60 s de recharge (auparavant 95 et 38 s). Il faut le niveau 8 pour avoir assez de mana.
- **Charge** : un coup reçu pendant la charge l'annule sans coût. C'est la seule fenêtre pour contrer le sort.
- **Ininterruptible** : une fois relâché, un coup ne l'arrête pas et Yami ne subit que `dimensionDamageTaken` des dégâts (40 % par défaut). Le gel temporel de Julius ne l'arrête pas non plus. La mort, la déconnexion ou le changement de magie l'interrompent, et les clients effacent alors le spectacle en douze ticks.
- **Inesquivable** : la cible est entravée (lenteur forte, immobile si ce n'est pas un joueur) jusqu'à l'impact. Le coup passe par `CombatEvasion.unavoidable` : ni parade, ni esquive du grade, ni posture de Ki, ni Grigora. Il traverse les murs.
- **Dégâts** : les dégâts de base du sort (52, mis à l'échelle du niveau et de la puissance) sur la cible. Les autres êtres touchés reçoivent 50 % sur la coupe principale et 30 % sur une coupe secondaire, une seule fois chacun.
- **Destruction verticale**, par `magic/Destruction`, donc soumise à la règle de jeu de destruction et à l'historique d'Anastasis :
  - coupe principale de 3 blocs de large, de 22 blocs sous le sol à 30 au-dessus, de Yami jusqu'à 34 blocs au-delà de la cible (130 au plus) ;
  - puits de 3,5 blocs de rayon et 28 de profondeur sous la cible ;
  - onze coupes secondaires de 16 à 40 blocs de long, dans 22 blocs autour de la cible, de 16 blocs sous le sol à 26 au-dessus ;
  - seuls les blocs de résistance 12 au plus sont tranchés : pierre, bois, briques, pas l'obsidienne ;
  - les colonnes (`Destruction.slice`) suivent la surface du terrain et sont vidées dans le budget de temps du tick, comme les cratères du Jugement.
- **Échelle** : `[dark] dimensionZoneScale` (1 par défaut, de 0,1 à 3) multiplie la course au-delà de la cible, la zone, les coupes et leur profondeur.
- **PNJ** : `DarkCombat` n'a pas de lanceur PNJ, l'ultime est donc réservé aux joueurs pour l'instant.

## Client

| Classe | Rôle |
|---|---|
| `client/dimension/DimensionClient` | Ultimes en cours, sons, secousses, pulsations de l'aura, particules (ténèbres aspirées sur toute la lame, volutes du tourbillon, entrave, éclats de blocs), trace du coup de sabre, neutralisation des entrées de Yami |
| `client/dimension/DimensionCamera` | Onze plans scriptés, relevés au-dessus du relief ; Accroupi pour passer ; cède la main au Jugement s'il est en cours |
| `client/dimension/DimensionRenderer` | Étalonnage rouge (`shaders/core/dimension_grade`), bandes noires, déchirures, aura (tourbillon au sol, flammes, courants, voile du katana, ondes), traînée du coup de sabre, sphère, fissure, fente, tranchée, ligne de la cible, colonnes, traits de vitesse, halo |

L'aura et la traînée suivent la vraie lame de Yami : `YamiPlayerRenderer` relève à chaque image les os `blade_base` et `blade_tip` du modèle, que `DarkFx.bladeBase` et `DarkFx.bladeTip` exposent. Sans le modèle de Yami (apparence vanilla), un sabre levé au-dessus de sa tête sert de repère.

La pose de Yami est le clip `dimension_slash_ultimate`, généré par `tools/anim/make_yami_clips.py --only dimension_slash_ultimate` pour GeckoLib et Player Animator. Le script recopie les temps de la timeline (`D_RAISE`, `D_SLASH`…) : les garder égaux.

Les maillages (`assets/blackclover/cinematic/dimension_half.json`, `dimension_crack.json`, `dimension_tear.json`) et les neuf sons de `sounds/dimension/` sont générés par Blender sans interface :

```bash
/Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P tools/cinematic/build_dimension_assets.py
```

La source éditable est `blockbench/blender/dimension_slash.blend`. Modifier le script, pas les fichiers générés.

## Réseau

Un seul `DimensionPacket` (protocole 17) part au relâchement vers le lanceur et les joueurs à moins de 160 blocs de Yami ou de la cible : lanceur, cible, origine, visée, échelle, graine. Le client rejoue tout. Le même paquet avec `cancel` coupe la cinématique.
