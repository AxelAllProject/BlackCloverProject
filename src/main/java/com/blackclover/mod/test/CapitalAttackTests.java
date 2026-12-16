package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.NamedMageEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.UndeadEntity;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.named.AshSpells;
import com.blackclover.mod.magic.named.CorpseSpells;
import com.blackclover.mod.magic.named.GelSpells;
import com.blackclover.mod.magic.named.NamedMagic;
import com.blackclover.mod.magic.named.SpaceSpells;
import com.blackclover.mod.magic.named.WraithSpells;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.CapitalAttack;
import com.blackclover.mod.rpg.RpgDiplomacy;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.StoryChapter;
import com.blackclover.mod.rpg.StoryLine;
import com.blackclover.mod.rpg.StoryQuest;
import com.blackclover.mod.rpg.StoryUnlock;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

import static com.blackclover.mod.test.NamedBossTests.blow;
import static com.blackclover.mod.test.NamedBossTests.boss;
import static com.blackclover.mod.test.NamedBossTests.cast;
import static com.blackclover.mod.test.NamedBossTests.create;
import static com.blackclover.mod.test.NamedBossTests.data;
import static com.blackclover.mod.test.NamedBossTests.finish;
import static com.blackclover.mod.test.NamedBossTests.foe;
import static com.blackclover.mod.test.NamedBossTests.hurt;
import static com.blackclover.mod.test.NamedBossTests.player;

