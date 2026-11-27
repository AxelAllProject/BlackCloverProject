package com.blackclover.mod.network;

import com.blackclover.mod.client.ClientManaData;
import com.blackclover.mod.data.ManaData;
import com.blackclover.mod.magic.MagicAttribute;
import com.blackclover.mod.magic.SpellCaster;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Serveur -> client : etat magique complet du joueur, pour le HUD. */
public record SyncManaPacket(String attribute, float mana, int maxMana, int level, int xp, int xpNext,
                             int storedTime, int maxStoredTime, int selected, float charge, int[] cooldowns) {

    public static SyncManaPacket of(ServerPlayer player, ManaData data) {
        MagicAttribute attr = data.attribute();
        int[] cds = new int[attr == null ? 0 : attr.spells().size()];
        long now = player.level().getGameTime();
        for (int i = 0; i < cds.length; i++) cds[i] = data.cooldownRemaining(attr.spells().get(i), now);
        float charge = attr == null || !data.isCharging() ? -1f
                : SpellCaster.chargeRatio(player, data, data.selectedSpell());
        return new SyncManaPacket(attr == null ? "" : attr.id().toString(), data.mana(), data.maxMana(), data.level(),
                data.xp(), data.xpForNextLevel(), data.storedTime(), ManaData.MAX_STORED_TIME, data.selected(), charge, cds);
    }

    public SyncManaPacket(FriendlyByteBuf buf) {
        this(buf.readUtf(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readVarIntArray());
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
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ClientManaData.apply(this);
        ctx.get().setPacketHandled(true);
    }
}
