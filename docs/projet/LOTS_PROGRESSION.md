# Lots de la progression : ordre et prompts

Suite de [PROGRESSION.md](../gameplay/PROGRESSION.md). Chaque lot est un prompt à donner à une session neuve. Un lot se termine sur `main`, testé, avant de lancer le suivant, sauf mention « en parallèle ».

## Ordre

| Lot | Contenu | Dépend de | Ouvre |
|---|---|---|---|
| **A** ✅ | Mages de base : tenues et magies élémentaires | — | rend les chapitres 1 à 3 vivants |
| **B** | Peau de mana et Zone de mana | — (en parallèle de A) | premiers déblocages |
| **C** ✅ | Revchi et Heath Grice, puis Lotus et Mars | A | boss des chapitres 1 à 3 |
| **D** ✅ | Rades, Valtos, Sally, Catherine, morts-vivants | A | chapitre 4 |
| **E** (Patry ✅) | Patry complet (elfe noir), Baro | D | chapitre 5 |
| **F** | Troisième Œil : Vetto, puis Fana, puis Rhya, un par un | E | chapitres 6 à 8 |
| **G** | Zagred et les elfes réincarnés | B, F | chapitre 9, paix avec les elfes |
| **H** ✅ | Nacht complet | B | personnage jouable |
| **I** | Disciples noirs, Zenon, Dante, Vanica | G | chapitres 10 et 11 ; 7 de l'Enfer |
| **J** | Démons, Lilith et Naamah, Lucifero complet | I | chapitre 12 ; 8 de l'Enfer |
| **K** | Paladins, Lucius et ses phases | J | chapitre 13 ; 9 de l'Enfer |
| **L** | Équilibre final | K | le 50-50 |

Asta, Yuno et Noelle, jouables avec toutes leurs formes, se glissent où tu veux après G : ils ne bloquent aucun chapitre.

## Socle commun à coller en tête de chaque prompt

> Projet BlackClover, mod Forge 1.20.1, GeckoLib. Lis `AGENTS.md`, `docs/gameplay/PROGRESSION.md`, `docs/lore/LORE_histoire_arcs.md` et `docs/gameplay/RPG.md` avant de coder.
>
> - Réponses en français, commits en anglais. Aucune nouvelle dépendance. Aucun téléchargement sans accord.
> - Réutilise `MagicAttribute`, `Spell`, `RpgNpcDefinition`, `RpgNpcEntity`, `CombatEngine` et `StoryLine`. Les PNJ suivent les mêmes règles d'IA ; la puissance vient du rang, des statistiques et des sorts.
> - Sources Blockbench gardées dans `blockbench/`. Regarde chaque capture du jeu avant de dire qu'un rendu est bon.
> - Conception originale : on s'inspire de l'œuvre, on ne copie ni asset ni son d'un jeu ou de l'animé.
> - `./gradlew runGameTestServer` deux fois ; rapporte le résultat exact, instables connus compris. Consigne dans `docs/technique/TESTING.md`.
> - Intègre sur `main`, sans PR, après avoir récupéré `origin/main`.

Avant de concevoir des compétences, lis aussi : la section du personnage dans `docs/lore/LORE_histoire_arcs.md`, `docs/guides/GUIDE_02_COMBAT_DYNAMIQUE.md`, `GUIDE_03` et `GUIDE_04`, `docs/gameplay/COMBAT_DYNAMICS.md`, et une fiche existante comme modèle (`YAMI_PNJ.md`, `LUCIFERO.md`). `GUIDE_01` ne sert que pour un ultime cinématique.

Pour tout **personnage jouable**, ajoute :

> Le personnage est livré **complet** : modèle et texture dédiés, animations, sorts, PNJ avec statistiques, ultime, et **toutes les formes** du tableau de la section 6 de PROGRESSION.md. Chaque forme est verrouillée par un `StoryUnlock` versé par un chapitre. Écris d'abord sa fiche `docs/gameplay/<NOM>.md`. Termine par l'ouverture du chapitre (section 10), avec ses exploits.

Pour un **PNJ nommé que le joueur ne peut pas jouer** (règle du 14 décembre 2026), ajoute à la place :

