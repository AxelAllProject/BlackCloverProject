---
type: report
title: Lot yami-tenebres — effets visuels
created: 2026-11-30
tags:
  - lot
  - yami
  - vfx
related:
  - '[[11-competences]]'
  - '[[10-modele]]'
  - '[[20-animations]]'
---

# Lot `yami-tenebres` — VFX

Les effets des six sorts sont écrits et compilent. **Rien n'a été vu en jeu, et rien ne les déclenche
encore** : ils attendent les paquets et l'entité ci-dessous.

## Fichiers

Sous `src/main/java/com/blackclover/mod/` :

| Fichier | Rôle |
| --- | --- |
| `client/DarkCue.java` | Les 22 instants visuels et le sens de leurs champs. Sans dépendance client, importable par un paquet |
| `client/DarkFx.java` | Point d'entrée (`play`, `sense`, `keepMoon`), effets, sons, secousses, budgets |
| `client/render/DarkShapes.java` | Formes procédurales : noir mélangé, liseré violet additif, ki à travers les murs |
| `client/render/DarkEffectRenderer.java` | Rendu GeckoLib de l'entité `dark_effect` |
| `client/particle/DarkParticle.java`, `client/DarkClientEvents.java` | Particules et leur enregistrement client |
| `entity/DarkVisual.java` | Contrat que l'entité doit remplir (interface commune, sans classe client) |
| `registry/ModParticles.java` | **Modifié** : `dark_shard`, `dark_wisp`, `dark_streak`, en fin de liste |

Ressources : `particles/dark_{shard,wisp,streak}.json`, quatre textures 16 × 16 dans
`textures/particle/`, produites par `tools/make_dark_particles.py` (`python3`, sans dépendance).

Deux fichiers sortent du paquet client par nécessité : une particule doit être enregistrée des deux
côtés, et le rendu ne peut pas compiler sans type d'entité.

## Effets par sort

| Sort | Anticipation | Contact et suite |
| --- | --- | --- |
| `dark_cloaked_slash` | anneau noir qui se resserre à la pointe | croissant de lame, sillage déchiré derrière `dark_trail` (6 ticks), entaille au mur |
| `death_thrust` | point noir qui aspire la lumière | colonne sur la longueur transmise, anneaux, secousse 2,8, arrêt 4 ticks ; filet seul si manqué |
| `ki_perception` | anneau au sol qui se resserre | une braise par charge, image noire à l'esquive, petite entaille, silhouettes de ki |
| `black_hole` | déchirure verticale, anneau qui se ferme | filaments, deux disques inclinés, débris du sol, limite de rayon 6 ; rien aux 2 derniers ticks ; implosion |
| `black_moon` | sphère qui grossit à 8 blocs, filet depuis la lame | éclipse, ombre de rayon 12 qui épouse le terrain, filament par projectile absorbé |
| `dimension_slash` | lame voilée qui grandit, repère au seuil et à pleine charge, puis filet dès le tick 6 | fente à sa hauteur réelle (± 2,5), fissures ; fermeture en claquement, secousse 4,2 (la plus forte du kit) |

Les formes portent toute la lecture. Les particules les habillent et disparaissent en `MINIMAL`.
Les effets avancent au tick client, donc s'arrêtent en pause ; aucun n'est dans le HUD, donc
l'échelle de GUI ne les touche pas. À la première personne, pointe, voile et colonne sont
décalés ou amincis pour dégager le viseur. Réglages respectés : `screenShake`, `shakeIntensity`,
`particleIntensity`, option vanilla de particules. Le flash ne dépend d'aucun réglage, comme ceux de
Julius : 0,28 à la coupe et 0,40 à la fermeture, avant atténuation par la distance.

**Nouveau langage visuel** : noir opaque bordé de violet, déchirures et éclats, au lieu des sphères et
anneaux bleus du temps. La demande veut des effets qui déchirent l'espace ; les anneaux restent
pour les portées et les ondes. Les primitives de `TimeEffectRenderer` ne sont pas reprises : elles
sont additives et d'opacité uniforme, donc sans noir possible.

## Paquets nécessaires (à écrire par le Développeur Java)

Après `TempoPacket`, protocole 11. **Aucun n'est écrit.**

1. **`DarkFxPacket`** (serveur → clients, `BCNetwork.sendNear`) :
   `DarkCue cue`, `int ownerId` (-1 si sans objet), `Vec3 start`, `Vec3 end`, `int ticks`, `float value`.
   `handle` appelle `DarkFx.play(...)` par `DistExecutor`, comme `LightFxPacket`. Le sens de chaque
   champ est dans `DarkCue`. Un champ ignoré s'envoie à zéro.
2. **`KiSensePacket`** (serveur → **lanceur seul**, toutes les 10 ticks) : `int[] ids`, 32 au plus
   (borner aussi au décodage). `handle` appelle `DarkFx.sense(ids)`. Une silhouette s'éteint 14 ticks
   après le dernier envoi : liste vide ou absence d'envoi suffisent.

Aucun autre besoin : `ScreenFxPacket` et `SpellUtil.sound` ne doivent **pas** doubler ces sorts, `DarkFx`
joue déjà secousse, flash, arrêt sur image et sons vanilla au même instant.

### Envois attendus

- Les instants portent le tick de `11-competences.md`. Envoyer dans le tick serveur concerné.
- `SLASH_WAVE` : `end` est la fin réelle, mur compris, calculée au tick 5. Le client avance à
  2,8 blocs/tick. `THRUST` : `end` vaut la pointe (3,2) si manqué, sinon la fin du souffle.
- `HIT` pour chaque cible blessée de `dark_cloaked_slash`, `death_thrust` et `dimension_slash` ;
  `KI_RIPOSTE` et `HOLE_IMPLODE` contiennent déjà leur impact, ne pas ajouter de `HIT`.
