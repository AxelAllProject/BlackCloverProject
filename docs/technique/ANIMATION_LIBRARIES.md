# Bibliothèques d'animations externes

Étude de réutilisation des animations existantes pour le combat physique, et prototype
de la chaîne de déclenchement. Complète `docs/technique/ANIMATION_ANALYSIS.md`, qui compare les poses
elles‑mêmes.

## 1. Licences vérifiées

Relevé du 30 novembre 2025. Les licences de code et d'assets diffèrent souvent dans un
même mod : la colonne qui compte ici est celle des assets.

| Bibliothèque | Code | Assets (animations) | Réutilisation |
|---|---|---|---|
| Epic Fight 20.14.17 (notre dépendance) | GPL‑3.0‑or‑later | **Tous droits réservés** | ❌ `LICENSE-ASSETS` du JAR : « No part of these assets may be copied, modified, distributed, or used in any manner without the prior written permission ». Le changement date de la 20.14.3. Le moteur d'animation reste utilisable par API, ce que nous faisons déjà. |
| Weapons of Miracles | Tous droits réservés | Tous droits réservés | ❌ |
| Battle Arts (`Forixaim/Epic-Fight-Battle-Styles`) | MIT | **CC‑BY‑SA** pour les assets de l'auteur ; assets communautaires = licence de l'auteur d'origine | ✅ sous conditions. 218 clips jouables au format Epic Fight, **sur la même armature `Armatures.BIPED` que nos dashs** : aucun reciblage nécessaire. Exige attribution, partage à l'identique des clips dérivés, et un tri fichier par fichier pour les apports communautaires. |
| Battle Arts API | MIT | — | ✅ (code) |
| Epic Fight – Sword Soaring | LGPL‑2.1‑or‑later (Modrinth) / non déclaré sur GitHub | aucun clip dans le dépôt | ⚠️ rien d'exploitable côté animations |
| Epic Fight – Nightfall | non déclaré → tous droits réservés | idem | ❌ |
| Epic Fight – Avalon | absent de Modrinth, CurseForge sans licence déclarée | idem | ❌ |
| Epic Fight – Give Me More Animations | non déclaré ; dépend d'un pack tiers (*Animations by asanginxst*) dont la licence n'est pas publiée | idem | ❌ |
| Better Combat | **GPL‑3.0** dans le dépôt `1.20.1` / « tous droits réservés » sur Modrinth | 25 clips Player Animator + **31 sources `.blend`** | ⚠️ contradiction à lever avec l'auteur. En lecture GPL, l'intégration imposerait le copyleft à un mod publié « All Rights Reserved ». Sa méthode de production (phases d'anticipation / contact / sortie, export Blender) est documentée publiquement et libre à imiter. |
| playerAnimator (kosmx) | MIT | bibliothèque | ✅ déjà dépendance |
| bendy-lib (kosmx) | MIT | bibliothèque | ✅ dépendance depuis le 2 décembre 2026 (coudes et genoux du modèle vanilla) |
| bendy‑lib, GeckoLib, AzureLib | MIT | bibliothèques | ✅ |
| Not Enough Animations | tr7zw Protective License | procédural, aucun clip | ❌ redistribution restreinte |
| Emotecraft | GPL‑3.0 | packs d'émotes par auteur | ⚠️ hors combat |
| Mixamo | — | conditions Adobe | ⚠️ usage dans un projet autorisé, y compris commercial ; **rediffusion des fichiers d'origine interdite**. Le cas des mods et des animations dérivées n'est pas traité explicitement. Vérifier les conditions en vigueur avant publication. |

Conséquence : **aucune animation d'Epic Fight, de Weapons of Miracles, de Nightfall,
d'Avalon ou de Give Me More Animations ne peut être copiée, convertie ni redistribuée.**
La formulation d'Epic Fight (« used in any manner ») couvre aussi, à la lettre, la lecture
d'un de leurs clips depuis notre moteur ; cette voie demanderait un accord écrit de l'équipe
Epic Fight.

Point ouvert, antérieur à cette étude : `build.gradle` compile déjà contre Epic Fight
(GPL‑3.0). Lier un mod publié « All Rights Reserved » à du code GPL est une question
juridique à trancher indépendamment des assets.

## 2. Ce qui est techniquement exploitable

Deux mécanismes existent, et ils n'ont pas les mêmes contraintes.

**Liaison à l'exécution, sans redistribution.** `AnimationManager.byKey(ResourceLocation)`
résout n'importe quelle animation enregistrée dans la partie, y compris celles d'un autre
mod, et `LivingEntityPatch.playAnimationSynchronized` la joue. Rien n'est copié dans notre
JAR. C'est la voie qui préserverait la propriété des auteurs — mais elle reste soumise à
leur licence d'usage, et Epic Fight ne l'accorde pas.

**Reprise de clips sous licence compatible.** Les clips Battle Arts sont déjà au format
Epic Fight sur `Armatures.BIPED`, donc directement enregistrables par le même chemin que
nos dashs, sans conversion. Coût : attribution, partage à l'identique des fichiers dérivés,
et tri des apports communautaires. C'est la seule source tierce immédiatement exploitable.

**Production propre.** Mixamo ou une captation donnent la matière ; le reciblage Blender la
met sur nos armatures. C'est la voie sans dépendance juridique à un mod, et celle qui permet
de réserver le travail manuel aux sorts Black Clover.

Dans les trois cas, aucune mécanique de combat, d'endurance ou de progression d'un autre mod
n'entre dans le moteur : seul le lecteur d'animation est sollicité.

## 3. Les deux squelettes

| Chemin | Squelette | Lecteur | Cibles |
|---|---|---|---|
| Epic Fight | `Armatures.BIPED`, 20 articulations, aides de flexion | `StaticAnimation` + `playAnimationSynchronized` | joueurs |
| Bedrock | os du modèle vanilla : `root`, `body`, `head`, `arm_*`, `leg_*`, `weapon` | `client/render/CombatAnimations` | joueurs sans Epic Fight, PNJ GeckoLib |

Le reciblage entre les deux est automatisé : `tools/anim/retarget_ef_to_bedrock.py` résout
la chaîne Epic Fight en espace objet et écrit les rotations dans la convention Bedrock,
avec la même conversion que `tools/export_blender_fists.py` et `export_blender_sword.py`,
poignet compris. Nos PNJ GeckoLib n'ont pas de patch Epic Fight : ils passent par ce chemin.

## 4. Prototype

Additif et vérifiable. Le moteur de combat n'est pas modifié : les temps, les dégâts, les
recharges et l'autorité serveur restent inchangés.

**Registre et déclenchement**
- `src/main/resources/assets/blackclover/anim/bindings.json` : table `slot -> clip`, où un
  slot est nommé comme le moteur le nomme déjà (`CombatAction.animation`), par exemple
  `fists.guard` ou `sword.launched`.
- `anim/EpicFightAnimationRegistry` : seul abonné à `AnimationRegistryEvent`. Epic Fight
  n'accepte qu'un `AnimationBuilder` par espace de noms, donc le registre ouvre celui de
  `blackclover` une fois et le passe à la bibliothèque puis aux dashs, dans cet ordre fixe.
- `anim/PhysicalAnimationLibrary` : charge la table, enregistre les clips sur ce builder
  commun, et recale la lecture sur le budget en ticks du slot par un
  modificateur de vitesse constant — identique serveur et client, donc sans désynchronisation.
  Un clip autorisé pour deux budgets différents est refusé au chargement.
- `anim/PhysicalAnimations.play(entity, style, slot)` : déclenchement serveur. Sans patch
  Epic Fight sur l'entité, retourne `false` sans effet.
- `/blackclover anim <joueur> <slot>` : lecture d'un slot, sans dégât ni déplacement.
- `EpicFightMobilityRenderer` accepte désormais le rendu Epic Fight pendant un clip de la
  bibliothèque, comme il le fait déjà pour les dashs.

**Clips de démonstration** — trois emplacements que `docs/technique/ANIMATION_ANALYSIS.md` signale comme les
plus faibles : garde (12 ticks), recul (5 ticks, `Reaction.RECOIL`), projection (10 ticks,
`Reaction.LAUNCHED`). Ils sont dérivés de **nos propres** dashs par
`tools/anim/make_prototype_clips.py`, donc sans aucun asset tiers : appui bas du dash avant
tenu pour la garde, amorce du dash arrière pour le recul, dash arrière étiré pour la
projection. Ce sont des remplaçants structurels qui valident les budgets, le registre et le
déclenchement, pas du contenu final.

**Outils** (`tools/anim/`, sans dépendance externe hors Blender)

| Script | Rôle |
|---|---|
| `ef_clip.py` | lecture, mesure et recadrage temporel d'un clip Epic Fight ; `warped()` cuit la courbe de temps, `velocity()` mesure le contraste, `report` donne durée, amplitudes et vitesses |
| `make_prototype_clips.py` | produit les trois clips du prototype et la table de liaison ; `--check` vérifie qu'ils sont reproductibles |
| `retarget_ef_to_bedrock.py` | recible un clip Epic Fight vers les os Bedrock ; sort un aperçu, ne remplace aucun asset |
| `dump_mixamo.py` | Blender : importe un FBX Mixamo et extrait positions et orientations monde, image par image |
| `mixamo_to_bedrock.py` | reciblage Mixamo → os du modèle vanilla, détection de la fenêtre de frappe, recadrage et courbe de temps |
| `compare_clips.py` | compare deux jeux de clips au tick, à échantillonnage égal : vitesse, contraste, chaîne cinétique |
| `mixamo_to_epicfight.py` | FBX Mixamo → contraintes de reciblage → cuisson → export via l'add‑on Blender d'Epic Fight → recadrage sur le budget en ticks |
| `dump_ef_rest.py`, `ef_biped_rest.json` | repos de l'armature, extrait de `blockbench/blender/epicfight_ground_dashes.blend` |

L'add‑on Blender d'Epic Fight reste une installation locale, passée en argument. Il n'est pas
redistribué par le dépôt, comme pour `tools/export_epicfight_dash.py`.

## 4 bis. Dynamisme : la courbe de temps

Epic Fight lit un clip à vitesse constante. Un coup dont le contact tombe au milieu de sa
piste consacre la moitié de son budget à l'anticipation et l'autre à la sortie, ce qui se lit
comme de la mollesse. `Clip.warped(seconds, contact, snap)` redistribue le temps **sans
toucher aux poses** : `x^snap` avant le contact (départ lent, accélération vers la frappe),
`1-(1-x)^snap` après (sortie freinée). `contact` est la progression imposée par le moteur,
soit `impactTick / ticks` ; `snap` vaut 1 pour une lecture linéaire.

Les combos restent à cinq coups dans les deux styles : cette courbe agit à l'intérieur du
budget de chaque coup, sans toucher `COMBO_LENGTH` ni la grille d'emplacements.

Effet mesuré sur les trois clips du prototype, à durée et à amplitude inchangées
(`Clip.velocity` donne moyenne, pic et rapport pic/moyenne par piste) :

| Clip | Lecture | `Arm_R` pic | Contraste |
|---|---|---|---|
| recul | linéaire | 19,5 °/tick | 1,88× |
| recul | `snap=2.5` | 50,7 °/tick | 4,95× |
| projection | linéaire | 29,2 °/tick | 2,04× |
| projection | `snap=2.5` | 50,7 °/tick | 3,47× |

La vitesse moyenne ne bouge pas (10,4 → 10,2 ; 14,3 → 14,6) : le mouvement parcourt le même
chemin dans le même temps, mais la frappe se détache de ce qui l'entoure. `snap = 2.5` est la
valeur retenue par défaut dans `make_prototype_clips.py`.

Depuis le socle de techniques (`ARCHITECTURE.md`, « Combat de mêlée »), le rythme inégal entre les coups et la fenêtre d'annulation calée juste après le contact sont en place, et le client applique cette courbe aux clips écrits à la main (`[combat] animationSnap`). Les clips reciblés par `mixamo_to_bedrock.py` ont déjà leur courbe cuite et portent `time_snap: 1` pour ne pas la recevoir deux fois. Restent non outillés le départ du mouvement au bassin avec un pied planté et le changement de plan à chaque coup, qui relèvent des clips eux-mêmes.

**Exception : clips animés à la main et reciblés (épée Battle Arts, depuis le 16 décembre 2026).**
Leur rythme vient déjà de l'animateur. La courbe `x^snap`, combinée à la compression du clip dans
le budget du serveur, les jouait jusqu'à 3,1 fois trop vite, avec une cassure de vitesse au
contact : c'était la cause principale des coups saccadés. Un clip qui porte `playback_rate` est
lu à vitesse constante, son contact calé sur celui du serveur (GUIDE_02, section 3.4 ter bis).
Le script de reciblage borne aussi la rotation par image (`BLADE_LIMIT`) et garde continus la
torsion des membres, le sens du coude et l'orientation de la lame.

## 4 ter. Reciblage Mixamo vers le modèle vanilla

Le repos Mixamo est une T‑pose, celui du modèle vanilla a les bras le long du corps : un
transfert de rotations locales donnerait des bras horizontaux. `mixamo_to_bedrock.py`
procède donc autrement — direction monde de l'os pour les membres (épaule → poignet,
hanche → cheville) ramenée dans le repère du personnage puis rotation d'arc minimal depuis
le repos vanilla, et delta d'orientation conjugué pour le torse, la tête et le poignet. Le
repère du personnage est reconstruit depuis le repos, donc aucune hypothèse n'est faite sur
la conversion d'axes du FBX.

