package com.blackclover.mod.magic.named;

import com.blackclover.mod.registry.ModEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/** Mana scelle : aucun sort ne part tant que l'effet dure. Les poings, l'epee, l'esquive et la Zone de mana restent. */
public final class ManaSealEffect extends MobEffect {
    public ManaSealEffect() { super(MobEffectCategory.HARMFUL, 0x8FA3B8); }

    public static boolean sealed(LivingEntity entity) { return entity.hasEffect(ModEffects.MANA_SEAL.get()); }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, entity.getX(), entity.getY(.55), entity.getZ(), 2,
                    entity.getBbWidth() * .4, .25, entity.getBbWidth() * .4, .02);
        }
    }

    @Override public boolean isDurationEffectTick(int duration, int amplifier) { return duration % 6 == 0; }
}
