package com.blackclover.mod.entity.ai;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.mobility.GroundMotion;
import com.blackclover.mod.rpg.RpgStat;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/** Ground motion shares the acceleration and collision approach of the player dash prototype. */
final class NpcDash {
    private Vec3 heading = Vec3.ZERO;
    private Vec3 origin;
    private double distance;
    private int duration;
    private double stepLimit;
    private int phase;
    private long readyAt;
    private long lastTick;

    boolean start(RpgNpcEntity npc, Vec3 direction, double requestedDistance) {
        long now = npc.level().getGameTime();
        if (active() || now < readyAt || !canMove(npc)) return false;
        Vec3 forward = direction.multiply(1, 0, 1).normalize();
        double max = npc.definition().dashDistance() * (1 + npc.definition().bonus(RpgStat.AGILITY));
        double length = Math.min(Math.min(max, 10), requestedDistance);
        double mobility = npc.definition().combatMobility();
        int travelTicks = Math.max(5, (int) Math.ceil(GroundMotion.TRAVEL_TICKS / mobility));
        if (forward.lengthSqr() == 0 || length < 1
                || GroundMotion.clipStep(npc, forward.scale(GroundMotion.distanceAt(length, 0, travelTicks)), true)
                .horizontalDistance() < .08) return false;

        heading = forward;
        origin = npc.position();
        distance = length;
        duration = travelTicks;
        stepLimit = 1.05 * mobility;
        phase = 0;
        readyAt = now + npc.definition().dashCooldown();
        lastTick = now - 1;
        npc.getNavigation().stop();
        npc.onCombatDash(heading);
        npc.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, .65f, 1.2f);
        tick(npc);
        return true;
    }

    boolean active() { return origin != null; }

    void tick(RpgNpcEntity npc) {
        long now = npc.level().getGameTime();
        if (!active()) return;
        if (!canMove(npc) || now != lastTick + 1 || phase >= duration) {
            stop(npc);
            return;
        }
        lastTick = now;
        double covered = npc.position().subtract(origin).dot(heading);
        double step = Math.min(stepLimit, Math.max(0, GroundMotion.distanceAt(distance, phase, duration) - covered));
        Vec3 allowed = GroundMotion.clipStep(npc, heading.scale(step), true);
        if (step > .025 && allowed.horizontalDistance() <= .025) {
            stop(npc);
            return;
        }
        npc.setZza(0);
        velocity(npc, allowed);
        if (phase++ % 3 == 0) {
            ((ServerLevel) npc.level()).sendParticles(ParticleTypes.CLOUD,
                    npc.getX(), npc.getY() + .15, npc.getZ(), 4, .21, .08, .21, .02);
        }
    }

    void stop(RpgNpcEntity npc) {
        if (!active()) return;
        origin = null;
        velocity(npc, Vec3.ZERO);
    }

    private static boolean canMove(RpgNpcEntity npc) {
        return npc.isAlive() && npc.onGround() && !npc.isPassenger() && !npc.isInWaterOrBubble()
                && !npc.isInLava() && !TimeStop.isFrozen(npc);
    }

    private static void velocity(RpgNpcEntity npc, Vec3 step) {
        npc.setDeltaMovement(step.x, npc.getDeltaMovement().y, step.z);
        npc.hurtMarked = true;
    }
}
