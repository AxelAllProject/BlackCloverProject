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

`BCNetwork` utilise le protocole `12`. Le paquet de dash transporte deux axes entiers entre -1 et 1. Les entrées physiques envoient une intention et le serveur détermine la technique ; l’attaque y joint les deux mêmes axes, qui ouvrent la variante de combo. `TempoPacket` publie le palier de Tempo du joueur local. `SyncRpgPacket` publie la progression et `RpgActionPacket` transporte la création et l’investissement d’un point. `LightFxPacket` décrit les formes de lumière aux clients, qui placent les particules selon leurs réglages. `JudgmentPacket` déclenche chez les clients proches toute la cinématique des Flèches du jugement, à partir d'une graine partagée avec le serveur. `FlashStepPacket` masque un corps et trace le trait d’un pas éclair ; `CombatImpactPacket` marque les coups décisifs qui déclenchent l’image d’impact.

## Combat de mêlée

`CombatEngine` pilote le combo des deux styles de `CombatStyle`. Il mémorise un prochain clic, fait avancer le corps pendant l’anticipation du coup, puis vérifie au moment de l’impact la distance, l’angle, les obstacles et les règles PvP. Les dégâts passent par `PLAYER_ATTACK` pour conserver Mana Reinforcement et les défenses existantes. La fenêtre d’invulnérabilité est réduite uniquement lorsque le dernier dégât de cette cible provient de la même chaîne. Les styles sont indépendants de `MagicAttribute` et le choix est sauvegardé dans les données persistantes du joueur. Les PNJ alimentent le même moteur depuis leur IA de mêlée.

Chaque coup et chaque technique est une donnée `Technique` : clip, budget de mouvement, ticks de contact, pose tenue, dégâts, portée, angle, portée verticale, recul, projection, avancée et nombre de cibles. Le joueur et tous les PNJ les exécutent par le même `CombatEngine`. Les coups de combo sont dans `CombatStyle`, les techniques au clavier dans `CombatAction.technique(style)`. Les budgets suivent le GUIDE_02 : de 8 ticks pour le direct à 14 plus 4 de pose tenue pour le coup final des poings, 16 plus 4 pour celui de l’épée et pour `HEAVY`, dont le contact arrive après six ticks d’anticipation au moins.

Un coup suit trois temps : anticipation jusqu’au contact, sortie qui finit sur une pose tenue, puis retour en garde. Un coup en attente dans le combo part dès que la fenêtre `[combat] recoveryCancelTicks` s’ouvre après le contact, ce qui coupe sortie et pose tenue : le combo enchaîné se lit en rafale, et seul le coup où l’on s’arrête montre sa pose tenue. Une technique au clavier demandée pendant un coup attend de même cette fenêtre. `advanceMultiplier` règle l’avancée du corps, parcourue entre le départ et le contact sur la courbe du dash, bornée par le terrain et arrêtée à la moitié de la portée du coup devant une cible. `poseHoldMultiplier` règle la pose tenue. La section `[combat]` de `config/blackclover-common.toml` ajuste les multiplicateurs de dégâts, de vitesse, de portée et de projection, le décalage de l’impact, les particules et la pause visuelle. La secousse utilise `[effects] screenShake` et `shakeIntensity`. La magie garde son entrée `R`. Un sort en charge reprend la main sur la pose de mêlée.

Le ressenti d’un impact est indexé sur ses dégâts. `CombatStyle.impactWeight` donne 0 pour le coup le plus léger du style et 1 pour le plus lourd ; `CombatAction.impactWeight` étend cette échelle aux techniques. Le serveur en déduit la secousse entre `[combat] impactShakeLight` et `impactShakeHeavy`, sa durée entre trois et sept ticks, et ajoute `impactZoomTicks` de zoom de caméra sur les impacts lourds, par le champ d’arrêt sur image de `ScreenFxPacket`. Le client en déduit la pause visuelle entre `hitstopTicks` et `hitstopHeavyTicks` : un tick sur `jab` ou `horizontal`, six sur `finisher` et `cleave`. Le protocole reste inchangé, les deux côtés lisant les mêmes valeurs de dégâts.

