# GUIDE_04 — Commandes de combat : Assaut, Projection et garde d'esquive

Ce guide décrit la refonte des commandes de combat physique décidée le 2 décembre 2026. Le but : un combat **simple à jouer**, **bien animé**, où l'on a l'impression de se battre avec de la consistance sans s'ennuyer. Chaque touche fait toujours la même chose ; la puissance vient du **rang**.

**État : implémenté le 2 décembre 2026, joueurs et PNJ, couvert par les GameTests ; pas encore essayé en jeu** (voir « Dans le jeu », fin de la section 8). Toutes les valeurs ci-dessous sont des valeurs de départ, réglables dans la configuration.

Il remplace une partie du [GUIDE_02](GUIDE_02_COMBAT_DYNAMIQUE.md) (les variantes du coup puissant et les branches de combo) et change une règle du [GUIDE_03](GUIDE_03_ESQUIVE_ET_TELEPORTATION.md) : **l'esquive ne se déclenche plus qu'en garde**.

## 1. Pourquoi

Avant cette refonte, le clic gauche enchaînait cinq coups avec des variantes selon la direction tenue, et X faisait un « coup puissant » qui changeait selon la situation : rafale accroupi, ruée en sprint, attaque sautée ou plongeon en l'air. C'était imprévisible et difficile à retenir. L'esquive, elle, se déclenchait toute seule, sans choix du joueur.

