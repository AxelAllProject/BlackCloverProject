package com.blackclover.mod.rpg;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.EnumMap;
import java.util.Map;

/** RPG tuning in the existing common config. The server evaluates all coefficients. */
public final class RpgConfig {
    private record Stat(ForgeConfigSpec.IntValue start, ForgeConfigSpec.DoubleValue perPoint,
                        ForgeConfigSpec.DoubleValue cap, ForgeConfigSpec.DoubleValue rankBonus) {}

    private static final Map<RpgStat, Stat> STATS = new EnumMap<>(RpgStat.class);
    public static ForgeConfigSpec.IntValue XP_BASE;
    public static ForgeConfigSpec.IntValue XP_STEP;
    public static ForgeConfigSpec.BooleanValue MANUAL_POINTS;
    public static ForgeConfigSpec.IntValue POINTS_PER_LEVEL;
    public static ForgeConfigSpec.IntValue MAX_INVESTMENT;
    public static ForgeConfigSpec.IntValue TRAIN_BASE;
    public static ForgeConfigSpec.IntValue TRAIN_STEP;
    public static ForgeConfigSpec.IntValue TRAIN_CAP;
    public static ForgeConfigSpec.IntValue TRAIN_INTERVAL;
    public static ForgeConfigSpec.IntValue COMBAT_XP;
    public static ForgeConfigSpec.IntValue COMBAT_XP_PER_LEVEL;
    public static ForgeConfigSpec.IntValue TRIVIAL_VICTORY_GAP;
    public static ForgeConfigSpec.BooleanValue MANUAL_NPC_REWARDS;
    public static ForgeConfigSpec.IntValue ADVANCEMENT_XP;
    public static ForgeConfigSpec.IntValue SPAWN_INTERVAL;
    public static ForgeConfigSpec.DoubleValue SKIRMISH_CHANCE;
    public static ForgeConfigSpec.DoubleValue NPC_COMBAT_SPEED_PER_RANK;
    public static ForgeConfigSpec.DoubleValue NPC_HEALTH_MULTIPLIER;
    public static ForgeConfigSpec.IntValue REPUTATION_HOSTILE;
    public static ForgeConfigSpec.IntValue REPUTATION_FRIENDLY;
    public static ForgeConfigSpec.IntValue REPUTATION_VICTORY;
    public static ForgeConfigSpec.IntValue REPUTATION_AGGRESSION;

    public static ForgeConfigSpec.DoubleValue FAME_MULTIPLIER;
    public static ForgeConfigSpec.DoubleValue FAME_SPAWN_PER_TIER;
    public static ForgeConfigSpec.DoubleValue QUEST_SPAWN_FACTOR;
    public static ForgeConfigSpec.DoubleValue QUEST_SPAWN_MINIMUM;
    private static final Map<RpgStat, ForgeConfigSpec.DoubleValue> STORY = new EnumMap<>(RpgStat.class);

    private RpgConfig() {}

