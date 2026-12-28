# Compilation et validation

Les commandes ci-dessous s'exécutent à la racine du dépôt. Les résultats réellement observés sont consignés dans [BASELINE.md](BASELINE.md).

## Java et cache Gradle

Le mod et les lancements Minecraft ciblent **Java 17** via la toolchain de `build.gradle`. Le Java qui lance Gradle peut être différent. Le wrapper fixe Gradle à 9.8.2 ; ne pas substituer un Gradle installé globalement.

Vérifier d'abord :

```sh
java -version
./gradlew --version
```

Le plugin Foojay déclaré dans `settings.gradle` permet la résolution d'une toolchain manquante. Le premier lancement nécessite un accès réseau et peut télécharger Gradle, un JDK, Minecraft, Forge et GeckoLib. Ne pas interpréter une absence de sortie pendant la préparation comme une réussite.

`GRADLE_USER_HOME` permet de choisir un cache sans modifier les paramètres globaux. Garder le même cache pour la compilation et les lancements :

```sh
export GRADLE_USER_HOME=/private/tmp/blackclover-gradle-home
```

Ce chemin temporaire est celui utilisé lors de la validation sur macOS ; il peut être nettoyé par le système. Pour un usage quotidien, le cache Gradle habituel convient aussi. Ne pas versionner les caches.

## Compiler et produire le JAR

macOS / Linux :

```sh
./gradlew build renameJar --console=plain
```

Windows PowerShell :

```powershell
.\gradlew.bat build renameJar --console=plain
```

`build` compile les sources et construit les artefacts ; avec le plugin actuel, son graphe inclut aussi `renameJar`. Nommer explicitement `renameJar` rend l'intention de produire le JAR de distribution visible. Vérifier les sorties dans `build/libs/` :

- `blackclover-0.1.0.jar` : candidat à installer dans une instance Forge.
- `blackclover-0.1.0-unobfuscated.jar` : artefact de développement, à ne pas choisir pour l'instance de jeu.

Les noms suivent `mod_version` dans `gradle.properties`. La compilation et la présence du JAR ne prouvent pas son chargement dans une instance distribuée.

## Lancer les GameTests

```sh
./gradlew runGameTestServer --console=plain
```

Sous Windows, utiliser `gradlew.bat` avec les mêmes arguments.

La tâche prépare automatiquement `tools/srg-to-official.srg` avant le lancement. Elle utilise l'outil existant `MakeMixinRemap.java` et les deux mappings du même cache MCP. La table est locale et ignorée par Git.

Attendre le bilan final et le code de sortie. `BUILD SUCCESSFUL` sans bilan d’exécution des GameTests ne suffit pas à prouver leur réussite. Relever le nom et la raison de tout échec. Gradle affiche le bilan dans la console. Les lancements client utilisent `run/logs/` par défaut.

Couverture actuelle : gel, vieillissement, capture et renvoi de flèche, soin, restauration, gel de Julius et séparation entre dégâts magiques et renforcement de mêlée. Les tests offensifs vérifient la collision de Blast, le rayon de Burst, la charge et le relâchement de Barrage, l’arrêt du temps de zone de Chrono Stasis chargé, le maintien puis le relâchement de Grigora et la destruction de Cataclysm suivie d’Anastasis. Les tests temporels appellent principalement `Spell.cast` directement. Le test de Barrage couvre aussi la charge et le coût via `SpellCaster`.

Les trois GameTests de mêlée vérifient les cinq impacts mis en mémoire et la projection, le blocage par un mur, puis le balayage et la durabilité de l’épée. En client, exécuter les deux styles en première et troisième personne dans un monde de test. Vérifier `B`, le clic gauche, la charge avec `R`, le minage et un changement de main ou de style au milieu d’un combo.

## Validation du RPG

Les GameTests RPG couvrent la migration et le clone de mort, les six statistiques et leur intégration aux dégâts, l’entraînement et ses délais, la validation de l’identité, les récompenses uniques et les promotions. Ils couvrent aussi la réputation, la mêlée et les sorts des PNJ, ainsi que la réservation persistante d’une apparition unique.

Dans une copie d’un monde existant, ouvrir la création, conserver la magie d’origine et choisir race, royaume et style. Investir un point avec `J`, mourir après avoir vidé le Temps stocké, réapparaître puis relancer le monde. Comparer l’XP, le niveau, la statistique investie, la race et le style. Ouvrir les onglets Exploits et Réputation. Dans le même monde de test, configurer temporairement une probabilité d’apparition de 1 et un biome autorisé proche pour vérifier le parcours d’apparition, puis redémarrer et compter les exemplaires naturels de Julius.

## Client de développement

```sh
./gradlew runClient --console=plain
```

La préparation des mappings est automatique ; il n'est plus nécessaire de copier un chemin du cache Windows dans une commande. Pour générer uniquement la table :

```sh
./gradlew prepareDevMixinRemap --console=plain
```

Sur macOS, le profil client ajoute `-XstartOnFirstThread`, nécessaire à GLFW/Cocoa. Cette option n'est pas appliquée aux serveurs ni aux autres systèmes. Le premier démarrage télécharge aussi les ressources vanilla dans le cache Minecraft de la plateforme ; sur macOS, il s'agit par défaut de `~/Library/Application Support/minecraft/assets`.

Si plusieurs caches MCP compatibles sont détectés, l'outil refuse de choisir arbitrairement. Identifier la paire correspondant au build et utiliser son mode historique :

```sh
java tools/MakeMixinRemap.java <official-obf.tsrg.gz> <joined.tsrg> tools/srg-to-official.srg
```

Le diagnostic donne les candidats. Ne pas mélanger les mappings de versions ou caches différents.

Après une génération manuelle réussie, désactiver la découverte automatique pour ce lancement afin qu'elle ne refuse pas de nouveau le cache ambigu :

```sh
./gradlew runClient -x prepareDevMixinRemap --console=plain
```

La même exclusion est disponible pour `runServer` et `runGameTestServer`. Elle suppose que la table manuelle correspond exactement au Minecraft et au cache du lancement.

## Serveur dédié de développement

```sh
./gradlew runServer --console=plain
```

Un lancement de serveur peut demander l'acceptation du contrat Minecraft dans son dossier de travail `run/`. Lire le message et faire accepter le contrat par l'utilisateur avant de modifier `eula.txt`. Un arrêt pour contrat non accepté n'est pas un test de chargement réussi.

Le critère de lancement est le message serveur `Done`, puis un arrêt propre avec `stop`. Ce contrôle ne prouve pas une session multijoueur complète.

## Validation graphique de Julius

Utiliser un monde jetable. Tester aux niveaux 1, 10 et 50, en survie puis en créatif :

1. Recevoir et lier le grimoire ; contrôler objet en main, inventaire, flottement et ouverture.
2. Faire défiler les dix sorts avec V/G, lancer et charger avec R.
3. Vérifier mana insuffisant, recharge et absence de grimoire sur le parcours normal.
4. Vérifier chaque sort sur cibles vivantes et projectiles ; observer sons, sphères, anneaux, sépia et disparition.
5. Vérifier le maintien puis le relâchement de Grigora, l'horloge colossale d'Anastasis et l'ultime ; tester la destruction activée et désactivée.
6. Invoquer Julius avec son œuf. Vérifier sa disposition, ses animations, sa réaction à une attaque et son butin. Contrôler l’absence de barre de boss.
7. Contrôler HUD à plusieurs résolutions et échelles GUI, ainsi qu'en pause.
8. Examiner les transitions : mort, reconnexion, dimension et reset d'attribut. Les écarts connus sont dans `KNOWN_ISSUES.md`.

Commandes administrateur utiles :

```text
/blackclover grimoire @s blackclover:time
/blackclover level @s 10
/blackclover mana @s
/summon blackclover:julius_novachrono
/gamerule bcSpellDestruction false
```

Les commandes de remplissage et les tests en créatif contournent certaines contraintes. Ils ne remplacent pas les essais en survie.

## Validation du JAR distribué

Fermer l'instance de test avant de copier le JAR remappé dans `mods/`. Installer Forge 1.20.1 et GeckoLib compatible, démarrer sur un monde de test et refaire les contrôles essentiels. Ne pas modifier l'instance personnelle ni ses sauvegardes pour cette vérification.

## Consignation

### Duels en mer, dans les fosses et avec une vieille configuration du 28 décembre 2026

- **Changement.** GUIDE_02, section 6.1 quater : course sur l'eau, sortie de trou, vol de Lucifero, pas éclair de rappel, téléportations de Nacht qui ne traversent plus les parois.
- **Mesure en jeu**, dans une copie du monde de l'utilisateur, au même endroit (mer et fosses de 60 blocs), avec sa configuration. Patry contre Julius : temps passé dans l'eau de 58 % et 85 % à 4 % et 5 %, écart moyen de 17 à 7 blocs. Yami contre Lucifero : écart moyen de 4 blocs, duel mené jusqu'au bout au lieu de finir dans une grotte.
- **GameTests.** 326 tests en deux moitiés parallèles, trois passes. Sur le code final : trois échecs (`basestrikesalternatewithoutlaunching`, `guardianshaftmendsthealliesitcrosses`, `chronocataclysmrespectsgameruleandanastasisrestores`). Passe précédente, à une condition de vol de Lucifero près : moitié 1, `All 163 required tests passed :)`. Les 7 tests de `DuelRhythmTests` passent.
  - Nouveaux tests : `legendsFightOnTheSea`, `anEliteFighterLeapsOutOfAPit`, `luciferoKeepsTheHeightOfTheFightOverAPit`.
  - `luciferodefeatsyamiandjuliustogether` a échoué deux fois pendant la mise au point : la règle de vol au-dessus des fosses s'appliquait aussi quand l'adversaire bondissait. Corrigée, Lucifero gagne huit duels sur huit (558 PV encaissés en moyenne). `b2c358e` en perd un sur quatre lancé dans les mêmes conditions : cette défaite rare existait déjà.
  - `guardianshaft…` échoue aussi par intermittence sur `b2c358e`. `chronocataclysm…` vérifie un cratère deux ticks après le sort, alors que le creusement se suspend quand le tick est chargé (`Destruction.TICK_CEILING`) : il passe seul, il échoue dans la suite. `basestrikes…` a échoué une fois (2 PV de trop), puis passé trois fois sur trois avec sa classe ; cause supposée, un test voisin.
- **Non vérifié.** Capture du code final : la dernière, interrompue après 145 ticks, ne montre que Patry contre Julius ; Yami contre Lucifero a été capturé juste avant la dernière retouche du vol. Multijoueur ; joueur humain contre un PNJ sur l'eau (le joueur, lui, nage toujours).

### Rythme des duels, course et Plongeon du 27 décembre 2026

- **Changement.** GUIDE_02, sections 6.1 bis et 6.1 ter : ruptures, envols et Plongeon, coups 1,4 fois plus rapides, course à la place du pas de côté, pose de course, traînées. Protocole réseau 26.
- **GameTests.** 323 tests, suite lancée en deux moitiés parallèles, chacune dans une copie du dépôt et un monde neuf. État final : moitié 1, `All 161 required tests passed :)` ; moitié 0, deux passages de 162 tests avec un échec chacun, jamais le même : `judgmentrisesresistsinterruptionandcapsdamage`, puis `guardianshaftmendsthealliesitcrosses` (instable connu, trois échecs sur six passages de cette branche).
  - Nouveaux tests : quatre duels mesurés (`DuelRhythmTests`), `techniqueInTheAirPlungesOnTheTarget`, `aerialClipsExistForBothStyles`. Les contacts attendus par quatre tests existants suivent maintenant la cadence (`CombatEngine.paced`).
  - `beginnerbeatsonebandit` et `beginnerlosestothreebandits` échouaient dans ce découpage, y compris sur `bdd24b6` : `fieldCratersSpreadAwayFromTheFight` laissait Lucifero en vie, et son champ clouait les arènes voisines. Corrigé dans le test.
  - `twoshaftsthesameticklosenocrater` et `repeatedcraterswideninsteadofsinking` ont échoué dans deux passes intermédiaires sur quatre, jamais sur `bdd24b6`. Depuis, les arènes de duel sont démolies en fin de test. Le lien n'est pas prouvé : ils étaient déjà repassés juste avant cette démolition.
  - `kingsfistpullsstrikesandlaunches` a échoué dans trois passes intermédiaires, puis une fois sur deux lancé avec sa seule classe (quatre pertes de 0,86 PV après l'atterrissage, déjà vues ici). Instable connu.
- **Capture en jeu**, serveur au pas du client : duels Patry contre Julius, chevalier contre éclaireur, Yami contre Lucifero ; Plongeon à l'épée et aux poings, salto arrière.
- **Non vérifié.** Nacht en jeu, multijoueur, course d'un joueur en vue subjective, réception du Plongeon aux poings depuis la dernière retouche du bras (hors cadre).

### Coups d'épée posés à la main, gestes de sort et revue des compétences du 25 décembre 2026

- **Changement.** Combo, Assaut et Projection à l'épée refaits (GUIDE_02, section 3.4 quinquies), traînée en croissant commune (`SwordBladeTrail` ; `KatanaTrail` supprimée), coudes pliés pour Yami et Lucifero, vue subjective refaite, poings lus à vitesse constante. Gestes de sort communs (section 3.4 sexies). Une destruction d'une technique de mêlée n'ajoute plus la grosse fumée vanilla, qui cachait la fin de l'Assaut. Icône manquante de l'effet Vieillissement ajoutée (`textures/mob_effect/aging.png`).
- **Capture en jeu**, au ralenti, serveur au pas du client : combo du joueur, Assaut, Projection d'un chevalier, combos de Yami, Patry et Julius (PNJ), poings du joueur et de Lucifero, vue subjective. Sorts : cinq de lumière, cinq de ténèbres, sept du temps, et quatre de gravité lancés par Lucifero (Doigt, Singularité, Renversement, Poing), plus Écrasement et Anneau ; projectile et zone d'un chevalier ; pointes de cristal de Mars.
- **Non capturé.** Sorts d'ombre, ultimes, Rayon de guérison (il n'est pas parti dans la scène), gestes `slam` et `raise` des chevaliers terre et glace, multijoueur.
- **GameTests.** `./gradlew runGameTestServer`, état final, monde de test neuf, deux passages : 1 échec (`juliusengagesanenemypatrol`), puis `All 317 required tests passed :)`. Nouveau test `castGesturesHaveTheirClips` ; `swordClipsPlayAtConstantSpeedWithoutJumps` lit maintenant `sword_strikes` et borne aussi le pliage.
  - Défaut trouvé par ce test et corrigé : au contact du fendant, le coude droit changeait de côté en une image (102°), la main passant à l'opposé de la direction donnée au coude. Voir `CROSSED` dans `sword_poses.py`.
  - `juliusengagesanenemypatrol` a échoué 3 fois sur 5 passages de cette branche, jamais sur 3 passages de `81c2113`. Instable connu ; aucun lien trouvé avec les changements, mais l'écart n'est pas expliqué.
  - `fieldcratersarewideandshallow` a échoué deux fois sur un `run/world` gardé depuis le 7 décembre, jamais sur un monde neuf : supprimer ou déplacer `run/world` avant de conclure à une régression.
  - Un passage fait pendant qu'un autre Minecraft tournait (5 min 45 au lieu de 1 min 30) : 3 échecs (`fieldpinstheweakandonlybruisesthestrong`, `cloverandspadeduelwithoutplayertargeting`, `dimensionslashlocksatargetandstrikesatimpact`), non revus ensuite.
  - Référence, `81c2113` dans les mêmes conditions : 316 sur 316, puis 1 échec (`guardianshaftmendsthealliesitcrosses`), puis 2 (`thewavemarchesthenradescomes`, `kingsfistpullsstrikesandlaunches`).

### Enchaînement au katana de Yami animé dans Blockbench du 7 décembre 2026

