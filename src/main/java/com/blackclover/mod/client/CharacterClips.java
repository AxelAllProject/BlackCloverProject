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

    /** @param from position du clip au depart de cette vitesse, en ticks du clip ; {@code began} : debut du clip */
    private record Playing(String clip, long began, long start, float from, float speed, int length, int serial) {
        float position(float time) { return from + (time - start) * speed; }
    }

    /**
     * @param serial change a chaque lancement, pour reconnaitre un clip relance
     * @param pace   vitesse a donner au lecteur GeckoLib : il ne connait que le temps ecoule depuis le debut du clip
     */
    public record Frame(String clip, float seconds, int serial, double pace) {}

    public static void play(int entityId, String clip, int ticks) { play(entityId, clip, ticks, 1, false); }

    /** @param resume le meme clip, deja en cours, garde sa position et ne change que de vitesse */
    public static void play(int entityId, String clip, int ticks, float speed, boolean resume) {
        Playing before = PLAYING.get(entityId);
        int length = Math.max(1, ticks);
        if (resume && before != null && before.clip.equals(clip)) {
            PLAYING.put(entityId, new Playing(clip, before.began, clock, before.position(clock), speed, length, before.serial));
        } else PLAYING.put(entityId, new Playing(clip, clock, clock, 0, speed, length, ++serial));
    }

    public static void clear(int entityId) { PLAYING.remove(entityId); }

    public static Frame frame(int entityId, float partialTick) {
        Playing playing = PLAYING.get(entityId);
        if (playing == null) return null;
        float now = clock + partialTick;
        if (now - playing.start >= playing.length) return null;
        float position = playing.position(now), elapsed = now - playing.began;
        return new Frame(playing.clip, position / 20f, playing.serial, elapsed < .05f ? playing.speed : position / elapsed);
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
