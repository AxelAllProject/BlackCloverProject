# Nacht Faust, vice-capitaine des Taureaux Noirs

Fiche du personnage, jouable et PNJ. Faits de l'œuvre : [LORE_nacht_sorts.md](../lore/LORE_nacht_sorts.md). Système de formes : [ARCHITECTURE.md](../technique/ARCHITECTURE.md), « Formes ». Les chiffres sont des valeurs de départ.

## 1. L'idée

Nacht ne tient pas une position, il **sort des ombres**. Sa base est fragile et mobile : il plonge, il attache, il enlève. Sa force vient de ses quatre démons. Chaque **Union** change son corps et sa façon de se battre ; l'ultime les réunit.

Deux règles de lecture à l'écran :

- **L'ombre est plate et noire**, posée sur le sol et les murs, avec un liseré gris-bleu froid (`0x8FA6C8`). Elle ne brille pas. Les ténèbres de Yami, elles, sont violettes et tournent autour de sa lame.
- **Tout sort du sol** : mains, chiens, tombeau, bêtes.

## 2. Modèles

Les corps de Nacht (`nacht_faust` et les cinq formes `nacht_unite_*`) ont été redessinés dans Blockbench le 15 décembre 2026 (voir plus bas). `nacht_grimoire` est repris tel quel. `tools/create_nacht_assets.py` écrit les clips de ces corps et les modèles annexes, sans toucher aux cubes ni aux textures des corps :

| Fichier | Contenu |
|---|---|
| `nacht_canis_clone` | Clone à tête de chien de la meute |
| `nacht_beast_canis`, `_equus`, `_felis`, `_gallus` | Les quatre démons : Gimodelo, Slotos, Plumede et Walgner |
| `nacht_rooster` | Carapace de coq du cri |
| `nacht_tomb` | Tombeau en deux moitiés et sa stèle à runes |
| `nacht_shadow_hand` | Main d'ombre |

### Refonte dans Blockbench

Les corps sont construits dans Blockbench par trois scripts de `tools/blockbench/`, lancés dans l'application sur le `.bbmodel` ouvert. Les os, leurs pivots et les clips de chaque corps sont gardés.

