package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class CombatTests {
    private CombatTests() {}

    // Lots dedies : en parallele, une cible du test voisin peut se retrouver plus proche que la sienne.
    @GameTest(template = "platform", batch = "combo_fists", timeoutTicks = 55)
    public static void fistComboBuffersFiveImpactsAndLaunches(GameTestHelper h) {
        Cow target = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        target.setNoGravity(true);
        Vec3 mark = target.position();
        ServerPlayer player = player(h, mark);
        long first = h.getTick() + 1;
        float[] expectedLoss = {3.5f, 7.5f, 12, 17, 25};
        // Chaque coup en attente part deux ticks apres le contact du precedent, et la jauge de Tempo
        // raccourcit les suivants : contacts a 3, 9, 15, 21 puis 29 avec les budgets de CombatStyle.
        int[] impactTimes = {3, 9, 15, 21, 29};
        double[] peakRecoil = {0};
        for (int t = 0; t <= 32; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                target.setPos(mark);
                target.setDeltaMovement(Vec3.ZERO);
                if (elapsed == 0 || elapsed == 1 || elapsed == 7 || elapsed == 13 || elapsed == 19) CombatEngine.press(player);
                // The FakePlayer is not attached to the level's player tick list.
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                double recoil = target.getDeltaMovement().horizontalDistance();
                peakRecoil[0] = Math.max(peakRecoil[0], recoil);
                for (int step = 0; step < impactTimes.length; step++) {
                    if (elapsed != impactTimes[step]) continue;
                    h.assertTrue(Math.abs(100 - target.getHealth() - expectedLoss[step]) < .01f,
                            "Combo damage at step " + (step + 1) + " was " + (100 - target.getHealth()));
                    if (step < 4) h.assertTrue(recoil < .35, "Unexpected knockback at step " + (step + 1) + ": " + recoil);
                }
                if (elapsed == 32) {
                    h.assertTrue(peakRecoil[0] > 1, "The finisher must project the target: " + peakRecoil[0]);
                    h.succeed();
                }
            });
        }
    }

    @GameTest(template = "platform", batch = "combo_walls", timeoutTicks = 30)
    public static void fistComboRespectsWalls(GameTestHelper h) {
        Cow target = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        h.setBlock(new BlockPos(4, 2, 3), Blocks.OBSIDIAN);
        h.setBlock(new BlockPos(4, 3, 3), Blocks.OBSIDIAN);
        ServerPlayer player = player(h, target.position());
        CombatEngine.press(player);
        h.runAfterDelay(3, () -> {
            CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
            h.assertTrue(target.getHealth() == target.getMaxHealth(), "Hits must not pass through a wall");
            h.succeed();
        });
    }

    @GameTest(template = "platform", batch = "combo_sword", timeoutTicks = 60)
    public static void swordComboSweepsAndKeepsWeaponDurability(GameTestHelper h) {
        Cow main = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        Cow side = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(6, 2, 3));
        for (Cow target : new Cow[]{main, side}) {
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
            target.setHealth(100);
            target.setNoGravity(true);
        }
        Vec3 mainMark = main.position();
        Vec3 sideMark = side.position();
        ServerPlayer player = player(h, mainMark);
        CombatEngine.changeStyle(player);
        h.assertTrue(CombatEngine.selectedStyle(player) == CombatStyle.SWORD, "Style must be saved on the player");
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        long first = h.getTick() + 1;
        double[] peakRecoil = {0};
        // Contacts a 4, 10, 17, 24 puis 33. La quatrieme pression arrive pendant le quatrieme coup : elle
        // attend son contact au lieu de partir aussitot.
        for (int t = 0; t <= 36; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                main.setPos(mainMark);
                side.setPos(sideMark);
                main.setDeltaMovement(Vec3.ZERO);
                side.setDeltaMovement(Vec3.ZERO);
                if (elapsed == 0 || elapsed == 1 || elapsed == 7 || elapsed == 13 || elapsed == 20) CombatEngine.press(player);
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                // Le Tempo peut avancer le contact du dernier coup : on retient le recul le plus fort.
                peakRecoil[0] = Math.max(peakRecoil[0], main.getDeltaMovement().horizontalDistance());
                if (elapsed == 23) h.assertTrue(side.getHealth() == 100, "First three strikes must be single-target");
                if (elapsed == 24) h.assertTrue(side.getHealth() < 100, "The fourth strike must sweep the side target");
                if (elapsed == 36) {
                    h.assertTrue(peakRecoil[0] > 1.25, "Sword finisher recoil was too small: " + peakRecoil[0]);
                    h.assertTrue(sword.getDamageValue() == 5, "Durability cost must be one per strike: " + sword.getDamageValue());
                    h.succeed();
                }
            });
        }
    }

    @GameTest(template = "platform", batch = "physical_techniques", timeoutTicks = 45)
    public static void barrageHasThreeContactsAndOneWeaponCost(GameTestHelper h) {
        Cow target = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        target.setNoGravity(true);
        Vec3 mark = target.position();
        ServerPlayer player = player(h, mark);
        CombatEngine.selectStyle(player, CombatStyle.SWORD);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        player.setOnGround(true);
        player.setShiftKeyDown(true);
        long first = h.getTick() + 1;
        float[] prior = {100};
        for (int t = 0; t <= 25; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                target.setPos(mark);
                target.setDeltaMovement(Vec3.ZERO);
                if (elapsed == 0 || elapsed == 18) CombatEngine.technique(player);
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                boolean contact = elapsed == 4 || elapsed == 8 || elapsed == 12;
                h.assertTrue(contact ? target.getHealth() < prior[0] : target.getHealth() == prior[0],
                        "Unexpected barrage HP at tick " + elapsed + ": " + target.getHealth());
                prior[0] = target.getHealth();
                if (elapsed == 25) {
                    h.assertTrue(sword.getDamageValue() == 1, "One durability cost for the whole barrage");
                    h.succeed();
                }
            });
        }
    }

    @GameTest(template = "platform", batch = "physical_guard", timeoutTicks = 30)
    public static void guardProtectsOnlyTheFront(GameTestHelper h) {
        var npc = h.spawnWithNoFreeWill(ModEntities.SCOUT.get(), new BlockPos(4, 2, 4));
        var enemy = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 6));
        npc.setTarget(enemy);
        npc.setYRot(0);
        npc.setOnGround(true);
        h.assertTrue(CombatEngine.startNpcAction(npc, CombatAction.GUARD), "Guard accepted on the ground");
        h.runAfterDelay(4, () -> {
            Vec3 pos = npc.position();
            float before = npc.getHealth();
            h.assertTrue(npc.hurt(enemy.damageSources().mobAttack(enemy), 5), "Frontal test hit landed");
            float frontal = before - npc.getHealth();
            npc.setPos(pos);
            npc.setDeltaMovement(Vec3.ZERO);
            npc.invulnerableTime = 0;
            enemy.setPos(pos.add(0, 0, -2));
            before = npc.getHealth();
            h.assertTrue(npc.hurt(enemy.damageSources().mobAttack(enemy), 5), "Rear test hit landed");
            h.assertTrue(frontal > 0 && before - npc.getHealth() > frontal * 1.7,
                    "The same damage must be reduced only from the front: " + frontal + " vs " + (before - npc.getHealth()));
            h.succeed();
        });
    }

    @GameTest(template = "platform", batch = "physical_aerial", timeoutTicks = 35)
    public static void techniqueUsesAirborneStateAndDoesNotRepeatItsContact(GameTestHelper h) {
        Cow target = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        target.setNoGravity(true);
        Vec3 mark = target.position();
        ServerPlayer player = player(h, mark);
        player.moveTo(player.getX(), player.getY() + .6, player.getZ(), 0, 0);
        player.setOnGround(false);
        player.setDeltaMovement(0, -.3, 0);
        CombatEngine.technique(player);
        h.assertTrue(player.getDeltaMovement().y <= -.85, "A falling technique initiates the dive movement");
        long first = h.getTick();
        float max = target.getHealth();
        float[] afterImpact = {max};
        for (int t = 1; t <= 17; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                target.setPos(mark);
                target.setDeltaMovement(Vec3.ZERO);
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                if (elapsed < 7) h.assertTrue(target.getHealth() == max, "Dive contact must wait for its impact frame");
                if (elapsed == 7) {
                    afterImpact[0] = target.getHealth();
                    h.assertTrue(afterImpact[0] < max && target.getDeltaMovement().y > .19, "A dive hits and projects upward");
                }
                if (elapsed == 17) {
                    h.assertTrue(afterImpact[0] == target.getHealth(), "A dive resolves a single contact");
                    h.succeed();
                }
            });
        }
    }

    @GameTest(template = "platform", batch = "physical_autonomous_duel", timeoutTicks = 170)
    public static void cloverAndSpadeDuelWithoutPlayerTargeting(GameTestHelper h) {
        CombatTempoTests.encloseArena(h);
        var knight = h.spawn(ModEntities.CLOVER_KNIGHT.get(), new BlockPos(3, 2, 3));
        var scout = h.spawn(ModEntities.SCOUT.get(), new BlockPos(7, 2, 3));
        knight.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        float knightHealth = knight.getHealth();
        float scoutHealth = scout.getHealth();
        h.succeedWhen(() -> {
            h.assertTrue(knight.getTarget() == scout && scout.getTarget() == knight,
                    "The basic faction NPCs must acquire each other directly");
            h.assertTrue(knight.getHealth() < knightHealth && scout.getHealth() < scoutHealth,
                    "Both factions must land physical hits without player input");
            knight.discard();
            scout.discard();
        });
    }

    private static ServerPlayer player(GameTestHelper h, Vec3 target) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "CombatTest"));
        Vec3 pos = h.absoluteVec(new Vec3(4.5, 2, 2.55));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.add(0, 1.2, 0));
        return player;
    }
}
