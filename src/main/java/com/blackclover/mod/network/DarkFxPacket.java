package com.blackclover.mod.network;

import com.blackclover.mod.client.DarkCue;
import com.blackclover.mod.client.DarkPoses;
import com.blackclover.mod.client.DarkFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Serveur -> client : un instant visuel des tenebres. Le sens de chaque champ est dans {@link DarkCue}. */
public record DarkFxPacket(DarkCue cue, int ownerId, Vec3 start, Vec3 end, int ticks, float value) {
    public DarkFxPacket(FriendlyByteBuf buffer) {
        this(buffer.readEnum(DarkCue.class), buffer.readInt(), readPoint(buffer), readPoint(buffer),
                buffer.readVarInt(), buffer.readFloat());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeEnum(cue);
        buffer.writeInt(ownerId);
        writePoint(buffer, start);
        writePoint(buffer, end);
        buffer.writeVarInt(ticks);
        buffer.writeFloat(value);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
            DarkFx.play(cue, ownerId, start, end, ticks, value);
            DarkPoses.play(cue, ownerId, ticks);
        });
        context.get().setPacketHandled(true);
    }

    private static Vec3 readPoint(FriendlyByteBuf buffer) {
        return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    private static void writePoint(FriendlyByteBuf buffer, Vec3 point) {
        buffer.writeDouble(point.x);
        buffer.writeDouble(point.y);
        buffer.writeDouble(point.z);
    }
}
