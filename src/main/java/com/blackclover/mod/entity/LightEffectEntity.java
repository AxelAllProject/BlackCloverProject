package com.blackclover.mod.entity;

import com.blackclover.mod.magic.light.LightForm;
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
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Entite purement visuelle des sorts de lumiere de Patry. Elle porte un des six modeles Blockbench
 * nommes comme l'identifiant du sort (geo/&lt;sort&gt;.geo.json, textures/entity/&lt;sort&gt;.png) et
 * s'efface au bout de sa duree de vie. Le serveur garde l'autorite : degats et collisions restent
 * dans {@link com.blackclover.mod.magic.light.LightCombat}, cette entite ne fait que s'afficher.
 *
 * <p>Les modeles pointent vers -Z. La rotation de l'entite reste nulle : le rendu oriente le modele
 * avec la direction synchronisee, pour viser aussi vers le haut et vers le bas.</p>
 */
public class LightEffectEntity extends Entity implements GeoEntity {
    /** Un modele par technique de {@code LightMagic}. */
    public enum Form {
        SWORD("light_sword_of_judgment"),
        WHIP("bright_judgment_whip"),
        FLASH("heaven_splitting_flash"),
        SHAFT("light_shaft_of_divine_punishment"),
        HEAL("healing_ray_of_light"),
        ARROW("arrows_of_judgment");

        private final String model;

        Form(String model) { this.model = model; }

        public String model() { return model; }
    }

    private static final EntityDataAccessor<Integer> FORM =
            SynchedEntityData.defineId(LightEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SCALE =
            SynchedEntityData.defineId(LightEffectEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> STRETCH =
            SynchedEntityData.defineId(LightEffectEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> LIFETIME =
            SynchedEntityData.defineId(LightEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> AIM_X =
            SynchedEntityData.defineId(LightEffectEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> AIM_Y =
            SynchedEntityData.defineId(LightEffectEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> AIM_Z =
            SynchedEntityData.defineId(LightEffectEntity.class, EntityDataSerializers.FLOAT);

    /** {@link LightForm} du lanceur : couleurs de l'effet. */
    private static final EntityDataAccessor<Byte> LOOK =
            SynchedEntityData.defineId(LightEffectEntity.class, EntityDataSerializers.BYTE);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public LightEffectEntity(EntityType<? extends LightEffectEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    /** Fait apparaitre un modele a `at`, tourne vers `heading`, pour `lifetime` ticks ; renvoie l'effet (null cote client). */
    public static LightEffectEntity spawn(Level level, Form form, Vec3 at, Vec3 heading,
                                          float scale, float stretch, int lifetime) {
        return spawn(level, form, at, heading, scale, stretch, lifetime, LightForm.BASE);
    }

    public static LightEffectEntity spawn(Level level, Form form, Vec3 at, Vec3 heading,
                                          float scale, float stretch, int lifetime, LightForm look) {
        if (level.isClientSide) return null;
        LightEffectEntity effect = new LightEffectEntity(ModEntities.LIGHT_EFFECT.get(), level);
        effect.setPos(at.x, at.y, at.z);
        effect.entityData.set(FORM, form.ordinal());
        effect.entityData.set(LOOK, (byte) look.ordinal());
        effect.entityData.set(SCALE, scale);
        effect.entityData.set(STRETCH, stretch);
        effect.entityData.set(LIFETIME, Math.max(1, lifetime));
        Vec3 aim = heading.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : heading.normalize();
        effect.entityData.set(AIM_X, (float) aim.x);
        effect.entityData.set(AIM_Y, (float) aim.y);
        effect.entityData.set(AIM_Z, (float) aim.z);
        level.addFreshEntity(effect);
        return effect;
    }

    /** Longueur du modele en blocs, pour etirer une lame ou un rayon jusqu'a sa portee reelle. */
    public static float stretchTo(Form form, double blocks) {
        return (float) Math.max(.2, blocks / modelLength(form));
    }

    /** Longueur en blocs d'un modele a l'etirement 1 : le rendu client en deduit la portee affichee. */
    public static double modelLength(Form form) {
        return switch (form) {
            case SWORD -> 1.9;
            case WHIP -> 2.6;
            case SHAFT -> 4.15;
            case ARROW -> 1.2;
            default -> 1;
        };
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(FORM, 0);
        entityData.define(LOOK, (byte) 0);
        entityData.define(SCALE, 1f);
        entityData.define(STRETCH, 1f);
        entityData.define(LIFETIME, 20);
        entityData.define(AIM_X, 0f);
        entityData.define(AIM_Y, 0f);
        entityData.define(AIM_Z, 1f);
    }

    public Form form() {
        Form[] all = Form.values();
        int index = entityData.get(FORM);
        return index >= 0 && index < all.length ? all[index] : Form.SWORD;
    }

    public LightForm look() { return LightForm.byOrdinal(entityData.get(LOOK)); }

    public String modelName() { return form().model(); }

    public float scale() { return entityData.get(SCALE); }

    public float stretch() { return entityData.get(STRETCH); }

    public int lifetime() { return entityData.get(LIFETIME); }

    public Vec3 heading() {
        return new Vec3(entityData.get(AIM_X), entityData.get(AIM_Y), entityData.get(AIM_Z));
    }

    /** 0 a l'apparition, 1 a la disparition. */
    public float progress(float partialTick) {
        return Math.min(1f, (tickCount + partialTick) / Math.max(1, lifetime()));
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount >= lifetime()) discard();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        float reach = 2 + scale() * stretch() * 6;
        return getBoundingBox().inflate(reach, reach, reach);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128 * 128;
    }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
