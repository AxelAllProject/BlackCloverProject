package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.combat.CombatStyle;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Échantillonne les exports Bedrock de Blockbench sur les os du modèle de joueur. */
final class CombatAnimations {
    private static final ResourceLocation FILE = new ResourceLocation(BlackClover.MODID, "animations/humanoid_combat.animation.json");
    private static Map<String, Clip> clips = Map.of();

    private CombatAnimations() {}

    static void reload(ResourceManager manager) {
        Map<String, Clip> loaded = new HashMap<>();
        try (var reader = manager.openAsReader(FILE)) {
            JsonObject animations = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations");
            for (var entry : animations.entrySet()) {
                JsonObject animation = entry.getValue().getAsJsonObject();
                Map<String, NavigableMap<Float, Vector3f>> channels = new HashMap<>();
                for (var bone : animation.getAsJsonObject("bones").entrySet()) {
                    String channel = bone.getKey().equals("root") ? "position" : "rotation";
                    var data = bone.getValue().getAsJsonObject().get(channel);
                    if (data == null) continue;
                    NavigableMap<Float, Vector3f> keys = new TreeMap<>();
                    if (data.isJsonArray()) keys.put(0f, vector(data.getAsJsonArray(), channel));
                    else data.getAsJsonObject().entrySet().forEach(key ->
                            keys.put(Float.parseFloat(key.getKey()), vector(key.getValue().getAsJsonArray(), channel)));
                    if (!keys.isEmpty()) channels.put(bone.getKey(), keys);
                }
                loaded.put(entry.getKey(), new Clip(animation.get("animation_length").getAsFloat(), channels));
            }
            clips = Map.copyOf(loaded);
        } catch (IOException | RuntimeException e) {
            BlackClover.LOGGER.error("Cannot load combat animation {}", FILE, e);
        }
    }

    private static Vector3f vector(JsonArray values, String channel) {
        float x = values.get(0).getAsFloat();
        float y = values.get(1).getAsFloat();
        float z = values.get(2).getAsFloat();
        if (channel.equals("position")) return new Vector3f(-x, -y, z);
        return new Vector3f(x * Mth.DEG_TO_RAD, -y * Mth.DEG_TO_RAD, -z * Mth.DEG_TO_RAD);
    }

    static Clip clip(CombatStyle style, int index) {
        return clips.get("animation.combat." + style.id() + "." + style.strike(index).animation());
    }

    record Clip(float length, Map<String, NavigableMap<Float, Vector3f>> channels) {
        Vector3f sample(String bone, float progress) {
            NavigableMap<Float, Vector3f> keys = channels.get(bone);
            if (keys == null) return new Vector3f();
            float time = length * progress;
            var from = keys.floorEntry(time);
            var to = keys.ceilingEntry(time);
            if (from == null) return new Vector3f(to.getValue());
            if (to == null || from.getKey().equals(to.getKey())) return new Vector3f(from.getValue());
            Vector3f a = from.getValue();
            Vector3f b = to.getValue();
            float duration = to.getKey() - from.getKey();
            float t = (time - from.getKey()) / duration;
            Vector3f slope = new Vector3f(b).sub(a).div(duration);
            var before = keys.lowerEntry(from.getKey());
            var after = keys.higherEntry(to.getKey());
            Vector3f in = before == null ? new Vector3f() : tangent(slope,
                    new Vector3f(a).sub(before.getValue()).div(from.getKey() - before.getKey()));
            Vector3f out = after == null ? new Vector3f() : tangent(slope,
                    new Vector3f(after.getValue()).sub(b).div(after.getKey() - to.getKey()));
            Vector3f result = a.lerp(b, t * t * (3 - 2 * t), new Vector3f());
            float remaining = 1 - t;
            return result.fma(duration * t * remaining * remaining, in)
                    .fma(-duration * t * t * remaining, out);
        }

        // Conserve la vitesse entre les poses et freine aux changements de direction sans dépasser les clés.
        private static Vector3f tangent(Vector3f a, Vector3f b) {
            return new Vector3f(tangent(a.x, b.x), tangent(a.y, b.y), tangent(a.z, b.z));
        }

        private static float tangent(float a, float b) {
            return a * b > 0 ? 2 * a * b / (a + b) : 0;
        }
    }
}
