package com.blackclover.mod.client.judgment;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.magic.light.LightForm;
import com.blackclover.mod.magic.light.JudgmentTimeline.Strike;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.io.IOException;
import java.util.List;

import static com.blackclover.mod.magic.light.JudgmentTimeline.*;

/**
 * Image des Fleches du jugement. Ordre, a la fin du rendu du monde :
 * <ol>
 *     <li>etalonnage : ciel eteint, terrain eclaire par le sceau, glyphe et onde de choc projetes
 *     sur le relief ({@link JudgmentPost}) ;</li>
 *     <li>lumiere additive : sceaux, plafond de pointes, fleches, fleche colossale, dome ;</li>
 *     <li>halo sur les zones les plus lumineuses.</li>
 * </ol>
 * Les debris volants sont des blocs dessines avec le monde, pour etre assombris comme lui.
 */
public final class JudgmentRenderer {
    private static final Gson GSON = new Gson();
    private static final ResourceLocation SEAL_OUTER = texture("seal_outer");
    private static final ResourceLocation SEAL_MID = texture("seal_mid");
    private static final ResourceLocation SEAL_CORE = texture("seal_core");
    private static final ResourceLocation SHARD = texture("shard");
    private static final ResourceLocation BEAM = texture("beam");
    private static final ResourceLocation GLOW = texture("glow");
    private static final ResourceLocation FLARE = texture("flare");
    private static final ResourceLocation DUST = texture("dust");
    private static final ResourceLocation FEATHER = texture("feather");
    private static final ResourceLocation COLOSSUS_MESH = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "cinematic/judgment_colossus.json");
    /** Pointes du plafond pour un cercle de 24 blocs ; leur nombre suit la surface (plafonne). */
    private static final int TIPS = 620;
    private static final int MAX_TIPS = 3200;
    /** Au-dela, une fleche n'est plus qu'un pixel : on ne la dessine pas. */
    private static final double DRAW_RANGE = 230;
    private static final int MOTES = 90;
    private static float[] colossus;
    private static float[] arrow;
    private static final ResourceLocation ARROW_MESH = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "cinematic/judgment_arrow.json");
    /** Fleches en maillage complet jusqu'ici ; au-dela, deux plans croises suffisent a l'oeil. */
    private static final double MESH_RANGE = 96;
    /** Demi-sphere basse resolution des eclats d'impact. */
    private static final float[][] DOME_LOW = sphere(5, 12);
    private static final float[][] SPHERE = sphere(14, 28);

    /** Forme de Patry du Jugement en cours de dessin. */
    private static LightForm look = LightForm.BASE;
    /**
     * Passe du coeur noir de l'elfe noir : les memes volumes, plus etroits, en noir et en melange normal, par-dessus
     * la lumiere. Il n'en reste qu'un lisere clair. Les halos et les eclats n'ont pas de coeur : ils y sont omis.
     */
    private static boolean ink;

    private JudgmentRenderer() {}

    /** Epaisseur d'un volume selon la passe : lisere elargi, puis coeur plus etroit. */
    private static double girth(double width) { return look != LightForm.DARK ? width : width * (ink ? .72 : 1.3); }

    /** Sommet colore : noir dans la passe du coeur, vert de seve pour le protecteur. */
    private static com.mojang.blaze3d.vertex.VertexConsumer tinted(com.mojang.blaze3d.vertex.VertexConsumer vertex,
                                                                   float r, float g, float b, float a) {
        if (ink) return vertex.color(.043f, .035f, .027f, a);
        if (look == LightForm.GUARDIAN) return vertex.color(r * .82f, Math.min(1, g * 1.1f), Math.min(1, b * 1.15f), a);
        return vertex.color(r, g, b, a);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "textures/cinematic/" + name + ".png");
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class JudgmentModBus {
        @SubscribeEvent
        public static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) JudgmentRenderer::load);
        }

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("judgment_letterbox", (gui, graphics, partial, width, height) -> {
                float bars = letterbox(partial);
                if (bars <= 0) return;
                int size = Math.round(height * bars);
                graphics.fill(0, 0, width, size, 0xFF000000);
                graphics.fill(0, height - size, width, height, 0xFF000000);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class JudgmentForgeBus {
        @SubscribeEvent
        public static void render(RenderLevelStageEvent event) {
            if (JudgmentClient.active().isEmpty()) return;
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) debris(event);
            else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) frame(event);
        }

        /** Pendant un plan scripte, l'interface s'efface : seul le cadre noir reste. */
        @SubscribeEvent
        public static void hud(RenderGuiOverlayEvent.Pre event) {
            if (JudgmentCamera.weight(event.getPartialTick()) < .5f) return;
            if (!event.getOverlay().id().getPath().equals("judgment_letterbox")) event.setCanceled(true);
        }
    }

    private static void load(ResourceManager resources) {
        colossus = mesh(resources, COLOSSUS_MESH);
        arrow = mesh(resources, ARROW_MESH);
    }

    private static float[] mesh(ResourceManager resources, ResourceLocation file) {
        try (var reader = resources.openAsReader(file)) {
            JsonObject json = GSON.fromJson(reader, JsonObject.class);
            float[] triangles = GSON.fromJson(json.get("triangles"), float[].class);
            return triangles.length % 21 == 0 ? triangles : null;
        } catch (IOException | RuntimeException failure) {
            BlackClover.LOGGER.warn("Maillage du Jugement introuvable : {}", file, failure);
            return null;
        }
    }

    /** Hauteur des bandes noires : pleines pour le lanceur, discretes pour les temoins proches. */
    static float letterbox(float partial) {
        float best = 0;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer == null || mc.player == null) return 0;
        for (JudgmentClient.Active active : JudgmentClient.active()) {
            float t = active.time(partial);
            float on = (float) (smooth(ramp(t, 0, 10)) * (1 - smooth(ramp(t, RELEASE - 6, RELEASE + 10)))) * active.presence(partial);
            if (active.mine() && BCConfig.CINEMATIC_CAMERA.get()) best = Math.max(best, .115f * on);
            else if (!active.byNpc) best = Math.max(best, .06f * on * witness(active, mc.player.position()));
        }
        return best;
    }

    /** Intensite pour un temoin : pleine pres du Jugement, nulle tres loin. */
    private static float witness(JudgmentClient.Active active, Vec3 eye) {
        double d = Math.sqrt(Math.pow(eye.x - active.center().x, 2) + Math.pow(eye.z - active.center().z, 2));
        return (float) (1 - ramp(d, active.radius() * 2.5, active.radius() * 7));
    }

    // ------------------------------------------------------------------ image

    private static void frame(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick();
        Camera camera = event.getCamera();
        Vec3 eye = camera.getPosition();
        JudgmentClient.Active main = null;
        float strongest = 0;
        for (JudgmentClient.Active active : JudgmentClient.active()) {
            if (active.byNpc) continue;
            float w = (active.mine() ? 1 : witness(active, eye)) * active.presence(partial);
            if (w > strongest) {
                strongest = w;
                main = active;
            }
        }
        // Un Jugement de PNJ n'a pas d'etalonnage : seule la lumiere qui tombe est dessinee.
        boolean post = main != null && BCConfig.CINEMATIC_POST.get() && JudgmentPost.available();
        if (post) {
            JudgmentPost.captureScene();
            uniforms(main, strongest, event, eye, partial);
            JudgmentPost.drawGrade();
        } else if (main != null) {
            darken(main, strongest, partial);
        }
        mc.getMainRenderTarget().bindWrite(true);
        Matrix4f view = view();
        for (JudgmentClient.Active active : JudgmentClient.active()) {
            light(active, view, camera, eye, partial);
        }
        if (post) JudgmentPost.drawBloom(.85f * strongest);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        mc.getMainRenderTarget().bindWrite(true);
    }

    /**
     * Matrice de vue de la camera. A l'etape AFTER_LEVEL, Forge 1.20.1 passe la pile de projection au
     * lieu de la pile de vue : sa pose ne contient aucune rotation de camera. Tout ce qui etait dessine
     * avec elle (fleche colossale, halos, eclats, glyphe au sol) etait mal place des que la camera ne
     * regardait pas comme le joueur. On reprend la rotation que le jeu vient d'appliquer au monde
     * (roulis, tangage, lacet), publiee par RenderSystem.
     */
    private static Matrix4f view() {
        return new Matrix4f().set(new org.joml.Matrix3f(RenderSystem.getInverseViewRotationMatrix()).invert());
    }

    /** Valeurs de l'etalonnage a l'instant t. */
    private static void uniforms(JudgmentClient.Active active, float weight, RenderLevelStageEvent event, Vec3 eye, float partial) {
        var shader = JudgmentPost.grade;
        float t = active.time(partial);
        float presence = weight;
        float dark = (float) (smooth(ramp(t, 4, 34)) * (1 - smooth(ramp(t, IMPACT + 8, IMPACT + 40)))) * presence;
        float amber = (float) (smooth(ramp(t, 0, 10)) * (1 - ramp(t, 12, 40))) * presence;
        float desat = (float) (smooth(ramp(t, SILENCE, SILENCE + 4)) * (1 - ramp(t, RAIN - 1, RAIN + 1))) * .45f * presence;
        float open = (float) (smooth(ramp(t, FIRMAMENT, FIRMAMENT + 22)) * (1 - smooth(ramp(t, CLOSE, CLOSE + 26))));
        float flash = flash(active, t) * presence;
        Matrix4f projectionInverse = new Matrix4f(event.getProjectionMatrix()).invert();
        Matrix4f viewInverse = view().invert();
        Vec3 center = active.center().subtract(eye);
        shader.safeGetUniform("ProjInv").set(projectionInverse);
        shader.safeGetUniform("ViewInv").set(viewInverse);
        shader.safeGetUniform("Center").set((float) center.x, (float) center.y, (float) center.z);
        shader.safeGetUniform("Radius").set(active.radius());
        shader.safeGetUniform("Ceiling").set((float) (active.ceiling() - active.center().y));
        shader.safeGetUniform("Dark").set(dark * .92f);
        shader.safeGetUniform("Amber").set(amber * .8f);
        shader.safeGetUniform("Desat").set(desat);
        shader.safeGetUniform("Flash").set(flash, flash * .93f, flash * .78f);
        shader.safeGetUniform("GlyphAlpha").set((float) (ramp(t, FIRMAMENT + 6, SILENCE) * (1 - ramp(t, IMPACT, IMPACT + 6))) * presence);
        shader.safeGetUniform("GlyphTurn").set(t * .006f);
        float ring = (float) ramp(t, IMPACT, IMPACT + 24);
        shader.safeGetUniform("Ring").set((float) (Math.max(active.radius(), 60) * 1.4 * (1 - (1 - ring) * (1 - ring))));
        shader.safeGetUniform("RingAlpha").set(ring > 0 && ring < 1 ? (1 - ring) * presence : 0);
        shader.safeGetUniform("Crack").set((float) (ramp(t, IMPACT, IMPACT + 4) * (1 - ramp(t, CLOSE + 10, END))) * presence);
        shader.safeGetUniform("Seal").set(open * presence);
        shader.safeGetUniform("Time").set(t);
        shader.safeGetUniform("Style").set((float) active.packet.look().ordinal());
        // Quatre lumieres : sceau, main de Licht, fleche colossale, coeur de la pluie / impact.
        Vec3 caster = active.casterPosition(partial).add(0, 2.2, 0).subtract(eye);
        float on = (float) (smooth(ramp(t, 2, 14)) * (1 - smooth(ramp(t, RELEASE - 6, RELEASE + 10))));
        float colossusOn = (float) (smooth(ramp(t, COLOSSUS, DROP)) * (1 - ramp(t, IMPACT, IMPACT + 3)));
        Vec3 tip = colossusTip(active, t).subtract(eye);
        float rain = (float) (ramp(t, RAIN, RAIN + 6) * (1 - ramp(t, COLOSSUS + 4, IMPACT)));
        float impact = t >= IMPACT ? (float) Math.pow(1 - ramp(t, IMPACT, IMPACT + 30), 1.5) : 0;
        Matrix4f positions = new Matrix4f(
                (float) center.x, (float) (center.y + active.ceiling() - active.center().y - 6), (float) center.z,
                (float) Math.max(70, (active.ceiling() - active.center().y) * 2.2),
                (float) caster.x, (float) caster.y, (float) caster.z, 9,
                (float) tip.x, (float) tip.y, (float) tip.z, 32,
                (float) center.x, (float) center.y + 3, (float) center.z, active.radius() * (1.3f + impact));
        float pulse = .75f + .25f * Mth.sin(t * 1.7f);
        // Mesure : le terrain doit rester nocturne sous la pluie, avec des flaques de lumiere doree.
        Matrix4f colors = new Matrix4f(
                1, .72f, .32f, .5f * open * presence,
                1, .85f, .55f, .9f * on * presence,
                1, .86f, .6f, 1.4f * colossusOn * presence,
                1, .78f, .45f, (rain * .32f * pulse + impact * 1.6f) * presence);
        shader.safeGetUniform("LightPos").set(positions);
        shader.safeGetUniform("LightColor").set(colors);
        var textures = Minecraft.getInstance().getTextureManager();
        AbstractTexture glyph = textures.getTexture(SEAL_OUTER);
        AbstractTexture crack = textures.getTexture(SEAL_MID);
        glyph.setFilter(true, false);
        crack.setFilter(true, false);
        shader.setSampler("GlyphSampler", glyph.getId());
        shader.setSampler("CrackSampler", crack.getId());
    }

    private static float flash(JudgmentClient.Active active, float t) {
        // Le declenchement de la pluie : un eclat dore bref, pas un ecran blanc. La flèche colossale
        // garde le seul vrai flash, et sans voiler l'image.
        float flash = t >= RAIN ? (float) Math.pow(1 - ramp(t, RAIN, RAIN + 6), 2) * .18f : 0;
        if (t >= IMPACT) flash += (float) Math.pow(1 - ramp(t, IMPACT, IMPACT + 12), 2.5) * .38f;
        return flash;
    }

    /** Sans shaders : un simple voile multiplicatif garde le ciel sombre et la lumiere lisible. */
    private static void darken(JudgmentClient.Active active, float weight, float partial) {
        float t = active.time(partial);
        float dark = (float) (smooth(ramp(t, 4, 34)) * (1 - smooth(ramp(t, IMPACT + 8, IMPACT + 40)))) * weight * .75f;
        // Les fleches noires ont besoin d'un fond plus clair qu'elles.
        if (active.packet.look() != LightForm.BASE) dark *= .5f;
        if (dark <= .01f) return;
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
        float r = 1 - dark * .85f, g = 1 - dark * .9f, b = 1 - dark * .93f;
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

    // ------------------------------------------------------------------ lumiere additive

    /** Pinceau : un lot de quads additifs pour une texture. */
    private static final class Brush {
        final Matrix4f view;
        final Vec3 eye;
        final Vector3f left, up;
        BufferBuilder buffer;

        Brush(Matrix4f view, Camera camera, Vec3 eye) {
            this.view = view;
            this.eye = eye;
            this.left = camera.getLeftVector();
            this.up = camera.getUpVector();
        }

        void begin(ResourceLocation texture) {
            AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(texture);
            tex.setFilter(true, false);
            RenderSystem.setShaderTexture(0, texture);
            buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        }

        void end() {
            BufferUploader.drawWithShader(buffer.end());
        }

        void vertex(double x, double y, double z, float u, float v, float r, float g, float b, float a) {
            tinted(buffer.vertex(view, (float) (x - eye.x), (float) (y - eye.y), (float) (z - eye.z)), r, g, b, a).uv(u, v).endVertex();
        }

        /**
         * Effacement d'un effet trop proche de la camera : 0 quand elle est dedans ou presque, 1 a
         * partir de six blocs au-dela de sa taille. Un volume lumineux qui traverse le plan proche
         * se lit comme une tache ou un flash, pas comme un objet.
         */
        float near(Vec3 at, double size) {
            double distance = at.distanceTo(eye) - size;
            return (float) smooth(Mth.clamp((distance - 1) / 5, 0, 1));
        }

        /** Disque horizontal tournant. */
        void flat(Vec3 c, double radius, double angle, float r, float g, float b, float a) {
            if (a <= .003f || radius <= .01) return;
            if (ink) radius *= .985;
            double cos = Math.cos(angle) * radius, sin = Math.sin(angle) * radius;
            vertex(c.x - cos + sin, c.y, c.z - sin - cos, 0, 0, r, g, b, a);
            vertex(c.x + cos + sin, c.y, c.z + sin - cos, 1, 0, r, g, b, a);
            vertex(c.x + cos - sin, c.y, c.z + sin + cos, 1, 1, r, g, b, a);
            vertex(c.x - cos - sin, c.y, c.z - sin + cos, 0, 1, r, g, b, a);
        }

        /** Sprite face a la camera. */
        void billboard(Vec3 c, double size, float r, float g, float b, float a) {
            if (a <= .003f || size <= .01) return;
            size = girth(size);
            double lx = left.x() * size, ly = left.y() * size, lz = left.z() * size;
            double ux = up.x() * size, uy = up.y() * size, uz = up.z() * size;
            vertex(c.x + lx - ux, c.y + ly - uy, c.z + lz - uz, 0, 1, r, g, b, a);
            vertex(c.x - lx - ux, c.y - ly - uy, c.z - lz - uz, 1, 1, r, g, b, a);
            vertex(c.x - lx + ux, c.y - ly + uy, c.z - lz + uz, 1, 0, r, g, b, a);
            vertex(c.x + lx + ux, c.y + ly + uy, c.z + lz + uz, 0, 0, r, g, b, a);
        }

        /**
         * Deux plans verticaux croises, fixes dans le monde (ils ne suivent pas la camera), de `from`
         * (queue, v=0) a `to` (pointe, v=1). Pour les objets lointains ou tres nombreux.
         */
        void cross(Vec3 from, Vec3 to, double width, double turn, float r, float g, float b, float a) {
            if (a <= .003f) return;
            width = girth(width);
            for (int i = 0; i < 2; i++) {
                double angle = turn + i * Math.PI / 2;
                double sx = Math.cos(angle) * width, sz = Math.sin(angle) * width;
                vertex(from.x - sx, from.y, from.z - sz, 0, 0, r, g, b, a);
                vertex(from.x + sx, from.y, from.z + sz, 1, 0, r, g, b, a);
                vertex(to.x + sx, to.y, to.z + sz, 1, 1, r, g, b, a);
                vertex(to.x - sx, to.y, to.z - sz, 0, 1, r, g, b, a);
            }
        }

        /** Trait oriente de `from` (queue, v=0) a `to` (pointe, v=1), qui tourne autour de son axe vers la camera. */
        void axial(Vec3 from, Vec3 to, double width, float r, float g, float b, float a) {
            if (a <= .003f) return;
            Vec3 axis = to.subtract(from);
            Vec3 middle = from.add(to).scale(.5);
            Vec3 side = axis.cross(middle.subtract(eye));
            if (side.lengthSqr() < 1e-8) return;
            side = side.normalize().scale(girth(width));
            vertex(from.x - side.x, from.y - side.y, from.z - side.z, -0f, 0, r, g, b, a);
            vertex(from.x + side.x, from.y + side.y, from.z + side.z, 1, 0, r, g, b, a);
            vertex(to.x + side.x, to.y + side.y, to.z + side.z, 1, 1, r, g, b, a);
            vertex(to.x - side.x, to.y - side.y, to.z - side.z, 0, 1, r, g, b, a);
        }
    }

    private static void light(JudgmentClient.Active active, Matrix4f view, Camera camera, Vec3 eye, float partial) {
        look = active.packet.look();
        paint(active, view, camera, eye, partial);
        if (look == LightForm.DARK) {
            ink = true;
            paint(active, view, camera, eye, partial);
            ink = false;
        }
        look = LightForm.BASE;
    }

    private static void paint(JudgmentClient.Active active, Matrix4f view, Camera camera, Vec3 eye, float partial) {
        float t = active.time(partial);
        float presence = active.presence(partial);
        if (presence <= 0) return;
        RenderSystem.enableBlend();
        if (ink) RenderSystem.defaultBlendFunc();
        else RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
        Brush brush = new Brush(view, camera, eye);
        Vec3 caster = active.casterPosition(partial);
        Vec3 c = active.center();
        double ceiling = active.ceiling();
        Vec3 sky = new Vec3(c.x, ceiling, c.z);
        float on = (float) (smooth(ramp(t, 2, 14)) * (1 - smooth(ramp(t, RELEASE - 6, RELEASE + 12)))) * presence;
        float open = (float) (smooth(ramp(t, FIRMAMENT, FIRMAMENT + 22)) * (1 - smooth(ramp(t, CLOSE, CLOSE + 26)))) * presence;
        float sealScale = (float) ((1 - smooth(ramp(t, CLOSE, CLOSE + 26))));
        // Le sceau deborde la zone frappee ; sur un royaume entier, il couvre tout le ciel.
        double sealRadius = active.radius() * 1.45;

        // Cercles sous les pieds de Licht, trois anneaux contrarotatifs.
        ResourceLocation[] rings = {SEAL_OUTER, SEAL_CORE, SEAL_MID};
        double[] ringSize = {2.6, 1.9, 3.4};
        for (int i = 0; i < 3; i++) {
            brush.begin(rings[i]);
            brush.flat(caster.add(0, -.12 - .5 * i, 0), ringSize[i] * on * (1 + .04 * Mth.sin(t * .3f + i)),
                    (i % 2 == 0 ? 1 : -1) * t * .05, 1, .74f, .3f, .95f * on);
            // Le sceau du ciel : memes trois anneaux, a l'echelle du jugement.
            double grow = smooth(Mth.clamp(ramp(t, FIRMAMENT, FIRMAMENT + 22) * 1.5 - i * .2, 0, 1));
            brush.flat(sky.add(0, .3 * i, 0), sealRadius * grow * sealScale + .01, (i % 2 == 0 ? -1 : 1) * t * (.010 + .007 * i),
                    1, .76f, .34f, .9f * open);
            brush.end();
        }

        if (!ink) halos(active, brush, t, presence, caster, sky, sealRadius, on, open);

        // Plafond de pointes : elles sortent du sceau et pendent vers le sol.
        float tipsAlpha = (float) (1 - smooth(ramp(t, CLOSE - 4, CLOSE + 8))) * presence;
        if (t > FIRMAMENT + 8 && tipsAlpha > 0) {
            RandomSource random = RandomSource.create(active.packet.seed());
            int tips = (int) Math.min(MAX_TIPS, TIPS * Math.max(1, Math.pow(active.radius() / 24, 2)));
            // Sur un grand sceau, les pointes sont plus longues : vues de loin, elles doivent se lire.
            double scale = Math.max(1, Math.sqrt(active.radius() / 24));
            brush.begin(SHARD);
            for (int i = 0; i < tips; i++) {
                double rad = sealRadius * 1.05 * Math.sqrt((i + .5) / tips);
                double angle = i * 2.399963;
                double length = (3.5 + random.nextDouble() * 6.5) * scale;
                double seed = random.nextDouble();
                double k = smooth(ramp(t, FIRMAMENT + 8 + seed * 18, FIRMAMENT + 18 + seed * 18));
                if (k <= 0) continue;
                // Pendant la pluie, une partie du plafond se detache : il s'eclaircit.
                double spent = ramp(t, RAIN + seed * 40, RAIN + seed * 40 + 3) * .7;
                double sway = .25 * Math.sin(t * .15 + seed * 9);
                Vec3 root = new Vec3(c.x + Math.cos(angle) * rad, ceiling - .2 + sway, c.z + Math.sin(angle) * rad);
                Vec3 point = root.add(0, -length * k, 0);
                float a = (float) (k * (1 - spent)) * tipsAlpha;
                brush.cross(root, point, (.32 + .12 * seed) * scale, seed * Math.PI, 1, .93f, .74f, .6f * a);
            }
            brush.end();
        }

        strikes(active, brush, t, presence);
        colossus(active, brush, view, eye, t, presence);
        aftermath(active, brush, t, presence, sealRadius, sky, sealScale);
    }

    /** Halos du lanceur et du sceau, rideau de lumiere sur le pourtour. */
    private static void halos(JudgmentClient.Active active, Brush brush, float t, float presence, Vec3 caster, Vec3 sky,
                              double sealRadius, float on, float open) {
        Vec3 c = active.center(), eye = brush.eye;
        double ceiling = active.ceiling();
        brush.begin(GLOW);
        // Le halo de Licht s'efface quand la camera s'en approche : de pres, il voilait tout l'ecran.
        brush.billboard(caster.add(0, 1.1, 0), 4.2 * on, 1, .82f, .45f, .55f * on * brush.near(caster.add(0, 1.1, 0), 4.2));
        // Halo plafonne : un sprite de plusieurs centaines de blocs serait tronque par le plan lointain.
        // Discret : une fois la camera vraiment orientee, un halo plein ecrasait tout le centre du ciel.
        // Il s'eteint avec l'impact, quand le jour revient, et s'efface si la camera passe pres de son plan.
        double halo = Math.min(sealRadius * 1.1, 80) * open + .01;
        float haloFade = (float) (1 - smooth(ramp(t, IMPACT, IMPACT + 10))) * brush.near(sky, halo);
        brush.billboard(sky, halo, 1, .76f, .36f, .15f * open * haloFade);
        // Rideau de lumiere : colonnes faibles sur le pourtour du cercle.
        float curtain = (float) (ramp(t, FIRMAMENT + 10, SILENCE) * (1 - ramp(t, IMPACT, IMPACT + 8))) * presence;
        brush.end();
        brush.begin(BEAM);
        int columns = Mth.clamp((int) (active.radius() * 1.7), 40, 260);
        double columnWidth = Math.max(.9, active.radius() / 26);
        for (int i = 0; i < columns && curtain > 0; i++) {
            double angle = i * Mth.TWO_PI / columns + t * .004;
            Vec3 foot = c.add(Math.cos(angle) * active.radius(), 0, Math.sin(angle) * active.radius());
            if (foot.distanceToSqr(eye) > DRAW_RANGE * DRAW_RANGE * 4) continue;
            brush.cross(foot.add(0, ceiling - c.y, 0), foot, columnWidth, angle, 1, .74f, .3f, .08f * curtain);
        }
        brush.end();
    }

    /**
     * La pluie : chaque fleche est un maillage 3D (pointe cristalline, hampe, ailerons) suivi d'une
     * trainee cylindrique, fixe dans le monde. A l'impact, une colonne de lumiere, un eclat en demi-sphere
     * et un glyphe au sol. Au-dela de {@link #MESH_RANGE}, plans croises ; au-dela de {@link #DRAW_RANGE}, rien.
     */
    private static void strikes(JudgmentClient.Active active, Brush brush, float t, float presence) {
        List<Strike> strikes = active.strikes;
        Vec3 c = active.center();
        double range = DRAW_RANGE * DRAW_RANGE;
        double near = MESH_RANGE * MESH_RANGE;
        Vec3 eye = brush.eye;
        // Sous un sceau tres haut, les fleches tombent de plus loin : plus longues et plus epaisses.
        double scale = Mth.clamp(Math.sqrt((active.ceiling() - c.y) / CEILING), 1, 1.8);
        double ceiling = active.ceiling();

        // Lointaines : plans croises.
        brush.begin(SHARD);
        for (Strike strike : strikes) {
            float k = (t - strike.tick()) / FALL_TICKS;
            if (k < 0 || k > 1 || far(c, strike, eye, range) || !far(c, strike, eye, near)) continue;
            double length = (strike.heavy() ? 14 : 9) * scale;
            Vec3 head = head(active, strike, k, ceiling);
            brush.cross(head.add(0, length, 0), head, (strike.heavy() ? .9 : .5) * scale, strike.dx(), 1, .95f, .8f, presence);
        }
        brush.end();

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        // Proches : maillage de la fleche.
        if (arrow != null) {
            BufferBuilder buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            for (Strike strike : strikes) {
                float k = (t - strike.tick()) / FALL_TICKS;
                if (k < 0 || k > 1 || far(c, strike, eye, near)) continue;
                float size = (float) ((strike.heavy() ? 7.5 : 4.2) * scale);
                Vec3 head = head(active, strike, k, ceiling);
                mesh(buffer, brush, arrow, head, size, (float) girth(size * (strike.heavy() ? 1.6f : 1.3f)), (float) (strike.dz() * 3), presence);
            }
            BufferUploader.drawWithShader(buffer.end());
        }
        // Trainees et colonnes : cylindres a six faces, degrades.
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Strike strike : strikes) {
            float k = (t - strike.tick()) / FALL_TICKS;
            if (k < 0 || k > 1 || far(c, strike, eye, near)) continue;
            Vec3 head = head(active, strike, k, ceiling);
            double length = (strike.heavy() ? 18 : 11) * scale;
            cylinder(buffer, brush, head.add(0, (strike.heavy() ? 6 : 3.5) * scale, 0), head.add(0, length, 0),
                    (strike.heavy() ? .32 : .17) * scale, .55f * presence, 0);
        }
        for (Strike strike : strikes) {
            float after = t - strike.landing();
            if (after < 0 || after > 9 || far(c, strike, eye, range)) continue;
            Vec3 foot = new Vec3(c.x + strike.dx(), active.ground(strike), c.z + strike.dz());
            float fade = (float) Math.pow(1 - after / 9, 2);
            double height = (strike.heavy() ? 30 : 16) * scale;
            double width = (strike.heavy() ? 1.1 : .45) * (.4 + .6 * fade) * scale;
            float closeness = brush.near(new Vec3(foot.x, Mth.clamp(eye.y, foot.y, foot.y + height), foot.z), width);
            cylinder(buffer, brush, foot, foot.add(0, height, 0), width, .9f * fade * presence * closeness, .15f * fade * presence * closeness);
        }
        BufferUploader.drawWithShader(buffer.end());
        // Eclats d'impact : demi-spheres qui s'ouvrent et s'effacent.
        buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Strike strike : strikes) {
            float after = t - strike.landing();
            if (ink || after < 0 || after > 7 || far(c, strike, eye, near)) continue;
            Vec3 foot = new Vec3(c.x + strike.dx(), active.ground(strike), c.z + strike.dz());
            float grow = 1 - (float) Math.pow(1 - after / 7, 3);
            double radius = (strike.heavy() ? 5 : 2.4) * (.3 + .7 * grow);
            hemisphere(buffer, brush, foot, radius, (1 - after / 7) * presence * brush.near(foot, radius));
        }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);

        brush.begin(SEAL_CORE);
        for (Strike strike : strikes) {
            float after = t - strike.landing();
            if (after < 0 || after > 10 || far(c, strike, eye, range)) continue;
            Vec3 foot = new Vec3(c.x + strike.dx(), active.ground(strike) + .06, c.z + strike.dz());
            float fade = 1 - after / 10;
            brush.flat(foot, (strike.heavy() ? 3.4 : 1.6) * (1.25 - .25 * fade), strike.tick() * .7, 1, .76f, .35f, .8f * fade * presence);
        }
        brush.end();
    }

    /** Position de la pointe d'une fleche en chute : elle accelere du sceau jusqu'au sol. */
    private static Vec3 head(JudgmentClient.Active active, Strike strike, float k, double ceiling) {
        double y = Mth.lerp(Math.pow(k, 1.6), ceiling - 3, active.ground(strike));
        return new Vec3(active.center().x + strike.dx(), y, active.center().z + strike.dz());
    }

    /** Un maillage de fleche (pointe en bas), colore par sa lueur et un liseré face a la camera. */
    private static void mesh(BufferBuilder buffer, Brush brush, float[] mesh, Vec3 tip, float height, float width, float turn,
                             float alpha) {
        float cos = Mth.cos(turn), sin = Mth.sin(turn);
        float ox = (float) (tip.x - brush.eye.x), oy = (float) (tip.y - brush.eye.y), oz = (float) (tip.z - brush.eye.z);
        for (int i = 0; i < mesh.length; i += 7) {
            float mx = mesh[i] * width, mz = mesh[i + 2] * width;
            float x = ox + mx * cos - mz * sin, y = oy + mesh[i + 1] * height, z = oz + mx * sin + mz * cos;
            float nx = mesh[i + 3] * cos - mesh[i + 5] * sin, nz = mesh[i + 3] * sin + mesh[i + 5] * cos;
            float length = Mth.sqrt(x * x + y * y + z * z) + 1e-4f;
            float facing = Math.abs((nx * x + mesh[i + 4] * y + nz * z) / length);
            float bright = (.5f + .5f * mesh[i + 6]) * (.75f + .6f * (1 - facing));
            tinted(buffer.vertex(brush.view, x, y, z), Math.min(1, bright * 1.05f), Math.min(1, bright * .93f),
                    Math.min(1, bright * .7f), alpha).endVertex();
        }
    }

    /** Cylindre a six faces de `from` (alpha bas) a `to` (alpha haut), fixe dans le monde. */
    private static void cylinder(BufferBuilder buffer, Brush brush, Vec3 from, Vec3 to, double radius, float alphaFrom, float alphaTo) {
        if (alphaFrom <= .003f && alphaTo <= .003f) return;
        radius = girth(radius);
        float fx = (float) (from.x - brush.eye.x), fy = (float) (from.y - brush.eye.y), fz = (float) (from.z - brush.eye.z);
        float tx = (float) (to.x - brush.eye.x), ty = (float) (to.y - brush.eye.y), tz = (float) (to.z - brush.eye.z);
        for (int i = 0; i < 6; i++) {
            float a0 = Mth.TWO_PI * i / 6, a1 = Mth.TWO_PI * (i + 1) / 6;
            float x0 = (float) (Mth.cos(a0) * radius), z0 = (float) (Mth.sin(a0) * radius);
            float x1 = (float) (Mth.cos(a1) * radius), z1 = (float) (Mth.sin(a1) * radius);
            tinted(buffer.vertex(brush.view, fx + x0, fy, fz + z0), 1, .92f, .72f, alphaFrom).endVertex();
            tinted(buffer.vertex(brush.view, fx + x1, fy, fz + z1), 1, .92f, .72f, alphaFrom).endVertex();
            tinted(buffer.vertex(brush.view, tx + x1, ty, tz + z1), 1, .85f, .55f, alphaTo).endVertex();
            tinted(buffer.vertex(brush.view, tx + x0, ty, tz + z0), 1, .85f, .55f, alphaTo).endVertex();
        }
    }

    /** Eclat d'impact : demi-sphere lumineuse, plus vive sur ses bords. */
    private static void hemisphere(BufferBuilder buffer, Brush brush, Vec3 center, double radius, float alpha) {
        if (alpha <= .01f) return;
        for (float[] v : DOME_LOW) {
            if (v[1] < -.01f) {
                // Moitie basse : sous le sol, inutile.
                buffer.vertex(brush.view, 0, 0, 0).color(0, 0, 0, 0).endVertex();
                continue;
            }
            double x = center.x + v[0] * radius - brush.eye.x, y = center.y + v[1] * radius * .7 - brush.eye.y,
                    z = center.z + v[2] * radius - brush.eye.z;
            double length = Math.sqrt(x * x + y * y + z * z) + 1e-4;
            float facing = (float) Math.abs((v[0] * x + v[1] * y + v[2] * z) / length);
            float a = alpha * (.15f + .85f * (1 - facing) * (1 - facing));
            tinted(buffer.vertex(brush.view, (float) x, (float) y, (float) z), 1, .9f, .68f, a).endVertex();
        }
    }

    /** Hauteur de la fleche colossale : elle grandit avec le sceau, sans ecraser le cadre. */
    static float colossusSize(JudgmentClient.Active active) {
        return (float) Mth.clamp(active.radius() * .3, 34, 56);
    }

    private static boolean far(Vec3 c, Strike strike, Vec3 eye, double range) {
        double dx = c.x + strike.dx() - eye.x, dz = c.z + strike.dz() - eye.z;
        return dx * dx + dz * dz > range;
    }

    /** Pointe de la fleche colossale : elle sort du sceau, s'immobilise, puis tombe au centre. */
    static Vec3 colossusTip(JudgmentClient.Active active, float t) {
        double emerge = smooth(ramp(t, COLOSSUS, DROP));
        double fall = Math.pow(ramp(t, DROP, IMPACT), 2.2);
        double ceiling = active.ceiling();
        double y = Mth.lerp(fall, Mth.lerp(emerge, ceiling + 3, ceiling - colossusSize(active) * .6), active.center().y - 3);
        return new Vec3(active.center().x, y, active.center().z);
    }

    private static void colossus(JudgmentClient.Active active, Brush brush, Matrix4f view, Vec3 eye, float t, float presence) {
        if (t < COLOSSUS || t > CLOSE + 6 || colossus == null) return;
        double emerge = smooth(ramp(t, COLOSSUS, DROP));
        double sink = smooth(ramp(t, IMPACT + 4, CLOSE + 6));
        float alpha = (float) (ramp(t, COLOSSUS, COLOSSUS + 4) * (1 - sink)) * presence;
        Vec3 tip = colossusTip(active, t);
        float height = (float) (colossusSize(active) * (.35 + .65 * emerge));
        // Le maillage est fin (pointe de 0,066 de haut) : on l'epaissit pour qu'il se lise de loin.
        float width = (float) girth(height * 1.8 * (1 - .9 * sink));
        // Trainee et halo, avant le maillage pour qu'il garde ses aretes.
        brush.begin(BEAM);
        double speed = ramp(t, DROP, IMPACT) * (1 - ramp(t, IMPACT, IMPACT + 1));
        brush.axial(tip.add(0, height + 30 * speed, 0), tip, 1.6 + 2.5 * speed, 1, .9f, .7f, (.35f + .5f * (float) speed) * alpha);
        brush.end();
        if (!ink) {
            brush.begin(GLOW);
            brush.billboard(tip.add(0, height * .3, 0), height * .55, 1, .8f, .45f, .5f * alpha);
            brush.billboard(tip, 6 + 6 * speed, 1, .95f, .8f, alpha);
            brush.end();
        }

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        Quaternionf spin = new Quaternionf().rotationY(t * .12f);
        Vector3f p = new Vector3f();
        Vector3f n = new Vector3f();
        Vector3f toEye = new Vector3f();
        for (int i = 0; i < colossus.length; i += 7) {
            spin.transform(p.set(colossus[i] * width, colossus[i + 1] * height, colossus[i + 2] * width));
            spin.transform(n.set(colossus[i + 3], colossus[i + 4], colossus[i + 5]));
            float x = (float) (tip.x - eye.x) + p.x, y = (float) (tip.y - eye.y) + p.y, z = (float) (tip.z - eye.z) + p.z;
            toEye.set(-x, -y, -z).normalize();
            float facing = Math.abs(n.dot(toEye));
            float rim = (1 - facing) * (1 - facing);
            float glow = colossus[i + 6];
            float bright = (.55f + .45f * glow) * (.7f + .8f * rim);
            tinted(buffer.vertex(view, x, y, z), Math.min(1, bright * 1.05f), Math.min(1, bright * .9f), Math.min(1, bright * .62f),
                    alpha).endVertex();
        }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
    }

    private static void aftermath(JudgmentClient.Active active, Brush brush, float t, float presence, double sealRadius,
                                  Vec3 sky, float sealScale) {
        Vec3 c = active.center();
        if (t >= IMPACT) {
            float dk = (float) ramp(t, IMPACT, IMPACT + 22);
            float domeSize = (float) (com.blackclover.mod.magic.light.JudgmentTimeline.blast(active.radius()) * 1.25);
            if (dk < 1 && !ink) dome(active, brush, c, domeSize * (1 - (float) Math.pow(1 - dk, 3)), (float) Math.pow(1 - dk, 1.6) * .8f * presence);
            brush.begin(FLARE);
            float burst = ink ? 0 : (float) Math.pow(1 - ramp(t, IMPACT, IMPACT + 10), 2);
            brush.billboard(c.add(0, 2, 0), 20 * (.5f + .5f * burst), 1, .94f, .78f, .75f * burst * presence);
            brush.end();
            // Poussiere lumineuse qui monte du cratere.
            float smoke = (float) (ramp(t, IMPACT, IMPACT + 6) * (1 - ramp(t, CLOSE + 14, END))) * presence;
            RandomSource random = RandomSource.create(active.packet.seed() + 3);
            brush.begin(DUST);
            for (int i = 0; i < 28; i++) {
                double angle = random.nextDouble() * Mth.TWO_PI, rad = 3 + random.nextDouble() * 11;
                double rise = (t - IMPACT) * (.18 + random.nextDouble() * .22);
                Vec3 at = c.add(Math.cos(angle) * (rad + rise * .4), 1.5 + rise, Math.sin(angle) * (rad + rise * .4));
                brush.billboard(at, 3.5 + rise * .35, 1, .66f, .32f, (ink ? .1f : .22f) * smoke);
            }
            brush.end();
            // Plumes de lumiere qui retombent sur le champ de bataille.
            brush.begin(FEATHER);
            for (int i = 0; i < MOTES; i++) {
                double angle = random.nextDouble() * Mth.TWO_PI, rad = active.radius() * Math.sqrt(random.nextDouble());
                double life = (t - IMPACT - random.nextDouble() * 10) / 40;
                if (life < 0 || life > 1) continue;
                double y = Mth.lerp(life, active.ceiling() - 6 - random.nextDouble() * 10, c.y + 1);
                Vec3 at = c.add(Math.cos(angle) * rad + Math.sin(t * .09 + i) * 1.2, y - c.y, Math.sin(angle) * rad);
                float a = (float) (Math.min(1, life * 6) * Math.min(1, (1 - life) * 3)) * presence;
                brush.billboard(at, .35 + random.nextDouble() * .25, 1, .92f, .72f, .8f * a);
            }
            brush.end();
        }
        // Fermeture : le sceau se resorbe en un point brillant.
        float close = (float) ramp(t, CLOSE + 14, CLOSE + 30);
        if (close > 0 && close < 1 && !ink) {
            brush.begin(FLARE);
            float a = (float) Math.sin(Math.PI * close) * presence;
            brush.billboard(sky, 8 + 10 * (1 - close), 1, .9f, .7f, a);
            brush.end();
        }
    }

    private static void dome(JudgmentClient.Active active, Brush brush, Vec3 center, float radius, float alpha) {
        if (alpha <= .01f) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vec3 eye = brush.eye;
        for (float[] v : SPHERE) {
            double x = center.x + v[0] * radius - eye.x, y = center.y + v[1] * radius * .82 - eye.y, z = center.z + v[2] * radius - eye.z;
            double length = Math.sqrt(x * x + y * y + z * z);
            float facing = (float) Math.abs((v[0] * x + v[1] * y + v[2] * z) / Math.max(1e-4, length));
            float rim = (float) Math.pow(1 - facing, 2.2);
            float a = alpha * (.03f + .97f * rim) * (v[1] < -.05f ? 0 : 1);
            tinted(buffer.vertex(brush.view, (float) x, (float) y, (float) z), 1, .9f, .68f, a).endVertex();
        }
        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.setShader(GameRenderer::getPositionColorTexShader);
    }

    private static float[][] sphere(int latitudes, int longitudes) {
        float[][] grid = new float[(latitudes + 1) * (longitudes + 1)][];
        for (int y = 0; y <= latitudes; y++) {
            float lat = Mth.PI * y / latitudes;
            for (int x = 0; x <= longitudes; x++) {
                float lon = Mth.TWO_PI * x / longitudes;
                grid[y * (longitudes + 1) + x] = new float[]{Mth.sin(lat) * Mth.cos(lon), Mth.cos(lat), Mth.sin(lat) * Mth.sin(lon)};
            }
        }
        float[][] quads = new float[latitudes * longitudes * 4][];
        int i = 0;
        for (int y = 0; y < latitudes; y++) {
            for (int x = 0; x < longitudes; x++) {
                quads[i++] = grid[y * (longitudes + 1) + x];
                quads[i++] = grid[y * (longitudes + 1) + x + 1];
                quads[i++] = grid[(y + 1) * (longitudes + 1) + x + 1];
                quads[i++] = grid[(y + 1) * (longitudes + 1) + x];
            }
        }
        return quads;
    }

    // ------------------------------------------------------------------ debris

    private static void debris(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        var blocks = mc.getBlockRenderer();
        for (JudgmentClient.Active active : JudgmentClient.active()) {
            for (JudgmentClient.Debris debris : active.debris) {
                float life = (debris.age + partial) / debris.life;
                float scale = debris.size * (life > .8f ? (1 - life) / .2f : 1);
                if (scale <= .02f) continue;
                Vec3 at = debris.previous.lerp(debris.position, partial);
                pose.pushPose();
                pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
                pose.mulPose(new Quaternionf().rotationAxis((debris.age + partial) * debris.spin, debris.axis));
                pose.scale(scale, scale, scale);
                pose.translate(-.5, -.5, -.5);
                int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at));
                blocks.renderSingleBlock(debris.state, pose, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
                pose.popPose();
            }
        }
        buffers.endBatch();
    }
}
