package com.blackclover.mod.rpg;

import java.util.Locale;

public enum RpgStat {
    STRENGTH(.02, .65), MAGIC(.02, .65), VITALITY(.5, 24),
    RESISTANCE(.008, .32), AGILITY(.005, .20), MANA(3, 150);

    final double perPoint;
    final double cap;

    RpgStat(double perPoint, double cap) {
        this.perPoint = perPoint;
        this.cap = cap;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static RpgStat byId(String id) {
        for (RpgStat stat : values()) if (stat.id().equals(id)) return stat;
        return null;
    }
}
