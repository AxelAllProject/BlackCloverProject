package com.blackclover.mod.network;

import com.blackclover.mod.client.ClientAppearance;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Serveur -> client : apparence de personnage donnee a ce joueur par sa magie (Yami, Lucifero, Patry, ou aucune). Le reglage
 * client ne change que l'affichage.
 */
public record AppearancePacket(int entityId, Look look) {
    /** L'ordinal est transmis : ajouter en fin de liste. */
    public enum Look { NONE, YAMI, LUCIFERO, PATRY, NACHT }

    public AppearancePacket(int entityId, boolean yami) { this(entityId, yami ? Look.YAMI : Look.NONE); }

    public AppearancePacket(FriendlyByteBuf buffer) {
        this(buffer.readVarInt(), Look.values()[Math.min(buffer.readUnsignedByte(), Look.values().length - 1)]);
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(entityId);
        buffer.writeByte(look.ordinal());
    }

    public void handle(Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientAppearance.set(entityId, look));
        context.get().setPacketHandled(true);
    }
}
