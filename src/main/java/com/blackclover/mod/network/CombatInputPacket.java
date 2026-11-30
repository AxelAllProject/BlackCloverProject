package com.blackclover.mod.network;

import com.blackclover.mod.combat.CombatEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Le client envoie une intention. Le serveur choisit le coup, la cible et le moment de l'impact.
 * Les deux axes accompagnent l'attaque : ce sont des intentions de direction, comme pour le dash, et
 * ils ouvrent la variante de combo. Le serveur n'a pas les axes de deplacement d'un joueur autrement.
 */
public record CombatInputPacket(Intent intent, int forward, int left) {
    public enum Intent { ATTACK, STYLE, TECHNIQUE, GUARD }

    public CombatInputPacket(Intent intent) { this(intent, 0, 0); }

    public CombatInputPacket(FriendlyByteBuf buf) {
        this(buf.readEnum(Intent.class), buf.readByte(), buf.readByte());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(intent);
        buf.writeByte(forward);
        buf.writeByte(left);
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        if (context.getSender() != null) {
            var player = context.getSender();
            switch (intent) {
                case ATTACK -> CombatEngine.press(player, forward, left);
                case STYLE -> CombatEngine.changeStyle(player);
                case TECHNIQUE -> CombatEngine.technique(player);
                case GUARD -> CombatEngine.guard(player);
            }
        }
        context.setPacketHandled(true);
    }
}
