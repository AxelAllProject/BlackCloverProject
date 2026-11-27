package com.blackclover.mod.config;

import net.minecraftforge.common.ForgeConfigSpec;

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
    public static final ForgeConfigSpec.BooleanValue SCREEN_SHAKE;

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
        SCREEN_SHAKE = b.comment("Tremblement d'ecran lors des impacts").define("screenShake", true);
        b.pop();
        SPEC = b.build();
    }

    private BCConfig() {}
}
