package com.blackclover.mod.rpg;

import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.magic.element.Element;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Add an entry and bind an entity type to it. Its RPG rules are shared with the other NPCs. */
public enum RpgNpcDefinition {
    JULIUS("julius_novachrono", RpgKingdom.CLOVER, "clover_magic_knights", 50, RpgRank.WIZARD_KING, CombatStyle.FISTS,
            RpgRace.HUMAN, "blackclover:time", 250, 0, .012, 1, 18, 72000, true,
            List.of("minecraft:plains", "minecraft:flower_forest", "minecraft:meadow")),
    GUARD("diamond_guard", RpgKingdom.DIAMOND, "diamond_mages", 22, RpgRank.SENIOR, CombatStyle.SWORD,
            RpgRace.DWARF, "", 12, 2, .28, 8, 1, 3600, false,
            List.of("#forge:is_mountain", "#minecraft:is_hill", "#minecraft:is_badlands", "minecraft:stony_shore", "minecraft:desert")),
    SCOUT("spade_scout", RpgKingdom.SPADE, "spade_patrol", 10, RpgRank.JUNIOR, CombatStyle.FISTS,
            RpgRace.HUMAN, "", 7, 1, .36, 8, 1, 2400, false,
            List.of("minecraft:snowy_plains", "#minecraft:is_taiga", "#minecraft:is_forest", "minecraft:plains")),
    CAPTAIN("spade_captain", RpgKingdom.SPADE, "spade_patrol", 34, RpgRank.CAPTAIN, CombatStyle.SWORD,
            RpgRace.HUMAN, "", 34, 4, .08, 2, 15, 7200, false,
            List.of("minecraft:snowy_plains", "#minecraft:is_taiga", "minecraft:grove")),
    CLOVER_KNIGHT("clover_knight", RpgKingdom.CLOVER, "clover_magic_knights", 11, RpgRank.JUNIOR, CombatStyle.SWORD,
            RpgRace.HUMAN, "", 9, 1, .26, 8, 1, 2400, false, Lands.CLOVER),
    BANDIT("road_bandit", RpgKingdom.SPADE, "road_bandits", 4, RpgRank.APPRENTICE, CombatStyle.FISTS,
            RpgRace.HUMAN, "", 5, 1, .24, 8, 1, 1800, false,
            List.of("minecraft:plains", "minecraft:sunflower_plains", "#minecraft:is_forest", "#minecraft:is_savanna",
                    "#minecraft:is_taiga", "#minecraft:is_hill", "#minecraft:is_badlands", "minecraft:desert")),
    LICHT("licht", RpgKingdom.CLOVER, "elf_apostles", 49, RpgRank.LEGEND, CombatStyle.SWORD,
            RpgRace.ELF, "blackclover:sword", 180, 0, 0, 1, 45, 72000, true, List.of("minecraft:flower_forest")),
    PATRY("patry", RpgKingdom.CLOVER, "eye_of_the_midnight_sun", 50, RpgRank.LEGEND, CombatStyle.SWORD,
            RpgRace.ELF, "blackclover:light", 220, 0, 0, 1, 45, 72000, true, List.of("minecraft:flower_forest")),
    /**
     * Lucifero, Roi demon a 50 % (docs/gameplay/LUCIFERO.md). Souverain de l'Enfer ({@link RpgRank#SUPREME_DEVIL}),
     * au-dessus de l'Empereur-Mage. Apparition naturelle tres rare, unique, dans les biomes sombres, pour un joueur
     * de niveau 50.
     */
    LUCIFERO("lucifero", RpgKingdom.SPADE, "underworld_devils", 50, RpgRank.SUPREME_DEVIL, CombatStyle.FISTS,
            RpgRace.DEVIL, "blackclover:gravity", 500, 0, .002, 1, 50, 72000, true,
            List.of("minecraft:dark_forest", "minecraft:deep_dark")),
    /**
     * Yami Sukehiro, capitaine du Taureau noir (docs/gameplay/YAMI_PNJ.md). Magie des tenebres et katana ; redoutable
     * parmi les capitaines ({@link RpgRank#CAPTAIN}), nettement sous Julius et Lucifero.
     */
    YAMI("yami_sukehiro", RpgKingdom.CLOVER, "clover_magic_knights", 44, RpgRank.CAPTAIN, CombatStyle.SWORD,
            RpgRace.HUMAN, "blackclover:dark", 160, 0, .006, 1, 30, 72000, true,
            List.of("minecraft:plains", "minecraft:sunflower_plains", "minecraft:forest", "minecraft:birch_forest")),
    CLOVER_INTERMEDIATE("clover_knight_intermediate", RpgKingdom.CLOVER, "clover_magic_knights", 17, RpgRank.INTERMEDIATE,
            CombatStyle.SWORD, RpgRace.HUMAN, "", 12, 1, .14, 4, 8, 3600, false, Lands.CLOVER),
    CLOVER_SENIOR("clover_knight_senior", RpgKingdom.CLOVER, "clover_magic_knights", 25, RpgRank.SENIOR,
            CombatStyle.SWORD, RpgRace.HUMAN, "", 18, 2, .08, 2, 14, 5400, false, Lands.CLOVER),
    /** Disciple de Heath Grice, humain au service de l'Oeil : il n'est pas un elfe ({@link StoryLine#elf}). */
    ICE_DISCIPLE("ice_disciple", RpgKingdom.CLOVER, "eye_of_the_midnight_sun", 10, RpgRank.JUNIOR, CombatStyle.FISTS,
            RpgRace.HUMAN, "", 8, 1, .12, 4, 5, 3000, false,
            List.of("minecraft:snowy_plains", "minecraft:ice_spikes", "minecraft:grove", "minecraft:snowy_slopes",
                    "#minecraft:is_taiga", "#minecraft:is_forest", "minecraft:plains")),
    /** Mage encapuchonne de l'Oeil du Soleil de minuit, humain lui aussi. */
    HOODED_MAGE("eye_hooded_mage", RpgKingdom.CLOVER, "eye_of_the_midnight_sun", 18, RpgRank.INTERMEDIATE, CombatStyle.FISTS,
            RpgRace.HUMAN, "", 13, 1, .10, 4, 12, 3600, false,
            List.of("#minecraft:is_forest", "#minecraft:is_taiga", "#minecraft:is_hill", "minecraft:swamp", "minecraft:meadow")),
    /** Revchi, ancien chevalier-mage devenu voleur de grimoires, magie des chaines (docs/gameplay/PREMIERS_BOSS.md). */
    REVCHI("revchi", RpgKingdom.SPADE, "road_bandits", 8, RpgRank.JUNIOR, CombatStyle.FISTS,
            RpgRace.HUMAN, "blackclover:chain", 20, 5, 0, 1, 3, 6000, true,
            List.of("minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "#minecraft:is_forest", "#minecraft:is_savanna",
                    "#minecraft:is_taiga", "#minecraft:is_hill", "#minecraft:is_badlands", "minecraft:desert", "#minecraft:is_river", "#minecraft:is_beach")),
    /** Heath Grice, mage de glace humain de l'Oeil du Soleil de minuit, ponctuel et froid. */
    HEATH("heath_grice", RpgKingdom.CLOVER, "eye_of_the_midnight_sun", 19, RpgRank.INTERMEDIATE, CombatStyle.FISTS,
            RpgRace.HUMAN, "blackclover:ice", 40, 1, 0, 1, 8, 6000, true,
            List.of("minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:snowy_plains", "minecraft:ice_spikes",
                    "minecraft:grove", "minecraft:snowy_slopes", "#minecraft:is_forest", "#minecraft:is_taiga", "#minecraft:is_hill",
                    "#minecraft:is_savanna", "#minecraft:is_river", "#minecraft:is_beach")),
    /** Lotus Whomalt, mage de fumee de Diamond, nonchalant et ruse : il use l'adversaire et s'efface quand il est blesse. */
    LOTUS("lotus_whomalt", RpgKingdom.DIAMOND, "diamond_mages", 24, RpgRank.SENIOR, CombatStyle.FISTS,
            RpgRace.HUMAN, "blackclover:smoke", 60, 3, 0, 1, 12, 6000, true, Lands.DUNGEON),
    /** Mars, mage de cristal de Diamond, pierre greffee et flamme d'une autre : le gardien du donjon, sous les capitaines. */
    MARS("mars", RpgKingdom.DIAMOND, "diamond_mages", 26, RpgRank.SENIOR, CombatStyle.SWORD,
            RpgRace.HUMAN, "blackclover:crystal", 80, 4, 0, 1, 14, 6000, true, Lands.DUNGEON),
    /**
     * Nacht Faust, vice-capitaine du Taureau noir (docs/gameplay/NACHT.md). Magie d'ombre et quatre demons ; juste sous
     * Yami, il se bat au contact et change d'Union au fil du combat.
     */
    NACHT("nacht_faust", RpgKingdom.CLOVER, "clover_magic_knights", 42, RpgRank.VICE_CAPTAIN, CombatStyle.FISTS,
            RpgRace.HUMAN, "blackclover:shadow", 140, 0, .005, 1, 28, 72000, true,
            List.of("minecraft:dark_forest", "minecraft:forest", "minecraft:birch_forest", "minecraft:taiga")),
    /*
     * Attaque de la capitale (docs/gameplay/ATTAQUE_CAPITALE.md) : mages humains de l'Oeil, jamais jouables, trois ou
     * quatre sorts simples chacun. Ils attendent un joueur qui a fini le donjon, du niveau 15 au niveau 18.
     */
    /** Catherine, sorciere de la foret : cendre maudite, et la jeunesse qu'elle vole a ses proies. */
    CATHERINE("catherine", RpgKingdom.CLOVER, "eye_of_the_midnight_sun", 27, RpgRank.SENIOR, CombatStyle.FISTS,
            RpgRace.HUMAN, "blackclover:ash", 70, 3, 0, 1, 15, 6000, true, Lands.CLOVER),
    /** Valtos, magie spatiale : il tire par des portes ouvertes autour de sa cible et s'y derobe. */
    VALTOS("valtos", RpgKingdom.CLOVER, "eye_of_the_midnight_sun", 28, RpgRank.SENIOR, CombatStyle.FISTS,
            RpgRace.HUMAN, "blackclover:space", 75, 3, 0, 1, 16, 6000, true, Lands.CLOVER),
    /** Sally, magie du gel : elle englue, piege et se mure dans sa gelee pour etudier son adversaire. */
    SALLY("sally", RpgKingdom.CLOVER, "eye_of_the_midnight_sun", 28, RpgRank.SENIOR, CombatStyle.FISTS,
            RpgRace.HUMAN, "blackclover:gel", 75, 3, 0, 1, 17, 6000, true, Lands.CLOVER),
    /**
     * Rades Spirito, nécromancien : il ne vient qu'avec ses morts, a la fin de l'attaque de la capitale
     * ({@link #eventOnly}), jamais par l'apparition naturelle.
     */
    RADES("rades_spirito", RpgKingdom.CLOVER, "eye_of_the_midnight_sun", 30, RpgRank.SENIOR, CombatStyle.FISTS,
            RpgRace.HUMAN, "blackclover:wraith", 90, 4, 0, 1, 18, 6000, true, Lands.CLOVER),
    /** Mort-vivant de la masse : sans magie ni grimoire, lent, vite abattu ; nombreux mais plafonnes. */
    UNDEAD("rades_undead", RpgKingdom.CLOVER, "eye_of_the_midnight_sun", 12, RpgRank.APPRENTICE, CombatStyle.FISTS,
            RpgRace.HUMAN, "", 3, 1, 0, 8, 12, 600, false, Lands.CLOVER),
    /** Mort numerote leve par Rades : un seul sort, celui de son corps ({@code magic.named.CorpseSpells}). */
    RADES_CORPSE("rades_corpse", RpgKingdom.CLOVER, "eye_of_the_midnight_sun", 20, RpgRank.INTERMEDIATE, CombatStyle.FISTS,
            RpgRace.HUMAN, "blackclover:corpse", 6, 0, 0, 4, 18, 600, false, Lands.CLOVER);

