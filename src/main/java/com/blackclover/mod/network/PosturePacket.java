package com.blackclover.mod.network;

import com.blackclover.mod.client.ClientPosture;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Posture d'une entite pour les barres du HUD : remplissage, brise-garde en cours, serie de parades. */
public record PosturePacket(int entityId, float ratio, boolean broken, int streak) {
    public PosturePacket(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readUnsignedByte() / 255f, buf.readBoolean(), buf.readUnsignedByte());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeByte(Math.round(Math.max(0, Math.min(1, ratio)) * 255));
        buf.writeBoolean(broken);
        buf.writeByte(Math.max(0, Math.min(255, streak)));
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPosture.receive(this));
        supplier.get().setPacketHandled(true);
    }
}
