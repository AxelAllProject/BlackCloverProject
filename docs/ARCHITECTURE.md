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

`BCNetwork` utilise le protocole `7` dans cette branche. Le paquet de dash transporte deux axes entiers entre -1 et 1. `SyncRpgPacket` publie la progression calculée par le serveur et `RpgActionPacket` transporte la création et l’investissement d’un point. Les paquets de combat existants restent en place.

## Combat de mêlée

`CombatEngine` pilote le combo des deux styles de `CombatStyle`. Il mémorise un prochain clic, applique une courte impulsion si une cible est à portée, puis vérifie au moment de l’impact la distance, l’angle, les obstacles et les règles PvP. Les dégâts passent par `PLAYER_ATTACK` pour conserver Mana Reinforcement et les défenses existantes. La fenêtre d’invulnérabilité est réduite uniquement lorsque le dernier dégât de cette cible provient de la même chaîne. Les styles sont indépendants de `MagicAttribute` et le choix est sauvegardé dans les données persistantes du joueur. Les PNJ alimentent le même moteur depuis leur IA de mêlée.

Les cinq coups de chaque style durent 32 ticks au total avec des clics mis en mémoire. Les valeurs par coup et les noms des animations sont dans `CombatStyle`. La section `[combat]` de `config/blackclover-common.toml` ajuste les multiplicateurs de dégâts, de vitesse, de portée et de projection, le décalage de l’impact, les particules et la pause visuelle. La secousse utilise `[effects] screenShake` et `shakeIntensity`. La magie garde son entrée `R`. Un sort en charge reprend la main sur la pose de mêlée.

Le rig Blockbench est dans [humanoid_combat.bbmodel](../blockbench/humanoid_combat.bbmodel). Exporter les clips au format Bedrock vers `src/main/resources/assets/blackclover/animations/humanoid_combat.animation.json`, avec le contact au milieu de chaque clip. Cet export contient les cinq clips d’épée et les cinq anciens clips de poings. Pour l’épée, `SwordPlayerAnimation` fournit une couche Player Animator pilotée par `CombatClient`. Les PNJ et la première personne utilisent les mêmes clips avec leurs adaptations de rendu.

La source Blender des poings est [fists.blend](../blockbench/blender/fists.blend). Le combo occupe les images 0 à 192 à 120 i/s. Dans Blender, éditer l’action du **Combat Rig** et conserver les marqueurs de début, d’impact et de fin. Les deux caméras permettent de vérifier les transferts d’appui. Les clés des jambes contiennent déjà les corrections d’appui calculées pour les membres rigides de Minecraft. Le mannequin sert à la prévisualisation. En jeu, chacun conserve son skin.

Depuis la racine du dépôt, lancer l’export avec Blender 5.3 et le [script d’export](../tools/export_blender_fists.py).

```sh
blender -b blockbench/blender/fists.blend --python-exit-code 1 --python tools/export_blender_fists.py
```

`CombatAnimations` charge `fists_blender.animation.json` par-dessus les clips de poings de Blockbench. Le script résout la hiérarchie Blender en rotations et décalages dans l’espace du modèle Minecraft, puis les échantillonne à 120 Hz. Le marqueur d’impact de chaque clip s’aligne sur l’instant transmis par le serveur, y compris avec les multiplicateurs de vitesse. Pour comparer avec l’ancienne version, retirer temporairement l’export Blender du chemin des ressources et recharger le client.

La source de l’aperçu d’épée est [sword.blend](../blockbench/blender/sword.blend). Dans Blender, les contrôleurs de main et de lame sont éditables pendant la lecture du combo. Les marqueurs correspondent aux cinq contacts du moteur. Les caméras **Face**, **Profil** et **Trois-quarts** cadrent le même enchaînement. Pour régénérer la ressource d’aperçu, exécuter depuis la racine du projet.

```sh
blender -b blockbench/blender/sword.blend --python-exit-code 1 --python tools/export_blender_sword.py
```

Le script écrit `blockbench/blender/sword_preview.animation.json`. Les poses des membres sont échantillonnées dans l’espace du modèle. Le poignet reste relatif au bras, puisque le rendu de l’équipement applique déjà la pose de l’épaule. Cette ressource est hors du dossier actif de Forge pendant la validation visuelle.

Pour retoucher un seul style, exporter ses clips dans un fichier temporaire et remplacer les entrées du même nom dans le JSON de jeu. Dans les clips de poings, la dernière pose d’un coup rejoint la première du suivant. L’interpolation conserve la vitesse entre les poses intermédiaires, puis ralentit aux changements de direction. La vue subjective reprend aussi les déplacements du centre de gravité et du torse.

Les dix clips utilisent une préparation plus retenue puis une accélération au contact. La récupération ramène plus tôt vers la pose suivante. Le contact reste au milieu de la source et le moteur serveur garde ses timings. La pause visuelle commence à la réception du contact confirmé en conservant la progression déjà affichée, puis rattrape la fin du clip. Cela évite un retour de pose quand le paquet arrive après l’impact. Les entrées et sorties de pose utilisent une transition adoucie.

