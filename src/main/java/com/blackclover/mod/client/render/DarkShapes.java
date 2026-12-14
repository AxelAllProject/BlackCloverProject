package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.DarkFx;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Formes procedurales des tenebres, en coordonnees monde. Elles ne reprennent pas les primitives de
 * {@link TimeEffectRenderer} : celles-ci sont additives et d'opacite uniforme, donc incapables de
 * dessiner du noir ou un bord qui s'eteint.
 *
 * <p>Chaque effet est parcouru une fois par passe ; une primitive ne dessine que dans la sienne. Un
 * seul tampon est ouvert a la fois, puis vide avant le suivant.</p>
 */
public final class DarkShapes {
    /** VOID : noir melange. GLOW : liseres violets additifs. SENSE : ki visible a travers les murs. */
    public enum Pass { VOID, GLOW, SENSE }

    public static final int BLACK = 0x05020B;
    public static final int VIOLET = 0x8B3DFF;
    public static final int PALE = 0xD6B8FF;

    private final Pass pass;
    private final VertexConsumer vertices;
    private final Matrix4f matrix;
    private final Vec3 camera;
    /** Base du plan de l'ecran, en coordonnees monde. */
    public final Vec3 right;
    public final Vec3 up;

    private DarkShapes(Pass pass, VertexConsumer vertices, Matrix4f matrix, Camera camera) {
        this.pass = pass;
        this.vertices = vertices;
        this.matrix = matrix;
        this.camera = camera.getPosition();
        this.right = new Vec3(camera.getLeftVector()).scale(-1);
        this.up = new Vec3(camera.getUpVector());
    }

    public Vec3 camera() { return camera; }

    // ---------------------------------------------------------------- primitives

    public void quad(Pass target, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, float alphaA, float alphaB, float alphaC, float alphaD) {
        if (pass != target || Math.max(Math.max(alphaA, alphaB), Math.max(alphaC, alphaD)) < .004f) return;
        vertex(a, rgb, alphaA);
        vertex(b, rgb, alphaB);
        vertex(c, rgb, alphaC);
        vertex(d, rgb, alphaD);
    }

