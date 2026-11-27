package com.blackclover.mod.client.render;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Rendu procedural des effets de la Magie du Temps : cadrans dores et blancs, chiffres romains, aiguilles,
 * engrenages, sphere de Chrono Stasis. (Les modeles Blockbench pourront remplacer ou completer ces formes.)
 */
public class TimeEffectRenderer extends EntityRenderer<TimeEffectEntity> {
    /**
     * Modeles 3D faits dans Blockbench : 32 px de diametre = rayon 1 bloc, dans le plan XY.
     * Le modele est choisi par l'effet lui-meme ({@link TimeEffectEntity#modelName()}) : cadran time_clock,
     * cadran grigora_dial ou sphere chrono_stasis_sphere.
     */
    private final software.bernie.geckolib.renderer.GeoEntityRenderer<TimeEffectEntity> geo;
    private static final String[] ROMAN = {"XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"};
    private static final int GOLD = 0xF2C94C;
    private static final int PALE_GOLD = 0xFFE9A8;
    private static final int WHITE = 0xFFFFFF;

    private final Font font;

    public TimeEffectRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.font = ctx.getFont();
        this.shadowRadius = 0;
        this.geo = new software.bernie.geckolib.renderer.GeoEntityRenderer<>(ctx, new BCGeoModel<>(TimeEffectEntity::modelName, "entity", false)) {
            @Override
            public net.minecraft.client.renderer.RenderType getRenderType(TimeEffectEntity animatable, ResourceLocation texture,
                                                                           MultiBufferSource bufferSource, float partialTick) {
                return net.minecraft.client.renderer.RenderType.entityTranslucentEmissive(texture);
            }
        };
    }

    /** Dessine le modele Blockbench de l'effet : a plat (au sol / dans le ciel) ou face a la camera. */
    private void renderGeoModel(TimeEffectEntity e, float partialTick, PoseStack pose, MultiBufferSource buffers, float r, boolean billboard) {
        pose.pushPose();
        if (billboard) {
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            pose.mulPose(Axis.YP.rotationDegrees(180));
        } else {
            pose.mulPose(Axis.XP.rotationDegrees(-90)); // la face du cadran (+Z) regarde vers le haut
        }
        pose.scale(r, r, r);
        geo.render(e, 0, partialTick, pose, buffers, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    @Override
    public void render(TimeEffectEntity e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float p = e.progress(partialTick);
        float time = e.tickCount + partialTick;
        // Apparition (10 % de la vie) et disparition (15 %)
        float grow = easeOut(Math.min(1f, p / 0.1f));
        float fade = p > 0.85f ? (1 - p) / 0.15f : 1f;
        float r = e.radius() * grow;
        if (r <= 0.01f) return;

        pose.pushPose();
        switch (e.kind()) {
            // Cage de Chrono Stasis : modele Blockbench (chrono_stasis_sphere), avec son anneau de chiffres romains
            case STASIS_SPHERE -> renderGeoModel(e, partialTick, pose, buffers, e.radius(), false);
            // Spheres de temps condense en vol : la version procedurale, qui brille mieux pour un projectile
            case TIME_ORB -> renderSphere(pose, buffers, r, time, fade);
            // Les cadrans utilisent les modeles 3D Blockbench ; le code ajoute les halos, le dome et les engrenages
            case GRIGORA_DIAL -> {
                pose.translate(0, 0.04, 0);
                renderGeoModel(e, partialTick, pose, buffers, e.radius(), false);
                ring(pose.last().pose(), fx(buffers), r * 1.02f, r * 0.03f, GOLD, 0.6f * fade, 0);
            }
            // Mana Zone : le cadran time_clock, plus petit au centre, dans un large double anneau au sol
            case MANA_ZONE -> {
                pose.translate(0, 0.03, 0);
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(-time * 0.25f));
                renderGeoModel(e, partialTick, pose, buffers, e.radius() * 0.45f, false);
                pose.popPose();
                Matrix4f m = pose.last().pose();
                VertexConsumer vc = fx(buffers);
                ring(m, vc, r, r * 0.02f, PALE_GOLD, 0.55f * fade, 0);
                ring(m, vc, r * 0.84f, r * 0.012f, WHITE, 0.35f * fade, 0.002f);
                for (int i = 0; i < 12; i++) {
                    radial(m, vc, i * Mth.TWO_PI / 12f + time * 0.004f, r * 0.86f, r * 0.98f, r * 0.01f,
                            GOLD, 0.5f * fade, 0.003f);
                }
            }
            case ANASTASIS_DOME -> {
                pose.translate(0, 0.05, 0);
                renderGeoModel(e, partialTick, pose, buffers, e.radius(), false);
                renderDome(pose, fx(buffers), r, time, fade);
            }
            case ULTIMATE_CLOCK -> {
                pose.mulPose(Axis.YP.rotationDegrees(time * 0.4f));
                renderGeoModel(e, partialTick, pose, buffers, e.radius(), false);
                renderGear(pose, fx(buffers), r * 0.32f, 12, time * 1.2f, 0.4f * fade, -r * 0.05f);
                renderGear(pose, fx(buffers), r * 1.12f, 36, -time * 0.3f, 0.35f * fade, 0.05f);
            }
            case CAST_CIRCLE, AGING_DIAL, REVERSAL_DIAL -> renderGeoModel(e, partialTick, pose, buffers, e.radius(), true);
        }
        pose.popPose();
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    /**
     * Tampon des formes procedurales (position + couleur).
     *
     * <p>ATTENTION : ne jamais garder le VertexConsumer entre deux rendus qui passent par le meme
     * MultiBufferSource. Celui-ci partage un seul BufferBuilder entre les RenderType qui n'ont pas de
     * tampon dedie : des qu'un modele GeckoLib ou la police dessine, ce tampon est relance avec un autre
     * format de sommet, et y ecrire ensuite position + couleur plante en
     * {@code IllegalStateException: Not filled all elements of the vertex}. Il faut donc le redemander
     * via cette methode juste avant chaque groupe de primitives.</p>
     */
    private static VertexConsumer fx(MultiBufferSource buffers) {
        return buffers.getBuffer(RenderType.lightning());
    }

    // ---------------------------------------------------------------- formes

    /** Cadran horizontal (plan XZ) : anneaux, graduations, chiffres romains, aiguilles. */
    private void renderDial(PoseStack pose, MultiBufferSource buffers, float r, float time, float fade,
                            float handSpeed, boolean reverse, boolean numerals) {
        VertexConsumer vc = fx(buffers);
        Matrix4f m = pose.last().pose();
        float a = fade;
        disc(m, vc, r * 0.98f, WHITE, 0.06f * a);
        ring(m, vc, r, r * 0.06f, GOLD, 0.9f * a, 0);
        ring(m, vc, r * 0.86f, r * 0.015f, WHITE, 0.7f * a, 0.001f);
        ring(m, vc, r * 0.18f, r * 0.03f, GOLD, 0.8f * a, 0.001f);
        // Graduations (60 minutes, 12 heures plus longues)
        for (int i = 0; i < 60; i++) {
            float ang = i * Mth.TWO_PI / 60f;
            boolean hour = i % 5 == 0;
            float in = r * (hour ? 0.88f : 0.92f);
            radial(m, vc, ang, in, r * 0.96f, r * (hour ? 0.018f : 0.007f), hour ? PALE_GOLD : WHITE, (hour ? 0.9f : 0.5f) * a, 0.002f);
        }
        // Aiguilles
        float dir = reverse ? -1 : 1;
        float minute = dir * time * handSpeed * 0.05f;
        float hourA = minute / 12f;
        radial(m, vc, hourA, -r * 0.08f, r * 0.5f, r * 0.035f, GOLD, a, 0.004f);
        radial(m, vc, minute, -r * 0.12f, r * 0.78f, r * 0.02f, WHITE, a, 0.005f);
        radial(m, vc, minute * 7f, -r * 0.15f, r * 0.84f, r * 0.006f, PALE_GOLD, 0.8f * a, 0.006f);
        if (numerals) {
            for (int i = 0; i < 12; i++) {
                float ang = i * Mth.TWO_PI / 12f;
                drawNumeral(pose, buffers, ROMAN[i], ang, r * 0.72f, r * 0.11f, a);
            }
        }
    }

    /** Sphere de Chrono Stasis : bulle translucide, anneaux en gyroscope, anneau de chiffres romains. */
    private void renderSphere(PoseStack pose, MultiBufferSource buffers, float r, float time, float fade) {
        VertexConsumer vc = fx(buffers);
        // Bulle (meridiens et paralleles)
        Matrix4f m0 = pose.last().pose();
        for (int lat = -2; lat <= 2; lat++) {
            float y = r * lat / 3f;
            float rr = Mth.sqrt(Math.max(0, r * r - y * y));
            pose.pushPose();
            pose.translate(0, y, 0);
            ring(pose.last().pose(), vc, rr, r * 0.012f, WHITE, 0.25f * fade, 0);
            pose.popPose();
        }
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 60 + time * 0.6f));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            ring(pose.last().pose(), vc, r, r * 0.012f, WHITE, 0.2f * fade, 0);
            pose.popPose();
        }
        // Anneaux en gyroscope (arretes : ils tournent tres lentement, la boucle temporelle)
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(70));
        pose.mulPose(Axis.ZP.rotationDegrees(time * 0.8f));
        ring(pose.last().pose(), vc, r * 1.08f, r * 0.04f, GOLD, 0.8f * fade, 0);
        pose.popPose();
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(65));
        pose.mulPose(Axis.XP.rotationDegrees(-time * 0.5f));
        ring(pose.last().pose(), vc, r * 1.14f, r * 0.03f, PALE_GOLD, 0.7f * fade, 0);
        pose.popPose();
        // Anneau horizontal de chiffres romains (orbite)
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(time * 1.5f));
        ring(pose.last().pose(), vc, r * 1.3f, r * 0.05f, GOLD, 0.85f * fade, 0);
        for (int i = 0; i < 12; i++) {
            drawNumeral(pose, buffers, ROMAN[i], i * Mth.TWO_PI / 12f, r * 1.3f, r * 0.12f, fade);
        }
        pose.popPose();
        // Lueur pale a l'interieur (aspect sepia de l'espace fige). Les chiffres romains ci-dessus sont passes
        // par la police : le tampon doit etre redemande.
        disc(m0, fx(buffers), r * 0.95f, 0xE0C9A6, 0.08f * fade);
    }

    /** Dome de Chrono Anastasis : paralleles qui montent et descendent lentement. */
    private void renderDome(PoseStack pose, VertexConsumer vc, float r, float time, float fade) {
        for (int i = 1; i <= 5; i++) {
            float t = ((i / 6f) + time * 0.004f) % 1f;
            float y = r * t * 0.8f;
            float rr = Mth.sqrt(Math.max(0, r * r - y * y));
            pose.pushPose();
            pose.translate(0, y, 0);
            ring(pose.last().pose(), vc, rr, r * 0.008f, i % 2 == 0 ? GOLD : WHITE, 0.3f * fade * (1 - t), 0);
            pose.popPose();
        }
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(i * 22.5f - time * 0.2f));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            arc(pose.last().pose(), vc, r, r * 0.006f, WHITE, 0.15f * fade, 0, Mth.PI);
            pose.popPose();
        }
    }

    /** Engrenage lumineux (anneau a dents). */
    private void renderGear(PoseStack pose, VertexConsumer vc, float r, int teeth, float angleDeg, float alpha, float y) {
        pose.pushPose();
        pose.translate(0, y, 0);
        pose.mulPose(Axis.YP.rotationDegrees(angleDeg));
        Matrix4f m = pose.last().pose();
        ring(m, vc, r, r * 0.08f, GOLD, alpha, 0);
        for (int i = 0; i < teeth; i++) {
            radial(m, vc, i * Mth.TWO_PI / teeth, r, r * 1.12f, r * 0.05f, GOLD, alpha, 0);
        }
        pose.popPose();
    }

    // ---------------------------------------------------------------- primitives (plan XZ, double face)

    private static void ring(Matrix4f m, VertexConsumer vc, float r, float w, int rgb, float alpha, float y) {
        arc(m, vc, r, w, rgb, alpha, y, Mth.TWO_PI);
    }

    private static void arc(Matrix4f m, VertexConsumer vc, float r, float w, int rgb, float alpha, float y, float span) {
        int seg = Math.max(24, Math.min(128, (int) (r * 12)));
        float in = r - w / 2, out = r + w / 2;
        for (int i = 0; i < seg; i++) {
            float a0 = span * i / seg, a1 = span * (i + 1) / seg;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            quad(m, vc, in * c0, y, in * s0, out * c0, y, out * s0, out * c1, y, out * s1, in * c1, y, in * s1, rgb, alpha);
        }
    }

    private static void disc(Matrix4f m, VertexConsumer vc, float r, int rgb, float alpha) {
        int seg = 48;
        for (int i = 0; i < seg; i++) {
            float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
            quad(m, vc, 0, 0, 0, r * Mth.cos(a0), 0, r * Mth.sin(a0), r * Mth.cos(a1), 0, r * Mth.sin(a1), 0, 0, 0, rgb, alpha);
        }
    }

    /** Segment radial (graduation, aiguille) a l'angle `ang` (0 = midi), de `from` a `to`. */
    private static void radial(Matrix4f m, VertexConsumer vc, float ang, float from, float to, float w, int rgb, float alpha, float y) {
        float dx = Mth.sin(ang), dz = -Mth.cos(ang);
        float px = -dz * w / 2, pz = dx * w / 2;
        quad(m, vc, dx * from - px, y, dz * from - pz, dx * to - px, y, dz * to - pz,
                dx * to + px, y, dz * to + pz, dx * from + px, y, dz * from + pz, rgb, alpha);
    }

    private static void quad(Matrix4f m, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, int rgb, float alpha) {
        if (alpha <= 0.003f) return;
        float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
        float a = Math.min(1f, alpha);
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a).endVertex();
        vc.vertex(m, x3, y3, z3).color(r, g, b, a).endVertex();
        // Face arriere
        vc.vertex(m, x3, y3, z3).color(r, g, b, a).endVertex();
        vc.vertex(m, x2, y2, z2).color(r, g, b, a).endVertex();
        vc.vertex(m, x1, y1, z1).color(r, g, b, a).endVertex();
        vc.vertex(m, x0, y0, z0).color(r, g, b, a).endVertex();
    }

    /** Chiffre romain couche dans le plan du cadran, oriente vers le centre. */
    private void drawNumeral(PoseStack pose, MultiBufferSource buffers, String text, float ang, float dist, float height, float alpha) {
        if (alpha <= 0.05f) return;
        pose.pushPose();
        pose.translate(Mth.sin(ang) * dist, 0.01, -Mth.cos(ang) * dist);
        pose.mulPose(Axis.YP.rotation(-ang));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        float s = height / 9f;
        pose.scale(s, s, s);
        int color = ((int) (Math.min(1f, alpha) * 255) << 24) | PALE_GOLD;
        float w = font.width(text);
        font.drawInBatch(text, -w / 2f, -4.5f, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        font.drawInBatch(text, -w / 2f, -4.5f, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static float easeOut(float t) {
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    @Override
    public ResourceLocation getTextureLocation(TimeEffectEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
