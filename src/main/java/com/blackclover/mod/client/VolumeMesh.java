package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Maillage d'effet modelise dans Blender ({@code tools/cinematic/build_combat_fx.py}), au format
 * {@code {stride: 7, triangles: [x, y, z, nx, ny, nz, lueur, ...]}}, rendu en lumiere additive et fixe dans le
 * monde. Les parties lumineuses tirent vers le blanc et un lisere s'allume face a la camera.
 */
public final class VolumeMesh {
    private static final Gson GSON = new Gson();
    private static final List<VolumeMesh> ALL = new ArrayList<>();

    private final ResourceLocation file;
    private float[] triangles;
    private boolean loaded;

    private VolumeMesh(String name) {
        file = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "cinematic/" + name + ".json");
    }

    /** Maillage de {@code assets/blackclover/cinematic/<name>.json}, recharge avec les ressources. */
    public static synchronized VolumeMesh of(String name) {
        VolumeMesh mesh = new VolumeMesh(name);
        ALL.add(mesh);
        return mesh;
    }

    /** Charge a la demande si le maillage a ete cree apres le chargement des ressources. */
    public boolean ready() {
        if (!loaded) load(net.minecraft.client.Minecraft.getInstance().getResourceManager());
        return triangles != null;
    }

    /** Triangles bruts ({@code stride} 7), ou null si le maillage manque. Pour les rendus qui ont leur propre pinceau. */
    public float[] triangles() { return ready() ? triangles : null; }

    /** Etat de rendu additif commun ; a refermer par {@link #end}. */
    public static BufferBuilder begin() {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        return buffer;
    }

    public static void end(BufferBuilder buffer) {
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /**
     * Pose le maillage dans le repere {@code right, up, forward} : x est mis a l'echelle de {@code sx}, y de
     * {@code sy}, et z devient {@code zFrom + z * (zTo - zFrom)} ; x et y tournent de {@code spin} autour de z.
     */
    public void draw(BufferBuilder buffer, Matrix4f pose, Vec3 camera, Vec3 origin, Vec3 right, Vec3 up,
                     Vec3 forward, double sx, double sy, double zFrom, double zTo, float spin, int color,
                     float alpha) {
        if (alpha <= .01f || !ready()) return;
        float[] mesh = triangles;
        float cos = Mth.cos(spin), sin = Mth.sin(spin);
        float r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
        double ox = origin.x - camera.x, oy = origin.y - camera.y, oz = origin.z - camera.z;
        double span = zTo - zFrom;
        for (int i = 0; i < mesh.length; i += 7) {
            float mx = mesh[i] * cos - mesh[i + 1] * sin, my = mesh[i] * sin + mesh[i + 1] * cos;
            float nx = mesh[i + 3] * cos - mesh[i + 4] * sin, ny = mesh[i + 3] * sin + mesh[i + 4] * cos;
            double mz = zFrom + mesh[i + 2] * span;
            double px = ox + right.x * mx * sx + up.x * my * sy + forward.x * mz;
            double py = oy + right.y * mx * sx + up.y * my * sy + forward.y * mz;
            double pz = oz + right.z * mx * sx + up.z * my * sy + forward.z * mz;
            double wx = right.x * nx + up.x * ny + forward.x * mesh[i + 5];
            double wy = right.y * nx + up.y * ny + forward.y * mesh[i + 5];
            double wz = right.z * nx + up.z * ny + forward.z * mesh[i + 5];
            double distance = Math.sqrt(px * px + py * py + pz * pz) + 1.0e-4;
            float facing = (float) Math.abs((wx * px + wy * py + wz * pz) / distance);
            float glow = mesh[i + 6];
            float bright = (.45f + .55f * glow) * (.65f + .75f * (1 - facing));
            float white = .45f * glow;
            buffer.vertex(pose, (float) px, (float) py, (float) pz)
                    .color(Math.min(1, (r + (1 - r) * white) * bright), Math.min(1, (g + (1 - g) * white) * bright),
                            Math.min(1, (b + (1 - b) * white) * bright), alpha)
                    .endVertex();
        }
    }

    private void load(ResourceManager resources) {
        loaded = true;
        try (var reader = resources.openAsReader(file)) {
            JsonObject json = GSON.fromJson(reader, JsonObject.class);
            float[] read = GSON.fromJson(json.get("triangles"), float[].class);
            triangles = read.length % 21 == 0 ? read : null;
        } catch (IOException | RuntimeException failure) {
            triangles = null;
            BlackClover.LOGGER.warn("Maillage d'effet introuvable : {}", file, failure);
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Loader {
        private Loader() {}

        @SubscribeEvent
        public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) resources -> {
                synchronized (VolumeMesh.class) {
                    for (VolumeMesh mesh : ALL) mesh.load(resources);
                }
            });
        }
    }
}
