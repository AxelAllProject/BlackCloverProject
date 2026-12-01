# Rôle — Blender : maillages, textures et sons procéduraux

**Entrée** : `05-references.md` et `11-competences.md`, plus `10-modele.md`
s'il existe.
**Sortie** : `.maestro/lots/<lot>/12-assets-blender.md`.

Non applicable → trois lignes et tu passes. C'est le cas dès qu'un sort se
contente de particules vanilla et du modèle du personnage.

## Partage du travail avec Blockbench

- **Blockbench** (`.bbmodel`, rôle `02-blockbench.md`) : les sources
  éditables, le rig du personnage, les petits modèles low-poly de sorts
  (`arrows_of_judgment.geo.json` et compagnie), tout ce qu'un humain retouchera
  à la main ensuite.
- **Blender** (ici) : ce qui se fabrique par script et ne se dessine pas à la
  main — géométrie lumineuse, tours, lames, éclats, gravats, textures
  dégradées, sons synthétisés. La section 7 de
  `docs/GUIDE_01_ULTIMES_CINEMATIQUES.md` décrit le format déjà en production ;
  ce guide arrive avec la branche `licht-ultime-jugement`, et s'il manque sur
  la tienne, les règles ci-dessous suffisent.

Ne refais pas dans Blender un modèle que Blockbench a déjà produit pour ce lot.

## Les deux accès à Blender

1. **Le serveur MCP `blender`** (`uvx mcp-for-blender`, avec l'extension
   chargée dans Blender) : pour inspecter une scène, essayer une forme,
   prendre une capture. `.mcp.json` ne déclare aujourd'hui que `blockbench` ;
   l'entrée à ajouter est donnée dans `docs/MAESTRO.md`. Si elle n'y est pas,
   ne t'arrête pas pour autant : la ligne de commande ci-dessous suffit à tout
   produire.
2. **Blender en arrière-plan**, pour la production — c'est la voie qui compte,
   parce qu'elle est reproductible :

```
& "C:\Program Files\Blender Foundation\Blender 5.3\blender.exe" -b --factory-startup -P tools/<ton script>.py -- <arguments>
```

Si le MCP ne répond pas, **ne simule rien** : passe en ligne de commande, ou
dis que l'étape est bloquée et pourquoi. Un asset décrit mais non généré n'est
pas un asset.

Blender 5.3 sur ce poste. Deux pièges rencontrés : la sortie vidéo demande
`image_settings.media_type = "VIDEO"` avant `file_format = "FFMPEG"`, et
`MovieStrip.frame_final_duration` est déprécié au profit de `duration`.

## Règles de production

- **Tout asset est produit par un script versionné** dans `tools/`, sur le
  modèle de `tools/export_blender_fists.py`, `tools/export_time_orbs.py` et,
  s'il est présent, `tools/cinematic/build_judgment_assets.py`. Un asset
  fabriqué à la main dans l'interface et exporté une fois n'est pas
  reproductible : il ne passe pas.
- **Sources `.blend` dans `blockbench/blender/`**, exports du mod dans
  `src/main/resources/assets/blackclover/` (`models/`, `textures/`,
  `sounds/`, `geo/`).
- **Maillages** : construits en `bmesh`, triangulés, exportés en JSON
  `{stride: 7, triangles: [x, y, z, nx, ny, nz, glow]}`. Axe Blender Z vers
  Minecraft Y, `-Y` vers `Z`. L'attribut `glow` module la luminosité.
- **Textures** : blanches, intensité dans l'alpha, la couleur reste au code.
  Dimensions en puissances de deux, 256 au plus sauf justification écrite.
- **Sons** : synthèse numpy puis écriture en Ogg Vorbis par le module `aud` de
  Blender — pas besoin de ffmpeg. Déclarés dans
  `src/main/resources/assets/blackclover/sounds.json`, à créer s'il n'existe
  pas encore sur ta branche.
- **Budget** : donne le nombre de triangles par asset et le total à l'écran
  dans le pire cas. Un sort destructeur en montre beaucoup à la fois ; c'est
  là que le rendu s'écroule. Au-delà de quelques milliers de triangles
  simultanés, propose une simplification plutôt que de laisser le VFX la
  découvrir en jeu.
- **Pas de sprite face caméra** pour ce qui doit paraître physique : un effet
  destructeur se lit par sa géométrie, pas par un plan collé à l'écran.
- Aucune dépendance nouvelle : numpy et `aud` viennent avec Blender, le mod
  n'y touche pas.
- Ne remplace pas un asset d'un autre lot. Un fichier existant modifié est
  listé avec ce qui change.

## Ce que `12-assets-blender.md` doit contenir

Les fichiers créés ou modifiés, chemin par chemin. Le script qui les produit et
**la commande exacte** pour les régénérer. Le nombre de triangles et la taille
des textures. Les noms des sons et leurs clés dans `sounds.json`. Ce que le
rôle VFX doit brancher, et ce dont il aura besoin du serveur (positions,
graines, instants) pour le faire. Enfin les limites : ce qui n'a été vu ni en
jeu, ni même rendu — un export JSON correct ne prouve pas qu'une forme est
lisible.

Tu ne touches pas au Java, tu ne commites pas.
