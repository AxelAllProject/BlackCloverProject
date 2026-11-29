package com.blackclover.mod.client.render;

import com.blackclover.mod.entity.FloatingGrimoireEntity;
import com.blackclover.mod.entity.JuliusBossEntity;
import com.blackclover.mod.entity.RpgNpcEntity;
import com.blackclover.mod.item.GrimoireItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/** Fabriques des rendus GeckoLib (modeles Blockbench). Classe client uniquement. */
public final class ClientRenderers {
    private ClientRenderers() {}

    public static BlockEntityWithoutLevelRenderer grimoireItemRenderer() {
        return new GeoItemRenderer<GrimoireItem>(new BCGeoModel<>("julius_grimoire", "item", false));
    }

    public static GeoEntityRenderer<FloatingGrimoireEntity> floatingGrimoire(EntityRendererProvider.Context ctx) {
        GeoEntityRenderer<FloatingGrimoireEntity> r = new GeoEntityRenderer<>(ctx,
                new BCGeoModel<FloatingGrimoireEntity>(FloatingGrimoireEntity::modelName, "item", false)) {
            @Override
            public void render(FloatingGrimoireEntity grimoire, float yaw, float partialTick, PoseStack pose,
                               MultiBufferSource buffers, int light) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() != null
                        && grimoire.ownerId() == mc.getCameraEntity().getId()) return;
                super.render(grimoire, yaw, partialTick, pose, buffers, light);
            }
        };
        r.withScale(0.7f);
        return r;
    }

    public static HumanoidMobRenderer<RpgNpcEntity, CombatPlayerModel<RpgNpcEntity>> npc(EntityRendererProvider.Context ctx) {
        return new HumanoidMobRenderer<>(ctx, new CombatPlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), .48f) {
            private static final ResourceLocation GUARD = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
            private static final ResourceLocation SCOUT = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/alex.png");
            private static final ResourceLocation CAPTAIN = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/noor.png");
            private static final ResourceLocation CLOVER_KNIGHT = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/sunny.png");
            private static final ResourceLocation BANDIT = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/kai.png");
            private static final ResourceLocation LICHT = ResourceLocation.fromNamespaceAndPath("blackclover", "textures/entity/licht.png");

            @Override
            public ResourceLocation getTextureLocation(RpgNpcEntity entity) {
                return switch (entity.definition()) {
                    case GUARD -> GUARD;
                    case CAPTAIN -> CAPTAIN;
                    case CLOVER_KNIGHT -> CLOVER_KNIGHT;
                    case BANDIT -> BANDIT;
                    case LICHT -> LICHT;
                    default -> SCOUT;
                };
            }
        };
    }

    public static GeoEntityRenderer<JuliusBossEntity> julius(EntityRendererProvider.Context ctx) {
        GeoEntityRenderer<JuliusBossEntity> r = new GeoEntityRenderer<>(ctx, new BCGeoModel<>("julius_novachrono", "entity", true));
        r.withScale(0.95f);
        return r;
    }
}
