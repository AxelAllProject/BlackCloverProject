# Julius · Arsenal offensif

Julius dispose de 10 sorts actifs depuis la refonte ([prompt du lot](../archives/PROMPT_refonte_julius_licht.md)). Chrono Barrage, Chrono Step et Chrono Recovery gardent les identifiants `condensed_time`, `time_acceleration` et `time_reversal`. Quatre emplacements ont été retirés : `mana_zone` (supprimée), `time_stop` (fondu dans Chrono Stasis chargé), `accelerated_return` (fusionné dans `chrono_stasis_grigora`) et `chrono_anastasis_ultimate` (fondu dans Chrono Anastasis à pleine charge). Une ancienne configuration de PNJ qui cite encore ces identifiants ne plante pas : `accelerated_return` vaut désormais `chrono_stasis_grigora` (le PNJ garde donc son interception et son renvoi sans toucher au fichier), et les autres sont ignorés. Pour que le PNJ lance aussi Cataclysm, ajouter `chrono_cataclysm` à `spells` dans `[rpg.npcs.julius_novachrono]` ou supprimer la section pour reprendre les valeurs par défaut.

| Sort | Utilisation | Coût |
|---|---|---|
| Chrono Blast | Maintenir R forme une sphère dans la main principale. Relâcher pour tirer vers le viseur. | 18 mana |
| Chrono Barrage | Maintenir R forme une sphère dans chaque main. Au relâchement, six orbes partent par paires. Sans cible, la salve couvre un cône. | 42 mana, 10 temps stocké |
| Chrono Burst | Onde immédiate centrée sur Julius, avec fort recul. | 30 mana |
| Grigora : Renvoi accéléré | Maintenir R ouvre la posture : les projectiles qui arrivent sont arrêtés net, leur sphère modélisée reste accrochée. Relâcher les renvoie accélérés vers le viseur, avec la salve d’orbes inversés. | 34 mana |
| Chrono Cataclysm | Maintenir R charge une grande sphère en main. Elle part vers le point visé au relâchement et explose en trois vagues décalées. | 95 mana, 55 temps stocké |

Le profil de Julius choisit Burst à courte portée, Blast et Barrage à distance, ainsi que ses sorts tactiques selon le danger, le mana et les recharges. Le coefficient de dégâts de base du PNJ est réglé par `[julius] npcDamageFactor` (80 % par défaut depuis le 7 décembre 2026, 55 % avant) et s'applique avant ses statistiques RPG.

Blast, Barrage et Cataclysm avancent respectivement de 5,6, 3,9 et 4,8 blocs par tick. Blast et Barrage peuvent suivre une cible visée. Cataclysm envoie trois orbes à sept ticks d’écart vers le même point : la première vague fait 62 % des dégâts et 62 % du rayon, les deux suivantes élargissent le cratère.

## Réglages

Forge ajoute les valeurs dans `config/blackclover-common.toml` au premier lancement de cette version. `[julius.blast]`, `[julius.barrage]`, `[julius.burst]` et `[julius.cataclysm]` contiennent les mêmes options.

Le tableau indique les valeurs d’une nouvelle configuration. Pour activer les cratères de Burst sur une ancienne configuration, régler `julius.burst.destroysBlocks = true`.

| Attaque | Rayon | Dégâts de base | Recul | Destruction | Résistance | Rayon × profondeur du cratère |
|---|---:|---:|---:|---|---:|---:|
| Blast | 5 | 19 | 1,45 | Oui | 9 | 5 × 3 |
| Barrage | 4 | 13 par orbe | 1 | Oui | 7 | 4 × 2 |
| Burst | 8,5 | 24 | 2,4 | Oui | 6 | 7 × 3 |
| Cataclysm | 26 | 56 | 3,6 | Oui | 14 | 20 × 9 |

- `radius`, `damage` et `knockback` pilotent l'impact sur les entités. `julius.attackDamageMultiplier` applique un bonus de 35 % par défaut aux dégâts du tableau. Les obstacles bloquent le souffle et les dégâts diminuent avec la distance. Le niveau et la charge amplifient les dégâts du joueur. Les tirs successifs respectent le délai normal de protection après un coup.
- `destroysBlocks`, `blockResistance`, `craterRadius` et `craterDepth` pilotent le terrain. La résistance admissible diminue vers le bord du cratère. La destruction exige aussi `effects.spellDestruction` et `/gamerule bcSpellDestruction true`. Pour les PNJ, `destruction.npcDestruction` (vrai par défaut depuis le 2 décembre 2026) remplace l'ancien `julius.bossDestruction`.
- `effects.particleIntensity` règle localement la quantité de traînées et de fragments des explosions. `effects.shakeIntensity` règle la secousse et le zoom de 0 à 2. `effects.screenShake = false` désactive les deux.

