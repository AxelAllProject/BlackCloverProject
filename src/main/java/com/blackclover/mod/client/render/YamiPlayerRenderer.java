package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.ClientAppearance;
import com.blackclover.mod.client.ClientFrozen;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.DarkFx;
import com.blackclover.mod.client.DarkPoses;
import com.blackclover.mod.config.BCClientConfig;
import com.blackclover.mod.item.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3d;
import software.bernie.geckolib.animatable.GeoReplacedEntity;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.Animation;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.HashMap;
import java.util.Map;

/**
 * Apparence A : le modele GeckoLib de Yami a la place du skin. Il prend tout le rendu a la troisieme
 * personne (melee, sorts, ruee d'Epic Fight), pour qu'un seul rendu dessine le joueur a la fois.
 */
public final class YamiPlayerRenderer extends GeoReplacedEntityRenderer<AbstractClientPlayer, YamiPlayerRenderer.YamiBody> {
    private static final String[] COMBAT_BONES = {"body", "arm_left", "arm_right", "leg_left", "leg_right", "weapon"};
    private static final Map<Integer, Tip> TIPS = new HashMap<>();
    private static YamiPlayerRenderer instance;

    /** Pointe et garde relevees au dernier rendu ; {@code tick} : instant du rendu, en nanosecondes. */
    private record Tip(Vec3 offset, Vec3 base, long tick) {}

    private YamiPlayerRenderer(EntityRendererProvider.Context context) {
        super(context, new YamiModel(), new YamiBody());
        addRenderLayer(new HeldItems(this));
    }

