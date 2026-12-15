package com.blackclover.mod.rpg;

/** Ce qu'un exploit d'histoire compte. Les compteurs sont dans {@link RpgProfile} et ne reculent jamais. */
public record StoryObjective(Kind kind, String key, int goal, int fromLevel) {
    public enum Kind { FACTION, NPC, RANK, VICTORIES, LEVEL, FAME, BIOMES, MAGIC, GRADE }

    StoryObjective(Kind kind, String key, int goal) { this(kind, key, goal, 1); }

    /** Victoires contre une faction de PNJ. */
    static StoryObjective faction(String faction, int goal) { return new StoryObjective(Kind.FACTION, faction, goal); }
    /** Victoires contre un PNJ precis. */
    static StoryObjective npc(String id, int goal) { return new StoryObjective(Kind.NPC, id, goal); }
    /** Un adversaire nomme a vaincre une fois ; il ne vient qu'a partir de ce niveau du joueur. */
    static StoryObjective boss(String id, int fromLevel) { return new StoryObjective(Kind.NPC, id, 1, fromLevel); }
    /** Victoires contre un adversaire de ce grade ou plus puissant. */
    static StoryObjective rank(RpgRank rank, int goal) { return new StoryObjective(Kind.RANK, rank.id(), goal); }
    static StoryObjective level(int level) { return new StoryObjective(Kind.LEVEL, "", level); }
    static StoryObjective fame(int fame) { return new StoryObjective(Kind.FAME, "", fame); }
    static StoryObjective biomes(int count) { return new StoryObjective(Kind.BIOMES, "", count); }
    static StoryObjective magic(int count) { return new StoryObjective(Kind.MAGIC, "", count); }
    /** Avoir atteint ce grade soi-meme. */
    static StoryObjective grade(RpgRank rank) { return new StoryObjective(Kind.GRADE, rank.id(), 1); }

    public int progress(RpgProfile profile, int level) {
        return switch (kind) {
            case FACTION -> profile.factionVictories(key);
            case NPC -> profile.npcVictories(key);
            case RANK -> profile.victoriesAtLeast(RpgRank.fromId(key));
            case VICTORIES -> profile.victories();
            case LEVEL -> level;
            case FAME -> profile.fame();
            case BIOMES -> profile.explored();
            case MAGIC -> profile.effectiveSpells();
            case GRADE -> profile.rank().atLeast(RpgRank.fromId(key)) ? 1 : 0;
        };
    }

    /**
     * Le chapitre envoie-t-il ce PNJ au joueur ? Sert aux apparitions et a l'hostilite. Un exploit de faction vise ses
     * mages sans nom : Julius et Yami sont des chevaliers de Clover, mais n'attendent pas un debutant au premier
     * chapitre. Les vaincre compte quand meme. Un membre unique ne vient que pour un exploit a son nom.
     */
    public boolean hunts(RpgNpcDefinition npc) {
        return switch (kind) {
            case FACTION -> npc.faction().equals(key) && !npc.spawn().unique().get();
            case NPC -> npc.id().equals(key);
            default -> false;
        };
    }
}
