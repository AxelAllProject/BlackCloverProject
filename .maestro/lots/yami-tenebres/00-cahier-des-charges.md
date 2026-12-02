---
type: reference
title: Lot yami-tenebres — cahier des charges
created: 2026-11-30
tags:
  - lot
  - yami
  - tenebres
related:
  - '[[demande]]'
  - '[[MAESTRO]]'
---

# Lot `yami-tenebres` — cahier des charges

Aucune question n'empêche d'écrire des critères vérifiables. Deux points sont à lire avant de
commencer : **Q1** (défaut de sauvegarde, à valider avant le Dev Java) et **Q2** (l'os `katana`
existe déjà, à lire avant Blockbench). Voir « Risques et questions ouvertes ».

Les constats sur le code et les ressources viennent d'une lecture du dépôt au commit `9dc50fc`.
Rien n'a été compilé, testé ni lancé à cette étape.

## Demande

La demande complète et les réponses obtenues sont dans [demande.md](demande.md), qui fait foi.
Résumé : un personnage jouable Yami Sukehiro, magie des ténèbres, six compétences, au rendu
destructeur, rapide et dynamique. Anticipation avant la frappe, poids des coups, impacts lourds,
traînées et fentes qui déchirent l'espace.

## Nature du lot

Personnage complet : modèle, compétences, animations, effets et intégration.

Le joueur qui choisit le grimoire de ténèbres devient, à l'écran, un Yami au katana dont chaque
sort s'annonce, frappe lourdement et laisse une entaille noire dans l'espace.

## Rôles concernés

| Rôle | Concerné | Raison |
| --- | --- | --- |
| Blockbench | Oui | Le katana dégainé n'existe pas, et les modèles des sorts de ténèbres sont à créer. |
| Skills Designer | Oui | Les six compétences sont à concevoir ; seuls leurs thèmes sont donnés. |
| Animation | Oui | Le modèle n'a que `idle`, `walk`, `air` et `dash` : aucun clip de combat. |
| VFX | Oui | Les traînées, fentes et impacts de ténèbres forment un langage visuel absent du dépôt. |
| Développeur Java | Oui | Attribut, sorts, entité, objet, apparence, réseau, configuration et GameTests. |
| QA | Oui | Nouveau protocole, nouveau kit et rendu du joueur : régression possible sur Julius et Patry. |

Les tâches « Correctifs » et « Validation finale du PM » restent dans le pipeline.

## Le modèle : ce qui change, ce qui est repris

### Pourquoi il change

`yami_sukehiro` possède **déjà** un os `katana`, dans le `.bbmodel` et dans le `.geo.json`. Il est
enfant de `body`, à la hanche, et contient trois cubes : fourreau, poignée et garde. Ce katana
rengainé suit le torse. Il n'a pas de lame et ne peut pas suivre la main. Aucun clip de combat
au sabre ne peut donc être joué avec le modèle actuel.

La demande « ajouter un os `katana` » est interprétée ainsi, sous réserve de **Q2** :

- l'os `katana` existant est **conservé**, avec son nom, son parent et son pivot : c'est le
  fourreau à la hanche ;
- un os **`weapon`**, enfant de `arm_right`, porte la lame dégainée, sa garde et sa poignée. Ce
  nom est celui que tous les clips de `physical_combat.animation.json` animent déjà ;
- la poignée et la garde du katana rengainé peuvent passer dans un os enfant de `katana`
  (`katana_hilt`), pour que le rendu les masque quand la lame est en main. Le fourreau reste
  dans `katana`. Aucun autre cube ne change d'os.

### Repris sans changement

- Os `root`, `body`, `head`, `arm_right`, `arm_left`, `katana`, `leg_right`, `leg_left` : noms,
  parenté et pivots.
- Clips `animation.idle`, `animation.walk`, `animation.air` et `animation.dash` : ils n'animent
  ni `katana` ni `weapon` et doivent rester identiques.
- Résolution UV logique 64 × 64, image de 256 × 256 pixels, cubes existants. La texture peut
  recevoir des pixels dans une zone libre ; les UV existants ne bougent pas.

