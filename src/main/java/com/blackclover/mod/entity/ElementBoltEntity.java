package com.blackclover.mod.entity;

import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.element.Element;
import com.blackclover.mod.registry.ModEntities;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

/**
 * Projectile des mages sans nom, un seul pour les six elements. C'est un vrai projectile de Minecraft : il s'esquive,
 * se fige, se renvoie et se fait aspirer par les magies existantes. Il ne casse ni n'allume aucun bloc.
 */
public class ElementBoltEntity extends Projectile {
    private static final EntityDataAccessor<Byte> ELEMENT = SynchedEntityData.defineId(ElementBoltEntity.class, EntityDataSerializers.BYTE);
    private static final int LIFE = 44;

    private float damage;
    private int flown;

    public ElementBoltEntity(EntityType<? extends ElementBoltEntity> type, Level level) { super(type, level); }

    /** Tire de la main vers le buste, en avance sur le deplacement ; la dispersion baisse avec le rang du lanceur. */
    public static ElementBoltEntity launch(RpgNpcEntity caster, LivingEntity target, Element element, float damage) {
        ServerLevel level = (ServerLevel) caster.level();
        ElementBoltEntity bolt = new ElementBoltEntity(ModEntities.ELEMENT_BOLT.get(), level);
        bolt.setOwner(caster);
        bolt.damage = damage;
        bolt.entityData.set(ELEMENT, (byte) element.ordinal());
        Vec3 aim = target.getBoundingBox().getCenter();
        Vec3 heading = aim.subtract(caster.getEyePosition()).normalize();
        Vec3 hand = caster.getEyePosition().add(heading.scale(.6)).add(0, -.35, 0);
        bolt.setPos(hand.x, hand.y - bolt.getBbHeight() / 2, hand.z);
        double power = caster.definition().rank().power();
        double flight = hand.distanceTo(aim) / element.speed();
        Vec3 moving = new Vec3(target.getX() - target.xo, 0, target.getZ() - target.zo);
        Vec3 lead = moving.lengthSqr() > 1 ? Vec3.ZERO : moving.scale(flight * Math.min(1, power / 8));
        Vec3 delta = aim.add(lead).subtract(hand).add(0, element.gravity() * flight * flight / 2, 0);
        bolt.shoot(delta.x, delta.y, delta.z, (float) element.speed(), (float) Math.max(0, 4 - power * .5));
        level.addFreshEntity(bolt);
        level.sendParticles(element.trail(), hand.x, hand.y, hand.z, 6, .12, .12, .12, .03);
        SpellUtil.sound(level, hand, element.castSound(), .55f, 1.25f);
        return bolt;
    }

    public Element element() { return Element.values()[Math.floorMod(entityData.get(ELEMENT), Element.values().length)]; }
    public float damage() { return damage; }

    @Override
    protected void defineSynchedData() { entityData.define(ELEMENT, (byte) 0); }

    @Override
    public void tick() {
        super.tick();
        Vec3 motion = getDeltaMovement();
        if (!level().isClientSide) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS && !ForgeEventFactory.onProjectileImpact(this, hit)) {
                setPos(hit.getLocation().x, hit.getLocation().y - getBbHeight() / 2, hit.getLocation().z);
                onHit(hit);
                return;
            }
            // Un projectile fige par le temps ne s'use pas.
            if (motion.lengthSqr() > 1e-4 && ++flown > LIFE) {
                discard();
                return;
            }
        } else {
            Vec3 at = position().add(0, getBbHeight() / 2, 0);
            for (int i = 0; i < 2; i++) {
                Vec3 back = at.subtract(motion.scale(random.nextDouble()));
                level().addParticle(element().trail(), back.x + random.nextGaussian() * .07, back.y + random.nextGaussian() * .07,
                        back.z + random.nextGaussian() * .07, motion.x * .08, motion.y * .08, motion.z * .08);
            }
        }
        setPos(position().add(motion));
        if (!isNoGravity()) setDeltaMovement(motion.x, motion.y - element().gravity(), motion.z);
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && target instanceof LivingEntity living && living != getOwner()
                && (!(getOwner() instanceof RpgNpcEntity npc) || npc.mayFight(living));
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!(hit.getEntity() instanceof LivingEntity target)) return;
        Entity owner = getOwner();
        Vec3 from = position().subtract(getDeltaMovement());
        if (target.hurt(damageSources().indirectMagic(this, owner), damage)) element().mark(owner, target, from, false);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level)) return;
        Vec3 at = hit.getLocation();
        Element element = element();
        level.sendParticles(element.trail(), at.x, at.y, at.z, 16, .22, .22, .22, .12);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, at.x, at.y, at.z, 5, .1, .1, .1, .25);
        SpellUtil.sound(level, at, element.hitSound(), element == Element.LIGHTNING ? .25f : .5f, 1.35f);
        discard();
    }
}
