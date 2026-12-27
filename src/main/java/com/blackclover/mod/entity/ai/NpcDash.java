package com.blackclover.mod.entity.ai;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.combat.FlashStep;
import com.blackclover.mod.combat.CombatTempo;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.mobility.GroundMotion;
import com.blackclover.mod.rpg.RpgStat;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** NPC dash with a shared cooldown for ground movement, evasion and aerial pursuit. */
final class NpcDash {
    private Vec3 heading = Vec3.ZERO;
    private Vec3 origin;
    private double distance;
    private int duration;
    private double stepLimit;
    private int phase;
    private int hurtAtStart;
    private LivingEntity pursuit;
    private boolean aerial;
    private boolean completed;
    /** Pas eclair : trajet en quelques ticks, corps masque, trait a l'arrivee. */
    private boolean flash;
    private long readyAt;
    private long lastTick;

    boolean start(RpgNpcEntity npc, Vec3 direction, double requestedDistance) {
        return start(npc, direction, requestedDistance, null, false);
    }

    boolean evade(RpgNpcEntity npc, Vec3 direction, double distance) {
        return start(npc, direction, distance, null, !npc.onGround());
    }

    boolean intercept(RpgNpcEntity npc, LivingEntity target, double reach) {
        Vec3 delta = target.position().subtract(npc.position());
        return start(npc, delta, Math.max(1.15, delta.horizontalDistance() - reach * .50), target, true);
    }

    private boolean start(RpgNpcEntity npc, Vec3 direction, double requestedDistance, LivingEntity target, boolean air) {
        long now = npc.level().getGameTime();
        if (active() || now < readyAt || !canMove(npc, air)) return false;
        Vec3 forward = direction.multiply(1, 0, 1).normalize();
        double max = npc.definition().dashDistance() * (1 + npc.definition().bonus(RpgStat.AGILITY));
        double length = Math.min(Math.min(max, 10), requestedDistance);
        double mobility = npc.definition().combatMobility();
        int travelTicks = Math.max(5, (int) Math.ceil(GroundMotion.TRAVEL_TICKS / mobility));
        if (air) travelTicks = 5;
        // A Tempo eleve, un dash au sol devient un pas eclair, comme celui du joueur.
        int flashTier = BCConfig.FLASH_STEP_TIER.get();
        boolean flashing = target == null && !air && flashTier > 0 && CombatTempo.tier(npc) >= flashTier;
        if (flashing) travelTicks = BCConfig.FLASH_STEP_TICKS.get();
        Vec3 first = target != null ? airStep(npc, target, length / travelTicks)
                : forward.scale(GroundMotion.distanceAt(length, 0, travelTicks));
        if (length < 1 || GroundMotion.clipStep(npc, first, !air && npc.onGround()).lengthSqr() < .08 * .08) return false;

        heading = forward;
        origin = npc.position();
        distance = length;
        duration = travelTicks;
        stepLimit = flashing ? length : 1.05 * mobility;
        flash = flashing;
        phase = 0;
        completed = false;
        pursuit = target;
        aerial = air;
        hurtAtStart = npc.getLastHurtByMobTimestamp();
        readyAt = now + CombatTempo.dashCooldown(npc, npc.definition().dashCooldown());
        lastTick = now - 1;
        npc.getNavigation().stop();
        npc.onCombatDash(heading);
        npc.playSound(air ? SoundEvents.TRIDENT_RIPTIDE_1 : SoundEvents.PLAYER_ATTACK_SWEEP, .7f, air ? 1.4f : 1.2f);
        if (flash) FlashStep.hide(npc, travelTicks + 1);
        tick(npc);
        return true;
    }

    boolean active() { return origin != null; }
    boolean completed() { return completed; }

    void tick(RpgNpcEntity npc) {
        long now = npc.level().getGameTime();
        if (!active()) return;
        if (npc.getLastHurtByMobTimestamp() != hurtAtStart || TimeStop.isFrozen(npc)) {
            origin = null;
            pursuit = null;
            return;
        }
        if (!canMove(npc, aerial) || now != lastTick + 1 || phase >= duration
                || pursuit != null && (npc.getTarget() != pursuit || !pursuit.isAlive())) {
            completed = phase >= duration && now == lastTick + 1;
            stop(npc);
            return;
        }
        lastTick = now;
        double covered = npc.position().subtract(origin).dot(heading);
        double step = Math.min(stepLimit, Math.max(0, GroundMotion.distanceAt(distance, phase, duration) - covered));
        Vec3 requested = pursuit != null ? airStep(npc, pursuit, Math.min(stepLimit, distance / duration)) : heading.scale(step);
        Vec3 allowed = GroundMotion.clipStep(npc, requested, !aerial && npc.onGround());
        if (requested.lengthSqr() > .025 * .025 && allowed.lengthSqr() <= .025 * .025) {
            stop(npc);
            return;
        }
        npc.setZza(0);
        npc.setXxa(0);
        velocity(npc, allowed, pursuit != null);
        if (phase++ % (aerial ? 2 : 3) == 0) {
            ((ServerLevel) npc.level()).sendParticles(aerial ? ParticleTypes.POOF : ParticleTypes.CLOUD,
                    npc.getX(), npc.getY() + (aerial ? .65 : .15), npc.getZ(), 4, .21, .08, .21, .02);
        }
    }

    private static Vec3 airStep(RpgNpcEntity npc, LivingEntity target, double horizontalLimit) {
        Vec3 delta = target.position().subtract(npc.position());
        Vec3 lead = target.getDeltaMovement();
        Vec3 horizontal = delta.add(lead.x * 1.5, 0, lead.z * 1.5).multiply(1, 0, 1);
        double advance = Mth.clamp((delta.horizontalDistance() - 1.45) * .55, 0, horizontalLimit);
        double y = Mth.clamp((delta.y + lead.y * 2) * .35 + .1, -.38, .52);
        if (npc.onGround()) y = Math.max(.34, y);
        return horizontal.normalize().scale(advance).add(0, y, 0);
    }

    void stop(RpgNpcEntity npc) {
        if (!active()) return;
        if (flash) FlashStep.streak(npc, origin, npc.position());
        flash = false;
        origin = null;
        pursuit = null;
        if (npc.getLastHurtByMobTimestamp() == hurtAtStart && !TimeStop.isFrozen(npc)) velocity(npc, Vec3.ZERO, false);
    }

    private static boolean canMove(RpgNpcEntity npc, boolean air) {
        return npc.isAlive() && (air ? !npc.onClimbable() : npc.grounded()) && !npc.isPassenger() && !npc.isInWaterOrBubble()
                && !npc.isInLava() && !TimeStop.isFrozen(npc);
    }

    private static void velocity(RpgNpcEntity npc, Vec3 step, boolean air) {
        npc.setDeltaMovement(step.x, air ? step.y : npc.getDeltaMovement().y, step.z);
        npc.hurtMarked = true;
    }
}
