package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.combat.CombatAction;
import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.combat.Technique;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Enchainement au katana du rendu de Yami : un clip {@code animation.katana_<coup>} par etape du combo d'epee, plus
 * l'Assaut ({@code katana_assault}) et la Projection ({@code katana_projection}),
 * anime dans {@code blockbench/yami_sukehiro.bbmodel} et exporte par {@code tools/anim/make_yami_clips.py}.
 *
 * <p>Le clip a la duree et le tick de contact de sa technique : il est lu sur le temps du moteur de combat
 * ({@link CombatClient.Frame#progress()}, .5 au contact), donc pause d'impact et cadence comprises. Les valeurs
 * sont rendues dans la convention de GeckoLib : X et Y des rotations Bedrock changent de signe.</p>
 */
final class YamiKatanaClips {
    private static final ResourceLocation FILE = new ResourceLocation(BlackClover.MODID, "animations/yami_sukehiro.animation.json");
    private static final String PREFIX = "animation.katana_";
    private static Map<String, Clip> clips = Map.of();

    private YamiKatanaClips() {}

    static void reload(ResourceManager manager) {
        Map<String, Clip> loaded = new HashMap<>();
        try (var reader = manager.openAsReader(FILE)) {
            JsonObject animations = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations");
            for (var entry : animations.entrySet()) {
                if (!entry.getKey().startsWith(PREFIX)) continue;
                JsonObject animation = entry.getValue().getAsJsonObject();
                Map<String, NavigableMap<Float, float[]>> rotations = new HashMap<>();
                Map<String, NavigableMap<Float, float[]>> positions = new HashMap<>();
                Map<String, NavigableMap<Float, float[]>> scales = new HashMap<>();
                for (var bone : animation.getAsJsonObject("bones").entrySet()) {
                    JsonObject data = bone.getValue().getAsJsonObject();
                    track(rotations, bone.getKey(), data, "rotation");
                    track(positions, bone.getKey(), data, "position");
                    track(scales, bone.getKey(), data, "scale");
                }
                loaded.put(entry.getKey(), new Clip(animation.get("animation_length").getAsFloat(), rotations, positions, scales));
            }
        } catch (IOException | RuntimeException e) {
            BlackClover.LOGGER.error("Cannot load Yami katana clips from {}", FILE, e);
        }
        clips = Map.copyOf(loaded);
    }

    private static void track(Map<String, NavigableMap<Float, float[]>> tracks, String bone, JsonObject data, String channel) {
        if (!data.has(channel) || !data.get(channel).isJsonObject()) return;
        boolean rotation = channel.equals("rotation");
        NavigableMap<Float, float[]> keys = new TreeMap<>();
        for (var key : data.getAsJsonObject(channel).entrySet()) {
            var v = key.getValue().getAsJsonArray();
            float x = v.get(0).getAsFloat(), y = v.get(1).getAsFloat(), z = v.get(2).getAsFloat();
            keys.put(Float.parseFloat(key.getKey()), rotation
                    ? new float[]{-x * Mth.DEG_TO_RAD, -y * Mth.DEG_TO_RAD, z * Mth.DEG_TO_RAD}
                    : new float[]{x, y, z});
        }
        if (!keys.isEmpty()) tracks.put(bone, keys);
    }

    /**
     * Clip de l'etape du combo d'epee, ou de l'Assaut et de la Projection (GUIDE_04) ; null pour un autre style, la
     * garde, une reaction ou une ressource absente. Le premier contact d'une technique a plusieurs coups cale le
     * clip : la progression du moteur est lineaire de part et d'autre.
     */
    static Clip clip(CombatClient.Frame frame) {
        if (frame == null || frame.style() != CombatStyle.SWORD) return null;
        Technique strike = technique(frame.style(), frame.step());
        if (strike == null) return null;
        Clip clip = clips.get(PREFIX + strike.animation());
        return clip == null ? null : clip.at(strike.impactTick() / (float) strike.ticks());
    }

    private static Technique technique(CombatStyle style, int slot) {
        if (slot < CombatStyle.COMBO_LENGTH) return style.strike(slot);
        for (CombatAction action : CombatAction.values()) {
            if (action.slot() == slot && action != CombatAction.GUARD) return action.technique(style);
        }
        return null;
    }

    /**
     * Pistes d'un clip ; {@code scales} : lame etiree des coupes (os weapon), {@code impact} : part de sa duree ou
     * tombe le contact.
     */
    record Clip(float length, Map<String, NavigableMap<Float, float[]>> rotations,
                Map<String, NavigableMap<Float, float[]>> positions, Map<String, NavigableMap<Float, float[]>> scales,
                float impact) {
        Clip(float length, Map<String, NavigableMap<Float, float[]>> rotations, Map<String, NavigableMap<Float, float[]>> positions,
             Map<String, NavigableMap<Float, float[]>> scales) {
            this(length, rotations, positions, scales, .5f);
        }

        Clip at(float impact) {
            return new Clip(length, rotations, positions, scales, Mth.clamp(impact, .05f, .95f));
        }

        /** Instant du clip, en secondes, pour une progression du moteur (.5 au contact). */
        float time(float progress) {
            return length * (progress <= .5f ? Mth.lerp(progress * 2, 0, impact) : Mth.lerp(progress * 2 - 1, impact, 1));
        }

        float[] rotation(String bone, float time) { return sample(rotations.get(bone), time); }

        float[] position(String bone, float time) { return sample(positions.get(bone), time); }

        float[] scale(String bone, float time) { return sample(scales.get(bone), time); }

        /** Cles au quart de tick : l'interpolation lineaire suit la courbe de Blockbench. */
        private static float[] sample(NavigableMap<Float, float[]> keys, float time) {
            if (keys == null) return null;
            var from = keys.floorEntry(time);
            var to = keys.ceilingEntry(time);
            if (from == null) return to.getValue();
            if (to == null || from.getKey().equals(to.getKey())) return from.getValue();
            float t = (time - from.getKey()) / (to.getKey() - from.getKey());
            float[] a = from.getValue(), b = to.getValue();
            return new float[]{Mth.lerp(t, a[0], b[0]), Mth.lerp(t, a[1], b[1]), Mth.lerp(t, a[2], b[2])};
        }
    }
}