La fenêtre utile est détectée : l'effecteur le plus rapide donne l'instant de contact, puis
la sortie est dimensionnée au double de l'anticipation — un coup s'arrête net au contact et
ne se retracte qu'après un temps mort, donc une détection par chute de vitesse couperait la
rétraction.

Résultat mesuré au tick par `compare_clips.py`, à échantillonnage égal :

| Coup | Pic actuel | Pic reciblé | Contraste |
|---|---|---|---|
| hook | 46 °/tick | **130** | 2,72× → **4,22×** |
| kick | 36 | **50** | 1,33× → **1,83×** |
| sword.horizontal | 81 | **140** | 1,54× → **2,67×** |
| jab | 46 | 20 | 2,13× → 2,19× |
| uppercut | 125 | 178 | 2,76× → 2,11× |

Les trois premiers gagnent nettement ; le `jab` ressort plus faible que l'existant et
l'`uppercut` bouge davantage sans mieux détacher sa frappe. Seuls les trois gains mesurés
sont actifs dans `animations/retargeted.animation.json` ; les cinq restent disponibles dans
`blockbench/blender/mixamo_preview.animation.json`.

Le poignet de l'épée passe de 73/21/18° par axe à 206/106/126° : la lame change enfin de
plan au lieu de suivre le bras.

