# Lancer : pipeline d'un lot (personnage, système, correctif…)

1. Dans un agent Maestro, colle le contenu de `.maestro/roles/00-cadrage.md`, puis ta demande en une phrase.
2. Réponds à ses questions : il crée `.maestro/playbooks/pipeline-<nom-du-lot>.md`.
3. Onglet **Auto Run** → ce fichier → **Run**.

Résultat : `.maestro/lots/<nom-du-lot>/50-validation.md`.
