# Lucifero, Roi démon à 50 % d'incarnation : fiche de conception

Statut : **validée le 2026-12-07, puis implémentée** sur la branche `claude/mystifying-haibt-5b9e27` ; l'ultime vit sur `claude/lucifero-ultimate-d41c4e` jusqu'à sa fusion. Les écarts entre cette fiche et le code sont listés en section 10. Les chiffres sont des valeurs de départ, à régler en jeu.

Lucifero est le démon le plus haut placé de l'Underworld. Il manie la **magie de gravité**. À 50 % d'incarnation, son corps n'est qu'à moitié formé, et il domine pourtant un champ de bataille entier. Le but est qu'on sente cette puissance dans chaque geste : il ne court pas, il **flotte** ; il ne frappe pas fort, il **écrase**. Tout ce qui l'entoure pèse plus lourd.

Il existe sous deux formes qui partagent le même kit, le même modèle et les mêmes effets :
- **jouable**, comme Yami : le joueur qui prend le personnage Lucifero reçoit la magie de gravité et le modèle remplace son skin ;
- **boss / PNJ** : une entité `blackclover:lucifero`, avec l'IA commune des PNJ et une apparition mise en scène, sans barre de boss (comme Julius et les autres PNJ).

## 1. Référence vidéo

Source : `Astas New Devil Union vs Lucifero  Yami Returns 💀 「Black Clover S2 Ep. 10 AMV」4K 60FPS.mp4` (dossier Téléchargements de l'utilisateur), de **1:00 à 4:00**. Images extraites toutes les secondes, puis en rafales de 0,25 s sur les attaques (`tools/cinematic/video_frames.swift`).

| Temps | Ce qu'on voit | Ce qu'on en retient |
|---|---|---|
| 1:02-1:03 | Une sphère noire suspendue dans le ciel ; un corps en sort, de l'encre noire coule et s'effiloche vers le bas | **Apparition** : il descend d'un vide noir qui dégouline |
| 1:03-1:04 | Vu de dos, les ailes noires s'ouvrent largement au-dessus de la foule | Les ailes s'ouvrent après la sortie du vide |
| 1:05 | Gros plan sur sa main : il lève l'index, ongles noirs | **Geste signature : l'index levé**, puis pointé |
| 1:07-1:08 | Plan aérien rougeoyant : une ville entière enfoncée dans un cratère circulaire à gradins | **Échelle de l'ultime** : un cratère rond, en terrasses, de la taille d'une ville |
| 1:12, 1:19 | Gros plans du visage : sclère noire, iris bleu glacé luminescent, dents serrées | Yeux lumineux visibles de loin (couche émissive) |
| 1:21 | Lucifero en l'air, six ailes déployées, Asta écrasé sous lui | Il domine **par la hauteur** |
| 1:33 | Un anneau noir tourne autour de lui pendant qu'Asta frappe | **Anneau de gravité** défensif |
| 1:34 | Le terrain se dresse en hautes aiguilles de roche autour de lui | Le sol est **arraché vers le haut** |
| 1:35-1:36 | Asta est projeté en diagonale et s'écrase dans un champ de rochers brisés | **Projection écrasante** dans le sol |
| 1:36-1:39 | Combat aérien : longue queue fine, robe noire qui flotte, cheveux blancs jusqu'aux genoux | Silhouette : haut nu rayé, bas en robe, queue, cheveux |
| 1:43-1:46 | Bras écartés, il flotte ; il attrape la lame d'Asta à main nue | **Parade à main nue** |
| 1:47-1:48 | Il pose la paume sur Asta et l'enfonce vers le sol | **Paume écrasante** |
| 1:48-1:50 | L'index se tend vers Asta, au ralenti | **Index du Roi** : pointer suffit |
| 1:51 | Sourire, crocs | Présence, plaisir de dominer |
| 1:52 | Coup de poing au visage ; Asta part au loin à travers une sphère sombre, ondes en arc | **Poing** qui expédie la cible à des dizaines de blocs |
| 1:56-2:06 | Tous les personnages sont plaqués face contre un sol fissuré, incapables de se relever | **Écrasement de zone** : tout le monde cloué au sol |
| 2:07-2:08 | Debout, de face, ailes ouvertes ; derrière lui, une lune bordeaux très sombre, presque fondue dans les nuages | Ciel de crépuscule : **l'ambiance de son ultime**. Pas de lune dans le jeu : rendue en disque rouge vif, elle masquait tout (retirée le 2026-12-08 à la demande de l'utilisateur) |
| 3:14-3:31 | Des pans entiers de château flottent dans le ciel et se disloquent | **Renversement de gravité** : blocs soulevés en l'air |
| 3:43-3:47 | Des tourbillons sphériques traversent la pierre et laissent des trous parfaitement ronds | **Singularités** qui forent des tunnels propres |
| 3:50 | Les habitants plaqués au sol, terrifiés | La pression touche même les spectateurs lointains |

