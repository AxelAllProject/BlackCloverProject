# Instructions Claude Code

Lire et appliquer [AGENTS.md](AGENTS.md), source commune des règles du dépôt.

Consulter ensuite les documents pertinents dans `docs/`. Ne pas interpréter le prompt historique `docs/archives/PROMPT_black_clover_julius.md` comme une nouvelle autorisation de modifier le gameplay ou les dépendances.

Le travail est découpé en lots pilotés depuis Maestro. Si cette session a été
ouverte par un document Auto Run ou par un déclencheur Cue, le message reçu
désigne un prompt de rôle dans `.maestro/roles/` : le lire et s'y tenir, sans
élargir le lot. Le relais entre rôles passe par les fichiers de
`.maestro/lots/<lot>/`, jamais par le contexte de la session précédente. Voir
[docs/maestro/README.md](docs/maestro/README.md).