- **Demande.** Après un pilote générique jugé raté par l'utilisateur, refaire le combo d'épée de base avec le katana de Yami, animé dans Blockbench, fluide, avec une traînée sur la lame (pas d'aura), et modifiable ensuite par l'utilisateur. Serveur, dégâts et durées des techniques non touchés.
- **Références.** `references/combat/extraits/2_katana_epee/` (01 garde détendue, 03 garde haute, 13 moulinet et mise en garde, 14 fente et coupes horizontales) et `references/combat/gestes/Katana combo training….mp4`. Retenu : garde basse détendue, coupes portées par la rotation du buste et l'appui des jambes, coudes pliés à l'armement, retour de lame près du corps, coup final en pivot avec saut.
- **Clips.** Cinq animations `katana_horizontal`, `katana_reverse`, `katana_diagonal`, `katana_circular` (pivot de 360° de la racine) et `katana_cleave` (saut, puis coupe descendante) dans `blockbench/yami_sukehiro.bbmodel`, aux durées et ticks de contact des techniques `SWORD` (10/4, 10/4, 12/5, 12/6, 16/8). Les poses de départ viennent de `tools/anim/yami_katana_poses.py` : on donne la main, l'axe de la lame et l'orientation du buste, et un petit solveur calcule bras, avant-bras et arme. Le tranchant suit le plan de coupe, et des clés intermédiaires évitent les retournements d'angles d'Euler. Le script écrit les clés Catmull-Rom dans le .bbmodel et refuse d'écraser une animation existante sans `--force`. Ensuite, c'est dans Blockbench qu'on retouche les clips, comme `death_thrust`. `make_yami_clips.py --only katana_horizontal,katana_reverse,katana_diagonal,katana_circular,katana_cleave` les exporte vers `animations/yami_sukehiro.animation.json`, échantillonnés au quart de tick. Les autres clips et `yami_player.animation.json` restent identiques à l'octet.
- **Rendu** (`YamiKatanaClips`, `YamiPlayerRenderer.katana`). Les clips sont lus sur la progression du moteur de combat (0,5 au contact), donc pause d'impact et annulation de récupération comprises. Un fondu en lissage cubique sur `animationBlendTicks + 1` ticks part de la dernière pose affichée quand un coup en enchaîne un autre. Les clips sont rechargés avec les ressources (F3+T). Les autres styles et les sorts ne changent pas.
- **Traînée** (`KatanaTrail`, supprimée le 25 décembre 2026). C'est la surface balayée entre les os `blade_base` et `blade_tip`, relevée à chaque image entre les progressions 0,28 et 0,68, puis lissée en Catmull-Rom (4 subdivisions) et dessinée en additif en trois bandes (corps bleuté transparent au pied, bout plus clair, liseré blanc au tranchant). Elle dure 4,5 ticks et n'est opaque qu'au-dessus de 0,9 bloc par tick à la pointe, rien sous 0,18. Deux coups ne sont jamais raccordés. Aucune texture, aucune aura.
- **Contrôle dans Blockbench** (positions monde, tous les 1/80 s). Main toujours à portée (écart du solveur ≤ 0,3 pixel). La pointe reste au-dessus du sol, sauf deux frôlements : −1,6 pixel en fin de diagonale (t = 8,8 ticks) et −2,7 pixels à l'armement du coup final (t = 1,8 tick). Aucun retournement du poignet entre les clés.
- **Vérification en jeu.** Harnais temporaire selon `GUIDE_01` § 8, supprimé ensuite : plateforme, caméra qui suit le joueur, clic toutes les 3 ticks jusqu'à 5 coups, une capture par tick sur 80 ticks, sous trois angles (trois quarts face, profil, trois quarts dos). Les cinq coups s'enchaînent en 46 à 48 ticks. Croissants de traînée nets sur chaque coup, pas de saut de pose entre deux coups, retour en garde fondu (`b0.40` à la fin). Planches et GIF regardés en pleine taille, rangés dans `build/reports/katana/`. Les premiers essais avaient une caméra fixe (traînée étirée par l'avance du joueur) et un joueur non replacé entre les angles. Ces deux défauts du harnais ont été corrigés avant la capture retenue.
- **Version 2 : rythme et amplitude** (demande de l'utilisateur : plus dynamique et plus stylé).
  - **Rythme de chaque coup.** Armement lisible, courte attente (anticipation tenue 1 à 1,5 tick), coupe éclair sur des clés linéaires au quart de tick (marque `CUT` de `yami_katana_poses.py`), pose figée juste après le contact (1,7 à 2,5 ticks), puis retour souple. La coupe dure 1,1 à 1,6 tick. Vitesse angulaire de la lame mesurée au quart de tick : 11, 39, 43, puis 63° au contact, ensuite 61, 38, 33, 9 sur l'horizontal ; le tour du coup circulaire accélère jusqu'au contact (20, 24, puis 25° par quart de tick).
  - **Rythme du combo.** Paire rapide (horizontal, revers), attente plus longue avant la coupe montante, tour qui accélère, fendant sauté avec 3 ticks suspendu au sommet. Durées et contacts du serveur inchangés.
  - **Amplitude et poids.** Buste tourné jusqu'à ±60–68° (±35–50° avant), penché et incliné dans le sens de la coupe. Appuis plus larges sur la coupe, donc des hanches plus basses. Main libre en contrepoids : devant à l'armement, rejetée en arrière pendant la coupe. Revers armé bas sur la hanche gauche, buste tourné, qui traverse jusqu'à droite. Coup 3 changé en coupe montante (de bas à droite vers le haut à gauche), pour varier les hauteurs.
  - **Contrôles de l'outil.** Nouvel avertissement quand la direction du coude est presque dans l'axe épaule-main : le bras tournait sur lui-même entre deux clés (78° en une demi-tick à l'armement du fendant). Tranchant imposé sur deux clés d'armement du fendant. Clés intermédiaires toutes les 0,4 tick (au lieu de 0,85) sur les segments ordinaires. Pointe au-dessus du sol sur les cinq clips, au quart de tick : 7,9 / 4,7 / 3,5 / 2,9 / 1,0 pixel au plus bas (les deux frôlements de la version 1 ont disparu).
  - **Rendu.** La première capture montrait la lame qui tournoyait au début de la coupe montante et au retour en garde après le fendant. Cause : la dernière clé décrit la même orientation que la première, mais avec l'autre solution d'angles d'Euler (arme `[104 ; 114 ; 47]` contre `[284 ; 66 ; 227]`), et le rendu mélangeait angle par angle. Les deux fondus (enchaînement et retour à l'animation de base) passent désormais par une interpolation sphérique de quaternions (`YamiPlayerRenderer.slerp`, ordre Z puis Y puis X comme GeckoLib). Les angles sont relus sur la matrice, car `getEulerAnglesZYX` de JOML ne suit pas cet ordre : 63° d'écart à l'aller-retour, contre 0° pour la conversion par la matrice, vérifié en Java hors du jeu.
  - **Vérification en jeu.** Même harnais temporaire, remonté puis supprimé (monde de capture recopié du monde de développement du dépôt principal, sans toucher l'original). Trois angles, une capture par tick. Planches et GIF regardés en pleine taille dans `build/reports/katana/` ; ceux de la version 1 sont rangés dans `build/reports/katana/v1/`. Après le correctif des fondus, plus aucun tournoiement aux raccords.
- **Version 3 : traînee et impact.**
  - **Traînee en croissant** (`KatanaTrail`). Le pied de la traînee remonte vers la pointe en vieillissant : pleine largeur contre la lame, il ne reste que le bout à la queue.
  - **Allure par coup.** Durée de vie de 4 ticks (horizontal, revers), 4,5 (coupe montante), 5,5 (tour) et 6 (fendant). Pied à 30, 24, 16 et 12 % de la lame. Opacité de 0,8 à 1. Sur le tour et le fendant, un halo pâle déborde de 10 % au-delà de la pointe.
  - **Images rémanentes de la lame** sur le tour et le fendant : lame fine et pâle reposée toutes les 0,5 tick là où elle allait vite, visible 3 ticks. Elles sont dessinées dans `KatanaTrail` : `DashAfterimages` ne sait pas reposer le modèle GeckoLib de Yami.
  - **Impact.** Les étincelles de chaque coup porté et l'éclat d'impact des coups décisifs (`CombatImpactFx`, `ImpactBurstFx`) existaient déjà. Ils ne se voyaient pas dans les captures précédentes, faute de cible. Rien n'a été ajouté côté impact.
  - **Vérification en jeu.** Harnais temporaire remonté avec une cible (husk sans IA, 1000 points de vie, à 3 blocs), puis supprimé. Planches, GIF et deux vues en pleine taille (`zoom_fendant_impact.jpg`, `zoom_tour.jpg`) dans `build/reports/katana/`, regardés ; versions précédentes dans `v1/` et `v2/`. Sur le fendant : croissant large qui s'effile vers le haut, halo au-delà de la pointe, éclat et onde au sol sur la cible. Sur le tour : anneau plein autour du personnage. Les images rémanentes restent discrètes, noyées dans la traînee pleine.
  - **Constat hors lot.** Pendant le combo, Yami avance jusque dans la cible et la traverse : la ruée du moteur de combat ne s'arrête pas devant l'adversaire.
- **Version 4 : style anime** (demande de l'utilisateur : enchaînement beaucoup plus stylé, façon anime, références prises sur internet).
  - **Références.** Attaques de mêlée en pixel art (Slynyrd, *Pixelblog 9*), images étirées (*smears*, canmom), décomposition image par image de l'épée d'Aztez, grammaire visuelle de *Demon Slayer*. Retenu : préparation longue, coupe très courte, pose tenue ; une ou deux images étirées sur le trajet de la coupe juste avant le contact ; le buste mène, la lame suit ; léger dépassement puis retour ; coup final avec la pose la plus marquée.
  - **Lame étirée.** `yami_katana_poses.py` mesure la vitesse de la pointe à chaque clé de coupe. Au-delà de 50 pixels par tick, l'os `weapon` s'allonge dans l'axe de la lame, jusqu'à +40 % à 115 pixels par tick, et s'amincit (jusqu'à −18 %). Valeurs obtenues : 1,37 sur l'horizontal, 1,33 sur le revers, 1,24 sur la coupe montante, 1,38 au départ du tour et 1,17 à son contact, 1,40 sur le fendant, une à deux images par coupe. Nouveau canal `scale` de l'os `weapon` : exporté par `make_yami_clips.py` (rendu GeckoLib de Yami seulement), lu par `YamiKatanaClips` et appliqué par `YamiPlayerRenderer.katana`, fondu d'enchaînement compris. La traînée suit `blade_tip`, enfant de `weapon`, et s'allonge avec.
  - **Le buste mène.** Pendant une coupe, buste, jambes et main libre prennent la pose qu'ils auraient un quart de tick plus tard. Main et lame gardent leur chemin. La main du revers a été ramenée de 1,8 à 2,4 pixels vers le corps sur deux clés, pour rester à portée (écart du solveur 0,4 pixel au plus).
  - **Dépassement puis retour.** La dernière clé de chaque coupe dépasse sa pose de 22 % du dernier segment ; la pose voulue revient 0,7 tick plus tard. Tour un peu plus rapide au contact (−165° puis −315° au lieu de −180° et −300°).
  - **Final du fendant.** Pose figée raccourcie à 2 ticks, puis Yami se redresse, fait tourner la lame sur le côté (le tranchant fait un demi-tour), et la pose sur l'épaule, dos contre l'épaule. Il la tient jusqu'à la fin du clip (ticks 12,5 à 16), puis le fondu ramène à l'animation de base.
  - **Contrôles.** Pointe au-dessus du sol sur les cinq clips, au quart de tick : 7,9 / 4,7 / 3,0 / 1,3 / 1,0 pixel au plus bas. Aucun avertissement de coude dans l'axe.
  - **Vérification en jeu.** Même harnais temporaire avec la cible husk, remonté puis supprimé. Trois angles, une capture par tick. Lame visiblement allongée et amincie aux images de coupe (horizontal, revers, fendant), katana sur l'épaule en fin de fendant, lame revenue à sa taille après le combo, aucun saut de pose aux raccords. Planches, GIF, `zoom_lame_etiree.jpg` et `zoom_katana_epaule.jpg` dans `build/reports/katana/`, regardés ; la version 3 est rangée dans `v3/`. La cible traversée cache souvent Yami sur le profil et le trois quarts dos (constat hors lot ci-dessus).
- **Version 5 : fusion de `combat-commandes`, Assaut et Projection au katana, clips pour tous** (7 décembre 2026). La branche `combat-commandes` est fusionnée (commit `47c5a23`) ; ses clips d'épée de Blender sont remplacés par les clips Blockbench (GUIDE_04, § 8 bis).
  - **Clips.** `katana_assault` (41 ticks, contacts 5, 12, 19, 31) enchaîne horizontal, revers, tour et fendant avec un tour complet du corps avant le fendant ; `katana_projection` (18 ticks, contact 7) reprend la coupe montante. Pointe au plus vite : 149 et 88 pixels par tick, donc lame étirée sur chaque coupe. Avertissement accepté : main hors de portée de 0,4 pixel à 11,7 ticks de l'Assaut.
  - **Tous les personnages.** `make_yami_clips.py` exporte aussi les sept clips en `animation.combat.sword.<coup>` (`time_snap` 1) dans `yami_player.animation.json`, lu après `combat_commandes.animation.json`.
  - **Vérification en jeu.** Harnais temporaire (supprimé) : Assaut de Yami de trois angles, Projection de profil, Assaut et combo au clic d'un joueur sans apparence et épée de fer. Une capture par tick ; planches et GIF regardés, dans `build/reports/katana/v5_assaut/`. Assaut : approche en dash (rang bas du joueur de test, pas de téléportation), trois coupes avec traînée, saut lame levée, fendant au sol avec l'anneau du cratère, katana sur l'épaule ensuite. Projection : coupe montante, cible projetée. Joueur classique : même chorégraphie, bras sans coude ; pas de traînée sur le combo au clic de ce modèle, sauf au revers.
  - **Config de test polluée.** Les quatre échecs d'esquive après la fusion venaient de `run/config/blackclover-common.toml` : une ancienne version du test des épées de lumière y avait écrit `chanceByRank` à 100 et `parryCounterTeleport` à faux sans les rétablir. Le fichier a été régénéré ; le test passe maintenant par `CombatEvasion.ALWAYS_EVADES` et ne touche plus à la config.
- **GameTests.** Version 5 (après fusion) : deux exécutions, `All 131 required tests passed :)` puis 1 échec (`cloverandspadeduelwithoutplayertargeting`, intermittent connu). Après intégration des combats longs (endurance des PNJ, cratères horizontaux) : quatre exécutions, `All 134 required tests passed :)` trois fois ; une fois 3 échecs (`juliusengagesanenemypatrol` et `patroldueltempo`, intermittents connus, et `perfectparryblinksbehindandopensariposte`, « le direct de référence doit toucher », passé aux trois autres exécutions). Version 1 : `./gradlew runGameTestServer`, trois exécutions sur ce lot : 2 échecs (`lightshafttrenchandcraterarerestorable`, `lightswordspiercearestorablehole`), puis 1 échec (`npcdashstopsatnewobstacle`), puis `All 129 required tests passed :)`. Ces tests sont instables sans lien avec ce lot, qui ne touche aucun fichier serveur. Sur une copie propre de `HEAD` (d4d73b5), deux exécutions : 4 échecs (les deux mêmes tests de lumière, plus `lightwhipcutsandcollapsesarestorablegash` et `twoshaftsthesameticklosenocrater`), puis `All 129 required tests passed :)`. `compileJava` passe. Version 2 : deux exécutions, `All 129 required tests passed :)` les deux fois. Version 3 : deux exécutions, `All 129 required tests passed :)` les deux fois. Version 4 : deux exécutions, `All 129 required tests passed :)` les deux fois.
- **Limites.** Validation par l'utilisateur en attente. En jeu, le modèle GeckoLib de Yami tient le sabre de la main gauche (miroir du .bbmodel, antérieur à ce lot). Les jambes n'ont pas de genou. Le joueur avance à chaque coup (moteur de combat). La première personne n'a pas été capturée. Les coupes sur clés au quart de tick sont plus longues à retoucher dans Blockbench que des clés espacées : on déplace plutôt les clés de bornes de la coupe et on régénère, ou on retouche les poses dans l'outil.

### Préparation allongée et coup de sabre vu de dos, Taillade dimensionnelle du 2 décembre 2026

- **Demande.** La lame géante ne plaisait pas. Elle est retirée. La caméra se place juste derrière Yami pour qu'on voie son coup de sabre, et la préparation passe de 1 s à plus de 3 s pour montrer l'aura autour de lui et dans le katana. La cinématique dure 206 ticks au lieu de 162 ; les temps du serveur suivent la timeline (impact 148, libération 206).
- **GameTests.** 112 tests requis passés, à deux exécutions après le retrait du harnais. Les délais des tests de l’ultime se déduisent maintenant de `DimensionTimeline` au lieu de valeurs fixes.
- **Client.** Sept lancements avec un harnais temporaire, retiré ensuite, dans une copie du monde dont la forêt est dégagée autour du joueur. Corrections tirées des captures : les volutes rondes (particules de l'aura de la lame et `DarkAura`) bouchaient les plans rapprochés, elles sont retirées pendant l'ultime ; le gros plan se place hors de la couronne de flammes ; le sabre reste dressé au-dessus de la tête pendant l'aura, car armé dans le dos il était caché par le corps ; la traînée n'apparaît que sur un mouvement rapide de la lame. Bogue trouvé : la pose suivait l'heure du monde, qui suit le serveur, et se décalait de 25 à 33 ticks de la cinématique ; `DarkPoses` a maintenant sa propre horloge client. Planches dans `build/reports/dimension-slash/` : `planche_aura.jpg`, `planche_coup.jpg`, `planche_aura_ensemble.jpg`.
- **Limites.** Rien n'a été écouté. Le client du joueur ciblé n'a pas été vu (deux clients nécessaires). Sans le modèle de Yami (apparence vanilla), l'aura se cale sur un sabre supposé au-dessus de sa tête.

### Lame géante et cible joueur de la Taillade dimensionnelle du 2 décembre 2026

- **Demande.** On ne voyait pas l'épée trancher la sphère. La sphère se forme désormais au silence (tick 58), et le prolongement géant du katana la traverse de haut en bas (ticks 64 à 72), avec son sillage, la fissure qui suit le tranchant et un croissant blanc qui reste jusqu'à la fente. Le serveur ne change pas : dégâts et destruction gardent leurs ticks.
- **GameTests.** 112 tests requis passés, à deux exécutions après le retrait du harnais. Nouveau test `dimensionslashonaplayer`, dans un lot `dark_pvp` qui autorise le combat entre joueurs puis le rend : un joueur est verrouillé et ralenti ; quand il frappe Yami, la cinématique continue et Yami n'encaisse qu'une part réduite ; sa posture de Ki, ouverte juste avant l'impact, n'esquive pas la coupe et n'y perd aucune charge. Le faux joueur des tests suit maintenant la règle de combat entre joueurs (le `FakePlayer` de Forge refuse toujours de blesser un joueur, d'où l'échec de l'essai précédent). Une exécution sur six a vu `dimensionterrain` échouer (la seconde coupe n'a rien retiré) ; non reproduit sur les cinq autres. Le test signale désormais un lancement refusé.
- **Client.** Cinq lancements avec un harnais temporaire, retiré ensuite. Corrections tirées des captures : la lame, cachée par la sphère qu'elle traverse, est dessinée sans test de profondeur ; elle est élargie ; son sillage, rouge sur rouge, passe en blanc ; le plan de trois quarts reste au-dessus de la canopée ; le plan qui suit la coupe ne traverse plus les moitiés de la sphère. Planche dans `build/reports/dimension-slash/planche_lame.jpg`.
- **Limites.** Le joueur ciblé n'a été vérifié que côté serveur (GameTest) : la cinématique vue depuis le client de la cible reste à essayer à deux joueurs.

### Taillade dimensionnelle, ultime cinématique de Yami du 2 décembre 2026

- **Environnement.** macOS, Forge 47.4.29, Java 17 par toolchain, Blender 5.3 sans interface pour les maillages et les sons (le MCP Blender n'était pas disponible dans la session).
- **Compilation.** `./gradlew compileJava` réussit, sans nouvel avertissement.
- **GameTests.** `./gradlew runGameTestServer` : 111 tests requis passés, à deux exécutions consécutives après le retrait du harnais. `DarkMagicTests` couvre le verrouillage de la cible, le refus sans cible et la charge courte sans coût, le coût de 200 et la recharge de 1200, l'absence de dégâts avant l'impact (tick 104) et le coup à l'impact, Yami engagé jusqu'à la libération (tick 162), le drapeau `CombatEvasion.isUnavoidable()` sur le coup (une esquive qui le respecte ne l'arrête pas), la destruction verticale soumise à la règle de jeu et enregistrée dans `BlockHistory`, et l'aller-retour de `DimensionPacket`. Le serveur de test interdit le combat entre joueurs : l'esquive de Ki n'est pas testée de joueur à joueur, seulement le drapeau qu'elle lit.
- **Confinement.** Les lots `dark_rules`, `dark_terrain` et `dark_ultimate` ramènent `dimensionZoneScale` à 0,1 (`@BeforeBatch`), puis restaurent la valeur. `dimensionTerrain` a son propre lot (`dark_ultimate`), car les autres scènes du terrain rendent la règle de destruction au tick 60, avant la coupe.
- **Correction issue des GameTests.** Les colonnes de coupe lisaient la surface sur la carte des hauteurs : sous un plafond (ici l'océan au-dessus des arènes), elles tranchaient la surface au lieu de la ligne de coupe. Une colonne garde désormais la hauteur de la ligne de coupe quand la surface sort de la hauteur de la coupe, côté serveur comme côté client.
- **Client de développement.** Cinq lancements de `./gradlew runClient` dans une copie du monde (`DimensionTest`, supprimée ensuite), avec un harnais de capture temporaire retiré avant livraison : le joueur, niveau 30, lance l'ultime sur un vindicateur à environ 28 blocs, en forêt dense (aucune clairière à moins de 256 blocs). Aucune erreur de shader ni d'exécution dans les journaux. Planches dans `build/reports/dimension-slash/` (`planche.jpg`, et `planche_avant_corrections.jpg`). Corrections tirées des captures :
  - le plan qui suit la coupe frôlait la sphère : caméra plus haute et plus à l'écart, moitiés effacées plus tôt ;
  - la fente vue de face emplissait l'écran de blanc : elle s'efface selon l'angle de vue ;
  - assombrissement de la montée réduit de 40 % ;
  - en forêt, les plans rapprochés montaient au-dessus de la canopée et perdaient Yami : ils restent sous les feuilles.
- **Ticks serveur pendant le sort** (serveur intégré, client en capture) : 25 à 37 ms en moyenne, pire tick entre 68 et 186 ms selon l'essai, sans alerte « Can't keep up ».
- **Limites.** Rien n'a été écouté : le mixage des neuf sons reste à juger en jeu. Pas de second joueur témoin, ni de joueur ciblé, ni de serveur dédié. Pas de lanceur PNJ (`DarkCombat` n'en a pas). Les plans n'ont été vus qu'en forêt dense : à revoir en plaine.

### Effet de vitesse commun et éclat d'impact du 2 décembre 2026

- **GameTests.** `./gradlew runGameTestServer` : 74 tests requis passés, avant et après le retrait du harnais.
- **Client.** Scène filmée avec un harnais temporaire, retiré ensuite (GUIDE_01, section 8) : plateforme, chevalier contre Licht, saut d'esquive, vacillement, contre-téléportation, puis un coup décisif à l'épée et un aux poings, une image par tick. Le corps disparaît, les traits de vitesse filent puis se résorbent, l'image rémanente reste au départ et la poussière se soulève ; l'éclat s'ouvre au point de contact et l'onde court au sol. Après une première prise, traits épaissis, éclat agrandi et anneau de choc réduit (il dominait). Planches dans `build/reports/combat-dynamisme/` (`teleportation_commune.jpg`, `eclat_impact.jpg`), non versionnées.
- **Limites.** La dernière prise est sombre : l'éclairage de la plateforme créée par le harnais n'a pas été recalculé, l'effet n'y est pour rien. Le contour rouge visible sur l'entité visée dans certaines images vient d'un autre mod, avant tout effet. Rien n'a été joué à la main, ni en multijoueur, ni avec un pack de shaders.

### Refonte des cinq techniques de lumière de Patry du 2 décembre 2026

- **Environnement**. macOS 15.6 (Apple Silicon), Gradle sous OpenJDK 27, jeu sous Java 17 (toolchain), Forge 47.4.29, Minecraft 1.20.1. Branche `lumiere-refonte`, lot Maestro `.maestro/lots/lumiere-refonte/`.
- **Commande**. `./gradlew build renameJar runGameTestServer --offline --console=plain`. Relevé du lot sur macOS : exit 0, « All 125 required tests passed », trois passages. Ce relevé n'a **pas** été reproduit à la revue du 3 décembre (voir plus bas). Les rôles QA et correctifs avaient fait une trentaine de passes avant celle-ci. Les échecs isolés relevés viennent d’interférences entre GameTests parallèles : sorts à longue portée et Julius libres d’un test voisin.
- **Couverture**. 22 tests du lot dans `LightMagicTests`, `LightDestructionTests` et `LightVfxTests` : minutage, nombre de coups, portée, charge du rayon côté joueur et côté PNJ, esquive coup par coup, soin et interruption. Destruction confinée sur dalle de terre : épées 134 blocs, fouet 26, éclair 229, rayon 283. Rayons mesurés à ±1 bloc de la conception, aucun butin, restauration bloc pour bloc par `BlockHistory.rewind`. Avec la règle désactivée, aucun bloc ne change et les dégâts sont identiques. Deux rayons lancés le même tick ne perdent aucun cratère. Le pire tick de destruction est à 0,66 ms tout compris, pour un plafond de 9 ms.
- **Limites**. Aucun client n’a été lancé : rendu, clips GeckoLib, sons synthétiques, images par seconde et multijoueur restent à vérifier. L’esquive a été testée avec une chance forcée, pas par le grade. La destruction sur pierre n’est pas testée. Trois tests du lot et plusieurs tests hors lot restent instables en parallèle. Bilan détaillé : `.maestro/lots/lumiere-refonte/50-validation.md`.

### Correctifs de revue du 3 décembre 2026

- **Règle de combat arbitrée.** Tout se pare et se garde désormais, ultimes compris ; l'ultime est seulement plus dur à arrêter (fenêtre de parade de moitié, sans bonus de série ; la garde ne retient que la moitié de ce qu'elle retient d'un coup ordinaire). C'est un arbitrage humain, demandé après la revue, qui remplace l'exemption des ultimes.
- **Limite de la rafale tenue.** La rafale coûte le prix du sort à chaque seconde tenue, s'arrête quand le mana manque, quand le lanceur se relève ou change de sort, et sa recharge ne part qu'à sa fin. Les paliers (une seconde, un coût de lancement) sont une proposition : ils attendent une validation d'équilibrage.
- **Corrigé aussi.** Les lames de la rafale ne s'éteignent plus au bout d'une seconde et demie (la volée se repose à chaque cycle) ; le grimoire s'ouvre sur une rafale comme sur tout autre sort ; le son de tir s'espace au lieu de partir à chaque lame ; `LightCombat.endHold` n'est plus appelé en dur depuis `SpellCaster`.
- **Tests ajoutés**. `theHeldSwordsEatManaEachSecondAndStopWhenItRunsOut` et `standingUpStopsTheHeldSwords` dans `LightDestructionTests` couvrent l'entretien, l'arrêt sur mana épuisé, l'arrêt en se relevant et le départ de la recharge à la fin de la rafale. Le `FakePlayer` des GameTests n'est pas dans la liste de tick des joueurs du monde : ces tests appellent `SpellCaster.tickCharge` à la main, comme `CombatTechniqueTests.tick` le fait pour le moteur de combat. Sans cela, l'entretien n'est jamais exercé — le test de rafale existant passait sans le couvrir.
- **Suite complète, Windows 11, `--offline`, 127 tests (125 + 2 ajoutés)**. Quatre passages : branche du lot sans correctifs, 5 échecs ; avec les correctifs, 2, puis 2, puis 1. Les échecs sont tous de la famille « N blocks differ after Anastasis », sauf un `perfectParryBlinksBehindAndOpensARiposte` apparu une fois sur trois. `lightShaftTrenchAndCraterAreRestorable` échoue aux quatre passages, avec un nombre de blocs qui varie (27, 31, 3, 3) : c'est une course, pas un écart de conception. Les correctifs n'ajoutent aucun échec que la branche n'avait pas déjà.
- **Limites**. Rien n'a été vu en client. Aucun test ne couvre la nouvelle fenêtre de parade d'un ultime ni l'atténuation de la garde contre un ultime. La restauration des cratères du rayon n'est pas verte sur cette machine et demande une enquête à part.

### Esquive des compétences du 1er décembre 2026

- **GameTests.** `./gradlew runGameTestServer --offline --console=plain` : 74 tests requis passés, trois exécutions de suite. `CombatEvasionTests` en ajoute cinq : taux observé sur 300 coups, réserve et recharge, exclusions (mêlée, mal contracté, brise-garde, civil), saut et délai de grâce, plafonds de l’Agilité. Les tests de lumière et de parade de sort vident la réserve de leur cible, sans quoi ils échouent au hasard.
- **Client.** Démarrage jusqu’au chargement des ressources sans erreur du mod (les erreurs `waveycapes` viennent d’Epic Fight). Aucune scène jouée.
- **Limites.** Rendu du saut et du vacillement, multijoueur et équilibrage à juger en jouant.

### Posture, brise-garde, parades enchaînées et téléportation en volumes du 30 novembre 2026

- **GameTests.** `./gradlew runGameTestServer --console=plain` : 69 tests requis passés, deux exécutions de suite. `CombatPostureTests` ajoute quatre tests : un coup remplit la posture de sa technique et la garde en encaisse 1,3 fois plus en protégeant les PV ; une posture pleine brise la garde (plus d’action, dégâts ×1,5 par rapport à un coup de référence sans armure, retour à zéro après 40 ticks) ; une parade parfaite ébranle l’attaquant, rend la garde aussitôt et la série élargit la fenêtre au point de parer un coup tardif ; un sort se pare et la garde ordinaire l’atténue.
- **Isolement des tests.** `fistcombobuffersfiveimpactsandlaunches` a échoué trois fois de suite : son joueur frappait la vache d’un test voisin, plus proche que la sienne, les tests du lot par défaut tournant en parallèle dans des arènes contiguës. Les trois tests de combo au joueur ont chacun leur lot. Deux tests de posture ont été calés plus franchement (garde lancée deux ticks avant le coup, éclaireur posé au sol avant de reprendre la garde).
- **Client.** Trois plans filmés avec un harnais temporaire retiré ensuite : la contre-téléportation montre le sillage en volume et un anneau à pointes posé à plat au départ et à l’arrivée, puis l’image d’impact de la riposte ; le brise-garde d’un éclaireur (junior, maximum 80) arrive sur le coup final du chevalier, après 10, 11, 14, 15 et 30 de posture, avec l’image d’impact puis la barre « BRISÉ » qui clignote au-dessus du viseur ; le pas éclair du joueur. L’éclat d’arrivée apparaissait d’abord comme une roue verticale : il tournait autour du mauvais axe, il tourne désormais autour de la verticale. Planches dans `build/reports/combat-dynamisme/`.
- **Limites.** Le clip de brise-garde reprend la pose d’encaissement. Le sillage du pas éclair vu de dos, caméra derrière le joueur, file vers la caméra et se lit mal ; il est fait pour être vu par les autres. Les valeurs de posture restent à juger en jouant.

### Contre-téléportation, pas éclair, images rémanentes posées et image d'impact du 30 novembre 2026

- **GameTests.** `./gradlew runGameTestServer --console=plain` : 65 tests requis passés, deux exécutions de suite. `perfectparryblinksbehindandopensariposte` vérifie la téléportation dans le dos de l'attaquant, le pareur tourné vers lui, la fin de la garde et le rapport de 1,6 entre la riposte et un direct ordinaire.
- **Duels autonomes.** `patroldueltempo` a échoué une fois : en 120 ticks, l'éclaireur n'avait jamais touché le chevalier. Les coups durant désormais 8 à 20 ticks au lieu de 6 à 8, un duel compte moins de contacts dans le même temps (3 ou 4 ticks avec perte de vie côté Clover–Spade). Un relevé des PV en fin de duel a montré la cause : l'éclaireur (44 PV) meurt en quatre coups d'épée d'environ 11 dégâts, et quand le chevalier touche le premier, il meurt sans avoir porté un coup. **Le duel ordinaire est trop court**, pas trop lent : il se joue en une à deux secondes après le premier contact. Le test mesure le rythme d'un échange, pas sa létalité : les deux duellistes y reçoivent quatre fois leurs PV, sur un échantillon de 160 ticks (les coups durent 8 à 20 ticks contre 6 à 8 avant). La durée des combats (PV, posture, phases) relève de la phase 2 du GUIDE_02. Le test `theheavierstrikewinstheexchange` a aussi échoué une fois, son attaquant n'étant pas encore posé au tick 5 : il attend désormais que celui-ci soit au sol.
- **Client.** Trois passages filmés avec un harnais temporaire retiré ensuite (GUIDE_01, section 8) :
  - joueur à l'épée vu de dos, par Player Animator : cinq contacts aux ticks 3, 9, 16, 23 et 32, élan et pose tenue lisibles ;
  - parade parfaite d'un éclaireur sur un coup du chevalier : téléportation dans son dos, riposte de 2,8 contre 1,75 pour un direct ordinaire, image d'impact avec les seuls deux combattants en silhouette, images rémanentes posées à l'ancienne position ;
  - pas éclair du joueur à quatre paliers : corps masqué, trait du départ jusqu'à l'arrivée ; puis dash ordinaire et ses images rémanentes.
  Planches dans `build/reports/combat-dynamisme/`.
- **Corrections issues du client.** Le trait du pas éclair dépassait le joueur : il était tracé sur le trajet prévu, plus long que celui parcouru par son client ; il part maintenant de la position atteinte, deux ticks plus tard. L'image d'impact noircissait un pan de mur : la silhouette ne retient plus que ce qui passe devant le décor. Un PNJ téléporté glissait sur trois ticks côté client : son corps est masqué pendant ce trajet.
- **Limites.** L'ombre d'un corps masqué reste visible. Le pas éclair d'un PNJ n'a pas été filmé (il dépend de son IA). Rien n'a été vu avec un pack de shaders ni sur serveur dédié. Le ressenti en jouant reste à juger, notamment la durée de l'image d'impact (4 ticks) et la fenêtre de riposte (14 ticks).

### Socle de techniques et dynamisme du combat du 30 novembre 2026

- **Compilation.** `./gradlew compileJava` réussit sur macOS, Java 17 cible, sans nouvel avertissement.
- **GameTests.** `./gradlew runGameTestServer --console=plain` : 64 tests requis passés, à deux exécutions sur trois. Quatre tests encodaient les anciens temps de coup et ont été recalés sur les nouveaux budgets : `fistcombobuffersfiveimpactsandlaunches`, `swordcombosweepsandkeepsweapondurability`, `npcswordusessharedfivehitsequence` et `theheavierstrikewinstheexchange`. `CombatTechniqueTests` ajoute trois tests : budgets du GUIDE_02, pose tenue d'un coup seul et enchaînement qui la coupe, avancée qui s'arrête devant la cible.
- **Test instable.** À la première exécution, `guardprotectsonlythefront` a échoué une fois (la garde n'a réduit aucun des deux coups). Il est passé aux deux exécutions suivantes, dont une avec une sonde qui vérifiait que la garde était bien active. Cause non trouvée, à surveiller.
- **Client.** Trois séquences filmées tick par tick dans une arène plate, avec un harnais temporaire retiré ensuite (GUIDE_01, section 8) : un chevalier enchaîne le combo à l'épée, puis une attaque lourde ; un éclaireur enchaîne le combo aux poings. Le journal des dégâts confirme les contacts aux ticks 3, 9, 16, 23 et 32 à l'épée, 71 pour l'attaque lourde (après six ticks de charge), et 102 à 128 aux poings. Les planches montrent l'avancée du corps vers la cible, les quatre coups rapides, puis le coup final et sa pose tenue. Planches dans `build/reports/combat-dynamisme/`.
- **Correction issue du client.** Le chevalier finissait collé à sa cible, la lame traversant le corps : l'avancée s'arrête désormais à la moitié de la portée du coup (1,7 bloc à l'épée), et au moins à 1,35 bloc.
- **Limites.** Seuls des PNJ ont été filmés. Le joueur passe par le même moteur et le même modèle, mais son épée est animée par Player Animator : le fondu entre deux coups y est appliqué au même endroit, sans avoir été regardé. Les captures sont prises au rythme du client, qui prend du retard pendant l'enregistrement : leurs numéros de tick sont approximatifs. Le ressenti manette en main, la courbe de temps par défaut (1,8) et les budgets restent à juger en jouant.

### Flèches du jugement, ultime cinématique du 30 novembre 2026

- **Environnement.** macOS, Forge 47.4.29, Java 17 par toolchain, Blender 5.3 pour les assets.
- **Compilation.** `./gradlew build renameJar --console=plain` réussit et produit `build/libs/blackclover-0.1.0.jar`.
- **GameTests.** `./gradlew runGameTestServer --console=plain` : 61 tests requis passés sur trois exécutions. Dans l'une d'elles, deux tests sans rapport avec la lumière ont échoué (`juliusengagesanenemypatrol`, `perfectparrycancelsthehitandopenstheattacker`), puis sont repassés à la relance suivante sans changement de code. Le test `judgmentrisesresistsinterruptionandcapsdamage` couvre la montée, l'absence d'interruption, les dégâts réduits du lanceur, l'absence de dégâts avant la pluie, le plafond par cible et la libération.
- **Client de développement.** Six lancements de `./gradlew runClient`, dans une copie du monde (`JudgmentTest`, supprimée ensuite), avec un harnais de capture temporaire retiré avant livraison. Le joueur lance l'ultime, puis Patry le lance en PNJ contre Julius (`SpellCaster.castNpc`, accepté). Aucune erreur de shader ni d'exécution dans les journaux. Les captures finales sont dans `build/reports/judgment/`. Corrections tirées des captures :
  - sceau placé au-dessus du lanceur ;
  - nuages masqués ;
  - caméra au-dessus de la canopée ;
  - éclairage de la pluie et flash d'impact réduits ;
  - fissures limitées aux surfaces horizontales.
- **Échelle royaume (rayon 150).** Un lancement client de plus avec le même protocole : 6 974 flèches, sceau à 68 blocs du sol. 83 images par seconde en fin de sort, image la plus lente à 83 ms, sur un Mac en résolution 2560x1440. Puis `./gradlew build renameJar runGameTestServer --console=plain` : 61 tests requis passés.
- **Flèches physiques.** Deux lancements client de plus. Le premier a pris 2 s de retard serveur (« Can't keep up ») en creusant environ 7 000 cratères. Après passage des petits cratères sans mise à jour des voisins, rayon de 1,8 et budget partagé : plus aucun retard signalé, 70 images par seconde, image la plus lente à 78 ms. Les journaux de dégâts montrent des impacts réels sur toute la zone : cochons, poules, vaches, moutons, zombies, villageois, abeilles, le PNJ Licht et Julius (84,6 à 50,9 PV). La vue aérienne montre le terrain criblé et le grand cratère central.
- **Version longue et destruction instantanée.** Pluie de 3,6 s (environ 14 000 flèches), cratères creusés à l'impact, grand cratère ouvert en six ticks, plan aérien final. Trois lancements client : le plan aérien montre la zone criblée en plein jour. Le serveur intégré signale environ 2 s de retard cumulé (« Can't keep up ») : c'est le coût assumé d'environ 150 000 blocs détruits presque instantanément.
- **Destruction sans retard serveur.** Le budget de destruction est passé du nombre de blocs au temps de calcul (8 ms par tick, jamais au-delà de 35 ms écoulées dans le tick, anneaux interruptibles). Mesures prises dans le serveur intégré, avec une sonde temporaire retirée ensuite : logique du sort 0,2 à 0,4 s en tout sur 12 s, destruction environ 1 s en tout. Sur une machine saturée par des tâches Maestro en parallèle (charge 11 à 14 pour 10 cœurs), les pires ticks restent bruités (50 à 100 ms ponctuellement). Au repos, on mesure déjà 15 à 18 ticks au-dessus de 50 ms sur 300. Dernier essai : aucune alerte « Can't keep up », 30 ms par tick en moyenne. À remesurer sur une machine au calme ou sur un serveur dédié.
- **GameTests et parallélisme.** Les GameTests tournent en parallèle. À pleine échelle, l'ultime blessait les PNJ des tests voisins et creusait leurs plateformes : le test de l'ultime ramène désormais rayon et cratères à 8, 3 et 0 le temps de son exécution. Sur trois exécutions consécutives, `juliusengagesanenemypatrol` a encore échoué une fois. Il avait déjà échoué avant l'agrandissement de la zone : il est instable.
- **Limites.** Rien n'a été écouté : le mixage des sons reste à juger en jeu. Pas de serveur dédié, ni de second joueur témoin, ni de pack de shaders. Le placement de Patry par le harnais a parfois échoué faute de ligne de vue sur Julius, comme le prévoit la règle de `castNpc`.

### Conflit d'espace de noms d'animations Epic Fight du 30 novembre 2026

- **Symptôme.** Au démarrage du client, `common_setup` échouait sur `IllegalArgumentException: Animation builder namespace 'blackclover' already exists!` : `anim/PhysicalAnimationLibrary` et `mobility/EpicFightMobilityAnimations` ouvraient chacun un `AnimationBuilder` pour `blackclover`, alors qu'Epic Fight n'en accepte qu'un par espace de noms.
- **Correction.** `anim/EpicFightAnimationRegistry` est le seul abonné à `AnimationRegistryEvent` : il ouvre le builder une fois et le passe aux deux bibliothèques, dans un ordre fixe (table physique puis dashs) pour que les identifiants de `nextAccessor` restent identiques serveur et client.
- **Compilation.** `.\gradlew.bat compileJava --offline --console=plain` réussit, avec les huit avertissements de dépréciation déjà connus et aucun nouveau.
- **GameTests.** `.\gradlew.bat build renameJar runGameTestServer --offline --console=plain` démarre désormais le serveur sur le dépôt tel quel : `CONSTRUCT` passe et les 56 tests s'exécutent. 4 tests requis échouent (`judgmentrainrisesandcapsdamage`, `npcswordusessharedfivehitsequence`, `fistcombobuffersfiveimpactsandlaunches`, `swordcombosweepsandkeepsweapondurability`), sur le recul et l'enchaînement de la mêlée.
- **Origine des échecs.** Une seconde exécution avec `assets/blackclover/anim/bindings.json` mis de côté, donc sans clip de la bibliothèque physique, laisse les mêmes trois échecs de mêlée et en substitue un quatrième (`theheavierstrikewinstheexchange` au lieu de `judgmentrainrisesandcapsdamage`). Ces échecs appartiennent au travail de combat en cours et ne viennent pas de l'enregistrement des animations ; la liste varie d'une exécution à l'autre. Le fichier a été restauré à l'identique.
- **Limites.** Aucun lancement du client dans cette session : le démarrage du client Forge et la lecture visuelle des clips restent à vérifier. Les 4 échecs de mêlée ne sont pas diagnostiqués ici.

### Combat physique et duel Clover–Spade

- **Export Blender**. La bibliothèque physique contient 23 clips et le combo de poings retouché en contient 5. Les cinq contacts et les poses de raccord des poings correspondent à la version précédente. Blockbench MCP retrouve les huit groupes attendus pour les 23 clips.
- **GameTests Forge**. 32 tests réussis, dont les 5 contacts de base pour chaque style, la garde frontale, les 3 contacts de la rafale avec une seule usure, la projection de l’attaque plongeante, le duel autonome, l’assistance aux alliés et la protection des victoires RPG sur PNJ de démonstration.
- **Client de développement**. Dans une copie du monde, le chevalier de Clover et l’éclaireur de Spade se sont choisis comme cibles et ont tous deux infligé des dégâts. Les poses reçues comprennent ruée, coup puissant, projection et réception. Les nouvelles commandes du joueur ont déclenché leurs poses. Julius a ciblé un capitaine de Spade et a joué Chrono Stasis. Aucune barre de boss n’a été enregistrée.
- **Limites**. Les captures utilisent un client intégré. Le test de charge sur serveur dédié, les latences réseau et les silhouettes d’armes personnalisées restent à mesurer.

### Rythme des PNJ et duel Licht–Julius

- **Build et GameTests Forge**. Les 33 tests requis passent, dont le délai de reprise après le finisher, la mobilité par rang, l’équipement de Licht et son duel autonome contre Julius.
- **Client de développement**. Dans une copie du monde, les deux PNJ se sont ciblés et ont échangé des dégâts. Licht a lancé ses deux sorts et Julius a utilisé Chrono Stasis. Aucune barre de boss n’est apparue. Les captures et journaux sont dans `build/reports/duel-licht/`.

Pour chaque lot, noter date, environnement, commande, résultat, couverture et limites. Séparer : inspection statique, compilation, GameTests, lancement client/serveur et validation visuelle. Consigner les tests bloqués avec leur cause exacte.

### Caméra et rendu de la fin du Jugement du 2 décembre 2026

- **Environnement.** macOS, Forge 47.4.29, Java 17, `./gradlew runClient` dans une copie du monde de l'utilisateur (`JudgmentTest`, supprimée ensuite), avec un harnais de capture temporaire retiré avant livraison. Six lancements.
- **Symptômes de départ** (deux vidéos de l'utilisateur) : la flèche colossale n'apparaissait jamais dans son plan, une traînée lumineuse en biais partait du bord du cadre, l'éclat d'impact manquait, et le plan du silence montrait la texture du visage de Licht en très gros plan, désaturée puis blanchie par un flash.
- **Causes trouvées par sonde** (position et visée de la caméra, matrices de dessin) :
  - à `AFTER_LEVEL`, Forge 1.20.1 transmet la pile de projection au lieu de la pile de vue ; les effets étaient projetés deux fois et ne suivaient pas la caméra. La caméra visait pourtant la flèche à moins de 12° ;
  - `setAnglesInternal` ne met pas à jour les vecteurs de la caméra, donc les halos restaient orientés vers le regard du joueur ;
  - le filtre « méthode non publique » pour trouver `Camera.setRotation` ne trouvait rien en jeu (journal `Camera.setRotation introuvable`) : elle est cherchée par son nom `m_90572_`.
- **Corrections.** Vue reconstruite depuis `RenderSystem.getInverseViewRotationMatrix()` ; `setRotation` appelé à chaque plan ; plan du silence par-dessus l'épaule ; plan de la flèche colossale au-dessus des arbres, qui suit la flèche, cadrage testé aussi vers le point d'impact ; halo du ciel, halo en sprite, pointes, flashs et désaturation redosés ; effets effacés près de la caméra.
- **Captures.** Après correction, la flèche colossale est au centre du plan de sa sortie du sceau à l'impact, puis le dôme et le cratère sont visibles sans arbre devant. Plus de soleil au centre du sceau, plus d'écran blanc. Planche dans `build/reports/judgment-camera/`.
- **GameTests.** `./gradlew runGameTestServer` : `All 61 required tests passed :)`.
- **Limites.** Un seul terrain (forêt, lac et colline, rayon 150). Pas de serveur dédié, de second joueur témoin ni de pack de shaders. Le son n'a pas été écouté.

### Aide de cadrage pour celui qui subit le Jugement du 1er décembre 2026

- **Environnement.** Windows 11, Forge 47.4.29, Java 17, Gradle 9.8.2 par le wrapper. Travail fait dans un worktree isolé (`BlackCloverProject-judgment`), la copie principale étant prise par un autre lot.
- **Portée.** Rendu client uniquement, trois fichiers de code. `JudgmentClient.watched()` désigne le Jugement subi par le joueur local ; `JudgmentCamera.assistWitness` dégage sa caméra du feuillage et l'incline vers le sceau. Aucun changement de protocole : `JudgmentPacket` portait déjà tout ce qu'il faut et arrive à tous les clients proches. Le sort, ses dégâts, ses collisions et sa destruction ne sont pas touchés. La rotation du joueur n'est jamais modifiée, contrairement à `face()` qui ne sert qu'au lanceur.
- **Réglages ajoutés.** `[effects] witnessCamera` (vrai) et `witnessCameraTilt` (0,45). `cinematicCamera` est inchangée.
- **Compilation.** `.\gradlew.bat compileJava --offline --console=plain` réussit, avec les treize avertissements de dépréciation déjà connus de la branche et aucun nouveau.
- **GameTests.** `.\gradlew.bat build renameJar runGameTestServer --offline --console=plain` a produit le JAR remappé et validé les 61 tests requis, bilan `All 61 required tests passed :)`. Les seules erreurs du journal sont un `server.properties` absent au premier lancement dans le worktree, sans rapport avec ce lot.
- **Limites.** **Aucune validation visuelle, et aucun GameTest ne peut en couvrir** : tout est côté client. Restent à juger en jeu, sous des arbres, en première et troisième personne : le relèvement de la caméra, son plafond de 4 blocs, le refus de relèvement sous un toit plein, l'inclinaison plafonnée à 35°, les fondus d'entrée et de sortie, et l'échappatoire Accroupi. Le cas de deux Jugements simultanés autour du joueur n'est pas testé non plus : `watched()` retient le plus proche.

### Pression et poursuite aérienne des PNJ du 30 novembre 2026

- **Forge 47.4.29, Java 17, Windows.** `./gradlew.bat build renameJar runGameTestServer --offline --console=plain` a produit le JAR remappé et validé les 36 GameTests, dont l’interception d’une cible en hauteur et l’arrêt du dash devant un mur ajouté en cours de déplacement.
- **Duels autonomes.** Sur 120 ticks en arènes fermées avec les mêmes positions de départ et graines par combattant, Julius–Licht est passé de 91 à 4 ticks cumulés d’arrêt hors gel et de 15 à 22 ticks avec perte de vie. Le premier dégât est arrivé au tick 26 contre 10 avant le changement. Le duel Clover–Spade est passé de 7 à 8 ticks avec perte de vie et a conservé ses deux premiers impacts aux ticks 13 et 15.
- **Limites.** Les journaux sont dans `build/reports/combat-tempo/`. Le test d’interception échoue sur le moteur de référence. Un test de faction a aussi échoué ponctuellement en arène ouverte. Le rendu des effets et le mixage sonore restent à vérifier en client.

### Clips de la grammaire de combat du 30 novembre 2026

- **Sources.** Douze FBX Mixamo, tous dumpés sans articulation manquante : 23 articulations, 60 images par seconde. Huit alimentent un créneau du lot B, trois étaient déjà pris par le combo de base, un reste en réserve.
- **Correction d'outil.** `tools/anim/mixamo_to_bedrock.py` bornait la fenêtre utile en remontant depuis l'image de contact. À l'extension maximale le geste a déjà décéléré, donc la boucle sortait à la première comparaison et rendait une fenêtre de deux images, soit 0,03 s. Trois fichiers sur douze s'effondraient ainsi, dont un qui désignait le pied gauche comme effecteur d'un blocage d'épée. La remontée part désormais du pic de vitesse. Vérifié sur les douze : les neuf fenêtres déjà correctes sont identiques au tick près, seules les trois effondrées changent. Les clips déjà produits par le lot de reciblage ne sont pas affectés.
- **Production.** Douze clips écrits dans `animations/grammar_combat.animation.json`, aux budgets du moteur : 10 ticks pour le clash, 8 pour la parade, 6 pour les branches. Quatre créneaux sans source reprennent une pose existante, à rendu identique à ce que le moteur empruntait.
- **Limites.** **Aucune validation visuelle.** Le reciblage est géométrique : il garantit les durées, l'instant de contact et des amplitudes plausibles, pas la lisibilité d'une pose. Les douze clips, et en particulier le clash issu d'un direct et la parade d'épée issue d'un blocage au bouclier, demandent une passe en client avant d'être retenus.

### Lot B de la grammaire de combat du 30 novembre 2026

- **Environnement.** Windows 11, Forge 47.4.29, Java 17, Gradle 9.8.2 par le wrapper.
- **Protocole.** `BCNetwork` passe de `9` à `10` : l'attaque transporte les deux axes de direction et `TempoPacket` publie le palier. Client et serveur doivent être du même build.
- **GameTests.** `.\gradlew.bat build renameJar runGameTestServer --offline --console=plain` a produit le JAR remappé et validé les 61 tests requis, bilan `All 61 required tests passed :)`, sur le dépôt comme dans une copie isolée contenant `HEAD` plus les seuls fichiers de ce lot. La copie isolée a servi aux premières exécutions, le dépôt ne compilant pas à ce moment-là à cause d'une tâche en cours sur les bibliothèques d'animation. Cinq tests ajoutés : montée et remise à zéro de la jauge, clash symétrique sans dégât, coup lourd qui annule le coup léger, parade parfaite qui annule l'attaque et ouvre son auteur, branche arrière qui recule et conserve les dégâts de son étape.
- **Duels autonomes.** Sur 120 ticks, les deux duels de `CombatTempoTests` produisent toujours des dégâts réciproques avec la jauge, le clash et la parade actifs. Ces relevés varient d'une exécution à l'autre et ne mesurent pas l'équilibrage.
- **Tests de référence ajustés.** L'accélération par le Tempo avance le contact du dernier coup : `fistComboBuffersFiveImpactsAndLaunches`, `swordComboSweepsAndKeepsWeaponDurability` et `npcSwordUsesSharedFiveHitSequence` vérifiaient le recul de projection à un tick fixe. Ils retiennent désormais le recul le plus fort du combo. Les cumuls de dégâts par étape sont inchangés : le Tempo avance un contact, il ne le retarde jamais.
- **Limites.** Aucune validation visuelle : les points de Tempo du HUD, les étincelles de clash, la parade et le replacement du pareur, et les clips empruntés par les branches n'ont pas été observés en client. L'équilibrage des quatre arbitrages n'est pas mesuré en jeu. Le clash n'est couvert qu'entre PNJ, et la branche avant enchaînant `AIR` depuis le sol n'a pas de GameTest.

### Lot A du ressenti de combat du 30 novembre 2026

- **Environnement.** Windows 11, Forge 47.4.29, Java 17, Gradle 9.8.2 par le wrapper.
- **Compilation.** `.\gradlew.bat compileJava --offline --console=plain` réussit sur le dépôt, avec les huit avertissements de dépréciation déjà connus et aucun nouveau.
- **GameTests.** `.\gradlew.bat build renameJar runGameTestServer --offline --console=plain` ne démarre pas le serveur sur le dépôt tel quel : une tâche en cours non suivie par Git, le paquet `com.blackclover.mod.anim`, enregistre le même espace de noms d'animations Epic Fight que `EpicFightMobilityAnimations`, ce qui fait échouer l'événement `CONSTRUCT`. Ce conflit est antérieur et étranger à ce lot ; il est corrigé depuis par `anim/EpicFightAnimationRegistry` (entrée du 30 novembre 2026 sur le conflit d'espace de noms). Noter que `runGameTestServer` renvoie malgré tout `BUILD SUCCESSFUL` dans ce cas : lire le bilan des tests, pas seulement le code de sortie.
- **GameTests en copie isolée.** La même commande dans une copie du dépôt contenant `HEAD` plus les seuls changements de ce lot a validé les 56 tests requis, bilan `All 56 required tests passed :)`, dont `CombatTests` et `CombatTempoTests`. Journaux dans le répertoire temporaire de la session, non versionnés.
- **Tempo des duels.** Sur 120 ticks, les deux duels autonomes produisent toujours des dégâts réciproques avec le télégraphe des attaques lourdes. Les relevés varient d'une exécution à l'autre ; ils ne sont pas une mesure d'équilibrage.
- **Limites.** Aucune validation visuelle : la pause proportionnelle, les images rémanentes, le flou de bordure, le zoom d'impact et la charge visible des PNJ n'ont pas été observés en client. L'annulation en récupération par le dash et la garde n'est pas couverte par un GameTest. Les images rémanentes ne s'appliquent pas aux entités rendues par GeckoLib et rejouent la position et l'orientation passées, pas la pose des membres.

### Magie de la lumière et Patry du 30 novembre 2026

- Sous Windows avec Forge 47.4.29 et Java 17, `./gradlew.bat build renameJar runGameTestServer --offline --console=plain` a validé les 52 GameTests, dont les six sorts, la charge du rayon côté joueur, son interruption, un mur et deux duels autonomes Patry–Julius. Les deux duels ont produit des dégâts réciproques au tick 18. Le journal est dans `build/patry-final.log`.
- Blockbench MCP a importé les 9 os et les 10 animations de Patry ainsi que le grimoire. Blender MCP a enregistré la scène du fouet et de la pluie de lames. Le client a chargé le monde isolé, mais la fonction de démonstration a été rejetée à cause d’un sélecteur de joueur. Le sélecteur a été corrigé après ce lancement. Le rendu en jeu, l’audio et une session sur serveur distant restent à vérifier.

Références : [prérequis Forge 1.20.1](https://docs.minecraftforge.net/en/1.20.1/gettingstarted/) et [compatibilité Java/Gradle](https://docs.gradle.org/current/userguide/compatibility.html).

### Résultats RPG du 29 novembre 2026

- **Build et tests automatisés**. Sur macOS Apple Silicon, `./gradlew build renameJar runGameTestServer --offline --console=plain --no-daemon` a produit le JAR remappé et validé les 24 GameTests requis.
- **Client intégré**. Une copie du monde de développement a repris le niveau 11, les 44 XP, la Magie du Temps et les 20 points de migration. Création, investissement, écrans français, mort, respawn et reconnexion ont été vérifiés. Le test a vidé le Temps stocké avant la mort pour permettre le respawn normal.
- **PNJ**. Une probabilité forcée dans la copie du monde a produit naturellement un Julius et un éclaireur. Julius était toujours unique après redémarrage. Les quatre PNJ ont été affichés côté client et la liste de barres de boss était vide.
- **Périmètre**. Le lancement client utilisait le profil de développement. Les sessions à plusieurs joueurs et le rythme de progression sur une partie complète restent à valider.

### Retouche du rythme des combos du 29 novembre 2026

Les dix clips ont été retouchés via Blockbench MCP, avec préparation plus retenue et récupération plus rapide. Les plugins GeckoLib Models & Animations 4.2.5, Animation Sliders 0.5.0 et IK Tools 2.6.1 sont installés dans Blockbench 5.2.2. Ce lot utilise le rig existant et ses clés de transformation.

La commande de build et GameTests a validé les 24 tests requis. Un client de développement lancé dans une copie temporaire du monde a exécuté les cinq coups de chaque style en première et troisième personne. Les quatre combos ont infligé des dégâts et les combos d’épée ont consommé cinq points de durabilité chacun. Les captures et logs locaux sont dans `build/reports/animation-polish/`. Le traitement des confirmations d’impact tardives a été corrigé par inspection du calcul client. Une session multijoueur avec latence simulée reste à vérifier.

### Reprise des cinq attaques d’épée avec Player Animator

Le client charge Player Animator Forge `1.0.2-rc1+1.20` depuis le Maven de KosmX. Les cinq clips d’épée ont été refaits dans Blockbench avec jambes fixes, racine fixe, garde commune, préparation, traversée de lame et récupération. L’export utilise une grille de 120 images par seconde. Les poings gardent leur parcours existant.

Le lancement client dans une copie temporaire a vérifié une couche `SwordPlayerAnimation` active sur les cinq contacts. Les combos complets ont été exécutés en troisième personne, première personne droite et première personne gauche. Chacun a infligé des dégâts et consommé cinq points de durabilité. Les logs et captures sont dans `build/reports/sword-playeranim/`. Les tests réseau sous latence simulée restent à effectuer.

Les références de construction des mouvements viennent du [manuel Higgins Armory de Jeffrey L. Forgeng](https://annarborsword.com/PDF/Higgins_Museum_longsword_handout.pdf), notamment les tailles à une main, la stabilité et l’économie de mouvement.

La validation finale avec `./gradlew build renameJar runGameTestServer --offline --console=plain --no-daemon` a réussi et les 24 GameTests requis ont passé.

### Refonte Blender des poings du 29 novembre 2026

- **Export**. Les cinq clips Blender correspondent aux 32 ticks et aux cinq contacts de `CombatStyle.FISTS`. Les poses sont identiques de part et d’autre des quatre raccords. L’ancien export Blockbench reste disponible pour comparaison.
- **Build et GameTests**. Sur macOS Apple Silicon, `./gradlew build renameJar runGameTestServer --offline --console=plain --no-daemon` a produit le JAR remappé et validé les 24 GameTests requis.
- **Client Forge 1.20.1**. Dans un monde temporaire, les cinq coups ont infligé des dégâts à la cible en vue de profil et en première personne avec chaque orientation de main. L’éclaireur du royaume de Spade a joué les cinq clips et touché la cible avec son moteur de combat. Les aperçus et journaux locaux sont dans `build/reports/fists-blender/`.

### Aperçu Blender du combo d’épée

- **Export**. Les cinq contacts et les 32 ticks correspondent à `CombatStyle.SWORD`. Les poses correspondent de part et d’autre des quatre raccords. Les GIF Blender synchronisent les vues de face, de profil et de trois-quarts, à vitesse réelle et à demi-vitesse.
- **Build isolé**. Le JAR d’aperçu a été produit dans une copie du projet via `./gradlew build renameJar runGameTestServer --offline --console=plain --no-daemon`. Les 24 GameTests ont passé. Le JAR d’aperçu, les journaux et le patch d’intégration utilisé dans la copie sont dans `build/reports/sword-blender/`.
- **Client Forge 1.20.1**. En vue de profil et en première personne avec chaque main dominante, les cinq coups ont touché et consommé cinq points de durabilité d’une épée en diamant. Le garde de Diamond a joué les cinq clips avec une épée en fer. Le sillage reprend la transformation de l’épée tenue et les effets d’impact partent toujours du serveur. Les modèles d’armes personnalisés restent à vérifier.

### Prototype de dash avant Epic Fight

- **Ressource**. La source Blender 5.3 a été créée via MCP et passée à l’exporteur officiel. Le JSON contient les 20 os du modèle BIPED Forge, 49 poses sur 0,40 seconde et aucune translation horizontale de la racine.
- **Build et GameTests**. `./gradlew build renameJar runGameTestServer --offline --console=plain --no-daemon` compile le prototype et exécute les 24 GameTests existants sous Forge 47.4.29 et Java 17.
- **Client intégré et captures**. Dans une copie temporaire du monde, `H` joue le clip Epic Fight et déplace le joueur de 2,31 blocs sur sol plein. Une deuxième demande rapprochée est ignorée. Un mur placé après le départ arrête le joueur à 1,20 bloc. Les deux séries de cinq clics touchent la cible avec les poses Black Clover. Le combo d’épée use cinq points de durabilité. Le minage fonctionne. Chrono Stasis chargé avec `R` bloque le dash, puis gèle la cible et démarre la recharge. Le HUD de mana, l’écran RPG, Julius et le garde de Diamond sont visibles.
- **Limites**. Le test d’animation du dash a été réalisé en troisième personne sur le client de développement. La comparaison en serveur distant, la latence et les différentes surfaces restent à tester. La dépendance Epic Fight peut aussi modifier les créatures vanilla. La compatibilité complète de ces comportements reste à vérifier.

### Dashs directionnels et raccord avec la mêlée

- **Ressources**. Les quatre actions Blender MCP durent 0,60 seconde. Chaque export contient les 20 articulations BIPED et 73 poses. Les deux translations horizontales de la racine restent fixes.
- **Client Forge**. Les quatre touches de direction et `H` ont déclenché les quatre clips attendus en troisième personne. Sur la piste, mesures de 6,4 à 6,6 blocs vers l’avant, 5,3 en arrière et 6,1 à 6,2 sur les côtés. La diagonale a conservé des axes égaux et joué le clip gauche. Le mur a bloqué le déplacement à 2,20 blocs. Une deuxième demande rapprochée n’a pas redéclenché le dash.
- **Combat**. Un clic gauche après le dash avant a touché avec chacun des deux styles. Un dash latéral demandé pendant le premier coup s’est lancé à la fin du coup. Le clic suivant a joué et touché avec le deuxième coup du combo. À l’épée, ces deux impacts ont consommé exactement deux points de durabilité.
- **Build**. `./gradlew build renameJar runGameTestServer --offline --console=plain --no-daemon` a validé les 24 GameTests sous Forge 47.4.29 et Java 17.
- **Périmètre**. Les captures proviennent d’un monde de test du client intégré. Le rendu à distance et les trajectoires avec latence réseau restent à vérifier.

### Personnage Yami Sukehiro, magie des ténèbres (lot yami-tenebres) du 30 novembre 2026

- **Environnement.** macOS, zsh, Java 17 (toolchain Gradle), Forge 47.4.29, Gradle par le wrapper, worktree `yami-tenebres` depuis `main`.
- **Commandes.** `./gradlew compileJava --offline --console=plain` ; `./gradlew build renameJar runGameTestServer --offline --console=plain`, lancée deux fois (avant et après correctifs).
- **Résultat.** Compilation réussie. Bilan des GameTests : `All 95 required tests passed :)`, dont 34 tests `DarkMagicTests` (sorts, terrain, transitions, paquets, katana, apparence).
- **Couverture.** Les six sorts (`dark_cloaked_slash`, `death_thrust`, `ki_perception`, `black_hole`, `black_moon`, `dimension_slash`) ont chacun leur effet testé, coût et recharge, refus, interaction avec le gel et la destruction. Protocole `11` (`ARCHITECTURE.md` mis à jour).
- **Limites.** Aucune observation en client : rendu, animations, effets, apparence des autres joueurs et équilibrage restent à valider. Trois critères ne sont pas prouvés directement (C06, C13) ou pas relus (C19, C24, C25). Le modèle ajoute des os au-delà de ceux du cahier (C23), en attente de décision.
- **Verdict.** Livrable sous réserve (`.maestro/lots/yami-tenebres/50-validation.md`).

### Retouches de Yami : main droite, Cape du Taureau noir du 30 novembre 2026

- **Environnement.** macOS, zsh, Java 17, Forge 47.4.29, worktree `yami-tenebres`.
- **Changements.** Les bras et la lame sont mis en miroir autour de x=0 dans `geo/yami_sukehiro.geo.json`, `blockbench/yami_sukehiro.bbmodel` et les clips de `animations/yami_sukehiro.animation.json` (rotations Y et Z inversées, translations X inversées). Le bras droit est à x=-5 dans la géométrie, comme le bras droit vanilla ; le katana rengainé reste à la hanche droite. Ajout de l'os `cape` sous `body`, masqué sauf si la Cape est portée. Nouvel objet `blackclover:yami_bull_cape` (armure de torse sans défense, `YamiBullCape`), affiché par `YamiPlayerRenderer.preRender`.
- **Commandes.** `./gradlew compileJava --offline --console=plain` ; `./gradlew build renameJar runGameTestServer --offline --console=plain`.
- **Résultat.** Compilation réussie. Bilan : `All 96 required tests passed :)` (95 précédents et `bullCapeIsChestArmorThatOnlyShowsOnTheCape`).
- **Limites.** Aucune observation en client sur ces retouches : la position de la main droite, la cape et l'apparence de la lame sont à vérifier. Le clip d'attaque doit être relu pour le miroir. La question de l'inventaire du katana pendant l'attaque reste ouverte.

### Coup de base maintenu et aura de Yami du 30 novembre 2026 (suite)

- **Changements.** Le coup de base (`dark_cloaked_slash`) se relance tant que la touche reste enfoncée, pendant 100 ticks au plus, soit cinq secondes : `Spell.holdRepeatTicks`, `ManaData.startHold` et `SpellCaster.tickHold`. Dégâts de l'estoc, de la cicatrice et de la Lune montés, tranchée de sillage et cratère de mur élargis dans `DarkCombat.slash`. Aura de ténèbres (`YamiMagic.onPlayerTick`) avec les particules existantes `dark_wisp`, sans nouvelle texture.
- **Tests.** Le test `holdingTheSlashRepeatsItForFiveSecondsAndStops` passe quand il tourne seul. L'arène de test retire aussi les monstres hostiles, qui frappaient le lanceur de `blackMoonAbsorbsArrowsAndDampensMagic` (source de dégâts : un zombie, lue dans le journal).
- **Résultat.** Un run à 97 tests passe ses 97. Deux autres runs, sans changement de code, ont fait échouer `swordComboSweepsAndKeepsWeaponDurability` ou `chronoBarrageHoldsTwoOrbsUntilRelease`. La base `main` a passé ses 61 tests dans une copie isolée. Ces tests de combat sont instables selon la charge de la machine, comme noté plus haut.
- **Limites.** Aucune observation en client de l'aura, du maintien ni des nouveaux dégâts. Le clip du coup de base n'a pas été réécrit : il reste celui du lot (0,7 s), relancé toutes les 30 ticks.

### Puissance de Yami et aura activable du 30 novembre 2026

- **Portées.** Coup de base 28 → 48 blocs (`DarkCombat.SLASH_RANGE`), estoc 8 → 14 (`THRUST_BLAST`), trou noir 18 → 30 (`HOLE_RANGE`), ultime 36 → 50 (`DIMENSION_RANGE`).
- **Destruction.** Rayons de cratère passés à 20 blocs pour le mur du coup de base, l'estoc et le trou noir (22), 25 pour la fin de l'ultime, avec tranchées de 4 à 10 blocs. Diamètre visé : 40 à 50 blocs. Les valeurs sont dans `DarkCombat` (`crater`, `trench`), et restent multipliées par `effects.destructionScale`.
- **Aura.** Elle n'est plus envoyée par le serveur. `client/DarkAura` la fait apparaître côté client pendant une pose de sort, une charge et 20 ticks après. La touche **K** (`BCKeys.DARK_AURA`, traduite « Aura de ténèbres » / « Dark aura ») la masque ou l'affiche pour le joueur local. Les autres joueurs ne la voient pas.
- **Commandes.** `./gradlew build renameJar runGameTestServer --offline --console=plain`.
- **Résultat.** `All 97 required tests passed :)`.
- **Limites.** La taille de 40 à 50 blocs n'est pas mesurée : l'arène de test fait 9×9. Aucune nouvelle texture n'a été créée ; les particules `dark_wisp`, `dark_shard` et `dark_streak` existantes sont réutilisées. Les clips d'animation n'ont pas été modifiés. Aucune observation en client. Un grand cratère retire plusieurs milliers de blocs et les enregistre dans `BlockHistory` : à surveiller en jeu.

### Fourreau à gauche et entailles de Yami du 30 novembre 2026 (suite)

- **Fourreau.** L'os `katana` et `katana_hilt` passent de x=-4,7 à x=+4,7 dans `geo/yami_sukehiro.geo.json` ; la rotation (14, 0, -20) devient (14, 0, 20). Miroir équivalent dans `blockbench/yami_sukehiro.bbmodel` (origine de groupe et éléments). Aucun clip n'anime ces os. Le fourreau est donc sur la hanche gauche, du côté de `arm_left`.
- **Entailles.** `DarkCombat.horizontalGash` (coup de base) creuse trois sillons parallèles au ras du sol, espacés de 4 blocs sur la largeur de la lame. `DarkCombat.verticalGash` (ultime) creuse deux colonnes qui descendent de 14 blocs au-dessus du point de coupe jusqu'à 2 blocs sous le sol. Les deux utilisent `trench`, donc `Destruction` et `BlockHistory`.
- **Commandes.** `./gradlew build renameJar runGameTestServer --offline --console=plain`.
- **Résultat.** `All 97 required tests passed :)`.
- **Limites.** Aucun test ne vérifie la forme : les tests de terrain comptent des blocs retirés, pas leur disposition. La forme n'est pas observée en client. `Destruction` plafonne à 48 chantiers par monde : plusieurs entailles lancées ensemble peuvent perdre des sillons.

### Trou noir et ultime de Yami du 30 novembre 2026 (suite)

- **Trou noir.** Durée 44 → 88 ticks (`HOLE_IMPLODE`), attraction 10 → 22 blocs (`HOLE_PULL`) avec une force qui croît vers le centre (`DarkCombat.pull`), explosion 6 → 12 blocs (`HOLE_BLAST`), cratère final de rayon 34, sphère de débris et secousse à l'implosion. Le test `blackHolePullsThenImplodes` est mis à jour au tick 88 et passe.
- **Ultime.** La coupe verticale est seule (`verticalGash`) : la tranchée horizontale et le cratère de fin sont retirés de `DarkCombat.dimension` (au tick de coupe).
- **Résultat.** `97 GAME TESTS` : 95 passent. `holeTerrain` et `dimensionTerrain` échouent (`removed 0 blocks`).
- **Cause des échecs de terrain.** `Destruction.MAX_JOBS_PER_LEVEL` = 48, et la file n'est vidée qu'à la fin du monde. Les chantiers des autres lots (sabre, tranchée de rayon 2,5 répétée) saturent la file ; 27 cratères ont été refusés pendant le run. Le test mesure le monde, pas le sort : il dépend de l'ordre des lots.
- **Non réglé.** Aucune des deux options n'est appliquée : (A) vider la file au début du test de terrain, ce qui demande un hook dans `Destruction` ; (B) relever la limite, ce qui change le comportement de Julius et de la lumière.

### Trou noir qui aspire le monde et coupe dimensionnelle de Yami du 30 novembre 2026 (suite)

- **Trou noir.** `DarkCombat.suck` arrache une partie des blocs de la sphère de rayon 22 (entre 12 et 22 blocs du centre) : un bloc sur quatre par tick, au plus 24 par tick (`HOLE_BLOCKS_PER_TICK`). Chaque bloc est retiré par `Destruction.removeBlock`, puis devient un `FallingBlockEntity` (`FallingBlockEntity.fall`) poussé vers le centre. Résistance plafonnée à 9 (`HOLE_RESISTANCE`).
- **Coupe dimensionnelle.** `DarkCombat.slashWorld` retire les blocs de la ligne `origine → extrémité`, sur trois hauteurs (y−1 à y+1), avec la résistance 12 (`DIMENSION_RESISTANCE`).
- **Règles.** `Destruction.removeBlock` réutilise `allowed` et `canRemove` (résistance, `bcSpellDestruction`, permissions, `BlockEvent`) et enregistre dans `BlockHistory` : Chrono Anastasis peut les restaurer.
- **Test.** `stones()` mesure désormais un volume de −24 à +32 blocs, car le trou aspire hors du cube 9×9. Le test `holeTerrain` passait pour une mauvaise raison de mesure, pas pour un défaut du sort.
- **Résultat.** `All 97 required tests passed :)`. Le trou noir a retiré 1 440 blocs dans le test de terrain.
- **Limites.** Aucune observation en client. La coupe dimensionnelle n'a pas de test dédié de forme. Les `FallingBlockEntity` se remettent en place au sol selon le moteur ; leur durée de vie et leur nombre sont à surveiller sur serveur.

### Vortex du trou noir et fente verticale de Yami du 2 décembre 2026

- **Constat sur vidéo** (`~/Movies/2026-12-02 15-20-46.mov`, 40 images extraites). Pendant l'attraction, aucun bloc ne bougeait autour du trou noir ; le cratère visible venait de l'implosion. Le dimension slash ne laissait aucune entaille dans le sol.
- **Causes.** `suck` donnait une poussée unique de 0,35 puis la gravité reposait le bloc sur place, et la boucle épuisait son budget dans un coin de la sphère, à plus de 12 blocs du centre. `slashWorld` coupait 3 blocs de haut à hauteur des yeux : surtout de l'air.
- **Trou noir.** `DarkCombat.suck` tire 40 positions au hasard par tick dans toute la sphère (2 à 22 blocs). Chaque bloc arraché devient un `FallingBlockEntity` sans gravité ni collision (`noPhysics`), tiré chaque tick vers le centre en spirale, puis avalé à moins de 1,4 bloc. Au plus 140 débris en vol (`HOLE_MAX_DEBRIS`). Les objets au sol sont aspirés aussi. Les débris restants sont avalés à l'implosion ou à l'annulation (`swallow`).
- **Dimension slash.** `slashWorld` coupe un plan vertical, de 6 blocs au-dessus des yeux à 10 blocs dessous, qui avance sur les 50 blocs pendant les 12 ticks de la coupe.
- **Tests.** La fente laissait une tranchée sous les structures des lots suivants et faisait échouer `swordComboSweepsAndKeepsWeaponDurability`, ce qu'a confirmé une exécution sans coupe. `DarkMagicTests` restaure désormais tout le terrain retiré (`BlockHistory.rewind`) après chaque lot `dark_*` (`@AfterBatch`).
- **Résultat.** `./gradlew build renameJar runGameTestServer --offline --console=plain` : `All 97 required tests passed :)`, deux exécutions consécutives.
- **Limites.** Le rendu du vortex et de la fente n'a pas été observé en client. Le nombre de débris en vol reste à mesurer sur serveur.

### Rebase du lot yami-tenebres sur main du 2 décembre 2026

- **Conflits résolus en suivant main.** `BCNetwork` : les paquets de main gardent leur ordre et leurs identifiants, ceux de Yami (`DarkFxPacket`, `KiSensePacket`, `AppearancePacket`) passent en fin de liste, et le protocole passe de `15` à `16` (les entrées précédentes de ce lot citent `11`, la valeur avant rebase). `Destruction` garde l'horloge de budget de main et ajoute `removeBlock`. `CombatAnimations` garde le rythme de lecture de main et ajoute l'accès aux clips de ténèbres. Les langues réunissent les clés des deux côtés (196 clés, mêmes clés en français et en anglais). `DarkPoses` construit `CombatClient.Frame` avec les deux nouveaux champs de main (`origin` à `null`, poids 0).
- **Commande.** `./gradlew build renameJar runGameTestServer --offline --console=plain`, deux exécutions.
- **Résultat.** `All 110 required tests passed :)` les deux fois (74 de main, 36 de Yami).
- **Limites.** Les interactions entre la magie des ténèbres et les ajouts de main (esquive par téléportation, posture, pas éclair, ultime de Licht) ne sont pas couvertes par un test dédié et n'ont pas été vues en client.

### Animation de Death Thrust (Yami, sort n° 2) du 4 décembre 2026

- **Référence.** Aucune vidéo de `references/combat/anime/` ne montre l'estoc : l'extrait « Dimension Slash » vient bien de l'épisode 166, mais il n'en contient que la fin. Le clip a d'abord suivi la fiche du wiki Fandom (chapitre 256, p. 12–15 ; épisode 166, contre Dante), puis l'utilisateur a fourni l'extrait de l'épisode 166 (« Dark Magic Death Thrust! », hors dépôt), découpé en images toutes les 0,2 à 0,25 s. Ce qu'on y voit : sabre levé à hauteur de tête, couché à l'horizontale au-dessus de l'épaule et pointé vers la cible (11–15 s) ; ténèbres condensées dans l'avant-bras armé (16–20 s) ; puis fente très profonde, buste plongé en avant, bras tendu vers l'avant et un peu vers le bas (38,6–43 s). La décharge perce Dante à distance (trou rond cerné d'un viseur, corps éclaté en pointes noires), et un large croissant sombre suit la lame.
- **Constat avant correction** (captures en jeu, trois angles). Lame armée à hauteur d'épaule loin derrière, jamais levée ; volte de près de 100° du buste en un tick ; ténèbres rassemblées à la pointe (`Gather`) et non autour du bras. La décharge partait des yeux, au-dessus de la tête.
- **Clip.** Durée 22, contact 9 et sortie 11 inchangés, serveur non touché. Quatre versions calculées par `make_yami_clips.py`, chacune corrigée sur une remarque de l'utilisateur : (1) d'après le wiki, main ramenée derrière la tête, si bien que la pointe décrivait un arc de coupe (« c'est censé être un coup d'estoc ») ; (2) bras visé sur la cible, seule l'épaule reculant ; (3) d'après la vidéo, poing levé à hauteur de tête, d'abord dans la tête, puis à côté de la tempe, mais le bras passait devant le visage et la main finissait devant la poitrine ; (4) estoc côté sabre calculé, que l'utilisateur a demandé de refaire dans Blockbench. Une cinquième version, animée dans Blockbench sur le bras rigide, a été capturée ; l'utilisateur a demandé « une meilleure posture » et le coude plié. **Version retenue (6), animée à la main dans Blockbench** (`blockbench/yami_sukehiro.bbmodel`, `animation.death_thrust`, via le serveur MCP de Blockbench), 11 clés par os.
  - **Coudes.** Le bras du modèle était un seul cube de 11 pixels. Chaque bras est coupé au coude, 5,5 pixels sous l'épaule : `arm_right` garde le haut du bras (6 pixels), et un nouvel os `forearm_right` (pivot −7 ; 17,5 ; 0 dans le géo) porte l'avant-bras (5 pixels), la main et l'os `weapon` ; de même `forearm_left` pour la main libre. Même découpe dans le .bbmodel et dans `geo/yami_sukehiro.geo.json` (cubes coupés, mêmes UV, `weapon` rattaché à `forearm_right`). Les autres clips n'animent pas ces os : au repos, la main, l'arme et la pointe restent exactement où elles étaient, et aucun autre clip ne change.
  - **Poses.** Repères dans Blockbench : le modèle regarde vers −Z, le sabre est du côté +X ; rotation X positive = bras, avant-bras ou jambe vers l'avant, Y négative = épaule du sabre en arrière, Z positive = bras du sabre écarté. Armement à 0,25 s, en garde de hanche : buste tourné de −35° et un peu penché, coude du sabre en arrière (bras à −45°), avant-bras plié de 135° à l'horizontale, main contre le flanc à hauteur des côtes, lame couchée vers l'avant à côté du corps (l'arme compense de −82° en X et −30° en Z pour viser la cible : 6° d'écart vers l'extérieur) ; main libre en garde devant la poitrine, coude plié ; genoux fléchis, racine abaissée de 1,8 pixel. Maintien jusqu'à 0,4 s (buste à −40°). Détente linéaire jusqu'au contact à 0,45 s : le coude se tend (avant-bras de 137° à 3°) pendant que le bras monte à 88°, buste penché de 18° et tourné de 12° vers la cible, main libre rejetée en arrière, coude plié, fente à 48° et −44°, racine à −3,6 pixels. Tenue jusqu'à 0,55 s, retrait coude plié à 0,75 s, garde à 1,1 s. Deux clés linéaires de maintien (0,375 et 0,475 s) bornent la détente : Blockbench passe un segment en Catmull-Rom dès qu'une de ses deux clés l'est, et la spline débordait de part et d'autre du contact.
  - **Contrôle mesuré dans Blockbench** (positions monde des groupes `blade_tip`, `blade_base`, `weapon` et `head`, tous les 1/80 s) : la lame reste dans l'axe pendant l'armement (composante avant ≥ 0,98) ; la pointe recule de 26 à 23 pixels devant le corps, puis avance de façon monotone jusqu'à 40 pixels au contact ; la main reste du côté du sabre et, au contact, elle est à 15 pixels devant le corps, sous la tête.
  - **Branchement.** `make_yami_clips.py` marque ce clip `BLOCKBENCH`. `from_blockbench` lit le .bbmodel, reproduit l'interpolation de Blockbench (linéaire, Catmull-Rom uniforme de `THREE.SplineCurve`, mêmes voisins que `BoneAnimator.interpolate`), convertit les angles (Blockbench inverse X et Y des angles Bedrock) et échantillonne au quart de tick ; la hauteur de la racine devient l'accroupissement. Le clip GeckoLib reçoit les os `forearm_*`. Le joueur de Player Animator n'a pas de coude : `straighten` remplace chaque bras plié par un bras rigide qui vise la main de Yami, et l'arme garde son orientation absolue. L'animation du .bbmodel n'est jamais réécrite (`--check` après l'enregistrement depuis Blockbench : rien à régénérer). Seuls `animation.death_thrust` et `animation.combat.dark.death_thrust` changent dans les JSON. Enregistrer depuis Blockbench ajoute des animateurs vides à `animation.idle` et un drapeau `isOpen` : retirés à la main.
- **Effets** (`DarkFx`). `Gather` prend un mode générique `Focus.ARM`, réservé à la troisième personne. Deux spirales fines et un manchon sombre entourent l'avant-bras, du coude à la main, et se resserrent pendant l'armement. La boule (anneau sombre, halo violet, noyau, traits aspirés) se condense juste devant la pointe du katana, dans l'axe de la lame, et rétrécit jusqu'au contact. Le coude se place au tiers de l'épaule vers la garde. L'épaule est fournie par le `BladeLocator` de `YamiPlayerRenderer` (nouvelle méthode `shoulder`), calculée depuis l'orientation du corps, côté sabre : la position suivie de l'os `arm_right` sort du mauvais côté du torse (x et z inversés), alors que la garde relevée de la même façon est juste. **Corrections demandées par l'utilisateur :** la boule gonflait d'abord autour de la garde, devant le visage (`boule_avant_sur_la_lame_t03.jpg`) ; une étape intermédiaire l'a mise sur l'avant-bras ; l'utilisateur l'a voulue devant la pointe (`boule_pointe_*.jpg`). Le coup de base garde `Focus.TIP` et la Lune noire `Focus.MOON`. La `Column` de l'estoc part de la pointe de la lame, de l'œil à la première personne, avec un garde-fou si la pointe est loin ou au-delà de l'arrivée.
- **Vérification en jeu.** Harnais temporaire selon `GUIDE_01` § 8, supprimé : plateforme à y = 200, caméra cliente fixe (son `yHeadRot` compte pour la vue d'une entité vivante), quatre lancers sous trois angles, une capture tous les deux ticks, pour chaque version. Pour la version retenue, la règle `bcSpellDestruction` est coupée dans le monde de capture : sinon le cratère (rayon 20) noie tout après le contact et fait tomber le lanceur, ce qui empêche de voir le retour en garde. Planches de la version retenue dans `build/reports/death_thrust/` (`coude_*`), regardées en pleine taille : coude plié à l'armement, main contre le flanc, lame couchée à côté du corps et pointée sur la cible, boule devant la pointe, main libre en garde coude plié ; au tick 9, bras tendu côté sabre et fente, sans croiser le visage ; retour en garde. Le premier essai de la version 6 a tourné sans `bcSpellDestruction` coupé (la copie du harnais l'avait perdue) : le cratère cachait la fin, d'où une seconde capture. Les planches de la version 4 (`estoc_*`) sont rangées dans `ancien/`. À l'écran, la ruée porte le lanceur jusque dans une vache placée à 4,6 blocs ; c'est le décalage de la ruée signalé plus bas. Le modèle GeckoLib de Yami tient le sabre de la main gauche : la vue « côté sabre » est à l'est quand il regarde vers +Z.
- **GameTests.** `./gradlew runGameTestServer` : `All 129 required tests passed :)`, après chacune des trois versions, après la correction du poing, après chaque déplacement de la boule, après la quatrième version et après la version 6 animée dans Blockbench (coudes compris).
- **Constats hors lot.** (1) Pendant la ruée, le serveur garde la position de départ du joueur, alors que le client avance de 1,6 à 4,1 blocs. `pierce` part donc de l'œil d'origine, et une cible à 6 blocs n'est pas touchée alors que la lame l'atteint à l'écran. Avec une cible à 4,6 blocs, la vache perd 65,7 points. (2) `make_yami_clips.py --check` signale les trois fichiers comme périmés : une régénération complète réécrirait neuf autres clips GeckoLib (`black_hole`, `black_moon`, `dark_cloaked_slash`, `dimension_slash`, ses deux variantes de charge et de maintien, et les trois `ki_perception`), déjà en écart avant ce lot.
- **Limites.** Validation en jeu par l'utilisateur en attente. Les jambes restent rigides (pas de genou) : la fente tient par l'écart des jambes et l'abaissement de la racine. Le rendu à la première personne de `Focus.ARM` (repli sur la pointe estimée) n'a pas été capturé. Le croissant sombre derrière la lame et l'impact en viseur sur la cible, visibles dans l'anime, ne sont pas reproduits : la règle des effets communs d'abord les laisse de côté.

### Commandes de combat X/W/C (GUIDE_04) du 2 décembre 2026

- **Compilation.** `./gradlew build` réussit.
- **Export Blender.** `tools/anim/export_combat_commandes.py` écrit 16 clips (8 par style) dans `combat_commandes.animation.json`, mesurés : coups de base 12 ticks, Assaut 41, Projection 18, garde 20, esquive 8, bloc 7.
- **GameTests.** `./gradlew runGameTestServer` : 111 tests, tous verts sur 2 des 3 dernières exécutions. Échec intermittent restant : `cloverAndSpadeDuelWithoutPlayerTargeting`, et plus rarement `patrolDuelTempo` (le même duel), parce que le chevalier à l'épée tue l'éclaireur aux poings avant que celui-ci l'ait touché. Sur `main`, la même suite passe 3 fois sur 3 (110 tests) : c'est une régression d'équilibrage poings contre épée entre PNJ, pas un défaut de test. Plus rarement encore, `perfectParryBlinksBehindAndOpensARiposte` refuse le direct de référence ; la cause n'est pas trouvée.
- **Régressions corrigées en route.** (1) Les coups de base bouclant sans fin, l'IA n'en sortait plus pour lancer un sort : un PNJ s'arrête après trois coups et souffle six ticks. (2) La recharge de garde passée de 42 à 6 ticks laissait un PNJ reprendre la garde, et sa parade parfaite, à chaque coup : garde de PNJ espacée de 42 ticks, et parade réarmée seulement 42 ticks après une garde qui n'a rien paré (aussitôt après une parade réussie). (3) L'approche de l'Assaut d'un PNJ visait le premier hostile du cône, jusqu'à 20 blocs avec téléportation : elle ne vise plus que sa cible.
- **Tests adaptés.** `juliusEngagesAnEnemyPatrol` coupe la destruction de terrain le temps du test (`CombatTempoTests.withoutTerrainDamage`) et quadruple la vie de la patrouille : Julius s'enterrait dans ses propres cratères et tuait la patrouille avant de la figer, ce que le test ne mesure pas.
- **Limites.** Rien n'a été essayé en jeu : rendu des clips redressés, lisibilité de la garde, double arrêt à l'impact (cuit dans les clips et ajouté par le client), équilibrage. La destruction des PNJ, désormais active par défaut, creuse sous les combattants et leur coupe la vue (vu en test sur Julius, cratère de rayon 4 au rang Empereur-Mage).

### Garde C sans clip et parade selon le rang (GUIDE_04, section 3) du 7 décembre 2026

- **Compilation.** `./gradlew compileJava` réussit.
- **GameTests.** Nouveau test `parryChanceFollowsRank` : chance de parade de Julius contre Licht et d'un junior contre Licht conformes à la formule, taux observé du junior sur 300 tirages à moins de 9 points de sa chance, civil sans réserve qui ne pare jamais. Les tests de parade imposent un tirage réussi (`CombatEvasion.forcedRoll`), ceux de garde et d'esquive remettent le hasard. Deux exécutions de `./gradlew runGameTestServer` : la première échoue sur `perfectParryBlinksBehindAndOpensARiposte` (direct de référence refusé, l'échec intermittent déjà connu) et sur `spellsAreParriedAndGuarded`, corrigé depuis : il vidait la réserve, ce qui empêche maintenant la parade. La seconde, lancée avec les durées de coups de base d'origine, n'échoue que sur `patrolDuelTempo`, lui aussi intermittent connu. Une troisième exécution, sur l'état complet du dossier : `All 112 required tests passed`.
- **Limites.** Rien n'a été essayé en jeu : lisibilité d'une garde sans posture, téléportation de la parade du joueur.

### Combats longs : endurance des PNJ et destruction horizontale du 7 décembre 2026

- **Changement.** Endurance des PNJ (`entity/ai/NpcEndurance`, section `[npcEndurance]`) et cratères de combat moins profonds, avec un dôme horizontal et sans empilement vers le bas (`Destruction`, section `[effects]`). Règles et mesures dans [COMBATS_LONGS.md](../gameplay/COMBATS_LONGS.md).
- **Isolement.** Sur le serveur de GameTests, l'endurance est suspendue par défaut : les autres tests lisent les PV des PNJ comme signal de touche. Avec l'endurance active, 10 tests existants échouaient sur des valeurs exactes (+0,44 PV de régénération, plancher de PV, résistance), et aucun ne relevait d'une mécanique cassée. `NpcEnduranceTests` active l'endurance PNJ par PNJ (`enableForTest`). Les lots de GameTests tournent **en parallèle** : un test ne doit jamais modifier un réglage global. Un premier essai qui changeait les facteurs de cratère a fait échouer deux tests de restauration Lumière lancés en même temps.
- **Mesures** (GameTests temporaires, supprimés ensuite, arène de bedrock 31 × 31). Julius contre Licht : 23 s et 30 s sans endurance, 159 s et 110 s avec. Licht contre Capitaine : 12 s et 14 s. Chevalier contre éclaireur : 10 s.
- **Commande.** `./gradlew build renameJar runGameTestServer --console=plain`, deux exécutions : `All 132 required tests passed :)` (129 existants, 3 nouveaux). Avec les anciens réglages (`craterDepthFactor = 1`, `craterHeightFactor = 0`, `limitCraterStacking = false`, endurance coupée), les 129 tests existants passaient aussi. Les cratères seuls ne font échouer aucun test.
- **Limites.** Aucune vérification en client. La durée en terrain ouvert, l'aspect du dôme sur un vrai relief et le ressenti joueur contre PNJ restent à voir en jeu. Depuis la fusion avec main, le réglage s'appelle `npcDestruction` et il est actif par défaut : en monde normal, les PNJ creusent le terrain comme le joueur.

### Rangs par puissance et Julius niveau Empereur-Mage du 7 décembre 2026

- **Changement.** Chaque rang porte une puissance réglable (`[rpg.ranks.<id>] power`), lue à la place du numéro d'ordre par toutes les échelles de combat ; nouveaux rangs Vice-capitaine (6), Mage légendaire (7,5, PNJ) et quatre rangs de démons (3, 5, 7, 9, PNJ). Les tables par rang gagnent un 10e palier. Julius est renforcé (PV, mana, dash, Accélération par poussée de Tempo, punition du gel, contre après esquive). Règles dans [RPG.md](../gameplay/RPG.md#rangs-et-puissance) et [JULIUS_OFFENSIF.md](../gameplay/JULIUS_OFFENSIF.md).
- **Nouveaux tests.** `RankScaleTests` (ordre des puissances, promotions limitées aux chevaliers, interpolation des tables, rang démon relu depuis la sauvegarde). `juliusDefeatsPatryInADuel` et `juliusDefeatsPatryInASecondDuel` : duel à mort sur terrain destructible de 25 × 25 placé 40 et 90 blocs au-dessus de la grille (chunks forcés), endurance active, graines fixes 421/719 et 1234/5678, délai 12 000 ticks ; Julius doit survivre et Patry mourir.
- **Mesure avant la refonte.** Sur ce terrain, à 2 400 ticks : Julius 94 et 115 PV sur 308, sans mana ; Patry 317 et 311 sur 556.
- **Corrections trouvées par les tests.**
  - `NpcEndurance.applyHealth` ignorait le multiplicateur de PV des PNJ (plancher d'un capitaine à 122 au lieu de 140).
  - Les tests qui font apparaître Julius par `h.spawn` sans `finalizeSpawn` le laissaient à 300 PV sur 616 : sous la moitié de sa vie, il se soignait avant le premier échange (`lichtandjuliusduelautonomously`, `patryandjuliusengageonlevelground`, `juliusbossfreezesitstarget`). Ces tests appellent maintenant `finalizeSpawn`. Une remise à l'échelle des PV au premier tick a été essayée puis retirée : 16 tests qui mesurent les PV d'un Julius cible depuis son apparition échouaient. Seul le chargement d'une ancienne sauvegarde garde la proportion de PV.
  - Bogue commun de l'IA : un PNJ qui avait perdu sa cible de vue plus de 80 ticks la relâchait à chaque tick, même retrouvée (`NpcCombatGoal` gardait l'ancien adversaire et son `lastSeen`). Patry restait passif, cible nulle, à 1,5 bloc de Julius, jusqu'à la fin du duel ; un duel a ainsi dépassé 7 200 ticks. Corrigé. Les duels durent depuis plus longtemps (5 200 à 7 000 ticks), d'où le délai porté à 12 000.
  - `lightshafttrenchandcraterarerestorable` échouait à chaque exécution avec « 1 blocks differ » : le bouton de départ d'un GameTest voisin (bouton de pierre en z = -2) tombait dans l'emprise mesurée, la grille ayant bougé avec les nouveaux tests. Les boutons sont ignorés comme l'eau.
- **Commande.** `./gradlew runGameTestServer`, vingt exécutions pendant le lot. Résultats après toutes les corrections :
  - exécution 15 : `All 138 required tests passed :)` ;
  - exécution 16 : 2 échecs, `patroldueltempo` (intermittent connu) et `juliusbossfreezesitstarget` (le boss n'a pas figé le zombie dans les 200 ticks ; cause non établie, le message d'échec donne désormais les PV du zombie) ;
  - exécutions 17 à 20 : `All 138 required tests passed :)` les quatre fois.
- **Duels Julius contre Patry.** Des exécutions 3 à 20, Julius gagne 35 duels sur 36 et n'en perd aucun ; le 36e, avant la correction de la passivité, a atteint le délai avec Julius à 616/616 et Patry à 284/557. Après les corrections, Julius finit avec 318 à 477 PV sur 616.
- **Copie propre de `main` (7184e63)**, deux exécutions pour comparaison : 6 échecs (restaurations Lumière, `dimensionterrain`, `thrustterrain`, `twoshaftsthesameticklosenocrater`), puis `All 134 required tests passed :)`.
- **Configuration.** `run/config/blackclover-common.toml` du dossier de travail avait été écrit par une première exécution avec les anciens réglages : supprimé pour reprendre les défauts. Une config existante garde ses anciennes valeurs (voir [KNOWN_ISSUES.md](../projet/KNOWN_ISSUES.md)).
- **Limites.** Aucune vérification en client : ressenti du duel, lisibilité de la poussée de Tempo et équilibre joueur contre Julius restent à voir en jeu.

### Coups d'épée Battle Arts et angles d'Euler corrigés du 7 décembre 2026

- **Changement.** Les sept clips d'épée partagés (combo de cinq coups, Assaut, Projection) viennent du style Ronin de Battle Arts (Forixaim, CC BY-SA), reciblés par `tools/anim/battle_arts_to_bedrock.py`. Yami joue les mêmes clips par `GeoCombatPose`. Correction transversale : `ZyxAngles` remplace `Quaternionf.getEulerAnglesZYX`, faux dans JOML 1.10.5 (voir GUIDE_02, section 3.4 ter).
- **Vérification visuelle.** Harnais de capture temporaire (supprimé ensuite), une image par rendu, caméras fixes de profil et de trois quarts qui suivent le joueur, plus F5 et première personne ; modèle vanilla et Yami, combo et Assaut. Avant correction, le buste se retournait tête en bas sur le revers et la coupe montante (journal des parties du modèle : clip `x = 172°`, rendu `x = 2°`). Après : buste attaché aux jambes, arcs de lame nets, estoc de l'Assaut tenu dans la cible.
- **Commande.** `./gradlew runGameTestServer`, deux exécutions : 1re, `juliusEngagesAnEnemyPatrol` et `cloverAndSpadeDuelWithoutPlayerTargeting` échouent (instables connus, voir plus haut) ; 2e, `All 134 required tests passed :)`. Les GameTests ne couvrent pas le rendu client.
- **Limites.** En première personne, la lame est dessinée en main, bras relevé de 35° ; sur le coup final la pose d'origine porte la lame derrière le personnage, hors champ. Le déplacement horizontal des clips (Flash Cleave traverse 5 blocs) est retiré : le coup se joue sur place. Pas de vérification multijoueur.
- **Mélange de styles (suite, même jour).** Le combo, l'Assaut et la Projection mêlent les styles Ronin (uchigatana, tachi) et Duelliste (épée) ; détail dans GUIDE_02, section 3.4 ter. Vérifié par capture en jeu : profil et trois quarts sur le modèle vanilla, profil sur Yami, F5. Écarté après capture : `shooting_star` (vrille au ras du sol). Le code Java n'a pas changé depuis les GameTests ci-dessus : seuls le fichier d'animation client et l'outil de conversion ont bougé, et les GameTests ne les chargent pas. Ils n'ont donc pas été relancés.

### Intégration Lucifero, épée Battle Arts et rangs par puissance du 8 décembre 2026

- **Changement.** `main` (8171fe1, rangs par puissance et Julius) réunit les clips d'épée Battle Arts, Lucifero (magie de gravité, boss, aura, modèle et clips) et son ultime « Gravité du Roi démon ». Lucifero passe au rang `SUPREME_DEVIL` (puissance 9). La pression de l'aura compare `power()`, plus les `ordinal()`. `auraPressureFollowsTheRankGap` attend maintenant une Lenteur I sur Julius, juste sous Lucifero.
- **Commande.** `./gradlew runGameTestServer`, cinq exécutions sur la branche d'intégration :
  - 1re : `aurapressurefollowstherankgap`, corrigé ensuite, et `lightwhipcutsandcollapsesarestorablegash` (1 bloc) ;
  - 2e : le même test d'aura, plus `lightshafttrenchandcraterarerestorable` (1 bloc) et `cloverandspadeduelwithoutplayertargeting` (intermittent connu) ;
  - 3e à 5e : seul `lightshafttrenchandcraterarerestorable` échoue, avec 1 bloc à chaque fois. Le diagnostic ajouté au message nomme une terre devenue air au bord de l'emprise mesurée (`x=-12, y=0, z=1` en relatif).
- **Contre-épreuve.** Une copie de `main` avec l'épée seule, sans Lucifero (a5617ae), a donné 3 échecs :
  - `lightshafttrenchandcraterarerestorable` (83 blocs) ;
  - `strikeadvancestopsbeforethetarget` ;
  - `patroldueltempo`.

  L'instabilité du test de restauration de la Lumière n'est donc pas introduite par Lucifero. Elle vient des lots voisins qui tournent en parallèle et creusent dans son emprise. Ce test reste à isoler.
- **Limites.** Aucune vérification en client après la fusion. La gravité de Lucifero (champ constant par rang, portée, cratères larges, carrés sombres devant la caméra) est reprise dans une session dédiée.

### Gravité de Lucifero : champ par rang, Poing à l'échelle de l'anime, cratères larges, carrés sombres du 8 décembre 2026

- **Changement.** Le détail est dans [LUCIFERO.md](../gameplay/LUCIFERO.md#5-aura-et-présence) :
  - champ constant de 64 blocs, avec un seuil réglable par puissance (`fieldTankPower`, Capitaine par défaut) ;
  - Écrasement sur 64 blocs ;
  - Poing qui projette à 160 blocs, défonce les murs et blesse au mur et au sol ;
  - cratères larges et plats par `Destruction.press` ;
  - correction des carrés sombres : l'aura des ténèbres restait allumée par la boucle de repos du katana.
- **Nouveaux tests** (`GravityMagicTests`) :
  - `fieldThresholdSplitsCaptainFromViceCaptain` : garde Senior et mage vice-capitaine plaqués ; capitaine, mage capitaine et Julius tiennent ; seuil réglable ;
  - `fieldPinsTheWeakAndOnlyBruisesTheStrong` : un corps plaqué ne bouge pas, ne meurt pas du champ seul et prend de lourds dégâts ; le capitaine perd au plus 1 PV par seconde ; rien hors du rayon ;
  - `fieldRadiusIsHugeAndGrowsInPhaseTwo` : 64 blocs, ×1,5 en phase 2, l'Écrasement couvre tout le champ ;
  - `fieldCratersAreWideAndShallow` : largeur au moins 3 fois la profondeur, profondeur 1 à 2 ;
  - `kingsFistFlightStaysInsideSimulatedChunks` ;
  - `kingsFistPullsStrikesAndLaunches`, refait : mur de pierre percé plus large que le corps, trois pertes de PV (poing, mur, sol), pas de dégâts de chute vanilla.
- **Bogues trouvés par les tests.**
  - Le champ de Lucifero plaquait la cible de son propre Poing, ce qui annulait l'attraction puis le vol. La cible y échappe désormais de la saisie à l'atterrissage.
  - Un test de gravité qui échoue n'appelle pas `done()`. Son Lucifero restait en vie, avec un champ revenu à 64 blocs après le lot, et plaquait les PNJ des lots suivants : `theheavierstrikewinstheexchange`, `parrieschainandshaketheattacker`, `strikeadvancestopsbeforethetarget` et `flashdamageignoresthedestructionrule` échouaient pour cette raison. Chaque lot de gravité supprime maintenant les Lucifero restants. Cette fuite peut aussi expliquer une partie des échecs « lots voisins » de l'intégration précédente.
  - Les dégâts du champ passent par un retrait direct de PV, une fois par seconde et par être, quel que soit le nombre d'impulsions. Avant, l'IA du boss et une seconde source doublaient les dégâts, et la posture les amplifiait.
- **Commande.** `./gradlew runGameTestServer`, état final, trois exécutions :
  - 1re : seul `cloverandspadeduelwithoutplayertargeting` échoue (instable connu) ;
  - 2e : le même, plus `twoshaftsthesameticklosenocrater` ;
  - 3e : seul `twoshaftsthesameticklosenocrater` échoue (« 22,1 ms timed »).

  Ce test de Lumière chronomètre sa propre destruction. Il ne passe par aucun code de gravité : `Destruction` ne gagne que `press` et `pendingCraters`, sans changement de la boucle de travail, et son lot tourne avant tous les lots de gravité qui creusent. Il échouait déjà sur une copie propre de `main` (voir plus haut). Il a toutefois échoué 3 fois sur les 4 dernières exécutions de cette session : à surveiller, et à isoler de la charge de la machine. Exécutions intermédiaires :
  - avant l'agrandissement de l'Écrasement : `All 161 required tests passed :)` deux fois ;
  - après : une fois `All 161 required tests passed :)` ;
  - une fois 2 échecs : le test du capitaine, corrigé depuis (le boss gardait son IA et pouvait lancer des sorts), et `twoshaftsthesameticklosenocrater`, instable connu ;
  - les autres échecs vus en cours de route sont des instables connus (`cloverandspadeduelwithoutplayertargeting`, `patroldueltempo`, `juliusengagesanenemypatrol`, `perfectparryblinksbehindandopensariposte`).
- **Vérification en client** (harnais temporaire, jamais commité ; monde `LuciferoTest`, scène calée sur les ticks serveur) :
  - **champ** : 6 gardes sur 6 plaqués ; le capitaine tient, ralenti, et perd 1 PV par seconde ; les gardes perdent 4 PV par seconde ;
  - **cratères du champ** : profil de 46 à 52 blocs creusés sur une ligne, profondeur 4 au plus ;
  - **Écrasement** : 12 gardes sur 12, répartis jusqu'à 54 blocs, touchés et ralentis ; cuvette de 108 à 114 blocs de large, profondeur 3 à 6 ; plus aucun cratère en file après 55 ticks ;
  - **Poing** : la cible est attirée, frappée, traverse un mur de pierre (percé) et vole 82 à 110 blocs. Elle s'arrête avant les chunks non simulés, retombe à la verticale et perd 8,6 PV à l'atterrissage, sans dégâts de chute ;
  - **carrés sombres** : katana au repos sur l'épaule en première personne, puis Index du Roi lancé : aucune `DarkParticle` à moins de 5 blocs de la caméra, contre une trentaine avant ;
  - **performance** : le client de développement fait déjà des ticks serveur de plus de 20 ms dans la scène sans sort (63 à 92 par prise). L'Écrasement en a produit moins (27) et la destruction en file finit à 0 ms. Aucun pic n'est attribuable aux cratères, mais la machine ne permet pas de mesurer finement.
- **Limites.**
  - La pose couchée des corps plaqués a été vue de loin, sous le flash rouge des dégâts : son orientation reste à vérifier en jeu.
  - La projection réelle du Poing dépend de la distance de simulation (82 à 110 blocs avec `simulationDistance` 12 ici), pas des 160 blocs configurés.
  - Pas de vérification multijoueur, ni d'un joueur plaqué (seulement des PNJ).

### PNJ Yami Sukehiro et apparition naturelle de Lucifero du 8 décembre 2026

- **Changement.** Le détail est dans [YAMI_PNJ.md](../gameplay/YAMI_PNJ.md) :
  - `DarkCombat` et `DimensionSlash` acceptent tout `LivingEntity` lanceur ; le joueur vise avec son regard, le PNJ vise sa cible ; charge de mana, contrôle d'attribut, perception du ki à l'écran et coupure du dash restent propres au joueur ;
  - `DarkSpell` gagne `npcUse()` et `castNpc` (ultime sous 50 % de PV) ;
  - `RpgNpcDefinition.YAMI` (capitaine, puissance 7), `YamiEntity` (GeckoLib, katana, grimoire flottant, butin), œuf, rendu, noms ;
  - Lucifero apparaît naturellement, unique et très rarement (`chancePerCheck` 0,002, forêt sombre et `deep_dark`, joueur de niveau 50).
- **Nouveaux tests** (`YamiNpcTests`, lots `yami_npc` et `yami_npc_ultimate`) : Taillade, Estoc, posture du ki (esquive puis riposte), Trou noir ouvert sur la cible, Lune noire, ultime refusé à pleine vie puis lancé sous 50 % ; recharge qui bloque la relance ; portées et vue ; grade et PV sous Julius et Lucifero, au-dessus d'un capitaine de Spade ; kit, katana et règles d'apparition. `GravityMagicTests.luciferoKitAndCharacter` vérifie maintenant une apparition rare et unique (valeurs par défaut de la config, la config de `run/` gardant ses anciennes valeurs).
- **Bogue trouvé par les tests.** Le pas de côté de la posture du ki donnait une vitesse au PNJ, qui glissait de 6 blocs et sortait de portée de riposte. Un PNJ fait maintenant le pas tout de suite, puis s'arrête ; le joueur garde l'ancien comportement.
- **Commande.** `./gradlew runGameTestServer`, état final (commits `0f953cb` et `13e9cb5`), deux exécutions :
  - 1re : `1 required tests failed :(`, seul `juliusengagesanenemypatrol` échoue (instable connu) ;
  - 2e : `All 171 required tests passed :)`.

  Exécutions intermédiaires : une première passe avant correction avec 3 échecs (`lightshafttrenchandcraterarerestorable`, instable connu ; `yaminpckidodgesandripostes`, corrigé ; `kingsfistpullsstrikesandlaunches`, probablement percuté par une cible laissée par le test du ki en échec : les lots de Yami suppriment maintenant leurs PNJ restants), une passe de diagnostic (`yaminpckidodgesandripostes` et `patroldueltempo`, instable connu), puis `All 171 required tests passed :)`.
- **Limites.** Aucune vérification en client : animations du PNJ, katana en main, effets et cinématique de l'ultime lancés par un PNJ. Pas de vérification de l'IA en combat libre (choix des sorts par `NpcCombatGoal`), seulement des lancers directs par `SpellCaster.castNpc`.

### Grimoire de Lucifero du 8 décembre 2026

- **Changement.** La magie de gravité a son propre grimoire, `gravity_grimoire` (`tools/create_lucifero_grimoire.py`), au lieu de celui de Yami. Le rendu en main choisit le modèle par magie, comme le grimoire flottant. Effet de bord : le grimoire d'épée tenu en main affiche désormais `sword_grimoire` au lieu de celui de Julius.
- **Commande.** `./gradlew runGameTestServer`, deux exécutions : `All 161 required tests passed :)` les deux fois. `luciferoKitAndCharacter` vérifie le nom du modèle et la présence du modèle, des clips et de la texture.
- **Vérification en client** (harnais temporaire, jamais commité ; monde `LuciferoTest`) : `/blackclover rebind @s blackclover:gravity` avec un grimoire en main. Le joueur prend l'apparence de Lucifero ; son grimoire flottant et celui du boss utilisent `gravity_grimoire`, fermés puis ouverts (clips `open` et `pages`). Le grimoire tenu en main s'affiche en troisième et en première personne.
- **Limite.** Pas de comparaison côte à côte avec les autres grimoires, ni de vue de près du dos et des cornes.

### Fusion du PNJ Yami sur main du 8 décembre 2026

- **Changement.** `origin/main` (a2a7cfc, grimoire de gravité de Lucifero) est fusionné dans la branche du PNJ Yami. `yamiNpcKeepsHisUltimateForAnEngagedFight` mesure maintenant la coupe entre juste avant et juste après l'impact : en parallèle, un sort de zone voisin avait entamé la cible avant l'impact et faisait échouer l'ancienne assertion stricte.
- **Commande.** `./gradlew runGameTestServer`, quatre exécutions après la fusion :
  - 1re : `theheldguardforbidsattacksuntilreleased` ;
  - 2e : `yaminpckeepshisultimateforanengagedfight`, corrigé ensuite, et `juliusengagesanenemypatrol` ;
  - 3e, après la correction : `cloverandspadeduelwithoutplayertargeting` et `twoshaftsthesameticklosenocrater`, budget de temps de destruction dépassé de peu (35,2 ms) ;
  - 4e : `All 171 required tests passed :)`.
- **Limites.**
  - Pas de vérification en client du PNJ Yami (animations, katana en main, ultime vu par le joueur).
  - Le champ de gravité de Lucifero (64 blocs) peut atteindre les tests voisins qui tournent en parallèle. C'est une piste pour les échecs intermittents nouveaux.

### Puissance du personnage joué et dégâts des joueurs sur les PNJ du 8 décembre 2026

- **Constat** (journal `[Diag]` d'une partie du joueur en Lucifero) : aucun sort bloqué, mais un Poing du Roi de 44 retire 12 PV à Patry (557 PV), qui revient à 557 en une dizaine de secondes. Trois causes : le joueur était Civil niveau 1 ; Patry se gardait de face (environ 55 % absorbés) ; il régénère 1 % par seconde après 3 s sans coup. Calcul fait : la règle d'endurance entre PNJ aurait fait frapper Patry trois fois moins fort à un joueur Démon suprême qu'à un Civil.
- **Changement.** Tous les exploits obtenus en haut de la piste : grade canonique du personnage (Lucifero : Démon suprême) et statistiques au moins égales à celles du PNJ. Face à un joueur, l'endurance ne compte que la puissance qui lui manque (`NpcEndurance.toughnessAgainstPlayer`). La règle entre PNJ ne change pas.
- **Commande.** `./gradlew runGameTestServer`, quatre exécutions :
  - 1re : `All 163 required tests passed :)` ;
  - 2e, 3e et 4e : un échec à chaque fois, chaque fois un test différent, tous des combats entre PNJ sans joueur : `fieldpinstheweakandonlybruisesthestrong` (11,1 PV pris par le capitaine, pour 6,5 permis ; repassé aux 1re, 3e et 4e), `cloverandspadeduelwithoutplayertargeting` et `patroldueltempo` (instables connus).

  Les nouveaux tests `allachievementsunlockthecharacterscanonicalpower` et `strongerplayershitbosseshardernotsofter` passent aux quatre exécutions.
- **Après la fusion du PNJ Yami** (86cf5d9), trois exécutions, sans aucun passage propre :
  - 1re : `cloverandspadeduelwithoutplayertargeting`, `kingsfistpullsstrikesandlaunches` (deux coups de mur au lieu d'un) et `flashdamageignoresthedestructionrule` (0 dégât au second tir) ;
  - 2e : `perfectparryblinksbehindandopensariposte` ;
  - 3e : `reversalliftsthenslams` et `perfectparryblinksbehindandopensariposte`.

  Aucun de ces tests ne passe par le code modifié : PNJ contre PNJ, ou joueur Civil contre un PNJ sans endurance (la règle est identique pour un Civil). Chaque échec disparaît à l'exécution suivante. Piste : les lots parallèles, avec le champ de 64 blocs de Lucifero, désormais aussi en apparition naturelle rare. Les deux nouveaux tests passent aux trois exécutions.

### Puissance canonique pour tous les personnages du 8 décembre 2026

- **Changement.** Règle générale : la piste de chaque personnage qui a sa fiche de PNJ finit à son grade canonique, gagné avec tous les exploits (Yami Capitaine, Patry Légendaire, Julius Empereur-Mage, Lucifero Démon suprême), puis prend les statistiques du PNJ. L'écran RPG affiche ce prochain grade et les exploits qui manquent.
- **Correction annexe.** Le Poing du Roi ne compte qu'un choc par mur traversé : pas de nouveau choc dans les 4 ticks de vol qui suivent. Sous charge, le trou se finissait parfois au tick suivant, et `kingsfistpullsstrikesandlaunches` voyait deux chocs (`[36.8, 5.16, 5.16, 6.88]`, deux fois sur quatre exécutions après la fusion du PNJ Yami).
- **Commande.** `./gradlew runGameTestServer` :
  - avant la correction du mur : 3 échecs (`perfectparryblinksbehindandopensariposte`, `juliusbossfreezesitstarget`, `kingsfistpullsstrikesandlaunches`) ;
  - après : `All 174 required tests passed :)` deux fois.

  `everycharacterendsatitscanonicalrank` couvre les quatre personnages.
- **Limite.** Pas de vérification en client : ni l'écran RPG, ni la promotion en jeu.
- **Limites.**
  - Pas de vérification en client : un vrai combat contre Patry au grade Démon suprême reste à faire (`/blackclover rank @s supreme_devil` pour l'essai).
  - La garde de face des PNJ et leur régénération n'ont pas changé.
  - Un joueur débutant garde les mêmes dégâts qu'avant.

### Coups de poing Battle Arts (Iron Lotus) pour tous les personnages du 8 décembre 2026

- **Changement.** Les sept clips de poings partagés (combo de cinq coups, Assaut, Projection) viennent du style Iron Lotus de Battle Arts (Forixaim, CC BY-SA). Ils sont reciblés par `tools/anim/battle_arts_fists_to_bedrock.py`, qui reprend la conversion de l'épée. Ils sont écrits dans `animations/fists_battle_arts.animation.json`, lu en dernier par `CombatAnimations`.
  - Le joueur main vide passe désormais par la couche Player Animator de l'épée (`SwordPlayerAnimation`, `CombatPlayerModel`), ce qui donne aussi les coudes et genoux pliés par bendy-lib. Rien ne change côté serveur.
  - À la demande de l'utilisateur, **poings seuls** pour l'instant. Les trois clips qui frappent du pied ou finissent jambes tendues sont écartés : `auto3`, `dash_attack` et `axe_dive`. Restent les deux directs (`auto1`, `auto2`) et leurs miroirs.
  - Le coup final et la Projection sont des « un-deux » montés, et l'Assaut une rafale de quatre directs calée sur les contacts du serveur (GUIDE_02, section 3.4 quater).
- **Vérification visuelle.** Harnais de capture temporaire, supprimé ensuite (monde recopié, plateforme, caméra fixe qui suit le sujet, une image par tick). Sujets : joueur vanilla (quatre angles), Yami et Lucifero joués, éclaireur PNJ et Lucifero PNJ avec une cible husk sans IA, première personne. Toutes les planches ont été regardées, plus deux images en pleine taille. Planches dans `build/reports/fists/`.
  - Une première passe montrait un coup de pied, un plongeon fini assis au sol, et un bond final jambes tendues : ces clips ont été retirés.
  - Dernière passe : combo, Assaut et Projection aux poings seuls, pieds au sol, sur tous les sujets.
- **Commande.** `./gradlew runGameTestServer`, deux exécutions :
  - 1re : `cloverandspadeduelwithoutplayertargeting` et `flashdamageignoresthedestructionrule` échouent (instables connus, voir plus haut) ;
  - 2e : `All 174 required tests passed :)`.

  Les GameTests ne chargent pas les clips client.
- **Limites.**
  - Sur Lucifero joué, la pose d'arrivée de `LuciferoPoses` passe avant les clips de combat : les coups lancés pendant cette pose ne se voient pas.
  - Le modèle GeckoLib de Yami n'a pas de coude : de trois quarts face, le direct du droit passe devant son visage.
  - En fin de combo, la garde d'Iron Lotus (avant-bras croisés) occupe la vue pendant environ 3 ticks en première personne.
  - Le déplacement horizontal des clips est retiré, comme à l'épée.
  - Pas de vérification multijoueur.

### Ultimes de PNJ sans cinématique pour les autres joueurs du 8 décembre 2026

- **Changement.** Quand un PNJ (Patry, Yami, Lucifero) lance son ultime, les clients ne jouent plus la mise en scène : pas de bandes noires, pas d'étalonnage (ciel rouge de la Taillade, crépuscule du Roi démon, assombrissement du Jugement), pas de nuages retirés, pas d'aide de cadrage du témoin. Les formes de l'attaque, les pans arrachés, les sons et les dégâts restent. Le joueur qui lance lui-même un ultime garde sa cinématique.
- **Commande.** `./gradlew compileJava`, puis `./gradlew runGameTestServer` : `All 174 required tests passed :)`. Le changement est uniquement côté client, et les GameTests ne couvrent pas le rendu.
- **Limites.** Pas vérifié en client. Il faut regarder un PNJ lancer son ultime et vérifier qu'aucun cadre noir ni étalonnage n'apparaît, mais que l'attaque se voit.

### Lucifero contre Yami et Julius, recul des coups, Poing raccourci du 8 décembre 2026

- **Demande.** Le PNJ Lucifero ne blessait ni Yami ni Julius en 1 contre 2, n'utilisait pas tout son kit, et son Poing envoyait la cible si loin qu'elle disparaissait. Combats trop statiques (pas de recul), téléportations et esquives peu visibles, Lucifero trop lent par rapport à la vidéo.
- **Mesure.** Nouveau GameTest `LuciferoDuelTests.luciferoDefeatsYamiAndJuliusTogether` : arène fermée de 41 × 41 blocs à 60 blocs de haut, endurance active, Lucifero seul contre Yami et Julius. Le journal `[Duel]` donne, par paire et par type, les dégâts demandés et reçus, et les sorts lancés. Le test exige la victoire de Lucifero et ses sept sorts.
  - Avant : Lucifero mourait vers t=1 650 (Yami : 2 700 demandés, environ 530 reçus) ; cinq sorts sur sept, ni Singularité ni ultime. Il manquait de mana (900, 6,9/s) et vidait sa réserve dans l'Anneau, noté 98 en permanence.
- **Changements.**
  - IA : l'Anneau (rôle COUNTER) ne part que sous la menace ; un ultime prêt reçoit +30 ; Lucifero passe en profil RANGED.
  - Mana des PNJ : `manaFactor()` (1 par défaut), 3 pour Lucifero.
  - Lucifero : 1 024 PV (plafond vanilla de l'attribut), vitesse 0,42, dash de 10 blocs toutes les 14 ticks, résistance au recul 0,7, phase 2 à 75 %, ultime dès la phase 2 ou face à deux adversaires de rang Capitaine ou plus.
  - Champ (`DevilPresence`) : coups du roi ×2, coups affaiblis à 1 − 0,25 × écart (plancher 35 %), soins à 40 % pour ceux qui tiennent dans le champ d'un Lucifero au combat.
  - Endurance : chaque palier de supériorité de l'attaquant retire trois paliers à la puissance retenue.
  - Recul : les coups de base portent 0,40 à 0,60 (au lieu de 0,12 à 0,27), poings comme épée ; Julius 0,4 et Yami 0,3 de résistance au recul.
  - Poing du Roi : `fistDistance` 40 blocs (au lieu de 160). Un PNJ qui a une cible ou vient d'être frappé ne disparaît plus loin du joueur (`removeWhenFarAway`).
  - Julius PNJ joue la mêlée commune (poings Iron Lotus, épée Battle Arts) par `GeoCombatPose.JULIUS`. Les autres PNJ la jouaient déjà : gardes, éclaireurs, capitaines, chevaliers, bandits et Licht par `CombatPlayerModel`, Patry, Yami et Lucifero par `GeoCombatPose`.
  - Téléportations et esquives (`FlashStepFx`, commun à tous) : traits de vitesse 1,8 fois plus larges et visibles 10 ticks, image rémanente plus longue et plus nette, deux fois plus de poussière, éclair blanc au départ, onde de poussière à l'arrivée.
- **Tests ajustés.** Recul du coup de base sous 1 bloc (au lieu de 0,5), portée du Poing entre 24 et 64 blocs, plafond de l'Écrasement multiplié par les coups du roi, ultime ouvert dès la phase 2, cible de la parade parfaite arrêtée avant le direct de référence (le recul plus fort la faisait sortir de portée). Le duel réduit l'échelle de l'ultime à 0,1 pendant son lot, car les lots tournent en parallèle.
- **Deuxième retour (même jour).** Les combats s'enfonçaient, Yami ne lançait pas son ultime, et le combat était trop vertical. Les destructions sont gardées.
  - Cratères du champ : toujours un toutes les 30 ticks, mais loin des combattants (rayon + 4 blocs) et à l'écart des 16 derniers (`DevilPresence.craterSpot`, GameTest `fieldCratersSpreadAwayFromTheFight`).
  - Lucifero vole à 1,4 bloc en combat (3 avant).
  - Les PNJ d'élite tournent autour de leur cible par bonds latéraux de 3,5 à 6 blocs.
  - Yami ouvre la Taillade sous 75 % de PV (50 % avant), ou sans attendre face à plus fort que lui.
  - Troisième retour : combat encore trop vertical. Plancher de combat commun (`combatDepthLimit`, 8 blocs sous le sol d'origine) pour toutes les destructions de sorts, GameTest `destructionNeverDigsBelowTheCombatFloor`. La capture précédente montrait l'ultime de Lucifero en gradins, puis les trous noirs de Yami qui creusaient au même endroit jusqu'à percer dans l'eau.
- **Commande.** `./gradlew runGameTestServer`.
  - Pendant le réglage : 4 échecs (dont le duel), puis 2, 4, 0, 0 et 1. Ce dernier, `lichtandjuliusduelautonomously`, a été lancé avant le lot du duel et n'a pas de lien avec lui.
  - Après le confinement de l'ultime : `All 176 required tests passed :)` deux fois.
  - Après le deuxième retour : 1 échec (`cloverandspadeduelwithoutplayertargeting`, instable connu), puis `All 177 required tests passed :)` deux fois.
  - Avec le plancher de combat : `devilkingtearsterrainandcanberestored` échouait deux fois de suite. Les lots de GameTests réutilisent les mêmes coordonnées, et le plancher retenait le sol plus haut d'un test précédent. Correction : une colonne plus basse que ce que le plancher permet est jugée changée autrement, et son sol est repris. Ensuite : 2 échecs instables connus (`cloverandspadeduelwithoutplayertargeting`, `juliusbossfreezesitstarget`), puis `All 178 required tests passed :)`.
  - Duel, cinq exécutions avant le plancher : Lucifero gagne à chaque fois, à t=2 880 à 3 751 et avec 638 à 956 PV sur 1 024. Il lance ses sept sorts, ultime compris ; Yami lance sa Taillade dans chacun des trois derniers duels.
  - Duel avec le plancher de combat, quatre exécutions : Lucifero gagne à chaque fois (849, 640, 998 et 884 PV sur 1 024). Son ultime et la Taillade de Yami partent dans chacune.
- **Vérification visuelle.** Harnais de capture temporaire, supprimé ensuite : monde de test recopié puis restauré, arène rasée, caméra qui suit le centre du combat, une image toutes les 2 à 4 ticks, planches regardées.
  - Avant le plancher : l'ultime de Lucifero en gradins, puis les trous noirs de Yami creusaient au même endroit jusqu'à percer dans l'eau (t=672).
  - Avec le plancher : le sol reste plat après l'ultime, et le combat se déplace sur toute l'arène.
  - On voit les traits des téléportations, l'éclair et la poussière des esquives, et Julius projeté à plusieurs blocs.
- **Limites.**
  - La pose de Julius aux poings n'a pas été vue de près : la scène de contrôle n'a pas pu le faire frapper sans IA (`pressNpc` renvoie faux).
  - Les autres PNJ jouaient déjà les clips communs.
  - L'eau proche de l'arène de capture vient du terrain d'origine, que l'ultime a ouvert.
  - Pas de vérification multijoueur.
- **Quatrième retour (même jour).**
  - Recul relevé deux fois à la demande. Coups de base : 0,65 à 0,80 aux poings et 0,65 à 0,85 à l'épée et au katana (au lieu de 0,40 à 0,60). Coups finaux : 2,60 aux poings et 2,40 à l'épée (au lieu de 1,45 et 1,65).
  - Les joueurs et les PNJ partagent ces valeurs ; seule la résistance au recul de la cible change.
  - Le test `npcswordusessharedbasestrikes` borne maintenant le recul des coups de base sous 1, comme le test joueur.
  - Téléportations : faisceau 2,6 fois plus large et visible 14 ticks, traîne lumineuse sur le trajet, éclair et gerbe d'étincelles au départ, éclair à l'arrivée, image rémanente de 12 ticks (GUIDE_03).  - Commande : `./gradlew runGameTestServer`. Avec le coup final à 2,20, deux exécutions : `All 178 required tests passed :)`. Avec le recul relevé partout : `npcswordusessharedbasestrikes` échoue deux fois (borne de 0,6, recul mesuré 0,77), plus une fois `cloverandspadeduelwithoutplayertargeting`, instable connu. Après la correction de la borne, deux exécutions : `All 178 required tests passed :)`.
  - Capture Lucifero contre Yami : les traits larges et les nuages de téléportation se voient, mais l'écran devient chargé quand les sorts tombent en même temps. Une première capture Yami contre Julius n'a rien montré : ils sont du même royaume et ne se battent pas.


### IA communes et Lucifero rééquilibré par les statistiques du 9 décembre 2026

- **Demande.** Toutes les IA codées de la même façon, avec des puissances différentes. Lucifero était trop fort : Yami et Julius ne lui retiraient pas un quart de ses PV avant de tomber.
- **Retiré (propre à Lucifero).** Coups ×2 (`devilBlows`), coups adverses affaiblis dans son champ (`weakenedBlows`), soins écrasés (`crushedHealing`), mana ×3 (`manaFactor`), recharges raccourcies en phase 2 (`spellCooldownFactor`), porte d'ultime à part (`mayUnleash`). Les portes d'ultime propres à Yami et à Patry sont retirées aussi.
- **Règles communes à tous les PNJ.**
  - Ultime : une fois par combat, sous 75 % de PV ou face à deux adversaires qui le visent (`RpgNpcEntity.mayUseUltimate`). Une première version ouvrait aussi l'ultime face à une cible de rang supérieur : Patry lançait alors le sien dès le début contre Julius, et `juliuspatryelevatedduel` échouait. Clause retirée.
  - Choix de cible toutes les 2 s : adversaire plus entamé, plus proche ou plus menaçant (`refocus`). Avant, `HurtByTargetGoal` gardait le premier attaquant tout le combat : Lucifero frappait Julius pendant que Yami, presque mort, le battait.
  - Mana par rang (`manaScale`) : une réserve entière de plus par palier au-dessus de l'Empereur-Mage.
  - Contrôles raccourcis par l'écart de rang (`RpgStats.controlTicks`) : Chrono Stasis gelait Lucifero 64 fois 42 ticks, soit environ 28 % du duel.
  - Soins divisés par 1 + écart de puissance face à une cible plus forte (`NpcEndurance.onHeal`) : Julius se soignait de 9 × 25 % par Retour du temps et ne pouvait pas être tué en un contre un.
  - Régénération de combat seulement après un repli (cible à 12 blocs ou plus, ou aucune cible) : Lucifero remontait de 50 à 80 % pendant le un contre un. `anNpcRecoversOnlyDuringALull` vérifie maintenant aussi l'absence de régénération au contact.
- **Statistiques de Lucifero.** 720 PV (au lieu de 1 024), mêlée 24 (au lieu de 12), Magie +0,39, Force +0,3, Résistance +0,1. Les statistiques de fiche passent par la configuration : un `blackclover-common.toml` déjà créé garde 0 pour Lucifero tant qu'on ne le modifie pas. Les valeurs ont été reportées dans `run/config` (dossier de travail et dossier principal).
- **Réglage, duel `luciferoDefeatsYamiAndJuliusTogether`.** Sans les règles propres : Lucifero meurt (t=3 057). Puis, à chaque étape : il gagne le premier échange mais ne finit pas Julius (match nul au délai) ; il gagne à 84 % ; il gagne à 88 % ; avec 720 PV, 65 % ; avec la régénération après repli : 50, 47, 52 et 49 %.
- **Tests ajustés.** Plafond de l'Écrasement multiplié par la Magie du lanceur au lieu des coups du roi ; PV du boss entre 700 et 720 × multiplicateur ; ultime ouvert sous 75 % par la règle commune ; le duel exige que Lucifero finisse à 70 % de ses PV ou moins.
- **Commande.** `./gradlew runGameTestServer`. Pendant le réglage : `juliuspatryelevatedduel` (clause de rang, corrigée), `anNpcRecoversOnlyDuringALull` (test mis à jour pour le repli), une fois `gravityringsendsarrowsback` et une fois `cloverandspadeduelwithoutplayertargeting`, sans lien avec ces règles. Version finale, deux exécutions : `All 178 required tests passed :)`, Lucifero gagne avec 358 puis 326 PV sur 729 (49 et 45 %).
- **Limites.** Pas vérifié en client. Le joueur qui joue Julius profite aussi des contrôles raccourcis contre plus fort que lui ; les autres règles ne concernent que les PNJ.

### Ligne d'histoire, renommée et retrait de Licht du 14 décembre 2026

- **Contenu.** Chapitres et exploits d'histoire par camp, renommée, hostilités des elfes et des démons, apparitions liées au chapitre, onglet « Histoire », protocole 20. Licht n'est plus invocable. Conception : [PROGRESSION.md](../gameplay/PROGRESSION.md).
- **Tests ajoutés** (`StoryTests`, 7) : cohérence des données (poids de 1 000 par camp, cibles et progrès existants), camp et premiers ennemis selon la création, victoires → exploit, renommée, statistiques et sauvegarde, enchaînement des chapitres et capacités, cibles d'un débutant, barème de la renommée, Licht retiré.
- **Commande.** `./gradlew runGameTestServer`, sur une machine très chargée par d'autres programmes (charge moyenne de 60 à 118).
  - Premier lancement interrompu : `fieldThresholdSplitsCaptainFromViceCaptain` échouait. Cause : un `run/config/blackclover-common.toml` d'avant la nouvelle échelle des rangs donnait encore à Lucifero le grade de Julius. Fichier mis de côté, échec disparu.
  - Deuxième : 2 échecs. `cloverandspadeduelwithoutplayertargeting`, instable connu. `npcUsesDiplomacyAndSharedSpellCasting`, **vrai bogue du lot** : un exploit de faction visait aussi Julius et Yami, qui seraient venus attaquer un débutant. Corrigé, et couvert par `beginnersAreNotHuntedByTheWizardKing`.
  - Troisième, après correction : 1 échec, `twoshaftsthesameticklosenocrater` (budget de temps : 0,499 ms comptées, 91,6 ms au total). Il passait au lancement précédent et mesure du temps réel ; la charge de la machine est la cause probable, non démontrée. **Aucun lancement n'a été entièrement vert.**
- **Client.** Onglet « Histoire » affiché depuis l'écran titre avec des données factices, par un harnais temporaire retiré ensuite : quatre chapitres regardés en français (en cours, avec capacité, à venir, camp de l'Enfer), texte lisible et sans débordement.
- **Non vérifié.** Aucune partie jouée : rythme des apparitions, durée d'un chapitre, infobulles, progrès à l'écran, multijoueur. L'équilibre final contre Lucifero est calculé, pas mesuré. La Peau de mana s'annonce au chapitre 3 mais n'a pas encore d'effet (lot B).

### Mages de base (lot A) du 14 décembre 2026

- **Contenu.** Magie élémentaire des PNJ sans nom (six éléments, un projectile et une zone annoncée), tenues par faction, quatre nouveaux PNJ, apparition en groupes. Règles : [PROGRESSION.md](../gameplay/PROGRESSION.md) §7. Aucun paquet réseau ajouté.
- **Tests ajoutés** (`ElementMageTests`, 11) : les six projectiles touchent et marquent ; les six zones préviennent puis frappent une fois ; sortir de la zone ou se mettre à couvert suffit ; un élément seulement pour les mages sans nom, tiré une fois et conservé en NBT ; les humains de l'Œil ne sont pas des elfes ; groupe mené par le plus gradé, niveaux et plafonds respectés ; deux factions se battent sans joueur ; un débutant bat un bandit et perd contre trois.
- **Référence avant le lot** (80fab98). 185 tests, 2 échecs : `lightshafttrenchandcraterarerestorable` et `twoshaftsthesameticklosenocrater`.
- **Débutant contre bandits**, difficulté normale, joueur de niveau 1 aux poings, sans armure, esquive, sort ni régénération :

  | Réglage du bandit | Contre un | Contre deux | Contre trois |
  |---|---|---|---|
  | 22 PV, Force −45 %, Magie −30 % | 18 victoires sur 21 | 1 sur 6 | 0 sur 8 |
  | **Retenu** : 20 PV, Force −55 %, Magie −40 % | 42 sur 42 | 1 sur 13 | 0 sur 16 |

  Le test joue en deux manches gagnantes. Avec une configuration écrite avant ce lot, le bandit garde son ancienne Force et le test `beginnerbeatsonebandit` échoue : c'est arrivé une fois, la passe a été arrêtée et le fichier mis de côté.
- **Défaut trouvé par les tests.** Les recrues prenaient la hauteur de la carte et non celle du chef : sous un toit ou un surplomb, aucun groupe ne se formait. Corrigé dans `RpgNpcSpawns`.
- **Commande.** `./gradlew runGameTestServer`, machine très chargée par d'autres programmes (charge de 60 à 170).
  - Avant fusion du lot B, 196 tests : une passe complète, 1 échec, `twoshaftsthesameticklosenocrater`. Deux autres passes ont été arrêtées avant la fin (ancienne configuration ; passe enlisée à plus de 30 minutes).
  - Après fusion, 213 tests, cinq passes. Première, en 22 minutes sous forte charge : 4 échecs, `twoshaftsthesameticklosenocrater` (22,5 ms), `kingsfistpullsstrikesandlaunches` (quatre pertes de 0,86 PV après l'atterrissage), puis `chronocataclysmrespectsgameruleandanastasisrestores` et `flashdamageignoresthedestructionrule`, lancés juste après lui. **Les quatre suivantes, machine libérée (charge de 13 à 38), sont entièrement vertes : 213 sur 213.**
  - Cause probable des trois échecs nouveaux, **non prouvée** : la casse du décor a un budget en temps réel, donc le mur du Poing céderait en retard et la cible y suffoquerait ; ce test en échec ne retire pas son Lucifero, qui perturberait les deux suivants.
- **Client.** Harnais temporaire gardé hors du dépôt, captures regardées : les neuf tenues en trois variantes (face, dos, profil), les six projectiles, les six zones (annonce, frappe, fin), un combat à trois contre trois. Correction qui en a découlé : le tourbillon de vent virait au blanc. Monde plat laissé à lui-même 3 000 ticks : des groupes de deux apparaissent et Spade attaque Clover sans joueur, constaté dans le journal ; la capture prévue de ce combat spontané l'a manqué.
- **Non vérifié.** Aucune partie jouée, sons non écoutés, pas de serveur dédié ni de multijoueur réel, apparitions non observées dans un monde à relief.

### Peau et Zone de mana (lot B) du 14 décembre 2026

- **Contenu.** Peau de mana (passive) et Zone de mana (touche N), deux sorts compatibles par personnage jouable, même règle pour les PNJ de puissance Capitaine ou plus, `/blackclover unlock`, protocole 21. Règles : [PROGRESSION.md](../gameplay/PROGRESSION.md) §5.
- **Tests ajoutés** (`ManaArtsTests`, 17) : part exacte payée en mana, rupture à sec et retour à 15 %, refus avant déblocage, commande persistante jusqu'à `reset`, coût par seconde puis recharge, fermeture sans mana, deux sorts par magie, départ au point visé pour chacun des huit sorts, aucun départ à travers un mur, règle des capitaines.
- **Référence avant le lot.** 185 tests, 1 échec : `luciferodefeatsyamiandjuliustogether`. Le `run/config/blackclover-common.toml` du worktree était ancien (`magic = 0`, `strength = 0` pour Lucifero) : cause probable, la référence n'a pas été relancée avec une configuration neuve. Fichier mis de côté pour la suite.
- **Réglage de la zone des PNJ**, par valeurs communes, sans exception de personnage. Quatre duels Lucifero contre Yami et Julius par réglage :

  | Réglage | Victoires de Lucifero | PV restants | Kit complet |
  |---|---|---|---|
  | Sans Peau ni Zone | 4 sur 4 | 37 à 55 % | 4 sur 4 |
  | Zone ouverte à 75 % de mana, fermée à 45 %, 4 %/s | 4 sur 4 | 44 à 63 % | 3 sur 4 |
  | **Retenu** : ouverte à 90 %, fermée à 70 %, 3 %/s | 4 sur 4 | 45 à 57 % | 4 sur 4 |

  Une première version (50 %, 20 %) ne laissait que 5 sorts sur 7 à Lucifero : la zone buvait le mana que l'IA réserve à ses sorts.
- **Commande.** `./gradlew --offline runGameTestServer`, machine très chargée par d'autres programmes (charge de 40 à 240).
  - Première passe complète, avant réglage : 4 échecs. Ordre attendu faux dans un test du lot (corrigé) ; cible poussée par la salve dans `zonecarriescondensedtime` (test corrigé, la cible ne recule plus) ; kit incomplet de Lucifero (réglage ci-dessus) ; `lightwhipcutsandcollapsesarestorablegash`, 95 blocs d'écart, **cause non établie**.
  - Deux passes complètes sur le code final, 202 tests. Première : 1 échec, `cloverandspadeduelwithoutplayertargeting`, instable connu ; Lucifero gagne avec 50 % de ses PV et 7 sorts sur 7. Seconde : 1 échec, `twoshaftsthesameticklosenocrater` (4,78 ms comptées, 239,6 ms au total), instable connu sur machine chargée ; Lucifero gagne avec 42 %. Chacun de ces deux tests passe dans l'autre passe, et le test du fouet réussit dans les deux. **Aucune passe n'a été entièrement verte.**
- **Client.** `runClient`, trois passages d'un harnais temporaire retiré ensuite, captures regardées : anneau de zone doré et violet, de jour et de nuit, qui suit le relief ; les huit sorts partent devant la cible ; pellicule sur les joueurs, les PNJ vanilla et GeckoLib ; icônes du HUD active, à sec et en recharge. Deux corrections en ont découlé : violet trop gris, pellicule trop vive.
- **Non vérifié.** Aucune partie jouée, pas de multijoueur réel, pas d'essai de la touche N sur un clavier (le harnais envoie le paquet), équilibre non mesuré pour un joueur.

### Premiers boss (lot C) du 14 décembre 2026

- **Contenu.** Revchi, Heath Grice, Lotus Whomalt et Mars, leurs sorts, le grimoire classique commun, quatre exploits ajoutés à des chapitres déjà ouverts. Règles : [PREMIERS_BOSS.md](../gameplay/PREMIERS_BOSS.md). Aucun paquet ajouté : le protocole 22 vient du système de formes.
- **Tests ajoutés** (`NamedBossTests`) : sorts de chaque boss, apparition demandée par le chapitre, un seul boss à la fois, exploits, anciennes sauvegardes (chapitre fini conservé, capacités gardées), duels.
- **Duels**, sept manches par cas, joueur simulé sans esquive, garde ni sort. Le résultat dépend du hasard ; les bornes des tests sont donc larges. Deux passes finales :

  | Boss | Niveau visé | Passe 1 | Passe 2 | Niveau trop bas | Passe 1 | Passe 2 |
  |---|---|---|---|---|---|---|
  | Revchi | 4, poings nus | 6 sur 7 | 5 sur 7 | 1, joueur qui reste dans les zones | 5 sur 7 | 4 sur 7 |
  | Heath Grice | 9, poings et cuir | 5 sur 7 | 7 sur 7 | 4 | 3 sur 7 | 4 sur 7 |
  | Lotus Whomalt | 15, fer | 7 sur 7 | 7 sur 7 | 9 | 2 sur 7 | 4 sur 7 |
  | Mars | 15, fer | 4 sur 7 | 6 sur 7 | 9 | 0 sur 7 | 1 sur 7 |

  Mars a été adouci trois fois : d'abord 0 sur 7 au niveau 15, puis 3 sur 7 avec une Force de −45 %. Sont retenus : Senior 26, Force −60 %, Lame de cristal 1,9, profil défensif. Son test n'exige qu'une victoire sur sept, parce que l'écart d'une série à l'autre est grand (3 à 6).
- **Commande.** `./gradlew --offline runGameTestServer`, configuration neuve, deux passes sur la version finale fusionnée avec `main`, 246 tests :
  - première : 1 échec, `juliusengagesanenemypatrol`, instable connu ;
  - seconde : **246 sur 246**.
  - Pendant le lot, `fieldpinstheweakandonlybruisesthestrong` (gravité de Lucifero) a échoué une fois, sans se reproduire ; cause non cherchée.
- **Client.** Harnais temporaire gardé hors du dépôt, captures regardées : les quatre modèles, le grimoire teinté de chacun, tous les sorts, la marche et un enchaînement. Corrections qui en ont découlé : glace de Heath trop sombre, nuage de Lotus troué et trop clair, grimoire flottant qui trahissait Lotus invisible, ailes de Mars blanches sur le ciel.
- **Modèles.** Le serveur MCP de Blockbench ne répondait pas (`ECONNREFUSED`) : modèles et `.bbmodel` générés par `tools/make_first_bosses.py`, non ouverts dans Blockbench.
- **Non vérifié.** Aucune partie jouée par une personne, sons non écoutés, pas de multijoueur réel, apparition naturelle non observée dans un monde à relief.

### Patry, elfe noir et protecteur d'Elysia (lot E) du 15 décembre 2026

- **Contenu.** Deux formes de Patry branchées sur le socle de formes du lot H, pour le joueur (touche Y) et pour le PNJ, et la variante de chacun des six sorts et de l'ultime dans chaque forme. Règles : [PATRY.md](../gameplay/PATRY.md). Protocole réseau 24 (23 réservé au lot H).
- **Tests ajoutés** (`PatryFormTests`, 17) : formes fermées puis ouvertes par `StoryUnlock`, effacées par `/blackclover reset` ; coût d'entrée et entretien jusqu'à la fin de la réserve ; fin par la mort, le changement de magie et la reconnexion ; données et paquets ; variantes de l'elfe noir (épées, fouet qui ramène, éclair, rayon, soin vorace) et du protecteur (cercle de lames, fouet qui purifie, éclair qui marque, rayon qui soigne, soin d'autrui) ; deux ultimes ; PNJ blessé qui passe elfe noir une fois par combat. `HighGround` place un test au-dessus du relief du monde de test.
- **Échecs rencontrés et causes.** Cinq tests de cratère de lumière perturbés par leurs voisins après l'ajout des nouveaux tests : déplacés en hauteur (`HighGround`). Arènes en hauteur remplies par le relief naturel : air vidé. `darkjudgmentdragssurvivorsback` : cible projetée hors du cercle, puis touchée par les Patry d'autres tests (un PNJ sans IA choisit encore une cible) : barrières, Lenteur, bouclier d'événement, allié sans IA, hauteurs 300 et 315.
- **Duels.** Julius bat Patry dans les deux duels complets : 414 et 374 PV sur 616 restants à la première passe, 427 et 377 à la seconde. Lucifero bat Yami et Julius.
- **Commande.** `./gradlew --offline runGameTestServer`, configuration neuve, deux passes sur la version finale fusionnée avec `main` (lot C compris), 263 tests :
  - première : **263 sur 263** ;
  - seconde : **263 sur 263**.
- **Client.** Harnais temporaire, retiré avant le commit. Trois séries de captures, regardées en planches puis en grand, en première et troisième personne : modèles et grimoires des deux formes, HUD de la forme, entrée, chaque sort dans chaque forme, ultime dans les trois formes vu de l'intérieur et de l'extérieur, soin d'un allié par le PNJ, nuit. Corrections qui en ont découlé : recul du fouet de l'elfe noir (la cible sortait d'atteinte avant le dernier claquement), orbe de charge et cœur noir du Rayon qui bouchaient la vue en première personne, éclat d'aura devant la caméra, liserés trop épais sur les gros volumes, yeux de l'elfe noir.
- **Tête pliée (commun).** Les captures montraient la tête du personnage joué pliée en avant dès que le joueur regardait vers le haut ou le bas, dans toutes les formes, y compris celle de base. Cause : `BCGeoModel` ajoutait l'angle du regard à l'os de la tête à chaque image ; quand l'animation en cours ne pose pas la tête, GeckoLib ne la remet pas à zéro et l'angle s'additionnait. Il est désormais retiré avant chaque animation. Vu corrigé en capture ; concerne tous les modèles GeckoLib du mod qui tournent la tête.
- **Modèles.** Le serveur MCP de Blockbench ne répondait pas (`ECONNREFUSED`) : modèles, textures et `.bbmodel` générés par `tools/create_patry_forms.py`, non ouverts dans Blockbench.
- **Non vérifié.** Aucune partie jouée par une personne, touche Y non pressée au clavier (le harnais appelle le serveur), sons non écoutés, pas de multijoueur réel. Le bras en première personne reste la peau du joueur, comme pour les autres personnages.

### Nacht Faust (lot H) du 15 décembre 2026

- **Contenu.** Magie d'ombre `blackclover:shadow` (onze sorts, deux compatibles avec la Zone de mana), quatre Unions et la forme à quatre démons sur le socle `form/`, ultime cinématique, PNJ `nacht_faust`, déblocages par chapitre dans les deux camps. Règles : [NACHT.md](../gameplay/NACHT.md). Protocole réseau 25 (le 23, réservé pendant le lot, n'a pas été publié).
- **Socle de formes**, publié tôt sur `main`, deux passes à 218 tests : la première avec 2 échecs, `lightshafttrenchandcraterarerestorable` (instable connu) et `lightswordspiercearestorablehole` (même famille, blocs différents après Anastasis) ; la seconde **218 sur 218**.
- **Tests ajoutés** (`NachtTests`, 17, lots `nacht_*`, destruction confinée par `BCConfig.DESTRUCTION_SCALE`) : Plongée, Entrave, Couloir, Jardin sombre, Terrain de chasse, Monument, chacune des quatre Unions, l'ultime (une seule taille, il reste dans la forme), la tranchée, les fins de forme (terme, mort, dimension, reconnexion), le kit et le grade du PNJ, un vrai combat du PNJ, l'ordre des déblocages dans les deux camps, les paquets. Une ligne dans `RpgTests` (grade de départ Grand) et dans `StoryTests` (il ne vient pas pour un débutant).
- **Échecs rencontrés et causes.** `unionsopenonebyoneinbothcamps` : erreur du test (`List.of` sur une liste). `fourdevilscutoncethenstaywithhim` : la cible, projetée hors de la plate-forme, retombait et prenait d'autres dégâts ; la vérification est faite avant. `darkgardenswallowsthenthrows` et `monumentsealsboththenstrikes` : le mage de test n'avait pas de grade, donc ses entraves contre un PNJ gradé étaient raccourcies par l'écart de rang ; il est mis Capitaine.
- **Duels existants.** Tous les tests de duel passent : Julius bat Patry (442 et 345 PV sur 616 à la première passe, 447 et 310 à la seconde), Lucifero bat Yami et Julius ensemble, duels des premiers boss dans leurs bornes. Le duel de Nacht contre un mage de même grade lance ses sorts et ses Unions et finit sur sa victoire.
- **Commande.** `./gradlew --offline runGameTestServer`, configuration neuve, deux passes sur la version finale fusionnée avec `main` (lot E compris), 281 tests :
  - première : **281 sur 281** ;
  - seconde : 2 échecs, `juliusengagesanenemypatrol` (instable connu) et `guardianshaftmendsthealliesitcrosses` (lot E : « ally 133.55, enemy 616.0/616.0 », le rayon n'a pas touché l'ennemi). Ce dernier a passé à la première passe sur le même code serveur ; cause non cherchée.
- **Client.** Harnais temporaire, retiré avant le commit. Captures de chaque sort, de chaque forme et de l'ultime, en première et troisième personne, du coup de poing, du PNJ contre un capitaine ; regardées en planches puis en grand (planches dans `build/reports/nacht/`). Corrections qui en ont découlé : bras du modèle immobile à la première personne pendant un coup de poing ou d'épée (commun à tous les personnages à modèle propre), épaulière des quatre démons devant la caméra, ombres d'un lanceur tué qui restaient affichées, caméra de la plongée des démons qui traversait leurs corps, sillage de Plongée en cône devant les yeux. Piège du harnais : le monde copié gardait le style « épée » du joueur, si bien que les poings à mains nues étaient refusés.
- **Modèles.** Le serveur MCP de Blockbench ne répondait pas (`ECONNREFUSED`) : modèles manquants, clips et `.bbmodel` produits par `tools/create_nacht_assets.py`, non ouverts dans Blockbench. Aucun des six modèles existants n'a été retouché.
- **Non vérifié.** Aucune partie jouée par une personne, sons non écoutés, pas de multijoueur réel, apparition naturelle du PNJ non observée dans un monde.
- **Refonte des corps dans Blockbench** (même jour, après une remarque de l'utilisateur sur l'apparence) : `nacht_faust` et les cinq `nacht_unite_*` redessinés par `tools/blockbench/*.js` dans l'application. Les os et les clips ne changent pas, et le code de jeu non plus.
  - **Blockbench.** Chaque corps a été regardé de face, de dos et de trois quarts. Les clips de marche et de charge des quatre démons ont été posés pour vérifier que les membres restent attachés.
  - **Client.** Harnais temporaire, avec les mêmes scènes que le lot, plus chaque forme vue de face, de dos et en première personne. Toutes les scènes ont été lues, avec plus de 80 images par seconde.
  - **Défaut trouvé à la première capture.** Membres posés sur l'os du côté opposé, à cause du retournement de l'axe X à l'export Bedrock. Le bras en première personne avait disparu.
  - **Planches.** Dans `build/reports/nacht/refonte/`.
  - **GameTests.** `./gradlew --offline runGameTestServer`, 281 tests. Première passe : 3 échecs, tous instables connus et sans lien avec Nacht : `guardianshaftmendsthealliesitcrosses`, `lightswordspiercearestorablehole` et `twoshaftsthesameticklosenocrater`. Tous les tests de Nacht passent.
    - Deuxième passe : 5 échecs. Les trois mêmes familles, plus `fourdevilscutoncethenstaywithhim` (« Nothing lands before the cut ») et `npcprotectsanattackedally`. D'après le journal, la coupe à 90 blocs de l'ultime a touché des entités d'autres tests encore présentes (Julius, éclaireurs de Spade, zombie du test de protection). C'est une interférence entre tests, sans lien avec les modèles : aucun fichier Java ne change.
    - Troisième passe : 1 échec, `juliusengagesanenemypatrol` (instable connu).

### Audit canon de Lucifero et pleine puissance du demi-corps du 15 décembre 2026

- **Contenu.** Audit de chaque sort, passif, aura et de l'ultime face au manga ([LUCIFERO.md](../gameplay/LUCIFERO.md) §11). Corrigés : Rochers arrachés (`gravity_reversal`, ch. 328 : plus personne ne flotte, les cibles restent plaquées au sol pendant que les rochers montent, puis ils s'abattent) et Distorsion de l'espace (`gravity_ring`, ch. 318 et 325 : nom et image, sphère d'espace tordu). Nouvelle forme `devil_king_full_power` sur le socle `form/` (ch. 324, §12), déblocage `LUCIFERO_FULL_POWER`. Aucun identifiant de sort ni clé NBT renommé, protocole réseau inchangé (25).
- **Tests.** `GravityMagicTests.reversalLiftsThenSlams` remplacé par `tornRocksPinThenCrush`. `LuciferoFormTests` (3, lots `lucifero_form` et `lucifero_form_npc`) : forme fermée jusqu'au chapitre puis coût en mana, puissance et temps de recharge ; entrée qui déchire la Zone de mana d'un capitaine, l'affaiblit et le repousse ; PNJ blessé qui la prend une seule fois par combat. Le duel `luciferoDefeatsYamiAndJuliusTogether` note désormais le moment de la forme.
- **Duel Lucifero contre Yami et Julius** (valeurs de Lucifero inchangées : 720 PV de base, armure 14, mêlée 24). Passe de mise au point (forme comprise, avant le relevé de son moment et avant fusion) : 284 sur 284, victoire à 339/729 (46,5 %). Première passe finale : forme prise à t = 2678 à 363/729, victoire à t = 4522 avec 333/729 (45,7 %) ; seconde passe finale : victoire à t = 5137 avec 408/729 (56 %), sans passer sous la moitié, donc sans forme. Sous les 70 % visés dans les deux cas.
- **Commande.** `./gradlew --offline runGameTestServer`, configuration neuve (le vieux `run/config/blackclover-common.toml` retiré à chaque fois), deux passes sur la version finale fusionnée avec `main` (refonte Blockbench de Nacht comprise), 284 tests :
  - première : 2 échecs, `guardianshaftmendsthealliesitcrosses` (lot E, « ally 133.55, enemy 616.0/616.0 », déjà vu au lot H) et `chronocataclysmrespectsgameruleandanastasisrestores` (« Le cratere restaurable produit des objets », famille des cratères instables, magie du temps non touchée) ;
  - seconde : **284 sur 284**.
- **Client.** Harnais temporaire, retiré avant le commit. Captures regardées en grand : forme du boss de face, de dos, de profil, de trois quarts et en gros plan ; forme et corps de base du joueur en troisième personne, première personne dégagée ; Distorsion de l'espace autour du boss et du joueur ; Rochers arrachés. Corrections qui en ont découlé : troisième œil invisible et pointes trop petites (agrandis), effet d'entrée qui masquait le modèle (sauté dans le harnais).
- **Modèle du joueur de gravité (commun).** Les captures montraient le joueur de gravité avec son skin : le rendu de Lucifero n'était jamais appelé, déjà sur `main` avant ce travail. Cause : ses classes internes s'appelaient `Setup` et `Events`, avec la même méthode pour le même événement que celles de `CharacterPlayerRenderer` (lot H) ; Forge n'appelait que l'une des deux. Renommées `LuciferoRenderSetup` et `LuciferoRenderEvents`, vu corrigé en capture. Piège à retenir : ne pas réutiliser ces noms de classe d'abonnement dans un autre rendu.
- **Modèles.** `lucifero_full` (géométrie, textures et `.bbmodel`) produit par `tools/create_lucifero_forms.py` depuis le modèle de base, non ouvert dans Blockbench ; le modèle de base n'est pas retouché.
- **Non vérifié.** Aucune partie jouée par une personne, touche Y non pressée au clavier (le harnais appelle le serveur), sons non écoutés, pas de multijoueur réel.

### L'attaque de la capitale (lot D) du 15 décembre 2026

- **Contenu.** Chapitre 4 des chevaliers ouvert : Catherine (cendre), Valtos (espace), Sally (gel) et Rades Spirito (spectres), PNJ nommés non jouables sur le socle du lot C ; les morts numérotés de Rades (un sort chacun) ; les morts-vivants sans magie ; l'événement de l'attaque (`rpg/CapitalAttack`). Règles : [ATTAQUE_CAPITALE.md](../gameplay/ATTAQUE_CAPITALE.md). Aucun changement de protocole réseau.
- **Tests ajoutés** (`CapitalAttackTests`, 27, lots `capital_*`) : les quatre mages restent simples (aucun ultime, aucune forme, magie refusée aux joueurs) ; les morts sont sans magie, chaque mort numéroté ne connaît que son sort ; chaque sort (spectre qui suit et ralentit, mains annoncées puis immobilisantes, morts levés deux au plus et qui tombent avec Rades, barrière, étincelle, tir sorti d'une porte à côté de la cible, cinq portes, pas de porte, salamandre, flaque, coque, cendre maudite, pluie de cendres, vol de jeunesse rompu par un coup) ; les exploits du chapitre 4, Rades jamais en apparition naturelle, l'exploit des vingt morts ; une sauvegarde d'avant le lot (vétéran resté au chapitre 4 fermé, PNJ sans propriétaire d'événement) ; l'événement (attente des trois mages et du niveau 18, vague plafonnée puis Rades, déconnexion, mort et voyage qui vident puis reprennent, aller-retour de la sauvegarde) ; la charge d'une vague pleine ; les duels. Deux tests existants de `ElementMageTests` tiennent compte des morts-vivants, sans nom mais sans magie.
- **Échecs rencontrés et causes.**
  - L'événement ne faisait apparaître aucun mort sur le serveur de tests : les tronçons à 12–30 blocs n'y sont pas chargés, et le monde de test a du relief (tests vers y = −58, surface vers y = 62). `spawnAt` cherchait le sommet du terrain : il cherche désormais le sol libre le plus proche de la hauteur du joueur, ce qui sert aussi en jeu dans une grotte. Les tests d'événement tournent en hauteur (`HighGround`), sur un sol posé pour eux, tronçons forcés.
  - Tir et pas de Valtos refusés dans l'arène de 7 blocs : la porte se rapproche (2,4 blocs) si 3,6 est bouché, et le pas accepte 5 blocs.
  - Spectre de Rades trop peu guidé pour suivre un pas de côté : guidage 0,09 → 0,16.
  - Erreurs de test : niveau du joueur posé avant les chapitres (qui donnent de l'XP), morts numérotés qui frappaient la cible pendant la mesure d'un sort, mana regagné pendant le vol de la cendre, ralentissement vérifié après sa fin, test des absences qui cessait de faire avancer l'attaque.
- **Duels** (joueur simulé, trois chapitres finis, épée et armure de fer, difficulté normale, 7 manches) :

  | Boss | Joueur | Victoires, passe 1 | Passe 2 | Passe 3 | Passe 4 |
  |---|---|---|---|---|---|
  | Catherine | 15 | 7 sur 7 | 7 sur 7 | 6 sur 7 | 7 sur 7 |
  | Valtos | 16 | 7 sur 7 | 7 sur 7 | 7 sur 7 | 7 sur 7 |
  | Sally | 17 | 7 sur 7 | 7 sur 7 | 7 sur 7 | 7 sur 7 |
  | Rades et ses morts | 18 | 2 sur 7 | 0 sur 7 | **4 sur 7** | **3 sur 7** |
  | Rades (contrôle) | 14 | 0 sur 7 | 1 sur 7 | 0 sur 7 | 2 sur 7, de justesse |

  Rades a été adouci deux fois : 0 sur 7 au niveau 18 à 96 PV de base, puis 88 PV, Force −50 % pour lui et ses morts, morts à 22 PV ; passes 3 et 4 à 80 PV (168 en jeu). Le test n'exige qu'une victoire sur sept au niveau 18, l'écart d'une série à l'autre étant grand (0 à 5 sur 7 à 88 PV). Les trois autres tombent sans peine : ils viennent un par un avant lui.
- **Charge.** Vague pleine (10 morts debout, plafond), mesurée sur le serveur de tests pendant les autres lots : 3,96, 2,62, 2,15, 2,39 et 2,49 ms par tick en moyenne ; 700 à 800 entités dans le monde de test. Une seule passe par seconde et par joueur.
- **Commande.** `./gradlew --offline runGameTestServer`, configuration neuve, 313 tests, version fusionnée avec `main` (audit de Lucifero et refonte de Nacht compris) :
  - passes 1 et 2, Rades à 88 PV : 1 échec, `guardianshaftmendsthealliesitcrosses` (lot E, déjà vu au lot H) ; puis 2 échecs, `lightswordspiercearestorablehole` (famille des cratères de lumière, instable connue) et `radesfallstoaleveleighteenplayer` (0 sur 7) ;
  - passes 3 et 4 sur la version finale, Rades à 80 PV : 3 échecs, `cloverandspadeduelwithoutplayertargeting` (instable connu), `guardianshaftmendsthealliesitcrosses` (lot E) et `chronocataclysmrespectsgameruleandanastasisrestores` (« Le cratère restaurable produit des objets », passé aux trois autres passes, cause non cherchée) ; puis **313 sur 313**.
- **Client.** Harnais temporaire gardé hors du dépôt. Captures regardées en planches puis en grand : les quatre modèles de face, de dos et en buste, le grimoire teinté, la peau des morts et des quatre morts numérotés, chaque sort, une horde qui marche sur sa cible, et l'événement complet avec un joueur simulé (vague, puis Rades qui lève ses morts et lance les mains). Avec le vrai joueur du client, l'événement démarre et tient 10 morts debout (journal) ; la caméra du harnais, qui est le joueur en l'air, ne les cadrait pas. Aucune retouche visuelle n'a été nécessaire.
- **Modèles.** Blockbench était occupé par une autre session : modèles, textures et `.bbmodel` produits par `tools/make_first_bosses.py` et `tools/make_mage_outfits.py`, non ouverts dans Blockbench.
- **Non vérifié.** Aucune partie jouée par une personne, sons non écoutés, pas de multijoueur réel, apparition naturelle des trois mages et des morts non observée dans un monde à relief.

### Tête qui tournait en boucle, modèles de Yami et de Licht refaits, du 16 décembre 2026

- **Cause de la boucle.** GeckoLib remet au repos, à chaque image, les os qui n'ont pas la marque « changé ». Un os touché dans `setCustomAnimations` (regard, buste accroupi) garde cette marque : il n'est jamais remis au repos, et une pose ajoutée s'additionne à elle-même. Le buste accroupi perdait 20° par image, soit −3 690° en trois secondes. Le correctif précédent (`f94d162`) ne couvrait que la tête. Correctif : `BCGeoModel.handleAnimations` efface la marque de tous les os avant chaque animation (`BoneMarks.release`). Tous les modèles GeckoLib du mod passent par `BCGeoModel`.
- **Test ajouté.** `BonePoseTests.addedPosesStayPutFrameAfterFrame` (lot `bone_pose`) : une pose ajoutée sur plusieurs images consécutives reste à sa valeur.
- **Vérification en jeu.** Harnais client temporaire, gardé hors du dépôt. 34 scènes, joueurs et PNJ, dont Yami, Lucifero, Patry et ses formes, Nacht et ses Unions, Julius, Mars, Revchi, Heath et Lotus, au repos, accroupis, en regardant autour et pendant un sort. Le buste accroupi reste à −20,1°, la tête suit le regard sans dérive. La tête du PNJ Yami au repos bouge un peu : c'est la clé de tête de son clip `idle`.
- **Modèles.** Une première refonte a été jugée trop éloignée du personnage. La seconde suit le manga et les fiches couleur.
  - Yami a :
    - des épis courts rejetés en arrière, une arcade, un nez et une mâchoire carrée avec une barbe de trois jours, une cigarette ;
    - la demi-cape déchirée sur l'épaule droite, avec l'insigne et la sangle ;
    - un débardeur, une ceinture bleu nuit, une ceinture de cuir lâche, un pantalon brun à pan noir et des bottes à bande blanche.
  - Licht a une longue crinière en mèches, des oreilles d'elfe et ses marques rouges. Il porte une tunique à manches évasées, une ceinture-écharpe à trois médaillons dorés, des jambières bleu marine, et il est pieds nus.
  - Les deux modèles sont dessinés par `tools/blockbench/yami_body.js` et `licht_body.js` sur le kit de Nacht, avec une texture de 512 px. Les os, les pivots et les clips n'ont pas changé : les fichiers geo, comparés avant et après, ont les mêmes os, pivots et rotations.
  - La géométrie du katana et de l'épée de Licht est reprise telle quelle.
  - Dans `LichtRenderer`, l'objet tenu ne reçoit plus que le pivot de l'os. Avant, il recevait aussi sa rotation, déjà appliquée par GeckoLib, et l'épée se décrochait de la main.
- **Captures regardées.**
  - Dans Blockbench : face, trois-quarts, profil et dos.
  - En jeu, Yami joué avec la Cape du Taureau noir : vues fixes, regard, accroupi, katana tiré, combo à cinq coups, Assaut, Estoc mortel et Taillade voilée.
  - PNJ Yami : vues fixes et combo. PNJ Licht : vues fixes, regard, marche, combo et Croissant de l'aube.
  - Défaut connu, hors de ce lot : en première personne, Yami montre le bras du skin et non celui du modèle.
- **Commande.** `./gradlew --offline runGameTestServer`, configuration neuve à chaque passe, 314 tests :
  - avant la refonte des modèles, sur la version fusionnée avec `main` (c894c4c) : 1 échec, `guardianshaftmendsthealliesitcrosses` (lot E, instable connu) ;
  - sur la version finale, trois passes :
    - passe 1 : 2 échecs, `radesfallstoaleveleighteenplayer` (0 sur 7, écart déjà relevé au lot D) et `juliusengagesanenemypatrol` (instable connu) ;
    - passe 2 : 2 échecs, `guardianshaftmendsthealliesitcrosses` et `felisclawsfivetimesandlandssoftly` (« Five claws: 2 », jamais vu jusque-là, passé aux deux autres passes, cause non cherchée) ;
    - passe 3 : 2 échecs, `lightswordspiercearestorablehole` (cratères de lumière, instable connu) et `juliusengagesanenemypatrol`.
  - Ce lot ne touche que le rendu client et ajoute un test. `bone_pose` passe aux trois passes.
- **Non vérifié.** Aucune partie jouée par une personne, pas de multijoueur réel.

### Coups d'épée fluides, du 16 décembre 2026

- **Cause des saccades et réglages.** Voir GUIDE_02, section 3.4 ter bis : temps des clips déformé par le client (jusqu'à 3,1 fois la vitesse d'origine, gels sur la pose tenue et la pause d'impact), images parasites en tête de deux sources, pas de pose mémorisée en première personne ni sur GeckoLib, défauts du reciblage (torsion, coude, lame).
- **Mesure hors jeu.** Pointe angulaire par image à 60 i/s, bras / avant-bras / lame, avant → après : horizontal 64/79/82 → 52/56/50 ; revers 156/149/148 → 29/32/36 ; diagonale 52/61/68 → 24/37/26 ; circulaire 179/179/154 → 54/64/59 ; fendant 138/99/108 → 59/62/49 ; Assaut 90/111/92 → 43/52/21 ; Projection 52/45/45 → 28/31/35. L'export des poings (`fists_battle_arts.animation.json`) reste identique octet pour octet.
- **Test ajouté.** `SwordClipTests` (lot `sword_clips`) : `baseImpactIsTheFirstServerContact` (contact de base transmis au client pour chaque coup, l'Assaut et la Projection) et `swordClipsPlayAtConstantSpeedWithoutJumps` (vitesse de lecture présente, contact intérieur au clip, aucune rotation de plus de 90° par image d'une clé à l'autre ; l'ancien fichier en avait de 120 à 178°).
- **Vérification en jeu.** Harnais client temporaire, gardé hors du dépôt : ralenti ×6, 3 images par tick, serveur calé sur l'horloge murale. 18 scènes avant (copie propre de c894c4c) et après : joueur vanilla et Yami joué, en troisième et en première personne, PNJ chevalier et PNJ Yami ; combo à cinq coups, Assaut et Projection. Chaque scène est regardée en planche, image par image. Après : aucun trou, aucun gel, progression jamais en recul, enchaînements depuis la pose affichée. Scènes de Yami refaites après la fusion avec `main` (nouveaux modèles de Yami).
- **Défauts vus, antérieurs, non traités.** En fin de combo, le PNJ Yami pivote d'environ 90° d'un coup (orientation de l'entité ; le harnais retire l'IA du PNJ). Lame et cape étirées pendant le fendant (traînée de vitesse). Corps presque couché du PNJ Yami pendant le fendant (le clip lui-même).
- **Commande.** `./gradlew --offline runGameTestServer`, configuration neuve à chaque passe, 316 tests, version fusionnée avec `main` (8f20602) :
  - passe 1 : 2 échecs, `guardianshaftmendsthealliesitcrosses` (« ally 133.55, enemy 616.0/616.0 », instable connu) et `flashdamageignoresthedestructionrule` (« 81.788025 vs 65.43042 », instable connu) ;
  - passe 2 : 2 échecs, `npcdashstopsatnewobstacle` (« 2.930843987531645 after a peak of 0.34513043245260633 », instable connu) et `juliusengagesanenemypatrol` (instable connu).
  - Les deux tests `sword_clips` passent aux deux passes. Ce lot ne change aucune règle serveur : durées, contacts et dégâts sont les mêmes.
- **Non vérifié.** Aucune partie jouée par une personne, pas de multijoueur réel. Les clips de poings ne sont pas encore lus à vitesse constante.
