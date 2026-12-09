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
    private static final UUID RANK_SPEED_ID = UUID.fromString("c41e7b52-9a3d-4f60-8e27-5b1d0c6a9e84");
    private static final UUID NPC_HEALTH_ID = UUID.fromString("3f0c2a7e-5d1b-4e8a-9c61-2b7d4e9a0f13");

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

    /** Grade d'un joueur ou d'un PNJ ; Civil pour toute autre entite. */
    public static RpgRank rank(LivingEntity entity) {
        if (entity instanceof RpgNpcEntity npc) return npc.definition().rank();
        return entity instanceof Player player
                ? ManaCapability.get(player).map(data -> data.rpg().rank()).orElse(RpgRank.CIVIL) : RpgRank.CIVIL;
    }

    /**
     * Duree d'un controle (gel du temps, immobilisation) selon l'ecart de rang, la meme regle pour tous : une cible
     * plus forte que le lanceur s'en libere d'autant plus vite (duree / (1 + ecart de puissance)). Contre plus
     * faible ou egal, rien ne change.
     */
    public static int controlTicks(LivingEntity caster, net.minecraft.world.entity.Entity target, int ticks) {
        if (!(target instanceof LivingEntity living)) return ticks;
        double gap = rank(living).power() - rank(caster).power();
        return gap <= 0 ? ticks : (int) Math.max(1, Math.round(ticks / (1 + gap)));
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

    /**
     * PNJ relu d'une sauvegarde ecrite sans le multiplicateur de PV (Julius avant le 7 decembre 2026) : applique les
     * attributs en gardant sa proportion de PV, pour qu'un Julius plein a 300 PV ne se reveille pas a moitie de 616.
     */
    public static void applyAttributesOnLoad(LivingEntity entity) {
        var maxHealth = entity.getAttribute(Attributes.MAX_HEALTH);
        if (!(entity instanceof RpgNpcEntity) || maxHealth == null || maxHealth.getModifier(NPC_HEALTH_ID) != null) return;
        float before = entity.getMaxHealth();
        if (before <= 0 || entity.getHealth() <= 0) return;
        float ratio = entity.getHealth() / before;
        applyAttributes(entity);
        entity.setHealth(Math.min(entity.getMaxHealth(), ratio * entity.getMaxHealth()));
    }

    public static void applyAttributes(LivingEntity entity) {
        boolean healthChanged = update(entity.getAttribute(Attributes.MAX_HEALTH), HEALTH_ID,
                bonus(entity, RpgStat.VITALITY), AttributeModifier.Operation.ADDITION);
        // Tous les PNJ, Julius compris : il gardait ses 300 PV de boss et finissait avec la moitie des PV de Patry.
        // Lucifero garde ses points de boss, regles a part.
        if (entity instanceof RpgNpcEntity && !(entity instanceof com.blackclover.mod.entity.LuciferoEntity)) {
            healthChanged |= update(entity.getAttribute(Attributes.MAX_HEALTH), NPC_HEALTH_ID,
                    RpgConfig.NPC_HEALTH_MULTIPLIER.get() - 1, AttributeModifier.Operation.MULTIPLY_TOTAL);
        }
        update(entity.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID,
                bonus(entity, RpgStat.AGILITY), AttributeModifier.Operation.MULTIPLY_BASE);
        // Les personnages de Black Clover sont rapides : la vitesse grandit avec le grade (GUIDE_04, section 6).
        update(entity.getAttribute(Attributes.MOVEMENT_SPEED), RANK_SPEED_ID,
                rank(entity).power() * com.blackclover.mod.config.BCConfig.RANK_MOVE_SPEED.get(),
                AttributeModifier.Operation.MULTIPLY_BASE);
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
