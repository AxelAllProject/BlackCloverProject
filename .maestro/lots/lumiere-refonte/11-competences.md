---
type: analysis
title: Lot lumiere-refonte — conception des cinq techniques (Skills Designer)
created: 2026-12-02
tags:
  - competences
  - lumiere
  - patry
  - destruction
related:
  - '[[00-cahier-des-charges]]'
  - '[[05-references]]'
  - '[[demande]]'
  - '[[GUIDE_03_ESQUIVE_ET_TELEPORTATION]]'
  - '[[ULTIME_JUGEMENT]]'
---

# Lot `lumiere-refonte` — conception des compétences

Rédigé par le rôle Skills Designer le 2026-12-02, à partir de
[[00-cahier-des-charges]] et de [[05-references]]. **Conception seulement :
aucun fichier du mod n'a été modifié.**

Code lu : `magic/light/LightMagic.java`, `LightCombat.java`,
`magic/Destruction.java`, `magic/time/BlockHistory.java` (signatures),
`combat/CombatEvasion.java`, `combat/CombatEngine.java` (parade et garde des
sorts), `magic/Spell.java` (`scaledDamage`), `magic/SpellUtil.java` (`hurt`),
`entity/LightEffectEntity.java` (formes), `network/LightFxPacket.java`
(formes), `network/BCNetwork.java` (protocole `14`), `config/BCConfig.java`,
`config/BCGameRules.java`, `rpg/RpgNpcDefinition.java` (grades),
`test/LightMagicTests.java`, structure `platform.nbt` (9 × 6 × 9). Docs :
`docs/technique/ARCHITECTURE.md` (Lumière, combat), `docs/guides/GUIDE_03_ESQUIVE_ET_TELEPORTATION.md`.

## Ce qui ne change pas

- **Systèmes** : `LightMagic` (`MagicAttribute`) et `LightSpell` (`Spell`) restent
  les seuls points d'entrée ; `LightCombat` garde sa table `ACTIVE` et reste
  l'unique autorité serveur des phases ; `SpellCaster` gère toujours la charge,
  le coût et la recharge. Pas de second système de compétences.
- **Contrat** : l'enum `Technique` garde l'ordre `SWORDS, WHIP, FLASH, SHAFT,
  HEAL, RAIN` et les mêmes `id`. La ligne `RAIN(...)`, `LightJudgment` et
  `JudgmentTimeline` ne sont pas touchés. Aucune clé NBT, aucune clé de langue
  existante, aucun chemin de ressource existant ne change.
- **Conditions d'échec** (inchangées, gérées par `SpellCaster` et
  `LightCombat.begin`) : pas de grimoire lié, mana insuffisant, recharge en
  cours, lanceur figé par `TimeStop`, déjà un sort de lumière actif pour ce
  lanceur, plus de 32 sorts actifs dans le monde (`MAX_CASTS`), soin à vie
  pleine. Le rayon refuse en plus une charge < 45 %.
- **Lanceur** : joueur (`cast`) et PNJ (`castNpc`), mêmes phases. Les dégâts du
  joueur passent par `scaledDamage(context)` puis `SpellUtil.powerFactor`.

## Décisions transverses

### D1 — Valeurs de `Technique`

Je reprends **sans écart** les valeurs arbitrées par le PM :

| Constante | `id` | mana | recharge | dégâts | rôle PNJ | portée PNJ |
| --- | --- | --- | --- | --- | --- | --- |
| `SWORDS` | `light_sword_of_judgment` | 26 | 32 | 6 | `RANGED` | 3–36 |
| `WHIP` | `bright_judgment_whip` | 30 | 46 | 6 | `AREA` | 0–15 |
| `FLASH` | `heaven_splitting_flash` | 44 | 80 | 8 | `RANGED` | 5–40 |
| `SHAFT` | `light_shaft_of_divine_punishment` | 85 | 200 | 42 | `RANGED` | 9–44 |
| `HEAL` | `healing_ray_of_light` | 54 | 440 | 27 | `HEAL` | 0–48 |
| `RAIN` | `arrows_of_judgment` | **inchangé** | | | | |

Portées de jeu (joueur et PNJ) : épées 36, fouet 15, éclair 40, rayon 44. Le
`raycastEntity` de `LightSpell.cast` utilise déjà `use.maxRange()` ; il suit.

### D2 — Coups multiples et invulnérabilité vanilla

**Constat sur le code actuel** : après un coup, une cible garde
`invulnerableTime = 20` ; tant qu'il dépasse 10, un coup égal ou plus faible
est ignoré par `LivingEntity.hurt`. Les lames actuelles (toutes les 3 ticks) et
les éclairs (toutes les 5 ticks) ne touchent donc **qu'une fois** la même
cible : le « 5 × 9 = 45 » affiché ne s'obtient jamais en jeu.

**Décision** : les techniques à coups multiples (épées, fouet, éclair) passent
par le mécanisme déjà écrit pour la pluie, `LightCombat.cappedHurt`,
généralisé :

- surcharge `cappedHurt(caster, target, dealt, cap, damage, technique)` : la
  technique remplace le `Technique.RAIN` codé en dur dans l'appel à `hurt`.
  **La signature actuelle à cinq paramètres reste**, et délègue avec
  `Technique.RAIN` : `LightJudgment` l'appelle (l. 162 et 178) et ne doit pas
  changer (critère « `git diff main` vide ») ;
- avant chaque coup : `target.invulnerableTime = 0`, puis
  `CombatEvasion.consumeEvaded(target)` pour purger un état périmé (déjà le
  cas) ;
