package com.blackclover.mod.network;

import com.blackclover.mod.client.ClientManaData;
import com.blackclover.mod.combat.ManaArts;
import com.blackclover.mod.combat.ManaSkin;
import com.blackclover.mod.combat.ManaZone;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.SpellCaster;
import com.blackclover.mod.rpg.StoryUnlock;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Serveur -> client : etat magique complet du joueur, pour le HUD. */
public record SyncManaPacket(String attribute, float mana, int maxMana, int level, int xp, int xpNext,
                             int storedTime, int maxStoredTime, int selected, float charge, int[] cooldowns,
                             byte arts, int zoneCooldown) {
    /** Bits de {@code arts} : Peau debloquee, Peau tombee a sec, Zone debloquee, Zone ouverte. */
    public static final int SKIN = 1, SKIN_BROKEN = 2, ZONE = 4, ZONE_OPEN = 8;

    public static SyncManaPacket of(ServerPlayer player, ManaData data) {
        MagicAttribute attr = data.attribute();
        int[] cds = new int[attr == null ? 0 : attr.spells().size()];
        long now = player.level().getGameTime();
        for (int i = 0; i < cds.length; i++) cds[i] = data.cooldownRemaining(attr.spells().get(i), now);
        float charge = attr == null || !data.isCharging() ? -1f
                : SpellCaster.chargeRatio(player, data, data.selectedSpell());
        return new SyncManaPacket(attr == null ? "" : attr.id().toString(), data.mana(), data.maxMana(), data.level(),
                data.xp(), data.xpForNextLevel(), data.storedTime(), ManaData.MAX_STORED_TIME, data.selected(), charge, cds,
                (byte) arts(player), ManaZone.cooldown(player));
    }

    private static int arts(ServerPlayer player) {
        boolean skin = ManaArts.masters(player, StoryUnlock.MANA_SKIN), zone = ManaArts.masters(player, StoryUnlock.MANA_ZONE);
        return (skin ? SKIN : 0) | (skin && ManaSkin.broken(player) ? SKIN_BROKEN : 0)
                | (zone ? ZONE : 0) | (ManaZone.active(player) ? ZONE_OPEN : 0);
    }

    public SyncManaPacket(FriendlyByteBuf buf) {
        this(buf.readUtf(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readVarIntArray(),
                buf.readByte(), buf.readVarInt());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(attribute);
        buf.writeFloat(mana);
        buf.writeVarInt(maxMana);
        buf.writeVarInt(level);
        buf.writeVarInt(xp);
        buf.writeVarInt(xpNext);
        buf.writeVarInt(storedTime);
        buf.writeVarInt(maxStoredTime);
        buf.writeVarInt(selected);
        buf.writeFloat(charge);
        buf.writeVarIntArray(cooldowns);
        buf.writeByte(arts);
        buf.writeVarInt(zoneCooldown);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ClientManaData.apply(this);
        ctx.get().setPacketHandled(true);
    }
}
