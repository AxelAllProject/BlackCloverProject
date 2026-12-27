package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CharacterClips;
import com.blackclover.mod.client.ClientForms;
import com.blackclover.mod.client.ClientFrozen;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.RunPoses;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.animatable.GeoReplacedEntity;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationProcessor;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashMap;
import java.util.Map;

/**
 * Corps GeckoLib a la place du skin d'un joueur, pour tout personnage et toute forme : le modele vient de la forme en
 * cours ({@link ClientForms}), sinon du personnage ({@link CharacterStyles#base}). Le modele fournit les clips
 * {@code idle}, {@code walk}, {@code air}, {@code dash} et ceux des sorts ({@link CharacterClips}) ; la melee commune
 * passe par {@link GeoCombatPose}. Il passe avant les rendus propres a Yami et a Lucifero, qu'une forme peut remplacer.
 */
public final class CharacterPlayerRenderer extends GeoReplacedEntityRenderer<AbstractClientPlayer, CharacterPlayerRenderer.Body> {
    private static CharacterPlayerRenderer instance;
    /** Modele du joueur en cours de rendu : l'objet anime est commun a tous. */
    private static String current = "";

    private CharacterPlayerRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(), new Body());
        addRenderLayer(new HeldItems(this));
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            public void render(PoseStack pose, Body body, BakedGeoModel model, RenderType type, MultiBufferSource buffers,
                               VertexConsumer buffer, float partialTick, int light, int overlay) {
                if (style().glow()) super.render(pose, body, model, type, buffers, buffer, partialTick, light, overlay);
            }
        });
    }

    /** Modele qui remplace ce joueur a cet instant, ou null : son skin, ou un autre rendu, le dessine. */
    public static String model(Player player) {
        if (instance == null || player.isSpectator()) return null;
        String model = ClientForms.model(player.getId(), CharacterStyles.base(player));
        // Les formes de Lucifero gardent son propre rendu et ses clips de sort (LuciferoPlayerRenderer).
        return model != null && model.startsWith("lucifero") ? null : model;
    }

    private static CharacterStyles.Style style() { return CharacterStyles.of(current); }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void create(EntityRenderersEvent.AddLayers event) {
            instance = new CharacterPlayerRenderer(event.getContext());
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class Events {
        @SubscribeEvent(priority = EventPriority.LOW)
        public static void replace(RenderPlayerEvent.Pre event) {
            if (!(event.getEntity() instanceof AbstractClientPlayer player)) return;
            String model = model(player);
            if (model == null) return;
            event.setCanceled(true);
            current = model;
            float scale = style().scale();
            instance.withScale(scale);
            MultiBufferSource buffers = event.getMultiBufferSource();
            if (ClientFrozen.isFrozen(player.getId())) buffers = new FrozenTintBufferSource(buffers);
            float yaw = Mth.lerp(event.getPartialTick(), player.yRotO, player.getYRot());
            instance.render(player, yaw, event.getPartialTick(), event.getPoseStack(), buffers, event.getPackedLight());
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class Hands {
        @SubscribeEvent
        public static void arm(RenderArmEvent event) {
            String model = model(event.getPlayer());
            if (model != null && instance.drawArm(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(),
                    event.getArm(), model)) event.setCanceled(true);
        }
    }

    /**
     * Main de premiere personne dessinee hors de {@link RenderArmEvent} (poing ou lame en plein coup) : le bras du modele
     * du personnage, ou celui du skin s'il n'en a pas.
     */
    public static void drawHand(net.minecraft.client.renderer.entity.player.PlayerRenderer renderer, PoseStack pose,
                                MultiBufferSource buffers, int light, net.minecraft.client.player.AbstractClientPlayer player, HumanoidArm side) {
        String model = model(player);
        if (model != null && instance.drawArm(pose, buffers, light, side, model)) return;
        if (side == HumanoidArm.RIGHT) renderer.renderRightHand(pose, buffers, light, player);
        else renderer.renderLeftHand(pose, buffers, light, player);
    }

    /**
     * Un etat d'animation par joueur et par modele : les files d'animation de GeckoLib gardent les os du modele pour
     * lequel elles ont ete faites, et une forme change de modele en plein clip.
     */
    @Override
    public long getInstanceId(Body body) {
        return currentEntity.getId() | (long) current.hashCode() << 32;
    }

    @Override
    public void preRender(PoseStack pose, Body body, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer,
                          boolean isReRender, float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
        super.preRender(pose, body, model, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
        style().dress().apply(currentEntity, name -> model.getBone(name).orElse(null));
    }

    /** Nage et elytres : memes bascules que le rendu vanilla du joueur. */
    @Override
    protected void applyRotations(Body body, PoseStack pose, float age, float yaw, float partialTick) {
        super.applyRotations(body, pose, age, yaw, partialTick);
        AbstractClientPlayer player = currentEntity;
        float swim = player.getSwimAmount(partialTick);
        if (player.isFallFlying()) {
            float ticks = player.getFallFlyingTicks() + partialTick;
            if (!player.isAutoSpinAttack()) {
                pose.mulPose(Axis.XP.rotationDegrees(Mth.clamp(ticks * ticks / 100, 0, 1) * (-90 - player.getXRot())));
            }
        } else if (swim > 0) {
            float pitch = player.isInWater() ? -90 - player.getXRot() : -90;
            pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(swim, 0, pitch)));
            if (player.isVisuallySwimming()) pose.translate(0, -1, .3);
        }
    }

    /** Un seul objet anime pour tous les joueurs ; GeckoLib garde un etat par {@link #getInstanceId}. */
    public static final class Body implements GeoReplacedEntity {
        private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
        private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
        private static final RawAnimation AIR = RawAnimation.begin().thenLoop("animation.air");
        private static final RawAnimation DASH = RawAnimation.begin().thenPlayAndHold("animation.dash");
        private static final Map<String, RawAnimation> SPELLS = new HashMap<>();
        private static final Map<Integer, Integer> STARTED = new HashMap<>();

        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        @Override
        public EntityType<?> getReplacingEntityType() { return EntityType.PLAYER; }

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>(this, "main", 4, state ->
                    state.getData(DataTickets.ENTITY) instanceof Player player
                            ? animate(state, player, EpicFightMobilityRenderer.dashing(player)) : PlayState.STOP));
        }

        /** Clip de ce corps a cet instant, pour un joueur comme pour un PNJ dessine avec les memes modeles. */
        static <T extends GeoAnimatable> PlayState animate(AnimationState<T> state, LivingEntity player, boolean dashing) {
            AnimationController<T> controller = state.getController();
            CharacterClips.Frame frame = CharacterClips.frame(player.getId(), state.getPartialTick());
            if (frame != null) {
                controller.transitionLength(0);
                controller.setAnimationSpeed(frame.pace());
                if (STARTED.size() > 64) STARTED.clear();
                Integer previous = STARTED.put(player.getId(), frame.serial());
                if (previous == null || previous != frame.serial()) controller.forceAnimationReset();
                return state.setAndContinue(SPELLS.computeIfAbsent(frame.clip(),
                        name -> RawAnimation.begin().thenPlayAndHold("animation." + name)));
            }
            controller.transitionLength(4);
            controller.setAnimationSpeed(1);
            if (dashing) return state.setAndContinue(DASH);
            if (!player.onGround() && !player.isPassenger() && !player.isInWater() && !player.onClimbable()) {
                return state.setAndContinue(AIR);
            }
            return state.setAndContinue(state.getLimbSwingAmount() > .1f && !player.isPassenger() ? WALK : IDLE);
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }

    /** Objets tenus ; une forme qui porte son arme cache celui de la main principale. */
    private static final class HeldItems extends BlockAndItemGeoLayer<Body> {
        private final CharacterPlayerRenderer owner;

        HeldItems(CharacterPlayerRenderer owner) {
            super(owner);
            this.owner = owner;
        }

        @Override
        protected ItemStack getStackForBone(GeoBone bone, Body body) {
            Player player = owner.currentEntity;
            var rig = style().rig();
            if (bone.getName().equals(rig.armRight())) {
                var form = ClientForms.active(player.getId());
                return form != null && form.style() != null ? null : player.getMainHandItem();
            }
            return bone.getName().equals(rig.armLeft()) ? player.getOffhandItem() : null;
        }

        @Override
        protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, Body body) {
            return bone.getName().equals(style().rig().armRight()) ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                    : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        }

        @Override
        protected void renderStackForBone(PoseStack pose, GeoBone bone, ItemStack stack, Body body, MultiBufferSource buffers,
                                          float partialTick, int light, int overlay) {
            boolean right = bone.getName().equals(style().rig().armRight());
            pose.translate((right ? 1.4 : -1.4) / 16, -10.5 / 16, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            super.renderStackForBone(pose, bone, stack, body, buffers, partialTick, light, OverlayTexture.NO_OVERLAY);
        }
    }

    /**
     * Premiere personne : le bras du modele a la place de celui du skin. {@link RenderArmEvent} arrive dans l'espace du
     * modele vanilla, bras au repos ; l'arme portee par l'os du bras vient avec lui.
     */
    private boolean drawArm(PoseStack pose, MultiBufferSource buffers, int light, HumanoidArm side, String model) {
        current = model;
        var rig = style().rig();
        var body = new Body();
        GeoBone arm = getGeoModel().getBakedModel(getGeoModel().getModelResource(body))
                .getBone(side == HumanoidArm.RIGHT ? rig.armRight() : rig.armLeft()).orElse(null);
        if (arm == null) return false;
        pose.pushPose();
        pose.scale(-1, -1, 1);
        pose.translate(0, -1.5, 0);
        drawRest(pose, arm, buffers.getBuffer(RenderType.entityCutoutNoCull(getGeoModel().getTextureResource(body))), light, true);
        pose.popPose();
        return true;
    }

    /** Os au repos, sans l'animation que le dernier rendu a laissee dedans. */
    private void drawRest(PoseStack pose, GeoBone bone, VertexConsumer buffer, int light, boolean shoulder) {
        pose.pushPose();
        var rest = bone.getInitialSnapshot();
        if (rest != null) {
            pose.translate(bone.getPivotX() / 16, bone.getPivotY() / 16, bone.getPivotZ() / 16);
            pose.mulPose(Axis.ZP.rotation(rest.getRotZ()));
            pose.mulPose(Axis.YP.rotation(rest.getRotY()));
            pose.mulPose(Axis.XP.rotation(rest.getRotX()));
            pose.translate(-bone.getPivotX() / 16, -bone.getPivotY() / 16, -bone.getPivotZ() / 16);
        }
        for (var cube : bone.getCubes()) {
            // L'epaule (epauliere, pointes) passerait devant la camera : le bras vanilla n'en a pas non plus.
            if (shoulder && aboveShoulder(cube, bone.getPivotY())) continue;
            pose.pushPose();
            renderCube(pose, cube, buffer, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            pose.popPose();
        }
        for (GeoBone child : bone.getChildBones()) drawRest(pose, child, buffer, light, false);
        pose.popPose();
    }

    /** Cube tout entier a moins de deux pixels sous le pivot de l'epaule, ou au-dessus. */
    private static boolean aboveShoulder(software.bernie.geckolib.cache.object.GeoCube cube, float pivotY) {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (var quad : cube.quads()) {
            if (quad == null) continue;
            for (var vertex : quad.vertices()) {
                low = Math.min(low, vertex.position().y);
                high = Math.max(high, vertex.position().y);
            }
        }
        if (high <= low) return false;
        float scale = (float) cube.size().y / (high - low);
        return low * scale > pivotY - 2;
    }

    static final class Model extends BCGeoModel<Body> {
        Model() { super(body -> current, "entity", true); }

        @Override
        public ResourceLocation getAnimationResource(Body body) {
            return new ResourceLocation(BlackClover.MODID, "animations/" + CharacterStyles.clips(current) + ".animation.json");
        }

        @Override
        public void setCustomAnimations(Body body, long instanceId, AnimationState<Body> state) {
            super.setCustomAnimations(body, instanceId, state);
            if (state.getData(DataTickets.ENTITY) instanceof Player player) {
                pose(getAnimationProcessor(), player, state.getPartialTick(), style());
            }
        }

        /** Monte, accroupi ou en plein coup : ce que les clips du modele ne portent pas. */
        static void pose(AnimationProcessor<?> bones, LivingEntity player, float partialTick, CharacterStyles.Style style) {
            boolean casting = CharacterClips.frame(player.getId(), partialTick) != null;
            if (player.isPassenger()) {
                rotate(bones, "leg_right", 1.41f, .31f);
                rotate(bones, "leg_left", 1.41f, -.31f);
            } else if (player.isCrouching() && !casting) {
                CoreGeoBone torso = bones.getBone("body");
                if (torso != null) torso.setRotX(torso.getRotX() - .35f);
            }
            if (casting) return;
            CombatClient.Frame frame = RunPoses.pose(player, partialTick);
            var clip = frame == null ? null : CombatAnimations.clip(frame.style(), frame.step());
            if (clip != null) GeoCombatPose.apply(bones, clip, frame, style.rig(), player, partialTick);
        }

        private static void rotate(AnimationProcessor<?> bones, String name, float x, float y) {
            CoreGeoBone bone = bones.getBone(name);
            if (bone == null) return;
            bone.setRotX(x);
            bone.setRotY(y);
        }
    }
}
