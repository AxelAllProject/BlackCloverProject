package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.io.IOException;

/**
 * Image d'impact des coups decisifs, effet signature de l'anime : une ou deux images ou les corps proches du
 * coup deviennent des silhouettes noires sur fond blanc, puis rouge, avant le retour a l'image normale. Le
 * serveur marque le coup (coup final, riposte apres parade) ; chaque client proche joue l'effet s'il l'a active.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class ImpactFrame {
    private static final double RANGE = 32;
    private static final float[] WHITE = {.97f, .96f, .92f};
    private static final float[] RED = {.82f, .06f, .05f};
    private static ShaderInstance shader;
    private static boolean failed;
    private static TextureTarget scene;
    /** Profondeur du seul decor, copiee avant le rendu des entites : ce qui passe devant est un corps. */
    private static TextureTarget terrain;
    private static Vec3 center;
    private static double floor;
    private static float start = -1;

    private ImpactFrame() {}

    /** Declenche l'image d'impact sur un coup decisif confirme par le serveur. */
    public static void trigger(Vec3 impact, double ground) {
        Minecraft mc = Minecraft.getInstance();
        if (!BCConfig.IMPACT_FRAMES.get() || mc.level == null || failed) return;
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(impact) > RANGE * RANGE) return;
        center = impact;
        floor = ground;
        start = mc.level.getGameTime() + mc.getFrameTime();
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        start = -1;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (start < 0 || shader == null) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            terrain = copy(Minecraft.getInstance().getMainRenderTarget(), terrain, GlConst.GL_DEPTH_BUFFER_BIT);
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || terrain == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float total = BCConfig.IMPACT_FRAME_TICKS.get();
        float elapsed = mc.level.getGameTime() + event.getPartialTick() - start;
        if (elapsed < 0 || elapsed > total) {
            if (elapsed > total) start = -1;
            return;
        }
        // Fond blanc, puis rouge, puis retour a l'image normale sur le dernier quart.
        float[] paper = elapsed < total * .45f ? WHITE : RED;
        float strength = elapsed < total * .8f ? 1 : 1 - Mth.clamp((elapsed - total * .8f) / (total * .2f), 0, 1);

        Vec3 camera = event.getCamera().getPosition();
        Vec3 relative = center.subtract(camera);
        Matrix4f projection = event.getProjectionMatrix();
        Matrix4f view = event.getPoseStack().last().pose();
        Vector4f clip = new Matrix4f(projection).mul(view)
                .transform(new Vector4f((float) relative.x, (float) relative.y, (float) relative.z, 1));
        float u = clip.w > 0 ? clip.x / clip.w * .5f + .5f : .5f;
        float v = clip.w > 0 ? clip.y / clip.w * .5f + .5f : .5f;

        RenderTarget main = mc.getMainRenderTarget();
        scene = copy(main, scene, GlConst.GL_COLOR_BUFFER_BIT | GlConst.GL_DEPTH_BUFFER_BIT);
        shader.safeGetUniform("ProjInv").set(new Matrix4f(projection).invert());
        shader.safeGetUniform("ViewInv").set(new Matrix4f(view).invert());
        shader.safeGetUniform("Center").set((float) relative.x, (float) relative.y, (float) relative.z);
        shader.safeGetUniform("Floor").set((float) (floor - camera.y));
        shader.safeGetUniform("Radius").set(4.5f);
        shader.safeGetUniform("Focus").set(u, v);
        shader.safeGetUniform("Paper").set(paper[0], paper[1], paper[2]);
        shader.safeGetUniform("Strength").set(strength);
        shader.safeGetUniform("Aspect").set((float) main.width / Math.max(1, main.height));
        shader.setSampler("DiffuseSampler", scene.getColorTextureId());
        shader.setSampler("DepthSampler", scene.getDepthTextureId());
        shader.setSampler("TerrainSampler", terrain.getDepthTextureId());
        main.bindWrite(true);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(() -> shader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.vertex(-1, -1, 0).uv(0, 0).endVertex();
        buffer.vertex(1, -1, 0).uv(1, 0).endVertex();
        buffer.vertex(1, 1, 0).uv(1, 1).endVertex();
        buffer.vertex(-1, 1, 0).uv(0, 1).endVertex();
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** Copie l'image courante (couleur, profondeur ou les deux) dans une cible a sa taille. */
    private static TextureTarget copy(RenderTarget main, TextureTarget target, int bits) {
        if (target == null) {
            target = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        } else if (target.width != main.width || target.height != main.height) {
            target.resize(main.width, main.height, Minecraft.ON_OSX);
        }
        GlStateManager._glBindFramebuffer(GlConst.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GlConst.GL_DRAW_FRAMEBUFFER, target.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, target.width, target.height,
                bits, GlConst.GL_NEAREST);
        main.bindWrite(true);
        return target;
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "impact_frame"),
                        DefaultVertexFormat.POSITION_TEX), loaded -> shader = loaded);
                failed = false;
            } catch (IOException failure) {
                failed = true;
                BlackClover.LOGGER.error("Shader de l'image d'impact indisponible : effet desactive", failure);
            }
        }
    }
}
