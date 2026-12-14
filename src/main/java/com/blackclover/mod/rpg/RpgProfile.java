package com.blackclover.mod.rpg;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/** Persistent RPG additions to ManaData. Level and XP keep their original NBT keys. */
public final class RpgProfile {
    private static final int MAX_POINTS = 100_000;
    private final Map<RpgStat, Integer> invested = new EnumMap<>(RpgStat.class);
    private final Map<RpgStat, Integer> trained = new EnumMap<>(RpgStat.class);
    private final Map<RpgStat, Integer> marks = new EnumMap<>(RpgStat.class);
    private final Map<RpgStat, Long> nextMark = new EnumMap<>(RpgStat.class);
    private final Set<String> rewarded = new HashSet<>();
    private final Set<String> exploration = new HashSet<>();
    private final Map<RpgRank, Integer> rankedVictories = new EnumMap<>(RpgRank.class);
    private final Map<RpgKingdom, Integer> reputation = new EnumMap<>(RpgKingdom.class);
    private ResourceLocation character;
    private RpgRace race;
    private RpgKingdom kingdom;
    private boolean created;
    private RpgRank rank = RpgRank.CIVIL;
    private int victories;
    private int strongerVictories;
    private double physicalDamage;
    private int effectiveSpells;
    private long nextEffective = Long.MIN_VALUE;
    private int points;
    /** Victoires par PNJ et par faction, pour les exploits d'histoire. */
    private final Map<String, Integer> npcVictories = new HashMap<>();
    private final Map<String, Integer> factionVictories = new HashMap<>();
    private int fame;
    /** Chapitres termines. Un exploit ajoute ensuite a l'un d'eux reste a prendre, sans le refermer. */
    private final Set<String> finished = new HashSet<>();
    /** Capacites accordees par la commande d'essai, en plus de celles des chapitres ; effacees par /blackclover reset. */
    private final Set<String> granted = new HashSet<>();
    /** Part de l'histoire parcourue, recalculee quand une recompense ou l'identite change. */
    private double storyShare = -1;
    private boolean dirty = true;

    boolean granted(StoryUnlock unlock) { return granted.contains(unlock.id()); }
    public void grant(StoryUnlock unlock) { if (granted.add(unlock.id())) dirty = true; }
    public void clearGrants() { if (!granted.isEmpty()) { granted.clear(); dirty = true; } }

    boolean finished(StoryChapter chapter) { return finished.contains(chapter.id()); }
    void finish(StoryChapter chapter) { if (finished.add(chapter.id())) dirty = true; }

    public RpgRank rank() { return rank; }
    void promote(RpgRank next) { rank = next; dirty = true; }
    public boolean rewarded(String id) { return rewarded.contains(id); }
    boolean reward(String id) {
        if (!rewarded.add(id)) return false;
        storyShare = -1;
        dirty = true;
        return true;
    }
    int victories() { return victories; }
    int strongerVictories() { return strongerVictories; }
    int physicalDamage() { return (int) physicalDamage; }
    int effectiveSpells() { return effectiveSpells; }
    int explored() { return exploration.size(); }
    public boolean created() { return created; }
    public ResourceLocation character() { return character; }
    public RpgRace race() { return race; }
    public RpgKingdom kingdom() { return kingdom; }

    void create(ResourceLocation character, RpgRace race, RpgKingdom kingdom) {
        this.character = character;
        this.race = race;
        this.kingdom = kingdom;
        created = true;
        storyShare = -1;
        dirty = true;
    }


    public int reputation(RpgKingdom kingdom) { return reputation.getOrDefault(kingdom, 0); }

    public void adjustReputation(RpgKingdom kingdom, int change) {
        if (kingdom == null || change == 0) return;
        reputation.put(kingdom, (int) Mth.clamp((long) reputation(kingdom) + change,
                -RpgKingdom.MAX_REPUTATION, RpgKingdom.MAX_REPUTATION));
        dirty = true;
    }

