# Prompt à coller dans la nouvelle conversation

---

Tu vas créer avec moi un mod Minecraft **Forge 1.20.1**, autonome (pas un addon), qui reprend le **système de compétences et le ressenti de Jujutsu Craft** mais dans l'univers de **Black Clover**. Je parle français, réponds-moi en français.

## 1. Le principe (calqué sur Jujutsu Craft)

Jujutsu Craft, c'est : une barre d'énergie occulte, une technique attribuée au joueur, des compétences qu'on fait défiler et qu'on lance avec des touches, des coups physiques renforcés, des techniques ultimes très destructrices, des PNJ/boss, et une progression. Transpose tout ça :

| Jujutsu Craft | Black Clover (ce mod) |
|---|---|
| Énergie occulte (CE) | **Mana (魔力)** : barre HUD, régénération, quantité max qui monte avec le niveau |
| Technique innée | **Attribut magique** lié au **grimoire** |
| Obtenir sa technique | **Recevoir son grimoire** (item, cérémonie de la Tour des grimoires, ou via commande/œuf de spawn pour les tests) |
| Défilement + lancement des compétences | Grimoire tenu en main ou porté : touche pour changer de sort, touche pour lancer, sorts chargeables (maintenir) |
| Renforcement corporel | **Mana Reinforcement** (coups de base boostés par le mana) |
| Extension de territoire | **Mana Zone** (adaptation gameplay : zone où les sorts du lanceur sont plus forts et plus précis) |
| Boss / PNJ | Personnages de Black Clover en boss, avec IA de combat qui utilise leurs vrais sorts |

**Architecture voulue** : un système générique (registre d'attributs → liste de sorts → coût en mana / temps de recharge / charge / dégâts qui montent avec le coût), pour pouvoir ajouter d'autres personnages ensuite sans tout réécrire. Le premier attribut et le premier personnage sont **Julius Novachrono**.

## 2. Premier personnage : Julius Novachrono, lore accurate

**Règle absolue : tout doit coller au lore.** Avant d'écrire le code des sorts, **fais une recherche web** (Black Clover Wiki sur Fandom, pages Julius Novachrono et Time Magic, chapitres du manga) et donne-moi la liste de ses sorts avec leur nom japonais/anglais, ce qu'ils font, et où ils apparaissent. Je valide la liste avant que tu codes. N'invente aucun sort sans me le signaler comme « adaptation gameplay ».

Ce que je sais déjà (à vérifier et compléter) :
- 28e **Empereur-Mage** (Wizard King) du Royaume de Trèfle, ancien capitaine de l'escouade **Cerf Gris**. Il est passionné de magie et curieux de toutes les formes de magie.
- **Grimoire à quatre feuilles**, attribut **Magie du Temps (時間魔法)**.
- Sorts connus à confirmer : **Chrono Stasis** (fige le temps d'une cible ou d'un projectile), **Chrono Anastasis** (remonte le temps d'une cible pour la restaurer ou la soigner), et l'**accumulation de temps** : il vole et stocke du temps, qu'il peut réutiliser.
- Accélération de son propre temps : vitesse surhumaine, il frappe avant que l'adversaire réagisse.
- Spoiler à respecter si on fait une forme avancée : son lien avec **Lucius Zogratis**.

Gameplay attendu pour Julius :
- 5 à 7 sorts fidèles au lore, plus un sort ultime.
- Une ressource secondaire **« Temps stocké »** : on la remplit en touchant ou en figeant des ennemis, et elle alimente le sort ultime ou la remontée du temps.
- Un pouvoir au niveau d'un Empereur-Mage, mais équilibré : les dégâts doivent être testés en jeu, pas juste multipliés.

## 3. Visuel et destruction

- Les sorts doivent être **beaux et impressionnants**, avec une identité claire :
  - cadrans d'horloge dorés et blancs en cercles magiques ;
  - chiffres, aiguilles et engrenages lumineux ;
  - distorsions ;
  - ennemis figés en gris/sépia avec les particules arrêtées en l'air.
- **Destruction** quand le lore le justifie : cratères, blocs arrachés, ondes de choc. Prévois une option pour la désactiver (gamerule ou config).
- Utilise des **particules custom**, des rendus d'entités et éventuellement des shaders légers. Ajoute un tremblement d'écran, un arrêt sur image à l'impact et des sons.
- Un **HUD** propre pour la barre de mana, le sort sélectionné et le temps stocké.

## 4. Modèles avec Blockbench

Tu as le droit d'utiliser **Blockbench via son serveur MCP** (endpoint `http://localhost:3000/bb-mcp`, Blockbench doit rester ouvert) pour créer :
- le **modèle du boss Julius Novachrono** :
  - fidèle au character design ;
  - grande robe d'Empereur-Mage avec cape, cheveux longs et ondulés ;
  - vérifie les références visuelles ;
  - animations (idle, lancement de sort, téléportation/accélération) avec GeckoLib ;
- le **modèle 3D du grimoire de Julius** : grimoire à quatre feuilles, flottant à côté du joueur et ouvert pendant les sorts comme dans l'anime ;
- si utile, les effets 3D : cadrans d'horloge, projectiles.

Montre-moi des captures Blockbench à chaque étape importante. Je veux valider le design avant l'export.

## 5. Dépendances et environnement

- Java 17 (Temurin), Forge 1.20.1 (47.x), Gradle wrapper, mappings officiels (ou Parchment).
- **GeckoLib 4.x** pour 1.20.1 : modèles et animations du boss et du grimoire.
- **playerAnimator** (KosmX), si tu veux animer le joueur pendant les sorts.
- Optionnel : JEI pour les tests.

Vérifie les versions exactes compatibles avant de les ajouter.

## 6. Méthode de travail

1. Recherche lore, puis liste des sorts à valider avec moi.
2. Squelette du mod : mana, grimoire, HUD, touches, réseau client/serveur, système de sorts générique.
3. Sorts de Julius un par un, que je teste en jeu entre chaque lot.
4. Modèles Blockbench (grimoire, puis boss), puis IA du boss.
5. Équilibrage et polish visuel.

Règles :
- Compile avec `gradlew build` après chaque lot et corrige les erreurs avant de me rendre la main.
- **Ne copie jamais le jar dans le dossier mods pendant que Minecraft tourne** : vérifie d'abord que `javaw` n'est pas lancé.
- Teste réellement que les dégâts s'appliquent. Ajoute des logs de diagnostic temporaires si un coup ne fait rien.
- Propose-moi des améliorations avant de les faire.
- Dossier du projet : `<À REMPLIR : chemin du dossier que tu as créé>`
- Instance CurseForge de test : `<À REMPLIR : chemin du dossier mods>`

Commence par la recherche lore sur Julius et par la liste des sorts.
