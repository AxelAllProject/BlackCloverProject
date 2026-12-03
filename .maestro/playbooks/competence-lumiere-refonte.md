# Refonte des 5 techniques de lumière (Patry, sans l'ultime)

Lot `lumiere-refonte`, préparé depuis `competence-destructrice.md`. À lancer
depuis l'onglet **Auto Run**, sur la branche `lumiere-refonte`
(`~/Desktop/worktrees/lumiere-refonte`). Fiche : `docs/maestro/lancer-competence-destructrice.md`.

Un seul lot pour les cinq techniques : chaque rôle les traite toutes et écrit
**un document avec une section par technique**. L'ultime `arrows_of_judgment`
est **hors lot** : il ne change pas.

Chaque tâche s'exécute dans une **session neuve**. Le relais passe par
`.maestro/lots/lumiere-refonte/`. Une tâche qui ne trouve pas son document
d'entrée s'arrête et le dit. **Aucune tâche ne commite.** Commandes macOS,
depuis la racine du dépôt. Blender :
`/Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P <script>`.
MCP : `blockbench` (Blockbench ouvert) et, s'il est déclaré, `blender` ; un MCP
qui ne répond pas est une étape bloquée, la ligne de commande reste la voie de
production.

## Demande

- **Personnage** : Patry, magie de lumière (`blackclover:light`), classe `magic/light/LightMagic`
- **Lot** : `lumiere-refonte`
- **Compétences** : refonte des cinq premières techniques, dans l'ordre de la liste :
  1. `light_sword_of_judgment` — Épées du jugement de lumière
  2. `bright_judgment_whip` — Fouet du jugement
  3. `heaven_splitting_flash` — Éclair qui fend le ciel
  4. `light_shaft_of_divine_punishment` — Rayon du châtiment divin
  5. `healing_ray_of_light` — Rayon de soin (pas de destruction : lisibilité, timing et effets seulement)
- **En une phrase** : chaque technique doit être spectaculaire, destructrice quand elle attaque, et fidèle à l'animé, au niveau de l'ultime déjà refait.

## Références fournies

