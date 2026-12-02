# Correctifs — yami-tenebres

## Demande 1 (C20) — docs/ARCHITECTURE.md indiquait le protocole 10

- **Cause** : la section « Données et synchronisation » décrivait encore `BCNetwork` au protocole `10`.
- **Correctif** : `docs/ARCHITECTURE.md`, ligne 31. Le protocole est écrit `11`, avec la liste des trois paquets ajoutés (`AppearancePacket`, `DarkFxPacket`, `KiSensePacket`) et la règle « même build côté client et serveur ».
- **Fichiers** : `docs/ARCHITECTURE.md`.

## Demande 3 (C09) — pas de preuve que le katana est une épée

- **Cause** : `grimoireMaterializesTheKatanaOnce` vérifiait l'objet et le coût, pas `CombatStyle.SWORD.matches`.
- **Correctif** : une assertion ajoutée dans ce test, juste après la vérification du coût de 18 mana : `CombatStyle.SWORD.matches(mage.getMainHandItem())`. Aucun test ajouté, donc le total reste à 95.
- **Fichiers** : `src/main/java/com/blackclover/mod/test/DarkMagicTests.java` (fichier non suivi par Git, donc pas de diff).

## Demande 2 (C23) — non corrigée, arbitrage PM

Le cahier demande « ajoute `weapon` sous `arm_right` ». Le modèle ajoute en plus `blade_base`, `blade_tip` et `katana_hilt`. Ce n'est pas une erreur de code : c'est un choix de modélisation à trancher. Rien n'a été modifié.

## Vérification

- `./gradlew compileJava --offline --console=plain` : `BUILD SUCCESSFUL`.
- `./gradlew build renameJar runGameTestServer --offline --console=plain`, journal `/tmp/yami-tenebres/gametests2.log` : `All 95 required tests passed :)`, lu dans le bilan.
