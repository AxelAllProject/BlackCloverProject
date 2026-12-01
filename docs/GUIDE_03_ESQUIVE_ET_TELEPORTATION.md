# Guide 03 : esquive des compétences et téléportation

Ce guide décrit l'esquive des compétences par téléportation, sa mise en scène, et la refonte des effets de téléportation et d'impact. **La mécanique, le saut, le vacillement et le HUD sont implémentés** (1er décembre 2026) ; l'image d'impact et les poses Blender restent à faire (section 8). Les chiffres sont des valeurs de départ, toutes réglables dans la configuration. Il complète le [GUIDE_02](GUIDE_02_COMBAT_DYNAMIQUE.md) (combat dynamique) ; l'état du code est décrit dans [ARCHITECTURE.md](ARCHITECTURE.md).

## 1. Pourquoi

Trois constats, faits en regardant les captures en jeu :

- **L'image d'impact plein écran ne marche pas.** Sur un coup décisif, l'écran entier devient un fond blanc puis rouge, avec les combattants en silhouettes noires. Dans un anime dessiné, c'est un effet fort ; sur des modèles cubiques, ce sont des blocs noirs sur un aplat, et le monde disparaît. L'effet coupe la lecture du combat au lieu de la renforcer.
- **La téléportation est lourde.** Un gros anneau blanc à pointes posé au sol et un sillage épais, identiques pour tout le monde à la couleur près. On attendait mieux : dans l'anime, le corps se dissout dans sa magie, laisse un trait fin et réapparaît net.
- **Il manque l'esquive magique**, essentielle à Black Clover. Un mage de haut rang ne pare pas une pluie de flèches de lumière : il la traverse en se téléportant d'une flèche à l'autre. Aujourd'hui, seule la parade parfaite annule un sort, et seulement le premier coup d'une garde.

## 2. Décisions prises

| Sujet | Décision |
|---|---|
| Base de tout le système | **Le grade** (de Civil à Niveau Empereur-Mage), pour le joueur comme pour les PNJ. L'**Agilité**, statistique existante, l'ajuste dans des bornes étroites (section 3.2 bis). |
| Échelle | Chaque coup d'une compétence est esquivé séparément : un Empereur-Mage évite environ **85 % des flèches** d'une pluie de Licht. |
| Écart de grade | On esquive mieux un adversaire moins gradé, moins bien un plus gradé. |
| Anti-abus | Une **réserve d'esquive** qui se vide à chaque esquive et se remplit en **20 s**. |
| Ce qui s'esquive | Les **compétences** : sorts et ultimes. Le corps à corps se pare ou s'évite au dash. |
| Parade parfaite | Elle **garde la riposte** (dégâts ×1,6) avec un pas de côté, mais **ne téléporte plus**. La téléportation devient celle de l'esquive. |
| Image d'impact | Le plein écran est **supprimé**, remplacé par un effet dans le monde. |
| Style | Les téléportations prennent **la matière de la magie** du personnage : fines, colorées, brèves. |

## 3. Les règles

### 3.1 Chance d'esquive selon le grade

La table donne la chance d'esquiver un coup lancé par un adversaire **du même grade**.

| Grade | Chance de base |
|---|---|
| Civil | 0 % |
| Apprenti mage | 10 % |
| Chevalier-mage junior | 20 % |
| Chevalier-mage intermédiaire | 30 % |
| Chevalier-mage supérieur | 40 % |
| Grand chevalier-mage | 50 % |
| Niveau Capitaine | 60 % |
| Mage légendaire | 70 % |
| Niveau Empereur-Mage | 80 % |

**Raisonnement.** Dix points par grade donnent une progression régulière et lisible, du civil qui encaisse tout jusqu'au mage de tout premier plan. La base de l'Empereur-Mage est à 80 % et non 85 % : la cible demandée, 85 % contre la pluie de Licht, s'obtient avec l'écart de grade (Licht est Mage légendaire, un grade en dessous). Un Empereur-Mage contre un autre Empereur-Mage reste à 80 % : entre égaux, rien n'est jamais acquis.

### 3.2 Écart de grade

- **±5 points par grade d'écart** entre celui qui esquive et celui qui attaque, plafonnés à **3 grades** (±15 points).
- Bornes : **0 % au minimum, 90 % au maximum**. Personne n'est jamais intouchable.

