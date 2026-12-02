package com.blackclover.mod.network;

import com.blackclover.mod.combat.CombatEngine;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Le client envoie une intention. Le serveur choisit le coup, la cible et le moment de l'impact (GUIDE_04) :
 * clic gauche, Assaut (X), Projection (W), garde d'esquive enfoncee puis relachee (C).
 */
public record CombatInputPacket(Intent intent) {
    public enum Intent { ATTACK, STYLE, TECHNIQUE, PROJECTION, GUARD, GUARD_RELEASE }

    public CombatInputPacket(FriendlyByteBuf buf) {
        this(buf.readEnum(Intent.class));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(intent);
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        if (context.getSender() != null) {
            var player = context.getSender();
            switch (intent) {
                case ATTACK -> CombatEngine.press(player);
                case STYLE -> CombatEngine.changeStyle(player);
                case TECHNIQUE -> CombatEngine.technique(player);
                case PROJECTION -> CombatEngine.projection(player);
                case GUARD -> CombatEngine.guard(player);
                case GUARD_RELEASE -> CombatEngine.releaseGuard(player);
            }
        }
        context.setPacketHandled(true);
    }
}
