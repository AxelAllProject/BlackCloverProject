---
type: report
title: Lot yami-tenebres — animations
created: 2026-11-30
tags:
  - lot
  - yami
  - animation
related:
  - '[[10-modele]]'
  - '[[11-competences]]'
---

# Lot `yami-tenebres` — animations

**Rien n'a été vu en jeu. Aucun Java modifié, aucune compilation, aucun GameTest lancé.** Les poses
GeckoLib ont été regardées image par image dans Blockbench ; les poses du joueur ne l'ont été nulle part.

## Fichiers

| Fichier | Contenu |
| --- | --- |
| `animations/yami_sukehiro.animation.json` | +10 clips GeckoLib `animation.<clip>` ; les quatre clips d'origine sont identiques octet pour octet |
| `animations/yami_player.animation.json` | **nouveau** : les 10 mêmes clips, `animation.combat.dark.<clip>`, au format « baked » de `CombatAnimations` (Player Animator) |
| `blockbench/yami_sukehiro.bbmodel` | +10 clips, pour qu'un réexport ne les perde pas ; tout le reste est identique |
| `tools/anim/make_yami_clips.py` | **nouveau** : source unique des poses ; `python3 tools/anim/make_yami_clips.py [--check]` |

Les deux premiers chemins sont sous `src/main/resources/assets/blackclover/`. Ne pas retoucher les
clips à la main : modifier le script et le relancer. Aucun reciblage : toutes les poses sont écrites
pour ce lot. Epic Fight n'est pas utilisé.

## Clips

Contact et durée en ticks. Une clé existe exactement au tick de contact, pour chaque os.

| Clip | Durée | Contact | Lecture | Temps forts |
| --- | ---: | ---: | --- | --- |
| `dark_cloaked_slash` | 14 | **5** | une fois | armé à 1,5, arrêt jusqu'à 4, lame devant à 5, dépassement jusqu'à 8 |
| `death_thrust` | 22 | **9** | une fois | lame à l'œil 2–5, buste baissé et fente 6–8, extension à 9, tenue jusqu'à 11, arrachement à 13 |
| `ki_perception` | 12 | aucun (repère 4) | une fois | épaules basses, main à la hanche 4–9, tête immobile |
| `ki_perception_dodge` | 8 | aucun (repère 2) | une fois | profil atteint à 2, tenu jusqu'à 5 |
| `ki_perception_riposte` | 10 | **4** | une fois | ticks 0–2 identiques à l'esquive, lame haute à 3, coupe à 4 |
| `black_hole` | 18 | **8** | une fois | bras libre armé 4–6, tendu à 8, rappelé à 11,5 (poigne) |
| `black_moon` | 28 | **16** | une fois | lame verticale à 5, descente lente 8–15, arrêt net à 16, tenue jusqu'à 19 |
| `dimension_slash_charge` | 40 | aucun (repère 20) | `hold_on_last_frame` | garde haute à 7, tremblement croissant dès 9 |
| `dimension_slash_hold` | 8 | aucun | boucle | même garde, tremblement maximal, après la charge |
| `dimension_slash` | 26 | **10** | une fois | lame derrière l'épaule 4,5–8,5, coupe à 10, corps quasi figé 11–16 |

L'implosion de `black_hole` (44) et la fermeture de `dimension_slash` (22) n'ont pas de pose propre :
Yami est déjà libre. La fermeture tombe pendant le retour en garde.

## À lire par le Développeur Java

- **GeckoLib** : jouer ces clips par un contrôleur, tels quels. Ils sont écrits pour le rig de Yami.
- **Option B** : `CombatAnimations.reload` ne lit pas `yami_player.animation.json`. Ajouter sa lecture
  avec `baked = true`. Le préfixe `animation.combat.` et `impact_progress` sont ceux que `read` exige.
  `CombatAnimations.clip` nomme un clip par `CombatStyle` : prévoir un accès par nom, sans nouveau
  créneau de mêlée. Progression attendue par `sample` : `0,5 × tick / contact`, puis
  `0,5 + 0,5 × (tick - contact) / (durée - contact)`. Pour les clips sans contact, prendre le repère.
