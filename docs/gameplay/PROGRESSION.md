# Progression : l'histoire, les exploits, la renommée

Document de référence de la progression. Il dit où va le mod, dans quel ordre, et ce qui est déjà codé. Les faits de l'œuvre viennent de [LORE_histoire_arcs.md](../lore/LORE_histoire_arcs.md) (**spoilers jusqu'à la fin du manga**). Les prompts des lots à venir sont dans [LOTS_PROGRESSION.md](../projet/LOTS_PROGRESSION.md).

## 1. Le principe

Tout passe par les exploits. Le joueur choisit un personnage et un camp, combat les factions ennemies de son chapitre, obtient des exploits, et chaque exploit lui donne des statistiques. Les chapitres suivent les arcs de Black Clover. Au bout de la ligne, il affronte Lucifero puis Lucius **à égalité**.

```
combattre ─► victoires par faction ─► exploits du chapitre ─► statistiques + renommée
    ▲                                        │
    └── nouveaux ennemis, plus forts ◄── chapitre terminé ─► capacités et formes, factions qui changent de camp
```

Trois règles tiennent l'ensemble :

1. **Un exploit = une part du bonus final.** Chaque camp vaut 1 000 points de poids, répartis sur ses chapitres. Rien n'est donné d'un coup.
2. **Seul le chapitre en cours paie**, mais les compteurs tournent depuis le début : aucune victoire n'est perdue.
3. **Un chapitre n'ouvre que quand ses personnages existent.** Avant, il s'affiche « À venir ». Le jeu ne promet jamais un combat impossible.

## 2. Les deux camps

| Camp | Qui | Fil conducteur |
|---|---|---|
| **Chevaliers** | Royaumes de Clover, Diamond et Heart | L'histoire du manga, de l'examen au Jugement dernier |
| **Enfer** | Race démon, personnage de Lucifero, ou royaume de Spade (tenu par la Triade noire) | L'histoire vue d'en face : abattre Clover, puis prendre le trône |

Le camp se déduit de la création du personnage, il n'ajoute aucun écran. La ligne de l'Enfer est une invention pour le mod, bâtie sur les mêmes personnages.

## 3. Les chapitres

Poids sur 1 000. ✅ ouvert aujourd'hui, ⬜ attend ses personnages.

### 3.1 Chevaliers

| # | Chapitre | Arc (ch.) | Adversaires | Poids | À la clé |
|---|---|---|---|---:|---|
| 1 ✅ | L'examen des chevaliers | 1 (1–10) | Bandits, puis **Revchi** ✅ | 30 | Première robe |
| 2 ✅ | Premières missions | 1 (1–10) | Bandits, éclaireurs, puis **Heath Grice** ✅ | 40 | |
| 3 ✅ | Le donjon | 2 (11–21) | Mages de Diamond, un capitaine, puis **Lotus** et **Mars** ✅ | 60 | **Peau de mana** |
| 4 ✅ | L'attaque de la capitale | 3 (22–37) | **Catherine**, **Valtos**, **Sally**, puis la vague de morts-vivants et **Rades** ✅ | 60 | |
| 5 ⬜ | L'Œil du Soleil de minuit | 4 (38–56) | Baro, mages encapuchonnés, Patry sous le nom de « Licht » | 70 | Ki |
| 6 ⬜ | Le temple sous-marin | 5 (57–74) | Vetto | 70 | |
| 7 ⬜ | La forêt des sorcières | 6 (75–101) | Généraux de Diamond, Ladros, Fana | 70 | Première forme |
| 8 ⬜ | Les Chevaliers royaux | 7 (102–149) | Tournoi, Rhya, Patry | 60 | Deuxième forme |
| 9 ⬜ | La colère des elfes | 8 (150–228) | Elfes réincarnés, Patry elfe noir, **Zagred** | 110 | **Zone de mana**, paix avec les elfes |
| 10 ⬜ | Le royaume de Heart | 9 (229–260) | Disciples noirs, premier combat contre la Triade | 80 | Magie ultime |
| 11 ⬜ | L'assaut de Spade | 10 (261–310) | Dante, Vanica, Zenon, Megicula | 110 | Union, Stade saint |
| 12 ⬜ | L'arbre de Qliphoth | 10 (311–331) | Lilith, Naamah, **Lucifero** | 120 | Forme finale |
| 13 ⬜ | Le Jour du Jugement | 11 (332–392) | Paladins, clones, **Lucius** | 120 | Fin de l'histoire |

