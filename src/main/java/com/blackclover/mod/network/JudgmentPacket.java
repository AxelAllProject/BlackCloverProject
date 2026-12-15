package com.blackclover.mod.network;

import com.blackclover.mod.magic.light.LightForm;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> client : debut ou interruption des Fleches du jugement. Le client rejoue tout le
 * spectacle depuis ce seul paquet ; la graine donne la meme pluie que celle qui blesse cote serveur.
 */
public record JudgmentPacket(int casterId, Vec3 start, Vec3 center, double ceiling, float radius, float hover,
                             long seed, boolean cancel, LightForm look) {
    public JudgmentPacket(FriendlyByteBuf buffer) {
        this(buffer.readVarInt(), read(buffer), read(buffer), buffer.readDouble(), buffer.readFloat(),
                buffer.readFloat(), buffer.readLong(), buffer.readBoolean(), LightForm.byOrdinal(buffer.readByte()));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(casterId);
        write(buffer, start);
        write(buffer, center);
        buffer.writeDouble(ceiling);
        buffer.writeFloat(radius);
        buffer.writeFloat(hover);
        buffer.writeLong(seed);
        buffer.writeBoolean(cancel);
        buffer.writeByte(look.ordinal());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.blackclover.mod.client.judgment.JudgmentClient.receive(this));
        context.get().setPacketHandled(true);
    }

    private static Vec3 read(FriendlyByteBuf buffer) {
        return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    private static void write(FriendlyByteBuf buffer, Vec3 point) {
        buffer.writeDouble(point.x);
        buffer.writeDouble(point.y);
        buffer.writeDouble(point.z);
    }
}
