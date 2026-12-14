package com.blackclover.mod.entity;

import com.blackclover.mod.magic.SpellUtil;
import com.blackclover.mod.magic.named.ChainSpells;
import com.blackclover.mod.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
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
 * Projectile des PNJ nommes. Il reste d'abord dans la main du lanceur, le temps d'etre vu, puis vise la cible la ou elle
 * se trouve a cet instant : bouger au bon moment suffit. Comme tout projectile, il se fige, se renvoie et s'arrete au mur.
 */
public final class NamedBoltEntity extends Projectile {
    /** Forme du projectile : annonce et duree de vol en ticks, vitesse en blocs par tick. */
    public enum Kind {
        /** Chaine de Revchi : elle reste accrochee un instant a ce qu'elle touche. */
        CHAIN(11, 11, 1.2);

        private final int windup, flight;
        private final double speed;

        Kind(int windup, int flight, double speed) {
            this.windup = windup;
            this.flight = flight;
            this.speed = speed;
        }

        public int windup() { return windup; }
    }

    /** Ticks pendant lesquels le projectile reste visible une fois arrive. */
    private static final int HOLD = 9;
    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(NamedBoltEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> CASTER = SynchedEntityData.defineId(NamedBoltEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> HELD = SynchedEntityData.defineId(NamedBoltEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> LOOSE = SynchedEntityData.defineId(NamedBoltEntity.class, EntityDataSerializers.BOOLEAN);

    private LivingEntity target;
    private float damage;
    private int flown, held;

    public NamedBoltEntity(EntityType<? extends NamedBoltEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    public static boolean launch(RpgNpcEntity caster, LivingEntity target, Kind kind, float damage) {
        NamedBoltEntity bolt = new NamedBoltEntity(ModEntities.NAMED_BOLT.get(), caster.level());
        bolt.setOwner(caster);
        bolt.target = target;
        bolt.damage = damage;
        bolt.entityData.set(KIND, (byte) kind.ordinal());
        bolt.entityData.set(CASTER, caster.getId());
        bolt.toHand(caster);
        caster.level().addFreshEntity(bolt);
        SpellUtil.sound((ServerLevel) caster.level(), bolt.position(), SoundEvents.CHAIN_STEP, 1, .7f);
        return true;
    }

    public Kind kind() { return Kind.values()[Math.floorMod(entityData.get(KIND), Kind.values().length)]; }
    /** Lanceur, cote client compris ; null s'il n'est plus la. */
    public LivingEntity caster() { return level().getEntity(entityData.get(CASTER)) instanceof LivingEntity living ? living : null; }
    /** Encore dans la main du lanceur. */
    public boolean winding() { return !entityData.get(LOOSE); }
    /** Cible accrochee, ou null. */
    public Entity held() { return entityData.get(HELD) < 0 ? null : level().getEntity(entityData.get(HELD)); }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, (byte) 0);
        entityData.define(CASTER, -1);
        entityData.define(HELD, -1);
        entityData.define(LOOSE, false);
    }

    private void toHand(LivingEntity caster) {
        Vec3 hand = NamedMageEntity.hand(caster, 1);
        setPos(hand.x, hand.y - getBbHeight() / 2, hand.z);
    }

    @Override
    public void tick() {
        super.tick();
        LivingEntity caster = caster();
        if (winding()) {
            if (caster != null) toHand(caster);
            if (!(level() instanceof ServerLevel level)) return;
            if (caster == null || !caster.isAlive() || target == null || !target.isAlive()) discard();
            else if (tickCount >= kind().windup()) loose(level);
            return;
        }
        if (held > 0) {
            Entity caught = held();
            if (caught != null) setPos(caught.getX(), caught.getY(.55), caught.getZ());
            if (++held > HOLD || caster == null || !caster.isAlive()) discard();
            return;
        }
        Vec3 motion = getDeltaMovement();
        if (!level().isClientSide) {
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS && !ForgeEventFactory.onProjectileImpact(this, hit)) {
                setPos(hit.getLocation());
                onHit(hit);
                return;
            }
            if (motion.lengthSqr() > 1e-4 && ++flown > kind().flight) {
                discard();
                return;
            }
        }
        setPos(position().add(motion));
    }

    private void loose(ServerLevel level) {
        Vec3 from = position().add(0, getBbHeight() / 2, 0);
        Vec3 heading = target.getBoundingBox().getCenter().subtract(from).normalize();
        setDeltaMovement(heading.scale(kind().speed));
        entityData.set(LOOSE, true);
        hasImpulse = true;
        SpellUtil.sound(level, from, SoundEvents.TRIDENT_THROW, .8f, .8f);
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return super.canHitEntity(entity) && entity instanceof LivingEntity living && living != getOwner()
                && (!(getOwner() instanceof RpgNpcEntity npc) || npc.mayFight(living));
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!(hit.getEntity() instanceof LivingEntity living)
                || !living.hurt(damageSources().indirectMagic(this, getOwner()), damage)) return;
        entityData.set(HELD, living.getId());
        if (getOwner() instanceof RpgNpcEntity npc) ChainSpells.grab(npc, living);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level)) return;
        Vec3 at = hit.getLocation();
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 10, .15, .15, .15, .3);
        SpellUtil.sound(level, at, SoundEvents.CHAIN_HIT, 1.2f, .75f);
        setDeltaMovement(Vec3.ZERO);
        held = 1;
    }
}
