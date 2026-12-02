# Dynamisation du combat

> Depuis le 2 décembre 2026, le [GUIDE_04](../guides/GUIDE_04_COMMANDES_DE_COMBAT.md) remplace les branches de combo, `HEAVY`, `BARRAGE`, `RUSH`, `AIR` et `DIVE` par trois coups de base, l'Assaut, la Projection et la garde d'esquive. Les passages ci-dessous qui les citent décrivent l'historique des lots.

Ce document est une proposition de gameplay. Les **lots A et B sont implémentés** ; `ARCHITECTURE.md` en décrit la forme retenue et la configuration. Le lot C reste une proposition. Ce document ne remplace pas `ARCHITECTURE.md`, qui décrit l'existant, ni `ROADMAP.md`, qui ordonne les lots déjà décidés. Les arbitrages listés en fin de document doivent être tranchés avant tout code, conformément à `AGENTS.md`.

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

Fait depuis la refonte des sorts : `magic/Destruction` remplace `TimeCrater` et sert de service d'impact partagé. Un cratère est mis en file puis creusé **en vagues**, par couronnes concentriques de deux blocs de rayon par tick, sous le budget `effects.destructionBlocksPerTick` ; `effects.destructionScale` règle rayon et profondeur pour tout le mod. Il est déjà consommé par `TimeOffense` (impacts et cratères en trois vagues de Cataclysm), par l'accélération inverse de Grigora, par `LightCombat` (tranchée du Rayon du châtiment divin, pluie de flèches, lames et fouet) et par `SwordMagic`.

Reste à brancher : les coups lourds (`HEAVY`, `cleave`, `finisher`), les collisions de dash et les fins de `DIVE`, ainsi qu'un budget par entité et par seconde si la dégradation du monde devient gênante.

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

**Lot A, ressenti sans contenu nouveau — implémenté.** Pause visuelle proportionnelle, annulation en récupération, images rémanentes, caméra réactive, télégraphes des PNJ. Aucune nouvelle animation, aucun changement de registre ni de clé NBT. Le protocole réseau est resté inchangé. Les valeurs sont dans les sections `[combat]` et `[effects]` de la configuration commune ; le flou du dash est approché par un dégradé de bordure plutôt que par une passe de post-traitement, et les images rémanentes rejouent la position et l'orientation des ticks passés, pas la pose des membres.

**Lot B, grammaire de combat — implémenté.** Jauge de Tempo, clash, parade parfaite, branches de combo. Arbitrages retenus : plancher de recharge de dash à huit ticks sur le barème du document, remise à zéro complète de la jauge, clash symétrique seulement à poids comparable, étourdissement de dix ticks sur PNJ comme sur joueur. Le protocole réseau passe de 9 à 10 pour les axes de direction au clic et la publication du palier. Le Tempo est transitoire : aucune clé NBT, remise à zéro à la mort, à la déconnexion, au changement de dimension et de personnage. Les douze créneaux ont leur clip, détaillés ci-dessous. L'équilibrage et le rendu des poses restent à valider en jeu.

### Clips de la grammaire de combat

Les douze créneaux du lot B ont leur clip, dans
`animations/grammar_combat.animation.json`, chargé en dernier par `CombatAnimations`.
Huit viennent de captations Mixamo reciblées sur les os du modèle vanilla par
`tools/anim/mixamo_to_bedrock.py` ; quatre reprennent une pose déjà écrite à la main,
faute de source, avec exactement le rendu que le moteur empruntait avant. Voir
[ANIMATION_LIBRARIES.md](../technique/ANIMATION_LIBRARIES.md) pour le pipeline et les licences.

