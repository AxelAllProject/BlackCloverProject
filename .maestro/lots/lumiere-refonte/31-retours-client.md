# Retours en client du 2026-12-02 : rendu, échelle et destruction

Session interactive, hors playbook, après l'essai en client de l'utilisateur. Rien n'est commité.

## 1. Les volumes Blender ne s'affichaient pas

- **Constat** : en client, la forme et les particules des cinq techniques étaient les mêmes qu'avant le lot.
- **Cause** : `LightTechniqueFx.load()` n'était jamais appelé. Forge abonne bien `LightTechniqueFx$Loader` au bus MOD
  (`debug.log` : « Auto-subscribing ... LightTechniqueFx$Loader to MOD »), mais son `RegisterClientReloadListenersEvent`
  n'arrive jamais à `reload()`, et aucune erreur n'est journalisée. Les neuf maillages restaient `null`, `loaded()`
  restait faux, et l'ancien rendu GeckoLib et les anciennes particules restaient en place. Je n'ai pas trouvé pourquoi l'événement
  n'est pas reçu.
- **Correctif** : `loaded()` charge les maillages au premier usage depuis `Minecraft.getInstance().getResourceManager()`
  (drapeau `attempted`, un seul essai). Le listener reste en place pour F3+T.
- **Preuve** : journal client avec diagnostic temporaire (depuis retiré) : `load()` appelé une fois, 393 paquets sur 393
  en `loaded=true`, et `drawsMesh` vrai pour SWORD, WHIP, FLASH et SHAFT. L'utilisateur confirme que le rendu s'affiche.
- **À surveiller** : `FlashStepFx`, `JudgmentRenderer` et `JudgmentPlayerAnimation` chargent leurs ressources par le même
  type d'événement. Non vérifié, hors lot.

## 2. Échelle Black Clover (demande de l'utilisateur)

« Le fouet : plus long dans le temps, plus grand rayon d'attaque. Les épées : beaucoup plus de faisceaux, comme dans l'animé.
Abuser de la destruction, à l'échelle de Black Clover. »

| Technique | Avant | Après |
|---|---|---|
| Épées | 8 lames, une tous les 2 ticks (10 à 24), trou 1,8 × 1,6 par lame | **24 lames** en 3 rangs (rayons 1,6 / 2,7 / 3,8), armées en 4 vagues, **2 par tick** (10 à 21) ; trou 2,4 × 2,2 et perforation 1,8 à 3 blocs ; **cratère 5,0 × 3,5** au premier impact au tick 23 |
| Fouet | 3 claquements (5, 12, 19), 28 ticks, 15 blocs, largeur touchée 0,43 | **6 claquements** (5, 11, 17, 23, 29, 36), **48 ticks**, **24 blocs**, largeur touchée **1,6** de part et d'autre, entaille de 5 cratères de rayon 2, **cratère final 7,0 × 4,5** |
| Éclair | faisceaux de demi-largeur 0,5, cratères 2,6 × 2,0 | demi-largeur **0,8**, cratères **4,5 × 3,5** |
| Rayon | demi-largeur 1,3, tranchée de rayon 2,8, cratère 5,0 × 4,0 | demi-largeur **2,2** (colonne affichée × 1,69), tranchée de rayon **4,0**, **cratère 9,0 × 6,0** |
| Soin | — | inchangé |

