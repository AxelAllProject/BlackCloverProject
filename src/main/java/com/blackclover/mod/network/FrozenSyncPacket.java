package com.blackclover.mod.network;

import com.blackclover.mod.client.ClientFrozen;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Serveur -> client : une entite est figee pendant `ticks` (0 = liberee). */
public record FrozenSyncPacket(int entityId, int ticks) {
    public FrozenSyncPacket(FriendlyByteBuf buf) { this(buf.readVarInt(), buf.readVarInt()); }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeVarInt(ticks);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ClientFrozen.set(entityId, ticks);
        ctx.get().setPacketHandled(true);
    }
}
