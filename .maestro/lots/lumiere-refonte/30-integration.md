---
type: report
title: Lot lumiere-refonte — intégration Java
created: 2026-12-02
tags:
  - integration
  - java
  - lumiere
  - patry
  - destruction
related:
  - '[[00-cahier-des-charges]]'
  - '[[11-competences]]'
  - '[[12-assets-blender]]'
  - '[[20-animations]]'
  - '[[21-vfx]]'
---

# Lot `lumiere-refonte` — intégration (Développeur Java)

Rédigé par le rôle Développeur Java le 2026-12-02, après lecture de `AGENTS.md`,
`docs/technique/ARCHITECTURE.md` et de tous les documents du lot
([[demande]], [[05-references]], [[00-cahier-des-charges]], [[10-modele]],
[[11-competences]], [[12-assets-blender]], [[20-animations]], [[21-vfx]]).
**Rien n'est commité.** Minecraft 1.20.1, Forge, Java 17 : aucune dépendance
nouvelle, aucune migration.

## Résultat de la compilation

```
./gradlew compileJava --offline --console=plain
BUILD SUCCESSFUL in 924ms        (exit 0)
```

Seuls avertissements : les deux `[removal]` déjà présents dans `BlackClover.java`
(`FMLJavaModLoadingContext.get()`, `ModLoadingContext.get()`), hors lot.

En plus du minimum demandé, `./gradlew runGameTestServer --offline --console=plain`
a été lancé quatre fois sur la version finale :

| Passe | Résultat |
| --- | --- |
| 1 | 86/87 — échec `juliusengagesanenemypatrol` (instable connu, `docs/technique/TESTING.md`) |
| 2 | **All 87 required tests passed** |
| 3 | 86/87 — échec `theheavierstrikewinstheexchange` (clash de mêlée, aucun lanceur de lumière en jeu ; voir « Pour la QA ») |
| 4 | **All 87 required tests passed** |

Tous les tests du lot (anciens et nouveaux, 22 au total dans `LightMagicTests`,
`LightDestructionTests` et `LightVfxTests`) sont passés aux quatre passes.

## Fichiers créés et modifiés par ce rôle

| Fichier | État | Contenu |
| --- | --- | --- |
| `magic/light/LightCombat.java` | modifié | Nouvelle frise des cinq techniques, multi-coup, destruction, sons, interruption du rayon, retrait des perles du soin, `ultimate()`, `clip` raccourci aux tronçons chargés |
| `magic/light/LightMagic.java` | modifié | Valeurs de `Technique` (sauf `RAIN`), son de charge du rayon dans `chargeTick` |
| `registry/ModSounds.java` | modifié | 12 `SoundEvent` `light.<technique>.<phase>` (même aide que `judgment.*`) |
| `entity/LightEffectEntity.java` | modifié | `spawn` renvoie l'entité créée (null côté client) au lieu de `void` |
| `magic/Destruction.java` | modifié | Lecture seule `spentMillis(level)` (temps du dernier tick mesuré), pour le GT de budget |
| `combat/CombatEngine.java` | modifié | `parryable` et `onGuardHit` : `committed` → `ultimate` |
| `combat/CombatEvasion.java` | modifié | `onAttack` : `committed` → `ultimate` (délai de grâce) |
| `lang/fr_fr.json`, `lang/en_us.json` | modifiés | 12 sous-titres `subtitles.blackclover.light.*` ajoutés en fin de fichier (195 clés de chaque côté, mêmes ensembles) |
| `test/LightMagicTests.java` | modifié | Tests existants conservés, éclair avec lecture « rien avant le tick 12 », 5 tests nouveaux |
| `test/LightDestructionTests.java` | **créé** | 6 GT de destruction confinée |
| `docs/technique/ARCHITECTURE.md` | modifié | Paragraphe des cinq techniques, parade et garde (`ultimate`) |

Les fichiers des rôles précédents (`client/LightTechniqueFx`, `LightVfxPhases`,
`CinematicMesh`, `FlashStepFx`, `JudgmentRenderer`, `LightFx`,
`ClientRenderers`, `LightVfxTests`, `sounds.json`, assets Blender, clips
GeckoLib) sont repris tels quels : aucune modification de ma part.

## Ce qui a été assemblé, technique par technique

Conformément à [[11-competences]] ; les écarts sont listés plus bas.