Le client lit ce rythme sans connaître les techniques : `CombatPosePacket` porte la durée du coup, son contact et sa pose tenue. `CombatClient` découpe la lecture du clip en anticipation (courbe `x^snap`, départ lent puis frappe sèche), sortie freinée jusqu’à la pose de fin de coup, pose tenue, puis retour en garde ; la pause d’impact fige ce temps à la confirmation du serveur. Un clip peut fixer l’instant de sa pose tenue par `hold_progress` (0,25 de la sortie par défaut) et sa courbe par `time_snap` ; les captations recadrées par `tools/anim/mixamo_to_bedrock.py` ont déjà leur courbe et portent `time_snap: 1`. Les autres prennent `[combat] animationSnap`. Quand un coup en coupe un autre, `CombatPlayerModel` fond la pose affichée vers le nouveau clip en `animationBlendTicks` ticks, joueur comme PNJ.

`[combat] recoveryCancelTicks` ouvre l’annulation en récupération. Une fois tous les contacts du coup résolus et ce délai écoulé, le dash et la garde prennent la suite sans attendre la fin du coup ; `CombatEngine.canCancelRecovery` expose la fenêtre et `onDashStart` abandonne la fin du coup en conservant la chaîne du combo. Aucune impulsion de déplacement n’est ajoutée sur ce raccord.

`CombatTempo` tient la jauge de Tempo : un palier par contact confirmé et par parade parfaite, jusqu’à `[combat] tempoTiers`, remise à zéro complète après `tempoDecayTicks` sans contact. Chaque palier applique `tempoSpeedPerTier` à la cadence des coups, `tempoDashDistancePerTier` à la distance de dash, retire `tempoDashCooldownPerTier` ticks de recharge sans jamais passer sous `tempoDashCooldownFloor`, et densifie la traînée de `tempoTrailPerTier`. La cadence est figée au début de chaque coup pour que le marqueur de contact reste aligné. La jauge est un état transitoire côté serveur, dans une table à clés faibles : rien n’est sérialisé, et elle revient à zéro à la mort, à la déconnexion, au changement de dimension et au changement de style ou de personnage. Une jauge qui se vide en deux secondes n’a pas de sens hors connexion, ce qui rend le Tempo indépendant de la décision encore ouverte sur la persistance des recharges. `TempoPacket` publie le palier du joueur local à chaque changement ; `ManaHud` l’affiche en points à droite de son panneau.

Deux impacts adverses dans la fenêtre `[combat] clashWindowTicks` produisent un clash. À poids comparable, à moins de `clashWeightGap` sur l’échelle d’`impactWeight`, les deux coups s’annulent, les corps se repoussent de `clashRecoil`, les deux jouent leur réaction de recul et les témoins reçoivent `clashHitstopTicks` de pause d’écran. Au-delà de l’écart, le coup le plus lourd porte et annule les contacts restants de l’adversaire. Le clash se résout au premier des deux impacts ; un coup adverse déjà porté au même tick, quand l’ordre de tick l’a fait passer avant, conserve ses dégâts et seul le coup en cours est annulé.

Les `[combat] parryWindowTicks` premiers ticks de `GUARD` forment la parade parfaite. `CombatEngine.onParry` annule l’attaque sur `LivingAttackEvent`, donc avant tout dégât, tout recul et toute consommation de la fenêtre d’invulnérabilité. Elle couvre le contact physique, les projectiles et les dégâts de sorts arrivant de face, une seule fois par garde. Contre un coup au corps à corps, `parryCounterTeleport` téléporte le pareur dans le dos de l’attaquant, tourné vers lui (`combat/FlashStep.blinkBehind`, qui essaie l’arrière puis les deux flancs, au sol ou une marche plus haut ou plus bas) ; sans place libre, ou contre un projectile ou un sort, il se décale de `parryStepBlocks` sur le flanc. Il gagne un palier de Tempo ; un contact physique ouvre son auteur pendant `parryStunTicks` ticks, PNJ comme joueur. L’étourdissement ferme les attaques et le dash par `CombatEngine.isStunned`, place toutes les actions en recharge et joue la réaction `STAGGER` ; il ne gèle pas le déplacement. La réduction plate de la garde reste inchangée après cette fenêtre. La parade achève la garde : le pareur peut frapper aussitôt, et son premier coup sur l’attaquant pendant `counterWindowTicks` est une riposte, multipliée par `counterDamageMultiplier`, traitée comme un coup lourd et décisive. `CombatEngine.hasCounterOn` expose cette fenêtre à l’IA.

