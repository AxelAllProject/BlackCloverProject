package com.blackclover.mod.magic.named;

import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.NamedMageEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.Spell.NpcRole;
import com.blackclover.mod.magic.Spell.NpcUse;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Magie du cristal de Mars, et la flamme qui lui vient d'une autre : une ligne de pics, une lame geante, une armure qui
 * cede sous les coups, et un soin qu'un seul coup suffit a interrompre.
 */
public final class CrystalSpells {
    public static final String SPIKES = "crystal_spikes", HARPE = "crystal_harpe", ARMOR = "crystal_armor", FLAME = "phoenix_flame";
    public static final int ARMOR_TICKS = 160;
    /** Part des PV maximum rendue par la flamme. */
    public static final float HEALING = .20f;

    private CrystalSpells() {}

    static List<Spell> all() {
        return List.of(
                new NamedSpell(SPIKES, 24, 110, new NpcUse(NpcRole.RANGED, 2.5, 9.5), 18, (caster, target) ->
                        NamedFieldEntity.toward(caster, target, NamedFieldEntity.Kind.CRYSTAL_SPIKES, NamedMagic.damage(caster, 1.3))),
                new NamedSpell(HARPE, 30, 170, new NpcUse(NpcRole.AREA, 0, 4.8), 26, (caster, target) ->
                        NamedFieldEntity.toward(caster, target, NamedFieldEntity.Kind.CRYSTAL_HARPE, NamedMagic.damage(caster, 1.9))),
                new NamedSpell(ARMOR, 30, 460, new NpcUse(NpcRole.BUFF, 0, 10), 10, (caster, target) -> armor(caster)),
                new NamedSpell(FLAME, 40, 700, new NpcUse(NpcRole.HEAL, 0, 16), NamedFieldEntity.Kind.PHOENIX_FLAME.delay() + 2, (caster, target) ->
                        NamedFieldEntity.around(caster, NamedFieldEntity.Kind.PHOENIX_FLAME, 0)));
    }

    private static boolean armor(RpgNpcEntity caster) {
        if (!(caster instanceof NamedMageEntity mage) || !mage.raiseWard(NamedMageEntity.Ward.CRYSTAL, ARMOR_TICKS)) return false;
        mage.level().playSound(null, mage.blockPosition(), SoundEvents.AMETHYST_CLUSTER_PLACE, SoundSource.HOSTILE, 1.4f, .6f);
        return true;
    }

    /** La flamme est allee au bout : il recupere une part de ses points de vie. */
    public static void heal(RpgNpcEntity caster) {
        caster.heal(caster.getMaxHealth() * HEALING);
        if (caster.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.FLAME, caster.getX(), caster.getY() + 1, caster.getZ(), 30, .4, .7, .4, .06);
            level.playSound(null, caster.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 1, 1.2f);
        }
    }
}
