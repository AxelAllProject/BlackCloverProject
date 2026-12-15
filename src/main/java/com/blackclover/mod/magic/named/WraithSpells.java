package com.blackclover.mod.magic.named;

import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.entity.UndeadEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.Spell.NpcRole;
import com.blackclover.mod.magic.Spell.NpcUse;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Magie des spectres de Rades Spirito (docs/gameplay/ATTAQUE_CAPITALE.md) : il anime les morts. Un spectre lent qui
 * suit sa cible, des mains de cadavres qui sortent du sol, et ses morts numerotes, deux au plus a la fois.
 */
public final class WraithSpells {
    public static final String SPECTRE = "wraith_spectre", HANDS = "dead_hands", RAISE = "raise_the_dead";
    /** Immobilisation des mains, en ticks, avant l'ecart de rang ; ralentissement laisse par un spectre. */
    public static final int ROOT_TICKS = 26, CHILL_TICKS = 30;
    /** Morts numerotes debout en meme temps pour un meme Rades. */
    public static final int RAISED = 2;

    private WraithSpells() {}

    static List<Spell> all() {
        return List.of(
                new NamedSpell(SPECTRE, 18, 80, new NpcUse(NpcRole.RANGED, 2, 16), 16, (caster, target) ->
                        NamedBoltEntity.launch(caster, target, NamedBoltEntity.Kind.WRAITH, NamedMagic.damage(caster, 1.15))),
                new NamedSpell(HANDS, 26, 220, new NpcUse(NpcRole.CONTROL, 0, 13), 18, (caster, target) ->
                        NamedFieldEntity.under(caster, target, NamedFieldEntity.Kind.DEAD_HANDS, NamedMagic.damage(caster, .9))),
                // Role de soin : l'IA le lance des qu'il a moins de deux morts debout, en bonne sante comme blesse.
                new NamedSpell(RAISE, 30, 360, new NpcUse(NpcRole.HEAL, 0, 24), 24,
                        (caster, target) -> UndeadEntity.raise(caster, target) != null,
                        caster -> UndeadEntity.raised(caster).size() < RAISED));
    }

    /** Un spectre traverse la cible : le froid des morts la ralentit. */
    public static void chill(RpgNpcEntity caster, LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, RpgStats.controlTicks(caster, target, CHILL_TICKS), 1, false, false));
    }

    /** Les mains agrippent les chevilles : plus un pas, mais les poings et la magie restent. */
    public static void grip(RpgNpcEntity caster, LivingEntity target) {
        target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
        target.hurtMarked = true;
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, RpgStats.controlTicks(caster, target, ROOT_TICKS), 9, false, false));
    }
}