- `nacht_kit.js` : outils communs (cubes à UV par face, rangement dans la texture, matières peintes, masque d'émission, export).
- `nacht_faust.js` : le corps de base, et la fonction `NachtBody` reprise par les formes.
- `nacht_unions.js` : les cinq formes.

Textures : 256 px pour 128 unités d'UV, soit deux texels par pixel du modèle.

**Base.** Elle suit l'apparence du lore :
- queue de cheval haute ;
- yeux bleu clair ;
- cape grise à capuche baissée ;
- veste sombre à col haut et quatre boutons ;
- quatre ceintures bleues, et deux ceintures de cuir portant la sacoche du grimoire à gauche ;
- cordon aux quatre reliques ;
- cicatrice au poignet gauche ;
- bottes claires à quatre sangles croisées.

**Formes.** Leurs habits gardent les volumes de la base, passés aux couleurs de l'ombre, avec des reflets `#8FA6C8`.

| Forme | Silhouette |
|---|---|
| Canis | Chapeau à oreilles de chien, fourrure aux épaules et en cape, collier clouté à chaîne brisée, gants griffus, queue |
| Equus | Heaume-tour à créneaux et visière, porte de château sur le torse, épaulières en tours, deux grands boucliers-tours flottants (os racine) |
| Felis | Capuche à oreilles de chat, écharpe sur la bouche et ses pans, bandes bleues aux bras et aux jambes, griffes, queue |
| Gallus | Haut-de-forme à ruban rouge et plume, masque à bec aux yeux dorés, collerette de plumes, deux grandes ailes en plumes, longue queue |
| Quatre démons | Couronne de huit cornes, yeux lumineux, armure à lignes lumineuses, longue cape aux plumes, quatre boucliers à l'emblème de chaque démon, grande épée d'ombre (os `weapon`) |

Seule la forme à quatre démons a un masque d'émission (`nacht_unite_four_glowmask.png`), comme avant.

L'export Bedrock retourne l'axe X de Blockbench. Chaque cube doit donc être posé sur l'os de son propre côté : `arm_left`, `leg_left` et `wing_left` sont en +X, c'est-à-dire du côté droit de Nacht. Sinon les membres tournent autour de l'épaule opposée, et le bras de la première personne sort de l'écran.

Les clips de sorts sont ajoutés aux six corps : un clip par sort, du même nom partout. Les os `arm_right`, `arm_left`, `leg_right` et `leg_left` de ces modèles désignent le côté opposé du corps (erreur de nom à l'origine, invisible en jeu) : le rig de mêlée les croise, rien n'est renommé.

## 3. Les sorts

Magie `blackclover:shadow`, grimoire `nacht_grimoire`, trèfle à trois feuilles. Ordre du kit, sauvegardé par numéro : ajouter à la fin.

| # | Sort | Mana | Recharge | Effet |
|---|---|---:|---:|---|
| 1 | **Plongée dans l'ombre** `shadow_dive` | 30 | 6 s | Il s'enfonce dans son ombre et ressort **derrière** l'être visé (28 blocs), invisible 2 s. Son premier coup dans les 3 s fait +60 %. Sans cible : il ressort au point visé |
| 2 | **Entrave d'ombre** `shadow_bind` ◆ | 40 | 9 s | Une flaque d'ombre s'ouvre sous le point visé (24 blocs) et ligote ceux qui s'y tiennent : 10 dégâts, 2,5 s immobiles. Chargée, la flaque passe de 3 à 7 blocs |
| 3 | **Couloir d'ombre** `shadow_corridor` | 45 | 14 s | Deux portes d'ombre, l'une devant lui, l'autre au point visé (64 blocs), ouvertes 8 s. Lui et ses alliés les traversent dans les deux sens ; un ennemi ne passe pas |
| 4 | **Invitation du jardin sombre** `dark_garden_invitation` ◆ | 70 | 18 s | L'ombre couvre le sol sur 9 blocs. Des mains saisissent les ennemis (au plus huit), les entraînent dessous, et les relâchent en l'air à 14 blocs de là : 24 dégâts |
| 5 | **Terrain de chasse** `dark_prison_hunting_ground` | 80 | 40 s | Obscurité sur 12 blocs pendant 9 s. Les ennemis sont aveugles, Nacht est invisible, ses coups et ses sorts y font +35 %. **Dans la Zone de mana** : 20 blocs, 14 s, et le terrain le suit |
| 6 | **Union : Canis** `unite_canis` | 50 | 8 s | *Meute* : trois clones à tête de chien attaquent sa cible pendant 10 s |
| 7 | **Union : Equus** `unite_equus` | 50 | 8 s | *Fermeté* : une ruée de boucliers, 18 dégâts et recul |
| 8 | **Union : Felis** `unite_felis` | 50 | 5 s | *Agilité* : cinq coups de griffes d'ombre en ombre sur les êtres proches, 7 dégâts chacun |
| 9 | **Union : Gallus** `unite_gallus` | 50 | 12 s | *Cri* : la carapace de coq paralyse les ennemis sur 14 blocs, 2 s, 12 dégâts |
| 10 | **Monument d'expiation** `monument_of_atonement` | 150 | 60 s | Un tombeau se referme sur lui et sa cible (16 blocs). Quatre secondes sans lumière : la cible ne peut rien faire ni être touchée par un autre, lui non plus ; 60 dégâts à la fermeture du sceau |
| 11 | **Union des quatre démons** `unite_four_devils` | 260 | 90 s | Ultime, section 5 |

◆ part du point visé dans la **Zone de mana**. Hors de la Zone, l'ombre de l'Entrave court au sol de ses pieds jusqu'au point visé (2,5 blocs par tick) avant de s'ouvrir. Les durées d'entrave suivent l'écart de rang, comme tous les contrôles du mod. Un être relâché d'une entrave ne peut pas être repris avant 1,5 s.

Précisions de jeu :

- **Jardin sombre** : un tiers des dégâts à la saisie, deux tiers au rejet.
- **Monument** : les dégâts du sceau suivent le temps réellement tenu ; une cible de rang supérieur, qui s'en libère plus tôt, en reçoit moins.
- Les sons sont ceux du jeu de base (aucun fichier son ajouté).

Nacht n'a pas de jauge de « puissance démoniaque » : le mana, la durée et la recharge des formes suffisent à les limiter. Les Unions à deux et trois démons du manga ne sont pas codées.

## 4. Les Unions

Le premier appui sur le sort prend la forme **et** lance sa capacité. Pendant la forme, le même sort relance la capacité. Un autre sort d'Union change de démon. Une forme non débloquée est refusée, sans coût.

| Forme | Durée | Recharge | Corps | Jeu |
|---|---:|---:|---|---|
| **Canis** (Gimodelo) | 30 s | 30 s | Chien, colliers d'os | Puissance ×1,15. La meute combat à sa place |
| **Equus** (Slotos) | 30 s | 40 s | Armure de château, deux boucliers | Dégâts reçus ×0,5, aucun recul, plus lent de 15 %. Insensible au champ de gravité de Lucifero |
| **Felis** (Plumede) | 30 s | 30 s | Masque de chat, griffes | Vitesse +45 %, saut plus haut, pas de dégâts de chute. Voit les êtres proches à travers les murs |
| **Gallus** (Walgner) | 30 s | 40 s | Haut-de-forme, ailes | Plane : chute lente, élan vers l'avant en sautant. Puissance ×1,15 |
| **Quatre démons** | 45 s | 30 s | Cape, huit cornes, boucliers, épée | Section 5 ; le sort de l'ultime garde sa recharge de 90 s |

Une seule forme à la fois. Elle finit à son terme, à la mort, au changement de dimension, à la déconnexion et au changement de magie.

### Déblocages

| Forme | Chevaliers | Enfer | Ouvert aujourd'hui |
|---|---|---|---|
| Canis | Ch. 3, le donjon | Ch. 3, la guerre des frontières | **oui** |
| Equus | Ch. 7, la forêt des sorcières | Ch. 5, la purge des elfes | non |
| Felis | Ch. 8, les Chevaliers royaux | Ch. 6, la chute de l'Empereur-Mage | non |
| Gallus | Ch. 11, l'assaut de Spade | Ch. 7, la Triade noire | non |
| Quatre démons | Ch. 12, l'arbre de Qliphoth | Ch. 8, le trône de l'Enfer | non |

Essai : `/blackclover unlock <joueur> <union_canis|union_equus|union_felis|union_gallus|union_four>`.

## 5. Ultime : l'Union des quatre démons

Cinématique selon [GUIDE_01](../guides/GUIDE_01_ULTIMES_CINEMATIQUES.md) : le serveur décide, un seul paquet, les clients dessinent tout à partir d'une horloge commune.

| Temps | Image | Serveur |
|---|---|---|
| Charge, 2 s | Son ombre s'étire dans les quatre directions | Interrompue par un coup |
| 0–1,5 s | L'ombre recouvre le sol sur 64 blocs ; le jour baisse | Il est engagé et protégé |
| 1,5–4 s | **Quatre bêtes hautes de 26 blocs** se dressent hors du sol, une par point cardinal | Les êtres dans l'ombre sont ralentis |
| 4–5,5 s | Elles plongent sur lui et s'y fondent ; la forme apparaît | Il prend la forme |
| 5,5–7 s | Un bouclier s'étire et devient l'épée. Il arme | |
| 7 s | **Une seule taille** : une lame d'ombre de 60 blocs de large part devant lui sur 96 blocs | 90 dégâts, une tranchée ouverte d'un coup, sans file de blocs |
| 8,5 s | La poussière retombe, il est debout, quatre boucliers autour de lui | Il est libre, la forme reste |

**La forme**, 45 s : puissance ×1,4, dégâts reçus ×0,6, vitesse +25 %, aucun recul. Ses **quatre boucliers** arrêtent chacun un coup, jusqu'à 40 dégâts (le reste passe), puis se reforment en 6 s. Sa mêlée passe à l'**épée d'ombre**, sans objet en main. Les capacités des Unions **débloquées** restent lançables, sans quitter la forme.

## 6. Le PNJ

| Donnée | Valeur | Repère |
|---|---|---|
| Identifiant, faction | `nacht_faust`, `clover_magic_knights` | comme Yami |
| Grade, niveau | Vice-capitaine, 42 | Yami : Capitaine, 44 |
| PV, armure, mêlée | 190, 7, 6,5 | Yami : 210, 8, 7 |
| Vitesse | 0,36 | Yami : 0,34 |
| Apparition | unique, joueur de niveau 28, 0,5 % par contrôle | Yami : niveau 30, 0,6 % |

IA commune. Il se bat au contact et change d'Union selon les recharges. Il connaît toutes ses formes ; l'ultime suit la règle commune des PNJ (une fois par combat, entamé ou à un contre deux). Un Vice-capitaine n'a ni Peau ni Zone de mana automatiques. Il dépose son grimoire.

Comme Yami et Julius, il ne vient jamais pour un exploit de faction : un débutant ne le croise pas.

## 7. Dans le code

| Fichier | Rôle |
|---|---|
| `magic/shadow/ShadowMagic` | Kit : coûts, recharges, usage par l'IA |
| `magic/shadow/ShadowCombat` | Déroulé serveur des sorts 1 à 5 et 10 |
| `magic/shadow/NachtForms` | Les cinq formes et leurs capacités |
| `magic/shadow/FourDevils`, `FourDevilsTimeline` | Ultime |
| `entity/NachtEntity`, `entity/ShadowCloneEntity` | PNJ, clone de la meute |
| `network/ShadowFxPacket`, `network/FourDevilsPacket` | Effets et cinématique |
| `client/shadow/` | Formes d'ombre, obscurité, cinématique |

Côté client, `client/shadow/` : `ShadowFx` (formes, ombres, boucliers, perception à travers les murs), `ShadowStain` (tache au sol), `ShadowProps` (mains, tombeau, coq, bêtes : modèles Blockbench sans entité), `FourDevilsClient` et `FourDevilsCamera` (cinématique, sept plans, accroupi pour passer). Les corps de Nacht sont dessinés par `CharacterPlayerRenderer` à partir de `CharacterStyles`, qui sert aussi aux autres personnages à modèle propre.

Tests : `NachtTests` (dix-sept GameTests en lots `nacht_*` : chaque sort, chaque Union, leurs fins, l'ultime, le PNJ, l'ordre des déblocages, les paquets), une ligne dans `RpgTests` (grade de départ du personnage jouable) et dans `StoryTests` (il ne vient pas pour un débutant).

## 8. Vérifié en jeu

Captures client à la première et à la troisième personne de chaque sort, de chaque forme et de l'ultime, regardées une par une ; planches gardées dans `build/reports/nacht/`. Défauts trouvés et corrigés :

- à la première personne, le bras du modèle ne suivait pas les coups de poing ni d'épée (`CharacterPlayerRenderer.drawHand`, commun à tous les personnages à modèle propre) ;
- l'épaulière de la forme à quatre démons passait devant la caméra : le bras de première personne n'a plus d'épaule, comme le bras vanilla ;
- les ombres d'un lanceur tué restaient affichées ;
- le plan de la plongée des démons traversait leurs corps ;
- son propre sillage de Plongée formait un cône noir devant ses yeux.
