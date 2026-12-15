# Flèches du jugement : l'ultime cinématique de la lumière

`arrows_of_judgment`, dernier sort de la magie de lumière, est devenu une cinématique d'environ douze secondes. Licht s'élève et un sceau s'ouvre dans le ciel. Le ciel s'éteint et un plafond de pointes se forme. Tout se fige, puis la pluie tombe sur un cercle de 150 blocs de rayon, à l'échelle d'un royaume comme dans le manga. Une flèche colossale frappe ensuite le centre, et le sceau se referme.

Références : l'épisode de Black Clover (Patry au-dessus de la capitale, 1:20 à 2:01 de la vidéo fournie) et le portail céleste d'un mod de démonstration (12:53 à 13:50). Les deux vidéos sont dans les téléchargements de l'utilisateur, elles ne sont pas versionnées.

Pour refaire ce travail sur un autre ultime, voir [GUIDE_01_ULTIMES_CINEMATIQUES.md](../guides/GUIDE_01_ULTIMES_CINEMATIQUES.md).

## Déroulé

Tous les temps viennent de `magic/light/JudgmentTimeline`, partagé par le serveur, le client et la prévisualisation Blender.

| Tick | Phase | Serveur | Client |
|---|---|---|---|
| 0 | Ascension | Le lanceur monte de 15 blocs, moins s'il y a un plafond | Plan en contre-plongée qui tourne autour de lui, trois cercles sous ses pieds, ciel ambré |
| 24 | Firmament | — | Plan large en contre-plongée (48 blocs du centre au plus), sceau d'un rayon de 1,45 fois celui de la pluie qui couvre tout le ciel, glyphe projeté sur le relief, jusqu'à 3 200 pointes |
| 56 | Silence | — | Par-dessus l'épaule de Licht, en contre-plongée vers le sceau, image légèrement désaturée, son coupé ; le plan s'ouvre ensuite sans coupe sur la pluie |
| 64 | Pluie (3,6 s) | Chaque flèche frappe là où elle tombe : dégâts dans 4 blocs (6 pour les lourdes) et un cratère creusé à l'instant de l'impact | Environ 14 000 flèches 3D, traînées et colonnes de lumière, éclats d'impact, blocs arrachés. Plan large derrière Licht, presque horizontal : les flèches tombent droit jusqu'à l'horizon |
| 136 | Flèche colossale | — | Elle sort du sceau ; plan extérieur au-dessus des arbres, qui suit son corps puis sa pointe jusqu'au sol |
| 156 | Impact | Dégâts finaux dégressifs sur 40 blocs, projection, grand cratère ouvert en six ticks environ | Dôme, onde de choc au sol, fissures incandescentes, souffle de débris ; le jour revient |
| 168 | Fermeture | — | Le sceau se résorbe en un point ; plan aérien qui s'élève au-dessus de la zone ravagée |
| 210 | Libération | Le sort se termine, chute ralentie | Retour de la caméra |
| 236 | Fin | — | Derniers effets |

Les flèches sont physiques : chacune a un point d'impact réel, le même chez le serveur et chez les clients, tiré de la même graine (`JudgmentTimeline.strikes`). Ce point est le premier obstacle sous le sceau selon la carte des hauteurs (`JudgmentTimeline.ground`), feuillage et toits compris. Ce ne sont pas des entités vanilla, car des milliers de projectiles écraseraient le serveur : leur chute est simulée à l'identique des deux côtés.

## Règles de jeu

- **Coût** : 160 de mana et 45 s de recharge (auparavant 115 et 22 s). Il faut le niveau 5 pour avoir assez de mana.
- **Ininterruptible** : un coup ne l'arrête pas, et le lanceur ne subit que `judgmentDamageTaken` des dégâts (40 % par défaut). Le gel temporel de Julius ne l'arrête pas non plus. La mort ou le retrait de l'attribut l'interrompent, et les clients effacent alors le spectacle en douze ticks.
- **Dégâts** :
  - pluie : chaque flèche blesse ce qui se trouve à 4 blocs de son impact (35 % des dégâts de base ; 6 blocs et 70 % pour une lourde) et jusqu'à 4 blocs au-dessus, une flèche par cible et par tick. Un toit arrête la flèche, donc protège ;
  - flèche colossale : `judgmentFinisherDamage` au centre, 45 % à 40 blocs, rien au-delà ;
  - le tout plafonné par cible à `judgmentDamageCap` (120) ;
  - le niveau et la puissance du lanceur s'appliquent.
