package com.blackclover.mod.magic.demo.spells;

import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Exemple chargé avec visée serveur, dégâts et effet à l'impact. */
public final class DemoFocusedStrikeSpell extends Spell {
    public DemoFocusedStrikeSpell() {
        super(builder("demo_focused_strike").mana(18).cooldown(45).charge(20));
    }

    @Override
    public void chargeTick(ServerPlayer caster, SpellContext context) {
        if (caster.tickCount % 3 != 0) return;
        var mote = caster.getEyePosition().add(caster.getLookAngle().scale(0.8)).add(0, -0.25, 0);
        caster.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, mote.x, mote.y, mote.z,
                3, 0.05, 0.05, 0.05, 0.02 + 0.03 * context.charge());
    }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext context) {
        Entity hit = SpellUtil.raycastEntity(caster, 14, entity -> entity instanceof LivingEntity living
                && living.isAlive() && !caster.isAlliedTo(living)
                && (!(living instanceof Player player) || caster.canHarmPlayer(player)));
        if (!(hit instanceof LivingEntity target) || !SpellUtil.hurt(target, caster, scaledDamage(context), id())) {
            return false;
        }
        var point = target.getBoundingBox().getCenter();
        caster.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z,
                18, 0.22, 0.25, 0.22, 0.12);
        SpellUtil.sound(caster.serverLevel(), point, SoundEvents.TRIDENT_HIT, 0.9f, 1.3f);
        return true;
    }
}
