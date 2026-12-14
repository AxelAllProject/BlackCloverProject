# Documentation

Point d'entrée unique. Les règles pour les agents restent à la racine
([AGENTS.md](../AGENTS.md), [CLAUDE.md](../CLAUDE.md)).

| Dossier | Pour quoi | À lire en premier |
| --- | --- | --- |
| [projet/](projet/) | Où en est le mod, ce qui vient ensuite, ce qui reste ouvert | [PROJECT_CONTEXT.md](projet/PROJECT_CONTEXT.md), [LOTS_PROGRESSION.md](projet/LOTS_PROGRESSION.md) |
| [technique/](technique/) | Code, tests, compilation, bibliothèques d'animation | [ARCHITECTURE.md](technique/ARCHITECTURE.md), [TESTING.md](technique/TESTING.md) |
| [gameplay/](gameplay/) | Règles et contenu en jeu : RPG, combat, sorts, ultimes | [PROGRESSION.md](gameplay/PROGRESSION.md), puis [RPG.md](gameplay/RPG.md) |
| [guides/](guides/) | Guides pas à pas, chacun avec un prompt modèle | [guides/README.md](guides/README.md) |
| [maestro/](maestro/) | Workflows d'agents et fiches de lancement | [maestro/README.md](maestro/README.md) |
| [lore/](lore/) | Recherche sur l'œuvre et listes de sorts validées | [LORE_histoire_arcs.md](lore/LORE_histoire_arcs.md) |
| [archives/](archives/) | Anciens prompts, historiques : ils n'autorisent rien | — |

## Où ranger un nouveau document

- Un guide pratique : `guides/GUIDE_<numéro>_<SUJET>.md`, plus une ligne dans `guides/README.md`.
- La doc d'un sort, d'un ultime ou d'un système de jeu : `gameplay/`.
- Une procédure de code ou de test : `technique/`.
- Un workflow Maestro : le document dans `.maestro/playbooks/`, sa fiche dans `maestro/lancer-<nom>.md`.
- Rien à la racine du dépôt, à part `README.md`, `AGENTS.md` et `CLAUDE.md`.
