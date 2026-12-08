package com.blackclover.mod.client.devilking;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.dimension.DimensionCamera;
import com.blackclover.mod.client.judgment.JudgmentCamera;
import com.blackclover.mod.client.judgment.JudgmentPost;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.gravity.DevilKingTimeline;
import com.blackclover.mod.magic.gravity.DevilKingTimeline.Slab;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;

import static com.blackclover.mod.magic.gravity.DevilKingTimeline.*;

/**
 * Image de la Gravite du Roi demon (GUIDE_01, section 5) :
 * <ol>
 *     <li>apres les entites : les pans de terrain arraches, dessines avec leurs vrais blocs, qui montent en spirale
 *     vers la singularite, tournoient, sont avales ou retombent ;</li>
 *     <li>a la fin du rendu du monde, avec la vue reconstruite : etalonnage ({@code devil_king_grade}) qui fait
 *     pose le ciel du crepuscule de l'anime (nuages bordeaux, horizon magenta), tire le relief vers le violet et le
 *     rose sans l'aplatir, fait tomber les traits de pression, eclaire le relief de la lueur violette
 *     de la singularite, courbe la lumiere autour d'elle (lentille gravitationnelle), fait courir les ondes au sol et
 *     rougeoyer les marches du cratere ;</li>
 *     <li>la singularite : sphere noire opaque au lisere violet, halo additif, disque d'accretion incline ;</li>
 *     <li>l'impact : dome de lumiere et mur de l'onde de choc, en volumes fixes dans le monde ;</li>
 *     <li>halo sur les blancs.</li>
 * </ol>
 */
public final class DevilKingRenderer {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static ShaderInstance grade;