    public static void define(ForgeConfigSpec.Builder builder) {
        builder.push("rpg");
        XP_BASE = builder.defineInRange("xpBase", 100, 1, 100_000);
        XP_STEP = builder.defineInRange("xpPerLevel", 50, 0, 100_000);
        MANUAL_POINTS = builder.comment("Laisse le joueur répartir des points de statistique à la main.",
                        "Désactivé, la progression ne vient plus que de la pratique, du rang et des exploits :",
                        "les points déjà gagnés et déjà investis sont conservés, simplement plus dépensables.")
                .define("manualPoints", false);
        POINTS_PER_LEVEL = builder.defineInRange("pointsPerLevel", 2, 0, 10);
        MAX_INVESTMENT = builder.defineInRange("maxInvestedPerStat", 40, 1, 1000);
        COMBAT_XP = builder.comment("Set to zero to disable combat XP").defineInRange("combatXp", 24, 0, 1000);
        COMBAT_XP_PER_LEVEL = builder.defineInRange("combatXpPerPlayerLevel", 2, 0, 50);
        TRIVIAL_VICTORY_GAP = builder.comment("At this level gap, easy fights award reduced XP. Zero disables the reduction.")
                .defineInRange("trivialVictoryLevelGap", 12, 0, 49);
        MANUAL_NPC_REWARDS = builder.comment("Allow RPG rewards from NPCs created using eggs or commands.")
                .define("manualNpcRewards", false);
        ADVANCEMENT_XP = builder.defineInRange("vanillaAdvancementXp", 30, 0, 1000);
        TRAIN_BASE = builder.defineInRange("trainingBase", 24, 1, 10_000);
        TRAIN_STEP = builder.defineInRange("trainingStep", 12, 1, 10_000);
        TRAIN_CAP = builder.defineInRange("trainingCap", 12, 0, 100);
        TRAIN_INTERVAL = builder.comment("Minimum ticks between training marks in the same stat")
                .defineInRange("trainingInterval", 30, 10, 6000);
        builder.push("stats");
        for (RpgStat stat : RpgStat.values()) {
            builder.push(stat.id());
            STATS.put(stat, new Stat(builder.defineInRange("startingPoints", 0, 0, 100),
                    builder.defineInRange("perPoint", stat.perPoint, 0, stat.cap),
                    builder.defineInRange("cap", stat.cap, 0, stat.cap),
                    builder.defineInRange("perRank", defaultRankBonus(stat), 0, stat.cap)));
            builder.pop();
        }
        builder.pop();
        RpgRank.define(builder);
        RpgRace.define(builder);
        RpgKingdom.define(builder);
        SPAWN_INTERVAL = builder.defineInRange("npcSpawnCheckTicks", 600, 100, 72_000);
        SKIRMISH_CHANCE = builder.comment("Chance qu'un groupe ennemi apparaisse en face d'un groupe de mages sans nom")
                .defineInRange("skirmishChance", .35, 0, 1);
        NPC_COMBAT_SPEED_PER_RANK = builder.comment("Movement and dash speed multiplier step per NPC rank during combat")
                .defineInRange("npcCombatSpeedPerRank", .065, 0, .125);
        NPC_HEALTH_MULTIPLIER = builder.comment("Multiplies every RPG NPC's maximum health, after its Vitality")
                .defineInRange("npcHealthMultiplier", 2.0, .25, 10);
        RpgNpcDefinition.define(builder);
        builder.push("story");
        FAME_MULTIPLIER = builder.comment("Renommee gagnee par victoire contre un PNJ").defineInRange("fameMultiplier", 1.0, 0, 20);
        FAME_SPAWN_PER_TIER = builder.comment("Part d'apparitions ennemies en plus par titre de renommee")
                .defineInRange("spawnBonusPerFameTier", .25, 0, 5);
        QUEST_SPAWN_FACTOR = builder.comment("Frequence des PNJ demandes par le chapitre en cours")
                .defineInRange("questSpawnFactor", 2.5, 1, 20);
        QUEST_SPAWN_MINIMUM = builder.comment("Chance minimale par controle d'un PNJ demande par le chapitre en cours")
                .defineInRange("questSpawnMinimum", .08, 0, 1);
        CapitalAttack.define(builder);
        builder.comment("Bonus total de chaque statistique une fois toute la ligne d'histoire terminee.",
                "Chaque exploit d'histoire en verse sa part, au-dela des plafonds de [rpg.stats].").push("finalBonus");
        for (RpgStat stat : RpgStat.values()) {
            STORY.put(stat, builder.defineInRange(stat.id(), defaultStoryBonus(stat), 0, 1000));
        }
        builder.pop();
        builder.pop();
        builder.push("reputation");
        REPUTATION_HOSTILE = builder.defineInRange("hostileAt", -35, -100, -1);
        REPUTATION_FRIENDLY = builder.defineInRange("friendlyAt", 40, 1, 100);
        REPUTATION_VICTORY = builder.defineInRange("enemyDefeated", 6, 0, 100);
        REPUTATION_AGGRESSION = builder.defineInRange("unprovokedHit", 12, 0, 100);
        builder.pop();
        builder.pop();
    }

    private static double defaultRankBonus(RpgStat stat) {
        return switch (stat) {
            case STRENGTH, MAGIC -> .02;
            case VITALITY -> 1;
            case RESISTANCE -> .01;
            case AGILITY -> .005;
            case MANA -> 8;
        };
    }

    /** Le but de la fin : un combat a 50-50 contre Lucifero (docs/gameplay/PROGRESSION.md, section Equilibre). */
    private static double defaultStoryBonus(RpgStat stat) {
        return switch (stat) {
            case STRENGTH, MAGIC -> .35;
            case VITALITY -> 76;
            case RESISTANCE -> .18;
            case AGILITY -> .08;
            case MANA -> 250;
        };
    }

    public static double storyBonus(RpgStat stat) { return STORY.get(stat).get(); }
    public static double rankBonus(RpgStat stat) { return STATS.get(stat).rankBonus().get(); }
    public static int startingPoints(RpgStat stat) { return STATS.get(stat).start().get(); }
    public static double perPoint(RpgStat stat) { return STATS.get(stat).perPoint().get(); }
    public static double cap(RpgStat stat) { return STATS.get(stat).cap().get(); }
}