| Qui esquive | Contre qui | Calcul | Chance |
|---|---|---|---|
| Empereur-Mage (Julius) | pluie de Licht (Mage légendaire) | 80 + 5 | **85 %** |
| Empereur-Mage | sort d'un autre Empereur-Mage | 80 | **80 %** |
| Mage légendaire (Licht) | sort de Julius (Empereur-Mage) | 70 − 5 | **65 %** |
| Niveau Capitaine | sort d'un junior (3 grades de moins) | 60 + 15 | **75 %** |
| Chevalier-mage junior | sort d'un capitaine (3 grades de plus) | 20 − 15 | **5 %** |
| Apprenti mage | pluie de Licht (6 grades de plus, plafonné à 3) | 10 − 15 | **0 %** |

**Raisonnement.** Le grade seul ne suffit pas : un capitaine qui esquive aussi bien un junior qu'un Empereur-Mage, ce serait faux. L'écart rend la hiérarchie de Black Clover sensible : un jeune chevalier ne peut rien contre la pluie de Licht, un capitaine joue avec les sorts d'un apprenti. Le plafond à 3 grades évite que l'écart écrase tout le reste.

### 3.2 bis L'Agilité

Validée le 1er décembre 2026. Elle compte les points investis, l'entraînement (sprint) et la race ; le bonus de grade en est exclu, la table le compte déjà.

- **+0,2 point de chance** par point d'Agilité, **+10 points** au plus : elle ne dépasse pas l'équivalent d'un grade.
- **+1 % de réserve** par point, **+25 %** au plus. Un civil garde une réserve nulle.
- Les bornes 0 et 90 % s'appliquent après.

Avec `[rpg] manualPoints = false` (défaut), un joueur ne gagne d'Agilité que par l'entraînement, plafonné à 12 points (`trainingCap`) : +2,4 points de chance et +12 % de réserve, hors race.

### 3.3 La réserve d'esquive

Sans limite, 85 % d'esquive deviendrait de l'invulnérabilité face à un tir soutenu. La réserve fixe la quantité de dégâts qu'on peut esquiver **par période de 20 s**.

| Grade | Réserve (dégâts esquivables) |
|---|---|
| Civil | 0 |
| Apprenti mage | 15 |
| Chevalier-mage junior | 25 |
| Chevalier-mage intermédiaire | 35 |
| Chevalier-mage supérieur | 50 |
| Grand chevalier-mage | 65 |
| Niveau Capitaine | 85 |
| Mage légendaire | 110 |
| Niveau Empereur-Mage | 140 |

- **Coût d'une esquive** : les dégâts du coup esquivé, multipliés par l'écart de grade. +15 % par grade si l'attaquant est plus gradé, −10 % par grade s'il l'est moins, avec un multiplicateur minimal de 0,7. Coût minimal : 1.
- **Recharge** : en continu, la réserve pleine en 20 s.
- **Réserve insuffisante** : un coup plus cher que la réserve restante ne s'esquive pas, quelle que soit la chance.
- **Délai de grâce** : pendant 10 ticks, un coup du même attaquant, pas plus fort que le coup esquivé, est évité sans nouveau tirage ni coût, comme l'invulnérabilité d'un coup reçu. Sans cela, un rayon continu retirerait la chance à chaque tick. Les flèches d'un ultime restent tirées une à une.
- **Plafond du Jugement** : une flèche esquivée compte dans `judgmentDamageCap`.

**Exemple chiffré.** Une pluie du Jugement inflige au plus 120 dégâts à une même cible (`judgmentDamageCap`). Julius, Empereur-Mage, en esquive environ 85 %, soit environ 102 dégâts. Comme Licht est un grade en dessous, cela lui coûte 102 × 0,9 ≈ 92 points de réserve sur 140 : il traverse la pluie. Si Licht relançait une seconde pluie dans les 20 s, il resterait à Julius environ 50 points, de quoi esquiver à peine 55 dégâts sur 120 : moins de la moitié.

**Raisonnement.** Une réserve en dégâts plutôt qu'en nombre d'esquives traite justement les petits coups et les gros : cent flèches légères coûtent autant qu'un seul gros sort de même total. Le surcoût contre un adversaire plus gradé prolonge l'écart de grade sans le doubler.

### 3.4 Ce qui s'esquive, et dans quel ordre

