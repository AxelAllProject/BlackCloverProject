package com.blackclover.mod.rpg;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;
import java.util.Locale;

/**
 * Rangs de puissance. Chaque rang porte une <b>puissance</b> reglable ({@code [rpg.ranks.<id>] power}) : toutes les
 * echelles de combat la lisent a la place du numero d'ordre (stats, vitesse, endurance, esquive, posture, Assaut).
 * Une puissance fractionnaire interpole les tables donnees palier par palier ({@link #byPower}).
 *
 * <p>Deux pistes : les chevaliers-mages, que les joueurs gravissent par promotion, et les rangs reserves aux PNJ
 * (Mage legendaire, demons), que la promotion saute. L'ordre de declaration n'a pas de sens de puissance : comparer
 * {@link #power()}. Les sauvegardes stockent l'identifiant, jamais l'ordinal.</p>
 */
public enum RpgRank {
    CIVIL(0, 1),
    APPRENTICE(1, 3, "first_victory"),
    JUNIOR(2, 6, "ten_victories"),
    INTERMEDIATE(3, 12, "physical_damage", "magic_mastery"),
    SENIOR(4, 18, "fifty_victories"),
    GRAND(5, 25, "senior_defeated", "stronger_opponent"),
    VICE_CAPTAIN(6, 28, "stronger_opponent"),
    CAPTAIN(7, 34, "captain_defeated"),
    /** Elfes reincarnes et mages d'exception (Licht, Patry) : entre les capitaines et l'Empereur-Mage. PNJ. */
    LEGEND(7.5, 40, false, "hundred_victories", "explorer"),
    WIZARD_KING(8, 50, "trusted", "magic_mastery", "hundred_victories", "explorer"),
    LOWER_DEVIL(3, 12, false),
    MID_DEVIL(5, 25, false),
    /** Lilith, Nahamah, Zagred. */
    HIGH_DEVIL(7, 40, false),
    /** Les trois souverains de l'Enfer (Lucifero, Beelzebub, Astaroth), au-dessus de l'Empereur-Mage. */
    SUPREME_DEVIL(9, 50, false);

    private final double defaultPower;
    private final int defaultLevel;
    private final boolean promotable;
    private final List<String> defaultRequirements;
    private ForgeConfigSpec.DoubleValue power;
    private ForgeConfigSpec.IntValue level;
    private ForgeConfigSpec.ConfigValue<String> display;
    private ForgeConfigSpec.ConfigValue<List<? extends String>> requirements;
    private ForgeConfigSpec.ConfigValue<List<? extends String>> subdivisions;

    RpgRank(double power, int level, String... requirements) {
        this(power, level, true, requirements);
    }

    RpgRank(double power, int level, boolean promotable, String... requirements) {
        defaultPower = power;
        defaultLevel = level;
        this.promotable = promotable;
        defaultRequirements = List.of(requirements);
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    public int level() { return level.get(); }

    /** Puissance sur l'echelle historique : 0 Civil ... 7 Capitaine, 8 Empereur-Mage, 9 Demon supreme. */
    public double power() { return power == null ? defaultPower : power.get(); }

    /** Rang que les joueurs atteignent par promotion ; les autres sont reserves aux PNJ. */
    public boolean promotable() { return promotable; }

    public boolean atLeast(RpgRank other) { return power() >= other.power(); }

    /**
     * Valeur d'une table donnee palier par palier (indice 0 = puissance 0), interpolee entre deux paliers pour une
     * puissance fractionnaire, et limitee a la derniere valeur au-dela. Une table vide vaut {@code fallback}.
     */
    public static double byPower(List<? extends Number> table, double power, double fallback) {
        if (table.isEmpty()) return fallback;
        double index = Math.max(0, Math.min(power, table.size() - 1));
        int low = (int) Math.floor(index);
        int high = Math.min(table.size() - 1, low + 1);
        double t = index - low;
        return table.get(low).doubleValue() * (1 - t) + table.get(high).doubleValue() * t;
    }

    public String labelOverride() { return display.get(); }
    public List<? extends String> requirements() { return requirements.get(); }
    public Component label() {
        return labelOverride().isBlank() ? Component.translatable("rpg.blackclover.rank." + id())
                : Component.literal(labelOverride());
    }

    public String subdivision(int playerLevel) {
        List<? extends String> names = subdivisions.get();
        if (names.isEmpty()) return "";
        int span = next() == null ? 51 - level() : next().level() - level();
        int index = (int) Math.min(names.size() - 1L,
                (long) Math.max(0, playerLevel - level()) * names.size() / Math.max(1, span));
        return names.get(index);
    }

    /** Prochaine promotion d'un joueur : le premier rang de la piste des chevaliers plus puissant que celui-ci. */
    public RpgRank next() {
        RpgRank best = null;
        for (RpgRank rank : values()) {
            if (!rank.promotable || rank.power() <= power()) continue;
            if (best == null || rank.power() < best.power()) best = rank;
        }
        return best;
    }

    public double bonus(RpgStat stat) {
        return power() * RpgConfig.rankBonus(stat);
    }

    public static RpgRank fromId(String id) {
        for (RpgRank rank : values()) if (rank.id().equals(id)) return rank;
        return CIVIL;
    }

    static void define(ForgeConfigSpec.Builder builder) {
        builder.push("ranks");
        for (RpgRank rank : values()) {
            builder.push(rank.id());
            rank.power = builder.comment("Puissance du rang : 0 Civil, 5 Grand chevalier, 7 Capitaine, 8 Empereur-Mage ; "
                    + "les echelles de combat l'interpolent entre deux paliers").defineInRange("power", rank.defaultPower, 0, 12);
            rank.level = builder.defineInRange("level", rank.defaultLevel, 1, 50);
            rank.display = builder.define("displayName", "");
            rank.requirements = builder.defineListAllowEmpty(List.of("requirements"), () -> rank.defaultRequirements,
                    name -> name instanceof String id && (ResourceIds.isSimple(id)
                            || id.contains(":") && id.length() <= 128 && ResourceLocation.tryParse(id) != null));
            rank.subdivisions = builder.defineListAllowEmpty(List.of("subRanks"), List::of,
                    name -> name instanceof String label && !label.isBlank() && label.length() <= 24);
            builder.pop();
        }
        builder.pop();
    }
}