`ComboBranch` ouvre une variante quand une direction est tenue au clic. Les axes voyagent dans `CombatInputPacket`, le serveur n’ayant pas les axes de déplacement d’un joueur. Une branche conserve les dégâts, la portée et le timing de son étape : seuls l’animation, l’angle de balayage, la direction du recul et le déplacement du lanceur changent, et ce déplacement remplace l’avancée habituelle du coup au lieu de s’y ajouter. L’avant et l’arrière priment sur le latéral quand deux axes sont tenus. Le coup final garde toujours son propre clip, donc ne branche pas. Le coup d’appel de la branche avant autorise l’enchaînement de `AIR` depuis le sol pendant sa fenêtre de chaîne, avec `branchAirLift` d’élévation : c’est la seule règle existante que les branches modifient. Chaque branche a son propre créneau d’animation, ajouté après les réactions dans la grille ; `CLASH` et `PARRY` sont ajoutés en fin de `Reaction`. Aucun créneau existant n’est renuméroté et le paquet de pose est inchangé. Un créneau de branche ne portant pas les dégâts de l’étape qu’il remplace, la pause visuelle y prend le poids moyen des étapes qui branchent, ce qui évite un champ supplémentaire dans le paquet. Les clips sont dans `animations/grammar_combat.animation.json`, chargé en dernier par `CombatAnimations` ; leur provenance est détaillée dans [COMBAT_DYNAMICS.md](COMBAT_DYNAMICS.md).

La mêlée marque aussi le terrain, par le même `magic/Destruction` que les sorts : même file de chantiers, même budget par tick, même enregistrement dans `BlockHistory`, donc Anastasis restaure un sol creusé au poing comme un cratère de sort. La section `[destruction]` règle ce branchement. `meleeMinWeight` fixe le poids d’impact à partir duquel un coup creuse — à 0,75 seuls le coup final et les attaques lourdes marquent — et `meleeRadius`, `meleeDepth` et `meleeResistance` donnent la taille au poids maximal. Un `DIVE` creuse d’autant plus qu’il vient de haut. Une ruée stoppée net par un mur en arrache la surface sur `dashImpactRadius`. Rien ne lâche de butin : le service retire les blocs sans drop.

Un corps projeté qui percute un mur en casse la surface sur `projectionRadius` et encaisse `projectionDamage`, à condition que la projection atteigne `projectionMinKnockback`. Le cratère est porté par l’auteur de la projection, pas par la victime, donc les protections de terrain s’appliquent à lui.

`[combat] juggleWindowTicks` ouvre le juggle : une cible déjà en l’air y reste, chaque contact la relançant légèrement et prolongeant la fenêtre, même venant d’un coup qui ne projette pas au sol. `juggleEscapeTicks` donne la reprise : un dash demandé dans cette fenêtre après la projection l’annule au lieu de la subir, et consomme sa recharge habituelle.

`CombatAction` ajoute six techniques au même état serveur que les combos. La rafale résout trois contacts successifs et use l’arme une fois. La garde réduit les dégâts physiques et de projectile arrivant de face pendant sa fenêtre active. Les projections des actions puissantes peuvent interrompre un coup et déclenchent une réception quand la cible retrouve le sol. Les PNJ et le joueur partagent `GroundMotion` pour les collisions de leurs dashs et des ruées. Les confirmations d’impact émettent un événement aux observateurs proches. Chaque client compose les particules selon la distance et sa qualité visuelle. Le sillage utilise la transformation de la lame tenue.

Le rig Blockbench est dans [humanoid_combat.bbmodel](../blockbench/humanoid_combat.bbmodel). Exporter les clips au format Bedrock vers `src/main/resources/assets/blackclover/animations/humanoid_combat.animation.json`, avec le contact au milieu de chaque clip. Cet export contient les cinq clips d’épée et les cinq anciens clips de poings. Pour l’épée, `SwordPlayerAnimation` fournit une couche Player Animator pilotée par `CombatClient`. Les PNJ et la première personne utilisent les mêmes clips avec leurs adaptations de rendu.

