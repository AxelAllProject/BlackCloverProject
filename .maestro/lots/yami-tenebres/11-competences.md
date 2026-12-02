---
type: reference
title: Lot yami-tenebres — conception des six compétences
created: 2026-11-30
tags:
  - lot
  - yami
  - competences
related:
  - '[[00-cahier-des-charges]]'
  - '[[10-modele]]'
  - '[[demande]]'
---

# Lot `yami-tenebres` — compétences

Conception seule. **Aucun fichier du mod modifié, rien de compilé ni testé.** Les valeurs sont des
valeurs initiales à mesurer en client (Q6). Les identifiants, l'ordre et les ticks font référence
pour les rôles suivants (C13, C25).

## Vue d'ensemble

| Index | Identifiant | Nom fr / en | Rôle | Mana | Recharge | Charge | Contact |
| --- | --- | --- | --- | ---: | ---: | ---: | --- |
| 0 | `dark_cloaked_slash` | Taillade voilée de ténèbres / Dark Cloaked Slash | **Distance**, harcèlement | 20 | 30 | — | tick 5 |
| 1 | `death_thrust` | Estoc mortel / Death Thrust | **Corps à corps**, engagement | 32 | 80 | — | tick 9 |
| 2 | `ki_perception` | Perception du ki / Ki Perception | **Contre**, défense | 30 | 260 | — | immédiat ; riposte au tick 4 après l'esquive |
| 3 | `black_hole` | Trou noir / Black Hole | **Zone**, regroupement | 45 | 240 | — | ouverture tick 8, implosion tick 44 |
| 4 | `black_moon` | Lune noire / Black Moon | **Domaine**, antimagie | 60 | 640 | — | tick 16 |
| 5 | `dimension_slash` | Taillade dimensionnelle / Dark Cloaked Dimension Slash | **Ultime**, exécution en ligne | 95 | 760 | 40 ticks | tick 10, fermeture tick 22 |

Recharges et durées en ticks. Aucun sort n'utilise le Temps stocké. Les six sorts se paient au
niveau 1 (100 de mana par défaut), mais l'ultime laisse alors presque rien. Kit nouveau : l'ordre
ci-dessus est définitif, tout ajout se fera en fin de liste.

