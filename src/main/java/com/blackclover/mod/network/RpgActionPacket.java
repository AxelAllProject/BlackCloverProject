package com.blackclover.mod.network;

import com.blackclover.mod.combat.CombatStyle;
import com.blackclover.mod.data.ManaCapability;
import com.blackclover.mod.rpg.RpgIdentity;
import com.blackclover.mod.rpg.RpgKingdom;
import com.blackclover.mod.rpg.RpgRace;
import com.blackclover.mod.rpg.RpgProgression;
import com.blackclover.mod.rpg.RpgStat;
import com.blackclover.mod.rpg.RpgStats;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** A selection or one point to invest. The client never sends a balance or a stat value. */
public record RpgActionPacket(boolean create, String choice, String race, String kingdom, CombatStyle style) {
    public static RpgActionPacket invest(RpgStat stat) {
        return new RpgActionPacket(false, stat.id(), "", "", CombatStyle.FISTS);
    }

    public RpgActionPacket(FriendlyByteBuf buf) {
        this(buf.readBoolean(), buf.readUtf(128), buf.readUtf(32), buf.readUtf(32), buf.readEnum(CombatStyle.class));
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(create);
        buf.writeUtf(choice, 128);
        buf.writeUtf(race, 32);
        buf.writeUtf(kingdom, 32);
        buf.writeEnum(style);
    }

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var ctx = supplier.get();
        var player = ctx.getSender();
        if (player != null && player.isAlive() && !player.isSpectator()) ManaCapability.get(player).ifPresent(data -> {
            if (create) {
                RpgIdentity.create(player, data, ResourceLocation.tryParse(choice), RpgRace.fromId(race), RpgKingdom.fromId(kingdom), style);
            } else if (data.rpg().created() && data.rpg().invest(RpgStat.byId(choice))) {
                RpgStats.applyAttributes(player);
                BCNetwork.syncMana(player, data);
            }
            RpgProgression.refresh(player, data);
            // Reply on rejection too so the screen can present authoritative choices.
            BCNetwork.syncRpg(player, data);
        });
        ctx.setPacketHandled(true);
    }
}
