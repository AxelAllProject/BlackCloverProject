package com.blackclover.mod.client.devilking;

import com.blackclover.mod.client.gravity.LuciferoPoses;
import com.blackclover.mod.magic.gravity.DevilKingTimeline;
import com.blackclover.mod.network.DevilKingPacket;
import com.blackclover.mod.network.GravityFxPacket.Pose;

/**
 * Etat client des Gravites du Roi demon en cours. Premiere version : la pose de Lucifero seulement ; la camera,
 * la lune de sang, la singularite et les pans de terrain viennent avec la cinematique (GUIDE_01).
 */
public final class DevilKingClient {
    private DevilKingClient() {}

    public static void receive(DevilKingPacket packet) {
        if (packet.cancel()) {
            LuciferoPoses.clear(packet.casterId());
            return;
        }
        LuciferoPoses.play(packet.casterId(), Pose.DEVIL_KING_GRAVITY, DevilKingTimeline.RELEASE);
    }
}
