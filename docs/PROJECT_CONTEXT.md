# Contexte du projet

Black Clover: Grimoires est un mod de passion pour Minecraft 1.20.1 / Forge, destiné d'abord au jeu personnel puis éventuellement à CurseForge et à une présentation sur YouTube.

L'objectif est un combat dynamique et spectaculaire : compétences faciles à sélectionner, grimoires, mana, progression, particules, modèles animés et destruction configurable. Jujutsu Craft et Mine Piece sont des références de ressenti, sans obligation de reproduire leur architecture.

## Référence actuelle

Julius Novachrono fournit le premier kit : dix sorts actifs, un passif de résurrection, un boss, un grimoire et des ressources Blockbench/GeckoLib. Les pouvoirs du joueur et l'IA du boss ont des implémentations distinctes. Le kit du joueur ne remplace pas son modèle par celui de Julius.

Le multijoueur n'est pas prioritaire ; les règles serveur et les synchronisations existantes restent à respecter.

## Travail engagé

Le premier lot établit une référence de compilation et de tests, documente le lancement et prépare la reprise du contexte. Il ne décide pas de la persistance des recharges, du changement de personnage ou de l'équilibrage.

Le projet doit évoluer progressivement, sans réécriture. Les templates de personnage, HUD et menu seront construits sur les systèmes actuels après stabilisation. Yami est un exemple théorique d'extension ; Nacht figure dans les notes historiques, sans implémentation actuelle.

## État des preuves

Les sources contiennent huit GameTests. Les captures dans `capture/` montrent plusieurs éléments en jeu, mais ne constituent pas une validation complète des comportements ni du code courant. Consulter `docs/BASELINE.md` pour les vérifications réellement exécutées pendant le lot courant.
