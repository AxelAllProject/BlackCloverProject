package com.blackclover.mod.network;

import com.blackclover.mod.client.ClientAppearance;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Serveur -> client : ce joueur a, ou n'a plus, l'apparence de Yami. Le reglage client ne change que l'affichage. */
public record AppearancePacket(int entityId, boolean yami) {
    public AppearancePacket(FriendlyByteBuf buffer) { this(buffer.readVarInt(), buffer.readBoolean()); }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeBoolean(yami);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientAppearance.set(entityId, yami));
        context.get().setPacketHandled(true);
    }
}