### 1.1 Mesures chiffrées (2026-12-08)

Images toutes les 0,5 s de 1:00 à 4:00, puis rafales de 0,1 à 0,2 s sur le poing (1:51,6-1:54,2), le cratère (1:06,8-1:09) et les corps plaqués (1:55,4-2:07). L'échelle vient de la taille d'un corps (1,8 m, soit 1,8 bloc) : ce sont des **ordres de grandeur**, pas des relevés précis.

| Mesure | Ce qu'on voit | Estimation | Valeur retenue en jeu |
|---|---|---|---|
| Rayon du champ | 1:55-2:07 : Noelle au premier plan et Yami au fond sont plaqués en même temps, à 25-40 longueurs de corps l'un de l'autre ; le plan aérien de 2:06 montre des corps plaqués sur tout le cadre | au moins 50 à 70 m autour de lui | `fieldRadius` **64** (×1,5 en phase 2, donc 96) |
| Durée du plaquage | De 1:55 à 2:07, personne ne se relève | au moins 12 s, sans interruption | renouvelé toutes les 10 ticks tant qu'on est dans le champ |
| Qui résiste | Noelle et Yami (capitaine) rampent et relèvent la tête, mais restent au sol ; les spectateurs de 3:50 sont plaqués aussi | tout le monde est touché, les plus forts gardent un peu de mouvement | seuil `fieldTankPower` = 7 (Capitaine) : au-dessus, ralenti et légers dégâts ; en dessous, plaqué |
| Portée du poing | 1:52,5 : impact ; à 1:53,1-1:53,6, Asta n'est plus qu'un point au bord du cadre, à côté d'un piton rocheux d'environ 30 m | 100 à 200 m en environ 1,5 s | `fistDistance` **40** blocs, à 6 blocs par tick (environ 0,3 s) ; le corps perce les murs et s'écrase au sol. Réduit de 160 le 2026-12-08 : à 160 blocs, la cible sortait des chunks chargés et disparaissait |
| Zone de l'Écrasement | 1:56-2:06 : tous les combattants du champ de bataille sont plaqués en même temps | la même échelle que le champ | rayon **64** blocs, cuvette centrale de 38 |
| Cratère de l'ultime | 1:08 : cuvette ronde à gradins, de la taille d'une ville | plusieurs centaines de mètres de large pour quelques dizaines de profondeur : plus de 10 de large pour 1 de profond | l'ultime garde son cratère à gradins de 64 blocs |
| Sol du champ | 1:55-2:07 : plaques fissurées de 2 à 4 longueurs de corps, gravats ; les corps s'impriment à peine dans le sol | de nombreuses cuvettes de 4 à 8 m, profondes de moins d'un mètre | cratères du champ de 12 à 22 blocs de rayon et 2 de profondeur, un toutes les 30 ticks ; Écrasement sur 64 blocs : une cuvette plate centrale et douze secondaires |

## 2. Apparence (modèle Blockbench pour GeckoLib)

- **Taille** : plus grand qu'un humain. Le boss mesure environ 2,6 blocs (boîte de collision 0,8 × 2,6). **Pour le joueur, garder la boîte de collision vanilla et dessiner le modèle à l'échelle 1,15 (environ 2,1 blocs)**, pour ne pas toucher aux collisions du joueur.
- **Peau** : gris très pâle, presque blanc, couverte de **rayures noires** façon tigre. Sur le torse, elles rayonnent depuis le sternum, puis tombent en mèches vers le ventre. Bras et cou rayés en longueur.
- **Visage** : marque noire en éventail sur le front ; nez réduit à deux fentes ; bouche cousue de lignes verticales qui laisse voir les dents ; menton à motif d'écailles en nid d'abeille.
- **Yeux** : sclère noire, **iris bleu glacé luminescent** (couche émissive GeckoLib, visible la nuit).
- **Cornes** : deux grandes cornes noires qui partent du front, s'enroulent vers l'extérieur puis remontent en pointe, comme des cornes de bélier étirées.
- **Cheveux** : blancs, raides, jusqu'aux genoux. Trois os en chaîne qui suivent les mouvements avec retard.
- **Ailes** : **trois paires d'ailes de chauve-souris noires** (six ailes), membranes déchirées sur le bord. Chaque aile a deux os (bras et pointe) : repliées au repos, grandes ouvertes aux attaques et à l'ultime.
- **Queue** : longue queue noire et fine, quatre os, avec une petite pointe.
- **Mains** : ongles noirs, longs. L'index droit a son propre os, pour le geste signature.
- **Vêtement** : torse nu. Le bas du corps est une **longue robe noire violacée** qui s'évase et finit en lambeaux. Les jambes existent dans le rig mais restent cachées dessous. La robe a trois os (avant, arrière, ourlet) qui flottent.
- **Aura** (voir section 5) : brume noir violacé autour du corps, petits éclats de pierre en orbite lente, sol qui se fissure sous lui.

