# Architecture actuelle

Ce document décrit l'existant. Les évolutions non réalisées sont dans `ROADMAP.md`.

## Initialisation et registres

`BlackClover` initialise `MagicAttributes`, `BCGameRules`, les registres Forge, la configuration commune, la capability et le réseau. `ModItems`, `ModEntities`, `ModParticles` et `ModEffects` regroupent les enregistrements.

`MagicAttributes` est un catalogue Java d'attributs, distinct des registres Forge. Il contient actuellement `TimeMagic`, identifié par `blackclover:time`.

## Lancement des sorts

```text
ClientEvents / BCKeys
  → CastSpellPacket ou CycleSpellPacket
  → SpellCaster ou ManaData.cycle
  → Spell.cast / chargeTick
  → effets serveur, entités visuelles, sons et particules
```

`SpellCaster` vérifie le grimoire, les ressources et la recharge. Le coût et la recharge sont appliqués si `cast` réussit. Une dépense validée marque l’entraînement en mana. La charge maintenue et son relâchement utilisent un état temporaire dans `ManaData`.

`Spell` est le contrat à enrichir pour les futures compétences ; ne pas introduire un système `Ability` concurrent. `SpellUtil` fournit la visée, les dégâts magiques et des outils visuels.

## Données et synchronisation

`ManaCapability` attache `ManaData` aux joueurs. Le NBT conserve `Attribute`, `Mana`, `Level`, `Xp`, `Selected` et `StoredTime`. Le sous-tag `Rpg` complète ces clés avec l’identité, les statistiques, les exploits, le rang et la réputation. Les recharges et le blocage de régénération ne sont pas sérialisés.

`CommonEvents` gère attachement, clone, connexion, tick et renforcement de mêlée. `SyncManaPacket` fournit un snapshot à `ClientManaData`, utilisé par `ManaHud`. Le client avance localement les compteurs entre synchronisations ; il ne décide pas du lancement.

`BCNetwork` utilise le protocole `5`. `SyncRpgPacket` publie la progression calculée par le serveur et `RpgActionPacket` transporte la création et l’investissement d’un point. Les paquets de combat existants restent en place.

## Combat de mêlée

`CombatEngine` pilote le combo des deux styles de `CombatStyle`. Il mémorise un prochain clic, applique une courte impulsion si une cible est à portée, puis vérifie au moment de l’impact la distance, l’angle, les obstacles et les règles PvP. Les dégâts passent par `PLAYER_ATTACK` pour conserver Mana Reinforcement et les défenses existantes. La fenêtre d’invulnérabilité est réduite uniquement lorsque le dernier dégât de cette cible provient de la même chaîne. Les styles sont indépendants de `MagicAttribute` et le choix est sauvegardé dans les données persistantes du joueur. Les PNJ alimentent le même moteur depuis leur IA de mêlée.

Les cinq coups de chaque style durent 32 ticks au total avec des clics mis en mémoire. Les valeurs par coup et les noms des animations sont dans `CombatStyle`. La section `[combat]` de `config/blackclover-common.toml` ajuste les multiplicateurs de dégâts, de vitesse, de portée et de projection, le décalage de l’impact, les particules et la pause visuelle. La secousse utilise `[effects] screenShake` et `shakeIntensity`. La magie garde son entrée `R`. Un sort en charge reprend la main sur la pose de mêlée.

Le rig commun est dans [humanoid_combat.bbmodel](../blockbench/humanoid_combat.bbmodel). Dans Blockbench, sélectionner les dix clips en mode Animation puis exporter au format Bedrock vers `src/main/resources/assets/blackclover/animations/humanoid_combat.animation.json`. `CombatAnimations` échantillonne les positions numériques de `root` et les rotations de `body`, `head`, `arm_right`, `arm_left`, `leg_right` et `leg_left`. Garder ces noms et placer le contact au milieu de chaque clip. Le rendu applique les poses sur le modèle de joueur Forge en troisième personne et utilise des transformations adaptées à la caméra en première personne. Le mannequin et l’épée de prévisualisation appartiennent à la source Blockbench. Minecraft affiche le skin et l’épée équipés.

