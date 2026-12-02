# Références de combat

Dépose ici les vidéos et images de l'animé ou du manga qui servent de modèle à
une compétence. C'est le premier endroit que le rôle Maestro
[Références](../../.maestro/roles/01b-references.md) consulte ; sans rien ici,
il se rabat sur une recherche en ligne, forcément moins précise que le passage
que tu avais en tête.

## Où poser un fichier

```
references/combat/<personnage>/<competence>/
```

Minuscules, tirets, sans accent : `references/combat/licht/fleches-du-jugement/`.
Un fichier posé directement dans `references/combat/` est vu quand même, mais
il ne dit pas à quelle compétence il se rapporte.

Formats lus : vidéos `.mp4`, `.mkv`, `.webm`, `.mov`, `.gif` ; images `.png`,
`.jpg`, `.webp` ; notes `.md` ou `.txt`.

**Une note vaut une vidéo entière.** Un `notes.md` d'une ligne — « le sort est
à 1:12, regarde surtout l'impact » — évite à l'agent de découper six minutes de
vidéo pour rien.

## Rien n'est versionné ici

`.gitignore` exclut tout le contenu de `references/`, sauf ce fichier. Les
vidéos restent sur le poste : elles sont lourdes, et ce ne sont pas nos droits.
Sur une autre machine, le dossier est donc vide, et c'est normal.

Pour la même raison, aucun agent ne copie un asset trouvé ici dans le mod. Les
références se regardent et se décrivent ; les modèles, textures, animations et
sons sont fabriqués par les rôles Blockbench, Blender et VFX.

## Lire une vidéo

Un agent ouvre des images, pas des vidéos. Le découpage se fait avec :

```powershell
py tools/refs/extract_frames.py references/combat/<personnage>/<competence>/clip.mp4 --fps 4 --start 1:08 --end 1:19
```

Les images arrivent dans un sous-dossier `frames/` à côté de la vidéo. Le
script utilise ffmpeg s'il est installé, sinon Blender en arrière-plan —
aucune installation n'est nécessaire sur ce poste. Les options sont décrites en
tête de [`tools/refs/extract_frames.py`](../../tools/refs/extract_frames.py).
