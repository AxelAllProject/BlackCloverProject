# Premiers boss de l'histoire

Quatre adversaires nommés, un par étape des chapitres 1 à 3 des chevaliers (lot C de [LOTS_PROGRESSION](../projet/LOTS_PROGRESSION.md)). Ils ne sont **pas jouables** : trois ou quatre sorts simples, aucun ultime, aucune forme, aucun bloc cassé, et un grimoire classique à trois feuilles commun à tous, teinté par la magie.

## Qui, quand, et contre quel joueur

| Boss | Chapitre · exploit | Vient dès le niveau | Grade | PV | Mesuré contre |
|---|---|---|---|---|---|
| Revchi | 1 · `EXAM_REVCHI` | 3 | Junior (8) | 92 | niveau 4, poings nus |

Un boss est unique et ne vient que pour un joueur dont l'histoire le demande : sa chance d'apparition ordinaire est nulle. À son arrivée, le joueur reçoit un message avec la direction. S'il reste dix minutes loin de tout joueur, sa place se libère et il revient près de qui le cherche. La voie des démons (Spade) ne le rencontre pas : ses chapitres ne le demandent pas. Œuf d'apparition dans l'onglet créatif.

## Sorts

Chaque sort s'annonce, puis frappe. Pendant son geste, le boss ne bouge plus : c'est le moment de s'écarter ou de le punir.

**Revchi, magie des chaînes**
- *Chaîne crochet* : tourne 0,55 s dans sa main, part en ligne droite, ramène la cible devant lui. Un mur ou un pas de côté l'évite.
- *Chaîne fauchante* : 0,5 s d'annonce, 4,3 blocs, devant et sur les côtés. Un saut passe au-dessus ; son dos est découvert.
- *Chaînes du sol* : cercle de 2,4 blocs, 1 s d'annonce. Immobilise 1,2 s et **scelle le mana** 2,5 s : aucun sort, mais les poings, l'épée et l'esquive restent. Durées réduites si la cible est plus gradée.

## Où se trouve quoi

- `entity/NamedMageEntity` : une seule classe pour tous ; le modèle porte le nom de la fiche, l'IA est `NpcCombatGoal`.
- `magic/named/` : `NamedMagic` (une magie par boss, refusée aux joueurs), `NamedSpell` (portée, rôle, durée du geste), un fichier d'effets par magie.
- `entity/NamedBoltEntity` (projectiles tenus en main puis lancés) et `entity/NamedFieldEntity` (zones annoncées). Dessin : `client/NamedFx` (lueurs) et `client/render/NamedSpellRenderer` (matière).
- Modèles : `tools/make_first_bosses.py`, atelier `tools/boss_kit.py`, grimoire `tools/make_classic_grimoire.py`. Ils écrivent geo, animations, texture et `blockbench/*.bbmodel`. Une retouche faite dans Blockbench doit être reportée dans le script.

## Ajouter un exploit à un chapitre déjà ouvert

Un chapitre terminé le reste : il est enregistré (`FinishedChapters`). Le nouvel exploit se rattrape sans refermer le chapitre, reprendre la Peau de mana ni rompre la paix des elfes (`StoryLine.asked`). Les sauvegardes d'avant cette liste sont relues sans compter les exploits marqués `addedLater` dans `StoryQuest`. Seule la part de statistiques de l'exploit manquant est à regagner.
