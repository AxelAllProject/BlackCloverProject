package com.blackclover.mod.magic.time;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Etat transitoire de la Magie du Temps pour un joueur (postures actives, historique de vie...). */
public final class TimeState {
    private static final Map<UUID, TimeState> STATES = new HashMap<>();

    public static final int HISTORY_TICKS = 100; // 5 secondes

    /** Posture de prevision ouverte par le sort fusionne Grigora / accélération inverse. */
    public long grigoraUntil;
    public long accelerationUntil;
    public long resurrectionReadyAt;
    /** Historique de la vie (une valeur par tick) pour Inversion temporelle. */
    public final float[] healthHistory = new float[HISTORY_TICKS];
    public int historyIndex;
    public boolean historyFilled;
    /** Zones de Chrono Anastasis actives. */
    public final List<Zone> zones = new ArrayList<>();

    public record Zone(Vec3 center, double radius, long until) {}

    private TimeState() {}

    public static TimeState of(UUID player) {
        return STATES.computeIfAbsent(player, k -> new TimeState());
    }

    public static void remove(UUID player) { STATES.remove(player); }

    public void recordHealth(float health) {
        healthHistory[historyIndex] = health;
        historyIndex = (historyIndex + 1) % HISTORY_TICKS;
        if (historyIndex == 0) historyFilled = true;
    }

    /** Vie la plus haute sur les 5 dernieres secondes (« avant la blessure »). */
    public float bestRecentHealth() {
        int n = historyFilled ? HISTORY_TICKS : historyIndex;
        float best = 0;
        for (int i = 0; i < n; i++) best = Math.max(best, healthHistory[i]);
        return best;
    }
}
