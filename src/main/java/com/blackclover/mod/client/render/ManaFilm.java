package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.ManaFx;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.event.GeoRenderEvent;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Pellicule de la Peau de mana : le corps redessine, a peine plus large, dans la couleur de la magie, au moment de
 * l'impact seulement ({@link ManaFx#film}). Une seule regle pour tous les corps du mod : joueurs et PNJ vanilla par une
 * couche de rendu, modeles GeckoLib par la leur.
 */
public final class ManaFilm {
    /** Lumiere additive, sans ombrage : le blanc uni ne sert que de support a la teinte. */
    private static final RenderType GLOW = RenderType.eyes(new ResourceLocation("textures/misc/white.png"));
    /** Le modele vanilla se redessine en deux couches, qui s'additionnent : chacune pese moins. */
    private static final float GEO_STRENGTH = .42f, BODY_STRENGTH = .24f;

    private ManaFilm() {}

    private static float strength(Entity entity, float partialTick, float full) {
        return entity.isInvisible() ? 0 : ManaFx.film(entity, partialTick) * full;
    }

    private static final class Body<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
        private Body(RenderLayerParent<T, M> parent) { super(parent); }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbAmount,
                           float partialTick, float age, float yaw, float pitch) {
            float strength = strength(entity, partialTick, BODY_STRENGTH);
            if (strength <= .01f) return;
            int color = ManaFx.filmColor(entity);
            pose.pushPose();
            // Au-dessus de la seconde couche de peau, autour de la taille.
            pose.translate(0, .75, 0);
            pose.scale(1.05f, 1.02f, 1.16f);
            pose.translate(0, -.75, 0);
            getParentModel().renderToBuffer(pose, buffers.getBuffer(GLOW), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    (color >> 16 & 255) / 255f * strength, (color >> 8 & 255) / 255f * strength, (color & 255) / 255f * strength, 1);
            pose.popPose();
        }
    }

    private static final class Geo<T extends GeoAnimatable> extends GeoRenderLayer<T> {
        private Geo(GeoRenderer<T> renderer) { super(renderer); }

        @Override
        public void render(PoseStack pose, T animatable, BakedGeoModel model, RenderType type, MultiBufferSource buffers,
                           VertexConsumer buffer, float partialTick, int light, int overlay) {
            Entity entity = renderer instanceof GeoReplacedEntityRenderer<?, ?> replaced ? replaced.getCurrentEntity()
                    : animatable instanceof Entity self ? self : null;
            if (!(entity instanceof LivingEntity)) return;
            float strength = strength(entity, partialTick, GEO_STRENGTH);
            if (strength <= .01f) return;
            int color = ManaFx.filmColor(entity);
            pose.pushPose();
            pose.scale(1.06f, 1.015f, 1.06f);
            renderer.reRender(model, pose, buffers, animatable, GLOW, buffers.getBuffer(GLOW), partialTick,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, (color >> 16 & 255) / 255f * strength,
                    (color >> 8 & 255) / 255f * strength, (color & 255) / 255f * strength, 1);
            pose.popPose();
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class FilmLayers {
        @SubscribeEvent
        @SuppressWarnings({"unchecked", "rawtypes"})
        public static void add(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                if (event.getPlayerSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new Body<>(renderer));
            }
            ForgeRegistries.ENTITY_TYPES.getEntries().forEach(entry -> {
                if (!entry.getKey().location().getNamespace().equals(BlackClover.MODID)) return;
                EntityRenderer found = event.getEntityRenderer((EntityType) entry.getValue());
                if (found instanceof LivingEntityRenderer renderer) renderer.addLayer(new Body(renderer));
            });
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class FilmGeoLayers {
        @SubscribeEvent
        @SuppressWarnings({"unchecked", "rawtypes"})
        public static void entity(GeoRenderEvent.Entity.CompileRenderLayers event) {
            event.addLayer(new Geo(event.getRenderer()));
        }

        @SubscribeEvent
        @SuppressWarnings({"unchecked", "rawtypes"})
        public static void replaced(GeoRenderEvent.ReplacedEntity.CompileRenderLayers event) {
            event.addLayer(new Geo(event.getRenderer()));
        }
    }
}
