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

    /** Un PNJ a l'epee enchaine le combo du joueur : ses coups portent, et seul le coup final projette. */
    @GameTest(template = "platform", batch = "rpg_npc_melee", timeoutTicks = 75)
    public static void npcSwordUsesSharedBaseStrikes(GameTestHelper h) {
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
        int[] impacts = {0};
        double[] peakRecoil = {0};
        for (int t = 0; t <= 50; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                // The mob has already ticked when the GameTest callback runs.
                // Recul des quatre premiers coups seulement : le cinquieme, coup final, projette.
                if (impacts[0] < CombatStyle.COMBO_LENGTH - 1) {
                    peakRecoil[0] = Math.max(peakRecoil[0], target.getDeltaMovement().horizontalDistance());
                }
                if (target.getHealth() < previous[0]) {
                    impacts[0]++;
                    previous[0] = target.getHealth();
                }
                target.setPos(origin);
                target.setDeltaMovement(Vec3.ZERO);
                target.invulnerableTime = 0;
                if (!CombatEngine.hasActiveStrike(guard)) CombatEngine.pressNpc(guard);
                CombatEngine.tickNpc(guard);
                if (elapsed == 50) {
                    h.assertTrue(impacts[0] >= 4, "Le PNJ doit enchainer ses coups de base : " + impacts[0] + " contacts");
                    // Les coups de base reculent nettement (combats moins statiques), sans atteindre le coup final.
                    h.assertTrue(peakRecoil[0] < 1, "Les coups avant le final ne projettent pas : " + peakRecoil[0]);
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
        Runnable restore = CombatTempoTests.withoutTerrainDamage(h, 145);
        var julius = h.spawn(ModEntities.JULIUS.get(), new BlockPos(2, 2, 4));
        var scout = h.spawn(ModEntities.SCOUT.get(), new BlockPos(7, 2, 4));
        var captain = h.spawn(ModEntities.CAPTAIN.get(), new BlockPos(7, 2, 6));
        captain.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        // Le test porte sur l'engagement et le sort tactique : la patrouille doit tenir assez longtemps face aux
        // coups de l'Empereur-Mage pour qu'il ait a la controler.
        for (var member : new net.minecraft.world.entity.LivingEntity[]{scout, captain}) {
            var health = member.getAttribute(Attributes.MAX_HEALTH);
            health.setBaseValue(health.getBaseValue() * 4);
            member.setHealth(member.getMaxHealth());
        }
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
            restore.run();
        });
    }

    @GameTest(template = "platform", batch = "duel_licht", timeoutTicks = 180)
    public static void lichtAndJuliusDuelAutonomously(GameTestHelper h) {
        var julius = h.spawn(ModEntities.JULIUS.get(), new BlockPos(2, 2, 4));
        var licht = h.spawn(ModEntities.LICHT.get(), new BlockPos(7, 2, 4));
        licht.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(licht.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        // Sans finalizeSpawn, Julius demarrerait a 300 PV sur 616 et se soignerait (Retour du temps) avant le premier coup.
        julius.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(julius.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        h.assertTrue(licht.getMainHandItem().is(ModItems.LICHT_SWORD.get()), "Licht spawns with his custom sword");
        h.assertTrue(RpgDiplomacy.between(julius, licht) == RpgKingdom.Relation.HOSTILE && licht.mayFight(julius)
                && julius.mayFight(licht), "The two factions can fight without a player becoming hostile");
        h.assertTrue(licht.definition().combatMobility() > RpgNpcDefinition.SCOUT.combatMobility(),
                "A legendary NPC closes distance faster than a junior NPC");
        float healthLicht = licht.getHealth();
        float healthJulius = julius.getHealth();
        // Un coup compte meme si un soin le referme ensuite.
        boolean[] hit = new boolean[2];
        h.onEachTick(() -> {
            hit[0] |= licht.getHealth() < healthLicht;
            hit[1] |= julius.getHealth() < healthJulius;
        });
        h.succeedWhen(() -> {
            h.assertTrue(julius.getTarget() == licht && licht.getTarget() == julius, "Both NPCs acquire each other");
            h.assertTrue(hit[0] && hit[1], "Both duelists land damage");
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
            h.assertTrue(scout.position().subtract(start).dot(direction) < 1.52, "The dash must stop on its side of the wall: "
                    + scout.position().subtract(start).dot(direction) + " after a peak of " + maxSpeed[0]);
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

    /**
     * Tous les exploits obtenus, au sommet de la piste : Lucifero joue devient Demon supreme et prend les statistiques
     * du PNJ, sans points a repartir. Il faut bien tous les exploits ; un personnage sans grade plus haut n'en change pas.
     */
    @GameTest(template = "platform")
    public static void allAchievementsUnlockTheCharactersCanonicalPower(GameTestHelper h) {
        ServerPlayer player = player(h);
        ManaData data = ManaCapability.get(player).orElseThrow();
        h.assertTrue(RpgIdentity.create(player, data, RpgCharacters.LUCIFERO.id(), RpgRace.HUMAN, RpgKingdom.SPADE,
                CombatStyle.FISTS), "Player can pick Lucifero");
        h.assertTrue(!RpgConfig.MANUAL_POINTS.get() && !data.rpg().canInvest(RpgStat.MAGIC),
                "No stat points to spend by default");
        data.setLevel(50);
        var all = new net.minecraft.nbt.ListTag();
        for (RpgAchievement achievement : RpgAchievement.values()) {
            if (achievement != RpgAchievement.TRUSTED) all.add(net.minecraft.nbt.StringTag.valueOf(achievement.id()));
        }
        CompoundTag tag = data.rpg().save();
        tag.putString("Rank", RpgRank.WIZARD_KING.id());
        tag.put("Rewarded", all.copy());
        data.rpg().load(tag, data.level());
        RpgProgression.refresh(player, data);
        h.assertTrue(data.rpg().rank() == RpgRank.WIZARD_KING && !data.rpg().allAchievements(),
                "One missing achievement keeps the Wizard King rank: " + data.rpg().rank());
        all.add(net.minecraft.nbt.StringTag.valueOf(RpgAchievement.TRUSTED.id()));
        tag.put("Rewarded", all);
        data.rpg().load(tag, data.level());
        RpgProgression.refresh(player, data);
        h.assertTrue(data.rpg().rank() == RpgRank.SUPREME_DEVIL, "All achievements make Lucifero a Supreme Devil: "
                + data.rpg().rank());
        for (RpgStat stat : RpgStat.values()) {
            h.assertTrue(data.rpg().bonus(stat) >= RpgNpcDefinition.LUCIFERO.bonus(stat) - 1e-9,
                    "The player gets at least the NPC's " + stat.id() + ": " + data.rpg().bonus(stat));
        }
        h.assertTrue(RpgStats.rank(player) == RpgRank.SUPREME_DEVIL, "Combat reads the canonical rank");

        ServerPlayer julius = player(h);
        ManaData juliusData = ManaCapability.get(julius).orElseThrow();
        RpgIdentity.create(julius, juliusData, RpgCharacters.JULIUS.id(), RpgRace.HUMAN, RpgKingdom.CLOVER, CombatStyle.FISTS);
        juliusData.setLevel(50);
        CompoundTag juliusTag = juliusData.rpg().save();
        juliusTag.putString("Rank", RpgRank.WIZARD_KING.id());
        juliusTag.put("Rewarded", all.copy());
        juliusData.rpg().load(juliusTag, 50);
        RpgProgression.refresh(julius, juliusData);
        h.assertTrue(juliusData.rpg().rank() == RpgRank.WIZARD_KING
                        && juliusData.rpg().bonus(RpgStat.MANA) >= RpgNpcDefinition.JULIUS.bonus(RpgStat.MANA) - 1e-9,
                "Julius stays Wizard King and gets the NPC's mana: " + juliusData.rpg().bonus(RpgStat.MANA));
        h.succeed();
    }

    /**
     * Regle generale : la piste de chaque personnage finit a son grade canonique, gagne avec tous les exploits. Yami
     * finit Capitaine et Patry Legendaire, jamais Empereur-Mage ; ils prennent alors les statistiques de leur PNJ.
     */
    @GameTest(template = "platform")
    public static void everyCharacterEndsAtItsCanonicalRank(GameTestHelper h) {
        Object[][] cases = {
                {RpgCharacters.YAMI, RpgRank.VICE_CAPTAIN, RpgNpcDefinition.YAMI},
                {RpgCharacters.PATRY, RpgRank.CAPTAIN, RpgNpcDefinition.PATRY},
                {RpgCharacters.JULIUS, RpgRank.CAPTAIN, RpgNpcDefinition.JULIUS},
                {RpgCharacters.LUCIFERO, RpgRank.WIZARD_KING, RpgNpcDefinition.LUCIFERO},
                {RpgCharacters.NACHT, RpgRank.GRAND, RpgNpcDefinition.NACHT},
        };
        for (Object[] row : cases) {
            var character = (RpgCharacters.Character) row[0];
            var start = (RpgRank) row[1];
            var canon = (RpgNpcDefinition) row[2];
            ServerPlayer player = player(h);
            ManaData data = ManaCapability.get(player).orElseThrow();
            h.assertTrue(RpgIdentity.create(player, data, character.id(), RpgRace.HUMAN, RpgKingdom.CLOVER,
                    CombatStyle.SWORD), "Player can pick " + character.id());
            h.assertTrue(RpgCharacters.canon(character.id()) == canon, "Canonical NPC of " + character.id());
            data.setLevel(50);
            var some = new net.minecraft.nbt.ListTag();
            for (RpgAchievement achievement : RpgAchievement.values()) {
                if (achievement != RpgAchievement.TRUSTED) some.add(net.minecraft.nbt.StringTag.valueOf(achievement.id()));
            }
            CompoundTag tag = data.rpg().save();
            tag.putString("Rank", start.id());
            tag.put("Rewarded", some.copy());
            data.rpg().load(tag, 50);
            h.assertTrue(RpgProgression.nextRank(data.rpg()) == canon.rank(),
                    character.id() + " heads for " + canon.rank() + ", not " + RpgProgression.nextRank(data.rpg()));
            RpgProgression.refresh(player, data);
            h.assertTrue(data.rpg().rank() == start, character.id() + " needs every achievement: " + data.rpg().rank());
            some.add(net.minecraft.nbt.StringTag.valueOf(RpgAchievement.TRUSTED.id()));
            tag.put("Rewarded", some);
            data.rpg().load(tag, 50);
            RpgProgression.refresh(player, data);
            h.assertTrue(data.rpg().rank() == canon.rank() && RpgProgression.nextRank(data.rpg()) == null,
                    character.id() + " ends at " + canon.rank() + ": " + data.rpg().rank());
            h.assertTrue(data.rpg().canonReached() == canon, character.id() + " reaches the NPC's power");
            for (RpgStat stat : RpgStat.values()) {
                h.assertTrue(data.rpg().bonus(stat) >= canon.bonus(stat) - 1e-9,
                        character.id() + " gets at least the NPC's " + stat.id() + ": " + data.rpg().bonus(stat));
            }
        }
        // Une magie sans personnage canonique garde la piste des chevaliers.
        h.assertTrue(RpgCharacters.canon(MagicAttributes.SWORD.id()) == null, "No canonical NPC for a bare magic");
        h.succeed();
    }

    private static ServerPlayer player(GameTestHelper h) {
        return FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "rpg_test"));
    }
}