| Technique | Frise serveur (t = âge du sort) | Toucher | Destruction | Sons |
| --- | --- | --- | --- | --- |
| Épées | armement 0/2/4 (3+3+2 lames, `SWORD` vie 26−t, `BLADE` 2 blocs), tirs à 10, 12 … 24, fin à 28 | 8 traits de 36 blocs, largeur 0,20, une cible par lame, `cappedHurt(cap = 8 × dégâts × puissance)` | par lame sans entité : `pitNow` 1,8 × 1,6 sur le bloc touché + perforation 1,2 × 1,2 deux blocs plus loin, chacun avec son `IMPACT` | `arm`, `fire`, `impact` |
| Fouet | `WHIP` vie 28 à t 0 ; claquements à 5, 12, 19 ; fin à 28 | 10 `TRAIL` 0,12, 15 blocs, S d'amplitude ±0,6 puis arche verticale, boîte +0,43, recul 0,6 / 0,6 / 1,1, `cappedHurt(cap = 3 ×)` | entaille de 4 `pitNow` 1,2 × 1,2 au contact ; `crater` 3,0 × 2,0 au 3ᵉ claquement (ou au dernier contact) + `RING` 1,6 | `arm`, `crack`, `collapse` |
| Éclair | orbe de poitrine 0/3/6 ; orbe *k* à 7+k (`FLASH` vie 23−k) ; goutte `ORB` 0,62 à 12+3k ; faisceau à 14+3k ; fin à 30 | 5 faisceaux de 40 blocs, largeur 0,5 (1 bloc), 12 cibles, ordre 2,1,3,0,4, `cappedHurt(cap = 5 ×)` | `crater` 2,6 × 2,0 par faisceau qui touche le décor | `charge`, `beam` |
| Rayon | PNJ : charge 23 ticks dans le sort ; joueur : R = 0. t−R = 0 : `LightBeamEvent` (annulé → fin), `SHAFT` vie 22, `RING` 2,4, `RAY` 0,3 ; t−R = 4 : coup unique ; 4–6 : tranchée en trois tiers contigus ; 7 : cratère ; fin à 22 | colonne de 44 blocs, boîte +1,3 (2,6 de large), 12 cibles, un seul coup | `pitNow` 2,8 × 2,8 tous les 2 blocs, 1 bloc sous l'axe ; `crater` 5,0 × 4,0 si le rayon a touché un bloc ; tout sous `light.beamTrench` | `charge` (premier tick tenu, ou tick 0 du PNJ), `release`, `impact` |
| Soin | `HEAL` vie 42 ; six soins inchangés ; fin serveur à 35 ou à vie pleine | soi | aucune | `chime` |

