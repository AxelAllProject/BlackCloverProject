# Intégration — yami-tenebres

## Environnement

- macOS (Darwin 24.6.0), zsh, Java 17 par la toolchain Gradle, Forge 47.4.29, Gradle par le wrapper.
- Worktree `/Users/axel/Desktop/worktrees/yami-tenebres`, branche `yami-tenebres` depuis `main`.
- Relance de l'étape 6 à la main, hors Auto Run : le run précédent s'était arrêté (code 143) après mon arrêt forcé des sessions.

## Compilation

Commande : `./gradlew compileJava --offline --console=plain`
Résultat : `BUILD SUCCESSFUL`, tâche `compileJava` à jour.

## GameTests

Commande : `./gradlew build renameJar runGameTestServer --offline --console=plain` (lancée une fois).
Bilan lu dans le journal `/tmp/yami-tenebres/gametests.log` : `All 95 required tests passed :)`, soit 95 tests déclarés par `@GameTest` dans `src/main/java/com/blackclover/mod/test` et 95 exécutés.
Parmi eux, `DarkMagicTests` (34 `@GameTest`, batchs `dark_spells`, `dark_clean`, `dark_rules`, `dark_terrain`). Le journal affiche les lignes `[Diag] … DarkTest`.
Le seul mot « failed » du journal est un avertissement `SysctlUtil` (`hw.cpufrequency`) sans lien avec le lot.
Le code de sortie `BUILD SUCCESSFUL` seul ne suffit pas : le bilan des 95 tests est la preuve retenue.

## Fichiers

**Modifiés** (`git status` du worktree) : `BlackClover.java`, `client/TimeClientEvents.java`, `client/render/{ClientRenderers, CombatAnimations, CombatPlayerModel, CombatRenderEvents, DashAfterimages, EpicFightMobilityRenderer, SwordPlayerAnimation}.java`, `combat/CombatEngine.java` (garde `DarkCombat.committed`), `item/{GrimoireItem, ModItems}.java`, `magic/{MagicAttributes, SpellCaster}.java`, `mobility/GroundDash.java` (garde `DarkCombat.committed`), `network/BCNetwork.java`, `registry/{ModEntities, ModParticles}.java`, `rpg/RpgCharacters.java`, `lang/{fr_fr,en_us}.json`, ressources `yami_sukehiro` (geo, animations, texture).

**Créés** : `magic/dark/` (`YamiMagic`, `DarkCombat`), `client/{ClientAppearance, DarkClientEvents, DarkCue, DarkFx, DarkPoses}.java`, `client/particle/DarkParticle.java`, `client/render/{DarkEffectRenderer, DarkPlayerAnimation, DarkShapes, YamiPlayerRenderer}.java`, `config/BCClientConfig.java`, `entity/{DarkEffectEntity, DarkVisual}.java`, `event/AppearanceEvents.java`, `network/{AppearancePacket, DarkFxPacket, KiSensePacket}.java`, `test/DarkMagicTests.java`, ressources `geo/animations/particles/textures` des trois modèles `dark_trail`, `dark_rift`, `dark_effect`, et `tools/make_dark_particles.py`.

## Points de contact et contrôles

- **Protocole** : `BCNetwork.PROTOCOL` passe à `"11"`. Client et serveur doivent être du même build.
- **Langues** : `fr_fr.json` et `en_us.json` contiennent chacun 3 clés `dark`. À vérifier qu'elles couvrent exactement les mêmes clés.
- **Sauvegardes** : `data/ManaData.java` n'est pas modifié. Aucune nouvelle clé NBT ajoutée. Les états de combat de Yami restent en mémoire.
- **PNJ et œuf** : aucun. `ModEntities` contient seulement l'entité visuelle `DarkEffectEntity` ; aucune entité `dark` de type PNJ n'a été trouvée.
- **Gardes de combat** : `CombatEngine` et `GroundDash` refusent l'action quand `DarkCombat.committed(player)` est vrai, comme pour la lumière.

## Ce qui n'est pas couvert ici

- Aucun test en client : le rendu, les animations, les effets et l'apparence vue par les autres joueurs n'ont pas été observés.
- Le réglage client de l'apparence (option A) et le paquet `AppearancePacket` ne sont couverts par aucun GameTest identifié dans cette passe.
- Les clés de langue ne sont pas comparées ligne à ligne, seulement comptées.
- Équilibrage des six compétences : non mesuré.
- Le défaut de sauvegarde (remise à zéro des états de combat) reste à confirmer, comme noté dans `demande.md`.

## Prochaine étape

Rôle QA (`.maestro/roles/07-qa.md`) : reprendre ce document et le cahier des charges, puis produire `40-qa.md`. Le bilan GameTests ci-dessus peut lui servir de preuve, mais la QA doit le relire elle-même.
