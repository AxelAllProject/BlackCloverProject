package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.CastSpellPacket;
import com.blackclover.mod.network.CycleSpellPacket;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

public final class ClientEvents {
    private ClientEvents() {}

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(BCKeys.CAST);
            event.register(BCKeys.COMBAT_STYLE);
            event.register(BCKeys.RPG);
            event.register(BCKeys.NEXT);
            event.register(BCKeys.PREVIOUS);
        }

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("mana_hud", new ManaHud());
        }
    }

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
    public static final class ForgeBus {
        private static boolean castWasDown = false;

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            ClientManaData.tick();
            ClientRpgData.tick(mc);

            while (BCKeys.NEXT.consumeClick()) BCNetwork.sendToServer(new CycleSpellPacket(1));
            while (BCKeys.PREVIOUS.consumeClick()) BCNetwork.sendToServer(new CycleSpellPacket(-1));

            boolean down = BCKeys.CAST.isDown() && mc.screen == null;
            if (down != castWasDown) {
                BCNetwork.sendToServer(new CastSpellPacket(down));
                castWasDown = down;
            }
            while (BCKeys.CAST.consumeClick()) { /* l'etat isDown suffit */ }
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientManaData.reset();
            ClientRpgData.reset();
            castWasDown = false;
        }
    }
}
