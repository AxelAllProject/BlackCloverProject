package com.blackclover.mod.magic.named;

import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.Spell.NpcRole;
import com.blackclover.mod.magic.Spell.NpcUse;
import com.blackclover.mod.registry.ModEffects;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Magie des chaines de Revchi. La chaine lancee ramene la cible a lui, le balayage punit qui reste au contact, et les
 * chaines du sol immobilisent puis scellent la magie un instant. Chacune se voit venir et s'evite d'un pas ou d'un saut.
 */
public final class ChainSpells {
    public static final String GRAB = "chain_grab", SWEEP = "chain_sweep", SNARE = "chain_snare";
    /** Immobilisation et magie scellee par les chaines du sol, en ticks, avant l'ecart de rang. */
    public static final int ROOT_TICKS = 24, SEAL_TICKS = 50;

    private ChainSpells() {}

    static List<Spell> all() {
        return List.of(
                new NamedSpell(GRAB, 14, 110, new NpcUse(NpcRole.RANGED, 4, 12), NamedBoltEntity.Kind.CHAIN.windup() + 8,
                        (caster, target) -> NamedBoltEntity.launch(caster, target, NamedBoltEntity.Kind.CHAIN, NamedMagic.damage(caster, .8))),
                new NamedSpell(SWEEP, 12, 120, new NpcUse(NpcRole.AREA, 0, 3.8), NamedFieldEntity.Kind.CHAIN_SWEEP.delay() + 8,
                        (caster, target) -> NamedFieldEntity.around(caster, NamedFieldEntity.Kind.CHAIN_SWEEP, NamedMagic.damage(caster, 1.25))),
                new NamedSpell(SNARE, 22, 220, new NpcUse(NpcRole.CONTROL, 2, 11), 14,
                        (caster, target) -> NamedFieldEntity.under(caster, target, NamedFieldEntity.Kind.CHAIN_SNARE, NamedMagic.damage(caster, .6))));
    }

    /** Le crochet mord : la cible est arrachee du sol vers le lanceur, et s'arrete juste devant lui. */
    public static void grab(RpgNpcEntity caster, LivingEntity target) {
        Vec3 way = caster.position().subtract(target.position()).multiply(1, 0, 1);
        double pull = Math.max(0, way.length() - 2) * .165 * (1 - target.getAttributeValue(
                net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE));
        if (pull <= 0) return;
        Vec3 push = way.normalize().scale(Math.min(1.7, pull));
        target.setDeltaMovement(push.x, .3, push.z);
        target.hurtMarked = true;
        target.level().playSound(null, target.blockPosition(), SoundEvents.CHAIN_BREAK, SoundSource.HOSTILE, 1, .7f);
    }

    /** Les chaines du sol se referment : la cible ne peut ni partir ni lancer un sort, mais elle peut encore frapper. */
    public static void snare(RpgNpcEntity caster, LivingEntity target) {
        target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
        target.hurtMarked = true;
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, RpgStats.controlTicks(caster, target, ROOT_TICKS), 9, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.MANA_SEAL.get(), RpgStats.controlTicks(caster, target, SEAL_TICKS)), caster);
        if (target.level() instanceof ServerLevel level) {
            level.playSound(null, target.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.HOSTILE, 1.3f, .6f);
        }
    }

    /** Le balayage rase le sol : il fauche vers l'exterieur. */
    public static void sweep(RpgNpcEntity caster, LivingEntity target) {
        Vec3 out = target.position().subtract(caster.position()).multiply(1, 0, 1);
        out = out.lengthSqr() < 1e-4 ? caster.getLookAngle() : out.normalize();
        target.push(out.x * .45, .22, out.z * .45);
        target.hurtMarked = true;
    }
}
