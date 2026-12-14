package com.blackclover.mod.magic.light;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.network.LightFxPacket.Shape;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cercle de lames plante par le protecteur d'Elysia : pendant cinq secondes, le lanceur et ses allies y encaissent
 * moins, et un ennemi qui s'y tient est entaille une fois par seconde. Un seul cercle par lanceur ; il ne retient pas
 * son lanceur, qui peut en sortir et lancer d'autres sorts.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class LightSanctuary {
    public static final double RADIUS = 5.5;
    public static final int DURATION = 100;
    /** Part des degats qui passe a l'interieur. */
    public static final float DAMAGE_TAKEN = .7f;
    static final int CUT_INTERVAL = 20;
    static final int BLADES = 16;
    private static final Map<UUID, Circle> OPEN = new HashMap<>();

    private record Circle(ServerLevel level, LivingEntity caster, Vec3 center, long until, float damage, Map<UUID, Long> cuts) {
        boolean holds(LivingEntity entity) {
            double dx = entity.getX() - center.x, dz = entity.getZ() - center.z;
            return entity.level() == level && dx * dx + dz * dz <= RADIUS * RADIUS && Math.abs(entity.getY() - center.y) < 4;
        }
    }

    private LightSanctuary() {}

    static void open(ServerLevel level, LivingEntity caster, float damage) {
        OPEN.put(caster.getUUID(), new Circle(level, caster, caster.position(), level.getGameTime() + DURATION, damage, new HashMap<>()));
    }

    /** Le cercle ouvert de ce lanceur tient-il encore ? */
    public static boolean open(LivingEntity caster) { return OPEN.containsKey(caster.getUUID()); }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (OPEN.isEmpty() || event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        for (Circle circle : List.copyOf(OPEN.values())) {
            if (circle.level != level) continue;
            LivingEntity caster = circle.caster;
            if (now >= circle.until || !caster.isAlive() || caster.isRemoved() || caster.level() != level) {
                OPEN.remove(caster.getUUID(), circle);
                continue;
            }
            if ((circle.until - now) % 20 == 0) LightCombat.fx(caster, Shape.RING, circle.center, circle.center, (float) RADIUS * .8f);
            for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class,
                    AABB.ofSize(circle.center, RADIUS * 2, 8, RADIUS * 2), entity -> circle.holds(entity) && LightCombat.canHit(caster, entity))) {
                if (circle.cuts.getOrDefault(foe.getUUID(), 0L) > now) continue;
                circle.cuts.put(foe.getUUID(), now + CUT_INTERVAL);
                foe.invulnerableTime = 0;
                if (!LightCombat.hurt(caster, foe, circle.damage, LightMagic.Technique.SWORDS)) continue;
                foe.knockback(.45, circle.center.x - foe.getX(), circle.center.z - foe.getZ());
                foe.hurtMarked = true;
                LightCombat.impact(level, caster, foe.getBoundingBox().getCenter(), .8f);
            }
        }
    }

    @SubscribeEvent
    public static void protect(LivingHurtEvent event) {
        if (OPEN.isEmpty() || event.getEntity().level().isClientSide
                || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        LivingEntity hurt = event.getEntity();
        for (Circle circle : OPEN.values()) {
            if (!circle.holds(hurt) || hurt != circle.caster && !LightAllies.isAlly(circle.caster, hurt)) continue;
            event.setAmount(event.getAmount() * DAMAGE_TAKEN);
            return;
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) { OPEN.values().removeIf(circle -> circle.level == event.getLevel()); }
}
