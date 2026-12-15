# L'attaque de la capitale

Chapitre 4 des chevaliers (lot D de [LOTS_PROGRESSION](../projet/LOTS_PROGRESSION.md)). Trois mages de l'Œil du Soleil de minuit, puis une vague de morts-vivants et leur maître, Rades Spirito. Aucun n'est **jouable** : trois sorts simples chacun, aucun ultime, aucune forme, aucun bloc cassé, et le grimoire classique à trois feuilles des [premiers boss](PREMIERS_BOSS.md), teinté par leur magie. Interprétations originales : modèles, textures et sorts sont dessinés ici, sans image ni son de l'œuvre.

## Qui, quand, et contre quel joueur

| PNJ | Exploit | Vient dès le niveau | Grade | PV | Mesuré contre | Victoires du joueur |
|---|---|---|---|---|---|---|
| Catherine | `CAPITAL_CATHERINE` | 15 | Supérieur (27) | 168 | niveau 15, épée et armure de fer | 27 sur 28 |
| Valtos | `CAPITAL_VALTOS` | 16 | Supérieur (28) | 176 | niveau 16, épée et armure de fer | 28 sur 28 |
| Sally | `CAPITAL_SALLY` | 17 | Supérieur (28) | 176 | niveau 17, épée et armure de fer | 28 sur 28 |
| Rades Spirito | `CAPITAL_RADES` | 18, avec l'attaque | Supérieur (30) | 168 | niveau 18, épée et armure de fer | 7 sur 14 |
| Mort-vivant | `CAPITAL_UNDEAD` (20) | 12 | Apprenti (12) | 14 | | |
| Mort numéroté | | avec Rades | Intermédiaire (20) | 22 | | |

Rades est mesuré avec ses morts numérotés : il les lève pendant le duel. Au niveau 14, juste sorti du donjon, le joueur ne gagne que 2 fois sur 14, de justesse. Catherine, Valtos et Sally, qui viennent un par un avant lui, tombent presque toujours : ils ouvrent le chapitre. Le joueur simulé des duels (`test/BossDuel`) a fini les trois premiers chapitres, porte une épée et une armure de fer, sort des zones annoncées et frappe ; il n'esquive pas, ne garde pas et ne lance aucun sort. Détail dans [TESTING.md](../technique/TESTING.md).

Catherine, Valtos et Sally viennent comme les premiers boss : chacun seul, pour le joueur dont l'histoire le demande, avec un message qui donne sa direction ; jamais deux à la fois. Rades ne vient **jamais** de lui-même (`RpgNpcDefinition.eventOnly`) : seulement avec l'attaque. Œufs d'apparition dans l'onglet créatif pour les quatre et pour le mort-vivant.

## Sorts

Chaque sort s'annonce, puis frappe. Pendant son geste, le mage ne bouge plus. Durées d'entrave réduites si la cible est plus gradée, comme tous les contrôles.

**Catherine, magie de la cendre** : sorcière qui vole la magie des autres pour rester jeune.
- *Cendre maudite* : boule de cendre semée de braises. Affaiblit 2,5 s et ronge 12 points de mana.
- *Pluie de cendres* : cercle de 3,2 blocs, 1,2 s d'annonce ; la cendre tombe déjà pendant l'annonce. Aveugle 1,5 s.
- *Vol de jeunesse* : seulement sous la moitié de ses PV, sa proie à moins de 7,5 blocs et en vue. Un lien de cendre la relie à sa proie pendant 1,6 s ; au bout, elle reprend 15 % de ses PV, et sa proie est ralentie, affaiblie 3 s et perd 25 points de mana. **Un seul coup le rompt**, et s'éloigner du lien aussi.

**Valtos, magie spatiale** : il ne lance rien de sa main.
- *Tir par la porte* : une porte s'ouvre à 3,6 blocs à côté de la cible (l'autre côté ou plus près si un mur gêne, sinon au-dessus), à hauteur de poitrine ; l'éclat en sort 0,8 s plus tard, très vite. On le voit venir de côté.
- *Cinq portes* : cinq portes en cercle autour de la cible, 1 s d'annonce, puis toutes tirent vers le centre (2,4 blocs). Sortir du cercle suffit.
- *Pas de porte* : quand on le serre de près, il passe une porte et reparaît 5 à 10 blocs plus loin, sans traverser les murs.