    /** Biomes du royaume de Clover, communs a tous ses chevaliers. */
    private static final class Lands {
        /** Alentours du donjon, a la frontiere de Diamond : large, pour que le chapitre ne se bloque nulle part. */
        static final List<String> DUNGEON = List.of("#forge:is_mountain", "#minecraft:is_hill", "#minecraft:is_badlands", "#minecraft:is_forest",
                "#minecraft:is_taiga", "#minecraft:is_savanna", "#minecraft:is_river", "#minecraft:is_beach", "minecraft:stony_shore",
                "minecraft:desert", "minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:snowy_plains", "minecraft:swamp");
        static final List<String> CLOVER = List.of("minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow",
                "minecraft:cherry_grove", "#minecraft:is_forest", "#minecraft:is_savanna", "#minecraft:is_river", "#minecraft:is_beach");
    }

    public enum Temperament { DIPLOMATIC, DEFENSIVE, HOSTILE }

    public enum CombatProfile {
        AGGRESSIVE(1.1, 2.1, 0.20, 1.18),
        DEFENSIVE(2.0, 4.0, 0.42, 0.98),
        BALANCED(1.5, 3.0, 0.28, 1.08),
        RANGED(5.0, 15.0, 0.28, 1.05),
        MELEE(1.3, 2.5, 0.18, 1.12);

