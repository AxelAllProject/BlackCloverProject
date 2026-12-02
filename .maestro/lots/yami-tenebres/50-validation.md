# Validation finale — yami-tenebres

## Tableau des critères

| Critère | État | Preuve |
|---|---|---|
| C01 compileJava | Tenu | `BUILD SUCCESSFUL` (avant et après correctifs) |
| C02 bilan GameTests, > 61 | Tenu | 95 requis, 95 réussis (`gametests2.log`, 21:41:02) |
| C03 tests et build non affaiblis | Tenu | 0 `@GameTest` retiré ; `build.gradle` et `gradle.properties` intacts |
| C04 bbmodel | Tenu | Seul `yami_sukehiro.bbmodel` modifié ; `yami_grimoire` intact |
| C05 registre, six sorts, une ultime | Tenu | `yamiKitIsRegistered` ; assertion d'ultime unique |
| C06 `RpgCharacters` | **Non vérifié** | Aucun test nommé ; à relire |
| C07 clés NBT | Tenu | `yamiSaveKeepsTheSameKeys` |
| C08 langues | Tenu | JSON valides, mêmes clés |
| C09 katana = épée | Tenu | Assertion `CombatStyle.SWORD.matches` ajoutée et passée (correctif 3) |
| C10 effets propres des six sorts | Tenu | `darkSlashPiercesTwoTargets`, `deathThrustWaitsForContactThenHitsAndPushes`, `kiPerceptionDodgesTwoHitsThenLetsTheThirdThrough`, `blackHolePullsThenImplodes`, `blackMoonAbsorbsArrowsAndDampensMagic`, `dimensionSlashCrossesWallsAndClosesTwice` |
| C11 coût et recharge | Tenu | `everySpellPaysItsCostAndStartsItsCooldown` |
| C12 refus sans dépense | Tenu | `refusedSpellsSpendNothing` |
| C13 anticipation avant contact | Partiel | Mesuré pour le corps à corps ; instant de contact de l'ultime non testé explicitement |
| C14 mur | Tenu | `aWallStopsTheDarkSlash`, `aWallStopsTheDeathThrust` |
| C15 gel TimeStop | Tenu | `aFrozenCasterDealsNoDarkDamage` |
| C16 destruction | Tenu | Six tests `*Terrain` ; règle `SPELL_DESTRUCTION` |
| C17 pas de Mana Reinforcement | Tenu | `darkSpellsDoNotTriggerManaReinforcement` |
| C18 états vidés | Tenu | Six tests de transitions |
| C19 `11-competences.md` | **Non vérifié** | Document non relu en QA |
| C20 protocole 11 et doc | Tenu | `PROTOCOL = "11"` ; `ARCHITECTURE.md` mis à jour (correctif 1) |
| C21 paquets aller-retour | Tenu | `darkPacketsRoundTrip` |
| C22 démarrage sans CONSTRUCT | Tenu | 0 occurrence dans le journal |
| C23 os du modèle | Tenu (décision PM) | 8 os d'origine présents ; ajouts `weapon`, `blade_base`, `blade_tip`, `katana_hilt`, acceptés par l'utilisateur et consignés dans le cahier |
| C24 clips GeckoLib et Player Animator | **Non vérifié** | Non relu |
| C25 contacts en ticks | **Non vérifié** | Non relu |
| C26 fichiers référencés | **Partiel** | Noms présents dans le code, existence fichier par fichier non contrôlée |
| C27 à C34 | **Non vérifié** | Aucune observation en client |

## Écarts entre périmètre annoncé et livré

- **Ajouts non prévus au texte initial** : os `blade_base` et `blade_tip` (C23, acceptés et consignés dans le cahier). Configuration client `config/BCClientConfig.java` et paquet `KiSensePacket` : relèvent de l'apparence et de la perception du ki, à confirmer par l'utilisateur.
- **Exclus, comme prévu** : PNJ Yami, œuf, combinaisons avec Nacht ou Ichika, ultime de Licht.

## Dette laissée

- Trois critères GameTest non prouvés directement : C06, C09 (corrigé depuis), C13 (instant de contact de l'ultime).
- Aucune vérification de `11-competences.md` ni des clips, en dehors du contrôle de présence.
- Le défaut de sauvegarde (remise à zéro des états de combat) n'a pas été confirmé par toi.

## Validation humaine requise

- C27 à C34 : création et grimoire, sélection et lancement des six sorts au HUD, rendu en troisième personne, second client, réglage d'apparence coupé et première personne, effets jour et nuit, montures, élytre, images par seconde.
- Équilibrage des six sorts : non mesuré.
- Lecture de `11-competences.md`, des clips et de C06.

## Verdict

**Livrable sous réserve.** La compilation et les 95 GameTests passent, les critères prouvés par des tests sont tenus, et les deux non-conformités relevées par QA (C20, C09) sont corrigées et revérifiées. Conditions avant de considérer le lot livré : lecture des critères non vérifiés (C06, C19, C24, C25), et validation en client des critères C27 à C34. La question des os supplémentaires (C23) est close. Aucun commit ni publication.