Les cratères sont creusés par `magic/Destruction`, partagé avec la Magie de Lumière : l'impact met un cratère en file, puis le service l'ouvre **en vagues** par couronnes concentriques, deux blocs de rayon par tick, sous le budget `effects.destructionBlocksPerTick` (1 600 blocs par monde et par tick). `effects.destructionScale` multiplie le rayon et la profondeur de tous les cratères du mod, et `0` les désactive sans toucher au reste. Chaque vague lâche de la poussière, des éclats du bloc touché et un son d'effondrement. Les blocs avec inventaire, les fluides et les blocs incassables sont épargnés ; la résistance admissible diminue vers le bord. Les protections Forge peuvent refuser la suppression. Les blocs retirés ne produisent aucun objet et sont enregistrés dans `BlockHistory` : Anastasis peut tout rendre.

## Reprendre le développement

- `TimeMagic` et `OffensiveTimeSpell` branchent les compétences sur le gestionnaire de mana, de charge et de recharge existant. `TimeOffense` pilote les tirs et les impacts. `magic/Destruction`, partagé avec la Magie de Lumière, creuse les cratères en vagues et les enregistre dans `BlockHistory`.
- Les orbes en main et en vol ont chacun un fichier `.bbmodel` dans `blockbench/`. Après une retouche, lancer `python3 tools/export_time_orbs.py` pour régénérer les maillages dans `assets/blackclover/time_orbs/` et les textures dans `assets/blackclover/textures/entity/`. `TimeOrbModel` charge ces exports côté client. `TimeHandOrbLayer` place l’orbe dans la main, puis `TimeEffectRenderer` oriente le sillage selon le déplacement de l’orbe en vol. Le cadran `grigora_dial` reste un modèle GeckoLib. La cage de Stasis, les ondes et les dômes utilisent leur rendu existant.
- Le protocole réseau `3` inclut l’affichage des sphères en main. Utiliser la même version du mod côté client et serveur.
- Vérifier avec `./gradlew build renameJar runGameTestServer`. Tester les attaques en créatif dans un monde jetable avec `/blackclover grimoire @s blackclover:time` et `/blackclover mana @s`. Enchaîner les quatre attaques, vérifier les réglages à zéro, puis invoquer Julius et répéter en survie après l’avoir provoqué.

## Refonte du PNJ

Dans les épisodes 92 et 93, Grigora et Chrono Stasis servent à anticiper et à immobiliser. Julius accélère son temps, emmagasine le temps volé et rembobine sa blessure. Chrono Anastasis annule les Flèches du Jugement à l’échelle du royaume. [Guide officiel de TV Tokyo](https://www.tv-tokyo.co.jp/anime/bclover_1st/episodes/index_8.html) · [Extrait officiel du duel](https://www.youtube.com/watch?v=ND2BKOS7-GA) · [Chapitre 145 chez VIZ](https://www.viz.com/shonenjump/black-clover-chapter-145/chapter/16489)

- **Chrono Step** vise un flanc et anticipe légèrement la vitesse de la cible. La trajectoire est limitée à dix blocs et vérifiée sur tout le trajet, y compris en hauteur. Les dashs du profil commun émettent aussi une traînée temporelle.
- **Stasis et perception du futur**. Stasis immobilise jusqu’à 42 ticks les créatures et 28 ticks les joueurs, avant les réductions du système de gel. Julius intercepte un projectile hostile visible dont la trajectoire rencontre sa silhouette à moins de trois ticks, puis attend 18 ticks avant une nouvelle interception. Le Renvoi accéléré du profil peut reprendre le projectile retenu.
- **Temps stocké**. Le PNJ commence avec 18 unités, gagne 8 par Stasis et 2 par interception, avec un plafond de 60. Son soin consomme 18 unités. Cette réserve dure tant que l’entité est chargée.
- **Anastasis** ouvre un dôme de dix blocs pendant 50 ticks sous la moitié de la vie. L’ouverture ralentit et suspend brièvement les ennemis visibles. Le dôme dissout les entités de type projectile des adversaires pendant sa durée. Les techniques lumineuses qui utilisent un tracé instantané demandent un point d’intégration dans la Magie de Lumière.
- **Cataclysm** est une adaptation Minecraft. Il fait maintenant partie des `spells` par défaut de `[rpg.npcs.julius_novachrono]` ; l’IA le privilégie quand la cible est figée ou sous 40 % de vie. Ses cratères sont soumis à `destruction.npcDestruction`, vrai par défaut. Julius dépense 28 unités, annonce la frappe pendant 16 ticks, puis tire vers la position visée à l’incantation. Le rayon d’impact PNJ est plafonné à 11 blocs. Les règles de cratère et leur budget sont ceux de la Magie du Temps.

### Niveau Empereur-Mage (7 décembre 2026)

Julius perdait contre Patry en duel. Mesuré sur terrain destructible : à 2 400 ticks, Julius avait 94 à 115 PV sur 308 et plus de mana, Patry encore 311 à 326 sur 556. Causes : Julius était exclu du multiplicateur de PV des PNJ, son mana s'épuisait vers 1 600 à 2 000 ticks (sous 18 % de réserve l'IA ne lance plus rien), ses attaques étaient réduites à 55 % et Patry était plus mobile. La refonte réutilise les mécanismes communs, sans asset propre :