**Sally, magie du gel** : chercheuse, elle englue pour observer.
- *Salamandre gluante* : boule de gelée qui suit un peu sa cible et vise les pieds. Ralentit fortement 1,8 s.
- *Flaque de gelée* : cercle de 2,6 blocs, 0,9 s d'annonce. Prend les pieds 1,4 s, puis reste gluante 2,5 s : on y avance au ralenti, sans autres dégâts.
- *Coque de gelée* : arrête 55 % des coups de tous les côtés pendant 5 s, et cède après 18 points absorbés.

**Rades Spirito, magie des spectres** : il anime les morts.
- *Spectre errant* : spectre lent qui suit sa cible la première moitié de sa course, puis file droit. Ralentit 1,5 s.
- *Mains des morts* : cercle de 2,3 blocs, 1,1 s d'annonce. Les mains sortent du sol et tiennent la cible sur place 1,3 s : les poings, l'épée et la magie restent.
- *Lever les morts* : il lève ses morts numérotés, un par un, **deux au plus** à la fois. Ils s'effondrent quand il tombe.

**Les morts numérotés** gardent chacun le sort de leur corps : n° 1 dresse une barrière sur Rades (50 % des coups pendant 4 s, s'il se bat et qu'aucune autre ne tient), n° 2 lance une étincelle rapide qui fige un instant, n° 4 tire une balle maudite qui fait luire la cible et l'affaiblit. Le n° 3 n'a aucun sort. Ils viennent dans l'ordre 1, 2, 4, 3.

**Les morts-vivants de la masse** n'ont ni magie ni grimoire : ils marchent lentement et frappent mollement (−45 % de Force). Ils tombent en deux ou trois coups d'épée.

## L'événement

Une fois **Catherine, Valtos et Sally vaincus**, au niveau 18, l'attaque commence pour ce joueur s'il est vivant, en survie, dans l'Overworld, hors du mode paisible, et sans boss à moins de 128 blocs.

1. Un cor sonne et un message donne la direction d'où viennent les morts.
2. **La vague** : 24 morts-vivants à abattre, par groupes de 3 toutes les 2 s, à 30 blocs, **jamais plus de 10 debout à la fois**. Ils marchent sur le joueur même au-delà de leur vue et ne le lâchent pas.
3. **Rades** : la vague abattue, les morts s'arrêtent ; 3 s plus tard Rades apparaît, annoncé avec sa direction. Il lève ses morts numérotés pendant le combat.
4. **Fin** : Rades vaincu, l'exploit tombe, les morts encore debout retournent à la terre.

**Absences.** Déconnexion, mort ou changement de dimension : les morts et Rades disparaissent, l'avancée reste (morts abattus, phase). Au retour, l'attaque reprend 10 s plus tard, d'un lieu neuf ; Rades revient à pleine santé. Un mort rechargé plus tard avec son tronçon, venu d'avant l'absence, disparaît aussitôt. L'attaque en cours est enregistrée avec le monde (`blackclover_capital_attack`).

**Coût.** Une seule passe par seconde et par joueur ; au plus 10 morts debout, plus Rades et deux morts numérotés. Mesure sur le serveur de tests, vague pleine : 2 à 4 ms par tick en moyenne (détail dans [TESTING.md](../technique/TESTING.md)).

**Réglages** (`[rpg.story.capitalAttack]`) : `waveSize`, `aliveCap`, `batch`, `batchTicks`, `distance`, `resumeTicks`. **Essayer** : `/blackclover capital <joueur> start` lance l'attaque d'un joueur qui l'attend, `stop` l'arrête.

Les morts-vivants rôdent aussi, en petits groupes, pendant tout le chapitre 4, près d'un joueur de niveau 12 ou plus : l'exploit des vingt morts se fait avec la vague ou à côté.

## Où se trouve quoi

- Fiches : `rpg/RpgNpcDefinition` (`CATHERINE`, `VALTOS`, `SALLY`, `RADES`, `UNDEAD`, `RADES_CORPSE`).
- Événement : `rpg/CapitalAttack` (déroulement, sauvegarde, absences, commande).
- Morts-vivants : `entity/UndeadEntity` (numéro, maître, un seul sort), rendus sur le rig du joueur comme les mages sans nom.
- Sorts : `magic/named/AshSpells`, `SpaceSpells`, `GelSpells`, `WraithSpells`, `CorpseSpells` ; projectiles et zones dans `NamedBoltEntity` et `NamedFieldEntity`, dessin dans `client/NamedFx`.
- Modèles : `tools/make_first_bosses.py` (Catherine, Valtos, Sally, Rades) ; peaux des morts : `tools/make_mage_outfits.py`.
