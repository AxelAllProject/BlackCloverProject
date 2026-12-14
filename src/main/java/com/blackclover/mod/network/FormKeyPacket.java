package com.blackclover.mod.network;

import com.blackclover.mod.form.Forms;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Touche de forme : une intention. Le serveur verifie la magie, l'histoire, la recharge et le mana.
 *
 * @param second accroupi : la seconde forme du personnage
 */
public record FormKeyPacket(boolean second) {
    public FormKeyPacket(FriendlyByteBuf buffer) { this(buffer.readBoolean()); }

    public void encode(FriendlyByteBuf buffer) { buffer.writeBoolean(second); }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        if (context.getSender() != null) Forms.toggle(context.getSender(), second);
        context.setPacketHandled(true);
    }
}
