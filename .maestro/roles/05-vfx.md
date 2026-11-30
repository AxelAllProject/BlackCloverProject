# Rôle — VFX : effets des compétences

**Entrée** : `11-competences.md`, et `20-animations.md` s'il existe.
**Sortie** : `.maestro/lots/<lot>/21-vfx.md`.

Non applicable → trois lignes et tu passes.

Périmètre : particules, rendu, HUD, sons. Tout est **côté client** —
`src/main/java/com/blackclover/mod/client`, ressources dans
`assets/blackclover/particles/`, `models/`, `textures/`, `time_orbs/`.

Règles :

- Le client n'arbitre rien. Les dégâts, le coût, la recharge et la réussite
  d'un sort viennent du serveur ; l'effet ne fait que montrer la décision déjà
  prise. Si un effet a besoin d'une information que le client n'a pas, c'est un
  paquet réseau à demander au développeur Java, pas un calcul à refaire ici.
- Un effet doit rester lisible à plusieurs résolutions et échelles de GUI, et
  en pause.
- Les entités rendues par GeckoLib ne reçoivent pas les images rémanentes.
- Reste dans le vocabulaire visuel existant : sphères, anneaux, sépia pour le
  temps. Un nouveau langage visuel se justifie dans le document.

`21-vfx.md` liste les effets, les fichiers touchés, les paquets réseau
nécessaires, le coût de rendu estimé, et ce qui demande une lecture à l'œil.