    /** Ce joueur est-il dessine avec le modele de Yami, a cet instant et pour cet observateur ? */
    public static boolean replaces(Player player) {
        return instance != null && BCClientConfig.YAMI_APPEARANCE.get() && ClientAppearance.isYami(player.getId())
                && !player.isSpectator();
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class YamiRenderSetup {
        @SubscribeEvent
        public static void create(EntityRenderersEvent.AddLayers event) {
            instance = new YamiPlayerRenderer(event.getContext());
            DarkFx.setBladeLocator(new DarkFx.BladeLocator() {
                @Override public Vec3 tip(LivingEntity caster, float partialTick) { return YamiPlayerRenderer.tip(caster, partialTick, false); }

                @Override public Vec3 base(LivingEntity caster, float partialTick) { return YamiPlayerRenderer.tip(caster, partialTick, true); }
            });
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class YamiRenderEvents {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void replace(RenderPlayerEvent.Pre event) {
            if (!(event.getEntity() instanceof AbstractClientPlayer player) || !replaces(player)) return;
            event.setCanceled(true);
            MultiBufferSource buffers = event.getMultiBufferSource();
            // La teinte du gel est branchee sur RenderLivingEvent, que ce rendu n'emet pas.
            if (ClientFrozen.isFrozen(player.getId())) buffers = new FrozenTintBufferSource(buffers);
            float yaw = Mth.lerp(event.getPartialTick(), player.yRotO, player.getYRot());
            instance.render(player, yaw, event.getPartialTick(), event.getPoseStack(), buffers, event.getPackedLight());
        }
    }

    /** Pointe (ou garde) de la lame vue a la derniere image, ou null si ce rendu ne dessine pas le lanceur. */
    private static Vec3 tip(LivingEntity caster, float partialTick, boolean base) {
        Tip tip = TIPS.get(caster.getId());
        if (tip == null || !(caster instanceof Player player) || !replaces(player)
                || System.nanoTime() - tip.tick() > 250_000_000L) return null;
        if (base && tip.base() == null) return null;
        return caster.getPosition(partialTick).add(base ? tip.base() : tip.offset());
    }

    private static boolean drawn(Player player) {
        DarkPoses.Frame frame = DarkPoses.frame(player, Minecraft.getInstance().getFrameTime());
        return frame == null ? player.getMainHandItem().is(ModItems.YAMI_KATANA.get()) : frame.blade();
    }

    @Override
    public void preRender(PoseStack pose, YamiBody body, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer,
                          boolean isReRender, float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
        super.preRender(pose, body, model, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
        // Les os sont partages par tous les joueurs : l'etat se repose a chaque rendu. Jamais deux lames.
        boolean drawn = drawn(currentEntity);
        model.getBone("weapon").ifPresent(bone -> bone.setHidden(!drawn));
        model.getBone("katana_hilt").ifPresent(bone -> bone.setHidden(drawn));
        // La cape suit l'emplacement du torse : visible tant que la Cape du Taureau noir y est portee.
        boolean caped = com.blackclover.mod.item.YamiBullCape.worn(currentEntity);
        model.getBone("cape").ifPresent(bone -> bone.setHidden(!caped));
        model.getBone("blade_tip").ifPresent(bone -> bone.setTrackingMatrices(true));
        model.getBone("blade_base").ifPresent(bone -> bone.setTrackingMatrices(true));
    }

    @Override
    public void render(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(player, yaw, partialTick, pose, buffers, light);
        if (TIPS.size() > 64) TIPS.clear();
        getGeoModel().getBone("blade_tip").ifPresent(bone -> {
            Vector3d at = bone.getLocalPosition();
            Vec3 base = getGeoModel().getBone("blade_base").map(b -> {
                Vector3d p = b.getLocalPosition();
                return new Vec3(p.x, p.y, p.z);
            }).orElse(null);
            TIPS.put(player.getId(), new Tip(new Vec3(at.x, at.y, at.z), base, System.nanoTime()));
        });
    }

    /** Nage et elytres : memes bascules que le rendu vanilla du joueur. */
    @Override
    protected void applyRotations(YamiBody body, PoseStack pose, float age, float yaw, float partialTick) {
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

    /** Un seul objet anime pour tous les joueurs ; GeckoLib garde un etat par identifiant d'entite. */
    public static final class YamiBody implements GeoReplacedEntity {
        private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.idle");
        private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.walk");
        private static final RawAnimation AIR = RawAnimation.begin().thenLoop("animation.air");
        private static final RawAnimation DASH = RawAnimation.begin().thenPlayAndHold("animation.dash");
        private static final Map<String, RawAnimation> SPELLS = new HashMap<>();
        /** Debut de la derniere pose jouee, par joueur : un meme clip relance doit repartir du debut. */
        private static final Map<Integer, Long> STARTED = new HashMap<>();

        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        @Override
        public EntityType<?> getReplacingEntityType() { return EntityType.PLAYER; }

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>(this, "main", 4, YamiBody::animate));
        }

        private static PlayState animate(AnimationState<YamiBody> state) {
            if (!(state.getData(DataTickets.ENTITY) instanceof Player player)) return PlayState.STOP;
            AnimationController<YamiBody> controller = state.getController();
            DarkPoses.Frame frame = DarkPoses.frame(player, state.getPartialTick());
            if (frame != null) {
                // Sans transition : elle retarderait le contact, qui suit les ticks du serveur.
                controller.transitionLength(0);
                if (STARTED.size() > 64) STARTED.clear();
                Long previous = STARTED.put(player.getId(), frame.start());
                if (previous == null || previous != frame.start()) controller.forceAnimationReset();
                return state.setAndContinue(spell(frame.clip()));
            }
            controller.transitionLength(4);
            if (EpicFightMobilityRenderer.dashing(player)) return state.setAndContinue(DASH);
            if (!player.onGround() && !player.isPassenger() && !player.isInWater() && !player.onClimbable()) {
                return state.setAndContinue(AIR);
            }
            return state.setAndContinue(state.getLimbSwingAmount() > .1f && !player.isPassenger() ? WALK : IDLE);
        }

        private static RawAnimation spell(String clip) {
            // Charge et maintien forment une seule animation : le passage se fait au tick 40.
            if (clip.equals("dimension_slash_charge") || clip.equals("dimension_slash_hold")) {
                return SPELLS.computeIfAbsent("charge", unused -> RawAnimation.begin()
                        .then("animation.dimension_slash_charge", Animation.LoopType.PLAY_ONCE)
                        .thenLoop("animation.dimension_slash_hold"));
            }
            return SPELLS.computeIfAbsent(clip, name -> RawAnimation.begin().thenPlayAndHold("animation." + name));
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
    }

    private static final class YamiModel extends BCGeoModel<YamiBody> {
        YamiModel() { super("yami_sukehiro", "entity", true); }

        @Override
        public void setCustomAnimations(YamiBody body, long instanceId, AnimationState<YamiBody> state) {
            super.setCustomAnimations(body, instanceId, state);
            if (!(state.getData(DataTickets.ENTITY) instanceof Player player)) return;
            float partialTick = state.getPartialTick();
            DarkPoses.Frame spell = DarkPoses.frame(player, partialTick);
            if (spell == null) {
                melee(player, partialTick);
                swing(player, partialTick);
            } else if (!spell.legs()) {
                float stride = Mth.cos(state.getLimbSwing() * .6662f) * 1.4f * state.getLimbSwingAmount();
                rotate("leg_right", -stride, 0, 0);
                rotate("leg_left", stride, 0, 0);
            }
            if (player.isPassenger()) {
                rotate("leg_right", 1.41f, .31f, -.08f);
                rotate("leg_left", 1.41f, -.31f, .08f);
            } else if (player.isCrouching() && spell == null) {
                CoreGeoBone torso = getAnimationProcessor().getBone("body");
                if (torso != null) torso.setRotX(torso.getRotX() - .35f);
            }
        }

        /** Clips de melee partages. Le rig de Yami est le miroir de celui de Patry : Y et Z changent de signe. */
        private void melee(Player player, float partialTick) {
            CombatClient.Frame frame = CombatClient.frame(player, partialTick);
            CombatAnimations.Clip clip = frame == null ? null : CombatAnimations.clip(frame.style(), frame.step());
            if (clip == null) return;
            for (String name : COMBAT_BONES) {
                CoreGeoBone bone = getAnimationProcessor().getBone(name);
                if (bone == null) continue;
                var rotation = clip.sample(name, frame.progress());
                rotate(name, Mth.lerp(frame.blend(), bone.getRotX(), -rotation.x),
                        Mth.lerp(frame.blend(), bone.getRotY(), rotation.y),
                        Mth.lerp(frame.blend(), bone.getRotZ(), -rotation.z));
            }
        }

        /** Geste vanilla (minage, pose de bloc). */
        private void swing(Player player, float partialTick) {
            float swing = player.getAttackAnim(partialTick);
            CoreGeoBone arm = getAnimationProcessor().getBone("arm_right");
            if (swing <= 0 || arm == null || CombatClient.frame(player, partialTick) != null) return;
            arm.setRotX(arm.getRotX() + Mth.sin(swing * Mth.PI) * 1.2f);
        }

        private void rotate(String name, float x, float y, float z) {
            CoreGeoBone bone = getAnimationProcessor().getBone(name);
            if (bone == null) return;
            bone.setRotX(x);
            bone.setRotY(y);
            bone.setRotZ(z);
        }
    }

    /** Objets tenus. La main principale de Yami est celle de son os {@code weapon}, quelle que soit l'option vanilla. */
    private static final class HeldItems extends BlockAndItemGeoLayer<YamiBody> {
        private final YamiPlayerRenderer owner;

        HeldItems(YamiPlayerRenderer owner) {
            super(owner);
            this.owner = owner;
        }

        @Override
        protected ItemStack getStackForBone(GeoBone bone, YamiBody body) {
            Player player = owner.currentEntity;
            if (bone.getName().equals("weapon")) {
                // Lame deja dessinee par le modele.
                return drawn(player) || player.getMainHandItem().is(ModItems.YAMI_KATANA.get()) ? null : player.getMainHandItem();
            }
            return bone.getName().equals("arm_left") ? player.getOffhandItem() : null;
        }

        @Override
        protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, YamiBody body) {
            return ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        }

        @Override
        protected void renderStackForBone(PoseStack pose, GeoBone bone, ItemStack stack, YamiBody body, MultiBufferSource buffers,
                                          float partialTick, int light, int overlay) {
            // weapon pivote deja dans la main ; arm_left pivote a l'epaule.
            if (bone.getName().equals("arm_left")) pose.translate(-2 / 16f, -11 / 16f, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            super.renderStackForBone(pose, bone, stack, body, buffers, partialTick, light, OverlayTexture.NO_OVERLAY);
        }
    }
}
