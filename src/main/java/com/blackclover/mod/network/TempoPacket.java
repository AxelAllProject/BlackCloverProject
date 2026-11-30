package com.blackclover.mod.network;

import com.blackclover.mod.client.ClientTempo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Serveur -> client : palier de Tempo du joueur local, envoye a chaque changement de palier. */
public record TempoPacket(int tier) {
    public TempoPacket(FriendlyByteBuf buffer) { this(buffer.readUnsignedByte()); }

    public void encode(FriendlyByteBuf buffer) { buffer.writeByte(tier); }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientTempo.set(tier));
        context.get().setPacketHandled(true);
    }
}
