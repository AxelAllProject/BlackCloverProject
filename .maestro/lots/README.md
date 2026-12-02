# Lots

Un lot = un dossier `.maestro/lots/<nom>/`. C'est la mémoire partagée du
pipeline : chaque rôle tourne dans une session neuve et ne sait que ce qu'il
lit ici.

Pour ouvrir un lot : copier `_gabarit/` sous un nom court en minuscules avec
tirets, remplir `00-cahier-des-charges.md` (au moins la demande), puis dupliquer
`.maestro/playbooks/pipeline-lot.md` en remplaçant `<LOT>` par ce nom.

Fichiers produits, dans l'ordre :

| Fichier | Rôle |
| --- | --- |
| `05-references.md` | Références (lots qui visent une fidélité à l'animé) |
| `00-cahier-des-charges.md` | PM |
| `10-modele.md` | Blockbench |
| `11-competences.md` | Skills Designer |
| `12-assets-blender.md` | Blender (lots avec assets procéduraux) |
| `20-animations.md` | Animation |
| `21-vfx.md` | VFX |
| `45-captures.md` | Captures en jeu (ultimes cinématiques) |
| `30-integration.md` | Développeur Java |
| `40-qa.md` | QA |
| `41-correctifs.md` | Correctifs |
| `50-validation.md` | Validation PM |

Un rôle non concerné laisse quand même son fichier, avec « non applicable » et
la raison : le suivant doit pouvoir distinguer « sauté » de « oublié ».

Ces documents sont versionnés : ils expliquent pourquoi le code a cette forme.
