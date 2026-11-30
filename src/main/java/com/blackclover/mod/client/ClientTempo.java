package com.blackclover.mod.client;

/** Copie cote client du palier de Tempo du joueur local, remplie par TempoPacket. */
public final class ClientTempo {
    private static int tier;

    private ClientTempo() {}

    public static void set(int value) { tier = Math.max(0, value); }

    public static int tier() { return tier; }

    public static void reset() { tier = 0; }
}
