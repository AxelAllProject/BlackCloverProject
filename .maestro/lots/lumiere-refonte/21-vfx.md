---
type: report
title: Lot lumiere-refonte — effets et rendu des cinq techniques (rôle VFX)
created: 2026-12-02
tags:
  - vfx
  - rendu
  - lumiere
  - patry
related:
  - '[[11-competences]]'
  - '[[05-references]]'
  - '[[12-assets-blender]]'
  - '[[20-animations]]'
  - '[[00-cahier-des-charges]]'
---

# Lot `lumiere-refonte` — VFX

Rédigé par le rôle VFX le 2026-12-02, à partir de [[11-competences]] (frise
serveur en ticks), [[05-references]] (palette, silhouettes, ce qui ne passe pas
en jeu), [[12-assets-blender]] (9 maillages, 3 textures) et [[20-animations]].
Rien n'est commité par ce rôle.

## Principe

- **Tout est client et rien n'est arbitré.** Le rendu montre ce que le serveur
  a déjà décidé, à partir de deux sources qu'il envoie déjà : les
  `LightEffectEntity` (forme, position, cap, échelle, étirement, durée de vie)
  et les `LightFxPacket` (`ORB, BLADE, TRAIL, RAY, RING, IMPACT`). Les dégâts, le
  coût, la recharge, le toucher et la destruction ne sont jamais recalculés.
- **Protocole `14` conservé.** Aucune forme, aucun paquet ni aucune donnée
  synchronisée n'est ajouté (voir « Paquets réseau »).
- **Volumes 3D fixes dans le monde**, lumière additive, comme l'ultime et le pas
  éclair : pas de sprite face caméra pour ce qui doit paraître physique
  (décision du lot). Les deux seuls plans texturés sont posés dans le monde
  (onde au sol à plat, éventail de poussière contre la paroi).
- **Vocabulaire visuel** : sphères (orbes, perles, sphère du rayon) et anneaux
  (onde au sol) déjà présents dans le mod ; les nouvelles formes (lame 丰, étoile
  à quatre branches, goutte, ligne de fouet) sont celles relevées dans
  [[05-references]] et modélisées par le rôle Blender. Aucun sépia : c'est la
  couleur du temps, pas de la lumière.
- **Repli** : si un maillage ne se charge pas, le rendu GeckoLib actuel
  (`ClientRenderers.lightEffect`) et toutes les particules de `LightFx`
  reprennent la main, sans erreur.

## Fichiers touchés

| Fichier | État | Rôle |
| --- | --- | --- |
| `client/LightTechniqueFx.java` | **créé** | Rendu des cinq techniques : volumes des entités, effets passagers des paquets, poussière de la tranchée |
| `client/LightVfxPhases.java` | **créé** | Frise visuelle pure (sans dépendance client) déduite de l'âge et de la durée de vie ; vérifiée par GameTest |
| `client/CinematicMesh.java` | **créé** | Lecture et pose des maillages Blender. **Réutilisation** : remplace les deux lecteurs dupliqués de `JudgmentRenderer.mesh` et `FlashStepFx.read`, et la pose de `FlashStepFx.mesh` (déplacée telle quelle, plus un filtre `minGlow` et un dosage du blanc) |
| `client/FlashStepFx.java` | modifié | Délègue à `CinematicMesh` ; rendu identique |
| `client/judgment/JudgmentRenderer.java` | modifié | Le lecteur délègue à `CinematicMesh` ; rendu identique. `LightJudgment` et `JudgmentTimeline` **non touchés** |
| `client/LightFx.java` | modifié | Palette mise au relevé (`#FFD65A`, `#FFF1C9`) ; quand `LightTechniqueFx` prend un paquet en charge, ne garde que des étincelles `END_ROD` à l'impact |
| `client/render/ClientRenderers.java` | modifié | `lightEffect` s'efface pour les cinq formes dessinées en volumes ; `ARROW` (ultime) inchangé |
| `entity/LightEffectEntity.java` | modifié | `modelLength(Form)` extrait de `stretchTo` (même table, même résultat) pour que le client retrouve la portée affichée |
| `test/LightVfxTests.java` | **créé** | GameTest `lightVfxTimelineFollowsTheServerTicks` (batch `light_vfx`) |
| `docs/technique/ARCHITECTURE.md` | modifié | Paragraphe Lumière : nouveau rendu, repli, `CinematicMesh` |

