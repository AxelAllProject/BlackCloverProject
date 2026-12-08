package com.blackclover.mod.entity;

import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.time.TimeStop;
import com.blackclover.mod.magic.Spell;
import com.blackclover.mod.magic.time.spells.ChronoAnastasisSpell;
import com.blackclover.mod.magic.time.spells.TimeAccelerationSpell;
import com.blackclover.mod.registry.ModParticles;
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

/** Julius uses the shared tactical goal and retains his temporal projectile interception. */
public class JuliusBossEntity extends RpgNpcEntity implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("animation.death");
    private static final RawAnimation CAST = RawAnimation.begin().thenPlay("animation.cast");
    private static final RawAnimation TELEPORT = RawAnimation.begin().thenPlay("animation.teleport");
    private static final RawAnimation ATTACK = RawAnimation.begin().thenPlay("animation.attack");
    private static final RawAnimation AIR = RawAnimation.begin().thenLoop("animation.air");
    private static final RawAnimation MAJOR_CAST = RawAnimation.begin().thenPlay("animation.major_cast");
    private static final int MAX_STORED_TIME = 60;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private final List<Projectile> caught = new ArrayList<>(8);
    private int storedTime = 18;
    private long nextInterception;
    private int dashTrailTicks;
    private Vec3 trailOrigin;
    private Vec3 anastasisCenter;
    private long anastasisUntil;

    public JuliusBossEntity(EntityType<? extends JuliusBossEntity> type, Level level) {
        super(type, level, RpgNpcDefinition.JULIUS);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300)
                .add(Attributes.ARMOR, 12)
                .add(Attributes.MOVEMENT_SPEED, 0.36)
                .add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.4);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel level = (ServerLevel) level();
        long now = level.getGameTime();
        if (anastasisCenter != null) {
            if (now >= anastasisUntil) anastasisCenter = null;
            else ChronoAnastasisSpell.dissolveNpcProjectiles(this, anastasisCenter);
        }
        if (TimeStop.isFrozen(this)) {
            dashTrailTicks = 0;
            return;
        }
        if (dashTrailTicks > 0) {
            if (trailOrigin.distanceToSqr(position()) > .05) {
                TimeAccelerationSpell.trail(level, trailOrigin, position());
            }
            trailOrigin = position();
            dashTrailTicks--;
        }
        if (now < nextInterception || getTarget() == null || !definition().knowsSpell("chrono_stasis_grigora")
                || isCommittedToSpell()) return;
        caught.removeIf(shot -> shot.isRemoved() || !TimeStop.isFrozen(shot));
        if (caught.size() >= 8) return;

        AABB interceptBox = getBoundingBox().inflate(.2);
        Projectile imminent = null;
        double soonest = 3;
        for (Projectile shot : level.getEntitiesOfClass(Projectile.class, getBoundingBox().inflate(8),
                candidate -> candidate.getOwner() instanceof LivingEntity owner && mayFight(owner)
                        && !TimeStop.isFrozen(candidate))) {
            Vec3 velocity = shot.getDeltaMovement();
            if (velocity.lengthSqr() < .04) continue;
            var intersection = interceptBox.clip(shot.position(), shot.position().add(velocity.scale(soonest)));
            if (intersection.isEmpty() || !hasLineOfSight(shot)) continue;
            imminent = shot;
            soonest = shot.position().distanceTo(intersection.get()) / velocity.length();
        }
        if (imminent == null) return;
        int hold = TimeStop.freezeNpcProjectile(imminent, 90, this);
        if (hold <= 0) return;
        nextInterception = now + 18;
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.STASIS_SPHERE,
                imminent.getX(), imminent.getY(), imminent.getZ(), .6f, hold).attachTo(imminent, .1f);
        TimeEffectEntity.spawn(level, TimeEffectEntity.Kind.GRIGORA_DIAL, getX(), getY() + .05, getZ(), 2.8f, 12);
        SpellUtil.sound(level, imminent.position(), SoundEvents.AMETHYST_BLOCK_HIT, 1, 1.8f);
        storeTime(2);
        caught.add(imminent);
    }

    public void storeTime(int amount) {
        storedTime = Math.min(MAX_STORED_TIME, storedTime + amount);
    }

    public boolean spendTime(int amount) {
        if (!hasStoredTime(amount)) return false;
        storedTime -= amount;
        return true;
    }

    public boolean hasStoredTime(int amount) { return storedTime >= amount; }

    public void openAnastasis(Vec3 center, long until) {
        anastasisCenter = center;
        anastasisUntil = until;
    }

    @Override
    public void onSpellCast(Spell spell) {
        String animation = switch (spell.id()) {
            case "time_acceleration" -> "teleport";
            case "chrono_anastasis", "chrono_cataclysm", "chrono_burst" -> "major_cast";
            default -> "cast";
        };
        triggerAnim("actions", animation);
    }

    @Override
    public void onCombatDash(Vec3 heading) {
        triggerAnim("actions", "teleport");
        if (level() instanceof ServerLevel server) {
            trailOrigin = position();
            dashTrailTicks = 7;
            server.sendParticles(ModParticles.CHRONO_STREAK.get(), getX(), getY(.5), getZ(), 8, .22, .42, .22, .04);
            SpellUtil.sound(server, position(), SoundEvents.AMETHYST_BLOCK_CHIME, .65f, 1.65f);
        }
    }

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
            if (!onGround()) return state.setAndContinue(AIR);
            return state.setAndContinue(state.isMoving() ? WALK : IDLE);
        }));
        controllers.add(new AnimationController<>(this, "actions", 2, state -> PlayState.STOP)
                .triggerableAnim("cast", CAST)
                .triggerableAnim("major_cast", MAJOR_CAST)
                .triggerableAnim("teleport", TELEPORT)
                .triggerableAnim("attack", ATTACK));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
