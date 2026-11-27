# Black Clover: Grimoires

Mod Minecraft **Forge 1.20.1** qui apporte la magie de *Black Clover* : mana, grimoires, sorts à charger et à enchaîner, boss. Le système de compétences s'inspire de Jujutsu Craft. Premier attribut : la **Magie du Temps de Julius Novachrono**, fidèle au manga.

> Projet de fan, non officiel, sans lien avec Yūki Tabata, Shueisha ou Mojang.

L'état détaillé du code et des modèles 3D est dans [ETAT_AVANCEMENT.md](ETAT_AVANCEMENT.md).

## Fonctionnalités

- **Mana** : barre, régénération et progression jusqu'au niveau 50. Les coups au corps-à-corps sont renforcés par le mana (Mana Reinforcement).
- **Grimoire** : il choisit son porteur, flotte à côté de lui et s'ouvre quand il lance un sort (modèle 3D Blockbench et GeckoLib).
- **Magie du Temps** : 9 sorts, un ultime et un passif, sourcés dans le manga (sauf mention contraire) :
  - Chrono Stasis, Chrono Stasis Grigora, Renvoi accéléré, Accélération temporelle ;
  - Vieillissement accéléré, Inversion temporelle, Chrono Anastasis ;
  - Mana Zone : amplifie la puissance, la portée et la durée des gels ;
  - Sphères de temps condensé (adaptation) : une sphère par main, une par adversaire, qui explosent ;
  - Chrono Anastasis Ultime ;
  - Résurrection temporelle.
- **Boss Julius Novachrono** : animé, avec une IA qui utilise ses vrais sorts et une barre de boss.
- **Effets visuels** : cadrans d'horloge dorés, ennemis figés en sépia, particules arrêtées dans le temps, tremblement d'écran.
- **Destruction** activable ou non (gamerule `bcSpellDestruction` et config).

## Installation (joueur)

1. Installer Minecraft **1.20.1** avec **Forge 47.x**.
2. Mettre dans le dossier `mods` :
   - le jar du mod (`blackclover-<version>.jar`) ;
   - **GeckoLib 4.8+** pour Forge 1.20.1.

## Commandes en jeu

| Touche / commande | Effet |
|---|---|
| **R** (maintenir) | Charger puis lancer le sort sélectionné |
| **V** / **G** | Sort suivant / précédent |
| `/blackclover grimoire <joueur> blackclover:time` | Donner un grimoire de la Magie du Temps |
| `/blackclover mana <joueur>` | Remplir le mana et le temps stocké, remettre les recharges à zéro |
| `/blackclover level <joueur> <1-50>` | Changer le niveau magique |
| `/blackclover reset <joueur>` | Retirer l'attribut |
| `/gamerule bcSpellDestruction false` | Désactiver la destruction de blocs |

## Développement

Prérequis : **Java 17**.

```powershell
.\gradlew.bat build
```

```powershell
.\gradlew.bat runGameTestServer
```

- `build` produit le jar dans `build/libs/blackclover-<version>.jar`.
- `runGameTestServer` lance les tests automatiques en jeu (`src/main/java/com/blackclover/mod/test`).

### Lancer le client de dev

Les mixins de GeckoLib visent les noms SRG de Minecraft. Pour `runClient`, il faut d'abord générer la table de correspondance (une seule fois, après le premier `build`) :

```powershell
$m = "$env:USERPROFILE\.gradle\caches\minecraftforge\forgegradle\mavenizer\caches\mcp\de\oceanlabs\mcp\mcp_config\1.20.1-20230612.114412"; java tools/MakeMixinRemap.java "$m\data\mapings\official\1.20.1\official-1.20.1-srg.tsrg.gz" "$m\client\data\mappings\joined.tsrg" tools/srg-to-official.srg
```

```powershell
.\gradlew.bat runClient
```

## Structure

| Dossier | Contenu |
|---|---|
| `src/main/java/com/blackclover/mod/magic` | Système générique de sorts et d'attributs |
| `src/main/java/com/blackclover/mod/magic/time` | Magie du Temps et sorts de Julius |
| `src/main/java/com/blackclover/mod/entity` | Effets visuels, grimoire flottant, boss |
| `src/main/java/com/blackclover/mod/client` | HUD, rendu, particules, touches |
| `src/main/resources/assets/blackclover` | Modèles GeckoLib (`geo/`, `animations/`), textures, langues (fr/en) |
| `blockbench/` | Sources Blockbench (`.bbmodel`) et captures de validation |
| `tools/` | Outils de développement |
| `LORE_*.md` | Recherche lore et listes de sorts validées |

## Ajouter un personnage

1. Créer une classe qui étend `MagicAttribute`, avec ses sorts (classes qui étendent `Spell`).
2. L'enregistrer dans `MagicAttributes`.
3. Ajouter les traductions dans `assets/blackclover/lang/`.

Le HUD, les touches, le réseau, le grimoire flottant et la progression marchent sans autre modification.
