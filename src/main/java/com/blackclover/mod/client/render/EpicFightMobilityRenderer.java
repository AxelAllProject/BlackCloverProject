package com.blackclover.mod.client.render;

import com.blackclover.mod.BlackClover;
import com.blackclover.mod.anim.PhysicalAnimationLibrary;
import com.blackclover.mod.client.ClientManaData;
import com.blackclover.mod.client.CombatClient;
import com.blackclover.mod.client.DarkPoses;
import com.blackclover.mod.mobility.EpicFightMobilityAnimations;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import yesman.epicfight.api.client.event.EpicFightClientHooks;
import yesman.epicfight.api.client.forgeevent.RenderEpicFightPlayerEvent;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

@Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT)
public final class EpicFightMobilityRenderer {
    private EpicFightMobilityRenderer() {}

    @Mod.EventBusSubscriber(modid = BlackClover.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        @SubscribeEvent
        public static void keepVanillaCamera(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                EpicFightClientHooks.Camera.LOCK_ON_START.registerEvent(lock -> lock.cancel(), BlackClover.MODID);
                EpicFightClientHooks.Camera.ACTIVATE_TPS_CAMERA.registerEvent(camera -> camera.cancel(), BlackClover.MODID);
            });
        }
    }

    /** Ruee en cours a l'ecran, pour les rendus qui remplacent celui d'Epic Fight. */
    static boolean dashing(net.minecraft.world.entity.player.Player player) {
        var patch = EpicFightCapabilities.getEntityPatch(player, LivingEntityPatch.class);
        return patch != null && EpicFightMobilityAnimations.isPlaying(patch.getAnimator());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void selectRenderer(RenderEpicFightPlayerEvent event) {
        var patch = event.getPlayerPatch();
        var player = patch.getOriginal();
        boolean charging = player == Minecraft.getInstance().player && ClientManaData.charging();
        var animator = patch.getAnimator();
        event.setShouldRender(!charging && CombatClient.frame(player, 0) == null
                && !DarkPoses.engaged(player)
                && (EpicFightMobilityAnimations.isPlaying(animator)
                        || PhysicalAnimationLibrary.isPlaying(animator)));
    }
}