Texture de 128 × 128, avec une texture émissive séparée pour les yeux et les rayures du front (`lucifero_glowmask.png`). Source : `blockbench/lucifero.bbmodel`, exports `geo/lucifero.geo.json`, `animations/lucifero.animation.json`, `textures/entity/lucifero.png`.

**Grimoire** (2026-12-08) : Lucifero a le sien, `gravity_grimoire`, à la place de celui de Yami. Couverture d'obsidienne veinée, filets violets, coins et vertèbres d'os, deux cornes d'os au sommet du dos. Sur le plat avant, un anneau de douze plaques violettes entoure un cœur noir à l'iris bleu glacé (ses yeux) ; au dos, l'anneau seul. Sangle rouge sombre et fermoir violet. Il reprend le rig et les quatre clips des autres grimoires (`idle`, `open`, `pages`, `close`). Source : `tools/create_lucifero_grimoire.py`, qui produit `blockbench/gravity_grimoire.bbmodel`, `geo/`, `animations/` et `textures/item/gravity_grimoire.*`. Le rendu du grimoire tenu en main choisit maintenant le modèle par magie (`MagicAttribute.grimoireModel`), comme le grimoire flottant.

**Clips** posés à la main dans Blockbench, en regardant chaque capture (leçon des clips générés par script) : `idle` (flottement, ailes qui respirent, cheveux), `walk` (glissé en flottant), `air`, `dash`, `entrance` (sortie du vide), un clip par sort, `devil_king_gravity` (ultime), `death`. Les coups de mêlée partagés passent par `GeoCombatPose`, comme pour Yami.

## 3. Kit de compétences

Magie `blackclover:gravity` (couleur violet sombre), personnage `blackclover:lucifero`. L'ordre des sorts est figé dès la première version, car la sélection est sauvegardée par index.

### 3.1 Mêlée : les techniques partagées

Lucifero se bat **à mains nues**, avec le style Poings et les techniques communes du moteur (`CombatEngine`) : combo au clic, Assaut (`X`), Projection (`W`), garde d'esquive (`C`). Rien n'est réécrit, seul le rendu change :
- chaque coup confirmé enfonce un peu la cible vers le sol, avec une onde de gravité violette au point d'impact (effet commun teinté, pas d'asset propre) ;
- le dernier coup du combo et le dernier contact de l'Assaut deviennent une **paume écrasante** : la cible est plaquée, un petit cratère s'ouvre sous elle ;
- **parade à main nue** : sa parade parfaite joue la pose de la main qui attrape la lame (1:45), et l'attaquant est cloué au sol pendant la fenêtre d'étourdissement existante. **La règle de parade reste celle du moteur** : seul l'habillage change.

### 3.2 Sorts

