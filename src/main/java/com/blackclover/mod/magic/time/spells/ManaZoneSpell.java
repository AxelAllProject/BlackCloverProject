package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeState;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/**
 * Mana Zone (マナゾーン) [LORE] — ch. 143, ep. 92.
 * Julius prend le controle du mana autour de lui pour augmenter la puissance et la portee de ses sorts.
 * C'est la base de Chrono Stasis Grigora : en vieillissant le flux de mana, il prevoit d'ou viennent
 * les attaques (先見, « prevision »).
 *
 * <p>En jeu : pendant la duree, ses sorts font {@link TimeState#MANA_ZONE_POWER} fois plus de degats,
 * visent {@link TimeState#MANA_ZONE_RANGE} fois plus loin et figent
 * {@link TimeState#MANA_ZONE_FREEZE} fois plus longtemps.</p>
 */
public class ManaZoneSpell extends Spell {
    public static final float RADIUS = 6f;

    public ManaZoneSpell(Builder b) { super(b); }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        int duration = 240 + 6 * ctx.level();
        TimeState.of(caster.getUUID()).manaZoneUntil = level.getGameTime() + duration;

        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.MANA_ZONE,
                caster.getX(), caster.getY() + 0.03, caster.getZ(), RADIUS, duration).attachTo(caster, 0.03f);
        SpellUtil.ring(level, ModParticles.TIME_SPARK.get(), caster.position().add(0, 0.1, 0), RADIUS, 64, 0);
        SpellUtil.ring(level, ModParticles.TIME_STREAK.get(), caster.position().add(0, 1.2, 0), RADIUS * 0.5, 32, 0);
        SpellUtil.sound(level, caster.position(), SoundEvents.BEACON_POWER_SELECT, 1.2f, 0.7f);
        SpellUtil.sound(level, caster.position(), SoundEvents.BELL_RESONATE, 0.8f, 0.9f);
        SpellUtil.screenFx(caster, 0.5f, 8, 0.15f, 0);
        caster.displayClientMessage(Component.translatable("message.blackclover.mana_zone", duration / 20)
                .withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    /** Entretien visuel : appele chaque tick par TimeMagic tant que la zone est ouverte. */
    public static void tickZone(ServerPlayer caster, TimeState state) {
        if (caster.level().getGameTime() >= state.manaZoneUntil) return;
        if (caster.tickCount % 10 != 0) return;
        SpellUtil.ring(caster.serverLevel(), ModParticles.TIME_SPARK.get(),
                caster.position().add(0, 0.1, 0), RADIUS, 20, 0);
    }
}