La refonte donne **un choix clair à chaque attaque adverse** : se protéger (garde d'esquive) ou frapper (Assaut, Projection, sort).

## 2. Les commandes

| Touche | Nom | Effet |
|---|---|---|
| **Clic gauche** | Coups de base | Deux ou trois frappes rapides qui s'alternent, sans projection. Pour harceler entre deux compétences. |
| **X** | **Assaut** | Un appui : approche de la cible visée (bond, dash ou téléportation selon le rang), trois coups rapides enchaînés tout seuls, puis un coup final qui projette, avec un peu de destruction autour. |
| **X en l'air** | **Plongeon** | Depuis le 27 décembre 2026 : suspension, puis chute sur la cible (9 blocs au plus). Aussi depuis le sol, tant que la cible qu'on vient de projeter vole encore : elle est rabattue au sol. Recharge : 70 ticks. |
| **W** (à gauche de X sur AZERTY) | **Projection** | Un seul coup très marqué qui envoie la cible voler. Pas de téléportation. |
| **C** (maintenu) | **Garde d'esquive** | Posture d'esquive tenue. Un coup reçu est esquivé par téléportation selon la chance du rang, sinon bloqué. On ne peut ni frapper ni lancer de sort tant qu'on la tient. |
| **H** | Dash | Inchangé. |
| **R** | Sort | Inchangé. |

`W` est déclaré par sa position physique (`GLFW_KEY_Z`, la touche à gauche de X sur tous les claviers) : il s'affiche W sur AZERTY et Z sur QWERTY.

**Ce qui disparaît** : la rafale, la ruée, l'attaque sautée, l'ancien plongeon, les branches de combo selon la direction et l'ancienne garde à appui simple. **Ce qui reste** : la projection, le juggle, la casse des murs par un corps projeté, la posture et le brise-garde, la parade parfaite, le Tempo.

## 3. La garde d'esquive (C maintenu)

### 3.1 Règle

- Tant que C est tenu, le personnage est en garde d'esquive. **Aucun clip ne se joue** (décision du 7 décembre 2026) : le corps garde sa pose normale, seules les téléportations se voient. Il avance au pas (vitesse ×0,5). Il ne peut ni frapper ni lancer de sort ; relâcher C rend la main aussitôt.
- Quand un coup le touche (corps à corps **ou** compétence), on tire la **chance d'esquive du rang**, celle du [GUIDE_03](GUIDE_03_ESQUIVE_ET_TELEPORTATION.md) : 0 % pour un civil, 80 % pour un Empereur-Mage, ±5 points par grade d'écart, 90 % au maximum, Agilité comprise.
  - **Réussite** : esquive par téléportation (vacillement sur place ou saut de côté, choisis comme aujourd'hui), avec l'effet de vitesse commun et sans clip du corps.
  - **Échec** : le coup est **bloqué**, sans clip non plus. Les dégâts de face sont réduits comme l'ancienne garde, la posture se remplit et peut se briser.
- À bas rang, c'est donc une garde ; plus on monte, plus elle devient une esquive automatique.

### 3.2 Garde-fous

- **La réserve d'esquive (20 s) est gardée.** Sans elle, un Empereur-Mage serait presque intouchable en restant appuyé. Réserve vide : la garde ne fait plus que bloquer.
- **Hors garde, on n'esquive plus.** C'est le prix du choix.
- **Parade parfaite gardée, en téléportation et selon le rang** : appuyer sur C dans les quatre ticks avant l'impact tente une parade. Le bon timing ne suffit pas : on tire la chance d'esquive du rang plus `parryChanceBonus` (15 points), sous le même plafond de 90 %, et la parade coûte la réserve d'esquive comme une esquive. Un civil, sans réserve, ne pare jamais ; un junior pare environ 20 % des coups d'un Mage légendaire, Julius 90 %. Réussie, la parade est une **téléportation sans clip** : dans le dos d'un attaquant au corps à corps (`parryCounterTeleport`, vrai par défaut), sinon un saut de côté ou un vacillement, puis la riposte (×1,6). Ratée, le coup est bloqué, sans second tirage d'esquive. C'est un bonus d'habileté, pas une obligation. Pour qu'on ne pare pas en tapotant C, une garde reprise moins de 42 ticks après une garde qui n'a rien paré n'a pas de fenêtre de parade ; une parade réussie la réarme aussitôt (série de parades).
- Les ultimes ne se bloquent pas ; ils peuvent s'esquiver en garde, avec la chance et la réserve habituelles.

## 4. L'Assaut (X)

### 4.1 Approche selon le rang

La cible est l'adversaire visé dans un cône de 30° devant soi, à portée d'approche. Sans cible, l'Assaut part droit devant sur la distance du bond.

Par palier de puissance du rang ([RPG.md](../gameplay/RPG.md#rangs-et-puissance)), interpolé entre deux paliers :

| Puissance | Rangs | Approche | Portée |
|---:|---|---|---|
| 0 à 1 | Civil, apprenti | Bond court | 3 blocs |
| 2 | Junior | Dash | 5 blocs |
| 3 | Intermédiaire, Démon inférieur | Dash | 6,5 blocs |
| 4 | Supérieur | Dash | 8 blocs |
| 5 | Grand chevalier, Démon de rang moyen | **Téléportation sur la cible** | 12 blocs |
| 6 | Vice-capitaine | Téléportation | 14 blocs |
| 7 | Capitaine, Démon de haut rang | Téléportation | 17 blocs |
| 7,5 | Mage légendaire | Téléportation | 18,5 blocs |
| 8 | Empereur-Mage | Téléportation | 20 blocs |
| 9 | Démon suprême | Téléportation | 24 blocs |

La téléportation pose le personnage **à portée de coup, face à la cible**, avec l'effet de vitesse commun (traits, image rémanente, poussière). La cible peut l'esquiver si elle est en garde à l'arrivée (règle 3.1).

### 4.2 Enchaînement

Trois coups enchaînés, puis un coup final qui projette. Le tout dure environ 2 s, approche comprise (rythme de la vidéo de référence, voir « Rythme »). Si la cible est esquivée ou projetée trop tôt, l'enchaînement s'arrête proprement.

### 4.3 Destruction

Le coup final fissure le sol autour du point d'impact, sur un rayon qui grandit avec le rang (2 blocs pour un civil, 4 pour un Empereur-Mage), par le service `Destruction` (budget par tick, historique Anastasis). Le corps projeté casse le mur qu'il percute, comme aujourd'hui. Tout respecte `bcSpellDestruction`.

### 4.4 Recharge

80 ticks (4 s), réduite par la vitesse de rang (section 6).

## 5. La Projection (W)

Un seul coup : anticipation lisible (6 à 7 ticks), contact sec, pose tenue. La cible est projetée (projection ≥ 1,0, elle casse le mur percuté). Pas de téléportation, pour rester distincte de l'Assaut. Recharge : 50 ticks (2,5 s).

## 6. La vitesse selon le rang

Les personnages de Black Clover sont rapides. La vitesse doit grandir avec le rang au même titre que la force, la vitalité et la résistance. Aujourd'hui le rang n'ajoute que 0,5 % de vitesse de déplacement par échelon (+4 % pour un Empereur-Mage), ce qui ne se sent pas.

| Par échelon de rang | Valeur proposée | Empereur-Mage (8 échelons) |
|---|---|---|
| Vitesse de déplacement | +5 % | +40 % |
| Durée des coups (base, Assaut, Projection) | −3 % | −24 % |
| Distance de dash | +5 % | +40 % |
| Recharge de dash, d'Assaut et de Projection | −3 % | −24 % |

La vitesse de déplacement passe par le bonus de rang de l'Agilité (`[rpg.stats.agility] perRank`, de 0,005 à 0,05). Les trois autres lignes sont des réglages nouveaux de `[combat]`. Les PNJ suivent les mêmes règles (leur `npcCombatSpeedPerRank` reste pour la poursuite).

## 7. La boucle de combat

1. L'adversaire prépare son attaque, et c'est visible : charge d'environ six ticks avant un Assaut ou une Projection.
2. On choisit : **garder** (esquiver ou bloquer, sans rien envoyer) ou **frapper** (coup de base, Assaut, Projection, sort) et accepter l'échange.
3. Les PNJ font le même choix. Leur IA passe en garde quand elle voit venir un coup qu'elle ne peut pas devancer, et attaque quand l'adversaire relâche sa garde ou vient de dépenser sa réserve.

## 8. Les animations

Toutes les animations de coups sont **refaites dans Blender** pour les poings et l'épée ; les anciens clips de coups sont supprimés. Les réactions (encaisser, être projeté, retomber) sont gardées.

Source : `blockbench/blender/combat_commandes.blend`, générée par `tools/anim/previz_combat_commandes.py` à partir du rig de `physical_combat.blend`. Marqueurs `Action · <style> · <clip>`, `Contact · …` (un par coup, numérotés à partir du deuxième) et `Sortie · …`, comme l'export existant. 120 images par seconde, six images par tick.

| Clip | Durée | Contacts | Rôle |
|---|---|---|---|
| `base_1`, `base_2`, `base_3` | 12 ticks | tick 6 | Coups de base qui s'alternent |
| `base_enchaine` | 27,5 ticks | 6 ; 13,5 ; 21 | Les trois coups de base enchaînés sans retour en garde (référence pour le fondu en jeu) |
| `assault_dash` | 4,5 ticks | — | Bond ou dash d'approche (bas rangs), qui avance d'un bloc et demi |
| `assault` | 41 ticks | 5 ; 12 ; 19 ; finale 31 | Arrivée, trois coups, coup final projetant |
| `projection` | 18 ticks | 7 | Anticipation, coup, pose tenue |
| `evade_stance` | 20 ticks, en boucle | — | Posture d'esquive tenue (plus jouée depuis le 7 décembre : la garde n'a pas de clip) |
| `evade` | 8 ticks | — | Départ (corps qui s'efface aux ticks 0–1), arrivée en réception (2–8) |
| `block` | 7 ticks | — | Bloc bref depuis la posture d'esquive (plus joué depuis le 7 décembre) |
| `degainage` (épée) | 14 ticks | éclair au tick 5, sans arrêt | Dégainage depuis le fourreau, coup de fouet, garde |
| `repos_epaule` (épée) | 12 ticks | — | La lame remonte en arc et se pose sur l'épaule |
| `epaule_attente` (épée) | 24 ticks, en boucle | — | Attente lame sur l'épaule, respiration |
| `retour_garde` (épée) | 8 ticks | arrivée au tick 4 | La lame quitte l'épaule et retombe en garde |

Les durées comprennent l'arrêt à l'impact (voir « Rythme » plus bas) : 0,5 tick par coup d'enchaînement, 2 pour le coup final de l'Assaut et pour la Projection, 1 pour le bloc. Sans lui, on retrouve 11,5, 26, 37,5, 16 et 6 ticks.

Un jeu pour les poings (`fists`) et un pour l'épée (`sword`), soit vingt clips de combat, plus quatre clips de katana propres à l'épée (voir « Katana » plus bas). La validation se fait sur planches contact (trois-quarts et profil), avant tout export vers le jeu.

**Référence pour l'épée.** Une vidéo de démonstration d'armes fournie le 2 décembre 2026, découpée image par image (pas de 0,125 s, passages 59 à 65 s). Poses retenues :

- **Garde en V renversé** : jambes très écartées, lame et bras libre pointés vers le sol de part et d'autre du corps.
- **Bras opposés** : le bras libre part toujours à l'opposé de la lame (contrepoids), jamais replié contre le corps.
- **Fente en estoc** : buste penché, bras tendu loin devant, l'autre bras rejeté en arrière, jambes en grand écart avant-arrière.
- **Tour sur soi bras ouverts** : la lame balaie tout le cercle à hauteur de taille.
- **Coup montant** : il part de la lame traînée au ras du sol, derrière.
- **Vol rasant** pour l'approche, **salto avant** avant la frappe au sol à deux mains.

Le script gère deux réglages pour cela : `flip`, une rotation autour de la taille (le salto), et l'écart des jambes, qui abaisse le corps sans faire rentrer les jambes dans le buste.

**Coudes.** Le rig de prévisualisation coupe chaque bras au coude, à mi-longueur (z = 18 au repos). Les os `forearm_right` et `forearm_left` portent la moitié basse de la manche, la bande et le poing, et l'épée suit l'avant-bras. Les deux moitiés se chevauchent de 0,7 px au coude, l'avant-bras un peu plus fin pour éviter le scintillement : pas de trou quand le bras plie. Chaque bras est piloté par une IK à deux os : 4 px de l'épaule au coude, 4 px du coude au centre du poing.

Les cibles de main, les repères de coude et le repère de lame sont accrochés au buste (os `body`), dans les coordonnées du repos : épaule droite en (−5, 0, 22), menton vers (0, −5, 24). Ils suivent donc le buste quand il tourne, se penche ou fait un salto. Une cible à moins de 8 px de l'épaule plie le coude, et le coude part vers son repère (en bas et en dehors par défaut, réglable par pose). L'angle de l'IK est mesuré au lancement du script, pas deviné.

Deux pièges corrigés le 2 décembre 2026 :
- raccourcir un os déplace les pièces qui lui sont accrochées : le premier essai avait remonté tout le bras de 4,5 px et laissé la manche entière sur le haut du bras, si bien que le coude pliait dans le squelette sans se voir ;
- des cibles fixées dans le monde font viser les bras dans le vide dès que le buste bouge.

**Genoux.** Même principe pour les jambes, coupées au genou (z = 6 au repos). Les os `shin_right` et `shin_left` portent le bas du pantalon, la botte et la semelle. Une IK à deux os pose la semelle sur une cible de pied, accrochée au root, et le genou part vers un repère accroché au bassin, devant par défaut. Le genou est avancé de 0,3 px au repos : une chaîne parfaitement droite ne sait pas de quel côté plier.

Les poses gardent l'orientation des cuisses (`legR`, `legL`). Le script place le pied là où tomberait une jambe tendue :
- au sol, il ramène la semelle sur le sol, si bien que s'accroupir plie les genoux tout seul ;
- en l'air, `fR` / `fL` forcent la position du pied et `kR` / `kL` la direction du genou. C'est ainsi que se font le salto groupé, le genou monté de la Projection et les jambes qui traînent pendant le vol rasant.

Un buste penché entraîne aussi le poing et la lame : pour un estoc horizontal buste penché de 36°, on remonte le poing et la lame de 36° dans le repère du buste.

Dans le jeu, il faudra la même découpe :
- bras et jambes en deux morceaux dans `CombatPlayerModel` pour le joueur, skin et manche gardés ;
- un os d'avant-bras et un os de tibia dans chaque modèle GeckoLib des PNJ ;
- les pieds calés sur le sol par le jeu (IK simple à deux os, côté client) ;
- l'objet tenu, l'armure de bras et la vue à la première personne raccordés à l'avant-bras.

Pas de nouvelle bibliothèque.

**Durées calées sur une vidéo de pratiquant (3 décembre 2026).** Les coups de 8,5 ticks (contact au tick 3, sans pose tenue) étaient jugés trop rapides. Ils suivent maintenant `gestes/Katana combo training…mp4`, relevée au dixième de seconde dans `references/combat/INDEX.md` (extraits 14 et 15) : préparation 4 ticks, frappe 2, pose tenue 4, retour en garde 2, soit 12 ticks et le contact au tick 6. Les coups de poing gardent ce timing pour frapper au même tick que l'épée, ce que le clash suppose. Dans l'Assaut, deux coups sont séparés d'environ 7 ticks, comme les coupes enchaînées de la vidéo, et le saut reste 8 ticks en l'air. Côté serveur : `CombatStyle` (12 ticks, contact 6) et `CombatAction.ASSAULT` (41 ticks, contacts 5, 12, 19 et 31). L'avancée d'un coup se répartit jusqu'au contact : elle est donc plus douce.

**Transitions en jeu (4 décembre 2026).** `CombatClient` fond l'entrée d'un clip sur 2,5 ticks (0,6 avant, réglé pour un contact au tick 3), le temps que la garde s'installe pendant la préparation. Un coup de base qui coupe la sortie du précédent démarre à sa préparation (progression 0,2) au lieu de repartir de la garde : le fondu va de la pose affichée droit vers l'armée du coup suivant, sans aller-retour de la lame. Le contact reste au tick 6.

**Coudes et lame (3 décembre 2026).** Les cibles de main étaient placées au-delà de la portée du bras (8 px), ce qui le verrouillait tendu. Le script comprime maintenant toute distance main-épaule au-delà de 6,8 px vers 7,85 px au plus (`soft_reach`) : au contact, le coude garde 25 à 30°. Les gardes et les préparations placent la main à 7 px ou moins, pour un coude plié de 60 à 100°. Un contrôle image par image vérifie que la lame ne traverse ni le buste, ni la tête, ni les jambes. D'où trois choix : l'armé de la coupe montante passe devant le corps (vers la gauche, pas vers l'arrière), la préparation de l'estoc tient la lame à plat sur le flanc droit, et la lame levée de l'Assaut est dressée à la verticale, mains devant le front.

**Rythme et fluidité.** Première version (2 décembre 2026) : chaque clé démarrait de zéro et finissait à zéro, avec un arrêt de 1,5 tick à chaque coup. Résultat jugé « exécuté un coup après l'autre », sans style. Le script calcule maintenant lui-même le mouvement, image par image, et écrit une clé par image :
- **Courbes continues** : chaque canal passe par les poses avec une courbe d'Hermite monotone. Une pose de passage, par exemple la préparation du coup suivant, garde sa vitesse ; seuls les vrais extrêmes s'arrêtent, et rien ne dépasse.
- **Arrivée lancée** : au contact, le coup arrive à 2,4 fois sa vitesse moyenne, puis se fige net.
- **Départ en fouet** : après l'arrêt, la suite repart à 1,7 fois la vitesse moyenne.
- **Arrêts courts** : 0,5 tick sur les coups d'enchaînement, une vraie pause de 2 ticks seulement sur le coup final de l'Assaut et la Projection.
- **Enchaînement** : dans l'Assaut et `base_enchaine`, la fin d'un coup sert d'élan au suivant ; il n'y a pas de retour en garde entre les coups, et l'attaquant gagne du terrain à chaque coup.

Dans le jeu, l'arrêt à l'impact devra être joué par le code et seulement quand le coup touche. Les clips exportés pourront alors perdre leurs clés d'arrêt. Pour enchaîner deux coups de base, le jeu fondra la fin d'un clip dans la préparation du suivant, comme le montre `base_enchaine`.

**Décalage du corps.** Le mouvement part des hanches et finit par la lame, comme un fouet :
- le bassin a 3 images d'avance et le buste 1,5 ;
- le bras arrive à l'heure et la lame 1 image après ;
- la tête et, à l'épée, le bras libre suivent avec 3 images de retard.

Les avances restent plus courtes que l'arrêt à l'impact, donc la pose de contact est exacte.

**Arcs.** Les mains tournent autour de l'épaule (rayon, azimut, élévation) au lieu d'aller en ligne droite : la lame et les poings décrivent des arcs.

**Pieds plantés.** Les cibles de pied sont dans le repère du monde. Au sol, un pied reste sur son appui tant que sa nouvelle place est à moins de 4,5 px. Au-delà, il fait un pas d'un tick : il se lève de 3 px et se repose là où le corps l'attend, au lieu de glisser.

**Mannequin cible.** Un mannequin d'entraînement se tient devant, à 17 px du centre de l'attaquant au contact pour l'épée et à 13 px pour les poings. Il réagit ainsi :
- sur un coup normal : flash rouge, figé pendant l'arrêt, bascule de 26° et recul de 3 px, puis se redresse ;
- sur l'avant-dernier coup de l'Assaut : il titube de 6 à 7 px, penché, prêt pour le coup final ;
- sur le coup final de l'Assaut : il s'envole d'environ 60 px (presque quatre blocs) en tournant, puis retombe à plat ;
- sur la Projection : il monte d'environ 34 px (deux blocs) et retombe un peu en arrière ;
- pendant le bloc et l'esquive, c'est lui qui frappe.

Ces distances sont les valeurs de départ des reculs dans le code.

**Effets de prévisualisation.** Ils servent à juger les coups. Dans le jeu, ce seront des effets en volume et des particules de même forme, à côté de l'éclat d'impact existant.
- **Traînée de lame** : jugée trop présente le 2 décembre 2026. C'est maintenant un voile translucide blanc bleuté, sur les 38 % de la lame près de la pointe et sur 1,5 tick seulement, avec un fin liseré blanc à la pointe : elle suit la lame au lieu de dessiner tout le geste. Même réglage en jeu (`SwordBladeTrail`).
- **Traînée des poings** : même principe, plus étroite.
- **Éclats** : une étoile et quatorze éclats en losange, blancs et dorés, projetés dans le sens du coup.
- **Coups finaux et Projection** : débris projetés depuis le sol et onde au sol qui s'élargit.
- **Secousse de caméra** : plus forte sur les coups finaux.
- **Pas de traînée** sur la garde, le bloc et l'esquive. Le bloc a ses éclats.
- **Aura** : des flammes de mana montent en continu du corps, derrière la silhouette pour former un halo. Elles traînent en arrière quand le corps file et grossissent pendant les coups, encore plus autour du coup final. C'est un effet commun, blanc bleuté, sans couleur de magie.
- **Images fantômes** : trois silhouettes translucides du personnage, 4, 8 et 12 images en arrière, seulement quand le corps file (ruée, vol, tour, salto, Projection), pas sur chaque coup.
- **Lignes de vitesse** : des traits blancs autour du corps, dans le sens opposé au mouvement, pendant ces mêmes passages rapides.
- **Poussée de caméra** : sur le coup final et la Projection, la caméra se resserre d'environ 10 % puis revient.

**Caméras.**
- **Trois-quarts**, plus de côté qu'avant, pour que la cible ne cache pas l'attaquant.
- **Profil.**
- **Vue jeu** : à la troisième personne, derrière l'épaule droite, pour juger les coups comme le joueur les verra (vidéo `combat_commandes_vue_jeu.mp4`).

**Épée.** La lame est allongée de 60 % depuis la garde, soit environ un bloc, comme dans la référence.

**Katana : dégainer, se reposer, revenir en garde.** Demande du 2 décembre 2026 : un dégainage stylé, et la lame posée sur l'épaule quand on garde le katana trop longtemps sans combattre.
- **Fourreau** : accroché au bassin, à la hanche gauche, laque sombre. Le script le construit autour de la lame telle qu'elle est rangée dans la première pose du dégainage : elle tombe exactement dedans. Il est caché avec l'épée pour les poings.
- **`degainage`** :
  1. posture basse, main droite sur la poignée, main gauche sur l'entrée du fourreau ;
  2. charge (ticks 0 à 3) : le corps descend, le pouce pousse la garde ; buste et bassin restent figés l'un par rapport à l'autre pour que la lame ne sorte pas avant l'heure ;
  3. éclair (ticks 3 à 5) : la lame sort pendant que le fourreau recule de 6 px le long de son axe, puis balaie tout l'avant en un arc horizontal, avec un pas en avant ;
  4. pose tenue (5 à 9), coup de fouet vers le bas pour chasser le sang (10), garde (14).

  Pas d'arrêt à l'impact ni d'éclats : la lame ne touche rien, mais la traînée dessine l'arc.
- **`repos_epaule`** : depuis la garde, le corps se relâche (ticks 0 à 3), la lame remonte par la droite jusqu'à la verticale (6) puis bascule en arrière sur l'épaule droite (8). Elle rebondit un peu (9) et se pose (12). La main gauche passe sur la hanche, le bassin se décale : une attitude décontractée.
- **`epaule_attente`** : boucle de respiration, lame sur l'épaule.
- **`retour_garde`** : la lame se soulève de l'épaule, puis retombe en un grand arc jusqu'à la garde. Elle arrive lancée au tick 4, avec sa traînée.

**Dans le jeu (2 décembre 2026).** Implémenté pour le katana de Yami (`yami_katana`), sur les deux apparences de Yami (GeckoLib et Player Animator) :
- les clips sont écrits dans `tools/anim/make_yami_clips.py`, avec les mêmes poses que la prévisualisation adaptées au rig sans coude : `katana_draw`, `katana_shoulder`, `katana_shoulder_idle` (en boucle), `katana_ready`. Seuls ces quatre clips ont été insérés dans `yami_sukehiro.animation.json` et `yami_sukehiro.bbmodel`, les clips existants n'ont pas bougé ;
- `client/KatanaStance` décide, chez chaque client et sans paquet : dégainage quand le katana arrive en main (pas pour un joueur qui entre dans le champ le katana déjà en main) ; repos sur l'épaule après `REST_TICKS` (100 ticks, 5 s) sans coup, sans sort, sans objet utilisé, sans dégât, au sol et sans courir ; retour en garde si le joueur au repos est touché, court, saute ou nage ;
- `DarkPoses` porte ces poses comme des poses de repos : jamais « engagées », coupées dès qu'un coup de mêlée commence, et la boucle de l'épaule s'enchaîne comme le maintien de la Dimension Slash. En marchant, les jambes gardent la marche.

**Fourreau dans le jeu.** Tout humanoïde qui tient une épée porte un fourreau à la hanche gauche : joueurs (les deux silhouettes) et PNJ du RPG. « Épée » veut dire ce que reconnaît le style épée, `CombatStyle.SWORD.matches` : toute `SwordItem` et tout objet qui balaie comme elle. C'est `client/render/ScabbardLayer`, une couche de rendu accrochée au buste : il suit donc les poses de combat et le dégainage. L'entrée est devant la hanche, le fourreau (14 px, laque sombre, entrée et bout dorés) part vers l'arrière en descendant de 23°. Il est vide, la lame étant dans la main, et disparaît dès qu'on lâche l'épée. Texture générée par `tools/make_scabbard_texture.py` (`textures/entity/scabbard.png`, 32×32). L'apparence GeckoLib de Yami garde son propre fourreau, l'élément `sheath` de son modèle.

Limites : le fourreau ne recule pas pendant le dégainage, contrairement à la prévisualisation, et la lame ne part pas exactement de son entrée ; le dégainage ne se voit pas à la première personne. Pas encore vérifié visuellement en jeu (ni la position du fourreau, ni son orientation).

**Dans le jeu.** Le clic gauche enchaîne trois coups de base qui ne projettent pas ; le troisième coup d'épée balaie deux cibles. `X` lance l'Assaut, `W` la Projection (touche réglable, `GLFW_KEY_Z` en QWERTY), `C` maintenu tient la garde d'esquive. Côté serveur, tout passe par `CombatEngine`, pour le joueur comme pour les PNJ :

- **Paquet.** `CombatInputPacket` ne porte plus qu'une intention : attaque, style, Assaut, Projection, garde, relâchement de garde. Les axes de direction et les branches de combo (`ComboBranch`) sont supprimés.
- **Garde.** `CombatEngine.guard` la tient jusqu'au relâchement de `C` ; un PNJ la tient quelques ticks (`holdNpcGuard`). Tant qu'elle est tenue : ni coup, ni technique, ni sort, vitesse ×`guardMoveSpeed`. `CombatEvasion` n'esquive plus qu'en garde, sorts comme mêlée des joueurs et des PNJ du RPG ; un coup non esquivé joue la réaction `BLOCK`, une esquive la réaction `EVADE`.
- **Assaut.** Approche dans un cône de 30° jusqu'à `assaultRangeByRank` : bond aux deux premiers rangs, dash ensuite, téléportation à partir de `assaultTeleportRank` (`FlashStep.blinkFacing`). Quatre contacts sur deux cibles au plus, le dernier multiplie dégâts, projection et recul et creuse un cratère de `assaultCraterMin` à `assaultCraterMax` selon le rang.
- **Projection.** Un seul contact qui projette, télégraphié chez les PNJ comme l'Assaut.
- **Rang.** Coups plus rapides (`rankStrikeSpeed`), recharges plus courtes (`rankCooldown`), déplacement plus vif (`rankMoveSpeed`), par `RpgStats.rank`.
- **Clips.** `tools/anim/export_combat_commandes.py` lit `combat_commandes.blend` et redresse chaque membre vers son extrémité, le modèle du jeu n'ayant ni coude ni genou. L'arrêt à l'impact est déjà dans les clips (`time_snap`) : la pause visuelle du client s'y ajoute, donc il est probablement doublé.

Non vérifié en jeu : rendu des clips redressés, lisibilité de la garde, hauteur des sauts, équilibrage. Les modèles GeckoLib (Yami, Patry) n'ont pas forcément les nouveaux clips.

### 8 bis. Clips d'épée animés dans Blockbench (7 décembre 2026)

Les clips d'épée exportés de Blender sortaient bras tendus et sans relief : ils sont remplacés par les clips au katana de Yami, animés dans Blockbench. La branche `combat-commandes` est fusionnée dans `yami-combos-blockbench` ; son moteur (Assaut sur `X`, Projection, garde tenue) est gardé tel quel.

- **Source.** `tools/anim/yami_katana_poses.py` écrit dans `blockbench/yami_sukehiro.bbmodel` les cinq coups du combo au clic (`katana_horizontal`, `katana_reverse`, `katana_diagonal`, `katana_circular`, `katana_cleave`) et deux techniques : `katana_assault` (41 ticks, contacts 5, 12, 19 et 31, les quatre coups du combo enchaînés avec un tour complet avant le coup final) et `katana_projection` (18 ticks, contact 7). Les durées et contacts sont ceux de `CombatAction`. Le style anime du GUIDE_02 (§ 3.4 bis, point 4 bis) s'applique aussi aux deux techniques.
- **Export.** `tools/anim/make_yami_clips.py --only <clips>` lit le `.bbmodel` (marqueur `BLOCKBENCH`) et écrit deux sorties : `animation.katana_<coup>` pour le rig GeckoLib de Yami, et `animation.combat.sword.<coup>` (`time_snap` 1, le rythme est dans les clés) dans `yami_player.animation.json` pour tous les autres personnages. Ce fichier est lu après `combat_commandes.animation.json` : il en remplace les clips d'épée. Les clips des poings ne changent pas.
- **Lecture.** `YamiKatanaClips` lit maintenant aussi les créneaux d'action : l'Assaut et la Projection de Yami jouent `katana_assault` et `katana_projection`, calés sur leur premier contact.
- **Vérifié en jeu** (captures dans `build/reports/katana/v5_assaut/`) : Assaut et Projection de Yami, Assaut et combo au clic d'un joueur sans apparence. Reste à faire : traînée sur le modèle classique pour tous les coups, téléportation de l'Assaut à un rang élevé, avis de l'utilisateur.

## 9. Ce qu'il reste à faire, dans l'ordre

1. ~~Prévisualisation Blender~~ des clips, validée sur planches. *Fait.*
2. ~~Export des clips~~ dans `combat_commandes.animation.json`. *Fait ;* les anciens clips (`physical_combat`, `grammar_combat`) ne sont pas encore supprimés.
3. ~~Code~~ : touches, `CombatAction` réduit à `ASSAULT`, `PROJECTION`, `GUARD`, approche par rang, esquive conditionnée à la garde, cratère du coup final, vitesse par rang. *Fait.* Distance et recharge du dash par rang : pas encore.
4. ~~IA des PNJ~~ : garde ou attaque, attente devant une garde pleine, télégraphe. *Fait.*
5. GameTests : *faits* (trois coups de base, Assaut à quatre contacts, Projection, garde qui interdit l'attaque, esquive seulement en garde, mêlée esquivée). **Reste :** essai en jeu, captures, équilibrage, coudes et genoux absents du modèle du jeu.

## 10. Prompt modèle

```
Lis docs/guides/GUIDE_04_COMMANDES_DE_COMBAT.md, puis docs/guides/GUIDE_03_ESQUIVE_ET_TELEPORTATION.md
et docs/technique/ARCHITECTURE.md (section combat). Reprends à l'étape <n> de la section 9.
Les animations se valident sur planches Blender avant le code. Toutes les valeurs passent par la configuration.
```
