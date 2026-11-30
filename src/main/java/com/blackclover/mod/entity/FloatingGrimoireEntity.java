package com.blackclover.mod.entity;

import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.registry.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Le grimoire qui flotte a cote de son porteur, comme dans l'anime. Il s'ouvre (pages qui tournent)
 * pendant la charge et le lancement des sorts. Modele Blockbench : geo/<attribut>_grimoire (ex. julius_grimoire).
 */
public class FloatingGrimoireEntity extends Entity implements GeoEntity {
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(FloatingGrimoireEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> OPEN_TICKS = SynchedEntityData.defineId(FloatingGrimoireEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> ATTRIBUTE = SynchedEntityData.defineId(FloatingGrimoireEntity.class, EntityDataSerializers.STRING);

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
    private static final RawAnimation OPEN = RawAnimation.begin().thenPlay("animation.open").thenLoop("animation.pages");
    private static final RawAnimation CLOSE = RawAnimation.begin().thenPlay("animation.close").thenLoop("animation.idle");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private boolean wasOpen;

    public FloatingGrimoireEntity(EntityType<? extends FloatingGrimoireEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static FloatingGrimoireEntity create(LivingEntity owner, MagicAttribute attribute) {
        FloatingGrimoireEntity e = new FloatingGrimoireEntity(ModEntities.FLOATING_GRIMOIRE.get(), owner.level());
        e.entityData.set(OWNER, owner.getId());
        e.entityData.set(ATTRIBUTE, attribute.id().toString());
        e.setPos(e.targetPos(owner, 1f));
        return e;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(OWNER, -1);
        entityData.define(OPEN_TICKS, 0);
        entityData.define(ATTRIBUTE, "");
    }

    public void openFor(int ticks) { entityData.set(OPEN_TICKS, Math.max(entityData.get(OPEN_TICKS), ticks)); }
    public boolean isOpen() { return entityData.get(OPEN_TICKS) > 0; }
    public int ownerId() { return entityData.get(OWNER); }

    public MagicAttribute attribute() {
        return MagicAttributes.get(ResourceLocation.tryParse(entityData.get(ATTRIBUTE)));
    }

    /** Nom du modele Blockbench (ex. "julius_grimoire"). */
    public String modelName() {
        MagicAttribute a = attribute();
        return a == null ? "julius_grimoire" : a.grimoireModel();
    }

    /** A cote de l'epaule droite du porteur, avec un leger flottement. */
    public Vec3 targetPos(LivingEntity owner, float partialTick) {
        float yaw = Mth.lerp(partialTick, owner.yBodyRotO, owner.yBodyRot) * Mth.DEG_TO_RAD;
        // Ouvert, le livre reste en dehors du visage et des sphères montrées dans les mains.
        double side = isOpen() ? 1.02 : 0.75;
        double back = isOpen() ? 0.06 : -0.2;
        double x = -Math.cos(yaw) * side - Math.sin(yaw) * back;
        double z = -Math.sin(yaw) * side + Math.cos(yaw) * back;
        double bob = Math.sin((tickCount + partialTick) * 0.1) * 0.08;
        Vec3 base = owner.getPosition(partialTick);
        return new Vec3(base.x + x, base.y + owner.getBbHeight() * 0.72 + bob, base.z + z);
    }

    @Override
    public void tick() {
        super.tick();
        Entity e = level().getEntity(ownerId());
        if (!(e instanceof LivingEntity owner) || !owner.isAlive()) {
            if (!level().isClientSide) discard();
            return;
        }
        Vec3 t = targetPos(owner, 1f);
        setPos(t.x, t.y, t.z);
        setYRot(owner.yBodyRot);
        int open = entityData.get(OPEN_TICKS);
        if (!level().isClientSide && open > 0) entityData.set(OPEN_TICKS, open - 1);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4, state -> {
            if (isOpen()) {
                wasOpen = true;
                state.setAnimation(OPEN);
            } else {
                // CLOSE enchaine sur la boucle idle : on peut le garder une fois le grimoire referme
                state.setAnimation(wasOpen ? CLOSE : IDLE);
            }
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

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
