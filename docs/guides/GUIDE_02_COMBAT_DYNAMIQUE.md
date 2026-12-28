# Guide 02 : combat dynamique (mêlée, épée, katana, vol, IA)

Comment rendre le combat de corps à corps aussi impressionnant que les ultimes : des animations vives, de la vitesse, du vol, des duels de PNJ qui durent plusieurs minutes, et un combat joueur contre PNJ exigeant mais juste. Ce guide est une **proposition de conception**. Il complète [COMBAT_DYNAMICS.md](../gameplay/COMBAT_DYNAMICS.md) (lots A et B déjà faits), [ANIMATION_LIBRARIES.md](../technique/ANIMATION_LIBRARIES.md) et [GUIDE_01_ULTIMES_CINEMATIQUES.md](GUIDE_01_ULTIMES_CINEMATIQUES.md). Les arbitrages de gameplay se valident avant le code, comme le demande `AGENTS.md`. Le [GUIDE_04](GUIDE_04_COMMANDES_DE_COMBAT.md) remplace depuis le 2 décembre 2026 le combo de cinq coups, les branches de combo et les variantes du coup puissant : trois coups de base, Assaut, Projection et garde d'esquive.

## 1. Pourquoi les animations actuelles manquent de dynamisme

L'existant est solide côté moteur : combos de cinq coups, Tempo, clash, parade parfaite, branches de combo, juggle, dashs Epic Fight, chaîne Blender, reciblage Mixamo, courbe de temps. Ce qui manque est ailleurs :

