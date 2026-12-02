# Ultime cinématique d'un personnage — avec animation Blender

Gabarit à dupliquer en `.maestro/playbooks/ultime-<LOT>.md`, à remplir, puis à
lancer depuis l'onglet **Auto Run**. Tant qu'un marqueur `<PERSONNAGE>`,
`<ULTIME>`, `<ID_SORT>`, `<MAGIE>` ou `<LOT>` subsiste, la première tâche
s'arrête. Fiche de lancement : `docs/maestro/lancer-ultime-cinematique.md`.

Ce workflow met sous Maestro le guide
`docs/guides/GUIDE_01_ULTIMES_CINEMATIQUES.md`, tiré des Flèches du jugement de
Licht (`docs/gameplay/ULTIME_JUGEMENT.md`). Ces deux documents arrivent avec la
branche `licht-ultime-jugement` : tant qu'ils manquent, chaque tâche le dit et
s'appuie sur ce qui est écrit ici. Le code de référence est alors sur cette
branche (`magic/light/JudgmentTimeline`, `LightJudgment`, `client/judgment/`).

Chaque tâche s'exécute dans une **session neuve**. Le relais passe par les
fichiers de `.maestro/lots/<LOT>/`. Une tâche qui ne trouve pas son document
d'entrée s'arrête et le dit. **Aucune tâche ne commite.** Commandes macOS,
depuis la racine du dépôt (sous Windows : `.\gradlew.bat`, `py`,
`blender.exe`). Blender : `/Applications/Blender.app/Contents/MacOS/Blender`.

## Demande

- **Personnage** : `<PERSONNAGE>` (attribut magique `<MAGIE>`)
- **Ultime** : `<ULTIME>`, identifiant `<ID_SORT>`, `<nouveau | refonte d'un sort existant>`
- **Lot** : `<LOT>`
- **En une phrase** : `<ce que le joueur verra>`

## Références fournies

- Dossier : `references/combat/<PERSONNAGE>/<ULTIME>/`
- Vidéos : `<fichier> de <mm:ss> à <mm:ss>` (animé), `<fichier> de <mm:ss> à <mm:ss>` (style visé), ou `aucune — recherche en ligne`

## Décisions déjà prises

Valeurs par défaut tirées des retours sur l'ultime de Licht. Les corriger ici
évite les allers-retours ; ce qui reste en `<...>` est tranché par le PM.

- **Échelle** : fidèle au manga, `<rayon en blocs>`, environ `<durée>` s, plan aérien du bilan à la fin.
- **Effets** : modèles 3D fixes dans le monde, faits dans Blender ; aucun sprite face caméra pour ce qui doit paraître physique.
- **Impacts** : chaque projectile visible frappe là où il tombe, blesse et détruit.
- **Destruction** : massive et instantanée, sans retard serveur (budget en temps), restaurable par Anastasis.
- **Dégâts** : `<base>`, plafond `<N>` par cible, coup final `<N>` sur `<rayon>`.
- **Lanceur** : ininterruptible, encaisse `<40>` % des dégâts, vol de `<N>` blocs.
- **Caméra** : plans scriptés pour le lanceur (Accroupi pour passer), bandes noires et ciel pour les témoins ; plan large presque horizontal pendant le déchaînement.
- **PNJ** : `<PNJ>` peut le lancer (`castNpc`) avec la même mise en scène.
- **Sons** : `<synthétisés dans Blender | fichiers fournis>`.
- **Animations** : chorégraphie unique écrite par script Blender, appliquée au PNJ (GeckoLib et `.bbmodel`) et au joueur (Player Animator).
- **Mana** : `<N>` — **recharge** : `<N>` s.

---

