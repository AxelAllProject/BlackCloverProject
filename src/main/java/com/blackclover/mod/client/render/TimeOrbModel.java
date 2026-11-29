package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.client.ForgeRenderTypes;

import java.io.IOException;

/** Textured meshes exported from the Blockbench models, loaded with the client resources. */
public enum TimeOrbModel {
    HELD("chrono_offensive_orb"),
    FLIGHT("chrono_flight_orb");

    private static final Gson GSON = new Gson();
    private static final int VERTEX_SIZE = 5;
    private final ResourceLocation model;
    private final ResourceLocation atlas;
    private float[][] quads;

    TimeOrbModel(String name) {
        model = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "time_orbs/" + name + ".json");
        atlas = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "textures/entity/" + name + "_atlas.png");
    }

    public static void reload(ResourceManager resources) {
        for (TimeOrbModel orb : values()) {
            try (var reader = resources.openAsReader(orb.model)) {
                float[][] loaded = GSON.fromJson(reader, float[][].class);
                if (loaded == null || loaded.length == 0) throw new IOException("Empty orb mesh");
                for (float[] quad : loaded) {
                    if (quad == null || quad.length != VERTEX_SIZE * 4) throw new IOException("Invalid orb face");
                    for (float component : quad) {
                        if (!Float.isFinite(component)) throw new IOException("Invalid orb vertex");
                    }
                }
                if (resources.getResource(orb.atlas).isEmpty()) throw new IOException("Missing orb texture " + orb.atlas);
                orb.quads = loaded;
            } catch (IOException | JsonParseException failure) {
                orb.quads = null;
                BlackClover.LOGGER.warn("Could not load temporal orb model {}", orb.model, failure);
            }
        }
    }

    void render(PoseStack pose, MultiBufferSource buffers, float radius, float alpha) {
        if (radius < 0.008f || alpha < 0.01f) return;
        if (quads == null) {
            TimeSphereRenderer.render(pose, buffers, radius, alpha, false);
            return;
        }

        PoseStack.Pose matrices = pose.last();
        int opacity = Math.round(alpha * 255);
        VertexConsumer vertices = buffers.getBuffer(ForgeRenderTypes.getUnlitTranslucent(atlas));
        for (float[] quad : quads) {
            for (int vertex = 0; vertex < quad.length; vertex += VERTEX_SIZE) {
                vertices.vertex(matrices.pose(), quad[vertex] * radius, quad[vertex + 1] * radius, quad[vertex + 2] * radius)
                        .color(255, 255, 255, opacity).uv(quad[vertex + 3], quad[vertex + 4])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                        .normal(matrices.normal(), 0, 1, 0).endVertex();
            }
        }
    }
}
