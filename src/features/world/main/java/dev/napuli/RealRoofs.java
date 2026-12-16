package dev.napuli;

import dev.napuli.RealNaplesGenerator.Canvas;

/** Tiled roofs that really slope: the blocks give the volume, RealGroundModel bends their upper face to the pitch. */
final class RealRoofs {
    private RealRoofs() {}

    static boolean pitched(RealMap map, RealMap.Building b, int x, int z) {
        if (b.kind() == 1) return true;
        if (map.roof(x, z) > 0) return RealFacades.top(map, b, x, z) - RealNaplesGenerator.SEA - b.base() <= 11;
        return b.height() < 12 && b.levels() <= 2 || b.height() < 22 && b.use() == RealMap.HOME && map.buildingId(x, z) % 9 == 0;
    }

    /** height of the tiles above the roof level at a cell centre, in metres; -1 where there is no such roof */
    static float rise(RealMap map, RealMap.Building b, int id, int x, int z) {
        if (map.buildingId(x, z) != id) return -1;
        int inner = map.inner(x, z);
        if (map.roof(x, z) > 0) return RealFacades.top(map, b, x, z) - RealNaplesGenerator.SEA - b.base();      // measured: the laser gives the slope
        return Math.min(b.kind() == 1 ? 7 : 4, (inner - 1) * .42f);
    }

    /** world height of the tiles at a corner of a cell: the mean of the cells that meet there, unless a wall stands between them */
    static float corner(RealMap map, RealMap.Building b, int id, int x, int z, int cx, int cz) {
        float own = rise(map, b, id, x, z), sum = 0;
        int n = 0;
        for (int a = -1; a <= 0; a++) for (int e = -1; e <= 0; e++) {
            float h = rise(map, b, id, x + cx + a, z + cz + e);
            if (h >= 0 && Math.abs(h - own) <= 1.7f) { sum += h; n++; }
        }
        return (map.roof(x, z) > 0 ? RealNaplesGenerator.SEA + b.base() : RealFacades.top(map, b, x, z)) + 1 + (n == 0 ? own : sum / n);
    }

    /** the four corners of the topmost tile block of a column, from the block's foot; null for the blocks below it */
    static float[] bend(RealMap map, int id, int x, int y, int z) {
        var b = map.byId(id);
        if (!pitched(map, b, x, z)) return null;
        float[] h = new float[4];
        for (int i = 0; i < 4; i++) h[i] = corner(map, b, id, x, z, i & 1, i >> 1) - y;
        return h;
    }

    static void column(Canvas c, RealMap map, RealMap.Building b, int x, int z, int top) {
        int extra = map.roof(x, z) > 0 ? 0 : (int) Math.floor(rise(map, b, map.buildingId(x, z), x, z));
        c.fill(x, top, top + extra, z, RealGround.TILES);
    }
}
