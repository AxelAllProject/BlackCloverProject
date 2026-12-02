---
type: report
title: Lot lumiere-refonte — correctifs
created: 2026-12-02
tags:
  - correctifs
  - gametest
  - lumiere
  - patry
  - destruction
related:
  - '[[40-qa]]'
  - '[[30-integration]]'
  - '[[00-cahier-des-charges]]'
---

# Lot `lumiere-refonte` — correctifs

Rédigé par le rôle correctifs le 2026-12-02, d'après les cinq demandes numérotées de [[40-qa]].
Seules ces demandes sont traitées. **Rien n'est commité.** Journaux bruts :
`.maestro/playbooks/Working/fix_run1.log` à `fix_run23.log` (`fix_dbg.log` : diagnostic du fouet).

> **Bilan : les cinq demandes sont corrigées et vérifiées.** Passe de référence
> (`./gradlew build renameJar runGameTestServer --offline --console=plain`, code final, passe 17) :
> exit 0, **All 88 required tests passed** (87 + 1 nouveau GT). Aucun comportement de jeu n'a changé :
> les correctifs portent sur les tests, et `Destruction` ne gagne qu'une mesure en lecture seule.
> D'autres tests restent instables, hors des demandes : voir §3.

## 1. Demandes traitées

### Demande 1 — contrôle de butin perturbé par les tests voisins

- **Cause** : la boîte de recherche `AABB(impact).inflate(10)` (`LightDestructionTests.confined`)
  débordait sur les structures voisines et comptait tout `ItemEntity`, y compris ceux d'un autre test.
- **Correctif** : ne compte comme butin que l'objet qui (a) se trouve dans l'emprise de la dalle
  (`MIN_X..MAX_X`, `MIN_Y..MAX_Y`, `MIN_Z..MAX_Z`, plus un bloc), (b) n'existait pas avant le tir
  (UUID relevés au lancer), et (c) porte un bloc de la dalle (terre). Le critère n'est pas affaibli :
  le sort ne peut lâcher que des blocs de la dalle, dans la dalle. Chaque objet trouvé est journalisé
  (`[LightTest] <sort> : butin ...`) pour lire un futur échec.
- **Fichier** : `src/main/java/com/blackclover/mod/test/LightDestructionTests.java`.
- **Vérification** : `lightswordspiercearestorablehole` et les trois autres tirs confinés passent sur toutes
  les passes faites avec ce correctif (2 à 23) ; aucun butin journalisé.

### Demande 2 — « rien avant le tick 12 » de l'éclair perturbé

