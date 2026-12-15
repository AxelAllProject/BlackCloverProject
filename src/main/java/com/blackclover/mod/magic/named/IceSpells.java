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
 * Magie de la glace de Heath Grice. Son disciple lance un eclat a la fois ; lui suspend trois crocs qui partent l'un
 * apres l'autre, leve un rempart, et ensevelit toute une zone, longuement annoncee.
 */
public final class IceSpells {
    public static final String FANG = "ice_fang", SHIELD = "ice_shield", BURIAL = "ice_burial";
    public static final int FANGS = 3;
    /** Duree du rempart et de l'immobilisation dans la glace, en ticks. */
    public static final int SHIELD_TICKS = 70, ROOT_TICKS = 26;

    private IceSpells() {}

    static List<Spell> all() {
        return List.of(
                new NamedSpell(FANG, 20, 80, new NpcUse(NpcRole.RANGED, 3, 18), 24, (caster, target) -> {
                    for (int i = 0; i < FANGS; i++) {
                        NamedBoltEntity.launch(caster, target, NamedBoltEntity.Kind.ICE_FANG, NamedMagic.damage(caster, .75), i);
                    }
                    return true;
                }),
                new NamedSpell(SHIELD, 18, 260, new NpcUse(NpcRole.COUNTER, 0, 6), 10, (caster, target) ->
                        caster instanceof NamedMageEntity mage && mage.raiseWard(NamedMageEntity.Ward.ICE, SHIELD_TICKS)
                                && NamedFieldEntity.around(caster, NamedFieldEntity.Kind.ICE_SHIELD, 0)),
                new NamedSpell(BURIAL, 34, 240, new NpcUse(NpcRole.CONTROL, 0, 14), 22,
                        (caster, target) -> NamedFieldEntity.under(caster, target, NamedFieldEntity.Kind.ICE_BURIAL, NamedMagic.damage(caster, 1.7))));
    }

    /** Un croc engourdit. */
    public static void chill(LivingEntity target) {
        target.setTicksFrozen(Math.max(target.getTicksFrozen(), 90));
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, false));
    }

    /** Pris dans la glace : il ne bouge plus, mais garde ses poings et sa magie. */
    public static void bury(RpgNpcEntity caster, LivingEntity target) {
        int ticks = RpgStats.controlTicks(caster, target, ROOT_TICKS);
        target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
        target.hurtMarked = true;
        target.setTicksFrozen(Math.max(target.getTicksFrozen(), 130));
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 9, false, false));
    }
}
