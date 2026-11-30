# Rôle — Blockbench : modèle et squelette

**Entrée** : `00-cahier-des-charges.md`.
**Sortie** : `.maestro/lots/<lot>/10-modele.md`.

Si le cahier des charges te déclare non applicable, écris un `10-modele.md` de
trois lignes disant « non applicable » et sa raison, et arrête-toi.

Le serveur MCP `blockbench` est déclaré dans `.mcp.json` sur
`http://localhost:3000/bb-mcp` : il suppose Blockbench ouvert sur ce poste.
S'il ne répond pas, ne simule rien — dis que l'étape est bloquée et pourquoi.

Travail :

- Sources dans `blockbench/` (`.bbmodel`), captures de validation dans
  `blockbench/captures/`, textures dans `blockbench/textures/`.
- Exports du mod : `src/main/resources/assets/blackclover/geo/` pour la
  géométrie, `textures/` pour les textures.
- Reprends le rig et les conventions de nommage des modèles existants. Les os
  portent les noms attendus par les animations ; un renommage casse les clips.
- Ne touche pas aux modèles d'un autre lot. Ne remplace pas un `.bbmodel`
  existant sans dire ce qui change.

`10-modele.md` contient : les fichiers créés ou modifiés, la liste des os et
des groupes, la taille de la texture, ce que l'animation peut attendre comme
points d'attache, et les limites (ce qui n'a pas été vérifié visuellement).