- `sample` ne boucle pas : pour `dimension_slash_hold`, replier soi-même le temps sur 8 ticks.
- **Main secondaire** : `SwordPlayerAnimation` laisse `arm_left` inanimé si elle porte un objet. Le
  grimoire y est souvent : ne pas reprendre cette règle pour les sorts, sinon la main de
  `black_hole` et les prises à deux mains disparaissent.
- **Couches** : la pose d'un sort doit passer devant celle de la mêlée, sur un canal distinct.
- **Riposte** : lancer `ki_perception_riposte` au tick de l'esquive si l'auteur est à portée, sinon
  `ki_perception_dodge`. Jusqu'au tick 2, les poses sont identiques ; ensuite le changement saute.
- **Ultime** : `charge`, puis `hold` au tick 40, puis `dimension_slash` au relâchement. La charge finit
  exactement sur la première image de la boucle et du relâchement. Un relâchement entre 20 et 39
  saute de 5,2° au plus sur un os (tremblement), à absorber par le fondu.
- **Lame** : `weapon` visible et `katana_hilt` masqué, sauf pendant `ki_perception` où la main est à
  la hanche : `weapon` masqué, `katana_hilt` visible. Vrai pour l'apparence A seulement.
- `blade_base` et `blade_tip` suivent `weapon` : les traînées peuvent s'y accrocher.
- **Marche** : les jambes sont animées. Pendant un sort en marchant, les pieds glisseront, sauf si le
  code laisse les jambes à `walk` quand le joueur se déplace. À décider à l'intégration.
- **Reprise libre** : le clip continue après la sortie. Toute action du joueur doit le remplacer.

## Précision sur `10-modele.md`

« Un clip partagé joué tel quel est faux sur ce rig » est vrai avec la liaison de `ClientRenderers.patry`
(Y et Z des rotations inversés). Lus **nativement** par GeckoLib, les mêmes angles donnent le miroir
du joueur : le bon résultat sur un rig gaucher. C'est ce que font les clips de ce lot, calculés
d'après le bytecode de GeckoLib 4.8.6 et le code de `CombatAnimations`. Le choix « garder le rig
gaucher » (défaut de `10-modele.md`) est appliqué ; le retourner imposerait de reprendre le script.

## Contrôles exécutés (statiques)

- Contact de chaque clip égal à `11-competences.md`, clé présente au tick pour chaque os, des deux côtés.
- Aucun os inconnu du `.geo.json` ; racine à X = Z = 0 sur toutes les clés (abaissement de 4,7 px au plus).
- Départ et fin des clips d'action : même pose neutre, sauf l'ultime (garde haute).
- Au contact, la lame du joueur a la même direction que celle de Yami, en miroir (écart 0,00°), en
  supposant l'objet incliné de 10° vers le bas au repos, valeur calculée depuis `yami_katana.json`.
- Pistes échantillonnées au quart de tick : entre deux clés, l'écart aux courbes d'origine atteint
  18° au pire (poignet de la riposte, 1/8 de tick avant le contact), 0 aux clés.
- `bbmodel` relu dans Blockbench 5.2.3 : 14 clips, texture trouvée, fermé sans enregistrer.
- Vus dans Blockbench, de profil ou de trois quarts : les poses clés des dix clips, sauf
  `dimension_slash_hold`, déduit de la charge. Après cette lecture, les bras de la garde haute ont été
  relevés pour dégager le visage : **cette retouche n'a pas été revue**.

## Non vérifié

- Tout rendu en jeu : fluidité, transitions, fondu d'entrée, hitstop, lisibilité à distance.
- Les poses Player Animator, la première personne, le bras slim et la main gauche.
- Intersections du sabre, de la cape et du fourreau en mouvement ; arrêts sur image des VFX.
- Doigts et genoux n'existent pas sur le rig : la poigne et le genou plié sont suggérés par le bras
  et l'écart des jambes.
- Le dégât de `dimension_slash` touche à 36 blocs et celui de `black_moon` n'existe pas : le clip ne
  dit rien de la portée, c'est le rôle des VFX.
