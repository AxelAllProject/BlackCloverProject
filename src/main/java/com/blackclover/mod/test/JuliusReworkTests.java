package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class JuliusReworkTests {
    private JuliusReworkTests() {}

    @GameTest(template = "platform", batch = "julius_step")
    public static void chronoStepClimbsAndRespectsLowCeilings(GameTestHelper h) {
        var julius = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(2, 2, 4));
        var target = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(7, 5, 4));
        var step = spell("time_acceleration");
        Vec3 start = julius.position();
        for (int x = 2; x <= 4; x++) {
            for (int z = 2; z <= 6; z++) h.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
        }
        step.castNpc(julius, target);
        h.assertTrue(julius.getY() < start.y + .5, "Chrono Step must not cross the ceiling");
        julius.setPos(start.x, start.y, start.z);
        for (int x = 2; x <= 4; x++) {
            for (int z = 2; z <= 6; z++) h.setBlock(new BlockPos(x, 4, z), Blocks.AIR);
        }
        h.assertTrue(step.castNpc(julius, target), "An open aerial flank should allow Chrono Step");
        h.assertTrue(julius.getY() > start.y + 2 && julius.distanceTo(target) < 4,
                "Chrono Step must gain altitude and reach a flank");
        h.succeed();
    }

    @GameTest(template = "platform", batch = "julius_reserve")
    public static void stasisFundsRecovery(GameTestHelper h) {
        var julius = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(4, 2, 3));
        var target = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 7));
        var recovery = spell("time_reversal");
        julius.setHealth(60);
        h.assertTrue(recovery.castNpc(julius, target), "Julius should start with one recovery");
        h.assertFalse(recovery.castNpc(julius, target), "Recovery must consume the reserve");
        h.assertTrue(spell("chrono_stasis").castNpc(julius, target) && TimeStop.isFrozen(target),
                "Chrono Stasis must immobilize its target");
        h.assertTrue(julius.hasStoredTime(8), "Chrono Stasis must store time");
        h.assertFalse(recovery.castNpc(julius, target), "One target must not fund a full recovery");
        h.succeed();
    }

    @GameTest(template = "platform", batch = "julius_rewind")
    public static void anastasisDissolvesIncomingHostileProjectiles(GameTestHelper h) {
        var julius = h.spawn(ModEntities.JULIUS.get(), new BlockPos(4, 2, 3));
        var target = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 7));
        julius.setTarget(target);
        julius.setHealth(60);
        h.assertTrue(spell("chrono_anastasis").castNpc(julius, target), "Anastasis should open at low health");
        h.runAfterDelay(6, () -> {
            var origin = h.absoluteVec(new Vec3(2, 2.75, 6));
            var hostile = new Arrow(h.getLevel(), origin.x, origin.y, origin.z);
            hostile.setOwner(target);
            h.getLevel().addFreshEntity(hostile);
            var friendly = new Arrow(h.getLevel(), origin.x, origin.y, origin.z);
            friendly.setOwner(julius);
            h.getLevel().addFreshEntity(friendly);
            h.runAfterDelay(3, () -> {
                h.assertTrue(hostile.isRemoved(), "Anastasis must remain active after the cast");
                h.assertFalse(friendly.isRemoved(), "Anastasis must preserve Julius's projectiles");
                h.succeed();
            });
        });
    }

    @GameTest(template = "platform", batch = "julius_forecast")
    public static void grigoraCatchesThreatButIgnoresMiss(GameTestHelper h) {
        var julius = h.spawn(ModEntities.JULIUS.get(), new BlockPos(4, 2, 3));
        var target = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 7));
        julius.setTarget(target);
        h.runAfterDelay(4, () -> {
            Vec3 center = julius.getBoundingBox().getCenter();
            var threat = incomingArrow(h, target, center.add(0, 0, 2.5));
            var miss = incomingArrow(h, target, center.add(-1.7, 0, 2.5));
            h.runAfterDelay(2, () -> {
                h.assertTrue(TimeStop.isFrozen(threat) || threat.getOwner() == julius,
                        "A projectile on a collision course should be intercepted or already returned");
                h.assertFalse(TimeStop.isFrozen(miss), "A near miss should keep moving");
                h.succeed();
            });
        });
    }

    @GameTest(template = "platform", batch = "julius_cataclysm")
    public static void cataclysmRequiresReserveAndTelegraphs(GameTestHelper h) {
        var julius = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(0, 2, 1));
        var target = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(8, 2, 7));
        julius.setTarget(target);
        var cataclysm = spell("chrono_cataclysm");
        h.assertFalse(cataclysm.castNpc(julius, target), "The opening reserve cannot fund Cataclysm");
        julius.storeTime(10);
        h.assertTrue(cataclysm.castNpc(julius, target), "A full reserve should start charging Cataclysm");
        h.assertFalse(julius.hasStoredTime(1), "A queued Cataclysm must consume its reserve once");
        h.assertTrue(hasEffect(h, julius.position(), TimeEffectEntity.Kind.CHRONO_CHARGE), "A major cast must show its charge");
        h.assertFalse(hasEffect(h, target.position(), TimeEffectEntity.Kind.CHRONO_CATACLYSM), "The impact must wait for the charge");
        h.runAfterDelay(22, () -> {
            h.assertTrue(hasEffect(h, target.position(), TimeEffectEntity.Kind.CHRONO_CATACLYSM),
                    "Cataclysm must produce a major impact after being telegraphed");
            h.succeed();
        });
    }

    private static Arrow incomingArrow(GameTestHelper h, net.minecraft.world.entity.LivingEntity owner, Vec3 origin) {
        var arrow = new Arrow(h.getLevel(), origin.x, origin.y, origin.z);
        arrow.setOwner(owner);
        arrow.setNoGravity(true);
        arrow.setDeltaMovement(0, 0, -1);
        h.getLevel().addFreshEntity(arrow);
        return arrow;
    }

    private static boolean hasEffect(GameTestHelper h, Vec3 point, TimeEffectEntity.Kind kind) {
        return !h.getLevel().getEntitiesOfClass(TimeEffectEntity.class, new net.minecraft.world.phys.AABB(point, point).inflate(4),
                effect -> effect.kind() == kind).isEmpty();
    }

    @GameTest(template = "platform", batch = "julius_patry_ground", timeoutTicks = 270)
    public static void juliusPatryGroundDuel(GameTestHelper h) {
        duel(h, 421, 719, new BlockPos(7, 2, 6));
    }

    @GameTest(template = "platform", batch = "julius_patry_height", timeoutTicks = 270)
    public static void juliusPatryElevatedDuel(GameTestHelper h) {
        for (int x = 5; x <= 7; x++) {
            for (int z = 5; z <= 7; z++) h.setBlock(new BlockPos(x, 3, z), Blocks.STONE);
        }
        duel(h, 823, 947, new BlockPos(7, 4, 6));
    }

    private static void duel(GameTestHelper h, long juliusSeed, long patrySeed, BlockPos patryPosition) {
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) {
                h.setBlock(new BlockPos(x, 0, z), Blocks.BEDROCK);
                if (x != 0 && x != 8 && z != 0 && z != 8) continue;
                for (int y = 1; y <= 9; y++) h.setBlock(new BlockPos(x, y, z), Blocks.BEDROCK);
            }
        }
        var julius = h.spawn(ModEntities.JULIUS.get(), new BlockPos(2, 2, 3));
        var id = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "patry");
        var type = ForgeRegistries.ENTITY_TYPES.getValue(id);
        h.assertTrue(type != null, "Patry must be registered");
        var patry = (RpgNpcEntity) h.spawn(type, patryPosition);
        for (var fighter : new RpgNpcEntity[] {julius, patry}) {
            fighter.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(fighter.blockPosition()),
                    MobSpawnType.SPAWN_EGG, null, null);
        }
        julius.getRandom().setSeed(juliusSeed);
        patry.getRandom().setSeed(patrySeed);
        var time = new Sample(julius);
        var light = new Sample(patry);
        h.onEachTick(() -> {
            time.tick();
            light.tick();
        });
        h.runAtTickTime(240, () -> {
            BlackClover.LOGGER.info("Julius–Patry seeds {}/{} (damage, rapid, air): {} / {}",
                    juliusSeed, patrySeed, time, light);
            h.assertTrue(time.damage > 0 && light.damage > 0, "Both fighters must take damage in the autonomous duel");
            h.assertTrue(time.rapid > 0, "Julius must reposition at combat speed");
            julius.discard();
            patry.discard();
            h.succeed();
        });
    }

    /**
     * Rework de Julius : en duel complet, endurance active, sur un sol destructible, l'Empereur-Mage bat Patry.
     * Avant le rework, Patry finissait avec plus de la moitie de ses PV quand Julius tombait sous le tiers des siens.
     * L'arene est placee au-dessus de la grille des tests (elle ne touche pas leurs structures) et ses chunks sont
     * charges de force : sans cela, les combattants cessent de tick quand les tests voisins s'achevent.
     */
    @GameTest(template = "platform", batch = "julius_beats_patry_a", timeoutTicks = DUEL_TIMEOUT)
    public static void juliusDefeatsPatryInADuel(GameTestHelper h) {
        fullDuel(h, 421, 719, 40);
    }

    @GameTest(template = "platform", batch = "julius_beats_patry_b", timeoutTicks = DUEL_TIMEOUT)
    public static void juliusDefeatsPatryInASecondDuel(GameTestHelper h) {
        fullDuel(h, 1234, 5678, 90);
    }

    private static final int DUEL_TIMEOUT = 12000;
    private static final int ARENA = 12;

    private static void fullDuel(GameTestHelper h, long juliusSeed, long patrySeed, int up) {
        var level = h.getLevel();
        var low = h.absolutePos(new BlockPos(4 - ARENA, up, 4 - ARENA));
        var high = h.absolutePos(new BlockPos(4 + ARENA, up, 4 + ARENA));
        int minX = Math.min(low.getX(), high.getX()) >> 4, maxX = Math.max(low.getX(), high.getX()) >> 4;
        int minZ = Math.min(low.getZ(), high.getZ()) >> 4, maxZ = Math.max(low.getZ(), high.getZ()) >> 4;
        var forced = new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                if (level.setChunkForced(cx, cz, true)) forced.add(new net.minecraft.world.level.ChunkPos(cx, cz));
            }
        }
        Runnable release = () -> forced.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false));
        h.runAfterDelay(DUEL_TIMEOUT - 2, release::run);
        for (int x = 4 - ARENA; x <= 4 + ARENA; x++) {
            for (int z = 4 - ARENA; z <= 4 + ARENA; z++) {
                boolean wall = Math.abs(x - 4) == ARENA || Math.abs(z - 4) == ARENA;
                for (int y = -4; y <= 24; y++) {
                    var block = wall || y == 24 ? Blocks.BARRIER : y == -4 ? Blocks.BEDROCK : y <= -2 ? Blocks.STONE
                            : y == -1 ? Blocks.DIRT : y == 0 ? Blocks.GRASS_BLOCK : Blocks.AIR;
                    h.setBlock(new BlockPos(x, up + y, z), block);
                }
            }
        }
        var julius = h.spawn(ModEntities.JULIUS.get(), new BlockPos(-2, up + 1, 4));
        var patry = h.spawn(ModEntities.PATRY.get(), new BlockPos(10, up + 1, 4));
        for (var fighter : new RpgNpcEntity[] {julius, patry}) {
            fighter.finalizeSpawn(level, level.getCurrentDifficultyAt(fighter.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
            com.blackclover.mod.entity.ai.NpcEndurance.enableForTest(fighter);
            fighter.setHealth(fighter.getMaxHealth());
        }
        julius.getRandom().setSeed(juliusSeed);
        patry.getRandom().setSeed(patrySeed);
        h.onEachTick(() -> {
            long tick = h.getTick();
            boolean over = !julius.isAlive() || !patry.isAlive();
            if (tick % 400 == 0 || over) {
                BlackClover.LOGGER.info("Julius beats Patry {}/{} t={}: Julius {}/{} Patry {}/{}", juliusSeed, patrySeed, tick,
                        Math.round(julius.getHealth()), Math.round(julius.getMaxHealth()),
                        Math.round(patry.getHealth()), Math.round(patry.getMaxHealth()));
            }
            if (!over) return;
            boolean won = julius.isAlive() && !patry.isAlive();
            String result = "Julius " + Math.round(julius.getHealth()) + ", Patry " + Math.round(patry.getHealth()) + " at tick " + tick;
            julius.discard();
            patry.discard();
            release.run();
            h.assertTrue(won, "Julius must defeat Patry in a full duel: " + result);
            h.succeed();
        });
    }

    private static Spell spell(String id) {
        return MagicAttributes.TIME.spells().stream().filter(spell -> spell.id().equals(id)).findFirst().orElseThrow();
    }

    private static final class Sample {
        private final RpgNpcEntity npc;
        private float health;
        private Vec3 position;
        private int damage;
        private int rapid;
        private int air;

        private Sample(RpgNpcEntity npc) {
            this.npc = npc;
            health = npc.getHealth();
            position = npc.position();
        }

        private void tick() {
            if (npc.getHealth() < health) damage++;
            health = npc.getHealth();
            if (npc.getTarget() != null && npc.position().distanceToSqr(position) > .55 * .55) rapid++;
            position = npc.position();
            if (npc.getTarget() != null && !npc.onGround()) air++;
        }

        @Override
        public String toString() { return damage + ", " + rapid + ", " + air; }
    }
}
