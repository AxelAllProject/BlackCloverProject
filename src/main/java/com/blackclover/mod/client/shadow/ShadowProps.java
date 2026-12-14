package com.blackclover.mod.client.shadow;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.render.BCGeoModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.DataTicket;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Ombres en volume : mains, tombeau, carapace de coq et betes de l'ultime. Ce sont les modeles Blockbench, dessines sans
 * entite avec leur clip ; le serveur n'envoie que leur place et leur duree.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class ShadowProps {
    private static final List<Prop> PROPS = new ArrayList<>();
    private static GeoObjectRenderer<Prop> renderer;

    private ShadowProps() {}

    static final class Prop implements GeoAnimatable {
        final String model;
        final int owner, life;
        final float yaw;
        float scale;
        /** Duree du clip d'origine, en ticks : il est etire ou resserre pour tenir dans {@link #life}. */
        final float clipTicks;
        private final RawAnimation animation;
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
        Vec3 at;
        /** Etre suivi, ou -1. */
        int follow = -1;
        int age;

        Prop(String model, String clip, float clipTicks, int owner, Vec3 at, float yaw, float scale, int life) {
            this.model = model;
            this.owner = owner;
            this.at = at;
            this.yaw = yaw;
            this.scale = scale;
            this.life = life;
            this.clipTicks = clipTicks;
            this.animation = RawAnimation.begin().thenPlayAndHold("animation." + clip);
        }

        Prop follow(int entity) {
            follow = entity;
            return this;
        }

        Vec3 position(float partialTick) {
            Entity entity = follow < 0 || Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(follow);
            return entity == null ? at : entity.getPosition(partialTick);
        }

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>(this, "main", 0, state -> state.setAndContinue(animation)));
        }

        @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

        @Override
        public double getTick(Object object) {
            return (age + Minecraft.getInstance().getFrameTime()) * clipTicks / life;
        }
    }

    private static final class Model extends BCGeoModel<Prop> {
        Model() { super(prop -> prop.model, "entity", false); }

        @Override
        public void addAdditionalStateData(Prop prop, long instance, BiConsumer<DataTicket<Prop>, Prop> data) {}
    }

    static void add(Prop prop) { PROPS.add(prop); }

    /** Le sort de ce lanceur est coupe : ses ombres passent a la fin de leur clip et rentrent sous terre. */
    static void sink(int owner) {
        for (Prop prop : PROPS) {
            if (prop.owner == owner) prop.age = Math.max(prop.age, Math.round(prop.life * (prop.model.equals("nacht_tomb") ? .89f : .84f)));
        }
    }

    static void reset() { PROPS.clear(); }

    static void tick() {
        PROPS.removeIf(prop -> ++prop.age >= prop.life);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || PROPS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        for (Prop prop : PROPS) {
            // La carapace enveloppe sa tete : en vue subjective, il ne verrait qu'elle.
            if (prop.follow >= 0 && mc.player != null && prop.follow == mc.player.getId() && mc.options.getCameraType().isFirstPerson()) continue;
            Vec3 at = prop.position(event.getPartialTick());
            if (at.distanceToSqr(camera) > 220 * 220) continue;
            draw(prop, event.getPoseStack(), buffers, at.subtract(camera), light(mc, at));
        }
        buffers.endBatch();
    }

    private static int light(Minecraft mc, Vec3 at) { return LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.x, at.y + 1, at.z)); }

    /** Dessine un objet a {@code offset} de la camera. */
    static void draw(Prop prop, PoseStack pose, MultiBufferSource buffers, Vec3 offset, int light) {
        if (renderer == null) {
            renderer = new GeoObjectRenderer<>(new Model());
            renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
        }
        pose.pushPose();
        pose.translate(offset.x, offset.y, offset.z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - prop.yaw));
        pose.scale(prop.scale, prop.scale, prop.scale);
        // GeoObjectRenderer pense a un bloc : il decale de la moitie d'un cube.
        pose.translate(-.5, -.51, -.5);
        renderer.render(pose, prop, buffers, null, null, light);
        pose.popPose();
    }
}
