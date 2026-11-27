package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeState;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/**
 * Mana Zone : Chrono Stasis Grigora (先見) — ch. 143, ep. 92.
 * Julius accelere le temps du flux de mana pour prevoir les attaques et les attraper avec Chrono Stasis,
 * sans bouger. En jeu : posture qui fige les projectiles entrants et bloque les attaquants au corps a corps
 * (voir TimeEvents). Les projectiles attrapes restent en l'air pour le Renvoi accelere.
 */
public class GrigoraSpell extends Spell {
    public static final double RANGE = 7.0;
    public static final int CATCH_HOLD_TICKS = 300;
    public static final int MELEE_FREEZE_TICKS = 30;
    public static final float MELEE_MANA_COST = 5f;

    public GrigoraSpell(Builder b) { super(b); }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        int duration = 160 + 4 * ctx.level();
        TimeState.of(caster.getUUID()).grigoraUntil = level.getGameTime() + duration;
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.GRIGORA_DIAL, caster.getX(), caster.getY(), caster.getZ(), (float) RANGE - 1.5f, duration)
                .attachTo(caster, 0.05f);
        SpellUtil.sound(level, caster.position(), SoundEvents.BEACON_ACTIVATE, 0.8f, 1.6f);
        SpellUtil.sound(level, caster.position(), SoundEvents.BELL_RESONATE, 0.6f, 1.2f);
        SpellUtil.ring(level, ModParticles.TIME_SPARK.get(), caster.position().add(0, 0.1, 0), RANGE, 48, 0);
        return true;
    }

    /** Appele chaque tick par TimeMagic : attrape les projectiles qui arrivent. */
    public static void tickStance(ServerPlayer caster, TimeState state) {
        ServerLevel level = caster.serverLevel();
        if (level.getGameTime() >= state.grigoraUntil) return;
        Vec3 center = caster.getBoundingBox().getCenter();
        for (Entity e : level.getEntities(caster, caster.getBoundingBox().inflate(RANGE), e -> e instanceof Projectile)) {
            Projectile p = (Projectile) e;
            if (p.getOwner() == caster || TimeStop.isFrozen(p)) continue;
            Vec3 v = p.getDeltaMovement();
            if (v.lengthSqr() < 0.01) continue;
            // Ne prend que ce qui se dirige vers Julius (vision de l'avenir proche)
            Vec3 toCaster = center.subtract(p.position());
            if (v.normalize().dot(toCaster.normalize()) < 0.3) continue;
            catchProjectile(caster, p);
        }
        if (caster.tickCount % 20 == 0) {
            SpellUtil.ring(level, ModParticles.TIME_SPARK.get(), caster.position().add(0, 0.1, 0), RANGE, 24, 0);
        }
    }

    public static void catchProjectile(ServerPlayer caster, Projectile p) {
        ServerLevel level = caster.serverLevel();
        TimeStop.freeze(p, CATCH_HOLD_TICKS, caster);
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.STASIS_SPHERE, p.getX(), p.getY(), p.getZ(), 0.6f, 40).attachTo(p, 0.1f);
        SpellUtil.sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_HIT, 1f, 1.8f);
        com.blackclover.mod.data.ManaCapability.get(caster).ifPresent(d -> d.addStoredTime(2));
    }
}
