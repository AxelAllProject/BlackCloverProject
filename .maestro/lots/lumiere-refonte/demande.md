# Lot `lumiere-refonte` — demande

## Demande

- **Personnage** : Patry, magie de lumière (`blackclover:light`), classe `magic/light/LightMagic`
- **Lot** : `lumiere-refonte`
- **Compétences** : refonte des cinq premières techniques, dans l'ordre de la liste :
  1. `light_sword_of_judgment` — Épées du jugement de lumière
  2. `bright_judgment_whip` — Fouet du jugement
  3. `heaven_splitting_flash` — Éclair qui fend le ciel
  4. `light_shaft_of_divine_punishment` — Rayon du châtiment divin
  5. `healing_ray_of_light` — Rayon de soin (pas de destruction : lisibilité, timing et effets seulement)
- **En une phrase** : chaque technique doit être spectaculaire, destructrice quand elle attaque, et fidèle à l'animé, au niveau de l'ultime déjà refait.

## Références fournies

- Dossier : `references/combat/patry/<technique>/`, un sous-dossier par technique (vide tant que rien n'y a été déposé).
- Déjà sur le poste : `references/combat/anime/` (dont « Licht Rampage » et « Yami vs Licht Let Loose ») et l'index `references/combat/INDEX.md`.
- Repères internes : l'ultime refait, `docs/gameplay/ULTIME_JUGEMENT.md`, et `docs/guides/GUIDE_01_ULTIMES_CINEMATIQUES.md` pour le vocabulaire visuel.

## Décisions déjà prises

- **Destruction** : par le service existant `Destruction`, restaurable par Anastasis, budget serveur en temps. Rien pour le soin.
- **Effets** : volumes 3D fixes dans le monde, faits par script Blender ; pas de sprite face caméra pour ce qui doit paraître physique.
- **Lanceur** : joueur et PNJ (`castNpc`), comme aujourd'hui.
- **Identifiants, ordre des sorts et protocole** : inchangés sauf nécessité écrite.
- **Combat** : les sorts restent esquivables et parables selon le GUIDE_03 (esquive par grade, réserve de 20 s).
- **Coûts, recharges, dégâts** : à proposer par le PM à partir des valeurs actuelles de `LightMagic.Technique`.

## Contenu vérifié des dossiers de références

Relevé le 2026-12-02 par la tâche « Ouverture du lot » (durées lues avec
`mdls`, ffmpeg/ffprobe absents du poste ; identité des fichiers vérifiée avec
`cmp`). `references/combat/patry` et `references/combat/anime` sont des liens
symboliques vers `~/Desktop/BlackCloverProject/references/combat/`, hors git.

### `references/combat/patry/`

**Aucun sous-dossier par technique n'existe.** Les cinq dossiers annoncés
(`references/combat/patry/<technique>/`) sont **absents** : aucune vidéo,
image ni note n'est rattachée à une technique précise. Aucun `notes.md`.

Trois fichiers sont posés directement à la racine du dossier :

| Fichier | Durée | Remarque |
| --- | --- | --- |
| `01_pluie_epees_lumiere_ville.mp4` | 16 s | Identique octet pour octet à `extraits/5_variantes_magiques/01_pluie_epees_lumiere_ville.mp4` (US 59–75) |
| `Ultimate Speed!  Black Clover.mp4` | 144,9 s | Identique à `anime/Ultimate Speed!  Black Clover.mp4` |
| `Yami vs Licht Let Loose!  Black Clover.mp4` | 143,3 s | Identique à `anime/Yami vs Licht Let Loose!  Black Clover.mp4` |

Aucune de ces vidéos ne montre Patry lui-même : ce sont des passages de Licht
et de Julius. Rien de propre au fouet, à l'éclair, au rayon ou au soin.

### `references/combat/anime/`

| Fichier | Durée |
| --- | --- |
| `Dark Magic Dark Cloaked Dimension Slash!  Black Clover.mp4` | 125,6 s |
| `Licht Rampage!  Black Clover.mp4` | 156,9 s |
| `Mereoleona vs Raia!  Black Clover.mp4` | 160,3 s |
| `Ultimate Speed!  Black Clover.mp4` | 144,9 s |
| `Yami vs Licht Let Loose!  Black Clover.mp4` | 143,3 s |

« Licht Rampage » et « Yami vs Licht Let Loose » sont bien présents.

### `references/combat/INDEX.md` et extraits utiles

`INDEX.md` est présent (lien symbolique). Il classe les extraits de
`references/combat/extraits/`. Ceux qui touchent la magie de lumière :

- `extraits/5_variantes_magiques/01_pluie_epees_lumiere_ville` (US 59–75) : salve d'épées de lumière au-dessus d'une ville ;
- `extraits/5_variantes_magiques/02_licht_epees_lumiere` (YL 14–31) : rayons et épées de lumière autour de Yami ;
- `extraits/5_variantes_magiques/03_licht_barrage_lumiere` (YL 76–95) : barrage de lames de lumière en éventail ;
- `extraits/4_aerien_vitesse/02_licht_teleportation_traits` (LR 108–123) et `05_asta_licht_dash_aerien` (LR 133–142, colonne de lumière) ;
- `extraits/effets/` : image d'impact, trait de coupe.

Chaque extrait a sa planche `.jpg` de 24 images.

### Repères internes

`docs/gameplay/ULTIME_JUGEMENT.md` et `docs/guides/GUIDE_01_ULTIMES_CINEMATIQUES.md` existent.

### Conséquence pour le rôle Références

Pas de référence vidéo dédiée par technique : le fouet (`bright_judgment_whip`),
l'éclair (`heaven_splitting_flash`), le rayon du châtiment divin
(`light_shaft_of_divine_punishment`) et le soin (`healing_ray_of_light`) devront
s'appuyer sur une recherche en ligne datée, ou sur les passages de Licht les
plus proches, en le disant.
