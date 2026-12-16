# État d'avancement du projet

*Mis à jour le 27/11/2026*

> Ce document conserve l'historique des lots. La référence de validation du 28/11/2026 est suivie dans [docs/technique/BASELINE.md](../technique/BASELINE.md), avec les limites de chaque contrôle. Les captures ajoutées dans `capture/` montrent désormais plusieurs rendus en jeu ; elles ne valident pas tous les comportements.
> Le lot de refonte resserre Julius à 10 sorts actifs (Mana Zone retirée, arrêt du temps fondu dans Chrono Stasis, Grigora et Renvoi accéléré fusionnés, horloge colossale fondue dans Anastasis). Voir [l'arsenal et ses réglages](../gameplay/JULIUS_OFFENSIF.md) et [le prompt de refonte](../archives/PROMPT_refonte_julius_licht.md).

Mod Minecraft **Forge 1.20.1** autonome. Il reprend le système de compétences de Jujutsu Craft dans l'univers de **Black Clover**. Premier personnage : **Julius Novachrono** (Magie du Temps). Deuxième personnage prévu : **Nacht Faust** (Magie de l'Ombre).

## Vue d'ensemble

| Domaine | Avancement | Commentaire |
|---|---|---|
| Recherche lore de Julius | ✅ Terminé | Liste validée : [docs/lore/LORE_julius_sorts.md](../lore/LORE_julius_sorts.md) |
| Système générique (mana, grimoire, sorts) | ✅ Terminé | Lot 1 |
| Sorts de Julius (7 + ultime + passifs) | ✅ Codés et testés automatiquement | Lot 2. Pas encore essayés en jeu par l'utilisateur |
| Modèles 3D de Julius (grimoire, boss, cadran) | ✅ Modélisés, exportés et branchés | Des captures en jeu existent ; validation complète à poursuivre |
| Boss Julius et son IA | ✅ Codé et testé automatiquement | Utilise ses vrais sorts |
| Effets 3D des sorts (sphère, dôme...) | 🟡 En cours | Sphère et cadran de Grigora branchés ; dôme à valider, horloge colossale à faire |
| Animations du joueur (playerAnimator) | ⬜ À faire | Dépendance pas encore ajoutée |
| Recherche lore de Nacht Faust | 🟡 En attente de validation | [docs/lore/LORE_nacht_sorts.md](../lore/LORE_nacht_sorts.md) |
| Code, modèles et boss de Nacht | ⬜ À faire | Après validation de sa liste |
| Équilibrage et polish | ⬜ À faire | Dernière étape du plan |

---

## 1. Code

### Environnement

| Élément | Version |
|---|---|
| Minecraft / Forge | 1.20.1 / 47.4.29 (dev). L'instance de test tourne en 47.4.28 |
| ForgeGradle / Gradle | 7.x / 9.8.2 |
| Java | 17 (Temurin) |
| Mappings | Officiels (Mojang) |
| GeckoLib | 4.8.6 (obligatoire) |
| playerAnimator | 1.0.2-rc1+1.20 (prévu, pas encore ajouté) |

### Architecture (`src/main/java/com/blackclover/mod`)