| # | Identifiant | Nom | Mana / recharge | Ce que ça fait | Vidéo |
|---|---|---|---|---|---|
| 1 | `kings_finger` | Index du Roi | 25 / 2 s | Il pointe l'index : l'être visé jusqu'à 40 blocs (en vue) est **plaqué au sol à la verticale**. Dégâts 24, puits de 2,5 blocs sous la cible, anneau de fissures au sol. Une cible en l'air est rabattue au sol. | 1:05, 1:48-1:50 |
| 2 | `gravity_crush` | Pression du Roi démon | 60 / 12 s | **Écrasement de zone** de **64 blocs** autour du point visé pendant 3 s, tout le champ de bataille comme à 1:56 : tous les êtres sont cloués (ni saut, ni vol, ni dash, lenteur extrême), 6 dégâts par seconde. Le sol s'affaisse en une cuvette plate de 38 blocs de rayon et 2,5 de profondeur, entourée de douze cratères secondaires (10 à 16 blocs de rayon) jusqu'au bord de la zone. | 1:56-2:06, 3:50 |
| 3 | `singularity` | Singularité | 40 / 6 s | Une sphère noire tourbillonnante part en ligne droite sur 48 blocs. Elle **fore un tunnel parfaitement rond** (rayon 1,5) dans tout ce qui n'est pas plus dur que l'obsidienne, aspire les êtres proches de sa trajectoire (18 dégâts par contact), puis implose au bout. **Accroupi, sort tenu : jusqu'à cinq sphères en éventail**, une toutes les 4 ticks, avec entretien en mana comme la rafale des Épées de lumière. | 3:43-3:47 |
| 4 | `gravity_reversal` | Renversement | 70 / 16 s | Dans un rayon de 10 blocs autour du point visé, **le sol et les êtres s'arrachent vers le ciel** : la croûte du terrain se détache en blocs qui montent en tournoyant, les ennemis flottent, impuissants. Après 2 s, il abaisse la main : tout retombe d'un coup (30 dégâts, cratère, gravats). | 1:34, 3:14-3:31 |
| 5 | `gravity_ring` | Anneau de gravité | 45 / 14 s | Un anneau noir tourne autour de lui pendant 5 s. Il **dévie les projectiles** et repousse à 6 blocs quiconque frappe au corps à corps, avec un recul sec. Lucifero peut attaquer pendant ce temps. | 1:33 |
| 6 | `kings_fist` | Poing du Roi démon | 50 / 9 s | Il attire la cible visée (jusqu'à 20 blocs) devant lui par la gravité, puis l'**expédie d'un coup de poing** : 34 dégâts, projection de **40 blocs** (`fistDistance`) à 6 blocs par tick. **Le corps défonce ce qu'il percute** : trou rond de 2,5 blocs de rayon dans chaque mur, 6 dégâts par mur (5 murs au plus), 12 contre un mur trop dur pour céder. Il retombe dans un cratère de 9 blocs de rayon et prend 8 dégâts à l'atterrissage, jamais les dégâts de chute vanilla. Le vol s'arrête avant tout chunk non simulé. De la saisie à l'atterrissage, le champ ne plaque pas la cible. Décisif : éclat d'impact. | 1:52 |
| 7 | `devil_king_gravity` | Gravité du Roi démon (ultime) | 260 / 75 s, charge 2 s | Cinématique, section 4. | 1:07, 2:07, 3:14 |

**Dégâts et défenses** : tous les sorts passent par les règles communes (esquive du grade, parade des sorts, posture, `NpcEndurance`). Les techniques à plusieurs coups utilisent le plafond par cible (`cappedHurt`). Seul l'ultime est inesquivable, comme la Taillade de Yami.

**Destruction** : tout passe par `magic/Destruction` (budget en temps, sans butin, restaurable par Anastasis, règle de jeu et `npcDestruction` respectées). Le tunnel de la Singularité utilise `Destruction.trench` avec la forme ronde ; l'Écrasement et le Renversement, `crater` ; l'Index, `pitNow`.

### 3.3 Passifs

- **Lévitation** : Lucifero flotte à 0,3 bloc du sol (la robe ne touche jamais terre). **Pour le joueur : saut maintenu en l'air pour planer et voler lentement, 2 de mana par seconde.** Le boss vole librement pendant le combat, comme dans la vidéo.
- **Aura démoniaque** : section 5.
- **Corps de démon** : pas de dégâts de chute ; régénération lente hors combat (celle de `NpcEndurance` pour le boss). **Pour le joueur, aucune régénération supplémentaire** dans cette première version.

## 4. Ultime : Gravité du Roi démon

Même architecture que les deux ultimes existants (GUIDE_01) : `DevilKingTimeline` partagé, `DevilKingGravity` côté serveur, un seul `DevilKingPacket`, `client/devilking` pour la caméra, l'étalonnage et la géométrie 3D. Environ **13 s** après la charge.

| Tick | Phase | Ce qu'on voit | Caméra |
|---|---|---|---|
| 0 | Montée | Lucifero s'élève de 14 blocs, les six ailes s'ouvrent une à une. Le ciel vire au **crépuscule de l'animé** (1:31-2:13) : nuages lourds bordeaux en haut, bande magenta brûlante à l'horizon, brume violet bleu au sol ; le relief garde ses couleurs, tiré vers le violet et le rose. Aucun disque derrière lui | Plan bas, de face, en contre-plongée (2:07) |
| 30 | Index levé | Il lève lentement l'index droit. Silence. Tout ce qui est dans la zone est plaqué au sol (pression, comme 1:56) ; de fins traits sombres tombent à l'écran (lignes de gravité de 1:31 et 1:39) | Gros plan sur la main, son visage flou derrière (1:05) |
| 50 | Singularité | Une sphère noire naît très haut au-dessus de la zone ; elle grossit par pulsations de plus en plus rapprochées, bord violet, distorsion | Plan large presque horizontal |
| 80 | Arrachement | Le sol se détache en dizaines de pans de terrain qui montent en spirale vers la sphère (maillages 3D fixes dans le monde, comme 3:14) | Plan latéral qui tourne lentement |
| 140 | Tension | La sphère avale les pans, tout se tait, une onde annulaire parcourt le sol | Par-dessus l'épaule de Lucifero, la sphère au fond |
| 160 | Chute | Il abaisse l'index d'un geste sec : la singularité s'effondre sur le sol | Coupe franche sur le point d'impact |
| 162 | Impact | Destruction instantanée : un **cratère circulaire à gradins de 64 blocs de rayon** (terrasses concentriques, comme 1:07), douze cratères secondaires là où retombent les pans, onde de choc | Plan large qui recule |
| 200 | Bilan | Plan aérien qui s'élève au-dessus du cratère ; le ciel s'éclaircit vers l'orange rose | Plan aérien (1:07) |
| 250 | Fin | Lucifero redescend, ailes repliées ; la caméra rend la main | — |

Règles : ciblage d'une zone (le point visé jusqu'à 96 blocs, au sol), sans cible obligatoire. Une charge interrompue par un coup ne coûte rien. Une fois lâché, l'ultime est ininterruptible et Lucifero encaisse 40 % des dégâts. **Dégâts : 90 au centre, décroissant jusqu'au bord du cratère, plafond 140 par cible.** La pression initiale cloue tout dans 96 blocs. Le boss peut le lancer (`castNpc`, ligne de vue requise) avec la même mise en scène, **en dessous de 75 % de ses PV ou face à deux adversaires de rang Capitaine ou plus, une seule fois par combat**. Échelle réglable par `[gravity] devilKingScale` (0,1 à 3). Le GameTest réduit l'échelle pendant son exécution.