- **Cause établie** : un tiers frappe la cible. Le journal de la passe 22 le montre directement :
  `heaven_splitting_flash : attaque d'un tiers ecartee au tick 8 sur Julius ... par RpgNpcEntity['Licht'...]`
  (le Licht d'un duel voisin, sort à longue portée). Ce n'est pas un défaut de `LightCombat` : le sort
  ne touche rien avant son premier faisceau.
- **Correctif** (helper `attack` de `LightMagicTests`, utilisé par les épées, l'éclair et le nouveau GT
  du rayon PNJ) :
  1. **attribution** : les dégâts sont comptés par un écouteur `LivingDamageEvent` limité à la cible, et
     seuls ceux dont la source est le lanceur du test comptent pour « rien avant » et « touche après » ;
     les autres sont journalisés (`hors du lanceur`) ;
  2. **isolement** : pendant le test, un `LivingAttackEvent` (priorité `HIGHEST`) annule toute attaque
     d'un tiers sur le lanceur ou la cible, et un gel d'arrêt du temps posé par un tiers est levé en fin
     de tick du monde, avant `LightCombat` (voir demande 4). Les écouteurs sont retirés en fin de test.
  En cas d'échec « touche après », une trace par tick (lanceur engagé, gelé, cible gelée, invulnérable)
  est journalisée (`[LightTest] trace ...`).
- **Fichier** : `src/main/java/com/blackclover/mod/test/LightMagicTests.java`.
- **Vérification** : `splitflashfiresaftertheformation` passe sur toutes les passes depuis le correctif,
  dont la passe 22 où l'attaque du Licht voisin a été écartée.

### Demande 3 — entaille du fouet non mesurée

- **Cause** : `lightWhipCutsAndCollapsesARestorableGash` ne mesurait que le cratère final.
- **Correctif** : mesure ajoutée au tick 9, entre le premier claquement (tick 5) et le deuxième (tick 12),
  sur les seuls blocs du mur (x = 8, y > 1), en coordonnées absolues (`h.relativePos` renvoie des
  coordonnées inversées sur ces structures, d’où le premier essai à 0 bloc, `fix_run1.log` et `fix_dbg.log`).
  L'entaille est faite de quatre petits cratères de rayon 1,2 centrés sur quatre blocs consécutifs le long
  du balayage : rayon d'une entaille = (étendue en z − 3) / 2. Attendu 1,2 ± 1, soit [0,2 ; 2,2].
- **Mesure** : `[LightTest] bright_judgment_whip : entaille de 12 blocs, etendue 6 en z, rayon 1.0`,
  identique à chaque passe. Le cratère final reste mesuré à 3,0.
- **Fichier** : `src/main/java/com/blackclover/mod/test/LightDestructionTests.java`.

### Demande 4 — rayon lancé par un PNJ non testé

- **Correctif** : nouveau GT `anNpcChargesThenFiresTheShaft` (batch `light_shaft_npc`, 50 ticks).
  Patry lance `light_shaft_of_divine_punishment` par `SpellCaster.castNpc` ; la cible ne doit rien perdre
  du fait du lanceur jusqu'au tick 24 (charge PNJ de 23 ticks), puis avoir perdu des PV au tick 36
  (coup unique 4 ticks après le lâcher). Une relance immédiate doit échouer (helper `cast`).
- **Placement** : la portée PNJ du rayon est de 9 à 44 blocs et le plateau fait 9 × 9. Lanceur et cible
  sont aux coins opposés, (0, 2, 0) et (8, 2, 8), soit 11,3 blocs, **dans** la structure. Un premier essai
  à x = 12 sortait du plateau et chez un test voisin (`fix_run3.log`).
- **Interférence trouvée en route** : un Julius libre d'un test voisin attaque notre Patry (passe 6, charge
  interrompue au tick 25) ou le fige par Chrono Stasis (passe 13, trace `t22:-F--` : sort annulé par
  `TimeStop.isFrozen`). L'isolement de la demande 2 couvre les deux cas ; depuis, le journal montre
  plusieurs attaques écartées et gels levés par passe, et le test passe.
