# Jouer et étendre le RPG

Le premier accès propose un personnage et sa magie, une race, un royaume et un style. Le catalogue propose Julius avec la magie du Temps et Patry avec la magie de la lumière. Les anciennes sauvegardes conservent leur attribut magique, leur niveau, leur XP, leur mana, leur sort sélectionné et leur Temps stocké. Le niveau existant donne son équivalent de points non dépensés à la migration. `Échap` permet de différer la création et `J` rouvre le grimoire RPG. Le style reste modifiable avec `B`. Un nouveau mage reçoit un grimoire lié lors de la première validation.

Patry peut être invoqué avec son œuf ou `/summon blackclover:patry`. Ses formes se prennent avec `Y` ([PATRY.md](PATRY.md)). Pour un mage de lumière, `H` déclenche aussi les dashs en l’air. Le clic droit accroupi avec le grimoire lié en main secondaire et la main principale vide matérialise une épée pour 18 points de mana. Le style Épée donne accès aux combos habituels. La pluie de lames utilise le rayon, le plafond de dégâts par cible et le budget de blocs de la section `[light]`. Le budget de destruction est nul par défaut.

Avec les commandes activées, tiens ton grimoire dans la main principale et tape `/blackclover rebind @s blackclover:light`. Pour revenir à la magie du Temps, utilise `/blackclover rebind @s blackclover:time`. La commande modifie le même objet et conserve le profil RPG, le mana et les délais de recharge en cours. Pour les essais, `/blackclover rank @s wizard_king` fixe directement le rang sans passer par le niveau ni les exploits. Elle accepte tous les rangs du tableau [Rangs et puissance](#rangs-et-puissance), rangs de PNJ compris.

Dans `J`, **Statistiques** affiche l’XP, les bonus et l’entraînement. Chaque **+** investit un point. **Exploits** affiche les conditions du prochain rang et les exploits, également visibles dans les progrès Minecraft. **Réputation** affiche la race, le royaume, le style et l’estime auprès des quatre royaumes.

## Rangs et puissance

Chaque rang a une **puissance**, réglable par `[rpg.ranks.<id>] power`. Toutes les échelles de combat la lisent : bonus de statistiques, vitesse de déplacement et de poursuite, cadence des coups et recharges, endurance des PNJ (résistance, plafond par coup, PV minimum), esquive (chance, réserve, coût, écart), posture et portée de l'Assaut. Les tables de config, données palier par palier (`chanceByRank`, `reserveByRank`, `maximumByRank`, `assaultRangeByRank`), sont interpolées entre deux paliers : un rang à 7,5 prend la moyenne des valeurs 7 et 8. Au-delà de la dernière valeur d'une table, la dernière vaut. Une ancienne config à 9 valeurs reste donc valide ; les nouvelles valeurs par défaut en ont 10, jusqu'au palier 9.

| Rang | Identifiant | Puissance | Piste | Avant le 7 décembre 2026 |
|---|---|---:|---|---|
| Civil | `civil` | 0 | Chevaliers (joueurs) | 0 |
| Apprenti mage | `apprentice` | 1 | Chevaliers | 1 |
| Chevalier-mage junior | `junior` | 2 | Chevaliers | 2 |
| Chevalier-mage intermédiaire | `intermediate` | 3 | Chevaliers | 3 |
| Chevalier-mage supérieur | `senior` | 4 | Chevaliers | 4 |
| Grand chevalier-mage | `grand` | 5 | Chevaliers | 5 |
| Vice-capitaine | `vice_captain` | 6 | Chevaliers | nouveau |
| Niveau Capitaine (Yami, capitaine de Spade) | `captain` | 7 | Chevaliers | 6 |
| Mage légendaire (Licht, Patry) | `legend` | 7,5 | PNJ | 7 |
| Niveau Empereur-Mage (Julius) | `wizard_king` | 8 | Chevaliers | 8 |
| Démon inférieur | `lower_devil` | 3 | PNJ | nouveau |
| Démon de rang moyen | `mid_devil` | 5 | PNJ | nouveau |
| Démon de haut rang (Lilith, Nahamah, Zagred) | `high_devil` | 7 | PNJ | nouveau |
| Démon suprême (Lucifero, Beelzebub, Astaroth) | `supreme_devil` | 9 | PNJ | nouveau |

- **Promotion.** Les joueurs gravissent seulement la piste des chevaliers : Grand chevalier (niveau 25), Vice-capitaine (28), Capitaine (34), puis Empereur-Mage (50). Le Capitaine est donc juste sous l'Empereur-Mage. Les exploits du Mage légendaire (`hundred_victories`, `explorer`) sont passés à l'Empereur-Mage. Un joueur déjà Légendaire le reste ; sa promotion suivante est l'Empereur-Mage.
- **Puissance canonique du personnage** (2026-12-08, règle générale). Un personnage qui a sa fiche de PNJ (Julius, Patry, Yami, Lucifero) monte la piste des chevaliers **jusqu'à son grade canonique**, qui la termine. Ce dernier grade demande **tous les exploits** et le niveau du grade :
  - Yami finit Capitaine ;
  - Patry finit Légendaire, sans passer Capitaine → Empereur-Mage ;
  - Julius finit Empereur-Mage ;
  - Lucifero passe Empereur-Mage, puis devient Démon suprême.

  Ce grade atteint avec tous les exploits, chaque statistique vaut au moins celle du PNJ (`RpgNpcDefinition`, grade et race compris). Aucun point à répartir : `manualPoints` reste à `false` par défaut. Une magie sans personnage canonique garde la piste des chevaliers. Un joueur déjà au-dessus du grade de son personnage garde son grade. Code : `RpgProgression.nextRank` et `requirements`, `RpgCharacters.canon`.
- **Rangs de PNJ.** Le Mage légendaire et les démons ne s'obtiennent pas par promotion. Ils se donnent dans `[rpg.npcs.<id>] rank`, ou par la commande pour les essais.
- **Changements d'équilibre.** Le capitaine de Spade passe de la puissance 6 à 7, Licht et Patry de 7 à 7,5. Ils sont un peu plus solides et plus rapides qu'avant.
- **Exploits.** `senior_defeated` et `captain_defeated` comptent les victoires contre un rang de puissance au moins égale (4 et 7) : un démon de haut rang compte comme un capitaine.
- **Sauvegardes.** Le rang est enregistré par identifiant : les anciens mondes se relisent sans conversion. Un monde ouvert avec ces rangs puis rouvert avec une version antérieure lit un rang inconnu comme Civil.

## Progression

L’histoire, les exploits par chapitre, la renommée et les capacités à débloquer sont décrits dans [PROGRESSION.md](PROGRESSION.md). Ils s’ajoutent aux treize exploits d’entraînement de cette page : leurs bonus passent **au-delà** des plafonds de `[rpg.stats]`.

| Ce que tu fais | Ce que le serveur enregistre |
|---|---|
| Vaincre un adversaire de combat | XP RPG, victoires et éventuels exploits. La récompense dépend de la difficulté et du niveau. |
| Toucher un adversaire au corps à corps | Force et progression de l’exploit de dégâts physiques. |
| Blesser magiquement, réussir un nouveau gel sur un adversaire ou apporter un soin utile | Maîtrise et entraînement magique. |
| Dépenser du mana lors d’une action réussie | Entraînement de mana. |
| Sprinter au sol et parcourir une distance mesurable | Agilité. |
| Blesser un adversaire ou subir un coup de sa part | Vitalité. Encaisser entraîne aussi la résistance. |
| Explorer de nouveaux biomes ou achever un progrès Minecraft visible | Exploits d’exploration ou XP RPG à l’obtention. |

Les victoires contre les créatures hostiles et les PNJ donnent de l’XP. À partir de 12 niveaux d’écart avec un adversaire faible, la récompense baisse. Les PNJ créés avec un œuf ou une commande servent par défaut aux essais et leur origine est sauvegardée. Régler ces règles avec `[rpg].trivialVictoryLevelGap` et `[rpg].manualNpcRewards`. La progression de combat et d’entraînement ignore le mode créatif et spectateur. Les marques d’entraînement ont un délai serveur par statistique, un coût croissant à chaque point et un plafond. Les personnages, les magies et les styles partagent le même niveau, du niveau 1 au niveau 50. Les bonus proviennent des points investis, de l’entraînement, de la race et du rang.

La répartition manuelle est **coupée par défaut** : `[rpg] manualPoints` vaut `false`, le serveur refuse toute dépense et l’écran masque ses boutons. La progression ne vient alors que de la pratique, du rang et des exploits. Les points déjà gagnés et déjà investis restent en base et continuent de compter dans le calcul : remettre la clé à `true` les rend dépensables tels quels, sans conversion ni perte. Le refus est appliqué côté serveur, pas seulement dans l’écran.

Les niveaux et les profils survivent à la mort. La réserve courante de mana conserve la règle précédente de régénération à la moitié du maximum au retour en jeu. Les points sont acquis au niveau supérieur et via certains exploits. Les promotions réclament un niveau et les exploits indiqués. Les récompenses sont inscrites dans la sauvegarde du joueur et synchronisées avec les progrès correspondants.

## Réglages

Tout se trouve dans `config/blackclover-common.toml`. Les réglages du serveur font foi.

| Section | Paramètres |
|---|---|
| `[rpg]` | Courbe XP `xpBase + xpPerLevel × niveau`, XP de victoire, expérience de progrès visibles, points par niveau, plafond d’investissement, délai entre marques et coût croissant de l’entraînement. |
| `[rpg.stats.*]` | Points de départ, effet par point, plafond final, bonus par rang. Les dégâts, la résistance et la vitesse utilisent des fractions. La vitalité utilise des points de vie et le mana des unités. |
| `[rpg.ranks.*]` | Nom personnalisé, niveau minimal, liste d’exploits obligatoires et libellés des sous-rangs. Les listes `requirements` acceptent les identifiants d’exploits ci-dessous et les identifiants des progrès visibles obtenus après installation. Un rang acquis reste permanent. |
| `[rpg.races.*]` | Bonus et malus des cinq races. L’écran de création décrit les valeurs par défaut. |
| `[rpg.story]` | Gain de renommée, apparitions liées au chapitre et à la renommée, bonus de statistiques versé par l’histoire entière (`finalBonus`). |
| `[rpg.diplomacy]` | Relations bilatérales entre Clover, Diamond, Heart et Spade. Valeurs `ALLIED`, `NEUTRAL` ou `HOSTILE`. |
| `[rpg.reputation]` | Seuils d’hostilité et de confiance, gains envers les rivaux d’un PNJ vaincu, pénalité pour agression et victoire contre un PNJ. |
| `[rpg.npcs.*]` | Royaume, identifiant de faction, tempérament, niveau, rang, race, magie, sorts, style, statistiques, butin et XP vanilla. Les apparitions utilisent une liste de biomes ou de tags `#namespace:tag`, une liste de dimensions, un niveau minimal à proximité, une probabilité par contrôle, un plafond d’entités chargées par dimension et un délai de réapparition. `elements` liste les éléments possibles d’un mage sans nom (`fire`, `water`, `wind`, `earth`, `ice`, `lightning`) ; il ne sert que si `magic` est vide. |

`[rpg].npcCombatSpeedPerRank` fixe le bonus de vitesse par échelon pendant les poursuites, les replis et les dashs des PNJ. Il se multiplie par la puissance du rang : la valeur par défaut de 0,065 donne un multiplicateur de 1,13 à un Junior, de 1,455 à un Capitaine, de 1,49 à un Mage légendaire et de 1,52 à un Empereur-Mage. Les profils et les bonus d’agilité continuent d’influencer les déplacements.

`[rpg].npcHealthMultiplier` (2 par défaut) multiplie la vie maximale des PNJ, Vitalité comprise : un PNJ de base passe de 42 à 84 points avant ses bonus. Julius suit la même règle depuis son rework du 7 décembre 2026 : ses 300 points de base deviennent 616 PV, contre 557 pour Patry. Les attaques des PNJ cassent le terrain avec les mêmes règles que celles du joueur (`[destruction].npcDestruction`, vrai par défaut, plus la règle de jeu et les réglages de cratère).

À l'écran, le buste d'un PNJ suit sa tête à 50° près : en pas chassé ou en recul, il ne part plus de côté pendant que la tête fixe l'adversaire. Tout PNJ qui tient une épée porte un fourreau à la hanche (GUIDE_04, « Katana »).

Un profil peut définir `swordItem` pour son arme de départ et `hostileFactions` pour ajouter une hostilité entre PNJ. Licht utilise ces réglages pour recevoir sa lame et engager la faction de Julius. Il est retiré du jeu depuis le 14 décembre 2026 : plus d’œuf, d’invocation ni d’apparition ([pourquoi](PROGRESSION.md#9-licht-est-retiré)).

L’apparition naturelle respecte `doMobSpawning`, les chunks déjà actifs et les emplacements praticables. Le registre du monde réserve les membres uniques naturels à travers les dimensions et les redémarrages. L’œuf de Julius et `/summon blackclover:julius_novachrono` restent utilisables pour invoquer volontairement un autre Julius. Par défaut, le garde de Diamond, l’éclaireur de Spade et le capitaine de Spade apparaissent avec des fréquences et des conditions distinctes. Les mages sans nom viennent en groupes de deux à quatre, parfois face à un groupe ennemi (`[rpg] skirmishChance`) : voir [PROGRESSION.md](PROGRESSION.md), section 7. Un capitaine de Spade permet de remplir le défi de rang sans devoir vaincre Julius. **Une configuration écrite avant le 14 décembre 2026 garde ses anciennes valeurs** (biomes, plafonds, et surtout la Force du bandit, trop élevée pour un débutant) : supprimer les sections `[rpg.npcs.*]` de `blackclover-common.toml` pour prendre les nouvelles. Yami Sukehiro (unique, plaines et forêts, joueur de niveau 30) et Lucifero (unique, biomes sombres, joueur de niveau 50) apparaissent rarement, Lucifero beaucoup plus rarement ([YAMI_PNJ.md](YAMI_PNJ.md), [LUCIFERO.md](LUCIFERO.md)).

## Ajouter du contenu

- **Personnage jouable**. Enregistre l’attribut et ses sorts dans `MagicAttributes`. Ajoute une entrée dans `RpgCharacters` si tu veux un nom de personnage distinct du nom de la magie. Le personnage référence le kit existant et l’écran reprend ce catalogue.
- **PNJ**. Déclare son profil dans `RpgNpcDefinition`, crée l’entrée dans `ModEntities` et associe un rendu dans `TimeClientEvents`. La classe de base `RpgNpcEntity` fournit le comportement diplomatique, le combo, les ressources magiques et les conditions d’apparition. Une faction hors royaume peut déjà avoir son identifiant propre. La diplomatie configurable se calcule actuellement à partir du royaume.
- **Sort compatible PNJ**. Ajoute une implémentation de `Spell.castNpc` quand la visée et l’effet supportent une entité vivante. Ajoute son identifiant à `spells` ou `tacticalSpells` dans le profil. `Spell.npcUse` permet de préciser le rôle et la portée. Les attaques offensives temporelles partagent déjà `TimeOffense`. L’interception passive des projectiles de Julius utilise son propre rendu GeckoLib.
- **Exploit**. Ajoute le seuil et la récompense dans `RpgAchievement`, son texte dans les langues et un progrès dans `data/blackclover/advancements/rpg`, avec le critère `earned` et le déclencheur `minecraft:impossible`. Le moteur valide le critère, paie la récompense une seule fois et ouvre le progrès Minecraft.
- **Mission**. Une future mission pourra obtenir de l’XP par `RpgProgression.grantExperience` et ajuster la réputation par `RpgProfile.adjustReputation`. Le producteur de la récompense doit enregistrer son accomplissement pour rendre le versement idempotent.

Identifiants des exploits livrés :

`first_victory`, `ten_victories`, `fifty_victories`, `hundred_victories`, `physical_damage`, `magic_mastery`, `seasoned`, `senior_defeated`, `captain_defeated`, `stronger_opponent`, `promoted`, `explorer`, `trusted`.

## Compatibilité et tests

Minecraft 1.20.1, Forge et Java 17 restent les cibles. Le protocole de combat est la version 9. En multijoueur, installer le même JAR côté client et serveur. Les royaumes sont des affiliations dans le monde Minecraft. Leur construction, les missions et les transformations raciales sont des chantiers distincts.

Voir [les commandes et critères de validation](../technique/TESTING.md), ainsi que [l’architecture du mod](../technique/ARCHITECTURE.md).