- **Destruction** : `magic/Destruction`, donc soumise à la règle de jeu de destruction, à `npcDestruction` pour les PNJ et à l'historique d'Anastasis.
  - Le cratère central fait 30 blocs de rayon et 16 de profondeur (`judgmentCraterRadius`, `judgmentCraterDepth`).
  - Chaque flèche creuse un petit cratère à l'instant de son impact (`Destruction.pitNow`, `judgmentArrowCraterRadius` 1,8 bloc, presque double pour les lourdes), dans la limite de `judgmentArrowCraters`. Ces cratères sont creusés sans mise à jour des voisins : le sable ne tombe pas et l'eau ne coule pas aussitôt.
  - Le grand cratère s'ouvre en vague, environ un bloc de rayon par tick, en un peu plus d'une seconde (`Destruction.burst`).
  - **Budget en temps, pas en blocs.** Ces deux destructions ne prennent que le temps libre du tick : au plus `[effects] destructionMillisPerTick` (8 ms), et jamais une fois 35 ms écoulées dans le tick. Le surplus attend le tick suivant, et un anneau de grand cratère interrompu reprend tel quel. Un serveur occupé fait donc attendre les cratères au lieu d'être ralenti par eux.
  - Environ 150 000 blocs détruits au total, pour environ 1 s de calcul étalée sur les 12 s du sort. Les blocs projetés sont purement visuels : aucune entité, aucun objet, rien à dupliquer.
- **PNJ** : Patry lance l'ultime par `castNpc` selon la règle commune des ultimes de PNJ (`RpgNpcEntity.mayUseUltimate`, 2026-12-09) : une fois par combat, sous 75 % de PV, face à une cible de rang supérieur ou à deux adversaires qui la visent. Elle vole, joue la chorégraphie GeckoLib, et les joueurs proches voient tout sauf les plans de caméra.
- **Formes de Patry** ([PATRY.md](PATRY.md)) : mêmes temps, mêmes plafonds. L'elfe noir a un sceau et des flèches noirs cernés d'or, et une onde qui ramène les survivants dix ticks après le choc. Le protecteur a une aube verte, soigne ses alliés et leur laisse une absorption. `JudgmentPacket` porte la forme.

Les anciennes clés `rainRadius`, `rainDamageCap`, `rainBlockBudget`, `rainCraterRadius` et `judgmentStrikeCraters` sont remplacées par les clés `judgment*` de la section `[light]`.

## Échelle

`judgmentRadius` vaut 150 par défaut (8 à 256). La densité de flèches suit la surface jusqu'à 26 fois celle d'un cercle de 24 blocs, puis la pluie s'éclaircit plutôt que de surcharger le client. Pour tenir à cette échelle :
- le sol des flèches est lu sur la carte des hauteurs, sans lancer de rayon ;
- le client dessine les flèches en maillage 3D à moins de 96 blocs, en plans croisés fixes au-delà, et plus rien après 230 blocs ;
- particules et débris n'apparaissent qu'à moins de 72 blocs ;
- seules les deux flèches les plus proches de l'auditeur sifflent à chaque tick.

La grosse flèche reste au centre : son souffle (40 blocs) et son dôme ne grandissent pas avec la pluie.

## Client

| Classe | Rôle |
|---|---|
| `client/judgment/JudgmentClient` | Jugements en cours, sons, particules vanilla, débris visuels, vol du joueur lanceur et neutralisation de ses déplacements |
| `client/judgment/JudgmentCamera` | Pour le lanceur, six plans scriptés enchaînés en coupes franches (ascension, firmament, silence, pluie, flèche colossale, plan aérien), puis retour en fondu à la vue du joueur. Pour celui qui subit, une aide de cadrage sans perte de contrôle. Position posée par `Camera.setPosition`, trouvée par signature (seule méthode à prendre un unique `Vec3`) |
| `client/judgment/JudgmentRenderer` | Lumière additive (sceaux, pointes, flèches, flèche colossale, dôme), bandes noires, masquage de l'interface pendant les plans, débris |
| `client/judgment/JudgmentPost` | Copie couleur et profondeur, étalonnage, halo lumineux en quart de résolution |
| `client/judgment/JudgmentPlayerAnimation` | Couche Player Animator (priorité 60) qui joue `judgment_player.animation.json` |

