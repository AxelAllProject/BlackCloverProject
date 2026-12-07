package com.blackclover.mod.client.gravity;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.network.GravityFxPacket.Pose;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Clip de sort en cours de chaque Lucifero, boss ou joueur, envoye par le serveur ({@code GravityFxPacket} de forme
 * POSE, ou {@code DevilKingPacket}). Les deux rendus GeckoLib le lisent pour jouer le clip Blockbench du meme nom.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class LuciferoPoses {
    private static final Map<Integer, Playing> PLAYING = new HashMap<>();
    /** Horloge des poses en ticks du client, comme {@code DarkPoses}. */
    private static long clock;

    private LuciferoPoses() {}

    private record Playing(Pose pose, long start, int length) {}

    /** Image d'un clip : son nom Blockbench, le temps ecoule en secondes et le fondu d'entree et de sortie. */
    public record Frame(String clip, float seconds, float blend) {}

    public static void play(int entityId, Pose pose, int ticks) {
        PLAYING.put(entityId, new Playing(pose, clock, Math.max(1, ticks)));
    }

    public static void clear(int entityId) { PLAYING.remove(entityId); }

    public static Frame frame(int entityId, float partialTick) {
        Playing playing = PLAYING.get(entityId);
        if (playing == null) return null;
        float elapsed = clock - playing.start + partialTick;
        if (elapsed >= playing.length) return null;
        float blend = Math.min(Mth.clamp(elapsed * .5f, 0, 1), Mth.clamp((playing.length - elapsed) * .25f, 0, 1));
        return new Frame(playing.pose.clip(), elapsed / 20f, blend);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            PLAYING.clear();
            return;
        }
        if (!mc.isPaused()) clock++;
        PLAYING.values().removeIf(playing -> clock - playing.start >= playing.length);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { PLAYING.clear(); }
}
