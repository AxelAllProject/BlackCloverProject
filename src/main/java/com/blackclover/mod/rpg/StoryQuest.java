package com.blackclover.mod.rpg;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

/**
 * Exploits d'histoire : chacun est un progres Minecraft ({@code data/blackclover/advancements/story}) et verse une part
 * egale du poids de son chapitre. Les compteurs avancent des le debut, mais un exploit n'est accorde que dans le
 * chapitre en cours. L'identifiant est enregistre dans les sauvegardes : ne pas le renommer.
 */
public enum StoryQuest {
    EXAM_BANDITS(StoryChapter.ENTRANCE_EXAM, StoryObjective.faction("road_bandits", 3)),
    EXAM_MAGIC(StoryChapter.ENTRANCE_EXAM, StoryObjective.magic(15)),
    EXAM_ROBE(StoryChapter.ENTRANCE_EXAM, StoryObjective.grade(RpgRank.APPRENTICE)),
    EXAM_REVCHI(StoryChapter.ENTRANCE_EXAM, StoryObjective.boss("revchi", 3), true),

    MISSION_BANDITS(StoryChapter.FIRST_MISSIONS, StoryObjective.faction("road_bandits", 10)),
    MISSION_PATROLS(StoryChapter.FIRST_MISSIONS, StoryObjective.faction("spade_patrol", 5)),
    MISSION_TRAVEL(StoryChapter.FIRST_MISSIONS, StoryObjective.biomes(6)),
    MISSION_FAME(StoryChapter.FIRST_MISSIONS, StoryObjective.fame(150)),
    MISSION_HEATH(StoryChapter.FIRST_MISSIONS, StoryObjective.boss("heath_grice", 8), true),

    DUNGEON_DIAMOND(StoryChapter.DUNGEON, StoryObjective.faction("diamond_mages", 8)),
    DUNGEON_CAPTAIN(StoryChapter.DUNGEON, StoryObjective.rank(RpgRank.CAPTAIN, 1)),
    DUNGEON_LEVEL(StoryChapter.DUNGEON, StoryObjective.level(15)),
    DUNGEON_FAME(StoryChapter.DUNGEON, StoryObjective.fame(400)),
    DUNGEON_LOTUS(StoryChapter.DUNGEON, StoryObjective.boss("lotus_whomalt", 12), true),
    DUNGEON_MARS(StoryChapter.DUNGEON, StoryObjective.boss("mars", 14), true),

    // Chapitre 4 : l'attaque de la capitale (docs/gameplay/ATTAQUE_CAPITALE.md). Rades ne vient qu'avec l'evenement.
    CAPITAL_CATHERINE(StoryChapter.CAPITAL_ATTACK, StoryObjective.boss("catherine", 15)),
    CAPITAL_VALTOS(StoryChapter.CAPITAL_ATTACK, StoryObjective.boss("valtos", 16)),
    CAPITAL_SALLY(StoryChapter.CAPITAL_ATTACK, StoryObjective.boss("sally", 17)),
    CAPITAL_UNDEAD(StoryChapter.CAPITAL_ATTACK, StoryObjective.npc("rades_undead", 20)),
    CAPITAL_RADES(StoryChapter.CAPITAL_ATTACK, StoryObjective.boss("rades_spirito", 18)),

    PACT_KNIGHTS(StoryChapter.PACT, StoryObjective.faction("clover_magic_knights", 3)),
    PACT_MAGIC(StoryChapter.PACT, StoryObjective.magic(15)),
    PACT_POWER(StoryChapter.PACT, StoryObjective.grade(RpgRank.APPRENTICE)),

    HUNT_KNIGHTS(StoryChapter.GRIMOIRE_HUNT, StoryObjective.faction("clover_magic_knights", 12)),
    HUNT_BANDITS(StoryChapter.GRIMOIRE_HUNT, StoryObjective.faction("road_bandits", 5)),
    HUNT_TRAVEL(StoryChapter.GRIMOIRE_HUNT, StoryObjective.biomes(6)),
    HUNT_FAME(StoryChapter.GRIMOIRE_HUNT, StoryObjective.fame(150)),

    BORDER_DIAMOND(StoryChapter.BORDER_WAR, StoryObjective.faction("diamond_mages", 8)),
    BORDER_LEVEL(StoryChapter.BORDER_WAR, StoryObjective.level(15)),
    BORDER_FAME(StoryChapter.BORDER_WAR, StoryObjective.fame(400)),

    BULL_KNIGHTS(StoryChapter.BLACK_BULL, StoryObjective.faction("clover_magic_knights", 25)),
    BULL_YAMI(StoryChapter.BLACK_BULL, StoryObjective.npc("yami_sukehiro", 1)),
    BULL_FAME(StoryChapter.BLACK_BULL, StoryObjective.fame(900));

    private final StoryChapter chapter;
    private final StoryObjective objective;
    private final boolean addedLater;

    StoryQuest(StoryChapter chapter, StoryObjective objective) { this(chapter, objective, false); }

    StoryQuest(StoryChapter chapter, StoryObjective objective, boolean addedLater) {
        this.chapter = chapter;
        this.objective = objective;
        this.addedLater = addedLater;
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    public StoryChapter chapter() { return chapter; }
    public StoryObjective objective() { return objective; }
    /**
     * Ajoute au lot C a un chapitre deja ouvert : une sauvegarde plus ancienne a pu finir ce chapitre sans lui. Inutile
     * pour les exploits suivants, les chapitres termines etant enregistres depuis.
     */
    boolean addedLater() { return addedLater; }
    /** Cle dans les recompenses du profil, distincte des exploits d'entrainement. */
    public String rewardId() { return "story/" + id(); }
    public ResourceLocation advancementId() { return ResourceLocation.fromNamespaceAndPath("blackclover", "story/" + id()); }
    public Component title() { return Component.translatable("rpg.blackclover.quest." + id()); }
    public Component detail() { return Component.translatable("rpg.blackclover.quest." + id() + ".detail", objective.goal()); }

    /** Part du bonus final, de 0 a 1. */
    public double share() {
        return chapter.weight() / (double) StoryChapter.TOTAL_WEIGHT / chapter.quests().size();
    }
    int experience() { return 60 * chapter.number(); }
    int fame() { return 10 * chapter.number(); }
}
