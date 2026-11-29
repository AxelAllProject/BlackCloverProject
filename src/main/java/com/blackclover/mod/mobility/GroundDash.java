package com.blackclover.mod.mobility;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.ScreenFxPacket;
import com.blackclover.mod.rpg.RpgStat;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class GroundDash {
    private static final DustParticleOptions AIR_SPARK =
            new DustParticleOptions(new Vector3f(.74f, .87f, .96f), .55f);
    // Cumulative fraction of distance after each tick. Fast extension, then short braking.
    private static final double[] TRAVEL = {.075, .205, .355, .510, .660, .775, .865, .930, .975, 1};
    private static final int CLIP_TICKS = 12;
    private static final int INPUT_BUFFER = 18;
    private static final Map<ServerPlayer, State> PLAYERS = new WeakHashMap<>();

    private GroundDash() {}

    public static void request(ServerPlayer player, int forward, int left) {
        if (Math.abs(forward) > 1 || Math.abs(left) > 1 || !eligible(player)) return;
        State state = PLAYERS.computeIfAbsent(player, ignored -> new State());
        if (state.motion != null || player.tickCount < state.readyAt) return;
        if (state.queued == null) state.queued = new Intent(forward, left, player.tickCount + INPUT_BUFFER);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        State state = PLAYERS.get(player);
        if (state == null) return;
        if (!eligible(player)) {
            state.queued = null;
            interrupt(player, state);
            return;
        }
        if (state.motion != null) {
            tickMotion(player, state);
        } else if (state.queued != null) {
            Intent intent = state.queued;
            if (player.tickCount > intent.expires) {
                state.queued = null;
            } else if (!CombatEngine.hasActiveStrike(player)) {
                state.queued = null;
                start(player, state, intent);
            }
        }
    }

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && player.onGround() && !player.isPassenger()
                && !player.getAbilities().flying && !player.isInWaterOrBubble() && !player.isInLava()
                && !player.isSleeping() && !player.isUsingItem() && !TimeStop.isFrozen(player)
                && !ManaCapability.get(player).map(ManaData::isCharging).orElse(false);
    }

    private static void start(ServerPlayer player, State state, Intent intent) {
        DashDirection direction = DashDirection.fromInput(intent.forward, intent.left);
        var clip = EpicFightMobilityAnimations.clip(direction);
        LivingEntityPatch<?> patch = patch(player);
        if (clip == null || patch == null) return;

        Vec3 heading = DashDirection.heading(player.getYRot(), intent.forward, intent.left);
        double agility = 1 + RpgStats.bonus(player, RpgStat.AGILITY);
        double distance = Math.min(10, BCConfig.DASH_DISTANCE.get() * direction.distanceFactor * agility);
        Motion motion = new Motion(player.level(), player.position(), heading, distance, clip);
        if (allowedStep(player, heading.scale(distance * TRAVEL[0])) <= .025) return;

        state.motion = motion;
        state.readyAt = player.tickCount + BCConfig.DASH_COOLDOWN.get();
        CombatEngine.onDashStart(player, CLIP_TICKS);
        patch.playAnimationSynchronized(clip, 0);
        trail(player, heading, true);
        var level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, .65f, 1.20f);
        BCNetwork.sendTo(player, new ScreenFxPacket(.28f, 5, 0, 0));
        tickMotion(player, state);
    }

    private static void tickMotion(ServerPlayer player, State state) {
        Motion motion = state.motion;
        if (player.level() != motion.level) {
            state.motion = null;
            return;
        }
        int phase = motion.tick++;
        if (phase >= CLIP_TICKS) {
            state.motion = null;
            return;
        }
        if (motion.braking) return;
        double covered = player.position().subtract(motion.origin).dot(motion.heading);
        if (phase >= TRAVEL.length || covered >= motion.distance - .025) {
            brake(player, motion);
            return;
        }
        double step = Math.max(0, motion.distance * TRAVEL[phase] - covered);
        step = Math.min(step, BCConfig.DASH_SPEED.get());
        if (step <= .005) {
            setHorizontal(player, Vec3.ZERO);
            return;
        }
        double allowed = allowedStep(player, motion.heading.scale(step));
        if (allowed <= .025) {
            brake(player, motion);
            return;
        }
        setHorizontal(player, motion.heading.scale(allowed));
        if (phase == 3 || phase == 6) trail(player, motion.heading, false);
    }

    private static double allowedStep(ServerPlayer player, Vec3 requested) {
        var level = player.level();
        var box = player.getBoundingBox();
        var clipped = Entity.collideBoundingBox(player, requested, box, level,
                level.getEntityCollisions(player, box.expandTowards(requested)));
        // Keep the dash direction if either horizontal axis meets an obstacle.
        double ratio = 1;
        if (Math.abs(requested.x) > 1e-6) ratio = Math.min(ratio, clipped.x / requested.x);
        if (Math.abs(requested.z) > 1e-6) ratio = Math.min(ratio, clipped.z / requested.z);
        return Math.max(0, ratio) * requested.horizontalDistance();
    }

    private static void brake(ServerPlayer player, Motion motion) {
        motion.braking = true;
        setHorizontal(player, Vec3.ZERO);
    }

    private static void setHorizontal(ServerPlayer player, Vec3 step) {
        player.setDeltaMovement(step.x, player.getDeltaMovement().y, step.z);
        player.hurtMarked = true;
    }

    /** Let the strike use its usual timing. Dash motion and the melee lunge share one movement owner. */
    public static boolean yieldToStrike(ServerPlayer player) {
        State state = PLAYERS.get(player);
        if (state == null || state.motion == null) return false;
        interrupt(player, state);
        return true;
    }

    private static void interrupt(ServerPlayer player, State state) {
        Motion motion = state.motion;
        if (motion == null) return;
        state.motion = null;
        if (motion.level != player.level()) return;
        var patch = patch(player);
        if (patch != null) patch.stopPlaying(motion.clip);
    }

    private static LivingEntityPatch<?> patch(ServerPlayer player) {
        return EpicFightCapabilities.getEntityPatch(player, LivingEntityPatch.class);
    }

    private static void trail(ServerPlayer player, Vec3 heading, boolean launch) {
        int particles = (int) Math.round((launch ? 10 : 4) * BCConfig.PARTICLE_INTENSITY.get());
        if (particles <= 0) return;
        var level = player.serverLevel();
        Vec3 wake = player.position().subtract(heading.scale(.45));
        if (launch) level.sendParticles(ParticleTypes.CLOUD, wake.x, wake.y + .09, wake.z,
                Math.max(1, particles / 2), .18, .04, .18, .035);
        level.sendParticles(AIR_SPARK, wake.x, wake.y + .48, wake.z, particles, .28, .21, .28, .045);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            State state = PLAYERS.get(player);
            if (state != null) {
                state.queued = null;
                state.motion = null;
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) PLAYERS.remove(player);
    }

    private record Intent(int forward, int left, int expires) {}

    private static final class State {
        int readyAt;
        Intent queued;
        Motion motion;
    }

    private static final class Motion {
        final Level level;
        final Vec3 origin;
        final Vec3 heading;
        final double distance;
        final AnimationAccessor<StaticAnimation> clip;
        int tick;
        boolean braking;

        Motion(Level level, Vec3 origin, Vec3 heading, double distance, AnimationAccessor<StaticAnimation> clip) {
            this.level = level;
            this.origin = origin;
            this.heading = heading;
            this.distance = distance;
            this.clip = clip;
        }
    }
}