- Dossier : `references/combat/patry/<technique>/`, un sous-dossier par technique (vide tant que rien n'y a été déposé).
- Déjà sur le poste : `references/combat/anime/` (dont « Licht Rampage » et « Yami vs Licht Let Loose ») et l'index `references/combat/INDEX.md`.
- Repères internes : l'ultime refait, `docs/gameplay/ULTIME_JUGEMENT.md`, et `docs/guides/GUIDE_01_ULTIMES_CINEMATIQUES.md` pour le vocabulaire visuel.

## Décisions déjà prises

- **Destruction** : par le service existant `Destruction`, restaurable par Anastasis, budget serveur en temps. Rien pour le soin.
- **Effets** : volumes 3D fixes dans le monde, faits par script Blender ; pas de sprite face caméra pour ce qui doit paraître physique.
- **Lanceur** : joueur et PNJ (`castNpc`), comme aujourd'hui.
- **Identifiants, ordre des sorts et protocole** : inchangés sauf nécessité écrite.
- **Combat** : les sorts restent esquivables et parables selon le GUIDE_03 (esquive par grade, réserve de 20 s).
- **Coûts, recharges, dégâts** : à proposer par le PM à partir des valeurs actuelles de `LightMagic.Technique`.

---

- [x] **Ouverture du lot.** Crée `.maestro/lots/lumiere-refonte/` s'il n'existe pas, en copiant `.maestro/lots/_gabarit/`, puis écris `.maestro/lots/lumiere-refonte/demande.md` en y recopiant les sections « Demande », « Références fournies » et « Décisions déjà prises » de ce document, telles quelles. Vérifie les dossiers de références annoncés et liste leur contenu dans `demande.md` ; s'il est vide ou absent, écris-le noir sur blanc. Ne modifie aucun fichier du mod.
- [x] **Références — ce que montre l'animé.** Lis `.maestro/roles/01b-references.md`, puis `.maestro/lots/lumiere-refonte/demande.md`. Découpe les vidéos de `references/combat/` avec `python3 tools/refs/extract_frames.py <video> --fps 4 --start <mm:ss> --end <mm:ss>` et ouvre les images produites ; sans vidéo exploitable, documente la recherche en ligne avec les URL et leur date. Produis `.maestro/lots/lumiere-refonte/05-references.md` : phases en secondes et en ticks, échelle en blocs, destruction, palette, silhouette, son, et ce qui ne passera pas en jeu. Si le script échoue, donne la commande et l'erreur et continue avec les sources écrites.
- [x] **PM — cahier des charges.** Lis `.maestro/roles/01-pm.md`, puis `.maestro/lots/lumiere-refonte/demande.md` et `.maestro/lots/lumiere-refonte/05-references.md`. Produis `.maestro/lots/lumiere-refonte/00-cahier-des-charges.md`. Tranche explicitement, en plus des six rôles habituels, le rôle Blender (concerné ou non applicable). Arbitre toute décision restée en `<...>` dans `demande.md` et dis que c'est toi qui l'as prise. Les critères d'acceptation portent aussi sur la destruction : rayon obtenu, absence de butin, restauration par Anastasis, coût serveur par tick.
- [x] **Blockbench — modèle et squelette.** Lis `.maestro/roles/02-blockbench.md`, puis `.maestro/lots/lumiere-refonte/00-cahier-des-charges.md` et `.maestro/lots/lumiere-refonte/05-references.md`. Si le PM t'a déclaré non applicable, écris-le en trois lignes dans `.maestro/lots/lumiere-refonte/10-modele.md` et arrête-toi. Sinon produis le modèle, ses textures et ce document. Cette tâche ne dépend pas de celle du Skills Designer.
- [x] **Skills Designer — conception de la compétence.** Lis `.maestro/roles/03-skills-designer.md`, puis `.maestro/lots/lumiere-refonte/00-cahier-des-charges.md` et `.maestro/lots/lumiere-refonte/05-references.md`. Produis `.maestro/lots/lumiere-refonte/11-competences.md`, avec une section par technique. Pars du code actuel (`magic/light/LightMagic`, `LightCombat`) et dis, technique par technique, ce qui change et pourquoi. Les identifiants des sorts et leur ordre ne changent pas. La destruction passe par le service existant `com.blackclover.mod.magic.Destruction` (`crater`, `trench`, `burst`, `pit` et `pitNow`) : pas de second système, pas de retrait de blocs à la main, pas de butin, chaque bloc enregistré dans `BlockHistory` pour rester restaurable. Chiffre le rayon, la profondeur, la résistance et le nombre de vagues, et dis comment le sort se comporte quand `BCGameRules.destructionAllowed` est faux. Conception seulement : aucun fichier du mod n'est modifié.
- [x] **Blender — maillages, textures et sons.** Lis `.maestro/roles/02b-blender.md`, puis `.maestro/lots/lumiere-refonte/05-references.md` et `.maestro/lots/lumiere-refonte/11-competences.md`. Non applicable → trois lignes dans `.maestro/lots/lumiere-refonte/12-assets-blender.md` et tu passes. Sinon écris le script de génération dans `tools/`, lance-le, et produis ce document avec la commande exacte, les budgets de triangles et de textures, et les sons déclarés dans `sounds.json`.
- [x] **Animation.** Lis `.maestro/roles/04-animation.md`, puis `.maestro/lots/lumiere-refonte/10-modele.md`, `.maestro/lots/lumiere-refonte/11-competences.md` et `.maestro/lots/lumiere-refonte/05-references.md`. Cale les phases sur les durées en ticks relevées dans les références, et ne mélange pas GeckoLib, Player Animator et Epic Fight dans un même clip. Produis les clips et `.maestro/lots/lumiere-refonte/20-animations.md`, en disant explicitement ce qui n'a pas été observé en client. Cette tâche ne dépend pas de celle du VFX.
- [x] **VFX — effets et rendu.** Lis `.maestro/roles/05-vfx.md`, puis `.maestro/lots/lumiere-refonte/11-competences.md`, `.maestro/lots/lumiere-refonte/05-references.md` et, s'ils existent, `.maestro/lots/lumiere-refonte/12-assets-blender.md` et `.maestro/lots/lumiere-refonte/20-animations.md`. Reprends la palette relevée dans les références. Tout reste côté client et n'arbitre rien : les dégâts, le coût et la destruction viennent du serveur. Produis les effets et `.maestro/lots/lumiere-refonte/21-vfx.md`, avec les paquets réseau à demander au développeur Java et le coût de rendu estimé.
- [x] **Développeur Java — intégration.** Lis `.maestro/roles/06-dev-java.md`, puis tous les documents présents dans `.maestro/lots/lumiere-refonte/`. Assemble le sort, branche-le sur `Destruction`, garde l'autorité serveur pour les dégâts, le coût et la recharge, ajoute les traductions dans `src/main/resources/assets/blackclover/lang/fr_fr.json` et `en_us.json`, les sons dans `sounds.json` s'il y en a, et les GameTests dans `src/main/java/com/blackclover/mod/test` (dont un test confiné de la destruction). Un ajout de sort va en fin de liste : ni identifiant de registre, ni clé NBT, ni chemin de ressource existant ne change. Lance `./gradlew compileJava --offline --console=plain`, puis produis `.maestro/lots/lumiere-refonte/30-integration.md`. Aucune dépendance nouvelle, aucune migration de version.
- [x] **QA — tests.** Lis `.maestro/roles/07-qa.md`, puis `.maestro/lots/lumiere-refonte/00-cahier-des-charges.md` et `.maestro/lots/lumiere-refonte/30-integration.md`. Exécute `./gradlew build renameJar runGameTestServer --offline --console=plain`, lis le bilan des GameTests et non le seul code de sortie, et relance une fois avant de conclure si un test connu pour être instable échoue. Produis `.maestro/lots/lumiere-refonte/40-qa.md` avec des demandes de correction numérotées et la liste de ce qui ne peut être jugé qu'à l'œil en client. Tu ne corriges rien.
- [x] **Correctifs.** Lis `.maestro/roles/08-correctifs.md`, puis `.maestro/lots/lumiere-refonte/40-qa.md`. Traite uniquement les demandes numérotées, relance `./gradlew build renameJar runGameTestServer --offline --console=plain`, puis produis `.maestro/lots/lumiere-refonte/41-correctifs.md`. S'il n'y a aucune demande, écris-le et arrête-toi.
- [x] **Validation finale du PM.** Lis `.maestro/roles/09-validation-pm.md`, puis tous les documents de `.maestro/lots/lumiere-refonte/`. Confronte chaque critère d'acceptation à sa preuve, produis `.maestro/lots/lumiere-refonte/50-validation.md` avec un verdict, et ajoute l'entrée datée à la section « Consignation » de `docs/technique/TESTING.md`. Liste ce qui reste à valider humainement : rendu, animation, destruction à l'œil, audio, multijoueur, équilibrage. Ne commite pas.

## Manual Follow-Up (not executed by Auto Run)

- Valider en client les cinq techniques : rendu, animation, destruction sur pierre, audio, images par seconde, multijoueur (liste complète : `.maestro/lots/lumiere-refonte/50-validation.md`, §4).
- Décider de la règle de combat « rayon parable et atténué par la garde » et de l'équilibrage du multi-coup (épées 48, éclair 40 au plus sur une cible).
- Relire le lot puis commiter la branche `lumiere-refonte` (aucune tâche du playbook ne commite).
