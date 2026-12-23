package dev.napuli;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LadderBlock;

/** Walks the Quartieri Spagnoli like a player (steps, jumps, ladders): which shops and which top floors can be reached from the street? */
final class RealWalkTest {
    private static final int X0 = -330, X1 = -10, Z0 = -600, Z1 = -330;
    // A street can bend outside the survey rectangle before reaching a courtyard.
    private static final int DETOUR = 60;
    private final ServerLevel level;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private RealWalkTest(ServerLevel level) { this.level = level; }

    /** sixteenths of a block; -1 where nothing can be stood on */
    private int top(int x, int y, int z) {
        var state = level.getBlockState(pos.set(x, y, z));
        if (state.getBlock() instanceof LadderBlock) return -1;
        var shape = state.getCollisionShape(level, pos);
        return shape.isEmpty() ? -1 : (int) Math.round(shape.max(net.minecraft.core.Direction.Axis.Y) * 16);
    }
    private boolean free(int x, int z, int from, int to) {
        for (int y = from >> 4; y * 16 < to; y++) {
            var state = level.getBlockState(pos.set(x, y, z));
            if (state.getBlock() instanceof LadderBlock) continue;
            var shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty() && y * 16 + shape.max(net.minecraft.core.Direction.Axis.Y) * 16 > from && y * 16 + shape.min(net.minecraft.core.Direction.Axis.Y) * 16 < to) return false;
        }
        return true;
    }
    private static long key(int x, int h, int z) { return (long) (x - X0 + DETOUR) << 40 | (long) (z - Z0 + DETOUR) << 20 | h; }

    static void run(ServerLevel level) {
        var map = RealMap.get();
        var walk = new RealWalkTest(level);
        Set<Long> seen = new HashSet<>();
        Set<Integer> roomsUp = new HashSet<>(), entered = new HashSet<>();
        var highest = new java.util.HashMap<Integer, Integer>();
        Set<Long> floor = new HashSet<>();
        var queue = new ArrayDeque<int[]>();
        var start = RealNaples.arrival(new RealNaples.Stop(-70, -560, 0));
        int h0 = start.getY() * 16;
        queue.add(new int[] {start.getX(), h0, start.getZ()});
        while (!queue.isEmpty()) {
            var n = queue.poll();
            int x = n[0], h = n[1], z = n[2], id = map.buildingId(x, z);
            if (id != 0) {
                entered.add(id);
                var b = map.byId(id);
                int gf = RealNaplesGenerator.groundFloor(b), up = h / 16 - 1 - RealNaplesGenerator.SEA - b.base(), last = 0;
                for (int f = gf; f < b.height() - 3; f += 4) last = f;
                highest.merge(id, up, Math::max);
                if (up >= last) roomsUp.add(id);
                floor.add((long) x << 32 | z & 0xffffffffL);
            }
            int[][] next = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {0, 0}};
            for (var d : next) {
                int a = x + d[0], e = z + d[1];
                if (a < X0 - DETOUR || e < Z0 - DETOUR || a >= X1 + DETOUR || e >= Z1 + DETOUR) continue;
                boolean ladder = level.getBlockState(walk.pos.set(a, h >> 4, e)).getBlock() instanceof LadderBlock;
                if (d[0] == 0 && d[1] == 0 && ladder && walk.free(a, e, h, h + 48) && seen.add(key(a, h + 16, e))) queue.add(new int[] {a, h + 16, e});
                if (ladder && d[0] + d[1] != 0 && seen.add(key(a, h, e))) queue.add(new int[] {a, h, e});
                if (d[0] == 0 && d[1] == 0) continue;
                for (int y = (h >> 4) + 1; y >= (h >> 4) - 4; y--) {
                    int t = walk.top(a, y, e);
                    if (t < 0) continue;
                    int to = y * 16 + t;
                    if (to - h <= 20 && walk.free(a, e, to, Math.max(to, h) + 28) && (to <= h + 9 || walk.free(x, z, h, (level.getBlockState(walk.pos.set(a, y, e)).getBlock() instanceof net.minecraft.world.level.block.StairBlock ? h + 8 : to) + 28)) && seen.add(key(a, to, e))) queue.add(new int[] {a, to, e});
                    if (to <= h) break;
                }
            }
        }
        int houses = 0, in = 0, up = 0, shops = 0, open = 0, expanded = 0;
        for (int id = 1; id <= map.buildingCount(); id++) {
            var b = map.byId(id);
            if (b.kind() != 0 || b.way() != RealMap.STAIR && !b.ladder() || b.stairX() < X0 + 25 || b.stairX() > X1 - 25 || b.stairZ() < Z0 + 25 || b.stairZ() > Z1 - 25) continue;
            houses++;
            if (entered.contains(id)) in++;
            if (roomsUp.contains(id)) up++;
            else Napuli.LOGGER.info("[REALTEST] not climbed: building at {} {} reached {} way {} base {} height {}", b.stairX(), b.stairZ(), highest.get(id), b.way(), b.base(), b.height());
        }
        for (int cx = X0 >> 4; cx < X1 >> 4; cx++) for (int cz = Z0 >> 4; cz < Z1 >> 4; cz++) for (var shop : map.shops(cx, cz)) {
            if (shop.x() < X0 + 12 || shop.x() > X1 - 12 || shop.z() < Z0 + 12 || shop.z() > Z1 - 12) continue;
            shops++;
            var d = RealNaplesGenerator.dir(shop.facing());
            int fx=shop.x()-d.getStepX(), fz=shop.z()-d.getStepZ();
            int id=map.buildingId(fx,fz);
            if (RealShops.depth(map,shop,id,map.byId(id),fx,fz,d.getStepX(),d.getStepZ(),RealNaplesGenerator.SEA+map.ground(shop.x(),shop.z()))>5) expanded++;
            boolean ok = false;
            for (int e = 2; e <= 7; e++) ok |= floor.contains((long) (shop.x() - d.getStepX() * e) << 32 | (shop.z() - d.getStepZ() * e) & 0xffffffffL);
            if (ok) open++; else Napuli.LOGGER.info("[REALTEST] closed shop {} {}", shop, map.ground(shop.x(), shop.z()));
        }
        Napuli.LOGGER.info("[REALTEST] WALK houses {} entered {} top floor {} shops {} open {} enlarged {}", houses, in, up, shops, open, expanded);
        if (houses < 207 || up < houses || in < houses || shops < 44 || open < shops) throw new IllegalStateException("Too many closed doors in the Quartieri Spagnoli");
    }
}