Limite structurelle : à six ticks, soit 0,3 s, il n'y a pas la place pour une chaîne
cinétique lisible. Le décalage bassin → poing atteint 1,8 tick dans la source mais retombe
à zéro une fois mesuré au tick. Les coups lourds auraient besoin d'un budget plus long,
ce qui relève de `CombatStyle`.

## 5. Vérifications effectuées

- Les trois clips sont produits, reproductibles (`make_prototype_clips.py --check`) et
  mesurés aux budgets attendus : 12, 5 et 10 ticks.
- La convention des matrices Epic Fight est confirmée numériquement : en chaînant
  `M_os = M_parent · L_os`, les positions reconstruites restent anatomiques — longueurs de
  membres conservées, symétrie gauche/droite, accroupissement du dash visible à 0,3 s.
- Le reciblage Bedrock produit des amplitudes du même ordre que les clips écrits à la main
  (torse 24–38° contre 14–34°, bras 90–104° contre 49–122°), durées exactes, aucune valeur
  non numérique.
- Les 14 articulations de la table Mixamo existent toutes sur le rig, et
  `mixamo_to_epicfight.py` se charge dans Blender 5.3.
- Les six classes Java touchées compilent contre Forge 47.4.29 et Epic Fight 20.14.17.

## 6. Limites