- **PV et statistiques.** Julius reçoit le multiplicateur `npcHealthMultiplier` comme les autres PNJ (616 PV contre 557 pour Patry), une armure de 12, une vitesse de base de 0,36 et 150 de mana supplémentaire (`[rpg.npcs.julius_novachrono.stats] mana`).
- **Mobilité.** Dash de 8 blocs toutes les 20 ticks (Patry : 8 blocs toutes les 22 ticks). La recharge du dash des PNJ passe désormais par le Tempo (`CombatTempo.dashCooldown`), comme celle des joueurs.
- **Accélération du temps.** Chrono Step devient un sort de soutien de l'IA (rôle `BUFF`, recharge 160 ticks). En plus du placement, il déclenche une poussée de Tempo (`CombatTempo.surge`) : le palier maximal du Tempo pendant `[julius] npcAccelerationTicks` (90 ticks). Les frappes, les recharges et le dash accélèrent par les règles communes. Si le trajet est trop court, Julius accélère sur place.
- **Punition du gel.** Quand un sort fige la cible, l'IA ouvre la fenêtre de riposte commune (`CombatEngine.openCounter`, 40 ticks) et agit au tick suivant.
- **Contre après esquive.** Une esquive réussie ouvre une riposte de 30 ticks pour les PNJ dont `counterOnEvade` est vrai (`[rpg.npcs.<id>]`, vrai par défaut pour Julius seul).
- **Sauvegardes.** Un PNJ relu d'une sauvegarde sans le multiplicateur de PV garde sa proportion de PV (`RpgStats.applyAttributesOnLoad`) : un Julius plein à 300 PV se réveille à 616, pas à mi-vie.
- **Passivité corrigée (commune à tous les PNJ).** Un PNJ qui perdait sa cible de vue plus de 80 ticks la relâchait à chaque tick, même après l'avoir retrouvée, et restait passif jusqu'à la fin du combat (Patry, dans les duels longs). `NpcCombatGoal` oublie désormais l'adversaire en même temps que la cible.
- **Rang.** Julius reste Empereur-Mage (puissance 8) ; Licht et Patry sont Mages légendaires (7,5). Voir [RPG.md, section Rangs et puissance](RPG.md#rangs-et-puissance).

Une configuration existante garde ses anciennes valeurs pour les clés déjà écrites : Forge n'en change pas les défauts. Pour reprendre les nouveaux réglages de Julius (dash, mana), supprimer la section `[rpg.npcs.julius_novachrono]` du fichier `config/blackclover-common.toml` ; les nouvelles clés (`npcDamageFactor`, `npcAccelerationTicks`, `counterOnEvade`) s'ajoutent seules.

Le GameTest `juliusDefeatsPatryInADuel` (et sa seconde graine) fait combattre les deux PNJ jusqu'à la mort sur terrain destructible, endurance active, et exige la victoire de Julius. Résultats réels dans [TESTING.md](../technique/TESTING.md).

Les cinq clips du PNJ sont disponibles dans la scène `blockbench/blender/julius_temporal_combat.blend` et dans le projet `blockbench/julius_novachrono.bbmodel`. Le fichier GeckoLib reprend les rotations de ce dernier.

### Vérification du 30 novembre 2026

`./gradlew.bat build renameJar runGameTestServer --offline --console=plain --no-daemon` a produit le JAR remappé sous Java 17 et Forge 47.4.29. Les 54 GameTests ont réussi, dont les tests de collision de Chrono Step, de réserve, d’interception, d’Anastasis et de préparation de Cataclysm. Les tests de la Magie du Temps couvrent aussi la gamerule de destruction et la restauration des blocs.

| Duel autonome de 240 ticks | Ticks avec perte de vie, Julius / Patry | Ticks en l’air, Julius / Patry |
|---|---:|---:|
| Départ au sol, graines 421 / 719 | 23 / 23 | 43 / 93 |
| Patry en hauteur, graines 823 / 947 | 22 / 21 | 95 / 85 |

Les cinq clips ont les mêmes clés de rotation dans Blockbench et GeckoLib. Le rendu et le mixage sonore de cette version restent à contrôler en client. Le journal local est dans `build/reports/julius-rework/validation.log`.

## Validation du lot offensif initial

Le build Java 17, le remappage du JAR et les 12 GameTests ont réussi. Dans le test de Cataclysm, la gamerule désactivée a conservé le bloc visé. Après réactivation, le cratère a épargné le coffre et Anastasis a restauré 2 272 blocs. Ce test utilise les réglages par défaut dans un monde de test et ne mesure pas les FPS. Le client de développement a chargé un monde solo avec le mod. Le rendu et le son en combat restent à vérifier directement.

## Validation de la refonte visuelle

Le test de Barrage contrôle les deux sphères pendant la charge et leur départ au relâchement. Un essai dans une copie du monde de développement a vérifié en jeu les sphères dans les mains en première et troisième personne, les effets au départ du tir, la lisibilité de la cage de Stasis et l’orientation du cadran de Grigora. Les captures locales sont dans `build/reports/julius/spheres/`.