    int highestReputation() {
        return reputation.values().stream().mapToInt(Integer::intValue).max().orElse(0);
    }
    int victoriesAtLeast(RpgRank minimum) {
        return rankedVictories.entrySet().stream().filter(entry -> entry.getKey().atLeast(minimum))
                .mapToInt(Map.Entry::getValue).sum();
    }

    void recordVictory(boolean stronger, RpgRank defeated) {
        victories = Math.min(1_000_000, victories + 1);
        if (stronger) strongerVictories = Math.min(1_000_000, strongerVictories + 1);
        if (defeated != RpgRank.CIVIL) rankedVictories.merge(defeated, 1, (a, b) -> Math.min(1_000_000, a + b));
        dirty = true;
    }

    public int npcVictories(String id) { return npcVictories.getOrDefault(id, 0); }
    public int factionVictories(String id) { return factionVictories.getOrDefault(id, 0); }
    public int fame() { return fame; }
    double storyShare() {
        if (storyShare < 0) storyShare = StoryLine.share(this);
        return storyShare;
    }

    /** Un PNJ vaincu compte pour lui-meme, pour sa faction et pour la renommee. */
    void recordNpc(RpgNpcDefinition npc) {
        npcVictories.merge(npc.id(), 1, (a, b) -> Math.min(1_000_000, a + b));
        factionVictories.merge(npc.faction(), 1, (a, b) -> Math.min(1_000_000, a + b));
        grantFame(StoryFame.earned(npc.rank().power(), rank.power()));
    }

    public void grantFame(int earned) {
        if (earned <= 0) return;
        fame = (int) Math.min(StoryFame.MAX, (long) fame + earned);
        dirty = true;
    }

    void recordPhysical(float amount) {
        physicalDamage = Math.min(1_000_000, physicalDamage + amount);
        dirty = true;
    }

    void recordEffective(long tick) {
        if (tick < nextEffective) return;
        nextEffective = tick + RpgConfig.TRAIN_INTERVAL.get();
        effectiveSpells = Math.min(1_000_000, effectiveSpells + 1);
        train(RpgStat.MAGIC, tick);
        dirty = true;
    }

    boolean explore(String biome) {
        if (exploration.size() >= 1024 || !exploration.add(biome)) return false;
        dirty = true;
        return true;
    }

    public int points() { return points; }
    public int invested(RpgStat stat) { return invested.getOrDefault(stat, 0); }
    public int trained(RpgStat stat) { return trained.getOrDefault(stat, 0); }
    public int marks(RpgStat stat) { return marks.getOrDefault(stat, 0); }
    public int nextTraining(RpgStat stat) { return RpgConfig.TRAIN_BASE.get() + trained(stat) * RpgConfig.TRAIN_STEP.get(); }
    public boolean dirty() { return dirty; }
    public void clearDirty() { dirty = false; }
    public void markDirty() { dirty = true; }

    public void grantPoints(int earned) {
        if (earned > 0) {
            points = (int) Math.min(MAX_POINTS, (long) points + earned);
            dirty = true;
        }
    }

    /**
     * La repartition manuelle peut etre coupee par {@code [rpg] manualPoints}. Les points deja gagnes
     * et deja investis restent en base : reactiver la cle les rend depensables tels quels.
     */
    public boolean canInvest(RpgStat stat) {
        return RpgConfig.MANUAL_POINTS.get() && stat != null && points > 0
                && invested(stat) < RpgConfig.MAX_INVESTMENT.get();
    }

    public boolean invest(RpgStat stat) {
        if (!canInvest(stat)) return false;
        invested.put(stat, invested(stat) + 1);
        points--;
        dirty = true;
        return true;
    }