Origine : les quatre thèmes viennent de la demande ; `black_hole` et la taillade à distance
complètent le kit. Les [pages ComicBook sur Death Thrust](https://comicbook.com/anime/news/black-clover-yami-spell-dark-magic-death-thrust-manga-spoilers)
et [Black Moon](https://comicbook.com/anime/news/black-clover-yami-timeskip-strength-black-moon-manga/)
ont été lues. Elles décrivent un estoc à zone de mana condensée en un point, qui finit « en canon »,
et une sphère noire dans le ciel (Trou noir + zone de mana) qui annule la magie d'un adversaire.
Les pages du wiki Fandom n'ont **pas** pu être lues (HTTP 402). La coupe qui traverse les murs, la
fermeture différée et toutes les valeurs sont des **adaptations** de jeu.

## Règles communes

### Temps et phases

- `tick 0` : premier passage de `LevelTickEvent` (phase END) après l'acceptation du sort par
  `SpellCaster`. Un compteur par lancer, comme `LightCombat.Cast.age`. « Contact tick N » : aucun
  dégât aux ticks 0 à N-1, dégâts résolus pendant le tick N. Les instants d'animation se lisent en
  secondes : `N / 20`.
- L'ultime compte ses ticks **depuis le relâchement**. Sa charge est un état de `ManaData`.
- **Engagé** : le lanceur ne peut ni lancer un autre sort, ni attaquer en mêlée, ni dasher. Il peut
  marcher. Les points d'accès constatés sont ceux qui testent `LightCombat.committed` :
  `SpellCaster.onCastPressed`, `CombatEngine.canAttack`, `GroundDash.eligible`. Prévoir une
  condition ténèbres à côté, sans modifier celle de la lumière.
- **Sortie** : tick où l'engagement cesse. Le clip peut continuer après, et toute action du joueur
  le remplace. C'est l'équivalent de l'annulation en récupération de la mêlée.

| Sort | Engagé (ticks) | Sortie | Durée conseillée du clip |
| --- | --- | --- | ---: |
| `dark_cloaked_slash` | 0–6 | 7 | 14 |
| `death_thrust` | 0–10 si l'estoc touche, 0–17 sinon | 11 ou 18 | 22 |
| `ki_perception` | aucun | — | 12 (entrée), 8 (esquive), 10 (riposte) |
| `black_hole` | 0–10 | 11 | 18 |
| `black_moon` | 0–17 | 18 | 28 |
| `dimension_slash` | charge, puis 0–15 | 16 | maintien en boucle, puis 26 |

### Autorité et dégâts

- **Serveur** : coûts, recharges, phases, visée, obstacles, déplacements, dégâts, absorption,
  esquive, destruction. **Client** : modèles, particules, poses, secousses, sons d'ambiance.
- Dégâts : `baseDamage()` surchargée avec la valeur de la fiche, puis `scaledDamage(ctx)`, puis
  `SpellUtil.hurt` (`INDIRECT_MAGIC`). Les statistiques, l'XP et les filtres existants s'appliquent.
  Ce type ne déclenche pas Mana Reinforcement (C17).
- Cibles : `TimeOffense.canHit(lanceur, cible)` (public : vie, spectateur, alliés, PvP, animaux
  apprivoisés), plus `isAttackable()`. Ne pas écrire un nouveau filtre.
- Ligne de vue : `level.clip` (COLLIDER) de la main ou du centre de l'effet jusqu'au centre de la
  cible, chunks chargés seulement. **Seule exception : `dimension_slash`.**
- Terrain : `Destruction` uniquement, rayon et profondeur multipliés par
  `BCConfig.DESTRUCTION_SCALE` comme dans `LightCombat.rupture`. Réserver `trench` aux cas de la
  fiche : 48 chantiers au plus par monde, une tranchée en occupe jusqu'à 19 et le surplus est
  ignoré sans erreur.
- Invulnérabilité vanilla : deux dégâts à moins de 10 ticks ne s'additionnent pas. Deux contacts
  d'un même sort sont donc à 12 ticks, et un sort lancé juste après un coup de mêlée n'ajoute que
  l'excédent. Aucune remise à zéro de `invulnerableTime` n'est prévue.
- Ces effets ne sont pas étendus aux PNJ : `npcUse()` reste `null` et `castNpc` renvoie `false`.

### Échecs et interruptions

- Refus par `SpellCaster`, sans dépense ni recharge : pas d'attribut, pas de grimoire lié, recharge,
  mana insuffisant, lanceur engagé.
- `cast` renvoie `false`, donc sans dépense : lanceur mort, spectateur, gelé (`TimeStop.isFrozen`)
  ou étourdi (`CombatEngine.isStunned`) ; visée ou trajet hors des chunks chargés ; sort déjà en
  cours ; plafond de 32 lancers par monde atteint. Les cas propres sont dans les fiches.
- **Viser le vide n'est pas un échec** : le coup part, coûte, et expose la récupération.
- **Gel du lanceur** : le lancer, la charge, la posture de ki, le trou noir et la Lune du lanceur
  prennent fin au prochain tick, **sans dégât ni implosion**. Mana et recharge restent dépensés
  comme pour la lumière. Une charge annulée ne coûte rien.
- **Dégât reçu** : interrompt la charge de `dimension_slash` (`interruptibleCharge()` vrai, règle
  déjà lue par `LightCombat.interrupt`) et la préparation de `black_moon` (ticks 0–15). Les autres
  sorts ne sont pas interrompus : c'est le poids de Yami.
- **Mort, déconnexion, dimension, changement de magie** : tout état disparaît, sans implosion ni
  fermeture (C18, Q1). Les effets visuels restants expirent seuls.
- Un sort lancé pendant un coup de mêlée remplace ce coup, règle déjà produite par
  `CombatEngine.tick` quand `canAttack` devient faux. Un sort lancé pendant un dash le coupe.

### Tempo, garde, clash, parade, dash

| Système | Règle pour les six sorts |
| --- | --- |
| Tempo | Ni gain, ni dépense, ni accélération : les ticks de sort sont fixes. La jauge continue de décroître. |
| Clash | Aucun : le clash n'oppose que deux coups de `CombatEngine`. |
| Garde | Sa réduction de 65 % ne couvre pas `INDIRECT_MAGIC` : elle ne réduit pas ces sorts. |
| Parade parfaite | Annule tout contact de sort venant de face. Elle n'étourdit pas Yami, car le dégât n'est pas physique. `SpellUtil.magic` place l'origine sur Yami : c'est lui que le défenseur doit regarder, même pour l'implosion ou la fermeture. |
| Dash | Interdit tant que Yami est engagé ou en charge ; permis dès la sortie. Aucun bonus de dash de lumière. |
| Juggle / projection | Aucune : recul vanilla (`knockback`, puis `hurtMarked`) sans appel à `CombatEngine`. |

### Interactions à ne pas contourner

- Boss et PNJ gardent leurs règles. Les recopier (`canHit`, résistance au recul) suffit.
- Les constantes de portée, de durée et de ticks vivent dans le code. Aucun réglage de configuration
  commune n'est demandé ; les réglages existants de secousse, particules et destruction suffisent.

## 0. Taillade voilée de ténèbres — `dark_cloaked_slash`

- **Effet** : Yami tranche à l'horizontale ; un croissant part droit vers le viseur. Aucun guidage.
- **Déroulé** : préparation ticks 0–4. Au tick 5, direction figée vers `aimPoint` et premier pas de
  l'onde. Vitesse 2,8 blocs/tick, 10 pas, portée 28. Largeur 3,2 (demi-largeur 1,6), demi-hauteur
  0,6. L'onde part de la main, ou du mur le plus proche si la main est dans un bloc.
- **Cibles** : entités vivantes traversées, une fois chacune, quatre au plus. Dégâts **14**, recul 0,7.
  À six blocs, le dégât tombe au tick 7.
- **Projectiles** : ignorés ; ce rôle revient à `black_moon`.
- **Obstacle** : l'axe s'arrête au premier bloc solide. Une cible derrière un mur n'est pas touchée.
- **Terrain** : un cratère au bloc touché, rayon 2,2, profondeur 1,4, résistance 7.
- **Comparaison** : moins de dégâts qu'un Chrono Blast (19 × 1,35, explosif, guidé, 18 mana) et que
  Croissant de l'aube (16, instantané, 24 mana) ; compensé par la largeur, la percée et l'absence
  de visée sur cible. Cadence voisine des Épées lumineuses (22 mana, 28 ticks).
- **Animation** : sabre ramené derrière la hanche, 4 ticks d'arrêt net, puis coupe large du buste
  au tick 5 et pied avant qui s'écrase.
- **VFX** : `dark_trail` à l'échelle 1, noir bordé de violet, qui laisse un sillage déchiré d'environ
  6 ticks ; éclats noirs au contact, entaille au mur.
- **GameTest** : `darkSlashPiercesTwoTargetsAndStopsAtAWall` — deux cibles alignées à 4 et 6 blocs
  sont intactes tant que le tick 5 n'est pas résolu, puis blessées une fois ; même scène avec un mur
  d'obsidienne : intactes.

## 1. Estoc mortel — `death_thrust`

- **Effet** : ruée courte et estoc à zone de mana condensée en un point ; l'excédent sort derrière
  la cible comme un coup de canon.
- **Déroulé** : préparation immobile ticks 0–5 (vitesse horizontale annulée). Ticks 6–8 : ruée dans
  la direction du regard figée au tick 5, 1,5 bloc/tick, 4,5 au plus. Chaque pas passe par
  `GroundMotion.clipStep`, avec appui requis si Yami est au sol. La ruée s'arrête à 1,6 bloc d'une
  cible. **Contact au tick 9.** Monté, en nage ou en lave : pas de ruée, l'estoc reste sur place.
- **Cibles** : pointe de 3,2 blocs (rayon 0,9) depuis les yeux : la cible la plus proche reçoit
  **28** dégâts et un recul de 2,2. Le souffle continue jusqu'à 8 blocs (rayon 1,2) : chaque autre
  cible, quatre au plus, reçoit 45 % et un recul de 1,0. Sans cible à la pointe, pas de souffle.
- **Projectiles** : aucun effet.
- **Obstacle** : un mur arrête la ruée, la pointe et le souffle.
- **Terrain** : si un mur arrête le souffle, cratère rayon 2,5, profondeur 2, résistance 9.
  Sinon une tranchée courte, rayon 1,4, profondeur 1, le long du souffle.
- **Récupération** : manqué, Yami reste engagé jusqu'au tick 17.
- **Comparaison** : trois fois `HEAVY` au sabre (9,24, 14 ticks) pour 32 mana et 80 ticks ; plus court
  mais plus rapide à armer que le Rayon du châtiment (38, 75 mana, 180 ticks).
- **Animation** : recul du bras et du buste, lame à l'œil, immobilité ; ruée genou plié ; extension
  complète au tick 9, tenue 2 ticks, puis arrachement de la lame.
- **VFX** : point noir qui aspire la lumière à la pointe (ticks 0–8), puis `dark_effect` `burst` à
  l'échelle 1,4 et colonne de ténèbres de 8 blocs ; forte secousse et arrêt sur image de 4 ticks.
- **GameTest** : `deathThrustWaitsForContactThenHitsAndPushes` — cible à 5 blocs intacte jusqu'au
  tick 8, blessée et repoussée au tick 9, lanceur avancé d'au moins 1 bloc ; un mur protège.

## 2. Perception du ki — `ki_perception`

- **Effet** : posture de **80 ticks** autour de Yami. Les **deux** premières attaques d'un être
  vivant sont esquivées, d'où qu'elles viennent, et la lame répond si l'attaquant est proche.
- **Attaque admissible** : sur `LivingAttackEvent`, montant positif, auteur vivant pour lequel
  `TimeOffense.isHostileTo(Yami, auteur)` est vrai, source sans `BYPASSES_INVULNERABILITY`, et
  `invulnerableTime` de Yami à 10 au plus, pour ne pas payer un coup déjà sans effet. Mêlée, projectile
  et sort comptent ; chute, feu et noyade non.
- **Esquive** : l'événement est annulé, une charge est consommée, pause de 10 ticks avant la
  suivante. Priorité `HIGH`, après la parade parfaite (`HIGHEST`) : une parade réussie ne consomme
  pas de charge. Yami se décale de 1,6 bloc sur le côté par `clipStep` avec appui, l'autre côté si
  le premier est fermé ; s'il n'y a pas de place, l'esquive tient sans déplacement.
- **Riposte** : **4 ticks** après, si l'auteur est vivant, à 4,5 blocs au plus et visible : **10**
  dégâts et recul 0,9. Différée, donc sans récursion entre deux Yami.
- **Pendant un sort ou une charge** : l'esquive annule l'attaque mais sans déplacement ni riposte.
  Elle protège donc la charge de l'ultime et la préparation de la Lune.
- **Gel, étourdissement** : pas d'esquive. Le gel ferme la posture, l'étourdissement la suspend.
- **Perception** : les êtres vivants hostiles à 20 blocs sont signalés **au seul lanceur**, murs
  compris, toutes les 10 ticks. C'est une information visuelle : ni effet `GLOWING` (visible de
  tous), ni bonus de dégâts. Le serveur choisit les entités, le client les dessine.
- **Fin** : 80 ticks, deux esquives, ou une interruption commune. Aucun engagement.
- **Comparaison** : la parade parfaite est gratuite mais frontale, de 4 ticks et étourdit l'attaquant en
  mêlée ; Grigora attrape sans limite de nombre en immobilisant Julius en charge. Ici : deux coups,
  360°, libre, longue recharge.
- **Animation** : entrée épaules basses, main sur la garde, tête immobile ; esquive de profil en 8
  ticks, la lame ne bouge pas ; riposte en coup court, contact à 4 ticks.
- **VFX** : anneau noir au sol qui se resserre, deux braises violettes pour les charges restantes,
  silhouettes de ki pour le lanceur seul ; l'esquive laisse une image noire, la riposte une petite
  entaille.
- **GameTest** : `kiPerceptionDodgesTwoHitsThenLetsTheThirdThrough` — trois attaques espacées de plus
  de 10 ticks : vie intacte aux deux premières, perdue à la troisième ; l'auteur proche perd de la
  vie 4 ticks après la première ; la chute blesse toujours.

## 3. Trou noir — `black_hole`

- **Effet** : ouvre une fente dans l'espace, qui attire les ennemis puis implose.
- **Déroulé** : point fixé au lancement, `aimPoint` à 18 blocs au plus, reculé de 0,6 bloc du mur
  touché. Préparation ticks 0–7, **ouverture tick 8**, attraction ticks 8–43, **implosion tick 44**.
  Yami est libre au tick 11.
- **Attraction** : rayon 6, ligne de vue depuis le centre, 0,16 bloc/tick² vers le centre, vitesse
  plafonnée à 0,45 bloc/tick, multipliée par `1 - KNOCKBACK_RESISTANCE`, moitié pour le tag `BOSSES`.
  Un dash permet d'en sortir. Les cibles gelées ne bougent pas. Aucun dégât pendant cette phase.
- **Implosion** : rayon 3,5, ligne de vue, **18** dégâts, recul 1,3 vers l'extérieur, huit cibles au plus.
- **Projectiles et objets au sol** : aucun effet.
- **Limites** : un trou par lanceur. Échec sans dépense si le précédent est ouvert ou si le point est
  hors des chunks chargés ou de la bordure. Il ne suit pas Yami.
- **Terrain** : à l'implosion seulement, cratère rayon 5, profondeur 3, résistance 8.
- **Comparaison** : moins de dégâts que Burst (24 × 1,35, rayon 8,5, 30 mana) et Couronne (23, rayon
  5,5, 46 mana) ; la valeur est dans le regroupement et l'annonce de 36 ticks à distance.
- **Animation** : main libre ouverte vers le point, doigts qui se referment, garde basse ; contact à 8.
- **VFX** : `dark_rift` `open` au tick 4 (son temps fort, 4 ticks plus tard, tombe à l'ouverture), puis
  `dark_effect` `idle` à l'échelle 2,5, filaments aspirés, sol qui s'étire ; silence visuel de 2 ticks
  avant `burst` à l'implosion (démarrer l'effet au tick 42).
- **GameTest** : `blackHolePullsThenImplodes` — cible à 4 blocs du centre : rapprochée et intacte au
  tick 40, blessée après le tick 44 ; une cible derrière un mur n'est ni attirée ni blessée ; la mort
  du lanceur supprime l'implosion.

## 4. Lune noire — `black_moon`

- **Effet** : une lune de ténèbres se lève au-dessus de Yami et le suit. Son domaine étouffe la magie
  adverse et renforce la sienne. **Aucun dégât direct.**
- **Déroulé** : préparation ticks 0–15, **lever au tick 16**, durée **160 ticks**, rayon **12** autour
  de Yami, toute hauteur comprise dans la sphère. Yami est libre au tick 18.
- **Puissance** : `MagicAttribute.powerFactor` vaut 1,2 tant que la Lune est levée, appliqué par
  `SpellUtil.hurt` au moment du dégât. La portée ne change pas.
- **Étouffement** : sur `LivingHurtEvent`, les dégâts `MAGIC` et `INDIRECT_MAGIC` reçus **par Yami**
  d'un auteur hostile situé dans le domaine sont multipliés par 0,65. Les alliés n'en profitent pas.
- **Absorption** : un `Projectile` hostile (auteur vivant, `isHostileTo`) qui entre dans le domaine
  est supprimé à 4 blocs ou moins de Yami, huit par tick au plus. Jamais supprimés : `ThrownTrident`
  (vitesse annulée, il tombe), `ThrownEnderpearl`, `FishingHook`, les projectiles gelés, sans
  auteur, ou ceux de Yami. Une flèche absorbée est perdue pour son tireur.
- **Rayons de lumière** : sur `LightBeamEvent`, le Rayon du châtiment divin est annulé si son lanceur
  est hostile et si l'origine est dans le domaine. Les autres techniques de lumière et les orbes du
  temps n'ont pas ce point d'accroche : elles passent, seuls leurs dégâts sur Yami sont étouffés.
  Les kits de Julius et de Patry ne sont pas modifiés.
- **Échec** : Lune déjà levée. **Interruption** : tout dégât réel en préparation ; le coût est perdu.
- **Terrain** : aucun. **Deux Lunes** adverses s'appliquent chacune à leur porteur.
- **Comparaison** : remplace le rôle défensif d'Anastasis (80 mana, 600 ticks, dôme fixe qui dissout
  et restaure) par un domaine mobile, offensif et sans soin. Le 1,2 est le bonus à surveiller avec
  l'ultime.
