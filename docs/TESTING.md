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

Attendre le bilan final et le code de sortie. `BUILD SUCCESSFUL` sans bilan d'exécution des seize GameTests ne suffit pas à prouver leur réussite. Relever le nom et la raison de tout échec. Les logs des lancements sont dans `run/logs/`.

Couverture actuelle : gel, vieillissement, capture et renvoi de flèche, soin, restauration, gel du boss et séparation entre dégâts magiques et renforcement de mêlée. Les tests offensifs vérifient la collision de Blast, le rayon de Burst, la charge et le relâchement de Barrage, Time Stop et la destruction de Cataclysm suivie d’Anastasis. Les tests appellent principalement `Spell.cast` directement : ils ne valident pas les coûts et refus de `SpellCaster`, le rendu ou la persistance.

Les trois GameTests de mêlée vérifient les cinq impacts mis en mémoire et la projection, le blocage par un mur, puis le balayage et la durabilité de l’épée. En client, exécuter les deux styles en première et troisième personne dans un monde de test. Vérifier `B`, le clic gauche, la charge avec `R`, le minage et un changement de main ou de style au milieu d’un combo.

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
2. Faire défiler les quatorze sorts avec V/G, lancer et charger avec R.
3. Vérifier mana insuffisant, recharge et absence de grimoire sur le parcours normal.
4. Vérifier chaque sort sur cibles vivantes et projectiles ; observer sons, sphères, anneaux, sépia et disparition.
5. Vérifier Mana Zone et ultime ; tester la destruction activée et désactivée.
6. Invoquer le boss ; vérifier IA, animations, barre de vie, mort et récompense.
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

Pour chaque lot, noter date, environnement, commande, résultat, couverture et limites. Séparer : inspection statique, compilation, GameTests, lancement client/serveur et validation visuelle. Consigner les tests bloqués avec leur cause exacte.

Références : [prérequis Forge 1.20.1](https://docs.minecraftforge.net/en/1.20.1/gettingstarted/) et [compatibilité Java/Gradle](https://docs.gradle.org/current/userguide/compatibility.html).