- `dealt` est la table par cible du `Cast` (aujourd'hui `rainDamage`, à
  renommer `dealt` : elle n'est lue que par `LightCombat`) ;
- **plafond de sûreté** par cible = nombre de coups × dégâts d'un coup ×
  `powerFactor` (épées 8 ×, fouet 3 ×, éclair 5 ×). Le vrai limiteur reste
  géométrique : une lame touche au plus une cible, un claquement et un
  faisceau touchent chaque cible au plus une fois (ensemble `hit` par coup).
- un coup esquivé compte dans le plafond (comme pour la pluie) : l'esquive
  consomme **ce coup**, pas la technique.

Le rayon (un seul coup) et le soin n'en ont pas besoin.

### D3 — Esquive, garde, parade (GUIDE_03), sans rien modifier aux règles

Chaque coup passe par `LightCombat.hurt` → `LivingAttackEvent` →
`CombatEngine` (parade, garde) puis `CombatEvasion`. Conséquences chiffrées,
avec le **délai de grâce de 10 ticks** du GUIDE_03 (un coup du même
attaquant, pas plus fort, est évité sans nouveau tirage pendant 10 ticks) :

| Technique | Espacement | Une esquive au coup *k* évite aussi | Coups encore jouables après |
| --- | --- | --- | --- |
| Épées | 2 ticks | les 4 lames suivantes (k+1 … k+4) | k+5 … 8, nouveau tirage |
| Fouet | 7 ticks | le claquement suivant | le 3ᵉ si l'esquive porte sur le 1ᵉʳ |
| Éclair | 3 ticks | les 3 faisceaux suivants | k+4 … 5 |
| Rayon | 1 coup | — | — |

C'est voulu par le GUIDE_03 (« comme l'invulnérabilité d'un coup reçu ») et je
ne le change pas. Chaque coup reste parable et atténué par la garde de face,
séparément.

**Écart à signaler — le rayon échappe aujourd'hui à la parade et à la garde.**
`CombatEngine.parryable` (l. 869), `CombatEngine.onGuardHit` (l. 981) et
`CombatEvasion.onAttack` (l. 126) traitent comme « ultime » tout lanceur
`LightCombat.committed(caster)`, ce qui inclut `SHAFT` et `HEAL`. Le rayon est
donc imparable et non atténué par la garde, et il est tiré sans délai de grâce.
Cela contredit la décision du lot (« esquivables et parables selon le
GUIDE_03 ») et l'ARCHITECTURE (« seuls les ultimes y échappent »).
**Proposition au Développeur Java** : ajouter
`LightCombat.ultimate(LivingEntity)` (= `judgment(caster) != null`) et l'utiliser
à ces trois endroits seulement. `committed` reste utilisé partout ailleurs
(dash, posture, `SpellCaster`, `RpgNpcEntity`), où il sert au blocage du
lanceur. Les règles du GUIDE_03 ne changent pas : on corrige qui est
reconnu comme ultime. **À faire valider humainement** (règle de combat, voir
AGENTS.md).

Tempo, clash et dashs : non touchés par le lot. Le rayon et le soin bloquent
toujours le dash et le recast pendant leur durée (`committed`).

### D4 — Destruction : quels appels, combien de chantiers

Tout passe par `com.blackclover.mod.magic.Destruction`. Toutes les tailles sont
multipliées par `BCConfig.DESTRUCTION_SCALE`. La résistance maximale est
`BCConfig.LIGHT_BLOCK_RESISTANCE` (9). Pas de retrait de blocs à la main, pas
de butin : `crater` passe par `removeBlock(pos, false)` et `pitNow` par
`setBlock` vers l'air ou le fluide. Chaque bloc est enregistré par
`BlockHistory.recordDestroyed`, donc restaurable par Anastasis
(`BlockHistory.rewind`).

**Écart au cahier des charges, que je prends et justifie** : les entailles du
fouet et la tranchée du rayon passent par une **chaîne de `pitNow`** et non
par `trench`.

1. **Plafond de chantiers.** `trench` crée jusqu'à 19 `crater`, donc 19
   chantiers sur les 48 du monde. Trois entailles de fouet, ou un rayon plus
   un second lancer, dépasseraient le plafond de 24 par lancer. Quand le
   plafond est atteint, des cratères seraient perdus en silence. `pitNow` ne
   consomme **aucun chantier** : sa file est limitée à 16 000.
2. **Coût par tick.** Les chantiers `crater` sont limités en blocs (1 600 par
   tick), pas en temps, et ils mettent à jour les voisins. `pitNow` est limité
   en temps (`destructionMillisPerTick`, 8 ms), sans mise à jour des voisins.
   C'est ce que mesure le critère « coût serveur par tick » du PM.
3. **Rythme.** Un claquement de fouet et le passage du rayon sont instantanés
   dans l'animé. `pitNow` creuse dans le tick même, dans la limite du budget,
   puis met le reste en file pour les ticks suivants.

Les cratères ponctuels (fin du fouet, éclair, fin du rayon) restent des
`crater` en vagues, parce qu'ils produisent la poussière, le son et
l'onde (`Destruction.wave`). Les `pitNow` sont silencieux : le VFX client
dessine leur poussière à partir des paquets d'impact.

| Technique | Appels par lancer | Chantiers `crater` | Petits cratères `pitNow` |
| --- | --- | --- | --- |
| Épées | 8 × (`pitNow` 1,8 × 1,6 + `pitNow` de perforation 1,2 × 1,2) | **0** | ≤ 16 |
| Fouet | 3 × 4 `pitNow` 1,2 × 1,2 + 1 `crater` 3,0 × 2,0 | **1** | ≤ 12 |
| Éclair | 5 × `crater` 2,6 × 2,0 | **5** | 0 |
| Rayon | ≤ 20 `pitNow` 2,8 × 2,8 sur 3 ticks + 1 `crater` 5,0 × 4,0 | **1** | ≤ 20 |
| Soin | aucun | 0 | 0 |

Toutes les techniques restent sous **24 chantiers par lancer**. Deux rayons
lancés le même tick font 2 chantiers : aucun cratère n'est perdu.

**Règle désactivée.** `Destruction.allowed` est vérifié par chaque appel. Si
`BCGameRules.destructionAllowed` est faux (`/gamerule bcSpellDestruction
false`), ou si le lanceur est un PNJ et que `BCConfig.BOSS_DESTRUCTION` est faux
(valeur par défaut), ou si `DESTRUCTION_SCALE = 0`, **aucun bloc n'est retiré**.
Les dégâts, les phases, les paquets d'effets et les sons du sort sont
identiques. `light.beamTrench = false` supprime en plus la tranchée **et** le
cratère final du rayon, comme aujourd'hui.

**Seuils de taille.** `crater` ignore un rayon < 1 et `pitNow` un rayon < 0,5.
Avec `DESTRUCTION_SCALE < 0,42`, les perforations et les entailles du fouet
(1,2) disparaissent avant les autres cratères. C'est acceptable et cela
devra être documenté.

**Attention pour les GameTests de destruction** : `crater` réduit la
résistance vers le bord (`résistance × (1 − 0,7 × bord)`). Avec une
résistance de 9, la pierre (résistance 6) n'est retirée que dans les 48 %
centraux du rayon. Sur une dalle de pierre, le cratère d'éclair mesure 1,0
bloc au lieu de 2,6, et le critère « ±1 bloc » échouerait. **Les GT de
destruction doivent se faire sur une dalle de terre** (`Blocks.DIRT`,
résistance 0,5), ce qui s'écarte de la « dalle de pierre » du cahier des
charges. Les `pitNow` n'ont pas cette décroissance : pierre ou terre,
même résultat.

Valeurs attendues sur une dalle pleine, centre sur le bloc de surface,
`destructionScale = 1` (calculées en reproduisant les boucles de `carve` et de
`carveQuiet`) :

| Cratère | Appel | Blocs retirés (terre) | Rayon mesuré (grille) | Profondeur max | Pierre |
| --- | --- | --- | --- | --- | --- |
| Lame | `pitNow` 1,8 × 1,6 | 10 | 1,41 | 2 | 10 / 1,41 |
| Perforation | `pitNow` 1,2 × 1,2 | 5 | 1,0 | 1 | 5 / 1,0 |
| Entaille de fouet (un `pitNow`) | `pitNow` 1,2 × 1,2 | 5 | 1,0 | 1 | 5 / 1,0 |
| Fin du fouet | `crater` 3,0 × 2,0 | 63 | 3,0 | 3 | 27 / 1,41 |
| Éclair | `crater` 2,6 × 2,0 | 51 | 2,24 | 3 | 15 / 1,0 |
| Tranchée du rayon (un `pitNow`) | `pitNow` 2,8 × 2,8 | 47 | 2,24 | 3 | 47 / 2,24 |
| Fin du rayon | `crater` 5,0 × 4,0 | 285 | 5,0 | 5 | 105 / 2,24 |

Les rayons mesurés sur la grille sont tous à ±1 bloc des valeurs nominales.

### D5 — Réseau et assets

- **Protocole `14` conservé** du côté de la conception. Tout ce que le
  serveur doit dire passe par les six `Shape` de `LightFxPacket` (`ORB, BLADE,
  TRAIL, RAY, RING, IMPACT`) et les cinq `Form` de `LightEffectEntity`, dont la
  durée de vie porte la frise temporelle côté client. Le VFX peut démontrer le
  contraire dans `21-vfx.md`.
- **Sons** : nouvelles clés `light.<technique>.<phase>`. `<technique>` est le
  nom court de la constante en minuscules (`swords`, `whip`, `flash`, `shaft`,
  `heal`), plus lisible que l'identifiant complet. Liste dans chaque fiche. Tant
  qu'un `.ogg` manque, le Développeur Java garde le son vanilla actuel pour
  cette phase.
- **Volumes** : sous `assets/blackclover/cinematic/light/…`, comme le PM l'a
  décidé. Je n'ai pas de raison d'en changer.

### D6 — Phases : convention

`t` = `cast.age` au moment du traitement : `t = 0` est le premier
`advance`, dans le tick de fin du lancement. « Fin » = premier `t` pour lequel
`advance` renvoie `false`. Les durées sont celles du joueur ; le PNJ a les
mêmes, sauf la charge du rayon.

---

## 1. `light_sword_of_judgment` — Épées du jugement

- **Nom** : fr « Épées lumineuses du jugement » (clé existante, inchangée) ;
  en « Light Swords of Judgment » (clé existante). **Place** : 1ʳᵉ, inchangée.
- **Ce qui change et pourquoi** : de 5 à 8 lames (réf. §1 : 8 à 12 en
  éventail) ; de 1 à 3 gardes (forme 丰) ; tir en chapelet toutes les 2 ticks au
  lieu de 3 ; portée de 30 à 36 ; dégâts par lame de 9 à 6, avec un vrai
  multi-coup (D2) ; le cratère de 1,8 × 1,2 devient un `pitNow` 1,8 × 1,6 plus
  une perforation dans l'axe (réf. : « mur percé »).

### Déroulé (28 ticks)

| t | Phase | Serveur | Paquets et entités |
| --- | --- | --- | --- |
| 0, 2, 4 | Armement (7) | — | Grappes de 3 + 3 + 2 lames : `LightEffectEntity.spawn(SWORD, origine, cap vers la visée, 0,6, 1, 26 − t)`, plus `BLADE` de 2 blocs. Son `light.swords.arm` à `t = 0` |
| 7–9 | Tenue (3) | — | Les lames visent et tremblent (client) |
| 10, 12, …, 24 | 8 tirs | Lame *i* : `beam(origine_i → aim, portée 36, largeur 0,20, blade)` | `TRAIL` + `BLADE` comme aujourd'hui ; son `light.swords.fire` |
| 25–27 | Retombée | — | Fin à `t = 28` |

**Formation** : 8 positions sur un arc autour de la main,
`angle = (i − 3,5) × 0,42`, rayon 1,35. Les lames partent du centre vers les
bords : ordre `3, 4, 2, 5, 1, 6, 0, 7`. Le `visibleOrigin` actuel garde
l'origine dans le lanceur si une lame est derrière un mur.

### Effet et toucher

- **Cible** : la première entité vivante du trait (`remaining = 1`). Une lame
  touche **une seule** cible et s'arrête dessus.
- **Dégâts** : 6 par lame (× `scaledDamage` pour le joueur), par
  `cappedHurt(…, cap = 8 × 6 × powerFactor, SWORDS)`. Le maximum sur une cible
  est de 48, avec au plus 8 coups.
- **Projectiles** : aucune interaction, comme aujourd'hui.
- **Destruction** : seulement si la lame atteint le décor sans entité sur son
  trait. Elle fait un `pitNow(level, caster, BlockPos.containing(end + 0,1 y),
  1,8 × s, 1,6 × s, résistance)`, puis un `pitNow` de perforation 1,2 × 1,2 à
  `end + direction × 2`. 0 chantier, 16 petits cratères au plus.
  Sans destruction : rien n'est retiré, l'impact client reste.

### Autorité

Le serveur décide des positions des lames, de chaque trait, des collisions, des
dégâts, du coût, de la recharge et des cratères. Le client affiche les lames
(volume Blender), les traits, l'étoile d'impact et la poussière.

### Équilibrage

Le total par cible passe de 45 sur le papier (9 en pratique, voir D2) à 48.
C'est le sort d'ouverture : bon marché (26), recharge courte (32), mais il
s'esquive par paquets. Il reste en dessous de l'éclair en zone et du rayon en
burst.

- **Animation** : un bras levé qui arme sur 7 ticks, puis un geste de lancer
  vers la cible à `t = 10`, tenu jusqu'à `t = 24`.
- **VFX** : huit croix 丰 de 2 blocs en grappe, chacune partant en trait fin
  avec une étoile blanche à quatre branches à l'impact et une gerbe de
  poussière là où le décor est percé.
- **Sons** : `light.swords.arm`, `light.swords.fire`, `light.swords.impact`.

### GameTests

- `lightSwordsDamageAndRespectCooldown` (**conservé**) : cible à 7 blocs,
  vérification à `t = 23`. Le premier tir part à `t = 10`, la recharge de 32
  bloque le recast immédiat.
- **Nouveau** `lightSwordsHitAtMostEightTimes` : réserve d'esquive vidée,
  lecture de la vie à chaque tick pendant 30 ticks, compte des baisses.
  Attendu : entre 2 et 8 baisses, perte totale ≤ 48 + 0,5.

---

## 2. `bright_judgment_whip` — Fouet du jugement

- **Nom** : fr « Fouet lumineux du jugement » ; en « Bright Judgment Whip »
  (clés existantes). **Place** : 2ᵉ, inchangée.
- **Ce qui change et pourquoi** : un balayage unique de 9 blocs devient
  3 claquements de 15 blocs en S (réf. §2 : 4 ou 5 claquements, ligne en S,
  15 à 25 m) ; le cratère ponctuel devient une entaille le long du contact et
  un cratère final ; 14 dégâts en un coup deviennent 3 × 6.

### Déroulé (28 ticks)

| t | Phase | Serveur | Paquets et entités |
| --- | --- | --- | --- |
| 0–4 | Armement (5) | — | `spawn(WHIP, main, cap, 1, stretchTo(WHIP, 1,5), 28)` : le manche naît dans le poing. Son `light.whip.arm` |
| 5, 12, 19 | 3 claquements | Ligne entière résolue **dans le tick** | 10 `TRAIL` (un par segment), taille 0,12. Son `light.whip.crack` |
| 19–27 | Effondrement | Cratère final à `t = 19` | `RING` 1,6 au cratère, son `light.whip.collapse`. Fin à `t = 28` |

### Géométrie (autoritaire serveur)

- **Direction** : horizontale, de la main vers la visée, figée à `t = 0` pour
  rester lisible et esquivable.
- **Ligne** : 10 segments sur 15 blocs. Point de part *p* (0 → 1) :
  `main + dir × 15p + côté × A·sin(2πp) + haut × 0,65·sin(πp)`.
  `A = +0,6` au 1ᵉʳ claquement, `−0,6` au 2ᵉ, et `0` au 3ᵉ, qui retombe de
  haut en bas (arche `1,2·sin(πp)`, puis `−0,4` en bout).
- **Pourquoi A = 0,6** : une cible dans l'axe est touchée quand
  demi-largeur 0,3 + gonflement 0,43 = 0,73 ≥ 0,6. Les cibles dans l'axe à 5
  et à 14 blocs sont donc toujours touchées, et la ligne reste visiblement
  courbe. Le client peut amplifier la courbe à l'affichage (+0,3 au plus),
  sans élargir la zone de toucher.
- **Arrêt** : la ligne s'arrête au premier bloc touché (`clip`), comme
  aujourd'hui. Elle ne traverse pas les murs.

### Effet et toucher

- **Zone** : chaque segment, avec la boîte de la cible gonflée de 0,43 (soit
  ±0,5 bloc), et une ligne de vue depuis le début du segment.
- **Dégâts** : 6 par claquement, chaque cible au plus une fois par claquement.
  `cappedHurt(…, cap = 3 × 6 × powerFactor, WHIP)`. Maximum 18.
- **Recul** : `knockback(0,6)` aux deux premiers claquements, `1,1` au
  troisième, en s'éloignant du lanceur.
- **Portée** : 15 blocs le long de l'axe. Une cible à 14 blocs est touchée,
  une cible à 17 ne l'est pas.
- **Projectiles** : aucune interaction.
- **Destruction** : au premier bloc touché par un claquement, au point
  `end`, une **entaille** de 4 `pitNow` 1,2 × 1,2, à
  `end + côté_balayage × {−1,5 ; −0,5 ; +0,5 ; +1,5}`.
  `côté_balayage` vaut le signe de `A`, et l'axe vertical au 3ᵉ claquement :
  l'entaille fait 5 blocs de long. Au 3ᵉ claquement, un `crater` 3,0 × 2,0 au
  point de contact (ou au dernier contact du lancer si le 3ᵉ ne touche rien ;
  aucun si aucun claquement n'a touché le décor). Au total, 1 chantier et
  12 petits cratères. Pas de chute de plafond.

### Autorité

Tout le toucher, le recul, les dégâts et la destruction sont serveur. Le
client affiche la ligne (segments Blender), l'ondulation entre deux
claquements et la poussière en éventail le long des entailles.

### Équilibrage

Total de 14 à 18 : c'est la seule technique de mêlée étendue. Chaque
claquement s'esquive à part, mais le délai de grâce lie le 2ᵉ au 1ᵉʳ (D3).
Coût 30 et recharge 46 : plus cher que les épées, moins que l'éclair.

- **Animation** : un poing levé qui fait naître le manche (5 ticks), puis
  trois fouettés du bras aux ticks 5, 12 et 19 (gauche → droite,
  droite → gauche, haut → bas).
- **VFX** : une ligne d'or saturé (`#E9C23A`), fine et longue de 15 blocs, qui
  claque en S, ondule puis se replie entre deux coups, avec une gerbe de
  poussière en éventail le long de chaque entaille.
- **Sons** : `light.whip.arm`, `light.whip.crack`, `light.whip.collapse`.

### GameTests

- `curvedWhipHitsAndPushes` (**conservé**) : cible à 5 blocs, vérification à
  `t = 9`. Le 1ᵉʳ claquement est à `t = 5`.
- **Nouveau** `whipReachesFourteenBlocksNotSeventeen` : batch propre, couloir
  de pierre posé hors de la structure (la `platform` mesure 9 × 9), une cible
  à 14 blocs dans l'axe, une autre à 17. Attendu : la première perd des PV et
  recule, la seconde ne bouge pas.

---

## 3. `heaven_splitting_flash` — Éclair qui fend le ciel

- **Nom** : fr « Éclair qui fend le ciel » ; en « Heaven-Splitting Flash »
  (clés existantes). **Place** : 3ᵉ, inchangée.
- **Ce qui change et pourquoi** : 3 orbes deviennent 5 (réf. §3 : 5 ou 6) ;
  l'orbe s'étire en goutte avant chaque faisceau ; la largeur passe de 0,34 à
  1,0 bloc et la portée de 36 à 40 ; les dégâts passent de 3 × 13 à 5 × 8,
  avec un vrai multi-coup (D2).

### Déroulé (30 ticks)

| t | Phase | Serveur | Paquets et entités |
| --- | --- | --- | --- |
| 0–6 | Armement (7) | `flashOrigin = main` à `t = 0` | `ORB` grandissant sur la poitrine (`t = 0, 3, 6`). Son `light.flash.charge` |
| 7–11 | Déploiement (5) | — | Orbe *k* à `t = 7 + k` : `ORB` 0,5 et `spawn(FLASH, orbe, cap, 1,0, 1, 23 − k)` |
| 12 + 3k, 13 + 3k | Goutte (2) | — | `ORB` étiré (taille 0,62) : le client dessine la goutte vers la visée |
| 14, 17, 20, 23, 26 | Faisceau *k* | `beam(orbe_k → aim, portée 40, largeur 0,5, non-blade)` | `RAY` 0,5, visible 4 ticks. Son `light.flash.beam` |
| 27–29 | Retombée | — | Fin à `t = 30` |

**Disposition** : arc de 3,5 blocs centré sur `flashOrigin`, décalages
latéraux `−1,75 ; −0,875 ; 0 ; +0,875 ; +1,75` et hauteurs
`1,0 ; 1,45 ; 1,75 ; 1,45 ; 1,0`. L'ordre de tir va du centre vers les bords :
`2, 1, 3, 0, 4`. Un orbe caché derrière un mur tire depuis `flashOrigin`
(règle actuelle).

### Effet et toucher

- **Zone** : faisceau droit, boîte des cibles gonflée de 0,5 (1 bloc de
  large), traversant jusqu'à 12 cibles (`remaining = 12`), arrêté par le
  premier bloc.
- **Dégâts** : 8 par faisceau, chaque cible au plus une fois par faisceau.
  `cappedHurt(…, cap = 5 × 8 × powerFactor, FLASH)`. Maximum 40.
- **Visée** : les cinq faisceaux convergent vers `cast.aim`, figé au lancement.
  Une cible qui se déplace pendant les 14 ticks de télégraphe peut sortir de
  la zone. Après la cible, les faisceaux divergent : leurs impacts au sol sont
  naturellement décalés, sans décalage artificiel.
- **Projectiles** : aucune interaction.
- **Destruction** : un `crater` 2,6 × 2,0 (via `rupture`) par faisceau qui
  atteint un bloc, soit 5 chantiers au plus. Sans destruction : impact client
  seulement.

### Autorité

Le serveur gère les positions des orbes, les tirs, les collisions, les
dégâts et les cratères. Le client affiche les orbes (volume Blender),
l'étirement en goutte, la bande lumineuse et la poussière.

### Équilibrage

Total stable (39 → 40), zone bien plus lisible et télégraphe long (14 ticks
avant le premier coup). C'est la technique de zone moyenne, entre les épées
et le rayon.

- **Animation** : la lumière se concentre sur la poitrine (7 ticks), puis les
  bras s'ouvrent pour déployer la couronne (5 ticks), et la pose est tenue
  pendant les décharges.
- **VFX** : une couronne de cinq orbes blancs nets au-dessus des épaules,
  chacun s'étirant en goutte puis crachant une bande droite d'un bloc de
  large, décalée de 3 ticks.
- **Sons** : `light.flash.charge`, `light.flash.beam` (impact : son vanilla
  de `Destruction.wave`).

### GameTests

- `splitFlashFiresAfterTheFormation` (**conservé**) : cible à 7 blocs,
  vérification à `t = 24`. À adapter : ajouter une lecture à `t = 13` (aucun PV
  perdu) pour le critère « rien ne touche avant le tick 12 ».
- **Nouveau** `flashEvasionConsumesOnlyTheEvadedBeams`, ou la variante épées
  (critère d'esquive du PM). Voir le GT d'esquive commun plus bas.

---

## 4. `light_shaft_of_divine_punishment` — Rayon du châtiment divin

- **Nom** : fr « Rayon du châtiment divin » ; en « Light Shaft of Divine
  Punishment » (clés existantes). **Place** : 4ᵉ, inchangée.
- **Ce qui change et pourquoi** : la colonne passe à 2,6 blocs de large
  (réf. §4 : 2,5 à 3) et à 44 de portée ; elle suit le rythme filet →
  gonflement → tenue → filament (substitut LR) ; la tranchée est étalée sur la
  tenue et ne creuse plus sous les pieds du lanceur ; les dégâts passent de 38
  à 42. **Valeurs provisoires** : aucune image de Patry (cahier, risque 1).

### Charge (inchangée)

`builder.charge(28)`, seuil de 45 %, charge interruptible par un dégât
(`interruptibleCharge`). Le coût de 85 est payé à la libération.
`chargeTick` envoie l'orbe grandissante toutes les 3 ticks. Le PNJ, qui n'a
pas de charge `SpellCaster`, garde **23 ticks** de charge dans le sort
(`R = 23`). Pour le joueur, **R = 0** au lieu de 5 : la charge a déjà eu lieu
dans `SpellCaster`, et le gonflement commence dès la libération.

### Déroulé après la libération (22 ticks)

| t − R | Phase | Serveur | Paquets et entités |
| --- | --- | --- | --- |
| 0 | Filet | `LightBeamEvent` posté **une fois** ; origine, direction et source stockées dans le `Cast`. S'il est annulé, le sort s'arrête | `spawn(SHAFT, origine, direction, 1, stretchTo(SHAFT, 44), 22)`, `RING` 2,4, son `light.shaft.release` |
| 0–3 | Gonflement (4) | — | `RAY` 0,3 → 1,3 (le client fait gonfler la colonne) |
| 4 | Plein | **Toucher unique** : `beam(origine, direction, 44, largeur 1,3)`, jusqu'à 12 cibles | `RAY` 1,3, `screenFx` actuel (30 blocs, local), son `light.shaft.impact` |
| 4, 5, 6 | Tenue (8, de 4 à 11) | Tranchée découpée en 3 tiers, un tiers par tick | — |
| 7 | Tenue | `crater` 5,0 × 4,0 au point d'impact | `IMPACT` 2,0 |
| 12–16 | Filament (5) | — | Client : filament fin qui s'efface |
| 17–21 | Retombée (5) | — | Poussière ; fin à `t − R = 22` |

### Effet et toucher

- **Zone** : colonne droite de 2,6 blocs (boîte des cibles gonflée de 1,3),
  44 blocs, arrêtée par le premier bloc opaque. Une cible décalée de 1,2 bloc
  de l'axe est touchée (1,2 ≤ 0,3 + 1,3). Un mur d'obsidienne arrête le toucher
  (test conservé).
- **Dégâts** : 42 en un seul coup (× `scaledDamage` : la charge pleine monte à
  ×1,75 pour le joueur). Un seul coup, sans `cappedHurt`. Une cible qui entre
  dans la colonne pendant la tenue n'est pas touchée.
- **Renvoi** : `LightBeamEvent` reste le point d'accroche ; sa source, son
  origine et sa direction servent au toucher **et** à la tranchée. Aucun
  miroir n'est ajouté.
- **Interruption** : un dégât pendant la charge annule le sort sans coût
  (test conservé). Après la libération, **seulement avant le toucher**
  (`t − R < 4`), un dégât arrête le sort (mana déjà payé, comme aujourd'hui).
  Après le toucher, un dégât n'arrête plus la tranchée ni l'effet.
  Implémentation : `interrupt` ne retire un `SHAFT` que si `cast.age < R + 4`.
- **Lanceur** : `committed` pendant toute la durée, donc immobile sans dash,
  ce qui donne une fenêtre de punition de 22 ticks. Il reste parable et
  esquivable si D3 est accepté.
- **Destruction** (sous `light.beamTrench`) :
  - **Tranchée** : du point `origine + dir × 2` (pour ne pas creuser sous le
    lanceur, ce que fait le code actuel) jusqu'à `impact − dir × 3` (le cratère
    final couvre la fin). Elle est découpée en 3 tiers, aux ticks 4, 5 et 6.
    Chaque tiers pose des `pitNow` 2,8 × 2,8 tous les 2 blocs, centrés
    **1 bloc sous l'axe**, pour qu'un tir horizontal à hauteur de main laboure
    le sol sur environ 2 blocs de profondeur. Au plus
    `⌈39 / 2⌉ + 1 = 20` petits cratères, environ 7 par tick, soit environ
    330 blocs par tick sans mise à jour des voisins, bien sous les 8 ms.
  - **Cratère final** : `crater` 5,0 × 4,0 au point d'impact, à `t − R = 7`
    (1 chantier).
  - Si l'impact est à moins de 5 blocs, le cratère final peut atteindre le
    lanceur. C'est voulu (fidèle à l'animé) ; la portée minimale du PNJ est 9.
  - Sans destruction : la colonne, les dégâts et les effets sont identiques,
    sans bloc retiré.

### Autorité

Le serveur gère la charge, le seuil, le coût, l'événement de renvoi, le
toucher, l'interruption et la tranchée. Le client affiche la sphère, le
rythme de la colonne d'après l'âge de `LightEffectEntity`, la poussière de
la tranchée et le cratère.

### Équilibrage

C'est le coup lourd du kit : 42 en un coup, 85 de mana, 200 ticks de
recharge, une charge visible de 28 ticks et 22 ticks d'immobilité. Le
rapport dégâts/mana (0,49) est le plus faible des quatre attaques, compensé
par le burst et la destruction.

- **Animation** : la sphère est tenue **à deux mains** pendant la charge,
  puis les deux bras se poussent en avant à la libération. La pose est tenue
  pendant 12 ticks, puis relâchée sur la retombée.
- **VFX** : une sphère blanche entre les mains qui grossit, puis une colonne
  droite de 2,6 blocs qui part en filet, gonfle en 4 ticks, tient, se réduit
  en filament et laisse un sillon de poussière brun clair.
- **Sons** : `light.shaft.charge` (boucle de charge), `light.shaft.release`,
  `light.shaft.impact`.

### GameTests

- `chargedShaftConsumesManaAndHits`, `playerDamageEventCancelsTheShaftCharge`
  et `anOpaqueWallStopsTheShaft` (**conservés**). La libération a lieu à 18,
  la vérification à 33 ; le toucher tombe à 22.
- **Nouveau** `shaftHitsATargetOffsetFromTheAxis` : la cible est décalée de
  1,2 bloc latéralement, avec une charge pleine. Attendu : PV perdus et
  85 de mana payés.
- **Nouveau** `aShaftBelowHalfChargeDoesNothing` : libération à 10 ticks de
  charge (36 %). Attendu : rien n'est lancé, ni mana ni recharge consommés.

---

## 5. `healing_ray_of_light` — Rayon de soin

- **Nom** : fr « Rayon de guérison » ; en « Healing Ray of Light » (clés
  existantes). **Place** : 5ᵉ, inchangée.
- **Ce qui change et pourquoi** : rien côté serveur, sauf le nettoyage de
  l'effet à l'interruption. L'orbe unique devient un essaim de perles
  convergentes (réf. §5). Aucune destruction (décision du lot). **Valeurs
  provisoires** (aucune image de Patry).

### Déroulé (serveur : 36 ticks, de 0 à 35 ; client : 42)

| t | Phase | Serveur | Paquets et entités |
| --- | --- | --- | --- |
| 0–7 | Apparition des perles (8) | — | `spawn(HEAL, pieds, (0, 0, 1), 1,15, 1, 42)` : la durée de vie passe de 36 à **42**, pour laisser au client 6 ticks de dispersion. Son `light.heal.chime` |
| 0, 5, …, 35 | Pulsations | `ORB` 1,1 au torse | — |
| 10, 15, 20, 25, 30, 35 | 6 soins | `heal(min(dégâts / 6, 3,7 % vie max))`, comme aujourd'hui | — |
| 36–41 | Dispersion (6) | Le sort est fini | Client seulement |

Le sort s'arrête aussi à vie pleine (inchangé).

- **Interruption** : un dégât arrête le sort (`committed`, inchangé). **Nouveau** :
  le `Cast` garde l'entité `HEAL` créée, et `stop` la retire (`discard`) quand
  un soin est interrompu, pour que les perles ne continuent pas à converger
  après la coupure. `LightEffectEntity.spawn` renvoie aujourd'hui `void` : le
  faire renvoyer l'entité, ce qui ne casse aucun appel existant.
- **Cible** : soi uniquement. Aucune interaction avec les entités ou les
  projectiles.
- **Autorité** : le serveur décide des soins, de l'interruption et du coût ;
  le client affiche les perles.
- **Équilibrage** : inchangé. 6 soins de 4,5 au plus (dégâts de base 27, × la
  progression pour le joueur), plafonnés à 3,7 % de la vie maximale. C'est la
  fenêtre de punition la plus longue du kit (36 ticks, immobile).
- **Animation** : la main libre se tend vers le torse pendant 35 ticks, en
  posture basse et immobile.
- **VFX** : un essaim de petites perles dorées qui convergent vers le corps
  sur environ 1 bloc de rayon, avec une lueur douce sans éclat, puis se
  dispersent.
- **Sons** : `light.heal.chime` (les pulsations peuvent le rejouer plus bas).

### GameTests

- `lightHealingTakesTimeAndCommitsTheCaster` et `damageInterruptsNpcHealing`
  (**conservés**, minutage inchangé).
- **Nouveau**, dans le GT de destruction : aucun bloc de la dalle ne change
  pendant le soin.

---

## GameTests communs

### Esquive (critère du PM)

`lightSwordsEvasionIsPerBlade` : la cible est Julius (`WIZARD_KING`) et le
lanceur Patry (`LEGEND`), soit 85 % de chance d'esquive par coup. Réserve
pleine au départ ; dès que `CombatEvasion.reserve(cible) <
maxReserve(cible)`, le test appelle `exhaust` à chaque tick. Attendu : au
moins une esquive (réserve entamée) **et** une perte de PV, faite par les
lames tirées après le délai de grâce. Sans esquive parmi les six premières
lames, l'échec a une probabilité d'environ 0,15⁶ ≈ 10⁻⁵.

### Destruction confinée

Un GT par technique offensive, **chacun dans son propre batch**, sur une
**dalle de terre** (voir D4), avec un joueur factice comme lanceur,
`bcSpellDestruction = true` et `destructionScale = 1`. Les tirs visent la
dalle :

1. **Rayon et volume obtenus** : compter les blocs retirés autour de chaque
   point d'impact et les comparer au tableau D4 (rayon ±1 bloc).
2. **Pas de butin** : aucune `ItemEntity` dans la boîte 20 ticks après la fin.
3. **Anastasis** : `BlockHistory.rewind(level, centre, rayon + 1, âge)` ;
   la dalle redevient identique bloc pour bloc.
4. **Règle désactivée** : `bcSpellDestruction = false`, la dalle est
   inchangée et la perte de PV de la cible est égale à celle du même tir
   avec la règle active.
5. **PNJ** : Patry PNJ avec `bossDestruction = false`, aucun bloc ne change.
6. **Coût par tick**, pour le rayon : deux rayons lancés le même tick
   retirent exactement deux fois le nombre de blocs d'un rayon isolé. Le
   temps lu dans `Destruction` (horloge `CLOCK`, à exposer en lecture pour le
   test) reste ≤ `destructionMillisPerTick` + 1 ms à chaque tick.

Les GT de portée longue (fouet à 17 blocs, rayon à 44) sortent de la
structure `platform` (9 × 6 × 9). Ils restent seuls dans leur batch, comme
tous ceux de `LightMagicTests`, et posent leurs blocs hors de la structure
puis les retirent.

## Récapitulatif pour les rôles suivants

| Technique | Durée (ticks) | Coups | Dégâts / coup | Max cible | Chantiers | `pitNow` | Volume Blender demandé |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Épées | 28 | 8 (t 10 → 24, pas de 2) | 6 | 48 | 0 | ≤ 16 | lame 丰 de 2 blocs, 3 gardes |
| Fouet | 28 | 3 (t 5, 12, 19) | 6 | 18 | 1 | ≤ 12 | segment de ligne et manche |
| Éclair | 30 | 5 (t 14 → 26, pas de 3) | 8 | 40 | 5 | 0 | orbe de 0,5, goutte, bande de 1 bloc |
| Rayon | 22 après libération (+ 23 de charge pour le PNJ) | 1 (t − R = 4) | 42 | 42 | 1 | ≤ 20 | sphère de 0,9, colonne de 2,6 |
| Soin | 36 serveur, 42 client | 6 soins | ≤ 4,5 | — | 0 | 0 | perle (instanciée) |

## Écarts et points à valider

1. **Chaîne de `pitNow` au lieu de `trench`** pour le fouet et le rayon (D4).
   C'est une décision du Skills Designer ; elle fait respecter le plafond de
   24 chantiers et le budget en temps.
2. **Dalle de terre au lieu de pierre** pour les GT de destruction (D4). Sans
   cela, le critère « ±1 bloc » est inatteignable avec `crater`.
3. **Rayon parable et soumis au délai de grâce** : correction de
   `committed` → `ultimate` à trois endroits de `CombatEngine` et
   `CombatEvasion` (D3). **Validation humaine requise.**
4. **Multi-coup réel** (D2) : en pratique, les épées et l'éclair font
   nettement plus de dégâts qu'aujourd'hui (9 → jusqu'à 48 ; 13 → jusqu'à 40),
   même si les totaux théoriques bougent de moins de 10 %. **À valider en duel
   contre Julius** (équilibrage, décision humaine).
5. **Rayon du joueur : R = 0 au lieu de 5** (le toucher arrive 4 ticks après
   la libération au lieu de 5).
6. **Soin : durée de vie de l'effet 42** et retrait à l'interruption.
7. Rien n'impose de passer le protocole à `15` du côté de la conception.
