package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.ClientForms;
import com.blackclover.mod.entity.NachtEntity;
import com.blackclover.mod.entity.ShadowCloneEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** PNJ Nacht, dessine avec les corps et les clips du joueur ({@link CharacterPlayerRenderer}), et les clones de Canis. */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class NachtRenderers {
    private static final String BASE = "nacht_faust";

    private NachtRenderers() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        NachtEntity.animator = state -> CharacterPlayerRenderer.Body.animate(state, state.getAnimatable(), false);
    }

    private static String body(NachtEntity nacht) { return ClientForms.model(nacht.getId(), BASE); }

    public static GeoEntityRenderer<NachtEntity> nacht(EntityRendererProvider.Context ctx) {
        var model = new BCGeoModel<NachtEntity>(NachtRenderers::body, "entity", true) {
            @Override
            public void setCustomAnimations(NachtEntity nacht, long instanceId, AnimationState<NachtEntity> state) {
                super.setCustomAnimations(nacht, instanceId, state);
                CharacterPlayerRenderer.Model.pose(getAnimationProcessor(), nacht, state.getPartialTick(), CharacterStyles.of(body(nacht)));
            }
        };
        var renderer = new GeoEntityRenderer<>(ctx, model) {
            /** Un etat d'animation par forme : voir {@link CharacterPlayerRenderer#getInstanceId}. */
            @Override
            public long getInstanceId(NachtEntity nacht) { return nacht.getId() | (long) body(nacht).hashCode() << 32; }

            @Override
            public void preRender(PoseStack pose, NachtEntity nacht, BakedGeoModel baked, MultiBufferSource buffers, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
                super.preRender(pose, nacht, baked, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
                CharacterStyles.of(body(nacht)).dress().apply(nacht, name -> baked.getBone(name).orElse(null));
            }
        };
        renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer) {
            @Override
            public void render(PoseStack pose, NachtEntity nacht, BakedGeoModel baked, RenderType type, MultiBufferSource buffers,
                               VertexConsumer buffer, float partialTick, int light, int overlay) {
                if (CharacterStyles.of(body(nacht)).glow()) super.render(pose, nacht, baked, type, buffers, buffer, partialTick, light, overlay);
            }
        });
        return renderer;
    }

    public static GeoEntityRenderer<ShadowCloneEntity> clone(EntityRendererProvider.Context ctx) {
        var renderer = new GeoEntityRenderer<>(ctx, new BCGeoModel<ShadowCloneEntity>("nacht_canis_clone", "entity", true));
        renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
        return renderer;
    }
}