| Cause | Effet à l'écran | Levier |
|---|---|---|
| **6 ticks par coup** (0,3 s, combo de 32 ticks) | Pas la place pour une anticipation, une frappe et une sortie lisibles. La chaîne bassin → épaule → poing retombe à zéro au tick près (mesuré dans `ANIMATION_LIBRARIES.md`) | Rythme inégal : coups légers de 8 à 10 ticks, lourds de 16 à 24, avec annulation juste après le contact |
| **Modèle vanilla sans coudes ni genoux** | Bras et jambes en bâtons, pas de garde crédible, pas de fente | Armature articulée : celle d'Epic Fight pour le joueur et les PNJ humanoïdes, ou des rigs GeckoLib à articulations pour les PNJ |
| **Pas de déplacement dans les coups** | Le corps frappe sur place, aucune poussée | Avancée intégrée à chaque coup (*root motion*, déplacement porté par l'animation) appliquée par le serveur, fentes, sauts, traversées |
| **Lecture linéaire** | Mouvement « mou », sans claquement | Courbe de temps (`snap`, voir `ANIMATION_LIBRARIES.md` §4 bis), poses tenues, dépassement (*overshoot*) |
| **Aucune mise en scène** | Un combat de jeu vidéo, pas d'anime | Grammaire anime : rafale puis arrêt net, téléportation éclair, clash de lames, image d'impact, caméra réactive |
| **IA coup par coup** | Combat haché, sans phrases ni intention | IA par phrases et directeur de duel (section 6) |
| **Pas de combat aérien réel** | La poursuite s'arrête au sol | État aérien : vol de combat, dash aérien, poursuite après projection (section 4) |
| **PV et dégâts plats** | Un combat long devient un sac de PV qu'on tape | Barre de posture (section 6) : on gagne en brisant l'adversaire, pas en le grignotant |

## 2. La grammaire visée

D'après le duel Julius/Patry relevé dans `COMBAT_DYNAMICS.md` et les vidéos de l'anime :
- **Contraste** : une explosion de vitesse, puis un arrêt net sur une pose. Jamais une vitesse constante.
- **Téléportation éclair** : le corps disparaît, un trait de lumière ou d'ombre traverse l'écran, il réapparaît derrière ou au-dessus.
- **Clash** : les lames se bloquent, une onde, des étincelles, un silence d'une demi-seconde, puis la rupture.
- **Échanges à trois hauteurs** : au sol, sur les murs et les toits, en l'air.
- **Magie mêlée aux coups** : lame de lumière qui prolonge le katana, poing chargé de temps, coup de grimoire. Black Clover, c'est la magie **dans** le corps à corps, pas à côté.
- **Le décor souffre** : sol fendu, murs percés, arbres couchés, tout restaurable par Anastasis.

## 3. Produire de belles animations : le meilleur rapport qualité / effort

### 3.1 Choisir le bon rig

| Usage | Rig recommandé | Pourquoi |
|---|---|---|
| Joueur | **Armature Epic Fight** (`Armatures.BIPED`, déjà utilisée pour les dashs) | Coudes, genoux, flexion du buste, lecture synchronisée serveur-client, couches d'animation. Le moteur est déjà une dépendance |
| PNJ humanoïdes (Julius, Licht, Patry, gardes) | Epic Fight si leur patch de mob le permet (à vérifier sur la version 20.14.17), **sinon** rigs GeckoLib avec avant-bras et tibias séparés | Mêmes clips que le joueur dans le premier cas. Contrôle total du modèle et des effets dans le second |
| Créatures, invocations, ultimes | GeckoLib (Blockbench) | Formes libres |

Licence : Epic Fight s'utilise comme **moteur**. Ses **animations** sont « tous droits réservés » et ne doivent être ni copiées ni rejouées (voir `ANIMATION_LIBRARIES.md`). Toutes les poses doivent être les nôtres.

### 3.2 Les sources de mouvement, par ordre d'efficacité

1. **Captation vidéo par IA, puis nettoyage dans Blender.**
   - Filmer soi-même les gestes (un manche à balai pour le katana suffit), ou utiliser des vidéos de référence libres.
   - Passer par un service de captation de mouvement depuis une vidéo : il en existe plusieurs, gratuits ou payants. Vérifier les conditions d'usage avant publication.
   - Recibler ensuite sur notre armature : la chaîne existe déjà pour Mixamo (`tools/anim/mixamo_to_epicfight.py`, `mixamo_to_bedrock.py`).
   - C'est la façon la plus rapide d'obtenir des appuis et des transferts de poids crédibles.
2. **Mixamo** pour les bases : courses, sauts, réceptions, coups de pied. Déjà branché, en respectant ses conditions de rediffusion.
3. **Animation à la main dans Blender**, indispensable pour tout ce qui est « anime » : pose d'iai, téléportation, clash, finisher. Le réel ne sait pas le faire.
4. **Battle Arts** (CC-BY-SA, `ANIMATION_LIBRARIES.md`) comme base de travail, au cas par cas, avec attribution et partage à l'identique.

**Sans se filmer soi-même.** Inutile de savoir faire les gestes. Par ordre de préférence :
- **Bibliothèques de mouvements captés sur des pratiquants**, aux licences connues :
  - Mixamo : plusieurs packs d'épée, d'arts martiaux et de combat, déjà branché sur notre chaîne ;
  - base de captation de mouvement de Carnegie Mellon (CMU) : coups de poing, coups de pied, mouvements athlétiques.
  - Vérifier la licence de chaque source avant publication : certaines bases sont réservées à un usage non commercial.
- **Vidéos de vrais pratiquants comme référence visuelle** : démonstrations d'iaido et de kenjutsu pour le katana, AMHE (escrime européenne historique) pour l'épée, boxe, muay-thaï ou karaté pour les poings. On ne capte pas le mouvement de ces vidéos de tiers. On les utilise pour **animer à la main par-dessus** (rotoscopie dans Blender) : la vidéo en fond, nos poses calées dessus. Le mouvement est réaliste, et le clip est le nôtre.
- **Un proche qui pratique** un art martial, filmé selon les consignes de cadrage ci-dessous, si l'occasion se présente.

Cadrage, si l'on filme : un geste par vidéo, 3 à 8 s, téléphone fixe à hauteur de hanche, corps entier visible, profil ou trois-quarts, bonne lumière, fond dégagé.

### 3.3 Règles d'animation qui font la différence

- **Budget par coup** :
  - léger : 8 à 10 ticks, contact au tick 3 ou 4 ;
  - moyen : 12 à 14 ticks ;
  - lourd : 16 à 24 ticks, avec 6 ticks de télégraphe ;
  - garder une annulation possible deux ticks après le contact.
- **Trois temps** : anticipation (contre-mouvement, épaule en arrière), frappe (deux ou trois images, *smear*), sortie (poids qui continue, puis retour en garde). Lecture avec `snap = 2,5`.
- **Le mouvement part du bassin** : pied d'appui planté, hanche, épaule, coude, poignet, lame. Décaler chaque maillon d'un ou deux ticks.
- **La lame change de plan à chaque coup** : horizontal, diagonal montant, vertical, estoc. Arc de lame propre, sans tremblement.
- **Poses tenues** : 2 à 4 ticks figés sur la pose de fin d'un coup lourd ou d'une parade. C'est l'« arrêt net » de l'anime.
- **Silhouette** : chaque pose clé doit se lire en ombre chinoise, de profil et de trois-quarts.
- **Avancée intégrée** : chaque coup avance (0,5 à 3 blocs) ou recule, appliquée par le serveur avec `GroundMotion`, sans traverser les murs.
- **Os secondaires** : manteau, cheveux, fourreau suivent avec retard, en procédural (ressort) ou avec des clés décalées.

### 3.4 Chaîne de production concrète

0. **Références** : vidéos dans `references/combat/` (local, hors git), découpées par étape dans `extraits/` avec `tools/cinematic/video_cut.swift` et indexées dans `references/combat/INDEX.md`.
1. **Blender** : `physical_combat.blend` avec les marqueurs `Action`, `Contact` et `Sortie`, et une convention de noms `style_action_variante` (`katana_iai_draw`, `fists_hook_left`).
2. **Contrôle sans lancer le jeu** : planche contact rendue en mode headless (profil, face, trois-quarts) à l'anticipation, au contact et à la sortie. Mesures de vitesse et de contraste avec `tools/anim/compare_clips.py`.
3. **Export** : scripts existants, vers Epic Fight pour le joueur, Bedrock et GeckoLib pour les PNJ, avec recadrage sur le budget en ticks du coup.
4. **Blockbench (MCP)** : vérifier les clips GeckoLib sur le vrai modèle du PNJ, retoucher une pose à la main, modéliser les traînées et les ondes.
5. **En jeu** : harnais de capture (`GUIDE_01`, section 8) sur un duel scripté. On juge sur la planche, pas sur la timeline.

### 3.4 bis Combo d'un personnage GeckoLib animé dans Blockbench (exemple : le katana de Yami)

**Remplacé le 7 décembre 2026** pour le combo d'épée par les clips Battle Arts communs (section 3.4 ter) : la méthode reste valable pour un clip propre à un personnage, comme Death Thrust. Le rendu de Yami (`YamiPlayerRenderer`) jouait un clip par étape du combo d'épée, avec les coudes. Pour retoucher ou ajouter un combo sur ce modèle :

1. **Clips** : `animation.katana_horizontal`, `_reverse`, `_diagonal`, `_circular`, `_cleave` dans `blockbench/yami_sukehiro.bbmodel`. Chacun a la durée et le tick de contact de sa technique (`CombatStyle.SWORD` : 10/4, 10/4, 12/5, 12/6, 16/8). Le jeu cale le contact du clip sur celui du serveur, pause d'impact comprise. Après le contact, la pose de fin du coup tombe au premier quart de la sortie : le reste du clip ramène en garde.
2. **Retoucher** dans Blockbench, puis exporter : `python3 tools/anim/make_yami_clips.py --only katana_horizontal,katana_reverse,katana_diagonal,katana_circular,katana_cleave`. Le marqueur `BLOCKBENCH` du script garde l'animation du .bbmodel telle quelle. L'export GeckoLib accepte les coudes (`forearm_*`) et la rotation de la racine (`root`, le tour complet du coup circulaire). Ces clips n'ont pas de version Player Animator.
3. **Repartir de poses calculées** : `tools/anim/yami_katana_poses.py` pose main, lame et appuis par clé, et en déduit épaule, coude et poignet. Il refuse d'écraser un clip existant sans `--force` : les retouches faites à la main dans Blockbench seraient perdues. Il signale une main hors de portée, une pointe sous le sol, et une direction de coude (`pole`) presque dans l'axe épaule-main : le plan du bras n'y est plus défini et le bras tourne sur lui-même entre deux clés.
4. **Rythme d'un coup** : armement lisible, courte attente, coupe éclair, pose figée, retour souple. La coupe tient en 1 à 1,5 tick sur des clés linéaires serrées (un quart de tick, marque `CUT` dans l'outil de poses) : la vitesse vient de l'espacement des clés, et la pointe doit aller le plus vite au contact. Pose figée juste après : le combo enchaîne `recoveryCancelTicks` (2) après le contact, c'est donc ce que le joueur voit entre deux coups. Le rythme d'ensemble se règle dans chaque clip, sans toucher aux durées du serveur : paire rapide (horizontal, revers), attente plus longue avant la coupe montante, tour qui accélère, puis fendant sauté avec un temps suspendu.
4 bis. **Style anime**, appliqué par l'outil de poses à toutes les coupes. Réglages en tête du script (`LEAD`, `OVER`, `SETTLE`, `SMEAR`) :
   - **Lame étirée** (*smear*) : aux images où la pointe va le plus vite, l'os `weapon` s'allonge dans l'axe de la lame, jusqu'à +40 %, et s'amincit un peu. La traînée suit l'os `blade_tip` et s'allonge avec. Canal `scale` de l'os `weapon` dans Blockbench, lu par `YamiKatanaClips`.
   - **Le buste mène** : hanches, jambes et main libre prennent leur pose un quart de tick avant le bras ; main et lame gardent le chemin des clés.
   - **Dépassement puis retour** : la dernière clé d'une coupe dépasse sa pose, qui revient 0,7 tick plus tard. La lame se fige d'un léger rebond au lieu de s'arrêter net.
   - **Final signé** : après le fendant, Yami se redresse, fait tourner la lame d'un coup de poignet et la pose sur l'épaule, dos de la lame contre l'épaule.
