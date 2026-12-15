package com.blackclover.mod.magic.named;

import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.NamedMageEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.Spell.NpcRole;
import com.blackclover.mod.magic.Spell.NpcUse;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Magie de la gelee de Sally (docs/gameplay/ATTAQUE_CAPITALE.md) : elle colle plus qu'elle ne blesse. Une salamandre
 * gluante qui rampe vers sa cible, une flaque qui prend les pieds, et une coque de gelee qui amortit les coups.
 */
public final class GelSpells {
    public static final String SALAMANDER = "sticky_salamander", POOL = "gel_pool", SHELL = "gel_shell";
    /** Durees, en ticks : englue par la salamandre, pris dans la flaque, coque. */
    public static final int STICK_TICKS = 36, ROOT_TICKS = 28, SHELL_TICKS = 100;

    private GelSpells() {}

    static List<Spell> all() {
        return List.of(
                new NamedSpell(SALAMANDER, 20, 90, new NpcUse(NpcRole.RANGED, 2, 15), 14, (caster, target) ->
                        NamedBoltEntity.launch(caster, target, NamedBoltEntity.Kind.GEL, NamedMagic.damage(caster, 1.0))),
                new NamedSpell(POOL, 26, 230, new NpcUse(NpcRole.CONTROL, 0, 12), 16, (caster, target) ->
                        NamedFieldEntity.under(caster, target, NamedFieldEntity.Kind.GEL_POOL, NamedMagic.damage(caster, .8))),
                new NamedSpell(SHELL, 22, 300, new NpcUse(NpcRole.COUNTER, 0, 6), 8, (caster, target) ->
                        caster instanceof NamedMageEntity mage && mage.raiseWard(NamedMageEntity.Ward.GEL, SHELL_TICKS)
                                && NamedFieldEntity.around(caster, NamedFieldEntity.Kind.GEL_SHELL, 0)));
    }

    /** La gelee colle : on avance a peine. */
    public static void stick(RpgNpcEntity caster, LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, RpgStats.controlTicks(caster, target, STICK_TICKS), 3, false, false));
    }

    /** Pris dans la flaque au moment ou elle prend. */
    public static void trap(RpgNpcEntity caster, LivingEntity target) {
        target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
        target.hurtMarked = true;
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, RpgStats.controlTicks(caster, target, ROOT_TICKS), 9, false, false));
    }

    /** La flaque reste gluante ensuite : qui la traverse ralentit. */
    public static void wade(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, 1, false, false));
    }
}