Les quatre boss des chapitres 1 à 3 sont décrits dans [PREMIERS_BOSS.md](PREMIERS_BOSS.md) : quand ils viennent, leurs sorts, et le joueur contre lequel ils ont été mesurés. Le chapitre 4, ses trois mages, l'événement de l'attaque et Rades sont dans [ATTAQUE_CAPITALE.md](ATTAQUE_CAPITALE.md).

### 3.2 Enfer

| # | Chapitre | Adversaires | Poids | À la clé |
|---|---|---|---:|---|
| 1 ✅ | Le pacte | Chevaliers de Clover | 40 | |
| 2 ✅ | La chasse aux grimoires | Chevaliers, bandits | 60 | |
| 3 ✅ | La guerre des frontières | Mages de Diamond | 80 | **Peau de mana** |
| 4 ✅ | La chute du Taureau noir | Vingt-cinq chevaliers, **Yami** | 100 | |
| 5 ⬜ | La purge des elfes | Vetto, Fana, Rhya, Patry | 110 | **Zone de mana**, première forme |
| 6 ⬜ | La chute de l'Empereur-Mage | Capitaines, **Julius** | 130 | |
| 7 ⬜ | La Triade noire | Vanica, Zenon, Dante | 150 | Puissance démoniaque 80 % |
| 8 ⬜ | Le trône de l'Enfer | Lilith, Naamah, **Lucifero** | 170 | 100 %, forme finale |
| 9 ⬜ | Le dernier jugement | Paladins, **Lucius** | 160 | Fin de l'histoire |

Une fois Yami vaincu, le joueur du camp de l'Enfer a versé 280 points sur 1 000 ; celui des chevaliers, 130 après le donjon.

### 3.3 Ce que l'histoire change dans le monde

| Faction | Chevaliers | Enfer |
|---|---|---|
| Elfes (Patry, apôtres) | Hostiles, puis **alliés** une fois le chapitre 9 terminé | Toujours hostiles |
| Humains de l'Œil du Soleil de minuit | **Toujours hostiles** : le démon vaincu, eux n'ont été trompés par personne | Toujours hostiles |
| Elfes et humains de l'Œil, joueur de race elfe | Neutres dès le début | Hostiles |
| Démons | Hostiles | Neutres : ils laissent passer les leurs |
| Cible du chapitre en cours | Hostile, sans coût de réputation | Idem |
| Le reste | Réputation et diplomatie habituelles | Idem |

Dans l'œuvre, les elfes ne sont hostiles que par erreur : **Zagred**, démon de haut rang à la magie du Verbe, a monté leur massacre et fait accuser les humains (ch. 196–212). Le vaincre clôt le chapitre 9. Patry, Vetto, Fana et Rhya passent alors du côté de Clover, et reviennent en alliés au chapitre 13.

L'état est propre à chaque joueur : en multijoueur, Patry peut être l'ennemi de l'un et l'allié de l'autre.

## 4. La renommée

La renommée mesure la réputation de combattant. Elle vient des PNJ vaincus et des exploits d'histoire, et ne baisse jamais.

| Adversaire | Renommée | Titre | Seuil |
|---|---:|---|---:|
| Bandit (puissance 1) | 5 | Inconnu | 0 |
| Chevalier junior (2) | 9 | Remarqué | 40 |
| Garde de Diamond (4) | 21 | Connu | 150 |
| Capitaine (7) | 48 | Réputé | 400 |
| Empereur-Mage (8) | 59 | Célèbre | 900 |
| Démon suprême (9) | 70 | Légendaire | 2 000 |
| | | Mythique | 4 000 |

- Un adversaire plus faible de trois paliers ne rapporte que le quart.
- Chaque titre ajoute 25 % d'apparitions des royaumes ennemis : un nom connu attire du monde.
- Les PNJ demandés par le chapitre viennent 2,5 fois plus souvent, avec une chance minimale de 8 % par contrôle.
- Un exploit de faction appelle ses mages sans nom. Un personnage unique ne vient que pour l’exploit qui porte son nom : Julius n’attend pas un débutant.
- Les PNJ créés par œuf ou commande ne rapportent rien, comme pour l'XP.

## 5. Les déblocages

| Capacité | Type | Ouverte par | Effet prévu | État |
|---|---|---|---|---|
| **Peau de mana** | Passif | Chapitre 3 | 20 % des dégâts sont payés en mana ; plus rien à sec | ✅ |
| **Ki** | Passif | Chapitre 5 | Prévenir d'une attaque dans le dos, esquive améliorée | ⬜ |
| **Zone de mana** | Actif | Chapitre 9 (Enfer : 5) | Touche dédiée, coût par seconde. Les sorts compatibles partent de n'importe où dans la zone, avec plus de portée et de puissance | ✅ touche **N** |
| **Magie ultime** | Actif | Chapitre 10 | Variante ultime d'un sort du personnage | ⬜ |
| **Formes** | Actif | Chapitres 7 à 12 | Propres à chaque personnage (section 6) | Patry ✅, touche **Y** |

