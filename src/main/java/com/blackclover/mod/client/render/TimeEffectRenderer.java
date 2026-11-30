package com.blackclover.mod.client.render;

import com.blackclover.mod.entity.TimeEffectEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Effets temporels du joueur et du boss : sphères lisses, cadrans Blockbench et ondes bleues. */
public class TimeEffectRenderer extends EntityRenderer<TimeEffectEntity> {
    private final software.bernie.geckolib.renderer.GeoEntityRenderer<TimeEffectEntity> geo;
    private static final int DIAL_BLUE = 0x5AB4FF;
    private static final int DIAL_PALE = 0xB5EFFF;
    private static final int WHITE = 0xFFFFFF;
    private static final int CYAN = 0x76E6FF;
    private static final int BLUE = 0x2588FF;
    public TimeEffectRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0;
        this.geo = new software.bernie.geckolib.renderer.GeoEntityRenderer<>(ctx, new BCGeoModel<>(TimeEffectEntity::modelName, "entity", false)) {
            @Override
            public net.minecraft.client.renderer.RenderType getRenderType(TimeEffectEntity animatable, ResourceLocation texture,
                                                                           MultiBufferSource bufferSource, float partialTick) {
                return net.minecraft.client.renderer.RenderType.entityTranslucentEmissive(texture);
            }
        };
    }

    /** Le cadran Blockbench est construit dans XZ, à plat. Seul le cadran flottant pivote. */
    private void renderGeoDial(TimeEffectEntity e, float partialTick, PoseStack pose, MultiBufferSource buffers, float r, boolean billboard) {
        pose.pushPose();
        if (billboard) {
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.mulPose(Axis.XP.rotationDegrees(90)); // XZ devient un cadran vertical dans le plan de la caméra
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
            case HELD_MAIN_ORB, HELD_OFF_ORB -> { /* Dessinées depuis le modèle des bras. */ }
            case STASIS_SPHERE -> renderStasis(pose, buffers, r, time, fade);
            case TIME_ORB, OFFENSIVE_ORB -> {
                Vec3 heading = e.visualFlightHeading();
                pose.mulPose(new Quaternionf().rotationTo(0, 0, 1,
                        (float) heading.x, (float) heading.y, (float) heading.z));
                TimeOrbModel.FLIGHT.render(pose, buffers, r, fade);
            }
            case CHRONO_IMPACT, CHRONO_BURST, CHRONO_CATACLYSM -> renderImpact(e, pose, buffers, p);
            case STOP_DIAL -> renderStopDial(pose, buffers, r, fade);
            case CHRONO_CHARGE -> {
                float radius = e.radius() * (1 - p * 0.7f);
                ring(pose.last().pose(), fx(buffers), radius, 0.075f, CYAN, (1 - p) * 0.8f, 0);
                ring(pose.last().pose(), fx(buffers), radius * 0.72f, 0.045f, WHITE, (1 - p) * 0.55f, 0.002f);
            }
            case GRIGORA_DIAL -> {
                pose.translate(0, 0.015, 0);
                renderGeoDial(e, partialTick, pose, buffers, Math.min(1.35f, e.radius() * 0.32f), false);
                ring(pose.last().pose(), fx(buffers), r, 0.034f, CYAN, 0.36f * fade, 0);
            }
            case MANA_ZONE -> renderManaZone(e, partialTick, pose, buffers, p * e.lifetime(), fade);
            case ANASTASIS_DOME -> {
                pose.translate(0, 0.05, 0);
                VertexConsumer vc = fx(buffers);
                Matrix4f matrix = pose.last().pose();
                ring(matrix, vc, r, 0.065f, BLUE, 0.55f * fade, 0.002f);
                ring(matrix, vc, r * 0.90f, 0.032f, CYAN, 0.44f * fade, 0.006f);
                for (int mark = 0; mark < 12; mark++) {
                    radial(matrix, vc, mark * Mth.TWO_PI / 12, r * .83f, r * .90f,
                            r * .009f, DIAL_PALE, .65f * fade, .009f);
                }
                radial(matrix, vc, -time * .16f, 0, r * .84f, r * .012f, WHITE, .58f * fade, .012f);
                radial(matrix, vc, -time * .037f, 0, r * .56f, r * .020f, CYAN, .54f * fade, .015f);
                renderDome(pose, vc, r, time, 0.64f * fade);
            }
            case ULTIMATE_CLOCK -> {
                pose.mulPose(Axis.YP.rotationDegrees(time * 0.4f));
                renderGeoDial(e, partialTick, pose, buffers, Math.min(9f, e.radius() * 0.48f), false);
                renderGear(pose, fx(buffers), r * 0.48f, 24, -time * 0.3f, 0.35f * fade, 0.05f);
            }
            case CAST_CIRCLE -> renderGeoDial(e, partialTick, pose, buffers, Math.min(e.radius(), 1.35f), true);
            case AGING_DIAL, REVERSAL_DIAL -> {
                float dial = Math.min(r, 1.35f);
                renderGeoDial(e, partialTick, pose, buffers, dial, true);
                pose.mulPose(entityRenderDispatcher.cameraOrientation());
                pose.mulPose(Axis.XP.rotationDegrees(90));
                Matrix4f matrix = pose.last().pose();
                VertexConsumer vc = fx(buffers);
                float spin = e.kind() == TimeEffectEntity.Kind.AGING_DIAL ? time * .46f : -time * .27f;
                ring(matrix, vc, dial * .80f, dial * .028f, CYAN, .42f * fade, .010f);
                radial(matrix, vc, spin, 0, dial * .79f, dial * .036f, WHITE, .86f * fade, .013f);
                radial(matrix, vc, spin * .19f, 0, dial * .51f, dial * .051f, CYAN, .69f * fade, .014f);
            }
        }
        pose.popPose();
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    private void renderManaZone(TimeEffectEntity e, float partialTick, PoseStack pose, MultiBufferSource buffers,
                                float age, float fade) {
        float radius = e.radius() * easeOut(Mth.clamp(age / 7, 0, 1));
        pose.translate(0, 0.03, 0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-age * 0.4f));
        renderGeoDial(e, partialTick, pose, buffers, Math.min(1.9f, radius * 0.30f), false);
        pose.popPose();

        Matrix4f matrix = pose.last().pose();
        VertexConsumer consumer = fx(buffers);
        ring(matrix, consumer, radius, radius * 0.045f, BLUE, 0.64f * fade, 0);
        ring(matrix, consumer, radius, radius * 0.013f, CYAN, 0.90f * fade, 0.006f);
        ring(matrix, consumer, radius * 0.82f, radius * 0.015f, DIAL_PALE, 0.48f * fade, 0.009f);
        for (int mark = 0; mark < 16; mark++) {
            radial(matrix, consumer, mark * Mth.TWO_PI / 16 + age * 0.008f,
                    radius * 0.82f, radius * 0.97f, radius * 0.012f, DIAL_BLUE, 0.64f * fade, 0.012f);
        }
        for (int i = 0; i < 2; i++) {
            float pulse = (age - 3 * i) / 12;
            if (pulse > 0 && pulse < 1) {
                float spread = e.radius() * easeOut(pulse);
                ring(matrix, consumer, spread, Math.max(0.06f, spread * 0.08f), i == 0 ? CYAN : WHITE,
                        0.72f * (1 - pulse) * fade, 0.024f + 0.02f * i);
            }
        }
        for (int i = 0; i < 3; i++) {
            float rise = ((age / 32f) + i / 3f) % 1f;
            float opacity = Mth.sin(rise * Mth.PI) * 0.52f * fade;
            float halo = radius * (0.15f + 0.19f * rise);
            ring(matrix, consumer, halo, Math.max(halo * 0.035f, 0.03f), CYAN, opacity, 2.5f * rise);
        }
    }

    private void renderImpact(TimeEffectEntity e, PoseStack pose, MultiBufferSource buffers, float progress) {
        boolean massive = e.kind() == TimeEffectEntity.Kind.CHRONO_CATACLYSM;
        boolean burst = e.kind() == TimeEffectEntity.Kind.CHRONO_BURST;
        float radius = e.radius();
        float coreLife = massive ? 0.58f : 0.38f;
        if (progress < coreLife) {
            float collapse = 1 - progress / coreLife;
            float core = Math.min(massive ? 5.6f : 2.1f, radius * 0.46f) * collapse * collapse;
            pose.pushPose();
            pose.translate(0, massive ? core * 0.7f : core * 0.4f, 0);
            TimeSphereRenderer.render(pose, buffers, core, collapse, false);
            pose.popPose();
        }
        VertexConsumer consumer = fx(buffers);
        Matrix4f matrix = pose.last().pose();
        int waves = massive ? 4 : burst ? 3 : 2;
        for (int i = 0; i < waves; i++) {
            float wave = Mth.clamp((progress - i * 0.09f) / 0.65f, 0, 1);
            if (wave <= 0 || wave >= 1) continue;
            float spread = radius * easeOut(Math.min(1f, wave * 1.8f));
            float intensity = (1 - wave) * (1 - wave);
            ring(matrix, consumer, spread, Math.max(0.055f, spread * 0.07f), BLUE, intensity * 0.78f, 0.025f * i);
            ring(matrix, consumer, spread, Math.max(0.025f, spread * 0.018f), i == 0 ? WHITE : CYAN,
                    intensity, 0.025f * i + 0.006f);
            if (massive || burst) {
                for (int mark = 0; mark < 12; mark++) {
                    radial(matrix, consumer, mark * Mth.TWO_PI / 12f + i * 0.12f,
                            spread * 0.83f, spread * 0.98f, spread * 0.026f, CYAN,
                            intensity * 0.75f, 0.025f * i + 0.006f);
                }
            }
        }
    }

    private void renderStopDial(PoseStack pose, MultiBufferSource buffers, float radius, float fade) {
        VertexConsumer consumer = fx(buffers);
        Matrix4f matrix = pose.last().pose();
        ring(matrix, consumer, radius, radius * 0.025f, BLUE, 0.9f * fade, 0);
        ring(matrix, consumer, radius * 0.89f, radius * 0.012f, CYAN, 0.46f * fade, 0.003f);
        for (int mark = 0; mark < 24; mark++) {
            radial(matrix, consumer, mark * Mth.TWO_PI / 24, radius * 0.89f, radius * 0.98f,
                    radius * 0.013f, CYAN, fade * 0.68f, 0.006f);
        }
        radial(matrix, consumer, 0, 0, radius * 0.80f, radius * 0.024f, WHITE, fade, 0.008f);
        radial(matrix, consumer, -Mth.HALF_PI / 2, 0, radius * 0.51f, radius * 0.035f, CYAN, fade, 0.008f);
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

    private void renderStasis(PoseStack pose, MultiBufferSource buffers, float radius, float time, float fade) {
        TimeSphereRenderer.render(pose, buffers, radius, fade, true);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(time * 1.15f));
        pose.mulPose(Axis.ZP.rotationDegrees(26));
        VertexConsumer vc = fx(buffers);
        float outer = radius * 1.035f;
        float halfHeight = radius * 0.055f;
        Matrix4f matrix = pose.last().pose();
        for (int i = 0; i < 48; i++) {
            float a = i * Mth.TWO_PI / 48;
            float b = (i + 1) * Mth.TWO_PI / 48;
            float x = Mth.cos(a) * outer, z = Mth.sin(a) * outer;
            float nextX = Mth.cos(b) * outer, nextZ = Mth.sin(b) * outer;
            quad(matrix, vc, x, -halfHeight, z, nextX, -halfHeight, nextZ,
                    nextX, halfHeight, nextZ, x, halfHeight, z, BLUE, 0.30f * fade);
            if (i % 2 == 0) {
                float tickX = Mth.lerp(0.18f, x, nextX) * 1.003f;
                float tickZ = Mth.lerp(0.18f, z, nextZ) * 1.003f;
                float length = i % 4 == 0 ? 0.8f : 0.5f;
                quad(matrix, vc, x * 1.003f, -halfHeight * length, z * 1.003f,
                        tickX, -halfHeight * length, tickZ, tickX, halfHeight * length, tickZ,
                        x * 1.003f, halfHeight * length, z * 1.003f, WHITE, 0.88f * fade);
            }
        }
        ring(matrix, vc, outer, radius * 0.012f, CYAN, 0.70f * fade, halfHeight);
        ring(matrix, vc, outer, radius * 0.012f, CYAN, 0.65f * fade, -halfHeight);
        pose.popPose();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-time * 1.6f));
        pose.mulPose(Axis.ZP.rotationDegrees(-54));
        ring(pose.last().pose(), vc, radius * 1.075f, radius * .018f, DIAL_PALE, .52f * fade, 0);
        pose.popPose();
    }

    /** Dome de Chrono Anastasis : paralleles qui montent et descendent lentement. */
    private void renderDome(PoseStack pose, VertexConsumer vc, float r, float time, float fade) {
        for (int i = 1; i <= 5; i++) {
            float t = ((i / 6f) + time * 0.004f) % 1f;
            float y = r * t * 0.8f;
            float rr = Mth.sqrt(Math.max(0, r * r - y * y));
            pose.pushPose();
            pose.translate(0, y, 0);
            ring(pose.last().pose(), vc, rr, r * 0.008f, i % 2 == 0 ? DIAL_BLUE : WHITE, 0.3f * fade * (1 - t), 0);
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
        ring(m, vc, r, r * 0.08f, DIAL_BLUE, alpha, 0);
        for (int i = 0; i < teeth; i++) {
            radial(m, vc, i * Mth.TWO_PI / teeth, r, r * 1.12f, r * 0.05f, DIAL_BLUE, alpha, 0);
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

    private static float easeOut(float t) {
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    @Override
    public ResourceLocation getTextureLocation(TimeEffectEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
