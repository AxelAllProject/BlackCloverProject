# Black Clover: Grimoires

Mod Minecraft **Forge 1.20.1** qui apporte la magie de *Black Clover* : mana, grimoires, sorts à charger et à enchaîner, progression RPG et PNJ. Le système de compétences s'inspire de Jujutsu Craft. Premier attribut : la **Magie du Temps de Julius Novachrono**, inspirée du manga avec des adaptations pour Minecraft.

> Projet de fan, non officiel, sans lien avec Yūki Tabata, Shueisha ou Mojang.

Toute la documentation part de [docs/README.md](docs/README.md). L'état détaillé du code et des modèles 3D est dans [docs/projet/ETAT_AVANCEMENT.md](docs/projet/ETAT_AVANCEMENT.md).

Le [guide pratique PDF](output/pdf/BlackClover_Guide_Developpement.pdf) présente l'architecture et les étapes pour ajouter un kit de personnage, un sort, un boss, des ressources, un HUD ou un menu. Ses huit pages distinguent les systèmes existants des évolutions proposées et contiennent trois classes d'exemple vérifiées par compilation Java 17.

Pour régénérer le guide, utiliser Python avec `reportlab`, puis `python3 tools/build_development_guide.py`. Le [générateur et le contenu source](tools/build_development_guide.py) sont versionnés ; cette dépendance documentaire n'est pas ajoutée au mod.

## Fonctionnalités

