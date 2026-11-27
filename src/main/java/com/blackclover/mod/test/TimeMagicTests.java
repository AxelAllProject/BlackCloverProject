package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.time.TimeState;
import com.blackclover.mod.magic.time.TimeStop;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Tests en jeu des sorts de Julius (lances par `gradlew runGameTestServer`).
 * Ils verifient reellement que le gel, les degats, le renvoi, le soin et la restauration s'appliquent.
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public class TimeMagicTests {

    private static ServerPlayer julius(GameTestHelper h, BlockPos at) {
        // makeMockServerPlayerInLevel plante sous Forge 1.20.1 (connexion sans canal) : on utilise un FakePlayer
        ServerPlayer p = net.minecraftforge.common.util.FakePlayerFactory.get(h.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "Julius" + (int) (Math.random() * 1000)));
        Vec3 v = h.absoluteVec(Vec3.atBottomCenterOf(at));
        p.moveTo(v.x, v.y, v.z, 0, 0); // teleportTo passe par la connexion, ignoree par le FakePlayer
        ManaData d = ManaCapability.get(p).orElseThrow();
        d.setAttribute(MagicAttributes.TIME.id());
        d.setLevel(10);
        d.setMana(d.maxMana());
        p.getInventory().add(GrimoireItem.create(MagicAttributes.TIME));
        return p;
    }

    private static Spell spell(String id) {
        return MagicAttributes.TIME.spells().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
    }

    private static boolean cast(ServerPlayer p, String id, float charge) {
        ManaData d = ManaCapability.get(p).orElseThrow();
        return spell(id).cast(p, new SpellContext(d, charge, d.level()));
    }

    private static Zombie zombie(GameTestHelper h, BlockPos at) {
        Zombie z = h.spawn(EntityType.ZOMBIE, at);
        z.setNoAi(false);
        return z;
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void chronoStasisFreezesTarget(GameTestHelper h) {
        ServerPlayer p = julius(h, new BlockPos(4, 2, 1));
        Zombie z = zombie(h, new BlockPos(4, 2, 6));
        p.lookAt(EntityAnchorArgument.Anchor.EYES, z.getEyePosition());
        h.assertTrue(cast(p, "chrono_stasis", 0f), "Chrono Stasis n'a pas ete lance");
        h.assertTrue(TimeStop.isFrozen(z), "Le zombie n'est pas fige");
        Vec3 pos = z.position();
        h.runAfterDelay(30, () -> {
            h.assertTrue(z.position().distanceTo(pos) < 0.01, "Le zombie fige a bouge");
            h.assertTrue(ManaCapability.get(p).orElseThrow().storedTime() > 0, "Pas de temps stocke gagne");
            h.succeed();
        });
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void acceleratedAgingDamagesTarget(GameTestHelper h) {
        ServerPlayer p = julius(h, new BlockPos(4, 2, 1));
        Zombie z = zombie(h, new BlockPos(4, 2, 4));
        z.setNoAi(true);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, z.getEyePosition());
        float before = z.getHealth();
        h.assertTrue(cast(p, "accelerated_aging", 0f), "Vieillissement accelere n'a pas ete lance");
        h.runAfterDelay(110, () -> {
            h.assertTrue(!z.isAlive() || z.getHealth() < before, "Aucun degat : vie " + z.getHealth() + " / " + before);
            h.succeed();
        });
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void juliusBossFreezesItsTarget(GameTestHelper h) {
        com.blackclover.mod.entity.JuliusBossEntity boss = h.spawn(com.blackclover.mod.registry.ModEntities.JULIUS.get(), new BlockPos(4, 2, 3));
        Zombie z = zombie(h, new BlockPos(4, 2, 7));
        z.setNoAi(true);
        boss.setTarget(z);
        h.assertTrue(boss.getHealth() == 300f, "Vie du boss inattendue : " + boss.getHealth());
        var clip = h.getLevel().clip(new net.minecraft.world.level.ClipContext(boss.getEyePosition(), z.getEyePosition(),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, boss));
        BlackClover.LOGGER.info("[Diag] Test boss : yeux {} -> {}, clip {} a {} ({})", boss.getEyePosition(), z.getEyePosition(),
                clip.getType(), clip.getBlockPos(), h.getLevel().getBlockState(clip.getBlockPos()));
        StringBuilder col = new StringBuilder();
        for (int y = -1; y <= 3; y++) {
            BlockPos rel = new BlockPos(4, y, 3);
            col.append(" y").append(y).append("(abs ").append(h.absolutePos(rel).getY()).append(")=")
                    .append(h.getLevel().getBlockState(h.absolutePos(rel)).getBlock().getName().getString());
        }
        BlackClover.LOGGER.info("[Diag] Test boss : colonne{} | pieds boss {} zombie {}", col, boss.getY(), z.getY());
        h.succeedWhen(() -> {
            boss.setTarget(z);
            h.assertTrue(TimeStop.isFrozen(z), "Le boss n'a pas encore fige sa cible");
        });
    }

    @GameTest(template = "platform", timeoutTicks = 60)
    public static void spellDamageIsNotReinforced(GameTestHelper h) {
        ServerPlayer p = julius(h, new BlockPos(4, 2, 1));
        Zombie z = zombie(h, new BlockPos(4, 2, 4));
        z.setNoAi(true);
        float before = z.getHealth();
        int stored = ManaCapability.get(p).orElseThrow().storedTime();
        com.blackclover.mod.magic.SpellUtil.hurt(z, p, 3f, "Test degats de sort");
        h.assertTrue(Math.abs((before - z.getHealth()) - 3f) < 0.01f, "Degats de sort modifies : " + (before - z.getHealth()));
        h.assertTrue(ManaCapability.get(p).orElseThrow().storedTime() == stored, "Un sort a declenche le Mana Reinforcement");
        h.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void acceleratedReturnRelaunchesArrow(GameTestHelper h) {
        ServerPlayer p = julius(h, new BlockPos(4, 2, 1));
        Zombie z = zombie(h, new BlockPos(4, 2, 7));
        z.setNoAi(true);
        Level level = h.getLevel();
        Arrow arrow = new Arrow(level, h.absoluteVec(new Vec3(4.5, 2.5, 3.5)).x, h.absoluteVec(new Vec3(4.5, 2.5, 3.5)).y, h.absoluteVec(new Vec3(4.5, 2.5, 3.5)).z);
        arrow.setDeltaMovement(0, 0, -1);
        level.addFreshEntity(arrow);
        TimeStop.freeze(arrow, 200, p);
        h.assertTrue(TimeStop.isFrozen(arrow), "La fleche n'est pas figee");
        p.lookAt(EntityAnchorArgument.Anchor.EYES, z.getEyePosition());
        h.assertTrue(cast(p, "accelerated_return", 1f), "Renvoi accelere n'a pas ete lance");
        h.assertFalse(TimeStop.isFrozen(arrow), "La fleche est restee figee");
        h.assertTrue(arrow.getDeltaMovement().length() > 2.0, "Fleche trop lente : " + arrow.getDeltaMovement().length());
        h.assertTrue(arrow.getDeltaMovement().z > 0, "La fleche ne repart pas vers la cible");
        h.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void grigoraCatchesArrow(GameTestHelper h) {
        ServerPlayer p = julius(h, new BlockPos(4, 2, 4));
        h.assertTrue(cast(p, "chrono_stasis_grigora", 0f), "Grigora n'a pas ete lance");
        // Le FakePlayer n'est pas tick par le monde : on appelle le tick de l'attribut a la main
        h.onEachTick(() -> MagicAttributes.TIME.onPlayerTick(p, ManaCapability.get(p).orElseThrow()));
        Level level = h.getLevel();
        Vec3 start = h.absoluteVec(new Vec3(4.5, 2.5, 8.0));
        Arrow arrow = new Arrow(level, start.x, start.y, start.z);
        arrow.setDeltaMovement(0, 0, -0.6);
        level.addFreshEntity(arrow);
        h.succeedWhen(() -> h.assertTrue(TimeStop.isFrozen(arrow), "La fleche n'a pas ete attrapee"));
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void timeReversalHeals(GameTestHelper h) {
        ServerPlayer p = julius(h, new BlockPos(4, 2, 4));
        ManaCapability.get(p).orElseThrow().setStoredTime(100);
        p.setHealth(20);
        for (int i = 0; i < 10; i++) TimeState.of(p.getUUID()).recordHealth(20);
        p.setHealth(4);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, p.getEyePosition().add(0, 5, 0)); // vise le ciel : se soigne lui-meme
        h.assertTrue(cast(p, "time_reversal", 0f), "Inversion temporelle n'a pas ete lancee");
        h.assertTrue(p.getHealth() >= 19.9f, "Vie non rembobinee : " + p.getHealth());
        h.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 100)
    public static void chronoAnastasisRestoresBlocks(GameTestHelper h) {
        ServerPlayer p = julius(h, new BlockPos(1, 2, 1));
        BlockPos target = new BlockPos(5, 1, 5);
        for (int x = 4; x <= 6; x++) for (int z = 4; z <= 6; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE_BRICKS);
        Vec3 c = h.absoluteVec(Vec3.atCenterOf(target));
        h.getLevel().explode(null, c.x, c.y, c.z, 3f, Level.ExplosionInteraction.TNT);
        h.assertBlockNotPresent(Blocks.STONE_BRICKS, target);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(Vec3.atBottomCenterOf(target)));
        h.assertTrue(cast(p, "chrono_anastasis", 0f), "Chrono Anastasis n'a pas ete lance");
        h.assertBlockPresent(Blocks.STONE_BRICKS, target);
        h.succeed();
    }
}
