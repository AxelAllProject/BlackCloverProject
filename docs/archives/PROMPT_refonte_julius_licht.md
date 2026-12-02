# Prompt — Refonte des sorts de Julius et de la lumière (Licht / Patry)

> Prompt validé par l'utilisateur le 2026-11-30. Il décrit le lot à réaliser ; il ne remplace pas
> [AGENTS.md](../../AGENTS.md) ni les guides de `docs/`.

## Objectif

Rendre les kits de la **Magie du Temps** (Julius Novachrono) et de la **Magie de Lumière**
(Licht / Patry, `magic/light`) **plus dynamiques, plus destructeurs et plus spectaculaires**, en
réduisant le nombre de sorts au lieu de l'augmenter : moins de boutons, plus d'impact.

## Contraintes conservées

- Minecraft 1.20.1 / Forge / Java 17, aucune nouvelle dépendance.
- Autorité serveur pour les dégâts, le mana, le gel et la destruction ; le client ne fait que rendre.
- Réutiliser `MagicAttribute`, `Spell`, `SpellCaster`, `ManaData`, `TimeOffense`, `LightCombat`,
  `TimeEffectEntity`, `LightEffectEntity`, `BlockHistory`, les paquets réseau existants.
- La destruction reste pilotée par la gamerule `bcSpellDestruction` + la config (`spellDestruction`,
  `bossDestruction`, résistance et taille des cratères). Rien ne casse de blocs si l'utilisateur
  coupe la gamerule.
- Pas de duplication d'items ni de blocs : les blocs détruits ne lâchent pas de loot et sont
  enregistrés dans `BlockHistory` pour rester restaurables par Chrono Anastasis.
- Les modèles Blockbench et leurs animations sont conservés et réutilisés (sphère de stasis, cadrans,
  dôme, horloge colossale, six modèles de lumière).

## 1. Julius — nettoyage du kit (14 → 10 sorts)

### À supprimer

| Sort retiré | Raison | Où part son effet |
|---|---|---|
| `mana_zone` | demandé par l'utilisateur ; buff invisible qui gonflait tout le kit | supprimé, y compris `powerFactor`, `rangeFactor`, le bonus de durée de gel et le bonus de vitesse des orbes |
| `time_stop` | doublon de `chrono_stasis` (même résultat : tout est figé autour de Julius) | absorbé par `chrono_stasis` chargé (cadran `STOP_DIAL`, gel de zone, projectiles et orbes en vol) |
| `accelerated_return` | doublon de la posture Grigora, demandé en fusion | fusionné dans `chrono_stasis_grigora` |
| `chrono_anastasis_ultimate` | doublon de `chrono_anastasis` (même sort, autre échelle) | absorbé par `chrono_anastasis` à pleine charge + Temps stocké (horloge colossale, soin des alliés, gel long, contrecoup) |

### Kit final, dans l'ordre du HUD

1. `chrono_stasis` — gel ciblé ; chargé, il devient l'arrêt du temps de zone.
2. `chrono_stasis_grigora` — **le sort fusionné** (voir §2).
3. `time_acceleration` — dash + fenêtre de vitesse extrême.
4. `accelerated_aging` — vol de temps, poussière.
5. `time_reversal` — rembobinage des blessures.
6. `chrono_anastasis` — zone de rembobinage, colossale à pleine charge.
7. `condensed_time` — salve d'orbes (BARRAGE).
8. `chrono_blast` — orbe rapide (BLAST).
9. `chrono_burst` — nova autour de Julius (BURST).
10. `chrono_cataclysm` — ultime, cratère en plusieurs vagues (CATACLYSM).

## 2. Sort fusionné : Grigora → Accélération inverse (maintien / relâchement)

Un seul sort, sur la touche de lancement (`CAST`, maintien puis relâchement — l'utilisateur peut la
réassigner sur le clic gauche dans les contrôles).

**Tant que la touche est maintenue** (posture Grigora, fenêtre de 5 s) :

- tout projectile hostile qui entre dans la portée est **arrêté net en l'air** ;
- **la sphère modélisée de Chrono Stasis reste accrochée au projectile** (`STASIS_SPHERE` attachée à
  l'entité, elle suit et ne disparaît pas tant que le sort n'est pas relâché) ;
- les orbes de temps hostiles en vol (`TimeOffense`) sont figés eux aussi ;
- un attaquant au corps à corps qui frappe Julius pendant la posture est figé et son coup annulé ;
- chaque prise rapporte du Temps stocké ; le cadran de Grigora et les anneaux de particules montent
  en intensité avec la durée du maintien.

