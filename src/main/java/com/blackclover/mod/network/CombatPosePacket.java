package com.blackclover.mod.network;

import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.combat.CombatStyle;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * step -1 efface la pose, step -2 synchronise uniquement le style sélectionné. {@code ticks} couvre tout le
 * coup, pose tenue comprise ; {@code hold} en donne les derniers ticks de pose tenue avant le retour en garde.
 */
public record CombatPosePacket(int entityId, CombatStyle style, int step, int ticks, int impactTick, int hold,
                               boolean hit) {
    public CombatPosePacket(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readEnum(CombatStyle.class), buf.readByte(), buf.readUnsignedByte(),
                buf.readUnsignedByte(), buf.readUnsignedByte(), buf.readBoolean());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeEnum(style);
        buf.writeByte(step);
        buf.writeByte(ticks);
        buf.writeByte(impactTick);
        buf.writeByte(hold);
        buf.writeBoolean(hit);
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> CombatClient.receive(this));
        supplier.get().setPacketHandled(true);
    }
}