Pour retoucher un seul style, exporter ses clips dans un fichier temporaire et remplacer les entrées du même nom dans le JSON de jeu. Dans les clips de poings, la dernière pose d’un coup rejoint la première du suivant. L’interpolation conserve la vitesse entre les poses intermédiaires, puis ralentit aux changements de direction. La vue subjective reprend aussi les déplacements du centre de gravité et du torse.

Les clips d’épée partagent cette interpolation et relient eux aussi les poses de sortie et d’entrée. L’os `weapon` tourne la lame autour du poignet. Le rendu combine la rotation du torse, du bras et du poignet sur l’épée équipée, dans les deux vues. Pour garder une taille lisible, vérifier la préparation, le contact et la sortie avec le mannequin de profil dans Blockbench.

## Julius et magie temporelle

`TimeMagic` assemble les quatorze sorts et entretient les postures. `TimeState` conserve en mémoire historique de vie, zones et délais. `TimeStop` gère le gel, sa libération et sa synchronisation. `TimeEvents` traite défenses, impacts, résurrection et tâches différées. `BlockHistory` mémorise les blocs affectés par les explosions.

`JuliusBossEntity` hérite de `RpgNpcEntity` et conserve son IA temporelle. Ses attaques explosives passent par `SpellCaster.castNpc` et `TimeOffense`. `TimeCrater` applique la destruction à l’impact dans la limite de son budget et enregistre les blocs retirés dans `BlockHistory`. Voir [l’arsenal de Julius](JULIUS_OFFENSIF.md).

## Client et ressources

`ManaHud` reste l’overlay de mana. `RpgCreationScreen` présente la création initiale et `RpgScreen` affiche l’identité, la progression et la réputation via la touche `J`.

`TimeClientEvents` enregistre les rendus et particules et applique une teinte froide, un flash, une secousse et un zoom. `TimeEffectEntity` synchronise ses paramètres avec `SynchedEntityData` ; `TimeEffectRenderer` combine GeckoLib et formes procédurales. `BCGeoModel` résout les fichiers de géométrie, texture et animation.

Les exports sont dans `src/main/resources/assets/blackclover/{geo,animations,textures,particles,lang}`. Les sources sont dans `blockbench/`. Les sphères utilisent des maillages lisses et des textures exportées depuis Blockbench. Le dôme actuel d’Anastasis combine des anneaux au sol et des arcs procéduraux.

## RPG et PNJ

`RpgProfile` est sérialisé dans la capability existante et repris par son cycle de copie. Le niveau et l’XP restent dans `ManaData`. `RpgEvents` distingue dégâts appliqués, entraînement, victoires et progrès Minecraft. `RpgStats` combine les plafonds de la config, la race, le rang et les points du joueur ou du PNJ. La promotion et le versement passent par `RpgProgression`.

`RpgNpcDefinition` regroupe les profils et les règles d’apparition. `RpgDiplomacy` combine la relation bilatérale entre royaumes, la réputation individuelle et les réactions à l’agression. `RpgNpcSpawns` vérifie les emplacements près des joueurs et enregistre les réservations d’apparition unique dans les données persistantes du monde. Les animations 3D de Julius restent pilotées par GeckoLib. Les PNJ génériques réutilisent le rig et les poses de mêlée du joueur. Voir le [guide RPG](RPG.md).

## Ajouter du contenu à partir d’un exemple

Le [modèle de personnage](../examples/character/README.md) fournit des fichiers Java et des ressources à copier dans les dossiers existants. La magie d’un joueur se branche à `MagicAttributes`. Un PNJ utilise `ModEntities`, ses attributs Forge et un renderer enregistré par une classe côté client. Son œuf est un objet enregistré par `item/ModItems`. Pour partager les combos, la progression et la diplomatie du RPG, dérive le PNJ de `RpgNpcEntity`.

## Compatibilité à préserver

- Entités : `blackclover:time_effect`, `blackclover:floating_grimoire`, `blackclover:julius_novachrono`.
- Objets : `blackclover:grimoire`, `blackclover:julius_novachrono_spawn_egg`.
- Capability : `blackclover:mana` ; attribut : `blackclover:time`.
- Effet : `blackclover:aging` ; particules : `time_spark`, `time_streak`, `age_dust` dans le namespace `blackclover`.
- Conserver les identifiants de sorts et leur ordre ; `Selected` est actuellement un index.
- Ne pas réordonner `TimeEffectEntity.Kind` sans adapter le protocole : sa valeur ordinale est synchronisée.
