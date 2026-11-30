package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.entity.JuliusBossEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.BlockHistory;
import com.blackclover.mod.magic.time.TimeState;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Chrono Anastasis (時間反転魔法) — ch. 145, ep. 93.
 * Un cadran d'horloge s'etend sur la zone visee ; le temps y est arrete puis rembobine (les aiguilles reculent).
 * Julius s'en sert pour dissoudre les Fleches du Jugement de Patolli.
 * En jeu : pendant 6 s, les projectiles ennemis qui entrent dans le cadran sont dissous, les ennemis sont
 * ralentis (et brievement figes a l'ouverture), et les blocs detruits recemment sont restaures.
 */
public class ChronoAnastasisSpell extends Spell {
    public static final int DURATION = 120;
    private static final double NPC_RADIUS = 10;
    private static final int NPC_DURATION = 50;
    public static final long REWIND_TICKS = 2400; // 2 minutes

    public ChronoAnastasisSpell(Builder b) { super(b); }

    @Override
    public NpcUse npcUse() { return new NpcUse(NpcRole.AREA, 0, NPC_RADIUS); }

    @Override
    public int npcCooldownTicks() { return 400; }

    @Override
    public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
        if (caster.getHealth() >= caster.getMaxHealth() * .5f
                || caster.distanceToSqr(target) > NPC_RADIUS * NPC_RADIUS) return false;
        ServerLevel level = (ServerLevel) caster.level();
        Vec3 center = caster.position();
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.ANASTASIS_DOME, caster.getX(), caster.getY() + .05,
                caster.getZ(), (float) NPC_RADIUS, NPC_DURATION);
        if (caster instanceof JuliusBossEntity julius) julius.openAnastasis(center, level.getGameTime() + NPC_DURATION);
        dissolveNpcProjectiles(caster, center);
        for (LivingEntity enemy : level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(NPC_RADIUS),
                e -> e.distanceToSqr(center) <= NPC_RADIUS * NPC_RADIUS && caster.mayFight(e) && caster.hasLineOfSight(e))) {
            enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, NPC_DURATION, 2));
            if (!TimeStop.isFrozen(enemy)) TimeStop.freeze(enemy, 24, null);
        }
        SpellUtil.sound(level, caster.position(), SoundEvents.BELL_BLOCK, 2f, .5f);
        SpellUtil.screenFx(level, caster.position(), 24, 1.5f, 12, .3f, 3);
        return true;
    }

    public static void dissolveNpcProjectiles(RpgNpcEntity caster, Vec3 center) {
        ServerLevel level = (ServerLevel) caster.level();
        for (Projectile shot : level.getEntitiesOfClass(Projectile.class, new AABB(center, center).inflate(NPC_RADIUS),
                p -> p.isAlive() && p.distanceToSqr(center) <= NPC_RADIUS * NPC_RADIUS
                        && p.getOwner() instanceof LivingEntity owner && caster.mayFight(owner))) {
            TimeStop.release(shot, false);
            level.sendParticles(ModParticles.TIME_SPARK.get(), shot.getX(), shot.getY(), shot.getZ(), 8, .2, .2, .2, 0);
            shot.discard();
        }
    }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        double radius = 8 + 8 * ctx.charge() + ctx.level() * 0.1;
        Vec3 center = SpellUtil.aimPoint(caster, 32);

        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.ANASTASIS_DOME, center.x, center.y + 0.05, center.z, (float) radius, DURATION);
        TimeState.of(caster.getUUID()).zones.add(new TimeState.Zone(center, radius, level.getGameTime() + DURATION));

        List<BlockPos> restored = BlockHistory.rewind(level, center, radius, REWIND_TICKS);
        for (BlockPos p : restored) {
            if (level.random.nextInt(3) == 0) level.sendParticles(ModParticles.TIME_SPARK.get(), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0);
        }
        applyZone(caster, center, radius, true);

        SpellUtil.sound(level, center, SoundEvents.BELL_BLOCK, 2f, 0.5f);
        SpellUtil.sound(level, center, SoundEvents.BEACON_POWER_SELECT, 1.5f, 0.6f);
        SpellUtil.screenFx(level, center, radius * 2, 1.4f, 12, 0.25f, 3);
        com.blackclover.mod.BlackClover.LOGGER.info("[Diag] Chrono Anastasis : rayon {} , {} blocs restaures", String.format("%.1f", radius), restored.size());
        return true;
    }

    /** Effet de zone (a l'ouverture : opening = true ; ensuite toutes les 5 ticks via TimeMagic). */
    public static void applyZone(ServerPlayer caster, Vec3 center, double radius, boolean opening) {
        ServerLevel level = caster.serverLevel();
        double r2 = radius * radius;
        AABB box = new AABB(center, center).inflate(radius, radius, radius);
        for (Entity e : level.getEntities(caster, box, Entity::isAlive)) {
            if (e.position().distanceToSqr(center) > r2) continue;
            if (e instanceof Projectile p && p.getOwner() != caster) {
                // Le projectile est rembobine jusqu'avant son lancement : il se dissout
                level.sendParticles(ModParticles.TIME_SPARK.get(), p.getX(), p.getY(), p.getZ(), 8, 0.2, 0.2, 0.2, 0);
                TimeStop.release(p, false);
                p.discard();
            } else if (e instanceof LivingEntity l
                    && (e instanceof Enemy || e instanceof RpgNpcEntity npc && npc.mayFight(caster))) {
                l.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 3, false, true), caster);
                if (opening) TimeStop.freeze(l, 40, caster);
            }
        }
    }
}
