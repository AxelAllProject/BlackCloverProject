package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class CombatTempoTests {
    // Les coups durent 8 a 20 ticks depuis le socle de techniques, contre 6 a 8 avant : l'echantillon suit.
    private static final int SAMPLE_TICKS = 160;
    /**
     * Les duellistes recoivent quatre fois leurs PV : ce test mesure le rythme d'un echange, pas sa letalite.
     * Sans cela un eclaireur (44 PV) meurt en quatre coups d'epee et ne touche parfois jamais.
     */
    private static final float SAMPLE_HEALTH = 4;

    private CombatTempoTests() {}

    @GameTest(template = "platform", batch = "tempo_legend", timeoutTicks = 190)
    public static void legendaryDuelTempo(GameTestHelper h) {
        encloseArena(h);
        measure(h, "Julius/Licht",
                h.spawn(ModEntities.JULIUS.get(), new BlockPos(2, 2, 4)),
                h.spawn(ModEntities.LICHT.get(), new BlockPos(7, 2, 4)));
    }

    @GameTest(template = "platform", batch = "tempo_patrol", timeoutTicks = 190)
    public static void patrolDuelTempo(GameTestHelper h) {
        encloseArena(h);
        measure(h, "Clover/Spade",
                h.spawn(ModEntities.CLOVER_KNIGHT.get(), new BlockPos(3, 2, 3)),
                h.spawn(ModEntities.SCOUT.get(), new BlockPos(7, 2, 3)));
    }

    @GameTest(template = "platform", batch = "tempo_elevation", timeoutTicks = 60)
    public static void eliteInterceptsAnElevatedTarget(GameTestHelper h) {
        for (int x = 7; x <= 8; x++) {
            for (int z = 3; z <= 5; z++) {
                h.setBlock(new BlockPos(x, 4, z), Blocks.STONE);
            }
        }
        var licht = h.spawn(ModEntities.LICHT.get(), new BlockPos(3, 2, 4));
        var julius = h.spawnWithNoFreeWill(ModEntities.JULIUS.get(), new BlockPos(7, 5, 4));
        double initialY = licht.getY();
        double initialDistance = licht.distanceToSqr(julius);
        h.succeedWhen(() -> {
            h.assertTrue(licht.getTarget() == julius && !licht.onGround() && licht.getY() > initialY + 1.2
                    && licht.distanceToSqr(julius) < initialDistance - 2, "Licht must gain altitude toward a hostile target");
            licht.discard();
            julius.discard();
        });
    }

    /**
     * Coupe la destruction de terrain le temps d'un test de comportement autonome, puis la rend. Un PNJ au fond
     * de ses propres crateres perd la vue de sa cible : ce n'est pas ce que ces tests mesurent.
     * @return a appeler a la reussite ; la restauration est aussi programmee juste avant {@code timeout}.
     */
    static Runnable withoutTerrainDamage(GameTestHelper h, int timeout) {
        var rule = h.getLevel().getGameRules().getRule(com.blackclover.mod.config.BCGameRules.SPELL_DESTRUCTION);
        boolean previous = rule.get();
        rule.set(false, h.getLevel().getServer());
        Runnable restore = () -> rule.set(previous, h.getLevel().getServer());
        h.runAfterDelay(timeout - 1, restore::run);
        return restore;
    }

    static void encloseArena(GameTestHelper h) {
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) {
                h.setBlock(new BlockPos(x, 0, z), Blocks.BEDROCK);
                h.setBlock(new BlockPos(x, 6, z), Blocks.BEDROCK);
                if (x == 0 || x == 8 || z == 0 || z == 8) {
                    for (int y = 1; y <= 5; y++) h.setBlock(new BlockPos(x, y, z), Blocks.BEDROCK);
                }
            }
        }
    }

    private static void measure(GameTestHelper h, String name, RpgNpcEntity first, RpgNpcEntity second) {
        first.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(first.blockPosition()),
                MobSpawnType.SPAWN_EGG, null, null);
        second.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(second.blockPosition()),
                MobSpawnType.SPAWN_EGG, null, null);
        for (RpgNpcEntity duellist : new RpgNpcEntity[]{first, second}) {
            var health = duellist.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            health.setBaseValue(health.getBaseValue() * SAMPLE_HEALTH);
            duellist.setHealth(duellist.getMaxHealth());
        }
        first.getRandom().setSeed(421);
        second.getRandom().setSeed(719);
        Sample a = new Sample(first);
        Sample b = new Sample(second);
        h.onEachTick(() -> {
            a.tick(h.getTick());
            b.tick(h.getTick());
        });
        h.runAtTickTime(SAMPLE_TICKS, () -> {
            BlackClover.LOGGER.info("Duel tempo {} ({} ticks): {} / {}", name, SAMPLE_TICKS, a, b);
            h.assertTrue(a.hitsTaken > 0 && b.hitsTaken > 0, "Both opponents must land damage within the sample");
            first.discard();
            second.discard();
            h.succeed();
        });
    }

    private static final class Sample {
        private final RpgNpcEntity npc;
        private Vec3 position;
        private float health;
        private long firstHit = -1;
        private int hitsTaken, idle, rapid, air, frozen;

        Sample(RpgNpcEntity npc) {
            this.npc = npc;
            position = npc.position();
            health = npc.getHealth();
        }

        void tick(long tick) {
            double speed = npc.position().distanceTo(position);
            position = npc.position();
            if (npc.getHealth() < health) {
                hitsTaken++;
                if (firstHit < 0) firstHit = tick;
            }
            health = npc.getHealth();
            if (!npc.isAlive() || npc.getTarget() == null) return;
            if (TimeStop.isFrozen(npc)) frozen++;
            else if (speed < .06 && !CombatEngine.hasActiveStrike(npc)) idle++;
            if (speed > .55) rapid++;
            if (!npc.onGround()) air++;
        }

        @Override
        public String toString() {
            return "firstDamage=" + firstHit + ", damageTicks=" + hitsTaken + ", idle=" + idle
                    + ", rapid=" + rapid + ", air=" + air + ", frozen=" + frozen
                    + ", health=" + Math.round(npc.getHealth()) + "/" + Math.round(npc.getMaxHealth())
                    + (npc.isAlive() ? "" : ", mort");
        }
    }
}
