# Rôles du pipeline

Un rôle est un prompt réutilisable, indépendant du lot traité. Le lot est
désigné par son dossier `.maestro/lots/<lot>/`, qui porte le cahier des charges
et les passages de relais.

Un lot n'est pas forcément un personnage : ce peut être un sort, un système de
combat, un boss, un écran, un outil. **Chaque rôle déclare « non applicable »
et passe la main quand le lot ne le concerne pas** — un lot d'équilibrage n'a
ni modèle ni animation.

| Rôle | Fichier | Produit |
| --- | --- | --- |
| Cadrage | `00-cadrage.md` | `pipeline-<lot>.md` et `demande.md` |
| Références | `01b-references.md` | `05-references.md` |
| PM | `01-pm.md` | `00-cahier-des-charges.md` |
| Blockbench | `02-blockbench.md` | `10-modele.md` |
| Skills Designer | `03-skills-designer.md` | `11-competences.md` |
| Blender | `02b-blender.md` | `12-assets-blender.md` |
| Animation | `04-animation.md` | `20-animations.md` |
| VFX | `05-vfx.md` | `21-vfx.md` |
| Développeur Java | `06-dev-java.md` | `30-integration.md` |
| Captures en jeu | `07b-captures.md` | `45-captures.md` |
| QA | `07-qa.md` | `40-qa.md` |
| Correctifs | `08-correctifs.md` | `41-correctifs.md` |
| Validation PM | `09-validation-pm.md` | `50-validation.md` |

Le rôle **Cadrage** est à part : il ne s'exécute pas en Auto Run mais en
message direct à un agent, parce qu'il pose des questions. Il écrit le
document que le pipeline suivra ensuite tout seul.

Blockbench ∥ Skills Designer sont indépendants, Animation ∥ VFX aussi : en Auto
Run ils s'enchaînent, en multi-agents ils tournent en parallèle.

Trois rôles ne figurent pas dans `pipeline-lot.md` et ne servent qu'aux lots qui
en ont besoin — `competence-destructrice.md` et `ultime-cinematique.md` les
enchaînent :

- **Références** passe avant le PM. Il relève, en secondes et en blocs, ce que
  montre l'animé, à partir des vidéos déposées dans `references/combat/` ou
  d'une recherche en ligne. Il ne décide de rien.
- **Blender** passe après la conception. Il produit par script les maillages,
  textures et sons que Blockbench ne fabrique pas.
- **Captures en jeu** passe après la QA des ultimes. Il fait tourner le sort
  dans un client avec un harnais temporaire et ramène une planche d'images.

Les commandes sont écrites pour macOS. Sous Windows, remplacer `./gradlew` par
`.\gradlew.bat`, `python3` par `py` et le chemin de Blender par `blender.exe`.

Toutes les règles de `AGENTS.md` s'appliquent à chaque rôle : pas de commit,
pas d'élargissement du lot, pas de test annoncé sans exécution, Minecraft
1.20.1 / Forge / Java 17 et aucune dépendance nouvelle sans validation.
