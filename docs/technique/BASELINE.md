# Référence de validation — 28 novembre 2026

## Périmètre

Premier lot après l'audit : rendre la procédure de développement reproductible et vérifier Julius sans modifier ses règles. Révision de départ : `439ce07`. Aucun fichier de gameplay ni ressource graphique modifié dans ce lot.

## Environnement

- macOS 15.6, Apple Silicon (`aarch64`).
- Java du lanceur : OpenJDK 27, build `27+35-2325`.
- Wrapper exécuté : Gradle 9.8.2.
- Cible du mod : Java 17 via toolchain.
- Minecraft 1.20.1, Forge 47.4.29, GeckoLib 4.8.6.
- Résolution initiale des plugins : ForgeGradle 7.0.41, Renamer 1.1.8.
- Cache de cette session : `/private/tmp/blackclover-gradle-home` ; aucune installation Java globale modifiée.

## Résultats

| Contrôle | Résultat observé |
|---|---|
| `gradlew --version` | Réussi : Gradle 9.8.2 démarre sous Java 27 |
| Outil de remapping, fixtures temporaires | Réussi : composition champs/méthodes/descripteurs, modes explicite et découverte, dispositions `client/` et `joined/`, refus d'arguments invalides et de caches absents/ambigus |
| Outil de remapping, cache Minecraft réel | Réussi : 48 575 méthodes et 31 003 champs générés dans une sortie temporaire |
| Compilation du mod | Réussie sous toolchain Java 17 ; huit avertissements de dépréciation, aucune erreur |
| JAR remappé | Produit : `build/libs/blackclover-0.1.0.jar` ; bytecode Java 17, substitutions des métadonnées et ressources Julius contrôlés dans les deux JAR |
| Huit GameTests | Réussis : bilan `All 8 required tests passed :)`, arrêt propre, code de sortie 0 |
| Lancement client | Réussi après correction macOS : chargement Forge/GeckoLib/mod, moteur audio et atlas de textures, arrêt propre, code de sortie 0 |
| Validation visuelle des sorts | Non effectuée dans un monde pendant ce lot ; le lancement ne prouve pas le rendu de tous les sorts |
| Serveur dédié normal | Tenté ; arrêt demandé par Minecraft faute d'acceptation de l'EULA. Aucun message `Done` : démarrage complet non validé |
| Chargement du JAR distribué | Non exécuté dans ce lot |

La première tentative de téléchargement dans le bac à sable a échoué par résolution DNS. La relance avec accès réseau autorisé a téléchargé le wrapper et engagé la préparation Minecraft/Forge. Ce blocage initial ne constitue pas un échec de compilation Java.

La toolchain Minecraft provisionnée dans ce cache est Eclipse Temurin 17.0.21.1. La commande `build renameJar runGameTestServer --console=plain --no-daemon` a réussi après les changements Gradle ; la première compilation à froid a pris environ huit minutes, puis la commande de compilation et GameTests a pris 36 secondes avec le cache rempli. Ces durées ne sont pas des mesures de performances du mod.

Le journal des GameTests est conservé localement dans `build/reports/baseline/gametest.log` (ignoré par Git). Au premier lancement, Minecraft a signalé l'absence initiale de `server.properties`, puis généré sa configuration et terminé les huit tests avec succès. Ce message ne correspond pas à un test échoué.

Le premier client a révélé un échec GLFW exigeant `-XstartOnFirstThread`. L'option a été ajoutée uniquement au profil client sur macOS, puis le lancement a réussi avec OpenGL 4.1 sur Apple M4. Les ressources vanilla ont été téléchargées dans le cache Minecraft par défaut (`~/Library/Application Support/minecraft/assets`) ; le répertoire de jeu de développement reste `run/`. Le journal du lancement réussi est dans `build/reports/baseline/client.log`.

Le serveur normal a ensuite demandé l'acceptation de l'EULA et créé `run/eula.txt` avec `eula=false`. Ce fichier n'a pas été accepté automatiquement. Son journal est dans `build/reports/baseline/server.log`. Bien que Gradle retourne un code 0, ce contrôle reste **en attente d'accord utilisateur**, car Minecraft n'a pas démarré le monde ni atteint `Done`.

## Modifications du lot

- Wrapper Unix rendu exécutable.
- Option JVM du premier thread ajoutée au client macOS pour corriger l'échec GLFW reproduit.
- Ajout de `prepareDevMixinRemap`, utilisant la toolchain Java 17 et les mappings du cache courant, avant les tâches de lancement.
- Conservation du mode historique à trois chemins de `MakeMixinRemap.java` ; ajout de la découverte sans chemin utilisateur fixe.
- Documentation commune des agents, contexte, architecture, contrôles, problèmes ouverts et prochaines étapes.
- README et état historique corrigés pour distinguer les preuves disponibles et les limites connues.

## Ce que cette référence ne prouve pas

Les tests de l'outil de développement ne prouvent pas le lancement de GeckoLib dans Minecraft. Les GameTests actuels contournent principalement `SpellCaster` ; même réussis, ils ne suffisent pas à valider coûts, recharges, sauvegardes ou rendu. Les captures historiques ne sont pas des tests du build courant.

Le chargement client observé ne remplace pas les essais visuels en jeu. Le JAR distribué n'a pas été chargé dans une instance séparée. Les règles de persistance, de changement de personnage et de combat listées dans `ROADMAP.md` restent ouvertes.
