package com.blackclover.mod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> client : debut ou interruption de la Gravite du Roi demon. Le client rejoue toute la cinematique
 * depuis ce seul paquet ({@link com.blackclover.mod.magic.gravity.DevilKingTimeline}) ; la graine donne les memes
 * crateres secondaires que cote serveur.
 *
 * @param origin pieds de Lucifero au relachement
 * @param target point vise au sol
 * @param scale  echelle de l'ultime ({@code devilKingScale})
 */
public record DevilKingPacket(int casterId, Vec3 origin, Vec3 target, float scale, long seed, boolean cancel) {
    public DevilKingPacket(FriendlyByteBuf buffer) {
        this(buffer.readVarInt(), read(buffer), read(buffer), buffer.readFloat(), buffer.readLong(), buffer.readBoolean());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(casterId);
        write(buffer, origin);
        write(buffer, target);
        buffer.writeFloat(scale);
        buffer.writeLong(seed);
        buffer.writeBoolean(cancel);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.blackclover.mod.client.devilking.DevilKingClient.receive(this));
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