- **`./gradlew compileJava` échoue sur `main`**, pour des raisons antérieures et étrangères à
  ce lot : `CombatEngine`, `CombatAction`, `CombatStyle` et `BCConfig` sont modifiés dans
  l'arbre de travail et attendent un `Telegraph`, un `lastContact`, un
  `CombatEffects.telegraph`, un `COMBAT_RECOVERY_CANCEL` et un
  `CombatEngine.cancelRecoveryForDash` qui n'existent pas encore. Ce travail en cours n'a pas
  été touché. La vérification s'est donc faite par compilation ciblée des fichiers de ce lot.
- Aucune validation visuelle en jeu : ni les trois clips, ni la sortie du reciblage Bedrock,
  ni un import Mixamo réel. Un contrôle client reste nécessaire avant toute généralisation.
- `mixamo_to_epicfight.py` n'a pas été exécuté sur un FBX Mixamo : le téléchargement demande
  un compte Adobe. La table d'os et le chargement sont vérifiés, le reciblage ne l'est pas.
- Le miroir gauche/droite d'un clip n'est pas implémenté : il demande une validation visuelle
  que l'outillage ne peut pas fournir.
- Les PNJ GeckoLib ne sont pas encore câblés sur le chemin Bedrock reciblé.

## 7. Décisions à prendre

1. **Battle Arts** : *tranché le 7 décembre 2026.* CC‑BY‑SA accepté sur les clips dérivés. Seuls
   les clips de Forixaim (styles Ronin et Duelliste à l'épée, Iron Lotus aux poings depuis le
   8 décembre 2026) sont repris. Le crédit est dans la clé `credits` de
   `animations/sword_battle_arts.animation.json` et de `animations/fists_battle_arts.animation.json`,
   et dans GUIDE_02, sections 3.4 ter et 3.4 quater.
2. **Epic Fight** : demander ou non un accord écrit à l'équipe Epic Fight pour la lecture de
   leurs clips à l'exécution.
3. **Mixamo** : vérifier les conditions Adobe en vigueur sur la diffusion d'animations
   dérivées dans un mod, avant d'industrialiser le pipeline.
4. **Licence du mod** : trancher la compatibilité entre `All Rights Reserved` et la liaison
   GPL‑3.0 à Epic Fight, indépendamment des assets.
