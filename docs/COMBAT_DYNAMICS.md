# Dynamisation du combat

Ce document est une proposition de gameplay. Rien n'y est implémenté. Il ne remplace pas `ARCHITECTURE.md`, qui décrit l'existant, ni `ROADMAP.md`, qui ordonne les lots déjà décidés. Les arbitrages listés en fin de document doivent être tranchés avant tout code, conformément à `AGENTS.md`.

## Référence visuelle

L'analyse s'appuie sur le duel Julius / Patry sur les toits du château, relevé par extraction d'images de la séquence « Ultimate Speed ». Quatre traits en ressortent.

Les déplacements sont instantanés : seuls des traits de lumière traversent le cadre, les corps ne réapparaissent qu'aux arrêts. Le combat alterne rafale et silence, avec des plans fixes et posés entre deux échanges ; il n'est jamais à vitesse constante. Des sphères temporelles à chiffres romains emprisonnent les gravats en vol. Le terrain est détruit en continu, tuiles arrachées et créneaux cassés.

Le ressenti de vitesse ne vient donc pas d'un déplacement rapide en continu, mais du contraste entre l'explosion de vitesse et l'arrêt net. C'est le fil conducteur des propositions ci-dessous.

## Tempo

Le combo actuel est linéaire : cinq coups de six ticks, trente-deux ticks au total, avec pour seule sortie le dash entre deux coups. Les valeurs sont dans `CombatStyle`.

**Jauge de Tempo.** Chaque contact confirmé ajoute un palier, cinq au maximum, avec décroissance complète après une quarantaine de ticks sans contact. Chaque palier réduit la durée des coups d'environ quatre pour cent, augmente la distance de dash de trois pour cent, retire deux ticks à sa recharge et renforce la traînée visuelle. À cinq paliers le combo complet passe d'environ trente-deux à vingt-six ticks. Le pipeline d'animation gère déjà l'alignement du marqueur de contact sous multiplicateur de vitesse. L'agressivité est récompensée, le décrochage puni : c'est la traduction jouable du contraste rafale / silence.

**Annulation en récupération.** Autoriser le dash et la garde dès `impactTick + 2` plutôt qu'à la fin du coup. Densité accrue sans toucher aux dégâts.

**Branches de combo.** Une direction maintenue au moment du clic ouvre une variante : recul frappé vers l'arrière, contournement sur les côtés, coup d'appel vers l'avant enchaînant sur `AIR`. L'arbre reste court et ne crée pas de second système.

**Clash.** Deux impacts adverses résolus dans la même fenêtre de deux ticks n'infligent aucun dégât et produisent un recul mutuel, des étincelles, une secousse et un son marqué. C'est la brique qui manque pour qu'un duel ressemble à la référence.

**Parade parfaite.** `GUARD` applique aujourd'hui une réduction plate. Lui ajouter quatre ticks d'ouverture au début, qui annulent les dégâts, étourdissent l'attaquant une dizaine de ticks et repositionnent le pareur. C'est ce qui crée les arrêts nets entre deux rafales.

**Pas instantané.** Au-delà de trois paliers de Tempo, le dash se résout en trois ticks au lieu de dix et laisse trois images rémanentes. Distance et recharge inchangées, seule la lecture change.

## Vertical et aérien

Le duel de référence se déroule entièrement sur les toits.

La réaction `LAUNCHED` devient un véritable état aérien : la cible reste en l'air tant qu'elle est touchée, et `AIR` puis `DIVE` deviennent des enchaînements plutôt que des coups isolés. Un double dash aérien à recharge séparée accompagne la reprise après projection déjà prévue en roadmap ; une pression de dash dans les six ticks suivant `LAUNCHED` annule la projection et consomme la recharge. Un contact latéral à vitesse de dash accroche le mur une dizaine de ticks et autorise une relance, ce qui rend le terrain lisible pour peu de code. Enfin, un `DIVE` effectué de haut ouvre un cratère.

## Destruction

`TimeCrater` fournit déjà la partie difficile : destruction budgétée et enregistrement dans `BlockHistory`. Elle reste enfermée dans le temporel.

Extraire un service d'impact partagé, alimenté par `TimeCrater` et consommé par les coups lourds (`HEAVY`, `cleave`, `finisher`), les collisions de dash, les fins de `DIVE` et les rayons de `LightCombat`. Le budget par entité et par seconde est exposé dans une section `[destruction]` de la configuration commune, pour éviter la dégradation incontrôlée du monde.

