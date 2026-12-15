package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.RpgCharacters;
import com.blackclover.mod.rpg.RpgConfig;
import com.blackclover.mod.rpg.RpgDiplomacy;
import com.blackclover.mod.rpg.RpgIdentity;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.rpg.RpgRace;
import com.blackclover.mod.rpg.RpgStat;
import com.blackclover.mod.rpg.StoryCamp;
import com.blackclover.mod.rpg.StoryChapter;
import com.blackclover.mod.rpg.StoryFame;
import com.blackclover.mod.rpg.StoryLine;
import com.blackclover.mod.rpg.StoryQuest;
import com.blackclover.mod.rpg.StoryUnlock;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Ligne d'histoire, renommee, hostilites et retrait de Licht (docs/gameplay/PROGRESSION.md). */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class StoryTests {
    private StoryTests() {}

    /** Donnees coherentes : poids a 1000 par camp, chapitres ouverts d'abord, cibles existantes, progres presents. */
    @GameTest(template = "platform", batch = "story_data", timeoutTicks = 20)
    public static void storyLineDataIsConsistent(GameTestHelper h) {
        Set<String> factions = new HashSet<>();
        Set<String> npcs = new HashSet<>();
        for (RpgNpcDefinition npc : RpgNpcDefinition.values()) {
            if (npc.retired()) continue;
            factions.add(npc.faction());
            npcs.add(npc.id());
        }
        for (StoryCamp camp : StoryCamp.values()) {
            int weight = 0;
            boolean closed = false;
            for (StoryChapter chapter : StoryChapter.of(camp)) {
                weight += chapter.weight();
                h.assertTrue(!(closed && chapter.open()), chapter + " is open behind a closed chapter");
                closed |= !chapter.open();
                h.assertTrue(!chapter.open() || !chapter.quests().isEmpty(), chapter + " is open without quests");
            }
            h.assertTrue(weight == StoryChapter.TOTAL_WEIGHT, camp + " weighs " + weight);
        }
        for (StoryQuest quest : StoryQuest.values()) {
            var goal = quest.objective();
            h.assertTrue(switch (goal.kind()) {
                case FACTION -> factions.contains(goal.key());
                case NPC -> npcs.contains(goal.key());
                default -> true;
            }, quest + " targets an unknown opponent: " + goal.key());
            h.assertTrue(h.getLevel().getServer().getAdvancements().getAdvancement(quest.advancementId()) != null,
                    "Missing advancement " + quest.advancementId());
        }
        h.succeed();
    }

    /** Le choix de creation decide du camp, donc des premiers ennemis. */
    @GameTest(template = "platform", batch = "story_camps", timeoutTicks = 20)
    public static void creationChoosesTheStoryAndItsEnemies(GameTestHelper h) {
        ServerPlayer knight = player(h, RpgCharacters.JULIUS, RpgRace.HUMAN, RpgKingdom.CLOVER);
        ServerPlayer devil = player(h, RpgCharacters.JULIUS, RpgRace.DEVIL, RpgKingdom.CLOVER);
        ServerPlayer elf = player(h, RpgCharacters.PATRY, RpgRace.ELF, RpgKingdom.CLOVER);
        h.assertTrue(StoryCamp.of(data(knight).rpg()) == StoryCamp.KNIGHTS && StoryCamp.of(data(devil).rpg()) == StoryCamp.ABYSS,
                "Race and kingdom choose the camp");
        h.assertTrue(StoryLine.current(data(knight).rpg()) == StoryChapter.ENTRANCE_EXAM
                && StoryLine.current(data(devil).rpg()) == StoryChapter.PACT, "Each camp starts with its own chapter");
        RpgNpcEntity clover = h.spawnWithNoFreeWill(ModEntities.CLOVER_KNIGHT.get(), new BlockPos(2, 2, 2));
        RpgNpcEntity bandit = h.spawnWithNoFreeWill(ModEntities.BANDIT.get(), new BlockPos(6, 2, 2));
        RpgNpcEntity patry = h.spawnWithNoFreeWill(ModEntities.PATRY.get(), new BlockPos(2, 2, 6));
        RpgNpcEntity lucifero = h.spawnWithNoFreeWill(ModEntities.LUCIFERO.get(), new BlockPos(6, 2, 6));
        h.assertTrue(between(clover, knight) == RpgKingdom.Relation.ALLIED && between(clover, devil) == RpgKingdom.Relation.HOSTILE,
                "The pact turns the Clover knights against the devil's host");
        h.assertTrue(between(bandit, knight) == RpgKingdom.Relation.HOSTILE, "The exam hunts bandits");
        h.assertTrue(between(patry, knight) == RpgKingdom.Relation.HOSTILE && between(patry, elf) == RpgKingdom.Relation.NEUTRAL
                && between(patry, devil) == RpgKingdom.Relation.HOSTILE, "The elves start hostile, except to an elf");
        h.assertTrue(between(lucifero, knight) == RpgKingdom.Relation.HOSTILE && between(lucifero, devil) == RpgKingdom.Relation.NEUTRAL,
                "Devils spare their own");
        for (RpgNpcEntity npc : new RpgNpcEntity[]{clover, bandit, patry, lucifero}) npc.discard();
        h.succeed();
    }

    /** Vaincre les bons adversaires avance le chapitre, la renommee et les statistiques ; tout survit a la sauvegarde. */
    @GameTest(template = "platform", batch = "story_progress", timeoutTicks = 20)
    public static void victoriesAdvanceTheChapterFameAndStats(GameTestHelper h) {
        ServerPlayer player = player(h, RpgCharacters.JULIUS, RpgRace.HUMAN, RpgKingdom.CLOVER);
        ManaData data = data(player);
        double before = data.rpg().bonus(RpgStat.MAGIC);
        int clover = data.rpg().reputation(RpgKingdom.CLOVER);
        for (int i = 0; i < 2; i++) defeat(h, player, ModEntities.BANDIT.get());
        h.assertTrue(data.rpg().factionVictories("road_bandits") == 2 && data.rpg().fame() > 0, "Counters and fame move");
        h.assertTrue(!data.rpg().rewarded(StoryQuest.EXAM_BANDITS.rewardId()), "Two bandits are not enough");
        h.assertTrue(data.rpg().reputation(RpgKingdom.SPADE) == 0 && data.rpg().reputation(RpgKingdom.CLOVER) >= clover,
                "A quest target costs no reputation");
        defeat(h, player, ModEntities.BANDIT.get());
        h.assertTrue(data.rpg().rewarded(StoryQuest.EXAM_BANDITS.rewardId())
                && !data.rpg().rewarded(StoryQuest.MISSION_BANDITS.rewardId()), "Only the current chapter pays");
        double expected = StoryQuest.EXAM_BANDITS.share() * RpgConfig.storyBonus(RpgStat.MAGIC);
        h.assertTrue(data.rpg().bonus(RpgStat.MAGIC) >= before + expected - 1e-9, "A quest raises stats: " + data.rpg().bonus(RpgStat.MAGIC));

        ManaData reloaded = new ManaData();
        reloaded.load(data.save());
        h.assertTrue(reloaded.rpg().fame() == data.rpg().fame() && reloaded.rpg().factionVictories("road_bandits") == 3
                && reloaded.rpg().npcVictories("road_bandit") == 3
                && Math.abs(reloaded.rpg().bonus(RpgStat.MAGIC) - data.rpg().bonus(RpgStat.MAGIC)) < 1e-9, "Story state survives a save");
        h.succeed();
    }

    /** Les chapitres ouverts s'enchainent, ouvrent leurs capacites, puis s'arretent au premier chapitre ferme. */
    @GameTest(template = "platform", batch = "story_chapters", timeoutTicks = 20)
    public static void chaptersUnlockAbilitiesAndStopAtTheClosedOne(GameTestHelper h) {
        for (RpgRace race : new RpgRace[]{RpgRace.HUMAN, RpgRace.DEVIL}) {
            ServerPlayer player = player(h, RpgCharacters.JULIUS, race, RpgKingdom.CLOVER);
            ManaData data = data(player);
            h.assertTrue(!StoryLine.unlocked(data.rpg(), StoryUnlock.MANA_SKIN), "Nothing is unlocked at first");
            int steps = 0;
            while (StoryLine.completeCurrent(player, data)) h.assertTrue(++steps < 50, "Story never ends");
            StoryChapter reached = StoryLine.current(data.rpg());
            long open = StoryChapter.of(StoryCamp.of(data.rpg())).stream().filter(StoryChapter::open).count();
            h.assertTrue(steps == open && reached != null && !reached.open(), "Stops at the closed chapter: " + reached);
            h.assertTrue(StoryLine.unlocked(data.rpg(), StoryUnlock.MANA_SKIN) && !StoryLine.unlocked(data.rpg(), StoryUnlock.MANA_ZONE),
                    "Mana Skin is reachable today, Mana Zone waits for the elves");
        }
        h.succeed();
    }

    /** Un exploit de faction appelle ses mages sans nom, jamais Julius ou Yami ; un exploit a leur nom, si. */
    @GameTest(template = "platform", batch = "story_targets", timeoutTicks = 20)
    public static void beginnersAreNotHuntedByTheWizardKing(GameTestHelper h) {
        ServerPlayer player = player(h, RpgCharacters.JULIUS, RpgRace.DEVIL, RpgKingdom.CLOVER);
        ManaData data = data(player);
        var rpg = data.rpg();
        h.assertTrue(StoryLine.hunted(rpg, RpgNpcDefinition.CLOVER_KNIGHT)
                && StoryLine.spawnChance(rpg, RpgNpcDefinition.CLOVER_KNIGHT) > RpgNpcDefinition.CLOVER_KNIGHT.spawn().chance().get(),
                "The pact brings ordinary knights");
        for (RpgNpcDefinition hero : new RpgNpcDefinition[]{RpgNpcDefinition.JULIUS, RpgNpcDefinition.YAMI,
                RpgNpcDefinition.NACHT}) {
            h.assertTrue(!StoryLine.hunted(rpg, hero) && StoryLine.spawnChance(rpg, hero) <= hero.spawn().chance().get(),
                    hero + " must not come for a beginner");
        }
        while (StoryLine.current(rpg) != StoryChapter.BLACK_BULL) StoryLine.completeCurrent(player, data);
        h.assertTrue(StoryLine.hunted(rpg, RpgNpcDefinition.YAMI) && !StoryLine.hunted(rpg, RpgNpcDefinition.JULIUS)
                && StoryLine.spawnChance(rpg, RpgNpcDefinition.YAMI) >= RpgConfig.QUEST_SPAWN_MINIMUM.get(),
                "Yami comes once his chapter opens");
        h.succeed();
    }

    /** La renommee monte avec la puissance de l'adversaire, et chasser des faibles ne paie presque plus. */
    @GameTest(template = "platform", batch = "story_fame", timeoutTicks = 20)
    public static void fameRewardsWorthyOpponents(GameTestHelper h) {
        h.assertTrue(StoryFame.earned(1, 0) < StoryFame.earned(4, 4) && StoryFame.earned(4, 4) < StoryFame.earned(9, 8),
                "Stronger opponents bring more fame");
        h.assertTrue(StoryFame.earned(1, 8) * 3 <= StoryFame.earned(1, 1) && StoryFame.earned(0, 9) >= 1, "Weak prey pays little");
        h.assertTrue(StoryFame.tier(0) == 0 && StoryFame.tier(39) == 0 && StoryFame.tier(40) == 1
                && StoryFame.tier(StoryFame.MAX) == 6 && StoryFame.next(StoryFame.MAX) == 0, "Titles follow their thresholds");
        h.succeed();
    }

    /** Licht est retire : plus invocable, mais son identifiant se lit encore. */
    @GameTest(template = "platform", batch = "story_licht", timeoutTicks = 20)
    public static void lichtIsRetired(GameTestHelper h) {
        h.assertTrue(RpgNpcDefinition.LICHT.retired() && !ModEntities.LICHT.get().canSummon()
                && ModEntities.PATRY.get().canSummon(), "Licht cannot be summoned, Patry can");
        h.assertTrue(RpgCharacters.all().stream().noneMatch(entry -> entry.id().getPath().contains("licht")), "Licht is not playable");
        h.succeed();
    }

    private static RpgKingdom.Relation between(RpgNpcEntity npc, ServerPlayer player) { return RpgDiplomacy.between(npc, player); }

    private static void defeat(GameTestHelper h, ServerPlayer player, EntityType<RpgNpcEntity> type) {
        RpgNpcEntity npc = h.spawnWithNoFreeWill(type, new BlockPos(4, 2, 4));
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(npc, player.damageSources().playerAttack(player)));
        npc.discard();
    }

    private static ManaData data(ServerPlayer player) { return ManaCapability.get(player).orElseThrow(); }

    private static ServerPlayer player(GameTestHelper h, RpgCharacters.Character character, RpgRace race, RpgKingdom kingdom) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "story_test"));
        h.assertTrue(RpgIdentity.create(player, data(player), character.id(), race, kingdom, CombatStyle.FISTS), "Create " + race);
        RpgProgression.refresh(player, data(player));
        return player;
    }
}
