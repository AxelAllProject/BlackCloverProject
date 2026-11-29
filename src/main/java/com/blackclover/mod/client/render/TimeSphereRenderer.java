package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.ForgeRenderTypes;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Smooth equivalents of the two Blockbench meshes. The same atlas supplies the skin and soft halo. */
final class TimeSphereRenderer {
    private static final ResourceLocation ENERGY = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID,
            "textures/entity/chrono_offensive_orb.png");
    private static final ResourceLocation GLASS = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID,
            "textures/entity/chrono_stasis_sphere.png");
    private static final int LATITUDES = 16;
    private static final int LONGITUDES = 32;
    private static final List<Point> MESH = createMesh();

    private record Point(float x, float y, float z, float u, float v) {}

    private TimeSphereRenderer() {}

    static void render(PoseStack pose, MultiBufferSource buffers, float radius, float alpha, boolean glass) {
        if (radius < 0.008f || alpha < 0.01f) return;
        ResourceLocation skin = glass ? GLASS : ENERGY;
        VertexConsumer vertices = buffers.getBuffer(ForgeRenderTypes.getUnlitTranslucent(skin));
        PoseStack.Pose matrices = pose.last();
        int opacity = Math.round(alpha * 255);
        Vector3f toCamera = matrices.pose().getTranslation(new Vector3f()).negate();
        if (toCamera.lengthSquared() > 1.0e-6f) toCamera.normalize();
        else toCamera.set(0, 0, 1);
        matrices.normal().transformTranspose(toCamera).normalize();
        for (Point point : MESH) {
            int red = 255;
            int green = 255;
            if (!glass) {
                float facing = Mth.clamp(toCamera.dot(point.x, point.y, point.z), 0, 1);
                float white = facing * facing * (3f - 2f * facing);
                red = Math.round(Mth.lerp(white, 27, 255));
                green = Math.round(Mth.lerp(white, 200, 255));
            }
            vertices.vertex(matrices.pose(), radius * point.x, radius * point.y, radius * point.z)
                    .color(red, green, 255, opacity).uv(glass ? point.u : 0.765f, glass ? point.v : 0.5f)
                    .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                    .normal(matrices.normal(), point.x, point.y, point.z).endVertex();
        }
        if (!glass) {
            // Face the camera in the local model space, including when this is drawn from an arm.
            float edge = radius * 1.72f;
            int glow = (int) (opacity * 0.92f);
            Vector3f side = Math.abs(toCamera.y) < 0.96f ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, 1);
            side.cross(toCamera).normalize();
            Vector3f up = new Vector3f(toCamera).cross(side).normalize();
            // Behind the sphere, so the halo cannot draw seams on the core.
            Vector3f behind = new Vector3f(toCamera).mul(-radius * 1.02f);
            haloVertex(vertices, matrices, toCamera, behind, side, up, -edge, -edge, 0, 1, glow);
            haloVertex(vertices, matrices, toCamera, behind, side, up, edge, -edge, 0.496f, 1, glow);
            haloVertex(vertices, matrices, toCamera, behind, side, up, edge, edge, 0.496f, 0, glow);
            haloVertex(vertices, matrices, toCamera, behind, side, up, -edge, edge, 0, 0, glow);
        }
    }

    private static void haloVertex(VertexConsumer buffer, PoseStack.Pose pose, Vector3f normal, Vector3f center,
                                   Vector3f side, Vector3f up, float x, float y, float u, float v, int alpha) {
        buffer.vertex(pose.pose(), center.x + side.x * x + up.x * y, center.y + side.y * x + up.y * y,
                        center.z + side.z * x + up.z * y).color(255, 255, 255, alpha).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                .normal(pose.normal(), normal.x, normal.y, normal.z).endVertex();
    }

    private static List<Point> createMesh() {
        Point[][] lattice = new Point[LATITUDES + 1][LONGITUDES + 1];
        for (int y = 0; y <= LATITUDES; y++) {
            float v = y / (float) LATITUDES;
            float latitude = v * Mth.PI;
            for (int x = 0; x <= LONGITUDES; x++) {
                float u = x / (float) LONGITUDES;
                float longitude = u * Mth.TWO_PI;
                lattice[y][x] = new Point(Mth.sin(latitude) * Mth.cos(longitude), Mth.cos(latitude),
                        Mth.sin(latitude) * Mth.sin(longitude), 0.502f + u * 0.496f, v);
            }
        }
        List<Point> mesh = new ArrayList<>(LATITUDES * LONGITUDES * 4);
        for (int y = 0; y < LATITUDES; y++) {
            for (int x = 0; x < LONGITUDES; x++) {
                mesh.add(lattice[y][x]);
                mesh.add(lattice[y][x + 1]);
                mesh.add(lattice[y + 1][x + 1]);
                mesh.add(lattice[y + 1][x]);
            }
        }
        return List.copyOf(mesh);
    }
}
