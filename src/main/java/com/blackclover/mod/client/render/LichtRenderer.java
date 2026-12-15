package com.blackclover.mod.client.render;

import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.registry.ModEntities;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoReplacedEntity;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Licht, l'elfe a l'epee : modele GeckoLib {@code licht_player} ({@code blockbench/licht.bbmodel}) a la place du skin
 * vanilla. Clips {@code idle}, {@code walk}, {@code air}, {@code dash} ; la melee commune passe par
 * {@link GeoCombatPose} (rig de Lucifero : bras et jambes nommes du bon cote, mains nues). L'epee tenue est l'objet de
 * sa fiche, dessine dans la main ; la lame portee au dos ne s'affiche que les mains vides.
 * Licht est retire du jeu (docs/gameplay/PROGRESSION.md, section 9) : ce rendu sert a son retour au chapitre 9.
 */
public final class LichtRenderer extends GeoReplacedEntityRenderer<RpgNpcEntity, LichtRenderer.Body> {
    static final String MODEL = "licht_player";
    private static final CharacterStyles.Style STYLE = CharacterStyles.of(MODEL);

    public LichtRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(), new Body());
        addRenderLayer(new HeldItems(this));
    }

    @Override
    public void preRender(PoseStack pose, Body body, BakedGeoModel model, MultiBufferSource buffers,
                          com.mojang.blaze3d.vertex.VertexConsumer buffer, boolean isReRender, float partialTick, int light,
                          int overlay, float red, float green, float blue, float alpha) {
        super.preRender(pose, body, model, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
        model.getBone("sword").ifPresent(sword -> sword.setHidden(!currentEntity.getMainHandItem().isEmpty()));
    }

    private static final class Model extends BCGeoModel<Body> {
        Model() { super(MODEL, "entity", true); }

        @Override
        public void setCustomAnimations(Body body, long instanceId, AnimationState<Body> state) {
            super.setCustomAnimations(body, instanceId, state);
            if (state.getData(DataTickets.ENTITY) instanceof RpgNpcEntity licht) {
                CharacterPlayerRenderer.Model.pose(getAnimationProcessor(), licht, state.getPartialTick(), STYLE);
            }
        }
    }

    /** Un seul objet anime ; GeckoLib garde un etat par entite. */
    public static final class Body implements GeoReplacedEntity {
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        @Override
        public EntityType<?> getReplacingEntityType() { return ModEntities.LICHT.get(); }

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>(this, "main", 4, state ->
                    state.getData(DataTickets.ENTITY) instanceof RpgNpcEntity licht
                            ? CharacterPlayerRenderer.Body.animate(state, licht, false) : PlayState.STOP));
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }

    /** L'epee de sa fiche dans la main droite, l'objet de la main gauche dans l'autre. */
    private static final class HeldItems extends BlockAndItemGeoLayer<Body> {
        private final LichtRenderer owner;

        HeldItems(LichtRenderer owner) {
            super(owner);
            this.owner = owner;
        }

        @Override
        protected ItemStack getStackForBone(GeoBone bone, Body body) {
            if (bone.getName().equals(STYLE.rig().armRight())) return owner.currentEntity.getMainHandItem();
            return bone.getName().equals(STYLE.rig().armLeft()) ? owner.currentEntity.getOffhandItem() : null;
        }

        @Override
        protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, Body body) {
            return bone.getName().equals(STYLE.rig().armRight()) ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                    : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        }

        /**
         * {@link GeoReplacedEntityRenderer} passe aux calques la matrice de l'os deja tournee ; la version de GeckoLib la
         * tourne une seconde fois, et l'objet quittait la main des que le bras bougeait. Seul le pivot reste a rejoindre.
         */
        @Override
        public void renderForBone(PoseStack pose, Body body, GeoBone bone, net.minecraft.client.renderer.RenderType type,
                                  MultiBufferSource buffers, com.mojang.blaze3d.vertex.VertexConsumer buffer, float partialTick,
                                  int light, int overlay) {
            ItemStack stack = getStackForBone(bone, body);
            if (stack == null || stack.isEmpty()) return;
            pose.pushPose();
            software.bernie.geckolib.util.RenderUtils.translateToPivotPoint(pose, bone);
            renderStackForBone(pose, bone, stack, body, buffers, partialTick, light, overlay);
            pose.popPose();
            buffers.getBuffer(type);
        }

        @Override
        protected void renderStackForBone(PoseStack pose, GeoBone bone, ItemStack stack, Body body, MultiBufferSource buffers,
                                          float partialTick, int light, int overlay) {
            boolean right = bone.getName().equals(STYLE.rig().armRight());
            pose.translate((right ? 1.2 : -1.2) / 16, -11 / 16f, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            super.renderStackForBone(pose, bone, stack, body, buffers, partialTick, light, OverlayTexture.NO_OVERLAY);
        }
    }
}
