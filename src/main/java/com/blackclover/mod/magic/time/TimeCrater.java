package com.blackclover.mod.magic.time;

import com.blackclover.mod.config.BCConfig;
import com.blackclover.mod.config.BCGameRules;
import com.blackclover.mod.entity.JuliusBossEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;

/** A bounded, drop-free crater. Store only block states that can be restored by Anastasis. */
final class TimeCrater {
    private TimeCrater() {}

    static boolean allowed(ServerLevel level, LivingEntity caster, BCConfig.Impact config) {
        return BCGameRules.destructionAllowed(level) && config.destroysBlocks().get()
                && config.craterRadius().get() > 0 && config.craterDepth().get() > 0
                && (!(caster instanceof JuliusBossEntity) || BCConfig.BOSS_DESTRUCTION.get());
    }

    static int destroy(ServerLevel level, LivingEntity caster, BCConfig.Impact config, BlockPos center, int budget) {
        if (budget < volume(1, 1)) return 0;
        int requestedRadius = config.craterRadius().get();
        int requestedDepth = config.craterDepth().get();
        int radius = requestedRadius;
        int depth = requestedDepth;
        // Resize the whole crater when needed, so the blast stays centered and ends this tick.
        while (volume(radius, depth) > budget) {
            if (radius > 1 && (depth == 1 || radius * requestedDepth >= depth * requestedRadius)) radius--;
            else depth--;
        }
        double resistance = config.blockResistance().get();
        for (int layer = -1; layer < depth; layer++) {
            double down = Math.max(layer, 0) / (double) depth;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    double distance = (x * x + z * z) / (double) (radius * radius) + down * down;
                    if (distance > 1) continue;
                    BlockPos pos = center.offset(x, -layer, z);
                    if (!canRemove(level, caster, pos, resistance * (1 - 0.70 * distance))) continue;
                    BlockState before = level.getBlockState(pos);
                    if (level.removeBlock(pos, false)) BlockHistory.recordDestroyed(level, pos, before);
                }
            }
        }
        return volume(radius, depth);
    }

    private static int volume(int radius, int depth) {
        int width = 2 * radius + 1;
        return width * width * (depth + 1);
    }

    private static boolean canRemove(ServerLevel level, LivingEntity caster, BlockPos pos, double resistance) {
        if (level.isOutsideBuildHeight(pos) || !level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || state.getDestroySpeed(level, pos) < 0 || !state.canEntityDestroy(level, pos, caster)
                || state.getBlock().getExplosionResistance() > resistance) return false;
        if (caster instanceof Player player) {
            return level.mayInteract(player, pos) && player.mayBuild()
                    && !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player));
        }
        return ForgeEventFactory.onEntityDestroyBlock(caster, pos, state);
    }
}
