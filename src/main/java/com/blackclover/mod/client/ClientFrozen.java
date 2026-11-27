package com.blackclover.mod.client;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;

/** Entites figees vues par le client (id -> ticks restants). Classe sans dependance client : utilisable partout. */
public final class ClientFrozen {
    private static final Int2IntOpenHashMap FROZEN = new Int2IntOpenHashMap();

    private ClientFrozen() {}

    public static void set(int entityId, int ticks) {
        if (ticks <= 0) FROZEN.remove(entityId);
        else FROZEN.put(entityId, ticks);
    }

    public static boolean isFrozen(int entityId) { return FROZEN.containsKey(entityId); }

    public static void tick() {
        if (FROZEN.isEmpty()) return;
        var it = FROZEN.int2IntEntrySet().iterator();
        while (it.hasNext()) {
            Int2IntMap.Entry e = it.next();
            int v = e.getIntValue() - 1;
            if (v <= 0) it.remove();
            else e.setValue(v);
        }
    }

    public static void clear() { FROZEN.clear(); }
}