- **Combat** : combos universels aux poings et à l’épée, cinq coups animés, projection au dernier coup et enchaînement avec les sorts.
- **RPG** : niveau global jusqu’à 50, création du personnage, cinq races, quatre royaumes, entraînement, neuf rangs et exploits. Le [guide RPG](docs/gameplay/RPG.md) décrit le menu, les réglages et les points d’extension.
- **Mana** : barre et régénération. Les coups au corps-à-corps sont renforcés par le mana (Mana Reinforcement).
- **Grimoire** : il choisit son porteur, flotte à côté de lui et s'ouvre quand il lance un sort (modèle 3D Blockbench et GeckoLib).
- **Magie du Temps** : 10 sorts actifs et un passif de résurrection. Julius combine contrôle temporel, mobilité, soin et quatre attaques explosives. Le [guide de l'arsenal](docs/gameplay/JULIUS_OFFENSIF.md) décrit les sorts, les cratères et leurs réglages.
- **PNJ** : Julius et trois mages génériques apparaissent selon les biomes, la rareté et la diplomatie. Ils utilisent le moteur de mêlée commun et les sorts compatibles.
- **Effets visuels** : sphères cyan, cadrans à plat, ennemis figés en bleu froid et tremblement d’écran.
- **Destruction** activable ou non (gamerule `bcSpellDestruction` et config).

## Installation (joueur)

1. Installer Minecraft **1.20.1** avec **Forge 47.x**.
2. Mettre dans le dossier `mods` :
   - le jar du mod (`blackclover-<version>.jar`) ;
   - **GeckoLib 4.8+** pour Forge 1.20.1 ;
   - **Player Animator 1.0.2-rc1+1.20**, édition Forge ;
   - **bendy-lib 4.0.0**, édition Forge (coudes et genoux des animations de combat).

## Commandes en jeu

| Touche / commande | Effet |
|---|---|
| **J** | Ouvrir le grimoire RPG |
| **B** | Alterner entre poings et épée |
| **Clic gauche** | Enchaîner les trois coups de base du style choisi. Main principale vide aux poings, épée équipée pour le style à la lame |
| **X** | Assaut : approche selon le rang (bond, dash, téléportation), quatre coups, le dernier projette et creuse |
| **W** (Z en QWERTY) | Projection : un coup qui projette |
| **C** (maintenir) | Garde d’esquive : seule façon d’esquiver, sorts comme mêlée ; aucune attaque tant qu’elle est tenue |
| **H** + direction | Dash au sol. Sans direction, le dash part vers l’avant |
| **R** (maintenir) | Charger puis lancer le sort sélectionné |
| **V** / **G** | Sort suivant / précédent |
| **N** | Ouvrir ou refermer la Zone de mana, une fois débloquée par l’histoire |
| `/blackclover grimoire <joueur> blackclover:time` | Donner un grimoire de la Magie du Temps |
| `/blackclover mana <joueur>` | Remplir le mana et le temps stocké, remettre les recharges à zéro |
| `/blackclover level <joueur> <1-50>` | Changer le niveau RPG |
| `/blackclover chapter <joueur>` | Terminer le chapitre d’histoire en cours (essais) |
| `/blackclover fame <joueur> <quantité>` | Ajouter de la renommée (essais) |
| `/blackclover unlock <joueur> <mana_skin\|mana_zone>` | Accorder une capacité de l’histoire (essais) |
| `/blackclover reset <joueur>` | Retirer l'attribut et les capacités accordées |
| `/gamerule bcSpellDestruction false` | Désactiver la destruction de blocs |

Pour observer un duel autonome, place un chevalier de Clover et un éclaireur de Spade à quelques blocs l’un de l’autre avec leurs œufs du menu créatif. Les deux factions se détectent naturellement.

Pour le duel d’élite, utilise les œufs de **Patry** et de **Julius** dans une arène ouverte.

La progression suit l’histoire de Black Clover : touche **J**, onglet **Histoire**. Voir [docs/gameplay/PROGRESSION.md](docs/gameplay/PROGRESSION.md).

## Développement

Le mod cible **Java 17**, résolu par la toolchain Gradle. Utiliser le wrapper fourni. La procédure complète, les limites des tests et les résultats récents sont dans [docs/technique/TESTING.md](docs/technique/TESTING.md) et [docs/technique/BASELINE.md](docs/technique/BASELINE.md).

macOS / Linux :

```sh
./gradlew build renameJar
./gradlew runGameTestServer
```

Windows PowerShell :

```powershell
.\gradlew.bat build renameJar
```

```powershell
.\gradlew.bat runGameTestServer
```

- `renameJar` produit le JAR remappé dans `build/libs/blackclover-<version>.jar`. Le JAR `-unobfuscated` est destiné au développement.
- `runGameTestServer` lance les tests automatiques en jeu (`src/main/java/com/blackclover/mod/test`).

### Lancer le client de dev

Les mixins de GeckoLib visent les noms SRG de Minecraft. La tâche `prepareDevMixinRemap` génère automatiquement la table de correspondance locale avant les lancements de développement, à partir du cache Gradle utilisé.

```sh
./gradlew runClient
```

```powershell
.\gradlew.bat runClient
```

## Structure

| Dossier | Contenu |
|---|---|
| `src/main/java/com/blackclover/mod/magic` | Système générique de sorts et d'attributs |
| `src/main/java/com/blackclover/mod/magic/time` | Magie du Temps et sorts de Julius |
| `src/main/java/com/blackclover/mod/entity` | Effets visuels, grimoire flottant, PNJ |
| `src/main/java/com/blackclover/mod/rpg` | Statistiques, progression, races, factions et apparitions |
| `src/main/java/com/blackclover/mod/client` | HUD, rendu, particules, touches |
| `src/main/resources/assets/blackclover` | Modèles GeckoLib (`geo/`, `animations/`), textures, langues (fr/en) |
| `blockbench/` | Sources Blockbench (`.bbmodel`) et captures de validation |
| `tools/` | Outils de développement |
| `.maestro/` | Orchestration d’agents Maestro : déclencheurs Cue et documents Auto Run ([guide](docs/maestro/README.md), [fiches de lancement](docs/maestro/README.md#lancer-un-workflow)) |
| `docs/` | Toute la documentation, rangée par thème : [docs/README.md](docs/README.md) |

## Ajouter un personnage

Le [modèle de personnage à copier](examples/character/README.md) contient une magie à deux sorts, un PNJ animé, un œuf et les exports Blockbench. Il indique les blocs à ajouter aux registres existants.

1. Créer une classe qui étend `MagicAttribute`, avec ses sorts (classes qui étendent `Spell`).
2. L'enregistrer dans `MagicAttributes`.
3. Ajouter les traductions dans `assets/blackclover/lang/`.

Le HUD, les touches, le réseau et la progression utilisent déjà l'attribut. Les ressources du nouveau grimoire doivent être ajoutées ; le renderer de l'objet en main reste actuellement fixé à Julius. Déclare le personnage dans `RpgCharacters` pour lui donner son propre nom dans la sélection. Le [guide RPG](docs/gameplay/RPG.md) détaille les réglages et le branchement d’un PNJ.

Guides de production (ultimes cinématiques, combat dynamique, esquive) : [docs/guides/README.md](docs/guides/README.md).