    private DevilKingRenderer() {}

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void shaders(RegisterShadersEvent event) {
            try {
                event.registerShader(new ShaderInstance(event.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "devil_king_grade"), DefaultVertexFormat.POSITION_TEX),
                        shader -> grade = shader);
            } catch (IOException failure) {
                grade = null;
                BlackClover.LOGGER.error("Etalonnage de la Gravite du Roi demon indisponible", failure);
            }
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("devil_king_letterbox", (gui, graphics, partial, width, height) -> {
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
            if (DevilKingClient.active().isEmpty()) return;
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) slabs(event);
            else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) frame(event);
        }

        /** Pendant un plan scripte, l'interface s'efface : seul le cadre noir reste. */
        @SubscribeEvent
        public static void hud(RenderGuiOverlayEvent.Pre event) {
            float partial = event.getPartialTick();
            if (DevilKingCamera.weight(partial) < .5f || JudgmentCamera.weight(partial) > 0 || DimensionCamera.weight(partial) > 0) return;
            if (!event.getOverlay().id().getPath().equals("devil_king_letterbox")) event.setCanceled(true);
        }
    }

    /** Bandes noires : pleines pour Lucifero, discretes pour les temoins. */
    static float letterbox(float partial) {
        float best = 0;
        if (Minecraft.getInstance().player == null) return 0;
        for (DevilKingClient.Active active : DevilKingClient.active()) {
            float t = active.time(partial);
            float on = (float) (smooth(ramp(t, 0, 8)) * (1 - smooth(ramp(t, RELEASE - 4, RELEASE + 10)))) * active.presence(partial);
            if (active.mine() && BCConfig.CINEMATIC_CAMERA.get()) best = Math.max(best, .115f * on);
            else if (!active.byNpc) best = Math.max(best, .06f * on * DevilKingClient.witness(active));
        }
        return best;
    }

    // ------------------------------------------------------------------ pans de terrain

    /** Les pans arraches, avec leurs vrais blocs, a l'etape ou la pose transmise est bien celle de la vue. */
    private static void slabs(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        var blocks = mc.getBlockRenderer();
        boolean drawn = false;
        for (DevilKingClient.Active active : DevilKingClient.active()) {
            if (active.presence(partial) <= 0 || DevilKingClient.witness(active) <= 0) continue;
            float t = active.time(partial);
            if (t < TEAR || t > IMPACT + 20) continue;
            for (Slab slab : active.slabs) {
                DevilKingClient.Captured captured = active.captured.get(slab.index());
                if (captured == null) continue;
                var at = active.pose(slab, captured, t);
                if (at == null || at.position().distanceToSqr(eye) > 260 * 260) continue;
                // Tremblement au decollage : le pan force contre le sol avant de ceder.
                double shiver = (1 - ramp(t, slab.tick(), slab.tick() + 10)) * .08;
                Vec3 p = at.position().add(Math.sin(t * 9.1 + slab.index()) * shiver, 0, Math.cos(t * 7.3 + slab.index()) * shiver);
                pose.pushPose();
                pose.translate(p.x - eye.x, p.y - eye.y, p.z - eye.z);
                pose.mulPose(new Quaternionf().rotationAxis((float) at.angle(),
                        new Vector3f((float) slab.axis().x, (float) slab.axis().y, (float) slab.axis().z)));
                float s = (float) at.scale();
                pose.scale(s, s, s);
                int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.add(0, 3, 0)));
                for (DevilKingClient.Piece piece : captured.pieces()) {
                    pose.pushPose();
                    pose.translate(piece.x(), piece.y(), piece.z());
                    blocks.renderSingleBlock(piece.state(), pose, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
                    pose.popPose();
                }
                pose.popPose();
                drawn = true;
            }
        }
        if (drawn) buffers.endBatch();
    }

    // ------------------------------------------------------------------ image

    private static void frame(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        DevilKingClient.Active main = null;
        float strongest = 0;
        boolean any = false;
        for (DevilKingClient.Active active : DevilKingClient.active()) {
            float w = DevilKingClient.witness(active) * active.presence(partial);
            any |= w > 0;
            // Un ultime de PNJ ne pilote pas l'etalonnage (ciel du crepuscule) : seules ses formes sont dessinees.
            if (active.byNpc) continue;
            if (w > strongest) {
                strongest = w;
                main = active;
            }
        }
        if (!any) return;
        Matrix4f view = view();
        boolean post = main != null && strongest > 0 && BCConfig.CINEMATIC_POST.get() && grade != null;
        if (post) {
            JudgmentPost.captureScene();
            uniforms(main, strongest, event, view, eye, partial);
            JudgmentPost.drawPass(grade);
        } else if (main != null && strongest > 0) {
            veil(main, strongest, partial);
        }
        mc.getMainRenderTarget().bindWrite(true);
        for (DevilKingClient.Active active : DevilKingClient.active()) {
            float w = DevilKingClient.witness(active) * active.presence(partial);
            if (w <= 0) continue;
            Pen pen = new Pen(view, eye, false);
            core(pen, active, active.time(partial), active.presence(partial));
            pen.end();
            Pen glow = new Pen(view, eye, true);
            halo(glow, active, active.time(partial), active.presence(partial));
            disk(glow, active, active.time(partial), active.presence(partial));
            shock(glow, active, active.time(partial), active.presence(partial));
            glow.end();
        }
        if (post && JudgmentPost.bloomAvailable()) JudgmentPost.drawBloom(.6f * strongest);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        mc.getMainRenderTarget().bindWrite(true);
    }

    /** A l'etape AFTER_LEVEL, Forge passe la projection au lieu de la vue : on reprend la rotation de la camera. */
    private static Matrix4f view() {
        return new Matrix4f().set(new Matrix3f(RenderSystem.getInverseViewRotationMatrix()).invert());
    }

    /** Crepuscule de l'ultime : il monte avec Lucifero et s'eteint a la fin. */
    static float grade(float t) {
        return (float) (smooth(ramp(t, 0, 18)) * (1 - smooth(ramp(t, RELEASE, END))));
    }

    /** Ciel lourd et sombre jusqu'a l'impact, puis eclairci vers l'orange rose du bilan. */
    static float night(float t) {
        return (float) (smooth(ramp(t, 0, 24)) * (1 - smooth(ramp(t, IMPACT + 12, REVIEW + 30))));
    }

    /** Traits de pression : ils tombent a l'index leve, s'epaississent a la tension, cessent a l'impact. */
    static float streaks(float t) {
        double press = smooth(ramp(t, FINGER + 6, FINGER + 18)) * .55 + smooth(ramp(t, TENSION - 10, TENSION + 4)) * .45;
        return (float) (press * (1 - ramp(t, IMPACT, IMPACT + 2)));
    }

    private static void uniforms(DevilKingClient.Active active, float weight, RenderLevelStageEvent event, Matrix4f view,
                                 Vec3 eye, float partial) {
        float t = active.time(partial);
        double s = active.scale();
        Matrix4f projection = new Matrix4f(event.getProjectionMatrix());
        grade.safeGetUniform("ProjInv").set(new Matrix4f(projection).invert());
        grade.safeGetUniform("ViewInv").set(new Matrix4f(view).invert());
        grade.safeGetUniform("ViewProj").set(new Matrix4f(projection).mul(view));
        grade.safeGetUniform("Time").set(t);
        grade.safeGetUniform("Grade").set(grade(t) * weight);
        grade.safeGetUniform("Night").set(night(t));
        float dark = (float) (.55 * smooth(ramp(t, TENSION - 4, FALL - 4)) * (1 - ramp(t, IMPACT, IMPACT + 3)));
        grade.safeGetUniform("Dark").set(dark * weight);
        float flash = (float) (Math.pow(1 - ramp(t, IMPACT, IMPACT + 14), 2.4) * (t >= IMPACT ? .5 : 0)
                + Math.pow(1 - ramp(t, FINGER + 8, FINGER + 16), 2) * (t >= FINGER + 8 ? .08 : 0)) * weight;
        grade.safeGetUniform("Flash").set(flash * .85f, flash * .7f, flash);
        grade.safeGetUniform("Streaks").set(streaks(t) * weight);
        Vec3 sphere = active.sphere(t).subtract(eye);
        double radius = singularityRadius(t, s);
        grade.safeGetUniform("Sphere").set((float) sphere.x, (float) sphere.y, (float) sphere.z, (float) radius);
        float light = (float) (radius / (SINGULARITY_RADIUS * s + 1e-3)) * (float) (1 - ramp(t, IMPACT, IMPACT + 6));
        grade.safeGetUniform("SphereLight").set(light * (1 + .6f * (float) pulse(t)) * weight);
        float lens = (float) (smooth(ramp(t, SINGULARITY, SINGULARITY + 20)) * (1 - ramp(t, FALL, IMPACT))) * weight;
        grade.safeGetUniform("Lens").set(radius > .3 ? lens : 0);
        Vec3 target = active.target().subtract(eye);
        grade.safeGetUniform("Target").set((float) target.x, (float) target.y, (float) target.z);
        double size = active.size();
        // Onde A : la pression qui tombe a l'index leve, puis l'onde annulaire de la tension.
        int from = t >= TENSION ? TENSION : FINGER + 8;
        double u = ramp(t, from, from + 22);
        float waveA = t >= from && u < 1 ? (float) ((1 - u) * (t >= TENSION ? 1 : .7)) : 0;
        grade.safeGetUniform("WaveA").set((float) (PRESSURE_RADIUS * s * smooth(u)), (float) (3 * size), waveA);
        double v = ramp(t, IMPACT, IMPACT + 30);
        float waveB = t >= IMPACT && v < 1 ? (float) Math.pow(1 - v, 1.3) : 0;
        grade.safeGetUniform("WaveB").set((float) (CRATER_RADIUS * s * 1.9 * (1 - Math.pow(1 - v, 2.2))), (float) (6 * size), waveB);
        double[] phases = DevilKingTimeline.rimPhases(active.packet.seed());
        grade.safeGetUniform("Crater").set((float) (CRATER_RADIUS * s), (float) phases[0], (float) phases[1], (float) phases[2]);
        float glow = (float) (smooth(ramp(t, IMPACT + 2, IMPACT + 14)) * (1 - smooth(ramp(t, RELEASE - 10, END)))) * weight;
        grade.safeGetUniform("CraterGlow").set(glow);
        grade.safeGetUniform("CraterDepth").set((float) (CRATER_DEPTH * s));
    }

    /** Sans shaders : voile multiplicatif violet rose, plus sombre tant que le ciel est lourd. */
    private static void veil(DevilKingClient.Active active, float weight, float partial) {
        float t = active.time(partial);
        float tint = grade(t) * weight;
        if (tint <= .01f) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.getModelViewStack().pushPose();
        RenderSystem.getModelViewStack().setIdentity();
        RenderSystem.applyModelViewMatrix();
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float dark = night(t) * .35f;
        float r = (1 - tint * .08f) * (1 - dark), g = (1 - tint * .42f) * (1 - dark), b = (1 - tint * .2f) * (1 - dark);
        buffer.vertex(-1, -1, 0).color(r, g, b, 1).endVertex();
        buffer.vertex(1, -1, 0).color(r, g, b, 1).endVertex();
        buffer.vertex(1, 1, 0).color(r, g, b, 1).endVertex();
        buffer.vertex(-1, 1, 0).color(r, g, b, 1).endVertex();
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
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
                    .color(Mth.clamp(r, 0, 1), Mth.clamp(g, 0, 1), Mth.clamp(b, 0, 1), Mth.clamp(a, 0, 1)).endVertex();
        }

        void end() {
            BufferUploader.drawWithShader(buffer.end());
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
        }
    }

    /** Couleur et transparence d'un sommet de sphere, selon sa normale et la direction du regard. */
    private interface Shade {
        float[] at(Vec3 normal, double facing, double latitude, double longitude);
    }

    /** Sphere UV fixe dans le monde : {@code rows} paralleles, {@code columns} meridiens. */
    private static void sphere(Pen pen, Vec3 center, double radius, int rows, int columns, Shade shade) {
        Vec3[][] points = new Vec3[rows + 1][columns + 1];
        float[][][] colors = new float[rows + 1][columns + 1][];
        for (int i = 0; i <= rows; i++) {
            double lat = Math.PI * i / rows - Math.PI / 2;
            for (int j = 0; j <= columns; j++) {
                double lon = Mth.TWO_PI * j / columns;
                Vec3 n = new Vec3(Math.cos(lat) * Math.cos(lon), Math.sin(lat), Math.cos(lat) * Math.sin(lon));
                Vec3 p = center.add(n.scale(radius));
                Vec3 toward = p.subtract(pen.eye);
                double facing = Math.abs(n.dot(toward)) / (toward.length() + 1e-4);
                points[i][j] = p;
                colors[i][j] = shade.at(n, facing, lat, lon);
            }
        }
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < columns; j++) {
                tri(pen, points[i][j], colors[i][j], points[i][j + 1], colors[i][j + 1], points[i + 1][j + 1], colors[i + 1][j + 1]);
                tri(pen, points[i][j], colors[i][j], points[i + 1][j + 1], colors[i + 1][j + 1], points[i + 1][j], colors[i + 1][j]);
            }
        }
    }

    private static void tri(Pen pen, Vec3 a, float[] ca, Vec3 b, float[] cb, Vec3 c, float[] cc) {
        pen.vertex(a, ca[0], ca[1], ca[2], ca[3]);
        pen.vertex(b, cb[0], cb[1], cb[2], cb[3]);
        pen.vertex(c, cc[0], cc[1], cc[2], cc[3]);
    }

    // ------------------------------------------------------------------ singularite

    /**
     * Le coeur : une sphere noire opaque, a peine veinee de violet qui tourne lentement, au lisere violet vif qui
     * s'allume a chaque pulsation.
     */
    private static void core(Pen pen, DevilKingClient.Active active, float t, float presence) {
        double radius = singularityRadius(t, active.scale());
        if (radius < .05 || presence <= 0) return;
        float beat = (float) pulse(t);
        float swallow = (float) smooth(ramp(t, TENSION, SWALLOWED));
        sphere(pen, active.sphere(t), radius, 18, 32, (n, facing, lat, lon) -> {
            float edge = (float) Math.pow(1 - facing, 2.6);
            float vein = (float) Math.max(0, Math.sin(lon * 5 + lat * 7 - t * .22) * Math.sin(lat * 11 + t * .13)) * .06f;
            float rim = edge * (.55f + .45f * beat + .3f * swallow);
            return new float[] {.012f + vein * .6f + rim * .5f, .002f + rim * .12f, .02f + vein + rim * .95f, presence};
        });
    }

    /** Halo : une coque un peu plus grande, lumineuse sur sa silhouette seulement. */
    private static void halo(Pen pen, DevilKingClient.Active active, float t, float presence) {
        double radius = singularityRadius(t, active.scale());
        if (radius < .05 || presence <= 0) return;
        float beat = (float) pulse(t);
        sphere(pen, active.sphere(t), radius * (1.16 + .06 * beat), 14, 28, (n, facing, lat, lon) -> {
            float edge = (float) Math.pow(1 - facing, 3.2);
            return new float[] {.6f, .22f, 1f, edge * (.75f + .5f * beat) * presence};
        });
    }

    /**
     * Disque d'accretion : un anneau incline de matiere violette qui tourne autour de la sphere, bras en spirale,
     * coeur rose pres du bord. Il nait apres la sphere et s'etire pendant l'arrachement.
     */
    private static void disk(Pen pen, DevilKingClient.Active active, float t, float presence) {
        double radius = singularityRadius(t, active.scale());
        float on = (float) (smooth(ramp(t, SINGULARITY + 8, TEAR)) * (1 - ramp(t, FALL, IMPACT))) * presence;
        if (radius < .2 || on <= 0) return;
        Vec3 d = active.heading, side = new Vec3(-d.z, 0, d.x);
        double tilt = Math.toRadians(16);
        Vec3 normal = UP.scale(Math.cos(tilt)).add(d.scale(Math.sin(tilt)));
        Vec3 a = side, b = normal.cross(a).normalize();
        Vec3 center = active.sphere(t);
        double inner = radius * 1.25, outer = radius * (2.4 + .8 * smooth(ramp(t, TEAR, TENSION)));
        int rings = 6, segments = 72;
        double spin = t * .09;
        for (int i = 0; i < rings; i++) {
            double x0 = i / (double) rings, x1 = (i + 1) / (double) rings;
            for (int j = 0; j < segments; j++) {
                double th0 = Mth.TWO_PI * j / segments, th1 = Mth.TWO_PI * (j + 1) / segments;
                Vec3 p00 = ring(center, a, b, Mth.lerp(x0, inner, outer), th0), p01 = ring(center, a, b, Mth.lerp(x0, inner, outer), th1);
                Vec3 p10 = ring(center, a, b, Mth.lerp(x1, inner, outer), th0), p11 = ring(center, a, b, Mth.lerp(x1, inner, outer), th1);
                float[] c00 = diskColor(x0, th0, spin, on), c01 = diskColor(x0, th1, spin, on);
                float[] c10 = diskColor(x1, th0, spin, on), c11 = diskColor(x1, th1, spin, on);
                tri(pen, p00, c00, p01, c01, p11, c11);
                tri(pen, p00, c00, p11, c11, p10, c10);
            }
        }
    }

    private static Vec3 ring(Vec3 center, Vec3 a, Vec3 b, double r, double th) {
        return center.add(a.scale(Math.cos(th) * r)).add(b.scale(Math.sin(th) * r));
    }

    private static float[] diskColor(double x, double th, double spin, float on) {
        double arms = .55 + .45 * Math.sin(3 * th - x * 6 - spin * (2.2 - x));
        double fade = Math.pow(1 - x, 1.6) * Math.min(1, x * 6 + .15);
        float a = (float) (fade * arms * .8) * on;
        float hot = (float) Math.pow(1 - x, 2);
        return new float[] {.45f + .55f * hot, .1f + .45f * hot, .85f + .15f * hot, a};
    }

    // ------------------------------------------------------------------ impact

    /** Dome de lumiere qui jaillit du point d'impact, puis mur de l'onde de choc qui file sur tout le pourtour. */
    private static void shock(Pen pen, DevilKingClient.Active active, float t, float presence) {
        if (t < IMPACT || t > IMPACT + 34 || presence <= 0) return;
        double s = active.scale(), size = active.size();
        Vec3 target = active.target();
        double u = ramp(t, IMPACT, IMPACT + 10);
        double dome = CRATER_RADIUS * s * .9 * (1 - Math.pow(1 - u, 3));
        float domeAlpha = (float) Math.pow(1 - u, 1.6) * presence;
        if (domeAlpha > .01 && dome > .5) {
            sphere(pen, target, dome, 12, 32, (n, facing, lat, lon) -> {
                if (n.y < -.05) return new float[] {0, 0, 0, 0};
                float edge = (float) Math.pow(1 - facing, 1.8);
                return new float[] {.85f, .6f, 1f, (.15f + .75f * edge) * domeAlpha};
            });
        }
        double v = ramp(t, IMPACT, IMPACT + 30);
        double wall = CRATER_RADIUS * s * 1.9 * (1 - Math.pow(1 - v, 2.2));
        float wallAlpha = (float) Math.pow(1 - v, 1.4) * .7f * presence;
        double height = (5 + 12 * (1 - v)) * size;
        if (wallAlpha <= .01 || wall < 1) return;
        int segments = 96;
        double base = target.y - 2 * size;
        for (int j = 0; j < segments; j++) {
            double th0 = Mth.TWO_PI * j / segments, th1 = Mth.TWO_PI * (j + 1) / segments;
            Vec3 b0 = new Vec3(target.x + Math.cos(th0) * wall, base, target.z + Math.sin(th0) * wall);
            Vec3 b1 = new Vec3(target.x + Math.cos(th1) * wall, base, target.z + Math.sin(th1) * wall);
            Vec3 t0 = b0.add(Math.cos(th0) * height * .35, height, Math.sin(th0) * height * .35);
            Vec3 t1 = b1.add(Math.cos(th1) * height * .35, height, Math.sin(th1) * height * .35);
            float[] low = {.8f, .55f, 1f, wallAlpha}, high = {.6f, .25f, .9f, 0};
            tri(pen, b0, low, b1, low, t1, high);
            tri(pen, b0, low, t1, high, t0, high);
        }
    }
}