        public final double near, far, retreatHealth, speed;

        CombatProfile(double near, double far, double retreatHealth, double speed) {
            this.near = near;
            this.far = far;
            this.retreatHealth = retreatHealth;
            this.speed = speed;
        }
    }

    private final String id;
    private final RpgKingdom defaultKingdom;
    private final String defaultFaction;
    private final int defaultLevel;
    private final RpgRank defaultRank;
    private final CombatStyle defaultStyle;
    private final RpgRace defaultRace;
    private final String defaultMagic;
    private final int defaultVanillaXp;
    private final int defaultLoot;
    private final double defaultChance;
    private final int defaultLimit;
    private final int minimumPlayerLevel;
    private final int defaultRespawn;
    private final boolean unique;
    private final List<String> defaultBiomes;

    private ForgeConfigSpec.IntValue level, vanillaXp, lootCount;
    private ForgeConfigSpec.ConfigValue<String> faction, magic, loot;
    private ForgeConfigSpec.ConfigValue<String> swordItem;
    private ForgeConfigSpec.ConfigValue<List<? extends String>> hostileFactions;
    private ForgeConfigSpec.EnumValue<RpgKingdom> kingdom;
    private ForgeConfigSpec.EnumValue<RpgRank> rank;
    private ForgeConfigSpec.EnumValue<CombatStyle> style;
    private ForgeConfigSpec.EnumValue<RpgRace> race;
    private ForgeConfigSpec.EnumValue<Temperament> behavior;
    private ForgeConfigSpec.EnumValue<CombatProfile> combatProfile;
    private ForgeConfigSpec.DoubleValue dashDistance;
    private ForgeConfigSpec.IntValue dashCooldown;
    private ForgeConfigSpec.BooleanValue counterOnEvade;
    private final Map<RpgStat, ForgeConfigSpec.DoubleValue> stats = new EnumMap<>(RpgStat.class);
    private ForgeConfigSpec.ConfigValue<List<? extends String>> spells;
    private ForgeConfigSpec.ConfigValue<List<? extends String>> tacticalSpells;
    private ForgeConfigSpec.ConfigValue<List<? extends String>> elements;
    private Spawn spawn;

