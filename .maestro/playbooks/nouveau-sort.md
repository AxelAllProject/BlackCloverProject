# Ajouter un sort à une magie existante

Gabarit à dupliquer et à compléter avant de le lancer : remplacer `<SORT>` et
`<MAGIE>` par les noms réels. Tant que ces marqueurs sont présents, la première
tâche demande de s'arrêter.

Chaque tâche s'exécute dans une session neuve, sans mémoire de la précédente.
Dépôt : mod Forge BlackCloverProject, Minecraft 1.20.1, Java 17. Règles du
dépôt : `AGENTS.md`. Architecture : `docs/technique/ARCHITECTURE.md`.

- [ ] Cadrer le sort. Si `<SORT>` ou `<MAGIE>` figure encore dans ce document, arrête-toi et dis que le gabarit n'a pas été rempli. Sinon, lis `AGENTS.md`, `docs/projet/PROJECT_CONTEXT.md`, `docs/technique/ARCHITECTURE.md` et le fichier de lore concerné, puis propose dans ta réponse : la classe `Spell` à créer, son coût en mana, sa recharge, son autorité serveur et les systèmes existants réutilisés (`MagicAttribute`, `SpellCaster`, la capability `ManaData`, les registres, le réseau). Ne crée aucun fichier à cette étape.
- [ ] Implémenter le sort. Crée la classe qui étend `Spell` dans le paquet de `<MAGIE>` et enregistre-la auprès de la `MagicAttribute` correspondante. Garde l'autorité serveur pour les dégâts, le coût et la recharge ; isole le rendu et les entrées côté client. N'ajoute aucune dépendance Gradle. Ne change ni identifiant de registre existant, ni clé NBT, ni chemin de ressource, ni l'ordre des sorts déjà publiés : un ajout se fait en fin de liste.
- [ ] Ajouter les traductions. Complète les deux fichiers de langue sous `src/main/resources/assets/blackclover/lang` (`fr_fr.json` et `en_us.json`) avec les clés du nouveau sort. Vérifie qu'aucune clé n'existe en double et que les deux fichiers couvrent exactement les mêmes clés.
- [ ] Écrire le GameTest. Ajoute un test dans `src/main/java/com/blackclover/mod/test`, sur le modèle des tests de sorts existants : effet attendu sur une cible vivante, coût en mana et recharge. Le test doit échouer si le sort ne fait rien.
- [ ] Vérifier. Lance `./gradlew build renameJar runGameTestServer --offline --console=plain`. Lis le bilan des GameTests, pas seulement le code de sortie. Rapporte le nombre de tests requis et tout échec avec sa raison. Ne déclare pas réussi un test que tu n'as pas vu passer.
- [ ] Documenter et rendre compte. Mets à jour le guide concerné dans `docs/` et la section « Consignation » de `docs/technique/TESTING.md` : date, environnement, commande, résultat, limites. Rappelle que le rendu en jeu, l'audio et l'équilibrage demandent une validation visuelle en client, qui n'est pas faite ici. Ne commite pas.
