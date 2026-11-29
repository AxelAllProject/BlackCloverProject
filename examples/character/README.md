# Modèle à copier pour créer un personnage

Cet exemple fournit une magie jouable avec deux actions, une sentinelle 3D autonome et son œuf d’apparition. Tu peux copier le lot complet dans ton projet de test, ou prendre uniquement les fichiers dont tu as besoin. Minecraft compile le contenu de `src/main/` à la racine du projet. Les fichiers de ce dossier attendent que tu les y copies.

| Je veux créer… | Fichiers de départ |
|---|---|
| Une magie jouable | `src/main/java/com/blackclover/mod/magic/demo/DemoMagic.java` et le dossier `spells/` à côté |
| Un sort instantané | `DemoPulseSpell.java` pour un cercle de particules et un son autour du joueur |
| Un sort chargé et ciblé | `DemoFocusedStrikeSpell.java` pour la préparation, la visée, les dégâts et l’effet d’impact |
| Un PNJ animé | `DemoSentinelEntity.java`, `DemoSentinelClient.java` et les trois ressources de la sentinelle |
| Un œuf pour une entité | Bloc `ModItems` ci-dessous et `models/item/demo_sentinel_spawn_egg.json` |
| Un modèle 3D | `blockbench/demo_sentinel.bbmodel` et ses exports dans `geo/`, `animations/` et `textures/entity/` |

Le kit du joueur et le PNJ sont deux points d’extension indépendants. Le joueur utilise l’attribut et le grimoire. La sentinelle est une entité Forge qui se défend quand on l’attaque. Son œuf invoque l’entité. Les poings et l’épée du joueur restent gérés par `combat/`, quel que soit l’attribut choisi.

## Copier la démo complète

1. Fusionne l’arborescence `src/main/` de cet exemple avec le `src/main/` de ton projet. Copie aussi `blockbench/demo_sentinel.bbmodel` dans ton dossier `blockbench/` si tu veux modifier le modèle.
2. Dans les deux fichiers `src/main/resources/assets/blackclover/lang/{fr_fr,en_us}.json`, ajoute les cinq clés du fichier correspondant dans `lang/` ci-joint. Garde les entrées existantes et les virgules JSON.
3. Ajoute les blocs ci-dessous à leurs emplacements. Le renderer se branche tout seul via la classe cliente copiée.

### Magie dans `MagicAttributes.java`

Insère le champ après `TIME`.

<!-- register-magic -->
```java
public static final MagicAttribute DEMO = register(new com.blackclover.mod.magic.demo.DemoMagic());
```

`setSpells(...)` fixe l’ordre de sélection. Ajoute les futurs sorts à la fin d’une liste déjà publiée, car la sélection est sauvegardée par index. Dans `Spell.cast`, renvoie `true` si le sort a produit son effet. `SpellCaster` utilise ce résultat pour payer le mana et appliquer la recharge. `builder(...).charge(20)` demande une seconde de charge à 20 ticks/s. Le premier sort illustre le lancement instantané.

### PNJ dans `ModEntities.java`

Ajoute l’import parmi les imports, le champ après `JULIUS`, et `event.put(...)` dans `attributes(...)`.

<!-- import-entity -->
```java
import com.blackclover.mod.entity.DemoSentinelEntity;
```

<!-- register-entity -->
```java
public static final RegistryObject<EntityType<DemoSentinelEntity>> DEMO_SENTINEL = ENTITIES.register("demo_sentinel",
        () -> EntityType.Builder.of(DemoSentinelEntity::new, MobCategory.MONSTER)
                .sized(0.6f, 1.72f).clientTrackingRange(8)
                .build(BlackClover.MODID + ":demo_sentinel"));
```

<!-- register-attributes -->
```java
event.put(DEMO_SENTINEL.get(), DemoSentinelEntity.createAttributes().build());
```

Pour personnaliser une action du PNJ, pars de `doHurtTarget` et du contrôleur `actions`. L’animation `strike` se joue après un coup réussi. `registerGoals()` définit le déplacement et les conditions de riposte. Garde les classes de rendu côté client comme dans `DemoSentinelClient`.

### Œuf dans `ModItems.java`

Ajoute le champ après `JULIUS_SPAWN_EGG`, puis `output.accept(...)` dans `displayItems`. Pour un œuf qui pointe vers une autre entité existante, change le `RegistryObject` d’entité et l’identifiant de l’œuf.

<!-- register-egg -->
```java
public static final RegistryObject<Item> DEMO_SENTINEL_SPAWN_EGG = ITEMS.register("demo_sentinel_spawn_egg",
        () -> new net.minecraftforge.common.ForgeSpawnEggItem(com.blackclover.mod.registry.ModEntities.DEMO_SENTINEL,
                0x22343B, 0x76B8A7, new Item.Properties()));
```

<!-- show-egg -->
```java
output.accept(DEMO_SENTINEL_SPAWN_EGG.get());
```

## Modifier le modèle 3D

Ouvre `demo_sentinel.bbmodel` dans Blockbench. Le projet inclut la texture et les clips `idle`, `walk` et `strike`. Exporte la géométrie et l’animation Bedrock, puis la texture PNG. Pour un modèle nommé `mon_personnage`, les exports attendus sous `src/main/resources/assets/blackclover/` sont les suivants.

- `geo/mon_personnage.geo.json`
- `animations/mon_personnage.animation.json`
- `textures/entity/mon_personnage.png`

Fais pointer `new BCGeoModel<>("mon_personnage", "entity", true)` vers ce nom dans ton renderer. Les noms des clips dans `RawAnimation` doivent correspondre aux clés du JSON et l’os `head` permet de suivre la direction du regard. Ajuste la taille de l’entité dans `ModEntities` si tu modifies les dimensions du modèle. Le grimoire de cet exemple utilise les ressources existantes de Julius. La sentinelle a ses propres assets.

## Essayer et réutiliser

Lance `./gradlew runClient` sur un monde de test. En créatif, prends l’œuf dans l’onglet Black Clover ou tape `/summon blackclover:demo_sentinel`. Approche la sentinelle, puis frappe-la en survie pour déclencher sa riposte. Pour la magie, prends le grimoire de démonstration ou utilise `/blackclover grimoire @s blackclover:demo`. Avec un joueur libre, lie le grimoire par clic droit. Lance l’impulsion avec **R**, passe au second sort avec **V**, puis maintiens et relâche **R** en visant une cible. Essaie aussi dans le vide, où la frappe chargée échoue sans payer de mana.

Pour créer ton propre contenu, renomme les classes, le package `demo`, les identifiants, les traductions et le nom de base des exports. Les identifiants sont en minuscules avec des tirets bas. Une fois un contenu utilisé en sauvegarde, conserve ses identifiants et l’ordre des sorts.
