# Maestro : orchestration d'agents sur le dépôt

[Maestro](https://docs.runmaestro.ai/) est une application de bureau qui pilote
des agents de code (Claude Code, Codex, OpenCode, Factory Droid, …). Elle ne
fait pas partie de la chaîne de build : elle ne touche ni Gradle, ni les
dépendances, ni le gameplay. Le dépôt n'en dépend pas, et un développeur qui ne
l'utilise pas n'a rien à installer.

Ce document décrit ce qui est versionné dans `.maestro/` et comment le brancher.

## Lancer un workflow

Une fiche de trois lignes par document Auto Run :

| Je veux… | Fiche |
| --- | --- |
| Un lot complet (personnage, système, correctif) | [lancer-pipeline-lot.md](lancer-pipeline-lot.md) |
| Un ultime cinématique avec animation Blender | [lancer-ultime-cinematique.md](lancer-ultime-cinematique.md) |
| Une compétence qui détruit le terrain | [lancer-competence-destructrice.md](lancer-competence-destructrice.md) |
| Un sort simple | [lancer-nouveau-sort.md](lancer-nouveau-sort.md) |
| Vérifier tout le mod | [lancer-verification-complete.md](lancer-verification-complete.md) |
| Un agent par rôle | [lancer-multi-agents.md](lancer-multi-agents.md) |

## État de l'installation

Maestro a d'abord été installé sous Windows (`%LOCALAPPDATA%\Programs\Maestro`) ;
le travail continue sur macOS, où il faut recréer les agents. Le dépôt y est branché par onze agents Claude Code, tous à la racine
`C:\Users\axel\Desktop\BlackCloverProject`, avec `.maestro/playbooks` comme
dossier Auto Run :

- **Black Clover Mod**, l'agent de travail courant et le propriétaire déclaré
  des déclencheurs Cue ;
- le groupe **BLACK CLOVER - PIPELINE**, de `BC 00 Cadrage` à
  `BC 09 Validation PM`, un agent par rôle.

Aucun n'a encore exécuté de pipeline : la configuration est posée, pas
éprouvée.

**Un piège rencontré, à connaître.** Chaque agent dont la racine contient
`.maestro/cue.yaml` lance sa propre instance du moteur Cue. Avec onze agents
sur le même dossier, un déclencheur sans propriétaire apparaissait onze fois.
D'où le bloc `settings.owner_agent_id` en tête du fichier : les souscriptions
sans `agent_id` reviennent au seul agent nommé là. Une souscription qui doit
tourner ailleurs porte son propre `agent_id`.

Mise à jour de l'application : remplacer le binaire par le nouveau. Les données
restent dans le dossier de configuration.

## Brancher le dépôt

Dans Maestro, un projet est porté par un **agent** dont le répertoire de travail
est la racine du dépôt.

1. **New Agent** (en bas de la barre latérale, ou `Cmd+N` sur macOS, `Ctrl+N` sous Windows).
2. **Manual Setup**, puis choisir l'agent de code et le répertoire
   racine du dépôt (`~/Desktop/BlackCloverProject` sur macOS). Maestro détecte le dépôt Git et
   active diffs, journaux et worktrees.
3. Onglet **Auto Run** (`Cmd+Shift+1`) : sélectionner le dossier
   `.maestro/playbooks`. Chaque `.md` y devient un document exécutable.

Prérequis : au moins un agent de code installé et authentifié. `gh` authentifié
n'est nécessaire que pour les déclencheurs `github.*` de Cue.

## Ce que contient `.maestro/`

| Chemin | Rôle |
| --- | --- |
| `.maestro/cue.yaml` | Déclencheurs automatiques (Maestro Cue) |
| `.maestro/playbooks/` | Documents Auto Run, une case à cocher par tâche |
| `.maestro/roles/` | Prompts de rôle du pipeline, réutilisables d’un lot à l’autre |
| `.maestro/lots/` | Un dossier par lot : cahier des charges et passages de relais |
| `.maestro/playbooks/runs/` | Copies de travail créées par Maestro, ignorées par Git |
| `.maestro/playbooks/images/` | Images collées dans les documents, ignorées par Git |

### Documents Auto Run

Un document est une liste de cases à cocher ; **chaque tâche s'exécute dans une
session neuve, sans mémoire des précédentes**. Une tâche doit donc se suffire à
elle-même : elle redonne son contexte et nomme ses fichiers. Maestro coche
`- [x]` au fur et à mesure, ce qui modifie le fichier versionné.

- `pipeline-lot.md` : la chaîne de production complète, du cahier des
  charges à la validation finale. Se duplique par lot (voir plus bas).
- `verification-complete.md` : la chaîne de `TESTING.md`, de la compilation au
  bilan écrit, avec la liste finale de ce qui reste à valider en client.
- `nouveau-sort.md` : gabarit d'ajout d'un sort à une magie existante. À
  dupliquer et à remplir — les marqueurs `<SORT>` et `<MAGIE>` arrêtent la
  première tâche tant qu'ils sont présents.
- `competence-destructrice.md` : gabarit d'ajout ou de refonte d'une
  compétence qui détruit le terrain et se voit de loin, à l'échelle de
  l'animé. Même principe de marqueurs. Il reprend le pipeline complet et lui
  ajoute une étape de **références** en tête et une étape **Blender** après la
  conception (voir plus bas).
- `ultime-cinematique.md` : gabarit d'un ultime cinématique, qui met sous
  Maestro le [GUIDE_01](../guides/GUIDE_01_ULTIMES_CINEMATIQUES.md) : références,
  proposition de phases, timeline, assets et chorégraphie produits par script
  Blender, caméra et image, intégration, GameTest confiné, puis **captures en
  jeu** par un harnais temporaire (rôle `07b-captures.md`).

## Pipeline de production

Le pipeline reprend une chaîne de production classique :

    PM → Blockbench ∥ Skills Designer → Animation ∥ VFX
       → Développeur Java → QA → correctifs → validation finale du PM

**Il ne vise pas que les personnages.** Un lot peut être un sort, un système de
combat, un boss, un écran, un outil, un correctif ou un travail d'équilibrage.
Le PM décide à la première étape quels rôles sont concernés ; les autres
écrivent « non applicable » dans leur document et passent la main. Un lot
d'équilibrage traverse ainsi le pipeline en trois étapes utiles.

### Les deux pièces

- `.maestro/roles/` : un prompt par rôle, indépendant du lot, plus
  `00-cadrage.md` qui rédige le pipeline lui-même. On les corrige
  une fois, tous les lots en profitent.
- `.maestro/lots/<lot>/` : la mémoire du lot. Chaque rôle tourne dans une
  session neuve et ne sait que ce qu'il lit là. Le relais passe par des
  fichiers numérotés, de `00-cahier-des-charges.md` à `50-validation.md`.
  C'est ce qui fait tenir une chaîne dont chaque maillon oublie le précédent.

### Lancer un lot

Le plus simple est de laisser le rôle de cadrage le faire : ouvrir un agent sur
le dépôt, lui coller `.maestro/roles/00-cadrage.md` suivi de la demande. Il pose
les questions manquantes, nomme le lot, crée son dossier et écrit
`.maestro/playbooks/pipeline-<lot>.md`. Ce rôle ne passe pas par Auto Run : une
tâche Auto Run tourne sans personne en face, et lui a besoin de réponses.

À la main, c'est trois gestes :

1. Copier `.maestro/lots/_gabarit/` sous un nom court en minuscules avec
   tirets, et y décrire la demande.
2. Dupliquer `.maestro/playbooks/pipeline-lot.md`, remplacer `<LOT>` par ce nom.
3. Onglet **Auto Run**, sélectionner le document, lancer.

Chaque case cochée est une étape franchie, et le fichier coché est versionné :
l'avancement se lit dans `git diff`.

### Compétence destructrice : deux étapes en plus

`competence-destructrice.md` sert aux sorts qui arrachent le terrain et se
lisent de loin — ceux pour lesquels la fidélité à l'animé est l'enjeu. La
chaîne devient :

    Références → PM → Blockbench ∥ Skills Designer → Blender
       → Animation ∥ VFX → Développeur Java → QA → correctifs → validation

**Références** (`.maestro/roles/01b-references.md`) passe avant le PM et ne
décide de rien : il relève ce que montre la source, en secondes *et en ticks*,
en blocs, en couleurs hexadécimales, puis dit ce qui ne passera pas en jeu. Il
cherche d'abord les vidéos déposées par l'utilisateur dans
`references/combat/<personnage>/<compétence>/`, et se rabat sur une recherche
en ligne sourcée s'il n'y a rien. Ce dossier est **ignoré par Git**, sauf son
`README.md` : les vidéos restent locales et ne sont jamais copiées dans le mod.

Un agent ne regarde pas une vidéo. `tools/refs/extract_frames.py` la découpe en
PNG numérotés qu'il peut ouvrir un par un :

```sh
python3 tools/refs/extract_frames.py references/combat/licht/fleches/clip.mp4 --fps 4 --start 1:08 --end 1:19
```

Le script prend ffmpeg s'il est dans le `PATH` ; sinon il relance Blender en
arrière-plan, dont le séquenceur embarque les décodeurs. Sur ce poste, ffmpeg
n'est pas installé et c'est la voie Blender qui a été vérifiée.

**Blender** (`.maestro/roles/02b-blender.md`) passe après la conception, pour
les maillages, textures et sons produits par script — le format décrit en
section 7 de `GUIDE_01_ULTIMES_CINEMATIQUES.md`, guide qui arrive avec la
branche `licht-ultime-jugement` et manque donc encore sur `main`. Blockbench
garde les sources éditables et le rig. Chaque asset doit être régénérable par un script de
`tools/`, sinon il ne passe pas.

`.mcp.json` déclare `blockbench` et `blender`. Il faut `uv` sur le poste (`brew install uv`). L'entrée Blender :

```json
"blender": {
  "type": "stdio",
  "command": "uvx",
  "args": ["mcp-for-blender"]
}
```

Le paquet s'appelait `blender-mcp` ; `uvx blender-mcp` renvoie désormais vers
`mcp-for-blender`. `uvx mcp-for-blender install-addon` installe l'extension
dans Blender, qui doit être **ouvert** pour que le serveur réponde. La
production, elle, ne dépend pas du MCP : `Blender -b --factory-startup -P
<script>` suffit, et reste reproductible.

Enfin, la destruction ne se réinvente pas : elle passe par
`com.blackclover.mod.magic.Destruction` (`crater` et `trench` sur `main`,
`burst` et `pit` sur la branche de l'ultime de Licht), qui met les cratères en
file sous un budget de blocs par tick, ne lâche aucun
butin et enregistre chaque retrait dans `BlockHistory` pour qu'Anastasis puisse
tout restaurer.

### Variante multi-agents

Le playbook enchaîne les rôles en séquence dans un seul agent. Les dix agents
du groupe **BLACK CLOVER - PIPELINE** permettent l'autre approche : un agent
par rôle, chaînés par l'événement `agent.completed`.

Les huit souscriptions de cette chaîne sont écrites en fin de `cue.yaml`, en
pause (`enabled: false`). Avant d'en activer une :

1. remplacer `<LOT>` par le nom du lot dans ses prompts ;
2. renseigner son `agent_id`, l'UUID de l'agent qui exécute l'étape — sans
   lui, la souscription revient à l'agent propriétaire et toute la chaîne
   tournerait sur « Black Clover Mod ».

`source_session` attend le **nom affiché** de l'agent amont, pas un
identifiant ; les UUID vont dans `source_session_ids`. Chaque étape porte
aussi son `model`, ce qui évite de changer le modèle à la main entre deux
rôles.

Trois réserves. Une chaîne active enchaîne des sessions payantes sans
supervision. Les agents partagent un dossier de travail : il faut un worktree
Git pour les deux paires parallèles, sinon un seul écrivain à la fois. Enfin
la documentation ne dit pas si un `source_session` à deux noms déclenche au
premier agent terminé ou aux deux, ce qui concerne l'étape d'intégration.

### Ce que le pipeline ne fait pas

Aucun rôle ne commite. La validation finale rend un verdict, pas une mise en
production. Les rôles QA et PM listent systématiquement ce qui reste à voir en
client — rendu, animation, audio, multijoueur, équilibrage — parce qu'aucune
étape automatique ne le couvre.

## Maestro Cue

`.maestro/cue.yaml` déclare les déclencheurs. Le moteur recharge le fichier à
chaud. Un seul est actif : un contrôle de compilation après modification d'un
`.java`, en lecture seule. Les déclencheurs coûteux (build complet et GameTests
planifiés, rappel de documentation) sont écrits mais commentés.

Couper Cue entièrement : **Settings > Plugins > Maestro Cue**. Couper un seul
déclencheur : lui ajouter `enabled: false`, qui le met en pause sans le
supprimer.

## Règles

Un agent déclenché par Maestro est soumis à `AGENTS.md` comme un agent lancé à
la main. Les points qui comptent ici :

- **Pas de commit automatique.** Aucun prompt de `.maestro/` ne demande de
  commiter ou de publier.
- **Pas d'élargissement du lot.** Les prompts de vérification sont en lecture
  seule et ne corrigent rien d'eux-mêmes.
- **Pas de test annoncé sans exécution.** Les prompts rappellent de lire le
  bilan des GameTests et non le seul code de sortie, et de signaler un test
  bloqué comme bloqué.
- **Exécutions parallèles.** Deux agents qui écrivent dans le même dépôt se
  marchent dessus. Utiliser les worktrees Git de Maestro, ou un seul agent
  écrivain à la fois.
- **Coût.** Un déclencheur sur `file.changed` lance une session à chaque
  enregistrement. Surveiller la consommation avant d'en activer d'autres.

## Ligne de commande (facultatif)

`maestro-cli` est fourni avec l'application et doit tourner sous son binaire
Electron. L'installer depuis **Settings > General > Maestro CLI > Install /
Update CLI** : le raccourci est écrit dans `~/.local/bin` (`%USERPROFILE%\.local\bin` sous Windows) et ce
dossier est ajouté au `PATH`. La version portable ne peut pas servir de support
au raccourci.

Quelques commandes : `maestro-cli list agents`, `maestro-cli send <agent-id>
"message"`, `maestro-cli auto-run <doc.md> --agent <id>`, `maestro-cli playbook
<playbook-id> --wait`. Codes de sortie : `0` succès, `3` application non
lancée, `5` délai dépassé.

Référence : [documentation Maestro](https://docs.runmaestro.ai/),
[Maestro Cue](https://docs.runmaestro.ai/maestro-cue).
