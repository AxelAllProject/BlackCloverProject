# Problèmes et décisions ouverts

Les constats ci-dessous proviennent de l'inspection statique. Ils ne sont pas annoncés comme reproduits en jeu. Aucun n'est corrigé par le seul ajout de cette documentation.

| Sujet | Constat | Suite nécessaire |
|---|---|---|
| Recharges et ultime | `ManaData.save()` ne conserve ni recharges ni blocage de régénération | Choisir la politique hors connexion avant migration NBT |
| Résurrection | Sa recharge est dans `TimeState`, supprimé à la déconnexion | Définir puis tester sa persistance |
| Zones | `TimeState.Zone` ne porte pas de dimension | Prévenir l'application dans le monde courant après une transition |
| Retrait d'attribut | Aucun nettoyage complet des états temporels ; retrait du bonus d'attaque effectué par le tick de l'attribut | Tester reset/changement pendant l'accélération |
| Sphères | Déplacement par `setPos`, sans collision de bloc ; cible référencée directement | Valider la règle de collision et les transitions de monde |
| Zone des sphères | Sélection par AABB sans rejet hors rayon ; explosion suivie de dégâts magiques | Valider forme et cumul, puis tester |
| Restauration | Pas de compensation des objets produits par les blocs explosés | Définir une règle contre la duplication |
| Collections statiques | Historique, gels et tâches différées sans nettoyage global complet à l'arrêt | Tester deux mondes successifs dans la même JVM |
| Boss | Soin relançable après 900 ticks ; commentaire indiquant « une fois » | Confirmer le gameplay attendu |
| Renvoi | Propriétaire filtré pour les vivants gelés, pas pour les projectiles | Confirmer si la récupération doit être exclusive |
| Grimoire en main | Renderer fixé au modèle Julius | Adapter lors de l'ajout d'un second attribut |
| Anastasis | Portée amplifiée puis comparaison fixe à 32 blocs | Tester le placement sous Mana Zone |
| HUD et pause | Compteurs client avancés sans garde de pause dans `ClientEvents` | Reproduire sur serveur intégré |
| Capability | `LazyOptional` du fournisseur sans invalidation dédiée | Compléter le cycle de vie Forge avec test approprié |
| Diagnostic | Plusieurs logs de combat au niveau INFO | Réduire après stabilisation |

## Limites de couverture

Les huit GameTests appellent principalement `Spell.cast` directement. Ils ne couvrent pas le paiement et les refus de `SpellCaster`, les sauvegardes, les interruptions et le rendu. Le test de vieillissement prouve une perte de vie ou la mort, pas spécifiquement le seuil d'exécution.

Les captures existantes attestent de rendus en jeu à un instant donné, sans valider l'ensemble du mod.

## Avertissements de compilation

La compilation de référence émet huit avertissements concernant notamment les constructeurs `ResourceLocation` et les accès aux contextes de chargement Forge, ainsi qu'une note de dépréciation dans le renderer. Ils ne bloquent pas le build ni les huit GameTests. Leur modernisation sera un lot distinct, sans changement de version de Minecraft ou de Forge.