Ressources utilisées, toutes produites par le rôle Blender : les 9 maillages
`cinematic/light/*.json`, `textures/cinematic/light/ring.png` et `fan.png`.
**`scorch.png` n'est pas utilisée** : le client ne sait pas si la tranchée a
réellement été creusée (règle `bcSpellDestruction`, `bossDestruction`,
`light.beamTrench`). Un sillon dessiné sur un sol intact flotterait ou
s'enfoncerait. La tranchée est montrée par de la poussière (voir rayon), qui
reste juste dans les deux cas.

## Palette appliquée

| Couleur | Hex | Où, dans le rendu |
| --- | --- | --- |
| Blanc pur | `#FFFFFF` | Étoile d'impact, éclat au bout du rayon |
| Ivoire chaud | `#FFF1C9` | Lames, traits des lames, colonne et bandes, sphère de charge |
| Or de la magie | `#FFD65A` | Orbes et gouttes de l'éclair, perles et lueur du soin, onde au sol |
| Or saturé | `#E9C23A` | Ligne et manche du fouet |
| Poussière | `#9C8B74` | Gravats, éventail des entailles, poussière de la tranchée |

Le cœur des volumes tire vers le blanc selon le `glow` du maillage. **En plein
jour**, la part de blanc monte de 0,35 à 0,60 (lue sur `getSkyDarken`), comme le
demande la remarque de [[05-references]] (« en plein jour, il faudra plus de
blanc »).

## Effets, technique par technique

Les instants sont ceux de [[11-competences]] (`t` = âge du sort côté serveur).

### 1. Épées du jugement

| Moment | Source | Rendu |
| --- | --- | --- |
| Armement (t 0, 2, 4) | `spawn(SWORD, origine, cap, 0,6, …)` | Lame 丰 `swords_blade` de 2 blocs (3,3 × échelle), poignée à l'origine, pointe vers la visée ; apparition en 2 ticks |
| Tenue (7–9) | âge de l'entité > 7 | Tremblement latéral de 0,035 bloc |
| Tir (10 → 24) | `TRAIL` partant de la lame (≤ 0,9 bloc) | La lame file vers l'avant (5 blocs/tick) et s'éteint en 3 ticks ; trait ivoire `whip_segment` fin qui se révèle en 1 tick, éteint en 4 |
| Arrivée | `BLADE` loin de toute lame vivante | Lame fantôme à l'extrémité, 3 ticks |
| Impact décor | `IMPACT` | Étoile `impact_star` orientée sur la normale de la face touchée, 6 ticks ; gravats `rubble` ; poussière du bloc touché ; 8 étincelles |

### 2. Fouet du jugement

| Moment | Source | Rendu |
| --- | --- | --- |
| Armement (0–4) | `spawn(WHIP, main, …, 28)` | Manche `whip_handle` de 1,5 bloc, or saturé, apparition en 3 ticks, extinction sur les 4 derniers |
| Claquements (5, 12, 19) | 10 `TRAIL` de taille 0,12 | 10 segments `whip_segment` soudés bout à bout, or saturé, pleins 2 ticks puis éteints en 5. Ondulation d'au plus 0,25 bloc, amortie, calculée sur la position monde de chaque bout (deux segments voisins restent soudés). **Elle ne change pas la zone de toucher** |
| Entaille | segment dont le bout touche un bloc (sondé 0,35 bloc plus loin) | Éventail de poussière `fan.png` dressé sur la normale de la paroi (1,6 → 2,8 blocs, 10 ticks), gravats et poussière du bloc |
| Effondrement (19) | `RING` 1,6 | Onde au sol `ring.png` qui s'ouvre en 8 ticks et pâlit en 12 |

### 3. Éclair qui fend le ciel

