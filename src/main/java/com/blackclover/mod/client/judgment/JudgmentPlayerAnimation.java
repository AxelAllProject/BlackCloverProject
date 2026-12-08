package com.blackclover.mod.client.judgment;

import com.blackclover.mod.client.render.ZyxAngles;
import com.blackclover.mod.BlackClover;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Pose du joueur qui lance les Fleches du jugement : le clip {@code judgment_player.animation.json},
 * ecrit par {@code tools/cinematic/judgment_poses.py} avec la meme choregraphie que Patry. La main du
 * sort est la main droite du joueur (le bras gauche de Patry, en miroir).
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class JudgmentPlayerAnimation implements IAnimation {
    private static final ResourceLocation CLIP = ResourceLocation.fromNamespaceAndPath(BlackClover.MODID,
            "animations/judgment_player.animation.json");
    private static Map<String, NavigableMap<Float, Vector3f>> tracks = Map.of();
    private static float length = 10.8f;
    private final AbstractClientPlayer player;

    private JudgmentPlayerAnimation(AbstractClientPlayer player) { this.player = player; }

    @SubscribeEvent
    public static void register(FMLClientSetupEvent event) {
        // Au-dessus de la couche d'epee (42) : pendant l'ultime, le corps appartient au sort.
        event.enqueueWork(() -> PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                ResourceLocation.fromNamespaceAndPath(BlackClover.MODID, "judgment"), 60, JudgmentPlayerAnimation::new));
    }

    @SubscribeEvent
    public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) JudgmentPlayerAnimation::load);
    }

    private static void load(ResourceManager resources) {
        Map<String, NavigableMap<Float, Vector3f>> loaded = new HashMap<>();
        try (var reader = resources.openAsReader(CLIP)) {
            JsonObject clip = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations")
                    .getAsJsonObject("animation.judgment");
            length = clip.get("animation_length").getAsFloat();
            JsonObject bones = clip.getAsJsonObject("bones");
            for (var bone : bones.entrySet()) {
                NavigableMap<Float, Vector3f> keys = new TreeMap<>();
                for (var key : bone.getValue().getAsJsonObject().getAsJsonObject("rotation").entrySet()) {
                    var v = key.getValue().getAsJsonArray();
                    keys.put(Float.parseFloat(key.getKey()), new Vector3f(v.get(0).getAsFloat(), v.get(1).getAsFloat(),
                            v.get(2).getAsFloat()).mul(Mth.DEG_TO_RAD));
                }
                loaded.put(bone.getKey(), keys);
            }
        } catch (Exception failure) {
            BlackClover.LOGGER.warn("Animation du Jugement indisponible", failure);
        }
        tracks = Map.copyOf(loaded);
    }

    private float seconds(float delta) {
        for (JudgmentClient.Active active : JudgmentClient.active()) {
            if (active.packet.casterId() == player.getId() && !active.cancelled()) return active.time(delta) / 20f;
        }
        return -1;
    }

    @Override
    public boolean isActive() {
        float s = seconds(Minecraft.getInstance().getFrameTime());
        return s >= 0 && s < length && !tracks.isEmpty();
    }

    @Override
    public void setupAnim(float tickDelta) {}

    @Override
    public Vec3f get3DTransform(String part, TransformType type, float delta, Vec3f original) {
        if (type != TransformType.ROTATION) return original;
        // Miroir : la main droite du joueur joue le bras gauche de Patry.
        String bone = switch (part) {
            case "torso" -> "body";
            case "head" -> "head";
            case "rightArm" -> "arm_left";
            case "leftArm" -> "arm_right";
            case "rightLeg" -> "leg_left";
            case "leftLeg" -> "leg_right";
            default -> null;
        };
        float s = seconds(delta);
        if (bone == null || s < 0) return original;
        Vector3f pose = sample(tracks.get(bone), s);
        if (pose == null) return original;
        // Bedrock -> modele vanilla (y et z inverses), puis miroir gauche/droite (y et z inverses) : seul x reste.
        Vector3f target = new Vector3f(pose.x, pose.y, pose.z);
        if (part.equals("head")) target.add(original.getX(), original.getY(), original.getZ());
        float weight = (float) Math.min(Mth.clamp(s / .15f, 0, 1), Mth.clamp((length - s) / .3f, 0, 1));
        Quaternionf from = new Quaternionf().rotationZYX(original.getZ(), original.getY(), original.getX());
        Quaternionf to = new Quaternionf().rotationZYX(target.z, target.y, target.x);
        Vector3f result = ZyxAngles.of(from.slerp(to, weight));
        return new Vec3f(result.x, result.y, result.z);
    }

    private static Vector3f sample(NavigableMap<Float, Vector3f> keys, float time) {
        if (keys == null || keys.isEmpty()) return null;
        var before = keys.floorEntry(time);
        var after = keys.ceilingEntry(time);
        if (before == null) return new Vector3f(after.getValue());
        if (after == null || after.getKey().equals(before.getKey())) return new Vector3f(before.getValue());
        float k = (time - before.getKey()) / (after.getKey() - before.getKey());
        k = k * k * (3 - 2 * k);
        return new Vector3f(before.getValue()).lerp(after.getValue(), k);
    }
}