- [ ] **Ouverture du lot.** Si `<PERSONNAGE>`, `<ULTIME>`, `<ID_SORT>`, `<MAGIE>` ou `<LOT>` figure encore dans ce document, arrête-toi et dis que le gabarit n'a pas été rempli. Sinon : crée `.maestro/lots/<LOT>/` en copiant `.maestro/lots/_gabarit/`, puis écris `.maestro/lots/<LOT>/demande.md` en recopiant telles quelles les sections « Demande », « Références fournies » et « Décisions déjà prises ». Liste le contenu du dossier de références, ou écris qu'il est vide. Dis si `docs/guides/GUIDE_01_ULTIMES_CINEMATIQUES.md` existe sur la branche. Ne modifie aucun fichier du mod.
- [ ] **Références — ce que montre l'animé.** Lis `.maestro/roles/01b-references.md`, puis `.maestro/lots/<LOT>/demande.md`. Découpe les vidéos avec `python3 tools/refs/extract_frames.py <video> --fps 4 --start <mm:ss> --end <mm:ss>` et ouvre les images. Produis `.maestro/lots/<LOT>/05-references.md` : phases en secondes et en ticks, échelle en blocs, destruction, palette, silhouette, **cadrage plan par plan**, son, et ce qui ne passera pas en jeu.
- [ ] **PM — proposition et cahier des charges.** Lis `.maestro/roles/01-pm.md`, puis `demande.md` et `05-references.md` du lot, et les sections 1 à 3 du GUIDE_01 s'il existe. Produis `.maestro/lots/<LOT>/00-cahier-des-charges.md` avec, en tête, **le tableau des phases** (temps en ticks, ce qu'on voit, plan de caméra, son) et les règles de jeu. Tranche les rôles concernés, dont Blender (toujours concerné ici). Critères d'acceptation : échelle, aucun sprite face caméra pour le physique, destruction restaurable, ticks serveur mesurés avec et sans le sort, PNJ capable de le lancer. Ne demande aucune validation : la suite part de ce document.
- [ ] **Skills Designer — timeline et règles serveur.** Lis `.maestro/roles/03-skills-designer.md`, puis `00-cahier-des-charges.md` et `05-references.md` du lot, et les sections 3 et 6 du GUIDE_01. Conçois la classe `<Ultime>Timeline` (temps, géométrie, projectiles tirés d'une graine, sur le modèle de `JudgmentTimeline`), les dégâts par impact avec plafond par cible, la destruction par `Destruction.pitNow` et `burst` en budget de temps, le paquet unique de déclenchement. Dis ce qui se généralise de `client/judgment` plutôt que d'être copié : pas de second système de compétences. Produis `.maestro/lots/<LOT>/11-competences.md`. Conception seulement.
- [ ] **Blockbench — sources éditables.** Lis `.maestro/roles/02-blockbench.md`, puis `00-cahier-des-charges.md`. Concerné seulement pour les petits modèles low-poly du sort et les os secondaires du personnage (manteau, cheveux) ; sinon trois lignes « non applicable » dans `.maestro/lots/<LOT>/10-modele.md`. Le rig existant ne change pas sans raison écrite.
- [ ] **Blender — assets de l'ultime.** Lis `.maestro/roles/02b-blender.md`, puis `05-references.md`, `11-competences.md` et la section 7 du GUIDE_01. Écris `tools/cinematic/build_<LOT>_assets.py` sur le modèle de `build_judgment_assets.py` : textures numpy blanches (intensité dans l'alpha), maillages `bmesh` exportés en JSON `{stride: 7, triangles}`, sons synthétisés en Ogg par `aud`, source `.blend` dans `blockbench/blender/`. Lance-le avec Blender en arrière-plan. Produis `.maestro/lots/<LOT>/12-assets-blender.md` avec la commande exacte et les budgets de triangles.
- [ ] **Animation — chorégraphie Blender.** Lis `.maestro/roles/04-animation.md`, puis `00-cahier-des-charges.md`, `11-competences.md`, `10-modele.md` et la section 7 du GUIDE_01. Écris `tools/cinematic/<LOT>_poses.py` sur le modèle de `judgment_poses.py` : une seule chorégraphie en secondes calée sur la timeline, réécrite dans le clip GeckoLib du PNJ, dans son `.bbmodel` et dans le clip Player Animator du joueur (miroir gauche/droite). Les poses portent l'intention de chaque phase ; les os secondaires suivent avec retard. Produis `.maestro/lots/<LOT>/20-animations.md`, en disant ce qui n'a pas été vu tourner.
- [ ] **VFX — caméra, image et effets.** Lis `.maestro/roles/05-vfx.md`, puis `00-cahier-des-charges.md`, `11-competences.md`, `12-assets-blender.md`, `20-animations.md` et les sections 4 et 5 du GUIDE_01. Conçois et écris côté client la caméra scriptée, le rendu additif des maillages, l'étalonnage et le halo (avec repli et option pour les couper), les sons et les particules proches. Tout reste client et rejoue le paquet serveur. Produis `.maestro/lots/<LOT>/21-vfx.md`.
- [ ] **Développeur Java — intégration.** Lis `.maestro/roles/06-dev-java.md`, puis tous les documents du lot. Assemble la timeline, l'autorité serveur (vol, impacts, coup final, destruction), le paquet (incrémente `PROTOCOL` dans `BCNetwork`), le branchement par `Spell` et `MagicAttribute`, `castNpc` pour le PNJ, les sons dans `sounds.json`, les traductions fr et en, et un **GameTest confiné** qui réduit rayon et cratères pendant son exécution puis les restaure. Lance `./gradlew compileJava --offline --console=plain`. Produis `.maestro/lots/<LOT>/30-integration.md`.
- [ ] **QA — tests.** Lis `.maestro/roles/07-qa.md`, puis `00-cahier-des-charges.md` et `30-integration.md`. Lance `./gradlew build renameJar runGameTestServer --offline --console=plain`, lis le bilan, relance une fois si un test connu pour être instable échoue (`juliusengagesanenemypatrol`). Produis `.maestro/lots/<LOT>/40-qa.md` avec des demandes de correction numérotées. Tu ne corriges rien.
- [ ] **Captures en jeu.** Lis `.maestro/roles/07b-captures.md`, puis `00-cahier-des-charges.md`, `30-integration.md` et `40-qa.md`. Fais tourner l'ultime dans un client avec le harnais temporaire, assemble la planche dans `build/reports/<LOT>/`, mesure les ticks serveur, puis retire le harnais. Produis `.maestro/lots/<LOT>/45-captures.md` avec les écarts numérotés.
- [ ] **Correctifs.** Lis `.maestro/roles/08-correctifs.md`, puis `40-qa.md` et `45-captures.md` du lot. Traite uniquement les demandes numérotées de ces deux documents, relance `./gradlew build renameJar runGameTestServer --offline --console=plain`, puis produis `.maestro/lots/<LOT>/41-correctifs.md`. Si une correction visuelle a été faite, refais une planche par la méthode de `07b-captures.md` et retire le harnais.
- [ ] **Validation finale du PM.** Lis `.maestro/roles/09-validation-pm.md`, puis tous les documents du lot et la section 10 du GUIDE_01 (checklist). Confronte chaque critère à sa preuve, produis `.maestro/lots/<LOT>/50-validation.md` avec un verdict, écris ou mets à jour la doc de l'ultime dans `docs/gameplay/`, et ajoute l'entrée datée à « Consignation » de `docs/technique/TESTING.md`. Vérifie que `run/config` reflète les nouvelles valeurs par défaut. Liste ce qui reste à juger à l'œil par l'utilisateur, avec le chemin de la planche. Ne commite pas.