- **Animation** : sabre levé à la verticale, l'autre main sur la garde ; abaissement lent, arrêt net
  au tick 16, puis relâchement de la garde.
- **VFX** : `dark_effect` `idle` à l'échelle 4 à 8 blocs au-dessus de Yami, éclipse violette, ombre
  circulaire au sol de rayon 12, lumière basse **sans** assombrir l'écran ; chaque projectile absorbé
  file en filament vers la Lune.
- **GameTest** : `blackMoonAbsorbsArrowsAndDampensMagic` — avant le tick 16 une flèche hostile touche ;
  après, elle est supprimée sans dégât ; un trident reste une entité vivante ; à invulnérabilité
  épuisée, un même dégât magique hostile retire moins de vie avec la Lune que sans ; le facteur
  revient à 1 à la fin.

## 5. Taillade dimensionnelle — `dimension_slash` (ultime)

- **Effet** : Yami fend l'espace. La coupe traverse tout, puis la fente se referme et mord de nouveau.
- **Charge** : 40 ticks, **50 % au moins** (20 ticks) ; en dessous, `cast` renvoie `false`, sans
  dépense. La charge amplifie les dégâts de 37,5 % à 75 % (`scaledDamage`). Interrompue par tout
  dégât réel.
- **Déroulé** : direction figée au relâchement. Préparation ticks 0–9 avec Lenteur vanilla (niveau 4,
  12 ticks, retirée si le sort est annulé). Origine figée et **coupe au tick 10**. La fente reste,
  immobile, et se **ferme au tick 22**. Yami est libre au tick 16. Dégâts reçus ou mort après le
  relâchement : seule la mort, le gel ou une règle commune supprime la suite.
