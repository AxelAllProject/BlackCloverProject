package com.blackclover.mod.magic.named;

import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.NamedBoltEntity;
import com.blackclover.mod.entity.NamedFieldEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.Spell.NpcRole;
import com.blackclover.mod.magic.Spell.NpcUse;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Magie de la cendre de Catherine (docs/gameplay/ATTAQUE_CAPITALE.md), sorciere qui vole la magie des autres pour
 * garder sa jeunesse. Une cendre maudite qui affaiblit et ronge le mana, une pluie de cendres qui aveugle, et le vol de
 * jeunesse : elle s'abreuve de sa cible, mais un seul coup l'interrompt.
 */
public final class AshSpells {
    public static final String CURSE = "cursed_ash", FALL = "ash_fall", DRAIN = "youth_drain";
    /** Affaiblissement de la cendre, aveuglement de la pluie, langueur apres un vol de jeunesse, en ticks. */
    public static final int CURSE_TICKS = 50, BLIND_TICKS = 30, DRAINED_TICKS = 60;
    /** Mana rongee par la cendre, et volee par le vol de jeunesse. */
    public static final int CURSE_MANA = 12, DRAIN_MANA = 25;
    /** Part de ses PV maximum que le vol lui rend ; portee du lien, en blocs. */
    public static final float HEALING = .15f, REACH = 7.5f;

    private AshSpells() {}

    static List<Spell> all() {
        return List.of(
                new NamedSpell(CURSE, 18, 80, new NpcUse(NpcRole.RANGED, 2, 16), 14, (caster, target) ->
                        NamedBoltEntity.launch(caster, target, NamedBoltEntity.Kind.ASH, NamedMagic.damage(caster, 1.1))),
                new NamedSpell(FALL, 28, 220, new NpcUse(NpcRole.AREA, 0, 14), 18, (caster, target) ->
                        NamedFieldEntity.under(caster, target, NamedFieldEntity.Kind.ASH_FALL, NamedMagic.damage(caster, 1.4))),
                // Role de soin : sous la moitie de ses PV, et seulement si sa proie est a portee du lien.
                new NamedSpell(DRAIN, 24, 320, new NpcUse(NpcRole.HEAL, 0, 7), NamedFieldEntity.Kind.YOUTH_DRAIN.delay() + 2, (caster, target) ->
                        caster.hasLineOfSight(target) && NamedFieldEntity.drain(caster, target)));
    }

    /** La cendre maudite affaiblit, et ronge le mana de qui en a. */
    public static void curse(RpgNpcEntity caster, LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, RpgStats.controlTicks(caster, target, CURSE_TICKS), 0, false, false));
        sap(target, CURSE_MANA);
    }

    /** La pluie de cendres entre dans les yeux. */
    public static void blind(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_TICKS, 0, false, false));
    }

    /** Le vol a abouti : elle rajeunit, sa proie s'alourdit et perd de sa magie. */
    public static void drain(RpgNpcEntity caster, LivingEntity target) {
        caster.heal(caster.getMaxHealth() * HEALING);
        int ticks = RpgStats.controlTicks(caster, target, DRAINED_TICKS);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 1, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 0, false, false));
        sap(target, DRAIN_MANA);
    }

    /** Mana retiree a un joueur ou a un PNJ. */
    private static void sap(LivingEntity target, int amount) {
        if (target instanceof ServerPlayer player) {
            ManaCapability.get(player).ifPresent(data -> data.setMana(data.mana() - amount));
        } else if (target instanceof RpgNpcEntity npc) npc.spendMana(amount);
    }
}