> Le personnage a un modèle et une texture à lui, reconnaissables, et un **grimoire classique** (trois feuilles, modèle commun teinté par sa magie). Il a **trois ou quatre compétences simples** : en général un projectile, une attaque de zone ou de contrôle et une défense. Pas d'ultime cinématique, pas de forme, pas de destruction massive. Sa magie n'est pas proposée aux joueurs. Ses sorts restent lisibles, annoncés, et se distinguent de ceux des mages sans nom. Fiche courte : une page suffit, une seule pour tous les PNJ d'un lot.

Jouables, donc complets : Julius, Patry, Yami, Lucifero, Nacht, Zenon, puis Asta, Yuno, Noelle. Zagred et Lucius sont des boss majeurs : leurs phases sont décrites dans leurs lots. Les autres suivent la règle des PNJ, sauf demande contraire.

## Prompts

### Lot A : mages de base ✅

> Donne vie aux mages sans nom (PROGRESSION.md, section 7). Aujourd'hui, bandit, chevalier de Clover, éclaireur, capitaine et garde portent des apparences vanilla et n'ont aucune magie.
>
> 1. Une magie élémentaire pour PNJ, non proposée aux joueurs (`offeredToPlayers` à faux) : feu, eau, vent, terre, glace, foudre. Pour chacune, un projectile et une attaque de zone ou de contrôle simples, lisibles, faibles, qui passent par `castNpc`. Un seul code paramétré par élément, pas six copies.
> 2. Un élément tiré par individu à l'apparition, parmi ceux de sa fiche, enregistré en NBT et synchronisé au client.
> 3. Des tenues originales par faction (textures 64×64 générées par script dans `tools/`, deux ou trois variantes de visage et de cheveux) : robe et cape de Clover, armure de Diamond, uniforme de Spade, haillons de bandit.
> 4. Nouveaux PNJ : chevaliers intermédiaire et supérieur de Clover, disciple de glace et mage encapuchonné de l'Œil. Œufs d'apparition compris, en français et en anglais.
> 5. Des groupes : les mages de base apparaissent par deux à quatre, menés par le plus gradé.
>
> Terminé quand un nouveau joueur de niveau 1 gagne contre un bandit seul, perd contre trois, et croise des combats entre factions sans rien faire. GameTests pour les sorts, la persistance de l'élément et les groupes.

### Lot B : Peau de mana et Zone de mana

**Fait le 14 décembre 2026.** Zone sur la touche N. Résultats et limites : [TESTING.md](../technique/TESTING.md).

> Code les deux capacités que l'histoire débloque (PROGRESSION.md, section 5), vérifiées côté serveur par `StoryLine.unlocked`.
>
> 1. **Peau de mana**, passive : une part des dégâts reçus (20 % par défaut) est payée en mana. À sec, elle tombe jusqu'à 15 % de mana. Fine pellicule de la couleur de la magie à l'impact, rien en permanence. Icône au HUD.
> 2. **Zone de mana**, active, sur une touche dédiée (demande laquelle si toutes les touches proches sont prises) : zone autour du joueur, coût par seconde, recharge à la fin. Utilise les points d'accroche existants `powerFactor` et `rangeFactor`.
> 3. `Spell.manaZone()` déclare les sorts compatibles : dans la zone, ils partent du point visé au lieu de la main. Commence par deux sorts par personnage jouable, choisis parmi ceux qui tirent un projectile ou un rayon.
> 4. Les PNJ de rang Capitaine ou plus ont les deux, par la même règle.
> 5. Le rendu de la zone est commun à tous, teinté par la magie. Pas d'effet dédié par personnage.
>
> Réglages dans `blackclover-common.toml`. GameTests : absorption exacte, coupure à sec, refus avant déblocage, coût de la zone, départ du sort au point visé.

### Lot C : premiers boss ✅

Fait le 14 décembre 2026 : [PREMIERS_BOSS.md](../gameplay/PREMIERS_BOSS.md). Les lots suivants réutilisent le socle `NamedMageEntity`, `magic/named/` et `tools/boss_kit.py` : un nouveau PNJ nommé demande une fiche, un fichier d'effets et une fonction de modèle.

> Quatre PNJ non jouables, donc à compétences simples et grimoire classique. Revchi (chaînes, boss du chapitre 1), Heath Grice (glace, chapitre 2), Lotus (fumée) et Mars (cristal et feu, chapitre 3). Un personnage à la fois, dans cet ordre, chacun fini avant le suivant. Remplace les exploits génériques trop proches par « Vaincre <boss> » sans renommer les identifiants existants : ajoute de nouvelles lignes, la part de chacune se recalcule. Revchi doit tomber face à un joueur de niveau 3 à 5 ; Mars, face à un joueur de niveau 15.

