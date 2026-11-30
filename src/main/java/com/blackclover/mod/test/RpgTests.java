package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.event.CommonEvents;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.item.ModItems;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.RpgAchievement;
import com.blackclover.mod.rpg.RpgCharacters;
import com.blackclover.mod.rpg.RpgConfig;
import com.blackclover.mod.rpg.RpgDiplomacy;
import com.blackclover.mod.rpg.RpgIdentity;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.blackclover.mod.rpg.RpgNpcSpawns;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.rpg.RpgRace;
import com.blackclover.mod.rpg.RpgRank;
import com.blackclover.mod.rpg.RpgStat;
import com.blackclover.mod.rpg.RpgStats;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class RpgTests {
    private RpgTests() {}

    @GameTest(template = "platform")
    public static void migrateAndReloadPlayer(GameTestHelper h) {
        CompoundTag old = new CompoundTag();
        old.putString("Attribute", MagicAttributes.TIME.id().toString());
        old.putInt("Level", 8);
        old.putInt("Xp", 91);
        old.putInt("Selected", 2);
        old.putInt("StoredTime", 13);
        old.putFloat("Mana", 74);
        ManaData data = new ManaData();
        data.load(old);
        h.assertTrue(data.attribute() == MagicAttributes.TIME && data.selected() == 2
                && data.storedTime() == 13 && data.mana() == 74, "Existing spell state must survive migration");
        h.assertTrue(data.level() == 8 && data.xp() == 91 && data.rpg().points() == 14, "Legacy level grants points once");
        // La migration cree bien une reserve depensable ; seule la cle de config decide si elle l'est.
        RpgConfig.MANUAL_POINTS.set(true);
        try {
            h.assertTrue(data.rpg().invest(RpgStat.MANA), "A legacy player can spend points");
        } finally {
            RpgConfig.MANUAL_POINTS.set(false);
        }
        ManaData clone = new ManaData();
        clone.copyFrom(data);
        h.assertTrue(clone.maxMana() == 208 && clone.rpg().points() == 13 && clone.level() == 8 && clone.xp() == 91,
                "Clone must preserve spent points and the old XP curve");
        h.assertTrue(clone.addXp(clone.xpForNextLevel() - clone.xp()) && clone.rpg().points() == 15
                && clone.level() == 9 && clone.xp() == 0, "Level-up grants exactly the configured points");
        h.succeed();
    }

    @GameTest(template = "platform")
    public static void statsModifyExistingDamageAndAttributes(GameTestHelper h) {
        ServerPlayer player = player(h);
        ManaData data = ManaCapability.get(player).orElseThrow();
        data.rpg().grantPoints(24);
        // Par defaut la repartition manuelle est coupee : le serveur refuse, meme avec des points en banque.
        h.assertTrue(!data.rpg().invest(RpgStat.MANA),
                "Without manualPoints the server refuses to spend, even with a balance");
        RpgConfig.MANUAL_POINTS.set(true);
        try {
            for (RpgStat stat : RpgStat.values()) for (int i = 0; i < 4; i++) data.rpg().invest(stat);
            h.assertTrue(!data.rpg().invest(RpgStat.MANA) && data.maxMana() == 112, "Server enforces the budget");
        } finally {
            RpgConfig.MANUAL_POINTS.set(false);
        }
        RpgStats.applyAttributes(player);
        RpgStats.applyAttributes(player);
        h.assertTrue(player.getMaxHealth() == 22 && close(player.getAttributeValue(Attributes.MOVEMENT_SPEED), .102),
                "Health and movement modifiers apply exactly once");
        var physical = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(3, 2, 3));
        var magic = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 3));
        physical.hurt(player.damageSources().playerAttack(player), 5);
        magic.hurt(player.damageSources().indirectMagic(player, player), 5);
        h.assertTrue(close(physical.getHealth(), 4.6) && close(magic.getHealth(), 4.6), "Both damage pathways use RPG scaling");
        var incoming = new LivingHurtEvent(player, player.damageSources().generic(), 5);
        MinecraftForge.EVENT_BUS.post(incoming);
        h.assertTrue(close(incoming.getAmount(), 4.84), "Resistance mitigates existing damage");
        h.succeed();
    }


    @GameTest(template = "platform")
    public static void identityIsServerValidatedAndSurvivesClone(GameTestHelper h) {
        ServerPlayer player = player(h);
        ManaData data = ManaCapability.get(player).orElseThrow();
        var id = RpgCharacters.JULIUS.id();
        h.assertTrue(!RpgIdentity.create(player, data, id, null, RpgKingdom.CLOVER, CombatStyle.FISTS), "Race must be valid");
        h.assertTrue(RpgIdentity.create(player, data, id, RpgRace.ELF, RpgKingdom.HEART, CombatStyle.SWORD),
                "Player can create a character");
        h.assertTrue(!RpgIdentity.create(player, data, id, RpgRace.HUMAN, RpgKingdom.SPADE, CombatStyle.FISTS),
                "Replay cannot grant a second identity");
        h.assertTrue(GrimoireItem.hasOwnGrimoire(player, MagicAttributes.TIME.id()) && data.maxMana() == 118
                && CombatEngine.selectedStyle(player) == CombatStyle.SWORD, "Racial mana, starter grimoire, and style");
        data.setLevel(10);
        data.addXp(94);
        data.rpg().grantPoints(3);
        data.rpg().adjustReputation(RpgKingdom.HEART, 15);
        ServerPlayer clone = player(h);
        CommonEvents.onClone(new PlayerEvent.Clone(clone, player, true));
        ManaData next = ManaCapability.get(clone).orElseThrow();
        h.assertTrue(next.rpg().created() && next.rpg().race() == RpgRace.ELF && next.rpg().kingdom() == RpgKingdom.HEART
                && next.level() == 10 && next.xp() == 94 && next.rpg().points() == 3 && next.rpg().reputation(RpgKingdom.HEART) == 15,
                "Death clone preserves the entire RPG profile");
        h.assertTrue(close(next.mana(), next.maxMana() * .5), "Death keeps the previous mana rule");
        h.succeed();
    }

    @GameTest(template = "platform")
    public static void trainingHasDiminishingReturnsAndIndependentExperience(GameTestHelper h) {
        ServerPlayer player = player(h);
        ManaData data = ManaCapability.get(player).orElseThrow();
        int interval = RpgConfig.TRAIN_INTERVAL.get();
        for (int tick = 0; tick < interval; tick++) data.rpg().train(RpgStat.AGILITY, tick);
        h.assertTrue(data.rpg().marks(RpgStat.AGILITY) == 1, "Fast repetition grants only one mark");
        int firstGoal = data.rpg().nextTraining(RpgStat.AGILITY);
        for (long mark = 1; mark < firstGoal; mark++) data.rpg().train(RpgStat.AGILITY, mark * interval);
        h.assertTrue(data.rpg().trained(RpgStat.AGILITY) == 1 && data.rpg().nextTraining(RpgStat.AGILITY) > firstGoal,
                "Each trained point takes longer");
        ManaData restored = new ManaData();
        restored.copyFrom(data);
        restored.rpg().train(RpgStat.AGILITY, (long) (firstGoal - 1) * interval + 1);
        h.assertTrue(restored.rpg().marks(RpgStat.AGILITY) == 0, "Reconnecting cannot skip the training interval");
        RpgProgression.manaSpent(player, data, 10);
        RpgProgression.effectiveMagic(player);
        h.assertTrue(data.rpg().marks(RpgStat.MANA) == 1 && data.rpg().marks(RpgStat.MAGIC) == 1 && data.xp() == 0,
                "Mana, effective magic, and combat XP progress independently");
        h.succeed();
    }

    @GameTest(template = "platform")
    public static void victoriesAndPromotionsRewardExactlyOnce(GameTestHelper h) {
        ServerPlayer player = player(h);
        ManaData data = ManaCapability.get(player).orElseThrow();
        data.setLevel(3);
        var opponent = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 4));
        var death = new LivingDeathEvent(opponent, player.damageSources().playerAttack(player));
        MinecraftForge.EVENT_BUS.post(death);
        h.assertTrue(data.xp() > 0 && data.rpg().rewarded("first_victory") && data.rpg().rewarded("promoted")
                && data.rpg().rank() == RpgRank.APPRENTICE, "Victory earns XP and combines with minimum level for a promotion");
        int xp = data.xp();
        double health = data.rpg().bonus(RpgStat.VITALITY);
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(opponent, player.damageSources().playerAttack(player)));
        RpgProgression.refresh(player, data);
        var saved = new ManaData();
        saved.copyFrom(data);
        RpgProgression.refresh(player, saved);
        h.assertTrue(saved.xp() == xp && saved.rpg().bonus(RpgStat.VITALITY) == health
                && RpgAchievement.FIRST_VICTORY.progress(saved.rpg(), saved.level()) == 1,
                "Duplicate death and reconnect never pay rewards or add rank bonuses again");
        h.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 85)
    public static void npcUsesDiplomacyAndSharedSpellCasting(GameTestHelper h) {
        ServerPlayer player = player(h);
        ManaData data = ManaCapability.get(player).orElseThrow();
        var npc = h.spawn(ModEntities.JULIUS.get(), new BlockPos(3, 2, 3));
        h.assertTrue(!npc.getType().is(Tags.EntityTypes.BOSSES) && !npc.mayFight(player), "Julius is a neutral NPC for an unknown player");
        RpgIdentity.create(player, data, RpgCharacters.JULIUS.id(), RpgRace.HUMAN, RpgKingdom.SPADE, CombatStyle.FISTS);
        h.assertTrue(RpgDiplomacy.between(npc, player) == RpgKingdom.Relation.HOSTILE, "Enemy kingdoms make Julius hostile");
        data.rpg().adjustReputation(RpgKingdom.CLOVER, 50);
        h.assertTrue(!npc.mayFight(player), "Positive reputation overrides diplomacy");
        npc.hurt(player.damageSources().playerAttack(player), 4);
        npc.invulnerableTime = 0;
        npc.hurt(player.damageSources().playerAttack(player), 4);
        h.assertTrue(npc.mayFight(player) && data.rpg().reputation(RpgKingdom.CLOVER) == 38,
                "The NPC retaliates with one reputation penalty per engagement");
        var target = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(5, 2, 3));
        npc.setTarget(target);
        h.assertTrue(SpellCaster.castNpc(npc, target, "chrono_burst") && !SpellCaster.castNpc(npc, target, "chrono_burst")
                && target.getHealth() < target.getMaxHealth(), "NPC casts the existing spell once and follows cooldown");
        h.succeed();
    }

    @GameTest(template = "platform", batch = "rpg_npc_melee", timeoutTicks = 75)
    public static void npcSwordUsesSharedFiveHitSequence(GameTestHelper h) {
        var guard = h.spawnWithNoFreeWill(ModEntities.GUARD.get(), new BlockPos(4, 2, 2));
        var target = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        guard.setNoGravity(true);
        target.setNoGravity(true);
        guard.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        guard.setYHeadRot(0);
        guard.setTarget(target);
        Vec3 origin = target.position();
        long first = h.getTick() + 1;
        float[] previous = {100};
        // Le Tempo peut avancer le contact du dernier coup : on retient le recul le plus fort du combo.
        double[] peakRecoil = {0};
        int[] finisherEnd = {-1};
        // Contacts a 4, 10, 17, 24 puis 33 : chaque coup en attente part deux ticks apres le contact du
        // precedent. Le coup final dure jusqu'au tick 43, pose tenue comprise, et le combo repart six ticks plus
        // tard ; son premier contact est verifie au tick 58.
        for (int t = 0; t <= 58; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                // The mob has already ticked when the GameTest callback runs.
                double recoil = target.getDeltaMovement().horizontalDistance();
                peakRecoil[0] = Math.max(peakRecoil[0], recoil);
                target.setPos(origin);
                target.setDeltaMovement(Vec3.ZERO);
                if (elapsed == 0 || elapsed == 1 || elapsed == 7 || elapsed == 13 || elapsed == 19) CombatEngine.pressNpc(guard);
                // Le Tempo raccourcit le combo : la fin du finisher est relevee au lieu d'etre figee.
                if (finisherEnd[0] < 0 && elapsed >= 34 && !CombatEngine.hasActiveStrike(guard)) {
                    finisherEnd[0] = elapsed;
                }
                if (finisherEnd[0] > 0 && (elapsed == finisherEnd[0] + 5 || elapsed == finisherEnd[0] + 6)) {
                    CombatEngine.pressNpc(guard);
                    h.assertTrue(CombatEngine.hasActiveStrike(guard) == (elapsed == finisherEnd[0] + 6),
                            "The NPC can restart exactly six ticks after the finisher, tried at "
                                    + (elapsed - finisherEnd[0]) + " ticks");
                }
                if (elapsed == 4 || elapsed == 10 || elapsed == 17 || elapsed == 24 || elapsed == 33 || elapsed == 58) {
                    h.assertTrue(target.getHealth() < previous[0], "NPC combo impact missing at tick " + elapsed);
                    previous[0] = target.getHealth();
                }
                if (elapsed == 58) {
                    h.assertTrue(peakRecoil[0] > 1,
                            "NPC finisher launches the target, peak recoil was " + peakRecoil[0]);
                    h.succeed();
                }
            });
        }
    }

    @GameTest(template = "platform", batch = "rpg_practice_rewards", timeoutTicks = 30)
    public static void practiceNpcCannotFarmVictory(GameTestHelper h) {
        ServerPlayer player = player(h);
        ManaData data = ManaCapability.get(player).orElseThrow();
        var npc = h.spawnWithNoFreeWill(ModEntities.CLOVER_KNIGHT.get(), new BlockPos(4, 2, 4));
        npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        CompoundTag tag = new CompoundTag();
        npc.addAdditionalSaveData(tag);
        npc.readAdditionalSaveData(tag);
        h.assertTrue(npc.manuallySpawned() && !npc.naturallySpawned(), "Manual spawn provenance persists");
        int before = data.xp();
        int wins = RpgAchievement.FIRST_VICTORY.progress(data.rpg(), data.level());
        MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(npc, player.damageSources().playerAttack(player)));
        h.assertTrue(data.xp() == before && RpgAchievement.FIRST_VICTORY.progress(data.rpg(), data.level()) == wins,
                "A practice opponent must award neither XP nor a victory");
        h.succeed();
    }

    @GameTest(template = "platform", batch = "rpg_npc_patrol", timeoutTicks = 145)
    public static void juliusEngagesAnEnemyPatrol(GameTestHelper h) {
        var julius = h.spawn(ModEntities.JULIUS.get(), new BlockPos(2, 2, 4));
        var scout = h.spawn(ModEntities.SCOUT.get(), new BlockPos(7, 2, 4));
        var captain = h.spawn(ModEntities.CAPTAIN.get(), new BlockPos(7, 2, 6));
        captain.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        var neutral = h.spawnWithNoFreeWill(ModEntities.GUARD.get(), new BlockPos(3, 2, 5));
        float neutralHealth = neutral.getHealth();
        boolean[] controlled = {false};
        h.onEachTick(() -> {
            h.assertTrue(julius.getTarget() != neutral && neutral.getHealth() == neutralHealth,
                    "The nearer neutral guard must not become a target or take collateral damage");
            controlled[0] |= TimeStop.isFrozen(scout) || TimeStop.isFrozen(captain);
        });
        h.succeedWhen(() -> {
            h.assertTrue(julius.getTarget() == scout || julius.getTarget() == captain, "Julius must find a hostile NPC");
            h.assertTrue(scout.getTarget() == julius || captain.getTarget() == julius, "The patrol must engage on its own");
            h.assertTrue(controlled[0], "Julius must use the shared tactical spell casting against the patrol");
        });
    }

    @GameTest(template = "platform", batch = "duel_licht", timeoutTicks = 180)
    public static void lichtAndJuliusDuelAutonomously(GameTestHelper h) {
        var julius = h.spawn(ModEntities.JULIUS.get(), new BlockPos(2, 2, 4));
        var licht = h.spawn(ModEntities.LICHT.get(), new BlockPos(7, 2, 4));
        licht.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(licht.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        h.assertTrue(licht.getMainHandItem().is(ModItems.LICHT_SWORD.get()), "Licht spawns with his custom sword");
        h.assertTrue(RpgDiplomacy.between(julius, licht) == RpgKingdom.Relation.HOSTILE && licht.mayFight(julius)
                && julius.mayFight(licht), "The two factions can fight without a player becoming hostile");
        h.assertTrue(licht.definition().combatMobility() > RpgNpcDefinition.SCOUT.combatMobility(),
                "A legendary NPC closes distance faster than a junior NPC");
        float healthLicht = licht.getHealth();
        float healthJulius = julius.getHealth();
        h.succeedWhen(() -> {
            h.assertTrue(julius.getTarget() == licht && licht.getTarget() == julius, "Both NPCs acquire each other");
            h.assertTrue(licht.getHealth() < healthLicht && julius.getHealth() < healthJulius, "Both duelists land damage");
            licht.discard();
            julius.discard();
        });
    }

    @GameTest(template = "platform", batch = "rpg_npc_protection", timeoutTicks = 55)
    public static void npcProtectsAnAttackedAlly(GameTestHelper h) {
        var scout = h.spawnWithNoFreeWill(ModEntities.SCOUT.get(), new BlockPos(4, 2, 4));
        var captain = h.spawn(ModEntities.CAPTAIN.get(), new BlockPos(2, 2, 4));
        var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(6, 2, 4));
        captain.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(5);
        captain.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        h.assertTrue(captain.getTarget() == null && !captain.mayFight(zombie), "The captain is not initially engaged");
        h.runAfterDelay(4, () -> {
            h.assertTrue(scout.hurt(zombie.damageSources().mobAttack(zombie), 3), "The zombie hit must land");
            h.assertTrue(scout.getLastHurtByMob() == zombie, "The victim must remember the zombie's hit");
        });
        h.succeedWhen(() -> {
            h.assertTrue(captain.getTarget() == zombie, "The captain must protect the scout. Current target: " + captain.getTarget());
            h.assertTrue(!captain.mayFight(scout), "The allied scout remains protected");
        });
    }

    @GameTest(template = "platform", batch = "rpg_npc_mobility", timeoutTicks = 65)
    public static void npcDashStopsAtNewObstacle(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        var scout = h.spawn(ModEntities.SCOUT.get(), new BlockPos(2, 2, 4));
        var target = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(7, 2, 4));
        Vec3 start = scout.position();
        Vec3 direction = target.position().subtract(start).multiply(1, 0, 1).normalize();
        boolean[] dashed = {false};
        Vec3[] previous = {start};
        double[] maxSpeed = {0};
        h.onEachTick(() -> {
            double speed = scout.position().subtract(previous[0]).dot(direction);
            maxSpeed[0] = Math.max(maxSpeed[0], speed);
            previous[0] = scout.position();
            if (!dashed[0] && speed > .34) {
                dashed[0] = true;
                for (int y = 1; y <= 3; y++) {
                    for (int z = 0; z <= 8; z++) h.setBlock(new BlockPos(4, y, z), Blocks.STONE);
                }
            }
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(dashed[0], "The NPC must use an engagement dash. Observed speed: " + maxSpeed[0] + ", target: " + scout.getTarget());
            h.assertTrue(scout.position().subtract(start).dot(direction) < 1.52, "The dash must stop on its side of the wall");
            scout.discard();
            target.discard();
            h.succeed();
        });
    }

    @GameTest(template = "platform")
    public static void uniqueNpcSpawnReservationSurvivesWorldReload(GameTestHelper h) {
        var kind = RpgNpcDefinition.JULIUS;
        var ledger = new RpgNpcSpawns.Ledger();
        UUID original = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        h.assertTrue(ledger.available(kind, 1) && ledger.reserve(kind, original), "First natural Julius can spawn");
        var restored = RpgNpcSpawns.Ledger.load(ledger.save(new CompoundTag()));
        h.assertTrue(!restored.available(kind, 10) && restored.reserve(kind, original) && !restored.reserve(kind, other),
                "Restart and chunk unload do not allow another natural Julius");
        restored.removed(kind, other, 20);
        h.assertTrue(!restored.available(kind, 21), "Removing a duplicate cannot release the registered NPC");
        restored.removed(kind, original, 30);
        h.assertTrue(!restored.available(kind, 29) && restored.available(kind, 30), "Natural respawn waits for the configured delay");
        h.succeed();
    }

    private static boolean close(double a, double b) { return Math.abs(a - b) < .001; }

    private static ServerPlayer player(GameTestHelper h) {
        return FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "rpg_test"));
    }
}
