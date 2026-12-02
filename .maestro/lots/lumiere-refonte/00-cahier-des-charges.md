---
type: report
title: Lot lumiere-refonte — cahier des charges (PM)
created: 2026-12-02
tags:
  - cahier-des-charges
  - lumiere
  - patry
  - destruction
related:
  - '[[demande]]'
  - '[[05-references]]'
  - '[[ULTIME_JUGEMENT]]'
  - '[[GUIDE_01_ULTIMES_CINEMATIQUES]]'
  - '[[GUIDE_03_ESQUIVE_ET_TELEPORTATION]]'
---

# Lot `lumiere-refonte` — cahier des charges

Rédigé par le rôle PM le 2026-12-02, à partir de [[demande]] et de
[[05-references]]. Sources lues : `AGENTS.md`, `docs/projet/PROJECT_CONTEXT.md`,
`docs/technique/ARCHITECTURE.md` (section Lumière), `docs/projet/ROADMAP.md`,
`docs/projet/KNOWN_ISSUES.md`, `docs/guides/GUIDE_03_ESQUIVE_ET_TELEPORTATION.md`,
`docs/gameplay/ULTIME_JUGEMENT.md`, et le code `magic/light/LightMagic.java`,
`LightCombat.java`, `magic/Destruction.java`, `magic/time/BlockHistory.java`,
`config/BCConfig.java`, `config/BCGameRules.java`, `test/LightMagicTests.java`.

> **Pas de question bloquante.** La demande suffit pour écrire des critères
> vérifiables. Deux références manquent (rayon et soin, voir « Risques ») : le
> lot avance sur les sources écrites, et les valeurs concernées sont marquées
> **provisoires**.

## Demande

Refondre les cinq premières techniques de Patry (`blackclover:light`) pour
qu'elles soient spectaculaires, destructrices quand elles attaquent et fidèles à
l'animé, au niveau de l'ultime `arrows_of_judgment`, qui reste hors lot. Détail
complet dans [[demande]].

## Nature du lot

