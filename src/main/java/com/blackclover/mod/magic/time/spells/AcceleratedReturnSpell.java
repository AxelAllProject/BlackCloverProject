package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Renvoi accelere [LORE, sans nom] — ch. 144, ep. 93 : Julius attrape la lame de lumiere de Patolli
 * et la lui renvoie en l'accelerant.
 * Tous les projectiles figes autour de Julius repartent vers le point vise, beaucoup plus vite et plus fort ;
 * a l'impact, onde de choc (cratere si la destruction est activee).
 * [ADAPTATION] Les creatures figees par Julius sont aussi projetees vers la cible.
 */
public class AcceleratedReturnSpell extends Spell {
    public static final String TAG_POWER = "bcAccelPower";
    public static final String TAG_BY = "bcAccelBy";
    public static final double GATHER_RANGE = 20;

    public AcceleratedReturnSpell(Builder b) { super(b); }

    @Override
    public NpcUse npcUse() { return new NpcUse(NpcRole.COUNTER, 0, 34); }

    @Override
    public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
        if (!caster.hasLineOfSight(target)) return false;
        ServerLevel level = (ServerLevel) caster.level();
        Vec3 aim = target.getBoundingBox().getCenter();
        boolean returned = false;
        for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, caster.getBoundingBox().inflate(12),
                shot -> {
                    TimeStop.Frozen freeze = TimeStop.get(shot);
                    return freeze != null && caster.getUUID().equals(freeze.by)
                            && shot.getOwner() instanceof LivingEntity owner && caster.mayFight(owner)
                            && level.clip(new net.minecraft.world.level.ClipContext(shot.position(), aim,
                            net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE,
                            caster)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
                })) {
            TimeStop.release(projectile, false);
            Vec3 direction = aim.subtract(projectile.position()).normalize();
            projectile.setOwner(caster);
            projectile.setDeltaMovement(direction.scale(2.8));
            projectile.hasImpulse = true;
            if (projectile instanceof AbstractArrow arrow) {
                arrow.setBaseDamage(arrow.getBaseDamage() * 1.8);
                arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            } else if (projectile instanceof AbstractHurtingProjectile shot) {
                shot.xPower = direction.x * .15;
                shot.yPower = direction.y * .15;
                shot.zPower = direction.z * .15;
            }
            projectile.getPersistentData().putFloat(TAG_POWER, BCGameRules.destructionAllowed(level) ? 1.6f : 1.2f);
            returned = true;
        }
        if (returned) SpellUtil.sound(level, caster.position(), SoundEvents.TRIDENT_RIPTIDE_3, 1f, 1.5f);
        return returned;
    }

    @Override
    public float baseDamage() { return 9f; }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        Vec3 origin = caster.position();
        List<TimeStop.Frozen> projectiles = TimeStop.frozenProjectiles(level, origin, GATHER_RANGE);
        List<TimeStop.Frozen> living = TimeStop.frozenLiving(level, origin, GATHER_RANGE).stream()
                .filter(f -> caster.getUUID().equals(f.by)).toList();
        if (projectiles.isEmpty() && living.isEmpty()) {
            caster.displayClientMessage(Component.translatable("message.blackclover.nothing_to_return").withStyle(ChatFormatting.RED), true);
            return false;
        }

        Entity aimed = SpellUtil.raycastEntity(caster, 64, e -> e instanceof LivingEntity && !TimeStop.isFrozen(e));
        Vec3 target = aimed != null ? aimed.getBoundingBox().getCenter() : SpellUtil.aimPoint(caster, 64);
        float c = ctx.charge();
        float speed = 2.6f + 2.2f * c;
        float explosion = 1.2f + 1.6f * c + ctx.level() * 0.02f;

        for (TimeStop.Frozen f : projectiles) {
            Projectile p = (Projectile) f.entity;
            TimeStop.release(p, false);
            Vec3 dir = target.subtract(p.position()).normalize();
            p.setOwner(caster);
            p.setDeltaMovement(dir.scale(speed));
            p.hasImpulse = true;
            if (p instanceof AbstractArrow arrow) {
                arrow.setBaseDamage(arrow.getBaseDamage() * (1.5 + c) + scaledDamage(ctx) * 0.15);
                arrow.setCritArrow(true);
                arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
            } else if (p instanceof AbstractHurtingProjectile hp) {
                double accel = 0.1 * (1.5 + c);
                hp.xPower = dir.x * accel;
                hp.yPower = dir.y * accel;
                hp.zPower = dir.z * accel;
            }
            CompoundTag tag = p.getPersistentData();
            tag.putFloat(TAG_POWER, explosion);
            tag.putUUID(TAG_BY, caster.getUUID());
            ChronoStasisSpell.beam(level, p.position(), p.position().add(dir.scale(4)));
        }

        // [ADAPTATION] Creatures figees : le temps accumule les projette vers la cible
        for (TimeStop.Frozen f : living) {
            LivingEntity e = (LivingEntity) f.entity;
            TimeStop.release(e, false);
            Vec3 dir = target.subtract(e.position()).normalize();
            e.setDeltaMovement(dir.x * (1.6 + c), 0.4 + 0.3 * c, dir.z * (1.6 + c));
            e.hurtMarked = true;
            SpellUtil.hurt(e, caster, scaledDamage(ctx), "Renvoi accelere");
            level.sendParticles(ModParticles.TIME_STREAK.get(), e.getX(), e.getY(0.5), e.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
        }

        SpellUtil.sound(level, caster.position(), SoundEvents.TRIDENT_RIPTIDE_3, 1f, 1.5f);
        SpellUtil.sound(level, caster.position(), SoundEvents.BELL_BLOCK, 0.7f, 1.4f);
        SpellUtil.screenFx(caster, 1.2f, 8, 0.1f, 2);
        return true;
    }

    @Override
    public void chargeTick(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        // Les projectiles figes vibrent et se tournent vers la cible pendant la charge
        for (TimeStop.Frozen f : TimeStop.frozenProjectiles(level, caster.position(), GATHER_RANGE)) {
            if (caster.tickCount % 3 == 0) {
                level.sendParticles(ModParticles.TIME_STREAK.get(), f.entity.getX(), f.entity.getY(), f.entity.getZ(), 1, 0.1, 0.1, 0.1, 0.02);
            }
        }
    }
}
