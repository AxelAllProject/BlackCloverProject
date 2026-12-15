package com.blackclover.mod.test;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEvasion;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.LuciferoEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.event.AppearanceEvents;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.magic.gravity.DevilPresence;
import com.blackclover.mod.magic.gravity.GravityCombat;
import com.blackclover.mod.magic.gravity.GravityMagic;
import com.blackclover.mod.magic.gravity.GravityMagic.Technique;
import com.blackclover.mod.magic.time.BlockHistory;
import com.blackclover.mod.network.AppearancePacket;
import com.blackclover.mod.network.AppearancePacket.Look;
import com.blackclover.mod.network.GravityFxPacket;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.rpg.RpgCharacters;
import com.blackclover.mod.rpg.RpgConfig;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.commands.arguments.EntityAnchorArgument;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Magie de gravite et boss Lucifero (docs/gameplay/LUCIFERO.md, section 8). L'ultime a ses propres tests. */
@GameTestHolder(BlackClover.MODID)
@PrefixGameTestTemplate(false)
public final class GravityMagicTests {
    private GravityMagicTests() {}

    /** Faux joueur vulnerable et mobile, comme celui des tests de tenebres. */
    private static final class Mage extends FakePlayer {
        Mage(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "GravityTest"));
            ObfuscationReflectionHelper.setPrivateValue(ServerPlayer.class, this, 0, "f_8921_");
        }

        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }

        @Override
        public void tick() {
            if (invulnerableTime > 0) invulnerableTime--;
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(0, onGround() ? -.08 : getDeltaMovement().y - .08, 0);
        }

        ManaData data() { return ManaCapability.get(this).orElseThrow(); }
    }

    // ------------------------------------------------------------------------------------------- les sorts

    @GameTest(template = "platform", batch = "gravity_spells", timeoutTicks = 30)
    public static void kingsFingerStrikesAfterItsTell(GameTestHelper h) {
        floor(h);
        var lucifero = lucifero(h, new BlockPos(1, 2, 4));
        var target = target(h, ModEntities.GUARD.get(), new BlockPos(6, 2, 4));
        lucifero.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        float before = target.getHealth();
        h.assertTrue(SpellCaster.castNpc(lucifero, target, "kings_finger"), "Lucifero must cast the King's Finger");
        h.assertTrue(!SpellCaster.castNpc(lucifero, target, "kings_finger"), "The cooldown must stop a recast");
        h.runAfterDelay(4, () -> h.assertTrue(target.getHealth() == before, "No damage before the contact tick"));
        h.runAfterDelay(10, () -> {
            h.assertTrue(target.getHealth() < before, "The finger must hit");
            h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "The target is pinned down");
            done(h, lucifero, target);
        });
    }

    @GameTest(template = "platform", batch = "gravity_crush", timeoutTicks = 90)
    public static void gravityCrushPinsAndStaysUnderItsCap(GameTestHelper h) {
        floor(h);
        var lucifero = lucifero(h, new BlockPos(1, 2, 4));
        var target = target(h, ModEntities.GUARD.get(), new BlockPos(5, 2, 4));
        float before = target.getHealth();
        boolean[] rose = {false};
        h.onEachTick(() -> {
            if (GravityCombat.active(lucifero) == Technique.CRUSH && target.getDeltaMovement().y > .05) rose[0] = true;
        });
        h.assertTrue(GravityCombat.begin(lucifero, Technique.CRUSH, target.getBoundingBox().getCenter(),
                Technique.CRUSH.damage), "The crush must start");
        h.runAfterDelay(30, () -> h.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Held by the crush"));
        h.runAfterDelay(75, () -> {
            float lost = before - target.getHealth();
            h.assertTrue(!rose[0], "Nothing rises inside the crush");
            // Le cap porte sur la technique ; la Magie de fiche du lanceur (RpgEvents) s'applique ensuite.
            double magic = 1 + com.blackclover.mod.rpg.RpgStats.bonus(lucifero, com.blackclover.mod.rpg.RpgStat.MAGIC);
            h.assertTrue(lost > 0 && lost <= (GravityCombat_cap() + .5f) * magic, "Three hits of 6 at most, actual " + lost);
            done(h, lucifero, target);
        });
    }

    private static float GravityCombat_cap() { return 3 * Technique.CRUSH.damage; }

    @GameTest(template = "platform", batch = "gravity_spells", timeoutTicks = 70)
    /** Rochers arraches (ch. 328) : personne ne flotte, la cible reste clouee au sol, puis les rochers l'ecrasent. */
    public static void tornRocksPinThenCrush(GameTestHelper h) {
        floor(h);
        var lucifero = lucifero(h, new BlockPos(1, 2, 4));
        var target = target(h, ModEntities.GUARD.get(), new BlockPos(5, 2, 4));
        double ground = target.getY();
        float before = target.getHealth();
        h.assertTrue(GravityCombat.begin(lucifero, Technique.REVERSAL, target.getBoundingBox().getCenter(),
                Technique.REVERSAL.damage), "The torn rocks must start");
        h.runAfterDelay(25, () -> h.assertTrue(!target.isNoGravity() && target.getY() < ground + .6
                        && target.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN),
                "The target stays pinned to the ground, y " + target.getY() + " from " + ground));
        h.runAfterDelay(50, () -> {
            h.assertTrue(!target.isNoGravity(), "Nobody is lifted");
            h.assertTrue(target.getHealth() < before, "The rocks crush it");
            done(h, lucifero, target);
        });
    }

    @GameTest(template = "platform", batch = "gravity_spells", timeoutTicks = 30)
    public static void gravityRingSendsArrowsBack(GameTestHelper h) {
        floor(h);
        var lucifero = lucifero(h, new BlockPos(4, 2, 4));
        h.assertTrue(GravityCombat.begin(lucifero, Technique.RING, lucifero.position(), 0), "The ring must start");
        Arrow arrow = new Arrow(h.getLevel(), h.absoluteVec(new Vec3(4.5, 3.2, 7.5)).x,
                h.absoluteVec(new Vec3(4.5, 3.2, 7.5)).y, h.absoluteVec(new Vec3(4.5, 3.2, 7.5)).z);
        arrow.setDeltaMovement(0, 0, -1.2);
        h.getLevel().addFreshEntity(arrow);
        h.runAfterDelay(6, () -> {
            h.assertTrue(arrow.getOwner() == lucifero, "The ring takes the arrow");
            h.assertTrue(arrow.isRemoved() || arrow.getDeltaMovement().z > 0, "The arrow flies back, " + arrow.getDeltaMovement());
            arrow.discard();
            done(h, lucifero);
        });
    }

    @GameTest(template = "platform", batch = "gravity_rules", timeoutTicks = 20)
    public static void gravityRingHalvesMeleeAndRepels(GameTestHelper h) {
        floor(h);
        Mage mage = mage(h, 4.5, 4.5);
        var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 6));
        // La difficulte module les coups de monstres sur un joueur : on mesure d'abord un coup sans l'Anneau.
        float start = mage.getHealth();
        mage.hurt(mage.damageSources().mobAttack(zombie), 8);
        float bare = start - mage.getHealth();
        mage.setHealth(mage.getMaxHealth());
        mage.invulnerableTime = 0;
        h.assertTrue(bare > 0, "The bare hit must land");
        h.assertTrue(GravityCombat.begin(mage, Technique.RING, mage.position(), 0), "The ring must start");
        float before = mage.getHealth();
        mage.hurt(mage.damageSources().mobAttack(zombie), 8);
        float ringed = before - mage.getHealth();
        h.assertTrue(Math.abs(ringed - bare / 2) < .01f, "Melee halved: " + ringed + " against " + bare);
        h.assertTrue(zombie.getDeltaMovement().horizontalDistance() > 1, "The attacker is pushed away");
        GravityCombat.cancel(mage);
        zombie.discard();
        mage.discard();
        h.succeed();
    }

    @GameTest(template = "platform", batch = "gravity_tunnel", timeoutTicks = 60)
    public static void singularityBoresAndImplodes(GameTestHelper h) {
        floor(h);
        var lucifero = lucifero(h, new BlockPos(0, 2, 4));
        var target = target(h, ModEntities.GUARD.get(), new BlockPos(8, 2, 4));
        BlockPos wall = new BlockPos(4, 3, 4);
        for (int y = 2; y <= 5; y++) for (int z = 3; z <= 5; z++) h.setBlock(new BlockPos(4, y, z), Blocks.STONE);
        float before = target.getHealth();
        h.assertTrue(GravityCombat.begin(lucifero, Technique.SINGULARITY, target.getBoundingBox().getCenter(),
                Technique.SINGULARITY.damage), "The singularity must start");
        h.runAfterDelay(20, () -> {
            h.assertTrue(h.getBlockState(wall).isAir(), "The sphere bores through the wall");
            h.assertTrue(target.getHealth() < before, "The implosion hurts the target behind it");
            BlockHistory.rewind(h.getLevel(), h.absoluteVec(Vec3.atCenterOf(wall)), 4, Long.MAX_VALUE / 4);
            h.assertTrue(h.getBlockState(wall).is(Blocks.STONE), "The tunnel can be restored");
            done(h, lucifero, target);
        });
    }

    @GameTest(template = "platform", batch = "gravity_fist", timeoutTicks = 90)
    public static void kingsFistPullsStrikesAndLaunches(GameTestHelper h) {
        floor(h);
        var lucifero = lucifero(h, new BlockPos(1, 2, 4));
        var target = target(h, ModEntities.GUARD.get(), new BlockPos(7, 2, 4));
        lucifero.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        // Un mur de pierre derriere la cible : elle doit le defoncer en passant, et le payer en PV.
        // A 12 blocs : percute au tick qui suit le coup, pour que les deux pertes de PV restent distinctes.
        for (int y = 2; y <= 4; y++) for (int z = 2; z <= 6; z++) h.setBlock(new BlockPos(12, y, z), Blocks.STONE);
        float before = target.getHealth();
        float[] afterHit = {-1};
        // Chaque perte de PV, dans l'ordre : le poing, puis le mur et le sol.
        java.util.List<Float> drops = new java.util.ArrayList<>();
        float[] last = {before};
        h.onEachTick(() -> {
            if (target.getHealth() < last[0] - .01f) drops.add(last[0] - target.getHealth());
            last[0] = target.getHealth();
        });
        // Sans joueur, seuls les chunks des scenes sont simules : le vol s'arreterait au bord de celle-ci.
        simulateAhead(h, 40);
        h.assertTrue(SpellCaster.castNpc(lucifero, target, "kings_fist"), "Lucifero must cast the fist");
        h.runAfterDelay(10, () -> h.assertTrue(target.distanceTo(lucifero) < 4.5, "The target is pulled in: "
                + target.distanceTo(lucifero)));
        h.runAfterDelay(17, () -> {
            h.assertTrue(target.getHealth() < before, "The fist must hit");
            afterHit[0] = target.getHealth();
        });
        h.runAfterDelay(30, () -> {
            double distance = target.distanceTo(lucifero);
            // fistDistance vaut 18 pendant ce lot (160 en jeu) : la cible vole toute la distance, sans s'arreter.
            h.assertTrue(distance > 12, "The target is launched far: " + distance);
            h.assertTrue(!target.isNoGravity(), "The target falls again after its flight");
            h.assertTrue(GravityCombat.fallSafe(target), "Its fall is covered after the landing");
            h.assertTrue(h.getBlockState(new BlockPos(12, 3, 4)).isAir() && h.getBlockState(new BlockPos(12, 3, 2)).isAir(),
                    "The body smashes a hole wider than itself through the wall");
        });
        h.runAfterDelay(70, () -> {
            h.assertTrue(target.isAlive(), "The fist alone does not kill a full-health Senior");
            float after = 0;
            for (int i = 1; i < drops.size(); i++) after += drops.get(i);
            h.assertTrue(drops.size() >= 3, "Three blows: the fist, the wall, the ground; got " + drops);
            h.assertTrue(after <= GravityCombat.FIST_WALL_DAMAGE + GravityCombat.FIST_LAND_DAMAGE + .5f,
                    "Only the wall and the landing after the fist, no vanilla fall damage: " + drops);
            done(h, lucifero, target);
        });
    }

    @GameTest(template = "platform", batch = "gravity_rules", timeoutTicks = 10)
    public static void kingsFistFlightStaysInsideSimulatedChunks(GameTestHelper h) {
        var lucifero = lucifero(h, new BlockPos(4, 2, 4));
        Vec3 here = h.absoluteVec(new Vec3(4, 3, 4));
        h.assertTrue(GravityCombat.flyable(h.getLevel(), here), "The test area is simulated");
        h.assertTrue(!GravityCombat.flyable(h.getLevel(), here.add(200_000, 0, 0)),
                "A flight never enters an unloaded chunk");
        h.assertTrue(!GravityCombat.flyable(h.getLevel(), new Vec3(here.x, h.getLevel().getMinBuildHeight() - 4, here.z)),
                "Nor leaves the world");
        double distance = BCConfig.GRAVITY_FIST_DISTANCE.getDefault();
        // 160 blocs faisaient sortir la cible des chunks charges et la faisaient disparaitre : la portee reste longue
        // mais sous la distance de despawn des PNJ (128 blocs) et la distance de simulation habituelle.
        h.assertTrue(distance >= 24 && distance <= 64, "The fist sends far but keeps the target loaded: " + distance);
        done(h, lucifero);
    }

    // ------------------------------------------------------------------------------------------ presence

    @GameTest(template = "platform", batch = "gravity_rules", timeoutTicks = 10)
    public static void fieldThresholdSplitsCaptainFromViceCaptain(GameTestHelper h) {
        floor(h);
        var lucifero = lucifero(h, new BlockPos(4, 2, 4));
        var guard = target(h, ModEntities.GUARD.get(), new BlockPos(2, 2, 4));
        var captain = target(h, ModEntities.CAPTAIN.get(), new BlockPos(6, 2, 4));
        var julius = target(h, ModEntities.JULIUS.get(), new BlockPos(4, 2, 6));
        var twin = lucifero(h, new BlockPos(4, 2, 2));
        Mage vice = mage(h, 1.5, 1.5), knight = mage(h, 7.5, 1.5);
        com.blackclover.mod.rpg.RpgProgression.forceRank(vice, vice.data(), com.blackclover.mod.rpg.RpgRank.VICE_CAPTAIN);
        com.blackclover.mod.rpg.RpgProgression.forceRank(knight, knight.data(), com.blackclover.mod.rpg.RpgRank.CAPTAIN);
        h.assertTrue(DevilPresence.hold(lucifero, guard) == DevilPresence.Hold.PINNED, "A Senior NPC is pinned");
        h.assertTrue(DevilPresence.hold(lucifero, captain) == DevilPresence.Hold.TANK, "A Captain NPC holds");
        h.assertTrue(DevilPresence.hold(lucifero, julius) == DevilPresence.Hold.TANK, "The Wizard King holds");
        h.assertTrue(DevilPresence.hold(lucifero, twin) == DevilPresence.Hold.NONE, "The same rank feels nothing");
        h.assertTrue(DevilPresence.hold(lucifero, vice) == DevilPresence.Hold.PINNED, "A Vice-captain player is pinned");
        h.assertTrue(DevilPresence.hold(lucifero, knight) == DevilPresence.Hold.TANK, "A Captain player holds");
        double threshold = BCConfig.GRAVITY_FIELD_TANK_POWER.get();
        try {
            BCConfig.GRAVITY_FIELD_TANK_POWER.set(6.0);
            h.assertTrue(DevilPresence.hold(lucifero, vice) == DevilPresence.Hold.TANK, "The threshold is a power in the config");
        } finally {
            BCConfig.GRAVITY_FIELD_TANK_POWER.set(threshold);
        }
        h.assertTrue(BCConfig.GRAVITY_FIELD_TANK_POWER.getDefault() == com.blackclover.mod.rpg.RpgRank.CAPTAIN.power(),
                "By default the Captain is the first rank that holds");
        done(h, lucifero, guard, captain, julius, twin, vice, knight);
    }

    @GameTest(template = "platform", batch = "gravity_rules", timeoutTicks = 60)
    public static void fieldPinsTheWeakAndOnlyBruisesTheStrong(GameTestHelper h) {
        floor(h);
        var lucifero = lucifero(h, new BlockPos(4, 2, 4));
        // Le test donne lui-meme les impulsions : sans IA, le boss ne double pas le champ et ne lance aucun sort.
        lucifero.setNoAi(true);
        var guard = target(h, ModEntities.GUARD.get(), new BlockPos(2, 2, 4));
        var captain = target(h, ModEntities.CAPTAIN.get(), new BlockPos(6, 2, 4));
        // Le champ est ramene a 4 blocs dans ce lot : ce garde-ci est hors de portee.
        var far = target(h, ModEntities.GUARD.get(), new BlockPos(4, 2, 8));
        far.moveTo(far.getX(), far.getY(), lucifero.getZ() + 5.5);
        // Temoin hors du champ : les PV d'un capitaine bougent aussi tout seuls (PV minimum du grade, regeneration).
        var control = target(h, ModEntities.CAPTAIN.get(), new BlockPos(8, 2, 8));
        float guardMax = guard.getMaxHealth();
        guard.setHealth(guardMax * .3f);
        double ground = guard.getY(), x = guard.getX();
        h.onEachTick(() -> {
            if (h.getLevel().getGameTime() % 10 == 0) DevilPresence.press(h.getLevel(), lucifero);
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(DevilPresence.pinned(guard), "The Senior guard is pinned");
            h.assertTrue(!DevilPresence.pinned(captain) && captain.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "The Captain holds, slowed");
            h.assertTrue(!DevilPresence.pinned(far) && !far.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "Out of the field radius, nothing");
            // Il essaie de sauter et de fuir : le champ le rabat.
            guard.setDeltaMovement(.6, .8, 0);
        });
        h.runAfterDelay(16, () -> h.assertTrue(guard.getY() < ground + .2 && Math.abs(guard.getX() - x) < .4,
                "A pinned body cannot move: dy " + (guard.getY() - ground) + " dx " + (guard.getX() - x)));
        h.runAfterDelay(50, () -> {
            float floorHealth = guardMax * BCConfig.GRAVITY_FIELD_HEALTH_FLOOR.get().floatValue();
            h.assertTrue(guard.isAlive() && guard.getHealth() < guardMax * .3f, "Heavy damage on the pinned body");
            h.assertTrue(guard.getHealth() >= floorHealth - .01f, "The field alone does not kill: " + guard.getHealth());
            float lost = control.getHealth() - captain.getHealth();
            double gap = com.blackclover.mod.rpg.RpgRank.SUPREME_DEVIL.power() - com.blackclover.mod.rpg.RpgRank.CAPTAIN.power();
            h.assertTrue(lost > 0 && lost <= BCConfig.GRAVITY_FIELD_TANK_DAMAGE.get() * gap * 3 + .5,
                    "The Captain only takes light damage: " + lost);
            done(h, lucifero, guard, captain, far, control);
        });
    }

    @GameTest(template = "platform", batch = "gravity_rules", timeoutTicks = 10)
    public static void fieldRadiusIsHugeAndGrowsInPhaseTwo(GameTestHelper h) {
        var lucifero = lucifero(h, new BlockPos(4, 2, 4));
        double radius = BCConfig.GRAVITY_FIELD_RADIUS.getDefault();
        h.assertTrue(radius >= 48, "The field covers a battlefield by default: " + radius);
        h.assertTrue(GravityCombat.CRUSH_RADIUS >= radius, "The crush covers the whole field: " + GravityCombat.CRUSH_RADIUS);
        double configured = BCConfig.GRAVITY_FIELD_RADIUS.get();
        h.assertTrue(DevilPresence.radius(lucifero) == configured, "Phase one: the configured radius");
        lucifero.setHealth(lucifero.getMaxHealth() * .5f);
        lucifero.updatePhase();
        h.assertTrue(Math.abs(DevilPresence.radius(lucifero) - configured * 1.5) < 1e-6, "Phase two: half again wider");
        var cow = h.spawnWithNoFreeWill(EntityType.COW, new BlockPos(5, 2, 4));
        h.assertTrue(!DevilPresence.subject(lucifero, cow), "Animals are left alone");
        done(h, lucifero, cow);
    }

    @GameTest(template = "platform", batch = "gravity_crater", timeoutTicks = 40)
    public static void fieldCratersAreWideAndShallow(GameTestHelper h) {
        floor(h);
        for (int x = 0; x <= 8; x++) for (int z = 0; z <= 8; z++) {
            h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
        }
        var lucifero = lucifero(h, new BlockPos(4, 3, 4));
        Vec3 center = h.absoluteVec(new Vec3(4.5, 3, 4.5));
        h.runAfterDelay(1, () -> h.assertTrue(DevilPresence.crater(h.getLevel(), lucifero, center, 4),
                "The field opens a crater"));
        h.runAfterDelay(15, () -> {
            int width = 0, depth = 0;
            for (int x = 0; x <= 8; x++) if (h.getBlockState(new BlockPos(x, 2, 4)).isAir()) width++;
            for (int y = 2; y >= 0; y--) if (h.getBlockState(new BlockPos(4, y, 4)).isAir()) depth++;
            h.assertTrue(depth >= 1 && depth <= 2, "Shallow: " + depth + " blocks deep");
            h.assertTrue(width >= 3 * depth, "Wide: " + width + " blocks across for " + depth + " deep");
            h.assertTrue(!h.getBlockState(new BlockPos(4, 0, 4)).isAir(), "Never deeper than its depth");
            int queued = GravityCombat.crushCraters(h.getLevel(), lucifero, center, 6);
            h.assertTrue(queued >= 5, "The crush spreads several craters over its radius: " + queued);
            done(h, lucifero);
        });
    }

    @GameTest(template = "platform", batch = "gravity_rules", timeoutTicks = 10)
    public static void playerFlightCostsManaAndLeavesWithTheMagic(GameTestHelper h) {
        floor(h);
        Mage mage = mage(h, 4.5, 4.5);
        tick(mage);
        h.assertTrue(mage.getAbilities().mayfly, "The gravity magic grants flight");
        mage.getAbilities().flying = true;
        float mana = mage.data().mana();
        tick(mage);
        float cost = BCConfig.GRAVITY_FLIGHT_MANA.get().floatValue() / 20f;
        h.assertTrue(Math.abs(mana - mage.data().mana() - cost) < 1e-3f, "One tick of flight costs " + cost);
        h.assertTrue(!mage.causeFallDamage(30, 1, mage.damageSources().fall()) || mage.getHealth() == mage.getMaxHealth(),
                "A devil takes no fall damage");
        mage.data().setMana(0);
        tick(mage);
        h.assertTrue(!mage.getAbilities().mayfly && !mage.getAbilities().flying, "Out of mana, the flight stops");
        mage.data().setMana(mage.data().maxMana());
        tick(mage);
        h.assertTrue(mage.getAbilities().mayfly, "Mana back, the flight comes back");
        mage.data().setAttribute(MagicAttributes.LIGHT.id());
        tick(mage);
        h.assertTrue(!mage.getAbilities().mayfly, "Another magic takes the flight back");
        mage.discard();
        h.succeed();
    }

    private static void tick(Mage mage) {
        DevilPresence.onPlayerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, mage));
    }

    // ---------------------------------------------------------------------------------------------- boss

    @GameTest(template = "platform", batch = "gravity_rules", timeoutTicks = 10)
    public static void luciferoBossStatsEntranceAndPhases(GameTestHelper h) {
        floor(h);
        var lucifero = h.spawnWithNoFreeWill(ModEntities.LUCIFERO.get(), new BlockPos(4, 2, 4));
        lucifero.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(lucifero.blockPosition()),
                MobSpawnType.SPAWN_EGG, null, null);
        double health = lucifero.getMaxHealth();
        h.assertTrue(health >= 700 && health < 720 * RpgConfig.NPC_HEALTH_MULTIPLIER.get() - 1 || RpgConfig.NPC_HEALTH_MULTIPLIER.get() <= 1,
                "The boss keeps its own health, outside the NPC multiplier, above Julius: " + health);
        h.assertTrue(lucifero.entranceLeft() == DevilPresence.ENTRANCE_TICKS, "A fresh boss plays its entrance");
        float before = lucifero.getHealth();
        lucifero.hurt(lucifero.damageSources().generic(), 20);
        h.assertTrue(lucifero.getHealth() == before, "Untouchable during the entrance");
        lucifero.skipEntrance();
        var foe = h.spawnWithNoFreeWill(ModEntities.CLOVER_KNIGHT.get(), new BlockPos(8, 2, 4));
        h.assertTrue(lucifero.phase() == 1 && !lucifero.mayUseUltimate(foe), "Phase 1 at full health, no ultimate");
        lucifero.setHealth(lucifero.getMaxHealth() * .5f);
        lucifero.updatePhase();
        h.assertTrue(lucifero.phase() == 2 && lucifero.mayUseUltimate(foe), "Below 75 % the common rule opens the ultimate");
        lucifero.setHealth(lucifero.getMaxHealth() * .3f);
        lucifero.updatePhase();
        h.assertTrue(lucifero.phase() == 3 && lucifero.mayUseUltimate(foe), "Phase 3 below 40 % keeps the ultimate open");
        lucifero.setHealth(lucifero.getMaxHealth());
        lucifero.updatePhase();
        h.assertTrue(lucifero.phase() == 3, "A phase never goes back");
        h.assertTrue(!lucifero.causeFallDamage(40, 1, lucifero.damageSources().fall()), "No fall damage for the boss");
        done(h, lucifero, foe);
    }

    @GameTest(template = "platform", batch = "gravity_rules")
    public static void luciferoKitAndCharacter(GameTestHelper h) {
        var gravity = MagicAttributes.GRAVITY;
        h.assertTrue(gravity instanceof GravityMagic && gravity.spells().size() == Technique.values().length,
                "Seven gravity spells");
        String[] order = {"kings_finger", "gravity_crush", "singularity", "gravity_reversal", "gravity_ring", "kings_fist",
                "devil_king_gravity"};
        for (int i = 0; i < order.length; i++) {
            h.assertTrue(gravity.spells().get(i).id().equals(order[i]), "Spell " + i + " is " + order[i]);
        }
        Spell ultimate = gravity.spells().get(6);
        h.assertTrue(ultimate.isUltimate() && ultimate.chargeable(), "The Devil King's Gravity is a charged ultimate");
        Set<String> seen = new HashSet<>();
        for (var attribute : MagicAttributes.all()) for (Spell spell : attribute.spells()) {
            h.assertTrue(seen.add(spell.id()), "Duplicate spell id " + spell.id());
        }
        h.assertTrue(gravity.grimoireModel().equals("gravity_grimoire"), "Lucifero has his own grimoire, not Yami's");
        for (String asset : new String[]{"geo/gravity_grimoire.geo.json", "animations/gravity_grimoire.animation.json",
                "textures/item/gravity_grimoire.png"}) {
            h.assertTrue(GravityMagicTests.class.getResource("/assets/blackclover/" + asset) != null, "Missing " + asset);
        }
        h.assertTrue(RpgCharacters.get(RpgCharacters.LUCIFERO.id()).magic() == gravity, "Lucifero plays the gravity magic");
        var definition = RpgNpcDefinition.LUCIFERO;
        h.assertTrue(gravity.id().equals(definition.magic()), "The boss casts the gravity magic");
        h.assertTrue(definition.behavior() == RpgNpcDefinition.Temperament.HOSTILE
                && definition.hostileToFaction("clover_magic_knights") && definition.spawn().chance().getDefault() > 0
                && definition.spawn().chance().getDefault() <= .002 && definition.spawn().unique().getDefault(),
                "Hostile to all, unique and very rare natural spawn");
        for (String id : order) h.assertTrue(definition.knowsSpell(id), "The boss knows " + id);
        h.succeed();
    }

    @GameTest(template = "platform", batch = "gravity_rules")
    public static void gravityAppearanceAndPacketsRoundTrip(GameTestHelper h) {
        Mage mage = new Mage(h.getLevel());
        mage.data().setAttribute(MagicAttributes.GRAVITY.id());
        h.assertTrue(AppearanceEvents.look(mage) == Look.LUCIFERO, "The gravity magic gives Lucifero's appearance");
        mage.data().setAttribute(MagicAttributes.DARK.id());
        h.assertTrue(AppearanceEvents.look(mage) == Look.YAMI, "The dark magic still gives Yami's");
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        for (Look look : Look.values()) {
            var sent = new AppearancePacket(12, look);
            sent.encode(buffer);
            h.assertTrue(new AppearancePacket(buffer).equals(sent) && !buffer.isReadable(), "AppearancePacket " + look);
        }
        for (GravityFxPacket.Shape shape : GravityFxPacket.Shape.values()) {
            var sent = new GravityFxPacket(shape, 7, new Vec3(1.5, 64, -2), new Vec3(-3, 70.5, 9), 2.5f, 40,
                    new int[]{1, -2, 300000});
            sent.encode(buffer);
            var read = new GravityFxPacket(buffer);
            h.assertTrue(read.shape() == shape && read.owner() == 7 && read.start().equals(sent.start())
                    && read.end().equals(sent.end()) && read.size() == 2.5f && read.ticks() == 40
                    && java.util.Arrays.equals(read.extra(), sent.extra()) && !buffer.isReadable(), "GravityFxPacket " + shape);
        }
        h.succeed();
    }

    // ------------------------------------------------------------------------------- confinement et remise en etat

    /*
     * Les zones de gravite (Ecrasement 14 blocs, Renversement 10, aura 10) deborderaient sur les scenes voisines,
     * alignees a 9 blocs : les lots qui les lancent les reduisent, puis rendent la configuration.
     */
    private static double scale = -1, aura = -1, fist = -1, destruction = -1;
    private static Boolean craters;

    private static void confine(double zone) {
        if (scale < 0) scale = BCConfig.GRAVITY_SCALE.get();
        if (aura < 0) aura = BCConfig.GRAVITY_FIELD_RADIUS.get();
        if (fist < 0) fist = BCConfig.GRAVITY_FIST_DISTANCE.get();
        if (destruction < 0) destruction = BCConfig.DESTRUCTION_SCALE.get();
        if (craters == null) craters = BCConfig.GRAVITY_FIELD_CRATERS.get();
        // Les crateres secondaires deborderaient sur les scenes voisines : seul le lot des crateres les garde.
        BCConfig.GRAVITY_FIELD_CRATERS.set(zone == CRATER_ZONE);
        BCConfig.GRAVITY_SCALE.set(zone);
        // Champ de 64 blocs et poing de 160 : ramenes a la taille d'une scene (alignees a 9 blocs).
        BCConfig.GRAVITY_FIELD_RADIUS.set(4.0);
        BCConfig.GRAVITY_FIST_DISTANCE.set(24.0);
        BCConfig.DESTRUCTION_SCALE.set(1.0);
    }

    private static void unconfine(ServerLevel level) {
        if (scale >= 0) BCConfig.GRAVITY_SCALE.set(scale);
        if (aura >= 0) BCConfig.GRAVITY_FIELD_RADIUS.set(aura);
        if (fist >= 0) BCConfig.GRAVITY_FIST_DISTANCE.set(fist);
        if (destruction >= 0) BCConfig.DESTRUCTION_SCALE.set(destruction);
        if (craters != null) BCConfig.GRAVITY_FIELD_CRATERS.set(craters);
        craters = null;
        scale = aura = fist = destruction = -1;
        // Un test qui echoue n'appelle pas done() : son Lucifero garderait son champ, revenu a 64 blocs, et
        // plaquerait les PNJ des lots suivants. Les lots s'executent l'un apres l'autre, aucun autre n'en a besoin.
        for (var devil : level.getEntities(ModEntities.LUCIFERO.get(), devil -> true)) devil.discard();
        com.blackclover.mod.magic.Destruction.clearJobs(level);
        BlockHistory.rewind(level, Vec3.ZERO, 1e7, Long.MAX_VALUE / 4);
    }

    @BeforeBatch(batch = "gravity_spells")
    public static void confineSpells(ServerLevel level) { confine(.3); }

    @AfterBatch(batch = "gravity_spells")
    public static void restoreSpells(ServerLevel level) { unconfine(level); }

    // Ecrasement de 64 blocs en jeu : seul dans son lot, ramene a 7 blocs (cratere central de 4).
    @BeforeBatch(batch = "gravity_crush")
    public static void confineCrush(ServerLevel level) { confine(.11); }

    @AfterBatch(batch = "gravity_crush")
    public static void restoreCrush(ServerLevel level) { unconfine(level); }

    @BeforeBatch(batch = "gravity_tunnel")
    public static void confineTunnel(ServerLevel level) { confine(1); }

    @AfterBatch(batch = "gravity_tunnel")
    public static void restoreTunnel(ServerLevel level) { unconfine(level); }

    @BeforeBatch(batch = "gravity_fist")
    public static void confineFist(ServerLevel level) {
        // Les scenes voisines tournent en meme temps : vol court et cratere d'atterrissage d'un bloc.
        confine(.2);
        BCConfig.GRAVITY_FIST_DISTANCE.set(18.0);
    }

    @AfterBatch(batch = "gravity_fist")
    public static void restoreFist(ServerLevel level) {
        for (long chunk : FORCED) level.setChunkForced(net.minecraft.world.level.ChunkPos.getX(chunk),
                net.minecraft.world.level.ChunkPos.getZ(chunk), false);
        FORCED.clear();
        unconfine(level);
    }

    /** Chunks simules le temps du lot du Poing, rendus ensuite. */
    private static final Set<Long> FORCED = new HashSet<>();

    /** Simule les chunks sur {@code length} blocs devant la scene (+x), la ou la cible du Poing s'envole. */
    private static void simulateAhead(GameTestHelper h, int length) {
        BlockPos start = h.absolutePos(new BlockPos(0, 2, 4));
        for (int dx = 0; dx <= length; dx += 8) {
            var chunk = new net.minecraft.world.level.ChunkPos(start.offset(dx, 0, 0));
            if (FORCED.add(chunk.toLong())) h.getLevel().setChunkForced(chunk.x, chunk.z, true);
        }
    }

    @BeforeBatch(batch = "gravity_crater")
    public static void confineCrater(ServerLevel level) { confine(CRATER_ZONE); }

    private static final double CRATER_ZONE = .99;

    @AfterBatch(batch = "gravity_crater")
    public static void restoreCrater(ServerLevel level) { unconfine(level); }

    @BeforeBatch(batch = "gravity_rules")
    public static void confineRules(ServerLevel level) { confine(.3); }

    @AfterBatch(batch = "gravity_rules")
    public static void restoreRules(ServerLevel level) { unconfine(level); }

    // ---------------------------------------------------------------------------------------------- outils

    private static void floor(GameTestHelper h) {
        // Des PNJ laisses par d'autres lots fausseraient les degats : on vide la scene, et elle seule, car les
        // autres tests du meme lot tournent en meme temps a quelques blocs.
        AABB scene = new AABB(h.absolutePos(BlockPos.ZERO), h.absolutePos(new BlockPos(9, 8, 9)));
        h.getLevel().getEntitiesOfClass(Mob.class, scene).forEach(Mob::discard);
        for (int x = 0; x <= 8; x++) for (int z = 0; z <= 8; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    private static LuciferoEntity lucifero(GameTestHelper h, BlockPos at) {
        var lucifero = h.spawnWithNoFreeWill(ModEntities.LUCIFERO.get(), at);
        lucifero.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(lucifero.blockPosition()),
                MobSpawnType.SPAWN_EGG, null, null);
        lucifero.skipEntrance();
        return lucifero;
    }

    private static <T extends RpgNpcEntity> T target(GameTestHelper h, EntityType<T> type, BlockPos at) {
        T target = h.spawnWithNoFreeWill(type, at);
        target.finalizeSpawn(h.getLevel(), h.getLevel().getCurrentDifficultyAt(target.blockPosition()),
                MobSpawnType.SPAWN_EGG, null, null);
        // Ces tests portent sur les sorts : la cible n'esquive pas.
        CombatEvasion.exhaust(target);
        h.onEachTick(() -> CombatEvasion.exhaust(target));
        return target;
    }

    private static Mage mage(GameTestHelper h, double x, double z) {
        Mage mage = new Mage(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        mage.moveTo(at.x, at.y, at.z, 0, 0);
        h.assertTrue(h.getLevel().addFreshEntity(mage), "The caster must be tracked");
        mage.setOnGround(true);
        mage.data().setAttribute(MagicAttributes.GRAVITY.id());
        mage.data().setLevel(30);
        mage.data().setMana(mage.data().maxMana());
        return mage;
    }

    private static void done(GameTestHelper h, net.minecraft.world.entity.Entity... entities) {
        for (var entity : entities) {
            if (entity instanceof net.minecraft.world.entity.LivingEntity living) GravityCombat.cancel(living);
            entity.discard();
        }
        h.succeed();
    }
}
