# Yami Sukehiro, PNJ

Capitaine du Taureau noir, ajouté le 8 décembre 2026. Il reprend l'IA commune des PNJ (`NpcCombatGoal`) avec la magie des ténèbres du joueur Yami (`magic/dark`) et son katana.

## Fiche

| Réglage (`[rpg.npcs.yami_sukehiro]`) | Défaut | Repère |
|---|---|---|
| Royaume, faction | `CLOVER`, `clover_magic_knights` (alliée à Julius) | — |
| Rang | `captain` (puissance 7) | Julius 8, Lucifero 9 |
| Niveau | 44 | Julius, Patry 50 |
| Style, race, magie | `SWORD`, `HUMAN`, `blackclover:dark` | — |
| Arme (`swordItem`) | `blackclover:yami_katana` | — |
| Profil d'IA | `MELEE` | Licht, Patry |
| Ruée (`dashDistance`, `dashCooldownTicks`) | 5,6 blocs, 40 ticks | Licht 6,4 et 34 |
| Factions hostiles | aucune en propre, comme les chevaliers de Clover : hostilité par royaume (Spade) et par les factions qui le visent (elfes, démons) | — |
| Apparition naturelle | unique, `chancePerCheck` 0,006, joueur de niveau 30, plaines et forêts (`plains`, `sunflower_plains`, `forest`, `birch_forest`) | Julius 0,012, Lucifero 0,002 |
| Butin | un grimoire des ténèbres (s'il a été frappé par un joueur) | Patry : grimoire de lumière |

Attributs de l'entité (`YamiEntity.createAttributes`) : 210 PV de base, armure 8, mêlée 7, vitesse 0,34, résistance au recul 0,5, suivi 40 blocs. Avec la Vitalité du rang et `npcHealthMultiplier` (2), il a environ 434 PV : nettement sous Julius (616) et Lucifero (609, hors multiplicateur), loin au-dessus d'un capitaine de Spade (122).

## Techniques

Les six sorts du joueur, servis par `DarkCombat`, qui accepte maintenant tout `LivingEntity` lanceur. Le PNJ vise **sa cible** (yeux vers le centre de sa boîte, suivie tant qu'elle vit), jamais son regard. Dégâts fixes de la technique, ×1,2 sous sa Lune noire comme le joueur.

| Sort | Rôle PNJ | Portée | Recharge |
|---|---|---|---|
| Taillade (`dark_cloaked_slash`) | `RANGED` | 2,5 à 32 blocs | 30 ticks |
| Estoc (`death_thrust`) | `CONTROL` | 0 à 7 blocs (ruée comprise) | 80 ticks |
| Perception du ki (`ki_perception`) | `COUNTER` | 0 à 6 blocs | 260 ticks |
| Trou noir (`black_hole`) | `AREA`, ouvert sur la cible | 6 à 28 blocs | 240 ticks |
| Lune noire (`black_moon`) | `BUFF` | 0 à 10 blocs | 640 ticks |
| Taillade dimensionnelle (`dimension_slash`) | `AREA`, règle commune des ultimes de PNJ : une fois par combat, sous 75 % de PV, face à plus fort que lui (Julius, Lucifero) ou à deux adversaires | 4 à 48 blocs | 1200 ticks |

- Tous demandent la cible en vue. L'ultime ne se charge pas : il part directement, avec la même cinématique côté client (le joueur visé la voit de face) et la même réduction des dégâts subis pendant la coupe.
- La posture du ki esquive deux coups et riposte comme pour le joueur. La perception des êtres alentour (`KiSensePacket`) n'est envoyée qu'à un joueur.
- Restent propres au joueur : charge de mana (`ManaCapability`, `CHARGING`), contrôle d'attribut (`SpellUtil.attributeOf`), coupure du dash au sol (`GroundDash.yieldToStrike`). Les instants visuels (`DarkCue`) partent aussi pour le PNJ : leurs effets clients ne dépendent que de l'identifiant d'entité.

## Rendu

`ClientRenderers.yami` : modèle GeckoLib `yami_sukehiro` (celui de l'apparence de joueur), refait le 16 décembre 2026 dans Blockbench d'après le manga et la fiche couleur de l'anime (`blockbench/yami_sukehiro.bbmodel`, dessiné par `tools/blockbench/yami_body.js` sur le kit de Nacht, texture 512 px ombrée). Il a des épis courts rejetés en arrière, une mâchoire carrée avec une barbe de trois jours et une cigarette. Il porte un débardeur ajusté, une ceinture bleu nuit et une ceinture de cuir lâche, un pantalon brun à pan noir et des bottes noires à bande blanche. La Cape du Taureau noir (os `cape`) est une demi-cape déchirée sur l'épaule droite, avec l'insigne et une sangle en travers du torse. Les os, pivots et cubes de lame de ses clips de katana sont restés tels quels. L'os `weapon` montre la lame tant qu'il tient le katana, sinon `katana_hilt` reste au fourreau ; la cape est portée. Animations : `idle`, `walk`, `air`, `dash`, un clip par sort (`animation.<identifiant>`) et `dimension_slash_ultimate` pour l'ultime, déclenchés par `onSpellCast`. La mêlée commune passe par `GeoCombatPose.YAMI`. Grimoire des ténèbres flottant pendant le combat.

## Tests

`test/YamiNpcTests` (lots `yami_npc` et `yami_npc_ultimate`) : chaque technique lancée sur un capitaine de Spade, recharge, portées et vue, ultime réservé par la règle commune (sous 75 % des PV), rang et équilibrage, kit, katana et règles d'apparition (Lucifero compris). Le kit joueur reste couvert par `DarkMagicTests`. Résultats dans [TESTING.md](../technique/TESTING.md).

## Limites

- Pas de vérification visuelle en client (animations, katana en main, cinématique lancée par un PNJ).
- Pas de sons propres au PNJ, pas de dialogue.
- Une configuration déjà écrite garde ses valeurs : les nouveaux défauts de Lucifero ne s'appliquent qu'à une section absente ou réécrite.
