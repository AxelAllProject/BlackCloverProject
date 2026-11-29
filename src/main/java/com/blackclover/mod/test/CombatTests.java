package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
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

    @GameTest(template = "platform", timeoutTicks = 55)
    public static void fistComboBuffersFiveImpactsAndLaunches(GameTestHelper h) {
        Cow target = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        target.setNoGravity(true);
        Vec3 mark = target.position();
        ServerPlayer player = player(h, mark);
        long first = h.getTick() + 1;
        float[] expectedLoss = {3.5f, 7.5f, 12, 17, 25};
        int[] impactTimes = {2, 8, 15, 20, 27};
        for (int t = 0; t <= 32; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                target.setPos(mark);
                target.setDeltaMovement(Vec3.ZERO);
                if (elapsed == 0 || elapsed == 1 || elapsed == 7 || elapsed == 13 || elapsed == 19) CombatEngine.press(player);
                // The FakePlayer is not attached to the level's player tick list.
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                for (int step = 0; step < impactTimes.length; step++) {
                    if (elapsed != impactTimes[step]) continue;
                    h.assertTrue(Math.abs(100 - target.getHealth() - expectedLoss[step]) < .01f,
                            "Combo damage at step " + (step + 1) + " was " + (100 - target.getHealth()));
                    double recoil = target.getDeltaMovement().horizontalDistance();
                    h.assertTrue(step == 4 ? recoil > 1 : recoil < .35, "Unexpected knockback at step " + (step + 1) + ": " + recoil);
                }
                if (elapsed == 32) h.succeed();
            });
        }
    }

    @GameTest(template = "platform", timeoutTicks = 30)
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

    @GameTest(template = "platform", timeoutTicks = 55)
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
        for (int t = 0; t <= 32; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                main.setPos(mainMark);
                side.setPos(sideMark);
                main.setDeltaMovement(Vec3.ZERO);
                side.setDeltaMovement(Vec3.ZERO);
                if (elapsed == 0 || elapsed == 1 || elapsed == 7 || elapsed == 13 || elapsed == 19) CombatEngine.press(player);
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                if (elapsed == 19) h.assertTrue(side.getHealth() == 100, "First three strikes must be single-target");
                if (elapsed == 20) h.assertTrue(side.getHealth() < 100, "The fourth strike must sweep the side target");
                if (elapsed == 27) h.assertTrue(main.getDeltaMovement().horizontalDistance() > 1.25, "Sword finisher recoil was too small");
                if (elapsed == 32) {
                    h.assertTrue(sword.getDamageValue() == 5, "Durability cost must be one per strike: " + sword.getDamageValue());
                    h.succeed();
                }
            });
        }
    }

    private static ServerPlayer player(GameTestHelper h, Vec3 target) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "CombatTest"));
        Vec3 pos = h.absoluteVec(new Vec3(4.5, 2, 2.55));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.add(0, 1.2, 0));
        return player;
    }
}
