# Guide 01 : créer un ultime cinématique

Retour d'expérience des Flèches du jugement de Licht ([ULTIME_JUGEMENT.md](../gameplay/ULTIME_JUGEMENT.md)), écrit pour refaire la même chose sur les autres ultimes en beaucoup moins d'échanges. La section 9 donne un prompt prêt à copier.

## 1. Ce qu'on vise

Un ultime réussi, ici, c'est :
- une **mise en scène** : plusieurs plans de caméra, un rythme (montée, tension, silence, déchaînement, bilan), un ciel et une lumière qui changent ;
- des **effets en 3D fixes dans le monde** : maillages, cylindres, plans croisés. Pas de sprites qui pivotent vers la caméra, car l'œil les lit comme « collés à l'écran » ;
- un **impact physique** : chaque projectile visible frappe là où il tombe, blesse et détruit ;
- une **échelle fidèle au manga** : pour Licht, un royaume, soit 150 blocs de rayon ;
- **pas de retard serveur**, même avec 150 000 blocs détruits ;
- une **vérification en jeu par captures**, pas seulement à la compilation.

## 2. Le déroulé éprouvé

| Étape | Ce qu'on fait | Ce qu'il faut valider |
|---|---|---|
| 1. Références | Vidéos de l'anime, plus des exemples de mods. Extraire des images toutes les 1 à 5 s (`tools/cinematic/video_frames.swift`) et les assembler en planche (`contact_sheet.swift`) | Les secondes de la vidéo qui comptent |
| 2. Proposition | Un tableau de phases (temps, ce qu'on voit, caméra, son) et les règles de jeu | Le tableau et les choix en gras (section 9) |
| 3. Minutage partagé | Une classe `<Ultime>Timeline` : temps, géométrie, liste déterministe des projectiles | — |
| 4. Prévisualisation (optionnelle) | Scène Blender grossière, mêmes temps et mêmes plans | Le rythme, si on hésite |
| 5. Assets | Script Blender headless : textures, maillages, sons | — |
| 6. Serveur | Vol, dégâts, destruction, PNJ, paquet de déclenchement | GameTest |
| 7. Client | État, caméra, rendu, post-traitement, sons, particules | Captures en jeu |
| 8. Animations | Script de poses vers GeckoLib (PNJ) et Player Animator (joueur) | Captures |
| 9. Itérations | Harnais de capture, corrections, nouvelles captures | L'avis de l'utilisateur sur la planche |
| 10. Doc et nettoyage | Doc de l'ultime, consignation de `TESTING.md`, retrait du harnais | — |

Pour Licht, les itérations demandées après coup ont été les suivantes. Elles sont à intégrer **dès la proposition** pour les prochains ultimes :
- une échelle bien plus grande (150 blocs) ;
- des projectiles en vraie 3D et physiques ;
- une destruction instantanée et massive ;
- une caméra presque horizontale pendant la pluie ;
- une durée allongée, avec un plan aérien du bilan ;
- aucun retard serveur.

## 3. Architecture à réutiliser

Tout est dans le dépôt : copier le schéma, pas réinventer.

| Rôle | Fichier de Licht | À retenir |
|---|---|---|
| Minutage et géométrie communs | `magic/light/JudgmentTimeline` | Une seule source pour le serveur, le client et Blender. Les projectiles viennent d'une graine (`strikes(seed, radius)`), donc le serveur et le client voient les mêmes |
| Autorité serveur | `magic/light/LightJudgment` | Vol du lanceur, impacts par projectile, coup final, destruction, envoi du paquet |
| Branchement au sort | `LightCombat` (RAIN), `LightMagic` | L'ultime ne s'interrompt pas, le lanceur encaisse moins (`LivingHurtEvent`) |
| Réseau | `network/JudgmentPacket` | Un seul paquet au lancement (et un à l'interruption) ; le client rejoue tout. Incrémenter `PROTOCOL` dans `BCNetwork` |
| État client | `client/judgment/JudgmentClient` | Horloge client, sons, particules vanilla proches, débris visuels, vol et blocage des touches du joueur |
| Caméra | `client/judgment/JudgmentCamera` | Plans scriptés, coupes franches, retour en fondu, Accroupi pour passer |
| Image | `client/judgment/JudgmentRenderer` | Géométrie additive (maillages, cylindres, plans croisés), bandes noires, masquage du HUD, débris |
| Post-traitement | `client/judgment/JudgmentPost` et `shaders/core/judgment_*` | Étalonnage avec reconstruction du relief et halo lumineux |
| Pose du joueur | `client/judgment/JudgmentPlayerAnimation` | Couche Player Animator (priorité 60) lisant un clip Bedrock |
| Destruction | `magic/Destruction` (`pitNow`, `burst`) | Budget en temps, pas en blocs (section 6) |
| Sons | `registry/ModSounds`, `sounds.json` | Événements `<ultime>.<nom>` |

Pour un deuxième ultime, le plus simple est de **généraliser** `client/judgment` en moteur commun : caméra, post-traitement, pinceau, maillages et harnais. Il suffit ensuite de garder par ultime une timeline, un « scénario » de plans et ses effets. Ne pas créer un second système de compétences : passer par `Spell` et `MagicAttribute` comme le demande `AGENTS.md`.

- **Une seule horloge client.** La cinématique compte les ticks du client ; la pose aussi (`DarkPoses` a sa propre horloge, incrémentée à chaque tick non suspendu). L'heure du monde suit le serveur et saute quand il rame : une pose calée dessus s'est décalée de 25 à 33 ticks pendant les essais.

## 4. Caméra

- **Position** : `Camera.setPosition(Vec3)` est protégée. On la trouve par réflexion, comme la seule méthode qui prend un unique `Vec3`. On l'appelle dans `ViewportEvent.ComputeCameraAngles` avec une priorité HIGH, pour que le tremblement d'écran s'ajoute ensuite. Les angles passent par `event.setYaw/Pitch/Roll`, le champ de vision par `ComputeFov`.
- **Orientation** : appeler aussi `Camera.setRotation(yaw, pitch)` (protégée, `m_90572_`), par `ObfuscationReflectionHelper.findMethod` avec ce nom. L'événement ne fait que `setAnglesInternal`, qui change les angles du rendu du monde mais pas les vecteurs gauche, haut et avant de la caméra. Tout sprite orienté sur ces vecteurs (halos, éclats) reste tourné vers le regard du joueur : vu de profil, il devient une traînée en biais. Ne pas chercher la méthode par signature : `setAnglesInternal` a la même, et la visibilité de `setRotation` change selon les transformations d'accès chargées (en jeu, elle était publique et le filtre « non publique » ne trouvait rien).
- Passer en `THIRD_PERSON_BACK` pendant le sort pour que le joueur soit dessiné, puis restaurer le mode d'origine.
- Pendant un plan, orienter le joueur vers le centre (`setYRot/XRot` et `yRotO/xRotO`) pour que la vue rendue ensuite soit déjà cadrée.
- **Leçons apprises** :
  - Une caméra qui plonge vers le sol fait converger les projectiles verticaux vers le bas de l'écran, ce qui donne l'impression d'un effet « collé à l'écran ». Pour une pluie verticale, rester presque à l'horizontale, derrière et un peu sur le côté du lanceur, à 9 à 12 blocs.
  - Le relief bouche les plans. `aboveGround` remonte la caméra au-dessus du plus haut point voisin, feuillage compris (carte `MOTION_BLOCKING`, voisinage de ±6 blocs). Si elle doit trop monter, la rapprocher pour garder l'angle voulu.
  - Ce qui est au-dessus du lanceur doit le rester. Calculer la hauteur du sceau depuis le lanceur, pas seulement depuis le point visé, sinon un lanceur sur une colline se retrouve au-dessus de son propre sceau.
  - Les nuages vanilla traversent un ciel nocturne : les retirer pendant le sort (option `cloudStatus`) et restaurer le réglage à la fin ou à la déconnexion.
  - Terminer par un plan aérien du bilan, avec le jour qui revient juste après l'impact. Sinon, on ne voit pas les ravages.
  - Pas de gros plan sur le visage du personnage : à deux blocs, sa texture remplit l'écran et, désaturée puis voilée par un flash, elle se lit comme un bug. Préférer un plan par-dessus l'épaule, en contre-plongée vers l'effet, et l'ouvrir sans coupe sur le plan suivant.
  - **Un plan extérieur se cadre sur l'objet, pas sur un point fixe.** La flèche colossale est suivie (corps, puis pointe, puis dôme). La caméra est placée au-dessus des arbres, et son cadrage choisi une fois par sort par lancers de rayon vers l'objet **et vers le point d'impact** (le moment fort compte double), arrêtés deux blocs avant la cible. Choisi une fois : recalculé à chaque image, il ferait sauter la caméra.
  - Vérifier l'angle réel entre l'axe de visée et l'objet, pas seulement le code : une sonde qui journalise `camera.getLookVector()` et l'angle vers l'objet tranche en un lancement.
  - **Le geste du personnage se montre de près, de dos.** Pour qu'on voie que c'est lui qui frappe, placer la caméra juste derrière lui, par-dessus l'épaule, à 4 ou 5 blocs, légèrement sous la hauteur de la tête, l'effet en fond. Préférer la vraie arme et sa traînée à une arme géante dessinée par-dessus : la lame géante de la Taillade a été retirée à la demande de l'utilisateur.
  - **Prendre le temps de la préparation.** La montée de l'aura mérite plusieurs secondes et plusieurs plans (pied, gros plan sur l'arme, plan large), rythmés par des pulsations de plus en plus rapprochées. Tenir l'arme là où la caméra la voit : une lame armée dans le dos est cachée par le corps de face.

- **Ultime lancé par un PNJ : pas de mise en scène pour les autres.** Demande de l'utilisateur du 8 décembre 2026, que ce soit Patry, Yami ou Lucifero. Chaque `Active` côté client porte `byNpc`, vrai quand le lanceur connu de ce client n'est pas un joueur. Dans ce cas :
  - pas de bandes noires ni d'étalonnage (ciel, voile) ;
  - pas de nuages retirés ;
  - pas d'aide de cadrage du témoin (`JudgmentClient.watched`).

  L'attaque reste visible : formes, pans arrachés, sons, tremblements, dégâts. Tout nouvel ultime suit la même règle.

## 5. Image : lumière, ciel, post-traitement

- **Effets additifs** à la fin du rendu (`RenderLevelStageEvent.Stage.AFTER_LEVEL`) :
  - mélange `SRC_ALPHA, ONE`, test de profondeur actif, écriture de profondeur coupée ;
  - shaders vanilla `position_color_tex` (textures) et `position_color` (maillages) ;
  - sommets relatifs à la caméra, multipliés par **une matrice de vue reconstruite**, jamais par `event.getPoseStack()`.
- **Piège principal de Forge 1.20.1** : à l'étape `AFTER_LEVEL`, l'événement reçoit la pile de **projection** (créée dans `GameRenderer.renderLevel` avec `getProjectionMatrix`) au lieu de la pile de vue. Sa pose ne contient aucune rotation de caméra. Dessiner avec elle applique la projection deux fois : tant que la caméra regarde à peu près comme le joueur, l'erreur passe inaperçue ; dès qu'un plan regarde ailleurs, les effets partent hors de l'écran ou se déforment, et l'objet visé disparaît. Reconstruire la vue depuis `RenderSystem.getInverseViewRotationMatrix()` (inversée), publiée par le jeu juste après les rotations de la caméra (`JudgmentRenderer.view()`), et s'en servir aussi pour `ViewInv` dans l'étalonnage. À l'étape `AFTER_ENTITIES`, la pose transmise est bien celle de la vue.
- **Pas de sprites face caméra pour ce qui doit paraître physique** :
  - maillage complet à moins de 96 blocs ;
  - deux plans croisés fixes au-delà ;
  - rien après 230 blocs ;
  - traînées et colonnes en cylindres à six faces avec un dégradé d'alpha.
- **Étalonnage** (`judgment_grade.fsh`) :
  - copier couleur et profondeur dans une cible, reconstruire la position de chaque pixel avec `ProjInv` et `ViewInv` ;
  - le ciel (profondeur 1) devient une nuit étoilée avec le halo du sceau ;
  - le terrain est assombri puis éclairé par quatre lumières ponctuelles ;
  - les décalcomanies (glyphe, onde de choc, fissures) sont projetées sur le relief, seulement sur les surfaces tournées vers le ciel, grâce à une normale reconstruite par `dFdx/dFdy`.
- **Halo lumineux** : extraction des pixels clairs en quart de résolution, flou séparable, recomposition additive.
- **Shaders** : enregistrés par `RegisterShadersEvent`, JSON sans clé `blend`, sinon le mode de mélange perturbe le rendu vanilla. Prévoir un repli sans shaders (voile multiplicatif) et une option pour les couper (packs de shaders).
- **Doser, une fois tout bien placé.** Un effet mal placé ne se voit pas ; corriger la matrice fait réapparaître d'un coup tout ce qui était hors champ, et l'image sature. Doser après la correction, sur les captures :
  - lumière de la pluie faible (sinon le terrain repasse en plein jour) ;
  - halo du ciel discret dans l'étalonnage (`pow(toward, 90) * 0.3`) : plus fort, il devient un soleil au zénith ;
  - halo en sprite réduit (80 blocs au plus), éteint à l'impact ;
  - flash au déclenchement de la pluie doré et bref (0,18 sur 6 ticks), pas un écran blanc ; flash d'impact 0,38 sur 12 ticks ;
  - désaturation légère (0,45), sinon le plan devient gris.
- **Rien de lumineux contre la caméra** : un volume additif qui traverse le plan proche se lit comme une tache ou un flash. Effacer halos, éclats et colonnes à moins de six blocs au-delà de leur taille (`Brush.near`). Un sprite face caméra très grand (halo de plusieurs dizaines de blocs) dont la caméra frôle le plan devient une ellipse à bord net : le réduire et l'effacer de la même façon.
- **Particules vanilla** : les particules de fumée pixelisées attrapent la lumière dorée et font des carrés jaunes ; les éviter. Limiter particules et débris aux impacts à moins de 72 blocs.

## 6. Serveur : impacts, dégâts, destruction sans retard

- **Projectiles simulés, pas des entités** : des milliers d'entités écrasent le serveur. Leur liste vient de la graine. Le point d'impact est commun aux deux côtés (`JudgmentTimeline.ground`, carte `MOTION_BLOCKING`, donc un toit ou un arbre arrête le projectile).
- **Dégâts par impact** :
  - rayon autour du point de chute ;
  - une seule touche par cible et par tick ;
  - plafond par cible via `cappedHurt`, qui remet `invulnerableTime` à zéro, sinon les coups rapprochés sont ignorés.
- **Destruction : le budget doit être en temps, pas en blocs** :
  - `Destruction.pitNow` creuse le petit cratère dans le tick même de l'impact, tant qu'il reste du temps ; sinon une file le reprend.
  - `Destruction.burst` ouvre le grand cratère par anneaux d'environ un bloc. Un anneau interrompu reprend au tick suivant.
  - Les deux s'arrêtent à `destructionMillisPerTick` (8 ms), ou dès 35 ms écoulées dans le tick.
  - Retrait sans mise à jour des voisins (`Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE`), avec enregistrement dans `BlockHistory` pour Anastasis.
- **Mesurer avant de conclure** :
  - le serveur intégré partage le processeur avec le client, et avec tout ce qui tourne (Maestro lance des GameTests en parallèle) ;
  - mesurer au repos, puis avec le sort ;
  - mesurer surtout le temps du sort lui-même par une sonde temporaire, pas seulement la durée globale des ticks.
- **PNJ** : passer par `castNpc`, avec une ligne de vue nécessaire. Le serveur fait voler le PNJ (`setDeltaMovement` à chaque tick). Pour un joueur, c'est le client qui suit la même courbe ; une lévitation masquée évite l'expulsion pour vol sur serveur dédié.
- **GameTests** : ils tournent en parallèle dans des structures voisines. Un ultime de 150 blocs détruit les autres tests. Le test de l'ultime ramène rayon et cratères au minimum pendant son exécution, puis restaure les valeurs.
- **Destruction verticale** (Taillade dimensionnelle de Yami, [ULTIME_DIMENSION.md](../gameplay/ULTIME_DIMENSION.md)) : `Destruction.slice` met des colonnes en file, vidées dans le même budget de temps. Ne pas se fier à la seule carte des hauteurs : sous un plafond, elle donne la surface au-dessus de la scène. Garder la hauteur de la ligne de coupe quand la surface en sort. Un ultime qui se déroule après le tick 60 a son propre lot de GameTests si d'autres scènes changent la règle de destruction, et la réduction d'échelle passe par `@BeforeBatch` / `@AfterBatch`.
- **Caméra en forêt** : un plan rapproché relevé au-dessus de la canopée perd le personnage. Relever les plans rapprochés au-dessus du sol solide seulement (`MOTION_BLOCKING_NO_LEAVES`), les plans larges au-dessus des feuilles.

## 7. Assets : Blender, Blockbench, sons

**Blender (5.3, sans interface)** : c'est l'outil principal ici.

```sh
/Applications/Blender.app/Contents/MacOS/Blender -b --factory-startup -P tools/cinematic/build_judgment_assets.py -- arrow colossus
```

- **Textures** : générées en numpy (`bpy.data.images`), blanches avec l'intensité dans l'alpha, ce qui laisse la couleur au code. Anneaux de runes inventées, polygones étoilés, éclats, halo, poussière, plume.
- **Maillages** :
  - construits en `bmesh` : tours (`lathe`), lames plates, pointes ;
  - triangulés, puis exportés en JSON `{stride: 7, triangles: [x, y, z, nx, ny, nz, glow]}` ;
  - axe Blender Z vers Minecraft Y, et `-Y` vers `Z` ;
  - l'attribut `glow` module la luminosité ;
  - une source `.blend` est sauvegardée dans `blockbench/blender/`.
- **Sons** :
  - synthèse numpy : chœur à formants, cloches inharmoniques, sifflements, impacts, réverbération par convolution ;
  - écriture en Ogg Vorbis par le module `aud` de Blender (pas besoin de ffmpeg) ;
  - à remplacer par des enregistrements sous les mêmes noms si on en trouve.
- **Prévisualisation** (`previz_judgment.py`) : terrain en blocs, mêmes temps et mêmes plans. Elle est utile pour valider un rythme, mais lente (15 min pour 8 s avec des milliers d'objets). Faire plus simple, ou passer directement aux captures en jeu, plus parlantes.

**Blockbench** : utilisé pour les sources éditables, pas pour la production procédurale.
- La chorégraphie est écrite par `tools/cinematic/judgment_poses.py`. Ce script réécrit :
  - le clip GeckoLib de Patry (`patry.animation.json`) ;
  - le même clip dans `blockbench/patry.bbmodel`, pour qu'une retouche dans l'éditeur parte de la version jouée ;
  - le clip du joueur (`judgment_player.animation.json`).
- Le relancer après `tools/create_patry_assets.py`, qui réécrit un clip provisoire.
- Le MCP Blockbench sert à inspecter, capturer et retoucher à la main un modèle ou un clip. Pour des assets lumineux procéduraux, Blender en script reste plus rapide et reproductible.
- Les petits modèles low-poly des sorts existants (`arrows_of_judgment.geo.json`, etc.) restent dans Blockbench.

**Animations, de manière générale** :
- Une seule chorégraphie en secondes, calée sur la timeline, sur les os Bedrock (`body`, `head`, `arm_left`, `arm_right`, `leg_*`, plus les os propres au personnage).
- **Côté joueur** : couche Player Animator, avec un miroir gauche/droite (le bras du sort de Patry est sa gauche, la main droite du joueur). Bedrock vers vanilla puis miroir revient à garder `x` et inverser deux fois `y` et `z`. Lissage *smoothstep* entre clés.
- **Côté PNJ** : `triggerAnim("actions", spell.id())` joue `animation.<id du sort>`.
- Pour des animations de qualité, les poses doivent porter l'intention de chaque phase : bras levé vers le ciel, puis tension, puis geste sec vers le sol, puis relève pour le coup final, puis retombée. Ajouter des os secondaires (manteau, jupe, nattes) qui suivent avec retard.

## 8. Vérifier en jeu : harnais de capture

Le harnais est **temporaire** : il ne doit pas rester dans le dépôt. Principe :
1. Copier le monde de dev dans `run/saves/JudgmentTest` (sans `session.lock`), écrire `run/judgment_capture.txt`.
2. Classe client temporaire :
   - sur `TitleScreen`, `createWorldOpenFlows().loadLevel(screen, "JudgmentTest")` et `pauseOnLostFocus = false` ;
   - après quelques ticks, commandes (`time set`, `effect give @s resistance`, invocation de cibles) ;
   - lancement du sort sur le serveur intégré (`server.execute(() -> spell.cast(player, new SpellContext(...)))`) ;
   - `Screenshot.grab(...)` à des âges précis du sort ;
   - en option : passage en spectateur et téléportation au-dessus du centre pour la vue aérienne ;
   - en option : mesure de la durée des ticks serveur (`ServerTickEvent` START/END) ;
   - enfin `mc.stop()`.
3. `./gradlew runClient`, puis convertir en JPEG (`sips`) et assembler (`contact_sheet.swift`). Lire la planche, corriger, recommencer.
4. Pour un PNJ : le faire apparaître avec une cible hostile (Julius) en ligne de vue et appeler `SpellCaster.castNpc`. Lire les journaux `[Diag]` pour voir qui a été touché.
5. Pour un défaut de cadrage, ajouter une sonde temporaire qui journalise la position et le vecteur de visée de la caméra, la position de l'objet et l'angle entre les deux, et au besoin les matrices utilisées pour dessiner (`view`, `RenderSystem.getProjectionMatrix()`, `getModelViewMatrix()`). Une matrice de vue égale à la projection, ou un `w` différent de 1 après la vue, trahit le piège de la section 5.
6. Si une vidéo de l'utilisateur montre encore un défaut corrigé, son client tourne peut-être sur une autre branche ou un autre worktree : vérifier le dossier du client (`lsof -p <pid> | grep cwd`) avant de conclure qu'une correction ne marche pas.
7. Les carrés violets près de la caméra viennent de l'effet Résistance donné par le harnais, pas du mod.
8. Une forêt dense masque tout : dans la copie du monde, dégager arbres et feuilles autour du joueur par des `fill … air replace #minecraft:leaves` (et `#minecraft:logs`) en tranches de moins de 32 768 blocs.
9. Des captures à chaque tick bloquent le rendu : plusieurs fichiers identiques à l'octet près (`md5`) signalent qu'aucune image n'a été rendue entre elles. Espacer les captures de deux ticks, et journaliser `mc.getFps()`.
10. À la fin : supprimer la classe, le marqueur, le monde copié et les captures de `run/`. Garder les meilleures captures dans `build/reports/<ultime>/`.

Les GameTests peuvent échouer ponctuellement : `juliusengagesanenemypatrol` est instable, et d'autres le deviennent si un ultime géant n'est pas confiné. Relancer avant de conclure, et noter dans `TESTING.md`.

## 9. Prompt modèle pour un nouvel ultime

À copier en remplaçant les `<...>`. Donner **toutes** les décisions d'emblée évite la plupart des allers-retours.

```text
Crée l'ultime cinématique de <personnage> : <nom du sort> (<id du sort>, dans <MagicAttribute>).
Lis docs/guides/GUIDE_01_ULTIMES_CINEMATIQUES.md et docs/gameplay/ULTIME_JUGEMENT.md, et réutilise le même schéma
(timeline partagée, paquet unique, caméra scriptée, étalonnage, géométrie 3D, destruction en budget de temps).

Références : <fichier vidéo> de <mm:ss> à <mm:ss> (anime), <autre vidéo> de <mm:ss> à <mm:ss> (style visé).
Extrais-en des images avec tools/cinematic/video_frames.swift et décris ce que tu retiens.

Décisions déjà prises :
- Échelle : <rayon en blocs, fidèle au manga>, ~<durée> s, avec un plan aérien du bilan à la fin.
- Projectiles / effets : modèles 3D fixes dans le monde (Blender), physiques : chaque impact blesse et détruit.
- Destruction : maximale et instantanée, sans retard serveur (budget en temps), restaurable par Anastasis.
- Dégâts : <base>, plafond <N> par cible, coup final <N> sur <rayon>.
- Lanceur : ininterruptible, encaisse <40> % des dégâts ; vol de <N> blocs.
- Caméra : plans scriptés pour le lanceur seul (Accroupi pour passer), bandes noires et ciel pour les témoins ;
  pendant le déchaînement, plan large presque horizontal pour que les effets se lisent dans le monde.
- PNJ : <PNJ> doit pouvoir le lancer (castNpc) avec la même mise en scène.
- Sons : synthétisés (ou <fichiers fournis>).
- Animations : choregraphie unique par script, appliquée au PNJ (GeckoLib + .bbmodel) et au joueur (Player Animator).
- Mana <N>, recharge <N> s.

Déroulé : propose le tableau des phases, puis fais tout sans attendre de validation intermédiaire,
vérifie en jeu avec le harnais de capture et envoie-moi la planche. GameTest de l'ultime confiné.
Pas de commit. Mets à jour la doc de l'ultime et la consignation de TESTING.md.
```

## 10. Checklist de fin

- [ ] Timeline, serveur et client utilisent les mêmes constantes ; projectiles tirés d'une graine.
- [ ] Ininterruptible, interruption propre à la mort (paquet d'annulation, fondu client, chute ralentie).
- [ ] PNJ : `castNpc` accepté en jeu, vol et animation visibles.
- [ ] Aucun sprite face caméra pour ce qui doit paraître physique.
- [ ] Caméra : relief et canopée contournés, plan large lisible, bilan aérien, retour au joueur, option pour couper.
- [ ] Effets dessinés avec la vue reconstruite (pas la pose d'`AFTER_LEVEL`) et `Camera.setRotation` appelé : vérifié sur un plan qui regarde ailleurs que le joueur.
- [ ] Objet principal de chaque plan extérieur au centre du cadre, impact non masqué ; pas de gros plan sur une texture, pas d'écran blanc, rien de lumineux contre la caméra.
- [ ] Ciel : nuages masqués puis restaurés ; étalonnage coupable (`cinematicPostEffects`).
- [ ] Destruction en budget de temps ; mesure « au repos contre avec le sort » notée.
- [ ] GameTest confiné, 61 tests ou plus passés (relance si un test connu pour être instable échoue).
- [ ] Config de dev (`run/config`) mise à jour si une valeur par défaut a changé : Forge garde les anciennes valeurs.
- [ ] Harnais, sondes et mondes de test supprimés ; captures dans `build/reports/<ultime>/`.
- [ ] Doc de l'ultime, `ARCHITECTURE.md` (protocole réseau) et `TESTING.md` à jour.