- `WALL` pour un mur touché par l'onde ou le souffle (valeur 1 et 1,4).
- `DIM_RELEASE` seulement si la charge est acceptée ; sinon `DIM_CANCEL`, y compris pour un
  relâchement trop court, un dégât ou un gel. Ce cas est obligatoire : sans lui le voile resterait.
- `DIM_CUT` et `DIM_CLOSE` : mêmes `start` et `end` ; le client reconnaît la fente par `start`.
- `CLEAR` au gel, à la mort, au départ, au changement de dimension ou de magie. Ne retire que les
  états (charge, posture, trou, préparations) ; les effets résiduels expirent seuls.

Limite acceptée : un joueur qui arrive pendant un état ne reçoit pas les instants passés. La Lune n'est
pas concernée : l'éclipse et l'ombre suivent l'entité. Les autres durent 80 ticks au plus, sauf une
charge maintenue.

## Entité `dark_effect` (à écrire par le Développeur Java)

Sur le modèle de `LightEffectEntity`, avec `GeoEntity` et `DarkVisual`. Enregistrer
`DarkEffectRenderer::new` dans `EntityRenderersEvent.RegisterRenderers`. Contrôleur par `form()` :

| Forme | Clips | Échelle | Vie (ticks) | Usage |
| --- | --- | --- | ---: | --- |
| `TRAIL` | `slash`, puis `idle` | 1 | `ceil(distance / 2,8) + 3` | tick 5, `speed` 2,8, `distance` réelle ; l'entité **reste** à la main, le rendu la fait défiler |
| `RIFT` | `open`, `idle`, `close` (8 derniers) | 1,35 | 24 pour l'ultime, 8 pour `black_hole` | ultime : **9 au plus**, tous les 4 blocs, dès le tick 6 |
| `SPHERE` | `idle` | 2,5 | 34 | `black_hole`, ticks 8 à 41 |
| `BURST` | `burst` | 1,4 (estoc), 2,5 (implosion) | 8 | tick 9 pour l'estoc, **42** pour l'implosion |
| `MOON` | `idle` | 4 | 160 | tick 16, `anchorId` = Yami ; l'entité doit suivre Yami côté serveur pour rester chargée |

- `heading()` d'une fente est la **normale** de son plan. Pour l'ultime : horizontale perpendiculaire
  à la coupe, sinon les fentes sont de travers.
- Une fente d'ultime posée au tick 6 précède l'origine figée au tick 10. À pied et en Lenteur, l'écart
  calculé est d'environ 0,35 bloc. La fente procédurale, elle, utilise l'origine exacte.
- Retirer les entités d'un état interrompu (trou, Lune, fentes de l'ultime).

Rendu : `ForgeRenderTypes.getUnlitTranslucent`, qui écrit la profondeur et trie les faces, à la place
de `entityTranslucentEmissive`. `applyRotations` est vidé : GeckoLib 4.8.6 tourne **tout** modèle de 180°
(lu dans le bytecode), y compris une entité non vivante.

**Pointe de la lame** : sans information, `DarkFx` l'estime d'après le regard et la main principale.
L'apparence A est gauchère à l'écran : brancher `DarkFx.setBladeLocator` sur l'os `blade_tip`, sinon
l'aspiration apparaît du mauvais côté. Rendre `null` pour un lanceur non rendu par GeckoLib.

## Coût estimé

| Poste | Estimation | Plafond |
| --- | --- | --- |
| Particules | 5 à 40 par tick selon l'instant | 160 par tick, tous effets confondus |
| Formes | `black_hole` ≈ 1 000 faces par image, ultime ≈ 450, Lune ≈ 400, autres < 300 | 96 effets, 128 blocs |
| Modèles | fente 68 cubes, sphère 108 cubes ; ultime ≈ 3 700 faces à 9 fentes | nombre fixé par le serveur |
| Ombre de la Lune | 128 sondages de sol toutes les 4 ticks par Lune | — |
| Silhouettes | ≈ 100 faces par être | 32 êtres |

Valeurs comptées dans le code, **non mesurées**. Trois passes de dessin par image, seulement si un
effet existe.

## Contrôles exécutés

- `./gradlew compileJava --offline --console=plain` : réussi.
- `./gradlew runGameTestServer --offline --console=plain` : `All 61 required tests passed :)`. Non-régression
  et démarrage serveur seulement : **aucun GameTest ne couvre ces effets**, purement client.
- Statique : chaque texture de particule et chaque modèle de `DarkVisual` existe ; `DarkCue` et
  `DarkVisual` n'importent rien du client. Les quatre textures ont été regardées agrandies.

## À lire à l'œil (non vérifié)

- Chaque effet de jour, de nuit, sous l'eau, en graphismes Fabulous et à distance ; la lisibilité du
  noir la nuit repose sur le liseré violet.
- Viseur à la première personne : voile de charge, colonne de l'estoc, fente de l'ultime vue par la tranche.
- Calage avec les clips et les dégâts, avec latence ; le défilement de `dark_trail` et son sillage.
- Un liseré violet peut transparaître devant une forme noire plus proche : le noir n'écrit pas la profondeur.
- Ombre de la Lune sur relief, en grotte et pendant un saut ; transparence avec l'eau et les nuages.
- Force des secousses et du flash, choix et volume des sons, images par seconde avec les six sorts.

## Observation hors lot

`ClientRenderers.lightEffect` oriente ses modèles sans neutraliser le demi-tour de GeckoLib : les sorts de
lumière pointent peut-être à l'opposé de leur direction. Déduit du code, non vu, **non corrigé**.