- **S'esquive** : tout dégât magique d'un adversaire vivant (sorts, compétences, ultimes), coup par coup.
- **Ne s'esquive pas** : le vieillissement déjà contracté, les potions, la mêlée du moteur (elle se pare, se garde ou s'évite au dash), les coups de monstres vanilla, les chutes et l'environnement.
- **Pas d'esquive** pendant un brise-garde, un étourdissement ou un gel temporel de Julius. Briser la posture ouvre aussi la défense magique.
- **Ordre de résolution** d'un sort reçu :
  1. la parade parfaite, si la fenêtre est ouverte (sauf pour un ultime, qui ne se pare pas) ;
  2. le tirage d'esquive ;
  3. la garde ordinaire, qui atténue ce qui passe ;
  4. les dégâts et la posture.

### 3.5 Qui en profite

Les **mêmes règles pour tous** : joueur contre PNJ, PNJ contre joueur, joueur contre joueur, PNJ contre PNJ. Le grade d'un joueur est celui de son profil RPG (`RpgProfile.rank`), celui d'un PNJ vient de sa définition. En duel, Julius esquive 85 % de la pluie de Licht : c'est un spectacle en soi.

### 3.6 Lisibilité et contre-jeu

- La réserve s'affiche en fine barre sous la barre de posture, pour soi et pour l'adversaire visé.
- Un attaquant peut **vider la réserve** avec de petits sorts rapides, puis placer son vrai sort. C'est voulu : cela donne une raison d'enchaîner.
- Un « ESQUIVE » discret au-dessus de la cible lors d'une esquive d'ultime, pour que le lanceur comprenne pourquoi sa flèche n'a rien fait.

### 3.7 Réglages prévus (`[evasion]`)

Activation ; chance de base par grade (9 valeurs) ; points par grade d'écart ; écart maximal compté ; chance maximale ; réserve par grade (9 valeurs) ; durée de recharge (20 s) ; surcoût et remise par grade d'écart ; intervalle minimal entre deux sauts d'esquive (0,75 s).

## 4. L'animation

### 4.1 Deux niveaux

Une pluie, c'est des dizaines de coups. Téléporter le corps à chaque flèche le ferait sauter dans tous les sens, et forcerait le serveur à replacer le joueur sans arrêt. Il y a donc deux niveaux :

| Niveau | Quand | Ce qu'on voit |
|---|---|---|
| **Vacillement** | La plupart des esquives | Le corps se dissout en 2 ticks dans les éclats de sa magie et se reforme presque au même endroit. Il laisse une image rémanente posée, que la flèche traverse. Le buste s'écarte de la trajectoire (pose d'inclinaison, 4 ticks). |
| **Saut d'esquive** | Au plus une fois toutes les 0,75 s | Vraie téléportation de 1,5 à 3 blocs sur le côté, hors de la ligne d'attaque, sur une place libre et posée. Le corps disparaît, un trait fin relie les deux points avec 3 ou 4 images rémanentes posées le long du trajet, puis il réapparaît accroupi sur une petite onde au sol. |

### 4.2 Le saut d'esquive, tick par tick

| Tick | Ce qui se passe |
|---|---|
| 0 | Le coup est esquivé. Le corps s'illumine de la couleur de sa magie et commence à se dissoudre ; des fragments partent des membres. |
| 1 | Le corps a disparu. Le trait fin apparaît du départ vers l'arrivée ; les images rémanentes sont posées le long du trajet. |
| 2 | Réapparition à l'arrivée, en pose de réception accroupie. Onde au sol, éclat bref de la magie. |
| 3 à 8 | Le trait et les images s'éteignent ; la pose de réception revient en garde. |

Le vacillement est la version courte : dissolution aux ticks 0 et 1, reformation au tick 2 au même endroit, image rémanente qui s'éteint en 4 ticks.

### 4.3 La matière de chaque magie

| Magie | Dissolution | Trait | Arrivée | Son |
|---|---|---|---|---|
| Lumière (Licht, Patry) | Grains de lumière et plumes | Fil doré, éclair blanc au départ | Éclat doré bref | Cloche claire |
| Ténèbres (Yami) | Volutes de fumée noire | Déchirure sombre, liseré violet | Fumée qui retombe au sol | Note grave |
| Temps (Julius) | Images figées en ambre | Fil ambre | Cadran d'horloge qui se referme | Tic d'horloge |
| Épée | Éclats d'acier | Fil acier | Gerbe d'étincelles | Tintement de lame |
| Sans magie | Bourrasque de vent | Fil blanc | Poussière soulevée | Souffle |

