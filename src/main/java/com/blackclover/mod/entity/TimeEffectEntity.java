package com.blackclover.mod.entity;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.item.GrimoireItem;
import com.blackclover.mod.registry.ModEntities;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/**
 * Entite purement visuelle des sorts de temps : cadran d'horloge, sphere de Chrono Stasis, dome de Chrono Anastasis...
 * Elle peut suivre une autre entite (attachedId) et disparait au bout de sa duree de vie.
 * Le rendu est fait par TimeEffectRenderer (sera remplace/complete par les modeles Blockbench).
 */
public class TimeEffectEntity extends Entity implements software.bernie.geckolib.animatable.GeoEntity {
    private static final software.bernie.geckolib.core.animation.RawAnimation SPIN =
            software.bernie.geckolib.core.animation.RawAnimation.begin().thenPlay("animation.appear").thenLoop("animation.spin");
    private static final software.bernie.geckolib.core.animation.RawAnimation REWIND =
            software.bernie.geckolib.core.animation.RawAnimation.begin().thenPlay("animation.appear").thenLoop("animation.rewind");
    private static final software.bernie.geckolib.core.animation.RawAnimation VANISH =
            software.bernie.geckolib.core.animation.RawAnimation.begin().thenPlayAndHold("animation.vanish");
    private final software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache geoCache =
            software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);

    /**
     * Modele Blockbench de ce type d'effet : geo/&lt;nom&gt;.geo.json, animations/&lt;nom&gt;.animation.json,
     * textures/entity/&lt;nom&gt;.png. Chaque modele a son jeu d'animations (voir registerControllers).
     */
    public String modelName() {
        return "grigora_dial";
    }

    /** Les aiguilles reculent (rembobinage) ? */
    public boolean rewinds() {
        return kind() == Kind.REVERSAL_DIAL || kind() == Kind.ANASTASIS_DOME;
    }

    @Override
    public void registerControllers(software.bernie.geckolib.core.animation.AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new software.bernie.geckolib.core.animation.AnimationController<>(this, "main", 0, state -> {
            if (progress(0) > 0.9f) return state.setAndContinue(VANISH);
            return state.setAndContinue(rewinds() ? REWIND : SPIN);
        }));
    }

    @Override
    public software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    public enum Kind {
        STASIS_SPHERE,   // sphere a anneau de chiffres romains autour d'une cible figee
        GRIGORA_DIAL,    // cadran au sol sous Julius pendant Chrono Stasis Grigora
        CAST_CIRCLE,     // cercle magique vertical devant le lanceur
        AGING_DIAL,      // cadran qui tourne tres vite au-dessus de la cible
        REVERSAL_DIAL,   // cadran dont les aiguilles reculent (Inversion temporelle)
        ANASTASIS_DOME,  // grand cadran au sol + dome (Chrono Anastasis)
        ULTIMATE_CLOCK,  // horloge colossale dans le ciel (ultime)
        TIME_ORB,        // sphere de temps condense en vol (une par main)
        MANA_ZONE,       // [inutilise depuis le retrait de la Mana Zone ; garde l'ordre des valeurs synchronisees]
        OFFENSIVE_ORB,
        CHRONO_IMPACT,
        CHRONO_BURST,
        CHRONO_CATACLYSM,
        STOP_DIAL,
        CHRONO_CHARGE,
        HELD_MAIN_ORB,
        HELD_OFF_ORB
    }

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> LIFETIME = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ATTACHED = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> HEIGHT_OFFSET = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> SPAWN_TICK = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.INT);
    private Vec3 lastTrailPosition;
    private Vec3 visualFlightHeading = new Vec3(0, 0, 1);
    private boolean impactParticlesStarted;

    public TimeEffectEntity(EntityType<? extends TimeEffectEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public static TimeEffectEntity spawn(Level level, Kind kind, double x, double y, double z, float radius, int lifetime) {
        TimeEffectEntity e = new TimeEffectEntity(ModEntities.TIME_EFFECT.get(), level);
        e.setPos(x, y, z);
        e.entityData.set(KIND, kind.ordinal());
        e.entityData.set(RADIUS, radius);
        e.entityData.set(LIFETIME, lifetime);
        e.entityData.set(SPAWN_TICK, (int) level.getGameTime());
        level.addFreshEntity(e);
        return e;
    }

    public static void holdOrb(ServerPlayer holder, InteractionHand hand, float radius, int chargeTicks) {
        Kind kind = hand == InteractionHand.MAIN_HAND ? Kind.HELD_MAIN_ORB : Kind.HELD_OFF_ORB;
        TimeEffectEntity orb = new TimeEffectEntity(ModEntities.TIME_EFFECT.get(), holder.level());
        orb.entityData.set(KIND, kind.ordinal());
        orb.entityData.set(RADIUS, radius);
        orb.entityData.set(LIFETIME, chargeTicks);
        orb.entityData.set(SPAWN_TICK, (int) holder.level().getGameTime());
        orb.attachTo(holder, 0.9f);
        holder.level().addFreshEntity(orb);
    }

    public boolean isHeldOrb() {
        return kind() == Kind.HELD_MAIN_ORB || kind() == Kind.HELD_OFF_ORB;
    }

    /** Fait suivre une entite (la sphere suit la cible figee, le cadran suit Julius...). */
    public TimeEffectEntity attachTo(Entity target, float heightOffset) {
        entityData.set(ATTACHED, target.getId());
        entityData.set(HEIGHT_OFFSET, heightOffset);
        setPos(target.getX(), target.getY() + heightOffset, target.getZ());
        return this;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, 0);
        entityData.define(RADIUS, 1f);
        entityData.define(LIFETIME, 40);
        entityData.define(ATTACHED, -1);
        entityData.define(HEIGHT_OFFSET, 0f);
        entityData.define(SPAWN_TICK, Integer.MIN_VALUE);
    }

    public Kind kind() {
        int k = entityData.get(KIND);
        Kind[] all = Kind.values();
        return k >= 0 && k < all.length ? all[k] : Kind.CAST_CIRCLE;
    }
    public float radius() { return entityData.get(RADIUS); }
    public int lifetime() { return entityData.get(LIFETIME); }
    public void extendLifetime(int ticks) { entityData.set(LIFETIME, lifetime() + ticks); }
    public int attachedId() { return entityData.get(ATTACHED); }
    public Vec3 visualFlightHeading() { return visualFlightHeading; }

    /** 0 au debut, 1 a la fin de la vie de l'effet. */
    public float progress(float partialTick) {
        return Math.min(1f, (visualAge() + partialTick) / Math.max(1, lifetime()));
    }

    private int visualAge() {
        int spawn = entityData.get(SPAWN_TICK);
        return spawn == Integer.MIN_VALUE ? tickCount : Math.max(0, (int) level().getGameTime() - spawn);
    }

    @Override
    public void tick() {
        super.tick();
        int id = attachedId();
        if (id >= 0) {
            Entity target = level().getEntity(id);
            if (target != null && target.isAlive()) {
                if (!level().isClientSide && isHeldOrb() && !matchesCharge(target)) {
                    discard();
                    return;
                }
                setPos(target.getX(), target.getY() + entityData.get(HEIGHT_OFFSET), target.getZ());
            } else if (!level().isClientSide) {
                discard();
                return;
            }
        }
        if (!level().isClientSide && !isHeldOrb() && tickCount >= lifetime()) discard();
        if (level().isClientSide) {
            switch (kind()) {
                case OFFENSIVE_ORB -> emitTrail();
                case CHRONO_IMPACT, CHRONO_BURST, CHRONO_CATACLYSM -> emitImpactParticles();
                default -> {}
            }
        }
    }

    private boolean matchesCharge(Entity target) {
        return target instanceof ServerPlayer player && ManaCapability.get(player).map(data ->
                data.isCharging() && (int) data.chargeStart() == entityData.get(SPAWN_TICK)
                        && data.chargeSpell() == data.selected()
                        && GrimoireItem.hasOwnGrimoire(player, data.attributeId())).orElse(false);
    }

    private void emitTrail() {
        Vec3 now = position();
        Vec3 before = lastTrailPosition;
        lastTrailPosition = now;
        if (before == null || now.distanceToSqr(before) < 0.05 || now.distanceToSqr(before) > 64) return;
        visualFlightHeading = now.subtract(before).normalize();
        int points = (int) Math.round(3 * BCConfig.PARTICLE_INTENSITY.get());
        for (int i = 0; i < points; i++) {
            Vec3 point = before.lerp(now, (i + 0.5) / points);
            level().addParticle(ModParticles.CHRONO_STREAK.get(), point.x, point.y, point.z,
                    random.nextGaussian() * 0.04, random.nextGaussian() * 0.04, random.nextGaussian() * 0.04);
        }
    }

    private void emitImpactParticles() {
        if (impactParticlesStarted) return;
        impactParticlesStarted = true;
        if (visualAge() > 6) return;
        boolean massive = kind() == Kind.CHRONO_CATACLYSM;
        int count = (int) Math.round((massive ? 85 : kind() == Kind.CHRONO_BURST ? 40 : 25)
                * BCConfig.PARTICLE_INTENSITY.get());
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double speed = (0.15 + random.nextDouble() * 0.26) * Math.min(3, 0.4 + radius() * 0.14);
            level().addParticle(i % 3 == 0 ? ModParticles.CHRONO_STREAK.get() : ModParticles.CHRONO_FRAGMENT.get(),
                    getX(), getY() + 0.15, getZ(), Math.cos(angle) * speed,
                    (0.08 + random.nextDouble() * 0.24) * (massive ? 2.4 : 1), Math.sin(angle) * speed);
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        float r = radius() + 2;
        return getBoundingBox().inflate(r, r, r);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        double d = 96 + radius() * 4;
        return distance < d * d;
    }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
