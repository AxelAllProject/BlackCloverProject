package com.blackclover.mod.client;

import com.blackclover.mod.network.AppearancePacket.Look;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

/** Apparence de personnage que le serveur donne a chaque joueur (Yami, Lucifero). Sans dependance client. */
public final class ClientAppearance {
    private static final Int2ObjectOpenHashMap<Look> LOOKS = new Int2ObjectOpenHashMap<>();

    private ClientAppearance() {}

    public static void set(int entityId, Look look) {
        if (look == Look.NONE) LOOKS.remove(entityId);
        else LOOKS.put(entityId, look);
    }

    public static void set(int entityId, boolean yami) { set(entityId, yami ? Look.YAMI : Look.NONE); }

    public static Look look(int entityId) { return LOOKS.getOrDefault(entityId, Look.NONE); }

    public static boolean isYami(int entityId) { return look(entityId) == Look.YAMI; }

    public static boolean isLucifero(int entityId) { return look(entityId) == Look.LUCIFERO; }

    public static void clear() { LOOKS.clear(); }
}
