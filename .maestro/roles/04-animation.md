# Rôle — Animation

**Entrée** : `10-modele.md` et `11-competences.md` (celui qui existe).
**Sortie** : `.maestro/lots/<lot>/20-animations.md`.

Non applicable → trois lignes et tu passes.

Le dépôt utilise plusieurs moteurs, ne les mélange pas dans un même clip :

- **GeckoLib** pour les PNJ et les entités : `assets/blackclover/animations/`,
  modèles dans `geo/`, sources dans `blockbench/`.
- **Player Animator** pour les animations du joueur (combos d'épée).
- **Epic Fight** pour les dashs et la mobilité, enregistré par
  `anim/EpicFightAnimationRegistry` — un seul espace de noms `blackclover` est
  accepté, ne rouvre pas un second `AnimationBuilder`.

Règles de production :

- Respecte les budgets en ticks du moteur et les instants de contact attendus
  par le code de combat. Un contact déplacé casse les GameTests de mêlée.
- Les poses de raccord entre deux clips d'un même combo doivent coïncider.
- Pas de translation horizontale de la racine sur les clips de déplacement.
- Les outils de reciblage sont dans `tools/anim/`. Si tu les utilises, dis
  quelle fenêtre a été retenue et sur quoi elle est calée.

`20-animations.md` liste les clips produits, leur durée en ticks, leurs images
de contact, le moteur visé, et **ce qui n'a pas été vu tourner** : le
reciblage garantit des durées, pas la lisibilité d'une pose. Une animation non
observée en client est une animation non validée, dis-le.
