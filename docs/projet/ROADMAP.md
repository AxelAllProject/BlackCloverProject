# Migration progressive

Chaque lot doit rester compilable, préserver Julius et être vérifié avant de poursuivre. Ne pas mélanger déplacement de packages et changement de comportement.

1. **Référence de développement** : compilation, huit GameTests, lancement client, serveur dédié et contrôle du JAR ; procédure et résultats explicites dans `TESTING.md` et `BASELINE.md`.
2. **Cycle de vie** : nettoyer les états aux transitions sans supprimer les effets censés survivre. Faire valider ces règles avant modification.
3. **Persistance** : définir recharges et résurrection hors connexion ; préserver les clés existantes et tester les anciennes sauvegardes.
4. **Combat** : les quatre attaques de [l’arsenal de Julius](../gameplay/JULIUS_OFFENSIF.md) utilisent des impacts magiques. La restauration après les explosions vanilla reste à traiter.
5. **Catalogue de personnages** : livré avec le RPG. Le personnage sélectionnable référence un kit dans `MagicAttributes`. Voir [RPG.md](../gameplay/RPG.md).
6. **HUD modulaire** : décomposer `ManaHud`, ajouter neuf ancrages et une configuration client simple.
7. **Ability Template** : enrichir `Spell` et extraire seulement les composants réellement partagés ; garder les mécaniques temporelles spécialisées.
8. **Menus RPG** : création initiale et grimoire RPG livrés. Les prochains contenus pourront ajouter missions, compagnies et capacités raciales.

## Décisions préalables aux lots concernés

- Extension de la sélection à l’apparence, la progression globale étant déjà établie.
- Changement libre ou hors combat ; conservation des recharges et du mana.
- Écoulement ou suspension des recharges hors connexion.
- Sort des zones, projectiles, buffs et transformations au changement, à la mort et à la déconnexion.
- Sort des objets issus d’explosions vanilla lorsque le terrain est restauré.
- Soin du PNJ Julius unique ou récurrent.

## Suite du gameplay

L’ordre des prochains lots et leurs prompts sont dans [LOTS_PROGRESSION.md](LOTS_PROGRESSION.md), d’après la ligne de progression de [PROGRESSION.md](../gameplay/PROGRESSION.md).

- Mesurer les escarmouches sur serveur dédié avec plusieurs observateurs, puis ajuster la portée de l’observation, les effets et la cadence des décisions.
- Étendre la mobilité aérienne avec des déplacements directionnels et une reprise après projection. Harmoniser les animations des dashs PNJ et le rendu physique GeckoLib de Julius.
- Passer de la récompense au dernier coup à la contribution. Ajouter les premiers mages débutants et les rencontres avancées d’elfes et de démons après validation de la progression de départ.

Les futurs guides `CHARACTER_TEMPLATE.md`, `ABILITY_TEMPLATE.md`, `HUD_TEMPLATE.md`, `MENU_TEMPLATE.md`, `VISUAL_EFFECTS.md` et `ASSET_PIPELINE.md` seront rédigés avec leurs systèmes réels : classes, fichiers à créer/modifier, exemples minimal et avancé, paramètres, erreurs fréquentes et tests. Ne pas présenter une API proposée comme déjà disponible.
