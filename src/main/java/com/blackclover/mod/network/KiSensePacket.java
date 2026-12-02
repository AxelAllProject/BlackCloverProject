package com.blackclover.mod.network;

import com.blackclover.mod.client.DarkFx;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Serveur -> lanceur seul : etres percus par le ki. */
public record KiSensePacket(int[] ids) {
    private static final int MAX = 32;

    public KiSensePacket(FriendlyByteBuf buffer) { this(buffer.readVarIntArray(MAX)); }

    public void encode(FriendlyByteBuf buffer) { buffer.writeVarIntArray(ids); }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> DarkFx.sense(ids));
        context.get().setPacketHandled(true);
    }
}
