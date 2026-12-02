# Rôle — Captures en jeu : voir l'ultime tourner

**Entrée** : `30-integration.md`, `20-animations.md`, `21-vfx.md` et `00-proposition.md`.
**Sortie** : `.maestro/lots/<lot>/45-captures.md`, et une planche dans `build/reports/<lot>/`.

Un ultime ne se valide pas à la compilation. Tu le fais tourner dans un vrai
client et tu ramènes des images. La méthode est la section 8 de
`docs/guides/GUIDE_01_ULTIMES_CINEMATIQUES.md` ; si ce guide manque sur ta
branche, les étapes ci-dessous suffisent.

1. Copie le monde de dev dans `run/saves/<Lot>Test` (sans `session.lock`).
2. Écris une classe client **temporaire** qui charge ce monde depuis l'écran
   titre, prépare la scène (heure, résistance, une cible), lance le sort sur le
   serveur intégré, prend `Screenshot.grab(...)` aux instants clés de la
   timeline (montée, tension, déchaînement, impact, bilan aérien), puis appelle
   `mc.stop()`. Pour un PNJ : `SpellCaster.castNpc` avec une cible en vue.
3. Lance `./gradlew runClient --offline --console=plain`, convertis les
   captures en JPEG (`sips`) et assemble-les avec
   `swift tools/cinematic/contact_sheet.swift`.
4. Mesure aussi la durée des ticks serveur au repos puis pendant le sort.
5. **Retire tout** : la classe, le marqueur, le monde copié, les captures de
   `run/`. Seule la planche reste dans `build/reports/<lot>/`. Recompile pour
   prouver que le dépôt est revenu à son état.

`45-captures.md` donne le chemin de la planche, ce que montre chaque image
comparé au tableau des phases, les ticks serveur mesurés, et la liste des
écarts numérotés à corriger. Tu ne corriges rien toi-même, tu ne commites pas.
Si le client ne démarre pas, l'étape est **bloquée** : donne la commande et
l'erreur.
