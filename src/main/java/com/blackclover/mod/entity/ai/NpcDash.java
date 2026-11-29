package com.blackclover.mod.entity.ai;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.rpg.RpgStat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Ground motion shares the acceleration and collision approach of the player dash prototype. */
final class NpcDash {
    private static final double[] TRAVEL = {.075, .205, .355, .510, .660, .775, .865, .930, .975, 1};
    private Vec3 heading = Vec3.ZERO;
    private Vec3 origin;
    private double distance;
    private int phase;
    private long readyAt;
    private long lastTick;

    boolean start(RpgNpcEntity npc, Vec3 direction, double requestedDistance) {
        long now = npc.level().getGameTime();
        if (active() || now < readyAt || !canMove(npc)) return false;
        Vec3 forward = direction.multiply(1, 0, 1).normalize();
        double max = npc.definition().dashDistance() * (1 + npc.definition().bonus(RpgStat.AGILITY));
        double length = Math.min(Math.min(max, 10), requestedDistance);
        if (forward.lengthSqr() == 0 || length < 1
                || allowedStep(npc, forward.scale(length * TRAVEL[0])) < .08) return false;

        heading = forward;
        origin = npc.position();
        distance = length;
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
        if (!canMove(npc) || now != lastTick + 1 || phase >= TRAVEL.length) {
            stop(npc);
            return;
        }
        lastTick = now;
        double covered = npc.position().subtract(origin).dot(heading);
        double step = Math.min(1.05, Math.max(0, distance * TRAVEL[phase] - covered));
        double allowed = allowedStep(npc, heading.scale(step));
        if (step > .025 && allowed <= .025) {
            stop(npc);
            return;
        }
        npc.setZza(0);
        velocity(npc, heading.scale(allowed));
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

    private static double allowedStep(RpgNpcEntity npc, Vec3 step) {
        var level = npc.level();
        var box = npc.getBoundingBox();
        var swept = box.expandTowards(step);
        if (!level.getWorldBorder().isWithinBounds(swept)
                || !level.hasChunksAt(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))) return 0;
        var clipped = Entity.collideBoundingBox(npc, step, box, level, level.getEntityCollisions(npc, swept));
        double fraction = 1;
        if (Math.abs(step.x) > 1e-6) fraction = Math.min(fraction, clipped.x / step.x);
        if (Math.abs(step.z) > 1e-6) fraction = Math.min(fraction, clipped.z / step.z);
        if (!level.getBlockCollisions(npc, box.move(step.scale(fraction)).move(0, -.35, 0)).iterator().hasNext()) return 0;
        return Math.max(0, fraction) * step.horizontalDistance();
    }

    private static void velocity(RpgNpcEntity npc, Vec3 step) {
        npc.setDeltaMovement(step.x, npc.getDeltaMovement().y, step.z);
        npc.hurtMarked = true;
    }
}
