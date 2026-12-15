# Premiers boss de l'histoire

Quatre adversaires nommés, un par étape des chapitres 1 à 3 des chevaliers (lot C de [LOTS_PROGRESSION](../projet/LOTS_PROGRESSION.md)). Ils ne sont **pas jouables** : trois ou quatre sorts simples, aucun ultime, aucune forme, aucun bloc cassé, et un grimoire classique à trois feuilles commun à tous, teinté par la magie.

## Qui, quand, et contre quel joueur

| Boss | Chapitre · exploit | Vient dès le niveau | Grade | PV | Mesuré contre | Victoires du joueur |
|---|---|---|---|---|---|---|
| Revchi | 1 · `EXAM_REVCHI` | 3 | Junior (8) | 92 | niveau 4, poings nus | 11 sur 14 |
| Heath Grice | 2 · `MISSION_HEATH` | 8 | Intermédiaire (19) | 126 | niveau 9, poings et cuir | 12 sur 14 |
| Lotus Whomalt | 3 · `DUNGEON_LOTUS` | 12 | Senior (24) | 164 | niveau 15, épée et armure de fer | 14 sur 14 |
| Mars | 3 · `DUNGEON_MARS` | 14 | Senior (26) | 176 | niveau 15, épée et armure de fer | 10 sur 14 |

Les duels sont joués par un joueur **simulé** (`test/BossDuel`) : il sort des zones annoncées et frappe, mais n'esquive pas (touche dédiée), ne garde pas et ne lance aucun sort. Détail et autres niveaux dans [TESTING.md](../technique/TESTING.md).

Un boss est unique et ne vient que pour un joueur dont l'histoire le demande : sa chance d'apparition ordinaire est nulle. À son arrivée, le joueur reçoit un message avec la direction. S'il reste dix minutes loin de tout joueur, sa place se libère et il revient près de qui le cherche. La voie des démons (Spade) ne le rencontre pas : ses chapitres ne le demandent pas. Œuf d'apparition dans l'onglet créatif.

## Sorts

Chaque sort s'annonce, puis frappe. Pendant son geste, le boss ne bouge plus : c'est le moment de s'écarter ou de le punir.

**Revchi, magie des chaînes**
- *Chaîne crochet* : tourne 0,55 s dans sa main, part en ligne droite, ramène la cible devant lui. Un mur ou un pas de côté l'évite.
- *Chaîne fauchante* : 0,5 s d'annonce, 4,3 blocs, devant et sur les côtés. Un saut passe au-dessus ; son dos est découvert.
- *Chaînes du sol* : cercle de 2,4 blocs, 1 s d'annonce. Immobilise 1,2 s et **scelle le mana** 2,5 s : aucun sort, mais les poings, l'épée et l'esquive restent. Durées réduites si la cible est plus gradée.

**Heath Grice, magie de la glace**
- *Crocs de glace* : trois crocs flottent au-dessus de lui puis partent l'un après l'autre. Son disciple, lui, n'en lance qu'un.
- *Rempart de glace* : arrête 75 % des coups venus de face pendant 3,5 s au plus. Il garde la direction où il a été levé : en faire le tour suffit, et il cède après 14 points absorbés.
- *Ensevelissement* : cercle de 3,7 blocs, 1,4 s d'annonce. Immobilise 1,3 s sans sceller le mana.

Il est vaincu, rien de plus : sa fin dans le manga n'est pas montrée.

**Lotus Whomalt, magie de la fumée**
- *Volutes entravantes* : lentes, elles suivent leur cible ; un pas de côté brusque ou un mur les déborde. Ralentissent et affaiblissent 2,2 s.
- *Nuage de fumée* : 1,1 s d'annonce, puis 6,5 s de fumée sur 4,4 blocs. Il ne frappe qu'en se refermant ; ensuite il cache la vue tant qu'on reste dedans.
- *Retraite en fumée* : seulement sous la moitié de ses PV. Il disparaît 1,5 s et reparaît 5 à 10 blocs plus loin, sans traverser les murs.

**Mars, magie du cristal et flamme du phénix**
- *Pics de cristal* : couloir de 9,5 blocs, large de 2,2, 0,8 s d'annonce. Un pas de côté suffit.
- *Lame de cristal* : couloir de 5,2 blocs, large de 3, 1 s d'annonce. Son coup le plus fort.
- *Armure de cristal* : arrête 45 % des coups de tous les côtés pendant 8 s, et vole en éclats après 24 points absorbés.
- *Flamme du phénix* : seulement sous la moitié de ses PV. Il se fige 1,5 s puis reprend 20 % de ses PV. **Un seul coup l'interrompt.**

Ses coups d'épée sont volontairement adoucis (`STRENGTH` −0,6) : à pleine force, ses enchaînements tuaient un joueur de niveau 15 en cinq secondes.

Lotus et Mars appartiennent au même chapitre : ils ne viennent jamais ensemble (`RpgNpcSpawns.bossNearby`).

## Où se trouve quoi

- `entity/NamedMageEntity` : une seule classe pour tous ; le modèle porte le nom de la fiche, l'IA est `NpcCombatGoal`.
- `magic/named/` : `NamedMagic` (une magie par boss, refusée aux joueurs), `NamedSpell` (portée, rôle, durée du geste), un fichier d'effets par magie.
- `entity/NamedBoltEntity` (projectiles tenus en main puis lancés) et `entity/NamedFieldEntity` (zones annoncées). Dessin : `client/NamedFx` (lueurs) et `client/render/NamedSpellRenderer` (matière).
- Modèles : `tools/make_first_bosses.py`, atelier `tools/boss_kit.py`, grimoire `tools/make_classic_grimoire.py`. Ils écrivent geo, animations, texture et `blockbench/*.bbmodel`. Une retouche faite dans Blockbench doit être reportée dans le script.

## Ajouter un exploit à un chapitre déjà ouvert

Un chapitre terminé le reste : il est enregistré (`FinishedChapters`). Le nouvel exploit se rattrape sans refermer le chapitre, reprendre la Peau de mana ni rompre la paix des elfes (`StoryLine.asked`). Les sauvegardes d'avant cette liste sont relues sans compter les exploits marqués `addedLater` dans `StoryQuest`. Seule la part de statistiques de l'exploit manquant est à regagner.