| Moment | Source | Rendu |
| --- | --- | --- |
| Armement (0, 3, 6) | `ORB` sur la poitrine | Sphère `orb` ivoire (diamètre 0,8 × taille), relayée toutes les 3 ticks |
| Couronne (7–11) | `spawn(FLASH, orbe_k, cap, 1,0, 1, 23 − k)` | Orbe d'or de 0,5 bloc, pulsation légère |
| Goutte (12 + 3k, 2 ticks) | âge de l'entité, `k = 23 − durée de vie` | L'orbe devient `flash_drop`, pointe vers la visée, étirée de 0,5 à 1,2 bloc |
| Faisceau (14 + 3k) | `RAY` 0,5 hors d'un rayon du châtiment | Bande `shaft_column` d'**1 bloc** de large, gonflée en 1 tick, pleine, puis réduite à son filament sur 1,5 tick (4 ticks au total). L'orbe se vide en 3 ticks |
| Impact | son vanilla de `Destruction.wave` côté serveur | Poussière et onde déjà envoyées par `Destruction` |

Si la durée de vie d'une orbe ne suit pas `23 − k` (ancien serveur : une seule
entité de 16 ticks), l'orbe reste une orbe, sans goutte.

### 4. Rayon du châtiment divin

| Moment | Source | Rendu |
| --- | --- | --- |
| Charge | `ORB` toutes les 3 ticks (taille 0,22 → 1,17) | Sphère ivoire entre les mains, de 0,18 à 0,94 bloc (cohérent avec la sphère de 0,9 demandée au rôle Blender) |
| Filet → gonflement (0–3) | `spawn(SHAFT, origine, direction, 1, stretchTo(SHAFT, 44), 22)` | Colonne `shaft_column` de 0,3 à 2,6 blocs en 4 ticks ; la sphère se vide dans la colonne |
| Plein, tenue (4–11) | âge de l'entité | Colonne pleine de 2,6 blocs, scintillement de 10 %, rotation lente ; éclat blanc au point d'impact |
| Tranchée (4–6) | âge de l'entité | Poussière brun clair le long du sillon, 1 bloc sous l'axe, tous les 2 blocs |
| Filament (12–16) | âge de l'entité | Seul le cœur du maillage (r 0,12 × 2,6 = 0,31 bloc) reste et pâlit |
| Retombée (17–21) | âge de l'entité | Le filament s'efface ; fin à 22 |
| Origine | `RING` 2,4 | Onde au sol |

- La colonne est **coupée au premier bloc** côté client (un `clip` par rayon, mis
  en cache) : simple affichage, le toucher reste le `beam` serveur.
- Les `RAY` envoyés depuis l'origine d'un rayon vivant (≤ 1,6 bloc) ne
  produisent rien de plus : l'entité porte déjà la colonne.
- La frise est ramenée à 22 ticks quelle que soit la durée de vie envoyée :
  avec l'ancien serveur (vie de 10), le rythme reste filet → gonflement →
  tenue → filament, en accéléré.
- Le `screenFx` actuel (30 blocs, local) reste au serveur : pas d'effet plein
  écran ajouté, pas de caméra cinématique.

### 5. Rayon de soin

| Moment | Source | Rendu |
| --- | --- | --- |
| Apparition (0–7) | `spawn(HEAL, pieds, …, 1,15, 1, 42)` | 24 perles `heal_pearl` (0,12 bloc) à 1,3 bloc du torse, apparues l'une après l'autre sur 8 ticks |
| Soin (0–35) | âge de l'entité | L'essaim tourne (sens alternés) et converge de 1,3 à 0,35 bloc |
| Pulsations | `ORB` 1,1 à moins de 2,5 blocs d'un soin | Lueur douce (cœur de l'orbe seul, opacité 0,22), **sans éclat** |
| Dispersion (6 derniers ticks) | âge de l'entité | L'essaim s'ouvre à 1,8 bloc et s'éteint |
| Interruption | le serveur retire l'entité (`discard`, voir [[11-competences]]) | Les perles disparaissent avec elle |

