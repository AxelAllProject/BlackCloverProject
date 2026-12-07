package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.gravity.DevilKingGravity;
import com.blackclover.mod.magic.gravity.DevilKingTimeline;
import com.blackclover.mod.magic.gravity.DevilKingTimeline.Slab;
import com.blackclover.mod.magic.time.BlockHistory;
import com.blackclover.mod.network.DevilKingPacket;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.blackclover.mod.magic.gravity.DevilKingTimeline.*;

/**
 * GameTests de la Gravite du Roi demon, ultime de Lucifero. L'ultime est confine a l'echelle 0,06 pendant ses lots
 * (cratere de 6 blocs de rayon) pour ne pas ravager les scenes voisines, puis l'echelle et le terrain sont rendus.
 * Le lanceur est un faux joueur vulnerable : l'autorite serveur est la meme pour un joueur et pour le boss.
 */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class DevilKingTests {
    private static final String RULES = "devil_king", TERRAIN = "devil_king_terrain";
    private static final int SPAN = RELEASE + 20;
    /** Le minimum de {@code devilKingScale} : une valeur hors plage serait remise a 1 par Forge en plein test. */
    private static final double SCALE = .1;
    private static double savedScale = -1;
    /** Ecouteurs poses par les tests, retires apres chaque lot meme si un test echoue avant de les retirer. */
    private static final java.util.List<Object> LISTENERS = new java.util.ArrayList<>();

    private DevilKingTests() {}

    /** Faux joueur vulnerable et mobile : le FakePlayer de Forge n'encaisse rien et ne bouge pas. */
    private static final class Caster extends FakePlayer {
        Caster(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "DevilKingTest"));
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, this, 0, "f_8921_");
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }

        @Override
        public void tick() {
            if (invulnerableTime > 0) invulnerableTime--;
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(0, onGround() || isNoGravity() ? 0 : getDeltaMovement().y - .08, 0);
        }
    }

    // ---------------------------------------------------------------- confinement

    @BeforeBatch(batch = RULES)
    public static void confineRules(ServerLevel level) { confine(); }

    @AfterBatch(batch = RULES)
    public static void restoreRules(ServerLevel level) {
        restoreWorld(level);
        unconfine();
    }

    @BeforeBatch(batch = TERRAIN)
    public static void confineTerrain(ServerLevel level) { confine(); }

    @AfterBatch(batch = TERRAIN)
    public static void restoreTerrain(ServerLevel level) {
        restoreWorld(level);
        unconfine();
    }

    /**
     * A l'echelle 0,1, le cratere fait 6,4 blocs de rayon et deborde un peu de la plateforme : comme pour la
     * Taillade de Yami, tout le terrain retire est restaure apres chaque lot (les lots se suivent).
     */
    private static void confine() {
        if (savedScale < 0) savedScale = BCConfig.DEVIL_KING_SCALE.get();
        BCConfig.DEVIL_KING_SCALE.set(SCALE);
    }

    private static void unconfine() {
        if (savedScale < 0) return;
        BCConfig.DEVIL_KING_SCALE.set(savedScale);
        savedScale = -1;
    }

    private static <E extends net.minecraftforge.eventbus.api.Event> void listen(EventPriority priority, Class<E> type,
                                                                                Consumer<E> listener) {
        MinecraftForge.EVENT_BUS.addListener(priority, false, type, listener);
        LISTENERS.add(listener);
    }

    private static void restoreWorld(ServerLevel level) {
        LISTENERS.forEach(MinecraftForge.EVENT_BUS::unregister);
        LISTENERS.clear();
        Destruction.clearJobs(level);
        BlockHistory.rewind(level, Vec3.ZERO, 1e7, Long.MAX_VALUE / 4);
    }

    // ---------------------------------------------------------------- impact

    @GameTest(template = "platform", batch = RULES, timeoutTicks = IMPACT + 40)
    public static void devilKingStrikesOnImpactCappedAndUnavoidable(GameTestHelper h) {
        Caster caster = arena(h, 4.5, .5, Blocks.BEDROCK);
        Mob target = cow(h, 4.5, 4.5);
        boolean[] seen = new boolean[2];
        // Une esquive qui respecte le drapeau inesquivable : elle annule tout coup qui ne le porte pas.
        Consumer<LivingAttackEvent> dodge = event -> {
            if (event.getEntity() != target || event.getSource().getEntity() != caster) return;
            seen[0] = true;
            seen[1] |= CombatEvasion.isUnavoidable();
            if (!CombatEvasion.isUnavoidable()) event.setCanceled(true);
        };
        listen(EventPriority.HIGHEST, LivingAttackEvent.class, dodge);
        // Degats de base enormes : seul le plafond par cible doit limiter le coup.
        h.assertTrue(DevilKingGravity.start(caster, h.absoluteVec(new Vec3(4.5, 2, 4.5)), 10_000), "The ultimate must start");
        h.assertTrue(DevilKingGravity.active(caster) && !DevilKingGravity.start(caster, target.position(), 90),
                "A second release is refused while the first runs");
        h.runAfterDelay(IMPACT - 2, () -> h.assertTrue(full(target), "No damage before the impact"));
        h.runAfterDelay(IMPACT + 20, () -> {
            MinecraftForge.EVENT_BUS.unregister(dodge);
            float lost = target.getMaxHealth() - target.getHealth();
            h.assertTrue(seen[0] && seen[1], "The impact is flagged unavoidable");
            h.assertTrue(lost > 20, "A dodge that honours the flag cannot stop the impact (lost " + lost + ")");
            h.assertTrue(lost <= DAMAGE_CAP + .01f, "Damage is capped at " + DAMAGE_CAP + " per target (lost " + lost + ")");
            h.assertTrue(DevilKingGravity.active(caster), "Lucifero stays in the cinematic until its release");
            DevilKingGravity.cancel(caster);
            finish(h, caster, target);
        });
    }

    @GameTest(template = "platform", batch = RULES, timeoutTicks = 60)
    public static void devilKingCasterTakesFortyPercent(GameTestHelper h) {
        Caster caster = arena(h, 4.5, 4.5, Blocks.BEDROCK);
        h.assertTrue(DevilKingGravity.start(caster, h.absoluteVec(new Vec3(4.5, 2, 8)), 90), "The ultimate must start");
        h.runAfterDelay(10, () -> {
            float before = caster.getHealth();
            caster.invulnerableTime = 0;
            caster.hurt(caster.damageSources().generic(), 10);
            float lost = before - caster.getHealth();
            h.assertTrue(Math.abs(lost - 10 * BCConfig.DEVIL_KING_DAMAGE_TAKEN.get().floatValue()) < .01f,
                    "Lucifero takes 40 % of the damage during the ultimate (lost " + lost + ")");
            h.assertTrue(DevilKingGravity.active(caster), "A hit does not interrupt the ultimate");
            h.assertTrue(caster.isNoGravity() && caster.hasEffect(MobEffects.LEVITATION), "Lucifero hovers");
            DevilKingGravity.cancel(caster);
            float after = caster.getHealth();
            caster.invulnerableTime = 0;
            caster.hurt(caster.damageSources().generic(), 10);
            h.assertTrue(after - caster.getHealth() > 9.9f, "Full damage again once the ultimate is over");
            finish(h, caster);
        });
    }

    @GameTest(template = "platform", batch = RULES, timeoutTicks = IMPACT + 30)
    public static void devilKingCancelsCleanly(GameTestHelper h) {
        Caster caster = arena(h, 4.5, .5, Blocks.BEDROCK);
        Mob target = cow(h, 4.5, 4.5);
        h.assertTrue(DevilKingGravity.start(caster, h.absoluteVec(new Vec3(4.5, 2, 4.5)), 90), "The ultimate must start");
        h.runAfterDelay(FINGER + 5, () -> {
            h.assertTrue(DevilKingGravity.age(caster) >= FINGER, "The ultimate runs on the server clock");
            DevilKingGravity.cancel(caster);
            h.assertTrue(!DevilKingGravity.active(caster) && DevilKingGravity.age(caster) == -1, "Cancel ends the ultimate");
            h.assertTrue(!caster.isNoGravity() && !caster.hasEffect(MobEffects.LEVITATION) && caster.fallDistance == 0,
                    "Lucifero is handed back to gravity, without fall damage");
            DevilKingGravity.cancel(caster);
        });
        h.runAfterDelay(IMPACT + 10, () -> {
            h.assertTrue(full(target), "A cancelled ultimate never strikes");
            h.assertTrue(DevilKingGravity.start(caster, target.position(), 90), "It can be released again afterwards");
            DevilKingGravity.cancel(caster);
            finish(h, caster, target);
        });
    }

    @GameTest(template = "platform", batch = RULES, timeoutTicks = 40)
    public static void devilKingEndsWhenTheCasterDies(GameTestHelper h) {
        Caster caster = arena(h, 4.5, .5, Blocks.BEDROCK);
        h.assertTrue(DevilKingGravity.start(caster, h.absoluteVec(new Vec3(4.5, 2, 6)), 90), "The ultimate must start");
        h.runAfterDelay(5, () -> caster.discard());
        h.runAfterDelay(10, () -> {
            h.assertTrue(!DevilKingGravity.active(caster), "A vanished caster leaves no ultimate behind");
            h.succeed();
        });
    }

    // ---------------------------------------------------------------- terrain

    /**
     * Seule scene de son lot. Les blocs retires sont comptes par lanceur (evenements de casse), car un autre lot peut
     * restaurer le monde pendant ce temps ; la restauration est locale a la plateforme.
     */
    @GameTest(template = "platform", batch = TERRAIN, timeoutTicks = SPAN + 40)
    public static void devilKingTearsTerrainAndCanBeRestored(GameTestHelper h) {
        Caster caster = arena(h, 4.5, .5, Blocks.BEDROCK);
        fill(h, 1, Blocks.STONE);
        int stones = stones(h);
        int[] broken = new int[1];
        Consumer<BlockEvent.BreakEvent> counter = event -> {
            if (event.getPlayer() == caster) broken[0]++;
        };
        listen(EventPriority.LOWEST, BlockEvent.BreakEvent.class, counter);
        Vec3 center = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        h.assertTrue(DevilKingGravity.start(caster, center, 90), "The ultimate must start");
        int[] torn = new int[1];
        // Le premier pan est toujours a moins de trois blocs de la cible : il arrache la plateforme avant l'impact.
        h.runAfterDelay(IMPACT - 2, () -> {
            torn[0] = broken[0];
            h.assertTrue(torn[0] > 0, "Torn slabs remove real blocks before the impact");
        });
        h.runAfterDelay(SPAN, () -> {
            MinecraftForge.EVENT_BUS.unregister(counter);
            h.assertTrue(broken[0] > torn[0], "The terraced crater removes blocks (" + torn[0] + " torn, " + broken[0] + " in all)");
            h.assertTrue(!DevilKingGravity.active(caster), "The ultimate ends at its release");
            h.assertTrue(!caster.isNoGravity(), "Lucifero is handed back to gravity at the end");
            BlockHistory.rewind(h.getLevel(), center, 12, SPAN + 40);
            h.assertTrue(stones(h) == stones, "Anastasis restores every block (" + stones(h) + " of " + stones + ")");
            finish(h, caster);
        });
    }

    // ---------------------------------------------------------------- contrat partage

    @GameTest(template = "platform", batch = RULES, timeoutTicks = 10)
    public static void devilKingPacketRoundTrip(GameTestHelper h) {
        var packet = new DevilKingPacket(42, new Vec3(1.5, 64, -3.25), new Vec3(-20, 60.5, 88), .75f, 0x1234_5678_9ABCL, false);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        packet.encode(buffer);
        var read = new DevilKingPacket(buffer);
        h.assertTrue(read.equals(packet) && buffer.readableBytes() == 0, "The packet survives encoding: " + read);
        FriendlyByteBuf again = new FriendlyByteBuf(Unpooled.buffer());
        new DevilKingPacket(-1, Vec3.ZERO, Vec3.ZERO, 1, -7, true).encode(again);
        h.assertTrue(new DevilKingPacket(again).cancel(), "The cancel flag survives encoding");
        h.succeed();
    }

    @GameTest(template = "platform", batch = RULES, timeoutTicks = 10)
    public static void devilKingGeometryIsSharedAndTerraced(GameTestHelper h) {
        long seed = 99;
        h.assertTrue(DevilKingTimeline.slabs(seed, 1).equals(DevilKingTimeline.slabs(seed, 1))
                && DevilKingTimeline.secondaries(seed, 1).equals(DevilKingTimeline.secondaries(seed, 1)),
                "Server and client draw the same slabs and secondary craters from one seed");
        h.assertTrue(DevilKingTimeline.slabs(seed, 1).size() == SLABS && DevilKingTimeline.secondaries(seed, 1).size() == SECONDARY_CRATERS,
                "Thirty slabs and twelve secondary craters at full scale");
        double previous = Double.MAX_VALUE;
        int steps = 0;
        for (double r = 0; r < CRATER_RADIUS * .9; r += 1) {
            double depth = DevilKingTimeline.craterDepth(seed, r, 0, 1);
            h.assertTrue(depth <= previous, "The crater rises from its floor to its rim (" + r + ")");
            if (depth < previous && previous != Double.MAX_VALUE) steps++;
            previous = depth;
        }
        h.assertTrue(DevilKingTimeline.craterDepth(seed, 0, 0, 1) == CRATER_DEPTH, "The floor is " + CRATER_DEPTH + " deep");
        h.assertTrue(steps == TERRACES - 1, "Five terraces, four steps (" + steps + ")");
        h.assertTrue(DevilKingTimeline.craterDepth(seed, CRATER_RADIUS * 1.2, 0, 1) == 0, "Nothing is dug past the rim");
        h.assertTrue(singularityRadius(SINGULARITY - 1, 1) == 0 && singularityRadius(TENSION, 1) > SINGULARITY_RADIUS * .9
                && singularityRadius(IMPACT + 8, 1) == 0, "The singularity is born, grows, and vanishes in the impact");
        h.assertTrue(singularityHeight(IMPACT, 1) == 0 && singularityHeight(FALL, 1) == SINGULARITY_HEIGHT, "The singularity falls at FALL");
        h.assertTrue(lift(FINGER, 99) == RISE_HEIGHT && lift(RELEASE, 99) == 0 && lift(FINGER, 3) == 3,
                "Lucifero rises fourteen blocks, below any ceiling, and comes down by the release");
        for (Slab slab : DevilKingTimeline.slabs(seed, 1)) {
            h.assertTrue(slab.tick() >= TEAR && slab.tick() <= TEAR_END && !DevilKingTimeline.columns(slab, Vec3.ZERO).isEmpty(),
                    "Every slab is torn during the tear and covers ground");
            if (!slab.falls()) h.assertTrue(slab.swallowTick() <= SWALLOWED, "Swallowed slabs vanish before the fall");
        }
        h.succeed();
    }

    // ---------------------------------------------------------------- outils

    private static Caster arena(GameTestHelper h, double x, double z, Block floor) {
        h.getLevel().getEntitiesOfClass(Monster.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(64)).forEach(Mob::discard);
        fill(h, 0, Blocks.BEDROCK);
        fill(h, 1, floor);
        Caster caster = new Caster(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        caster.moveTo(at.x, at.y, at.z, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(caster), "The caster must be tracked");
        caster.setOnGround(true);
        return caster;
    }

    private static Mob cow(GameTestHelper h, double x, double z) {
        Mob cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos((int) x, 2, (int) z));
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        cow.moveTo(at.x, at.y, at.z, 0, 0);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        cow.setHealth(500);
        return cow;
    }

    private static void fill(GameTestHelper h, int y, Block block) {
        for (int x = 0; x <= 8; x++) for (int z = 0; z <= 8; z++) h.setBlock(new BlockPos(x, y, z), block);
    }

    private static int stones(GameTestHelper h) {
        int count = 0;
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) if (h.getBlockState(new BlockPos(x, 1, z)).is(Blocks.STONE)) count++;
        }
        return count;
    }

    private static boolean full(LivingEntity entity) { return entity.getHealth() >= entity.getMaxHealth(); }

    private static void finish(GameTestHelper h, LivingEntity... entities) {
        for (LivingEntity entity : entities) {
            if (entity instanceof Caster caster) DevilKingGravity.cancel(caster);
            entity.discard();
        }
        h.succeed();
    }
}
