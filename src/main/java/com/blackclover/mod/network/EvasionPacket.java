package com.blackclover.mod.network;

import com.blackclover.mod.client.ClientPosture;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Reserve d'esquive apres une esquive ; le client la fait remonter seul, pleine en {@code recharge} ticks. */
public record EvasionPacket(int entityId, float ratio, int recharge) {
    public EvasionPacket(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readUnsignedByte() / 255f, buf.readVarInt());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeByte(Math.round(Math.max(0, Math.min(1, ratio)) * 255));
        buf.writeVarInt(recharge);
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPosture.receive(this));
        supplier.get().setPacketHandled(true);
    }
}
