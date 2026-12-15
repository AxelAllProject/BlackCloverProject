# Patry

Chef elfe de l'Œil du Soleil de minuit, magie de lumière. Lot E de [LOTS_PROGRESSION.md](../projet/LOTS_PROGRESSION.md), partie Patry seulement : Baro, le ki et le chapitre 5 attendent le lot D. Repères du manga : [LORE_histoire_arcs.md](../lore/LORE_histoire_arcs.md).

Trois états, un seul personnage et une seule liste de sorts :

| État | Chapitre du manga | Idée de jeu |
|---|---|---|
| **Base** | 37 | Mage rapide, à distance, qui finit au Rayon |
| **Elfe noir** | 197 | Tout donner pendant 45 secondes : plus rapide, plus dense, plus cher |
| **Protecteur d'Elysia** | 265 | Les mêmes sorts tournés vers les alliés |

Les six sorts gardent leur ordre, leur nom et leur identifiant. Une forme change leur comportement au moment du lancer.

**Commande.** Y prend la première forme, accroupi + Y la seconde ; Y en forme la quitte. Les formes passent par le socle commun du lot H (`form/Form`, `form/Forms`) ; les réglages de Patry sont dans `magic/light/LightForms` et `LightForm`.

**Apparence du joueur.** Avec la magie de lumière, le joueur prend le modèle de Patry, réglable par `patryModel` dans la configuration du client. Comme pour Lucifero, ce modèle ne montre pas les objets tenus, sauf l'épée de lumière.

## 1. Base

Déjà en jeu, inchangée.

| Sort | Portée | Effet |
|---|---|---|
| Épées lumineuses du jugement | 36 | Salve de lames, rafale tenue accroupi |
| Fouet lumineux | 24 | Six claquements en éventail |
| Éclair qui fend le ciel | 40 | Faisceaux en éventail depuis des orbes |
| Rayon lumineux du jugement | 44 | Trait chargé, tranchée et cratère |
| Lumière de guérison | soi | Soin sur 35 ticks |
| Flèches du jugement | 30 | Ultime ([ULTIME_JUGEMENT.md](ULTIME_JUGEMENT.md)) |

## 2. Elfe noir

Patry apprend que les humains n'ont pas trahi son peuple. Le désespoir noircit sa lumière et ouvre la cinquième feuille de son grimoire.

**Apparence.** Même corps, même tenue. Peau gris cendre, sclères noires, iris dorés, marques noires sous les yeux, cheveux blancs ternis. Manteau noirci dont les galons restent dorés. Grimoire noir au trèfle à cinq feuilles.

**Lumière démoniaque.** Elle doit se lire comme une lumière, pas comme les ténèbres de Yami :

| | Lumière de Patry | Lumière démoniaque | Ténèbres de Yami |
|---|---|---|---|
| Cœur | Blanc | **Noir opaque** | Noir violacé |
| Bord | Or diffus | **Liseré blanc et or incandescent, net** | Halo violet |
| Forme | Lames fines | Mêmes lames, arêtes franches | Volutes, fumée |
| Vitesse | Vive | Instantanée, deux temps | Lourde |

**Coût.**

| Réglage | Valeur |
|---|---|
| Durée | 45 s |
| Entrée | 20 % de la réserve de mana |
| Entretien | 1,5 % par seconde ; à sec, la forme tombe |
| Contrecoup à la fin | 6 s sans régénération de mana, et Lenteur |
| Recharge | 90 s après la fin |
| Puissance, portée des sorts | ×1,2 et ×1,2 |

| Sort | Ce qui change |
|---|---|
| Épées | Partent deux fois plus vite, trois lames à la fois ; chaque lame traverse sa première cible |
| Fouet | Claque plus vite, jusqu'à 30 blocs ; le dernier coup ramène la cible vers Patry |
| Éclair | Orbes plus rapprochés dans le temps ; un éclat aveugle brièvement la cible |
| Rayon | Charge plus courte ; la ligne explose une seconde fois, dix ticks après, pour la moitié des dégâts |
| Guérison | **Soin vorace** : moins de soin propre, le reste est pris aux ennemis à 9 blocs |
| Flèches | Sceau et flèches noirs cernés d'or ; après la flèche géante, l'onde aspire les survivants vers le cratère |