- **Géométrie** : segment de 36 blocs, tronqué aux chunks chargés. Plan vertical : demi-épaisseur
  1,5 à la coupe et 2,5 à la fermeture ; demi-hauteur 2,5 perpendiculaire à la direction. Si Yami
  vise presque à la verticale, prendre son orientation horizontale pour le plan.
- **Dégâts** : coupe **38**, recul 1,6 de part et d'autre du plan ; fermeture **19**, recul 0,8 vers le
  plan. Seize cibles au plus par contact. Les 12 ticks d'écart dépassent l'invulnérabilité.
- **Murs : exception annoncée à C14.** Ni la coupe ni la fermeture ne testent de ligne de vue. La
  contrepartie est l'annonce : 20 ticks de charge au moins, puis 10 ticks de direction figée.
- **Terrain** : au tick 10, une tranchée sur le segment, rayon 2,4, profondeur 4, résistance 12 ; la
  destruction ne conditionne pas les dégâts. Protections et blocs incassables sont gérés par
  `Destruction`. La fermeture ne creuse pas.
- **Projectiles** : aucun effet. **Parade** : possible, de face vers Yami, à chaque contact.
- **Comparaison** : au niveau 1, charge pleine, les deux contacts valent 66,5 + 33,3, soit environ
  100 en ligne étroite (120 sous la Lune). Cataclysm vaut 75,6 au centre de sa configuration, avant
  charge et découpage en vagues, sur un rayon de 26 ; il demande 55 Temps stocké et 900 ticks.
  Les Flèches du jugement sont plafonnées à 42 par cible pour 115 mana et 440 ticks.