Dans le manga, la peau de mana n'est nommée qu'avant le tournoi (~ch. 108) et la zone de mana au ch. 137. La peau de mana arrive plus tôt ici parce que presque tous les chevaliers en ont une sans le savoir, et que le joueur a besoin d'un premier déblocage tôt.

### 5.1 Peau de mana

- Part des dégâts payée en mana, mesurée après l'armure et la résistance. Le vide et `/kill` ne sont jamais absorbés.
- À sec, elle tombe. Elle revient quand le mana remonte à 15 % de la réserve, même après une reconnexion.
- Fine pellicule de la couleur de la magie au moment de l'impact, rien en permanence. Icône au-dessus du panneau de mana : elle s'éclaire à l'impact et se fend à sec.

### 5.2 Zone de mana

- **N** l'ouvre et la referme. La première seconde est payée à l'ouverture, puis 3 % de la réserve par seconde. Elle se ferme seule quand le mana manque. Recharge de 20 s à partir de la fermeture.
- Dedans, les sorts du lanceur font +25 % de dégâts et portent 35 % plus loin.
- Un sort compatible le déclare (`Spell.manaZone`) : il naît quelques blocs devant le point visé au lieu de la main, dans un rayon de 16 blocs, jamais derrière un mur. Les autres se lancent normalement.
- Rendu commun : un anneau bas qui suit le relief, teinté par la magie, et un petit anneau là où naît le sort.

| Personnage | Sorts compatibles |
|---|---|
| Julius | Chrono Blast, Chrono Barrage |
| Patry | Épées lumineuses du jugement, Éclair qui fend le ciel |
| Yami | Taillade voilée de ténèbres, Estoc mortel (sans la ruée : la pointe naît devant la cible) |
| Lucifero | Index du Roi, Singularité |

**PNJ.** Tout PNJ de rang Capitaine ou plus a les deux, avec les mêmes valeurs. Il ouvre sa zone face à un adversaire en vue et dans le rayon, avec au moins 90 % de son mana ; il la referme sans adversaire ou sous 70 %, pour garder de quoi lancer ses sorts.

Réglages : sections `[manaSkin]` et `[manaZone]` de `config/blackclover-common.toml`.

## 6. Un personnage se code jusqu'au bout

Un personnage est « fait » quand il a **tout** : modèle Blockbench dédié, animations, sorts, PNJ, ultime, **toutes ses formes**, et ses exploits. On n'en commence pas un nouveau avant d'avoir fini le précédent. C'est ce qui a manqué à Licht, retiré du jeu pour cette raison (section 9).

Cette règle vaut pour les personnages **jouables**. Un PNJ nommé que le joueur ne peut pas jouer (Revchi, Heath, Lotus, Mars, Rades…) reste simple : un modèle à lui, un grimoire classique, trois ou quatre compétences sans démesure, ni ultime ni forme.

| Personnage | En jeu | Formes à ajouter, dans l'ordre |
|---|---|---|
| Julius | Adulte, 10 sorts | Zone de mana (ch. 143) → magie du temps ultime (ch. 389) |
| Patry ✅ | Lumière, 6 sorts, ultime, deux formes ([PATRY.md](PATRY.md)) | **Elfe noir**, lumière démoniaque (ch. 197) → protecteur d'Elysia (ch. 265) |
| Yami | Ténèbres, 6 sorts, ultime | Zone de mana et Equinox (ch. 211) → **hôte d'Adramelech** (ch. 385) |
| Lucifero ✅ | 50 %, 7 sorts, ultime, une forme ([LUCIFERO.md](LUCIFERO.md), audit canon §11) | **Puissance entière du corps partiel** : épines, cornes épaissies, troisième œil (ch. 324) |
| Nacht ✅ | Ombre, 11 sorts, ultime, cinq formes ([NACHT.md](NACHT.md)) | Canis → Equus → Felis → Gallus → quatre démons (ch. 270–376) |
| Zenon | Modèles prêts | 55 % → 100 % → cœur de démon (ch. 238–307) |
| Zagred | Rien | Caché dans Ronne → corps retrouvé (ch. 196) |
| Lucius | Rien | Base → clones → Wizard Emperor → noyau exposé (ch. 331–389) |

## 7. Le monde vivant : les mages de base

Entre deux personnages connus, le joueur croise des mages sans nom. Ils font l'XP du début et peuplent toute l'aventure.