### Lot D : l'attaque de la capitale ✅

Fait le 15 décembre 2026 : [ATTAQUE_CAPITALE.md](../gameplay/ATTAQUE_CAPITALE.md). Le chapitre 4 est ouvert. L'événement (`rpg/CapitalAttack`) sert de modèle aux attaques d'histoire suivantes : état par joueur enregistré avec le monde, PNJ rattachés au joueur (`RpgNpcEntity.joinEvent`) qui partent avec lui et reviennent à son retour.

> Rades (nécromancie), Valtos (spatial), Sally (gel), Catherine (cendre), et les morts-vivants en masse : PNJ bon marché, sans magie, plafonnés. L'attaque est un **événement** : en fin de chapitre, une vague de morts-vivants marche sur le joueur, puis Rades apparaît. Ouvre le chapitre 4.

### Lot E : Patry complet

Fait le 14 décembre 2026 : les deux formes de Patry, joueur et PNJ ([PATRY.md](../gameplay/PATRY.md)). **Reste** : le nom « Licht » et le retrait sous 30 % de PV, Baro, le ki, l'ouverture du chapitre 5.

> Patry a sa forme de base. Ajoute l'**elfe noir** (grimoire à cinq feuilles, lumière démoniaque plus rapide et plus dense, modèle et variantes de sorts) et le protecteur d'Elysia. Dans le chapitre 5, il se bat sous le nom de « Licht » et se retire sous 30 % de ses PV au lieu de mourir. Ajoute Baro (boue) et le ki. Ouvre le chapitre 5.

### Lot F : le Troisième Œil

> Vetto (bête mythique, régénération), Fana (feu, Salamandre), Rhya (copie du dernier sort reçu). Un par session, dans cet ordre : chacun ouvre son chapitre (6, 7, 8). Ladros et les généraux de Diamond accompagnent Fana.

### Lot G : les elfes et Zagred

> Zagred, magie du Verbe : ce qu'il énonce se réalise dans un rayon court, sans pouvoir ordonner la mort. Deux phases, cœur à détruire. Avant lui, des elfes réincarnés et Patry elfe noir. Le chapitre 9 terminé, vérifie en jeu que Patry, Vetto, Fana et Rhya deviennent alliés et aident au combat. Le vrai Licht peut revenir ici, avec un modèle et des attaques dignes de lui.

### Lot H : Nacht

> Nacht jouable et PNJ. Modèles prêts dans `blockbench/nacht_*.bbmodel`, sorts proposés dans `docs/lore/LORE_nacht_sorts.md`. Quatre Unions, puis l'Union à quatre démons. Les Unions s'ouvrent une par une.

Fait : [NACHT.md](../gameplay/NACHT.md). Le système de formes (`form/`) qu'il a posé sert déjà à Patry.

### Lot I : la Triade noire

> Les Disciples noirs comme mages de base d'élite, puis Zenon (modèles prêts), Dante, Vanica avec Megicula, un par session. La puissance démoniaque monte par paliers (40, 55, 80, 100 %) : un seul système, partagé avec le camp de l'Enfer.

### Lot J : Qliphoth

> Démons inférieurs et moyens en vagues, Lilith et Naamah avec leur fusion, puis la pleine puissance du corps partiel de Lucifero (épines, cornes épaissies). Événement : la porte s'ouvre au-dessus du joueur.

### Lot K : Lucius

> Adversaire final en phases : base, clones, Wizard Emperor, noyau exposé pendant que Julius se réveille. Magies de l'âme, du temps, de la gravité, des os, du sang et du corps. Deux ou trois Paladins avant lui. Les anciens ennemis devenus alliés viennent aider.

### Lot L : équilibre final

> But : 45 à 55 % de victoires contre Lucifero, puis Lucius, pour un joueur qui a tout débloqué, avec chaque personnage. Ajoute le grade « Au-delà des limites » et le grade maximal par chapitre (PROGRESSION.md, section 8). Mesure de vrais duels en jeu, au moins vingt par réglage, et consigne la table. Ne règle que `[rpg.story.finalBonus]` et les statistiques de fiche : pas d'exception par personnage.
