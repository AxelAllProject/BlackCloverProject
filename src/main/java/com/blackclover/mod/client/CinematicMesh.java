package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.io.IOException;

/**
 * Maillages modelises dans Blender ({@code assets/blackclover/cinematic/*.json}) : lecture et pose dans le
 * monde. Format commun : {@code {"stride": 7, "triangles": [x, y, z, nx, ny, nz, glow, ...]}}, deja
 * triangule. La couleur reste au code ; {@code glow} eclaire le coeur et tire vers le blanc.
 * Classe client uniquement.
 */
public final class CinematicMesh {
    private static final Gson GSON = new Gson();

    private CinematicMesh() {}

    /** Lit un maillage ; {@code null} (et un avertissement) s'il manque ou s'il est mal forme. */
    public static float[] read(ResourceManager resources, ResourceLocation file, String label) {
        try (var reader = resources.openAsReader(file)) {
            JsonObject json = GSON.fromJson(reader, JsonObject.class);
            float[] triangles = GSON.fromJson(json.get("triangles"), float[].class);
            return triangles.length % 21 == 0 ? triangles : null;
        } catch (IOException | RuntimeException failure) {
            BlackClover.LOGGER.warn("Maillage {} introuvable : {}", label, file, failure);
            return null;
        }
    }

    /** {@link #place(BufferBuilder, Matrix4f, Vec3, float[], Vec3, Vec3, Vec3, Vec3, double, double, double, float, int, float, float, float)} sans filtre, blanc de coeur 0,35. */
    public static void place(BufferBuilder buffer, Matrix4f pose, Vec3 camera, float[] mesh, Vec3 origin, Vec3 right,
                             Vec3 up, Vec3 forward, double width, double height, double length, float spin, int color,
                             float alpha) {
        place(buffer, pose, camera, mesh, origin, right, up, forward, width, height, length, spin, color, alpha, 0, .35f);
    }

    /**
     * Pose un maillage dans le repere {@code right, up, forward} : x est mis a l'echelle de {@code width},
     * y de {@code height}, z de {@code length}, et tourne de {@code spin} dans le plan x-y. La lueur du sommet
     * et un lisere face a la camera eclairent la couleur. Les triangles dont la lueur est sous
     * {@code minGlow} sont omis (pour ne garder que le coeur d'un volume a coques). {@code white} est la part
     * de blanc ajoutee au coeur. Le tampon attend {@code TRIANGLES, POSITION_COLOR}.
     */
    public static void place(BufferBuilder buffer, Matrix4f pose, Vec3 camera, float[] mesh, Vec3 origin, Vec3 right,
                             Vec3 up, Vec3 forward, double width, double height, double length, float spin, int color,
                             float alpha, float minGlow, float white) {
        if (mesh == null || alpha <= .01f || Math.abs(height) <= .001 || Math.abs(width) <= .001) return;
        float cos = Mth.cos(spin), sin = Mth.sin(spin);
        float r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
        double ox = origin.x - camera.x, oy = origin.y - camera.y, oz = origin.z - camera.z;
        for (int t = 0; t < mesh.length; t += 21) {
            if (minGlow > 0 && mesh[t + 6] < minGlow) continue;
            for (int i = t; i < t + 21; i += 7) {
                float mx = mesh[i] * cos - mesh[i + 1] * sin, my = mesh[i] * sin + mesh[i + 1] * cos;
                float nx = mesh[i + 3] * cos - mesh[i + 4] * sin, ny = mesh[i + 3] * sin + mesh[i + 4] * cos;
                double px = ox + right.x * mx * width + up.x * my * height + forward.x * mesh[i + 2] * length;
                double py = oy + right.y * mx * width + up.y * my * height + forward.y * mesh[i + 2] * length;
                double pz = oz + right.z * mx * width + up.z * my * height + forward.z * mesh[i + 2] * length;
                double wx = right.x * nx + up.x * ny + forward.x * mesh[i + 5];
                double wy = right.y * nx + up.y * ny + forward.y * mesh[i + 5];
                double wz = right.z * nx + up.z * ny + forward.z * mesh[i + 5];
                double distance = Math.sqrt(px * px + py * py + pz * pz) + 1.0e-4;
                float facing = (float) Math.abs((wx * px + wy * py + wz * pz) / distance);
                float glow = mesh[i + 6];
                float bright = (.45f + .55f * glow) * (.65f + .75f * (1 - facing));
                // Les parties les plus lumineuses tirent vers le blanc, comme un coeur d'energie.
                float core = white * glow;
                buffer.vertex(pose, (float) px, (float) py, (float) pz)
                        .color(Math.min(1, (r + (1 - r) * core) * bright), Math.min(1, (g + (1 - g) * core) * bright),
                                Math.min(1, (b + (1 - b) * core) * bright), alpha)
                        .endVertex();
            }
        }
    }
}
