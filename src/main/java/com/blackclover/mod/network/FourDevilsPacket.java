package com.blackclover.mod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> client : debut ou interruption de l'Union des quatre demons. Le client rejoue toute la cinematique depuis
 * ce seul paquet ({@link com.blackclover.mod.magic.shadow.FourDevilsTimeline}).
 *
 * @param origin pieds de Nacht au relachement
 * @param yaw    axe de la taille
 */
public record FourDevilsPacket(int casterId, Vec3 origin, float yaw, boolean cancel) {
    public FourDevilsPacket(FriendlyByteBuf buffer) {
        this(buffer.readVarInt(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()),
                buffer.readFloat(), buffer.readBoolean());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(casterId);
        buffer.writeDouble(origin.x);
        buffer.writeDouble(origin.y);
        buffer.writeDouble(origin.z);
        buffer.writeFloat(yaw);
        buffer.writeBoolean(cancel);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.blackclover.mod.client.shadow.FourDevilsClient.receive(this));
        context.get().setPacketHandled(true);
    }
}