5. **Enchaînement** : quand un coup coupe le précédent (clic pendant la récupération), le rendu part de la pose déjà affichée et rejoint le nouveau clip en `animationBlendTicks + 1` ticks. Le mélange se fait sur l'orientation (quaternions), pas angle par angle : deux jeux d'angles d'Euler peuvent décrire la même pose, et les mélanger fait tournoyer la lame. Varier les hauteurs d'un coup à l'autre : horizontal, revers, coupe montante, tour à plat, fendant de haut en bas.
6. **Traînée** : `KatanaTrail`, propre à Yami, a été supprimée le 25 décembre 2026. Le ruban commun `SwordBladeTrail` (section 3.4 quinquies) suit désormais la lame de tous les corps, GeckoLib compris.
7. **Pièges** : Blockbench interpole les angles d'Euler. Des clés trop espacées, ou un poignet qui tourne sur lui-même entre deux clés, font plonger la pointe dans le sol entre les clés. Vérifier la hauteur de la pointe tous les 1/80 s (outil `risky_eval` du serveur MCP), pas seulement aux clés. Deux directions de lame opposées entre deux clés passent par une lame de longueur nulle : intercaler une clé de côté. Contrôler aussi la rotation réelle du poignet et du tranchant d'une clé à l'autre : un changement brusque du tranchant au repos le fait tourner sur lui-même ; on peut l'imposer (`edge`) sur les clés d'armement. En jeu, le modèle GeckoLib est le miroir du .bbmodel : Yami y tient le sabre de la main gauche.

### 3.4 ter Coups d'épée partagés : clips Battle Arts reciblés

**Remplacé le 25 décembre 2026** pour l'épée par les coups posés à la main (section 3.4 quinquies). `sword_battle_arts.animation.json` reste chargé avant eux et ne sert plus que de secours ; la méthode de reciblage reste celle des poings.

Depuis le 7 décembre 2026, tous les personnages (modèle vanilla et Yami) jouent à l'épée un **mélange de clips de Battle Arts** (Forixaim), faits à la main par un animateur. Ils remplacent les poses calculées par script, qui gardaient les bras raides et une lame imprécise.

