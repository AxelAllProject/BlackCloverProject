# Contexte du projet

Black Clover: Grimoires est un mod de passion pour Minecraft 1.20.1 / Forge, destiné d'abord au jeu personnel puis éventuellement à CurseForge et à une présentation sur YouTube.

L'objectif est un combat dynamique et spectaculaire : compétences faciles à sélectionner, grimoires, mana, progression, particules, modèles animés et destruction configurable. Jujutsu Craft et Mine Piece sont des références de ressenti, sans obligation de reproduire leur architecture.

## Référence actuelle

Julius Novachrono fournit le premier kit : dix sorts actifs, un passif de résurrection, un PNJ, un grimoire et des ressources Blockbench/GeckoLib. Les attaques explosives du joueur et du PNJ partagent `TimeOffense`. Le kit du joueur ne remplace pas son modèle par celui de Julius.

Le multijoueur n'est pas prioritaire ; les règles serveur et les synchronisations existantes restent à respecter.

## Travail engagé

Le premier lot établit une référence de compilation et de tests, documente le lancement et prépare la reprise du contexte. Il ne décide pas de la persistance des recharges, du changement de personnage ou de l'équilibrage.

Le [modèle de personnage à copier](../../examples/character/README.md) montre comment ajouter une magie jouable, un PNJ, son œuf et ses ressources 3D. Le grimoire RPG, la création initiale et la base de PNJ sont documentés dans [RPG.md](../gameplay/RPG.md). Yami est un exemple théorique d’extension. Nacht figure dans les notes historiques.

## État des preuves

Les GameTests couvrent la Magie du Temps, les deux combos et le RPG. Les captures dans `capture/` montrent plusieurs éléments en jeu. Consulter `docs/technique/BASELINE.md` pour la référence initiale et `docs/gameplay/JULIUS_OFFENSIF.md` pour les vérifications du lot offensif.
