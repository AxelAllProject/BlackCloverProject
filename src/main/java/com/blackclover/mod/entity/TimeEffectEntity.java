package com.blackclover.mod.entity;

import com.blackclover.mod.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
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
    private static final software.bernie.geckolib.core.animation.RawAnimation LOOP =
            software.bernie.geckolib.core.animation.RawAnimation.begin().thenPlay("animation.appear").thenLoop("animation.loop");
    private static final software.bernie.geckolib.core.animation.RawAnimation VANISH =
            software.bernie.geckolib.core.animation.RawAnimation.begin().thenPlayAndHold("animation.vanish");
    private final software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache geoCache =
            software.bernie.geckolib.util.GeckoLibUtil.createInstanceCache(this);

    /**
     * Modele Blockbench de ce type d'effet : geo/&lt;nom&gt;.geo.json, animations/&lt;nom&gt;.animation.json,
     * textures/entity/&lt;nom&gt;.png. Chaque modele a son jeu d'animations (voir registerControllers).
     */
    public String modelName() {
        return switch (kind()) {
            case STASIS_SPHERE, TIME_ORB -> "chrono_stasis_sphere";
            case GRIGORA_DIAL -> "grigora_dial";
            default -> "time_clock";
        };
    }

    /** Le modele de la sphere boucle sur « loop », les cadrans sur « spin » ou « rewind ». */
    public boolean loops() {
        return kind() == Kind.STASIS_SPHERE || kind() == Kind.TIME_ORB;
    }

    /** Les aiguilles reculent (rembobinage) ? */
    public boolean rewinds() {
        return kind() == Kind.REVERSAL_DIAL || kind() == Kind.ANASTASIS_DOME;
    }

    @Override
    public void registerControllers(software.bernie.geckolib.core.animation.AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new software.bernie.geckolib.core.animation.AnimationController<>(this, "main", 0, state -> {
            if (progress(0) > 0.9f) return state.setAndContinue(VANISH);
            if (loops()) return state.setAndContinue(LOOP);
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
        MANA_ZONE        // large cadran au sol : la Mana Zone ouverte
    }

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> LIFETIME = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ATTACHED = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> HEIGHT_OFFSET = SynchedEntityData.defineId(TimeEffectEntity.class, EntityDataSerializers.FLOAT);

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
        level.addFreshEntity(e);
        return e;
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
    }

    public Kind kind() {
        int k = entityData.get(KIND);
        Kind[] all = Kind.values();
        return k >= 0 && k < all.length ? all[k] : Kind.CAST_CIRCLE;
    }
    public float radius() { return entityData.get(RADIUS); }
    public int lifetime() { return entityData.get(LIFETIME); }
    public int attachedId() { return entityData.get(ATTACHED); }

    /** 0 au debut, 1 a la fin de la vie de l'effet. */
    public float progress(float partialTick) {
        return Math.min(1f, (tickCount + partialTick) / Math.max(1, lifetime()));
    }

    @Override
    public void tick() {
        super.tick();
        int id = attachedId();
        if (id >= 0) {
            Entity target = level().getEntity(id);
            if (target != null && target.isAlive()) {
                setPos(target.getX(), target.getY() + entityData.get(HEIGHT_OFFSET), target.getZ());
            } else if (!level().isClientSide) {
                discard();
                return;
            }
        }
        if (!level().isClientSide && tickCount >= lifetime()) discard();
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
