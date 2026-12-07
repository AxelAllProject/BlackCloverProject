package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.time.TimeState;
import com.blackclover.mod.magic.time.TimeStop;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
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

    private static ServerPlayer trackedJulius(GameTestHelper h, BlockPos at) {
        ServerPlayer player = julius(h, at);
        h.assertTrue(h.getLevel().addFreshEntity(player), "Le lanceur doit etre suivi pour les impacts differes");
        return player;
    }

    @GameTest(template = "platform", batch = "offensive_volley", timeoutTicks = 80)
    public static void chronoBarrageHoldsTwoOrbsUntilRelease(GameTestHelper h) {
        ServerPlayer p = trackedJulius(h, new BlockPos(4, 2, 1));
        ManaData data = ManaCapability.get(p).orElseThrow();
        data.cycle(MagicAttributes.TIME.spells().indexOf(spell("condensed_time")));
        data.setStoredTime(100);
        for (int x = 2; x <= 6; x++) {
            for (int y = 1; y <= 4; y++) h.setBlock(new BlockPos(x, y, 5), Blocks.OBSIDIAN);
        }
        p.lookAt(EntityAnchorArgument.Anchor.EYES, h.absoluteVec(new Vec3(4.5, 3.15, 5.5)));
        SpellCaster.onCastPressed(p);
        SpellCaster.onCastPressed(p);
        AABB area = p.getBoundingBox().inflate(6);
        h.runAfterDelay(5, () -> {
            var held = h.getLevel().getEntitiesOfClass(TimeEffectEntity.class, area,
                    effect -> effect.isHeldOrb() && effect.attachedId() == p.getId());
            h.assertTrue(held.size() == 2 && held.stream().map(TimeEffectEntity::kind).distinct().count() == 2,
                    "Une sphère doit rester attachée à chaque main pendant la charge");
            h.assertTrue(h.getLevel().getEntitiesOfClass(TimeEffectEntity.class, area,
                    effect -> effect.kind() == TimeEffectEntity.Kind.OFFENSIVE_ORB).isEmpty(),
                    "Le sort part avant le relâchement");
            SpellCaster.onCastReleased(p);
            h.assertTrue(data.storedTime() == 90, "Le relâchement doit payer le coût de Barrage");
        });
        h.runAfterDelay(7, () -> {
            h.assertTrue(h.getLevel().getEntitiesOfClass(TimeEffectEntity.class, area,
                    effect -> effect.isHeldOrb() && effect.attachedId() == p.getId()).isEmpty(),
                    "Les sphères sont restées en main après le tir");
            var volley = h.getLevel().getEntitiesOfClass(TimeEffectEntity.class, area,
                    effect -> effect.kind() == TimeEffectEntity.Kind.CHRONO_IMPACT);
            h.assertTrue(volley.size() == 2,
                    "Deux impacts attendus au mur dès le relâchement, trouvés : " + volley.size());
            p.discard();
            h.succeed();
        });
    }

    @GameTest(template = "platform", timeoutTicks = 80)
    public static void chronoBurstHitsInsideSphereOnly(GameTestHelper h) {
        ServerPlayer p = julius(h, new BlockPos(1, 2, 1));
        Zombie close = zombie(h, new BlockPos(3, 2, 1));
        Zombie outside = zombie(h, new BlockPos(7, 2, 7));
        close.setNoAi(true);
        outside.setNoAi(true);
        float before = outside.getHealth();
        Vec3 origin = p.position();
        float casterHealth = p.getHealth();
        h.assertTrue(cast(p, "chrono_burst", 0f), "Chrono Burst doit partir");
        h.assertTrue(close.getHealth() < close.getMaxHealth() || close.isDeadOrDying(), "La cible proche a ete ignoree");
        h.assertTrue(outside.getHealth() == before, "La cible dans le coin hors sphere a ete touchee");
        h.assertTrue(p.position().equals(origin) && p.getHealth() == casterHealth, "Le lanceur est touche par son explosion");
        h.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 80)
    public static void chronoBlastStopsAtWall(GameTestHelper h) {
        ServerPlayer p = trackedJulius(h, new BlockPos(4, 2, 1));
        Zombie z = zombie(h, new BlockPos(4, 2, 6));
        z.setNoAi(true);
        for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(4, y, 4), Blocks.OBSIDIAN);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, z.getEyePosition());
        h.assertTrue(cast(p, "chrono_blast", 0f), "Chrono Blast doit partir");
        h.runAfterDelay(2, () -> {
            p.discard();
            h.assertTrue(z.getHealth() == z.getMaxHealth(), "Le projectile ou son souffle a traverse le mur");
            var wall = h.absolutePos(new BlockPos(4, 3, 4));
            h.assertTrue(h.getLevel().getEntitiesOfClass(TimeEffectEntity.class, new AABB(wall).inflate(1),
                    e -> e.kind() == TimeEffectEntity.Kind.CHRONO_IMPACT).stream()
                    .anyMatch(e -> e.distanceToSqr(Vec3.atCenterOf(wall)) < 4),
                    "L'impact magique n'a pas eu lieu devant l'obstacle");
            h.succeed();
        });
    }

    @GameTest(template = "platform", batch = "offensive_terrain", timeoutTicks = 180)
    public static void chronoCataclysmRespectsGameruleAndAnastasisRestores(GameTestHelper h) {
        ServerPlayer p = trackedJulius(h, new BlockPos(4, 2, 1));
        BlockPos impact = new BlockPos(4, 2, 5);
        BlockPos deepBlock = new BlockPos(4, 0, 5);
        BlockPos protectedBlock = new BlockPos(5, 2, 5);
        h.setBlock(impact, Blocks.STONE);
        h.setBlock(deepBlock, Blocks.STONE);
        h.setBlock(protectedBlock, Blocks.CHEST);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(h.absolutePos(impact)));
        var rule = h.getLevel().getGameRules().getRule(BCGameRules.SPELL_DESTRUCTION);
        boolean previous = rule.get();
        rule.set(false, h.getLevel().getServer());
        h.assertTrue(cast(p, "chrono_cataclysm", 1f), "La gamerule ne doit pas bloquer le sort");
        h.runAfterDelay(10, () -> {
            h.assertBlockPresent(Blocks.STONE, impact);
            rule.set(true, h.getLevel().getServer());
            h.assertTrue(cast(p, "chrono_cataclysm", 1f), "Cataclysm doit partir avec destruction");
        });
        h.runAfterDelay(12, () -> {
            rule.set(previous, h.getLevel().getServer());
            h.assertBlockNotPresent(Blocks.STONE, impact);
            h.assertBlockNotPresent(Blocks.STONE, deepBlock);
            h.assertBlockPresent(Blocks.CHEST, protectedBlock);
            var block = h.absolutePos(impact);
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,
                    new AABB(block).inflate(10)).isEmpty(), "Le cratere restaurable produit des objets");
            // Aim at a resistant marker so the rewind is centered near the crater.
            h.setBlock(new BlockPos(4, 3, 6), Blocks.OBSIDIAN);
            p.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(h.absolutePos(new BlockPos(4, 3, 6))));
            h.assertTrue(cast(p, "chrono_anastasis", 1f), "Anastasis doit partir");
            h.assertBlockPresent(Blocks.STONE, impact);
            h.assertBlockPresent(Blocks.STONE, deepBlock);
            p.discard();
            h.succeed();
        });
    }

    /** Chrono Stasis charge remplace l'ancien Time Stop : il fige la zone, cibles et projectiles. */
    @GameTest(template = "platform", batch = "time_stop", timeoutTicks = 100)
    public static void chargedStasisFreezesEnemiesAndProjectiles(GameTestHelper h) {
        ServerPlayer p = julius(h, new BlockPos(4, 2, 2));
        Zombie z = zombie(h, new BlockPos(4, 2, 6));
        var level = h.getLevel();
        Vec3 point = h.absoluteVec(new Vec3(3, 3, 6));
        Arrow arrow = new Arrow(EntityType.ARROW, level);
        arrow.setPos(point);
        arrow.setOwner(z);
        arrow.setDeltaMovement(0, 0, -0.8);
        level.addFreshEntity(arrow);
        h.assertTrue(cast(p, "chrono_stasis", 1f), "Chrono Stasis charge doit partir");
        h.assertTrue(TimeStop.isFrozen(z) && TimeStop.isFrozen(arrow), "La cible ou le projectile a echappe au gel");
        h.assertTrue(!TimeStop.isFrozen(p), "Le lanceur ne doit pas etre fige");
        h.runAfterDelay(12, () -> {
            h.assertTrue(arrow.position().distanceToSqr(point) < 0.0001, "Le projectile fige a continue sa trajectoire");
            h.succeed();
        });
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
        z.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(160);
        z.setHealth(160);
        // Comme en jeu (oeuf, /summon) : sans finalizeSpawn, Julius demarrerait a 300 PV sur 616 et se soignerait d'abord.
        boss.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(boss.blockPosition()),
                net.minecraft.world.entity.MobSpawnType.SPAWN_EGG, null, null);
        boss.setTarget(z);
        h.assertTrue(boss.getHealth() == boss.getMaxHealth() && boss.getMaxHealth() >= 600,
                "Vie du boss inattendue : " + boss.getHealth() + "/" + boss.getMaxHealth());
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
            h.assertTrue(TimeStop.isFrozen(z), "Le boss n'a pas encore fige sa cible (zombie " + Math.round(z.getHealth())
                    + " PV, vivant " + z.isAlive() + ")");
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

    /** Relachement du sort fusionne : la fleche attrapee repart vers la cible, accélérée. */
    @GameTest(template = "platform", timeoutTicks = 100)
    public static void grigoraReleaseRelaunchesArrow(GameTestHelper h) {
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
        h.assertTrue(cast(p, "chrono_stasis_grigora", 1f), "L'accélération inverse n'a pas ete lancee");
        h.assertFalse(TimeStop.isFrozen(arrow), "La fleche est restee figee");
        h.assertTrue(arrow.getDeltaMovement().length() > 2.0, "Fleche trop lente : " + arrow.getDeltaMovement().length());
        h.assertTrue(arrow.getDeltaMovement().z > 0, "La fleche ne repart pas vers la cible");
        h.succeed();
    }

    /** Maintien du sort fusionne : la posture de prevision attrape la fleche qui arrive. */
    @GameTest(template = "platform", timeoutTicks = 100)
    public static void grigoraHoldCatchesArrow(GameTestHelper h) {
        ServerPlayer p = julius(h, new BlockPos(4, 2, 4));
        Spell grigora = spell("chrono_stasis_grigora");
        grigora.startCharge(p);
        // Le FakePlayer n'est pas tick par le monde : on appelle le tick de charge a la main
        h.onEachTick(() -> {
            ManaData data = ManaCapability.get(p).orElseThrow();
            grigora.chargeTick(p, new SpellContext(data, .5f, data.level()));
        });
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
