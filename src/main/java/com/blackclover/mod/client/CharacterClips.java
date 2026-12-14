package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Clip Blockbench en cours de chaque joueur dessine par {@code CharacterPlayerRenderer} : un nom sans le prefixe
 * {@code animation.} et une duree en ticks du client. Un clip relance repart du debut.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class CharacterClips {
    private static final Map<Integer, Playing> PLAYING = new HashMap<>();
    private static long clock;
    private static int serial;

    private CharacterClips() {}

    private record Playing(String clip, long start, int length, int serial) {}

    /** @param serial change a chaque lancement, pour reconnaitre un clip relance */
    public record Frame(String clip, float seconds, int serial) {}

    public static void play(int entityId, String clip, int ticks) {
        PLAYING.put(entityId, new Playing(clip, clock, Math.max(1, ticks), ++serial));
    }

    public static void clear(int entityId) { PLAYING.remove(entityId); }

    public static Frame frame(int entityId, float partialTick) {
        Playing playing = PLAYING.get(entityId);
        if (playing == null) return null;
        float elapsed = clock - playing.start + partialTick;
        return elapsed >= playing.length ? null : new Frame(playing.clip, elapsed / 20f, playing.serial);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            PLAYING.clear();
            return;
        }
        if (!mc.isPaused()) clock++;
        PLAYING.values().removeIf(playing -> clock - playing.start >= playing.length);
    }
}
