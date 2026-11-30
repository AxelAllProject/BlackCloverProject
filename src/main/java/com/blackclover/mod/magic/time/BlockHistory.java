package com.blackclover.mod.magic.time;

import com.blackclover.mod.BlackClover;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Memoire des blocs detruits par des explosions (sorts, creepers, TNT...), pour que Chrono Anastasis
 * puisse « rembobiner » le terrain. Les blocs casses a la main ne sont pas enregistres (evite la duplication).
 */
@Mod.EventBusSubscriber(modid = BlackClover.MODID)
public final class BlockHistory {
    private record Entry(BlockPos pos, BlockState state, long time) {}

    private static final int MAX_ENTRIES = 50_000;
    private static final Map<ServerLevel, ArrayDeque<Entry>> HISTORY = new HashMap<>();

    private BlockHistory() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        for (BlockPos pos : event.getAffectedBlocks()) {
            recordDestroyed(level, pos, level.getBlockState(pos));
        }
    }

    public static void recordDestroyed(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir() || state.hasBlockEntity()) return;
        ArrayDeque<Entry> deque = HISTORY.computeIfAbsent(level, k -> new ArrayDeque<>());
        deque.addLast(new Entry(pos.immutable(), state, level.getGameTime()));
        while (deque.size() > MAX_ENTRIES) deque.removeFirst();
    }

    public static void unload(ServerLevel level) { HISTORY.remove(level); }

    /**
     * Restaure les blocs detruits depuis moins de `maxAgeTicks` dans un rayon. Renvoie les positions restaurees
     * (pour les particules).
     */
    public static List<BlockPos> rewind(ServerLevel level, Vec3 center, double radius, long maxAgeTicks) {
        List<BlockPos> restored = new ArrayList<>();
        ArrayDeque<Entry> deque = HISTORY.get(level);
        if (deque == null) return restored;
        long now = level.getGameTime();
        double r2 = radius * radius;
        // Du plus ancien au plus recent : l'etat d'origine d'une position est repose en premier
        Iterator<Entry> it = deque.iterator();
        while (it.hasNext()) {
            Entry e = it.next();
            if (now - e.time > maxAgeTicks) continue;
            if (e.pos.distToCenterSqr(center) > r2) continue;
            if (!level.isLoaded(e.pos)) continue;
            BlockState current = level.getBlockState(e.pos);
            if (current.isAir() || current.canBeReplaced() || !current.getFluidState().isEmpty()) {
                level.setBlock(e.pos, e.state, Block.UPDATE_ALL);
                restored.add(e.pos);
            }
            it.remove();
        }
        return restored;
    }
}
