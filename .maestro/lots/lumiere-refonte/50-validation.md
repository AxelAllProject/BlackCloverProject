---
type: report
title: Lot lumiere-refonte — validation finale du PM
created: 2026-12-02
tags:
  - validation
  - lumiere
  - patry
  - destruction
related:
  - '[[demande]]'
  - '[[00-cahier-des-charges]]'
  - '[[05-references]]'
  - '[[10-modele]]'
  - '[[11-competences]]'
  - '[[12-assets-blender]]'
  - '[[20-animations]]'
  - '[[21-vfx]]'
  - '[[30-integration]]'
  - '[[40-qa]]'
  - '[[41-correctifs]]'
---

# Lot `lumiere-refonte` — validation finale du PM

Rédigé par le rôle PM le 2026-12-02, après lecture de tous les documents du lot.
Aucun fichier du mod n'a été modifié par ce rôle. **Rien n'est commité.**

En plus des preuves des rôles précédents, j'ai lancé **une passe de contrôle** sur
le code final : `./gradlew build renameJar runGameTestServer --offline --console=plain`
→ exit 0, **« All 88 required tests passed »** (journal :
`.maestro/playbooks/Working/val_run1.log`). Ses mesures `[LightTest]` sont
identiques à celles de [[40-qa]] et [[41-correctifs]]. J'ai aussi refait trois
contrôles statiques (protocole, ligne `RAIN`, ultime inchangé), cités ci-dessous.

## 1. Tableau des critères

« Val. » = ma passe de contrôle (`val_run1.log`). « Corr. » = passes de
[[41-correctifs]].

### Contrat et compatibilité

| Critère | État | Preuve |
| --- | --- | --- |
| `compileJava` réussit | **Tenu** | [[30-integration]] (`BUILD SUCCESSFUL`) ; Val. (`build` inclus, exit 0) |
| Six sorts dans l'ordre | **Tenu** | `LightMagic.java:28-33` : `SWORDS, WHIP, FLASH, SHAFT, HEAL, RAIN`, mêmes `id` ; GT passés (Val.) |
| Ultime inchangé | **Tenu, contre `HEAD`** | `git diff HEAD --stat` vide sur `LightJudgment.java` et `JudgmentTimeline.java` ; la ligne `RAIN("arrows_of_judgment", 160, 900, 15, …)` n'apparaît qu'en contexte dans `git diff HEAD` de `LightMagic.java`. **J'acte l'écart 8 de [[30-integration]]** : le critère disait `git diff main`, mais `main` local ne contient pas encore l'ultime ; la base du lot (`fe40f9b`) est la bonne référence. |
| Aucune clé retirée, aucun asset supprimé ni renommé | **Tenu** | [[40-qa]] §3 : script Python (0 clé retirée en `fr_fr`, `en_us`, `sounds.json` ; 12 ajoutées) ; `git diff HEAD --diff-filter=DR` vide sous `assets/blackclover/` |
| Protocole `14` | **Tenu** | `BCNetwork.java:18` `PROTOCOL = "14"` (revérifié) |
| Valeurs mana / recharge / dégâts | **Tenu** | `LightMagic.java:28-32` = tableau des arbitrages, sans écart ([[11-competences]] D1) |

### Comportement en combat (GT)

| Critère | État | Preuve |
| --- | --- | --- |
| Épées : touche à 7 blocs, ≤ 8 coups, recharge 32 bloque | **Tenu** | `lightSwordsDamageAndRespectCooldown`, `lightSwordsHitAtMostEightTimes` ; Val. : « epees : 8 coups, 48.0 PV retires » |
| Fouet : 5 et 14 blocs touchés et repoussés, 17 non | **Tenu** | `curvedWhipHitsAndPushes`, `whipReachesFourteenBlocksNotSeventeen` (Val.) |
| Éclair : rien avant le tick 12, touche avant la fin | **Tenu** | `splitFlashFiresAfterTheFormation` ; l'échec de [[40-qa]] (passe 2) est attribué à un Licht d'un test voisin et isolé (demande 2 de [[41-correctifs]]) ; passé sur toutes les passes suivantes et en Val. |
| Rayon : < 45 % sans effet, 85 de mana, cible à 1,2 bloc, mur, interruption | **Tenu (instabilité résiduelle)** | `aShaftBelowHalfChargeDoesNothing`, `shaftHitsATargetOffsetFromTheAxis`, `anOpaqueWallStopsTheShaft`, `playerDamageEventCancelsTheShaftCharge` (Val.). `anOpaqueWallStopsTheShaft` a échoué une fois (Corr. passe 23), interférence probable entre tests, non corrigée. |
| Soin : PV regagnés en > 10 ticks, dégât interrompt | **Tenu** | `lightHealingTakesTimeAndCommitsTheCaster`, `damageInterruptsNpcHealing` (Val.) |
| Esquive coup par coup | **Tenu avec réserve** | `lightSwordsEvasionIsPerBlade` : la 1ʳᵉ lame est esquivée, les suivantes touchent. La chance d'esquive est **forcée à 100 %** au lieu de passer par le grade Empereur-Mage et une réserve pleine ([[40-qa]]) ; le calcul par grade est couvert par les tests `evasion_*` existants, pas par ce lot. |
| PNJ : `castNpc` des quatre techniques offensives | **Tenu** | épées, fouet, éclair par le helper `cast` ; rayon par `anNpcChargesThenFiresTheShaft` (ajouté par [[41-correctifs]], demande 4) ; Val. |