    RpgNpcDefinition(String id, RpgKingdom kingdom, String faction, int level, RpgRank rank, CombatStyle style,
                     RpgRace race, String magic, int vanillaXp, int loot, double chance, int limit,
                     int minimumPlayerLevel, int respawn, boolean unique, List<String> biomes) {
        this.id = id;
        defaultKingdom = kingdom;
        defaultFaction = faction;
        defaultLevel = level;
        defaultRank = rank;
        defaultStyle = style;
        defaultRace = race;
        defaultMagic = magic;
        defaultVanillaXp = vanillaXp;
        defaultLoot = loot;
        defaultChance = chance;
        defaultLimit = limit;
        this.minimumPlayerLevel = minimumPlayerLevel;
        defaultRespawn = respawn;
        this.unique = unique;
        defaultBiomes = biomes;
    }

    public String id() { return id; }
    /** Retire du jeu pour l'instant : ni apparition, ni oeuf, ni /summon. L'identifiant reste lisible en sauvegarde. */
    public boolean retired() { return this == LICHT; }
    /** Mage sans nom : il apparait en groupe et tire son element au sort. Les personnages uniques restent seuls. */
    public boolean nameless() { return !unique && !retired(); }
    /** Amene seulement par un evenement d'histoire ({@code rpg.CapitalAttack}), jamais par l'apparition naturelle. */
    public boolean eventOnly() { return this == RADES || this == RADES_CORPSE; }
    /** Elements possibles de ce mage ; vide pour un personnage qui a sa propre magie. */
    public List<Element> elements() {
        return magic() != null ? List.of() : elements.get().stream().map(Element::fromId).filter(java.util.Objects::nonNull).toList();
    }
    public ResourceLocation character() { return ResourceLocation.fromNamespaceAndPath("blackclover", id); }
    public ResourceLocation magic() { return magic.get().isBlank() ? null : ResourceLocation.tryParse(magic.get()); }
    public int level() { return level.get(); }
    public String faction() { return faction.get(); }
    public boolean hostileToFaction(String other) { return hostileFactions.get().contains(other); }
    public ResourceLocation swordItem() { return ResourceLocation.tryParse(swordItem.get()); }
    public RpgKingdom kingdom() { return kingdom.get(); }
    public RpgRank rank() { return rank.get(); }
    public double combatMobility() { return 1 + rank().power() * RpgConfig.NPC_COMBAT_SPEED_PER_RANK.get(); }
    public CombatStyle style() { return style.get(); }
    public RpgRace race() { return race.get(); }
    public Temperament behavior() { return behavior.get(); }
    public CombatProfile combatProfile() { return combatProfile.get(); }
    public double dashDistance() { return dashDistance.get(); }
    public int dashCooldown() { return dashCooldown.get(); }
    /** Une esquive reussie ouvre une riposte sur l'attaquant, comme une parade parfaite. */
    public boolean counterOnEvade() { return counterOnEvade.get(); }
    public int vanillaXp() { return vanillaXp.get(); }
    public ResourceLocation loot() { return ResourceLocation.tryParse(loot.get()); }
    public int lootCount() { return lootCount.get(); }
    public List<? extends String> spells() { return spells.get(); }
    public List<? extends String> tacticalSpells() { return tacticalSpells.get(); }
    /**
     * Sorts fusionnes : une configuration ecrite avant la refonte cite encore l'ancien identifiant.
     * Il vaut son remplacant, sinon le PNJ perdrait la competence au prochain lancement.
     */
    private static final Map<String, String> MERGED_SPELLS = Map.of(
            "chrono_stasis_grigora", "accelerated_return");