### 4.4 Règles visuelles

- **Fin, coloré, bref** : rien ne dure plus de 0,4 s. On ne voit plus un gros anneau blanc posé au sol.
- **En volume et fixe dans le monde**, jamais une image plaquée à l'écran.
- **Lisible de loin** : c'est surtout l'adversaire qui doit voir l'esquive. Celui qui esquive, caméra derrière lui, voit surtout la dissolution et l'arrivée.
- **Rien de plein écran.**

### 4.5 Comment le produire

| Élément | Outil | Détail |
|---|---|---|
| Poses du corps | **Blender** | Trois clips courts sur notre rig : inclinaison (4 ticks), disparition (2 ticks), réception accroupie (6 ticks). Références : extraits `references/combat/extraits/4_aerien_vitesse/11_yami_esquive_trainee`, `3_poings/07_julius_esquive`, plus des vidéos réelles à fournir (inclinaison de boxe, réception roulée ou accroupie). Même chaîne d'export que les autres clips, dans trois nouveaux créneaux d'animation placés après le brise-garde. |
| Volumes d'effet | **Blender**, par script | Fil fin, onde au sol, éclats d'acier, cadran d'horloge. Même format que les maillages du Jugement, dans `cinematic/`, script dans `tools/cinematic/`. |
| Petites pièces | **Blockbench** (MCP) | Plumes, volutes de fumée : formes plus faciles à retoucher à la main. |
| Dissolution | Code client | Le modèle passe en lumière additive pendant qu'il s'efface ; de petits fragments en volume partent des os du modèle. |
| Images rémanentes | Code client | Elles gardent déjà la pose des membres : il suffit de les placer le long du trajet, avec un fondu. |
| Sons | Synthèse (comme le Jugement) ou enregistrements | Un souffle commun et une note par magie. |
| HUD | Code client | Barre de réserve sous la barre de posture. |

Côté serveur, rien de nouveau n'est nécessaire pour l'animation elle-même : un paquet de téléportation enrichi (niveau, magie, départ, arrivée) suffit, et chaque client dessine.

## 5. L'image d'impact, remplacée

Le plein écran disparaît. Sur un coup décisif (coup final, riposte, brise-garde) :

- un **éclat lumineux en volume** au point d'impact, qui grossit puis s'éteint en 3 ticks ;
- une **onde fine** qui court au sol sur 2 ou 3 blocs ;
- la **pause d'impact**, la **secousse** et le zoom bref, qui existent déjà ;
- un **léger contraste** de l'image pendant 0,15 s (environ 25 %), sans rien remplacer.

L'effet se lit dans le monde, chez tous les témoins, sans masquer le combat.

## 6. La parade parfaite

Elle garde tout ce qui marche : annulation du coup, étourdissement de l'attaquant au corps à corps, posture qui monte chez lui, riposte (dégâts ×1,6) et série de parades qui facilite la suivante. Elle ne téléporte plus : le pareur fait un pas de côté. Le réglage `parryCounterTeleport` passe à `false` par défaut ; le code reste disponible.

## 7. Mise en œuvre technique prévue

| Fichier | Changement |
|---|---|
| `combat/CombatEvasion.java` (nouveau) | Chance, écart de grade, réserve, recharge ; tirage sur `LivingAttackEvent`, après la parade ; choix entre vacillement et saut ; recherche d'une place libre hors de la ligne d'attaque. |
| `combat/CombatEngine.java` | Ordre parade, esquive, garde ; parade sans téléportation par défaut. |
| `combat/FlashStep.java`, `network/FlashStepPacket.java` | Niveau (vacillement ou saut) et magie dans le paquet. |
| `client/FlashStepFx.java` | Refonte : dissolution, trait fin, images rémanentes le long du trajet, onde au sol, matière par magie. |
| `tools/cinematic/build_flashstep_assets.py` | Nouveaux volumes fins : fil, onde, éclats, cadran. Remplace le gros anneau à pointes. |
| `client/ImpactFrame.java`, `shaders/core/impact_frame.*` | Remplacés par l'éclat dans le monde et le léger contraste. |
| `combat/CombatAction.java`, `client/render/CombatAnimations.java` | Trois créneaux d'animation d'esquive. |
| `network/PosturePacket.java`, `client/ClientPosture.java` | Réserve d'esquive dans le paquet et au HUD. |
| `config/BCConfig.java` | Section `[evasion]`. |
| `network/BCNetwork.java` | Protocole 14. |

