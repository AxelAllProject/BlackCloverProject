package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.entity.JuliusBossEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeState;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Inversion temporelle [LORE, sans nom] — ch. 143, ep. 92 : Julius remonte le temps de sa plaie au torse.
 * Rembobine les blessures de Julius (ou d'un allie vise) : la vie revient a son niveau d'avant le coup
 * (meilleure valeur des 5 dernieres secondes), les effets nefastes et le feu disparaissent.
 * Coute du Temps stocke.
 */
public class TimeReversalSpell extends Spell {
    public TimeReversalSpell(Builder b) { super(b); }

    @Override
    public NpcUse npcUse() { return new NpcUse(NpcRole.HEAL, 0, 48); }

    @Override
    public int npcCooldownTicks() { return 900; }

    @Override
    public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
        if (caster.getHealth() >= caster.getMaxHealth() * .5f) return false;
        if (caster instanceof JuliusBossEntity julius && !julius.spendTime(18)) return false;
        caster.heal(caster.getMaxHealth() * .25f);
        ServerLevel level = (ServerLevel) caster.level();
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.REVERSAL_DIAL, caster.getX(), caster.getY(), caster.getZ(),
                1.8f, 40).attachTo(caster, 1.1f);
        SpellUtil.sound(level, caster.position(), SoundEvents.BEACON_ACTIVATE, 1f, 1.6f);
        return true;
    }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        Entity aimed = SpellUtil.raycastEntity(caster, 12, e -> e instanceof Player || ChronoStasisSpell.isOwnPet(e, caster));
        LivingEntity target = aimed instanceof LivingEntity l ? l : caster;

        float before = target.getHealth();
        float restored;
        if (target instanceof ServerPlayer sp) {
            restored = TimeState.of(sp.getUUID()).bestRecentHealth();
        } else {
            restored = before + target.getMaxHealth() * 0.35f;
        }
        // Au minimum 25 % de la vie max, plus un bonus de niveau
        restored = Math.max(restored, before + target.getMaxHealth() * (0.25f + 0.004f * ctx.level()));
        target.setHealth(Math.min(target.getMaxHealth(), restored));
        boolean wasOnFire = target.isOnFire();
        target.clearFire();
        List<MobEffectInstance> bad = new ArrayList<>();
        for (MobEffectInstance e : target.getActiveEffects()) if (e.getEffect().getCategory() == MobEffectCategory.HARMFUL) bad.add(e);
        for (MobEffectInstance e : bad) target.removeEffect(e.getEffect());
        if (target.getHealth() - before >= 1 || wasOnFire || !bad.isEmpty()) {
            com.blackclover.mod.rpg.RpgProgression.effectiveMagic(caster);
        }

        com.blackclover.mod.BlackClover.LOGGER.info("[Diag] Inversion temporelle : {} vie {} -> {}",
                target.getName().getString(), String.format("%.1f", before), String.format("%.1f", target.getHealth()));

        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.REVERSAL_DIAL, target.getX(), target.getY(), target.getZ(),
                target.getBbHeight() * 0.7f + 0.4f, 40).attachTo(target, target.getBbHeight() / 2f);
        level.sendParticles(ModParticles.TIME_SPARK.get(), target.getX(), target.getY(0.5), target.getZ(), 40,
                target.getBbWidth(), target.getBbHeight() * 0.5, target.getBbWidth(), 0);
        SpellUtil.sound(level, target.position(), SoundEvents.BEACON_ACTIVATE, 0.7f, 1.8f);
        SpellUtil.sound(level, target.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.5f);
        return true;
    }
}
