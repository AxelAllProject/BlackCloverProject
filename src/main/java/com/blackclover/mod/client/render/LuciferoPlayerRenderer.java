package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.ClientAppearance;
import com.blackclover.mod.client.ClientFrozen;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.gravity.LuciferoPoses;
import com.blackclover.mod.config.BCClientConfig;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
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
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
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
 * Le modele GeckoLib de Lucifero a la place du skin du joueur qui porte la magie de gravite, comme
 * {@link YamiPlayerRenderer} pour Yami. Agrandi de 1,1 fois (la hitbox reste celle du joueur) ; il joue les clips de
 * sort envoyes par le serveur ({@link LuciferoPoses}) et la melee commune par {@link GeoCombatPose}.
 */
public final class LuciferoPlayerRenderer extends GeoReplacedEntityRenderer<AbstractClientPlayer, LuciferoPlayerRenderer.Body> {
    public static final float PLAYER_SCALE = 1.1f;
    private static LuciferoPlayerRenderer instance;
    /** Modele du joueur en cours de rendu : celui de sa forme ({@code lucifero_full}) ou du corps de base. */
    private static String current = "lucifero";

    private LuciferoPlayerRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(), new Body());
        withScale(PLAYER_SCALE);
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    /** Ce joueur est-il dessine avec le modele de Lucifero, a cet instant et pour cet observateur ? */
    public static boolean replaces(Player player) {
        return instance != null && BCClientConfig.LUCIFERO_APPEARANCE.get() && ClientAppearance.isLucifero(player.getId())
                && !player.isSpectator();
    }

    /**
     * Noms de classe uniques : nommees {@code Setup} et {@code Events}, comme celles de {@code CharacterPlayerRenderer}
     * qui ont la meme methode pour le meme evenement, le bus de Forge n'appelait jamais celles-ci et le joueur de
     * gravite gardait son skin (vu en capture le 2026-12-15).
     */
    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class LuciferoRenderSetup {
        @SubscribeEvent
        public static void create(EntityRenderersEvent.AddLayers event) {
            instance = new LuciferoPlayerRenderer(event.getContext());
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class LuciferoRenderEvents {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void replace(RenderPlayerEvent.Pre event) {
            if (!(event.getEntity() instanceof AbstractClientPlayer player) || !replaces(player)) return;
            event.setCanceled(true);
            MultiBufferSource buffers = event.getMultiBufferSource();
            if (ClientFrozen.isFrozen(player.getId())) buffers = new FrozenTintBufferSource(buffers);
            float yaw = Mth.lerp(event.getPartialTick(), player.yRotO, player.getYRot());
            current = com.blackclover.mod.client.ClientForms.model(player.getId(), "lucifero");
            instance.render(player, yaw, event.getPartialTick(), event.getPoseStack(), buffers, event.getPackedLight());
        }
    }

    /** Un etat d'animation par joueur et par modele : la forme change de modele en plein clip. */
    @Override
    public long getInstanceId(Body body) {
        return currentEntity.getId() | (long) current.hashCode() << 32;
    }

    /** Un seul objet anime pour tous les joueurs ; GeckoLib garde un etat par identifiant d'entite. */
    public static final class Body implements GeoReplacedEntity {
        private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
        private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
        private static final RawAnimation AIR = RawAnimation.begin().thenLoop("animation.air");
        private static final RawAnimation DASH = RawAnimation.begin().thenPlayAndHold("animation.dash");
        private static final Map<String, RawAnimation> SPELLS = new HashMap<>();
        /** Clip de sort en cours par joueur : un clip relance doit repartir du debut. */
        private static final Map<Integer, Float> STARTED = new HashMap<>();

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
            LuciferoPoses.Frame frame = LuciferoPoses.frame(player.getId(), state.getPartialTick());
            if (frame != null) {
                controller.transitionLength(0);
                if (STARTED.size() > 64) STARTED.clear();
                Float previous = STARTED.put(player.getId(), frame.seconds());
                if (previous == null || frame.seconds() < previous) controller.forceAnimationReset();
                return state.setAndContinue(SPELLS.computeIfAbsent(frame.clip(),
                        name -> RawAnimation.begin().thenPlayAndHold("animation." + name)));
            }
            STARTED.remove(player.getId());
            controller.transitionLength(4);
            if (EpicFightMobilityRenderer.dashing(player)) return state.setAndContinue(DASH);
            // Il ne marche pas : il glisse en flottant, et plane des qu'il quitte le sol.
            if (player.getAbilities().flying || !player.onGround() && !player.isPassenger() && !player.isInWater()) {
                return state.setAndContinue(AIR);
            }
            return state.setAndContinue(state.getLimbSwingAmount() > .1f && !player.isPassenger() ? WALK : IDLE);
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }

    private static final class Model extends BCGeoModel<Body> {
        Model() { super(body -> current, "entity", true); }

        /** La pleine puissance rejoue les clips du corps de base : memes os. */
        @Override
        public net.minecraft.resources.ResourceLocation getAnimationResource(Body body) {
            return new net.minecraft.resources.ResourceLocation(BlackClover.MODID, "animations/lucifero.animation.json");
        }

        @Override
        public void setCustomAnimations(Body body, long instanceId, AnimationState<Body> state) {
            super.setCustomAnimations(body, instanceId, state);
            if (!(state.getData(DataTickets.ENTITY) instanceof Player player)) return;
            float partialTick = state.getPartialTick();
            if (LuciferoPoses.frame(player.getId(), partialTick) != null) return;
            CombatClient.Frame frame = CombatClient.frame(player, partialTick);
            var clip = frame == null ? null : CombatAnimations.clip(frame.style(), frame.step());
            if (clip != null) GeoCombatPose.apply(getAnimationProcessor(), clip, frame, GeoCombatPose.LUCIFERO, player, partialTick);
        }
    }

}
