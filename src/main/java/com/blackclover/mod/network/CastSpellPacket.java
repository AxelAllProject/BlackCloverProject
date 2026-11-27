package com.blackclover.mod.network;

import com.blackclover.mod.magic.SpellCaster;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> serveur : touche de lancement enfoncee (pressed = true) ou relachee (false). */
public record CastSpellPacket(boolean pressed) {
    public CastSpellPacket(FriendlyByteBuf buf) { this(buf.readBoolean()); }

    public void encode(FriendlyByteBuf buf) { buf.writeBoolean(pressed); }

    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer player = ctx.get().getSender();
        if (player != null && player.isAlive()) {
            if (pressed) SpellCaster.onCastPressed(player);
            else SpellCaster.onCastReleased(player);
        }
        ctx.get().setPacketHandled(true);
    }
}
