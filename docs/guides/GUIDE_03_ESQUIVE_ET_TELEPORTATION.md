# Guide 03 : esquive des compétences et téléportation

Ce guide décrit l'esquive des compétences par téléportation, sa mise en scène, et la refonte des effets de téléportation et d'impact. **La mécanique, le saut, le vacillement et le HUD sont implémentés** (1er décembre 2026) ; l'effet de vitesse commun et l'éclat d'impact le sont depuis le 2 décembre. Les poses Blender restent à faire (section 8). Les chiffres sont des valeurs de départ, toutes réglables dans la configuration. Il complète le [GUIDE_02](GUIDE_02_COMBAT_DYNAMIQUE.md) (combat dynamique) ; l'état du code est décrit dans [ARCHITECTURE.md](../technique/ARCHITECTURE.md).

## 1. Pourquoi

Trois constats, faits en regardant les captures en jeu :

- **L'image d'impact plein écran ne marche pas.** Sur un coup décisif, l'écran entier devient un fond blanc puis rouge, avec les combattants en silhouettes noires. Dans un anime dessiné, c'est un effet fort ; sur des modèles cubiques, ce sont des blocs noirs sur un aplat, et le monde disparaît. L'effet coupe la lecture du combat au lieu de la renforcer.
- **La téléportation est lourde.** Un gros anneau blanc à pointes posé au sol et un sillage épais, identiques pour tout le monde à la couleur près. On attendait mieux : dans l'anime, le corps se dissout dans sa magie, laisse un trait fin et réapparaît net.
- **Il manque l'esquive magique**, essentielle à Black Clover. Un mage de haut rang ne pare pas une pluie de flèches de lumière : il la traverse en se téléportant d'une flèche à l'autre. Aujourd'hui, seule la parade parfaite annule un sort, et seulement le premier coup d'une garde.

## 2. Décisions prises

