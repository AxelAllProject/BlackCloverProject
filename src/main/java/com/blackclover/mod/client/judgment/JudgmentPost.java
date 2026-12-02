package com.blackclover.mod.client.judgment;

import com.blackclover.mod.BlackClover;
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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

/**
 * Passes plein ecran des ultimes : copie de l'image, etalonnage avec reconstruction du relief
 * depuis la profondeur, puis halo lumineux (extraction, flou separable, recomposition additive).
 * Les cibles sont creees a la demande et suivent la taille de la fenetre.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class JudgmentPost {
    static ShaderInstance grade;
    static ShaderInstance bloom;
    private static TextureTarget scene;
    private static TextureTarget bloomA;
    private static TextureTarget bloomB;
    private static boolean failed;

    private JudgmentPost() {}

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "judgment_grade"), DefaultVertexFormat.POSITION_TEX),
                    shader -> grade = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "judgment_bloom"), DefaultVertexFormat.POSITION_TEX),
                    shader -> bloom = shader);
            failed = false;
        } catch (IOException failure) {
            failed = true;
            BlackClover.LOGGER.error("Shaders du Jugement indisponibles : etalonnage desactive", failure);
        }
    }

    static boolean available() { return !failed && grade != null && bloom != null; }

    /** Halo disponible pour les autres ultimes (Taillade dimensionnelle). */
    public static boolean bloomAvailable() { return !failed && bloom != null; }

    /**
     * Passe plein ecran d'un autre ultime sur l'image capturee par {@link #captureScene} : couleur et profondeur
     * sont branchees sur DiffuseSampler et DepthSampler, les autres uniformes sont poses par l'appelant.
     */
    public static void drawPass(ShaderInstance shader) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        main.bindWrite(true);
        shader.setSampler("DiffuseSampler", scene.getColorTextureId());
        shader.setSampler("DepthSampler", scene.getDepthTextureId());
        RenderSystem.disableBlend();
        fullscreen(shader);
    }

    /** Copie la couleur et la profondeur de l'image courante, a lire par l'etalonnage. */
    public static RenderTarget captureScene() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        scene = fit(scene, main.width, main.height, true);
        if (main.isStencilEnabled() && !scene.isStencilEnabled()) scene.enableStencil();
        GlStateManager._glBindFramebuffer(GlConst.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GlConst.GL_DRAW_FRAMEBUFFER, scene.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, scene.width, scene.height,
                GlConst.GL_COLOR_BUFFER_BIT | GlConst.GL_DEPTH_BUFFER_BIT, GlConst.GL_NEAREST);
        main.bindWrite(true);
        return scene;
    }

    /** Dessine l'etalonnage dans l'image principale ; les uniformes sont deja poses par l'appelant. */
    static void drawGrade() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        main.bindWrite(true);
        grade.setSampler("DiffuseSampler", scene.getColorTextureId());
        grade.setSampler("DepthSampler", scene.getDepthTextureId());
        RenderSystem.disableBlend();
        fullscreen(grade);
    }

    /** Halo : les pixels les plus lumineux de l'image bavent autour d'eux. */
    public static void drawBloom(float strength) {
        if (strength <= 0.01f) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int w = Math.max(1, main.width / 4);
        int h = Math.max(1, main.height / 4);
        bloomA = fit(bloomA, w, h, false);
        bloomB = fit(bloomB, w, h, false);
        RenderSystem.disableBlend();
        pass(bloomA, main.getColorTextureId(), 0, 1f / main.width, 1f / main.height, strength);
        for (int i = 0; i < 2; i++) {
            pass(bloomB, bloomA.getColorTextureId(), 1, 1f / w, 1f / h, strength);
            pass(bloomA, bloomB.getColorTextureId(), 2, 1f / w, 1f / h, strength);
        }
        main.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        bloom.setSampler("DiffuseSampler", bloomA.getColorTextureId());
        bloom.safeGetUniform("Mode").set(3f);
        bloom.safeGetUniform("Strength").set(strength);
        fullscreen(bloom);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void pass(TextureTarget target, int source, int mode, float texelX, float texelY, float strength) {
        target.bindWrite(true);
        bloom.setSampler("DiffuseSampler", source);
        bloom.safeGetUniform("Mode").set((float) mode);
        bloom.safeGetUniform("Texel").set(texelX, texelY);
        bloom.safeGetUniform("Threshold").set(.82f);
        bloom.safeGetUniform("Strength").set(strength);
        fullscreen(bloom);
    }

    private static void fullscreen(ShaderInstance shader) {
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
    }

    private static TextureTarget fit(TextureTarget target, int width, int height, boolean depth) {
        if (target == null) {
            target = new TextureTarget(width, height, depth, Minecraft.ON_OSX);
            target.setFilterMode(GlConst.GL_LINEAR);
        } else if (target.width != width || target.height != height) {
            target.resize(width, height, Minecraft.ON_OSX);
            target.setFilterMode(GlConst.GL_LINEAR);
        }
        return target;
    }
}
