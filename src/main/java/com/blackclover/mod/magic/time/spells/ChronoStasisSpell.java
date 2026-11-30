package com.blackclover.mod.magic.time.spells;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.blackclover.mod.entity.JuliusBossEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.SpellContext;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Chrono Stasis (時間拘束魔法) — ch. 35, ep. 26.
 * Une sphere entouree d'un anneau de chiffres romains enferme la cible dans une boucle temporelle.
 * Charger permet de creer plusieurs spheres (une par cible), comme Julius contre l'Oeil du Soleil de Minuit.
 * Marche aussi sur les projectiles (ils restent figes en l'air jusqu'au Renvoi accelere).
 */
public class ChronoStasisSpell extends Spell {
    public static final int STORED_TIME_PER_TARGET = 4;

    public ChronoStasisSpell(Builder b) { super(b); }

    @Override
    public NpcUse npcUse() { return new NpcUse(NpcRole.CONTROL, 0, 20); }

    @Override
    public int npcCooldownTicks() { return 140; }

    @Override
    public boolean castNpc(RpgNpcEntity caster, LivingEntity target) {
        if (TimeStop.isFrozen(target) || caster.distanceToSqr(target) > 400 || !caster.hasLineOfSight(target)) return false;
        int ticks = TimeStop.freeze(target, target instanceof ServerPlayer ? 28 : 42, null);
        if (ticks <= 0) return false;
        ServerLevel level = (ServerLevel) caster.level();
        float radius = Math.max(target.getBbWidth(), target.getBbHeight()) * 0.7f + 0.35f;
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.STASIS_SPHERE, target.getX(), target.getY(), target.getZ(), radius, ticks)
                .attachTo(target, target.getBbHeight() / 2f);
        Vec3 hand = caster.getEyePosition().add(caster.getLookAngle().scale(.65)).add(0, -.3, 0);
        beam(level, hand, target.getBoundingBox().getCenter());
        if (caster instanceof JuliusBossEntity julius) julius.storeTime(8);
        SpellUtil.sound(level, caster.position(), SoundEvents.BELL_BLOCK, 1f, 0.55f);
        if (target instanceof ServerPlayer player) SpellUtil.screenFx(player, 1f, 8, 0.25f, 2);
        return true;
    }

    @Override
    public boolean cast(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        Entity primary = SpellUtil.raycastEntity(caster, 24, ChronoStasisSpell::canFreeze);
        if (primary == null || isOwnPet(primary, caster)) {
            caster.displayClientMessage(Component.translatable("message.blackclover.no_target").withStyle(ChatFormatting.RED), true);
            return false;
        }
        int maxTargets = 1 + (int) Math.floor(ctx.charge() * 4.0f);
        List<Entity> targets = new ArrayList<>();
        targets.add(primary);
        if (maxTargets > 1) {
            level.getEntities(caster, primary.getBoundingBox().inflate(7), e -> e != primary && canFreeze(e) && !isOwnPet(e, caster))
                    .stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(primary)))
                    .limit(maxTargets - 1).forEach(targets::add);
        }

        int duration = (int) (60 + 60 * ctx.charge() + 2 * ctx.level());
        Vec3 hand = caster.getEyePosition().add(caster.getViewVector(1f).scale(1.2)).add(0, -0.3, 0);
        int livingCount = 0;
        int frozenCount = 0;
        for (Entity target : targets) {
            int real = TimeStop.freeze(target, duration, caster);
            if (real <= 0) continue;
            frozenCount++;
            float r = Math.max(target.getBbWidth(), target.getBbHeight()) * 0.7f + 0.35f;
            TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.STASIS_SPHERE, target.getX(), target.getY(), target.getZ(), r, real)
                    .attachTo(target, target.getBbHeight() / 2f);
            beam(level, hand, target.getBoundingBox().getCenter());
            if (target instanceof LivingEntity) livingCount++;
        }
        if (frozenCount == 0) {
            caster.displayClientMessage(Component.translatable("message.blackclover.no_target").withStyle(ChatFormatting.RED), true);
            return false;
        }
        ctx.data().addStoredTime(livingCount * STORED_TIME_PER_TARGET);

        // Cercle magique devant Julius, paumes vers le haut, bras ecartes
        Vec3 front = caster.getEyePosition().add(caster.getViewVector(1f).scale(1.6));
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.CAST_CIRCLE, front.x, front.y - 0.4, front.z, 1.1f + ctx.charge(), 18);
        SpellUtil.sound(level, caster.position(), SoundEvents.BELL_BLOCK, 0.8f, 0.55f);
        SpellUtil.sound(level, primary.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 0.6f);
        SpellUtil.screenFx(caster, 0.6f, 6, 0.08f, 2);
        return true;
    }

    @Override
    public void chargeTick(ServerPlayer caster, SpellContext ctx) {
        ServerLevel level = caster.serverLevel();
        if (caster.tickCount % 2 != 0) return;
        double r = 0.6 + ctx.charge() * 1.4;
        SpellUtil.ring(level, ModParticles.TIME_SPARK.get(), caster.position().add(0, 1.0, 0), r, 10 + (int) (ctx.charge() * 14), 0);
        if (ctx.charge() >= 1f && caster.tickCount % 10 == 0) {
            SpellUtil.sound(level, caster.position(), SoundEvents.NOTE_BLOCK_CHIME.value(), 0.5f, 1.8f);
        }
    }

    static boolean canFreeze(Entity e) {
        return (e instanceof LivingEntity l && l.isAlive()) || (e instanceof Projectile p && p.getDeltaMovement().lengthSqr() > 0.0001);
    }

    static boolean isOwnPet(Entity e, ServerPlayer caster) {
        return e instanceof OwnableEntity o && caster.getUUID().equals(o.getOwnerUUID());
    }

    static void beam(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        int steps = (int) Math.max(4, d.length() * 3);
        for (int i = 0; i <= steps; i++) {
            Vec3 p = from.add(d.scale(i / (double) steps));
            level.sendParticles(ModParticles.TIME_STREAK.get(), p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }
}
