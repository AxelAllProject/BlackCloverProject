# Pipeline du lot `yami-tenebres`

Lot : personnage Yami Sukehiro, magie des ténèbres (`blackclover:dark`), 6 compétences, modèle
avec os katana, apparence GeckoLib et Player Animator, VFX, grimoire de ténèbres. Le PNJ Yami
est **hors lot**. Lire `.maestro/lots/yami-tenebres/demande.md` avant toute tâche.

**Étapes retirées** : aucune. Toutes les étapes restent, parce que le lot touche au modèle,
aux animations, aux effets et au code.

**Avant de lancer** : créer une branche ou un worktree dédié à partir de `main`, pas sur
`licht-ultime-jugement`. Depuis Maestro, `create-worktree --branch yami-tenebres --base-branch main`.
Toutes les tâches s'exécutent dans ce worktree. Aucune tâche ne commite.

**Commandes** : zsh, depuis la racine du worktree, `./gradlew …`. Remplace toute mention
`.\gradlew.bat` des rôles par `./gradlew`.

Les étapes 1 à 5 ont tourné en Auto Run ; les étapes 6 à 9 ont été reprises à la main après l'arrêt du run (voir `30-integration.md`).

Chaque tâche s'exécute dans une session neuve. Le relais passe par les fichiers de
`.maestro/lots/yami-tenebres/`. Si un document d'entrée manque, la tâche s'arrête et le dit.

- [x] **PM — cahier des charges.** Lis `.maestro/roles/01-pm.md` et applique-le au lot `yami-tenebres`. La demande est dans `.maestro/lots/yami-tenebres/demande.md`. Produis `.maestro/lots/yami-tenebres/00-cahier-des-charges.md`. Décide pour chacun des six rôles s'il est concerné. Indique explicitement pourquoi le modèle change (os katana) et ce qui est repris de `yami_sukehiro`. Liste dans les questions ouvertes le défaut de sauvegarde à valider. Le PNJ reste hors périmètre.
- [x] **Blockbench — modèle, katana et grimoire.** Lis `.maestro/roles/02-blockbench.md`, puis `.maestro/lots/yami-tenebres/00-cahier-des-charges.md`. Ajoute un os `katana` et son objet à `blockbench/yami_sukehiro.bbmodel`, en gardant les os existants et leurs noms. Crée les modèles d'entité des sorts de ténèbres (traînée, fente, entité `dark_effect`) dans `blockbench/`. Exporte vers `src/main/resources/assets/blackclover/geo/` et `animations/`. Vérifie le grimoire `yami_grimoire` sans le modifier. Produis `.maestro/lots/yami-tenebres/10-modele.md`, avec la liste des os, les exports et ce qui n'a pas été vu en jeu. Ne touche à aucun autre `.bbmodel`.
- [x] **Skills Designer — conception des 6 compétences.** Lis `.maestro/roles/03-skills-designer.md`, puis `.maestro/lots/yami-tenebres/00-cahier-des-charges.md`. Lis aussi `LORE_julius_sorts.md`, `LORE_nacht_sorts.md`, `docs/JULIUS_OFFENSIF.md`, `docs/COMBAT_DYNAMICS.md`. Produis `.maestro/lots/yami-tenebres/11-competences.md`. Une distance, un corps à corps, une zone et une ultime au minimum, avec un rôle de gameplay distinct, un coût en mana et une recharge pour chacune. Indique ce que l'animation et le VFX doivent montrer. Aucun fichier du mod n'est modifié à cette étape. Cette tâche ne dépend pas de Blockbench.
- [x] **Animation — clips de combat.** Lis `.maestro/roles/04-animation.md`, puis `.maestro/lots/yami-tenebres/10-modele.md` et `11-competences.md`. Produis les clips de chaque compétence dans `src/main/resources/assets/blackclover/animations/yami_sukehiro.animation.json` (GeckoLib) et, pour le combat du joueur, les clips Player Animator. Respecte les budgets de ticks et les instants de contact du code de combat. Produis `.maestro/lots/yami-tenebres/20-animations.md`, avec les durées, les images de contact, et ce qui n'a pas été vu en client.
- [x] **VFX — traînées, fentes et impacts.** Lis `.maestro/roles/05-vfx.md`, puis `.maestro/lots/yami-tenebres/11-competences.md` et, s'il existe, `20-animations.md`. Produis les effets côté client (particules dans `assets/blackclover/particles/`, rendu dans `client/`), sans arbitrer les dégâts. Liste dans `.maestro/lots/yami-tenebres/21-vfx.md` les paquets réseau nécessaires, sans les écrire. Cette tâche ne dépend pas de celle d'Animation.
- [x] **Développeur Java — intégration.** Lis `.maestro/roles/06-dev-java.md`, puis tous les documents présents dans `.maestro/lots/yami-tenebres/`. Crée l'attribut `YamiMagic` (`blackclover:dark`) dans `magic/MagicAttributes`, les six sorts avec `Spell`, `SpellCaster` et `ManaData`, et les GameTests dans `src/main/java/com/blackclover/mod/test/`. Ajoute l'apparence (option A, avec un réglage client), son paquet, et les clips de combat (option B). Incrémente `BCNetwork` et note le changement de protocole. Ajoute les clés dans `fr_fr.json` et `en_us.json`. Aucune nouvelle clé NBT. Aucun PNJ. Lance `./gradlew compileJava --offline --console=plain`. Produis `.maestro/lots/yami-tenebres/30-integration.md`.
- [x] **QA — tests.** Lis `.maestro/roles/07-qa.md`, puis `.maestro/lots/yami-tenebres/00-cahier-des-charges.md` et `30-integration.md`. Lance `./gradlew build renameJar runGameTestServer --offline --console=plain`. Lis le **bilan** des GameTests, pas seulement le code de sortie. Produis `.maestro/lots/yami-tenebres/40-qa.md` avec ses demandes numérotées. Tu ne corriges rien. Si la commande est bloquée par l'environnement, dis-le et donne la cause exacte.
- [x] **Correctifs.** Lis `.maestro/roles/08-correctifs.md`, puis `.maestro/lots/yami-tenebres/40-qa.md`. Traite uniquement les demandes numérotées. Relance `./gradlew build renameJar runGameTestServer --offline --console=plain` et lis le bilan. Produis `.maestro/lots/yami-tenebres/41-correctifs.md`. S'il n'y a aucune demande, écris « rien à corriger » et arrête-toi.
- [x] **Validation finale du PM.** Lis `.maestro/roles/09-validation-pm.md`, puis tous les documents de `.maestro/lots/yami-tenebres/`. Confronte chaque critère à sa preuve. Produis `.maestro/lots/yami-tenebres/50-validation.md` avec un verdict. Ajoute l'entrée datée à la section « Consignation » de `docs/TESTING.md`, uniquement avec ce qui a été exécuté. Liste ce qui reste à valider en client : rendu, fluidité des animations, effets, apparence des autres joueurs, équilibrage.
