# Compétence destructrice d'un personnage — ajout ou refonte

Gabarit à dupliquer en `.maestro/playbooks/competence-<LOT>.md`, à remplir,
puis à lancer depuis l'onglet **Auto Run**. Tant qu'un marqueur `<PERSONNAGE>`,
`<COMPETENCE>`, `<MAGIE>` ou `<LOT>` subsiste, la première tâche s'arrête.

Ce document sert quand la compétence doit **détruire le terrain et se voir de
loin**, à l'échelle de l'animé : un sort d'appoint n'a pas besoin de cette
chaîne-là, `nouveau-sort.md` suffit. Il reprend le pipeline de
`pipeline-lot.md` et lui ajoute deux étapes :

- **Références** en tête, avant le PM : relever ce que montre l'animé, en
  secondes, en blocs et en couleurs, à partir des vidéos déposées dans
  `references/combat/` ou, à défaut, d'une recherche en ligne.
- **Blender** après la conception, pour les maillages, textures et sons
  procéduraux que Blockbench ne produit pas.

Chaque tâche s'exécute dans une **session neuve**, sans mémoire des
précédentes. Le relais passe par les fichiers de `.maestro/lots/<LOT>/`. Une
tâche qui ne trouve pas son document d'entrée s'arrête et le dit.

Dépôt : mod Forge BlackCloverProject, Minecraft 1.20.1, Java 17, Gradle par le
wrapper. Règles communes : `AGENTS.md`. Architecture : `docs/technique/ARCHITECTURE.md`.
**Aucun rôle ne commite** — la publication reste une décision humaine.

