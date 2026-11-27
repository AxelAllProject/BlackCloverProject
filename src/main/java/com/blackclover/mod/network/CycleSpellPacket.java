package com.blackclover.mod.network;

import com.blackclover.mod.data.ManaCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : changer de sort (+1 suivant, -1 precedent). */
public record CycleSpellPacket(int direction) {
    public CycleSpellPacket(FriendlyByteBuf buf) { this(buf.readByte()); }

    public void encode(FriendlyByteBuf buf) { buf.writeByte(Integer.signum(direction)); }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null) {
            ManaCapability.get(player).ifPresent(data -> {
                data.cycle(direction);
                BCNetwork.syncMana(player, data);
            });
        }
        ctx.get().setPacketHandled(true);
    }
}
