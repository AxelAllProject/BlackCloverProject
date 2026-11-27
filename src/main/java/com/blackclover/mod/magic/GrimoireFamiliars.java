package com.blackclover.mod.magic;

import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.entity.FloatingGrimoireEntity;
import com.blackclover.mod.item.GrimoireItem;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Gere le grimoire flottant de chaque mage : il apparait quand le joueur porte son grimoire, disparait sinon. */
public final class GrimoireFamiliars {
    private static final Map<UUID, FloatingGrimoireEntity> FAMILIARS = new HashMap<>();

    private GrimoireFamiliars() {}

    /** Appele toutes les 10 ticks pour chaque joueur. */
    public static void update(ServerPlayer player, ManaData data) {
        MagicAttribute attr = data.attribute();
        FloatingGrimoireEntity current = FAMILIARS.get(player.getUUID());
        boolean wanted = attr != null && player.isAlive() && !player.isSpectator()
                && GrimoireItem.hasOwnGrimoire(player, attr.id());
        if (current != null && (current.isRemoved() || current.level() != player.level() || current.attribute() != attr)) {
            if (!current.isRemoved()) current.discard();
            FAMILIARS.remove(player.getUUID());
            current = null;
        }
        if (wanted && current == null) {
            FloatingGrimoireEntity e = FloatingGrimoireEntity.create(player, attr);
            player.level().addFreshEntity(e);
            FAMILIARS.put(player.getUUID(), e);
        } else if (!wanted && current != null) {
            current.discard();
            FAMILIARS.remove(player.getUUID());
        }
    }

    /** Ouvre le grimoire flottant (pages qui tournent) pendant `ticks`. */
    public static void open(ServerPlayer player, int ticks) {
        FloatingGrimoireEntity e = FAMILIARS.get(player.getUUID());
        if (e != null && !e.isRemoved()) e.openFor(ticks);
    }

    public static void remove(ServerPlayer player) {
        FloatingGrimoireEntity e = FAMILIARS.remove(player.getUUID());
        if (e != null) e.discard();
    }
}
