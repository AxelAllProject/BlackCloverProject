package com.blackclover.mod.rpg;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Chapitres de l'histoire, dans l'ordre de chaque camp (docs/gameplay/PROGRESSION.md). Un chapitre ferme attend ses
 * personnages : il s'affiche « a venir » et personne ne peut le terminer. Pour l'ouvrir : coder ses adversaires,
 * ecrire ses exploits dans {@link StoryQuest}, puis passer {@code open} a vrai. Le poids est la part du bonus final
 * ({@link RpgConfig#storyBonus}) versee par le chapitre ; chaque camp totalise {@link #TOTAL_WEIGHT}.
 */
public enum StoryChapter {
    ENTRANCE_EXAM(StoryCamp.KNIGHTS, true, 30),
    FIRST_MISSIONS(StoryCamp.KNIGHTS, true, 40),
    DUNGEON(StoryCamp.KNIGHTS, true, 60, StoryUnlock.MANA_SKIN, StoryUnlock.UNION_CANIS),
    CAPITAL_ATTACK(StoryCamp.KNIGHTS, false, 60),
    MIDNIGHT_SUN(StoryCamp.KNIGHTS, false, 70),
    UNDERWATER_TEMPLE(StoryCamp.KNIGHTS, false, 70),
    WITCHES_FOREST(StoryCamp.KNIGHTS, false, 70, StoryUnlock.PATRY_DARK_ELF, StoryUnlock.UNION_EQUUS),
    ROYAL_KNIGHTS(StoryCamp.KNIGHTS, false, 60, StoryUnlock.PATRY_PROTECTOR, StoryUnlock.UNION_FELIS),
    /** Les elfes reincarnes, puis le demon qui les a trompes : une fois termine, les elfes font la paix. */
    ELVES(StoryCamp.KNIGHTS, false, 110, StoryUnlock.MANA_ZONE),
    HEART_KINGDOM(StoryCamp.KNIGHTS, false, 80),
    SPADE_RAID(StoryCamp.KNIGHTS, false, 110, StoryUnlock.UNION_GALLUS),
    QLIPHOTH(StoryCamp.KNIGHTS, false, 120, StoryUnlock.UNION_FOUR, StoryUnlock.LUCIFERO_FULL_POWER),
    JUDGMENT_DAY(StoryCamp.KNIGHTS, false, 120),

    PACT(StoryCamp.ABYSS, true, 40),
    GRIMOIRE_HUNT(StoryCamp.ABYSS, true, 60),
    BORDER_WAR(StoryCamp.ABYSS, true, 80, StoryUnlock.MANA_SKIN, StoryUnlock.UNION_CANIS),
    BLACK_BULL(StoryCamp.ABYSS, true, 100),
    ELF_PURGE(StoryCamp.ABYSS, false, 110, StoryUnlock.MANA_ZONE, StoryUnlock.PATRY_DARK_ELF, StoryUnlock.UNION_EQUUS),
    FALL_OF_THE_KING(StoryCamp.ABYSS, false, 130, StoryUnlock.UNION_FELIS),
    DARK_TRIAD(StoryCamp.ABYSS, false, 150, StoryUnlock.PATRY_PROTECTOR, StoryUnlock.UNION_GALLUS),
    THRONE_OF_HELL(StoryCamp.ABYSS, false, 170, StoryUnlock.UNION_FOUR, StoryUnlock.LUCIFERO_FULL_POWER),
    LAST_JUDGMENT(StoryCamp.ABYSS, false, 160);

    public static final int TOTAL_WEIGHT = 1000;

    private final StoryCamp camp;
    private final boolean open;
    private final int weight;
    private final List<StoryUnlock> unlocks;

    StoryChapter(StoryCamp camp, boolean open, int weight, StoryUnlock... unlocks) {
        this.camp = camp;
        this.open = open;
        this.weight = weight;
        this.unlocks = List.of(unlocks);
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    public StoryCamp camp() { return camp; }
    public boolean open() { return open; }
    public int weight() { return weight; }
    public List<StoryUnlock> unlocks() { return unlocks; }
    public Component title() { return Component.translatable("rpg.blackclover.chapter." + id()); }
    public Component summary() { return Component.translatable("rpg.blackclover.chapter." + id() + ".detail"); }

    /** Numero dans son camp, a partir de 1. */
    public int number() { return of(camp).indexOf(this) + 1; }

    public List<StoryQuest> quests() {
        return Arrays.stream(StoryQuest.values()).filter(quest -> quest.chapter() == this).toList();
    }

    public static List<StoryChapter> of(StoryCamp camp) {
        List<StoryChapter> chapters = new ArrayList<>();
        for (StoryChapter chapter : values()) if (chapter.camp == camp) chapters.add(chapter);
        return chapters;
    }
}
