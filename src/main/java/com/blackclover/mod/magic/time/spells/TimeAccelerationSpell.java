package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeState;
import com.blackclover.mod.mobility.GroundMotion;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Acceleration temporelle [LORE, sans nom] — vitesse immense (ch. 35 : il apparait entre deux mages et les tue
 * avant qu'ils reagissent ; ch. 143 : il surpasse Patolli).
 * Julius accelere son propre temps : dash instantane, puis quelques secondes de vitesse extreme ;
 * ses coups enchainent sans temps de recuperation de la cible (voir TimeEvents).
 */
public class TimeAccelerationSpell extends Spell {
    public static final UUID ATTACK_SPEED_ID = UUID.fromString("3b7c6a52-1c4e-4f7e-9d0e-6a1b2c3d4e5f");
    public static final double DASH_DISTANCE = 10;

    public TimeAccelerationSpell(Builder b) { super(b); }

    @Override
    public NpcUse npcUse() { return new NpcUse(NpcRole.BUFF, 0, 24); }

    /** Une Acceleration au plus toutes les 8 s : elle dure 4,5 s par defaut ({@code julius.npcAccelerationTicks}). */
    @Override
    public int npcCooldownTicks() { return 160; }

    /**
     * Acceleration du PNJ : Tempo maximal commun (coups plus courts, dashs plus longs, pas eclair) pendant
     * {@code julius.npcAccelerationTicks}. Aucun effet propre a la magie : le Tempo se voit deja en jeu.
     */
    static void accelerate(RpgNpcEntity caster) {
        com.blackclover.mod.combat.CombatTempo.surge(caster, com.blackclover.mod.config.BCConfig.JULIUS_ACCELERATION_TICKS.get());
    }

    @Override
    public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
        if (!caster.hasLineOfSight(target) || caster.isPassenger() || caster.onClimbable()
                || caster.isInWaterOrBubble() || caster.isInLava()) return false;
        ServerLevel level = (ServerLevel) caster.level();
        Vec3 start = caster.position();
        Vec3 lead = target.getDeltaMovement().multiply(1.5, 0, 1.5);
        if (lead.lengthSqr() > 2.25) lead = lead.normalize().scale(1.5);
        Vec3 delta = target.position().add(lead).subtract(start);
        Vec3 heading = delta.multiply(1, 0, 1).normalize();
        if (heading.lengthSqr() == 0) heading = Vec3.directionFromRotation(0, caster.getYRot());
        Vec3 side = new Vec3(-heading.z, 0, heading.x).scale(caster.getRandom().nextBoolean() ? 2.5 : -2.5);
        Vec3 flank = delta.subtract(heading.scale(1.25));
        flank = new Vec3(flank.x, Math.max(-4, Math.min(4, flank.y)), flank.z);
        Vec3 first = npcStep(caster, flank.add(side));
        Vec3 second = npcStep(caster, flank.subtract(side));
        Vec3 path = first.lengthSqr() >= second.lengthSqr() - .01 ? first : second;
        if (path.lengthSqr() < 2.25) {
            // Pas de place pour le pas de cote : l'Acceleration se declenche sur place.
            accelerate(caster);
            level.sendParticles(ModParticles.TIME_SPARK.get(), start.x, start.y + 1, start.z, 16, .25, .6, .25, .03);
            SpellUtil.sound(level, start, SoundEvents.AMETHYST_BLOCK_CHIME, .8f, 1.6f);
            return true;
        }
        Vec3 end = start.add(path);
        caster.getNavigation().stop();
        caster.teleportTo(end.x, end.y, end.z);
        caster.setDeltaMovement(heading.scale(.26).add(0, Math.abs(path.y) > .7 ? .12 : caster.getDeltaMovement().y, 0));
        caster.fallDistance = 0;
        caster.lookAt(target, 360, 360);
        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 36, 1, false, false));
        trail(level, start, end);
        for (Vec3 echo : new Vec3[] {start, end}) {
            level.sendParticles(ModParticles.TIME_SPARK.get(), echo.x, echo.y + 1, echo.z, 12, .23, .55, .23, .02);
        }
        SpellUtil.sound(level, start, SoundEvents.AMETHYST_BLOCK_CHIME, .8f, 1.6f);
        SpellUtil.sound(level, end, SoundEvents.BELL_BLOCK, .55f, 1.9f);
        accelerate(caster);
        return true;
    }

    private static Vec3 npcStep(RpgNpcEntity caster, Vec3 desired) {
        if (desired.lengthSqr() > DASH_DISTANCE * DASH_DISTANCE) desired = desired.normalize().scale(DASH_DISTANCE);
        // Check the swept volume, then sample the actual diagonal rather than trusting axis clipping alone.
        Vec3 clipped = GroundMotion.clipStep(caster, desired, false);
        AABB start = caster.getBoundingBox();
        int steps = (int) Math.ceil(clipped.length() * 4);
        Vec3 last = Vec3.ZERO;
        for (int i = 1; i <= steps; i++) {
            Vec3 next = clipped.scale(i / (double) steps);
            AABB box = start.move(next);
            if (!caster.level().noCollision(caster, box)) break;
            last = next;
        }
        return last;
    }

    public static void trail(ServerLevel level, Vec3 start, Vec3 end) {
        int steps = Math.min(18, Math.max(1, (int) Math.ceil(start.distanceTo(end) * 2)));
        for (int i = 0; i <= steps; i++) {
            Vec3 point = start.lerp(end, i / (double) steps);
            level.sendParticles(ModParticles.CHRONO_STREAK.get(), point.x, point.y + 1, point.z, 2, .12, .32, .12, .01);
        }
    }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        Vec3 start = caster.position();
        Vec3 look = caster.getViewVector(1f);
        Vec3 dir = new Vec3(look.x, Math.max(-0.2, Math.min(0.5, look.y)), look.z).normalize();

        // Dash : avance par pas de 0,5 bloc tant que la place est libre
        Vec3 end = start;
        AABB box = caster.getBoundingBox();
        for (double d = 0.5; d <= DASH_DISTANCE; d += 0.5) {
            Vec3 offset = dir.scale(d);
            AABB destination = box.move(offset);
            if (!level.hasChunksAt(BlockPos.containing(destination.minX, destination.minY, destination.minZ),
                    BlockPos.containing(destination.maxX, destination.maxY, destination.maxZ))
                    || !level.getWorldBorder().isWithinBounds(destination)
                    || !level.noCollision(caster, destination)) break;
            end = start.add(offset);
        }
        // Images remanentes le long du trajet
        Vec3 path = end.subtract(start);
        int steps = (int) Math.max(1, path.length() * 2);
        for (int i = 0; i <= steps; i++) {
            Vec3 p = start.add(path.scale(i / (double) steps));
            level.sendParticles(ModParticles.CHRONO_STREAK.get(), p.x, p.y + 1, p.z, 3, 0.2, 0.5, 0.2, 0);
        }
        caster.teleportTo(end.x, end.y, end.z);
        caster.fallDistance = 0;

        int duration = 100 + 2 * ctx.level();
        TimeState.of(caster.getUUID()).accelerationUntil = level.getGameTime() + duration;
        caster.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration, 3, false, false, true));
        caster.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, duration, 2, false, false, true));
        caster.addEffect(new MobEffectInstance(MobEffects.JUMP, duration, 1, false, false, true));
        AttributeInstance atk = caster.getAttribute(Attributes.ATTACK_SPEED);
        if (atk != null && atk.getModifier(ATTACK_SPEED_ID) == null) {
            atk.addTransientModifier(new AttributeModifier(ATTACK_SPEED_ID, "blackclover time acceleration", 4.0, AttributeModifier.Operation.ADDITION));
        }

        SpellUtil.sound(level, start, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 1.7f);
        SpellUtil.sound(level, end, SoundEvents.BELL_BLOCK, 0.5f, 2.0f);
        SpellUtil.screenFx(caster, 0.8f, 5, 0.12f, 0);
        return true;
    }

    /** Fin de l'acceleration : retire le bonus de vitesse d'attaque. */
    public static void tickAcceleration(ServerPlayer caster, TimeState state) {
        long now = caster.level().getGameTime();
        AttributeInstance atk = caster.getAttribute(Attributes.ATTACK_SPEED);
        if (now >= state.accelerationUntil) {
            if (atk != null && atk.getModifier(ATTACK_SPEED_ID) != null) atk.removeModifier(ATTACK_SPEED_ID);
            return;
        }
        if (caster.tickCount % 2 == 0 && caster.getDeltaMovement().horizontalDistanceSqr() > 0.01) {
            caster.serverLevel().sendParticles(ModParticles.TIME_STREAK.get(), caster.getX(), caster.getY() + 1, caster.getZ(), 2, 0.2, 0.4, 0.2, 0);
        }
    }
}
