package com.blackclover.mod.magic.named;

import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.NamedMageEntity;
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
 * Le sort que garde chacun des morts numerotes de Rades (docs/lore/LORE_histoire_arcs.md, section 3.2) : Carl (n° 1)
 * dresse un bouclier sur son maitre, Alfred (n° 2) lance la foudre, Jimmy (n° 4) tire une balle maudite. La magie de
 * David (n° 3) n'est donnee par aucune source lue : il se bat sans sort.
 */
public final class CorpseSpells {
    public static final String BARRIER = "corpse_barrier", SPARK = "corpse_spark", BULLET = "cursed_bullet";
    /** Duree du bouclier, de la marque maudite et de l'affaiblissement, en ticks. */
    public static final int BARRIER_TICKS = 80, MARK_TICKS = 80, CURSE_TICKS = 40;
    /** Distance a laquelle Carl couvre son maitre. */
    public static final double GUARD_REACH = 12;

    private CorpseSpells() {}

    static List<Spell> all() {
        return List.of(
                // Role de soin : Carl le dresse des que son maitre se bat sans protection.
                new NamedSpell(BARRIER, 14, 260, new NpcUse(NpcRole.HEAL, 0, 24), 10, (caster, target) -> shield(caster),
                        caster -> protege(caster) != null),
                new NamedSpell(SPARK, 12, 70, new NpcUse(NpcRole.RANGED, 2, 14), 10, (caster, target) ->
                        NamedBoltEntity.launch(caster, target, NamedBoltEntity.Kind.SPARK, NamedMagic.damage(caster, .9))),
                new NamedSpell(BULLET, 12, 80, new NpcUse(NpcRole.RANGED, 2, 16), 12, (caster, target) ->
                        NamedBoltEntity.launch(caster, target, NamedBoltEntity.Kind.CURSE_BULLET, NamedMagic.damage(caster, .85))));
    }

    /** Sort garde par le mort de ce numero, ou null. */
    public static String spellOf(int number) {
        return switch (number) {
            case 1 -> BARRIER;
            case 2 -> SPARK;
            case 4 -> BULLET;
            default -> null;
        };
    }

    /** Maitre a couvrir : vivant, proche, en combat et sans protection. */
    private static NamedMageEntity protege(RpgNpcEntity caster) {
        if (!(caster instanceof UndeadEntity corpse) || !(corpse.summoner() instanceof NamedMageEntity master)) return null;
        return master.isAlive() && master.getTarget() != null && master.ward() == NamedMageEntity.Ward.NONE
                && master.distanceTo(caster) <= GUARD_REACH ? master : null;
    }

    private static boolean shield(RpgNpcEntity caster) {
        NamedMageEntity master = protege(caster);
        return master != null && master.raiseWard(NamedMageEntity.Ward.BARRIER, BARRIER_TICKS)
                && NamedFieldEntity.around(master, NamedFieldEntity.Kind.CORPSE_BARRIER, 0);
    }

    /** La balle maudite marque sa cible (on la voit a travers les murs) et l'affaiblit. */
    public static void curse(RpgNpcEntity caster, LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, MARK_TICKS, 0, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, RpgStats.controlTicks(caster, target, CURSE_TICKS), 0, false, false));
    }

    /** La foudre d'Alfred fige un instant, comme celle des mages sans nom. */
    public static void shock(RpgNpcEntity caster, LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, RpgStats.controlTicks(caster, target, 8), 4, false, false));
    }
}