**GameTests à écrire**
- **Statistique** : sur 200 sorts légers, un Empereur-Mage esquive environ 85 % de ceux d'un Mage légendaire, à quelques points près.
- **Bornes** : un Civil n'esquive jamais ; un Apprenti n'esquive pas un sort de Licht ; personne ne dépasse 90 %.
- **Réserve** : elle se vide, l'esquive s'arrête, elle remonte en 20 s.
- **Ordre et exclusions** : la parade passe avant l'esquive ; un ultime s'esquive mais ne se pare pas ; aucune esquive pendant un brise-garde.
- **PNJ** : un PNJ esquive avec les mêmes règles.

**Vérification en jeu** : harnais temporaire (GUIDE_01, section 8). Licht lance sa pluie sur Julius ; on compte les flèches esquivées dans le journal et on filme vacillements et sauts. On refait le plan d'un coup décisif pour juger le nouvel éclat.

## 8. Ce qu'il reste à faire, dans l'ordre

**0. État de la branche `combat-dynamisme`** (poussée jusqu'à `8046bc8`, socle et dynamisme). Le lot suivant est **fait mais pas commité** : posture et brise-garde, parades enchaînées, parade et garde des sorts, barres de posture au HUD, téléportations en volumes Blender (`flash_streak`, `flash_burst`), lots dédiés pour les tests de combo. 69 GameTests passent. **À commiter en premier.**

**1. Implémenter ce guide**, par étapes vérifiables :
1. **Fait.** Mécanique d'esquive (chance, écart, réserve, Agilité) et ses GameTests.
2. **Fait, à juger en jeu.** Vacillement et saut d'esquive. Face à un lanceur à plus de 5 blocs, le saut gagne aussi du terrain. Les cinq magies ont leur couleur, leurs particules et leur note ; les volumes propres (cadran, plumes) restent à modéliser.
3. Remplacement de l'image d'impact **(à faire)** ; parade sans téléportation **(fait : `parryCounterTeleport` vaut `false` par défaut, une configuration existante garde sa valeur)**.
4. Volumes propres aux styles ténèbres, temps et épée.
5. Poses d'esquive dans Blender, dès que des références réelles sont disponibles.

**2. Suite du GUIDE_02**
- Rig articulé et clips au katana (étape 2). Il faudra choisir entre l'armature Epic Fight et un modèle GeckoLib articulé, et il manque des vidéos : dégainé et rengainé d'iaido, une parade de kenjutsu ou d'AMHE.
- Poings (étape 3), variantes magiques (étape 5).
- Phase 2, l'IA commune : elle s'appuiera directement sur la posture et sur l'esquive (savoir quand vider la réserve adverse, quand garder sa réserve pour un ultime).
- Réunir `combat-dynamisme` et le lot Maestro de Yami, puis ouvrir les pull requests vers `main`.

**3. Petits restes**
- Clip propre au brise-garde : il reprend aujourd'hui la pose d'encaissement.
- Valeurs de posture à juger en jouant.
- L'ombre d'un corps masqué reste visible pendant une téléportation.
- Test instable connu : `juliusengagesanenemypatrol`.

## 9. Prompt modèle

```text
Lis docs/GUIDE_03_ESQUIVE_ET_TELEPORTATION.md, puis docs/ARCHITECTURE.md (section combat).
Commite d'abord le lot en attente sur combat-dynamisme (section 8, point 0) si ce n'est pas fait.
Réalise l'étape <N> de la section 8, point 1 : <intitulé>.

Décisions déjà prises (section 2) : tout repose sur le grade ; chance de base par grade
(0 à 80 %), ±5 points par grade d'écart plafonnés à 3, bornes 0 et 90 % ; réserve en dégâts
esquivables par 20 s selon le grade ; seules les compétences s'esquivent, ultimes compris ;
parade sans téléportation ; image d'impact plein écran supprimée ; style par magie.

Vérifie par GameTests (section 7) et en jeu avec un harnais temporaire : Licht lance sa pluie
sur Julius, compte des flèches esquivées dans le journal, planche des vacillements et des sauts.
Mets à jour ARCHITECTURE, TESTING et ce guide. Pas de commit sans demande.
```
