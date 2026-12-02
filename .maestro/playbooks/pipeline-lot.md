# Pipeline de production d'un lot

PM → (Blockbench ∥ Skills Designer) → (Animation ∥ VFX) → Développeur Java →
QA → correctifs → validation finale du PM.

**Avant de lancer** : remplacer partout `<LOT>` par le nom court du lot
(minuscules, tirets), créer `.maestro/lots/<LOT>/` et y décrire la demande.
Le lot n'est pas forcément un personnage : sort, système, boss, écran, outil,
correctif, équilibrage. Le PM décide à l'étape 1 quels rôles sont concernés ;
les autres écrivent « non applicable » et passent.

Chaque tâche s'exécute dans une **session neuve**, sans mémoire des
précédentes. Le relais passe par les fichiers du dossier du lot, pas par le
contexte. Une tâche qui ne trouve pas le document d'entrée attendu doit
s'arrêter et le dire, pas improviser.

Règles communes : `AGENTS.md`. Aucun rôle ne commite.

- [ ] **PM — cahier des charges.** Lis `.maestro/roles/01-pm.md` et applique-le au lot `<LOT>`. La demande est décrite dans `.maestro/lots/<LOT>/`. Produis `.maestro/lots/<LOT>/00-cahier-des-charges.md`, en décidant explicitement, pour chacun des six rôles d'exécution, s'il est concerné ou non applicable.
- [ ] **Blockbench — modèle et squelette.** Lis `.maestro/roles/02-blockbench.md`, puis `.maestro/lots/<LOT>/00-cahier-des-charges.md`. Si le PM t'a déclaré non applicable, écris-le en trois lignes dans `.maestro/lots/<LOT>/10-modele.md` et arrête-toi. Sinon produis le modèle et ce document.
- [ ] **Skills Designer — conception des compétences.** Lis `.maestro/roles/03-skills-designer.md`, puis le cahier des charges du lot `<LOT>`. Produis `.maestro/lots/<LOT>/11-competences.md`. Conception seulement : aucun fichier du mod n'est modifié à cette étape. Cette tâche ne dépend pas de celle de Blockbench.
- [ ] **Animation.** Lis `.maestro/roles/04-animation.md`, puis `10-modele.md` et `11-competences.md` du lot `<LOT>`. Produis les clips et `.maestro/lots/<LOT>/20-animations.md`. Dis explicitement ce qui n'a pas été observé en client.
- [ ] **VFX — effets.** Lis `.maestro/roles/05-vfx.md`, puis `11-competences.md` et, s'il existe, `20-animations.md` du lot `<LOT>`. Produis les effets et `.maestro/lots/<LOT>/21-vfx.md`. Tout reste côté client et n'arbitre rien. Cette tâche ne dépend pas de celle d'Animation.
- [ ] **Développeur Java — intégration.** Lis `.maestro/roles/06-dev-java.md`, puis tous les documents déjà présents dans `.maestro/lots/<LOT>/`. Assemble, ajoute les GameTests, lance `./gradlew compileJava --offline --console=plain`, puis produis `.maestro/lots/<LOT>/30-integration.md`. Aucune dépendance nouvelle, aucune migration de version.
- [ ] **QA — tests.** Lis `.maestro/roles/07-qa.md`, puis `00-cahier-des-charges.md` et `30-integration.md` du lot `<LOT>`. Exécute `./gradlew build renameJar runGameTestServer --offline --console=plain`, lis le bilan et non le seul code de sortie, puis produis `.maestro/lots/<LOT>/40-qa.md` avec ses demandes de correction numérotées. Tu ne corriges rien.
- [ ] **Correctifs.** Lis `.maestro/roles/08-correctifs.md`, puis `.maestro/lots/<LOT>/40-qa.md`. Traite uniquement les demandes numérotées, relance la commande de QA, puis produis `.maestro/lots/<LOT>/41-correctifs.md`. S'il n'y a aucune demande, écris-le et arrête-toi.
- [ ] **Validation finale du PM.** Lis `.maestro/roles/09-validation-pm.md`, puis tous les documents du lot `<LOT>`. Confronte chaque critère d'acceptation à sa preuve, produis `.maestro/lots/<LOT>/50-validation.md` avec un verdict, et ajoute l'entrée datée à la section « Consignation » de `docs/technique/TESTING.md`. Liste ce qui reste à valider humainement.
