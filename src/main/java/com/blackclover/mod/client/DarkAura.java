package com.blackclover.mod.client;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.magic.MagicAttributes;
import com.blackclover.mod.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Aura de tenebres de Yami, uniquement cote client : la touche {@link BCKeys#DARK_AURA} la masque ou
 * l'affiche pour le joueur local. Le serveur n'envoie aucune particule, donc les autres joueurs ne la
 * voient pas. L'aura apparait pendant une pose de sort, une charge et les vingt ticks qui suivent, sauf pendant
 * la cinematique de la Taillade dimensionnelle, qui dessine la sienne.
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class DarkAura {
    private static final int LINGER_TICKS = 20;
    private static boolean enabled = true;
    private static long lastActive = -1000;

    private DarkAura() {}

    public static boolean enabled() { return enabled; }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        while (BCKeys.DARK_AURA.consumeClick()) enabled = !enabled;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) return;
        long now = mc.level.getGameTime();
        boolean casting = DarkPoses.frame(player, 0f) != null
                || (ClientManaData.charging() && ClientManaData.attribute() == MagicAttributes.DARK);
        if (casting) lastActive = now;
        if (!enabled || now - lastActive > LINGER_TICKS || now % 2 != 0) return;
        // L'ultime a sa propre aura, dessinee autour de la lame : les volutes passives encombreraient ses plans.
        if (com.blackclover.mod.client.dimension.DimensionClient.mine() != null) return;
        for (int i = 0; i < 3; i++) {
            double angle = mc.level.random.nextDouble() * Math.PI * 2;
            double radius = .7 + mc.level.random.nextDouble() * .5;
            mc.level.addParticle(ModParticles.DARK_WISP.get(),
                    player.getX() + Math.cos(angle) * radius, player.getY() + .4 + mc.level.random.nextDouble() * 1.8,
                    player.getZ() + Math.sin(angle) * radius, 0, .04, 0);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) { lastActive = -1000; }
}
