package com.blackclover.mod.entity;

import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.config.BCConfig.Attack;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.magic.time.TimeOffense;
import com.blackclover.mod.magic.time.spells.AcceleratedReturnSpell;
import com.blackclover.mod.registry.ModEffects;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Boss Julius Novachrono, 28e Empereur-Mage. Son IA utilise ses vrais sorts :
 * Chrono Stasis sur sa cible, Grigora (attrape les projectiles) puis Renvoi accelere, Acceleration temporelle
 * (apparait derriere sa cible), Vieillissement accelere, Inversion temporelle (une fois sous 50 %),
 * et en phase 2 Chrono Anastasis (dissout les projectiles, fige brievement les joueurs).
 * Modele et animations Blockbench : julius_novachrono.
 */
public class JuliusBossEntity extends Monster implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("animation.death");
    private static final RawAnimation CAST = RawAnimation.begin().thenPlay("animation.cast");
    private static final RawAnimation TELEPORT = RawAnimation.begin().thenPlay("animation.teleport");
    private static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("animation.attack");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bossBar = new ServerBossEvent(Component.translatable("entity.blackclover.julius_novachrono"),
            BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);

    private int stasisCd = 60, dashCd = 100, agingCd = 140, returnCd = 0, anastasisCd = 200, reversalCd = 0;
    private int offenseCd = 85;
    private final List<Projectile> caught = new ArrayList<>();
    private LivingEntity agingTarget;
    private int agingHits;

    public JuliusBossEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 250;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    private boolean phase2() { return getHealth() < getMaxHealth() * 0.5f; }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        bossBar.setProgress(getHealth() / getMaxHealth());
        ServerLevel level = (ServerLevel) level();
        LivingEntity target = getTarget();

        // Grigora passif : les projectiles qui arrivent sont figes en l'air
        for (Entity e : level.getEntities(this, getBoundingBox().inflate(6), e -> e instanceof Projectile)) {
            Projectile p = (Projectile) e;
            if (p.getOwner() == this || TimeStop.isFrozen(p) || p.getDeltaMovement().lengthSqr() < 0.01) continue;
            if (p.getDeltaMovement().normalize().dot(position().subtract(p.position()).normalize()) < 0.3) continue;
            TimeStop.freeze(p, 200, null);
            TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.STASIS_SPHERE, p.getX(), p.getY(), p.getZ(), 0.6f, 40).attachTo(p, 0.1f);
            SpellUtil.sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_HIT, 1f, 1.8f);
            caught.add(p);
            if (returnCd < 20) returnCd = 20;
        }
        caught.removeIf(p -> p.isRemoved() || !TimeStop.isFrozen(p));

        stasisCd--; dashCd--; agingCd--; returnCd--; anastasisCd--; reversalCd--; offenseCd--;
        tickAging(level);

        // Inversion temporelle : une fois sous la moitie de sa vie
        if (phase2() && reversalCd <= 0) {
            reversalCd = 900;
            heal(getMaxHealth() * 0.25f);
            triggerAnim("actions", "cast");
            TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.REVERSAL_DIAL, getX(), getY(), getZ(), 1.8f, 40).attachTo(this, 1.1f);
            SpellUtil.sound(level, position(), SoundEvents.BEACON_ACTIVATE, 1f, 1.6f);
            return;
        }
        if (target == null || !target.isAlive()) return;
        double dist = distanceTo(target);
        boolean sees = canSee(target);
        if (tickCount % 20 == 0) {
            var hit = level().clip(new net.minecraft.world.level.ClipContext(getEyePosition(), target.getEyePosition(),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this));
            com.blackclover.mod.BlackClover.LOGGER.debug("[Diag] Boss Julius : cible {} a {} blocs, visible {}, recharge stasis {}, yeux {} -> {}, bloque par {} {}",
                    target.getName().getString(), String.format("%.1f", dist), sees, stasisCd, getEyePosition(), target.getEyePosition(),
                    hit.getBlockPos(), level().getBlockState(hit.getBlockPos()));
        }

        if (!caught.isEmpty() && returnCd <= 0 && sees) {
            accelerateReturn(level, target);
            returnCd = 60;
        } else if (phase2() && anastasisCd <= 0) {
            chronoAnastasis(level);
            anastasisCd = 400;
        } else if (stasisCd <= 0 && sees && dist < 20) {
            chronoStasis(level, target);
            stasisCd = phase2() ? 120 : 180;
        } else if (offenseCd <= 0 && sees && dist < 34) {
            Attack attack = dist <= 5 ? Attack.BURST : phase2() ? Attack.BARRAGE : Attack.BLAST;
            if (TimeOffense.castBoss(this, target, attack)) triggerAnim("actions", "cast");
            offenseCd = phase2() ? 70 : 105;
        } else if (dashCd <= 0 && dist > 5) {
            timeAcceleration(level, target);
            dashCd = phase2() ? 90 : 140;
        } else if (agingCd <= 0 && sees && dist < 8) {
            acceleratedAging(level, target);
            agingCd = 240;
        }
    }

    /** Ligne de vue directe yeux -> yeux (aucun bloc solide entre les deux). */
    private boolean canSee(LivingEntity target) {
        return level().clip(new net.minecraft.world.level.ClipContext(getEyePosition(), target.getEyePosition(),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this))
                .getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    private void chronoStasis(ServerLevel level, LivingEntity target) {
        triggerAnim("actions", "cast");
        int ticks = TimeStop.freeze(target, target instanceof Player ? 40 : 60, null);
        if (ticks <= 0) return;
        float r = Math.max(target.getBbWidth(), target.getBbHeight()) * 0.7f + 0.35f;
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.STASIS_SPHERE, target.getX(), target.getY(), target.getZ(), r, ticks)
                .attachTo(target, target.getBbHeight() / 2f);
        SpellUtil.sound(level, position(), SoundEvents.BELL_BLOCK, 1f, 0.55f);
        if (target instanceof ServerPlayer sp) SpellUtil.screenFx(sp, 1f, 8, 0.25f, 2);
    }

    private void timeAcceleration(ServerLevel level, LivingEntity target) {
        Vec3 behind = target.position().subtract(target.getLookAngle().multiply(1, 0, 1).normalize().scale(1.8));
        AABB box = getBoundingBox().move(behind.subtract(position()));
        if (!level.noCollision(this, box)) return;
        triggerAnim("actions", "teleport");
        Vec3 from = position();
        Vec3 path = behind.subtract(from);
        for (int i = 0; i <= 12; i++) {
            Vec3 p = from.add(path.scale(i / 12.0));
            level.sendParticles(ModParticles.TIME_STREAK.get(), p.x, p.y + 1, p.z, 3, 0.2, 0.5, 0.2, 0);
        }
        teleportTo(behind.x, behind.y, behind.z);
        lookAt(target, 360, 360);
        SpellUtil.sound(level, behind, SoundEvents.ENDERMAN_TELEPORT, 1f, 1.7f);
        addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 2, false, false));
    }

    private void acceleratedAging(ServerLevel level, LivingEntity target) {
        triggerAnim("actions", "cast");
        target.addEffect(new MobEffectInstance(ModEffects.AGING.get(), 100, 0), this);
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1), this);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1), this);
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.AGING_DIAL, target.getX(), target.getY(), target.getZ(), 0.9f, 100)
                .attachTo(target, target.getBbHeight() + 0.7f);
        agingTarget = target;
        agingHits = 5;
        SpellUtil.sound(level, target.position(), SoundEvents.WITHER_SHOOT, 0.4f, 1.8f);
    }

    private void tickAging(ServerLevel level) {
        if (agingTarget == null || agingHits <= 0 || tickCount % 20 != 0) return;
        if (!agingTarget.isAlive()) { agingTarget = null; return; }
        agingHits--;
        agingTarget.invulnerableTime = 0;
        agingTarget.hurt(damageSources().indirectMagic(this, this), 2.5f);
        level.sendParticles(ModParticles.AGE_DUST.get(), agingTarget.getX(), agingTarget.getY(0.5), agingTarget.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
    }

    private void accelerateReturn(ServerLevel level, LivingEntity target) {
        triggerAnim("actions", "cast");
        Vec3 aim = target.getBoundingBox().getCenter();
        for (Projectile p : caught) {
            TimeStop.release(p, false);
            Vec3 dir = aim.subtract(p.position()).normalize();
            p.setOwner(this);
            p.setDeltaMovement(dir.scale(2.8));
            if (p instanceof AbstractArrow a) {
                a.setBaseDamage(a.getBaseDamage() * 1.8);
                a.pickup = AbstractArrow.Pickup.DISALLOWED;
            }
            p.getPersistentData().putFloat(AcceleratedReturnSpell.TAG_POWER, BCGameRules.destructionAllowed(level) ? 1.6f : 1.2f);
        }
        caught.clear();
        SpellUtil.sound(level, position(), SoundEvents.TRIDENT_RIPTIDE_3, 1f, 1.5f);
    }

    private void chronoAnastasis(ServerLevel level) {
        triggerAnim("actions", "cast");
        double radius = 10;
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.ANASTASIS_DOME, getX(), getY() + 0.05, getZ(), (float) radius, 100);
        for (Entity e : level.getEntities(this, getBoundingBox().inflate(radius), Entity::isAlive)) {
            if (e.distanceToSqr(this) > radius * radius) continue;
            if (e instanceof Projectile p && p.getOwner() != this) {
                TimeStop.release(p, false);
                level.sendParticles(ModParticles.TIME_SPARK.get(), p.getX(), p.getY(), p.getZ(), 8, 0.2, 0.2, 0.2, 0);
                p.discard();
            } else if (e instanceof Player pl) {
                pl.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2));
                TimeStop.freeze(pl, 30, null);
            }
        }
        SpellUtil.sound(level, position(), SoundEvents.BELL_BLOCK, 2f, 0.5f);
        SpellUtil.screenFx(level, position(), 24, 1.5f, 12, 0.3f, 3);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        triggerAnim("actions", "attack");
        return super.doHurtTarget(target);
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        spawnAtLocation(GrimoireItem.create(MagicAttributes.TIME));
    }

    /** Laisse le temps a l'animation de mort (2 s) de se jouer. */
    @Override
    protected void tickDeath() {
        ++deathTime;
        if (deathTime >= 40 && !level().isClientSide && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossBar.removePlayer(player);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (hasCustomName()) bossBar.setName(getDisplayName());
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 5, state -> {
            if (isDeadOrDying()) return state.setAndContinue(DEATH);
            return state.setAndContinue(state.isMoving() ? WALK : IDLE);
        }));
        controllers.add(new AnimationController<>(this, "actions", 2, state -> PlayState.STOP)
                .triggerableAnim("cast", CAST)
                .triggerableAnim("teleport", TELEPORT)
                .triggerableAnim("attack", ATTACK));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
