package com.blackclover.mod.entity;

import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Comparator;
import java.util.UUID;

/**
 * Clone a tete de chien de la meute de Canis ({@code ShadowCombat}). Il suit son maitre, chasse sa cible, frappe en son
 * nom et se dissout a son terme. Jamais sauvegarde : une meute ne survit pas a une deconnexion.
 */
public final class ShadowCloneEntity extends PathfinderMob implements GeoEntity, OwnableEntity {
    private static final double SIGHT = 20;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private LivingEntity owner;
    private float damage;
    private int life;

    public ShadowCloneEntity(EntityType<? extends ShadowCloneEntity> type, Level level) {
        super(type, level);
        xpReward = 0;
    }

    public static ShadowCloneEntity create(ServerLevel level, LivingEntity owner, LivingEntity target, float damage, int life) {
        ShadowCloneEntity clone = new ShadowCloneEntity(ModEntities.SHADOW_CLONE.get(), level);
        clone.owner = owner;
        clone.damage = damage;
        clone.life = life;
        clone.setTarget(target);
        return clone;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMobAttributes().add(Attributes.MAX_HEALTH, 16).add(Attributes.MOVEMENT_SPEED, .38)
                .add(Attributes.ATTACK_DAMAGE, 5).add(Attributes.FOLLOW_RANGE, 32).add(Attributes.KNOCKBACK_RESISTANCE, .4);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (owner == null || !owner.isAlive() || owner.level() != level() || --life <= 0) {
            sink();
            return;
        }
        if (tickCount % 10 == 0) choose();
        if (getTarget() == null && distanceToSqr(owner) > 16 && tickCount % 10 == 0) getNavigation().moveTo(owner, 1.2);
    }

    /** Sa cible, sinon celle de son maitre, sinon l'etre le plus proche qu'il peut combattre. */
    private void choose() {
        if (getTarget() != null && prey(getTarget()) && distanceTo(owner) < SIGHT * 1.5) return;
        LivingEntity wanted = owner instanceof net.minecraft.world.entity.Mob mob ? mob.getTarget() : owner.getLastHurtMob();
        if (wanted == null || !prey(wanted) || distanceTo(wanted) > SIGHT) {
            LivingEntity attacker = owner.getLastHurtByMob();
            wanted = attacker != null && prey(attacker) && distanceTo(attacker) <= SIGHT ? attacker : null;
        }
        // Sans ordre, il ne chasse que ce qui menace : jamais les betes ni les passants.
        if (wanted == null) {
            wanted = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SIGHT, 6, SIGHT),
                            e -> prey(e) && e instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == owner).stream()
                    .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        }
        setTarget(wanted);
    }

    private boolean prey(LivingEntity target) {
        if (target == this || target == owner || !target.isAlive() || target.isSpectator() || target.level() != level()
                || owner.isAlliedTo(target) || target instanceof OwnableEntity pet && pet.getOwner() == owner) return false;
        if (owner instanceof RpgNpcEntity npc) return npc.mayFight(target);
        return !(owner instanceof Player player && target instanceof Player other) || !other.isCreative() && player.canHarmPlayer(other);
    }

    /** Le coup porte le nom du maitre : sa renommee, son experience, sa puissance. */
    @Override
    public boolean doHurtTarget(Entity target) {
        if (!(target instanceof LivingEntity living) || owner == null || !prey(living)) return false;
        triggerAnim("actions", "attack");
        playSound(SoundEvents.WOLF_GROWL, .7f, .7f);
        living.invulnerableTime = 0;
        DamageSource source = damageSources().indirectMagic(this, owner);
        return living.hurt(source, damage * SpellUtil.powerFactor(owner));
    }

    /** Il se dissout dans l'ombre. */
    public void sink() {
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + .9, getZ(), 14, .25, .6, .25, .02);
        }
        discard();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide) sink();
    }

    @Override public UUID getOwnerUUID() { return owner == null ? null : owner.getUUID(); }
    @Override public LivingEntity getOwner() { return owner; }
    @Override public boolean isAlliedTo(Entity other) { return other == owner || owner != null && owner.isAlliedTo(other) || super.isAlliedTo(other); }
    @Override public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return true; }
    @Override protected boolean shouldDropLoot() { return false; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 3,
                state -> state.setAndContinue(state.isMoving() ? WALK : IDLE)));
        controllers.add(new AnimationController<>(this, "actions", 1, state -> PlayState.STOP)
                .triggerableAnim("attack", RawAnimation.begin().thenPlay("animation.attack")));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