La source Blender actuelle des poings est [fists_refined.blend](../blockbench/blender/fists_refined.blend). Le combo occupe les images 0 à 192 à 120 i/s. Dans Blender, éditer l’action du **Combat Rig** et conserver les marqueurs de début, d’impact et de fin. Les deux caméras permettent de vérifier les transferts d’appui. Les clés des jambes contiennent les corrections d’appui. La [version précédente](../blockbench/blender/fists.blend) permet de comparer la retouche.

Depuis la racine du dépôt, lancer l’export avec Blender 5.3 et le [script d’export](../tools/export_blender_fists.py).

```sh
blender -b blockbench/blender/fists_refined.blend --python-exit-code 1 --python tools/export_blender_fists.py
```

`CombatAnimations` charge `fists_blender.animation.json` par-dessus les clips de poings de Blockbench. Le script résout la hiérarchie Blender en rotations et décalages dans l’espace du modèle Minecraft, puis les échantillonne à 120 Hz. Le marqueur d’impact de chaque clip s’aligne sur l’instant transmis par le serveur, y compris avec les multiplicateurs de vitesse. Pour comparer avec l’ancienne version, retirer temporairement l’export Blender du chemin des ressources et recharger le client.

La source active des cinq tailles, des techniques et des réactions est [physical_combat.blend](../blockbench/blender/physical_combat.blend). Les premières 192 images contiennent le combo katana, issu de l’aperçu [sword.blend](../blockbench/blender/sword.blend). Les marqueurs `Action`, `Contact` et `Sortie` délimitent les autres clips. La rafale comporte deux marqueurs de contact supplémentaires.

```sh
blender -b blockbench/blender/physical_combat.blend --python-exit-code 1 --python tools/export_blender_physical.py
```

Le script écrit `src/main/resources/assets/blackclover/animations/physical_combat.animation.json`. Les poses des membres sont échantillonnées dans l’espace du modèle. Le poignet reste relatif au bras, puisque le rendu de l’équipement applique déjà la pose de l’épaule.

Pour retoucher un seul style, exporter ses clips dans un fichier temporaire et remplacer les entrées du même nom dans le JSON de jeu. Dans les clips de poings, la dernière pose d’un coup rejoint la première du suivant. L’interpolation conserve la vitesse entre les poses intermédiaires, puis ralentit aux changements de direction. La vue subjective reprend aussi les déplacements du centre de gravité et du torse.

Les dix clips utilisent une préparation plus retenue puis une accélération au contact. La récupération ramène plus tôt vers la pose suivante. Le contact reste au milieu de la source et le moteur serveur garde ses timings. La pause visuelle commence à la réception du contact confirmé en conservant la progression déjà affichée, puis la sortie du clip reprend son allure après la pause. Cela évite un retour de pose quand le paquet arrive après l’impact. Seule la fin du clip est repoussée côté client ; le coup serveur garde sa durée, et un coup enchaîné remplace la pose en cours. Les entrées et sorties de pose utilisent une transition adoucie.

Les cinq tailles de style katana enchaînent une sortie de garde basse, un revers, une remontée, un balayage et une coupe verticale. La garde de fin d’un clip sert de première pose au suivant. Le bassin et les appuis portent le transfert de poids. L’os `weapon` tourne la lame autour du poignet. Vérifier la préparation, le contact et la sortie de profil et de trois-quarts.

Player Animator Forge `1.0.2-rc1+1.20` est requis côté client. La couche d’épée utilise l’API `IAnimation` et lit les clips communs au travers de `CombatAnimations`. Elle compose le torse et les épaules, garde la visée de tête et interpole les poses avec des quaternions. Le modèle joueur conserve le point d’attache du poignet pour l’objet tenu. Les entrées, dégâts et confirmations réseau passent toujours par le moteur de combat existant.

## Dashs au sol et Epic Fight

Le projet charge Epic Fight Forge `20.14.17` côté client et serveur pour les poses des quatre dashs du joueur. Son mode de combat, son verrouillage de cible et sa caméra libre sont neutralisés via leurs événements. Le chargement du mod tiers active aussi ses intégrations aux entités vanilla. Son moteur de dégâts et ses colliders sur os constituent une autre approche, dont la précision et le coût de migration restent à comparer sur le même duel.

La touche **H**, réassignable dans les contrôles Minecraft, lit les touches de déplacement configurées. En l’absence de direction, le dash part vers l’avant. Le serveur calcule la direction d’après l’orientation du joueur. Une diagonale suit les deux axes et joue le clip latéral correspondant.