| Package | Rôle |
|---|---|
| `magic` | Système générique. `MagicAttribute` est un attribut avec sa liste de sorts, `Spell` un sort (coût, recharge, charge, dégâts qui montent avec le coût), `MagicAttributes` le registre. `SpellCaster` gère le lancement côté serveur, `SpellUtil` regroupe les outils (visée, dégâts, effets d'écran) et `GrimoireFamiliars` le grimoire flottant. |
| `magic/time` | Magie du Temps : `TimeMagic`, gel du temps (`TimeStop`), mémoire des blocs détruits (`BlockHistory`), événements (Grigora, accélération, résurrection), état par joueur |
| `magic/time/spells` | Les 10 sorts actifs de Julius |
| `data` | Données du joueur (`ManaData` : mana, niveau, XP, attribut, temps stocké, recharges), stockées en capability Forge |
| `entity` | `TimeEffectEntity` (effets visuels), `FloatingGrimoireEntity` (grimoire flottant) et `JuliusBossEntity` (boss) |
| `item` | `GrimoireItem` : il choisit son porteur et s'affiche en 3D avec GeckoLib |
| `network` | Paquets client ↔ serveur : lancement, changement de sort, synchronisation du mana, gel, effets d'écran |
| `client` | HUD, touches, rendu des cadrans, teinte sépia des entités figées, particules, tremblement et flash |
| `config` | Configuration (`blackclover-common.toml`) et gamerule `bcSpellDestruction` |
| `command` | Commandes `/blackclover ...` |
| `test` | 8 GameTests (tests automatiques en jeu) |

Pour ajouter un personnage, il suffit de créer un `MagicAttribute` avec ses `Spell` et de l'enregistrer dans `MagicAttributes`. Le HUD, les touches, le réseau, le grimoire et la progression marchent tels quels.

### Lot 1 : squelette ✅

- **Mana** : barre, régénération et maximum qui monte avec le niveau (100 + 15 par niveau, jusqu'au niveau 50). Lancer des sorts donne de l'XP magique.
- **Grimoire** : un clic droit avec un grimoire non lié le fait choisir son porteur. Il doit être dans l'inventaire pour lancer des sorts.
- **Touches** : **R** lance le sort (maintenir pour charger), **V** passe au sort suivant et **G** au précédent.
- **HUD** : sorts précédent, sélectionné et suivant, temps de recharge, coût, barre de charge, mana, niveau et temps stocké.
- **Mana Reinforcement** : les coups au corps-à-corps coûtent du mana et font plus de dégâts. Pour Julius, ils volent aussi du temps.
- **Commandes** (permission 2) : `grimoire`, `attribute`, `reset`, `mana`, `level`.
- **Destruction de blocs** désactivable : gamerule `bcSpellDestruction` et option dans la config.

### Lot 2 : sorts de Julius ✅

| # | Sort | Source lore | Ce qu'il fait en jeu | Test auto |
|---|---|---|---|---|
| 1 | Chrono Stasis | ch. 35 | Sphère à chiffres romains : la cible est figée (sépia, particules immobiles). Jusqu'à 5 cibles ; au-delà de la moitié de la charge, le sort devient l'**arrêt du temps de zone** (ancien Time Stop : tout ce qui est hostile, projectiles et orbes en vol compris). **Frapper une cible figée lui inflige les dégâts et brise la sphère.** | ✅ |
| 2 | Grigora : Renvoi accéléré | ch. 143-144 | **Sort fusionné, maintien puis relâchement.** Maintien : posture de prévision, les projectiles qui arrivent sont arrêtés net avec leur sphère modélisée accrochée, les orbes de temps hostiles sont figés, un attaquant au corps-à-corps est figé et son coup annulé. Relâchement : accélération inverse, tout repart vers le point visé et explose, plus la salve d'orbes inversés de Julius. | ✅ |
| 3 | Accélération temporelle | ch. 35, 143 (sans nom) | Dash, puis vitesse extrême. Les coups font +50 % et s'enchaînent sans temps de récupération de la cible. | — |
| 4 | Vieillissement accéléré | ch. 35, 37 (sans nom) | Vole le temps de la cible et inflige des dégâts sur 5 s. Sous 15 % de vie, elle tombe en poussière (sauf les boss). | ✅ |
| 5 | Inversion temporelle | ch. 143 (sans nom) | Ramène la vie au niveau d'avant le coup et retire les effets néfastes. Coûte du temps stocké. | ✅ |
| 6 | Chrono Anastasis | ch. 145, 389 | Cadran géant : dissout les projectiles ennemis, ralentit les ennemis et restaure les blocs détruits. À pleine charge avec 60 de temps stocké, il devient l'**horloge colossale** (rayon 32, alliés soignés, ennemis figés 10 s, contrecoup de 30 s). | ✅ |
| 7 | Sphères de temps condensé | [ADAPTATION] | Salve de six orbes, deux volées par main. Elles foncent sur leur cible et explosent : dégâts de zone et cratère en vagues. | — |
| P | Résurrection temporelle | ch. 214 | Passif : si la jauge de temps stocké est pleine, le joueur revient à la vie à sa mort. Une fois toutes les 10 min. | — |

Effets visuels : particules custom (éclats dorés figés, traînées, poussière), cadrans et anneaux de chiffres romains, teinte gris/sépia des entités figées, tremblement d'écran, flash doré et coup de zoom à l'impact.

### Lot 3 : branchement GeckoLib et boss ✅

- **Grimoire flottant** à côté de l'épaule droite. Il s'ouvre et passe devant pendant la charge et le lancement, puis se referme.
- **Grimoire en main** : affiché avec le modèle 3D.
- **Boss Julius Novachrono** : 300 PV de base, 616 avec le multiplicateur des PNJ (niveau Empereur-Mage depuis le 7 décembre 2026, voir [JULIUS_OFFENSIF.md](../gameplay/JULIUS_OFFENSIF.md)), barre de boss, œuf d'apparition. Il lâche un grimoire de la Magie du Temps à sa mort. Son IA utilise :
  - Chrono Stasis ;
  - Grigora fusionné : il intercepte les projectiles puis les renvoie accélérés ;
  - Accélération (il réapparaît derrière sa cible) ;
  - Vieillissement accéléré ;
  - Inversion temporelle, une fois sous 50 % ;
  - Chrono Anastasis en phase 2.
- **Cadran 3D** (`time_clock`) utilisé pour les cercles de lancement, Grigora, Anastasis et l'ultime.

### Tests

`gradlew runGameTestServer` lance **8 GameTests**. Leur réussite est rapportée dans l'historique du lot ; les résultats de la nouvelle vérification sont dans [docs/technique/BASELINE.md](../technique/BASELINE.md) :

| Test | Ce qu'il vérifie |
|---|---|
| `chronoStasisFreezesTarget` | La cible est figée, ne bouge plus, et le temps stocké augmente |
| `acceleratedAgingDamagesTarget` | Les dégâts s'appliquent, puis la cible tombe en poussière |
| `grigoraReleaseRelaunchesArrow` | Au relâchement, une flèche attrapée repart vers la cible à plus de 2 blocs par tick |
| `grigoraHoldCatchesArrow` | Pendant le maintien, une flèche qui arrive est arrêtée net |
| `timeReversalHeals` | La vie passe de 4 à 20 |
| `chronoAnastasisRestoresBlocks` | Un bloc détruit par une explosion est restauré |
| `juliusBossFreezesItsTarget` | Le boss fige sa cible avec Chrono Stasis |
| `spellDamageIsNotReinforced` | Les dégâts des sorts ne sont pas boostés par le Mana Reinforcement |

Les tests ont déjà révélé et permis de corriger 3 vrais bugs :
- les dégâts des sorts étaient boostés à tort par le Mana Reinforcement ;
- le Vieillissement accéléré ne faisait plus de dégâts si le lanceur n'était plus dans la liste des joueurs connectés ;
- la ligne de vue du boss était cassée.

### Limites connues

- **Validation graphique partielle** : les captures dans `capture/` montrent le HUD, le grimoire et plusieurs effets. Les animations complètes, le sépia, les particules et le tremblement nécessitent encore un contrôle systématique. Les GameTests tournent sans affichage.
- **L'arrêt sur image** est une approximation (coup de zoom bref). Une vraie pause du jeu n'est pas faisable proprement.
- **Chrono Anastasis** ne restaure que les blocs détruits par des explosions, pas ceux cassés à la main, pour éviter la duplication.
- **Équilibrage** des dégâts à faire en jeu.
- **Client de dev (`runClient`)** : il a besoin d'une table de correspondance SRG → noms officiels pour les mixins de GeckoLib. Elle se génère avec `tools/MakeMixinRemap.java` (voir le README). Le fichier généré n'est pas versionné.

---

## 2. Modèles 3D (Blockbench)

Format : Bedrock Entity (geo 1.12 + animations 1.8), lu directement par GeckoLib 4. Les sources `.bbmodel` et les captures de validation sont dans [blockbench](../../blockbench).

| Modèle | Modélisé | Validé | Exporté | Branché en jeu | Animations |
|---|---|---|---|---|---|
| Grimoire de Julius (sans couverture, trèfle à 3 feuilles) | ✅ | ✅ | ✅ | ✅ (flottant + objet) | `idle`, `open`, `pages`, `close` |
| Boss Julius Novachrono (robe rouge à une manche, cheveux courts) | ✅ | ✅ | ✅ | ✅ | `idle`, `walk`, `cast`, `teleport`, `attack`, `death` |
| Cadran d'horloge doré (`time_clock`) | ✅ | ✅ | ✅ | ✅ | `spin`, `rewind`, `appear`, `vanish` |
| Sphère de Chrono Stasis | ✅ | ✅ | ✅ | ✅ | `appear`, `loop`, `vanish` |
| Cadran de Grigora | ✅ | ✅ | ✅ | ✅ | `appear`, `spin`, `vanish` |
| Dôme de Chrono Anastasis | ✅ | 🟡 en attente de validation | ⬜ | ⬜ | 3 animations |
| Horloge colossale de l'ultime | ⬜ | ⬜ | ⬜ | ⬜ | — |
| Grimoire de Yami (cuir noir usé, trèfle à 3 feuilles, sangle) | ✅ | ✅ | ✅ | ⬜ aucun attribut magique | `idle`, `open`, `pages`, `close` |
| Grimoire de Licht (`sword_grimoire`, cadre d'acier, lames) | ✅ | ✅ | ✅ | ✅ via `SwordMagic` | `idle`, `open`, `pages`, `close` |
| Grimoire de Nacht (sacoche des Taureaux Noirs, 4 reliques) | ✅ | ✅ | ✅ | ⬜ aucun attribut magique | `idle`, `open`, `pages`, `close` |
| Grimoire de Zenon (pique, côtes d'os, cornes de démon) | ✅ | ✅ | ✅ | ⬜ aucun attribut magique | `idle`, `open`, `pages`, `close` |
| Yami Sukehiro (joueur et PNJ ; refait le 16 décembre 2026 d'après le manga, texture 512 px ombrée, `tools/blockbench/yami_body.js`) | ✅ | ✅ | ✅ | ✅ apparence de joueur et PNJ | `idle`, `walk`, `air`, `dash`, clips de katana et de sorts |
| Licht (`licht_player` ; refait le 16 décembre 2026 d'après le manga, elfe à l'épée, `tools/blockbench/licht_body.js`) | ✅ | ✅ | ✅ | 🟡 `LichtRenderer` prêt, personnage retiré du jeu | `idle`, `walk`, `air`, `dash` |
| Nacht Faust (modèle joueur) | ✅ | ✅ | ✅ | ⬜ pas de système d'apparence | `idle`, `walk`, `air`, `dash` |
| Nacht — Unite Mode: Canis | ✅ | ✅ | ✅ | ⬜ | les 4 de base + aura d'ombre animée |
| Nacht — Unite Mode: Equus | ✅ | ✅ | ✅ | ⬜ | les 4 de base + aura d'ombre animée |
| Nacht — Unite Mode: Felis | ✅ | ✅ | ✅ | ⬜ | les 4 de base + aura d'ombre animée |
| Nacht — Unite Mode: Gallus | ✅ | ✅ | ✅ | ⬜ | les 4 de base + aura, ailes et queue animées |
| Zenon Zogratis (modèle joueur) | ✅ | ✅ | ✅ | ⬜ pas de système d'apparence | `idle`, `walk`, `air`, `dash` |
| Zenon — forme démon (cage thoracique, ailes d'os) | ✅ | ✅ | ✅ | ⬜ | les 4 de base + aura et ailes animées |
| Animations du joueur (cast, charge, dash, ultime) | ⬜ | ⬜ | ⬜ | ⬜ | demandent playerAnimator |
| Nacht Faust, ses 4 démons, armes et effets | 🟡 | 🟡 | 🟡 | ⬜ | Nacht et ses 4 tenues Unite sont faits ci-dessus ; les démons, armes et effets restent |

---

## 3. Prochaines étapes

1. **Test en jeu par l'utilisateur** du lot 3 : grimoire, boss, sorts, rendu. Corrections selon ses retours.
2. **Finir les effets 3D** : valider et exporter le dôme, faire l'horloge colossale, puis brancher la sphère, le cadran de Grigora, le dôme et l'horloge.
3. **Animations du joueur** : ajouter playerAnimator et brancher les poses de lancement.
4. **Nacht Faust** : validation de la liste, puis le code (Magie de l'Ombre, modes Unite, ressource « Puissance démoniaque »), les modèles (Nacht, 4 tenues Unite, démons, épée et boucliers), le boss et son IA.
5. **Équilibrage et polish** : dégâts testés en jeu, sons, retrait des logs de diagnostic.
