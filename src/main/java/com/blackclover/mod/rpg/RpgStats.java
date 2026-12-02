package com.blackclover.mod.rpg;

import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.entity.RpgNpcEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

public final class RpgStats {
    private static final ThreadLocal<LivingEntity> SPELL_EXPLOSION = new ThreadLocal<>();
    private static final UUID HEALTH_ID = UUID.fromString("a76f6a2e-f698-451c-afe5-54ceeef3d256");
    private static final UUID SPEED_ID = UUID.fromString("7af3ce95-8bc9-4d63-b5d5-e2dfb02722ed");

    private RpgStats() {}

    static LivingEntity explosionCaster() { return SPELL_EXPLOSION.get(); }

    /** Keeps vanilla explosion armor and knockback semantics while classifying spell damage. */
    public static void spellExplosion(LivingEntity caster, Runnable explode) {
        LivingEntity previous = SPELL_EXPLOSION.get();
        SPELL_EXPLOSION.set(caster);
        try {
            explode.run();
        } finally {
            if (previous == null) SPELL_EXPLOSION.remove();
            else SPELL_EXPLOSION.set(previous);
        }
    }

    public static double bonus(LivingEntity entity, RpgStat stat) {
        if (entity instanceof RpgNpcEntity npc) return npc.definition().bonus(stat);
        return entity instanceof Player player ? ManaCapability.get(player)
                .map(data -> data.rpg().bonus(stat)).orElse(0.0) : 0.0;
    }

    /** Points individuels et raciaux, convertis en points investis ; le bonus de grade en est exclu. */
    public static double personalPoints(LivingEntity entity, RpgStat stat) {
        double perPoint = RpgConfig.perPoint(stat);
        if (perPoint <= 0) return 0;
        if (entity instanceof RpgNpcEntity npc) return npc.definition().personalBonus(stat) / perPoint;
        return entity instanceof Player player ? ManaCapability.get(player)
                .map(data -> data.rpg().personalBonus(stat)).orElse(0.0) / perPoint : 0;
    }

    public static void applyAttributes(LivingEntity entity) {
        boolean healthChanged = update(entity.getAttribute(Attributes.MAX_HEALTH), HEALTH_ID,
                bonus(entity, RpgStat.VITALITY), AttributeModifier.Operation.ADDITION);
        update(entity.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID,
                bonus(entity, RpgStat.AGILITY), AttributeModifier.Operation.MULTIPLY_BASE);
        if (healthChanged && entity.getHealth() > entity.getMaxHealth()) entity.setHealth(entity.getMaxHealth());
    }

    private static boolean update(AttributeInstance attribute, UUID id, double value, AttributeModifier.Operation operation) {
        if (attribute == null) return false;
        AttributeModifier existing = attribute.getModifier(id);
        if (existing == null && value == 0 || existing != null && existing.getAmount() == value) return false;
        if (existing != null) attribute.removeModifier(existing);
        if (value != 0) attribute.addPermanentModifier(new AttributeModifier(id, "Black Clover RPG " + attribute.getAttribute().getDescriptionId(), value, operation));
        return true;
    }
}
