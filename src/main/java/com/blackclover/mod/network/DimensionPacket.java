package com.blackclover.mod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> client : debut ou interruption de la Taillade dimensionnelle des tenebres. Le client rejoue toute
 * la cinematique depuis ce seul paquet ({@link com.blackclover.mod.magic.dark.DimensionTimeline}) ; la graine
 * donne les memes coupes secondaires que celles qui blessent et tranchent cote serveur.
 *
 * @param origin pieds de Yami au relachement
 * @param aim    pieds de la cible au relachement : la coupe file vers ce point
 * @param scale  echelle de la zone de destruction ({@code darkDimensionZoneScale})
 */
public record DimensionPacket(int casterId, int targetId, Vec3 origin, Vec3 aim, float scale, long seed, boolean cancel) {
    public DimensionPacket(FriendlyByteBuf buffer) {
        this(buffer.readVarInt(), buffer.readVarInt(), read(buffer), read(buffer), buffer.readFloat(), buffer.readLong(),
                buffer.readBoolean());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(casterId);
        buffer.writeVarInt(targetId);
        write(buffer, origin);
        write(buffer, aim);
        buffer.writeFloat(scale);
        buffer.writeLong(seed);
        buffer.writeBoolean(cancel);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.blackclover.mod.client.dimension.DimensionClient.receive(this));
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
