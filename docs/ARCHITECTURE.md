# Architecture actuelle

Ce document décrit l'existant. Les évolutions non réalisées sont dans `ROADMAP.md`.

## Initialisation et registres

`BlackClover` initialise `MagicAttributes`, `BCGameRules`, les registres Forge, la configuration commune, la capability et le réseau. `ModItems`, `ModEntities`, `ModParticles` et `ModEffects` regroupent les enregistrements.

`MagicAttributes` est un catalogue Java d'attributs, distinct des registres Forge. Il contient actuellement `TimeMagic`, identifié par `blackclover:time`.

## Lancement des sorts

```text
ClientEvents / BCKeys
  → CastSpellPacket ou CycleSpellPacket
  → SpellCaster ou ManaData.cycle
  → Spell.cast / chargeTick
  → effets serveur, entités visuelles, sons et particules
```

`SpellCaster` vérifie le grimoire, les ressources et la recharge. Le coût, la recharge et l'XP sont appliqués seulement si `cast` réussit. La charge maintenue et son relâchement utilisent un état temporaire dans `ManaData`.

`Spell` est le contrat à enrichir pour les futures compétences ; ne pas introduire un système `Ability` concurrent. `SpellUtil` fournit la visée, les dégâts magiques et des outils visuels.

## Données et synchronisation

`ManaCapability` attache `ManaData` aux joueurs. Le NBT actuel sauvegarde `Attribute`, `Mana`, `Level`, `Xp`, `Selected` et `StoredTime`. Les recharges et le blocage de régénération ne sont pas sérialisés.

`CommonEvents` gère attachement, clone, connexion, tick et renforcement de mêlée. `SyncManaPacket` fournit un snapshot à `ClientManaData`, utilisé par `ManaHud`. Le client avance localement les compteurs entre synchronisations ; il ne décide pas du lancement.

`BCNetwork` enregistre deux messages vers le serveur (lancement et défilement), puis trois vers le client (mana, gel et effets d'écran), avec protocole `1`.

## Julius et magie temporelle

`TimeMagic` assemble les dix sorts et entretient les postures. `TimeState` conserve en mémoire historique de vie, zones et délais. `TimeStop` gère le gel, sa libération et sa synchronisation. `TimeEvents` traite défenses, impacts, résurrection et tâches différées. `BlockHistory` mémorise les blocs affectés par les explosions.

`JuliusBossEntity` possède sa propre IA et ses propres paramètres ; elle réutilise certains outils mais ne passe pas par `SpellCaster`, qui attend un `ServerPlayer`.

## Client et ressources

`ManaHud` est un overlay unique. Aucun écran de sélection ni template de menu n'est implémenté.

`TimeClientEvents` enregistre les rendus et particules et applique sépia, flash, secousse et zoom. `TimeEffectEntity` synchronise ses paramètres avec `SynchedEntityData` ; `TimeEffectRenderer` combine GeckoLib et formes procédurales. `BCGeoModel` résout les fichiers de géométrie, texture et animation.

Les exports sont dans `src/main/resources/assets/blackclover/{geo,animations,textures,particles,lang}`. Les sources sont dans `blockbench/`. Le dôme possède une source `.bbmodel` sans export dédié livré ; le rendu actuel d'Anastasis utilise l'horloge et un dôme procédural.

## Compatibilité à préserver

- Entités : `blackclover:time_effect`, `blackclover:floating_grimoire`, `blackclover:julius_novachrono`.
- Objets : `blackclover:grimoire`, `blackclover:julius_novachrono_spawn_egg`.
- Capability : `blackclover:mana` ; attribut : `blackclover:time`.
- Effet : `blackclover:aging` ; particules : `time_spark`, `time_streak`, `age_dust` dans le namespace `blackclover`.
- Conserver les identifiants de sorts et leur ordre ; `Selected` est actuellement un index.
- Ne pas réordonner `TimeEffectEntity.Kind` sans adapter le protocole : sa valeur ordinale est synchronisée.
