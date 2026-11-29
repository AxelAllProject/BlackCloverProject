package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeState;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