Un corps projeté avec une projection supérieure ou égale à 1.0 qui percute un mur en casse la surface et subit des dégâts d'impact. C'est le plan de gravats de la référence, obtenu par la mécanique existante.

Surtout, brancher cette destruction sur Anastasis. Si chaque bloc retiré par un combat est enregistré dans `BlockHistory`, le rembobinage temporel reconstruit l'arène. La destruction peut alors être généreuse puisqu'elle est réversible. Cela adresse en partie la question ouverte de restauration de `KNOWN_ISSUES.md` : les blocs retirés par ce service ne produisent pas d'objets, seules les explosions vanilla restent à traiter.

## Puissance et lisibilité

La pause visuelle est aujourd'hui uniforme. La rendre proportionnelle, d'un tick sur `jab` à six sur `finisher` et `cleave`, huit sur un clash. C'est le principal levier de ressenti de puissance pour un coût négligeable.

Une entité légère rejouant la pose du modèle à trois et six ticks d'écart pendant les dashs et les coups rapides fournit les images rémanentes. C'est le meilleur rapport entre impact visuel et effort de la liste.

La caméra gagne un zoom bref à l'impact lourd et un léger flou radial pendant le dash ; la secousse existante est indexée sur les dégâts plutôt que fixe. À Tempo élevé, des traits étirés orientés par la vélocité remplacent les nuages de particules : plus lisible et moins coûteux. Les sons se superposent en couches, souffle à la préparation, craquement au contact, basse sur le finisher, et un silence de quelques ticks après un clash.

## Intelligence artificielle

`NpcCombatGoal` décide coup par coup, ce qui produit un combat haché.

Décider par phrases de deux ou trois actions d'un bloc, par exemple approche en dash puis combo court puis retrait latéral, ou feinte puis garde puis contre. La chorégraphie naît de là et non de la fréquence de décision.

Télégraphier les attaques lourdes par six ticks de charge visible avant `HEAVY` et `DIVE`. Sans télégraphe, la parade parfaite est injouable ; avec, le duel devient lisible.

À partir du rang Capitaine, lire le Tempo adverse : passer en défense et en contre au-delà de trois paliers, punir à la retombée de la jauge. Faire respecter mutuellement les fenêtres d'invulnérabilité entre PNJ pour éviter le blocage à deux attaquants.

Donner à Julius et Patry des phases : à la moitié de leur vie, une ouverture signature, gel temporel ou rafale de rayons, qui change le rythme et l'état de l'arène.

## Pipeline Blender et Blockbench

Blender reste la source des poses de personnage. Les nouveaux clips — branches de combo, clash, parade parfaite, course sur mur, réception de juggle — rejoignent `physical_combat.blend` avec les marqueurs `Action`, `Contact` et `Sortie` déjà en place, et sortent par le script existant. Aucun nouveau fichier ni script d'export.

Blockbench, piloté par son serveur MCP, couvre les volumes d'effet : anneaux de choc, dômes, gravats, sphères d'horloge. Ces maillages simples et paramétriques se génèrent par script, UV et export de géométrie compris, plutôt qu'à la main.

La relecture d'animation peut se faire sans lancer Minecraft, en rendant une planche contact depuis Blender en mode headless pour vérifier préparation, contact et sortie de profil et de trois-quarts. Cela évite un cycle de compilation et de lancement client à chaque retouche.

Fixer dès maintenant la convention de nommage des clips, `style_action_variante`, avant d'en ajouter une douzaine.

## Ordre proposé

**Lot A, ressenti sans contenu nouveau.** Pause visuelle proportionnelle, annulation en récupération, images rémanentes, caméra réactive, télégraphes des PNJ. Aucune nouvelle animation, aucun changement de registre ni de clé NBT.

**Lot B, grammaire de combat.** Jauge de Tempo, clash, parade parfaite, branches de combo. Nouveaux clips Blender, nouvel état serveur à synchroniser, validation d'équilibrage requise.

**Lot C, destruction et verticalité.** Extraction du service d'impact, destruction par projection, liaison Anastasis, juggle et aérien. Le lot le plus lourd, et celui qui touche aux questions ouvertes de `KNOWN_ISSUES.md`. À n'engager qu'après A et B.

## Arbitrages à rendre avant implémentation

- Budget de destruction par défaut, par entité et par seconde.
- Persistance de la jauge de Tempo à la mort, à la déconnexion et au changement de personnage, en cohérence avec la décision encore ouverte sur les recharges.
- Portée d'Anastasis : restaurer toute destruction de combat, ou seulement celle du lanceur.
