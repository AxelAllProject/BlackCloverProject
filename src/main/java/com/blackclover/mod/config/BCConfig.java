package com.blackclover.mod.config;

import net.minecraftforge.common.ForgeConfigSpec;
import java.util.EnumMap;
import java.util.Map;

/** Configuration commune (fichier config/blackclover-common.toml). */
public final class BCConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.IntValue BASE_MAX_MANA;
    public static final ForgeConfigSpec.IntValue MANA_PER_LEVEL;
    public static final ForgeConfigSpec.DoubleValue MANA_REGEN_PER_SECOND;
    public static final ForgeConfigSpec.DoubleValue MANA_REGEN_PER_LEVEL;
    public static final ForgeConfigSpec.IntValue REINFORCEMENT_COST;
    public static final ForgeConfigSpec.DoubleValue REINFORCEMENT_DAMAGE;
    public static final ForgeConfigSpec.BooleanValue SPELL_DESTRUCTION;
    public static final ForgeConfigSpec.DoubleValue DESTRUCTION_SCALE;
    public static final ForgeConfigSpec.IntValue DESTRUCTION_BUDGET;
    public static final ForgeConfigSpec.DoubleValue DESTRUCTION_MILLIS;
    public static final ForgeConfigSpec.DoubleValue CRATER_DEPTH_FACTOR;
    public static final ForgeConfigSpec.DoubleValue CRATER_HEIGHT_FACTOR;
    public static final ForgeConfigSpec.BooleanValue CRATER_STACKING_LIMIT;
    public static final ForgeConfigSpec.IntValue COMBAT_DEPTH_LIMIT;
    public static final ForgeConfigSpec.BooleanValue SCREEN_SHAKE;
    public static final ForgeConfigSpec.DoubleValue SHAKE_INTENSITY;
    public static final ForgeConfigSpec.DoubleValue PARTICLE_INTENSITY;
    public static final ForgeConfigSpec.BooleanValue NPC_DESTRUCTION;
    public static final ForgeConfigSpec.DoubleValue JULIUS_DAMAGE_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue JULIUS_NPC_DAMAGE;
    public static final ForgeConfigSpec.IntValue JULIUS_ACCELERATION_TICKS;
    public static final ForgeConfigSpec.BooleanValue NPC_ENDURANCE;
    public static final ForgeConfigSpec.DoubleValue NPC_TOUGHNESS_PER_RANK;
    public static final ForgeConfigSpec.DoubleValue NPC_HEALTH_PER_RANK;
    public static final ForgeConfigSpec.DoubleValue NPC_MAX_HIT_FRACTION;
    public static final ForgeConfigSpec.DoubleValue NPC_RECOVERY_REGEN;
    public static final ForgeConfigSpec.IntValue NPC_RECOVERY_DELAY;
    public static final ForgeConfigSpec.DoubleValue NPC_REST_REGEN;
    public static final ForgeConfigSpec.IntValue NPC_REST_DELAY;
    public static final ForgeConfigSpec.DoubleValue COMBAT_SPEED;
    public static final ForgeConfigSpec.DoubleValue COMBAT_IMPACT_TIMING;
    public static final ForgeConfigSpec.DoubleValue COMBAT_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue COMBAT_REACH;
    public static final ForgeConfigSpec.DoubleValue COMBAT_KNOCKBACK;
    public static final ForgeConfigSpec.DoubleValue COMBAT_EFFECTS;
    public static final ForgeConfigSpec.IntValue COMBAT_HITSTOP;
    public static final ForgeConfigSpec.IntValue COMBAT_HITSTOP_HEAVY;
    public static final ForgeConfigSpec.IntValue COMBAT_RECOVERY_CANCEL;
    public static final ForgeConfigSpec.DoubleValue COMBAT_SHAKE_LIGHT;
    public static final ForgeConfigSpec.DoubleValue COMBAT_SHAKE_HEAVY;
    public static final ForgeConfigSpec.IntValue COMBAT_IMPACT_ZOOM;
    public static final ForgeConfigSpec.IntValue COMBAT_TELEGRAPH;
    public static final ForgeConfigSpec.DoubleValue COMBAT_HOLD;
    public static final ForgeConfigSpec.DoubleValue COMBAT_ADVANCE;
    public static final ForgeConfigSpec.DoubleValue COMBAT_SNAP;
    public static final ForgeConfigSpec.IntValue COMBAT_BLEND;
    public static final ForgeConfigSpec.BooleanValue PARRY_COUNTER;
    public static final ForgeConfigSpec.DoubleValue PARRY_CHANCE_BONUS;
    public static final ForgeConfigSpec.IntValue PARRY_STREAK_MAX;
    public static final ForgeConfigSpec.IntValue PARRY_STREAK_WINDOW;
    public static final ForgeConfigSpec.IntValue PARRY_STREAK_DECAY;
    public static final ForgeConfigSpec.BooleanValue POSTURE_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends Double>> POSTURE_BY_RANK;
    public static final ForgeConfigSpec.IntValue POSTURE_DELAY;
    public static final ForgeConfigSpec.DoubleValue POSTURE_RECOVERY;
    public static final ForgeConfigSpec.DoubleValue POSTURE_GUARD;
    public static final ForgeConfigSpec.DoubleValue POSTURE_RIPOSTE;
    public static final ForgeConfigSpec.DoubleValue POSTURE_PARRIED;
    public static final ForgeConfigSpec.DoubleValue POSTURE_SPELL;
    public static final ForgeConfigSpec.DoubleValue POSTURE_PHYSICAL;
    public static final ForgeConfigSpec.IntValue POSTURE_BREAK_TICKS;
    public static final ForgeConfigSpec.DoubleValue POSTURE_BROKEN_DAMAGE;
    public static final ForgeConfigSpec.IntValue EVASION_GAP_MAX;
    public static final ForgeConfigSpec.DoubleValue EVASION_GAP_POINTS;
    public static final ForgeConfigSpec.DoubleValue EVASION_CHANCE_MAX;
    public static final ForgeConfigSpec.DoubleValue EVASION_COST_ABOVE;
    public static final ForgeConfigSpec.DoubleValue EVASION_COST_BELOW;
    public static final ForgeConfigSpec.DoubleValue EVASION_AGILITY_CHANCE;
    public static final ForgeConfigSpec.DoubleValue EVASION_AGILITY_CHANCE_MAX;
    public static final ForgeConfigSpec.DoubleValue EVASION_AGILITY_RESERVE;
    public static final ForgeConfigSpec.DoubleValue EVASION_AGILITY_RESERVE_MAX;
    public static final ForgeConfigSpec.IntValue EVASION_RECHARGE;
    public static final ForgeConfigSpec.IntValue EVASION_JUMP_INTERVAL;
    public static final ForgeConfigSpec.BooleanValue EVASION_ENABLED;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends Double>> EVASION_CHANCE_BY_RANK;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends Double>> EVASION_RESERVE_BY_RANK;
    public static final ForgeConfigSpec.IntValue COUNTER_WINDOW;
    public static final ForgeConfigSpec.DoubleValue COUNTER_DAMAGE;
    public static final ForgeConfigSpec.IntValue FLASH_STEP_TIER;
    public static final ForgeConfigSpec.IntValue FLASH_STEP_TICKS;
    public static final ForgeConfigSpec.BooleanValue IMPACT_FRAMES;
    public static final ForgeConfigSpec.IntValue IMPACT_FRAME_TICKS;
    public static final ForgeConfigSpec.IntValue TEMPO_TIERS;
    public static final ForgeConfigSpec.IntValue TEMPO_DECAY;
    public static final ForgeConfigSpec.DoubleValue TEMPO_SPEED;
    public static final ForgeConfigSpec.DoubleValue TEMPO_DASH_DISTANCE;
    public static final ForgeConfigSpec.IntValue TEMPO_DASH_COOLDOWN;
    public static final ForgeConfigSpec.IntValue TEMPO_DASH_FLOOR;
    public static final ForgeConfigSpec.DoubleValue TEMPO_TRAIL;
    public static final ForgeConfigSpec.IntValue CLASH_WINDOW;
    public static final ForgeConfigSpec.DoubleValue CLASH_GAP;
    public static final ForgeConfigSpec.DoubleValue CLASH_RECOIL;
    public static final ForgeConfigSpec.IntValue CLASH_HITSTOP;
    public static final ForgeConfigSpec.IntValue PARRY_WINDOW;
    public static final ForgeConfigSpec.IntValue PARRY_STUN;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<? extends Double>> ASSAULT_RANGE_BY_RANK;
    public static final ForgeConfigSpec.IntValue ASSAULT_TELEPORT_RANK;
    public static final ForgeConfigSpec.DoubleValue ASSAULT_FINAL_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue ASSAULT_FINAL_LIFT;
    public static final ForgeConfigSpec.DoubleValue ASSAULT_FINAL_KNOCKBACK;
    public static final ForgeConfigSpec.DoubleValue ASSAULT_CRATER_MIN;
    public static final ForgeConfigSpec.DoubleValue ASSAULT_CRATER_MAX;
    public static final ForgeConfigSpec.DoubleValue RANK_STRIKE_SPEED;
    public static final ForgeConfigSpec.DoubleValue RANK_COOLDOWN;
    public static final ForgeConfigSpec.DoubleValue RANK_MOVE_SPEED;
    public static final ForgeConfigSpec.DoubleValue GUARD_MOVE_SPEED;
    public static final ForgeConfigSpec.DoubleValue MELEE_MIN_WEIGHT;
    public static final ForgeConfigSpec.DoubleValue MELEE_RADIUS;
    public static final ForgeConfigSpec.DoubleValue MELEE_DEPTH;
    public static final ForgeConfigSpec.DoubleValue MELEE_RESISTANCE;
    public static final ForgeConfigSpec.DoubleValue DASH_IMPACT_RADIUS;
    public static final ForgeConfigSpec.DoubleValue PROJECTION_MIN_KNOCKBACK;
    public static final ForgeConfigSpec.DoubleValue PROJECTION_RADIUS;
    public static final ForgeConfigSpec.DoubleValue PROJECTION_DAMAGE;
    public static final ForgeConfigSpec.IntValue JUGGLE_WINDOW;
    public static final ForgeConfigSpec.IntValue JUGGLE_ESCAPE;
    public static final ForgeConfigSpec.BooleanValue DASH_AFTERIMAGES;
    public static final ForgeConfigSpec.DoubleValue DASH_AFTERIMAGE_ALPHA;
    public static final ForgeConfigSpec.DoubleValue DASH_BLUR;
    public static final ForgeConfigSpec.DoubleValue DASH_FX_SPEED;
    public static final ForgeConfigSpec.DoubleValue DASH_SPEED;
    public static final ForgeConfigSpec.DoubleValue DASH_DISTANCE;
    public static final ForgeConfigSpec.IntValue DASH_COOLDOWN;
    public static final ForgeConfigSpec.DoubleValue LIGHT_JUDGMENT_RADIUS;
    public static final ForgeConfigSpec.DoubleValue LIGHT_JUDGMENT_DAMAGE_CAP;
    public static final ForgeConfigSpec.DoubleValue LIGHT_JUDGMENT_FINISHER;
    public static final ForgeConfigSpec.DoubleValue LIGHT_JUDGMENT_DAMAGE_TAKEN;
    public static final ForgeConfigSpec.IntValue LIGHT_JUDGMENT_ARROW_CRATERS;
    public static final ForgeConfigSpec.DoubleValue LIGHT_JUDGMENT_ARROW_CRATER;
    public static final ForgeConfigSpec.DoubleValue LIGHT_JUDGMENT_CRATER_RADIUS;
    public static final ForgeConfigSpec.DoubleValue LIGHT_JUDGMENT_CRATER_DEPTH;
    public static final ForgeConfigSpec.DoubleValue DARK_DIMENSION_SCALE;
    public static final ForgeConfigSpec.DoubleValue DARK_DIMENSION_DAMAGE_TAKEN;
    public static final ForgeConfigSpec.DoubleValue MANA_SKIN_ABSORPTION;
    public static final ForgeConfigSpec.DoubleValue MANA_SKIN_COST;
    public static final ForgeConfigSpec.DoubleValue MANA_SKIN_RECOVER;
    public static final ForgeConfigSpec.DoubleValue MANA_ZONE_RADIUS;
    public static final ForgeConfigSpec.DoubleValue MANA_ZONE_POWER;
    public static final ForgeConfigSpec.DoubleValue MANA_ZONE_RANGE;
    public static final ForgeConfigSpec.DoubleValue MANA_ZONE_COST;
    public static final ForgeConfigSpec.IntValue MANA_ZONE_COOLDOWN;
    public static final ForgeConfigSpec.DoubleValue GRAVITY_SCALE;
    public static final ForgeConfigSpec.DoubleValue GRAVITY_BLOCK_RESISTANCE;
    public static final ForgeConfigSpec.DoubleValue GRAVITY_FIELD_RADIUS;
    public static final ForgeConfigSpec.BooleanValue GRAVITY_AURA_PRESSURE;
    public static final ForgeConfigSpec.DoubleValue GRAVITY_FIELD_TANK_POWER;
    public static final ForgeConfigSpec.DoubleValue GRAVITY_FIELD_TANK_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue GRAVITY_FIELD_KO_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue GRAVITY_FIELD_HEALTH_FLOOR;
    public static final ForgeConfigSpec.BooleanValue GRAVITY_FIELD_CRATERS;
    public static final ForgeConfigSpec.IntValue GRAVITY_FIELD_CRATER_TICKS;
    public static final ForgeConfigSpec.DoubleValue GRAVITY_FIST_DISTANCE;
    public static final ForgeConfigSpec.DoubleValue GRAVITY_FLIGHT_MANA;
    public static final ForgeConfigSpec.DoubleValue DEVIL_KING_SCALE;
    public static final ForgeConfigSpec.DoubleValue DEVIL_KING_DAMAGE_TAKEN;
    public static final ForgeConfigSpec.BooleanValue CINEMATIC_CAMERA;
    public static final ForgeConfigSpec.BooleanValue WITNESS_CAMERA;
    public static final ForgeConfigSpec.DoubleValue WITNESS_CAMERA_TILT;
    public static final ForgeConfigSpec.BooleanValue CINEMATIC_POST;
    public static final ForgeConfigSpec.BooleanValue LIGHT_BEAM_TRENCH;
    public static final ForgeConfigSpec.DoubleValue LIGHT_BLOCK_RESISTANCE;
    public enum Attack { BLAST, BARRAGE, BURST, CATACLYSM }

    public record Impact(ForgeConfigSpec.DoubleValue radius, ForgeConfigSpec.DoubleValue damage,
                         ForgeConfigSpec.DoubleValue knockback, ForgeConfigSpec.BooleanValue destroysBlocks,
                         ForgeConfigSpec.DoubleValue blockResistance, ForgeConfigSpec.IntValue craterRadius,
                         ForgeConfigSpec.IntValue craterDepth) {}
    private static final Map<Attack, Impact> IMPACTS = new EnumMap<>(Attack.class);

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("mana");
        BASE_MAX_MANA = b.comment("Mana maximum au niveau 1").defineInRange("baseMaxMana", 100, 10, 100000);
        MANA_PER_LEVEL = b.comment("Mana maximum gagne par niveau").defineInRange("manaPerLevel", 15, 0, 10000);
        MANA_REGEN_PER_SECOND = b.comment("Regeneration de mana par seconde au niveau 1").defineInRange("regenPerSecond", 2.0, 0, 1000);
        MANA_REGEN_PER_LEVEL = b.comment("Regeneration supplementaire par seconde et par niveau").defineInRange("regenPerLevel", 0.1, 0, 100);
        b.pop();
        b.push("reinforcement");
        REINFORCEMENT_COST = b.comment("Mana consomme par coup renforce (Mana Reinforcement)").defineInRange("cost", 2, 0, 1000);
        REINFORCEMENT_DAMAGE = b.comment("Degats bonus par coup renforce au niveau 1 (+3% par niveau)").defineInRange("bonusDamage", 2.0, 0, 1000);
        b.pop();
        b.push("effects");
        SPELL_DESTRUCTION = b.comment("Autorise la destruction de blocs par les sorts (la gamerule bcSpellDestruction doit aussi etre active)").define("spellDestruction", true);
        DESTRUCTION_SCALE = b.comment("Multiplie le rayon et la profondeur de tous les crateres des sorts (0 : crateres desactives)")
                .defineInRange("destructionScale", 1.0, 0, 4);
        DESTRUCTION_BUDGET = b.comment("Blocs retires au maximum par tick et par monde : un gros cratere s'ouvre en plusieurs vagues")
                .defineInRange("destructionBlocksPerTick", 1600, 64, 20000);
        DESTRUCTION_MILLIS = b.comment("Temps de calcul maximal par tick pour les crateres d'ultime et de projectiles, en millisecondes (un tick en dure 50) ; le reste est creuse aux ticks suivants")
                .defineInRange("destructionMillisPerTick", 8.0, 1, 40);
        CRATER_DEPTH_FACTOR = b.comment("Part de sa profondeur qu'un cratere de combat garde sous l'impact (1 : creuse vers le bas comme avant ; les crateres d'ultime cinematique ne sont pas concernes)")
                .defineInRange("craterDepthFactor", 0.55, 0.1, 1.5);
        CRATER_HEIGHT_FACTOR = b.comment("Hauteur du dome rase au-dessus d'un cratere de combat, en part de son rayon : collines, arbres et murs autour du combat sont tranches a l'horizontale (0 : seulement la couche au-dessus de l'impact)")
                .defineInRange("craterHeightFactor", 0.4, 0, 1);
        CRATER_STACKING_LIMIT = b.comment("Les impacts repetes au meme endroit ne descendent pas plus bas que le plus profond cratere deja ouvert : la zone s'elargit au lieu de s'enfoncer")
                .define("limitCraterStacking", true);
        COMBAT_DEPTH_LIMIT = b.comment("Profondeur maximale, en blocs sous le sol d'origine, que toutes les destructions de sorts peuvent atteindre a un endroit, quels que soient les impacts qui s'y succedent : le combat s'etend sur le terrain au lieu de s'enfoncer (0 : sans limite)")
                .defineInRange("combatDepthLimit", 8, 0, 128);
        SCREEN_SHAKE = b.comment("Tremblement d'ecran lors des impacts").define("screenShake", true);
        CINEMATIC_CAMERA = b.comment("Plans de camera scriptes pendant un ultime lance par le joueur (cote client ; Accroupi pour passer)")
                .define("cinematicCamera", true);
        WITNESS_CAMERA = b.comment("Aide de cadrage pour qui subit un ultime : camera degagee du feuillage et inclinee vers le sceau, sans perte de controle (cote client ; Accroupi pour passer)")
                .define("witnessCamera", true);
        WITNESS_CAMERA_TILT = b.comment("Part de l'inclinaison reprise par l'aide de cadrage (0 : pas d'inclinaison, 1 : vue entierement guidee vers le sceau)")
                .defineInRange("witnessCameraTilt", 0.45, 0, 1);
        CINEMATIC_POST = b.comment("Etalonnage, eclairage et halo lumineux des ultimes (cote client ; a couper avec un pack de shaders)")
                .define("cinematicPostEffects", true);
        IMPACT_FRAMES = b.comment("Eclat en volume au point de contact des coups decisifs, avec une onde au sol (cote client)")
                .define("impactFrames", true);
        IMPACT_FRAME_TICKS = b.comment("Duree d'ouverture de l'eclat d'impact, en ticks ; l'eclat s'eteint deux ticks plus tard, l'onde au sol dure moitie plus")
                .defineInRange("impactFrameTicks", 4, 1, 10);
        SHAKE_INTENSITY = b.comment("Intensite locale du tremblement (0 : desactive)").defineInRange("shakeIntensity", 1.0, 0, 2);
        PARTICLE_INTENSITY = b.comment("Densite locale des fragments et etincelles des impacts de Julius")
                .defineInRange("particleIntensity", 1.0, 0, 2);
        DASH_AFTERIMAGES = b.comment("Images remanentes rendues pendant les dashs (rendu client uniquement)")
                .define("dashAfterimages", true);
        DASH_AFTERIMAGE_ALPHA = b.comment("Opacite de la premiere image remanente ; la seconde est deux fois plus faible")
                .defineInRange("dashAfterimageAlpha", 0.42, 0, 1);
        DASH_BLUR = b.comment("Intensite du flou radial pendant le dash, approxime par un degrade de bordure (0 : desactive)")
                .defineInRange("dashBlurIntensity", 1.0, 0, 2);
        DASH_FX_SPEED = b.comment("Vitesse horizontale en blocs par tick au-dela de laquelle le client traite un deplacement comme un dash")
                .defineInRange("dashFxSpeed", 0.55, 0.2, 1.5);
        b.pop();
        b.push("julius");
        JULIUS_DAMAGE_MULTIPLIER = b.comment("Multiplie les degats des attaques explosives de Julius")
                .defineInRange("attackDamageMultiplier", 1.35, 0, 5);
        JULIUS_NPC_DAMAGE = b.comment("Part des degats de base des attaques explosives quand le PNJ Julius les lance (0,55 avant le rework)")
                .defineInRange("npcDamageFactor", 0.8, 0, 2);
        JULIUS_ACCELERATION_TICKS = b.comment("Duree en ticks de l'Acceleration du PNJ apres Time Acceleration : Tempo maximal (coups plus rapides, dashs plus longs et plus frequents). 0 : desactive")
                .defineInRange("npcAccelerationTicks", 90, 0, 400);
        impact(b, Attack.BLAST, "blast", 5.0, 19, 1.45, true, 9, 5, 3);
        impact(b, Attack.BARRAGE, "barrage", 4.0, 13, 1.0, true, 7, 4, 2);
        impact(b, Attack.BURST, "burst", 8.5, 24, 2.4, true, 6, 7, 3);
        impact(b, Attack.CATACLYSM, "cataclysm", 26, 56, 3.6, true, 14, 20, 9);
        b.pop();
        b.push("npcEndurance");
        NPC_ENDURANCE = b.comment("Endurance des PNJ : resistance selon le grade, plafond par coup et regeneration. Deux PNJ forts de niveau proche se battent plusieurs minutes")
                .define("enabled", true);
        NPC_TOUGHNESS_PER_RANK = b.comment("Degats subis par un PNJ divises par 1 + cette valeur x grade. Le grade compte est le plus faible des deux combattants (l'attaquant compte un grade de plus) : deux forts s'usent lentement, un fort ecrase un faible")
                .defineInRange("toughnessPerRank", 0.5, 0, 4);
        NPC_HEALTH_PER_RANK = b.comment("Points de vie minimum d'un PNJ par grade (Grand Chevalier : 5 grades). Les PV deja plus eleves, comme ceux du boss, ne changent pas")
                .defineInRange("minimumHealthPerRank", 20.0, 0, 200);
        NPC_MAX_HIT_FRACTION = b.comment("Part maximale des PV qu'un seul coup retire a un PNJ de grade egal ou superieur a l'attaquant (1 : aucun plafond) ; le plafond se leve vite quand l'attaquant le depasse")
                .defineInRange("maxHitFraction", 0.2, 0.02, 1);
        NPC_RECOVERY_REGEN = b.comment("Regeneration en combat, en % des PV max par seconde, pendant une accalmie (aucun degat subi depuis recoveryDelayTicks)")
                .defineInRange("recoveryRegenPercent", 1.0, 0, 20);
        NPC_RECOVERY_DELAY = b.comment("Ticks sans degat avant que la regeneration de combat reprenne : sous pression continue, un PNJ ne regenere pas")
                .defineInRange("recoveryDelayTicks", 60, 0, 1200);
        NPC_REST_REGEN = b.comment("Regeneration hors combat, en % des PV max par seconde")
                .defineInRange("restRegenPercent", 4.0, 0, 50);
        NPC_REST_DELAY = b.comment("Ticks sans cible ni degat avant la regeneration hors combat")
                .defineInRange("restDelayTicks", 200, 0, 2400);
        b.pop();
        b.push("combat");
        COMBAT_SPEED = b.comment("Vitesse des combos (1.0 : cadence par défaut)").defineInRange("speed", 1.0, .5, 2);
        COMBAT_IMPACT_TIMING = b.comment("Décale l'instant du contact sans changer la durée du coup")
                .defineInRange("impactTiming", 1.0, .5, 1.6);
        COMBAT_DAMAGE = b.defineInRange("damageMultiplier", 1.0, 0, 5);
        COMBAT_REACH = b.defineInRange("reachMultiplier", 1.0, .5, 1.6);
        COMBAT_KNOCKBACK = b.defineInRange("knockbackMultiplier", 1.0, 0, 3);
        COMBAT_EFFECTS = b.defineInRange("particleIntensity", 1.0, 0, 2);
        COMBAT_HITSTOP = b.comment("Pause visuelle en ticks sur le coup le plus léger du style (0 : désactivée)")
                .defineInRange("hitstopTicks", 1, 0, 8);
        COMBAT_HITSTOP_HEAVY = b.comment("Pause visuelle en ticks sur le coup le plus lourd du style (finisher, cleave)")
                .defineInRange("hitstopHeavyTicks", 6, 0, 8);
        COMBAT_RECOVERY_CANCEL = b.comment("Ticks après le dernier contact à partir desquels le dash et la garde annulent la récupération ; au-delà de la durée d'un coup, l'annulation ne se produit jamais")
                .defineInRange("recoveryCancelTicks", 2, 0, 40);
        COMBAT_SHAKE_LIGHT = b.comment("Secousse d'écran du coup le plus léger du style")
                .defineInRange("impactShakeLight", 0.48, 0, 8);
        COMBAT_SHAKE_HEAVY = b.comment("Secousse d'écran du coup le plus lourd du style")
                .defineInRange("impactShakeHeavy", 2.2, 0, 8);
        COMBAT_IMPACT_ZOOM = b.comment("Durée en ticks du zoom de caméra sur un impact lourd (0 : désactivé)")
                .defineInRange("impactZoomTicks", 3, 0, 10);
        COMBAT_TELEGRAPH = b.comment("Ticks de charge visible avant les attaques lourdes des PNJ (0 : désactivé)")
                .defineInRange("npcTelegraphTicks", 6, 0, 20);
        COMBAT_HOLD = b.comment("Multiplie la pose tenue en fin de coup, l'arret net apres la sortie ; un coup enchaine la coupe (0 : aucune pose tenue)")
                .defineInRange("poseHoldMultiplier", 1.0, 0, 3);
        COMBAT_ADVANCE = b.comment("Multiplie l'avancee du corps pendant l'anticipation des coups, bornee par le terrain et la cible (0 : frappe sur place)")
                .defineInRange("advanceMultiplier", 1.0, 0, 3);
        COMBAT_SNAP = b.comment("Courbe de temps des clips de combat ecrits a la main (cote client) : depart lent puis frappe seche, sortie freinee (1 : lecture lineaire)")
                .defineInRange("animationSnap", 1.8, 1, 4);
        COMBAT_BLEND = b.comment("Ticks de fondu quand un coup en coupe un autre (cote client ; 0 : coupe franche)")
                .defineInRange("animationBlendTicks", 2, 0, 6);
        PARRY_COUNTER = b.comment("Une parade parfaite contre un coup au corps a corps teleporte le pareur dans le dos de l'attaquant, sinon il saute sur le cote")
                .define("parryCounterTeleport", true);
        PARRY_CHANCE_BONUS = b.comment("Points de chance ajoutes a la chance d'esquive du grade pour une parade parfaite bien placee, sous le meme plafond (GUIDE_04, section 3.2)")
                .defineInRange("parryChanceBonus", 15.0, 0, 100);
        PARRY_STREAK_MAX = b.comment("Parades parfaites enchainees au plus : chacune elargit la fenetre de la suivante et rend la garde aussitot")
                .defineInRange("parryStreakMax", 4, 0, 10);
        PARRY_STREAK_WINDOW = b.comment("Ticks de fenetre de parade gagnes par parade parfaite de la serie")
                .defineInRange("parryStreakWindowTicks", 1, 0, 4);
        PARRY_STREAK_DECAY = b.comment("Ticks sans parade parfaite apres lesquels la serie retombe a zero ; un coup encaisse la remet aussi a zero")
                .defineInRange("parryStreakDecayTicks", 80, 10, 400);
        COUNTER_WINDOW = b.comment("Ticks apres une parade parfaite pendant lesquels le premier coup du pareur sur son attaquant est une riposte")
                .defineInRange("counterWindowTicks", 14, 0, 40);
        COUNTER_DAMAGE = b.comment("Multiplicateur de degats d'une riposte apres parade parfaite")
                .defineInRange("counterDamageMultiplier", 1.6, 1, 4);
        FLASH_STEP_TIER = b.comment("Palier de Tempo a partir duquel un dash au sol devient un pas eclair : corps masque, trait lumineux, trajet en quelques ticks (0 : jamais)")
                .defineInRange("flashStepTier", 3, 0, 10);
        FLASH_STEP_TICKS = b.comment("Duree du trajet d'un pas eclair, en ticks")
                .defineInRange("flashStepTicks", 3, 2, 8);
        TEMPO_TIERS = b.comment("Paliers maximum de la jauge de Tempo ; un palier par contact confirmé et par parade parfaite (0 : jauge désactivée)")
                .defineInRange("tempoTiers", 5, 0, 10);
        TEMPO_DECAY = b.comment("Ticks sans contact confirmé après lesquels la jauge de Tempo revient à zéro")
                .defineInRange("tempoDecayTicks", 40, 10, 200);
        TEMPO_SPEED = b.comment("Accélération des coups par palier de Tempo ; 0.04 raccourcit le combo de 32 à 26 ticks à cinq paliers")
                .defineInRange("tempoSpeedPerTier", 0.04, 0, 0.2);
        TEMPO_DASH_DISTANCE = b.comment("Distance de dash gagnée par palier de Tempo")
                .defineInRange("tempoDashDistancePerTier", 0.03, 0, 0.2);
        TEMPO_DASH_COOLDOWN = b.comment("Ticks de recharge de dash retirés par palier de Tempo")
                .defineInRange("tempoDashCooldownPerTier", 2, 0, 8);
        TEMPO_DASH_FLOOR = b.comment("Recharge de dash minimale quel que soit le Tempo ; borne le cumul avec l'annulation en récupération")
                .defineInRange("tempoDashCooldownFloor", 8, 1, 120);
        TEMPO_TRAIL = b.comment("Densité de traînée de dash gagnée par palier de Tempo")
                .defineInRange("tempoTrailPerTier", 0.15, 0, 1);
        CLASH_WINDOW = b.comment("Fenêtre en ticks pendant laquelle deux impacts adverses se résolvent en clash (0 : désactivé)")
                .defineInRange("clashWindowTicks", 2, 0, 6);
        CLASH_GAP = b.comment("Écart de poids d'impact au-delà duquel le coup le plus lourd gagne au lieu de produire un clash symétrique")
                .defineInRange("clashWeightGap", 0.35, 0, 1);
        CLASH_RECOIL = b.comment("Recul mutuel d'un clash symétrique, en blocs par tick")
                .defineInRange("clashRecoil", 0.55, 0, 3);
        CLASH_HITSTOP = b.comment("Pause visuelle d'écran sur un clash")
                .defineInRange("clashHitstopTicks", 8, 0, 12);
        PARRY_WINDOW = b.comment("Premiers ticks de la garde qui annulent les dégâts et ouvrent l'attaquant (0 : parade parfaite désactivée)")
                .defineInRange("parryWindowTicks", 4, 0, 8);
        PARRY_STUN = b.comment("Ticks d'étourdissement de l'attaquant après une parade parfaite ; il ne peut plus attaquer ni dasher, son déplacement reste libre")
                .defineInRange("parryStunTicks", 10, 0, 40);
        ASSAULT_RANGE_BY_RANK = b.comment("Portée d'approche de l'Assaut (X), en blocs, par palier de puissance du grade (0 Civil ... 7 Capitaine, 8 Empereur-Mage, 9 Démon suprême) ; interpolée entre deux paliers")
                .defineList("assaultRangeByRank", java.util.List.of(3.0, 3.0, 5.0, 6.5, 8.0, 12.0, 14.0, 17.0, 20.0, 24.0),
                        value -> value instanceof Double d && d >= 0 && d <= 48);
        ASSAULT_TELEPORT_RANK = b.comment("Puissance de grade à partir de laquelle l'Assaut se téléporte sur la cible (0 Civil ... 5 Grand chevalier ... 8 Empereur-Mage) ; en dessous, bond ou dash")
                .defineInRange("assaultTeleportRank", 5, 0, 9);
        ASSAULT_FINAL_DAMAGE = b.comment("Multiplicateur de dégâts du coup final de l'Assaut")
                .defineInRange("assaultFinalDamage", 2.2, 0, 10);
        ASSAULT_FINAL_LIFT = b.comment("Projection verticale du coup final de l'Assaut")
                .defineInRange("assaultFinalLift", 0.62, 0, 2);
        ASSAULT_FINAL_KNOCKBACK = b.comment("Recul du coup final de l'Assaut ; à partir de projectionMinKnockback, le corps casse le mur percuté")
                .defineInRange("assaultFinalKnockback", 1.6, 0, 4);
        ASSAULT_CRATER_MIN = b.comment("Rayon de la fissure du coup final de l'Assaut pour un Civil, en blocs (0 : aucune)")
                .defineInRange("assaultCraterMin", 2.0, 0, 8);
        ASSAULT_CRATER_MAX = b.comment("Rayon de la fissure du coup final de l'Assaut pour un Empereur-Mage, en blocs")
                .defineInRange("assaultCraterMax", 4.0, 0, 8);
        RANK_STRIKE_SPEED = b.comment("Durée des coups retirée par échelon de grade (0,03 : -24 % pour un Empereur-Mage)")
                .defineInRange("rankStrikeSpeed", 0.03, 0, 0.08);
        RANK_COOLDOWN = b.comment("Recharge de l'Assaut, de la Projection et du dash retirée par échelon de grade")
                .defineInRange("rankCooldown", 0.03, 0, 0.08);
        RANK_MOVE_SPEED = b.comment("Vitesse de déplacement ajoutée par échelon de grade, joueurs et PNJ (0,05 : +40 % pour un Empereur-Mage)")
                .defineInRange("rankMoveSpeed", 0.05, 0, 0.1);
        GUARD_MOVE_SPEED = b.comment("Vitesse de déplacement en garde d'esquive (C maintenu), en part de la vitesse normale")
                .defineInRange("guardMoveSpeed", 0.5, 0.1, 1);
        JUGGLE_WINDOW = b.comment("Ticks pendant lesquels une cible projetée reste relançable en l'air (0 : pas de juggle)")
                .defineInRange("juggleWindowTicks", 28, 0, 120);
        JUGGLE_ESCAPE = b.comment("Ticks après une projection pendant lesquels un dash l'annule et consomme sa recharge")
                .defineInRange("juggleEscapeTicks", 6, 0, 40);
        b.pop();
        // Destruction de mêlée. Le budget global et l'échelle des cratères de sorts restent dans
        // [effects] : les déplacer remettrait à zéro les réglages des configurations déjà écrites.
        b.push("posture");
        POSTURE_ENABLED = b.comment("Posture (equilibre) des joueurs et PNJ : pleine, elle provoque un brise-garde")
                .define("enabled", true);
        POSTURE_BY_RANK = b.comment("Posture maximale par palier de puissance du grade (0 Civil ... 8 Empereur-Mage, 9 Demon supreme) ; interpolee entre deux paliers")
                .defineList("maximumByRank", java.util.List.of(50.0, 65.0, 80.0, 95.0, 110.0, 130.0, 155.0, 210.0, 260.0, 320.0),
                        value -> value instanceof Double d && d > 0);
        POSTURE_DELAY = b.comment("Ticks sans rien encaisser avant que la posture ne redescende")
                .defineInRange("recoveryDelayTicks", 40, 0, 400);
        POSTURE_RECOVERY = b.comment("Pourcentage de la posture maximale recupere par tick a pleine vie ; moins vite quand les PV sont bas")
                .defineInRange("recoveryPercentPerTick", 1.6, 0, 20);
        POSTURE_GUARD = b.comment("Multiplicateur de posture d'un coup bloque par une garde ordinaire : la garde protege les PV, pas l'equilibre")
                .defineInRange("guardMultiplier", 1.3, 0, 5);
        POSTURE_RIPOSTE = b.comment("Multiplicateur de posture d'une riposte apres parade parfaite")
                .defineInRange("riposteMultiplier", 1.5, 0, 5);
        POSTURE_PARRIED = b.comment("Part de la posture de son propre coup que l'attaquant encaisse quand il est pare parfaitement")
                .defineInRange("parriedAttackerMultiplier", 1.0, 0, 5);
        POSTURE_SPELL = b.comment("Posture infligee par point de degats d'un sort")
                .defineInRange("spellPerDamage", 1.0, 0, 10);
        POSTURE_PHYSICAL = b.comment("Posture infligee par point de degats d'un coup hors du moteur de melee (monstres, autres mods)")
                .defineInRange("physicalPerDamage", 1.5, 0, 10);
        POSTURE_BREAK_TICKS = b.comment("Duree du brise-garde, en ticks : ni attaque, ni garde, ni dash")
                .defineInRange("breakTicks", 40, 5, 200);
        POSTURE_BROKEN_DAMAGE = b.comment("Multiplicateur des degats reçus pendant un brise-garde, de toutes sources")
                .defineInRange("brokenDamageMultiplier", 1.5, 1, 5);
        b.pop();
        b.push("evasion");
        EVASION_ENABLED = b.comment("Esquive par teleportation en garde d'esquive (C maintenu), joueurs et PNJ, coups et competences")
                .define("enabled", true);
        EVASION_CHANCE_BY_RANK = b.comment("Chance en % d'esquiver un coup de sort d'un adversaire de meme grade, par palier de puissance (0 Civil ... 8 Empereur-Mage, 9 Demon supreme) ; interpolee entre deux paliers")
                .defineList("chanceByRank", java.util.List.of(0.0, 10.0, 20.0, 30.0, 40.0, 50.0, 60.0, 70.0, 80.0, 85.0),
                        value -> value instanceof Double d && d >= 0 && d <= 100);
        EVASION_GAP_POINTS = b.comment("Points de chance par palier de puissance d'ecart avec l'attaquant")
                .defineInRange("pointsPerRankGap", 5.0, 0, 30);
        EVASION_GAP_MAX = b.comment("Ecart de grade compte au plus")
                .defineInRange("maximumRankGap", 3, 0, 8);
        EVASION_CHANCE_MAX = b.comment("Chance d'esquive maximale en %, tous bonus compris")
                .defineInRange("maximumChance", 90.0, 0, 100);
        EVASION_RESERVE_BY_RANK = b.comment("Degats esquivables avec une reserve pleine, par palier de puissance du grade (0 Civil ... 8 Empereur-Mage, 9 Demon supreme) ; un coup plus cher que la reserve restante ne s'esquive pas")
                .defineList("reserveByRank", java.util.List.of(0.0, 15.0, 25.0, 35.0, 50.0, 65.0, 85.0, 110.0, 140.0, 175.0),
                        value -> value instanceof Double d && d >= 0);
        EVASION_RECHARGE = b.comment("Ticks pour remplir une reserve vide (400 : 20 secondes)")
                .defineInRange("rechargeTicks", 400, 20, 6000);
        EVASION_COST_ABOVE = b.comment("Surcout d'une esquive par grade de plus chez l'attaquant")
                .defineInRange("costPerRankAbove", 0.15, 0, 2);
        EVASION_COST_BELOW = b.comment("Remise par grade de moins chez l'attaquant ; le cout ne descend pas sous 70 % des degats")
                .defineInRange("costPerRankBelow", 0.10, 0, 1);
        EVASION_AGILITY_CHANCE = b.comment("Points de chance par point d'Agilite (points investis, entrainement et race ; le grade est deja compte)")
                .defineInRange("chancePerAgility", 0.2, 0, 5);
        EVASION_AGILITY_CHANCE_MAX = b.comment("Points de chance gagnes au plus par l'Agilite")
                .defineInRange("maximumAgilityChance", 10.0, 0, 100);
        EVASION_AGILITY_RESERVE = b.comment("Reserve supplementaire en % par point d'Agilite")
                .defineInRange("reservePercentPerAgility", 1.0, 0, 10);
        EVASION_AGILITY_RESERVE_MAX = b.comment("Reserve supplementaire en % au plus par l'Agilite")
                .defineInRange("maximumAgilityReservePercent", 25.0, 0, 300);
        EVASION_JUMP_INTERVAL = b.comment("Ticks entre deux sauts d'esquive ; entre-temps, l'esquive est un vacillement sur place")
                .defineInRange("jumpIntervalTicks", 15, 2, 200);
        b.pop();
        b.push("destruction");
        NPC_DESTRUCTION = b.comment("Les attaques des PNJ (Julius, Licht, Patry et les autres) cassent le terrain comme celles du joueur, si les autres reglages le permettent")
                .define("npcDestruction", true);
        MELEE_MIN_WEIGHT = b.comment("Poids d'impact minimal pour qu'un coup creuse le sol ; 1 réserve la destruction au coup final et aux attaques lourdes")
                .defineInRange("meleeMinWeight", 0.75, 0, 1);
        MELEE_RADIUS = b.comment("Rayon du cratère d'un coup de poids maximal, en blocs (0 : mêlée sans destruction)")
                .defineInRange("meleeRadius", 2.0, 0, 8);
        MELEE_DEPTH = b.comment("Profondeur du cratère d'un coup de poids maximal, en blocs")
                .defineInRange("meleeDepth", 1.0, 0, 6);
        MELEE_RESISTANCE = b.comment("Résistance maximale des blocs cassés par la mêlée ; la pierre vaut 6")
                .defineInRange("meleeResistance", 4.0, 0, 100);
        DASH_IMPACT_RADIUS = b.comment("Rayon de la surface arrachée quand une ruée percute un mur (0 : désactivé)")
                .defineInRange("dashImpactRadius", 1.5, 0, 6);
        PROJECTION_MIN_KNOCKBACK = b.comment("Projection minimale pour qu'un corps projeté casse le mur qu'il percute")
                .defineInRange("projectionMinKnockback", 1.0, 0, 4);
        PROJECTION_RADIUS = b.comment("Rayon de la surface arrachée par un corps projeté contre un mur (0 : désactivé)")
                .defineInRange("projectionRadius", 1.5, 0, 6);
        PROJECTION_DAMAGE = b.comment("Dégâts d'impact subis par un corps projeté contre un mur")
                .defineInRange("projectionDamage", 4.0, 0, 40);
        b.pop();
        b.push("mobility");
        DASH_SPEED = b.comment("Vitesse horizontale maximale du dash en blocs par tick")
                .defineInRange("dashSpeed", 1.05, .35, 1.55);
        DASH_DISTANCE = b.comment("Distance cible du dash avant sur terrain dégagé, avant bonus d'agilité")
                .defineInRange("dashDistance", 6.4, 2.0, 9.0);
        DASH_COOLDOWN = b.comment("Délai entre deux dashs en ticks")
                .defineInRange("dashCooldownTicks", 15, 8, 120);
        b.pop();
        b.push("light");
        // Fleches du jugement (ultime). Les anciennes cles rain* sont remplacees : la pluie est devenue une cinematique.
        LIGHT_JUDGMENT_RADIUS = b.comment("Rayon de la pluie des Fleches du jugement, en blocs ; a l'echelle d'un royaume, comme dans le manga")
                .defineInRange("judgmentRadius", 150.0, 8, 256);
        LIGHT_JUDGMENT_DAMAGE_CAP = b.comment("Degats maximum qu'une cible peut subir d'un meme Jugement")
                .defineInRange("judgmentDamageCap", 120.0, 1, 400);
        LIGHT_JUDGMENT_FINISHER = b.comment("Degats de la fleche colossale au centre, avant niveau du lanceur ; 45 % a 40 blocs, rien au-dela")
                .defineInRange("judgmentFinisherDamage", 44.0, 0, 400);
        LIGHT_JUDGMENT_DAMAGE_TAKEN = b.comment("Part des degats encaissee par le lanceur pendant le Jugement, qui ne peut pas etre interrompu")
                .defineInRange("judgmentDamageTaken", 0.4, 0, 1);
        LIGHT_JUDGMENT_ARROW_CRATERS = b.comment("Fleches de la pluie qui creusent un cratere a leur impact (0 : aucune ; environ 15 000 au rayon 150)")
                .defineInRange("judgmentArrowCraters", 20000, 0, 40000);
        LIGHT_JUDGMENT_ARROW_CRATER = b.comment("Rayon du cratere d'une fleche de la pluie, en blocs ; presque double pour les fleches lourdes")
                .defineInRange("judgmentArrowCraterRadius", 1.8, 0, 6);
        LIGHT_JUDGMENT_CRATER_RADIUS = b.comment("Rayon du cratere de la fleche colossale (0 : aucun)")
                .defineInRange("judgmentCraterRadius", 30.0, 0, 64);
        LIGHT_JUDGMENT_CRATER_DEPTH = b.comment("Profondeur du cratere de la fleche colossale")
                .defineInRange("judgmentCraterDepth", 16.0, 1, 40);
        LIGHT_BEAM_TRENCH = b.comment("Le Rayon du jugement divin creuse une tranchee dans le terrain")
                .define("beamTrench", true);
        LIGHT_BLOCK_RESISTANCE = b.comment("Resistance maximale des blocs detruits par la lumiere")
                .defineInRange("blockResistance", 9.0, 0, 100);
        b.pop();
        b.push("dark");
        DARK_DIMENSION_SCALE = b.comment("Echelle de la zone tranchee par la Taillade dimensionnelle (ultime de Yami) : course au-dela de la cible, profondeur et hauteur des coupes, rayon de la zone d'impact")
                .defineInRange("dimensionZoneScale", 1.0, 0.1, 3);
        DARK_DIMENSION_DAMAGE_TAKEN = b.comment("Part des degats encaissee par Yami pendant la Taillade dimensionnelle, qui ne peut pas etre interrompue")
                .defineInRange("dimensionDamageTaken", 0.4, 0, 1);
        b.pop();
        b.push("manaSkin");
        MANA_SKIN_ABSORPTION = b.comment("Part des degats recus que la Peau de mana paie en mana (0 : aucune)")
                .defineInRange("absorption", 0.2, 0, 0.9);
        MANA_SKIN_COST = b.comment("Mana depense par point de degat absorbe")
                .defineInRange("manaPerDamage", 1.0, 0, 20);
        MANA_SKIN_RECOVER = b.comment("A sec, la Peau de mana tombe ; elle revient quand le mana remonte a ce pourcentage de la reserve")
                .defineInRange("recoverPercent", 15.0, 1, 100);
        b.pop();
        b.push("manaZone");
        MANA_ZONE_RADIUS = b.comment("Rayon de la Zone de mana, en blocs : jusqu'ou un sort compatible part du point vise")
                .defineInRange("radius", 16.0, 4, 48);
        MANA_ZONE_POWER = b.comment("Multiplicateur des degats des sorts du lanceur dans sa Zone de mana")
                .defineInRange("powerMultiplier", 1.25, 1, 4);
        MANA_ZONE_RANGE = b.comment("Multiplicateur de la portee de ses sorts dans sa Zone de mana")
                .defineInRange("rangeMultiplier", 1.35, 1, 4);
        MANA_ZONE_COST = b.comment("Cout de la Zone de mana par seconde, en pourcentage de la reserve de mana ; la premiere seconde est payee a l'ouverture")
                .defineInRange("costPercentPerSecond", 3.0, 0, 100);
        MANA_ZONE_COOLDOWN = b.comment("Recharge de la Zone de mana en ticks, a partir de sa fermeture")
                .defineInRange("cooldownTicks", 400, 0, 12000);
        b.pop();
        b.push("gravity");
        GRAVITY_SCALE = b.comment("Echelle des zones des sorts de gravite de Lucifero (Ecrasement, Renversement, tunnels)")
                .defineInRange("zoneScale", 1.0, 0.1, 3);
        GRAVITY_BLOCK_RESISTANCE = b.comment("Resistance maximale des blocs arraches par la gravite (50 : jusqu'a l'obsidienne exclue)")
                .defineInRange("blockResistance", 40.0, 0, 1200);
        GRAVITY_FIELD_RADIUS = b.comment("Rayon du champ de gravite permanent de Lucifero, en blocs (la phase 2 du boss l'elargit de moitie)")
                .defineInRange("fieldRadius", 64.0, 0, 160);
        GRAVITY_AURA_PRESSURE = b.comment("Le champ de gravite permanent agit (false : Lucifero ne presse plus rien hors de ses sorts)")
                .define("auraPressure", true);
        GRAVITY_FIELD_TANK_POWER = b.comment("Puissance de rang a partir de laquelle on tient debout dans le champ (7 : Capitaine). En dessous, "
                + "on est plaque au sol, immobile ; Vice-capitaine = 6, Mage de premiere classe (Senior) = 4")
                .defineInRange("fieldTankPower", 7.0, 0, 12);
        GRAVITY_FIELD_TANK_DAMAGE = b.comment("Degats par seconde du champ sur un etre qui le tient, par point de puissance d'ecart avec Lucifero")
                .defineInRange("fieldTankDamagePerSecond", 0.5, 0, 20);
        GRAVITY_FIELD_KO_DAMAGE = b.comment("Degats par seconde du champ sur un etre plaque au sol")
                .defineInRange("fieldKnockoutDamagePerSecond", 4.0, 0, 50);
        GRAVITY_FIELD_HEALTH_FLOOR = b.comment("Part de ses PV max sous laquelle le champ seul ne fait plus baisser un etre : il ne tue pas, les coups et sorts si")
                .defineInRange("fieldHealthFloor", 0.1, 0, 1);
        GRAVITY_FIELD_CRATERS = b.comment("Le champ ouvre des crateres larges et peu profonds sous les etres plaques et autour de Lucifero en combat")
                .define("fieldCraters", true);
        GRAVITY_FIELD_CRATER_TICKS = b.comment("Intervalle entre deux crateres du champ, en ticks")
                .defineInRange("fieldCraterTicks", 30, 5, 600);
        GRAVITY_FIST_DISTANCE = b.comment("Distance de projection du Poing du Roi demon, en blocs ; le vol s'arrete avant les chunks non charges")
                .defineInRange("fistDistance", 40.0, 4, 400);
        GRAVITY_FLIGHT_MANA = b.comment("Mana depense par seconde de vol par le joueur qui incarne Lucifero")
                .defineInRange("flightManaPerSecond", 2.0, 0, 50);
        DEVIL_KING_SCALE = b.comment("Echelle de l'ultime Gravite du Roi demon : rayon du cratere, zone de pression, pans arraches")
                .defineInRange("devilKingScale", 1.0, 0.1, 3);
        DEVIL_KING_DAMAGE_TAKEN = b.comment("Part des degats encaissee par Lucifero pendant son ultime, qui ne peut pas etre interrompu")
                .defineInRange("devilKingDamageTaken", 0.4, 0, 1);
        b.pop();
        com.blackclover.mod.rpg.RpgConfig.define(b);
        SPEC = b.build();
    }

    private static void impact(ForgeConfigSpec.Builder b, Attack attack, String name, double radius,
                               double damage, double knockback, boolean destruction, double resistance,
                               int craterRadius, int craterDepth) {
        b.push(name);
        IMPACTS.put(attack, new Impact(
                b.comment("Rayon des degats, en blocs").defineInRange("radius", radius, 1, 32),
                b.comment("Degats de base au centre, en points de vie").defineInRange("damage", damage, 0, 500),
                b.defineInRange("knockback", knockback, 0, 6),
                b.define("destroysBlocks", destruction),
                b.comment("Resistance maximale des blocs, reduite au bord du cratere")
                        .defineInRange("blockResistance", resistance, 0, 100),
                b.defineInRange("craterRadius", craterRadius, 0, 24),
                b.defineInRange("craterDepth", craterDepth, 0, 12)));
        b.pop();
    }

    public static Impact impact(Attack attack) { return IMPACTS.get(attack); }

    private BCConfig() {}
}
