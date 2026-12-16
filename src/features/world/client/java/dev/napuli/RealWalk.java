package dev.napuli;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;

/** Walks over real blocks like a player: steps, jumps, ladders, drops of at most three blocks. Heights are in sixteenths. */
final class RealWalk {
    interface Area { boolean has(int x, int y, int z); }
    private final ServerLevel level;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private final Map<Long, Long> from = new HashMap<>();

    RealWalk(ServerLevel level) { this.level = level; }

    private int top(int x, int y, int z) {
        var state = level.getBlockState(pos.set(x, y, z));
        if (state.getBlock() instanceof LadderBlock || state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) return -1;
        var shape = state.getCollisionShape(level, pos);
        return shape.isEmpty() ? -1 : (int) Math.round(shape.max(Direction.Axis.Y) * 16);
    }
    private boolean free(int x, int z, int low, int high) {
        for (int y = low >> 4; y * 16 < high; y++) {
            var state = level.getBlockState(pos.set(x, y, z));
            if (state.getBlock() instanceof LadderBlock || state.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) continue;
            var shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty() && y * 16 + shape.max(Direction.Axis.Y) * 16 > low && y * 16 + shape.min(Direction.Axis.Y) * 16 < high) return false;
        }
        return true;
    }
    private static long key(int x, int h, int z) { return (long) (x + 32768) << 40 | (long) (z + 32768) << 16 | h; }
    private static int x(long k) { return (int) (k >> 40) - 32768; }
    private static int z(long k) { return (int) (k >> 16 & 0xffffff) - 32768; }
    static BlockPos feet(long k) { return new BlockPos(x(k), (int) (k & 0xffff) + 2 >> 4, z(k)); }

    /** the cells of the way from the start to the first one that the goal accepts; empty when it cannot be reached */
    List<BlockPos> path(BlockPos start, Area allowed, Area goal, int limit) {
        from.clear();
        int h0 = (start.getY() - 1) * 16 + 16;
        for (int y = start.getY(); y >= start.getY() - 2; y--) { int t = top(start.getX(), y, start.getZ()); if (t >= 0) { h0 = y * 16 + t; break; } }
        var queue = new ArrayDeque<Long>();
        long first = key(start.getX(), h0, start.getZ());
        from.put(first, first);
        queue.add(first);
        while (!queue.isEmpty() && from.size() < limit) {
            long n = queue.poll();
            int x = x(n), z = z(n), h = (int) (n & 0xffff);
            var at = feet(n);
            if (goal.has(x, at.getY(), z)) return back(n);
            for (int d = 0; d < 5; d++) {
                int a = x + (d == 0 ? 1 : d == 1 ? -1 : 0), e = z + (d == 2 ? 1 : d == 3 ? -1 : 0);
                boolean ladder = level.getBlockState(pos.set(a, h >> 4, e)).getBlock() instanceof LadderBlock;
                if (d == 4) { if (ladder && free(a, e, h, h + 48)) add(queue, n, key(a, h + 16, e)); continue; }
                if (!allowed.has(a, at.getY(), e)) continue;
                if (ladder) add(queue, n, key(a, h, e));
                for (int y = (h >> 4) + 1; y >= (h >> 4) - 4; y--) {
                    int t = top(a, y, e);
                    if (t < 0) continue;
                    int to = y * 16 + t;
                    boolean stair = level.getBlockState(pos.set(a, y, e)).getBlock() instanceof StairBlock;
                    if (to - h <= 20 && free(a, e, to, Math.max(to, h) + 28) && (to <= h + 9 || free(x, z, h, (stair ? h + 8 : to) + 28))) add(queue, n, key(a, to, e));
                    if (to <= h) break;
                }
            }
        }
        return List.of();
    }
    private void add(ArrayDeque<Long> queue, long n, long k) { if (from.putIfAbsent(k, n) == null) queue.add(k); }
    private List<BlockPos> back(long n) {
        var way = new ArrayList<BlockPos>();
        for (long k = n; ; k = from.get(k)) { way.add(feet(k)); if (from.get(k) == k) break; }
        Collections.reverse(way);
        return way;
    }
}
