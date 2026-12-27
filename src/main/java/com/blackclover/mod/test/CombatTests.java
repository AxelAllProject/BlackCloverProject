package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.config.BCConfig;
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
    /** Les coups de base s'alternent sans fin (le quatrieme repart sur le premier) et ne projettent pas. */
    @GameTest(template = "platform", batch = "combo_fists", timeoutTicks = 55)
    public static void baseStrikesAlternateWithoutLaunching(GameTestHelper h) {
        Cow target = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        target.setNoGravity(true);
        Vec3 mark = target.position();
        ServerPlayer player = player(h, mark);
        long first = h.getTick() + 1;
        double expected = 0;
        for (int step = 0; step < 4; step++) expected += CombatStyle.FISTS.strike(step % CombatStyle.COMBO_LENGTH).damage();
        double total = expected * BCConfig.COMBAT_DAMAGE.get();
        double[] peakRecoil = {0};
        for (int t = 0; t <= 42; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                target.setPos(mark);
                target.setDeltaMovement(Vec3.ZERO);
                target.invulnerableTime = 0;
                if (elapsed % 10 == 0 && elapsed < 40) CombatEngine.press(player);
                // The FakePlayer is not attached to the level's player tick list.
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                peakRecoil[0] = Math.max(peakRecoil[0], target.getDeltaMovement().horizontalDistance());
                if (elapsed == 42) {
                    h.assertTrue(Math.abs(100 - target.getHealth() - total) < .01,
                            "Quatre coups de base : " + (100 - target.getHealth()) + " au lieu de " + total);
                    // Un coup de base recule nettement (combats moins statiques), sans atteindre le coup final.
                    h.assertTrue(peakRecoil[0] < 1 && target.getDeltaMovement().y <= 0,
                            "Un coup de base ne projette pas : " + peakRecoil[0]);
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

    /** A l'epee, le quatrieme coup du combo (circulaire) balaie deux cibles ; chaque coup use l'arme une fois. */
    @GameTest(template = "platform", batch = "combo_sword", timeoutTicks = 70)
    public static void swordComboSweepsOnItsFourthStrike(GameTestHelper h) {
        Cow main = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        Cow side = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(6, 2, 4));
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
        for (int t = 0; t <= 50; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                main.setPos(mainMark);
                side.setPos(sideMark);
                main.setDeltaMovement(Vec3.ZERO);
                side.setDeltaMovement(Vec3.ZERO);
                main.invulnerableTime = 0;
                side.invulnerableTime = 0;
                if (elapsed == 0 || elapsed == 11 || elapsed == 22 || elapsed == 36) CombatEngine.press(player);
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                if (elapsed == 35) h.assertTrue(side.getHealth() == 100, "Les trois premiers coups touchent une cible");
                if (elapsed == 50) {
                    h.assertTrue(side.getHealth() < 100, "Le coup circulaire balaie la cible de cote");
                    h.assertTrue(sword.getDamageValue() == 4, "Une usure par coup : " + sword.getDamageValue());
                    h.succeed();
                }
            });
        }
    }

    /** L'Assaut porte quatre contacts, use l'arme une fois et projette au coup final. */
    @GameTest(template = "platform", batch = "physical_techniques", timeoutTicks = 50)
    public static void assaultHasFourContactsAndLaunchesAtTheEnd(GameTestHelper h) {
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
        int[] contacts = java.util.Arrays.stream(CombatAction.ASSAULT.technique(CombatStyle.SWORD).contacts())
                .map(CombatEngine::paced).toArray();
        int last = contacts[contacts.length - 1];
        long first = h.getTick() + 1;
        float[] prior = {100};
        for (int t = 0; t <= last + 4; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                target.setPos(mark);
                target.setDeltaMovement(Vec3.ZERO);
                player.setOnGround(true);
                if (elapsed == 0) CombatEngine.technique(player);
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                boolean contact = java.util.Arrays.stream(contacts).anyMatch(c -> c == elapsed);
                h.assertTrue(contact ? target.getHealth() < prior[0] : target.getHealth() == prior[0],
                        "PV inattendus au tick " + elapsed + " : " + target.getHealth());
                prior[0] = target.getHealth();
                if (elapsed < last) h.assertTrue(target.getDeltaMovement().y <= .05, "Seul le coup final projette");
                if (elapsed == last) h.assertTrue(target.getDeltaMovement().y > .2, "Le coup final projette la cible");
                if (elapsed == last + 4) {
                    h.assertTrue(sword.getDamageValue() == 1, "Une seule usure pour tout l'Assaut");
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

    /** La Projection attend son contact, projette une fois et ne repete pas son contact. */
    @GameTest(template = "platform", batch = "physical_projection", timeoutTicks = 35)
    public static void projectionLaunchesOnce(GameTestHelper h) {
        Cow target = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(4, 2, 4));
        target.setNoGravity(true);
        Vec3 mark = target.position();
        ServerPlayer player = player(h, mark);
        player.setOnGround(true);
        CombatEngine.projection(player);
        int contact = CombatEngine.paced(CombatAction.PROJECTION.technique(CombatStyle.FISTS).impactTick());
        long first = h.getTick();
        float max = target.getHealth();
        float[] afterImpact = {max};
        for (int t = 1; t <= contact + 10; t++) {
            int elapsed = t;
            h.runAtTickTime(first + t, () -> {
                target.setPos(mark);
                target.setDeltaMovement(Vec3.ZERO);
                player.setOnGround(true);
                CombatEngine.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
                if (elapsed < contact) h.assertTrue(target.getHealth() == max, "La Projection attend son contact");
                if (elapsed == contact) {
                    afterImpact[0] = target.getHealth();
                    h.assertTrue(afterImpact[0] < max && target.getDeltaMovement().y > .19, "La Projection touche et projette");
                }
                if (elapsed == contact + 10) {
                    h.assertTrue(afterImpact[0] == target.getHealth(), "Un seul contact");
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
                    "Both factions must land physical hits without player input: knight " + knight.getHealth() + "/"
                            + knightHealth + ", scout " + scout.getHealth() + "/" + scoutHealth);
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
