package com.blackclover.mod.magic.time;

import com.blackclover.mod.registry.ModParticles;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/**
 * Vieillissement accelere. Les degats sont infliges par AcceleratedAgingSpell (pour etre attribues au lanceur) ;
 * l'effet sert d'indicateur visuel et pose une poussiere grise sur la cible.
 */
public class AgingEffect extends MobEffect {
    public AgingEffect(MobEffectCategory category, int color) {
        super(category, color);
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level() instanceof ServerLevel level) {
            level.sendParticles(ModParticles.AGE_DUST.get(), entity.getX(), entity.getY(0.6), entity.getZ(),
                    2 + amplifier, entity.getBbWidth() * 0.4, entity.getBbHeight() * 0.3, entity.getBbWidth() * 0.4, 0.01);
        }
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return duration % 4 == 0;
    }
}
