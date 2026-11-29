package com.blackclover.mod.rpg;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;
import java.util.Locale;

public enum RpgRank {
    CIVIL(1),
    APPRENTICE(3, "first_victory"),
    JUNIOR(6, "ten_victories"),
    INTERMEDIATE(12, "physical_damage", "magic_mastery"),
    SENIOR(18, "fifty_victories"),
    GRAND(25, "senior_defeated", "stronger_opponent"),
    CAPTAIN(32, "captain_defeated"),
    LEGEND(40, "hundred_victories", "explorer"),
    WIZARD_KING(50, "trusted", "magic_mastery");

    private final int defaultLevel;
    private final List<String> defaultRequirements;
    private ForgeConfigSpec.IntValue level;
    private ForgeConfigSpec.ConfigValue<String> display;
    private ForgeConfigSpec.ConfigValue<List<? extends String>> requirements;
    private ForgeConfigSpec.ConfigValue<List<? extends String>> subdivisions;

    RpgRank(int level, String... requirements) {
        defaultLevel = level;
        defaultRequirements = List.of(requirements);
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    public int level() { return level.get(); }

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

    public RpgRank next() {
        return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null;
    }

    public double bonus(RpgStat stat) {
        return ordinal() * RpgConfig.rankBonus(stat);
    }

    public static RpgRank fromId(String id) {
        for (RpgRank rank : values()) if (rank.id().equals(id)) return rank;
        return CIVIL;
    }

    static void define(ForgeConfigSpec.Builder builder) {
        builder.push("ranks");
        for (RpgRank rank : values()) {
            builder.push(rank.id());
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
