# Vérification complète du mod

Chaîne de validation de `docs/technique/TESTING.md`, du contrôle statique au bilan écrit.
Chaque tâche s'exécute dans une session neuve, sans mémoire de la précédente :
elle redonne donc son contexte et se suffit à elle-même.

Dépôt : mod Forge BlackCloverProject, Minecraft 1.20.1, Forge 47.4.29, Java 17,
Gradle 9.8.2 par le wrapper. Toutes les commandes partent de la racine du dépôt,
sous macOS (`./gradlew`).

- [ ] Compiler les sources. Lance `./gradlew compileJava --offline --console=plain`. Rapporte le code de sortie, les erreurs avec fichier et ligne, et les avertissements nouveaux seulement : huit avertissements de dépréciation sont connus. Ne modifie aucun fichier.
- [ ] Produire le JAR. Lance `./gradlew build renameJar --offline --console=plain`, puis vérifie la présence de `build/libs/blackclover-<version>.jar` et de `build/libs/blackclover-<version>-unobfuscated.jar`, la version venant de `mod_version` dans `gradle.properties`. La présence du JAR ne prouve pas son chargement en jeu : dis-le dans le compte rendu.
- [ ] Exécuter les GameTests. Lance `./gradlew runGameTestServer --offline --console=plain`. Lis le BILAN des tests dans la console, pas seulement le code de sortie : `BUILD SUCCESSFUL` sans bilan ne prouve rien, et un échec de l'événement `CONSTRUCT` peut malgré tout renvoyer un succès Gradle. Rapporte le nombre de tests requis, la liste des échecs et la raison exacte de chacun.
- [ ] Consigner le résultat. Ajoute une entrée datée à la section « Consignation » de `docs/technique/TESTING.md`, dans le style des entrées existantes : date, environnement (OS, Forge, Java), commande exacte, résultat, couverture et limites. Sépare contrôle statique, compilation, GameTests et validation visuelle. N'annonce aucun test que tu n'as pas exécuté toi-même, et ne commite pas.
- [ ] Lister ce qui reste à vérifier à la main. Relis `docs/technique/TESTING.md` et `docs/projet/KNOWN_ISSUES.md`, puis établis la liste des contrôles que l'automatisation ne couvre pas pour le lot en cours : lancement du client, lecture visuelle des animations et des effets, audio, session multijoueur, validation du JAR distribué. Rends cette liste dans ta réponse, sans modifier de fichier.
