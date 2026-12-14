package com.blackclover.mod.client.shadow;

import com.blackclover.mod.client.render.DarkShapes;
import com.blackclover.mod.client.render.DarkShapes.Pass;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Tache d'ombre posee sur le terrain : le dessus de chaque bloc est noirci, bord dechire et lisere froid. Le relief est
 * releve une fois, a l'apparition ; un bloc qui tombe ensuite laisse un trou d'ombre de quelques ticks, sans gravite.
 */
final class ShadowStain {
    /** Finesse des bords : decoupe de chaque bloc. */
    private static final int REACH_UP = 4, REACH_DOWN = 7;

    private record Cell(int x, int z, double y) {}

    private final List<Cell> cells = new ArrayList<>();
    private final Vec3 center;
    private final double radius;
    private final int seed, step;

    ShadowStain(Level level, Vec3 center, double radius, int seed) {
        this.center = center;
        this.radius = radius;
        this.seed = seed;
        this.step = radius > 24 ? 2 : 1;
        int bound = Mth.ceil(radius + 1);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int cx = Mth.floor(center.x), cz = Mth.floor(center.z), line = Mth.floor(center.y + .2);
        int up = radius > 24 ? 14 : REACH_UP, down = radius > 24 ? 18 : REACH_DOWN;
        for (int x = cx - bound; x <= cx + bound; x += step) {
            for (int z = cz - bound; z <= cz + bound; z += step) {
                double dx = x + step * .5 - center.x, dz = z + step * .5 - center.z;
                if (dx * dx + dz * dz > (radius + 1) * (radius + 1)) continue;
                for (int y = line + up; y >= line - down; y--) {
                    var state = level.getBlockState(cursor.set(x, y, z));
                    if (state.isAir()) continue;
                    var shape = state.getCollisionShape(level, cursor);
                    if (shape.isEmpty() || state.is(net.minecraft.tags.BlockTags.LEAVES)) continue;
                    // Sous un plafond, la premiere face trouvee en descendant est le dessus du toit : on garde la plus basse.
                    if (y > line + 1 && !level.getBlockState(cursor.set(x, y - 1, z)).isSolidRender(level, cursor)
                            && level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) continue;
                    cells.add(new Cell(x, z, y + shape.max(net.minecraft.core.Direction.Axis.Y)));
                    break;
                }
            }
        }
    }

    /** @param spread part du rayon couverte, de 0 a 1 */
    void draw(DarkShapes s, float time, float spread, float alpha, int rim) {
        if (alpha <= .01f || spread <= .01f) return;
        double reach = radius * spread;
        for (Cell cell : cells) {
            double dx = cell.x + step * .5 - center.x, dz = cell.z + step * .5 - center.z;
            if (dx * dx + dz * dz > (reach + 1.5) * (reach + 1.5)) continue;
            int cuts = step > 1 || Math.sqrt(dx * dx + dz * dz) < reach * .7 - 1 ? 1 : 2;
            double size = step / (double) cuts, y = cell.y + .02;
            for (int i = 0; i < cuts; i++) {
                for (int j = 0; j < cuts; j++) {
                    double x0 = cell.x + i * size, z0 = cell.z + j * size, x1 = x0 + size, z1 = z0 + size;
                    float a = cover(x0, z0, reach, time), b = cover(x1, z0, reach, time), c = cover(x1, z1, reach, time), d = cover(x0, z1, reach, time);
                    Vec3 pa = new Vec3(x0, y, z0), pb = new Vec3(x1, y, z0), pc = new Vec3(x1, y, z1), pd = new Vec3(x0, y, z1);
                    s.quad(Pass.VOID, pa, pb, pc, pd, DarkShapes.BLACK, a * alpha, b * alpha, c * alpha, d * alpha);
                    float ea = edge(a), eb = edge(b), ec = edge(c), ed = edge(d);
                    s.quad(Pass.GLOW, pa, pb, pc, pd, rim, ea * alpha * .5f, eb * alpha * .5f, ec * alpha * .5f, ed * alpha * .5f);
                }
            }
        }
    }

    private static float edge(float cover) { return cover <= .02f || cover >= .93f ? 0 : 1 - Math.abs(cover - .5f) * 2; }

    /** Opacite en un point : pleine dedans, dechiree au bord par des langues qui bougent lentement. */
    private float cover(double x, double z, double reach, float time) {
        double dx = x - center.x, dz = z - center.z, distance = Math.sqrt(dx * dx + dz * dz);
        double angle = Math.atan2(dz, dx);
        double tongue = Math.sin(angle * 5 + seed + time * .05) * .5 + Math.sin(angle * 11 - seed * .7 - time * .08) * .3
                + Math.sin(angle * 19 + time * .03) * .2;
        double limit = reach * (.9 + .1 * tongue);
        return (float) Mth.clamp((limit - distance) / Math.max(.5, reach * .07), 0, 1) * .94f;
    }
}
