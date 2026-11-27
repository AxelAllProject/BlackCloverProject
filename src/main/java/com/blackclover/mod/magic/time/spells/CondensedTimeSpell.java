package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * Spheres de temps condense [ADAPTATION] — ep. 26 : Julius tient une sphere de mana dans chaque main,
 * une par adversaire.
 *
 * <p>Le lore ne donne a Julius aucun sort offensif de zone (voir LORE_julius_sorts.md) : c'est donc une
 * invention gameplay, mais elle reste dans sa logique. Il condense le Temps vole en deux spheres, une par
 * main, qui foncent chacune sur leur cible et relachent d'un coup tout le temps accumule : degats, souffle
 * et crateres. Deux cibles differentes si deux ennemis sont a portee, sinon les deux spheres partent sur
 * la meme.</p>
 */
public class CondensedTimeSpell extends Spell {
    /** Rayon des degats magiques autour du point d'impact. */
    public static final double BLAST_RADIUS = 3.5;
    /** Vitesse de vol en blocs par tick. */
    public static final double SPEED = 0.8;
    /** Duree de vol maximale avant detonation automatique. */
    public static final int MAX_FLIGHT = 70;
    /** Portee de recherche de la premiere cible. */
    public static final double AIM_RANGE = 32;
    /** Distance autour de la premiere cible ou chercher la seconde. */
    public static final double SECOND_TARGET_RANGE = 16;

    private static final class Orb {
        final TimeEffectEntity fx;
        @Nullable final LivingEntity target;
        final Vec3 fallback;
        final ServerPlayer caster;
        final float damage;
        final float power;
        int life = MAX_FLIGHT;

        Orb(TimeEffectEntity fx, @Nullable LivingEntity target, Vec3 fallback, ServerPlayer caster, float damage, float power) {
            this.fx = fx;
            this.target = target;
            this.fallback = fallback;
            this.caster = caster;
            this.damage = damage;
            this.power = power;
        }

        Vec3 aim() {
            return target != null && target.isAlive() ? target.getBoundingBox().getCenter() : fallback;
        }
    }

    private static final List<Orb> ORBS = new ArrayList<>();

    public CondensedTimeSpell(Builder b) { super(b); }

    @Override
    public float baseDamage() { return 16f; }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        Entity aimed = SpellUtil.raycastEntity(caster, AIM_RANGE,
                e -> e instanceof LivingEntity l && l.isAlive() && !ChronoStasisSpell.isOwnPet(e, caster));
        LivingEntity first = aimed instanceof LivingEntity l ? l : null;
        Vec3 fallback = SpellUtil.aimPoint(caster, AIM_RANGE);