**Refonte de sorts existants** (cinq techniques d'un personnage), avec
rééquilibrage chiffré, nouveaux volumes 3D, nouvelles poses et destruction
accrue par le service commun.

En une phrase : **le joueur reconnaît chaque technique à sa silhouette (croix
丰 en grappe, ligne d'or en S, couronne d'orbes, colonne à deux mains, essaim
de perles), et voit le décor percé, entaillé ou labouré là où elle frappe.**

## Références

Voir [[05-references]] : phases en ticks, échelles, palette, sons et table
« ce qui ne passera pas en jeu ». Ce cahier reprend ses colonnes « en jeu » et
tranche les fourchettes. Les épées, le fouet et l'éclair s'appuient sur des
images de « Yami vs Licht Let Loose » (Patry déguisé) ; **le rayon et le soin
ne s'appuient sur aucune image de Patry**.

## Rôles concernés

| Rôle | Concerné | Raison |
| --- | --- | --- |
| Blockbench | **Non applicable** | Le rig de Patry et le grimoire existent (`blockbench/`, `tools/create_patry_assets.py`). Aucun nouveau personnage ni os. Les volumes de sorts sont confiés à Blender par décision du lot ; les poses relèvent de l'Animation. |
| Skills Designer | **Concerné** | Phases en ticks, zones de toucher, nombres, destruction chiffrée et comportement sans destruction, pour les cinq techniques. |
| Blender | **Concerné** | Décision du lot : volumes 3D fixes dans le monde faits par script (lame 丰, segments du fouet, orbes et faisceaux, sphère et colonne, perles), leurs textures en dégradé et les sons synthétisés. |
| Animation | **Concerné** | Poses à créer ou à recaler : bras levé du fouet, armement des épées, sphère tenue **à deux mains** pour le rayon, main tendue du soin, sur les ticks retenus ici. |
| VFX | **Concerné** | Étoile d'impact, étirement en goutte des orbes, rythme filet → gonflement → filament → poussière du rayon, perles convergentes, palette relevée. |
| Développeur Java | **Concerné** | Réécriture des phases dans `LightCombat`, nouvelles valeurs dans `LightMagic.Technique`, branchement `Destruction`, sons, traductions, GameTests. |
| QA | **Concerné** | Build, GameTests (dont la destruction confinée), critères ci-dessous. |

Le rôle **Captures en jeu** (`07b-captures.md`) n'est pas dans ce playbook ; il
n'est pas requis. Les points « à l'œil » restent à valider humainement.

## Périmètre

**Inclus** :

- les cinq techniques `light_sword_of_judgment`, `bright_judgment_whip`,
  `heaven_splitting_flash`, `light_shaft_of_divine_punishment`,
  `healing_ray_of_light` : déroulé, zones de toucher, coûts, recharges,
  dégâts, destruction, volumes, poses, effets, sons ;
- leur version PNJ (`castNpc`) avec les mêmes phases ; le PNJ garde sa charge
  propre du rayon (23 ticks de lancement au lieu de 5 aujourd'hui) ;
- les traductions et les sons nouveaux ;
- les GameTests correspondants, en adaptant les cinq tests existants de
  `LightMagicTests` à leurs nouveaux minutages.

**Exclu** :

- l'ultime `arrows_of_judgment` (`RAIN`, `LightJudgment`, `JudgmentTimeline`,
  client `judgment`) : **aucun changement**, y compris ses valeurs dans
  `Technique` ;
- toute caméra cinématique du GUIDE_01 et tout effet plein écran : réservés à
  l'ultime, et le plein écran est supprimé par le GUIDE_03 ;
- la réflexion effective du rayon par un miroir : `LightBeamEvent` reste le
  point d'accroche, aucun miroir n'est ajouté ;
- les mécaniques d'esquive, de parade et de réserve (GUIDE_03) : on les
  respecte, on ne les modifie pas ;
- toute chute physique de blocs (effondrement de caverne), toute entité de
  gravats, tout butin ;
- l'IA commune des PNJ (priorité 2 du projet, autre lot) ;
- les autres personnages et le grimoire en main.

## Arbitrages du PM

`demande.md` ne contenait **aucune valeur restée en `<...>`**. Les arbitrages
ci-dessous sont ceux que la demande confiait au PM (« Coûts, recharges, dégâts :
à proposer par le PM ») ou que [[05-references]] laissait en fourchette. **C'est
moi, le PM, qui les ai pris** ; le Skills Designer peut les affiner de ±15 %
en le justifiant, au-delà il le signale comme écart.

### Coûts, recharges, dégâts

Principe : le **total par cible** d'une technique offensive bouge de ±10 % au
plus. Le spectacle augmente, pas la létalité. Le coût et la recharge montent
un peu, parce que la zone et la destruction augmentent.

| Technique | Mana | Recharge (ticks) | Dégâts | Total max sur une cible | Portée PNJ (min–max) | Aujourd'hui |
| --- | --- | --- | --- | --- | --- | --- |
| Épées | 22 → **26** | 28 → **32** | 9 → **6 par lame**, 8 lames | 45 → **48** | 3–32 → **3–36** | 5 lames × 9 |
| Fouet | 26 → **30** | 38 → **46** | 14 → **6 par claquement**, 3 claquements | 14 → **18** | 0–11 → **0–15** | 1 balayage × 14 |
| Éclair | 40 → **44** | 70 → **80** | 13 → **8 par faisceau**, 5 faisceaux | 39 → **40** | 5–38 → **5–40** | 3 faisceaux × 13 |
| Rayon | 75 → **85** | 180 → **200** | 38 → **42**, un seul coup | 38 → **42** | 9–40 → **9–44** | charge 28 |
| Soin | **54** (inchangé) | **440** (inchangé) | 27 (inchangé, sert de base au soin) | soin : 6 impulsions, `min(dégâts/6, 3,7 % vie max)` | 0–48 (inchangé) | — |

Le fouet gagne en total parce qu'il devient la seule technique de mêlée
étendue et qu'on l'esquive plus facilement claquement par claquement (GUIDE_03 :
chaque coup s'esquive séparément). Les dégâts restent multipliés par
`scaledDamage(context)` pour le joueur.

### Forme et échelle retenues

| Technique | Retenu | Source |
| --- | --- | --- |
| Épées | **8 lames** de **2 blocs**, forme 丰 à 3 gardes ; portée **36** ; tir en chapelet **toutes les 2 ticks** | refs §1 |
| Fouet | longueur **15 blocs**, ligne en S (2 à 3 courbes), **3 claquements espacés de 7 ticks** ; zone de toucher ±0,5 bloc | refs §2 |
| Éclair | **5 orbes** de 0,5 bloc en arc de 3,5 blocs ; faisceaux de **1,0 bloc** de large, portée **40**, décalés | refs §3 |
| Rayon | sphère de **0,9 bloc** à deux mains ; colonne de **2,6 blocs** de large, portée **44** ; charge **28 ticks** inchangée, seuil 45 % inchangé | refs §4 (provisoire) |
| Soin | essaim de perles convergentes sur ~1 bloc de rayon ; durée **35 ticks** inchangée | refs §5 (provisoire) |

### Déroulé en ticks (joueur)

Le minutage total de chaque technique doit tenir dans la fourchette indiquée ;
la répartition fine revient au Skills Designer.

| Technique | Phases | Durée totale |
| --- | --- | --- |
| Épées | armement 7 → tenue 3 → 8 tirs à 2 ticks → retombée | 26–30 ticks |
| Fouet | armement 5 → 3 claquements (7 ticks) → effondrement final | 26–30 ticks |
| Éclair | armement 7 → déploiement 5 → 5 décharges décalées de 3 ticks (goutte 2 + faisceau 4) | 28–32 ticks |
| Rayon | charge tenue (côté sort, 28) → gonflement 5 → tenue 8 → filament 5 → retombée | 18–24 ticks après la libération |
| Soin | apparition des perles 8 → soin 35 → dispersion 6 | inchangé côté serveur (35) |

### Destruction

Tout passe par `com.blackclover.mod.magic.Destruction`, résistance maximale
`BCConfig.LIGHT_BLOCK_RESISTANCE` (9 par défaut), multipliée par
`DESTRUCTION_SCALE` comme aujourd'hui (`LightCombat.rupture`).

| Technique | Appel | Rayon × profondeur | Vagues | Remarque |
| --- | --- | --- | --- | --- |
| Épées | `pitNow` par lame qui touche le décor, + 1 `pitNow` de perforation 2 blocs plus loin dans l'axe | **1,8 × 1,6** (perforation 1,2 × 1,2) | 1 par lame (8 au plus) | instantané au tick d'impact |
| Fouet | `trench` le long du contact de chaque claquement ; `crater` au dernier | **1,2 × 1,2** par entaille ; final **3,0 × 2,0** | 3 entailles + 1 | pas de chute de plafond |
| Éclair | `crater` par faisceau qui touche le décor | **2,6 × 2,0** (inchangé) | 5 au plus, points décalés | |
| Rayon | `trench` jusqu'au point d'impact, étalée sur la tenue ; `crater` final | **2,8 × 2,8** ; final **5,0 × 4,0** | tranchée découpée sur 3–4 ticks | toujours sous `light.beamTrench` |
| Soin | aucun | — | — | décision du lot |

Quand `BCGameRules.destructionAllowed` est faux (`/gamerule bcSpellDestruction
false`), ou pour un PNJ quand `bossDestruction` est faux (défaut) : **aucun bloc
retiré, mêmes dégâts, mêmes phases** ; les effets d'impact client restent.

## Contraintes techniques

- **Identifiants de registre et ordre des sorts inchangés** : l'enum
  `LightMagic.Technique` garde l'ordre `SWORDS, WHIP, FLASH, SHAFT, HEAL, RAIN`
  et les mêmes `id`. Aucune clé NBT, aucune clé de traduction ni chemin de
  ressource existant ne change ou ne disparaît.
- **Systèmes réutilisés** : `Spell`/`LightSpell`, `LightCombat` (sa table
  `ACTIVE`, `canHit`, `hurt`, `beam`, `clip`, `visible`), `Destruction`,
  `BlockHistory`, `CombatEvasion` (chaque coup passe par `hurt` → esquive et
  parade du GUIDE_03), `LightEffectEntity` et `LightFxPacket`, `SpellUtil`.
  Pas de second système de compétences, pas de retrait de blocs à la main.
- **Coups multiples** : le fouet (3 claquements à 7 ticks) et les lames visant
  la même cible tombent sous l'invulnérabilité vanilla de 10 ticks. Le Skills
  Designer dit comment chaque coup compte (remise à zéro ciblée comme
  `cappedHurt`, ou espacement) ; une esquive consomme le coup concerné, pas la
  technique entière.
- **Autorité serveur** : dégâts, coût, recharge, collisions, destruction et
  soin restent dans `LightCombat` côté serveur. Volumes et effets sont
  purement client et n'arbitrent rien.
- **Protocole réseau** : `BCNetwork` est au protocole `14`. **Préférence : ne
  pas le changer**, en réutilisant les six `Shape` de `LightFxPacket` et les
  données de `LightEffectEntity`. Si le VFX démontre qu'il faut une forme ou un
  paquet nouveau, l'ajout se fait **en fin d'enum** et le protocole passe à
  `15`, écrit et justifié dans `21-vfx.md` puis `30-integration.md`. Une valeur
  ajoutée à `LightEffectEntity.Form` va aussi en fin d'enum.
- **Compatibilité des sauvegardes** : non touchée (aucune donnée persistée
  nouvelle ; `LightCombat` n'enregistre rien).
- **Assets** : les modèles actuels générés par `tools/create_patry_assets.py`
  ne sont ni supprimés ni renommés. Les volumes Blender vont sous de nouveaux
  chemins (`assets/blackclover/cinematic/light/…`, textures
  `textures/cinematic/light/…`), au format déjà lu pour l'ultime
  (`cinematic/judgment_*.json`), sources `.blend` dans `blockbench/blender/`.
  Les sons vont sous de nouvelles clés `light.<technique>.<phase>` dans
  `sounds.json`. **Décision du PM**, révisable par le Skills Designer si le
  chargeur de l'ultime ne convient pas, à condition de le dire.
- **Budget serveur** : la destruction reste sous `destructionMillisPerTick`
  (8 ms) et `destructionBlocksPerTick` (1 600). Attention au plafond
  `MAX_JOBS_PER_LEVEL = 48` de `Destruction` : une tranchée de rayon compte
  jusqu'à 19 chantiers, trois entailles de fouet jusqu'à 3 × 19. Le Skills
  Designer chiffre le nombre de chantiers par technique et reste sous **24 par
  lancer**, pour que deux lancers simultanés ne perdent aucun cratère en
  silence.
- Minecraft 1.20.1, Forge, Java 17. **Aucune dépendance nouvelle, aucune
  migration.**

## Critères d'acceptation

Chaque critère nomme sa preuve. « GT » = GameTest dans
`src/main/java/com/blackclover/mod/test` (lancé par
`./gradlew build renameJar runGameTestServer --offline --console=plain`).

### Contrat et compatibilité

- [ ] `./gradlew compileJava --offline --console=plain` réussit.
- [ ] GT : `MagicAttributes`/`LightMagic` expose toujours six sorts dans l'ordre
  `light_sword_of_judgment, bright_judgment_whip, heaven_splitting_flash,
  light_shaft_of_divine_punishment, healing_ray_of_light, arrows_of_judgment`.
- [ ] Contrôle statique : `git diff main -- src/main/java/com/blackclover/mod/magic/light/LightJudgment.java src/main/java/com/blackclover/mod/magic/light/JudgmentTimeline.java` est vide et la ligne `RAIN(...)` de `Technique` est inchangée.
- [ ] Contrôle statique : aucune clé existante retirée de `fr_fr.json`,
  `en_us.json`, `sounds.json` ; aucun fichier existant de
  `assets/blackclover/` supprimé ou renommé.
- [ ] Contrôle statique : le protocole de `BCNetwork` vaut `14`, ou `15` avec
  la justification écrite dans `30-integration.md`.
- [ ] Les valeurs de mana, recharge et dégâts de `Technique` sont celles du
  tableau « Arbitrages », ou l'écart est justifié dans `11-competences.md`.

### Comportement en combat (GT)

- [ ] Épées : un PNJ cible à 7 blocs perd des PV ; un lancer touche au plus
  8 fois ; la recharge de 32 ticks bloque un second lancer immédiat.
- [ ] Fouet : la cible à 5 blocs et une cible à **14 blocs** dans l'axe
  sont touchées et repoussées ; une cible à 17 blocs ne l'est pas.
- [ ] Éclair : rien ne touche avant la fin du déploiement (tick ≥ 12) ; la
  cible perd des PV avant la fin du sort.
- [ ] Rayon : une charge < 45 % ne lance rien ; une charge pleine consomme
  85 de mana et touche une cible décalée de **1,2 bloc** latéralement de l'axe
  (largeur 2,6) ; un mur opaque arrête toujours le toucher (test existant
  `anOpaqueWallStopsTheShaft` conservé) ; une interruption par dégât pendant
  la charge annule le sort (test existant conservé).
- [ ] Soin : le lanceur blessé regagne des PV en plus de 10 ticks ; un dégât
  l'interrompt (test existant `damageInterruptsNpcHealing` conservé).
- [ ] Esquive : avec une cible de grade Empereur-Mage et une réserve pleine,
  au moins un coup d'un lancer multi-coups (épées ou éclair) est esquivé et
  les autres peuvent toucher (preuve que chaque coup passe par
  `CombatEvasion`).
- [ ] PNJ : `castNpc` lance chacune des quatre techniques offensives sur une
  cible à portée et en ligne de vue (tests de duel existants conservés).

### Destruction (GT confinés)

Un GT confiné par technique offensive, sur une dalle de pierre dans la
structure de test, lanceur joueur factice, `bcSpellDestruction = true`,
`destructionScale = 1` :

- [ ] **Rayon obtenu** : le nombre de blocs retirés et le rayon horizontal
  mesuré autour du point d'impact sont dans **±1 bloc** des valeurs du tableau
  « Destruction » (épées 1,8, fouet 1,2 par entaille, éclair 2,6, rayon 2,8
  pour la tranchée et 5,0 pour le cratère final).
- [ ] **Absence de butin** : aucune `ItemEntity` dans la boîte de test
  20 ticks après la fin de la destruction.
- [ ] **Restauration par Anastasis** : tous les blocs retirés sont dans
  `BlockHistory` ; `BlockHistory.rewind(level, centre, rayon, âge)` les remet
  et la dalle redevient identique bloc pour bloc.
- [ ] **Règle désactivée** : avec `bcSpellDestruction = false`, aucun bloc ne
  change et la cible subit les mêmes dégâts.
- [ ] **PNJ** : avec `bossDestruction = false` (défaut), un PNJ ne retire
  aucun bloc.
- [ ] **Soin** : aucun bloc ne change pendant le soin.
- [ ] **Coût serveur par tick** : sur le GT du rayon (le plus lourd), le temps
  de destruction enregistré par tick ne dépasse jamais
  `destructionMillisPerTick` + 1 ms, et aucun cratère n'est perdu par le
  plafond de chantiers (nombre de blocs retirés égal à celui d'un lancer
  isolé lorsque deux rayons sont lancés le même tick). La mesure et sa
  méthode sont consignées dans `40-qa.md`.

### Assets et rendu (contrôles statiques, puis client)

- [ ] La commande Blender de `12-assets-blender.md` régénère tous les volumes,
  textures et sons du lot sans erreur, et le budget de triangles annoncé est
  respecté (compté par le script).
- [ ] Chaque son déclaré dans `sounds.json` a son `.ogg` présent ; chaque clé de
  langue nouvelle existe en `fr_fr` et `en_us`.
- [ ] **En client** (validation humaine) : chaque technique se reconnaît à sa
  silhouette décrite dans [[05-references]] ; aucune n'utilise la caméra
  cinématique ni un effet plein écran ; le rayon montre la sphère à deux mains
  et le rythme filet → gonflement → filament → poussière ; le soin montre des
  perles qui convergent.
- [ ] **En client** : aucune chute d'images perceptible sur un lancer de rayon
  au réglage `particleIntensity = 1`.

## Risques et questions ouvertes

1. **Références manquantes pour le rayon et le soin.** Aucune image de Patry
   ne les montre ; leurs phases et largeurs sont **provisoires**. Pour les
   fixer, déposer un extrait de l'épisode 35 dans
   `references/combat/patry/light_shaft_of_divine_punishment/` et de l'épisode
   34 dans `references/combat/patry/healing_ray_of_light/`. Le lot ne s'arrête
   pas pour autant.
2. **« Trop large pour être esquivé »** (rayon, d'après les sources) contredit
   la décision du lot. Arbitré : la charge longue et visible est la fenêtre
   d'esquive ; l'esquive du GUIDE_03 s'applique au coup comme à tout sort.
3. **Plafond de 48 chantiers** dans `Destruction` : risque de cratères perdus
   en silence si plusieurs lancers se chevauchent. Mitigé par le plafond de 24
   par lancer ; toute modification du plafond lui-même touche aussi la Magie
   du Temps et demande validation humaine.
4. **Équilibrage** : les chiffres sont des valeurs de départ, à valider en jeu
   contre Julius (duel) et en multijoueur — décision humaine (AGENTS.md :
   « faire valider les changements de règles de gameplay »).
5. **Format des volumes** : réutiliser le chargeur des assets de l'ultime est
   supposé possible ; si ce n'est pas le cas, le Skills Designer ou le
   Développeur Java le dit et propose l'alternative sans toucher aux chemins
   existants.
6. **Protocole réseau** : un passage à `15` casse la connexion entre versions
   du mod. À éviter ; acceptable seulement s'il est justifié par écrit.
7. **Sons synthétiques** : comme pour l'ultime, faits pour être remplacés plus
   tard sous les mêmes noms. Le jugement audio reste humain.