**Décision (C23)** : la lame est découpée en deux os, `blade_base` et `blade_tip`, enfants de
`weapon`, en plus de `weapon` et de `katana_hilt`. Validé par l'utilisateur ; les noms repris
ci-dessus restent inchangés.
- Chemins `blockbench/yami_sukehiro.bbmodel`, `geo/yami_sukehiro.geo.json`,
  `animations/yami_sukehiro.animation.json`, `textures/entity/yami_sukehiro.png`.

### Grimoire

`yami_grimoire` est **vérifié, pas modifié**. Il fournit `animation.idle`, `animation.open`,
`animation.pages` et `animation.close`, et sa texture est dans `textures/item/`.

## Périmètre

**Inclus** :

- **Magie** `blackclover:dark` (`YamiMagic`), offerte aux joueurs, avec **exactement six sorts**.
  Au minimum une distance, un corps à corps, une zone et une ultime. Les six rôles de gameplay
  sont distincts. Thèmes de départ : Death Thrust, Dark Cloaked Dimension Slash, Black Moon et
  perception du ki. Le Skills Designer fixe les noms, les valeurs et l'ordre.
- **Personnage** `blackclover:yami_sukehiro` dans `RpgCharacters`, lié à cette magie.
- **Objet** `blackclover:yami_katana` : arme tenue, reconnue par `CombatStyle.SWORD`, modèle et
  texture d'objet, onglet créatif, façon de l'obtenir fixée par le Skills Designer.
- **Entité visuelle** `blackclover:dark_effect`, sur le modèle de `LightEffectEntity` : aucune
  collision ni aucun dégât, non sauvegardée.
- **Modèles** : lame dégainée sur Yami, objet katana, et formes de ténèbres (traînée, fente).
- **Grimoire** : rendu flottant, en main et en inventaire avec le modèle `yami_grimoire`.
- **Apparence A** : le modèle GeckoLib de Yami remplace le skin du joueur, pour lui et pour les
  autres, avec un paquet réseau et un réglage client pour le couper.
- **Apparence B** : animations de combat par Player Animator, avec le katana en main. C'est
  aussi l'affichage quand l'apparence A est coupée.
- **VFX** côté client et le paquet d'effets nécessaire.
- **Textes** `fr_fr.json` et `en_us.json`, **GameTests**, et mise à jour de
  `docs/ARCHITECTURE.md` et `docs/RPG.md` (catalogue, protocole).

**Exclu** :