        // Seconde cible : l'ennemi le plus proche de la premiere, pour une sphere dans chaque main
        LivingEntity second = null;
        if (first != null) {
            second = level.getEntitiesOfClass(LivingEntity.class,
                            first.getBoundingBox().inflate(SECOND_TARGET_RANGE),
                            e -> e.isAlive() && e != first && e != caster && !ChronoStasisSpell.isOwnPet(e, caster))
                    .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(first))).orElse(null);
        }
        if (first == null && second == null) {
            caster.displayClientMessage(Component.translatable("message.blackclover.no_target")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }

        float c = ctx.charge();
        float damage = scaledDamage(ctx);
        float power = 1.4f + 1.4f * c + ctx.level() * 0.015f;
        float radius = 0.5f + 0.3f * c;

        Vec3 look = caster.getViewVector(1f);
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
        Vec3 origin = caster.getEyePosition().add(look.scale(0.9)).add(0, -0.3, 0);

        spawnOrb(level, origin.add(side.scale(0.55)), first, fallback, caster, damage, power, radius);
        spawnOrb(level, origin.add(side.scale(-0.55)), second != null ? second : first, fallback, caster, damage, power, radius);

        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.CAST_CIRCLE,
                origin.x, origin.y - 0.2, origin.z, 1.2f + c, 20);
        SpellUtil.sound(level, caster.position(), SoundEvents.BELL_BLOCK, 1f, 1.3f);
        SpellUtil.sound(level, caster.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 0.8f);
        SpellUtil.screenFx(caster, 0.7f, 6, 0.1f, 1);
        return true;
    }

    private static void spawnOrb(ServerLevel level, Vec3 at, @Nullable LivingEntity target, Vec3 fallback,
                                 ServerPlayer caster, float damage, float power, float radius) {
        TimeEffectEntity fx = TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.TIME_ORB,
                at.x, at.y, at.z, radius, MAX_FLIGHT + 5);
        ORBS.add(new Orb(fx, target, fallback, caster, damage, power));
    }

    @Override
    public void chargeTick(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        if (caster.tickCount % 2 != 0) return;
        Vec3 look = caster.getViewVector(1f);
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
        Vec3 origin = caster.getEyePosition().add(look.scale(0.9)).add(0, -0.3, 0);
        double r = 0.3 + ctx.charge() * 0.5;
        SpellUtil.ring(level, ModParticles.TIME_SPARK.get(), origin.add(side.scale(0.55)), r, 6, 0);
        SpellUtil.ring(level, ModParticles.TIME_SPARK.get(), origin.add(side.scale(-0.55)), r, 6, 0);
    }

    /** Vol et detonation des spheres. Appele chaque tick serveur par TimeEvents. */
    public static void tickAll(MinecraftServer server) {
        if (ORBS.isEmpty()) return;
        Iterator<Orb> it = ORBS.iterator();
        while (it.hasNext()) {
            Orb orb = it.next();
            if (orb.fx.isRemoved() || !(orb.fx.level() instanceof ServerLevel level)) { it.remove(); continue; }
            Vec3 pos = orb.fx.position();
            Vec3 aim = orb.aim();
            Vec3 delta = aim.subtract(pos);
            double dist = delta.length();
            orb.life--;

            if (dist <= SPEED + 0.6 || orb.life <= 0) {
                detonate(level, dist <= SPEED + 0.6 ? aim : pos, orb);
                it.remove();
                continue;
            }
            Vec3 step = delta.scale(SPEED / dist);
            Vec3 next = pos.add(step);
            orb.fx.setPos(next.x, next.y, next.z);
            level.sendParticles(ModParticles.TIME_STREAK.get(), next.x, next.y, next.z, 2, 0.1, 0.1, 0.1, 0.01);
        }
    }

    private static void detonate(ServerLevel level, Vec3 at, Orb orb) {
        Level.ExplosionInteraction mode = BCGameRules.destructionAllowed(level)
                ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.NONE;
        level.explode(orb.caster, at.x, at.y, at.z, orb.power, false, mode);

        int touched = 0;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(at, at).inflate(BLAST_RADIUS), e -> e.isAlive() && e != orb.caster)) {
            double d = e.getBoundingBox().getCenter().distanceTo(at);
            float falloff = (float) Math.max(0.4, 1 - d / BLAST_RADIUS);
            e.invulnerableTime = 0;
            SpellUtil.hurt(e, orb.caster, orb.damage * falloff, "Spheres de temps condense");
            touched++;
        }

        level.sendParticles(ModParticles.TIME_SPARK.get(), at.x, at.y, at.z, 60, 1.0, 1.0, 1.0, 0.25);
        level.sendParticles(ModParticles.AGE_DUST.get(), at.x, at.y, at.z, 30, 0.8, 0.8, 0.8, 0.1);
        SpellUtil.sound(level, at, SoundEvents.BELL_BLOCK, 2f, 0.6f);
        SpellUtil.sound(level, at, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, 0.5f);
        SpellUtil.screenFx(level, at, 28, 1.6f, 12, 0.3f, 3);
        orb.fx.discard();
        com.blackclover.mod.BlackClover.LOGGER.info("[Diag] Sphere de temps condense : impact a {}, puissance {}, {} cible(s)",
                at, String.format("%.1f", orb.power), touched);
    }
}
