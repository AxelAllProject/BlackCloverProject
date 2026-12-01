package com.blackclover.mod.network;

import com.blackclover.mod.client.FlashStepFx;
import com.blackclover.mod.combat.FlashStep;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Pas eclair : le corps de {@code entityId} est masque {@code hide} ticks, et un trait de la couleur de sa
 * magie relie {@code from} a {@code to} quand les deux points different. Purement visuel : le deplacement
 * lui-meme reste celui du serveur.
 */
public record FlashStepPacket(int entityId, Vec3 from, Vec3 to, FlashStep.Matter matter,
                              FlashStep.Kind kind, int hide) {
    public FlashStepPacket(FriendlyByteBuf buf) {
        this(buf.readVarInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                buf.readEnum(FlashStep.Matter.class), buf.readEnum(FlashStep.Kind.class), buf.readUnsignedByte());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeDouble(from.x);
        buf.writeDouble(from.y);
        buf.writeDouble(from.z);
        buf.writeDouble(to.x);
        buf.writeDouble(to.y);
        buf.writeDouble(to.z);
        buf.writeEnum(matter);
        buf.writeEnum(kind);
        buf.writeByte(hide);
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> FlashStepFx.receive(this));
        supplier.get().setPacketHandled(true);
    }
}