| Créneau | Budget | Contact | Source |
|---|---|---|---|
| `fists.clash` | 10 | 0,30 | Cross Punch |
| `sword.clash` | 10 | 0,30 | Sword And Shield Slash |
| `fists.parry_perfect` | 8 | 0,25 | Body Block |
| `sword.parry_perfect` | 8 | 0,25 | Sword And Shield Block |
| `fists.branch_back` | 6 | 0,33 | Punching |
| `fists.branch_side` | 6 | 0,50 | Mma Kick |
| `fists.branch_forward` | 6 | 0,33 | Surprise Uppercut |
| `sword.branch_side` | 6 | 0,50 | Great Sword High Spin Attack |
| `sword.branch_back` | 6 | 0,33 | reprise de `sword.reverse` |
| `sword.branch_forward` | 6 | 0,33 | reprise de `sword.circular` |
| `fists.stagger`, `sword.stagger` | 10 | — | reprise de `launched` |

Les créneaux de branche sont ajoutés **après** les réactions, et `CLASH` comme `PARRY`
**en fin** de `Reaction` : aucun créneau existant n'est renuméroté et le paquet de pose est
inchangé. Un créneau de branche ne porte pas les dégâts de l'étape qu'il remplace, donc la
pause visuelle y prend le poids moyen des étapes qui branchent, ce qui évite un champ de plus
dans le paquet.

Les quatre reprises et les huit reciblages **n'ont pas été vus en jeu**. Le reciblage est
géométrique : il garantit les durées, l'instant de contact et des amplitudes plausibles, pas
la lisibilité d'une pose. Une passe client reste nécessaire, et les quatre reprises sont les
premières à remplacer quand une source arrive.

**Posture et brise-garde — implémentés.** Jauge d’équilibre par grade, brise-garde de deux secondes, parades enchaînées qui facilitent la suivante, parade et garde des sorts, barres au HUD ; le protocole passe à 13. Voir `ARCHITECTURE.md`.

**Dynamisme du socle — implémenté.** La parade parfaite au corps à corps téléporte le pareur dans le dos de l’attaquant et ouvre une riposte ; le pas instantané ci-dessus est en place à partir de trois paliers ; les images rémanentes rejouent la pose des membres ; un coup final ou une riposte déclenche une image d’impact. Voir `ARCHITECTURE.md`.

**Socle de techniques — implémenté.** Première étape de la phase 1 du [GUIDE_02](../guides/GUIDE_02_COMBAT_DYNAMIQUE.md) : chaque coup est une donnée `Technique`, avec un rythme inégal (8 à 20 ticks), une pose tenue sur les coups lourds, un enchaînement qui coupe la sortie, une avancée intégrée et une lecture client en trois temps. Le protocole réseau passe de 11 à 12 pour la pose tenue du paquet de pose. Aucune clé NBT ni identifiant de registre ne change.

**Lot C, destruction et verticalité — partiellement implémenté.** Le service d'impact a été extrait par la refonte des sorts : `magic/Destruction` remplace `TimeCrater`, creuse en vagues sous un budget par tick et enregistre dans `BlockHistory`. La mêlée le consomme désormais à son tour, sous la section `[destruction]` : les coups lourds marquent le sol, une ruée arrêtée par un mur en arrache la surface, et un corps projeté qui percute un mur le casse et encaisse l'impact. Le juggle et la reprise après projection sont en place, réglés par `juggleWindowTicks` et `juggleEscapeTicks`. La liaison Anastasis est acquise, puisque tout passe par l'historique des blocs.

**Reste du lot C.** La règle anti-duplication des explosions vanilla : `BlockHistory` enregistre encore les blocs de toute explosion, y compris celles qui lâchent du butin, donc une restauration peut dupliquer. La règle proposée est de router nos propres explosions par le service et de cesser d'enregistrer les autres. Restent aussi la course sur mur et l'arbitrage de la portée d'Anastasis.

## Arbitrages à rendre avant implémentation

- Budget de destruction par défaut, par entité et par seconde.
- Persistance de la jauge de Tempo à la mort, à la déconnexion et au changement de personnage, en cohérence avec la décision encore ouverte sur les recharges.
- Portée d'Anastasis : restaurer toute destruction de combat, ou seulement celle du lanceur.
