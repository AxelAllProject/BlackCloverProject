package com.blackclover.mod.entity;

import com.blackclover.mod.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Entite purement visuelle des tenebres. Comme {@link LightEffectEntity}, elle n'a ni collision ni degat,
 * n'est pas sauvegardee et ne tourne pas : le rendu oriente le modele avec la direction synchronisee.
 */
public class DarkEffectEntity extends Entity implements GeoEntity, DarkVisual {
    private static final EntityDataAccessor<Integer> FORM = SynchedEntityData.defineId(DarkEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LIFETIME = SynchedEntityData.defineId(DarkEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ANCHOR = SynchedEntityData.defineId(DarkEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(DarkEffectEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(DarkEffectEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DISTANCE = SynchedEntityData.defineId(DarkEffectEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> HEADING = SynchedEntityData.defineId(DarkEffectEntity.class, EntityDataSerializers.VECTOR3);

    private static final int CLOSE_TICKS = 8;
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
    private static final RawAnimation SLASH = RawAnimation.begin().thenPlay("animation.slash").thenLoop("animation.idle");
    private static final RawAnimation OPEN = RawAnimation.begin().thenPlay("animation.open").thenLoop("animation.idle");
    private static final RawAnimation CLOSE = RawAnimation.begin().thenPlayAndHold("animation.close");
    private static final RawAnimation BURST = RawAnimation.begin().thenPlayAndHold("animation.burst");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public DarkEffectEntity(EntityType<? extends DarkEffectEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public static DarkEffectEntity spawn(ServerLevel level, Form form, Vec3 at, Vec3 heading, float scale, int lifetime) {
        DarkEffectEntity effect = new DarkEffectEntity(ModEntities.DARK_EFFECT.get(), level);
        effect.setPos(at.x, at.y, at.z);
        effect.entityData.set(FORM, form.ordinal());
        effect.entityData.set(SCALE, scale);
        effect.entityData.set(LIFETIME, Math.max(1, lifetime));
        Vec3 aim = heading.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : heading.normalize();
        effect.entityData.set(HEADING, aim.toVector3f());
        level.addFreshEntity(effect);
        return effect;
    }

    /** Defilement du modele ; l'entite reste a son origine. */
    public DarkEffectEntity scroll(float speed, float distance) {
        entityData.set(SPEED, speed);
        entityData.set(DISTANCE, distance);
        return this;
    }

    public DarkEffectEntity anchor(Entity owner) {
        entityData.set(ANCHOR, owner.getId());
        return this;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(FORM, 0);
        entityData.define(LIFETIME, 20);
        entityData.define(ANCHOR, -1);
        entityData.define(SCALE, 1f);
        entityData.define(SPEED, 0f);
        entityData.define(DISTANCE, 0f);
        entityData.define(HEADING, new Vector3f(0, 0, 1));
    }

    @Override
    public Form form() {
        Form[] all = Form.values();
        int index = entityData.get(FORM);
        return index >= 0 && index < all.length ? all[index] : Form.TRAIL;
    }

    @Override public float scale() { return entityData.get(SCALE); }
    @Override public Vec3 heading() { return new Vec3(entityData.get(HEADING)); }
    @Override public float roll() { return 0; }
    @Override public float speed() { return entityData.get(SPEED); }
    @Override public float distance() { return entityData.get(DISTANCE); }
    @Override public int anchorId() { return entityData.get(ANCHOR); }
    @Override public int lifetime() { return entityData.get(LIFETIME); }

    @Override
    public void tick() {
        super.tick();
        // La Lune suit son porteur pour rester dans des chunks actifs et suivie par les bons clients.
        Entity owner = anchorId() < 0 ? null : level().getEntity(anchorId());
        if (owner != null) setPos(owner.getX(), owner.getY(), owner.getZ());
        if (!level().isClientSide && tickCount >= lifetime()) discard();
    }

    @Override
    public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2 + scale() * 4 + distance()); }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) { return distance < 128 * 128; }

    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 0, state -> state.setAndContinue(switch (form()) {
            case TRAIL -> SLASH;
            // Une fente breve n'a pas la place de se refermer : elle s'ouvre puis disparait.
            case RIFT -> lifetime() > 2 * CLOSE_TICKS && tickCount >= lifetime() - CLOSE_TICKS ? CLOSE : OPEN;
            case SPHERE, MOON -> IDLE;
            case BURST -> BURST;
        })));
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