Le déplacement accélère puis freine en dix ticks. Le serveur limite chaque étape contre les obstacles en balayant la boîte de collision du joueur. `[mobility].dashDistance` fixe la distance de référence vers l’avant à 6,4 blocs, avant le bonus RPG d’agilité. Les latéraux utilisent 92 % de cette distance et le recul 83 %. `dashSpeed` plafonne la vitesse par tick et `dashCooldownTicks` fixe la recharge. Le gel temporel, la charge magique et les états hors sol interrompent le dash. Epic Fight joue uniquement la pose pendant le déplacement. En première personne, les mains Minecraft restent sur leur parcours habituel.

Le dash peut s’insérer entre deux étapes des combos aux poings et à l’épée. Une pression pendant un coup est mise en attente jusqu’à l’ouverture de la fenêtre d’annulation de ce coup. Un clic gauche pendant le dash rend la main à `CombatEngine` et interrompt l’accélération du dash. Le coup emploie ses dégâts, sa portée et son timing habituels. L’avancée de la mêlée est omise sur ce coup pour éviter d’ajouter une deuxième impulsion.

### Exporter les quatre dashs depuis Blender

Ouvrir [epicfight_ground_dashes.blend](../blockbench/blender/epicfight_ground_dashes.blend) et choisir `dash_forward`, `dash_backward`, `dash_left` ou `dash_right` dans l’éditeur d’actions. Le fichier utilise le squelette officiel `BIPED`. Les marqueurs indiquent l’appui, l’impulsion, le freinage et la sortie. Garder les os, la pose de repos et la racine immobile dans le plan horizontal. Le clip de 0,40 seconde du prototype reste disponible dans [epicfight_dash.blend](../blockbench/blender/epicfight_dash.blend).