Deux serveurs MCP servent à ce lot : `blockbench`
(`http://localhost:3000/bb-mcp`, déclaré dans `.mcp.json`, Blockbench ouvert
sur le poste) et `blender` (`uvx mcp-for-blender`, extension chargée dans
Blender ; l'entrée `.mcp.json` à ajouter est donnée dans `docs/maestro/README.md`).
Un MCP qui ne répond pas est une étape bloquée, pas une étape à simuler —
Blender reste de toute façon pilotable en ligne de commande
(`/Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P <script>`), et c'est la voie de
production.

## Demande

- **Personnage** : `<PERSONNAGE>` (attribut magique `<MAGIE>`)
- **Compétence** : `<COMPETENCE>` — `<ajout | refonte d'un sort existant>`
- **Lot** : `<LOT>`
- **En une phrase** : `<ce que le joueur verra et ressentira>`

## Références fournies

- Dossier : `references/combat/<PERSONNAGE>/<COMPETENCE>/`
- Vidéos et passages : `<fichier> de <mm:ss> à <mm:ss>`, ou `aucune — recherche en ligne`
- Autres repères : `<épisode, chapitre, sort existant du mod qui sert de base>`

## Décisions déjà prises

Tout ce qui est tranché ici évite un aller-retour. Ce qui reste en `<...>` sera
arbitré par le PM, qui le notera comme décision prise de son chef.

- **Échelle** : `<rayon et portée en blocs, durée totale en secondes>`
- **Destruction** : `<cratère | tranchée | pulvérisation>`, réversible par
  Anastasis (`BlockHistory`), budget serveur respecté
- **Dégâts** : `<base, plafond par cible, rayon du coup final>`
- **Coût** : `<mana>` — **recharge** : `<secondes>`
- **Lanceur** : `<joueur seul | joueur et PNJ via castNpc>`, `<interruptible ou non>`
- **Caméra** : `<aucune | plans scriptés comme les Flèches du jugement>`
- **Sons** : `<synthétisés | fichiers fournis>`
- **Animations** : `<PNJ GeckoLib | joueur Player Animator | les deux>`

---

- [ ] **Ouverture du lot.** Si `<PERSONNAGE>`, `<COMPETENCE>`, `<MAGIE>` ou `<LOT>` figure encore dans ce document, arrête-toi et dis que le gabarit n'a pas été rempli. Sinon : crée `.maestro/lots/<LOT>/` s'il n'existe pas, en copiant `.maestro/lots/_gabarit/`, puis écris `.maestro/lots/<LOT>/demande.md` en y recopiant les sections « Demande », « Références fournies » et « Décisions déjà prises » de ce document, telles quelles. Vérifie que le dossier de références annoncé existe et liste son contenu dans `demande.md` ; s'il est vide ou absent, écris-le noir sur blanc. Ne modifie aucun fichier du mod.
- [ ] **Références — ce que montre l'animé.** Lis `.maestro/roles/01b-references.md`, puis `.maestro/lots/<LOT>/demande.md`. Découpe les vidéos de `references/combat/` avec `python3 tools/refs/extract_frames.py <video> --fps 4 --start <mm:ss> --end <mm:ss>` et ouvre les images produites ; sans vidéo exploitable, documente la recherche en ligne avec les URL et leur date. Produis `.maestro/lots/<LOT>/05-references.md` : phases en secondes et en ticks, échelle en blocs, destruction, palette, silhouette, son, et ce qui ne passera pas en jeu. Si le script échoue, donne la commande et l'erreur et continue avec les sources écrites.
- [ ] **PM — cahier des charges.** Lis `.maestro/roles/01-pm.md`, puis `.maestro/lots/<LOT>/demande.md` et `.maestro/lots/<LOT>/05-references.md`. Produis `.maestro/lots/<LOT>/00-cahier-des-charges.md`. Tranche explicitement, en plus des six rôles habituels, le rôle Blender (concerné ou non applicable). Arbitre toute décision restée en `<...>` dans `demande.md` et dis que c'est toi qui l'as prise. Les critères d'acceptation portent aussi sur la destruction : rayon obtenu, absence de butin, restauration par Anastasis, coût serveur par tick.
- [ ] **Blockbench — modèle et squelette.** Lis `.maestro/roles/02-blockbench.md`, puis `.maestro/lots/<LOT>/00-cahier-des-charges.md` et `.maestro/lots/<LOT>/05-references.md`. Si le PM t'a déclaré non applicable, écris-le en trois lignes dans `.maestro/lots/<LOT>/10-modele.md` et arrête-toi. Sinon produis le modèle, ses textures et ce document. Cette tâche ne dépend pas de celle du Skills Designer.
- [ ] **Skills Designer — conception de la compétence.** Lis `.maestro/roles/03-skills-designer.md`, puis `.maestro/lots/<LOT>/00-cahier-des-charges.md` et `.maestro/lots/<LOT>/05-references.md`. Produis `.maestro/lots/<LOT>/11-competences.md`. La destruction passe par le service existant `com.blackclover.mod.magic.Destruction` (`crater` et `trench` sur `main` ; `burst`, `pit` et `pitNow` arrivent avec la branche `licht-ultime-jugement`) : pas de second système, pas de retrait de blocs à la main, pas de butin, chaque bloc enregistré dans `BlockHistory` pour rester restaurable. Chiffre le rayon, la profondeur, la résistance et le nombre de vagues, et dis comment le sort se comporte quand `BCGameRules.destructionAllowed` est faux. Conception seulement : aucun fichier du mod n'est modifié.
- [ ] **Blender — maillages, textures et sons.** Lis `.maestro/roles/02b-blender.md`, puis `.maestro/lots/<LOT>/05-references.md` et `.maestro/lots/<LOT>/11-competences.md`. Non applicable → trois lignes dans `.maestro/lots/<LOT>/12-assets-blender.md` et tu passes. Sinon écris le script de génération dans `tools/`, lance-le, et produis ce document avec la commande exacte, les budgets de triangles et de textures, et les sons déclarés dans `sounds.json`.
- [ ] **Animation.** Lis `.maestro/roles/04-animation.md`, puis `.maestro/lots/<LOT>/10-modele.md`, `.maestro/lots/<LOT>/11-competences.md` et `.maestro/lots/<LOT>/05-references.md`. Cale les phases sur les durées en ticks relevées dans les références, et ne mélange pas GeckoLib, Player Animator et Epic Fight dans un même clip. Produis les clips et `.maestro/lots/<LOT>/20-animations.md`, en disant explicitement ce qui n'a pas été observé en client. Cette tâche ne dépend pas de celle du VFX.
- [ ] **VFX — effets et rendu.** Lis `.maestro/roles/05-vfx.md`, puis `.maestro/lots/<LOT>/11-competences.md`, `.maestro/lots/<LOT>/05-references.md` et, s'ils existent, `.maestro/lots/<LOT>/12-assets-blender.md` et `.maestro/lots/<LOT>/20-animations.md`. Reprends la palette relevée dans les références. Tout reste côté client et n'arbitre rien : les dégâts, le coût et la destruction viennent du serveur. Produis les effets et `.maestro/lots/<LOT>/21-vfx.md`, avec les paquets réseau à demander au développeur Java et le coût de rendu estimé.
- [ ] **Développeur Java — intégration.** Lis `.maestro/roles/06-dev-java.md`, puis tous les documents présents dans `.maestro/lots/<LOT>/`. Assemble le sort, branche-le sur `Destruction`, garde l'autorité serveur pour les dégâts, le coût et la recharge, ajoute les traductions dans `src/main/resources/assets/blackclover/lang/fr_fr.json` et `en_us.json`, les sons dans `sounds.json` s'il y en a, et les GameTests dans `src/main/java/com/blackclover/mod/test` (dont un test confiné de la destruction). Un ajout de sort va en fin de liste : ni identifiant de registre, ni clé NBT, ni chemin de ressource existant ne change. Lance `./gradlew compileJava --offline --console=plain`, puis produis `.maestro/lots/<LOT>/30-integration.md`. Aucune dépendance nouvelle, aucune migration de version.
- [ ] **QA — tests.** Lis `.maestro/roles/07-qa.md`, puis `.maestro/lots/<LOT>/00-cahier-des-charges.md` et `.maestro/lots/<LOT>/30-integration.md`. Exécute `./gradlew build renameJar runGameTestServer --offline --console=plain`, lis le bilan des GameTests et non le seul code de sortie, et relance une fois avant de conclure si un test connu pour être instable échoue. Produis `.maestro/lots/<LOT>/40-qa.md` avec des demandes de correction numérotées et la liste de ce qui ne peut être jugé qu'à l'œil en client. Tu ne corriges rien.
- [ ] **Correctifs.** Lis `.maestro/roles/08-correctifs.md`, puis `.maestro/lots/<LOT>/40-qa.md`. Traite uniquement les demandes numérotées, relance `./gradlew build renameJar runGameTestServer --offline --console=plain`, puis produis `.maestro/lots/<LOT>/41-correctifs.md`. S'il n'y a aucune demande, écris-le et arrête-toi.
- [ ] **Validation finale du PM.** Lis `.maestro/roles/09-validation-pm.md`, puis tous les documents de `.maestro/lots/<LOT>/`. Confronte chaque critère d'acceptation à sa preuve, produis `.maestro/lots/<LOT>/50-validation.md` avec un verdict, et ajoute l'entrée datée à la section « Consignation » de `docs/technique/TESTING.md`. Liste ce qui reste à valider humainement : rendu, animation, destruction à l'œil, audio, multijoueur, équilibrage. Ne commite pas.
