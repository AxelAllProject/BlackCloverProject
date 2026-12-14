package com.blackclover.mod.mobility;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatEngine;
import com.blackclover.mod.combat.CombatTempo;
import com.blackclover.mod.combat.FlashStep;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.magic.Destruction;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.dark.DarkCombat;
import com.blackclover.mod.magic.light.LightCombat;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.ScreenFxPacket;
import com.blackclover.mod.rpg.RpgStat;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
    private static final int CLIP_TICKS = 12;
    private static final int INPUT_BUFFER = 18;
    /** Ticks d'attente apres un pas eclair avant de tracer son trait depuis la position atteinte. */
    private static final int STREAK_DELAY = 2;
    private static final Map<ServerPlayer, State> PLAYERS = new WeakHashMap<>();

    private GroundDash() {}

    public static boolean isDashing(ServerPlayer player) {
        State state = PLAYERS.get(player);
        return state != null && state.motion != null && !state.motion.braking;
    }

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
            } else if (!CombatEngine.hasActiveStrike(player) || CombatEngine.canCancelRecovery(player)) {
                // Annulation en recuperation : le dash prend la suite du coup des que ses contacts sont resolus.
                state.queued = null;
                start(player, state, intent);
            }
        }
    }

    private static boolean eligible(ServerPlayer player) {
        // Un corps projete peut encore dasher pendant la fenetre de reprise : c'est la sortie de juggle.
        return player.isAlive() && !player.isSpectator()
                && (player.onGround() || usesLight(player) || CombatEngine.canEscapeProjection(player))
                && !player.isPassenger() && !LightCombat.committed(player) && !DarkCombat.committed(player)
                && !CombatEngine.isStunned(player) && !com.blackclover.mod.magic.shadow.ShadowCombat.busy(player)
                && !player.getAbilities().flying && !player.isInWaterOrBubble() && !player.isInLava()
                && !player.isSleeping() && !player.isUsingItem() && !TimeStop.isFrozen(player)
                && !ManaCapability.get(player).map(ManaData::isCharging).orElse(false);
    }

    private static boolean usesLight(ServerPlayer player) {
        return SpellUtil.attributeOf(player) == MagicAttributes.LIGHT
                && com.blackclover.mod.item.GrimoireItem.hasOwnGrimoire(player, MagicAttributes.LIGHT.id());
    }

    private static void start(ServerPlayer player, State state, Intent intent) {
        DashDirection direction = DashDirection.fromInput(intent.forward, intent.left);
        var clip = EpicFightMobilityAnimations.clip(direction);
        LivingEntityPatch<?> patch = patch(player);
        if (clip == null || patch == null) return;

        Vec3 heading = DashDirection.heading(player.getYRot(), intent.forward, intent.left);
        double agility = 1 + RpgStats.bonus(player, RpgStat.AGILITY);
        boolean light = usesLight(player);
        // Le Tempo allonge le dash et raccourcit sa recharge, sans jamais passer sous le plancher.
        double distance = Math.min(10, BCConfig.DASH_DISTANCE.get() * direction.distanceFactor * agility
                * (light ? 1.24 : 1) * CombatTempo.dashDistance(player));
        // A Tempo eleve le dash devient un pas eclair : meme distance, parcourue en quelques ticks, corps masque.
        int flashTier = BCConfig.FLASH_STEP_TIER.get();
        boolean flash = flashTier > 0 && CombatTempo.tier(player) >= flashTier;
        int duration = flash ? BCConfig.FLASH_STEP_TICKS.get() : GroundMotion.TRAVEL_TICKS;
        Motion motion = new Motion(player.level(), player.position(), heading, distance, clip, duration, flash);
        if (GroundMotion.clipStep(player, heading.scale(GroundMotion.distanceAt(distance, 0)), false)
                .horizontalDistance() <= .025) return;

        state.motion = motion;
        state.readyAt = player.tickCount + CombatTempo.dashCooldown(player, BCConfig.DASH_COOLDOWN.get());
        CombatEngine.escapeProjection(player);
        CombatEngine.onDashStart(player, CLIP_TICKS);
        patch.playAnimationSynchronized(clip, 0);
        if (light) {
            if (!player.onGround()) player.setDeltaMovement(0, Math.max(.10, player.getDeltaMovement().y), 0);
            LightCombat.dashTrail(player, heading);
        }
        trail(player, heading, true);
        // Le corps reste masque jusqu'au trait, trace depuis la position reellement atteinte.
        if (flash) FlashStep.hide(player, duration + STREAK_DELAY + 1);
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
        if (motion.flash && !motion.streaked && phase >= motion.duration + STREAK_DELAY) {
            // La position du joueur vient de son client : on attend qu'elle ait rattrape l'arrivee.
            motion.streaked = true;
            FlashStep.streak(player, motion.origin, player.position());
        }
        if (motion.braking) return;
        double covered = player.position().subtract(motion.origin).dot(motion.heading);
        if (phase >= motion.duration || !motion.flash && covered >= motion.distance - .025) {
            brake(player, motion);
            return;
        }
        double step;
        if (motion.flash) {
            // Le pas eclair suit sa propre courbe : la position du joueur, envoyee par son client, arrive en
            // retard sur un trajet aussi court et ferait doubler le dernier pas.
            double before = phase == 0 ? 0 : GroundMotion.distanceAt(motion.distance, phase - 1, motion.duration);
            step = GroundMotion.distanceAt(motion.distance, phase, motion.duration) - before;
        } else {
            step = Math.max(0, GroundMotion.distanceAt(motion.distance, phase) - covered);
            step = Math.min(step, BCConfig.DASH_SPEED.get());
        }
        if (step <= .005) {
            setHorizontal(player, Vec3.ZERO);
            return;
        }
        Vec3 allowed = GroundMotion.clipStep(player, motion.heading.scale(step), false);
        if (allowed.horizontalDistance() <= .025) {
            // Une ruee lancee qui bute sur un mur en arrache la surface, par le service partage.
            if (phase < GroundMotion.TRAVEL_TICKS / 2) smash(player, motion);
            brake(player, motion);
            return;
        }
        setHorizontal(player, allowed);
        if (phase == 3 || phase == 6) trail(player, motion.heading, false);
    }

    /** Surface arrachee par une ruee stoppee net : meme file, meme budget et meme historique que les sorts. */
    private static void smash(ServerPlayer player, Motion motion) {
        double radius = BCConfig.DASH_IMPACT_RADIUS.get();
        if (radius <= 0) return;
        Vec3 wall = player.position().add(0, player.getBbHeight() * .5, 0).add(motion.heading.scale(.8));
        Destruction.crater(player.serverLevel(), player, BlockPos.containing(wall.x, wall.y, wall.z),
                radius, Math.max(1, radius * .7), BCConfig.MELEE_RESISTANCE.get());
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
        int particles = (int) Math.round((launch ? 10 : 4) * BCConfig.PARTICLE_INTENSITY.get()
                * CombatTempo.trail(player));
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
        final int duration;
        final boolean flash;
        boolean streaked;
        int tick;
        boolean braking;

        Motion(Level level, Vec3 origin, Vec3 heading, double distance, AnimationAccessor<StaticAnimation> clip,
               int duration, boolean flash) {
            this.level = level;
            this.origin = origin;
            this.heading = heading;
            this.distance = distance;
            this.clip = clip;
            this.duration = duration;
            this.flash = flash;
        }
    }
}
