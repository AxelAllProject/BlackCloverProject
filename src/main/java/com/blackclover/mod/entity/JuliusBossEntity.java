package com.blackclover.mod.entity;

import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.rpg.RpgNpcDefinition;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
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

/** Julius uses the shared tactical goal and retains his temporal projectile interception. */
public class JuliusBossEntity extends RpgNpcEntity implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("animation.death");
    private static final RawAnimation CAST = RawAnimation.begin().thenPlay("animation.cast");
    private static final RawAnimation TELEPORT = RawAnimation.begin().thenPlay("animation.teleport");
    private static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("animation.attack");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private final List<Projectile> caught = new ArrayList<>(8);

    public JuliusBossEntity(EntityType<? extends JuliusBossEntity> type, Level level) {
        super(type, level, RpgNpcDefinition.JULIUS);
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
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (getTarget() == null || !definition().knowsSpell("accelerated_return")
                || (tickCount + getId()) % 4 != 0) return;
        ServerLevel level = (ServerLevel) level();
        caught.removeIf(shot -> shot.isRemoved() || !TimeStop.isFrozen(shot));
        if (caught.size() >= 8) return;

        for (Projectile shot : level.getEntitiesOfClass(Projectile.class, getBoundingBox().inflate(6),
                candidate -> candidate.getOwner() instanceof LivingEntity owner && mayFight(owner)
                        && !TimeStop.isFrozen(candidate))) {
            Vec3 incoming = shot.getDeltaMovement();
            if (incoming.lengthSqr() < .01 || incoming.normalize().dot(position().subtract(shot.position()).normalize()) < .3) continue;
            if (TimeStop.freezeNpcProjectile(shot, 200, this) <= 0) continue;
            TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.STASIS_SPHERE,
                    shot.getX(), shot.getY(), shot.getZ(), .6f, 40).attachTo(shot, .1f);
            SpellUtil.sound(level, shot.position(), SoundEvents.AMETHYST_BLOCK_HIT, 1, 1.8f);
            caught.add(shot);
            if (caught.size() >= 8) break;
        }
    }

    @Override
    public void onSpellCast(Spell spell) {
        triggerAnim("actions", spell.id().equals("time_acceleration") ? "teleport" : "cast");
    }

    @Override
    public void onCombatDash(Vec3 heading) { triggerAnim("actions", "teleport"); }

    @Override
    public void onCombatSwing() { triggerAnim("actions", "attack"); }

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