## 5. Aura et présence

La puissance doit se sentir avant même qu'il attaque.

**Aura permanente** (joueur et boss, toujours active, effet commun teinté) :
- brume noir violacé qui monte du corps en volutes lentes, plus dense aux ailes ;
- éclats de pierre qui orbitent lentement autour de ses jambes ;
- sol qui se fissure sous lui en étoile quand il se pose ;
- yeux bleus émissifs ;
- grondement grave en boucle, audible à 16 blocs.

**Champ de gravité** (serveur, `DevilPresence.press`, toutes les 10 ticks, réglages `[gravity]`) : un rayon de **64 blocs** (`fieldRadius`, ×1,5 en phase 2). Il touche les joueurs, les PNJ du RPG et les monstres hostiles que Lucifero peut frapper. Les animaux, les démons, les spectateurs et les joueurs en créatif sont épargnés. L'effet dépend de la **puissance du rang** (`RpgRank.power()`), jamais de son numéro d'ordre :
- puissance égale ou supérieure à la sienne : rien ;
- puissance au moins égale à `fieldTankPower` (7, le Capitaine) : l'être **tient**. Il est ralenti selon l'écart et prend `fieldTankDamagePerSecond` (0,5) × écart de puissance par seconde : 1 par seconde pour un capitaine, 0,5 pour le Roi sorcier ;
- en dessous (Vice-capitaine et moins) : l'être est **plaqué face contre terre**. Il ne peut ni bouger, ni sauter, ni frapper, ni lancer de sort. Il prend `fieldKnockoutDamagePerSecond` (4) par seconde, sans descendre sous `fieldHealthFloor` (10 % de ses PV) : le champ seul ne tue pas. Un PNJ plaqué lâche sa cible. Le client couche le modèle au sol (forme `PIN` du `GravityFxPacket`) ;
- les projectiles qui entrent dans le rayon sont rabattus vers le sol ;
- tant que quelqu'un subit le champ, un cratère large et peu profond s'ouvre toutes les 30 ticks (`fieldCraterTicks`) quelque part dans le rayon : 12 à 22 blocs de rayon, 2 de profondeur. Depuis le 2026-12-08, il s'ouvre **loin des combattants** (le démon et ceux qui tiennent dans son champ, à rayon + 4 blocs au moins) et **à l'écart des 16 derniers cratères** (`DevilPresence.craterSpot`) : autant de destruction, mais répartie sur le terrain. Avant, les cratères s'empilaient sous le combat, qui finissait au fond d'une fosse. Un cratère de 7 blocs s'ouvre aussi sous chaque corps qui vient d'être plaqué. Tout passe par `Destruction.press` (budget en temps, aucune mise à jour de voisins), coupable par `fieldCraters`.

