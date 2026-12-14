package com.blackclover.mod.magic;

import com.blackclover.mod.combat.ManaZone;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.ScreenFxPacket;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/** Outils communs aux sorts : visee, degats, particules, effets d'ecran. */
public final class SpellUtil {
    private SpellUtil() {}

    /** Attribut magique du joueur, ou null s'il n'en a pas. */
    @Nullable
    public static MagicAttribute attributeOf(ServerPlayer player) {
        com.blackclover.mod.data.ManaData d = com.blackclover.mod.data.ManaCapability.get(player).orElse(null);
        return d == null ? null : MagicAttributes.get(d.attributeId());
    }

    /** Multiplicateur de degats : celui de l'attribut pour un joueur ; Zone de mana et forme pour tous, PNJ compris. */
    public static float powerFactor(LivingEntity caster) {
        MagicAttribute a = caster instanceof ServerPlayer player ? attributeOf(player) : null;
        return (a == null ? 1f : a.powerFactor((ServerPlayer) caster)) * ManaZone.power(caster)
                * com.blackclover.mod.form.Forms.power(caster);
    }

    /** Multiplicateur de portee : celui de l'attribut pour un joueur, et la Zone de mana pour tous, PNJ compris. */
    public static double rangeFactor(LivingEntity caster) {
        MagicAttribute a = caster instanceof ServerPlayer player ? attributeOf(player) : null;
        return (a == null ? 1f : a.rangeFactor((ServerPlayer) caster)) * ManaZone.range(caster);
    }

    /** Entite visee (vivante ou projectile selon le filtre) jusqu'a `range` blocs, sans traverser les murs. */
    @Nullable
    public static Entity raycastEntity(ServerPlayer player, double range, Predicate<Entity> filter) {
        range *= rangeFactor(player);
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1f);
        Vec3 end = eye.add(look.scale(range));
        BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) end = block.getLocation();
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player.level(), player, eye, end, box,
                e -> e != player && !e.isSpectator() && filter.test(e));
        if (hit != null) return hit.getEntity();
        // Visee un peu plus tolerante : entite la plus proche du rayon a moins de 1,5 bloc
        Entity best = null;
        double bestDist = 2.25;
        for (Entity e : player.level().getEntities(player, box, e -> e != player && !e.isSpectator() && filter.test(e))) {
            Vec3 c = e.getBoundingBox().getCenter();
            double t = c.subtract(eye).dot(look);
            if (t < 0 || t > eye.distanceTo(end) + 1) continue;
            double d = eye.add(look.scale(t)).distanceToSqr(c);
            if (d < bestDist && player.hasLineOfSight(e)) { bestDist = d; best = e; }
        }
        return best;
    }

    /** Point vise (bloc touche ou fin de portee). */
    public static Vec3 aimPoint(ServerPlayer player, double range) {
        range *= rangeFactor(player);
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1f).scale(range));
        BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return block.getType() == HitResult.Type.MISS ? end : block.getLocation();
    }

    public static DamageSource magic(ServerPlayer caster) {
        return caster.damageSources().indirectMagic(caster, caster);
    }

    /** Inflige des degats magiques et journalise (diagnostic temporaire demande par le brief). */
    public static boolean hurt(LivingEntity target, ServerPlayer caster, float amount, String spell) {
        amount *= powerFactor(caster);
        float before = target.getHealth();
        boolean ok = target.hurt(magic(caster), amount);
        com.blackclover.mod.BlackClover.LOGGER.info("[Diag] {} : {} -> {} | {} degats demandes, vie {} -> {} ({})",
                spell, caster.getGameProfile().getName(), target.getName().getString(), String.format("%.1f", amount),
                String.format("%.1f", before), String.format("%.1f", target.getHealth()), ok ? "touche" : "BLOQUE");
        return ok;
    }

    /** Cercle de particules horizontal. */
    public static void ring(ServerLevel level, ParticleOptions particle, Vec3 center, double radius, int points, double speed) {
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            level.sendParticles(particle, center.x + Math.cos(a) * radius, center.y, center.z + Math.sin(a) * radius, 1, 0, 0, 0, speed);
        }
    }

    public static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** Tremblement d'ecran / flash / arret sur image pour les joueurs proches, attenue avec la distance. */
    public static void screenFx(ServerLevel level, Vec3 center, double radius, float shake, int ticks, float flash, int hitstop) {
        screenFx(level, center, radius, shake, ticks, flash, hitstop, 0xC7EFFF);
    }

    public static void screenFx(ServerLevel level, Vec3 center, double radius, float shake, int ticks, float flash, int hitstop, int color) {
        for (ServerPlayer p : level.players()) {
            double d = p.position().distanceTo(center);
            if (d > radius) continue;
            float k = (float) (1 - d / radius);
            BCNetwork.sendTo(p, new ScreenFxPacket(shake * k, ticks, flash * k, k > 0.5f ? hitstop : 0, color));
        }
    }

    public static void screenFx(ServerPlayer player, float shake, int ticks, float flash, int hitstop) {
        BCNetwork.sendTo(player, new ScreenFxPacket(shake, ticks, flash, hitstop));
    }
}