    public void train(RpgStat stat, long tick) {
        if (trained(stat) >= RpgConfig.TRAIN_CAP.get() || tick < nextMark.getOrDefault(stat, Long.MIN_VALUE)) return;
        nextMark.put(stat, tick + RpgConfig.TRAIN_INTERVAL.get());
        int progress = marks(stat) + 1;
        if (progress >= nextTraining(stat)) {
            trained.put(stat, trained(stat) + 1);
            progress = 0;
        }
        marks.put(stat, progress);
        dirty = true;
    }

    public double bonus(RpgStat stat) {
        double own = Mth.clamp(personalBonus(stat) + rank.bonus(stat), -stat.cap / 4, RpgConfig.cap(stat));
        RpgNpcDefinition canon = canonReached();
        // L'histoire s'ajoute au-dela des plafonds : c'est elle qui mene au niveau des derniers adversaires.
        return (canon == null ? own : Math.max(own, canon.bonus(stat))) + StoryLine.bonus(this, stat);
    }

    /** Tous les exploits sont obtenus. */
    public boolean allAchievements() {
        for (RpgAchievement achievement : RpgAchievement.values()) if (!rewarded(achievement.id())) return false;
        return true;
    }

    /**
     * Fiche du personnage canonique quand le joueur a atteint sa puissance : tous les exploits, et un grade au moins
     * egal au sien. Ses statistiques comptent alors chacune au moins autant que celles du PNJ, sans points a repartir.
     */
    public RpgNpcDefinition canonReached() {
        RpgNpcDefinition canon = RpgCharacters.canon(character);
        return canon != null && rank.atLeast(canon.rank()) && allAchievements() ? canon : null;
    }

    /** Points du personnage et race, sans le bonus de grade. */
    double personalBonus(RpgStat stat) {
        double individual = (RpgConfig.startingPoints(stat) + invested(stat) + trained(stat)) * RpgConfig.perPoint(stat);
        return individual + (race == null ? 0 : race.bonus(stat));
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Points", points);
        tag.putBoolean("Created", created);
        if (character != null) tag.putString("Character", character.toString());
        if (race != null) tag.putString("Race", race.id());
        if (kingdom != null) tag.putString("Kingdom", kingdom.id());
        CompoundTag renown = new CompoundTag();
        for (var entry : reputation.entrySet()) renown.putInt(entry.getKey().id(), entry.getValue());
        tag.put("Reputation", renown);
        tag.putString("Rank", rank.id());
        tag.putInt("Victories", victories);
        tag.putInt("Stronger", strongerVictories);
        tag.putDouble("Physical", physicalDamage);
        tag.putInt("EffectiveMagic", effectiveSpells);
        tag.putLong("NextEffective", nextEffective);
        tag.put("Rewarded", saveSet(rewarded));
        tag.put("Explored", saveSet(exploration));
        CompoundTag kills = new CompoundTag();
        for (var entry : rankedVictories.entrySet()) kills.putInt(entry.getKey().id(), entry.getValue());
        tag.put("RankedVictories", kills);
        tag.putInt("Fame", fame);
        tag.put("NpcVictories", saveCounts(npcVictories));
        if (!granted.isEmpty()) tag.put("GrantedUnlocks", saveSet(granted));
        tag.put("FinishedChapters", saveSet(finished));
        tag.put("FactionVictories", saveCounts(factionVictories));
        for (RpgStat stat : RpgStat.values()) {
            CompoundTag values = new CompoundTag();
            values.putInt("Invested", invested(stat));
            values.putInt("Trained", trained(stat));
            values.putInt("Marks", marks(stat));
            values.putLong("NextMark", nextMark.getOrDefault(stat, Long.MIN_VALUE));
            tag.put(stat.id(), values);
        }
        return tag;
    }

    private static CompoundTag saveCounts(Map<String, Integer> counts) {
        CompoundTag tag = new CompoundTag();
        counts.forEach(tag::putInt);
        return tag;
    }

    private static void loadCounts(CompoundTag tag, Map<String, Integer> counts) {
        counts.clear();
        for (String key : tag.getAllKeys()) {
            if (counts.size() < 512) counts.put(key, Mth.clamp(tag.getInt(key), 0, 1_000_000));
        }
    }

