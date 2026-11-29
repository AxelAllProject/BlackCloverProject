package com.blackclover.mod.network;

import com.blackclover.mod.mobility.GroundDash;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Intention seule. Les deux axes sont des intentions de déplacement. */
public record DashPacket(int forward, int left) {
    public DashPacket(FriendlyByteBuf buffer) { this(buffer.readByte(), buffer.readByte()); }
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeByte(forward);
        buffer.writeByte(left);
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        if (context.getSender() != null) GroundDash.request(context.getSender(), forward, left);
        context.setPacketHandled(true);
    }
}