    public boolean knowsSpell(String id) {
        if (spells().contains(id) || tacticalSpells().contains(id)) return true;
        String legacy = MERGED_SPELLS.get(id);
        return legacy != null && (spells().contains(legacy) || tacticalSpells().contains(legacy));
    }
    public Spawn spawn() { return spawn; }

    public double bonus(RpgStat stat) {
        return Mth.clamp(rank().bonus(stat) + personalBonus(stat), -stat.cap, RpgConfig.cap(stat));
    }

    /** Statistique et race du PNJ, sans le bonus de grade. */
    double personalBonus(RpgStat stat) {
        return race().bonus(stat) + stats.get(stat).get();
    }

    public record Spawn(ForgeConfigSpec.DoubleValue chance, ForgeConfigSpec.IntValue cap,
                        ForgeConfigSpec.IntValue minimumLevel, ForgeConfigSpec.IntValue respawnDelay,
                        ForgeConfigSpec.BooleanValue unique, ForgeConfigSpec.ConfigValue<List<? extends String>> biomes,
                        ForgeConfigSpec.ConfigValue<List<? extends String>> dimensions) {}

    private List<String> defaultElements() {
        List<Element> known = switch (this) {
            case BANDIT -> List.of(Element.FIRE, Element.EARTH);
            case CLOVER_KNIGHT -> List.of(Element.WATER, Element.WIND, Element.FIRE);
            case CLOVER_INTERMEDIATE, CLOVER_SENIOR -> List.of(Element.WATER, Element.WIND, Element.FIRE, Element.LIGHTNING);
            case SCOUT -> List.of(Element.ICE, Element.WATER);
            case CAPTAIN -> List.of(Element.ICE, Element.LIGHTNING);
            case GUARD -> List.of(Element.EARTH, Element.LIGHTNING);
            case ICE_DISCIPLE -> List.of(Element.ICE);
            case HOODED_MAGE -> List.of(Element.WIND, Element.EARTH, Element.LIGHTNING);
            case JULIUS, LICHT, PATRY, LUCIFERO, YAMI, NACHT, REVCHI, HEATH, LOTUS, MARS,
                 CATHERINE, VALTOS, SALLY, RADES, UNDEAD, RADES_CORPSE -> List.of();
        };
        return known.stream().map(Element::id).toList();
    }

