package com.blackclover.mod.mobility;

import net.minecraft.world.phys.Vec3;

public enum DashDirection {
    FORWARD("forward", 1),
    BACKWARD("backward", .83),
    LEFT("left", .92),
    RIGHT("right", .92);

    final String clip;
    final double distanceFactor;

    DashDirection(String clip, double distanceFactor) {
        this.clip = clip;
        this.distanceFactor = distanceFactor;
    }

    static DashDirection fromInput(int forward, int left) {
        if (left != 0) return left > 0 ? LEFT : RIGHT;
        return forward < 0 ? BACKWARD : FORWARD;
    }

    static Vec3 heading(float yaw, int forward, int left) {
        if (forward == 0 && left == 0) forward = 1;
        Vec3 facing = Vec3.directionFromRotation(0, yaw);
        Vec3 sideways = new Vec3(facing.z, 0, -facing.x);
        return facing.scale(forward).add(sideways.scale(left)).normalize();
    }
}
