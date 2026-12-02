package com.blackclover.mod.client;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;

/** Joueurs auxquels le serveur donne l'apparence de Yami. Sans dependance client. */
public final class ClientAppearance {
    private static final IntOpenHashSet YAMI = new IntOpenHashSet();

    private ClientAppearance() {}

    public static void set(int entityId, boolean yami) {
        if (yami) YAMI.add(entityId);
        else YAMI.remove(entityId);
    }

    public static boolean isYami(int entityId) { return YAMI.contains(entityId); }

    public static void clear() { YAMI.clear(); }
}
