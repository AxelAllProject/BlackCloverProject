package com.blackclover.mod.network;

import com.blackclover.mod.client.ScreenFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> client : tremblement d'ecran, flash dore et arret sur image.
 * shake = intensite (degres), shakeTicks = duree, flash = opacite du flash (0..1), hitstopTicks = arret sur image.
 */
public record ScreenFxPacket(float shake, int shakeTicks, float flash, int hitstopTicks) {
    public ScreenFxPacket(FriendlyByteBuf buf) { this(buf.readFloat(), buf.readVarInt(), buf.readFloat(), buf.readVarInt()); }

    public void encode(FriendlyByteBuf buf) {
        buf.writeFloat(shake);
        buf.writeVarInt(shakeTicks);
        buf.writeFloat(flash);
        buf.writeVarInt(hitstopTicks);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ScreenFx.trigger(shake, shakeTicks, flash, hitstopTicks);
        ctx.get().setPacketHandled(true);
    }
}
