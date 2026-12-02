# Règles communes de développement

## Avant de modifier le projet

- Lire `docs/projet/PROJECT_CONTEXT.md`, puis les guides concernés et `docs/projet/KNOWN_ISSUES.md`.
- Examiner `git status` et respecter les modifications locales. Ne pas écraser le travail d'un autre développeur ou agent.
- Réutiliser les systèmes existants : `MagicAttribute`, `Spell`, `SpellCaster`, la capability `ManaData`, les registres et le réseau.
- Limiter les changements au lot demandé. Isoler les tâches concurrentes avec des branches ou worktrees si nécessaire.

## Préserver Julius et les sauvegardes

- Conserver Minecraft 1.20.1, Forge et la cible Java 17. Toute migration de version ou ajout de dépendance demande une validation explicite.
- Préserver les modèles, textures, animations et sources Blockbench.
- Ne pas changer les identifiants de registre, clés NBT, chemins de ressources ou ordre des sorts sans prévoir la compatibilité.
- Conserver l'autorité serveur pour le combat, les ressources et la sélection. Isoler le rendu et les entrées côté client.
- Ne pas généraliser artificiellement les pouvoirs temporels ni créer un second système de compétences parallèle.
- Faire valider les changements de règles de gameplay : persistance des recharges, sélection de personnage, effets actifs, collisions et équilibrage.

## Vérifier et rendre compte

- Suivre `docs/technique/TESTING.md` ; compiler après un changement Java ou Gradle et exécuter les GameTests pertinents lorsque l'environnement le permet.
- Distinguer contrôle statique, test automatisé, lancement réussi et validation visuelle. Ne jamais annoncer un test non exécuté comme réussi.
- Documenter les blocages et la commande concernée. Un test bloqué n'est pas un test réussi.
- Ne pas copier un JAR dans une instance Minecraft en cours d'exécution. Utiliser un monde de test et sauvegarder avant toute vérification destructive.
- Mettre à jour la documentation quand les contrats ou la procédure de développement changent.
- Présenter les changements, fichiers concernés, vérifications et limites. Ne pas effectuer de commit ou de publication sans demande.

## Références

`README.md` est le point d'entrée utilisateur ; [docs/README.md](docs/README.md) indexe toute la documentation et dit où ranger un nouveau document. `docs/technique/ARCHITECTURE.md` décrit le code actuel ; `docs/projet/ROADMAP.md` décrit les évolutions proposées. Les anciens prompts et notes de lore sont historiques et ne remplacent pas les instructions actuelles. Le pipeline de production par lots et les
prompts de rôle sont décrits dans [docs/maestro/README.md](docs/maestro/README.md).