Le sceau est placé au-dessus du sol visé à 0,45 fois le rayon (40 blocs au minimum, 67 pour 150), et toujours au moins 12 blocs au-dessus de Licht en vol. Les nuages vanilla sont retirés pendant le Jugement, et le réglage du joueur est restauré à la fin ou à la déconnexion. Les caméras scriptées montent au-dessus du plus haut relief voisin, feuillage compris. Le plan du firmament se rapproche si le relief l'oblige à monter, pour garder le sceau vu de dessous.

Plan de la flèche colossale :
- la caméra se place à au moins 0,3 fois la hauteur du sceau au-dessus du centre (environ 20 blocs pour 150 de rayon) : à hauteur d'homme, la moindre lisière cachait la chute ;
- elle vise le corps de la flèche, puis sa pointe pendant la chute, puis le dôme (`JudgmentCamera.colossusAim`) ;
- le cadrage est choisi une fois par sort (`JudgmentCamera.colossusFraming`). Des lancers de rayon partent de quatre points du trajet de la caméra vers la colonne de la flèche et vers le point d'impact (qui compte double), et s'arrêtent deux blocs avant la cible. Si quelque chose masque la vue, la caméra tourne autour du centre (jusqu'à 180°) puis monte, en gardant le cadrage le plus proche du plan d'origine.

Deux corrections de rendu, sans lesquelles la fin du sort paraissait boguée (voir le GUIDE_01, section 4 et 5) :
- **Matrice de vue reconstruite.** À l'étape `AFTER_LEVEL`, Forge 1.20.1 passe la pile de projection au lieu de la pile de vue. `JudgmentRenderer.view()` reprend la rotation publiée par `RenderSystem.getInverseViewRotationMatrix()`. Avant, tous les effets (flèche colossale, halos, éclats, glyphe au sol) étaient mal placés dès que le plan ne regardait pas comme le joueur.
- **Caméra réorientée.** Chaque plan appelle aussi `Camera.setRotation` (`m_90572_`, cherchée par son nom). L'événement de Forge ne change que les angles, pas les vecteurs gauche et haut qui orientent les halos.

Effets dosés pour une image lisible une fois tout correctement placé : halo du sceau dans le ciel discret (étalonnage), halo du sceau en sprite réduit et éteint à l'impact, pointes du plafond à 60 %, éclat du déclenchement de la pluie doré et bref (0,18), flash d'impact à 0,38. Les éclats, colonnes et le halo de Licht s'effacent quand la caméra s'en approche à moins de six blocs (`Brush.near`).

L'étalonnage (`shaders/core/judgment_grade.fsh`) reconstruit la position de chaque pixel depuis la profondeur. Cela permet de remplacer le ciel par une nuit étoilée et d'éclairer le terrain avec quatre lumières : le sceau, la main de Licht, la flèche colossale et le cœur de la pluie. Le glyphe, l'onde de choc et les fissures sont projetés sur le relief réel. Sans shaders (`cinematicPostEffects = false`, ou en cas d'échec de compilation), un voile multiplicatif garde le ciel sombre.

Réglages côté client dans `[effects]` :
- `cinematicCamera` : coupe les plans scriptés ;
- `witnessCamera` : coupe l'aide de cadrage de celui qui subit le Jugement ;
- `witnessCameraTilt` : part de l'inclinaison reprise par cette aide (0,45 par défaut) ;
- `cinematicPostEffects` : coupe l'étalonnage et le halo, à couper avec un pack de shaders type Oculus.

Pendant un plan comme pendant l'aide de cadrage, Accroupi rend la caméra au joueur.

## Celui qui subit le Jugement