/** Lot D, l'attaque de la capitale : sorts, morts-vivants, exploits, evenement, vieilles sauvegardes et duels (docs/gameplay/ATTAQUE_CAPITALE.md). */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class CapitalAttackTests {
    private CapitalAttackTests() {}

    /** Les mages nommes du chapitre et l'exploit qui les demande. */
    private static final Map<RpgNpcDefinition, StoryQuest> BOSSES = Map.of(
            RpgNpcDefinition.CATHERINE, StoryQuest.CAPITAL_CATHERINE,
            RpgNpcDefinition.VALTOS, StoryQuest.CAPITAL_VALTOS,
            RpgNpcDefinition.SALLY, StoryQuest.CAPITAL_SALLY,
            RpgNpcDefinition.RADES, StoryQuest.CAPITAL_RADES);

    // ---------------------------------------------------------------- donnees

    @GameTest(template = "platform", batch = "capital_data", timeoutTicks = 20)
    public static void capitalBossesStaySimpleAndUnplayable(GameTestHelper h) {
        for (RpgNpcDefinition boss : BOSSES.keySet()) NamedBossTests.assertSimple(h, boss);
        h.succeed();
    }

    /** La masse n'a ni magie ni grimoire ; chaque mort numerote ne garde qu'un sort, et le n° 3 aucun. */
    @GameTest(template = "platform", batch = "capital_data", timeoutTicks = 20)
    public static void theDeadStayCheap(GameTestHelper h) {
        UndeadEntity undead = (UndeadEntity) create(h, RpgNpcDefinition.UNDEAD);
        h.assertTrue(undead.magic() == null && undead.element() == null && !undead.knowsMagic(), "The mass has no magic");
        h.assertTrue(!RpgNpcDefinition.UNDEAD.spawn().unique().get() && RpgNpcDefinition.UNDEAD.nameless()
                && !RpgNpcDefinition.UNDEAD.eventOnly(), "The undead are nameless and may wander in chapter 4");
        UndeadEntity corpse = (UndeadEntity) create(h, RpgNpcDefinition.RADES_CORPSE);
        MagicAttribute magic = corpse.magic();
        h.assertTrue(magic instanceof NamedMagic && !magic.offeredToPlayers(), "A corpse's magic is not for players");
        for (int number : new int[]{0, 1, 2, 3, 4}) {
            corpse.setNumber(number);
            long known = magic.spells().stream().filter(spell -> corpse.knowsSpell(spell.id())).count();
            h.assertTrue(known == (CorpseSpells.spellOf(number) == null ? 0 : 1), "Corpse " + number + " knows " + known);
        }
        h.assertTrue(RpgNpcDefinition.RADES.eventOnly() && RpgNpcDefinition.RADES_CORPSE.eventOnly(), "Rades and his corpses come with the attack only");
        BlackClover.LOGGER.info("Capital attack health: undead {}, numbered corpse {}", undead.getMaxHealth(), corpse.getMaxHealth());
        undead.discard();
        corpse.discard();
        h.succeed();
    }

    /** Le chapitre 4 est ouvert, avec ses cinq exploits ; le suivant attend encore ses personnages. */
    @GameTest(template = "platform", batch = "capital_data", timeoutTicks = 20)
    public static void chapterFourIsOpen(GameTestHelper h) {
        h.assertTrue(StoryChapter.CAPITAL_ATTACK.open() && StoryChapter.CAPITAL_ATTACK.quests().size() == 5, "Chapter 4 is playable");
        h.assertTrue(!StoryChapter.MIDNIGHT_SUN.open(), "Chapter 5 is not started");
        h.succeed();
    }

    // ---------------------------------------------------------------- Rades

    /** Le spectre suit la cible qui s'ecarte, blesse peu et ralentit. */
    @GameTest(template = "platform", batch = "capital_rades", timeoutTicks = 120)
    public static void wraithFollowsAndChills(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity rades = boss(h, ModEntities.RADES.get(), 4, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 3, 7);
        StringBuilder path = new StringBuilder();
        h.runAtTickTime(2, () -> cast(h, rades, target, WraithSpells.SPECTRE));
        // Un pas de cote pendant que le spectre part : il le suit.
        h.runAtTickTime(15, () -> target.setPos(h.absoluteVec(new Vec3(4.6, 2, 7.5))));
        h.onEachTick(() -> h.getLevel().getEntitiesOfClass(NamedBoltEntity.class, rades.getBoundingBox().inflate(12)).forEach(bolt ->
                path.append(bolt.tickCount).append(':').append(h.relativeVec(bolt.position()).toString().replaceAll("(\\.\\d)\\d+", "$1")).append(' ')));
        h.runAtTickTime(36, () -> {
            h.assertTrue(hurt(target) > .5 && hurt(target) < 12, "The spectre caught up: " + hurt(target) + " target " + h.relativeVec(target.position()) + " path " + path);
            h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Chilled");
            finish(h, rades, target);
        });
    }

    /** Les mains sont annoncees, puis tiennent la cible sur place ; qui sort a temps n'a rien. */
    @GameTest(template = "platform", batch = "capital_rades", timeoutTicks = 80)
    public static void deadHandsHoldWhoStays(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity rades = boss(h, ModEntities.RADES.get(), 1, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 6, 6);
        int delay = NamedFieldEntity.Kind.DEAD_HANDS.delay();
        h.runAtTickTime(2, () -> cast(h, rades, target, WraithSpells.HANDS));
        h.runAtTickTime(delay - 1, () -> h.assertTrue(hurt(target) == 0, "Announced first"));
        h.runAtTickTime(delay + 5, () -> {
            h.assertTrue(hurt(target) > .5 && hurt(target) < 12, "Gripped: " + hurt(target));
            var slow = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() >= 9, "Held in place");
            finish(h, rades, target);
        });
    }

    /** Rades leve ses morts un par un, deux au plus ; ils s'effondrent quand il tombe. */
    @GameTest(template = "platform", batch = "capital_rades", timeoutTicks = 100)
    public static void radesRaisesTwoCorpsesAtMost(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity rades = boss(h, ModEntities.RADES.get(), 4, 3);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 7);
        Spell raise = rades.magic().spells().stream().filter(spell -> spell.id().equals(WraithSpells.RAISE)).findFirst().orElseThrow();
        h.assertTrue(raise.npcUse().role() == Spell.NpcRole.HEAL && raise.npcAssists(rades), "The shared AI raises while he has fewer than two");
        h.runAtTickTime(2, () -> {
            cast(h, rades, target, WraithSpells.RAISE);
            h.assertTrue(UndeadEntity.raise(rades, target) != null, "A second one");
            h.assertTrue(UndeadEntity.raise(rades, target) == null && !raise.npcAssists(rades), "Never a third");
            List<UndeadEntity> raised = UndeadEntity.raised(rades);
            h.assertTrue(raised.size() == 2 && raised.stream().allMatch(corpse -> corpse.number() > 0 && corpse.summoner() == rades),
                    "Two numbered corpses: " + raised.stream().map(UndeadEntity::number).toList());
            h.assertTrue(raised.stream().map(UndeadEntity::number).distinct().count() == 2, "Different numbers");
            rades.kill();
        });
        h.runAtTickTime(40, () -> {
            h.assertTrue(UndeadEntity.raised(rades).isEmpty(), "His dead fall with him");
            finish(h, target);
        });
    }

    /** Carl protege Rades ; Alfred et Jimmy tirent, chacun le sien. */
    @GameTest(template = "platform", batch = "capital_rades", timeoutTicks = 100)
    public static void numberedCorpsesUseTheirOwnSpell(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity rades = boss(h, ModEntities.RADES.get(), 2, 2);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 7);
        h.runAtTickTime(2, () -> {
            UndeadEntity carl = UndeadEntity.raise(rades, target), alfred = UndeadEntity.raise(rades, target);
            h.assertTrue(carl != null && carl.number() == 1 && alfred != null && alfred.number() == 2, "Carl first, then Alfred");
            // Sans volonte pour la mesure : leurs poings ne comptent pas dans les degats du sort.
            carl.setNoAi(true);
            alfred.setNoAi(true);
            rades.setTarget(target);
            h.assertTrue(!SpellCaster.castNpc(carl, target, CorpseSpells.SPARK), "Carl does not spark");
            h.assertTrue(SpellCaster.castNpc(carl, target, CorpseSpells.BARRIER) && rades.ward() == NamedMageEntity.Ward.BARRIER, "Carl guards his master");
            float guarded = blow(rades, target, 10);
            h.assertTrue(guarded < 7, "The barrier softens: " + guarded);
            h.assertTrue(SpellCaster.castNpc(alfred, target, CorpseSpells.SPARK), "Alfred sparks");
        });
        h.runAtTickTime(50, () -> {
            h.assertTrue(hurt(target) > .3 && hurt(target) < 8, "A spark is small: " + hurt(target));
            finish(h, rades, target);
        });
    }

    // ---------------------------------------------------------------- Valtos

    /** Le tir sort d'une porte ouverte a cote de la cible, pas de la main de Valtos. */
    @GameTest(template = "platform", batch = "capital_valtos", timeoutTicks = 80)
    public static void gateShotComesFromTheSide(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity valtos = boss(h, ModEntities.VALTOS.get(), 4, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 6);
        h.runAtTickTime(2, () -> {
            cast(h, valtos, target, SpaceSpells.SHOT);
            List<NamedBoltEntity> shards = h.getLevel().getEntitiesOfClass(NamedBoltEntity.class, target.getBoundingBox().inflate(6),
                    bolt -> bolt.kind() == NamedBoltEntity.Kind.SPACE_SHARD);
            h.assertTrue(shards.size() == 1 && shards.get(0).distanceTo(target) > 2.5 && shards.get(0).distanceTo(valtos) > 3,
                    "The shard waits beside the target: " + shards.stream().map(b -> b.distanceTo(target)).toList());
        });
        h.runAtTickTime(40, () -> {
            h.assertTrue(hurt(target) > .5 && hurt(target) < 12, "Shot from the gate: " + hurt(target));
            finish(h, valtos, target);
        });
    }

    /** Les cinq portes frappent au centre : qui reste est touche, qui est loin n'a rien. */
    @GameTest(template = "platform", batch = "capital_valtos", timeoutTicks = 80)
    public static void fiveGatesStrikeTheCentre(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity valtos = boss(h, ModEntities.VALTOS.get(), 1, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 5, 6), far = foe(h, ModEntities.CLOVER_SENIOR.get(), 1, 7);
        int delay = NamedFieldEntity.Kind.SPACE_BARRAGE.delay();
        h.runAtTickTime(2, () -> cast(h, valtos, target, SpaceSpells.BARRAGE));
        h.runAtTickTime(delay - 1, () -> h.assertTrue(hurt(target) == 0, "Announced first"));
        h.runAtTickTime(delay + 5, () -> {
            h.assertTrue(hurt(target) > 1 && hurt(target) < 16, "Struck from five sides: " + hurt(target));
            h.assertTrue(hurt(far) == 0, "Outside the ring, nothing");
            finish(h, valtos, target, far);
        });
    }

    /** Serre de pres, il passe une porte et reparait plus loin, sur un sol libre. */
    @GameTest(template = "platform", batch = "capital_valtos", timeoutTicks = 40)
    public static void gateStepTakesHimAway(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity valtos = boss(h, ModEntities.VALTOS.get(), 4, 6);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 7);
        Vec3 before = valtos.position();
        h.runAtTickTime(2, () -> cast(h, valtos, target, SpaceSpells.STEP));
        h.runAtTickTime(6, () -> {
            h.assertTrue(valtos.position().distanceTo(before) >= 4.5 && valtos.distanceTo(target) > 3.5, "Gone to " + valtos.distanceTo(target));
            h.assertTrue(h.getLevel().noCollision(valtos) && h.relativeVec(valtos.position()).z > 0, "On free ground, inside the arena");
            finish(h, valtos, target);
        });
    }

    // ---------------------------------------------------------------- Sally

    /** La salamandre englue : la cible ralentit nettement, pas longtemps. */
    @GameTest(template = "platform", batch = "capital_sally", timeoutTicks = 120)
    public static void salamanderSticks(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity sally = boss(h, ModEntities.SALLY.get(), 4, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 7);
        h.runAtTickTime(2, () -> cast(h, sally, target, GelSpells.SALAMANDER));
        h.runAtTickTime(45, () -> {
            h.assertTrue(hurt(target) > .5 && hurt(target) < 10, "Hit: " + hurt(target));
            var slow = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() >= 2, "Stuck");
        });
        h.runAtTickTime(50 + GelSpells.STICK_TICKS, () -> {
            h.assertTrue(!target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Not for long");
            finish(h, sally, target);
        });
    }

    /** La flaque prend les pieds au coup, puis reste gluante sans plus blesser. */
    @GameTest(template = "platform", batch = "capital_sally", timeoutTicks = 100)
    public static void gelPoolTrapsThenLingers(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity sally = boss(h, ModEntities.SALLY.get(), 1, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 6, 6);
        int delay = NamedFieldEntity.Kind.GEL_POOL.delay();
        float[] once = {0};
        h.runAtTickTime(2, () -> cast(h, sally, target, GelSpells.POOL));
        h.runAtTickTime(delay - 1, () -> h.assertTrue(hurt(target) == 0, "Announced first"));
        h.runAtTickTime(delay + 4, () -> {
            once[0] = hurt(target);
            var slow = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(once[0] > .5 && once[0] < 12 && slow != null && slow.getAmplifier() >= 9, "Trapped: " + once[0]);
        });
        h.runAtTickTime(delay + 40, () -> {
            h.assertTrue(hurt(target) <= once[0] + .01 && target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Still sticky, no more damage");
            finish(h, sally, target);
        });
    }

    /** La coque amortit les coups de tous les cotes, puis cede. */
    @GameTest(template = "platform", batch = "capital_sally", timeoutTicks = 40)
    public static void gelShellSoftensThenBreaks(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity sally = boss(h, ModEntities.SALLY.get(), 4, 4);
        RpgNpcEntity front = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 6), behind = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 2);
        h.runAtTickTime(2, () -> {
            float bare = blow(sally, front, 10);
            cast(h, sally, front, GelSpells.SHELL);
            float facing = blow(sally, front, 10), back = blow(sally, behind, 10);
            h.assertTrue(sally.ward() == NamedMageEntity.Ward.GEL && facing < bare * .7 && Math.abs(facing - back) < .1, bare + " bare, " + facing + " / " + back);
            for (int i = 0; i < 6; i++) blow(sally, front, 10);
            h.assertTrue(sally.ward() == NamedMageEntity.Ward.NONE, "Insisting breaks it");
            finish(h, sally, front, behind);
        });
    }

    // ---------------------------------------------------------------- Catherine

    /** La cendre maudite affaiblit et ronge le mana. */
    @GameTest(template = "platform", batch = "capital_catherine", timeoutTicks = 80)
    public static void cursedAshWeakensAndSaps(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity catherine = boss(h, ModEntities.CATHERINE.get(), 4, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 7);
        float mana = target.mana();
        h.runAtTickTime(2, () -> cast(h, catherine, target, AshSpells.CURSE));
        h.runAtTickTime(40, () -> {
            h.assertTrue(hurt(target) > .5 && hurt(target) < 12 && target.hasEffect(MobEffects.WEAKNESS), "Cursed: " + hurt(target));
            h.assertTrue(target.mana() < mana - AshSpells.CURSE_MANA * .5f, "Mana eaten: " + mana + " -> " + target.mana());
            finish(h, catherine, target);
        });
    }

    /** La pluie de cendres est annoncee, frappe une fois et aveugle un instant. */
    @GameTest(template = "platform", batch = "capital_catherine", timeoutTicks = 80)
    public static void ashFallBlinds(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity catherine = boss(h, ModEntities.CATHERINE.get(), 1, 1);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 6, 6);
        int delay = NamedFieldEntity.Kind.ASH_FALL.delay();
        h.runAtTickTime(2, () -> cast(h, catherine, target, AshSpells.FALL));
        h.runAtTickTime(delay - 1, () -> h.assertTrue(hurt(target) == 0, "Announced first"));
        h.runAtTickTime(delay + 4, () -> h.assertTrue(hurt(target) > 1 && hurt(target) < 16 && target.hasEffect(MobEffects.BLINDNESS), "Caught: " + hurt(target)));
        h.runAtTickTime(delay + 8 + AshSpells.BLIND_TICKS, () -> {
            h.assertTrue(!target.hasEffect(MobEffects.BLINDNESS), "The view comes back");
            finish(h, catherine, target);
        });
    }

    /** Le vol de jeunesse la soigne si on la laisse faire ; un seul coup le rompt. */
    @GameTest(template = "platform", batch = "capital_catherine", timeoutTicks = 140)
    public static void youthDrainIsBrokenByOneBlow(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        NamedMageEntity catherine = boss(h, ModEntities.CATHERINE.get(), 4, 3);
        RpgNpcEntity target = foe(h, ModEntities.CLOVER_SENIOR.get(), 4, 7);
        int delay = NamedFieldEntity.Kind.YOUTH_DRAIN.delay();
        float low = catherine.getMaxHealth() * .4f;
        catherine.setHealth(low);
        h.runAtTickTime(2, () -> cast(h, catherine, target, AshSpells.DRAIN));
        h.runAtTickTime(delay - 2, () -> h.assertTrue(catherine.getHealth() < low + 3, "Nothing before the end"));
        h.runAtTickTime(delay + 6, () -> {
            float gained = (catherine.getHealth() - low) / catherine.getMaxHealth();
            h.assertTrue(gained > .1 && gained < .2, "Healed: " + gained);
            h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && target.hasEffect(MobEffects.WEAKNESS), "Her prey is drained");
            catherine.setHealth(low);
            h.assertTrue(NamedFieldEntity.drain(catherine, target), "Again");
        });
        h.runAtTickTime(delay + 16, () -> h.assertTrue(blow(catherine, target, 4) > 0, "Struck"));
        h.runAtTickTime(delay * 2 + 14, () -> {
            h.assertTrue(catherine.getHealth() < low + 3, "Broken, nothing gained");
            finish(h, catherine, target);
        });
    }

    // ---------------------------------------------------------------- histoire

    /** Chaque mage vient pour son exploit, a son niveau ; Rades seul ne vient jamais de lui-meme. */
    @GameTest(template = "platform", batch = "capital_story", timeoutTicks = 20)
    public static void eachCapitalBossAnswersChapterFour(GameTestHelper h) {
        for (var entry : BOSSES.entrySet()) {
            RpgNpcDefinition boss = entry.getKey();
            StoryQuest quest = entry.getValue();
            ServerPlayer player = player(h, 1);
            ManaData data = data(player);
            h.assertTrue(quest.chapter() == StoryChapter.CAPITAL_ATTACK && quest.objective().key().equals(boss.id())
                    && boss.spawn().chance().get() == 0, boss + " comes for his quest only");
            while (StoryLine.current(data.rpg()) != StoryChapter.CAPITAL_ATTACK) {
                h.assertTrue(!StoryLine.hunted(data.rpg(), boss), boss + " waits for chapter 4");
                h.assertTrue(StoryLine.completeCurrent(player, data), "Reach chapter 4");
            }
            int from = quest.objective().fromLevel();
            h.assertTrue(from >= 15 && StoryLine.hunted(data.rpg(), boss) && !StoryLine.named(data.rpg(), from - 1, boss)
                    && StoryLine.named(data.rpg(), from, boss), boss + " comes at level " + from);
            RpgNpcEntity npc = create(h, boss);
            npc.setPos(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
            h.assertTrue(RpgDiplomacy.between(npc, player) == RpgKingdom.Relation.HOSTILE, boss + " is an enemy");
            MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(npc, player.damageSources().playerAttack(player)));
            npc.discard();
            h.assertTrue(data.rpg().rewarded(quest.rewardId()) && !StoryLine.hunted(data.rpg(), boss), boss + " falls once");
        }
        h.succeed();
    }

    /** Vingt morts-vivants abattus : l'exploit tombe ; ils ne rodent que pendant le chapitre 4. */
    @GameTest(template = "platform", batch = "capital_story", timeoutTicks = 20)
    public static void undeadCountTowardsTheirExploit(GameTestHelper h) {
        ServerPlayer player = player(h, 15);
        ManaData data = data(player);
        h.assertTrue(!StoryLine.hunted(data.rpg(), RpgNpcDefinition.UNDEAD) && StoryLine.spawnChance(data.rpg(), RpgNpcDefinition.UNDEAD) == 0,
                "No undead before chapter 4");
        while (StoryLine.current(data.rpg()) != StoryChapter.CAPITAL_ATTACK) h.assertTrue(StoryLine.completeCurrent(player, data), "Reach chapter 4");
        h.assertTrue(StoryLine.hunted(data.rpg(), RpgNpcDefinition.UNDEAD) && StoryLine.spawnChance(data.rpg(), RpgNpcDefinition.UNDEAD) > 0,
                "They walk in chapter 4");
        int goal = StoryQuest.CAPITAL_UNDEAD.objective().goal();
        for (int i = 0; i < goal; i++) {
            UndeadEntity undead = (UndeadEntity) create(h, RpgNpcDefinition.UNDEAD);
            undead.setPos(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
            MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(undead, player.damageSources().playerAttack(player)));
            undead.discard();
            h.assertTrue(data.rpg().rewarded(StoryQuest.CAPITAL_UNDEAD.rewardId()) == (i == goal - 1), "Exploit at " + goal + ", not at " + (i + 1));
        }
        h.succeed();
    }

    /**
     * Sauvegarde d'avant ce lot : le vetéran arrete au chapitre 4, ferme, le retrouve ouvert avec ses exploits, garde la
     * Peau de mana, et rien ne se perd au rechargement.
     */
    @GameTest(template = "platform", batch = "capital_story", timeoutTicks = 20)
    public static void oldSavesOpenChapterFour(GameTestHelper h) {
        ServerPlayer veteran = player(h, 20);
        ManaData data = data(veteran);
        for (int i = 0; i < 3; i++) h.assertTrue(StoryLine.completeCurrent(veteran, data), "Chapter " + (i + 1));
        ManaData loaded = new ManaData();
        loaded.load(NamedBossTests.before(data.save(), List.of()));
        h.assertTrue(StoryLine.current(loaded.rpg()) == StoryChapter.CAPITAL_ATTACK && StoryLine.unlocked(loaded.rpg(), StoryUnlock.MANA_SKIN),
                "The veteran is at chapter 4, now open: " + StoryLine.current(loaded.rpg()));
        h.assertTrue(StoryLine.asked(loaded.rpg()).containsAll(StoryChapter.CAPITAL_ATTACK.quests()), "Its five exploits are asked");
        for (RpgNpcDefinition boss : BOSSES.keySet()) {
            h.assertTrue(StoryLine.named(loaded.rpg(), 20, boss), boss + " can be met");
        }
        // Un PNJ enregistre avant ce lot n'a pas de proprietaire d'evenement : il ne disparait jamais pour cela.
        RpgNpcEntity old = h.spawnWithNoFreeWill(ModEntities.CLOVER_KNIGHT.get(), new BlockPos(4, 2, 4));
        CompoundTag tag = new CompoundTag();
        old.addAdditionalSaveData(tag);
        tag.remove("BlackCloverEventOwner");
        old.readAdditionalSaveData(tag);
        h.assertTrue(old.eventOwner() == null && CapitalAttack.keeps(old), "An ordinary NPC stays");
        old.discard();
        h.succeed();
    }

    // ---------------------------------------------------------------- evenement

    /** Reglages courts pour les essais : petite vague, apparitions rapprochees. */
    private static final CapitalAttack.Rules QUICK = new CapitalAttack.Rules(6, 3, 2, 10, 12, 20);

    /** Joueur arrive au chapitre 4, au niveau voulu, avec les trois mages deja vaincus si {@code ready}. */
    private static ServerPlayer challenger(GameTestHelper h, int level, boolean ready) {
        ServerPlayer player = player(h, level);
        ManaData data = data(player);
        while (StoryLine.current(data.rpg()) != StoryChapter.CAPITAL_ATTACK) h.assertTrue(StoryLine.completeCurrent(player, data), "Reach chapter 4");
        if (ready) {
            for (RpgNpcDefinition mage : List.of(RpgNpcDefinition.CATHERINE, RpgNpcDefinition.VALTOS, RpgNpcDefinition.SALLY)) defeat(h, player, mage);
        }
        // Les chapitres donnent de l'XP : le niveau voulu est pose apres.
        data.setLevel(level);
        RpgProgression.refresh(player, data);
        player.setPos(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
        CapitalAttack.drive(player.getUUID(), player);
        return player;
    }

    /** Hauteur des tests d'evenement, au-dessus du relief du monde de test. */
    private static final int SKY = 280;

    /**
     * Terrain de l'attaque : un sol de pierre en plein ciel, assez large pour la distance d'apparition. Le serveur de
     * tests ne charge que les tronçons des tests : ceux du terrain sont forces le temps du test.
     */
    private static void loadAround(GameTestHelper h, int radius, int ticks) {
        ServerLevel level = h.getLevel();
        BlockPos centre = h.absolutePos(new BlockPos(4, 1, 4));
        List<net.minecraft.world.level.ChunkPos> forced = new java.util.ArrayList<>();
        for (int cx = (centre.getX() - radius) >> 4; cx <= (centre.getX() + radius) >> 4; cx++) {
            for (int cz = (centre.getZ() - radius) >> 4; cz <= (centre.getZ() + radius) >> 4; cz++) {
                if (level.setChunkForced(cx, cz, true)) forced.add(new net.minecraft.world.level.ChunkPos(cx, cz));
            }
        }
        h.runAfterDelay(ticks - 2, () -> forced.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false)));
        for (int x = 4 - radius; x <= 4 + radius; x++) {
            for (int z = 4 - radius; z <= 4 + radius; z++) h.setBlock(new BlockPos(x, 0, z), net.minecraft.world.level.block.Blocks.STONE);
        }
    }

    private static void defeat(GameTestHelper h, ServerPlayer player, RpgNpcDefinition definition) {
        RpgNpcEntity npc = create(h, definition);
        npc.setPos(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(npc, player.damageSources().playerAttack(player)));
        npc.discard();
    }

    private static void end(GameTestHelper h, ServerPlayer player) {
        CapitalAttack.command(player, false);
        CapitalAttack.drive(player.getUUID(), null);
        h.succeed();
    }

    /** L'attaque attend les trois mages et le niveau 18. */
    @GameTest(template = "platform", batch = "capital_event", timeoutTicks = 20)
    public static void attackWaitsForTheThreeMagesAndLevelEighteen(GameTestHelper h) {
        ServerPlayer early = challenger(h, 18, false);
        h.assertTrue(!CapitalAttack.due(early), "Catherine, Valtos and Sally first");
        defeat(h, early, RpgNpcDefinition.CATHERINE);
        defeat(h, early, RpgNpcDefinition.VALTOS);
        h.assertTrue(!CapitalAttack.due(early), "All three");
        defeat(h, early, RpgNpcDefinition.SALLY);
        h.assertTrue(CapitalAttack.due(early), "Now the dead come");
        ServerPlayer young = challenger(h, 17, true);
        h.assertTrue(!CapitalAttack.due(young), "Not before level 18");
        CapitalAttack.drive(early.getUUID(), null);
        end(h, young);
    }

    /** La vague vient par petits groupes, jamais plus que le plafond ; une fois abattue, Rades arrive ; sa chute finit tout. */
    @GameTest(template = "platform", batch = "capital_event", timeoutTicks = 600)
    public static void theWaveMarchesThenRadesComes(GameTestHelper sky) {
        GameTestHelper h = HighGround.at(sky, SKY);
        loadAround(h, QUICK.distance() + 12, 600);
        ServerPlayer player = challenger(h, 18, true);
        ServerLevel level = h.getLevel();
        CapitalAttack.Attacks attacks = CapitalAttack.attacks(level.getServer());
        int[] most = {0};
        boolean[] radesSeen = {false}, ended = {false};
        h.onEachTick(() -> {
            if (ended[0]) return;
            CapitalAttack.tick(player, attacks, QUICK, level.getGameTime());
            CapitalAttack.State state = attacks.get(player.getUUID());
            if (state == null) {
                ended[0] = radesSeen[0];
                return;
            }
            List<UndeadEntity> wave = CapitalAttack.owned(level, player.getUUID(), state.session(), UndeadEntity.class);
            most[0] = Math.max(most[0], wave.size());
            for (UndeadEntity undead : wave) {
                h.assertTrue(undead.getTarget() == player && undead.distanceTo(player) < 24, "Marching on the player from " + undead.distanceTo(player));
                if (undead.tickCount > 5) undead.kill();
            }
            if (state.phase() == CapitalAttack.Phase.RADES) {
                for (NamedMageEntity rades : CapitalAttack.owned(level, player.getUUID(), state.session(), NamedMageEntity.class)) {
                    radesSeen[0] = true;
                    h.assertTrue(rades.definition() == RpgNpcDefinition.RADES && rades.getTarget() == player, "Rades comes for the player");
                    MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(rades, player.damageSources().playerAttack(player)));
                    rades.discard();
                }
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(ended[0], "Still under way: " + (attacks.get(player.getUUID()) == null ? "-" : attacks.get(player.getUUID()).phase()));
            h.assertTrue(most[0] > 0 && most[0] <= QUICK.aliveCap(), "Never more than the cap: " + most[0]);
            h.assertTrue(data(player).rpg().rewarded(StoryQuest.CAPITAL_RADES.rewardId()), "Rades's exploit");
            h.assertTrue(level.getEntitiesOfClass(RpgNpcEntity.class, player.getBoundingBox().inflate(64), npc -> player.getUUID().equals(npc.eventOwner())).isEmpty(),
                    "Nothing of the attack is left");
            CapitalAttack.drive(player.getUUID(), null);
        });
    }

    /** Deconnexion, mort, voyage : les morts partent, l'avancee reste, et l'attaque reprend apres un temps ; les morts d'avant ne reviennent pas. */
    @GameTest(template = "platform", batch = "capital_event_leave", timeoutTicks = 400)
    public static void leavingClearsAndTheAttackResumes(GameTestHelper sky) {
        GameTestHelper h = HighGround.at(sky, SKY);
        loadAround(h, QUICK.distance() + 12, 400);
        ServerPlayer player = challenger(h, 18, true);
        ServerLevel level = h.getLevel();
        CapitalAttack.Attacks attacks = CapitalAttack.attacks(level.getServer());
        long start = level.getGameTime();
        h.assertTrue(CapitalAttack.command(player, true), "Started");
        UndeadEntity[] stale = {null};
        Runnable[] leaves = {
                () -> MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player)),
                () -> MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(player, player.damageSources().generic())),
                () -> MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(player, Level.OVERWORLD, Level.NETHER))};
        int[] round = {0}, killed = {0}, session = {-1};
        h.onEachTick(() -> {
            CapitalAttack.tick(player, attacks, QUICK, level.getGameTime());
            CapitalAttack.State state = attacks.get(player.getUUID());
            h.assertTrue(state != null, "The attack is kept");
            if (round[0] >= leaves.length) return;
            List<UndeadEntity> wave = CapitalAttack.owned(level, player.getUUID(), state.session(), UndeadEntity.class);
            if (wave.size() < 2) return;
            // Un mort tombe, puis le joueur s'en va.
            wave.get(0).kill();
            killed[0]++;
            session[0] = state.session();
            stale[0] = wave.get(1);
            leaves[round[0]++].run();
            h.assertTrue(state.away() && state.killed() == killed[0], "Gone, progress kept: " + state.killed());
            h.assertTrue(CapitalAttack.owned(level, player.getUUID(), session[0], UndeadEntity.class).isEmpty() && stale[0].isRemoved(),
                    "His dead leave with him");
        });
        h.succeedWhen(() -> {
            h.assertTrue(round[0] == leaves.length, "Round " + round[0]);
            CapitalAttack.State state = attacks.get(player.getUUID());
            h.assertTrue(state.killed() == leaves.length && state.session() >= 3, "Resumed each time: " + state.session());
            // Un mort d'une session passee, recharge avec son troncon, n'a plus sa place.
            UndeadEntity old = ModEntities.UNDEAD.get().create(level);
            old.joinEvent(player.getUUID());
            old.getPersistentData().putInt("BlackCloverEventSession", state.session() - 1);
            h.assertTrue(!CapitalAttack.keeps(old), "A stale corpse goes");
            old.discard();
            BlackClover.LOGGER.info("Capital attack: three leaves and resumes in {} ticks", level.getGameTime() - start);
            end(h, player);
        });
    }

    /** L'attaque en cours est enregistree avec le monde, et reprend comme apres une absence. */
    @GameTest(template = "platform", batch = "capital_event", timeoutTicks = 20)
    public static void theAttackIsSavedWithTheWorld(GameTestHelper h) {
        ServerPlayer player = challenger(h, 18, true);
        CapitalAttack.Attacks attacks = CapitalAttack.attacks(h.getLevel().getServer());
        h.assertTrue(CapitalAttack.command(player, true) && !CapitalAttack.command(player, true), "Started once");
        CapitalAttack.Attacks loaded = CapitalAttack.Attacks.load(attacks.save(new CompoundTag()));
        CapitalAttack.State state = loaded.get(player.getUUID());
        h.assertTrue(state != null && state.phase() == CapitalAttack.Phase.WAVE && state.away(), "Back from disk, waiting for its player");
        h.assertTrue(CapitalAttack.Attacks.load(new CompoundTag()).get(player.getUUID()) == null, "An old world has no attack");
        end(h, player);
    }

    /** Vague pleine : nombre d'entites et temps par tick mesures, consignes dans le journal. */
    @GameTest(template = "platform", batch = "capital_perf", timeoutTicks = 900)
    public static void aFullWaveStaysCheap(GameTestHelper sky) {
        GameTestHelper h = HighGround.at(sky, SKY);
        CapitalAttack.Rules rules = new CapitalAttack.Rules(24, 10, 3, 10, 24, 20);
        loadAround(h, rules.distance() + 12, 900);
        ServerPlayer player = challenger(h, 18, true);
        ServerLevel level = h.getLevel();
        CapitalAttack.Attacks attacks = CapitalAttack.attacks(level.getServer());
        long[] samples = {0, 0};
        int[] most = {0};
        h.onEachTick(() -> {
            CapitalAttack.tick(player, attacks, rules, level.getGameTime());
            CapitalAttack.State state = attacks.get(player.getUUID());
            if (state == null) return;
            int alive = CapitalAttack.owned(level, player.getUUID(), state.session(), UndeadEntity.class).size();
            most[0] = Math.max(most[0], alive);
            if (alive >= rules.aliveCap()) {
                samples[0] += (long) (level.getServer().getAverageTickTime() * 1000);
                samples[1]++;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(samples[1] >= 200, "Measuring a full wave: " + samples[1]);
            int entities = 0;
            for (var ignored : level.getAllEntities()) entities++;
            float ms = samples[0] / 1000f / samples[1];
            BlackClover.LOGGER.info("Capital attack load: {} undead at most, {} entities in the level, {} ms per tick on average", most[0], entities, ms);
            h.assertTrue(most[0] <= rules.aliveCap(), "Capped: " + most[0]);
            end(h, player);
        });
    }

    // ---------------------------------------------------------------- duels mesures

    @BeforeBatch(batch = "capital_duels")
    public static void normalDifficulty(ServerLevel level) { level.getServer().setDifficulty(Difficulty.NORMAL, true); }

    @AfterBatch(batch = "capital_duels")
    public static void easyDifficulty(ServerLevel level) { level.getServer().setDifficulty(Difficulty.EASY, true); }

    private static BossDuel.Challenger afterTheDungeon(int level) {
        return new BossDuel.Challenger(level, RpgRank.INTERMEDIATE, 3, NamedBossTests.IRON, Items.IRON_SWORD, true);
    }

    /** Fer et epee de fer, trois chapitres termines : un joueur attentif de niveau 15 bat Catherine. */
    @GameTest(template = "platform", batch = "capital_duels", timeoutTicks = 9000)
    public static void catherineFallsToALevelFifteenPlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.CATHERINE.get(), afterTheDungeon(15), 7,
                score -> h.assertTrue(score.wins() >= 2, "Level 15 must be able to beat Catherine: " + score));
    }

    @GameTest(template = "platform", batch = "capital_duels", timeoutTicks = 9000)
    public static void valtosFallsToALevelSixteenPlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.VALTOS.get(), afterTheDungeon(16), 7,
                score -> h.assertTrue(score.wins() >= 2, "Level 16 must be able to beat Valtos: " + score));
    }

    @GameTest(template = "platform", batch = "capital_duels", timeoutTicks = 9000)
    public static void sallyFallsToALevelSeventeenPlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.SALLY.get(), afterTheDungeon(17), 7,
                score -> h.assertTrue(score.wins() >= 2, "Level 17 must be able to beat Sally: " + score));
    }

    /** Rades et ses deux morts contre un joueur de niveau 18 sorti du donjon : il doit pouvoir gagner, sans facilite. */
    @GameTest(template = "platform", batch = "capital_duels", timeoutTicks = 12000)
    public static void radesFallsToALevelEighteenPlayer(GameTestHelper h) {
        BossDuel.series(h, ModEntities.RADES.get(), afterTheDungeon(18), 7,
                score -> h.assertTrue(score.wins() >= 1, "Level 18 must be able to beat Rades: " + score));
    }

    /** Juste sorti du donjon, au niveau de Mars, Rades est encore trop fort. */
    @GameTest(template = "platform", batch = "capital_duels", timeoutTicks = 12000)
    public static void radesIsTooMuchRightAfterTheDungeon(GameTestHelper h) {
        BossDuel.series(h, ModEntities.RADES.get(), new BossDuel.Challenger(14, RpgRank.INTERMEDIATE, 2, NamedBossTests.IRON, Items.IRON_SWORD, true), 7,
                score -> h.assertTrue(score.left() <= .7f, "Level 14 must struggle against Rades: " + score));
    }
}