    private double defaultStat(RpgStat stat) {
        return switch (this) {
            case CAPTAIN -> switch (stat) {
                case VITALITY -> 12;
                case STRENGTH -> .15;
                case RESISTANCE -> .06;
                default -> 0;
            };
            case SCOUT -> stat == RpgStat.AGILITY ? .04 : 0;
            // Empereur-Mage : sa reserve tenait 90 s de duel, apres quoi il ne lancait plus un sort.
            case JULIUS -> stat == RpgStat.MANA ? 150 : 0;
            case GUARD -> stat == RpgStat.RESISTANCE ? .04 : 0;
            // Le capitaine du Taureau noir frappe plus fort qu'un capitaine ordinaire.
            case YAMI -> stat == RpgStat.STRENGTH ? .1 : 0;
            // Nacht vit de ses sorts : sa reserve doit tenir quatre Unions et son ultime.
            case NACHT -> stat == RpgStat.MANA ? 100 : 0;
            // Premier adversaire du jeu : aux poings et sans esquive, un joueur niveau 1 bat un bandit, pas trois.
            case BANDIT -> switch (stat) {
                case STRENGTH -> -.55;
                case MAGIC -> -.4;
                default -> 0;
            };
            // Son danger vient du cristal, annonce : a pleine force, ses enchainements a l'epee tuaient en cinq secondes.
            case MARS -> stat == RpgStat.STRENGTH ? -.6 : 0;
            // Rades et ses morts numerotes : le danger vient des sorts et du nombre, pas des poings.
            case RADES, RADES_CORPSE -> stat == RpgStat.STRENGTH ? -.5 : 0;
            // Des corps sans volonte : ils tombent sous trois ou quatre coups et frappent mollement.
            case UNDEAD -> switch (stat) {
                case STRENGTH -> -.45;
                case AGILITY -> -.04;
                default -> 0;
            };
            // Souverain de l'Enfer : sa magie et ses poings depassent ceux de l'Empereur-Mage, et il encaisse mieux.
            case LUCIFERO -> switch (stat) {
                case MAGIC -> .39;
                case STRENGTH -> .3;
                case RESISTANCE -> .1;
                default -> 0;
            };
            default -> 0;
        };
    }

