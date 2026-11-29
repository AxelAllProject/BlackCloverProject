package com.blackclover.mod.magic.demo.spells;

import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/** Exemple instantané de positionnement et d'effets. */
public final class DemoPulseSpell extends Spell {
    public DemoPulseSpell() {
        super(builder("demo_pulse").mana(8).cooldown(30));
    }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext context) {
        var center = caster.position().add(0, 0.12, 0);
        SpellUtil.ring(caster.serverLevel(), ParticleTypes.END_ROD, center, 2.25, 24, 0.02);
        SpellUtil.sound(caster.serverLevel(), center, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.2f);
        return true;
    }
}