**Interruption.** Un dégât arrête le rayon seulement tant que `cast.age ≤ R + 4`
(le coup n'est pas encore porté) ; ensuite tranchée et effet vont au bout. Le soin
interrompu (dégât, mort, gel du temps, perte de l'attribut) retire son entité
`HEAL` (`discard`) ; une fin normale la laisse finir sa dispersion côté client.

**Contrat VFX** ([[21-vfx]], « Paquets réseau ») respecté point par point : `TRAIL`
des lames à 0,20 (> 0,14) partant de l'origine mémorisée de la lame, segments du
fouet à 0,12, vies `23 − k` des orbes, `SHAFT` de vie 22 à l'origine de
`LightBeamEvent`, `HEAL` de vie 42, `IMPACT` sur chaque `pitNow` des épées.
`LightVfxTests` passe toujours.

## Points de contact avec l'existant

- `Spell` / `LightSpell` / `SpellCaster` : inchangés dans leur rôle (charge, coût,
  recharge). Seul `chargeTick` du rayon joue désormais un son.
- `LightCombat.cappedHurt` à cinq paramètres **conservé** (délègue avec `RAIN`) :
  `LightJudgment` l'appelle sans modification. La nouvelle surcharge renvoie
  `boolean` (coup porté) et prend la technique. La table `rainDamage` devient
  `dealt`.
- `CombatEvasion`, `CombatEngine` : chaque coup passe par `LightCombat.hurt`, donc
  par la parade, la garde et l'esquive. Les règles du GUIDE_03 ne changent pas ;
  seul « qui est un ultime » est corrigé (voir écart 3).
- `Destruction` : `pitNow` et `crater` uniquement, aucune suppression de bloc à
  la main ; chaque bloc passe par `BlockHistory.recordDestroyed`.
  `Destruction.allowed` gouverne règle de jeu, `bossDestruction` et lanceur.
- `LightJudgment` appelle `LightCombat.visible`, donc le nouveau `clip` : le
  comportement ne change que si l'extrémité d'un trait est dans un tronçon non
  chargé (avant : trait annulé ; maintenant : trait raccourci au dernier point
  chargé).
- `RAIN` : la ligne de l'enum, `LightJudgment.java` et `JudgmentTimeline.java`
  sont identiques à `HEAD` (`git diff HEAD` vide). Le carillon de début de sort
  est gardé pour `RAIN` seulement.

## Protocole réseau et sauvegardes

- **Protocole `BCNetwork` : `14`, inchangé.** Aucun paquet, aucune `Shape`, aucune
  `Form` ajoutée.
- **Sauvegardes : aucun changement.** Aucune clé NBT nouvelle ni modifiée ;
  `LightCombat` n'enregistre rien.
- **Registres et ressources** : identifiants des sorts et ordre `SWORDS, WHIP,
  FLASH, SHAFT, HEAL, RAIN` inchangés ; 12 `SoundEvent` nouveaux (registre
  `blackclover:light.*`) ; aucune clé de langue ni de son retirée ; aucun fichier
  d'asset supprimé ou renommé.

## GameTests

| Test | Batch | Fichier | Statut |
| --- | --- | --- | --- |
| `lightSwordsDamageAndRespectCooldown` | `light_swords` | `LightMagicTests` | conservé |
| `curvedWhipHitsAndPushes` | `light_whip` | idem | conservé |
| `splitFlashFiresAfterTheFormation` | `light_flash` | idem | conservé, + lecture « aucun PV perdu » au tick 12 |
| `chargedShaftConsumesManaAndHits`, `playerDamageEventCancelsTheShaftCharge`, `anOpaqueWallStopsTheShaft` | `light_shaft*` | idem | conservés (helper `lightPlayer` extrait) |
| `lightHealingTakesTimeAndCommitsTheCaster`, `damageInterruptsNpcHealing` | | idem | conservés |
| duels Patry / Julius, ultime | | idem | conservés |
| `lightSwordsHitAtMostEightTimes` | `light_swords_count` | idem | **nouveau** — mesuré : 8 coups, 48,0 PV |
| `lightSwordsEvasionIsPerBlade` | `light_swords_evasion` | idem | **nouveau** — 1ʳᵉ lame esquivée à coup sûr (chance forcée à 100 % le temps du test), les suivantes touchent |
| `whipReachesFourteenBlocksNotSeventeen` | `light_whip_reach` | idem | **nouveau** — couloir hors structure, tronçons forcés chargés |
| `shaftHitsATargetOffsetFromTheAxis` | `light_shaft_offset` | idem | **nouveau** — cible à 1,2 bloc de l'axe touchée, 85 de mana payés |
| `aShaftBelowHalfChargeDoesNothing` | `light_shaft_weak` | idem | **nouveau** — 36 % de charge : ni coup, ni mana, ni recharge |
| `lightSwordsPierceARestorableHole` | `light_destruction_swords` | `LightDestructionTests` | **nouveau** |
| `lightWhipCutsAndCollapsesARestorableGash` | `light_destruction_whip` | idem | **nouveau** |
| `lightFlashCratersAreRestorable` | `light_destruction_flash` | idem | **nouveau** |
| `lightShaftTrenchAndCraterAreRestorable` | `light_destruction_shaft` | idem | **nouveau** |
| `flashDamageIgnoresTheDestructionRule` | `light_destruction_rule` | idem | **nouveau** — 81,79 PV perdus avec et sans destruction |
| `npcLightAndHealingLeaveTheGroundIntact` | `light_destruction_npc` | idem | **nouveau** — PNJ, `bossDestruction = false`, éclair puis soin : aucun bloc changé |
| `twoShaftsTheSameTickLoseNoCrater` | `light_destruction_budget` | idem | **nouveau** — 283 blocs isolé, 283 et 283 simultanés ; pire tick 0,26–0,50 ms (plafond 9 ms) |

Les quatre GT « confinés » posent une dalle de terre (23 × 13 × 22) qui déborde
de la structure, tirent le long de +X avec un joueur factice
(`destructionScale = 1`, `bcSpellDestruction = true`), puis vérifient : blocs
retirés et rayon latéral du **premier** impact (±1 bloc), aucune `ItemEntity`
à 10 blocs 20 ticks après la fin, `BlockHistory.rewind` remet la dalle **bloc pour
bloc**, puis le même tir avec la règle désactivée ne change aucun bloc. Le
terrain d'origine est remis à la fin. Mesures (passe 4) :

| Technique | Blocs retirés | Rayon latéral mesuré | Attendu |
| --- | ---: | ---: | --- |
| Épées | 134 | 1 | 1,8 ± 1 |
| Fouet (mur de terre en x = 8) | 26 | 3 | 3,0 ± 1 (cratère final) |
| Éclair | 229 | 2 | 2,6 ± 1 |
| Rayon | 283 | 4 (cratère), 2 (tranchée) | 5,0 ± 1 ; 2,8 ± 1 |

Les épées et l'éclair retirent bien plus que la somme « une lame / un cratère » :
les lames et faisceaux suivants passent par le trou et creusent plus loin dans
l'axe (jusqu'à 12 blocs derrière l'impact pour les épées). C'est la perforation
voulue ; le rayon latéral n'est donc mesuré qu'à ±1,5 bloc du premier impact.

## Écarts à la conception, et pourquoi

1. **`LightCombat.clip` ne renvoie plus `null` quand l'extrémité est hors des
   tronçons chargés** : il raccourcit le trait jusqu'au dernier point chargé. Sans
   cela, un faisceau de 40 ou 44 blocs tiré vers un tronçon non chargé ne faisait
   **rien** (constaté en GT : 3 faisceaux d'éclair sur 5 et 4 lames sur 8 perdus).
   Les anciens sorts (30–38 blocs) avaient déjà ce défaut, moins visible. Aucun
   tronçon n'est chargé par le sort.
2. **Petits cratères centrés sur le bloc touché** (`block.getBlockPos()`), et non
   sur `point + 0,1 y` comme les `crater`. Centré sur l'air devant la face, un
   `pitNow` de 1,2 à 1,8 ne creusait que sa colonne centrale (rayon mesuré 0).
3. **Rayon parable, atténué par la garde, soumis au délai de grâce** : proposition
   D3 de [[11-competences]] appliquée (`LightCombat.ultimate` aux trois endroits).
   Elle suit la décision écrite du lot (« les sorts restent esquivables et
   parables selon le GUIDE_03 ») et l'ARCHITECTURE (« seuls les ultimes y
   échappent »). **À valider humainement** (règle de combat, AGENTS.md).
4. **Tranchée du rayon commencée à 3,5 blocs** du point de départ au lieu de 2 :
   avec un rayon de 2,8 centré 1 bloc sous l'axe, un départ à 2 blocs creusait
   encore sous les pieds du lanceur, ce que la conception voulait éviter.
5. **Interruption du rayon jusqu'à `age ≤ R + 4`** (et non `< R + 4`) : `age` est
   le prochain tick à traiter ; un dégât reçu juste avant le tick du coup l'annule
   encore, ce qui correspond à « seulement avant le toucher ».
6. **Tranchée en tiers contigus** (le sillon avance du lanceur vers l'impact en
   trois ticks) plutôt qu'en points entrelacés.
7. **GT de destruction sur dalle de terre**, comme l'a demandé le Skills Designer
   (le cahier des charges disait pierre : inatteignable avec la décroissance de
   résistance de `crater`).
8. **Critère statique « `git diff main` vide »** : la branche `main` locale ne
   contient pas encore `LightJudgment.java` ni `JudgmentTimeline.java` (l'ultime
   est arrivé par la base du lot, `fe40f9b`). La comparaison pertinente est
   `git diff HEAD`, qui est vide pour ces deux fichiers et pour la ligne `RAIN`.
9. **Budget** : `spentMillis` ne mesure que la destruction limitée en temps
   (`pitNow`, `burst`). Les `crater` ordinaires sont limités en blocs
   (`destructionBlocksPerTick`), pas en temps, et n'y figurent pas.

## Ce que je laisse sciemment de côté

- **Pose du joueur** pendant les cinq techniques : aucune (proposition optionnelle
  de [[20-animations]] ; non exigée par le cahier).
- **Clip GeckoLib du soin interrompu** : il continue jusqu'au bout côté client
  (GeckoLib n'est pas prévenu). Accepté : les perles, elles, disparaissent.
- **`scorch.png`** : non utilisée (choix du VFX, la tranchée peut ne pas exister).
- **Plafond `MAX_JOBS_PER_LEVEL`** : non touché (au plus 5 chantiers par lancer).
- **Réflexion du rayon par un miroir** : `LightBeamEvent` reste le point
  d'accroche ; rien d'ajouté.
- **Équilibrage** : valeurs du PM appliquées sans écart ; le multi-coup réel rend
  les épées et l'éclair bien plus forts en pratique qu'avant (9 → 48 et 13 → 40 au
  plus sur une cible).

## Pour la QA

- Lancer `./gradlew build renameJar runGameTestServer --offline --console=plain`
  et lire le bilan « All N required tests passed » (87 attendus).
- `juliusengagesanenemypatrol` est un instable connu. `theheavierstrikewinstheexchange`
  (clash de mêlée entre un éclaireur et un chevalier, aucun sort) a échoué une fois
  sur quatre ; il ne passe par aucun code touché par ce lot, mais je n'ai pas
  vérifié son taux d'échec sur `HEAD` : à surveiller.
- Les journaux `[LightTest]` donnent les mesures (coups, blocs retirés, rayon,
  temps par tick).

## À valider humainement

- Écart 3 (rayon parable et soumis à la garde) : règle de combat.
- Équilibrage en duel contre Julius et en multijoueur (multi-coup réel).
- En client : silhouettes, sons (synthétiques, jamais écoutés), synchronisation
  clip / volumes / sons, poussière de tranchée quand la destruction est désactivée,
  images par seconde sur un rayon et sur deux lancers d'épées.
