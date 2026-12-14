package com.blackclover.mod.network;

import com.blackclover.mod.client.ClientForms;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> client : forme prise ou quittee par un etre. Part au changement et a l'entree en vue.
 *
 * @param form      identifiant dans {@code Forms}, ou null sans forme
 * @param remaining ticks restants, -1 sans limite
 */
public record FormPacket(int entityId, ResourceLocation form, int remaining) {
    public FormPacket(FriendlyByteBuf buffer) {
        this(buffer.readVarInt(), buffer.readBoolean() ? buffer.readResourceLocation() : null, buffer.readInt());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeBoolean(form != null);
        if (form != null) buffer.writeResourceLocation(form);
        buffer.writeInt(remaining);
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientForms.set(this));
        context.get().setPacketHandled(true);
    }
}
