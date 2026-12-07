# Problèmes et décisions ouverts

Les constats ci-dessous proviennent de l'inspection statique. Ils ne sont pas annoncés comme reproduits en jeu. Aucun n'est corrigé par le seul ajout de cette documentation.

| Sujet | Constat | Suite nécessaire |
|---|---|---|
| Recharges et ultime | `ManaData.save()` ne conserve ni recharges ni blocage de régénération | Choisir la politique hors connexion avant migration NBT |
| Résurrection | Sa recharge est dans `TimeState`, supprimé à la déconnexion | Définir puis tester sa persistance |
| Zones | `TimeState.Zone` ne porte pas de dimension | Prévenir l'application dans le monde courant après une transition |
| Retrait d'attribut | Aucun nettoyage complet des états temporels ; retrait du bonus d'attaque effectué par le tick de l'attribut | Tester reset/changement pendant l'accélération |
| Restauration | Les explosions vanilla, dont celles du Renvoi accéléré, peuvent produire des objets avant restauration | Définir une règle contre la duplication |
| Collections statiques | Historique, gels et tâches différées sans nettoyage global complet à l'arrêt | Tester deux mondes successifs dans la même JVM |
| Julius | Soin relançable après 900 ticks ; commentaire indiquant « une fois » | Confirmer le gameplay attendu |
| Renvoi | Propriétaire filtré pour les vivants gelés, pas pour les projectiles | Confirmer si la récupération doit être exclusive |
| Grimoire en main | Les grimoires du Temps et de la lumière ont chacun leur rendu | Étendre la sélection du modèle lors de l’ajout d’un autre grimoire |
| Anastasis | Portée amplifiée puis comparaison fixe à 32 blocs | Revoir la portée depuis le retrait de la Mana Zone |
| HUD et pause | Compteurs client avancés sans garde de pause dans `ClientEvents` | Reproduire sur serveur intégré |
| Capability | `LazyOptional` du fournisseur sans invalidation dédiée | Compléter le cycle de vie Forge avec test approprié |
| Diagnostic | Plusieurs logs de combat au niveau INFO | Réduire après stabilisation |
| Config existante et nouveaux rangs | Forge ne réécrit pas les défauts des clés déjà présentes : une config d'avant le 7 décembre 2026 garde les tables à 9 paliers (le Démon suprême y vaut l'Empereur-Mage), le dash et le mana de Julius d'origine | Supprimer `[rpg.npcs.julius_novachrono]` et les listes `*ByRank` pour reprendre les défauts, ou prévoir une migration |

## Limites de couverture

Les GameTests temporels appellent principalement `Spell.cast` directement. Le test de Barrage exerce aussi `SpellCaster` du début de charge au tir. Les refus de sort et le rendu restent hors de leur couverture. Les GameTests RPG couvrent séparément la sauvegarde et les actions de progression. Le test de vieillissement prouve une perte de vie ou la mort, pas spécifiquement le seuil d'exécution.

Les captures existantes attestent de rendus en jeu à un instant donné, sans valider l'ensemble du mod.

## Avertissements de compilation

La compilation de référence émet huit avertissements concernant notamment les constructeurs `ResourceLocation` et les accès aux contextes de chargement Forge, ainsi qu'une note de dépréciation dans le renderer. Ils ne bloquent pas le build ni les huit GameTests. Leur modernisation sera un lot distinct, sans changement de version de Minecraft ou de Forge.
