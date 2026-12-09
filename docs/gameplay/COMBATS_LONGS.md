# Combats longs : endurance des PNJ et destruction horizontale

Objectif : deux PNJ forts de niveau proche se battent plusieurs minutes, en ravageant les alentours, sans que le combat s'enterre dans un puits. La référence de ressenti est Jujutsu Craft (Orca). Seuls les mécanismes sont repris, pas le code.

## Ce que fait Jujutsu Craft

Constats tirés de la décompilation de `JujutsuCraft-ver51-forge-1.20.1.jar` :

- **Survie.** Les personnages forts ont 800 à 900 PV, 30 d'armure et l'effet Résistance IV permanent (−80 %). Il n'y a ni plafond par coup, ni changement des frames d'invulnérabilité.
- **Régénération (technique inversée).** Elle se déclenche en plein combat quand le PNJ est à 8 blocs ou plus de sa cible, ou sous 50 % de ses PV. Son budget est limité par combat, et le PNJ s'immobilise pendant le soin.
- **Garde.** Elle soustrait une valeur forfaitaire, et deux techniques simultanées s'annulent en partie.
- **Destruction.** C'est une sphère, avec un filtre d'exposition : un bloc entouré sur ses quatre côtés horizontaux n'est jamais détruit. Le sol plat reste donc intact, alors que murs, arbres et pentes s'érodent.

## Endurance des PNJ

Code : `entity/ai/NpcEndurance`, appelé chaque seconde par `RpgNpcEntity`. Configuration : section `[npcEndurance]` de `blackclover-common.toml`. Seuls les dégâts **reçus** par les PNJ changent. Ceux qu'ils infligent aux joueurs restent les mêmes.