    private void vertex(Vec3 p, int rgb, float alpha) {
        vertices.vertex(matrix, (float) (p.x - camera.x), (float) (p.y - camera.y), (float) (p.z - camera.z))
                .color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Mth.clamp((int) (alpha * 255), 0, 255)).endVertex();
    }

    /** Ruban tourne vers la camera, effile aux deux bouts, opaque au centre et fondu sur les bords. */
    public void strip(Pass target, Vec3[] points, float width, int rgb, float alpha) {
        if (pass != target || points.length < 2) return;
        int last = points.length - 1;
        Vec3 previousSide = null;
        for (int i = 0; i <= last; i++) {
            Vec3 along = points[Math.min(last, i + 1)].subtract(points[Math.max(0, i - 1)]);
            Vec3 side = along.cross(camera.subtract(points[i]));
            side = side.lengthSqr() < 1e-8 ? right : side.normalize();
            side = side.scale(width * .5 * Math.sqrt(Math.max(0, Math.sin(Math.PI * Mth.lerp(i / (double) last, .03, .97)))));
            if (previousSide != null) {
                Vec3 a = points[i - 1], b = points[i];
                quad(target, a.add(previousSide), a, b, b.add(side), rgb, 0, alpha, alpha, 0);
                quad(target, a, a.subtract(previousSide), b.subtract(side), b, rgb, alpha, 0, 0, alpha);
            }
            previousSide = side;
        }
    }

    /** Anneau doux dans le plan (u, v). */
    public void ring(Pass target, Vec3 center, Vec3 u, Vec3 v, float radius, float width, int rgb, float alpha) {
        if (pass != target || radius <= .01f) return;
        int segments = Mth.clamp((int) (radius * 10), 20, 72);
        float inner = Math.max(0, radius - width * .5f), outer = radius + width * .5f;
        for (int i = 0; i < segments; i++) {
            Vec3 a = direction(u, v, Mth.TWO_PI * i / segments), b = direction(u, v, Mth.TWO_PI * (i + 1) / segments);
            Vec3 midA = center.add(a.scale(radius)), midB = center.add(b.scale(radius));
            quad(target, center.add(a.scale(inner)), midA, midB, center.add(b.scale(inner)), rgb, 0, alpha, alpha, 0);
            quad(target, midA, center.add(a.scale(outer)), center.add(b.scale(outer)), midB, rgb, alpha, 0, 0, alpha);
        }
    }

    /** Disque dans le plan (u, v), d'une opacite au centre vers une autre au bord. */
    public void disc(Pass target, Vec3 center, Vec3 u, Vec3 v, float radius, int rgb, float middle, float edge) {
        if (pass != target || radius <= .01f) return;
        int segments = Mth.clamp((int) (radius * 14), 18, 48);
        for (int i = 0; i < segments; i++) {
            Vec3 a = center.add(direction(u, v, Mth.TWO_PI * i / segments).scale(radius));
            Vec3 b = center.add(direction(u, v, Mth.TWO_PI * (i + 1) / segments).scale(radius));
            quad(target, center, a, b, center, rgb, middle, edge, edge, middle);
        }
    }

    /**
     * Dechirure en lentille de `from` a `to` : deux feuilles noires, dentelees dans la direction `rise`
     * et ecartees de `thickness`, pour rester visible par la tranche. Bords violets.
     */
    public void tear(Vec3 from, Vec3 to, Vec3 rise, float half, float thickness, int seed, float alpha) {
        Vec3 delta = to.subtract(from);
        double length = delta.length();
        if (length < .05 || half < .01f || alpha < .01f) return;
        Vec3 side = delta.cross(rise).normalize();
        int segments = Mth.clamp((int) (length * 1.5), 6, 56);
        for (int sheet = -1; sheet <= 1; sheet += 2) {
            Vec3 highBefore = null, lowBefore = null;
            for (int i = 0; i <= segments; i++) {
                double t = i / (double) segments;
                float profile = (float) Math.pow(Math.sin(Math.PI * Mth.lerp(t, .02, .98)), .35);
                double gap = sheet * thickness * .5 * Math.sin(Math.PI * t);
                Vec3 center = from.add(delta.scale(t)).add(side.scale(gap));
                Vec3 high = center.add(rise.scale(half * profile * (.62f + .38f * noise(seed, i * 2))));
                Vec3 low = center.subtract(rise.scale(half * profile * (.62f + .38f * noise(seed, i * 2 + 1))));
                if (highBefore != null) {
                    quad(Pass.VOID, lowBefore, highBefore, high, low, BLACK, .95f * alpha, .95f * alpha, .95f * alpha, .95f * alpha);
                    if (sheet == 1) {
                        double edge = .10 + half * .11;
                        rim(highBefore, high, rise.scale(edge), alpha);
                        rim(lowBefore, low, rise.scale(-edge), alpha);
                    }
                }
                highBefore = high;
                lowBefore = low;
            }
        }
    }

    private void rim(Vec3 a, Vec3 b, Vec3 out, float alpha) {
        quad(Pass.GLOW, a, a.add(out), b.add(out), b, VIOLET, alpha, 0, 0, alpha);
        quad(Pass.GLOW, a.subtract(out.scale(.4)), a, b, b.subtract(out.scale(.4)), PALE, 0, .8f * alpha, .8f * alpha, 0);
    }

    /** Croissant de coupe dans le plan (u, v), de l'angle `start` a `end` ; la tete est a `end`. */
    public void arc(Vec3 center, Vec3 u, Vec3 v, float start, float end, float radius, float width, float alpha) {
        int segments = 18;
        for (int i = 0; i < segments; i++) {
            float t = i / (float) segments, next = (i + 1f) / segments;
            Vec3 a = direction(u, v, Mth.lerp(t, start, end)), b = direction(u, v, Mth.lerp(next, start, end));
            Vec3 outA = center.add(a.scale(radius)), outB = center.add(b.scale(radius));
            Vec3 inA = center.add(a.scale(radius - width * t)), inB = center.add(b.scale(radius - width * next));
            quad(Pass.VOID, inA, outA, outB, inB, BLACK, 0, .9f * alpha * t, .9f * alpha * next, 0);
            quad(Pass.GLOW, outA, center.add(a.scale(radius + .14f * t)), center.add(b.scale(radius + .14f * next)), outB,
                    VIOLET, alpha * t, 0, 0, alpha * next);
        }
    }

    /** Boite orientee : `u`, `v`, `w` sont ses demi-axes. */
    public void box(Vec3 center, Vec3 u, Vec3 v, Vec3 w, int rgb, float alpha) {
        Vec3[][] faces = {{u, v, w}, {u.scale(-1), v, w}, {v, u, w}, {v.scale(-1), u, w}, {w, u, v}, {w.scale(-1), u, v}};
        for (Vec3[] face : faces) {
            Vec3 c = center.add(face[0]);
            quad(Pass.VOID, c.subtract(face[1]).subtract(face[2]), c.add(face[1]).subtract(face[2]),
                    c.add(face[1]).add(face[2]), c.subtract(face[1]).add(face[2]), rgb, alpha, alpha, alpha, alpha);
        }
    }

    public static Vec3 direction(Vec3 u, Vec3 v, float angle) {
        return u.scale(Mth.cos(angle)).add(v.scale(Mth.sin(angle)));
    }

    /** Bruit stable de 0 a 1 : la forme ne doit pas trembler d'une image a l'autre. */
    public static float noise(int seed, int i) {
        int n = seed * 374761393 + i * 668265263;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) & 0xFFFF) / 65535f;
    }

    // ---------------------------------------------------------------- passes

    private static final class Types extends RenderType {
        static final RenderType VOID = type("dark_void", TRANSLUCENT_TRANSPARENCY, LEQUAL_DEPTH_TEST);
        static final RenderType GLOW = type("dark_glow", LIGHTNING_TRANSPARENCY, LEQUAL_DEPTH_TEST);
        static final RenderType SENSE = type("dark_sense", LIGHTNING_TRANSPARENCY, NO_DEPTH_TEST);

        private Types() {
            super("", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 256, false, false, () -> {}, () -> {});
        }

        /** Sans ecriture de profondeur : le lisere d'un effet ne decoupe pas le suivant. */
        private static RenderType type(String name, TransparencyStateShard blend, DepthTestStateShard depth) {
            return create(BlackClover.MODID + ":" + name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
                    4096, false, false, CompositeState.builder().setShaderState(POSITION_COLOR_SHADER)
                            .setTransparencyState(blend).setDepthTestState(depth).setCullState(NO_CULL)
                            .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class DarkShapesEvents {
        private DarkShapesEvents() {}

        @SubscribeEvent
        public static void onRenderLevel(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
            boolean dark = DarkFx.visible(), gravity = com.blackclover.mod.client.gravity.GravityShapes.visible();
            boolean elements = com.blackclover.mod.client.ElementFx.visible();
            boolean shadow = com.blackclover.mod.client.shadow.ShadowFx.visible();
            boolean named = com.blackclover.mod.client.NamedFx.visible();
            if (!dark && !gravity && !elements && !named && !shadow) return;
            MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
            for (Pass pass : Pass.values()) {
                RenderType type = switch (pass) {
                    case VOID -> Types.VOID;
                    case GLOW -> Types.GLOW;
                    case SENSE -> Types.SENSE;
                };
                DarkShapes shapes = new DarkShapes(pass, buffers.getBuffer(type), event.getPoseStack().last().pose(),
                        event.getCamera());
                if (dark) DarkFx.draw(shapes, event.getPartialTick());
                // La gravite de Lucifero reprend les memes passes : noir melange et liseres violets.
                if (gravity) com.blackclover.mod.client.gravity.GravityShapes.draw(shapes, event.getPartialTick());
                if (elements) com.blackclover.mod.client.ElementFx.draw(shapes, event.getPartialTick());
                if (named) com.blackclover.mod.client.NamedFx.draw(shapes, event.getPartialTick());
                if (shadow) com.blackclover.mod.client.shadow.ShadowFx.draw(shapes, event.getPartialTick());
                buffers.endBatch(type);
            }
        }
    }
}