### Destruction (GT confinés)

| Critère | État | Preuve |
| --- | --- | --- |
| Rayon obtenu ±1 bloc | **Tenu** | Val. : épées 1,0 (attendu 1,8) ; fouet entaille 1,0 (1,2), cratère final 3,0 (3,0) ; éclair 2,0 (2,6) ; rayon tranchée 2,0 (2,8), cratère 4,0 (5,0). Sur **dalle de terre**, pas de pierre : écart accepté (voir §2). |
| Absence de butin | **Tenu** | GT confinés des quatre techniques ; contrôle restreint à la dalle et aux objets nouveaux portant un bloc de la dalle (demande 1 de [[41-correctifs]]) ; aucun butin journalisé |
| Restauration par Anastasis | **Tenu** | `BlockHistory.rewind` : 0 bloc non restauré, 0 différence, aux cinq passes de [[40-qa]] et depuis |
| Règle désactivée | **Tenu** | aucun bloc changé (GT confinés) ; Val. : « eclair : 81.788025 PV avec destruction, 81.788025 sans » (`flashDamageIgnoresTheDestructionRule`) |
| PNJ sans `bossDestruction` | **Tenu** | `npcLightAndHealingLeaveTheGroundIntact` (éclair) |
| Soin sans destruction | **Tenu** | idem (soin) |
| Coût serveur par tick, aucun cratère perdu | **Tenu** | `twoShaftsTheSameTickLoseNoCrater`, Val. : « isole 283 blocs, simultanes 283 et 283 ; pire tick 0.284 ms limite en temps, 0.662 ms tout compris (plafond 9.0) ». Mesure `crater` compris ajoutée en lecture seule (`Destruction.workMillis`, demande 5). Méthode consignée dans [[40-qa]] et [[41-correctifs]]. |

### Assets et rendu

| Critère | État | Preuve |
| --- | --- | --- |
| Commande Blender sans erreur, budget respecté | **Tenu** | [[40-qa]] (`qa_blender.log`) : exit 0, pire écran 1 536 triangles pour 4 000 |
| Chaque son a son `.ogg`, clés de langue en `fr_fr` et `en_us` | **Tenu** | [[40-qa]] : 0 `.ogg` manquant, 0 sous-titre manquant, ensembles identiques |
| En client : silhouettes, pas de caméra cinématique ni plein écran, rythme du rayon, perles du soin | **Non vérifié** | aucun client lancé dans ce lot ([[20-animations]], [[21-vfx]], [[40-qa]] §5) |
| En client : pas de chute d'images sur un rayon | **Non vérifié** | aucune mesure d'images par seconde ([[21-vfx]], coût estimé seulement) |

**Bilan** : 22 critères tenus (dont 2 avec réserve), 2 non vérifiés, tous deux
en client. Aucun critère non tenu.

## 2. Écarts entre périmètre annoncé et livré

**Livré en moins ou autrement que demandé :**

1. **Ultime comparé à `HEAD` et non à `main`** : acté par moi (voir tableau).
2. **GT de destruction sur dalle de terre**, pas de pierre ([[11-competences]]
   D4, [[30-integration]] écart 7) : avec la décroissance de résistance de
   `crater`, le critère ±1 bloc est inatteignable sur pierre. Accepté. La
   destruction de la pierre en jeu n'est donc prouvée par aucun GT.
3. **Entailles du fouet et tranchée du rayon en chaînes de `pitNow`**, pas en
   `trench` ([[11-competences]] D4) : accepté, cela fait tenir le plafond de
   24 chantiers par lancer (au plus 5 réels, [[30-integration]]).
4. **Esquive prouvée avec une chance forcée**, pas par le grade (voir tableau).
5. **Aucune pose du joueur** pendant les cinq techniques : seul Patry (GeckoLib)
   a des clips ([[20-animations]]). Le cahier ne l'exigeait pas explicitement.
6. **Rayon et soin** : formes et phases **provisoires**, faute de référence de
   Patry (risque 1 du cahier, toujours ouvert).

