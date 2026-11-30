package com.blackclover.mod.network;

import com.blackclover.mod.client.LightFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record LightFxPacket(Shape shape, Vec3 start, Vec3 end, float size) {
    public enum Shape { ORB, BLADE, TRAIL, RAY, RING, IMPACT }

    public LightFxPacket(FriendlyByteBuf buffer) {
        this(buffer.readEnum(Shape.class), readPoint(buffer), readPoint(buffer), buffer.readFloat());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeEnum(shape);
        writePoint(buffer, start);
        writePoint(buffer, end);
        buffer.writeFloat(size);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> LightFx.play(this));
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