    static void define(ForgeConfigSpec.Builder builder) {
        builder.push("npcs");
        for (RpgNpcDefinition def : values()) {
            builder.push(def.id);
            def.level = builder.defineInRange("level", def.defaultLevel, 1, 50);
            def.kingdom = builder.defineEnum("kingdom", def.defaultKingdom);
            def.faction = builder.define("faction", def.defaultFaction, value -> value instanceof String id && ResourceIds.isSimple(id));
            def.hostileFactions = builder.defineListAllowEmpty(List.of("hostileFactions"),
                    () -> def == LICHT || def == PATRY || def == ICE_DISCIPLE || def == HOODED_MAGE || def == HEATH || def == LOTUS || def == MARS
                            || def == CATHERINE || def == VALTOS || def == SALLY || def == RADES || def == UNDEAD || def == RADES_CORPSE ? List.of(JULIUS.defaultFaction)
                            : def == LUCIFERO ? List.of("clover_magic_knights", "diamond_mages", "spade_patrol",
                            "road_bandits", "elf_apostles", "eye_of_the_midnight_sun") : List.of(),
                    value -> value instanceof String id && ResourceIds.isSimple(id));
            def.rank = builder.defineEnum("rank", def.defaultRank);
            def.race = builder.defineEnum("race", def.defaultRace);
            def.style = builder.defineEnum("style", def.defaultStyle);
            def.swordItem = builder.define("swordItem", switch (def) {
                        case LICHT -> "blackclover:licht_sword";
                        case PATRY -> "blackclover:light_sword";
                        case YAMI -> "blackclover:yami_katana";
                        default -> "minecraft:iron_sword";
                    },
                    value -> value instanceof String id && ResourceLocation.tryParse(id) != null);
            def.magic = builder.define("magic", def.defaultMagic, value -> value instanceof String id
                    && (id.isEmpty() || ResourceLocation.tryParse(id) != null));
            def.spells = builder.defineListAllowEmpty(List.of("spells"),
                    () -> switch (def) {
                        case JULIUS -> List.of("chrono_blast", "condensed_time", "chrono_burst", "chrono_cataclysm");
                        case LICHT -> List.of("dawn_crescent", "crown_of_blades");
                        case PATRY -> List.of("light_sword_of_judgment", "bright_judgment_whip", "heaven_splitting_flash",
                                "light_shaft_of_divine_punishment", "healing_ray_of_light", "arrows_of_judgment");
                        case LUCIFERO -> List.of("kings_finger", "gravity_crush", "singularity", "gravity_reversal",
                                "gravity_ring", "kings_fist", "devil_king_gravity");
                        case YAMI -> List.of("dark_cloaked_slash", "death_thrust", "ki_perception", "black_hole",
                                "black_moon", "dimension_slash");
                        case REVCHI -> List.of("chain_grab", "chain_sweep", "chain_snare");
                        case HEATH -> List.of("ice_fang", "ice_shield", "ice_burial");
                        case LOTUS -> List.of("smoke_bind", "smoke_cloud", "smoke_retreat");
                        case MARS -> List.of("crystal_spikes", "crystal_harpe", "crystal_armor", "phoenix_flame");
                        case CATHERINE -> List.of("cursed_ash", "ash_fall", "youth_drain");
                        case VALTOS -> List.of("gate_shot", "gate_barrage", "gate_step");
                        case SALLY -> List.of("sticky_salamander", "gel_pool", "gel_shell");
                        case RADES -> List.of("wraith_spectre", "dead_hands", "raise_the_dead");
                        // Chaque mort numerote n'en garde qu'un, selon son numero (UndeadEntity#knowsSpell).
                        case RADES_CORPSE -> List.of("corpse_barrier", "corpse_spark", "cursed_bullet");
                        case NACHT -> List.of("shadow_dive", "shadow_bind", "shadow_corridor", "dark_garden_invitation",
                                "dark_prison_hunting_ground", "unite_canis", "unite_equus", "unite_felis", "unite_gallus",
                                "monument_of_atonement", "unite_four_devils");
                        default -> List.of();
                    },
                    value -> value instanceof String id && ResourceIds.isSimple(id));
            def.tacticalSpells = builder.defineListAllowEmpty(List.of("tacticalSpells"),
                    () -> def == JULIUS ? List.of("chrono_stasis", "chrono_stasis_grigora", "time_acceleration",
                            "accelerated_aging", "time_reversal", "chrono_anastasis") : List.of(),
                    value -> value instanceof String id && ResourceIds.isSimple(id));
            def.elements = builder.comment("Elements possibles d'un mage sans nom, un par individu. Ignore si magic est rempli.")
                    .defineListAllowEmpty(List.of("elements"), def::defaultElements,
                            value -> value instanceof String id && Element.fromId(id) != null);
            def.behavior = builder.defineEnum("behavior",
                    def == BANDIT || def == REVCHI || def == LUCIFERO || def == UNDEAD || def == RADES_CORPSE ? Temperament.HOSTILE : Temperament.DIPLOMATIC);
            def.combatProfile = builder.defineEnum("combatProfile", switch (def) {
                case JULIUS -> CombatProfile.RANGED;
                case GUARD -> CombatProfile.DEFENSIVE;
                case SCOUT -> CombatProfile.MELEE;
                case CAPTAIN -> CombatProfile.AGGRESSIVE;
                case CLOVER_KNIGHT -> CombatProfile.BALANCED;
                case BANDIT -> CombatProfile.AGGRESSIVE;
                case LICHT, PATRY -> CombatProfile.MELEE;
                // Lucifero se bat surtout a la gravite, a distance, comme Julius au temps ; ses poings au contact.
                case LUCIFERO -> CombatProfile.RANGED;
                case YAMI, NACHT -> CombatProfile.MELEE;
                case CLOVER_INTERMEDIATE -> CombatProfile.BALANCED;
                case CLOVER_SENIOR -> CombatProfile.MELEE;
                // Les mages de l'Oeil restent a distance et laissent parler leur magie.
                case ICE_DISCIPLE, HOODED_MAGE, HEATH, LOTUS -> CombatProfile.RANGED;
                case REVCHI -> CombatProfile.BALANCED;
                // Il tient sa place, laisse venir, et recule pour se soigner.
                case MARS -> CombatProfile.DEFENSIVE;
                case CATHERINE, VALTOS, SALLY, RADES -> CombatProfile.RANGED;
                // Les morts marchent droit sur leur cible ; les numerotes gardent un peu de distance pour leur sort.
                case UNDEAD -> CombatProfile.AGGRESSIVE;
                case RADES_CORPSE -> CombatProfile.BALANCED;
            });
            def.dashDistance = builder.defineInRange("dashDistance",
                    def == LUCIFERO ? 10.0 : def == PATRY || def == JULIUS ? 8.0 : def == LICHT ? 6.4 : def == NACHT ? 6.0 : def == YAMI ? 5.6
                            : def == BANDIT || def == UNDEAD ? 1.9 : 3.2, 0, 10);
            def.dashCooldown = builder.defineInRange("dashCooldownTicks",
                    def == PATRY ? 22 : def == JULIUS ? 20 : def == LUCIFERO ? 14 : def == LICHT || def == NACHT ? 34 : def == YAMI ? 40
                            : def == BANDIT ? 96 : def == UNDEAD ? 140 : 60, 10, 400);
            def.counterOnEvade = builder.comment("Une esquive reussie (garde d'esquive) ouvre une riposte sur l'attaquant")
                    .define("counterOnEvade", def == JULIUS);
            def.vanillaXp = builder.defineInRange("vanillaXp", def.defaultVanillaXp, 0, 1000);
            def.loot = builder.define("lootItem", switch (def) {
                        case REVCHI -> "minecraft:chain";
                        case HEATH -> "minecraft:clock";
                        case LOTUS, MARS -> "minecraft:diamond";
                        case CATHERINE -> "minecraft:gunpowder";
                        case VALTOS -> "minecraft:ender_pearl";
                        case SALLY -> "minecraft:slime_ball";
                        case RADES -> "minecraft:soul_lantern";
                        case UNDEAD, RADES_CORPSE -> "minecraft:rotten_flesh";
                        default -> "minecraft:emerald";
                    }, value -> value instanceof String id && ResourceLocation.tryParse(id) != null);
            def.lootCount = builder.defineInRange("lootCount", def.defaultLoot, 0, 64);
            builder.push("stats");
            for (RpgStat stat : RpgStat.values()) {
                def.stats.put(stat, builder.defineInRange(stat.id(), def.defaultStat(stat), -stat.cap, stat.cap));
            }
            builder.pop();
            def.spawn = new Spawn(builder.defineInRange("chancePerCheck", def.defaultChance, 0, 1),
                    builder.defineInRange("worldCap", def.defaultLimit, 0, 100),
                    builder.defineInRange("minNearbyPlayerLevel", def.minimumPlayerLevel, 1, 50),
                    builder.defineInRange("respawnTicks", def.defaultRespawn, 0, 2_000_000),
                    builder.define("uniqueAcrossDimensions", def.unique),
                    builder.defineListAllowEmpty(List.of("biomes"), () -> def.defaultBiomes,
                            value -> value instanceof String id && ResourceLocation.tryParse(id.startsWith("#") ? id.substring(1) : id) != null),
                    builder.defineListAllowEmpty(List.of("dimensions"), () -> List.of("minecraft:overworld"),
                            value -> value instanceof String id && ResourceLocation.tryParse(id) != null));
            builder.pop();
        }
        builder.pop();
    }
}
