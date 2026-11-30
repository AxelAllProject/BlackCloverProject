package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.config.BCConfig.Attack;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeOffense;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class OffensiveTimeSpell extends Spell {
    private final Attack attack;

    public OffensiveTimeSpell(Builder builder, Attack attack) {
        super(builder);
        this.attack = attack;
    }

    @Override
    public float baseDamage() { return TimeOffense.baseDamage(attack); }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext context) {
        SpellContext impact = attack == Attack.BLAST
                ? new SpellContext(context.data(), 0, context.level())
                : context;
        return TimeOffense.cast(caster, attack, scaledDamage(impact));
    }

    @Override
    public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
        return TimeOffense.castNpc(caster, target, attack);
    }

    @Override
    public NpcUse npcUse() {
        return switch (attack) {
            case BLAST -> new NpcUse(NpcRole.RANGED, 3.0, 34);
            case BARRAGE -> new NpcUse(NpcRole.RANGED, 5.0, 30);
            case BURST -> new NpcUse(NpcRole.AREA, 0, BCConfig.impact(attack).radius().get());
            case CATACLYSM -> new NpcUse(NpcRole.AREA, 7, 22);
        };
    }

    @Override
    public void startCharge(ServerPlayer caster) {
        float radius = switch (attack) {
            case BLAST -> 0.31f;
            case BARRAGE -> 0.28f;
            case CATACLYSM -> 0.39f;
            case BURST -> 0f;
        };
        if (radius == 0f) return;
        TimeEffectEntity.holdOrb(caster, InteractionHand.MAIN_HAND, radius, maxChargeTicks());
        if (attack == Attack.BARRAGE) TimeEffectEntity.holdOrb(caster, InteractionHand.OFF_HAND, radius, maxChargeTicks());
        SpellUtil.sound(caster.serverLevel(), caster.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 0.85f, 1.25f);
    }

    @Override
    public void chargeTick(ServerPlayer caster, SpellContext context) {
        if (caster.tickCount % 8 != 0) return;
        if (attack == Attack.CATACLYSM) {
            Vec3 point = caster.position().add(0, 0.12, 0);
            TimeEffectEntity.spawn(caster.serverLevel(), TimeEffectEntity.Kind.CHRONO_CHARGE,
                    point.x, point.y, point.z, 2 + 6 * context.charge(), 10);
            if (caster.tickCount % 24 == 0) {
                SpellUtil.sound(caster.serverLevel(), point, SoundEvents.BEACON_POWER_SELECT, 1.4f, 0.6f + context.charge() * 0.4f);
            }
        }
    }
}
