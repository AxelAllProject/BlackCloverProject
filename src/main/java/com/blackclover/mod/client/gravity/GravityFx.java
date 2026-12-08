package com.blackclover.mod.client.gravity;

import com.blackclover.mod.network.GravityFxPacket;
import com.blackclover.mod.network.GravityFxPacket.Pose;
import com.blackclover.mod.network.GravityFxPacket.Shape;

/** Reception client des formes de gravite : poses de Lucifero, puis geometrie et particules de chaque sort. */
public final class GravityFx {
    private GravityFx() {}

    public static void play(GravityFxPacket packet) {
        if (packet.shape() == Shape.POSE) {
            int index = Math.round(packet.size());
            if (index >= 0 && index < Pose.values().length) LuciferoPoses.play(packet.owner(), Pose.values()[index], packet.ticks());
            return;
        }
        if (packet.shape() == Shape.PIN) {
            PinnedPose.pin(packet.owner(), packet.ticks());
            return;
        }
        GravityShapes.add(packet);
    }
}
