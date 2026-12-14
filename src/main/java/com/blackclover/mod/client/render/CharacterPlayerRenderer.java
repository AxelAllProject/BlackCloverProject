package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CharacterClips;
import com.blackclover.mod.client.ClientForms;
import com.blackclover.mod.client.ClientFrozen;
import com.blackclover.mod.client.CombatClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.animatable.GeoReplacedEntity;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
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
        return instance == null || player.isSpectator() ? null : ClientForms.model(player.getId(), CharacterStyles.base(player));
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
            controllers.add(new AnimationController<>(this, "main", 4, Body::animate));
        }

        private static PlayState animate(AnimationState<Body> state) {
            if (!(state.getData(DataTickets.ENTITY) instanceof Player player)) return PlayState.STOP;
            AnimationController<Body> controller = state.getController();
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
            if (EpicFightMobilityRenderer.dashing(player)) return state.setAndContinue(DASH);
            if (!player.onGround() && !player.isPassenger() && !player.isInWater() && !player.onClimbable()) {
                return state.setAndContinue(AIR);
            }
            return state.setAndContinue(state.getLimbSwingAmount() > .1f && !player.isPassenger() ? WALK : IDLE);
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }

    private static final class Model extends BCGeoModel<Body> {
        Model() { super(body -> current, "entity", true); }

        @Override
        public ResourceLocation getAnimationResource(Body body) {
            return new ResourceLocation(BlackClover.MODID, "animations/" + CharacterStyles.clips(current) + ".animation.json");
        }

        @Override
        public void setCustomAnimations(Body body, long instanceId, AnimationState<Body> state) {
            super.setCustomAnimations(body, instanceId, state);
            if (!(state.getData(DataTickets.ENTITY) instanceof Player player)) return;
            float partialTick = state.getPartialTick();
            boolean casting = CharacterClips.frame(player.getId(), partialTick) != null;
            if (player.isPassenger()) {
                rotate("leg_right", 1.41f, .31f);
                rotate("leg_left", 1.41f, -.31f);
            } else if (player.isCrouching() && !casting) {
                CoreGeoBone torso = getAnimationProcessor().getBone("body");
                if (torso != null) torso.setRotX(torso.getRotX() - .35f);
            }
            if (casting) return;
            CombatClient.Frame frame = CombatClient.frame(player, partialTick);
            var clip = frame == null ? null : CombatAnimations.clip(frame.style(), frame.step());
            if (clip != null) GeoCombatPose.apply(getAnimationProcessor(), clip, frame, style().rig());
        }

        private void rotate(String name, float x, float y) {
            CoreGeoBone bone = getAnimationProcessor().getBone(name);
            if (bone == null) return;
            bone.setRotX(x);
            bone.setRotY(y);
        }
    }
}