**Livré en plus du périmètre :**

1. **Rayon parable, atténué par la garde et soumis au délai de grâce**
   (`committed` → `ultimate` dans `CombatEngine` et `CombatEvasion`, écart 3 de
   [[30-integration]]). Conforme à la décision du lot et à l'ARCHITECTURE, mais
   c'est un **changement de règle de combat** : validation humaine obligatoire
   (AGENTS.md).
2. **`LightCombat.clip` raccourcit le trait au dernier tronçon chargé** au lieu
   de l'annuler (écart 1 de [[30-integration]]). Corrige un défaut ancien ;
   touche aussi l'ultime par `LightCombat.visible` dans un cas limite (extrémité
   en tronçon non chargé).
3. **`Destruction.spentMillis` et `Destruction.workMillis`** : mesures en
   lecture seule pour les GT ; `onLevelTick` sort plus tôt quand il n'y a rien
   à faire.
4. **`LightEffectEntity.spawn` renvoie l'entité** au lieu de `void`.
5. Un GT nouveau (`anNpcChargesThenFiresTheShaft`) et un isolement des tests
   d'attaque contre les tiers (correctifs) : 88 GT au lieu de 87.

## 3. Dette laissée

- **Instabilités de GameTests parallèles** ([[41-correctifs]] §3) : trois tests
  du lot (`flashDamageIgnoresTheDestructionRule`, `twoShaftsTheSameTickLoseNoCrater`,
  `anOpaqueWallStopsTheShaft`) ont échoué une fois chacun pendant la mise au
  point, plus plusieurs tests hors lot (`chronostasisfreezestarget`,
  `lichtandjuliusduelautonomously`, tests de posture et de parade). Même
  signature : sorts à longue portée et Julius libres d'un test voisin. Le remède
  (étendre l'isolement de `LightMagicTests.attack` à `LightDestructionTests` et
  aux tests `shaft(...)`) n'est pas fait. À traiter dans un prochain lot, et à
  ajouter à `docs/projet/KNOWN_ISSUES.md` à cette occasion.
- **Clip GeckoLib du soin interrompu** : il continue côté client (les perles,
  elles, disparaissent). Accepté par le développeur.
- **`scorch.png`** généré mais non utilisé.
- **Sons synthétiques** : à remplacer plus tard sous les mêmes noms.
- **6 des 12 `.ogg`** changent d'octets à chaque régénération Blender (sans
  effet en jeu, bruit dans git).
- **Références vidéo** du rayon (épisode 35) et du soin (épisode 34) toujours
  absentes de `references/combat/patry/`.
- **Pose de charge du rayon** : mains peut-être trop écartées autour de la
  sphère ([[20-animations]]).

## 4. Validation humaine requise

Personne n'a lancé de client pendant ce lot.

- [ ] **Client** : `./gradlew runClient`, chargement du mod et des cinq
  techniques ; installation du JAR dans un client Forge 47.4.29 propre.
- [ ] **Rendu** : silhouette de chaque technique à 10 et 20 blocs, de jour et
  de nuit (croix 丰, S d'or, couronne d'orbes et gouttes, colonne à deux mains,
  essaim de perles) ; dosage de l'additif ; étoile d'impact sur murs et
  plafonds ; gravats qui traversent le sol ; lames en première personne ;
  aucune caméra cinématique ni effet plein écran.
- [ ] **Animation** : clips de Patry en mouvement, fouettés en 1 tick, sphère
  entre les mains au tick 14 de la charge, contrôleur `actions` sur `movement`,
  cape, synchronisation clip / volumes / sons.
- [ ] **Destruction à l'œil** : trous des épées, entailles et cratère du fouet,
  cratères de l'éclair, tranchée et cratère du rayon, **sur pierre** ;
  poussière quand la règle est désactivée ; Anastasis en jeu.
- [ ] **Audio** : 12 sons jamais écoutés ; niveaux relatifs et synchronisation.
- [ ] **Performance** : images par seconde sur un rayon et sur deux lancers
  d'épées, `particleIntensity = 1`.
- [ ] **Multijoueur** : effets, sons et clips vus par un second client ;
  esquive et parade en réseau.
- [ ] **Règle de combat** : rayon désormais parable et atténué par la garde.
- [ ] **Équilibrage** : multi-coup réel (épées jusqu'à 48, éclair jusqu'à 40
  sur une cible, contre 9 et 13 avant) ; duel contre Julius.

## 5. Verdict

**Livrable sous réserve** : tous les critères automatisables sont tenus et la
passe de contrôle donne 88/88, mais rien n'a été vu, entendu ni joué en client,
et le lot change une règle de combat (rayon parable) qui demande une décision
humaine.
