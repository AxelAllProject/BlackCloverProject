package com.blackclover.mod.test;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.world.phys.Vec3;

/**
 * Le meme GameTest, {@code up} blocs au-dessus de sa structure. Les lots tournent cote a cote, a une dizaine de blocs :
 * un sort qui perce ou creuse plus loin que la plateforme changeait le resultat des voisins. Chacun a donc son etage.
 */
final class HighGround extends GameTestHelper {
    private final int up;

    private HighGround(GameTestInfo info, int up) {
        super(info);
        this.up = up;
    }

    static GameTestHelper at(GameTestHelper h, int up) {
        try {
            for (var field : GameTestHelper.class.getDeclaredFields()) {
                if (field.getType() != GameTestInfo.class) continue;
                field.setAccessible(true);
                return new HighGround((GameTestInfo) field.get(h), up);
            }
            throw new IllegalStateException("GameTestHelper has no test info");
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException(failure);
        }
    }

    @Override public BlockPos absolutePos(BlockPos pos) { return super.absolutePos(pos.above(up)); }
    @Override public BlockPos relativePos(BlockPos pos) { return super.relativePos(pos).below(up); }
    @Override public Vec3 absoluteVec(Vec3 vec) { return super.absoluteVec(vec.add(0, up, 0)); }
    @Override public Vec3 relativeVec(Vec3 vec) { return super.relativeVec(vec).subtract(0, up, 0); }
}