| Mage | Faction | Rang | Éléments | Joueur | Chapitres |
|---|---|---|---|---|---|
| Bandit ✅ | `road_bandits` | Apprenti | feu, terre (projectile seul) | 1+ | 1–2 |
| Chevalier de Clover ✅ | `clover_magic_knights` | Junior | eau, vent, feu | 1+ | tous |
| Chevalier intermédiaire ✅, supérieur ✅ | `clover_magic_knights` | Intermédiaire, Supérieur | eau, vent, feu, foudre | 8+, 14+ | 2+ |
| Éclaireur ✅, capitaine ✅ de Spade | `spade_patrol` | Junior, Capitaine | glace ou eau ; glace ou foudre | 1+, 15+ | 2+ |
| Garde de Diamond ✅ | `diamond_mages` | Supérieur | terre, foudre | 1+ | 3, 7 |
| Disciple de glace de Heath ✅ | `eye_of_the_midnight_sun` | Junior | glace | 5+ | 2 |
| Mage encapuchonné de l'Œil ✅ | `eye_of_the_midnight_sun` | Intermédiaire | vent, terre, foudre | 12+ | 4–8 |
| Mort-vivant de Rades ✅ | `eye_of_the_midnight_sun` | Apprenti | aucune | 12+ | 4 |
| Elfe réincarné | `elf_apostles` | Grand | variable | | 9 |
| Disciple noir | `dark_disciples` | Vice-capitaine | démoniaque, 40 % | | 10–11 |
| Démon inférieur, démon moyen | `underworld_devils` | Démon inf., moyen | griffes, souffle | | 11–12 |

✅ : en jeu, avec sa tenue, sa magie et son œuf. « Joueur » : niveau minimal du joueur pour une apparition naturelle.

### 7.1 Leur magie

Six éléments, un seul code (`magic/element/ElementMagic`, réglé par `Element`). Chaque mage en tire **un** à sa création, parmi ceux de sa fiche ; il le garde dans la sauvegarde, et son grimoire en a la couleur. Aucun joueur ne peut choisir ces magies.

| Élément | Projectile | Zone | Marque |
|---|---|---|---|
| Feu | Boule de feu | Brasier | Brûle |
| Eau | Orbe | Geyser | Repousse, éteint |
| Vent | Lames tournantes | Tourbillon | Soulève |
| Terre | Rocher, lent et lourd | Pics de pierre | Ralentit |
| Glace | Lance de glace | Cristaux | Ralentit nettement, givre l'écran |
| Foudre | Éclair, le plus rapide | Foudroiement | Fige un instant |

- La **zone** s'annonce par un anneau au sol qui se remplit pendant 14 à 22 ticks, puis frappe une seule fois : un pas de côté suffit. Un Apprenti ne la connaît pas.
- Les dégâts viennent du rang : `(2,2 + 0,55 × puissance) × force de l'élément`, la moitié en plus pour la zone. Les entraves suivent l'écart de rang, comme tous les contrôles.
- Ces sorts ne cassent aucun bloc et épargnent les alliés du lanceur.

### 7.2 Leurs groupes

