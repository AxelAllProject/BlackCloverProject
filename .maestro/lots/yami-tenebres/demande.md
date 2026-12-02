# Lot `yami-tenebres` : demande

## Demande d'origine

> Créer le personnage jouable Yami Sukehiro (magie des ténèbres) avec 6 compétences.
> Le rendu doit être spectaculaire : destructeur, rapide, dynamique, fidèle à l'esprit de
> l'animé. Poids des coups, anticipation avant les frappes, impacts lourds, traînées et
> fentes de ténèbres, effets qui déchirent l'espace. Pas de sorts « propres » ou timides.

## Nature du lot

Personnage complet : compétences, animations, effets et intégration. Le joueur qui choisit
le grimoire de ténèbres voit un Yami au katana, dont les coups sont lourds et les sorts
déchirent l'espace.

## Réponses obtenues

| Question | Réponse |
|---|---|
| Type de lot | Personnage complet (compétences + animations + effets + intégration). |
| Contenu visuel nouveau | Oui : animations de chaque compétence, VFX, modèles Blockbench pour projectiles ou entités de sort si nécessaire. |
| Modèle de Yami | Réutiliser `blockbench/yami_sukehiro.bbmodel`, `geo/yami_sukehiro.geo.json`, `textures/entity/yami_sukehiro.png`, `animations/yami_sukehiro.animation.json`. **Le modèle change** : ajout d'un os katana (voir ci-dessous). |
| Grimoire | Réutiliser `blockbench/yami_grimoire.bbmodel`, `geo/yami_grimoire.geo.json`, `animations/yami_grimoire.animation.json`. |
| Apparence (réseau) | **Les deux options, A et B.** (A) Le modèle GeckoLib de Yami remplace le skin du joueur, pour lui et pour les autres joueurs, avec un paquet réseau et un réglage client pour le couper. (B) Les animations de combat passent par Player Animator avec le katana en main. |
| PNJ Yami | **Hors de ce lot.** Il fera l'objet d'un lot ultérieur. |
| Modèle du katana | **À faire dans ce lot.** |
| Protocole réseau | Oui : `BCNetwork` passe à une nouvelle version (le paquet d'apparence est ajouté). Client et serveur doivent être du même build. |
| Branche de travail | Une branche ou un worktree dédié, à partir de `main`. **Jamais** sur `licht-ultime-jugement`, qui contient du travail non commité de Licht. |
| Sauvegardes (par défaut retenu) | Aucune nouvelle clé NBT. Les états de combat de Yami (zone de ki, charges, postures) sont remis à zéro à la mort, à la déconnexion, au changement de dimension et au changement de magie. Les recharges gardent la règle actuelle. *Réponse non explicite de l'utilisateur : ce choix est le défaut recommandé, à confirmer.* |
| Registres (identifiants proposés, validés) | Attribut `blackclover:dark`, personnage `blackclover:yami_sukehiro`, objet `blackclover:yami_katana`, entité visuelle `blackclover:dark_effect`. Le grimoire garde le modèle `yami_grimoire`. |
| Définition de « fini » | Compilation OK ; GameTests lancés et bilan lu ; les 6 compétences utilisables en jeu ; liste claire de ce que l'utilisateur vérifie lui-même en client (rendu, fluidité des animations, effets, équilibrage). |

## Références dans le dépôt

- Structure, exigence et intégration : `LORE_julius_sorts.md`, `LORE_nacht_sorts.md`,
  `docs/JULIUS_OFFENSIF.md`, `docs/COMBAT_DYNAMICS.md`.
- Systèmes à réutiliser : `magic/MagicAttribute`, `magic/Spell`, `magic/SpellCaster`,
  `data/ManaData`, `magic/light/LightMagic` et `LightCombat` (modèle de sorts à techniques et
  de rendu d'effets), `magic/Destruction` (cratères sous `bcSpellDestruction`),
  `client/render/SwordPlayerAnimation` et `CombatPlayerModel` (Player Animator).
- Lore Yami : Death Thrust, Dark Cloaked Dimension Slash, Black Moon, perception du ki.
- Nacht n'est pas une base de code : son lore sert à la structure et au niveau de détail.

## Périmètre

**Inclus** :
- Une magie `blackclover:dark` avec 6 compétences : distance, corps à corps, zone et ultime.
  Chacune a un rôle de gameplay distinct, un coût en mana et une recharge.
- Le modèle de Yami avec un os `katana`, et le clip d'animation de chaque compétence.
- Le grimoire de ténèbres (`yami_grimoire`) branché à l'attribut.
- L'apparence GeckoLib du joueur (option A), réglable côté client, et les animations de
  combat via Player Animator (option B).
- Les VFX de traînées, fentes de ténèbres et impacts, avec le paquet réseau nécessaire.
- Les GameTests des six compétences.

**Exclu** :
- Le PNJ Yami et son œuf (lot ultérieur).
- Les combinaisons avec Nacht ou Ichika (Kids' Playground, Doppelganger, Walpurgis Night).
- L'ultime de Licht et tout ce qui touche `licht-ultime-jugement`.
- Toute migration de version Minecraft, Forge ou Java, et toute nouvelle dépendance.

## Questions restées ouvertes

- Le défaut de sauvegarde ci-dessus (remise à zéro des états de combat) n'a pas été confirmé
  explicitement. À valider avant le lot Dev Java.
- Équilibrage des six compétences : à mesurer en client, pas décidé ici.

## Environnement de commandes

macOS, zsh, depuis la racine du dépôt (ou du worktree du lot) : `./gradlew …`. Les rôles
mentionnent parfois `.\gradlew.bat` : ces mentions sont remplacées par `./gradlew`.
