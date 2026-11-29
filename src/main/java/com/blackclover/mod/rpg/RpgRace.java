package com.blackclover.mod.rpg;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

public enum RpgRace {
    HUMAN(Map.of()),
    ELF(Map.of(RpgStat.MAGIC, .06, RpgStat.MANA, 18d, RpgStat.RESISTANCE, -.02)),
    DEVIL(Map.of(RpgStat.MAGIC, .08, RpgStat.RESISTANCE, .045, RpgStat.MANA, -7d, RpgStat.AGILITY, -.025)),
    DWARF(Map.of(RpgStat.RESISTANCE, .06, RpgStat.VITALITY, 2d, RpgStat.MAGIC, .025, RpgStat.AGILITY, -.035)),
    HYBRID(Map.of(RpgStat.STRENGTH, .03, RpgStat.AGILITY, .02, RpgStat.MANA, 7d, RpgStat.VITALITY, -1d));

    private final Map<RpgStat, Double> defaults;
    private final Map<RpgStat, ForgeConfigSpec.DoubleValue> bonuses = new EnumMap<>(RpgStat.class);

    RpgRace(Map<RpgStat, Double> defaults) { this.defaults = defaults; }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    public double bonus(RpgStat stat) { return bonuses.get(stat).get(); }

    public static RpgRace fromId(String id) {
        for (RpgRace race : values()) if (race.id().equals(id)) return race;
        return null;
    }

    static void define(ForgeConfigSpec.Builder builder) {
        builder.push("races");
        for (RpgRace race : values()) {
            builder.push(race.id());
            for (RpgStat stat : RpgStat.values()) race.bonuses.put(stat, builder.defineInRange(stat.id(),
                    race.defaults.getOrDefault(stat, 0d), -stat.cap / 4, stat.cap / 2));
            builder.pop();
        }
        builder.pop();
    }
}
