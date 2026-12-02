# Lancer : un agent par rôle (facultatif)

1. Crée un agent par rôle, nommés exactement `BC 00 Cadrage` … `BC 09 Validation PM`, avec un worktree pour `BC 02`/`BC 03` et `BC 04`/`BC 05`.
2. Dans `.maestro/cue.yaml`, remplace chaque `<uuid de …>` par l'identifiant de l'agent et `<LOT>` par le nom du lot.
3. Passe les souscriptions `pipeline-*` à `enabled: true`, puis lance `BC 01 PM`.

Une chaîne active enchaîne des sessions payantes sans surveillance : surveille le premier passage.
