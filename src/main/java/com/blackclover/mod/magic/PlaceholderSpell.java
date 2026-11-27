package com.blackclover.mod.magic;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Sort temporaire du lot 1 (squelette) : il consomme le mana et lance le temps de recharge
 * pour tester toute la chaine, mais son vrai effet arrive au lot suivant.
 */
public class PlaceholderSpell extends Spell {
    public PlaceholderSpell(Builder b) { super(b); }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        double radius = 1.2 + ctx.charge() * 1.5;
        for (int i = 0; i < 36; i++) {
            double a = Math.PI * 2 * i / 36;
            level.sendParticles(ParticleTypes.END_ROD,
                    caster.getX() + Math.cos(a) * radius, caster.getY() + 0.1, caster.getZ() + Math.sin(a) * radius,
                    1, 0, 0.02, 0, 0);
        }
        level.playSound(null, caster.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 0.6f);
        caster.displayClientMessage(Component.translatable("message.blackclover.placeholder", displayName(),
                Math.round(ctx.charge() * 100), String.format("%.1f", scaledDamage(ctx))).withStyle(ChatFormatting.GOLD), true);
        return true;
    }

    @Override
    public void chargeTick(ServerPlayer caster, SpellContext ctx) {
        if (caster.tickCount % 3 == 0) {
            caster.serverLevel().sendParticles(ParticleTypes.ENCHANT,
                    caster.getX(), caster.getY() + 1.2, caster.getZ(), 4, 0.6, 0.6, 0.6, 0.5);
        }
    }
}