| Sujet | Décision |
|---|---|
| Base de tout le système | **Le grade**, lu par sa puissance (de 0 pour un Civil à 8 pour l'Empereur-Mage, 9 pour un Démon suprême), pour le joueur comme pour les PNJ. L'**Agilité**, statistique existante, l'ajuste dans des bornes étroites (section 3.2 bis). |
| Échelle | Chaque coup d'une compétence est esquivé séparément : un Empereur-Mage évite environ **82,5 % des flèches** d'une pluie de Licht (85 % avant l'échelle de puissance du 7 décembre 2026). |
| Écart de grade | On esquive mieux un adversaire moins gradé, moins bien un plus gradé. |
| Anti-abus | Une **réserve d'esquive** qui se vide à chaque esquive et se remplit en **20 s**. |
| Ce qui s'esquive | Les **compétences** : sorts et ultimes. Le corps à corps se pare ou s'évite au dash. |
| Parade parfaite | Elle **garde la riposte** (dégâts ×1,6) avec un pas de côté, mais **ne téléporte plus**. La téléportation devient celle de l'esquive. |
| Image d'impact | Le plein écran est **supprimé**, remplacé par un éclat en volume au point de contact (fait le 2 décembre). |
| Style | **Un seul effet de vitesse pour tous** (décision du 2 décembre) : des traits fins, une image rémanente, un peu de poussière. Un style par magie viendra plus tard. |

## 3. Les règles

### 3.1 Chance d'esquive selon le grade

La table donne la chance d'esquiver un coup lancé par un adversaire **du même grade**.

Depuis le 7 décembre 2026, la table se lit par **palier de puissance** du grade ([RPG.md, « Rangs et puissance »](../gameplay/RPG.md#rangs-et-puissance)). Une puissance fractionnaire est interpolée entre deux paliers.

| Puissance | Grades | Chance de base |
|---:|---|---|
| 0 | Civil | 0 % |
| 1 | Apprenti mage | 10 % |
| 2 | Chevalier-mage junior | 20 % |
| 3 | Chevalier-mage intermédiaire, Démon inférieur | 30 % |
| 4 | Chevalier-mage supérieur | 40 % |
| 5 | Grand chevalier-mage, Démon de rang moyen | 50 % |
| 6 | Vice-capitaine | 60 % |
| 7 | Niveau Capitaine, Démon de haut rang | 70 % |
| 7,5 | Mage légendaire | 75 % (interpolée) |
| 8 | Niveau Empereur-Mage | 80 % |
| 9 | Démon suprême | 85 % |

**Raisonnement.** Dix points par grade donnent une progression régulière et lisible, du civil qui encaisse tout jusqu'au mage de tout premier plan. La base de l'Empereur-Mage est à 80 % : contre la pluie de Licht, l'écart de grade ajoute 2,5 points depuis que le Mage légendaire est à la puissance 7,5 (85 % avant le 7 décembre 2026, quand Licht était un grade entier en dessous). Un Empereur-Mage contre un autre Empereur-Mage reste à 80 % : entre égaux, rien n'est jamais acquis.

### 3.2 Écart de grade

- **±5 points par palier de puissance d'écart** entre celui qui esquive et celui qui attaque, plafonnés à **3 paliers** (±15 points). Un demi-palier vaut 2,5 points.
- Bornes : **0 % au minimum, 90 % au maximum**. Personne n'est jamais intouchable.

| Qui esquive | Contre qui | Calcul | Chance |
|---|---|---|---|
| Empereur-Mage (Julius) | pluie de Licht (Mage légendaire) | 80 + 2,5 | **82,5 %** |
| Empereur-Mage | sort d'un autre Empereur-Mage | 80 | **80 %** |
| Mage légendaire (Licht) | sort de Julius (Empereur-Mage) | 75 − 2,5 | **72,5 %** |
| Niveau Capitaine | sort d'un junior (5 paliers de moins, plafonné à 3) | 70 + 15 | **85 %** |
| Chevalier-mage junior | sort d'un capitaine (plafonné à 3 paliers) | 20 − 15 | **5 %** |
| Apprenti mage | pluie de Licht (6,5 paliers de plus, plafonné à 3) | 10 − 15 | **0 %** |
| Empereur-Mage | sort d'un Démon suprême | 80 − 5 | **75 %** |

**Raisonnement.** Le grade seul ne suffit pas : un capitaine qui esquive aussi bien un junior qu'un Empereur-Mage, ce serait faux. L'écart rend la hiérarchie de Black Clover sensible : un jeune chevalier ne peut rien contre la pluie de Licht, un capitaine joue avec les sorts d'un apprenti. Le plafond à 3 grades évite que l'écart écrase tout le reste.

### 3.2 bis L'Agilité

Validée le 1er décembre 2026. Elle compte les points investis, l'entraînement (sprint) et la race ; le bonus de grade en est exclu, la table le compte déjà.

- **+0,2 point de chance** par point d'Agilité, **+10 points** au plus : elle ne dépasse pas l'équivalent d'un grade.
- **+1 % de réserve** par point, **+25 %** au plus. Un civil garde une réserve nulle.
- Les bornes 0 et 90 % s'appliquent après.

Avec `[rpg] manualPoints = false` (défaut), un joueur ne gagne d'Agilité que par l'entraînement, plafonné à 12 points (`trainingCap`) : +2,4 points de chance et +12 % de réserve, hors race.

### 3.3 La réserve d'esquive

Sans limite, 85 % d'esquive deviendrait de l'invulnérabilité face à un tir soutenu. La réserve fixe la quantité de dégâts qu'on peut esquiver **par période de 20 s**.

| Puissance | Grades | Réserve (dégâts esquivables) |
|---:|---|---|
| 0 | Civil | 0 |
| 1 | Apprenti mage | 15 |
| 2 | Chevalier-mage junior | 25 |
| 3 | Chevalier-mage intermédiaire, Démon inférieur | 35 |
| 4 | Chevalier-mage supérieur | 50 |
| 5 | Grand chevalier-mage, Démon de rang moyen | 65 |
| 6 | Vice-capitaine | 85 |
| 7 | Niveau Capitaine, Démon de haut rang | 110 |
| 7,5 | Mage légendaire | 125 |
| 8 | Niveau Empereur-Mage | 140 |
| 9 | Démon suprême | 175 |

- **Coût d'une esquive** : les dégâts du coup esquivé, multipliés par l'écart de grade. +15 % par palier de puissance si l'attaquant est plus gradé, −10 % par palier s'il l'est moins, avec un multiplicateur minimal de 0,7. Coût minimal : 1.
- **Recharge** : en continu, la réserve pleine en 20 s.
- **Réserve insuffisante** : un coup plus cher que la réserve restante ne s'esquive pas, quelle que soit la chance.
- **Délai de grâce** : pendant 10 ticks, un coup du même attaquant, pas plus fort que le coup esquivé, est évité sans nouveau tirage ni coût, comme l'invulnérabilité d'un coup reçu. Sans cela, un rayon continu retirerait la chance à chaque tick. Les flèches d'un ultime restent tirées une à une.
- **Plafond du Jugement** : une flèche esquivée compte dans `judgmentDamageCap`.

**Exemple chiffré.** Une pluie du Jugement inflige au plus 120 dégâts à une même cible (`judgmentDamageCap`). Julius, Empereur-Mage, en esquive environ 85 %, soit environ 102 dégâts. Comme Licht est un grade en dessous, cela lui coûte 102 × 0,9 ≈ 92 points de réserve sur 140 : il traverse la pluie. Si Licht relançait une seconde pluie dans les 20 s, il resterait à Julius environ 50 points, de quoi esquiver à peine 55 dégâts sur 120 : moins de la moitié.

**Raisonnement.** Une réserve en dégâts plutôt qu'en nombre d'esquives traite justement les petits coups et les gros : cent flèches légères coûtent autant qu'un seul gros sort de même total. Le surcoût contre un adversaire plus gradé prolonge l'écart de grade sans le doubler.

### 3.4 Ce qui s'esquive, et dans quel ordre

- **Uniquement en garde d'esquive** (`C` maintenu, [GUIDE_04](GUIDE_04_COMMANDES_DE_COMBAT.md)) : hors garde, rien ne s'esquive.
- **S'esquive** : tout dégât magique d'un joueur ou d'un PNJ du RPG (sorts, compétences, ultimes) et, depuis le GUIDE_04, leur mêlée, coup par coup.
- **Ne s'esquive pas** : le vieillissement déjà contracté, les potions, les coups de monstres vanilla, les chutes et l'environnement.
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

Activation ; chance de base par palier de puissance (10 valeurs, interpolées) ; points par grade d'écart ; écart maximal compté ; chance maximale ; réserve par palier de puissance (10 valeurs, interpolées) ; durée de recharge (20 s) ; surcoût et remise par grade d'écart ; intervalle minimal entre deux sauts d'esquive (0,75 s).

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
| 0 | Le coup est esquivé. Une image rémanente reste à la place du corps, un peu de poussière se soulève. |
| 1 | Le corps a disparu. Les traits de vitesse filent du départ vers l'arrivée. |
| 2 | Réapparition à l'arrivée (pose de réception accroupie quand le clip existera), bouffée de poussière aux pieds. |
| 3 à 6 | Les traits se résorbent et l'image rémanente s'efface. |

Le vacillement est la version courte : dissolution aux ticks 0 et 1, reformation au tick 2 au même endroit, image rémanente qui s'éteint en 4 ticks.

**Renforcement du 8 décembre 2026** (retour de l'utilisateur : entre deux PNJ, on ne voyait pas assez les téléportations). L'effet reste commun à tous, mais plus lisible de loin (`FlashStepFx`) :
- traits de vitesse 2,6 fois plus larges, visibles 14 ticks ;
- traîne lumineuse (particules `END_ROD`) sur tout le trajet, qui reste environ une seconde ;
- éclair blanc et gerbe d'étincelles au départ, éclair et onde de poussière à l'arrivée ;
- image rémanente de 12 ticks à 80 % d'opacité, poussière doublée.

### 4.3 Un effet commun à tous

**Décision du 2 décembre 2026 : une seule téléportation pour tout le monde.** Il y aura beaucoup de personnages ; modéliser une matière par magie (plumes, fumée, cadran…) coûterait cher pour peu de gain tant que le jeu n'est pas plus avancé. Toutes les téléportations (saut d'esquive, vacillement, contre-téléportation, dash instantané) partagent donc le même petit effet de vitesse :

- un faisceau de **traits de vitesse** fins, blanc à peine bleuté, qui file du départ à l'arrivée en un tick et demi puis se résorbe, 0,3 s en tout (`cinematic/speed_lines.json`) ;
- une **image rémanente** du corps à l'endroit quitté (esquive et vacillement ; le dash a déjà les siennes) ;
- une petite **bouffée de poussière** aux pieds, au départ et à l'arrivée ;
- un **souffle** bref, le même pour tous.

Un effet propre à chaque magie (tableau ci-dessous, gardé comme piste) pourra venir quand l'application sera plus finalisée.

| Magie | Dissolution | Trait | Arrivée | Son |
|---|---|---|---|---|
| Lumière (Licht, Patry) | Grains de lumière et plumes | Fil doré | Éclat doré bref | Cloche claire |
| Ténèbres (Yami) | Volutes de fumée noire | Déchirure sombre, liseré violet | Fumée qui retombe | Note grave |
| Temps (Julius) | Images figées en ambre | Fil ambre | Cadran qui se referme | Tic d'horloge |
| Épée | Éclats d'acier | Fil acier | Gerbe d'étincelles | Tintement de lame |

### 4.4 Règles visuelles

- **Fin, bref** : rien ne dure plus de 0,4 s. On ne voit plus un gros anneau blanc posé au sol.
- **En volume et fixe dans le monde**, jamais une image plaquée à l'écran.
- **Lisible de loin** : c'est surtout l'adversaire qui doit voir l'esquive. Celui qui esquive, caméra derrière lui, voit surtout la dissolution et l'arrivée.
- **Rien de plein écran.**

### 4.5 Comment le produire

| Élément | Outil | Détail |
|---|---|---|
| Poses du corps | **Blender** | Trois clips courts sur notre rig : inclinaison (4 ticks), disparition (2 ticks), réception accroupie (6 ticks). Références : extraits `references/combat/extraits/4_aerien_vitesse/11_yami_esquive_trainee`, `3_poings/07_julius_esquive`, plus des vidéos réelles à fournir (inclinaison de boxe, réception roulée ou accroupie). Même chaîne d'export que les autres clips, dans trois nouveaux créneaux d'animation placés après le brise-garde. |
| Volumes d'effet | **Blender**, par script | **Fait** : traits de vitesse, éclat et onde d'impact, par `tools/cinematic/build_combat_fx.py` (source `blockbench/blender/combat_fx.blend`), même format que les maillages du Jugement, dans `cinematic/`. |
| Images rémanentes | Code client | **Fait** : `DashAfterimages.post` pose une image du corps, avec la pose de ses membres, qui s'efface en 5 ticks. |
| Sons | Sons vanilla | **Fait** : un souffle commun. |
| HUD | Code client | Barre de réserve sous la barre de posture. |

Côté serveur, rien de nouveau n'est nécessaire pour l'animation elle-même : le paquet de téléportation porte le type (dash, saut, vacillement), le départ et l'arrivée, et chaque client dessine.

## 5. L'image d'impact, remplacée

**Fait le 2 décembre 2026.** Le plein écran (`ImpactFrame` et son shader) est supprimé. Sur un coup décisif (coup final, riposte, brise-garde), `client/ImpactBurstFx` joue :

- un **éclat en volume** au point de contact : 22 éclats fins qui jaillissent surtout dans le sens du coup, un cœur lumineux et un anneau de choc discret autour de l'axe du coup. Il s'ouvre sur le premier tiers puis s'éteint, en `impactFrameTicks` + 2 ticks (6 par défaut) ;
- une **onde fine** au sol qui s'élargit jusqu'à 2,6 blocs, moitié plus lente, si le coup porte à moins de 3 blocs du sol ;
- une teinte chaude pour les poings, acier pour l'épée ;
- la **pause d'impact**, la **secousse** et le zoom bref, qui existaient déjà.

Le léger contraste de l'image prévu au départ n'a pas été fait : l'éclat se lit seul. Les volumes sont modélisés dans Blender (`impact_burst.json`, `impact_wave.json`). L'effet se lit dans le monde, chez tous les témoins à moins de 48 blocs, sans masquer le combat. Les clés `[effects] impactFrames` et `impactFrameTicks` gardent leur nom et pilotent l'éclat.

## 6. La parade parfaite

Elle garde tout ce qui marche : annulation du coup, étourdissement de l'attaquant au corps à corps, posture qui monte chez lui, riposte (dégâts ×1,6) et série de parades qui facilite la suivante. Elle ne téléporte plus : le pareur fait un pas de côté. Le réglage `parryCounterTeleport` passe à `false` par défaut ; le code reste disponible.

**Révisé le 7 décembre 2026 (GUIDE_04, section 3.2)** : la parade redevient une téléportation, sans clip, et dépend du rang (chance d'esquive plus 15 points, coût en réserve). `parryCounterTeleport` repasse à `true` par défaut.

## 7. Mise en œuvre technique

| Fichier | Changement |
|---|---|
| `combat/CombatEvasion.java` (nouveau) | Chance, écart de grade, réserve, recharge ; tirage sur `LivingAttackEvent`, après la parade ; choix entre vacillement et saut ; recherche d'une place libre hors de la ligne d'attaque. |
| `combat/CombatEngine.java` | Ordre parade, esquive, garde ; parade sans téléportation par défaut. |
| `combat/FlashStep.java`, `network/FlashStepPacket.java` | Type de déplacement (dash, saut, vacillement) dans le paquet ; plus de magie. |
| `client/FlashStepFx.java` | Effet de vitesse commun : traits, image rémanente, poussière. |
| `client/VolumeMesh.java` | Chargement et rendu additif communs des maillages d'effet. |
| `tools/cinematic/build_combat_fx.py` | Traits de vitesse, éclat et onde d'impact. Remplace `build_flashstep_assets.py` et son gros anneau à pointes. |
| `client/ImpactBurstFx.java` | Remplace `ImpactFrame` et `shaders/core/impact_frame.*`, supprimés. |
| `combat/CombatAction.java`, `client/render/CombatAnimations.java` | Trois créneaux d'animation d'esquive. |
| `network/PosturePacket.java`, `client/ClientPosture.java` | Réserve d'esquive dans le paquet et au HUD. |
| `config/BCConfig.java` | Section `[evasion]`. |
| `network/BCNetwork.java` | Protocole 14 (réserve d'esquive), puis 15 (paquet de téléportation sans magie). |

**GameTests à écrire**
- **Statistique** : sur 200 sorts légers, un Empereur-Mage esquive environ 82,5 % de ceux d'un Mage légendaire (85 % avant l'échelle de puissance), à quelques points près.
- **Bornes** : un Civil n'esquive jamais ; un Apprenti n'esquive pas un sort de Licht ; personne ne dépasse 90 %.
- **Réserve** : elle se vide, l'esquive s'arrête, elle remonte en 20 s.
- **Ordre et exclusions** : la parade passe avant l'esquive ; un ultime s'esquive mais ne se pare pas ; aucune esquive pendant un brise-garde.
- **PNJ** : un PNJ esquive avec les mêmes règles.

**Vérification en jeu** : harnais temporaire (GUIDE_01, section 8). Licht lance sa pluie sur Julius ; on compte les flèches esquivées dans le journal et on filme vacillements et sauts. On refait le plan d'un coup décisif pour juger le nouvel éclat.

## 8. Ce qu'il reste à faire, dans l'ordre

**0. État de la branche `combat-dynamisme`** : socle, dynamisme, posture et esquive sont commités et poussés ; l'effet de vitesse commun et l'éclat d'impact suivent (2 décembre).

**1. Implémenter ce guide**, par étapes vérifiables :
1. **Fait.** Mécanique d'esquive (chance, écart, réserve, Agilité) et ses GameTests.
2. **Fait, filmé avec un harnais.** Vacillement et saut d'esquive. Face à un lanceur à plus de 5 blocs, le saut gagne aussi du terrain. Un seul effet de vitesse pour tous (section 4.3).
3. **Fait.** Éclat d'impact en volume à la place du plein écran (section 5) ; parade sans téléportation (`parryCounterTeleport` vaut `false` par défaut, une configuration existante garde sa valeur).
4. **Plus tard, quand l'application sera plus finalisée.** Effets de téléportation propres à chaque magie.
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
Lis docs/guides/GUIDE_03_ESQUIVE_ET_TELEPORTATION.md, puis docs/technique/ARCHITECTURE.md (section combat).
Commite d'abord le lot en attente sur combat-dynamisme (section 8, point 0) si ce n'est pas fait.
Réalise l'étape <N> de la section 8, point 1 : <intitulé>.

Décisions déjà prises (section 2) : tout repose sur le grade ; chance de base par grade
(0 à 80 %), ±5 points par grade d'écart plafonnés à 3, bornes 0 et 90 % ; réserve en dégâts
esquivables par 20 s selon le grade ; seules les compétences s'esquivent, ultimes compris ;
parade sans téléportation ; image d'impact plein écran supprimée ; effet de vitesse commun à tous.

Vérifie par GameTests (section 7) et en jeu avec un harnais temporaire : Licht lance sa pluie
sur Julius, compte des flèches esquivées dans le journal, planche des vacillements et des sauts.
Mets à jour ARCHITECTURE, TESTING et ce guide. Pas de commit sans demande.
```
