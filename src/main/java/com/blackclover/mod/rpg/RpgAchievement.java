package com.blackclover.mod.rpg;

import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
import java.util.function.ToIntFunction;

public enum RpgAchievement {
    FIRST_VICTORY(RpgProfile::victories, 1, 30, 0),
    TEN_VICTORIES(RpgProfile::victories, 10, 90, 1),
    FIFTY_VICTORIES(RpgProfile::victories, 50, 200, 2),
    HUNDRED_VICTORIES(RpgProfile::victories, 100, 400, 3),
    PHYSICAL_DAMAGE(RpgProfile::physicalDamage, 350, 125, 1),
    MAGIC_MASTERY(RpgProfile::effectiveSpells, 120, 200, 2),
    SEASONED(null, 15, 150, 1),
    SENIOR_DEFEATED(p -> p.victoriesAtLeast(RpgRank.SENIOR), 1, 160, 1),
    CAPTAIN_DEFEATED(p -> p.victoriesAtLeast(RpgRank.CAPTAIN), 1, 250, 2),
    STRONGER_OPPONENT(RpgProfile::strongerVictories, 1, 115, 1),
    PROMOTED(p -> p.rank() == RpgRank.CIVIL ? 0 : 1, 1, 50, 0),
    EXPLORER(RpgProfile::explored, 12, 175, 2),
    TRUSTED(RpgProfile::highestReputation, 50, 150, 1);

    private final ToIntFunction<RpgProfile> progress;
    private final int goal;
    final int experience;
    final int points;

    RpgAchievement(ToIntFunction<RpgProfile> progress, int goal, int experience, int points) {
        this.progress = progress;
        this.goal = goal;
        this.experience = experience;
        this.points = points;
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    public ResourceLocation advancementId() { return ResourceLocation.fromNamespaceAndPath("blackclover", "rpg/" + id()); }
    public int goal() { return goal; }
    public int progress(RpgProfile profile, int level) {
        return progress == null ? level : progress.applyAsInt(profile);
    }
}
