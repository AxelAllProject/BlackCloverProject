package com.blackclover.mod.client.dimension;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.DarkFx;
import com.blackclover.mod.client.VolumeMesh;
import com.blackclover.mod.client.judgment.JudgmentCamera;
import com.blackclover.mod.client.judgment.JudgmentPost;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.dark.DimensionTimeline;
import com.blackclover.mod.magic.dark.DimensionTimeline.Slice;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;

import static com.blackclover.mod.magic.dark.DimensionTimeline.*;

/**
 * Image de la Taillade dimensionnelle, a la fin du rendu du monde ({@code AFTER_LEVEL}, avec la vue reconstruite :
 * voir GUIDE_01, section 5) :
 * <ol>
 *     <li>etalonnage rouge, flash monochrome de la frappe ;</li>
 *     <li>tenebres opaques : dechirures du ciel, sphere de la dimension en deux moities, boule qui file, aura de
 *     Yami (tourbillon au sol, flammes, courants qui montent dans la lame, voile du katana) ;</li>
 *     <li>lumiere additive : liseres rouges de l'aura, ondes, trainee du coup de sabre, fissure, fente blanche
 *     entre les moities, tranchee, ligne qui traverse la cible, colonnes de lumiere qui montent des coupes ;</li>
 *     <li>halo sur les blancs.</li>
 * </ol>
 * Les volumes du decor sont fixes dans le monde ; seuls les rubans fins de l'aura (flammes, voile, courants) se
 * tournent vers la camera, comme la charge de la lame dans {@code DarkFx}.
 */
public final class DimensionRenderer {
    private static final VolumeMesh HALF = VolumeMesh.of("dimension_half");
    private static final VolumeMesh FISSURE = VolumeMesh.of("dimension_crack");
    private static final VolumeMesh TEAR = VolumeMesh.of("dimension_tear");
    private static final VolumeMesh SPEED = VolumeMesh.of("speed_lines");
    private static final int TEARS_COUNT = 9;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static ShaderInstance grade;

