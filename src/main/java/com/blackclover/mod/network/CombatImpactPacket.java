package com.blackclover.mod.network;

import com.blackclover.mod.client.CombatImpactFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * One visual event for a confirmed contact. Clients lay out particles locally. {@code decisive} marque un
 * coup final ou une riposte apres parade : les clients proches y jouent l'eclat d'impact.
 */
public record CombatImpactPacket(Vec3 center, float yaw, boolean sword, boolean heavy, int density, boolean decisive,
                                 double floor) {
    public CombatImpactPacket(FriendlyByteBuf buffer) {
        this(new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                buffer.readFloat(), buffer.readBoolean(), buffer.readBoolean(), buffer.readUnsignedByte(),
                buffer.readBoolean(), buffer.readDouble());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeDouble(center.x);
        buffer.writeDouble(center.y);
        buffer.writeDouble(center.z);
        buffer.writeFloat(yaw);
        buffer.writeBoolean(sword);
        buffer.writeBoolean(heavy);
        buffer.writeByte(density);
        buffer.writeBoolean(decisive);
        buffer.writeDouble(floor);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CombatImpactFx.play(this));
        context.get().setPacketHandled(true);
    }
}