- **Dégâts** : le plafond par cible du cahier des charges est conservé (8 coups d'épée et 3 claquements de fouet au plus).
  Les lames et les claquements se partagent ce plafond (`LightCombat.hitDamage`). Les dégâts maximaux ne bougent donc pas ; seuls le
  nombre de coups, la zone touchée et la destruction augmentent.
- **Fouet** : recharge 46 → **60** (le sort dure 48 ticks et ne doit pas chevaucher sa recharge), portée PNJ 15 → **22**.
- **Animation PNJ** : `tools/anim/light_technique_poses.py` est recalé sur les nouvelles frises (épées 30 ticks, fouet
  48 ticks avec 5 fouettes alternées et un coup d'en haut). `patry.animation.json` et `blockbench/patry.bbmodel` ont été régénérés et
  vérifiés par le script.
- **Budget serveur** : pire tick mesuré par le test des deux rayons simultanés à 1,9 ms tout compris (plafond 9 ms).

## 3. Tests

`./gradlew build renameJar runGameTestServer --offline --console=plain` : **All 88 required tests passed**, deux fois
de suite.

Tests adaptés aux nouvelles valeurs, mesures relevées dans les journaux `[LightTest]` :

- `lightSwordsStayUnderTheirDamageCap` (anciennement `lightSwordsHitAtMostEightTimes`) : 12 ticks de coups, 48 PV au plus.
- `whipReachesTwentyBlocksNotTwentyEight` (anciennement `whipReachesFourteenBlocksNotSeventeen`) : cibles à 20 et 28 blocs.
- Destruction confinée : épées 4,0 (attendu 4 à 6), fouet 6,0 (5 à 8) avec une entaille de 2,0, éclair 4,0 (3,5 à 5,5),
  rayon 8,0 (7 à 10) avec une tranchée de 5,0 (3 à 6 ; le cratère final déborde dans la zone mesurée).
- `twoShaftsTheSameTickLoseNoCrater` : couloirs écartés et symétriques (z = -2,5 et 14,5), parce que les cratères de rayon 8
  se chevauchaient avec l'ancien espacement de 11 blocs. Mesure : 729, 729 et 729 blocs.
- Fouet, destruction désactivée : le contrôle cherche désormais les blocs retirés (devenus air) et non tout changement.
  Pendant les 126 ticks du test, un GameTest voisin posait un bloc de pierre dans la zone, et la destruction ne pose jamais de bloc.

## 4. Reste à juger à l'œil

Lisibilité des 24 lames et des deux rangs extérieurs (ils naissent jusqu'à 3,8 blocs du lanceur et peuvent être masqués
par le décor : la lame part alors de la main) ; ampleur du fouet en S sur 24 blocs ; taille des cratères en jeu ; images par
seconde avec 24 lames ; volume sonore de la rafale ; équilibrage en duel et en multijoueur.

## 5. Rafale tenue des épées (accroupi + R)

Demande : une compétence déclenchée en s'accroupissant ; maintenir la touche de la compétence une envoie l'attaque
jusqu'au relâchement, cinq secondes au plus.

- **Déclenchement** : `SpellCaster.onCastPressed` lance un sort `holdable()` quand `player.isShiftKeyDown()` (bit 1 des
  drapeaux partagés, déjà lu par `CombatEngine`). Seule la compétence une (`LightMagic.Technique.SWORDS`) est concernée.
- **Effet** : `LightCombat.beginHold` crée un `Cast` avec `barrage = true`. `barrage()` arme les lames comme `swords()`,
  puis tire deux lames par tick en boucle sur les 24, tant que `held` reste vrai et jusqu'à `BARRAGE_MAX_TICKS` (100 = 5 s).
- **Relâchement** : `SpellCaster.onCastReleased` appelle `LightCombat.endHold` quel que soit le sort sélectionné ; la rafale
  s'arrête au tick suivant.
- **Coût** : mana, temps stocké et recharge payés une fois au départ, par `SpellCaster.pay` (extrait de `execute`).
- **Dégâts** : par lame `damage / 2`, plafond par cible `BARRAGE_DAMAGE_HITS` = 12 coups, soit 72 PV x puissance.
  Une cible qui a atteint ce plafond ne reçoit plus rien de la rafale, mais les lames continuent de percer le décor.
- **Test** : `LightDestructionTests.sneakingHoldKeepsTheSwordsGoingUntilRelease` (accroupi via le bit de drapeau, rafale
  encore active au tick 40, arrêtée au tick 53 après relâchement). Résultat : 89 GameTests passés.
- **À trancher par le designer** : le sens exact (variante de la compétence une, ou compétence distincte dans le grimoire),
  le coût (une fois ou par volée), le plafond de dégâts, et le tir continu sans cible.