- Ils apparaissent par **deux à quatre** (moins près d'un débutant), d'une même faction, menés par le plus gradé. Hors combat, les autres le suivent ; s'il tombe, le suivant en grade mène. En combat, ils prennent la même cible.
- Près d'un joueur de niveau 1 à 3, un mage vient **seul**, à plus de 40 blocs d'un camarade déjà présent. Du niveau 4 au niveau 7, ils viennent par **deux**. Ensuite, le groupe normal.
- Le bandit est réglé pour ce débutant : 20 PV, −55 % de Force et −40 % de Magie. Mesure en difficulté normale, joueur de niveau 1 aux poings, sans armure, ni esquive, ni sort, ni régénération : 42 victoires sur 42 contre un bandit, 1 sur 13 contre deux, 0 sur 16 contre trois. Esquive, épée et sorts sont faits pour renverser le deux contre un.
- Un groupe sur trois environ (`skirmishChance`, 0,35) arrive avec un groupe ennemi à portée de vue : la bataille commence sans le joueur.
- Les personnages uniques restent seuls et ne rejoignent jamais un groupe. Un boss demandé par un chapitre ne vient que pour ce joueur, qui reçoit un message avec sa direction ; deux boss ne viennent jamais ensemble.

### 7.3 Leurs tenues

`tools/make_mage_outfits.py` dessine tout, sans image source : une peau par variante (trois par mage : visage, cheveux, teinte) et les pièces en volume de `MageGearLayer` (cape, col, épaulières, pans, capuche, grimoire). La cape s'allonge avec le grade. Pour ajouter un mage : une fiche dans `RpgNpcDefinition`, une fonction dans ce script, ses pièces dans `MageGearLayer`.

## 8. L'équilibre final

But : une fois tous les exploits obtenus, le duel contre Lucifero, puis Lucius, se joue à **50-50**.

Chaque exploit verse sa part d'un bonus final réglable (`[rpg.story.finalBonus]`), au-delà des plafonds de `[rpg.stats]` :

| Statistique | Plafond sans histoire | Bonus de toute l'histoire | Joueur en fin de ligne |
|---|---:|---:|---:|
| Force, Magie | +65 % | +35 % | +100 % |
| Vitalité | +24 PV | +76 PV | 120 PV |
| Résistance | 32 % | +18 % | 50 % |
| Agilité | +20 % | +8 % | +28 % |
| Mana | +150 | +250 | +400 |

**Ces valeurs sont un point de départ calculé, pas un équilibre mesuré.** Repère : le coup de poing de Lucifero (24, +65 % de Force) retire alors environ 20 PV avant armure, soit six coups francs. La mesure se fera en vrais duels au lot « Équilibre final », quand la ligne sera complète, en visant 45 à 55 % de victoires.

Deux réglages attendent ce lot :

- un grade **« Au-delà des limites »** (puissance 9) donné en fin d'histoire à tout personnage, pour que Yami ou Patry puissent tenir tête à Lucifero ;
- un **grade maximal par chapitre**, pour qu'on ne devienne pas Empereur-Mage en chassant des zombies. Activé aujourd'hui, il bloquerait tout le monde au chapitre 3.

## 9. Licht est retiré

Licht n'avait ni modèle dédié en jeu ni vraies attaques. Il n'apparaît plus, n'a plus d'œuf en mode créatif et ne s'invoque plus. Son identifiant, ses objets et ses sources Blockbench restent : les anciennes sauvegardes s'ouvrent, et plusieurs GameTests de combat s'en servent comme adversaire. Son retour a une place dans l'histoire : le **vrai** Licht se réveille au chapitre 9.

Depuis le 16 décembre 2026, il a un vrai modèle (`blockbench/licht.bbmodel`, géométrie `licht_player`, dessiné par `tools/blockbench/licht_body.js`) et un rendu propre (`LichtRenderer`). Il a son apparence de l'arc des elfes : longue crinière blanche, oreilles d'elfe, marques rouges, tunique à manches évasées, ceinture-écharpe violette à boucle dorée, jambières bleu marine et pieds nus. Ses compétences n'ont pas changé, et son statut non plus : il reste retiré jusqu'à ce chapitre.

## 10. Dans le code

| Fichier (`rpg/`) | Rôle |
|---|---|
| `StoryCamp` | Camp déduit de la race, du personnage et du royaume |
| `StoryChapter` | Chapitres, ordre, poids, ouverture, capacités |
| `StoryQuest` | Exploits d'histoire |
| `StoryObjective` | Ce qu'un exploit compte |
| `StoryUnlock` | Capacités ; tester avec `StoryLine.unlocked(profil, capacité)` |
| `StoryLine` | Avancée, bonus, hostilités, apparitions |
| `StoryFame` | Renommée et titres |

**Ouvrir un chapitre** : coder ses PNJ, ajouter ses lignes dans `StoryQuest`, les textes `rpg.blackclover.quest.<id>` et `.detail` dans les deux langues, un progrès par exploit dans `data/blackclover/advancements/story/`, puis passer `open` à vrai. `StoryTests.storyLineDataIsConsistent` refuse un oubli : poids faux, cible inconnue, progrès manquant, chapitre ouvert derrière un chapitre fermé.

**Ajouter un exploit à un chapitre déjà ouvert** : marquer la ligne `addedLater`. Un chapitre terminé le reste, garde ses capacités et n'en bloque aucun autre ; l'exploit se rattrape. Détail dans [PREMIERS_BOSS.md](PREMIERS_BOSS.md#ajouter-un-exploit-à-un-chapitre-déjà-ouvert).

**Essayer** : `/blackclover chapter <joueur>` termine le chapitre en cours, `/blackclover capital <joueur> start|stop` lance ou arrête l'attaque de la capitale, `/blackclover fame <joueur> <quantité>` ajoute de la renommée, `/blackclover unlock <joueur> <mana_skin|mana_zone>` accorde une capacité sans l'histoire (`/blackclover reset` la retire). En jeu, `J` puis l'onglet **Histoire**.

Les sauvegardes d'avant s'ouvrent sans conversion : renommée et victoires par faction partent de zéro, le niveau, le rang et les biomes déjà obtenus comptent.