    private DimensionRenderer() {}

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void shaders(RegisterShadersEvent event) {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "dimension_grade"), DefaultVertexFormat.POSITION_TEX),
                        shader -> grade = shader);
            } catch (IOException failure) {
                grade = null;
                BlackClover.LOGGER.error("Etalonnage de la Taillade indisponible", failure);
            }
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("dimension_letterbox", (gui, graphics, partial, width, height) -> {
                float bars = letterbox(partial);
                if (bars <= 0) return;
                int size = Math.round(height * bars);
                graphics.fill(0, 0, width, size, 0xFF000000);
                graphics.fill(0, height - size, width, height, 0xFF000000);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void render(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && !DimensionClient.active().isEmpty()) frame(event);
        }

        /** Pendant un plan scripte, l'interface s'efface : seul le cadre noir reste. */
        @SubscribeEvent
        public static void hud(RenderGuiOverlayEvent.Pre event) {
            if (DimensionCamera.weight(event.getPartialTick()) < .5f || JudgmentCamera.weight(event.getPartialTick()) > 0) return;
            if (!event.getOverlay().id().getPath().equals("dimension_letterbox")) event.setCanceled(true);
        }
    }

    /** Bandes noires : pleines pour Yami, discretes pour la cible et les temoins proches. */
    static float letterbox(float partial) {
        float best = 0;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        for (DimensionClient.Active active : DimensionClient.active()) {
            float t = active.time(partial);
            float on = (float) (smooth(ramp(t, 0, 8)) * (1 - smooth(ramp(t, RELEASE - 4, RELEASE + 10)))) * active.presence(partial);
            if (active.mine() && BCConfig.CINEMATIC_CAMERA.get()) best = Math.max(best, .115f * on);
            else if (!active.byNpc) best = Math.max(best, .06f * on * DimensionClient.witness(active));
        }
        return best;
    }

    // ------------------------------------------------------------------ image

    private static void frame(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        DimensionClient.Active main = null;
        float strongest = 0;
        boolean any = false;
        for (DimensionClient.Active active : DimensionClient.active()) {
            float w = DimensionClient.witness(active) * active.presence(partial);
            any |= w > 0;
            // Une Taillade de PNJ ne pilote pas l'etalonnage : seules ses formes sont dessinees.
            if (active.byNpc) continue;
            if (w > strongest) {
                strongest = w;
                main = active;
            }
        }
        if (!any) return;
        boolean post = main != null && strongest > 0 && BCConfig.CINEMATIC_POST.get() && grade != null;
        if (post) {
            JudgmentPost.captureScene();
            uniforms(main, strongest, event, partial);
            JudgmentPost.drawPass(grade);
        } else if (main != null && strongest > 0) {
            veil(main, strongest, partial);
        }
        mc.getMainRenderTarget().bindWrite(true);
        Matrix4f view = view();
        for (DimensionClient.Active active : DimensionClient.active()) {
            float w = DimensionClient.witness(active) * active.presence(partial);
            if (w > 0) darkness(active, view, eye, partial, active.presence(partial));
        }
        for (DimensionClient.Active active : DimensionClient.active()) {
            float w = DimensionClient.witness(active) * active.presence(partial);
            if (w > 0) light(active, view, eye, partial, active.presence(partial));
        }
        if (post && JudgmentPost.bloomAvailable()) JudgmentPost.drawBloom(.7f * strongest);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        mc.getMainRenderTarget().bindWrite(true);
    }

    /** A l'etape AFTER_LEVEL, Forge passe la projection au lieu de la vue : on reprend la rotation de la camera. */
    private static Matrix4f view() {
        return new Matrix4f().set(new org.joml.Matrix3f(RenderSystem.getInverseViewRotationMatrix()).invert());
    }

    private static void uniforms(DimensionClient.Active active, float weight, RenderLevelStageEvent event, float partial) {
        float t = active.time(partial);
        float red = (float) (smooth(ramp(t, 0, 14)) * (1 - smooth(ramp(t, RELEASE - 4, RELEASE + 18)))) * weight;
        float dark = (float) ((.5 * smooth(ramp(t, TEARS, RAISE)) + .2 * aura(t)) * (1 - ramp(t, SLASH, SLASH + 4))
                + .5 * ramp(t, SLASH + 9, SLASH + 12) * (1 - ramp(t, IMPACT + 10, IMPACT + 40))) * weight;
        grade.safeGetUniform("ProjInv").set(new Matrix4f(event.getProjectionMatrix()).invert());
        grade.safeGetUniform("ViewInv").set(view().invert());
        grade.safeGetUniform("Red").set(red);
        grade.safeGetUniform("Dark").set(dark);
        grade.safeGetUniform("Bleach").set(bleach(t) * weight);
        float flash = flash(t) * weight;
        grade.safeGetUniform("Flash").set(flash, flash * .95f, flash * .95f);
        grade.safeGetUniform("Time").set(t);
    }

    /** Flash monochrome : la sphere blanchit a la frappe (1:36 de la reference), puis la coupe touche. */
    static float bleach(float t) {
        float b = 0;
        int done = CRACK + CRACK_RUN;
        if (t >= done) b = (float) (ramp(t, done, done + 1.5) * (1 - smooth(ramp(t, done + 3, done + 7)))) * .78f;
        if (t >= IMPACT) b = Math.max(b, (float) (ramp(t, IMPACT, IMPACT + 1) * (1 - smooth(ramp(t, IMPACT + 3, IMPACT + 9)))) * .55f);
        return b;
    }

    private static float flash(float t) {
        float f = 0;
        if (t >= SPLIT) f += (float) Math.pow(1 - ramp(t, SPLIT, SPLIT + 8), 2) * .22f;
        if (t >= IMPACT) f += (float) Math.pow(1 - ramp(t, IMPACT, IMPACT + 10), 2.5) * .3f;
        return f;
    }

    /** Sans shaders : voile multiplicatif rouge. */
    private static void veil(DimensionClient.Active active, float weight, float partial) {
        float t = active.time(partial);
        float red = (float) (smooth(ramp(t, 0, 14)) * (1 - smooth(ramp(t, RELEASE - 4, RELEASE + 18)))) * weight;
        if (red <= .01f) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.getModelViewStack().pushPose();
        RenderSystem.getModelViewStack().setIdentity();
        RenderSystem.applyModelViewMatrix();
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float r = 1 - red * .1f, g = 1 - red * .72f, b = 1 - red * .7f;
        buffer.vertex(-1, -1, 0).color(r, g, b, 1).endVertex();
        buffer.vertex(1, -1, 0).color(r, g, b, 1).endVertex();
        buffer.vertex(1, 1, 0).color(r, g, b, 1).endVertex();
        buffer.vertex(-1, 1, 0).color(r, g, b, 1).endVertex();
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.setProjectionMatrix(projection, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.getModelViewStack().popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.defaultBlendFunc();
    }

    // ------------------------------------------------------------------ pinceau

    /** Lot de triangles colores, relatifs a la camera, multiplies par la vue reconstruite. */
    private static final class Pen {
        final Matrix4f view;
        final Vec3 eye;
        final BufferBuilder buffer;

        Pen(Matrix4f view, Vec3 eye, boolean additive) {
            this.view = view;
            this.eye = eye;
            RenderSystem.enableBlend();
            if (additive) {
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                RenderSystem.depthMask(false);
            } else {
                RenderSystem.defaultBlendFunc();
                RenderSystem.depthMask(true);
            }
            RenderSystem.enableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        }

        void vertex(Vec3 p, float r, float g, float b, float a) {
            buffer.vertex(view, (float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z))
                    .color(Math.min(1, r), Math.min(1, g), Math.min(1, b), Mth.clamp(a, 0, 1)).endVertex();
        }

        /** Quad p0 p1 p2 p3, alpha par sommet. */
        void quad(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a0, float a1, float a2, float a3) {
            vertex(p0, r, g, b, a0);
            vertex(p1, r, g, b, a1);
            vertex(p2, r, g, b, a2);
            vertex(p0, r, g, b, a0);
            vertex(p2, r, g, b, a2);
            vertex(p3, r, g, b, a3);
        }

        void end() {
            BufferUploader.drawWithShader(buffer.end());
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
        }
    }

    /**
     * Pose un maillage de Blender dans le repere (right, up, forward), mis a l'echelle par axe. {@code reveal} :
     * seuls les triangles dont la progression (canal g) est atteinte sont dessines (fissure, dechirure) ; negatif,
     * tout est dessine et g est une lueur. Couleur : coeur au centre, liseré face au bord, lueur vers {@code glow}.
     */
    private static void mesh(Pen pen, VolumeMesh volume, Vec3 origin, Vec3 right, Vec3 up, Vec3 forward,
                             double sx, double sy, double sz, float reveal, float[] core, float[] rim, float[] glow,
                             float alpha) {
        float[] m = volume.triangles();
        if (m == null || alpha <= .01f) return;
        for (int i = 0; i + 20 < m.length; i += 21) {
            if (reveal >= 0 && Math.max(m[i + 6], Math.max(m[i + 13], m[i + 20])) > reveal) continue;
            for (int v = i; v < i + 21; v += 7) {
                double x = m[v] * sx, y = m[v + 1] * sy, z = m[v + 2] * sz;
                Vec3 p = origin.add(right.scale(x)).add(up.scale(y)).add(forward.scale(z));
                float g = reveal >= 0 ? 1 : m[v + 6];
                double nx = m[v + 3] * Math.signum(sx), ny = m[v + 4], nz = m[v + 5];
                Vec3 n = right.scale(nx).add(up.scale(ny)).add(forward.scale(nz));
                Vec3 toward = p.subtract(pen.eye);
                double facing = Math.abs(n.dot(toward)) / (toward.length() + 1e-4);
                float edge = (float) Math.pow(1 - facing, 2.2);
                float r = core[0] + (rim[0] - core[0]) * edge, gr = core[1] + (rim[1] - core[1]) * edge, b = core[2] + (rim[2] - core[2]) * edge;
                float k = reveal >= 0 ? 0 : Mth.clamp((g - .05f) * 1.4f, 0, 1);
                pen.vertex(p, r + (glow[0] - r) * k, gr + (glow[1] - gr) * k, b + (glow[2] - b) * k, alpha);
            }
        }
    }

    /** Colonne fine : deux plans verticaux croises, coeur opaque en bas qui s'efface vers le haut. */
    private static void beam(Pen pen, Vec3 base, double height, double width, Vec3 a, Vec3 b, float r, float g, float bl,
                             float alpha, float topAlpha) {
        Vec3 top = base.add(0, height, 0);
        for (Vec3 axis : new Vec3[] {a, b}) {
            Vec3 w = axis.scale(width);
            pen.quad(base.subtract(w), base.add(w), top.add(w), top.subtract(w), r, g, bl, alpha, alpha, topAlpha, topAlpha);
        }
    }

    // ------------------------------------------------------------------ tenebres

    private static final float[] TEAR_CORE = {.025f, 0, .006f}, TEAR_RIM = {.18f, .01f, .02f};
    private static final float[] SPHERE_CORE = {.05f, 0, .012f}, SPHERE_RIM = {.9f, .14f, .11f}, SPHERE_VEIN = {.5f, .05f, .05f};
    private static final float[] WHITE_CORE = {.93f, .92f, .92f}, WHITE_RIM = {.62f, .6f, .62f}, WHITE_VEIN = {.55f, .55f, .58f};
    private static final float[] CUT_FACE = {1f, .9f, .9f};
    private static final float[] BLADE_CORE = {.03f, 0, .01f};

    private static void darkness(DimensionClient.Active active, Matrix4f view, Vec3 eye, float partial, float presence) {
        float t = active.time(partial);
        if (t > RUN_END + 6) return;
        Pen pen = new Pen(view, eye, false);
        tears(pen, active, t, presence);
        sphere(pen, active, t, presence);
        ball(pen, active, t, presence);
        vortex(pen, active, t, partial, presence, false);
        flames(pen, active, t, partial, presence, false);
        streams(pen, active, t, partial, presence, false);
        cloak(pen, active, t, partial, presence, false);
        pen.end();
    }

    /** Dechirures noires dans le ciel au-dessus de la cible, ouvertes l'une apres l'autre, refermees a la fente. */
    private static void tears(Pen pen, DimensionClient.Active active, float t, float presence) {
        if (t < TEARS || t > SPLIT + 12) return;
        RandomSource random = RandomSource.create(active.packet.seed() * 31 + 7);
        Vec3 d = active.heading, s = new Vec3(-d.z, 0, d.x);
        Vec3 aim = active.aim();
        float close = (float) (1 - smooth(ramp(t, SPLIT, SPLIT + 12)));
        for (int i = 0; i < TEARS_COUNT; i++) {
            double along = -6 + random.nextDouble() * 34, side = (random.nextDouble() * 2 - 1) * 34;
            double height = 22 + random.nextDouble() * 22, size = 16 + random.nextDouble() * 26;
            double turn = (random.nextDouble() * 2 - 1) * .5;
            float open = (float) ramp(t, TEARS + i * 1.7, TEARS + i * 1.7 + 9);
            if (open <= 0) continue;
            Vec3 top = aim.add(d.scale(along)).add(s.scale(side)).add(0, height + size * .5, 0);
            Vec3 normal = d.scale(Math.cos(turn)).add(s.scale(Math.sin(turn)));
            Vec3 right = new Vec3(-normal.z, 0, normal.x);
            mesh(pen, TEAR, top, right, UP, normal, size, size, 1, open, TEAR_CORE, TEAR_RIM, TEAR_RIM, .96f * close * presence);
        }
    }

    /**
     * Sphere de la dimension : se forme d'un coup a la frappe, blanchit dans le flash, se fissure puis se fend en
     * deux moities qui s'ecartent et s'evanouissent. La moitie gauche est la droite en miroir.
     */
    private static void sphere(Pen pen, DimensionClient.Active active, float t, float presence) {
        if (t < FORM || t > SPLIT + 20) return;
        Vec3 center = DimensionTimeline.sphereCenter(active.origin(), active.aim());
        Vec3 d = active.heading, s = new Vec3(-d.z, 0, d.x);
        double radius = sphereRadius(active) * back(ramp(t, FORM, FORM + 5));
        float vanish = (float) smooth(ramp(t, SPLIT + 4, SPLIT + 11));
        radius *= 1 - .25 * vanish;
        double apart = radius * .6 * smooth(ramp(t, SPLIT, SPLIT + 10));
        float white = bleach(t) / .78f;
        float[] core = mix(SPHERE_CORE, WHITE_CORE, white), rim = mix(SPHERE_RIM, WHITE_RIM, white);
        // La face de coupe n'est vue qu'une fois la sphere fendue : avant, elle reste sombre comme la surface.
        float[] glow = t < SPLIT ? mix(SPHERE_VEIN, WHITE_VEIN, white) : CUT_FACE;
        float alpha = (1 - vanish) * presence;
        mesh(pen, HALF, center.add(s.scale(apart)), s, UP, d, radius, radius, radius, -1, core, rim, glow, alpha);
        mesh(pen, HALF, center.subtract(s.scale(apart)), s, UP, d, -radius, radius, radius, -1, core, rim, glow, alpha);
    }

    // ------------------------------------------------------------------ aura

    static double sphereRadius(DimensionClient.Active active) {
        return DimensionTimeline.sphereRadius(active.origin(), active.aim());
    }

    private static final float[] AURA_RED = {.95f, .13f, .1f};
    private static final int FLAMES = 18, ARMS = 6, STREAMS = 6;

    /**
     * Garde et pointe du katana de Yami, lues sur son modele (os {@code blade_base} et {@code blade_tip}). Sans
     * modele (apparence vanilla, lanceur hors de vue), un sabre leve au-dessus de sa tete.
     */
    static Vec3[] katana(DimensionClient.Active active, float partial) {
        int id = active.packet.casterId();
        Vec3 tip = DarkFx.bladeTip(id, partial), base = DarkFx.bladeBase(id, partial);
        if (tip == Vec3.ZERO || base == Vec3.ZERO || tip.distanceToSqr(base) < 1e-3) {
            base = active.casterPosition(partial).add(0, 2.2, 0);
            tip = base.add(active.heading.scale(.25)).add(0, 1.05, 0);
        }
        return new Vec3[] {base, tip};
    }

    /** Le voile de tenebres prolonge la pointe : il s'allonge avec l'aura et reste pendant le coup. */
    private static double cloakLength(float t) {
        return .25 + 1.5 * aura(t) * (1 - smooth(ramp(t, SLASH + 4, SLASH + 14)));
    }

    /** Presence du voile sur la lame : des que Yami leve le sabre, jusqu'apres le coup. */
    private static float cloakVisible(float t) {
        return (float) (smooth(ramp(t, RAISE, RAISE + 10)) * (1 - smooth(ramp(t, SLASH + 6, SLASH + 16))));
    }

    /** Aura au sol et flammes : elles montent avec l'aura, puis sont aspirees dans la lame au silence. */
    private static float groundVisible(float t) {
        return (float) (smooth(ramp(t, RAISE + 2, GATHER)) * (1 - smooth(ramp(t, SILENCE - 2, SILENCE + 6))));
    }

    /** Aspiration de l'aura dans la lame : 0 avant le silence, 1 quand tout y est entre. */
    private static double suck(float t) {
        return smooth(ramp(t, SILENCE - 6, SILENCE + 6));
    }

    /** Ruban tourne vers la camera le long de points : coeur au milieu, bords qui s'effacent. */
    private static void ribbon(Pen pen, Vec3[] points, double[] widths, float[] color, float[] alphas, float edge) {
        int n = points.length;
        Vec3[] sides = new Vec3[n];
        for (int i = 0; i < n; i++) {
            Vec3 tangent = points[Math.min(n - 1, i + 1)].subtract(points[Math.max(0, i - 1)]);
            Vec3 side = tangent.cross(points[i].subtract(pen.eye));
            sides[i] = side.lengthSqr() < 1e-8 ? Vec3.ZERO : side.normalize().scale(widths[i]);
        }
        for (int i = 0; i + 1 < n; i++) {
            Vec3 a = points[i], b = points[i + 1];
            float aa = alphas[i], ab = alphas[i + 1];
            pen.quad(a.subtract(sides[i]), b.subtract(sides[i + 1]), b, a, color[0], color[1], color[2], aa * edge, ab * edge, ab, aa);
            pen.quad(a.add(sides[i]), b.add(sides[i + 1]), b, a, color[0], color[1], color[2], aa * edge, ab * edge, ab, aa);
        }
    }

    /**
     * Le voile de tenebres du katana (« Dark Cloaked ») : des langues noires lechent la lame et la prolongent, de
     * plus en plus hautes pendant que l'aura monte, serrees et tremblantes au silence. {@code glow} : passe
     * additive (lisere rouge, fil blanc du tranchant au silence) ; sinon le corps noir.
     */
    private static void cloak(Pen pen, DimensionClient.Active active, float t, float partial, float presence, boolean glow) {
        float visible = cloakVisible(t) * presence;
        if (visible <= .01f) return;
        Vec3[] katana = katana(active, partial);
        Vec3 base = katana[0], dir = katana[1].subtract(base);
        double blade = dir.length();
        dir = dir.scale(1 / blade);
        double length = blade + cloakLength(t);
        double a = aura(t), tight = suck(t);
        Vec3 side = dir.cross(base.subtract(pen.eye));
        side = side.lengthSqr() < 1e-8 ? new Vec3(1, 0, 0) : side.normalize();
        int tongues = 4, n = 12;
        for (int k = 0; k < tongues; k++) {
            Vec3[] points = new Vec3[n];
            double[] widths = new double[n];
            float[] alphas = new float[n];
            double reach = length * (.82 + .18 * Math.sin(t * .37 + k * 2.1));
            for (int i = 0; i < n; i++) {
                double u = i / (n - 1.0);
                // Les langues ondulent de part et d'autre de la lame, plus fort vers la pointe ; serrees au silence.
                double wave = Math.sin(t * (.55 + .08 * k) - u * 7 + k * 1.9) * (.06 + .32 * a) * u * (1 - .8 * tight);
                points[i] = base.add(dir.scale(-.1 + u * reach)).add(side.scale(wave));
                widths[i] = (.07 + .2 * a + .06 * k) * Math.sin(Math.PI * Math.min(1, .15 + u * .95)) * (1 - .45 * tight);
                alphas[i] = (float) (visible * (1 - Math.pow(u, 3)));
            }
            if (glow) {
                for (int i = 0; i < n; i++) widths[i] *= 1.7;
                float[] rim = new float[n];
                for (int i = 0; i < n; i++) rim[i] = alphas[i] * (.3f + .4f * (float) a);
                ribbon(pen, points, widths, AURA_RED, rim, 0);
            } else {
                float[] dark = new float[n];
                for (int i = 0; i < n; i++) dark[i] = alphas[i] * .92f;
                ribbon(pen, points, widths, BLADE_CORE, dark, .1f);
            }
        }
        if (glow && tight > .01) {
            // Au silence, toute l'aura est entree dans la lame : un fil blanc tremble le long du tranchant.
            Vec3[] points = new Vec3[n];
            double[] widths = new double[n];
            float[] alphas = new float[n];
            for (int i = 0; i < n; i++) {
                double u = i / (n - 1.0);
                double shiver = Math.sin(t * 9.1 + u * 13) * .02;
                points[i] = base.add(dir.scale(u * length)).add(side.scale(shiver));
                widths[i] = .035 + .03 * Math.sin(Math.PI * u);
                alphas[i] = (float) (visible * tight * (1 - Math.pow(u, 4)));
            }
            ribbon(pen, points, widths, new float[] {1, .95f, .95f}, alphas, 0);
        }
    }

    /**
     * Tourbillon de tenebres au sol, sous Yami : des bras en spirale tournent vers lui et s'etendent avec l'aura,
     * sur une flaque noire ; au silence, ils se resserrent et disparaissent dans la lame.
     */
    private static void vortex(Pen pen, DimensionClient.Active active, float t, float partial, float presence, boolean glow) {
        float visible = groundVisible(t) * presence;
        if (visible <= .01f) return;
        Vec3 feet = active.casterPosition(partial);
        double y = active.ground(feet.x, feet.z) + .06;
        Vec3 center = new Vec3(feet.x, Math.max(y, feet.y + .04), feet.z);
        double radius = (1.6 + 6.4 * aura(t)) * (1 - .85 * suck(t));
        if (!glow) {
            int sides = 40;
            for (int i = 0; i < sides; i++) {
                double a0 = Mth.TWO_PI * i / sides, a1 = Mth.TWO_PI * (i + 1) / sides;
                pen.vertex(center, BLADE_CORE[0], BLADE_CORE[1], BLADE_CORE[2], .72f * visible);
                pen.vertex(center.add(Math.cos(a0) * radius * .75, 0, Math.sin(a0) * radius * .75), BLADE_CORE[0], BLADE_CORE[1], BLADE_CORE[2], 0);
                pen.vertex(center.add(Math.cos(a1) * radius * .75, 0, Math.sin(a1) * radius * .75), BLADE_CORE[0], BLADE_CORE[1], BLADE_CORE[2], 0);
            }
        }
        int steps = 22;
        for (int arm = 0; arm < ARMS; arm++) {
            for (int i = 0; i < steps; i++) {
                double u0 = i / (double) steps, u1 = (i + 1) / (double) steps;
                Vec3 p0 = spiral(center, radius, arm, u0, t), p1 = spiral(center, radius, arm, u1, t);
                Vec3 out0 = p0.subtract(center).normalize(), out1 = p1.subtract(center).normalize();
                Vec3 w0 = new Vec3(-out0.z, 0, out0.x).scale(.12 + .5 * u0 * (1 - u0) * 2);
                Vec3 w1 = new Vec3(-out1.z, 0, out1.x).scale(.12 + .5 * u1 * (1 - u1) * 2);
                float a0 = (float) (visible * Math.sin(Math.PI * u0)), a1 = (float) (visible * Math.sin(Math.PI * u1));
                if (glow) {
                    pen.quad(p0.subtract(w0.scale(.3)), p1.subtract(w1.scale(.3)), p1.add(w1.scale(.3)), p0.add(w0.scale(.3)),
                            AURA_RED[0], AURA_RED[1], AURA_RED[2], .55f * a0, .55f * a1, .55f * a1, .55f * a0);
                } else {
                    pen.quad(p0.subtract(w0), p1.subtract(w1), p1.add(w1), p0.add(w0),
                            BLADE_CORE[0], BLADE_CORE[1], BLADE_CORE[2], .85f * a0, .85f * a1, .85f * a1, .85f * a0);
                }
            }
        }
    }

    /** Point d'un bras du tourbillon a la fraction u du rayon : la spirale tourne et s'enroule vers le centre. */
    private static Vec3 spiral(Vec3 center, double radius, int arm, double u, float t) {
        double angle = Mth.TWO_PI * arm / ARMS + u * 2.4 - t * .16;
        double r = Math.max(.25, radius * u);
        return center.add(Math.cos(angle) * r, .01 * arm, Math.sin(angle) * r);
    }

    /**
     * Flammes de tenebres en couronne autour de Yami, qui montent et ondulent avec l'aura ; au silence leurs
     * pointes se penchent vers la lame, comme aspirees.
     */
    private static void flames(Pen pen, DimensionClient.Active active, float t, float partial, float presence, boolean glow) {
        float visible = groundVisible(t) * presence;
        if (visible <= .01f) return;
        Vec3 feet = active.casterPosition(partial);
        double ground = Math.max(active.ground(feet.x, feet.z), feet.y);
        Vec3[] katana = katana(active, partial);
        Vec3 into = katana[0].lerp(katana[1], .6);
        double a = aura(t), pull = suck(t);
        int n = 8;
        for (int f = 0; f < FLAMES; f++) {
            double angle = Mth.TWO_PI * f / FLAMES + t * .035 + Math.sin(f * 3.7) * .2;
            double ring = 1.3 + 1.6 * a + .5 * Math.sin(f * 2.3);
            double height = (1 + 3.4 * a) * (.65 + .35 * Math.sin(t * .42 + f * 1.31)) * (f % 3 == 0 ? 1.3 : 1);
            Vec3 root = new Vec3(feet.x + Math.cos(angle) * ring, ground, feet.z + Math.sin(angle) * ring);
            Vec3[] points = new Vec3[n];
            double[] widths = new double[n];
            float[] alphas = new float[n];
            for (int i = 0; i < n; i++) {
                double u = i / (n - 1.0);
                double sway = Math.sin(t * .6 + f * 2.1 + u * 4) * .35 * u;
                Vec3 up = root.add(Math.cos(angle + 1.57) * sway, height * u, Math.sin(angle + 1.57) * sway);
                // Aspiration : les flammes se couchent vers la lame, la pointe la premiere.
                points[i] = up.lerp(into, pull * Math.pow(u, .7));
                widths[i] = (.2 + .25 * a) * (1 - u * .85) * (glow ? 1.6 : 1);
                alphas[i] = (float) (visible * (1 - u) * (1 - .4 * pull));
            }
            // Pres de la camera, une flamme devient un grand pan translucide : elle s'efface.
            float near = (float) Mth.clamp((root.distanceTo(pen.eye) - 2.5) / 3, 0, 1);
            if (glow) {
                for (int i = 0; i < n; i++) alphas[i] *= .26f * near;
                ribbon(pen, points, widths, AURA_RED, alphas, 0);
            } else {
                for (int i = 0; i < n; i++) alphas[i] *= .7f * near;
                ribbon(pen, points, widths, BLADE_CORE, alphas, .05f);
            }
        }
    }

    /**
     * Courants de tenebres qui montent en spirale du sol jusque dans la lame, plus nombreux a mesure que l'aura
     * monte : l'aura des alentours rentre dans le katana.
     */
    private static void streams(Pen pen, DimensionClient.Active active, float t, float partial, float presence, boolean glow) {
        float visible = (float) (smooth(ramp(t, GATHER - 6, GATHER + 6)) * (1 - smooth(ramp(t, SILENCE, SILENCE + 5)))) * presence;
        if (visible <= .01f) return;
        Vec3 feet = active.casterPosition(partial);
        Vec3[] katana = katana(active, partial);
        double a = aura(t);
        int n = 14;
        for (int k = 0; k < STREAMS; k++) {
            if (k > 1 + a * STREAMS) break;
            double phase = (t * .045 + k / (double) STREAMS) % 1;
            double angle = Mth.TWO_PI * k / STREAMS + t * .05;
            double ring = 3 + 4.5 * a;
            Vec3 root = feet.add(Math.cos(angle) * ring, .1, Math.sin(angle) * ring);
            Vec3 end = katana[0].lerp(katana[1], .3 + .5 * ((k * .37) % 1));
            Vec3[] points = new Vec3[n];
            double[] widths = new double[n];
            float[] alphas = new float[n];
            for (int i = 0; i < n; i++) {
                double u = i / (n - 1.0);
                // Spirale qui se resserre en montant ; la tete du courant avance, la queue s'efface.
                double turn = angle + u * 2.2;
                double r = ring * (1 - u) * (1 - u);
                Vec3 p = feet.add(Math.cos(turn) * r, 0, Math.sin(turn) * r).lerp(end, u * u);
                points[i] = new Vec3(p.x, root.y + (end.y - root.y) * (1 - Math.pow(1 - u, 1.6)), p.z);
                widths[i] = (.09 + .1 * a) * (glow ? 1.8 : 1);
                double head = Mth.clamp((phase * 1.4 - u) * 4, 0, 1) * Mth.clamp((u - phase * 1.4 + .9) * 3, 0, 1);
                alphas[i] = (float) (visible * head * (glow ? .45 : .75));
            }
            ribbon(pen, points, widths, glow ? AURA_RED : BLADE_CORE, alphas, glow ? 0 : .1f);
        }
    }

    /** Ondes de l'aura : a chaque pulsation, un anneau rouge file au ras du sol depuis Yami. */
    private static void pulses(Pen pen, DimensionClient.Active active, float t, float partial, float presence) {
        Vec3 feet = active.casterPosition(partial);
        double y = Math.max(active.ground(feet.x, feet.z), feet.y) + .1;
        for (int i = 0; i < PULSES.length; i++) {
            float age = t - PULSES[i];
            if (age < 0 || age > 12) continue;
            double k = age / 12.0;
            double radius = 1 + 15 * (1 - Math.pow(1 - k, 2.2));
            float alpha = (float) (Math.pow(1 - k, 1.5) * (.45 + .1 * i)) * presence;
            int sides = 48;
            double width = .35 + .9 * k;
            for (int s = 0; s < sides; s++) {
                double a0 = Mth.TWO_PI * s / sides, a1 = Mth.TWO_PI * (s + 1) / sides;
                Vec3 i0 = new Vec3(feet.x + Math.cos(a0) * radius, y, feet.z + Math.sin(a0) * radius);
                Vec3 i1 = new Vec3(feet.x + Math.cos(a1) * radius, y, feet.z + Math.sin(a1) * radius);
                Vec3 o0 = new Vec3(feet.x + Math.cos(a0) * (radius + width), y + .25, feet.z + Math.sin(a0) * (radius + width));
                Vec3 o1 = new Vec3(feet.x + Math.cos(a1) * (radius + width), y + .25, feet.z + Math.sin(a1) * (radius + width));
                pen.quad(i0, i1, o1, o0, 1, .35f, .3f, alpha, alpha, 0, 0);
            }
        }
    }

    /** Garde la trace du katana pendant le coup : chaque image ajoute une position de la lame et de son voile. */
    private static void sample(DimensionClient.Active active, float t, float partial) {
        var trail = active.trail;
        trail.removeIf(sample -> t - sample.time() > TRAIL_LIFE || sample.time() > t);
        if (t < SLASH - SWING - 1 || t > SLASH + 5) return;
        if (!trail.isEmpty() && t - trail.get(trail.size() - 1).time() < .05f) return;
        Vec3[] katana = katana(active, partial);
        Vec3 dir = katana[1].subtract(katana[0]).normalize();
        trail.add(new DimensionClient.BladeSample(t, katana[0].lerp(katana[1], .3), katana[1].add(dir.scale(cloakLength(t)))));
    }

    private static final float TRAIL_LIFE = 6;

    /**
     * Trainee du coup de sabre : un arc blanc borde de rouge que la lame et son voile laissent derriere eux.
     * C'est la vraie lame de Yami qui la trace, image par image : on voit que c'est son geste qui tranche. Seul un
     * mouvement rapide en laisse une, quel que soit le tick exact du coup : le tremblement ou la garde n'en font pas.
     */
    private static void trail(Pen pen, DimensionClient.Active active, float t, float presence) {
        var trail = active.trail;
        for (int i = 0; i + 1 < trail.size(); i++) {
            DimensionClient.BladeSample a = trail.get(i), b = trail.get(i + 1);
            Vec3 da = a.outer().subtract(a.inner()).normalize(), db = b.outer().subtract(b.inner()).normalize();
            double turn = Math.toDegrees(Math.acos(Mth.clamp(da.dot(db), -1, 1))) / Math.max(.05, b.time() - a.time());
            float speed = (float) Mth.clamp((turn - 10) / 25, 0, 1);
            if (speed <= 0) continue;
            float fa = (float) Math.pow(Mth.clamp(1 - (t - a.time()) / TRAIL_LIFE, 0, 1), 1.6) * presence * speed;
            float fb = (float) Math.pow(Mth.clamp(1 - (t - b.time()) / TRAIL_LIFE, 0, 1), 1.6) * presence * speed;
            Vec3 ma = a.inner().lerp(a.outer(), .72), mb = b.inner().lerp(b.outer(), .72);
            pen.quad(a.inner(), b.inner(), mb, ma, 1, .3f, .26f, 0, 0, .5f * fb, .5f * fa);
            pen.quad(ma, mb, b.outer(), a.outer(), 1, .96f, .95f, .6f * fa, .6f * fb, fb, fa);
        }
    }

    /** La boule sombre qui file le long de la tranchee devant la coupe (1:40 de la reference). */
    private static void ball(Pen pen, DimensionClient.Active active, float t, float presence) {
        if (t <= SPLIT + 1 || t >= RUN_END) return;
        Vec3 at = active.along(active.front(t));
        Vec3 d = active.heading, s = new Vec3(-d.z, 0, d.x);
        double ground = active.ground(at.x, at.z);
        double radius = 2.3 * (1 - .6 * ramp(t, IMPACT, RUN_END));
        Vec3 center = new Vec3(at.x, ground + radius * .7, at.z);
        float spin = t * .9f;
        Vec3 up = UP.scale(Math.cos(spin)).add(d.scale(Math.sin(spin)));
        Vec3 fwd = d.scale(Math.cos(spin)).subtract(UP.scale(Math.sin(spin)));
        float alpha = (float) (1 - ramp(t, RUN_END - 4, RUN_END)) * presence;
        mesh(pen, HALF, center, s, up, fwd, radius, radius, radius, -1, SPHERE_CORE, SPHERE_RIM, SPHERE_VEIN, alpha);
        mesh(pen, HALF, center, s, up, fwd, -radius, radius, radius, -1, SPHERE_CORE, SPHERE_RIM, SPHERE_VEIN, alpha);
    }

    // ------------------------------------------------------------------ lumiere

    private static void light(DimensionClient.Active active, Matrix4f view, Vec3 eye, float partial, float presence) {
        float t = active.time(partial);
        Pen pen = new Pen(view, eye, true);
        crack(pen, active, t, presence);
        gap(pen, active, t, presence, eye);
        trench(pen, active, t, presence);
        line(pen, active, t, partial, presence);
        pillars(pen, active, t, presence);
        vortex(pen, active, t, partial, presence, true);
        flames(pen, active, t, partial, presence, true);
        streams(pen, active, t, partial, presence, true);
        cloak(pen, active, t, partial, presence, true);
        pulses(pen, active, t, partial, presence);
        sample(active, t, partial);
        trail(pen, active, t, presence);
        pen.end();
        speed(active, view, eye, t, presence);
    }

    /** Fissure blanche qui court du sommet de la sphere jusqu'en bas, avec son halo. */
    private static void crack(Pen pen, DimensionClient.Active active, float t, float presence) {
        if (t < CRACK || t > SPLIT + 6) return;
        Vec3 center = DimensionTimeline.sphereCenter(active.origin(), active.aim());
        Vec3 d = active.heading, s = new Vec3(-d.z, 0, d.x);
        double radius = sphereRadius(active);
        // Le coup vient de tomber : la fissure court du sommet au bas, vite d'abord, puis elle ralentit.
        float reveal = (float) (1 - Math.pow(1 - ramp(t, CRACK, CRACK + CRACK_RUN), 2));
        float alpha = (float) (1 - ramp(t, SPLIT + 1, SPLIT + 6)) * presence;
        float[] white = {1, 1, 1};
        mesh(pen, FISSURE, center, s, UP, d, radius, radius, radius, reveal, white, white, white, alpha);
        mesh(pen, FISSURE, center, s, UP, d, radius * 5, radius * 1.002, radius * 1.002, reveal, new float[] {1, .7f, .7f},
                new float[] {1, .7f, .7f}, white, .28f * alpha);
    }

    /** Fente blanche entre les moities : disque vertical dans le plan de la coupe, vu de chant depuis Yami. */
    private static void gap(Pen pen, DimensionClient.Active active, float t, float presence, Vec3 eye) {
        if (t < SPLIT || t > SPLIT + 14) return;
        Vec3 center = DimensionTimeline.sphereCenter(active.origin(), active.aim());
        Vec3 d = active.heading;
        double radius = sphereRadius(active) * (1 - .3 * ramp(t, SPLIT + 6, SPLIT + 14));
        // Vue de chant (depuis Yami), la fente est une lame de lumiere ; vue de face (plan aerien lateral), un
        // disque blanc additif emplirait l'ecran : il s'efface d'autant.
        Vec3 side = new Vec3(-d.z, 0, d.x);
        Vec3 toward = center.subtract(eye);
        double facing = toward.lengthSqr() < 1e-4 ? 1 : Math.abs(toward.normalize().dot(side));
        float alpha = (float) (ramp(t, SPLIT, SPLIT + 1.5) * (1 - smooth(ramp(t, SPLIT + 4, SPLIT + 14)))
                * (1 - .85 * facing)) * presence;
        int sides = 48;
        for (int i = 0; i < sides; i++) {
            double a0 = Mth.TWO_PI * i / sides, a1 = Mth.TWO_PI * (i + 1) / sides;
            Vec3 p0 = center.add(UP.scale(Math.cos(a0) * radius)).add(d.scale(Math.sin(a0) * radius));
            Vec3 p1 = center.add(UP.scale(Math.cos(a1) * radius)).add(d.scale(Math.sin(a1) * radius));
            pen.vertex(center, 1, 1, 1, alpha);
            pen.vertex(p0, 1, .85f, .85f, 0);
            pen.vertex(p1, 1, .85f, .85f, 0);
        }
    }

    /**
     * La tranchee : un voile de lumiere froide monte de la coupe, haut au front, plus bas derriere, puis s'eteint.
     * C'est la « dimension » qu'on apercoit dans la fente (bleu pale dans la reference).
     */
    private static void trench(Pen pen, DimensionClient.Active active, float t, float presence) {
        if (t <= SPLIT || t > RELEASE + 10) return;
        double front = active.front(t);
        float fade = (float) (1 - smooth(ramp(t, IMPACT + 24, RELEASE + 10))) * presence;
        if (fade <= 0) return;
        for (double a = LEAD; a < front; a += 1.5) {
            double b = Math.min(front, a + 1.5);
            Vec3 pa = active.along(a), pb = active.along(b);
            double ga = active.ground(pa.x, pa.z), gb = active.ground(pb.x, pb.z);
            double behind = Math.max(0, front - b);
            double height = 1.2 + 9 * Math.exp(-behind / 6) * (t < RUN_END ? 1 : 1 - ramp(t, RUN_END, RUN_END + 10)) + 1.5 * fade;
            float alpha = (float) (.75 * Math.exp(-behind / 30) + .3) * fade;
            Vec3 a0 = new Vec3(pa.x, ga - .6, pa.z), b0 = new Vec3(pb.x, gb - .6, pb.z);
            pen.quad(a0, b0, b0.add(0, height, 0), a0.add(0, height, 0), .78f, .95f, 1, alpha, alpha, 0, 0);
        }
    }

    /** Ligne blanche verticale qui traverse la cible au moment de la coupe, puis s'ouvre et s'efface. */
    private static void line(Pen pen, DimensionClient.Active active, float t, float partial, float presence) {
        if (t < IMPACT - 1 || t > IMPACT + 30) return;
        Vec3 at = active.targetPosition(partial);
        Vec3 d = active.heading, s = new Vec3(-d.z, 0, d.x);
        float grow = (float) smooth(ramp(t, IMPACT - 1, IMPACT + 1.5));
        float fade = (float) (1 - smooth(ramp(t, IMPACT + 8, IMPACT + 30))) * presence;
        double height = 70 * grow;
        Vec3 base = at.add(0, -height * .35, 0);
        double open = .08 + .5 * smooth(ramp(t, IMPACT + 4, IMPACT + 14));
        beam(pen, base, height, open, d, s, 1, 1, 1, fade, fade * .6f);
        beam(pen, base, height, open * 6, d, s, 1, .75f, .72f, .25f * fade, .1f * fade);
    }

    /**
     * Colonnes de lumiere qui montent des coupes apres l'impact (1:48 de la reference) : le long de la tranchee et
     * de chaque coupe secondaire, des traits blancs verticaux, de hauteurs et de departs variés.
     */
    private static void pillars(Pen pen, DimensionClient.Active active, float t, float presence) {
        if (t < IMPACT || t > RELEASE + 20) return;
        float fade = (float) (1 - smooth(ramp(t, RELEASE - 16, RELEASE + 20))) * presence;
        RandomSource random = RandomSource.create(active.packet.seed() ^ 0x9E3779B97F4A7C15L);
        Vec3 d = active.heading, s = new Vec3(-d.z, 0, d.x);
        int index = 0;
        for (double a = LEAD + 2; a < active.length; a += 3, index++) {
            Vec3 at = active.along(a + random.nextDouble() * 1.5 - .75);
            pillar(pen, active, at, IMPACT + 1 + index * .12f + random.nextFloat() * 2, random, t, fade, d, s);
        }
        for (Slice slice : active.slices) {
            Vec3 from = slice.from(0), to = slice.to(0);
            double length = from.distanceTo(to);
            Vec3 dir = to.subtract(from).normalize(), side = new Vec3(-dir.z, 0, dir.x);
            for (double a = 0; a <= length; a += 2.5) {
                Vec3 at = from.add(dir.scale(a));
                pillar(pen, active, at, slice.tick() + (float) (a / length) * 3 + random.nextFloat(), random, t, fade, dir, side);
            }
        }
    }

    private static void pillar(Pen pen, DimensionClient.Active active, Vec3 at, float start, RandomSource random, float t,
                               float fade, Vec3 a, Vec3 b) {
        double height = 10 + random.nextDouble() * 40 * Math.max(.5, active.scale());
        double width = .07 + random.nextDouble() * .16;
        float flicker = .75f + .25f * Mth.sin(t * 1.3f + random.nextFloat() * 20);
        if (t < start) return;
        float rise = (float) smooth(ramp(t, start, start + 6));
        double ground = active.ground(at.x, at.z);
        Vec3 base = new Vec3(at.x, ground - 1, at.z);
        float alpha = fade * flicker;
        beam(pen, base, height * rise, width, a, b, 1, .97f, .95f, alpha, 0);
        beam(pen, base, height * rise * .8, width * 5, a, b, 1, .65f, .6f, .16f * alpha, 0);
    }

    /** Traits de vitesse rouges dans le sillage de la boule. */
    private static void speed(DimensionClient.Active active, Matrix4f view, Vec3 eye, float t, float presence) {
        if (t <= SPLIT + 1 || t >= RUN_END || !SPEED.ready()) return;
        double front = active.front(t);
        Vec3 at = active.along(front);
        Vec3 d = active.heading, s = new Vec3(-d.z, 0, d.x);
        double ground = active.ground(at.x, at.z);
        Vec3 origin = new Vec3(at.x, ground + 1.6, at.z);
        BufferBuilder buffer = VolumeMesh.begin();
        float alpha = (float) (1 - ramp(t, RUN_END - 4, RUN_END)) * presence;
        SPEED.draw(buffer, view, eye, origin, s, UP, d.scale(-1), 3.2, 1.8, 0, Math.min(14, front), 0, 0xFF4A3A, alpha);
        VolumeMesh.end(buffer);
    }

    private static float[] mix(float[] a, float[] b, float k) {
        return new float[] {a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
    }

    /** Ouverture avec depassement : la sphere surgit plus grande puis se pose. */
    private static double back(double k) {
        double c = 1.7;
        double x = k - 1;
        return 1 + (c + 1) * x * x * x + c * x * x;
    }
}
