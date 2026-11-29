package com.blackclover.mod.rpg;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public enum RpgKingdom {
    CLOVER, DIAMOND, HEART, SPADE;

    public enum Relation { ALLIED, NEUTRAL, HOSTILE }

    public static final int MAX_REPUTATION = 100;
    private static final Map<String, ForgeConfigSpec.EnumValue<Relation>> DIPLOMACY = new HashMap<>();

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public static RpgKingdom fromId(String id) {
        for (RpgKingdom kingdom : values()) if (kingdom.id().equals(id)) return kingdom;
        return null;
    }

    public Relation relationTo(RpgKingdom other) {
        if (other == this) return Relation.ALLIED;
        if (other == null) return Relation.NEUTRAL;
        return DIPLOMACY.get(pair(this, other)).get();
    }

    private static String pair(RpgKingdom a, RpgKingdom b) {
        return a.ordinal() < b.ordinal() ? a.id() + "_" + b.id() : pair(b, a);
    }

    static void define(ForgeConfigSpec.Builder builder) {
        builder.push("diplomacy");
        for (RpgKingdom a : values()) for (RpgKingdom b : values()) {
            if (a.ordinal() >= b.ordinal()) continue;
            String pair = pair(a, b);
            Relation relation = switch (pair) {
                case "clover_heart" -> Relation.ALLIED;
                case "clover_spade", "heart_spade" -> Relation.HOSTILE;
                default -> Relation.NEUTRAL;
            };
            DIPLOMACY.put(pair, builder.defineEnum(pair, relation));
        }
        builder.pop();
    }
}
