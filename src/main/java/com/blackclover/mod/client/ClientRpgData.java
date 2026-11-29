package com.blackclover.mod.client;

import com.blackclover.mod.client.screen.RpgCreationScreen;
import com.blackclover.mod.client.screen.RpgScreen;
import com.blackclover.mod.network.SyncRpgPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class ClientRpgData {
    private static SyncRpgPacket state;
    private static boolean offered;

    private ClientRpgData() {}

    public static SyncRpgPacket state() { return state; }

    public static void apply(SyncRpgPacket snapshot) {
        state = snapshot;
        var client = Minecraft.getInstance();
        if (client.screen instanceof RpgCreationScreen creation) {
            if (snapshot.created()) client.setScreen(new RpgScreen());
            else creation.selectionRejected();
        }
    }

    public static void tick(Minecraft client) {
        boolean open = BCKeys.RPG.consumeClick();
        if (client.screen != null || !client.player.isAlive() || client.player.isSpectator()) return;
        if (state == null) {
            if (open) client.player.displayClientMessage(Component.translatable("rpg.blackclover.waiting"), true);
            return;
        }
        if (!state.created() && (!offered || open)) {
            offered = true;
            client.setScreen(new RpgCreationScreen());
        } else if (open) client.setScreen(new RpgScreen());
    }

    public static void reset() { state = null; offered = false; }
}
