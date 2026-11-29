package com.blackclover.mod.network;

import com.blackclover.mod.client.ScreenFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> client : tremblement d'ecran, flash colore et arret sur image.
 * shake = intensite (degres), shakeTicks = duree, flash = opacite du flash (0..1), hitstopTicks = arret sur image.
 */
public record ScreenFxPacket(float shake, int shakeTicks, float flash, int hitstopTicks, int color) {
    public ScreenFxPacket(float shake, int shakeTicks, float flash, int hitstopTicks) {
        this(shake, shakeTicks, flash, hitstopTicks, 0xC7EFFF);
    }

    public ScreenFxPacket(FriendlyByteBuf buf) {
        this(buf.readFloat(), buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readInt());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeFloat(shake);
        buf.writeVarInt(shakeTicks);
        buf.writeFloat(flash);
        buf.writeVarInt(hitstopTicks);
        buf.writeInt(color);
    }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ScreenFx.trigger(shake, shakeTicks, flash, hitstopTicks, color);
        ctx.get().setPacketHandled(true);
    }
}