**Seuil « première mage ».** La demande disait « vice-capitaine et en dessous KO, capitaine et au-dessus tiennent ». Le seuil par défaut est donc la puissance du Capitaine (7). Si « première mage » désignait les mages de première classe (grade Senior, puissance 4), il suffit de régler `fieldTankPower = 4` : les Seniors, Grands mages et Vice-capitaines tiendront alors aussi.

**Apparition du boss** (œuf, `/summon` ou apparition scriptée), environ 4 s :
1. Le ciel s'assombrit en crépuscule pourpre pour les joueurs à moins de 96 blocs (étalonnage client, pas de changement d'heure).
2. Une sphère noire s'ouvre 8 blocs au-dessus du point d'apparition ; de l'encre noire en coule.
3. Lucifero descend lentement de la sphère (clip `entrance`), ailes repliées, puis les ouvre d'un coup.
4. À son arrivée, une onde de pression plaque au sol tout ce qui l'entoure dans 24 blocs pendant 2 s, et un cercle de fissures s'ouvre sous lui (cratère peu profond, restaurable).
5. Pas de barre de boss : comme Julius, Patry et Yami, sa vie se lit comme celle des autres PNJ (retirée le 8 décembre 2026 à la demande de l'utilisateur).

**Transformation du joueur** (choix du personnage ou `/blackclover rebind @s blackclover:gravity`) : la même apparition en version courte (2 s), sans pression sur les alliés.

## 6. Statistiques et rang

### 6.1 Le rang « Roi démon »

La session « Rework de Julius et rangs de puissance supplémentaires » (branche `claude/zen-haslett-e121ae`) prépare une échelle de 12 rangs, encore à valider. Cette fiche **ne modifie pas `RpgRank`**. En attendant :
- le boss est déclaré au rang `SUPREME_DEVIL` (souverain de l'Enfer, puissance 9, au-dessus de l'Empereur-Mage), avec des statistiques de boss propres (ci-dessous) ;
- quand la nouvelle échelle sera fusionnée, Lucifero prendra **le rang le plus haut de l'échelle, au-dessus de l'Empereur-Mage**, sous le nom « Roi démon ». Il suffira de changer son rang par défaut dans `RpgNpcDefinition` ; tout ce qui dépend du rang (esquive, posture, vitesse, endurance, pression de l'aura) suivra.

**Le joueur qui incarne Lucifero garde son propre rang RPG**, gagné par la progression : le kit ne donne pas de rang. Pour les essais, `/blackclover rank @s wizard_king` reste disponible.

### 6.2 Boss

| Stat | Valeur | Repère |
|---|---|---|
| PV | 720 (1 024 du 8 au 9 décembre 2026), hors `npcHealthMultiplier` ; son rang (puissance 9) divise les dégâts reçus par 5,5 face à Julius | Julius 616, Yami 434 en endurance |
| Armure | 14 | Licht 9 |
| Dégâts de mêlée | 24 | Licht 7,5 |
| Statistiques de fiche | Magie +0,39, Force +0,3, Résistance +0,1 (`RpgNpcDefinition`, réglables dans `[rpg.npcs.lucifero.stats]`) | Yami Force +0,1, Julius Mana +150 |
| Vitesse | 0,42 (vol rapide en combat) ; dash de 10 blocs toutes les 14 ticks | Patry 0,39 |
| Résistance au recul | 0,7 | Licht 0,55, Julius 0,4, Yami 0,3 |
| Portée de suivi | 64 | Licht 48 |
| Niveau | 50 | — |
| Profil d'IA | RANGED : il enchaîne ses sorts et ne descend au contact que pour frapper | — |
| Mana | règle commune par rang (`RpgNpcEntity.manaScale`) : une réserve et une régénération entières de plus par palier au-dessus de l'Empereur-Mage, soit ×2 pour un démon suprême | — |
| Faction | `underworld_devils`, hostile à tous les royaumes | — |
| Apparition naturelle | Très rare et unique : `minecraft:dark_forest` et `minecraft:deep_dark`, joueur de niveau 50, `chancePerCheck` 0,002 (depuis le 8 décembre 2026) | Yami 0,006, Julius 0,012 |

### 6.3 IA du boss

Il réutilise `NpcCombatGoal` et ses règles communes (posture, parades, endurance, télégraphes, choix de cible), avec ces particularités de kit et de présentation :
- **il se bat en l'air, à hauteur d'homme** : il flotte à 1,4 bloc du sol (3 avant le 2026-12-08, ce qui rendait le combat vertical) et descend pour les coups de mêlée ;
- **phrases de combat** : Index du Roi pour ouvrir, Poing du Roi démon contre une cible à mi-distance, Singularité contre une cible lointaine ou à couvert, Écrasement quand deux ennemis ou plus sont proches, Anneau quand il est pressé au corps à corps, Renversement contre un groupe ;
- **phases** : sous 75 % de PV, l'aura grossit ; sous 40 %, troisième phase. Les phases ne touchent plus ni ses recharges ni son ultime ;
- **ultime** : règle commune à tous les PNJ (`RpgNpcEntity.mayUseUltimate`) : une fois par combat, sous 75 % de PV, ou dès que deux adversaires ou plus le visent à 32 blocs ;
- **choix des sorts** : l'Anneau (contre) n'est lancé que sous la menace (coup qui part, cible au contact, riposte ouverte), sinon il vidait la réserve ; un ultime prêt reçoit un bonus de priorité.

### 6.4 Équilibrage par les seules statistiques (2026-12-09)

Réglé sur le GameTest `LuciferoDuelTests.luciferoDefeatsYamiAndJuliusTogether` : Lucifero seul contre Yami et Julius à la fois, endurance active.
- Les règles qui ne valaient que pour lui (coups ×2, coups adverses affaiblis dans son champ, soins écrasés, mana ×3, recharges raccourcies en phase 2, porte d'ultime à part) sont retirées le 2026-12-09 : il était intouchable, Yami et Julius ne lui retiraient pas un quart de ses PV.
- Son avantage vient désormais de son rang (puissance 9 dans `NpcEndurance`), de ses statistiques (tableau 6.2) et de son kit, comme pour tout PNJ.
- Règles communes ajoutées ou corrigées pour tous les PNJ (détail dans [COMBATS_LONGS.md](COMBATS_LONGS.md)) : choix de cible (adversaire plus entamé ou plus menaçant), contrôles raccourcis par l'écart de rang (Chrono Stasis), soins divisés face à plus fort, régénération de combat seulement après un repli, mana par rang.
- Statistiques : 720 PV, mêlée 24, Magie +0,39, Force +0,3, Résistance +0,1.
- Mesure, quatre duels : il gagne à chaque fois avec 47 à 52 % de ses PV (Yami tombe vers t=1 600, Julius vers t=4 500 à 5 200). Le test exige qu'il finisse à 70 % de ses PV ou moins.

## 7. Architecture prévue

| Rôle | Fichier | Modèle existant |
|---|---|---|
| Magie et sorts | `magic/gravity/GravityMagic` | `YamiMagic` |
| Phases serveur (joueur **et** PNJ) | `magic/gravity/GravityCombat` | `LightCombat` (déjà compatible PNJ) |
| Aura, pression, lévitation | `magic/gravity/DevilPresence` | — |
| Ultime | `magic/gravity/DevilKingTimeline`, `DevilKingGravity` | `DimensionTimeline`, `DimensionSlash` |
| Boss | `entity/LuciferoEntity` (dérive de `RpgNpcEntity`, `GeoEntity`) + `RpgNpcDefinition.LUCIFERO` + œuf | `PatryEntity` |
| Apparence du joueur | `AppearancePacket` passe d'un booléen « Yami » à un identifiant d'apparence (Yami, Lucifero) | `AppearanceEvents` |
| Rendu | `client/render/LuciferoRenderer` (boss), `LuciferoPlayerRenderer` (joueur) | `YamiPlayerRenderer` |
| Effets client | `client/gravity/GravityFx`, `DevilAuraFx`, `client/devilking/*` | `DarkFx`, `client/dimension/*` |
| Réseau | `GravityFxPacket`, `DevilKingPacket` ; protocole 17 → 18 | `DarkFxPacket`, `DimensionPacket` |
| Sons | `gravity.<sort>.<phase>`, synthétisés dans Blender | `sounds/dimension/` |
| Tests | `test/GravityMagicTests`, `test/LuciferoTests` | `DarkMagicTests` |

Aucune nouvelle dépendance. Aucun identifiant existant n'est renommé. Le changement du paquet d'apparence impose le même build côté client et serveur, comme chaque montée de protocole.

## 8. Tests prévus

- GameTests : chaque sort (dégâts, cible clouée, tunnel rond et restauré par Anastasis, chute du Renversement, déviation d'une flèche par l'Anneau, projection du Poing), pression de l'aura selon l'écart de grade, lévitation, lancer PNJ (`castNpc`), apparition du boss et sa barre, ultime confiné à petite échelle.
- Vérification en jeu par captures : modèle sous plusieurs angles, aura de jour et de nuit, chaque sort, apparition du boss, ultime (planche).
- Résultats consignés dans `docs/technique/TESTING.md`.

## 9. Décisions à valider

1. Taille : boss à 2,6 blocs, joueur dessiné à l'échelle 1,15 avec la collision vanilla.
2. Lévitation et vol du joueur au saut maintenu, contre du mana.
3. Les six sorts et leurs chiffres ; la Singularité tenue en rafale.
4. L'ultime : cratère de 64 blocs de rayon, pression sur 96 blocs, 13 s.
5. La pression de l'aura (lenteur selon l'écart de grade, PNJ faibles qui fuient).
6. Le rang : `SUPREME_DEVIL`, rang le plus haut de l'échelle par puissance ; pas de rang donné au joueur.
7. Boss sans apparition naturelle. Remplacé le 8 décembre 2026 par une apparition naturelle très rare (section 6.2).

## 10. Écarts avec la proposition (état au 2026-12-07)

- **Ailes** : le modèle a **deux paires** d'ailes (quatre), pas trois. Chaque aile a bien ses deux os. Ajouter la troisième paire demande de reprendre le modèle et ses seize clips dans Blockbench.
- **Vol du joueur** : pas de saut maintenu. La magie de gravité donne le **vol du mode créatif** (double saut). Chaque tick en vol coûte `[gravity] flightManaPerSecond` / 20 (2 de mana par seconde). À sec, le vol est coupé, sans dégâts de chute ; il revient quand 10 % du mana est revenu. Changer de magie retire le vol, même après une reconnexion (marque persistante sur le joueur).
- **Apparition** : pas d'assombrissement du ciel. La sphère, la descente, l'onde de pression sur 24 blocs et le cratère peu profond sont là.
- **Sons** : les identifiants `gravity.*` sont enregistrés. Les fichiers `.ogg`, eux, sont sur la branche de l'ultime : avant sa fusion, les sorts sont muets. Le grondement d'aura en boucle n'est pas encore joué.
- **Rang** : `SUPREME_DEVIL` depuis la fusion avec l'échelle par puissance (8171fe1) ; le champ compare les puissances, plus les numéros d'ordre.
- **Champ de gravité** (2026-12-08) : l'ancienne aura de 10 blocs (lenteur selon l'écart, recul des Juniors) est remplacée par le champ de 64 blocs de la section 5. Le réglage `auraRadius` disparaît au profit de `fieldRadius` ; une config existante garde l'ancienne clé sans effet.
- **Apparition naturelle** (2026-12-08) : comme les autres PNJ uniques, mais très rarement (voir section 6.2). Le point d'apparition est cherché en surface (`RpgNpcSpawns`) : en pratique seule la forêt sombre compte, la `deep_dark` souterraine n'est atteinte que si la colonne visée y débouche. Une configuration déjà écrite garde ses anciennes valeurs (`chancePerCheck = 0.0`, `biomes = []`) : il faut les modifier ou supprimer la section `[rpg.npcs.lucifero]` pour obtenir les nouveaux défauts.
- **Fichiers réels** :
  - rendu : `client/render/LuciferoRenderers` (boss, échelle 1,3) et `LuciferoPlayerRenderer` (joueur, échelle 1,1, réglage client `luciferoModel`) ;
  - effets : `client/gravity/GravityFx`, `GravityShapes` (formes et aura, dessinées par les passes de `DarkShapes`) et `LuciferoPoses` (clips de sort du joueur, horloge client) ;
  - il n'y a pas de `DevilAuraFx` ;
  - tests : `test/GravityMagicTests` (17 tests). `test/DevilKingTests` (7 tests) est sur la branche de l'ultime.
