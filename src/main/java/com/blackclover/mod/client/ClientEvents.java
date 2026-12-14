package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.network.BCNetwork;
import com.blackclover.mod.network.CastSpellPacket;
import com.blackclover.mod.network.CycleSpellPacket;
import com.blackclover.mod.network.DashPacket;
import com.blackclover.mod.network.FormKeyPacket;
import com.blackclover.mod.network.ManaZonePacket;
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
            event.register(BCKeys.DASH);
            event.register(BCKeys.TECHNIQUE);
            event.register(BCKeys.GUARD);
            event.register(BCKeys.PROJECTION);
            event.register(BCKeys.DARK_AURA);
            event.register(BCKeys.MANA_ZONE);
            event.register(BCKeys.FORM);
            event.register(BCKeys.NEXT);
            event.register(BCKeys.PREVIOUS);
        }

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("mana_hud", new ManaHud());
            event.registerAboveAll("posture_hud", new ClientPosture());
            // Sous le HUD : c'est un effet de camera, il ne doit pas masquer les jauges.
            event.registerBelowAll("dash_blur", (gui, graphics, partialTick, width, height) ->
                    DashFx.renderBlur(graphics, partialTick, width, height));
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
            while (BCKeys.DASH.consumeClick()) {
                if (mc.screen == null && !down) {
                    int forward = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
                    int left = (mc.options.keyLeft.isDown() ? 1 : 0) - (mc.options.keyRight.isDown() ? 1 : 0);
                    BCNetwork.sendToServer(new DashPacket(forward, left));
                }
            }
            while (BCKeys.MANA_ZONE.consumeClick()) {
                if (mc.screen == null) BCNetwork.sendToServer(new ManaZonePacket());
            }
            while (BCKeys.FORM.consumeClick()) {
                if (mc.screen == null) BCNetwork.sendToServer(new FormKeyPacket(mc.options.keyShift.isDown()));
            }
            while (BCKeys.CAST.consumeClick()) { /* l'etat isDown suffit */ }
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientManaData.reset();
            ClientRpgData.reset();
            ClientTempo.reset();
            ManaFx.reset();
            castWasDown = false;
        }
    }
}