- **Animation** : charge en garde haute à deux mains, tremblement croissant ; au relâchement, la lame
  descend derrière l'épaule, arrêt de 4 ticks, coupe verticale complète au tick 10 jusqu'au sol,
  corps immobile jusqu'à la sortie.
- **VFX** : lame voilée qui grandit avec la charge, air aspiré ; au tick 6 un filet noir, au tick 10
  `dark_rift` ouvert (faire partir `open` au tick 6) répété sur la ligne, échelle 1,35, bords violets,
  éclats d'espace ; fermeture au tick 22 en claquement, flash très court, secousse maximale du kit.
- **GameTest** : `dimensionSlashCrossesWallsAndClosesTwice` — aucune perte avant le tick 10, une
  première perte au tick 10 **derrière un mur d'obsidienne**, une seconde au tick 22 ; une charge de
  moins de 20 ticks ne dépense rien ; un dégât pendant la charge l'annule.

## GameTests transversaux

Le gabarit `platform` fait 9 × 6 × 9 : les portées longues se vérifient à courte distance. Un joueur
factice suffit (`FakePlayerFactory`), comme `LightMagicTests.shaft`. Ne pas comparer à une valeur
absolue de dégâts : statistiques, armure et difficulté la changent. Préférer « perte » et « aucune
perte », ou deux mesures dans les mêmes conditions.

