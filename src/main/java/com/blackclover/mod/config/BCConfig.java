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
    public static final ForgeConfigSpec.BooleanValue SCREEN_SHAKE;
    public static final ForgeConfigSpec.DoubleValue SHAKE_INTENSITY;
    public static final ForgeConfigSpec.DoubleValue PARTICLE_INTENSITY;
    public static final ForgeConfigSpec.BooleanValue BOSS_DESTRUCTION;
    public static final ForgeConfigSpec.DoubleValue JULIUS_DAMAGE_MULTIPLIER;
    public static final ForgeConfigSpec.DoubleValue COMBAT_SPEED;
    public static final ForgeConfigSpec.DoubleValue COMBAT_IMPACT_TIMING;
    public static final ForgeConfigSpec.DoubleValue COMBAT_DAMAGE;
    public static final ForgeConfigSpec.DoubleValue COMBAT_REACH;
    public static final ForgeConfigSpec.DoubleValue COMBAT_KNOCKBACK;
    public static final ForgeConfigSpec.DoubleValue COMBAT_EFFECTS;
    public static final ForgeConfigSpec.IntValue COMBAT_HITSTOP;
    public static final ForgeConfigSpec.DoubleValue DASH_SPEED;
    public static final ForgeConfigSpec.DoubleValue DASH_DISTANCE;
    public static final ForgeConfigSpec.IntValue DASH_COOLDOWN;
    public static final ForgeConfigSpec.DoubleValue LIGHT_RAIN_RADIUS;
    public static final ForgeConfigSpec.DoubleValue LIGHT_RAIN_DAMAGE_CAP;
    public static final ForgeConfigSpec.IntValue LIGHT_RAIN_BLOCK_BUDGET;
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
        SCREEN_SHAKE = b.comment("Tremblement d'ecran lors des impacts").define("screenShake", true);
        SHAKE_INTENSITY = b.comment("Intensite locale du tremblement (0 : desactive)").defineInRange("shakeIntensity", 1.0, 0, 2);
        PARTICLE_INTENSITY = b.comment("Densite locale des fragments et etincelles des impacts de Julius")
                .defineInRange("particleIntensity", 1.0, 0, 2);
        b.pop();
        b.push("julius");
        BOSS_DESTRUCTION = b.comment("Autorise le boss a detruire le terrain si les autres reglages le permettent")
                .define("bossDestruction", false);
        JULIUS_DAMAGE_MULTIPLIER = b.comment("Multiplie les degats des attaques explosives de Julius")
                .defineInRange("attackDamageMultiplier", 1.35, 0, 5);
        impact(b, Attack.BLAST, "blast", 4.5, 16, 1.25, true, 8, 3, 2);
        impact(b, Attack.BARRAGE, "barrage", 3.5, 11, 0.85, true, 6, 2, 2);
        impact(b, Attack.BURST, "burst", 7, 20, 2, true, 5, 4, 2);
        impact(b, Attack.CATACLYSM, "cataclysm", 23, 48, 3.2, true, 12, 18, 8);
        b.pop();
        b.push("combat");
        COMBAT_SPEED = b.comment("Vitesse des combos (1.0 : cadence par défaut)").defineInRange("speed", 1.0, .5, 2);
        COMBAT_IMPACT_TIMING = b.comment("Décale l'instant du contact sans changer la durée du coup")
                .defineInRange("impactTiming", 1.0, .5, 1.6);
        COMBAT_DAMAGE = b.defineInRange("damageMultiplier", 1.0, 0, 5);
        COMBAT_REACH = b.defineInRange("reachMultiplier", 1.0, .5, 1.6);
        COMBAT_KNOCKBACK = b.defineInRange("knockbackMultiplier", 1.0, 0, 3);
        COMBAT_EFFECTS = b.defineInRange("particleIntensity", 1.0, 0, 2);
        COMBAT_HITSTOP = b.comment("Pause visuelle en ticks à l'impact (0 : désactivée)").defineInRange("hitstopTicks", 1, 0, 3);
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
        LIGHT_RAIN_RADIUS = b.defineInRange("rainRadius", 10.0, 4, 18);
        LIGHT_RAIN_DAMAGE_CAP = b.defineInRange("rainDamageCap", 42.0, 1, 100);
        LIGHT_RAIN_BLOCK_BUDGET = b.defineInRange("rainBlockBudget", 0, 0, 36);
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
