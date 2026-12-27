package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.entity.RpgNpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Rythme d'un duel entre PNJ dans une grande arene fermee (GUIDE_02, section 6.1 bis) : les combattants doivent occuper
 * le terrain, se separer puis revenir, et quitter le sol. Les mesures sont journalisees ; les seuils sont larges, l'IA
 * tire au sort.
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class DuelRhythmTests {
    private static final int RADIUS = 20, WALL = 12, TICKS = 900;

    private DuelRhythmTests() {}

    @GameTest(template = "platform", batch = "rhythm_legends", timeoutTicks = TICKS + 40)
    public static void legendsFightAcrossTheArena(GameTestHelper h) {
        duel(HighGround.at(h, 298), ModEntities.PATRY.get(), ModEntities.JULIUS.get());
    }

    @GameTest(template = "platform", batch = "rhythm_kings", timeoutTicks = TICKS + 40)
    public static void yamiAndLuciferoFightAcrossTheArena(GameTestHelper h) {
        duel(HighGround.at(h, 314), ModEntities.YAMI.get(), ModEntities.LUCIFERO.get());
    }

    @GameTest(template = "platform", batch = "rhythm_captains", timeoutTicks = TICKS + 40)
    public static void captainsFightAcrossTheArena(GameTestHelper h) {
        duel(HighGround.at(h, 330), ModEntities.CAPTAIN.get(), ModEntities.NACHT.get());
    }

    @GameTest(template = "platform", batch = "rhythm_knights", timeoutTicks = TICKS + 40)
    public static void knightsStepBackAndReturn(GameTestHelper h) {
        duel(HighGround.at(h, 346), ModEntities.CLOVER_KNIGHT.get(), ModEntities.SCOUT.get());
    }

    private static void duel(GameTestHelper h, EntityType<? extends RpgNpcEntity> a, EntityType<? extends RpgNpcEntity> b) {
        Runnable restore = arena(h);
        RpgNpcEntity first = fighter(h, a, new Vec3(-2.5, 1, 4.5)), second = fighter(h, b, new Vec3(11.5, 1, 4.5));
        first.setTarget(second);
        second.setTarget(first);
        Rhythm rhythm = new Rhythm(first, second);
        h.onEachTick(rhythm::tick);
        h.runAtTickTime(TICKS, () -> {
            BlackClover.LOGGER.info("Duel rhythm {} / {}: {}", first.definition().id(), second.definition().id(), rhythm);
            first.discard();
            second.discard();
            restore.run();
            rhythm.check(h);
            h.succeed();
        });
    }

    private static RpgNpcEntity fighter(GameTestHelper h, EntityType<? extends RpgNpcEntity> type, Vec3 at) {
        RpgNpcEntity npc = type.create(h.getLevel());
        Vec3 spot = h.absoluteVec(at);
        npc.moveTo(spot.x, spot.y, spot.z, 0, 0);
        npc.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(npc.blockPosition()), MobSpawnType.SPAWN_EGG, null, null);
        var health = npc.getAttribute(Attributes.MAX_HEALTH);
        health.setBaseValue(health.getBaseValue() * 4);
        npc.setHealth(npc.getMaxHealth());
        h.getLevel().addFreshEntity(npc);
        return npc;
    }

    /** Batit l'arene et rend de quoi la demolir : laissee en place, son toit servait de sol d'origine aux lots voisins. */
    private static Runnable arena(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos centre = h.absolutePos(new BlockPos(4, 0, 4));
        // Troncons gardes charges jusqu'a la fin : une scene voisine peut compter sur les memes.
        for (int cx = (centre.getX() - RADIUS - 1) >> 4; cx <= (centre.getX() + RADIUS + 1) >> 4; cx++) {
            for (int cz = (centre.getZ() - RADIUS - 1) >> 4; cz <= (centre.getZ() + RADIUS + 1) >> 4; cz++) {
                level.setChunkForced(cx, cz, true);
            }
        }
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int z = -RADIUS; z <= RADIUS; z++) {
                boolean wall = Math.abs(x) == RADIUS || Math.abs(z) == RADIUS;
                for (int y = 0; y <= (wall ? WALL : 0); y++) {
                    level.setBlock(centre.offset(x, y, z), Blocks.BEDROCK.defaultBlockState(), 2);
                }
                level.setBlock(centre.offset(x, WALL + 1, z), Blocks.BARRIER.defaultBlockState(), 2);
            }
        }
        return () -> {
            Destruction.clearJobs(level);
            for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-RADIUS, 0, -RADIUS), centre.offset(RADIUS, WALL + 1, RADIUS))) {
                if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
        };
    }

    /** Ce que l'oeil voit d'un duel, en chiffres. */
    private static final class Rhythm {
        final RpgNpcEntity[] fighters;
        final float[] health;
        final double floor;
        AABB ground;
        int ticks, apart, far, high, still, hits, quiet, longestQuiet, separations;
        double distance, widest, highest, lowest;
        boolean separated;

        Rhythm(RpgNpcEntity a, RpgNpcEntity b) {
            fighters = new RpgNpcEntity[]{a, b};
            health = new float[]{a.getHealth(), b.getHealth()};
            floor = a.getY();
        }

        void tick() {
            if (!fighters[0].isAlive() || !fighters[1].isAlive()) return;
            ticks++;
            double gap = fighters[0].distanceTo(fighters[1]);
            distance += gap;
            widest = Math.max(widest, gap);
            if (gap > 5) apart++;
            if (gap > 9) far++;
            if (gap > 7 && !separated) { separated = true; separations++; }
            if (gap < 4) separated = false;
            boolean hit = false, busy = false;
            for (int i = 0; i < 2; i++) {
                RpgNpcEntity npc = fighters[i];
                double height = npc.getY() - floor;
                highest = Math.max(highest, height);
                lowest = Math.min(lowest, height);
                if (height > 1.6) high++;
                if (npc.getHealth() < health[i] - .01f) { hit = true; hits++; }
                health[i] = npc.getHealth();
                busy |= CombatEngine.hasActiveStrike(npc) || npc.isCommittedToSpell() || npc.getDeltaMovement().horizontalDistance() > .15;
                AABB spot = new AABB(npc.position(), npc.position());
                ground = ground == null ? spot : ground.minmax(spot);
            }
            if (!busy) still++;
            quiet = hit ? 0 : quiet + 1;
            longestQuiet = Math.max(longestQuiet, quiet);
        }

        /** Seuils larges : avant les ruptures et les bonds, deux epeistes restaient a 2,7 blocs l'un de l'autre. */
        void check(GameTestHelper h) {
            String seen = " : " + this;
            h.assertTrue(separations >= Math.max(1, ticks / 180), "Ils doivent se separer puis revenir" + seen);
            h.assertTrue(highest > 1.6 && high > 0, "Ils doivent quitter le sol" + seen);
            h.assertTrue(hits >= ticks / 45, "Ils doivent se toucher" + seen);
            h.assertTrue(part(still) <= 30, "Ils ne doivent pas rester plantes" + seen);
            h.assertTrue(ground.getXsize() + ground.getZsize() > 16, "Le duel doit occuper le terrain" + seen);
            h.assertTrue(lowest > -3, "Personne ne doit sortir de l'arene" + seen);
        }

        private int part(int count) { return Math.round(100f * count / Math.max(1, ticks)); }

        @Override public String toString() {
            return String.format("%d ticks, gap %.1f (max %.1f), apart %d %%, far %d %%, %d separations, off ground %d %% (max %.1f), "
                            + "still %d %%, %d hits, longest quiet %d, area %.0f x %.0f, health %.0f %% / %.0f %%",
                    ticks, distance / Math.max(1, ticks), widest, part(apart), part(far), separations, part(high) / 2, highest,
                    part(still), hits, longestQuiet, ground == null ? 0 : ground.getXsize(), ground == null ? 0 : ground.getZsize(),
                    100 * health[0] / fighters[0].getMaxHealth(), 100 * health[1] / fighters[1].getMaxHealth());
        }
    }
}
