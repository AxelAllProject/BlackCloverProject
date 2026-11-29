package com.blackclover.mod.network;

import com.blackclover.mod.combat.CombatEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Le client envoie une intention. Le serveur choisit le coup, la cible et le moment de l'impact. */
public record CombatInputPacket(boolean changeStyle) {
    public CombatInputPacket(FriendlyByteBuf buf) { this(buf.readBoolean()); }
    public void encode(FriendlyByteBuf buf) { buf.writeBoolean(changeStyle); }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        if (context.getSender() != null) {
            if (changeStyle) CombatEngine.changeStyle(context.getSender());
            else CombatEngine.press(context.getSender());
        }
        context.setPacketHandled(true);
    }
}
