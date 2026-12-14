package com.blackclover.mod.network;

import com.blackclover.mod.combat.ManaZone;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Touche de Zone de mana : une intention. Le serveur verifie le deblocage, la recharge et le mana. */
public record ManaZonePacket() {
    public ManaZonePacket(FriendlyByteBuf buffer) { this(); }

    public void encode(FriendlyByteBuf buffer) {}

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        if (context.getSender() != null) ManaZone.toggle(context.getSender());
        context.setPacketHandled(true);
    }
}