Télécharger l’exporteur officiel au commit `b9c6844` et décompresser le dossier qui contient `compat.py`. Depuis la racine du projet, lancer la commande avec Blender 5.3. [Squelette officiel Epic Fight](https://github.com/Antikythera-Studios/atk-resources/blob/Blender-Armor/EpicFight%20Animation%20Rig.blend) · [Exporteur Epic Fight](https://github.com/Antikythera-Studios/blender-json-addon/tree/b9c6844193074f8c21b35513052d61c82cc2c207)

```sh
blender -b blockbench/blender/epicfight_ground_dashes.blend --python-exit-code 1 \
  --python tools/export_epicfight_dash.py -- /chemin/vers/blender-json-addon
```

Chaque clip de 0,60 seconde est échantillonné à 120 i/s. Le script écrit les quatre JSON dans `assets/blackclover/animmodels/animations/biped/mobility/`, et `EpicFightMobilityAnimations` les enregistre comme `StaticAnimation` sur le builder commun ouvert par `anim/EpicFightAnimationRegistry`, seul abonné à `AnimationRegistryEvent` : Epic Fight n'accepte qu'un `AnimationBuilder` par espace de noms.

## Julius et magie temporelle

`TimeMagic` assemble les dix sorts du kit resserré. `TimeState` conserve en mémoire historique de vie, zones et délais. `TimeStop` gère le gel, sa libération et sa synchronisation. `TimeEvents` traite défenses, impacts, résurrection et tâches différées. `BlockHistory` mémorise les blocs affectés par les explosions.

`JuliusBossEntity` hérite de `RpgNpcEntity` et conserve son IA temporelle. Ses attaques explosives passent par `SpellCaster.castNpc` et `TimeOffense`. `magic/Destruction` creuse les cratères en vagues sous un budget par tick et enregistre les blocs retirés dans `BlockHistory`. Voir [l’arsenal de Julius](JULIUS_OFFENSIF.md).

## Client et ressources

`LightMagic` déclare les six sorts de lumière. `LightCombat` traite leurs phases et collisions côté serveur. L'ultime, `arrows_of_judgment`, est une cinématique décrite dans [ULTIME_JUGEMENT.md](ULTIME_JUGEMENT.md) : `LightJudgment` en porte l'autorité serveur, `client/judgment` le spectacle, et `JudgmentTimeline` les temps communs aux deux. `LightBeamEvent` intervient à la libération du rayon divin, avant le calcul de collision, pour permettre une future réflexion. Les sources du personnage et du grimoire sont dans `blockbench/`. Le script `tools/create_patry_assets.py` régénère leurs ressources et leurs sources éditables. Il produit aussi un modèle par technique, nommé comme l'identifiant du sort (`light_sword_of_judgment`, `bright_judgment_whip`, `heaven_splitting_flash`, `light_shaft_of_divine_punishment`, `healing_ray_of_light`, `arrows_of_judgment`). `LightEffectEntity` les affiche : `LightCombat` en fait apparaître une aux moments clés de chaque sort, avec une direction, une échelle et un étirement synchronisés ; `ClientRenderers.lightEffect` oriente le modèle, l'étire jusqu'à la portée réelle et gère son apparition et son effacement. Les particules de `LightFx` restent par-dessus, et les dégâts comme les collisions restent côté serveur. Éditer ces modèles dans le script, jamais dans les fichiers générés.

Depuis la refonte, la lumière détruit aussi le décor par `magic/Destruction` : le Rayon du châtiment divin creuse une tranchée jusqu'à son point d'impact puis un cratère final (`light.beamTrench`), les Flèches du jugement ouvrent un grand cratère central (`light.judgmentCraterRadius`, `light.judgmentCraterDepth`) et des cratères secondaires sous leurs flèches lourdes (`light.judgmentStrikeCraters`), les lames, les éclairs et le fouet percent le bloc touché. `light.blockResistance` borne la dureté des blocs emportés. Les coûts et les dégâts des six techniques ont été remontés et leurs recharges raccourcies.

`ManaHud` reste l’overlay de mana. `RpgCreationScreen` présente la création initiale et `RpgScreen` affiche l’identité, la progression et la réputation via la touche `J`.

`TimeClientEvents` enregistre les rendus et particules et applique une teinte froide, un flash, une secousse et un zoom. `TimeEffectEntity` synchronise ses paramètres avec `SynchedEntityData` ; `TimeEffectRenderer` combine GeckoLib et formes procédurales. `BCGeoModel` résout les fichiers de géométrie, texture et animation.

**Pas éclair.** À partir de `[combat] flashStepTier` paliers de Tempo, un dash au sol, du joueur (`GroundDash`) comme d’un PNJ (`NpcDash`), parcourt sa distance en `flashStepTicks` ticks. `FlashStepPacket` masque le corps pendant le trajet et trace un trait de la couleur de la magie (lumière dorée, temps ambre, épée acier, ténèbres violettes, neutre sans magie) entre le départ et la position atteinte ; pour un joueur, le trait attend deux ticks que la position envoyée par son client ait rattrapé l’arrivée. La contre-téléportation après parade passe par le même paquet. `client/FlashStepFx` dessine le trait en géométrie additive fixe dans le monde et annule le rendu du corps masqué ; son ombre reste visible.

**Image d’impact.** Un coup final ou une riposte portés marquent `CombatImpactPacket` comme décisifs. Chaque client à moins de 32 blocs joue alors `client/ImpactFrame` pendant `[effects] impactFrameTicks` : les corps proches du coup deviennent des silhouettes noires sur un fond blanc, puis rouge, traversé de traits de vitesse partant du point d’impact. La profondeur du seul décor est copiée avant le rendu des entités (`AFTER_CUTOUT_BLOCKS`) ; ce qui passe devant, à moins de 4,5 blocs du coup, est une silhouette, et le décor reste du côté du fond. `impactFrames` coupe l’effet, à couper aussi avec un pack de shaders.

`DashFx` relève chaque tick la position et les rotations des entités vivantes proches, et traite comme un dash un déplacement horizontal supérieur à `[effects] dashFxSpeed` sur les trois derniers ticks : cette moyenne absorbe le lissage d’interpolation des entités distantes. `DashAfterimages` repose alors le modèle aux transformations relevées trois et six ticks plus tôt et le rend en translucide, après les entités, avec `dashAfterimageAlpha` et un fondu de trois ticks ; la seconde image est deux fois plus faible. L’effet est entièrement client et sans état serveur. Les entités rendues par GeckoLib, dont Julius et Patry, n’exposent pas de modèle humanoïde et n’en reçoivent pas. Chaque relevé garde aussi la pose du modèle de combat à ce tick (`CombatClient.lastPose`) : l’image rémanente rejoue les membres, pas seulement la position et l’orientation. Sans pose récente (corps masqué par un pas éclair, joueur rendu par Epic Fight pendant son dash, entité hors champ), elle reprend la pose courante. `DashFx.renderBlur`, enregistré sous le HUD, ajoute pendant le dash de la caméra un dégradé de bordure réglé par `dashBlurIntensity`, qui approche un flou radial sans passe de post-traitement ni nouveau shader.

Les exports sont dans `src/main/resources/assets/blackclover/{geo,animations,textures,particles,lang}`. Les sources sont dans `blockbench/`. Les sphères utilisent des maillages lisses et des textures exportées depuis Blockbench. Le dôme actuel d’Anastasis combine des anneaux au sol et des arcs procéduraux.

## RPG et PNJ

`RpgProfile` est sérialisé dans la capability existante et repris par son cycle de copie. Le niveau et l’XP restent dans `ManaData`. `RpgEvents` distingue dégâts appliqués, entraînement, victoires et progrès Minecraft. `RpgStats` combine les plafonds de la config, la race, le rang et les points du joueur ou du PNJ. La promotion et le versement passent par `RpgProgression`.

`RpgNpcDefinition` regroupe les profils et les règles d’apparition. `RpgDiplomacy` combine la relation bilatérale entre royaumes, la réputation individuelle et les réactions à l’agression. `RpgNpcSpawns` vérifie les emplacements près des joueurs et enregistre les réservations d’apparition unique dans les données persistantes du monde. Les animations 3D de Julius restent pilotées par GeckoLib. Les PNJ génériques réutilisent le rig et les poses de mêlée du joueur. Voir le [guide RPG](RPG.md).

`NpcCombatGoal` combine distance, visibilité, fenêtre d’attaque adverse, mana, profil et rang. Les PNJ gardent leurs appuis mobiles entre les attaques. La récupération d’un lancer limite les nouvelles attaques et laisse la navigation active. Chaque sort conserve son coût et sa propre recharge. Un PNJ peut amorcer un nouveau combo six ticks après la fin de son cinquième coup.

Les attaques lourdes des PNJ, `HEAVY` et `DIVE`, sont télégraphiées par `[combat] npcTelegraphTicks` ticks de charge visible. `CombatEngine` retient l’action, émet des étincelles et un souffle de préparation par le serveur, puis la lance avec ses timings habituels. Pendant la charge le PNJ compte comme occupé et comme en préparation, ce qui laisse l’adversaire réagir. La charge est abandonnée si la cible disparaît ou si l’action cesse d’être possible, par exemple un `DIVE` qui touche le sol avant la fin de sa charge. Aucun paquet n’est ajouté.

À partir du rang Capitaine, les PNJ décident plus souvent, esquivent latéralement au sol ou en l’air et peuvent contre-attaquer à la sortie du dash. Ils anticipent les projectiles de Minecraft et les tirs actifs de `TimeOffense`. Après le dernier contact d’une attaque qui projette, la poursuite peut commencer pendant les quatre derniers ticks de récupération. L’impulsion suit la cible pendant cinq ticks au maximum. Le terrain et les interruptions restent évalués côté serveur. L’esquive et la poursuite partagent la recharge de dash du profil.

## Ajouter du contenu à partir d’un exemple

Le [modèle de personnage](../examples/character/README.md) fournit des fichiers Java et des ressources à copier dans les dossiers existants. La magie d’un joueur se branche à `MagicAttributes`. Un PNJ utilise `ModEntities`, ses attributs Forge et un renderer enregistré par une classe côté client. Son œuf est un objet enregistré par `item/ModItems`. Pour partager les combos, la progression et la diplomatie du RPG, dérive le PNJ de `RpgNpcEntity`.

## Compatibilité à préserver

- Entités : `blackclover:time_effect`, `blackclover:floating_grimoire`, `blackclover:julius_novachrono`.
- Objets : `blackclover:grimoire`, `blackclover:julius_novachrono_spawn_egg`.
- Capability : `blackclover:mana` ; attribut : `blackclover:time`.
- Effet : `blackclover:aging` ; particules : `time_spark`, `time_streak`, `age_dust` dans le namespace `blackclover`.
- Conserver les identifiants de sorts et leur ordre ; `Selected` est actuellement un index.
- Ne pas réordonner `TimeEffectEntity.Kind` sans adapter le protocole : sa valeur ordinale est synchronisée.