Les plans scriptés sont réservés au lanceur (`JudgmentClient.mine()`). Quelqu'un qui prend la pluie ne doit pas perdre le contrôle : il encaisse des dégâts à chaque tick pendant les 3,6 s de pluie et doit pouvoir courir. Il reçoit donc une **aide de cadrage** et non une cinématique, dans `JudgmentCamera.assistWitness`, quand il se trouve dans le cercle de frappe (`JudgmentClient.watched()`).

Elle ne fait que deux choses, et seulement sur la caméra : ses déplacements, sa visée et sa rotation ne sont jamais touchés, donc le serveur ne voit rien.

- **Dégager la caméra du feuillage.** En vue à la troisième personne, Minecraft ramène la caméra au premier bloc touché : sous un arbre, elle finit dans la nuque du joueur et il ne voit rien du sort. Elle est donc relevée, au plus de 4 blocs, et **uniquement à travers de l'air et des feuilles** (`BlockTags.LEAVES`) : sous un vrai toit ou dans une grotte le relèvement est abandonné, pour ne pas mettre la caméra dans la pierre ni laisser voir à travers un plafond. En première personne il n'y a pas de recul à dégager, donc rien ne change.
- **Incliner la vue vers le sceau**, à hauteur de `witnessCameraTilt`, avec une inclinaison plafonnée à 35° : regarder droit au zénith ferait perdre le sol, et le témoin a besoin de voir où il court.

L'entrée et la sortie sont plus lentes que les coupes du lanceur (environ 14 et 11 ticks), pour que la vue ne bouge jamais d'un coup. Les deux pistes sont exclusives : si le joueur local est le lanceur, ce sont ses plans qui s'appliquent.

Plan de la flèche colossale : le cadrage est choisi une fois par sort (`JudgmentCamera.colossusFraming`). Des lancers de rayon testent la colonne de la flèche depuis le début, le milieu et la fin du plan ; si le relief ou les arbres la masquent, la caméra tourne autour du centre (jusqu'à 180°) puis monte, en gardant le cadrage le plus proche du plan d'origine.

## Assets

Tout est produit par script, sans fichier tiers :

```sh
/Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P tools/cinematic/build_judgment_assets.py
```

```sh
python3 tools/cinematic/judgment_poses.py
```

```sh
/Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P tools/cinematic/previz_judgment.py -- output/previz/jugement.mp4
```

- `build_judgment_assets.py` produit :
  - les textures `textures/cinematic/` : trois anneaux du sceau, pointe, colonne, halo, éclat, poussière, plume ;
  - la flèche colossale `cinematic/judgment_colossus.json` et la flèche de pluie `cinematic/judgment_arrow.json` (pointe cristalline, hampe, trois ailerons), avec leurs sources `.blend` dans `blockbench/blender/` ;
  - les dix sons `.ogg` de `sounds/judgment/`, synthétisés (chœur, cloches, sifflements, impacts).
- `judgment_poses.py` écrit la chorégraphie de Patry (`patry.animation.json` et `blockbench/patry.bbmodel`) et celle du joueur. Le relancer après `tools/create_patry_assets.py`, qui réécrit un clip provisoire.
- `previz_judgment.py` rend la prévisualisation de la première version (8 s). Le minutage a depuis été allongé et la caméra recadrée en jeu : la vidéo ne reflète plus la version actuelle.

## Limites connues

- L'étalonnage est conçu pour le rendu vanilla. Avec un pack de shaders, couper `cinematicPostEffects`.
- Un joueur qui rejoint pendant un Jugement ne le voit pas : le paquet n'est envoyé qu'au lancement.
- Le vol du joueur repose sur son client (comme tout déplacement de joueur). La lévitation masquée évite l'expulsion pour vol sur un serveur dédié, mais ce cas n'a pas été testé sur un serveur dédié.
- Les sons sont synthétiques. Ils sont faits pour être remplacés par des enregistrements sous les mêmes noms.
- Le cadrage du plan du firmament dépend du relief. Sur un terrain très accidenté, le sceau peut être coupé en haut de l'image.
- Les nuages masqués passent par l'option vanilla. Si le jeu plante en plein Jugement, ils peuvent rester désactivés jusqu'à ce que le joueur les réactive.