1. **Sources** : `references/combat/battle_arts/<style>_<arme>/` (non versionné) : `ronin_uchigatana`, `ronin_tachi`, `duelist_sword`, `duelist_dualblades`. Ce sont des copies des dossiers `battle_style/advanced/<style>/<arme>` du dépôt `Forixaim/Epic-Fight-Battle-Styles` (branche 1.21.1), avec `data/` (fenêtres de traînée).
2. **Mélange** (`CLIPS` du script) : horizontal ← Ronin `auto1` (dégainé accroupi), revers ← Duelliste `auto2` (revers ample, bras tendu), diagonale ← Tachi `auto1` (armé haut), circulaire ← Tachi `innate` (rafale de coupes), fendant ← Ronin `flash_cleave` (coupe éclair), Assaut ← Duelliste `quadsting` (quatre estocs en fente : un par contact de l'Assaut, ticks 5, 12, 19 et 31), Projection ← Duelliste `auto3` (coupe montante). Le contact d'un clip est calé sur le **premier** contact du serveur. Écarté : `shooting_star` (vrille sans hauteur, lue comme une chute). Les clips du Tachi commencent par une image parasite, coupée par le champ « début ». Pour choisir, `sheet` (outil jetable : bonshommes fil de fer de profil et de face, à partir du squelette d'origine) puis capture en jeu.
3. **Export** : `python3 tools/anim/battle_arts_to_bedrock.py` écrit `animations/sword_battle_arts.animation.json`, lu en dernier par `CombatAnimations` : il remplace les clips d'épée précédents. Le squelette Epic Fight a les proportions du joueur vanilla : bras et jambes sont visés vers leur extrémité, coudes et genoux pliés par bendy-lib, lame relative au bras.
4. **Licence** : les animations de Forixaim sont sous CC BY-SA. Le fichier produit porte le crédit (clé `credits`) et reste sous la même licence. Ne reprendre que des clips de Forixaim, pas les apports communautaires du dépôt : l'historique Git de chaque clip retenu ne montre que Forixaim, et le seul autre contributeur n'a touché qu'aux dépendances. La courbe de temps du jeu (`time_snap` 1,2 à 1,4) accentue la coupe ; elle reste à 1 sur l'Assaut, pour ne pas déformer les quatre estocs. Les clips d'Epic Fight lui-même restent interdits (voir `docs/technique/ANIMATION_LIBRARIES.md`).
5. **Première personne** : l'épée est dessinée en main (`CombatRenderEvents.drawSword`). L'épaule suit le cou, pas l'accroupi, et le bras se relève de 35° (`FIRST_PERSON_LIFT`), car Ronin porte la lame à hauteur de taille, sous le champ de la caméra. Le mode `THIRD_PERSON_MODEL` de Player Animator a été essayé : le buste de Ronin tourne jusqu'à 90°, l'épaule passe devant l'œil et le poing traverse la caméra.
6. **Piège : angles d'Euler de JOML.** `Quaternionf.getEulerAnglesZYX` est **faux** dans JOML 1.10.5, la version fournie par Minecraft 1.20.1 : l'angle X sort faux dès que l'angle Y n'est pas nul. Exemple : (70, -40, 30) donne 65,3 au lieu de 70 ; une pose tournée de côté ressort tête en bas. Toujours passer par `ZyxAngles.of(q)`, qui relit la matrice. Ne jamais non plus mélanger deux poses angle par angle : passer par des quaternions (`slerp`).
7. **Vérifier** en jeu, image par image, depuis les caméras du jeu (F5, première personne) et de profil. Les aperçus Blockbench ne suffisent pas.

### 3.4 ter bis Coups d'épée fluides : cause des saccades et réglages (16 décembre 2026)

Les coups d'épée paraissaient saccadés, trop rapides, comme bogués. Mesure image par image (capture au ralenti ×6, 3 images par tick, joueur en troisième et première personne, PNJ vanilla et Yami) : quatre causes, cumulées.

1. **Temps du clip déformé par le jeu** (`CombatClient.Playing.progress`). Le clip était compressé dans le budget du serveur : jusqu'à 3,1 fois sa vitesse d'origine (la diagonale jouait 13,2 ticks d'animation en 5). La courbe `x^snap` accélérait jusqu'au contact puis cassait la vitesse. La pose tenue figeait le coup circulaire en pleine rafale, puis sautait de 147° en une image. La pause d'impact gelait net la progression (environ 1 tick à 0,500, 1,4 tick à 0,625). Le coup suivant repartait à 0,2 de progression.
2. **Images parasites en tête des sources** : `auto1` du Tachi (149° en une image), `flash_cleave` (52°).
3. **Pas de pose mémorisée en première personne ni sur GeckoLib** (Yami joueur et PNJ, boss) : un coup enchaîné repartait de la garde ou de l'animation de base. Sur GeckoLib, un os qu'aucune animation n'écrit (bras, jambes, lame) gardait la valeur de l'image précédente : le fondu de sortie restait figé, puis la pose sautait au repos.
4. **Défauts du reciblage** (`tools/anim/battle_arts_to_bedrock.py`) : torsion du bras tendu qui bascule quand la main passe près de l'épaule (jusqu'à 176° par clé) ; coude plié presque à 180° dont le sens et l'axe s'inversent d'une clé à l'autre (le coude se tendait entre deux clés) ; bras et poignet interpolés séparément, ce qui faisait tournoyer la lame ; os de l'arme en retard d'une image sur le bras dans `innate` ; coupes d'une image dans les sources.

Hors de cause : `partialTick` est utilisé partout et le clip n'est pas relancé à chaque tick.

Réglages en place :

- **Lecture à vitesse constante** des clips cuits (`playback_rate` écrit par le script, `Timing.constant()`). Le contact du clip tombe toujours sur celui du serveur ; la vitesse suit la cadence du coup, entre `MIN_RATE` (0,8) et `playback_rate` (1,25) fois l'original, relevée comme la cadence du personnage (grade, Tempo). Une préparation trop longue est entamée en cours de route, sous le fondu d'entrée. Une préparation trop courte (Projection) démarre lentement et accélère jusqu'au contact, sans pose figée. Sortie en 4 ticks.
- **Pause d'impact sans arrêt** : le temps du clip ralentit jusqu'à 12 % (`HITSTOP_FLOOR`) puis reprend en douceur. Les durées, contacts et dégâts du serveur ne changent pas.
- **Fondu depuis la pose affichée** pour tous les rendus : `PoseFade` (GeckoLib, main de première personne) en plus du tableau de pose vanilla. Les os GeckoLib non écrits repartent de leur pose de repos avant le mélange.
- **Export** : début des sources après l'image parasite ; Assaut recalé (`RETIME`, chaque estoc à sa vitesse d'origine autour de son contact) ; limite de vitesse par image (`BLADE_LIMIT` 45°, contrôlée entre les images source) ; torsion des membres rendue continue ; sens et axe du coude gardés continus ; lame interpolée comme une orientation composée bras × arme, puis ramenée au bras (`Clip.blades`).

Pointe angulaire mesurée par image à 60 i/s (bras, avant-bras, lame), avant → après : horizontal 64/79/82 → 52/56/50 ; revers 156/149/148 → 29/32/36 ; diagonale 52/61/68 → 24/37/26 ; circulaire 179/179/154 → 54/64/59 ; fendant 138/99/108 → 59/62/49 ; Assaut 90/111/92 → 43/52/21 ; Projection 52/45/45 → 28/31/35.

Depuis le 25 décembre 2026, les clips de poings (Iron Lotus) sont lus eux aussi à vitesse constante : `playback_rate` 1,25 pour un coup simple, 4 pour les montages à plusieurs contacts.

### 3.4 quater Coups de poing partagés : clips Battle Arts reciblés (Iron Lotus)

Depuis le 8 décembre 2026, tous les personnages (modèle vanilla, Yami, Lucifero, PNJ) jouent aux poings des clips du style **Iron Lotus** de Battle Arts, reciblés comme l'épée. Pour l'instant, **poings seuls** : pas de coup de pied.

1. **Source** : `references/combat/battle_arts/iron_lotus_fist/` (non versionné), copie du dossier `battle_style/unique/iron_lotus/fist` du même dépôt (branche 1.21.1). C'est le seul style à mains nues de Battle Arts. Clips de frappe : `auto1` (direct du droit), `auto2` (direct du gauche), et trois clips écartés parce qu'ils frappent du pied ou s'y terminent : `auto3` (coup de pied), `dash_attack` (bond qui finit jambes tendues, lu comme un coup de pied sauté), `axe_dive` (plongeon fini assis au sol).
2. **Correspondance** (`CLIPS` et `MONTAGES` de `tools/anim/battle_arts_fists_to_bedrock.py`) : direct ← `auto2`, crochet ← `auto1`, 3ᵉ coup ← `auto2` en miroir, 4ᵉ coup ← `auto1` en miroir, coup final ← un-deux (`auto2` puis `auto1`, contact sur le second), Projection ← le même un-deux en miroir. Les noms de créneaux du serveur (`kick`, `uppercut`) ne changent pas. Le miroir échange gauche et droite (`Rig(path, mirror=True)`, symétrie par le plan X = 0 du rig).
3. **Montages** (coup final, Projection, Assaut) : morceaux de directs mis bout à bout, chacun recalé dans le temps (linéaire par morceaux) pour que son contact tombe à l'instant voulu. L'Assaut enchaîne quatre directs (`auto2`, `auto1`, puis les deux en miroir), un par contact du serveur (ticks 5, 12, 19 et 31 sur 41). L'interpolation entre la dernière clé d'un morceau et la première du suivant fait le raccord.
4. **Export** : `python3 tools/anim/battle_arts_fists_to_bedrock.py` écrit `animations/fists_battle_arts.animation.json`, lu en dernier par `CombatAnimations` (il remplace les clips de poings de Blender). Même conversion que l'épée (`convert`), sans piste d'arme. Le joueur passe par la couche Player Animator de l'épée (`SwordPlayerAnimation`), main vide ; les PNJ vanilla par `CombatPlayerModel`, Yami et Lucifero par `GeoCombatPose`.
5. **Licence** : comme l'épée (section 3.4 ter) : CC BY-SA de Forixaim, crédit dans la clé `credits` du fichier produit, même licence pour le fichier.
6. **Piège** : sur Lucifero joué, la pose d'arrivée de `LuciferoPoses` passe avant les clips de combat ; les premiers coups lancés pendant cette pose ne se voient pas.

### 3.4 quinquies Coups d'épée posés à la main (25 décembre 2026)

Le combo, l'Assaut et la Projection de tous les personnages viennent de `tools/anim/sword_poses.py`. Une clé décrit des **intentions** (bassin, buste, main, lame, pieds), jamais des angles d'os ; `pose_rig.py` interpole ces intentions et résout coudes et genoux à chaque image.

1. **Un seul mouvement.** La fin d'un coup est l'armement du suivant, car le jeu enchaîne deux ticks après le contact : dégainé vers la droite, taille descendante vers la gauche, montante vers la droite, vrille, fendant sauté. L'Assaut : dégainé, taille, tour complet, salto terminé en fendant.
2. **Le corps mène.** Les hanches devancent le buste, qui devance la main, et la lame traîne (`LEAD` de `PoseRig`). C'est ce décalage qui donne le fouet ; le retirer rend le coup raide.
3. **Travailler.** `python3 tools/anim/sword_poses.py --preview <dossier> [coup]` dessine une planche dans Blender en tâche de fond et signale la pointe la plus basse et une main hors de portée. Sans option, le script écrit `animations/sword_strikes.animation.json`, lu après les clips Battle Arts.
3 bis. **Direction du coude** (`rp`, `lp`) : jamais à l'opposé de la main vue de l'épaule, sinon le coude change de côté en une image. Bras croisé devant le buste ou levé : `CROSSED`. Une main qui frôle l'épaule fait le même saut : la faire passer devant.
4. **Pliage borné.** bendy-lib étire le membre en `tan(pli / 2)` : à 150°, la manche part en lance. Le rig s'arrête à 108°, et `CombatAnimations` ramène tout clip à 112° au chargement. `SwordClipTests` le vérifie.
5. **Plusieurs contacts** : `playback_rate` 4, pour que chaque contact du clip suive celui du serveur à toute cadence. Coup simple : 1,25.
6. **Traînée** (`SwordBladeTrail`) : un croissant commun à toutes les lames, voile clair et liseré additif, dont l'opacité suit la vitesse de la pointe. Elle ne s'allume que dans la fenêtre de coupe (`cutting`), pas pendant l'armement. Sur GeckoLib, la lame est lue sur l'os de l'arme (`SwordBladeTrail.geo`), et la pointe est son sommet le plus éloigné.
7. **Coudes GeckoLib** : un modèle qui a des os `forearm_right` et `forearm_left` (Yami, Lucifero) plie les bras du clip ; les autres jouent le bras redressé.
8. **Première personne** : la main et la lame du clip, ramenées dans le champ de la caméra (`VIEW_*` de `CombatRenderEvents`).

### 3.4 sexies Gestes de sort communs (25 décembre 2026)

Julius et les mages sans nom lançaient leurs sorts sans bouger. `tools/anim/cast_poses.py` pose six gestes de la main gauche, la droite gardant l'arme : `push` (paume lancée), `sweep` (revers), `raise` (appel du ciel), `slam` (paume au sol), `burst` (bras croisés puis ouverts) et `charge` (pose tenue).

1. **Canal** : le serveur envoie un `CombatPosePacket` dont le créneau suit ceux de la mêlée (`CastGesture.slot()`). Tous les corps le lisent déjà. Rien ne change dans la durée, l'engagement ou les dégâts du sort.
2. **Choix** : `CastGesture.of(spell)`, une seule table par identifiant. `null` pour un sort qui a sa propre mise en scène (ténèbres, ultimes) ou qui déplace aussitôt le lanceur. Un nouveau sort reçoit `push` par défaut.
3. **Priorité** : un corps qui joue déjà son propre clip (Patry, Nacht, Lucifero) ignore le geste commun. Un PNJ qui redéfinit `onSpellCast` garde le sien.
4. **Charge** : le serveur entretient la pose tous les 4 ticks ; elle retombe seule dès que la charge s'arrête, quelle qu'en soit la cause.
5. **Contact à 3 ou 4 ticks** : l'effet part presque au tick 0, le geste commence donc déjà armé.

### 3.5 Bibliothèque de mouvements à viser

| Famille | Katana / épée | Poings / pieds |
|---|---|---|
| Combo de base | 4 ou 5 coups à plans changeants : horizontal, montant, descendant, estoc, finisher tournant | jab, cross, crochet, uppercut, coup de pied circulaire |
| Techniques (arts) | dégainé éclair (*iai*), coupe traversante en téléportation, rafale de 7 coupes, coupe montante qui projette, plongée verticale, onde de lame à distance | rafale de poings, coup de paume qui repousse, genou sauté, talon descendant, frappe au sol en cratère |
| Aérien | lanceur, combo aérien en 3 coups, coupe plongeante, coupe en vrille | lanceur uppercut, enchaînement aérien, smash vers le sol |
| Mobilité | téléportation éclair au sol et en l'air, course sur mur, saut de mur, réception roulée, glissade | les mêmes |
| Défense | garde, parade parfaite (déviation de lame), esquive latérale, contre après parade | garde haute, esquive par le buste, contre |
| Réactions | recul, déséquilibre, brise-garde, projection, rebond au mur, chute, relevé rapide | les mêmes |
| Clash | lames bloquées (poussée réciproque), rupture | poings contre poings, onde |
| Finisher | mini-cinématique de 1 à 2 s (caméra du `GUIDE_01`) | les mêmes |

## 4. Vitesse, vol et poursuite

- **Téléportation éclair** : le dash à Tempo élevé se résout en 2 ou 3 ticks.
  - Le corps est masqué pendant le trajet, remplacé par un trait (maillage étiré fixe dans le monde) et des images rémanentes.
  - Réapparition sur une pose d'arrêt nette.
  - Variantes : derrière la cible, au-dessus, en contournement.
- **Combat aérien** : l'état `LAUNCHED` devient un vrai mode aérien.
  - Gravité réduite tant que l'un des deux frappe, dash aérien à recharge séparée.
  - Poursuite : téléportation au-dessus de la cible projetée, puis smash vers le sol avec cratère.
- **Vol de combat** : un vol magique de combat débloqué par la progression (grimoire ou magie propre : vent, lumière, temps) ; Asta sur son balai est l'image de référence.
  - Vol stationnaire, accélérations brèves, freinage net.
  - Mêmes coups en l'air, avec des variantes aériennes.
  - Côté PNJ : vol simulé par le serveur, comme pour l'ultime de Licht.
- **Caméra de combat** :
  - verrouillage de cible optionnel ;
  - troisième personne dynamique qui recule quand la distance augmente ;
  - petites poussées de champ de vision sur les dashs, zoom bref et pause d'impact sur les coups lourds.
- **Image d'impact** (remplacée le 2 décembre 2026 par un éclat en volume au point de contact, voir le [GUIDE_03](GUIDE_03_ESQUIVE_ET_TELEPORTATION.md)) : sur un coup décisif, une ou deux images en contraste extrême (silhouettes noires sur fond blanc). C'est un effet signature d'anime, faisable avec le post-traitement du `GUIDE_01`.

## 5. Techniques de combat : faut-il des « compétences » de mêlée ?

**Oui**, sans créer de second système de compétences (règle d'`AGENTS.md`) :
- **Combo de base** : clic, comme aujourd'hui, avec ses branches directionnelles.
- **Arts martiaux** : 2 ou 3 techniques par style d'arme, débloquées par la progression RPG. Ce sont des `CombatAction` plus riches, avec coût en endurance ou en mana, recharge, télégraphe et animation dédiée. Elles s'utilisent au clavier, comme la technique actuelle.
- **Fusion magie et arme** : quand un personnage a une magie, ses arts prennent la variante magique. Le katana de Licht prolonge sa lame en lumière, le poing de Julius frappe deux fois grâce au temps. C'est le cœur de Black Clover : un même geste, une signature par personnage.
- **Sorts** : ils restent des `Spell` et peuvent s'enchaîner après un coup. On peut annuler la récupération d'un coup pour lancer un sort.

Chaque PNJ reçoit les mêmes briques, avec un profil (style, arts connus, sorts) déjà porté par `RpgNpcDefinition`.

## 6. IA : des duels qui durent et qui impressionnent

### 6.1 Des phrases plutôt que des coups

Remplacer la décision coup par coup de `NpcCombatGoal` par des **phrases** de 2 à 4 actions :
- approche éclair, combo court, sortie latérale ;
- au contact, les PNJ d'élite tournent autour de leur cible par bonds latéraux de 3,5 à 6 blocs (`NpcCombatGoal`, 2026-12-08) : le combat se déplace sur le terrain au lieu de rester sur place ;
- feinte, garde, contre ;
- lanceur, poursuite aérienne, smash ;
- distance, sort, téléportation dans l'ouverture.

La phrase est choisie par une **IA à scores** (on note chaque option selon la distance, la vie, la posture, le Tempo adverse, le terrain, les recharges et le profil du PNJ). Elle peut être abandonnée si elle est contrée (parade, clash). C'est ce qui donne une chorégraphie.

### 6.1 bis Séparations, bonds et Plongeon (27 décembre 2026)

Références : seize vidéos de duels d'anime en arène fournies par l'utilisateur. Ce qu'on y voit : 15 à 30 blocs d'écart toutes les 2,5 à 4 secondes, suivis d'un retour immédiat ; des bonds de 4 à 8 blocs et des attaques venues d'en haut ; des victimes projetées puis poursuivies ; des arcs et des traînées de couleur. Le duel Julius contre Licht (Patry) a été validé en l'état : c'est le rythme à garder pour l'élite.

- **Rupture.** Un échange au contact dure 24 à 51 ticks pour l'élite, 55 à 99 pour les autres, puis le PNJ s'arrache d'un salto arrière (`NpcLeap.breakAway`, 8 à 13 blocs pour l'élite). Il court en arc de cercle ou lance un sort, puis revient.
- **Reprise.** Envol puis Plongeon (`NpcLeap.climb`), ou Assaut, ou dash. Un cratère ou une marche entre les deux déclenche toujours l'envol : aucun coup au sol n'y porterait.
- **Plongeon** (`CombatAction.PLUNGE`). Joueur : `X` en l'air, ou `X` pendant que la cible qu'on vient de projeter vole encore. Une cible touchée en l'air est rabattue au sol et le fissure. Le plongeur ne prend pas de dégâts de chute.
- **Effets communs** (`AerialFx`, `CombatColors`) : anneau d'air à l'appui, traînée derrière tout corps rapide, arc de lame, à la couleur de la magie du combattant. Aucun asset propre à une magie.
- **Mesure.** `DuelRhythmTests` fait se battre quatre paires de PNJ dans une arène fermée et journalise l'écart, les séparations, le temps en l'air et le terrain occupé.

### 6.1 ter Impression de vitesse (27 décembre 2026)

Retour en jeu : « on a l'impression qu'il marche constamment » et « les animations de combat sont trop lentes ». Trois causes, trois réglages :

- **Cadence.** Tous les coups, joueurs et PNJ, sont 1,4 fois plus rapides que leurs tables (`CombatEngine.PACE`) ; le clip suit. La pause d'impact affichée est réduite de moitié (`CombatClient.HITSTOP_PACE`) : elle ramollissait chaque enchaînement. Les coups de 8,5 ticks jugés trop rapides le 3 décembre l'étaient avec les anciens clips, qui sautaient d'une pose à l'autre.
- **Course.** Le pas de côté vanilla avance à 2,8 m/s. Au-delà de 2,6 blocs, le PNJ court maintenant en arc de cercle, le corps dans le sens de sa course (`NpcCombatGoal.circle`).
- **Pose de course** (`RunPoses`, clip `run`). Buste couché, bras en arrière, foulées calées sur la distance parcourue. Déduite de la vitesse par le client, pour tous les PNJ sauf Lucifero, qui plane, et pour un joueur qui sprinte mains nues ou à l'épée. Hors course, le balancement de jambes vanilla des PNJ est borné : un corps qui glisse ne fait plus le grand écart.

Clips : `tools/anim/aerial_poses.py` (`leap`, `backflip`, `run`, `plunge`, pour l'épée et les poings).

### 6.1 quater Duels sur n'importe quel terrain (27 décembre 2026)

Retour en jeu : « ce que j'ai en jeu ne ressemble pas à ce que tu m'as montré ». Les captures montraient une arène plate ; la partie se jouait en mer, au-dessus de fosses creusées par d'anciens duels. Dans l'eau, un PNJ ne pouvait ni bondir, ni dasher, ni courir, ni frapper, et un combattant tombé au fond d'un trou y restait.

- **Course sur l'eau** (`RpgNpcEntity.canStandOnFluid`). En combat, tout PNJ qui connaît un sort est porté par son mana : la surface est un sol pour lui. Immergé, il remonte vite. Au calme, il nage et contourne l'eau comme avant. La lave ne porte personne.
- **Sortie de trou** (`NpcLeap.escape`). Un combattant d'élite entouré de parois de plus de 6 blocs bondit jusqu'au rebord le plus haut qu'il peut atteindre, 48 blocs au plus.
- **Vol de Lucifero.** Au-dessus d'une fosse (aucun sol à 8 blocs), il garde l'altitude de son adversaire.
- **Pas éclair de rappel.** Deux PNJ d'élite séparés par une paroi depuis plus de 35 ticks se rejoignent. Jamais contre un joueur, qui doit pouvoir se cacher.
- **Règle de test.** Mesurer un changement de rythme dans une arène ne suffit pas : le vérifier aussi en mer, en terrain naturel et avec un fichier de configuration ancien. Forge ne met jamais à jour une valeur déjà écrite dans `blackclover-common.toml`, même quand le défaut change.

### 6.2 La posture, clé des combats longs

Ajouter une **barre de posture** (équilibre), en plus des PV :
- Elle se remplit quand on encaisse ou qu'on pare mal, et se vide vite quand on ne subit rien.
- Une parade parfaite remplit la posture de l'attaquant.
- Posture pleine : **brise-garde**, c'est-à-dire 2 s d'ouverture et des dégâts amplifiés. C'est la vraie manière de gagner un échange.
- Les PV des grands PNJ montent nettement, mais les dégâts n'arrivent vraiment qu'après un brise-garde.

Un duel devient alors une suite de manches : neutre, pression, brise-garde, punition, retour au neutre.

### 6.3 Durées visées

| Combat | Durée | Moyens |
|---|---|---|
| PNJ légendaire contre PNJ légendaire (Julius contre Licht) | 2 à 5 min | PV élevés, posture, phases (100 / 70 / 40 / 15 %), régénération lente hors combat, ultimes rares (une fois par phase finale) |
| Joueur contre PNJ légendaire | 2 à 4 min | Même structure. Le niveau RPG et les statistiques du joueur jouent sur les dégâts, la fenêtre de parade et l'endurance : il faut progresser pour gagner, mais un joueur habile peut le faire plus tôt |
| Joueur contre PNJ ordinaire | 10 à 40 s | Peu de phases, télégraphes longs |

Régler par la configuration, par définition de PNJ : PV, multiplicateur de posture, agressivité, fenêtre de parade accordée au joueur.

### 6.4 Le directeur de duel

Un petit **directeur de duel** observe chaque combat entre combattants de haut rang et injecte des temps forts :
- forcer un clash quand deux attaques se croisent ;
- déclencher une séparation à distance, suivie d'un échange de sorts ;
- changer de terrain (vers les toits, en l'air) ;
- marquer un silence de 1 à 2 s, face à face, avant la phase suivante.

Il impose une cadence : pas deux temps forts à moins de 10 s d'écart, et un ultime seulement en phase finale. Entre deux PNJ, c'est ce qui donne un spectacle digne de l'anime au lieu d'un échange de coups.

### 6.5 Un combat juste contre le joueur

- Chaque attaque lourde et chaque art est télégraphié : pose plus lueur, 6 ticks minimum.
- Le PNJ laisse des **ouvertures volontaires** après certaines phrases, et ce sont celles-là qu'il faut apprendre.
- Il lit le Tempo du joueur (déjà proposé) et change de posture si le joueur abuse d'une même attaque.
- La difficulté passe par le rang, le niveau et la configuration, jamais par des coups invisibles.

### 6.6 Performance

L'IA décide au plus tous les 2 à 4 ticks, et entre deux décisions elle exécute la phrase en cours. Les calculs coûteux (trajectoires, recherche de position, vol) se répartissent sur plusieurs ticks. Comme pour la destruction des ultimes, on mesure avec une sonde temporaire, au repos puis en combat.

## 7. Effets et sensations

- **Traînées de lame** : maillages en arc, fixes dans le monde et de la couleur de la magie, plutôt que des particules.
- **Clash** : onde annulaire au sol, gerbe d'étincelles, pause d'impact de 8 ticks, son en couches (métal, basse, silence).
- **Pause d'impact proportionnelle** (déjà en place) et secousse indexée sur les dégâts.
- **Images rémanentes posées** : avec Epic Fight, rejouer la pose des membres, pas seulement la position.
- **Décor** : coups lourds, projections contre les murs et smashes passent par `Destruction`, sous budget en temps.
- **Son** : préparation (souffle), contact (craquement), coup lourd (basse), clash (cloche et silence).

## 8. Ordre de travail (priorités validées)

Priorité décidée : **d'abord les techniques de combat, communes à tous les personnages ; ensuite les IA, avec un même code pour tous les PNJ.** Une technique faite une fois sert au joueur et à tous les PNJ ; la variante magique et la palette d'effets sont les seules parties propres à un personnage.

**Phase 1 : bibliothèque de techniques partagée**
1. **Socle technique**. Une technique est une donnée, pas une classe par personnage :
   - style (katana, épée, poings) et clip ;
   - budget en ticks, ticks de contact, avancée ;
   - portée, angle, dégâts, posture infligée ;
   - télégraphe, annulation, variantes aérienne et magique.

   Le joueur et les PNJ les exécutent par le même `CombatEngine`.

   **Fait le 30 novembre 2026** (branche `combat-dynamisme`) : `combat/Technique`, budgets de la section 3.3, pose tenue, enchaînement qui coupe la sortie deux ticks après le contact, avancée intégrée, courbe de temps et fondu entre deux coups côté client. Voir `ARCHITECTURE.md`, section « Combat de mêlée ». Restent pour les étapes suivantes : la posture infligée (étape 6) et les variantes aérienne et magique (étapes 4 et 5).

   **Dynamisme ajouté le même jour** : contre-téléportation dans le dos de l'attaquant après une parade parfaite, avec fenêtre de riposte ; pas éclair à Tempo élevé (section 4) ; images rémanentes qui gardent la pose ; image d'impact sur les coups décisifs (section 4). Restent de la section 4 : les variantes de téléportation au-dessus et en contournement, le combat aérien, le vol et la caméra de combat.
2. **Rig articulé** commun au joueur et aux PNJ humanoïdes, et premier lot de clips au katana (combo de 4, 2 arts, parade, clash, téléportation, réactions), à partir de tes gestes filmés.
3. **Poings** : mêmes briques (combo, arts, parade, réactions).
4. **Aérien et vitesse** : lanceur, combo aérien, smash, téléportation éclair, vol de combat.
5. **Variantes magiques** : une couche d'effets par personnage (lumière, temps, épée, ténèbres) branchée sur les mêmes techniques.
6. **Posture et brise-garde**, qui servent ensuite de base à l'IA. **Fait le 30 novembre 2026**, avec les parades enchaînées (chaque parade élargit la fenêtre de la suivante et rend la garde aussitôt), la parade des sorts et des compétences (pas des ultimes) et les barres de posture au HUD. Les téléportations sont désormais des volumes modélisés dans Blender. Voir `ARCHITECTURE.md`. La suite (esquive des compétences selon le grade, refonte des téléportations et de l'image d'impact) est conçue dans le [GUIDE_03](GUIDE_03_ESQUIVE_ET_TELEPORTATION.md).

**Phase 2 : IA commune**
7. **IA par phrases** construite sur la bibliothèque : chaque PNJ choisit parmi les techniques qu'il connaît. Un seul code, des profils différents (agressif, défensif, à distance) via `RpgNpcDefinition`.
8. **Résistance et durée** : PV, posture, phases, ouvertures volontaires, réglages par PNJ ; duels de 2 à 5 min.
9. **Directeur de duel** pour les combats entre PNJ de haut rang.
10. **Équilibrage RPG** : déblocage des techniques par la progression, difficulté selon le rang.

Chaque étape se vérifie par GameTests (logique), par captures en jeu et, en phase 2, par la durée mesurée d'un duel entre PNJ (nombre de clashs, de brise-garde, ticks d'inactivité).

## 9. Prompt modèle

```text
Lis docs/guides/GUIDE_02_COMBAT_DYNAMIQUE.md, docs/gameplay/COMBAT_DYNAMICS.md et docs/technique/ANIMATION_LIBRARIES.md.
Réalise l'étape <N> de la section 8 : <intitulé>, pour <style : katana / poings>.
Les techniques sont communes au joueur et à tous les PNJ ; seule la variante magique est propre au personnage.

Décisions déjà prises :
- Rig : <Epic Fight / GeckoLib articulé>. Clips à produire : <liste>, budgets en ticks : <...>.
- Source des mouvements : <captation vidéo IA de mes vidéos dans <dossier> / Mixamo / à la main>.
- Posture : remplissage <...>, brise-garde <2 s>, PV du PNJ <...>, durée visée <2 à 5 min>.
- IA : phrases <liste>, télégraphe minimum 6 ticks, ouvertures volontaires après <...>.
- Vitesse : téléportation éclair en <3> ticks, état aérien <oui/non>.
- Pas de retard serveur (sonde temporaire, mesure au repos puis en combat).

Vérifie en jeu avec un harnais de capture (duel <PNJ> contre <PNJ ou joueur>), envoie la planche
et la durée mesurée du duel. GameTests pour la logique. Pas de commit.
```