| Critère | Test attendu |
| --- | --- |
| C11 | Les six sorts par `SpellCaster` : mana perdu et recharge posée égaux au tableau ; l'ultime par appui puis relâchement. |
| C12 | Pour un sort direct et l'ultime : mana insuffisant, recharge, sans grimoire ; mana et recharge inchangés. |
| C13 | `death_thrust` et `dimension_slash` mesurés autour de leur contact, avec un tick de marge de déclenchement du test. |
| C15 | Gel au tick 3 de `death_thrust` et pendant `black_hole` : aucun dégât, aucune implosion. |
| C16 | `dark_cloaked_slash`, `death_thrust`, `black_hole`, `dimension_slash` creusent à `true` et pas à `false` ; `ki_perception` et `black_moon` ne creusent jamais. |
| C17 | Le mana perdu par un sort qui touche est celui du sort seul. |
| C18 | Posture, trou noir et Lune vides après chaque transition ; `powerFactor` revenu à 1. |

## Katana `yami_katana` (Q3)

Défaut du cahier des charges retenu : onglet créatif, et matérialisation identique à celle de Patry —
clic droit accroupi, grimoire lié en main secondaire, main principale vide, **18 mana**, pause de
60 ticks, refus si le joueur en possède déjà un. Objet `SwordItem(Tiers.DIAMOND, 3, -2.4f)`, même
profil que `light_sword` : le choix de Yami n'améliore pas la mêlée. Le combo d'épée est inchangé.
Les sorts **n'exigent pas** l'objet : la lame apparaît pendant le sort.

## Ce que les rôles suivants doivent savoir

- **Animation** : les ticks de ce document priment. Le rig est gaucher à l'écran (voir
  `10-modele.md`). Aucun clip ne translate la racine à l'horizontale : la ruée est faite par le serveur.
- **VFX** : données à transmettre — début de préparation, contact, fin, et pour `ki_perception` la
  liste des entités, au lanceur seul. Tout effet doit rester lisible sans particules ni secousse.
- **Développeur Java** : pas de second système ; un service de phases unique pour les ténèbres.
  Nettoyage par `onUnequipped` et par les événements de mort, déconnexion, dimension et déchargement.
- **PM** : `Dark Cloaked Dimension Slash` et `Death Thrust` sont des noms cités par la demande ;
  l'intitulé officiel français n'a pas été recherché.

## Non vérifié

- Équilibrage, fluidité et lisibilité : rien n'a été joué.
- Vitesse d'attraction de `black_hole` sur un joueur réel avec latence.
- Coût serveur d'une tranchée d'ultime simultanée à d'autres destructions.
