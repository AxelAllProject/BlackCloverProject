# Migration progressive

Chaque lot doit rester compilable, préserver Julius et être vérifié avant de poursuivre. Ne pas mélanger déplacement de packages et changement de comportement.

1. **Référence de développement** : compilation, huit GameTests, lancement client, serveur dédié et contrôle du JAR ; procédure et résultats explicites dans `TESTING.md` et `BASELINE.md`.
2. **Cycle de vie** : nettoyer les états aux transitions sans supprimer les effets censés survivre. Faire valider ces règles avant modification.
3. **Persistance** : définir recharges et résurrection hors connexion ; préserver les clés existantes et tester les anciennes sauvegardes.
4. **Combat** : les quatre attaques de [l’arsenal de Julius](JULIUS_OFFENSIF.md) utilisent des impacts magiques. La restauration après les explosions vanilla reste à traiter.
5. **Character Template** : définition descriptive Julius référençant `TimeMagic`, sans second système de sorts ni changement de modèle joueur implicite.
6. **HUD modulaire** : décomposer `ManaHud`, ajouter neuf ancrages et une configuration client simple.
7. **Ability Template** : enrichir `Spell` et extraire seulement les composants réellement partagés ; garder les mécaniques temporelles spécialisées.
8. **Menus** : écran consultatif d'abord, sélection serveur ensuite après validation de ses règles.

## Décisions préalables aux lots concernés

- Progression globale ou par personnage ; sélection du kit seul ou aussi de l'apparence.
- Changement libre ou hors combat ; conservation des recharges et du mana.
- Écoulement ou suspension des recharges hors connexion.
- Sort des zones, projectiles, buffs et transformations au changement, à la mort et à la déconnexion.
- Sort des objets issus d’explosions vanilla lorsque le terrain est restauré.
- Soin du boss unique ou récurrent.

Les futurs guides `CHARACTER_TEMPLATE.md`, `ABILITY_TEMPLATE.md`, `HUD_TEMPLATE.md`, `MENU_TEMPLATE.md`, `VISUAL_EFFECTS.md` et `ASSET_PIPELINE.md` seront rédigés avec leurs systèmes réels : classes, fichiers à créer/modifier, exemples minimal et avancé, paramètres, erreurs fréquentes et tests. Ne pas présenter une API proposée comme déjà disponible.