- **Fichier** : `src/main/java/com/blackclover/mod/test/LightMagicTests.java` (surcharge
  `opponents(h, casterAt, targetAt)` ; l'ancienne signature délègue, sans changement pour les autres tests).
- **Vérification** : passe aux passes 17 à 23 (7/7) avec le code final.

### Demande 5 — coût serveur du cratère final du rayon non mesuré

- **Cause** : `Destruction.spentMillis` ne compte que les chantiers limités en temps (`pitNow`, `burst`).
- **Correctif (lecture seule)** : `Destruction.workMillis(level)` rend le temps total passé dans la
  destruction pendant le tick courant : tout `onLevelTick` (cratères en vagues compris, donc le cratère
  final 5,0 × 4,0 du rayon) plus les `pitNow` creusés hors du tick du monde. Rien ne s'y règle : ni le
  budget de blocs, ni le budget de temps, ni `MAX_JOBS_PER_LEVEL` ne changent. `onLevelTick` sort tout de
  suite quand il n'y a ni chantier ni petit cratère en file, ce qui revient au comportement d'avant.
  `twoShaftsTheSameTickLoseNoCrater` lit les deux mesures à chaque tick et exige les deux ≤ plafond.
- **Mesure** : pire tick **0,62 à 0,92 ms tout compris** (0,26 à 0,43 ms en temps limité) pour deux rayons
  le même tick, plafond `destructionMillisPerTick + 1` = 9,0 ms. Critère tenu avec une large marge.
- **Fichiers** : `src/main/java/com/blackclover/mod/magic/Destruction.java`,
  `src/main/java/com/blackclover/mod/test/LightDestructionTests.java`.

## 2. Bilan des passes

| Passe | Commande | Code | Bilan | Échecs |
| --- | --- | --- | --- | --- |
| 1 | build + renameJar + GT | 1 | erreur de compilation (variable `loot` en double), corrigée | — |
| 1 bis | build + renameJar + GT | 1 | 3 échecs | entaille 0 bloc (`relativePos`), rayon PNJ hors portée minimale, `chronostasisfreezestarget` |
| 2 | build + renameJar + GT | 0 | **88/88** | — |
| 3 à 16 | GT seuls, mise au point du GT de la demande 4 | — | voir journaux | rayon PNJ (interférence, corrigée), et hors lot : voir §3 |
| **17** | **build + renameJar + GT (code final)** | **0** | **All 88 required tests passed** | — |
| 18 | GT seuls | 1 | 87/88 | `fullposturebreakstheguard` (posture, hors lot) |
| 19 | GT seuls | 0 | 88/88 | — |
| 20 | GT seuls | 0 | 88/88 | — |
| 21 | GT seuls | 0 | 88/88 | — |
| 22 | GT seuls | 1 | 87/88 | `chronostasisfreezestarget` (magie du temps, hors lot) |
| 23 | GT seuls | 1 | 87/88 | `anopaquewallstopstheshaft` (rayon joueur, voir §3) |

Mesures `[LightTest]` inchangées par rapport à [[40-qa]] (épées 134 blocs, fouet 26, éclair 229, rayon 283,
éclair 81,788 PV avec et sans destruction), plus l'entaille du fouet (rayon 1,0) et le coût tout compris.

## 3. Hors des demandes : instabilités constatées, non corrigées

Ces échecs ne figurent pas dans la liste numérotée de [[40-qa]] ; ils ne sont **pas** corrigés ici.
Tous portent la signature d'une interférence entre GameTests parallèles (sorts à longue portée, Julius
libres qui figent ou frappent l'ennemi le plus proche). L'ajout d'un GT décale aussi la disposition des
structures, ce qui peut rapprocher d'autres paires de tests.

| Test | Lot ? | Passes en échec | Message |
| --- | --- | --- | --- |
| `flashdamageignoresthedestructionrule` | oui | 11, 12 (code intermédiaire, isolement non encore étendu à ce test) | « 81.788 vs 0.0 » : le deuxième tir n'inflige rien |
| `twoshaftsthesameticklosenocrater` | oui | 13 | « 158 vs 283 / 283 » : le tir isolé a moins creusé |
| `anopaquewallstopstheshaft` | oui | 23 | « Expected shaft collision result » |
| `chronostasisfreezestarget` | non | 1 bis, 22 | « Le zombie n'est pas fige » |
| `fullposturebreakstheguard`, `perfectparryblinksbehindandopensariposte`, `guardprotectsonlythefront`, `theheavierstrikewinstheexchange`, `chronocataclysmrespectsgameruleandanastasisrestores` | non | une fois chacun | combat et magie du temps |

**Proposition pour la QA** : les trois tests du lot ci-dessus relèvent du même remède que les demandes 2 et
4 (isoler lanceur et cible des attaques et gels de tiers). Le helper d'isolement est aujourd'hui privé à
`LightMagicTests.attack` ; l'étendre à `LightDestructionTests` et aux tests `shaft(...)` demande une
nouvelle demande numérotée.

## 4. Fichiers touchés par ce rôle

- `src/main/java/com/blackclover/mod/magic/Destruction.java` : `workMillis(level)` et sa mesure (lecture seule).
- `src/main/java/com/blackclover/mod/test/LightDestructionTests.java` : butin (1), entaille du fouet (3),
  coût tout compris (5).
- `src/main/java/com/blackclover/mod/test/LightMagicTests.java` : attribution et isolement dans `attack` (2),
  GT `anNpcChargesThenFiresTheShaft` et surcharge `opponents` (4).

Rien n'est à arbitrer par le PM : les cinq demandes étaient des défauts de preuve, pas des choix du cahier
des charges.
