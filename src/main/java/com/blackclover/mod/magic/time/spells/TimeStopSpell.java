package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeOffense;
import com.blackclover.mod.magic.time.TimeStop;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class TimeStopSpell extends Spell {
    public TimeStopSpell(Builder builder) { super(builder); }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext context) {
        ServerLevel level = caster.serverLevel();
        Vec3 center = caster.position();
        float radius = 10 + 0.12f * context.level();
        int duration = 50 + context.level();
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.STOP_DIAL, center.x, center.y + 0.05,
                center.z, radius, duration);
        for (Entity entity : level.getEntities(caster, new AABB(center, center).inflate(radius), Entity::isAlive)) {
            if (entity.position().distanceToSqr(center) > radius * radius) continue;
            if (entity instanceof LivingEntity living && (entity instanceof Enemy || entity instanceof RpgNpcEntity npc && npc.mayFight(caster))
                    && TimeOffense.canHit(caster, living)) {
                TimeStop.freeze(living, duration, caster);
            } else if (entity instanceof Projectile projectile
                    && !(projectile.getOwner() instanceof LivingEntity owner && !TimeOffense.isHostileTo(caster, owner))
                    && projectile.getDeltaMovement().lengthSqr() > 0.001) {
                TimeStop.freeze(projectile, duration, caster);
            }
        }
        TimeOffense.freezeShots(caster, radius, duration);
        SpellUtil.sound(level, center, SoundEvents.BELL_RESONATE, 2f, 0.58f);
        SpellUtil.sound(level, center, SoundEvents.BEACON_DEACTIVATE, 1.1f, 1.4f);
        SpellUtil.screenFx(level, center, radius * 1.5, 0.65f, 8, 0.17f, 3);
        return true;
    }
}