Aucune destruction, aucune poussière.

## Paquets réseau

**Aucun paquet nouveau n'est demandé au Développeur Java ; le protocole reste à
`14`.** En revanche, le rendu repose sur le contrat suivant, qui découle de
[[11-competences]] et que l'intégration doit respecter à la lettre :

1. **Épées** : une `LightEffectEntity` `SWORD` par lame, posée à l'origine de
   la lame, cap vers la visée, échelle 0,6. Le `TRAIL` du tir **part de la même
   origine** (à 0,9 bloc près) et a une taille **> 0,14** (0,20 prévu). Si
   `visibleOrigin` ramène l'origine dans le lanceur (lame derrière un mur), la
   lame ne file pas et s'éteint avec sa durée de vie : c'est acceptable.
2. **Fouet** : les 10 segments sont des `TRAIL` de taille **≤ 0,14** (0,12
   prévu), envoyés dans le même tick, bout à bout. Le `RING` 1,6 marque
   l'effondrement.
3. **Éclair** : une entité `FLASH` **par orbe**, à sa position, cap vers
   `cast.aim`, échelle 1,0, durée de vie **exactement `23 − k`**, `k` étant
   l'indice dans l'ordre de tir. Le faisceau est un `RAY` de taille 0,5
   partant de l'orbe.
4. **Rayon** : une entité `SHAFT` à l'origine retenue par `LightBeamEvent`,
   direction de l'événement, échelle 1, `stretchTo(SHAFT, 44)`, durée de vie
   22. Les `RAY` de gonflement partent de cette origine.
5. **Soin** : entité `HEAL` aux pieds, échelle 1,15, durée de vie 42 ; retirée
   par `stop` en cas d'interruption. Les `ORB` de pulsation restent à moins de
   2,5 blocs.
6. **Impacts silencieux** : chaque `pitNow` des épées (lame et perforation) est
   accompagné d'un `IMPACT` au point touché, pour que le client dessine
   l'étoile, la poussière et les gravats ([[11-competences]] D4 : « le VFX
   client dessine leur poussière à partir des paquets d'impact »). Le rayon et
   le fouet n'en ont pas besoin : leur poussière est déduite de l'entité et des
   segments.
7. **Normale et graine** : non transmises. La normale est retrouvée sur les
   blocs voisins du point d'impact, et la graine des gravats est
   `BlockPos.asLong()` du point : tous les joueurs voient les mêmes gravats,
   sans paquet.

Si l'intégration doit s'écarter de l'un de ces points (taille d'un trait,
durée de vie d'une orbe), il suffit d'ajuster les constantes
`LightTechniqueFx.WHIP_TRAIL_MAX` ou `LightVfxPhases.FLASH_FIRST_LIFETIME`.
Un paquet nouveau ne se justifierait que si une forme devenait ambiguë.

**Sons** : joués par le serveur (`SpellUtil.sound`), hors du client. Les 12
`.ogg` et leurs clés existent ([[12-assets-blender]]) ; leur enregistrement en
`SoundEvent` et les sous-titres reviennent au Développeur Java.

## Coût de rendu estimé

- **Une passe additive** (triangles `POSITION_COLOR`), **une passe** pour les
  ondes (`ring.png`), **une passe** pour les éventails (`fan.png`) et **une
  passe** pour les gravats : 4 appels de dessin par image, et aucun quand
  aucun effet de lumière n'est actif (sortie anticipée).
- **Triangles par image, pire cas d'un lancer** : épées 8 lames (864) +
  8 étoiles (384) + 8 traits (384) + gravats 8 × 10 (960) ≈ **2 600** ;
  rayon : colonne 64 + sphère 100 + éclat 100 + gravats 0 ≈ **270** ;
  soin : 24 perles = **480** ; fouet : 10 segments + manche + 3 éventails ≈
  **600** ; éclair : 5 orbes ou gouttes + 5 bandes ≈ **1 050**. Le calcul des
  sommets est fait en Java sur le fil de rendu, environ 8 000 sommets au pire,
  ce qui est négligeable devant le monde.
