package com.blackclover.mod.mobility;

import com.blackclover.mod.BlackClover;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import yesman.epicfight.api.forgeevent.ChangePlayerModeEvent;
import yesman.epicfight.world.capabilities.entitypatch.player.PlayerPatch;

@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class EpicFightControls {
    private EpicFightControls() {}

    @SubscribeEvent
    public static void keepBlackCloverCombat(ChangePlayerModeEvent event) {
        if (event.getPlayerMode() == PlayerPatch.PlayerMode.EPICFIGHT) event.setCanceled(true);
    }
}