| Règle | Défaut | Effet |
| --- | --- | --- |
| Résistance | `toughnessPerRank = 0.5` | Les dégâts sont divisés par 1 + 0,5 × puissance du grade ([échelle](RPG.md#rangs-et-puissance)). La puissance retenue est la plus faible des deux combattants, l'attaquant comptant un palier de plus. Entre deux Mages légendaires (7,5), les dégâts sont divisés par 4,75. Un fort garde l'avantage sur un faible, et un joueur débutant ne se heurte pas à un mur. Depuis le 2026-12-08, chaque palier de supériorité de l'attaquant retire trois paliers à la puissance retenue : Lucifero (9) frappe Julius (8) ÷ 3,5 au lieu de ÷ 5, Yami (7) ÷ 1,5. Le cas de l'attaquant plus faible ne change pas (`NpcEndurance.SUPERIORITY`). |
| Résistance face à un joueur | même réglage | Le joueur n'a pas d'endurance de PNJ. La règle entre PNJ le bloquait d'autant plus qu'il progressait : un Démon suprême frappait Patry trois fois moins fort qu'un Civil. Face à un joueur, seule compte la puissance qui lui manque (puissance de la cible moins la sienne), jamais plus que la règle commune. Contre Patry (7,5) : Civil ÷ 1,5 (inchangé), Capitaine ÷ 1,25, Empereur-Mage et au-dessus ÷ 1. `NpcEndurance.toughnessAgainstPlayer`. |
| Plafond par coup | `maxHitFraction = 0.2` | Un coup retire au plus 20 % des PV quand l'attaquant ne dépasse pas sa cible. Le plafond est multiplié par 1 + écart² de puissance : avec deux paliers d'écart, il disparaît ; un demi-palier le multiplie par 1,25. |
| PV minimum | `minimumHealthPerRank = 20` | 20 PV par palier de puissance (140 pour un capitaine, 150 pour un Mage légendaire). Le plancher tient compte du multiplicateur de PV des PNJ (avant le 7 décembre 2026, il était manqué quand ce multiplicateur s'appliquait). Les PV déjà plus élevés ne changent pas. |
| Régénération de combat | `recoveryRegenPercent = 1`, `recoveryDelayTicks = 60` | 1 % des PV max par seconde, après 3 s sans dégât, et seulement après un repli : sans cible, ou à 12 blocs ou plus d'elle (`RETREAT_DISTANCE`, depuis le 2026-12-09). Au contact, un PNJ qui encaisse peu ne remonte plus tout seul. Sous pression continue, rien ne remonte, donc le combat finit toujours. |
| Soins sous pression | écart de puissance | Face à une cible de rang supérieur, les soins d'un PNJ (sorts, régénération) sont divisés par 1 + l'écart de puissance (2026-12-09). Julius (8) face à Lucifero (9) garde la moitié de son Retour du temps. Entre égaux, rien ne change. `NpcEndurance.onHeal`. |
| Régénération au repos | `restRegenPercent = 4`, `restDelayTicks = 200` | 4 % par seconde, sans cible depuis 10 s. |

Les dégâts qui contournent l'invulnérabilité (`/kill`, vide) ne sont pas filtrés.

### Règles communes de l'IA (2026-12-09)

Toutes les IA de PNJ suivent le même code ; leur puissance ne diffère que par le rang, les statistiques et le kit.
- **Choix de cible** (`RpgNpcEntity.refocus`, toutes les 2 s en combat) : parmi ceux qui le visent ou l'ont frappé, le PNJ se tourne vers l'adversaire nettement plus intéressant (part de PV restante, distance, part des dégâts qu'il lui a infligés ces dernières secondes ; écart de 0,2 exigé pour éviter les va-et-vient). Avant, le premier attaquant restait la cible tout le combat.
- **Ultime** (`RpgNpcEntity.mayUseUltimate`) : une fois par combat, sous 75 % de PV ou face à deux adversaires qui le visent. Lucifero, Yami et Patry passent par cette seule règle.
- **Mana** (`RpgNpcEntity.manaScale`) : la règle commune, plus une réserve entière par palier au-dessus de l'Empereur-Mage (démons suprêmes ×2).
- **Contrôles** (`RpgStats.controlTicks`) : la durée d'un gel (Chrono Stasis, PNJ comme joueur) est divisée par 1 + l'écart de puissance quand la cible est plus forte que le lanceur. `enabled = false` rend le comportement d'avant.

### Mesures (GameTests, arène de bedrock 31 × 31)

| Duel | Sans endurance | Avec endurance |
| --- | --- | --- |
| Julius contre Licht (Empereur-Mage contre Légende, mesuré avant l'échelle de puissance) | 23 s et 30 s | 159 s et 110 s, avec des remontées de PV pendant le duel |
| Licht contre Capitaine de Pique (un grade d'écart) | — | 12 s et 14 s |
| Chevalier du Trèfle contre éclaireur de Pique (Juniors) | — | 10 s |

Chaque duel a été mesuré deux fois. Plus les combattants sont forts et proches, plus le combat dure. En terrain ouvert, sans murs pour forcer le contact, il devrait durer plus longtemps encore (non mesuré).

## Destruction horizontale

Avant, un cratère de combat creusait seulement vers le bas, du bloc au-dessus de l'impact jusqu'à sa profondeur. Chaque impact au fond du trou partait du nouveau fond, si bien qu'un combat s'enfonçait coup après coup. Code : `magic/Destruction`. Configuration : section `[effects]`.

- **Moins profond** (`craterDepthFactor = 0.55`). Un cratère de combat garde 55 % de sa profondeur sous l'impact.
- **Dôme horizontal** (`craterHeightFactor = 0.4`). En échange, le cratère rase au-dessus de l'impact un dôme haut de 40 % de son rayon. Collines, arbres et murs dans le rayon sont tranchés au niveau du combat, ce qui donne la même idée que l'érosion de Jujutsu Craft. Le volume détruit reste du même ordre, mais il est réparti à l'horizontale.
- **Pas d'empilement** (`limitCraterStacking = true`). La surface d'origine est mémorisée par cellules de 4 × 4 colonnes pendant 10 minutes. Un impact ne descend pas plus bas que le plus profond cratère déjà ouvert à cet endroit : la zone s'élargit au lieu de s'enfoncer. Les petits cratères des lames de Lumière suivent la même règle.
- **Plancher de combat** (`combatDepthLimit = 8`, 2026-12-08). Toutes les destructions de sorts, ultimes, trous noirs, coupes et cratères immédiats compris, s'arrêtent à 8 blocs sous le sol d'origine de chaque cellule de 4 × 4 colonnes. Ce sol est retenu au premier impact et oublié après 10 minutes sans impact. Les cratères gardent leur largeur ; seule la profondeur cumulée est bornée, pour que le combat s'étende sur le terrain au lieu de s'enfoncer. 0 désactive la limite. GameTest `destructionNeverDigsBelowTheCombatFloor`.

- **Cratères pressés** (`Destruction.press`, 2026-12-08). Pour la gravité de Lucifero : un cratère dont le rayon, la profondeur et la hauteur du dôme sont donnés tels quels, sans les facteurs ci-dessus. Il est creusé en temps limité, sans mise à jour des voisins (comme `burst`), et respecte la règle d'empilement. Le champ de Lucifero, l'Écrasement, le Renversement et l'atterrissage du Poing s'en servent pour des cratères de 6 à 14 blocs de rayon et de 2 à 3 de profondeur (voir [LUCIFERO.md](LUCIFERO.md#5-aura-et-présence)).

Ces règles touchent les cratères de sorts et de mêlée (`Destruction.crater`, `trench`, `combatPit`). Elles ne touchent ni les cratères d'ultime cinématique (`burst`), ni les flèches du Jugement, ni les coupes verticales de Yami (`slice`). Avec `1.0`, `0.0` et `false`, la forme d'avant revient.