**Au relâchement** (accélération inverse) :

- tout ce qui a été attrapé repart vers le point visé, à une vitesse et avec une puissance
  d'explosion qui montent avec la durée du maintien et le nombre de prises ;
- les créatures figées par Julius sont projetées de la même façon ;
- en plus des projectiles rendus, Julius tire une **salve d'orbes inversés** (toujours quelque chose
  à l'écran, même sans prise) dont le nombre monte avec le maintien ;
- chaque impact fait un cratère en vagues, une onde de choc, un tremblement d'écran et un arrêt
  sur image bref.

## 3. Destruction : un système partagé et étagé

- Nouveau service `magic/Destruction` : file d'attente de cratères par niveau, consommés **sur
  plusieurs ticks** par couches concentriques, avec un budget de blocs par tick. Le cratère
  s'ouvre donc en vagues au lieu d'être posé d'un coup : plus spectaculaire et moins lourd.
- Chaque vague : retrait sans loot, enregistrement dans `BlockHistory`, particules de blocs cassés,
  poussière et son d'effondrement.
- `TimeCrater` est remplacé par ce service ; `TimeOffense` et `LightCombat` l'utilisent tous les deux.
- Config : taille des cratères augmentée, budget par tick réglable, destruction de la lumière
  activable (faisceau et pluie de flèches).
- `chrono_cataclysm` détone en trois vagues décalées, chacune avec son cratère : l'impact
  s'agrandit sous les yeux du joueur.

## 4. Lumière (Licht / Patry) — plus dynamique et destructrice

- `light_shaft_of_divine_punishment` : le faisceau **creuse une tranchée** dans le terrain jusqu'au
  point d'impact, pousse et soulève les cibles, cratère final.
- `arrows_of_judgment` : chaque flèche **crible le sol** (budget de blocs par défaut relevé),
  vagues plus rapprochées, secousse par vague.
- `heaven_splitting_flash` : les trois éclairs percent les blocs sur leur passage.
- `light_sword_of_judgment` : les lames explosent à l'impact (petit cratère, recul).
- `bright_judgment_whip` : le fouet laboure le sol sur sa trajectoire.
- `healing_ray_of_light` : inchangé sauf effets.
- Les six modèles Blockbench déjà branchés sont conservés, avec des durées et des échelles revues.
- `SwordMagic` (le kit du PNJ Licht) reçoit la même exigence de spectacle : croissant d'aube qui
  entaille le terrain, couronne de lames qui souffle les blocs autour de lui.

## 5. IA

- Les listes de sorts par défaut du PNJ Julius sont mises à jour (plus de `mana_zone`,
  `time_stop`, `accelerated_return`, `chrono_anastasis_ultimate`) et `chrono_cataclysm` entre dans
  ses sorts par défaut.
- Compatibilité : une configuration déjà écrite cite encore `accelerated_return`. Cet identifiant
  vaut désormais `chrono_stasis_grigora`, pour que le PNJ ne perde pas la compétence fusionnée.
- Julius continue d'intercepter les projectiles tout seul ; le sort fusionné sert de **contre** :
  s'il a des prises, il les renvoie accélérées, sinon il laisse la place à un autre sort.
- `NpcCombatGoal` : bonus de score de « finisher » quand la cible est figée ou sous 40 % de vie, pour
  que l'IA enchaîne gel → cataclysme comme un joueur.
- Patry utilise les versions destructrices des sorts de lumière sans changement de rôle.

## 6. Vérifications attendues

- `gradlew compileJava` doit passer.
- GameTests mis à jour : le test du renvoi devient un test de **maintien puis relâchement** du sort
  fusionné (prise d'une flèche, puis flèche repartie vers la cible à plus de 2 blocs/tick) ; le test
  de `time_stop` devient un test de `chrono_stasis` chargé ; les tests de lumière restent verts.
- Les textes `en_us` / `fr_fr` suivent les sorts retirés et le sort fusionné.
- Documentation mise à jour : `docs/projet/ETAT_AVANCEMENT.md`, `docs/technique/ARCHITECTURE.md`, `docs/gameplay/JULIUS_OFFENSIF.md`.
- Rapport final : fichiers touchés, ce qui a été compilé, ce qui n'a pas pu être vérifié en jeu.