    private static ListTag saveSet(Set<String> entries) {
        ListTag list = new ListTag();
        entries.stream().sorted().map(StringTag::valueOf).forEach(list::add);
        return list;
    }

    private static void loadSet(ListTag list, Set<String> entries, int maximum) {
        entries.clear();
        for (int i = 0; i < Math.min(maximum, list.size()); i++) entries.add(list.getString(i));
    }

    public void load(CompoundTag tag, int legacyLevel) {
        created = tag.getBoolean("Created");
        storyShare = -1;
        character = ResourceLocation.tryParse(tag.getString("Character"));
        if (!tag.contains("Character")) character = null;
        race = RpgRace.fromId(tag.getString("Race"));
        kingdom = RpgKingdom.fromId(tag.getString("Kingdom"));
        CompoundTag renown = tag.getCompound("Reputation");
        reputation.clear();
        for (RpgKingdom realm : RpgKingdom.values()) {
            reputation.put(realm, Mth.clamp(renown.getInt(realm.id()), -RpgKingdom.MAX_REPUTATION, RpgKingdom.MAX_REPUTATION));
        }
        rank = RpgRank.fromId(tag.getString("Rank"));
        victories = Mth.clamp(tag.getInt("Victories"), 0, 1_000_000);
        strongerVictories = Mth.clamp(tag.getInt("Stronger"), 0, 1_000_000);
        double damage = tag.getDouble("Physical");
        physicalDamage = Double.isFinite(damage) ? Mth.clamp(damage, 0, 1_000_000) : 0;
        effectiveSpells = Mth.clamp(tag.getInt("EffectiveMagic"), 0, 1_000_000);
        nextEffective = tag.contains("NextEffective") ? tag.getLong("NextEffective") : Long.MIN_VALUE;
        loadSet(tag.getList("Rewarded", Tag.TAG_STRING), rewarded, Integer.MAX_VALUE);
        loadSet(tag.getList("Explored", Tag.TAG_STRING), exploration, 1024);
        loadSet(tag.getList("FinishedChapters", Tag.TAG_STRING), finished, 64);
        // Sauvegarde d'avant cette liste : un chapitre est termine si tous ses exploits d'alors sont obtenus.
        if (!tag.contains("FinishedChapters")) {
            for (StoryChapter chapter : StoryChapter.values()) if (StoryLine.finishedBefore(this, chapter)) finished.add(chapter.id());
        }
        CompoundTag kills = tag.getCompound("RankedVictories");
        rankedVictories.clear();
        for (RpgRank tier : RpgRank.values()) rankedVictories.put(tier, Mth.clamp(kills.getInt(tier.id()), 0, 1_000_000));
        fame = Mth.clamp(tag.getInt("Fame"), 0, StoryFame.MAX);
        loadCounts(tag.getCompound("NpcVictories"), npcVictories);
        loadSet(tag.getList("GrantedUnlocks", Tag.TAG_STRING), granted, 64);
        loadCounts(tag.getCompound("FactionVictories"), factionVictories);
        points = tag.contains("Points", Tag.TAG_INT) ? Mth.clamp(tag.getInt("Points"), 0, MAX_POINTS)
                : (legacyLevel - 1) * RpgConfig.POINTS_PER_LEVEL.get();
        for (RpgStat stat : RpgStat.values()) {
            CompoundTag values = tag.getCompound(stat.id());
            invested.put(stat, Mth.clamp(values.getInt("Invested"), 0, 1000));
            trained.put(stat, Mth.clamp(values.getInt("Trained"), 0, 100));
            marks.put(stat, Mth.clamp(values.getInt("Marks"), 0, 1_010_000));
            nextMark.put(stat, values.contains("NextMark") ? values.getLong("NextMark") : Long.MIN_VALUE);
        }
        dirty = true;
    }
}