- Le PNJ Yami, son œuf, son profil `RpgNpcDefinition` et `castNpc` pour ses sorts : lot ultérieur.
- Les combinaisons avec Nacht ou Ichika (Kids' Playground, Doppelganger, Walpurgis Night).
- L'ultime de Licht et tout ce qui touche à `licht-ultime-jugement`.
- Tout autre `.bbmodel`, le modèle `yami_grimoire`, et les kits Julius, Patry et Épée.
- Les valeurs, timings et clips partagés de mêlée (`CombatStyle`, `physical_combat`,
  `grammar_combat`). Yami utilise le combo d'épée tel quel.
- La persistance des recharges, la généralisation de l'apparence aux autres personnages et les
  défauts déjà listés dans `docs/KNOWN_ISSUES.md`.
- Toute migration de Minecraft, Forge ou Java, et toute nouvelle dépendance.

## Contraintes techniques

### Systèmes à réutiliser

| Besoin | Existant à reprendre | Point d'attention constaté |
| --- | --- | --- |
| Attribut | `MagicAttribute`, `MagicAttributes` | `grimoireModel()` vaut `dark_grimoire` par défaut : le redéfinir en `yami_grimoire`. |
| Nettoyage | `MagicAttribute.onUnequipped` | Ne couvre pas la mort, la déconnexion ni la dimension : événements à ajouter. |
| Sorts | `Spell`, `SpellCaster`, `ManaData` | Aucun système parallèle. `baseDamage()` est surchargeable comme dans `LightMagic`. |
| Phases de sort | `LightMagic` / `LightCombat` | `SpellCaster.onCastPressed` teste `LightCombat.committed` en dur : prévoir l'équivalent ténèbres. |
| Dégâts et visée | `SpellUtil` | Respecter les filtres PvP et d'alliés et la séparation magie / renforcement de mêlée. |
| Terrain | `magic/Destruction` | Soumis à `bcSpellDestruction` et `effects.spellDestruction` ; blocs inscrits dans `BlockHistory`. |
| Arrêt du temps | `TimeStop.isFrozen` | Un lanceur gelé n'avance pas ses phases et n'inflige rien. |
| Grimoire en main | `ClientRenderers.grimoireItemRenderer` | Choix binaire lumière / temps : sans ajout, Yami affiche le grimoire de Julius. |
| Poses d'épée | `SwordPlayerAnimation`, `CombatPlayerModel`, `CombatAnimations` | `SwordPlayerAnimation` lit les frames de mêlée (`CombatClient.frame`), pas les sorts : prévoir une pose de sort. |
| Rendu de Patry | `ClientRenderers.patry` | Exemple de liaison entre clip partagé et os GeckoLib, dont `weapon`. |
| Dash | Epic Fight, `EpicFightMobilityRenderer` | Prend la main sur le rendu du joueur pendant le dash : cohabitation avec l'apparence A à définir. |

### Identifiants fixés

Attribut `blackclover:dark`, personnage `blackclover:yami_sukehiro`, objet
`blackclover:yami_katana`, entité `blackclover:dark_effect`. Les identifiants des six sorts sont
fixés par `11-competences.md` et deviennent définitifs. Ils doivent être **uniques dans tout le
mod** : `ManaData` indexe les recharges par identifiant de sort seul. Ne jamais déclarer d'entité
`blackclover:yami_sukehiro` dans ce lot.

### Compatibilité des sauvegardes

- **Aucune nouvelle clé NBT.** `ManaData.save()` et `RpgProfile.save()` restent inchangés. Le
  choix de Yami utilise les clés existantes `Attribute` et `Character`.
- Les états de combat de Yami (zone de ki, charges, postures, sort en cours, effets posés) vivent
  en mémoire serveur. Ils sont remis à zéro à la mort, à la déconnexion, au changement de
  dimension et au changement de magie (**défaut à valider, Q1**).
- Les recharges gardent la règle actuelle : `setAttribute` les vide, `rebindAttribute` les garde.
- L'ordre des sorts de Julius, Patry et Épée ne change pas.
- Retour à une version sans ce lot : l'attribut d'un joueur Yami n'est plus reconnu. C'est le
  comportement actuel pour tout attribut retiré ; il est à documenter, pas à corriger.

### Protocole réseau

- `BCNetwork` est en version **10** et passe à **11**. Client et serveur doivent être du même
  build ; un client en version 10 est refusé.
- Les nouveaux paquets (apparence, effets de ténèbres) vont **après** `TempoPacket`, pour ne pas
  renuméroter les paquets existants. `TempoPacket` est enregistré avec `id` et non `id++` :
  le corriger en ajoutant la suite.
- L'apparence est décidée par le **serveur** et diffusée à l'intéressé et à ceux qui le suivent :
  connexion, début de suivi, changement de magie, réapparition et dimension. Le réglage client ne
  change que l'affichage local ; il n'envoie rien.
- Le dépôt n'a qu'une configuration `COMMON` : le réglage d'apparence demande une configuration
  `CLIENT` Forge. Par défaut, il est **activé**.

### Ressources et clients

- Les trois moteurs d'animation ne se mélangent pas dans un clip : GeckoLib pour le modèle,
  Player Animator pour les poses de combat du joueur, Epic Fight pour les dashs. Un seul
  `AnimationBuilder` `blackclover`, dans `anim/EpicFightAnimationRegistry` : ne pas en ouvrir un
  second.
- Aucune classe client n'est chargée par un serveur dédié.
- Le client n'arbitre ni dégâts, ni coût, ni recharge, ni réussite.
- Les six sorts respectent les réglages existants de secousse et de particules, et restent
  visibles sans eux.

### Exécution

macOS, zsh, depuis la racine du worktree dédié : `./gradlew …`, à la place de `.\gradlew.bat` des
rôles. Aucun rôle ne commite.

## Critères d'acceptation

Chaque critère a un mode de preuve : **[GT]** GameTest, **[CMD]** commande, **[STAT]** contrôle
statique, **[CLIENT]** observation humaine en jeu. Un critère [CLIENT] non observé est « non
vérifié », jamais « tenu ».

### Construction et non-régression

- [ ] **C01 [CMD]** `./gradlew compileJava --offline --console=plain` réussit.
- [ ] **C02 [CMD]** `./gradlew build renameJar runGameTestServer --offline --console=plain` va
  jusqu'au **bilan** des GameTests : zéro échec requis, et le total dépasse celui d'avant le lot
  (61 annotations `@GameTest` au commit `9dc50fc`).
- [ ] **C03 [STAT]** Aucun GameTest existant n'est supprimé ni affaibli, et aucun fichier
  `build.gradle` ou `gradle.properties` n'est modifié.
- [ ] **C04 [STAT]** `git status` ne montre aucun `.bbmodel` modifié autre que
  `yami_sukehiro.bbmodel`, et `yami_grimoire` (source, géométrie, animations, texture) est intact.

### Registres, données et textes

- [ ] **C05 [GT]** `blackclover:dark` est enregistré, offert aux joueurs, compte six sorts aux
  identifiants uniques dans tout le mod, dont une seule ultime, et `grimoireModel()` vaut
  `yami_grimoire`.
- [ ] **C06 [GT]** `RpgCharacters` renvoie `blackclover:yami_sukehiro` lié à `blackclover:dark`,
  sans seconde entrée `blackclover:dark` dans `all()`.
- [ ] **C07 [GT]** Un `ManaData` de Yami écrit puis relu garde attribut et sort choisi. Les clés
  écrites sont exactement `Attribute`, `Mana`, `Level`, `Xp`, `Selected`, `StoredTime` et `Rpg`.
- [ ] **C08 [STAT]** `fr_fr.json` et `en_us.json` sont des JSON valides au même jeu de clés. Ils
  couvrent l'attribut, le personnage, les six sorts, l'objet et les nouveaux messages.
- [ ] **C09 [GT]** `blackclover:yami_katana` satisfait `CombatStyle.SWORD.matches`.

### Compétences

- [ ] **C10 [GT]** Pour **chacun** des six sorts, un test prouve son effet propre (dégâts,
  déplacement, état ou zone selon la fiche) et échoue si le sort ne fait rien.
- [ ] **C11 [GT]** Pour **chacun** des six sorts, un lancement réussi par `SpellCaster` consomme
  exactement le mana et pose la recharge de la fiche. Les sorts à charge couvrent charge et
  relâchement.
- [ ] **C12 [GT]** Mana insuffisant, recharge en cours et absence de grimoire refusent le sort
  sans dépense ni nouvelle recharge.
- [ ] **C13 [GT]** Aucun dégât avant l'instant de contact annoncé : l'anticipation du corps à
  corps et de l'ultime est mesurée en ticks, et conforme à `11-competences.md`.
- [ ] **C14 [GT]** Un mur plein bloque le corps à corps et la distance. Une exception n'est
  admise que si la fiche l'annonce et si un test la couvre.
- [ ] **C15 [GT]** Un lanceur gelé par `TimeStop` n'inflige aucun dégât de ténèbres pendant le gel.
- [ ] **C16 [GT]** Avec `bcSpellDestruction` à `false`, aucun sort ne retire de bloc. À `true`,
  ceux qui creusent passent par `Destruction` et leurs blocs sont dans `BlockHistory`.
- [ ] **C17 [GT]** Les dégâts de sort ne déclenchent pas Mana Reinforcement.
- [ ] **C18 [GT]** Les états de combat sont vides après la mort, la déconnexion, le changement de
  dimension et le changement de magie. Un cas par transition ; si l'environnement de test ne peut
  pas en simuler une, QA le dit et la range en [CLIENT].
- [ ] **C19 [STAT]** `11-competences.md` donne à chaque sort rôle, portée, coût, recharge, ticks
  d'anticipation et de contact, conditions d'échec et comparaison à l'arsenal existant.

### Réseau et séparation client / serveur

- [ ] **C20 [STAT]** `BCNetwork.PROTOCOL` vaut `"11"`, l'ordre des treize paquets existants est
  inchangé, et `docs/ARCHITECTURE.md` indique la nouvelle version.
- [ ] **C21 [GT]** Chaque nouveau paquet encodé puis décodé restitue ses champs.
- [ ] **C22 [CMD]** Le serveur de GameTest démarre sans erreur `CONSTRUCT` ni chargement de classe
  client dans son journal.

### Ressources

- [x] **C23 [STAT]** Le `.geo.json` de Yami garde les huit os actuels (nom, parent, pivot) et
  ajoute `weapon` sous `arm_right`, `blade_base` et `blade_tip` sous `weapon`, et `katana_hilt`
  sous `katana`. Décision du PM, validée par l'utilisateur : ces trois os supplémentaires sont
  acceptés. Source et export ont la même hiérarchie.
- [ ] **C24 [STAT]** Les quatre clips actuels de Yami sont identiques. Chaque sort a un clip
  GeckoLib et une pose Player Animator, qui ne référencent que des os existants.
- [ ] **C25 [STAT]** Le contact de chaque clip, en ticks, est celui de `11-competences.md`, et
  celui du code Java. Aucun clip de déplacement ne translate la racine à l'horizontale.
- [ ] **C26 [STAT]** Chaque modèle, texture, particule et animation référencé par le code existe
  au chemin attendu.

### Observations en client

- [ ] **C27 [CLIENT]** La création propose Yami. Le choisir donne un grimoire lié ; le modèle
  `yami_grimoire` s'affiche flottant, en main et en inventaire ; Julius et Patry gardent le leur.
- [ ] **C28 [CLIENT]** Les six sorts se sélectionnent avec V/G et se lancent avec R, en survie,
  avec coût et recharge visibles dans le HUD.
- [ ] **C29 [CLIENT]** En troisième personne, le joueur a le modèle de Yami ; debout, en marche,
  en l'air et en dash, sans double rendu ni skin résiduel. La lame en main et la poignée à la
  hanche ne sont pas visibles en même temps.
- [ ] **C30 [CLIENT]** Un second client voit Yami, y compris s'il se connecte après lui, et après
  mort, dimension, puis retour à une autre magie (le skin revient).
- [ ] **C31 [CLIENT]** Réglage client coupé : le skin revient pour cet observateur seul, et les
  poses Player Animator tiennent le katana dans la main. Vérifier aussi la première personne et
  la main gauche.
- [ ] **C32 [CLIENT]** Pour chaque sort : anticipation lisible, contact calé sur le dégât, impact
  lourd, traînée ou fente de ténèbres visible de jour et de nuit, sans masquer le viseur.
- [ ] **C33 [CLIENT]** Invisibilité, mode spectateur, nage, élytre, monture, armure et objet en
  main secondaire : aucun affichage aberrant ni plantage.
- [ ] **C34 [CLIENT]** Images par seconde et équilibrage jugés acceptables par l'utilisateur
  pendant un enchaînement des six sorts. Aucune valeur cible n'est imposée par ce lot.

## Risques et questions ouvertes

### Questions ouvertes (arbitrage humain)

| N° | Question | Défaut appliqué sans réponse | À trancher avant |
| --- | --- | --- | --- |
| **Q1** | **Défaut de sauvegarde, non confirmé explicitement.** Aucune nouvelle clé NBT ; états de combat de Yami remis à zéro à la mort, à la déconnexion, au changement de dimension et au changement de magie ; recharges selon la règle actuelle. Valider ? | Appliqué tel quel. | Développeur Java |
| **Q2** | L'os `katana` **existe déjà** : c'est l'arme rengainée, enfant de `body`. La demande parle de l'ajouter. | Garder `katana` comme fourreau, ajouter `weapon` sous `arm_right`, et `katana_hilt` sous `katana` si besoin. | Blockbench |
| **Q3** | Comment obtenir `yami_katana`, et les sorts l'exigent-ils en main ? La demande ne le dit pas. | Onglet créatif, et matérialisation comme l'épée de lumière de Patry. Les sorts ne l'exigent pas : la lame de Yami apparaît pendant le sort. | Skills Designer |
| **Q4** | Nombre de feuilles du grimoire (tooltip) ; non précisé. | Trois feuilles, sauf indication contraire. | Développeur Java |
| **Q5** | L'apparence est-elle liée au personnage choisi ou à la magie ? La commande `rebind` change la magie sans changer le personnage. La demande dit « le joueur qui choisit le grimoire de ténèbres ». | Liée à la magie active `blackclover:dark`. | Développeur Java |
| **Q6** | Équilibrage des six sorts : à mesurer en client, pas décidé ici. | Valeurs initiales du Skills Designer, comparées à Julius et Patry. | Après livraison |

Q2 à Q5 ont un défaut réversible et n'arrêtent pas le pipeline. Q1 porte sur la règle « faire
valider les changements de gameplay » d'`AGENTS.md`. Si elle reste sans réponse, le Développeur
Java applique le défaut, qui n'écrit rien dans les sauvegardes, et le PM la reporte comme réserve
dans `50-validation.md`.

### Risques

| Risque | Effet | Parade |
| --- | --- | --- |
| Remplacer le rendu du joueur, en conflit avec Player Animator, Epic Fight et `CombatPlayerModel` | Double rendu, dash invisible, pose figée | Règle de priorité unique et écrite : `30-integration.md` dit qui rend dans chaque état ; C29 et C33. |
| Événements branchés sur le rendu vanilla (teinte de gel, images rémanentes, traînée de lame, orbe en main) | Effets perdus ou en double sur Yami | Passer chaque abonné en revue dans `30-integration.md`. |
| GeckoLib sur un joueur, qui n'est pas un `GeoEntity` | Aucun exemple dans le dépôt | Vérifier la voie offerte par la version de GeckoLib présente, sans dépendance nouvelle. |
| Clip GeckoLib et pose Player Animator désynchronisés du serveur | Contact visible avant ou après les dégâts | Les ticks de `11-competences.md` sont la seule référence ; C25. |
| Serveur MCP `blockbench` éteint | Étape Blockbench bloquée | Le rôle le dit et s'arrête ; rien n'est simulé. |
| Effets surchargés | Chute d'images par seconde, illisibilité | Budgets de particules et d'entités dans `21-vfx.md`, réglages existants respectés. |
| Destruction trop large de l'ultime | Terrain détruit, ralentissement | `Destruction` avec son budget par tick et ses protections. |
| Clips Player Animator ajoutés à la grille de mêlée | Renumérotation des créneaux partagés avec les PNJ | Ne renuméroter aucun créneau ; canal distinct pour les poses de sort. |

### Incohérences relevées dans la documentation

À ne pas corriger hors du besoin de ce lot :

- `docs/ARCHITECTURE.md` dit que `MagicAttributes` contient `TimeMagic` ; le code y met aussi
  `SwordMagic` et `LightMagic`.
- `docs/RPG.md` annonce le protocole 9 ; `BCNetwork` est en 10. `docs/JULIUS_OFFENSIF.md` cite
  encore le protocole 3.
- `docs/PROJECT_CONTEXT.md` présente Yami comme un exemple théorique : à mettre à jour à la
  livraison.
- `docs/MAESTRO.md` décrit un poste Windows ; ce lot s'exécute sous macOS.

**Vocabulaire.** Sous le mot « katana », la demande recouvre trois choses : l'os rengainé
`katana`, l'os `weapon` à créer et l'objet `yami_katana`. Les rôles suivants utilisent ces noms.