- **Plafonds** : 256 effets passagers au plus (les plus anciens sont retirés),
  10 gravats par impact, rien au-delà de 96 blocs pour les paquets et de
  128 blocs pour les entités.
- **Particules** : poussière de bloc et de tranchée multipliée par
  `[combat] particleIntensity` (`BCConfig.COMBAT_EFFECTS`) et par le réglage
  vanilla des particules (Tout 1, Réduit 0,5, Minimal 0). Les volumes restent
  dessinés à intensité 0 : ils portent la lecture du sort.
- **Coût CPU** : un parcours de `entitiesForRendering()` par image, un par tick
  (poussière du rayon) et un par paquet reçu ; un `clip` par rayon, une seule
  fois.
- **Non mesuré en client** : aucune mesure d'images par seconde n'a été faite.
  Le critère « aucune chute d'images perceptible sur un lancer de rayon au
  réglage `particleIntensity = 1` » reste à vérifier en jeu.

## Lisibilité

- **En pause** : toute l'animation suit `gameTime + partialTick`, figés en
  pause ; l'image reste lisible et immobile.
- **Résolutions et échelles de GUI** : aucun élément de HUD n'est ajouté ; tout
  est dans le monde.
- **GeckoLib et images rémanentes** : `LightEffectEntity` n'est pas une entité
  vivante et n'en reçoit pas ; rien ne change de ce côté.
- **Distinction avec l'ultime** : aucun voile, aucune caméra, aucun sceau ;
  chaque effet vise une cible ou un axe ([[05-references]]).

## Vérifications faites

| Vérification | Type | Résultat |
| --- | --- | --- |
| `./gradlew compileJava --offline --console=plain` | contrôle statique | réussi |
| `./gradlew runGameTestServer --offline --console=plain` | test automatisé | « All 75 required tests passed », dont `lightVfxTimelineFollowsTheServerTicks` (batch `light_vfx`) |
| Calage des faisceaux, gouttes et fins d'orbes de l'éclair sur 14 + 3k, 12 + 3k et 30 ; colonne pleine au toucher (t − R = 4), filament à 12, fin à 22 ; perles convergées avant le dernier soin, dispersées et éteintes à 42 | test automatisé (GameTest pur) | réussi |
| Lecture des 9 maillages : bornes et axes (+Y long pour lame, goutte, segment, manche, colonne) | contrôle statique (script Python) | conforme à [[12-assets-blender]] |

Le serveur actuel n'a pas encore la nouvelle frise (travail du Développeur
Java). Le GameTest vérifie le calage du client sur la frise **écrite** dans
[[11-competences]], pas sur `LightCombat` tel qu'il est aujourd'hui.

## Ce qui demande une lecture à l'œil

**Rien n'a été vu en client.** À juger en jeu, après l'intégration :

1. La silhouette de chaque technique à 10 et 20 blocs, de jour et de nuit
   (lame 丰, ligne en S, couronne et gouttes, colonne, essaim).
2. Le dosage de l'additif : la colonne de 2,6 blocs peut saturer en blanc de
   nuit ; la ligne du fouet peut manquer de contraste en plein jour.
3. L'ondulation du fouet entre deux claquements et la soudure des segments.
4. La sphère du rayon entre les mains de Patry (voir [[20-animations]] : les
   mains paraissent écartées au tick 14).
5. L'orientation de l'étoile d'impact sur les murs, les plafonds et les
   escaliers (normale déduite des voisins).
6. Les gravats : ils traversent le sol en retombant (pas de collision) et
   s'effacent sur 6 ticks ; vérifier que cela ne se voit pas.
7. La poussière de la tranchée quand la destruction est désactivée (elle monte
   alors du sol intact : voulu, à confirmer).
8. Les lames en vue à la première personne : elles naissent près de la main et
   peuvent masquer la visée pendant l'armement.
9. Le synchronisme entre le clip GeckoLib, les volumes et les sons (latence
   d'un ou deux ticks en solo).
10. Le coût en images par seconde sur un lancer de rayon et sur deux lancers
    d'épées superposés.
