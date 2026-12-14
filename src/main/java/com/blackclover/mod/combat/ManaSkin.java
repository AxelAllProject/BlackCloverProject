package com.blackclover.mod.combat;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.ManaFxPacket;
import com.blackclover.mod.rpg.StoryUnlock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * Peau de mana, passive : une part des degats recus, mesuree apres l'armure et la resistance, est payee en mana. Quand
 * la reserve ne peut plus payer, la peau tombe et ne revient qu'une fois le mana remonte a
 * {@code [manaSkin] recoverPercent}. Appelee par {@code RpgEvents.onDamage}, la derniere etape des degats.
 */
public final class ManaSkin {
    private static final String BROKEN = "BlackCloverManaSkinBroken";

    private ManaSkin() {}

    /** Degats restants pour la vie apres la part payee en mana. */
    public static float absorb(LivingEntity target, DamageSource source, float amount) {
        if (amount <= 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || !ManaArts.masters(target, StoryUnlock.MANA_SKIN) || broken(target)) return amount;
        float share = (float) (amount * BCConfig.MANA_SKIN_ABSORPTION.get());
        if (share <= 0) return amount;
        float price = (float) (share * BCConfig.MANA_SKIN_COST.get());
        float paid = ManaArts.spend(target, price);
        float absorbed = price <= 0 ? share : share * (paid / price);
        boolean dry = paid < price;
        if (dry) {
            setBroken(target, true);
            target.level().playSound(null, target.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK,
                    target.getSoundSource(), .9f, .7f);
        }
        if (absorbed > 0 || dry) BCNetwork.sendNear(target, ManaFxPacket.skin(target, ManaArts.color(target), dry));
        return amount - absorbed;
    }

    /** La peau est tombee a sec et attend que le mana remonte. */
    public static boolean broken(LivingEntity entity) {
        boolean broken = entity instanceof ServerPlayer player
                ? ManaCapability.get(player).map(ManaData::skinBroken).orElse(false)
                : entity instanceof RpgNpcEntity && entity.getPersistentData().getBoolean(BROKEN);
        if (broken && ManaArts.mana(entity) >= ManaArts.maxMana(entity) * BCConfig.MANA_SKIN_RECOVER.get() / 100) {
            setBroken(entity, false);
            return false;
        }
        return broken;
    }

    private static void setBroken(LivingEntity entity, boolean broken) {
        if (entity instanceof ServerPlayer player) {
            ManaCapability.get(player).ifPresent(data -> data.setSkinBroken(broken));
        } else if (broken) {
            entity.getPersistentData().putBoolean(BROKEN, true);
        } else {
            entity.getPersistentData().remove(BROKEN);
        }
    }
}