Les cinq tailles de style katana enchaînent une sortie de garde basse, un revers descendant, une remontée vers la garde haute, un balayage latéral et une coupe verticale. La garde de fin de chaque clip sert de première pose au suivant. Les jambes gardent un léger écart et la racine reste fixe pendant la pose. Les contacts sont exportés avec une grille de 120 images par seconde pour éviter le décalage introduit par l’arrondi à 24 images. Le torse et les épaules portent le mouvement. L’os `weapon` tourne la lame autour du poignet. Le rendu combine la rotation du torse, du bras et du poignet sur l’épée équipée, dans les deux vues. Pour garder une taille lisible, vérifier la préparation, le contact et la sortie avec le mannequin de profil dans Blockbench.

Player Animator Forge `1.0.2-rc1+1.20` est requis côté client. La couche d’épée utilise l’API `IAnimation` et lit les clips communs au travers de `CombatAnimations`. Elle compose le torse et les épaules, garde la visée de tête et interpole les poses avec des quaternions. Le modèle joueur conserve le point d’attache du poignet pour l’objet tenu. Les entrées, dégâts et confirmations réseau passent toujours par le moteur de combat existant.

## Dashs au sol et Epic Fight

La branche expérimentale charge Epic Fight Forge `20.14.17` côté client et serveur. Le mode de combat Epic Fight, son verrouillage de cible et sa caméra libre sont neutralisés via leurs événements. Les deux styles, le minage, les entrées de magie, le RPG et les renderers des PNJ Black Clover gardent leurs points d’entrée. Le chargement du mod tiers active aussi ses intégrations aux entités vanilla. Une installation limitée au moteur d’animation sur l’ensemble du jeu reste à évaluer.

La touche **H**, réassignable dans les contrôles Minecraft, lit les touches de déplacement configurées. En l’absence de direction, le dash part vers l’avant. Le serveur calcule la direction d’après l’orientation du joueur. Une diagonale suit les deux axes et joue le clip latéral correspondant.

Le déplacement accélère puis freine en dix ticks. Le serveur limite chaque étape contre les obstacles en balayant la boîte de collision du joueur. `[mobility].dashDistance` fixe la distance de référence vers l’avant à 6,4 blocs, avant le bonus RPG d’agilité. Les latéraux utilisent 92 % de cette distance et le recul 83 %. `dashSpeed` plafonne la vitesse par tick et `dashCooldownTicks` fixe la recharge. Le gel temporel, la charge magique et les états hors sol interrompent le dash. Epic Fight joue uniquement la pose pendant le déplacement. En première personne, les mains Minecraft restent sur leur parcours habituel.

Le dash peut s’insérer entre deux étapes des combos aux poings et à l’épée. Une pression pendant un coup est mise en attente jusqu’à la fin de ce coup. Un clic gauche pendant le dash rend la main à `CombatEngine` et interrompt l’accélération du dash. Le coup emploie ses dégâts, sa portée et son timing habituels. La courte avancée de la mêlée est omise sur ce coup pour éviter d’ajouter une deuxième impulsion.

### Exporter les quatre dashs depuis Blender

Ouvrir [epicfight_ground_dashes.blend](../blockbench/blender/epicfight_ground_dashes.blend) et choisir `dash_forward`, `dash_backward`, `dash_left` ou `dash_right` dans l’éditeur d’actions. Le fichier utilise le squelette officiel `BIPED`. Les marqueurs indiquent l’appui, l’impulsion, le freinage et la sortie. Garder les os, la pose de repos et la racine immobile dans le plan horizontal. Le clip de 0,40 seconde du prototype reste disponible dans [epicfight_dash.blend](../blockbench/blender/epicfight_dash.blend).

Télécharger l’exporteur officiel au commit `b9c6844` et décompresser le dossier qui contient `compat.py`. Depuis la racine du projet, lancer la commande avec Blender 5.3. [Squelette officiel Epic Fight](https://github.com/Antikythera-Studios/atk-resources/blob/Blender-Armor/EpicFight%20Animation%20Rig.blend) · [Exporteur Epic Fight](https://github.com/Antikythera-Studios/blender-json-addon/tree/b9c6844193074f8c21b35513052d61c82cc2c207)

```sh
blender -b blockbench/blender/epicfight_ground_dashes.blend --python-exit-code 1 \
  --python tools/export_epicfight_dash.py -- /chemin/vers/blender-json-addon
```

Chaque clip de 0,60 seconde est échantillonné à 120 i/s. Le script écrit les quatre JSON dans `assets/blackclover/animmodels/animations/biped/mobility/`, et `EpicFightMobilityAnimations` les enregistre comme `StaticAnimation`.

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