## 3. Protecteur d'Elysia

La vérité connue, Patry garde les elfes survivants à Elysia et combat aux côtés des humains.

**Apparence.** Peau claire, cheveux blancs détachés, iris dorés. La **sclère de l'œil gauche reste noire** : c'est la trace du désespoir. Manteau blanc à galons or et sauge, sans le capuchon de l'Œil. Grimoire clair à quatre feuilles, la cinquième gravée, refermée.

**Coût.**

| Réglage | Valeur |
|---|---|
| Durée | 60 s |
| Entrée | 15 % de la réserve |
| Entretien | 1 % par seconde |
| Contrecoup | Aucun |
| Recharge | 60 s après la fin |
| Puissance des sorts | ×0,85 |
| Dégâts subis | −20 % |
| Destruction du terrain | Réduite de moitié |

| Sort | Ce qui change |
|---|---|
| Épées | Seize lames se plantent en **cercle autour de Patry** pendant 5 s : les alliés à l'intérieur encaissent 30 % de moins, les ennemis qui entrent sont entaillés. Huit lames seulement partent vers la cible ; pas de rafale tenue |
| Fouet | Repousse fort les ennemis ; touche aussi les alliés, qu'il soigne un peu et purifie d'un effet négatif |
| Éclair | Marque les ennemis : Surbrillance et Faiblesse |
| Rayon | Blesse les ennemis, soigne les alliés traversés |
| Guérison | Soigne aussi les alliés à 12 blocs ; lançable à pleine vie si l'un d'eux est blessé |
| Flèches | Chaque flèche soigne les alliés du cercle ; la dernière leur donne une absorption |

**Qui est un allié ?** La même équipe, un PNJ en relation alliée, un familier du lanceur. Sans équipe, un autre joueur n'est allié que s'il ne s'est pas battu contre le lanceur.

## 4. Patry PNJ

Règle **commune** à tous les PNJ qui ont une forme, comme la règle des ultimes : en combat, sous 50 % de PV, **une fois par combat**. Le compteur revient à zéro trente secondes après le dernier adversaire. La forme d'un PNJ ne coûte pas de mana et tient toute sa durée.

- Hostile, il passe en **elfe noir**.
- S'il combat avec un joueur allié à moins de 24 blocs, il passe en **protecteur**.
- Le protecteur hors de danger soigne un allié proche tombé sous 60 % de ses PV.
- Julius bat toujours Patry ; la forme ne déplace aucun résultat de duel.

## 5. Déblocages

Toutes les formes sont fermées tant que leur chapitre l'est. Essai : `/blackclover unlock`, retrait : `/blackclover reset`.

| Forme | Chevaliers | Enfer |
|---|---|---|
| Elfe noir | Ch. 7, « Première forme » | Ch. 5, « Première forme » |
| Protecteur d'Elysia | Ch. 8, « Deuxième forme » | Ch. 7 (proposition) |

**Ajustements proposés**, à trancher à l'ouverture de ces chapitres :

1. **Camp de l'Enfer.** La ligne n'a pas de « deuxième forme ». Le protecteur y est rangé au chapitre 7 (La Triade noire) : un Patry passé du côté des démons y protège les siens. Seul le texte d'ambiance change, pas les sorts.
2. **Chevaliers, chapitre 9.** Le joueur Patry y affronterait « Patry elfe noir ». Proposition : l'adversaire devient pour lui un **elfe réincarné sans nom** de même force.
3. **Joueur elfe.** Les elfes lui sont neutres dès le début : l'exploit « Vaincre Patry » du chapitre 8 doit le rendre hostile comme cible de chapitre, règle déjà en place.
4. **Ordre du manga.** L'elfe noir vient au chapitre 9 de l'histoire (ch. 197), le joueur l'obtient au 7. L'écart est voulu : sans lui, Patry n'aurait aucune forme avant la moitié de l'aventure.
