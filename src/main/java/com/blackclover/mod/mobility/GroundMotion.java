package com.blackclover.mod.mobility;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class GroundMotion {
    private static final double[] TRAVEL = {.075, .205, .355, .510, .660, .775, .865, .930, .975, 1};
    public static final int TRAVEL_TICKS = TRAVEL.length;

    private GroundMotion() {}

    public static double distanceAt(double distance, int phase) { return distance * TRAVEL[phase]; }

    public static double distanceAt(double distance, int step, int duration) {
        double phase = (step + 1) * (double) TRAVEL_TICKS / duration - 1;
        int lower = (int) phase;
        int upper = Math.min(lower + 1, TRAVEL_TICKS - 1);
        return distance * (TRAVEL[lower] + (TRAVEL[upper] - TRAVEL[lower]) * (phase - lower));
    }

    /** Clip the complete vector and keep its direction at a corner. */
    public static Vec3 clipStep(Entity entity, Vec3 step, boolean requireFooting) {
        var level = entity.level();
        var box = entity.getBoundingBox();
        var swept = box.expandTowards(step);
        if (!level.getWorldBorder().isWithinBounds(swept)
                || !level.hasChunksAt(BlockPos.containing(swept.minX, swept.minY, swept.minZ),
                BlockPos.containing(swept.maxX, swept.maxY, swept.maxZ))) return Vec3.ZERO;
        var clipped = Entity.collideBoundingBox(entity, step, box, level, level.getEntityCollisions(entity, swept));
        double fraction = 1;
        if (Math.abs(step.x) > 1e-6) fraction = Math.min(fraction, clipped.x / step.x);
        if (Math.abs(step.y) > 1e-6) fraction = Math.min(fraction, clipped.y / step.y);
        if (Math.abs(step.z) > 1e-6) fraction = Math.min(fraction, clipped.z / step.z);
        Vec3 allowed = step.scale(Math.max(0, fraction));
        if (requireFooting && !level.getBlockCollisions(entity, box.move(allowed).move(0, -.35, 0)).iterator().hasNext()) {
            return Vec3.ZERO;
        }
        return allowed;
    }
}
