package dev.napuli;

import dev.napuli.RealFacades.Front;
import dev.napuli.RealFacades.Look;
import dev.napuli.RealPen.T;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws the outer walls of the 1:1 map on their real line: plaster with holes cut for the openings, recessed windows, stone
 * surrounds, pediments, balconies, shutters, shop fronts, carriage doors, cornices. Each block draws the metre of wall that
 * belongs to it, and the ornaments whose anchor falls inside that metre.
 */
final class RealFacadeModel extends WrapperBlockStateModel {
    RealFacadeModel(BlockStateModel wrapped) { super(wrapped); }
    @Override public int materialFlags() { return super.materialFlags() | 1; }
    @Override public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) { return materialFlags(); }
    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) { return null; }

    @Override
    public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        // A wall or window placed by hand away from a mapped façade is a regular block.
        if (!emitFacade(out, level, pos, state)) super.emitQuads(out, level, pos, state, random, cull);
    }

    static boolean emitFacade(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state) {
        var map = RealMap.get();
        int x = pos.getX(), y = pos.getY(), z = pos.getZ(), id = map.buildingId(x, z);
        var lines = map.lines(x, z);
        if (id == 0 || lines == null) return false;
        var b = map.byId(id);
        int first = lines.first(RealMap.at(x, z)), top = RealFacades.top(map, b, x, z);
        if (state != RealFacadeBlock.WAY && (map.wall(x, z) == 0 || y > top + 1 || y <= RealFacades.low(map, b, id, x, z))) return false;
        var pen = new RealPen(out, level, pos);
        for (int p = first; p != 0; p = lines.next(p)) new Wall(pen, map, lines.front(p), lines.unit(p), b, x, z, top).draw(y);
        inside(pen, map, b, id, x, y, z, state, lines, first, top);
        return true;
    }

    // ------------------------------------------------------------------ the side seen from the rooms, and roofs over the wall
    private static final int[] ROOMS = {0xfff2e9d8, 0xfff3f0e8, 0xffe9dfc4, 0xffe3e9e4, 0xfff0ddd0, 0xffdfe6ec};

    private static boolean open(BlockState state) { return state.is(RealFacadeBlock.BLOCK) && state.getValue(RealFacadeBlock.KIND) != RealFacadeBlock.Kind.MURO; }

    private static void inside(RealPen pen, RealMap map, RealMap.Building b, int id, int x, int y, int z, BlockState state, RealFacades.Lines lines, int first, int top) {
        int base = RealFacades.SEA + b.base();
        if (y == top) roof(pen, map, b, id, x, y, z, lines, first);
        if (open(state) || y > top) return;
        int tint = b.kind() == 1 ? 0xfff0ebe0 : b.use() == RealMap.HOSPITAL || b.use() == RealMap.SCHOOL ? 0xffe4ece6 : ROOMS[id % ROOMS.length];
        var at = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 4; k++) {
            var d = RealNaplesGenerator.dir(k);
            int nx = x + d.getStepX(), nz = z + d.getStepZ(), other = map.buildingId(nx, nz);
            var near = pen.level.getBlockState(at.set(nx, y, nz));
            if (other == id) {
                if (near.isSolidRender() || near.is(RealFacadeBlock.BLOCK) && !open(near)) continue;
                boolean jamb = near.is(RealFacadeBlock.BLOCK) || RealShutterModel.row(near.getBlock()) >= 0;
                pen.side(T.INTERNO, tint, x, y, z, d, jamb && first != 0 ? lines.front(first) : null, first != 0);
            } else if (first == 0 && !near.isSolidRender() && !near.is(RealFacadeBlock.BLOCK) && !drawn(map, id, x, z, d)) {
                pen.side(T.INTONACO, RealColours.plaster(b, id), x, y, z, d, null, false);        // no real line runs here: a plain wall on the cell itself
            }
        }
        if (y > base) {
            if (open(pen.level.getBlockState(at.set(x, y + 1, z)))) pen.flat(T.MARMO, 0xffe8e2d6, x, y + 1, z, true, first == 0 ? null : lines.front(first));
            if (open(pen.level.getBlockState(at.set(x, y - 1, z)))) pen.flat(T.INTERNO, tint, x, y, z, false, first == 0 ? null : lines.front(first));
        }
    }

    /** does some line of this building close the wall on that side? */
    private static boolean drawn(RealMap map, int id, int x, int z, Direction d) {
        for (int a = -2; a <= 2; a++) for (int c = -2; c <= 2; c++) {
            var lines = map.lines(x + a, z + c);
            if (lines == null) continue;
            for (int p = lines.first(RealMap.at(x + a, z + c)); p != 0; p = lines.next(p)) {
                var f = lines.front(p);
                if (f.id != id || f.nx * d.getStepX() + f.nz * d.getStepZ() < .2f) continue;
                float e = (x + .5f - f.x) * f.nx + (z + .5f - f.z) * f.nz, s = (x + .5f - f.x) * f.dx + (z + .5f - f.z) * f.dz;
                if (e > -1.7f && e < .8f && s > -.8f && s < f.length + .8f) return true;
            }
        }
        return false;
    }

    private static void roof(RealPen pen, RealMap map, RealMap.Building b, int id, int x, int y, int z, RealFacades.Lines lines, int first) {
        boolean tiles = RealRoofs.pitched(map, b, x, z);
        Front one = null, two = null;
        for (int p = first; p != 0; p = lines.next(p)) { var f = lines.front(p); if (one == null) one = f; else if (f != one && two == null) two = f; }
        boolean hollow = one != null && two != null && ((one.corners | two.corners) & 3) == 0;
        float[] h = {1, 1, 1, 1};
        if (tiles) for (int i = 0; i < 4; i++) h[i] = RealRoofs.corner(map, b, id, x, z, i & 1, i >> 1) - y;
        if (!tiles) pen.probe = y + 2.3f;       // the parapet stands on this cell and is solid: the light is above it
        pen.roof(tiles ? T.COPPI : id % 4 == 0 ? T.COTTO : T.LASTRICO, 0xffffffff, x, y, z, h, hollow ? null : one, hollow ? null : two, tiles ? .3f : -.02f);
        pen.probe = Float.NaN;
    }

    // ------------------------------------------------------------------ one metre of wall
    private static final class Wall {
        final RealPen pen; final RealMap map; final Front f; final int k; final RealMap.Building b; final Look look; final int top, base, level0, low, seed;
        final float s0, s1, mid;
        final int plaster, stone;
        final T upper, lower;
        final int lowerTint, upperTint;

        Wall(RealPen pen, RealMap map, Front f, int k, RealMap.Building b, int x, int z, int top) {
            this.pen = pen; this.map = map; this.f = f; this.k = k; this.b = b; this.top = top;
            pen.on(f);
            look = RealFacades.look(b, f.id, f.x, f.z); seed = RealNaplesGenerator.hash(f.id, 4, 9);
            base = RealFacades.SEA + b.base(); level0 = RealFacades.level(b, 0); low = RealFacades.low(map, b, f.id, x, z);
            s0 = k * f.step; s1 = (k + 1) * f.step; mid = (s0 + s1) / 2;
            plaster = RealColours.plaster(b, f.id); stone = RealColours.stone(look, seed);
            boolean bare = b.colour() == 6 || b.colour() == 8 || b.colour() == 9;
            upper = b.style().equals("reale") ? T.MATTONI : b.colour() == 6 && look != Look.NOBILE ? T.TUFO : b.colour() == 9 ? T.MATTONI : b.colour() == 8 ? T.PIPERNO_BUGNATO : look == Look.CAPANNONE ? seed % 2 == 0 ? T.LAMIERA : T.CEMENTO
                    : look == Look.POPOLARE && seed % 3 == 0 ? T.INTONACO_VECCHIO : T.INTONACO;
            upperTint = upper == T.TUFO || upper == T.MATTONI || upper == T.PIPERNO_BUGNATO ? 0xffffffff : plaster;
            lower = bare && upper != T.INTONACO ? upper : look == Look.REALE ? T.PIPERNO_BUGNATO : look == Look.NOBILE ? seed % 5 < 3 ? T.BUGNATO : T.PIPERNO_BUGNATO : look == Look.LIBERTY ? T.BUGNATO
                    : look == Look.MODERNO && seed % 3 == 0 ? T.MARMO : upper;
            lowerTint = lower == upper ? upperTint : lower == T.PIPERNO_BUGNATO ? 0xffffffff : lower == T.MARMO ? 0xffd8cdb8 : look == Look.LIBERTY ? RealColours.mix(plaster, 0xffffffff, .35f) : 0xffe6d8b8;
        }

        boolean mine(float s) { return s >= s0 && (s < s1 || k == f.units - 1 && s <= s1 + .01f); }
        /** the block that carries something standing on the street */
        int foot(float s) { return Math.max(RealFacades.street(map, f, s) + 1, low + 1); }
        /** world height of the street beside the wall at this point of it, some way out from the line */
        private float pave(float s, int out) {
            for (float d = .05f; d < 1.6f; d += .15f) { double h = RealSlope.height(f.x(s, d), f.z(s, d)); if (!Double.isNaN(h) && Math.abs(h - out - 1) < 1.3) return (float) h; }
            return out + 1;
        }
        private float out(float s, float near) { double h = RealSlope.height(f.x(s, .9f), f.z(s, .9f)); return Double.isNaN(h) || Math.abs(h - near) > .8 ? near : (float) h; }
        /** the stone that fills an entrance, from the hall to the street and down into it: nothing is seen under an open door */
        private void threshold(float c, float h, int y) {
            pen.box(T.PIETRA, 0xffa4a09a, c - h, c + h, y - 1, y - .01f, -1.25f, .03f, RealPen.FRONT | RealPen.UP | RealPen.BACK | RealPen.LEFT | RealPen.RIGHT);
        }
        float a() { return k == 0 && f.startCorner() ? 1 : 0; }
        float z() { return k == f.units - 1 && f.endCorner() ? 1 : 0; }
        /** a moulding along this metre; it turns the corner at the ends of the wall */
        void band(T t, int tint, float y0, float y1, float d0, float d1, int faces) {
            pen.box(t, tint, s0 - a() * d1, s1 + z() * d1, y0, y1, d0, d1, faces | (k == 0 ? RealPen.LEFT : 0) | (k == f.units - 1 ? RealPen.RIGHT : 0));
        }

        void draw(int y) {
            int covered = RealFacades.covered(map, f, mid), out = RealFacades.street(map, f, mid);
            if (y >= out && y <= top && y > covered) wall(y, out);
            if (y == foot(mid) && covered < y) ground(out);
            if (y == top && covered < top) crown();
            if (covered >= top) return;
            if (look == Look.REALE ? (y == level0 + 3 || y == level0 + 14) && covered < y : y == level0 - 1 && covered < y && b.height() >= 9) string(y + 1);
            if (f.length > 3.5f && (look == Look.NOBILE || look == Look.REALE || look == Look.CHIESA) && y > covered && y > out && y <= top) pilasters(y, out);
            else if (look == Look.POPOLARE && k == 0 && f.startCorner() && f.length > 5 && y > out && y < top && y > covered)
                pen.box(T.INTERNO, seed % 2 == 0 ? 0xff9a6a4a : 0xffb8bcbc, .28f, .38f, y, y + 1, .02f, .12f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT);
            // what opens in the bays of this metre
            for (int bay = Math.max(0, (int) (s0 / f.bay) - 1); bay < f.bays && bay * f.bay <= s1; bay++) {
                float c = f.centre(bay);
                if (!mine(c)) continue;
                int storey = Math.floorDiv(y - level0, 4);
                if (storey >= 0 && y == RealFacades.level(b, storey)) { int type = RealFacades.window(map, f, b, look, bay, storey, top); if (type != RealFacades.NONE) window(c, bay, storey, y, type); }
                if (y == foot(c)) { int type = RealFacades.ground(map, f, b, look, bay, top); if (type != RealFacades.NONE) filler(c, bay, RealFacades.street(map, f, c) + 1, type); }
            }
            for (int i = 0; i < f.kind.length; i++) if (mine(f.at[i]) && y == foot(f.at[i])) {
                int floor = RealFacades.street(map, f, f.at[i]) + 1;
                if (f.kind[i] == RealFacades.DOOR) door(f.at[i], floor); else if (f.kind[i] < RealFacades.SHOP) androne(f.at[i], f.half[i], floor, f.kind[i] == RealFacades.ANDRONE); else shop(f.at[i], f.half[i], floor, f.kind[i] - RealFacades.SHOP);
            }
        }

        // -------------------------------------------------- plaster with its holes
        private final float[] rect = new float[64], next = new float[64];
        private int rects;
        private void cut(float a0, float a1, float b0, float b1) {
            int n = 0;
            for (int i = 0; i < rects; i += 4) {
                float p = rect[i], q = rect[i + 1], u = rect[i + 2], v = rect[i + 3];
                if (a0 >= q || a1 <= p || b0 >= v || b1 <= u) { n = put(n, p, q, u, v); continue; }
                if (b0 > u) n = put(n, p, q, u, b0);
                if (b1 < v) n = put(n, p, q, b1, v);
                float lo = Math.max(u, b0), hi = Math.min(v, b1);
                if (a0 > p) n = put(n, p, a0, lo, hi);
                if (a1 < q) n = put(n, a1, q, lo, hi);
            }
            System.arraycopy(next, 0, rect, 0, rects = n);
        }
        private int put(int n, float a, float b, float c, float d) { if (n < 60 && b - a > .002f && d - c > .002f) { next[n] = a; next[n + 1] = b; next[n + 2] = c; next[n + 3] = d; return n + 4; } return n; }

        private void wall(int y, int out) {
            rect[0] = s0; rect[1] = s1; rect[2] = y; rect[3] = y + 1; rects = 4;
            boolean holes = false;
            int from = Math.max(0, (int) ((s0 - 1.3f) / f.bay)), to = Math.min(f.bays - 1, (int) ((s1 + 1.3f) / f.bay));
            int storey = Math.floorDiv(y - level0, 4);
            for (int bay = from; bay <= to; bay++) {
                float c = f.centre(bay);
                for (int q = Math.max(0, storey - 1); q <= storey; q++) {
                    int type = RealFacades.window(map, f, b, look, bay, q, top); if (type == RealFacades.NONE) continue;
                    float h = RealFacades.half(look, type), w0 = RealFacades.level(b, q) + RealFacades.sill(look, type), w1 = w0 + RealFacades.height(look, type);
                    if (c + h > s0 && c - h < s1 && w1 > y && w0 < y + 1) { cut(c - h, c + h, w0, w1); holes = true; }
                }
                if (storey <= (look == Look.REALE ? 1 : 0)) {
                    int type = RealFacades.ground(map, f, b, look, bay, top); if (type == RealFacades.NONE) continue;
                    float h = RealFacades.groundHalf(type), w0 = RealFacades.street(map, f, c) + 1 + RealFacades.groundSill(type);
                    cut(c - h, c + h, w0 - (RealFacades.groundSill(type) == 0 ? .6f : 0), w0 + RealFacades.groundHeight(type)); holes = true;
                }
            }
            if (storey <= 0) for (int i = 0; i < f.kind.length; i++) {
                int floor = RealFacades.street(map, f, f.at[i]) + 1;
                boolean door = f.kind[i] == RealFacades.DOOR;
                float h = door ? doorHalf(f.at[i]) : f.half[i];
                cut(f.at[i] - h, f.at[i] + h, floor - .6f, floor + (door ? RealFacades.doorHeight(look, level0 - floor) : f.kind[i] < RealFacades.SHOP ? RealFacades.archHeight(level0 - floor) : shopHeight(floor))); holes = true;
            }
            boolean ground = b.height() >= 9 && y < (look == Look.REALE ? level0 + 3 : level0 - 1);
            var t = ground ? lower : upper;
            int tint = ground ? lowerTint : upperTint;
            float shadeTop = y + 1 > top + .4f ? .74f : y + 2 > top ? .9f : 1, shadeLow = y <= out + 1 ? .86f : 1;
            if (y == out && Math.min(pave(s0, out), pave(s1, out)) < out + .05f) pen.wall(t, tint, k, s0, s1, s0, s1, y - .35f, y, shadeLow, shadeLow);
            for (int i = 0; i < rects; i += 4) {
                pen.wall(t, tint, k, s0, s1, rect[i], rect[i + 1], rect[i + 2], rect[i + 3], shadeLow, shadeTop);
                if (holes) pen.back(T.INTERNO, 0xffe8e2d4, rect[i], rect[i + 1], rect[i + 2], rect[i + 3], -.03f);
            }
        }
        private float doorHalf(float at) { return Math.min(RealFacades.doorHalf(look), Math.max(.6f, Math.min(at, f.length - at) - .1f)); }
        private float shopHeight(int floor) { return RealFacades.shopHeight(b, floor); }

        private void ground(int out) {
            float left = pave(s0, out), right = pave(s1, out);
            pen.ledge(T.PIETRA, 0xff8c8984, s0, s1, left - .025f, right - .025f, out(s0, left) - .025f, out(s1, right) - .025f, .9f);             // closes the gap to the paving cells, on their slope
            if (look == Look.REALE || look == Look.CAPANNONE) return;
            float h = look == Look.NOBILE ? 1.05f : look == Look.CHIESA ? 1.3f : look == Look.MODERNO ? .6f : .85f, y0 = out + .7f, y1 = out + 1 + h;
            float[] free = {s0, s1};
            for (int i = 0; i < f.kind.length; i++) { float w = f.kind[i] == RealFacades.DOOR ? doorHalf(f.at[i]) + .2f : f.half[i]; free = minus(free, f.at[i] - w, f.at[i] + w); }
            for (int bay = 0; bay < f.bays; bay++) { float c = f.centre(bay); if (Math.abs(c - mid) > 3) continue; int g = RealFacades.ground(map, f, b, look, bay, top); if (g != RealFacades.NONE && RealFacades.groundSill(g) == 0) free = minus(free, c - RealFacades.groundHalf(g) - .1f, c + RealFacades.groundHalf(g) + .1f); }
            boolean deep = Math.min(left, right) < y0 + .02f;
            for (int i = 0; i < free.length; i += 2) if (free[i + 1] - free[i] > .03f) {
                if (deep) pen.box(look == Look.MODERNO ? T.MARMO : T.PIPERNO, look == Look.MODERNO ? 0xffb8aa94 : 0xffffffff, free[i] - (free[i] == s0 ? a() * .07f : 0), free[i + 1] + (free[i + 1] == s1 ? z() * .07f : 0), out - .2f, y0, -.01f, .07f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT);
                pen.box(look == Look.MODERNO ? T.MARMO : T.PIPERNO, look == Look.MODERNO ? 0xffb8aa94 : 0xffffffff, free[i] - (free[i] == s0 ? a() * .07f : 0), free[i + 1] + (free[i + 1] == s1 ? z() * .07f : 0), y0, y1, -.01f, .07f, RealPen.FRONT | RealPen.UP | RealPen.LEFT | RealPen.RIGHT);
            }
        }
        private static float[] minus(float[] l, float a, float b) {
            float[] o = new float[l.length + 2]; int n = 0;
            for (int i = 0; i < l.length; i += 2) { if (b <= l[i] || a >= l[i + 1]) { o[n++] = l[i]; o[n++] = l[i + 1]; continue; } if (a > l[i]) { o[n++] = l[i]; o[n++] = a; } if (b < l[i + 1]) { o[n++] = b; o[n++] = l[i + 1]; } }
            return java.util.Arrays.copyOf(o, n);
        }

        private void string(int y) {
            if (look == Look.MODERNO || look == Look.CAPANNONE) return;
            band(T.PIETRA, stone, y - .34f, y - .12f, 0, .09f, RealPen.FRONT | RealPen.DOWN);
            band(T.PIETRA, stone, y - .12f, y - .01f, 0, .17f, RealPen.FRONT | RealPen.UP | RealPen.DOWN);
        }

        private void crown() {
            float y = top + 1;
            if (RealRoofs.pitched(map, b, RealFacades.floor(f.x(mid, -.5f)), RealFacades.floor(f.z(mid, -.5f)))) {
                if (look == Look.CHIESA) { band(T.PIETRA, stone, y - .7f, y - .4f, 0, .18f, RealPen.FRONT | RealPen.DOWN); band(T.PIETRA, stone, y - .4f, y - .04f, 0, .34f, RealPen.FRONT | RealPen.UP | RealPen.DOWN); return; }
                band(T.LEGNO, 0xff6a4c34, y - .22f, y - .1f, 0, .42f, RealPen.DOWN | RealPen.FRONT);
                pen.slope(T.COPPI, 0xffffffff, s0 - a() * .5f, s1 + z() * .5f, y - .1f, .5f, y + .02f, -.02f);
                return;
            }
            float wall = look == Look.MODERNO || look == Look.CAPANNONE ? 1 : .85f;
            switch (look) {
                case MODERNO -> band(T.CEMENTO, 0xffe4e0d8, y - .3f, y, 0, .16f, RealPen.FRONT | RealPen.UP | RealPen.DOWN);
                case CAPANNONE -> band(T.INTERNO, 0xffa0a4a8, y + .75f, y + 1, 0, .1f, RealPen.FRONT | RealPen.UP | RealPen.DOWN);
                case POPOLARE -> {
                    band(T.PIETRA, stone, y - .42f, y - .26f, 0, .12f, RealPen.FRONT | RealPen.DOWN);
                    band(T.PIETRA, stone, y - .26f, y - .08f, 0, .3f, RealPen.FRONT | RealPen.DOWN);
                    band(T.PIETRA, stone, y - .08f, y + .04f, 0, .42f, RealPen.FRONT | RealPen.UP | RealPen.DOWN);
                }
                default -> {
                    band(T.PIETRA, stone, y - 1.02f, y - .86f, 0, .1f, RealPen.FRONT | RealPen.DOWN | RealPen.UP);
                    band(T.DENTELLI, stone, y - .52f, y - .28f, 0, .2f, RealPen.FRONT | RealPen.DOWN);
                    band(T.PIETRA, stone, y - .28f, y - .06f, 0, .46f, RealPen.FRONT | RealPen.DOWN);
                    band(T.PIETRA, stone, y - .06f, y + .1f, 0, .62f, RealPen.FRONT | RealPen.UP | RealPen.DOWN);
                    if (k % 2 == 0) pen.box(T.PIETRA, stone, mid - .09f, mid + .09f, y - .5f, y - .28f, .1f, .42f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.DOWN);
                }
            }
            // the parapet of the flat roof; its cell is solid, so the light comes from above it
            pen.probe = top + 2.3f;
            pen.box(upper, upperTint, s0, s1, y, y + wall, -.28f, 0, RealPen.FRONT | RealPen.BACK | (k == 0 ? RealPen.LEFT : 0) | (k == f.units - 1 ? RealPen.RIGHT : 0));
            pen.box(T.PIETRA, stone, s0 - a() * .06f, s1 + z() * .06f, y + wall, y + wall + .09f, -.33f, .06f, RealPen.FRONT | RealPen.BACK | RealPen.UP | RealPen.DOWN | RealPen.LEFT | RealPen.RIGHT);
            pen.probe = Float.NaN;
        }

        private void pilasters(int y, int out) {
            if (look == Look.NOBILE) {                      // quoins: long and short blocks at the corners
                if (seed % 5 == 4 || y < level0) return;
                for (int e = 0; e < 2; e++) {
                    if (e == 0 ? k != 0 || !f.startCorner() : k != f.units - 1 || !f.endCorner()) continue;
                    for (int h = 0; h < 2; h++) { float w = h == 0 ? .62f : .38f, p = e == 0 ? -.06f : f.length - w, q = e == 0 ? w : f.length + .06f; pen.box(T.PIETRA, stone, p, q, y + h * .5f + .015f, y + h * .5f + .485f, 0, .06f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN); }
                }
                return;
            }
            if (f.bays < 2 || y < level0 + 4 && look == Look.REALE) return;
            for (int i = 0; i <= f.bays; i++) {
                float c = Math.clamp(i * f.bay, .4f, f.length - .4f);
                if (!mine(c) || look == Look.CHIESA && i % 2 == 1 && i != f.bays) continue;
                boolean head = y == top;
                pen.box(look == Look.REALE ? T.PIPERNO : T.PIETRA, look == Look.REALE ? 0xffd8d4ce : stone, c - .36f, c + .36f, y, y + (head ? .4f : 1), 0, head ? .24f : .17f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | (head ? RealPen.DOWN : 0));
            }
        }

        // -------------------------------------------------- windows
        private void hole(float c, float h, float y0, float y1, float depth, int tint) {
            pen.reveal(T.PIETRA, tint, c - h, c + h, y0, y1, -depth);
        }
        private void surround(float c, float h, float y0, float y1, float w, float d, T t, int tint, boolean sill) {
            pen.box(t, tint, c - h - w, c - h, y0, y1, 0, d, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT);
            pen.box(t, tint, c + h, c + h + w, y0, y1, 0, d, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT);
            pen.box(t, tint, c - h - w, c + h + w, y1, y1 + w, 0, d, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN);
            if (sill) pen.box(T.MARMO, 0xffe6e0d4, c - h - w - .06f, c + h + w + .06f, y0 - .1f, y0, -.1f, d + .08f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN);
        }
        private static final int[] SHUTTERS = {0xff3f7a5a, 0xff35684e, 0xff4a8466, 0xff8a5a3a, 0xff6e4630, 0xff8c949a, 0xffd8d2c4};

        private void window(float c, int bay, int storey, int floor, int type) {
            float h = RealFacades.half(look, type), y0 = floor + RealFacades.sill(look, type), y1 = y0 + RealFacades.height(look, type);
            int r = RealNaplesGenerator.hash(f.id + bay * 31, storey, 41), frame = look == Look.MODERNO ? seed % 3 == 0 ? 0xff9a7452 : 0xfff2f2ee : seed % 4 == 0 ? 0xffa87850 : 0xfff4f0e6;
            if (type == RealFacades.TALL) {
                hole(c, h, y0, y1, .35f, stone);
                pen.pane(T.VETRATA, 0xffffffff, c - h, c + h, y0, y1, -.3f, true);
                surround(c, h, y0, y1, .28f, .12f, T.PIETRA, stone, true);
                pediment(c, h + .4f, y1 + .28f, .6f, .26f, false);
                return;
            }
            hole(c, h, y0, y1, .24f, RealColours.mix(stone, 0xff808080, .18f));
            boolean modern = look == Look.MODERNO || look == Look.CAPANNONE;
            boolean shut = modern ? r % 5 == 0 : r % 6 == 0;
            if (modern) {
                float drop = shut ? 1 : r % 3 == 0 ? .45f : .12f;
                pen.pane(T.INFISSO_MODERNO, frame, c - h, c + h, y0, y1, -.2f, true);
                pen.glass(T.VETRO, 0xffffffff, c - h, c + h, y0, y1, -.21f);
                if (look == Look.MODERNO) pen.pane(T.TAPPARELLA, seed % 2 == 0 ? 0xffe8e2d2 : 0xffa4835c, c - h, c + h, y1 - (y1 - y0) * drop, y1, -.15f, false);
            } else if (!shut) {
                pen.pane(T.INFISSO, frame, c - h, c + h, y0, y1, -.2f, true);
                pen.glass(T.VETRO, 0xffffffff, c - h, c + h, y0, y1, -.21f);
                if (r % 3 != 0) pen.pane(T.TENDA, r % 2 == 0 ? 0xffffffff : 0xfff2e2c8, c - h, c + h, y0, y1, -.3f, true);
            }
            boolean grand = look == Look.NOBILE || look == Look.REALE;
            switch (look) {
                case NOBILE, REALE -> {
                    surround(c, h, y0, y1, .2f, .09f, T.PIETRA, stone, type == RealFacades.WINDOW);
                    if (storey <= 1 && (look == Look.REALE || storey == 0)) {
                        pen.box(T.PIETRA, stone, c - h - .34f, c - h - .04f, y1 + .02f, y1 + .34f, 0, .2f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.DOWN);
                        pen.box(T.PIETRA, stone, c + h + .04f, c + h + .34f, y1 + .02f, y1 + .34f, 0, .2f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.DOWN);
                        pediment(c, h + .42f, y1 + .3f, look == Look.REALE ? .75f : .52f, .3f, (bay + seed) % 2 == 0);
                    } else pen.box(T.PIETRA, stone, c - h - .3f, c + h + .3f, y1 + .24f, y1 + .36f, 0, .22f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN);
                }
                case LIBERTY -> {
                    surround(c, h, y0, y1, .16f, .07f, T.PIETRA, stone, type == RealFacades.WINDOW);
                    pen.pane(T.FREGIO, stone, c - h - .1f, c + h + .1f, y1 + .18f, y1 + .62f, .05f, false);
                    pen.box(T.PIETRA, stone, c - h - .24f, c + h + .24f, y1 + .62f, y1 + .74f, 0, .18f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN);
                }
                case POPOLARE -> {
                    surround(c, h, y0, y1, .14f, .05f, T.PIETRA, stone, type == RealFacades.WINDOW);
                    if (seed % 3 == 1) pen.box(T.PIETRA, stone, c - h - .24f, c + h + .24f, y1 + .22f, y1 + .32f, 0, .15f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN);
                }
                default -> { if (type == RealFacades.WINDOW) pen.box(T.MARMO, 0xffe6e0d4, c - h - .08f, c + h + .08f, y0 - .07f, y0, -.1f, .1f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN); }
            }
            if (!modern) {
                int tint = SHUTTERS[RealNaplesGenerator.hash(f.id, 6, 6) % 7 % (grand ? 5 : 7)];
                float w = h * (shut ? 1 : .96f), gap = grand ? .21f : .15f;
                if (shut) { pen.pane(T.PERSIANA, tint, c - h, c, y0, y1, -.06f, true); pen.pane(T.PERSIANA, tint, c, c + h, y0, y1, -.06f, true); }
                else if (f.bay > 2.3f && (look != Look.REALE)) {
                    float e = .1f + (r % 5) * .03f;            // open leaves never lie perfectly flat
                    pen.leaf(T.PERSIANA, tint, c - h - gap * .1f, gap * .5f + .02f, c - h - w, gap * .5f + e, y0, y1);
                    pen.leaf(T.PERSIANA, tint, c + h + gap * .1f, gap * .5f + .02f, c + h + w, gap * .5f + e, y0, y1);
                }
            }
            if (type == RealFacades.BALCONY && floor - RealFacades.street(map, f, c) - 1 >= 3) balcony(c, h, floor, r, storey);
            else if (type != RealFacades.WINDOW && !modern) {      // a French window with its own low railing
                pen.pane(seed % 2 == 0 ? T.RINGHIERA_DRITTA : T.RINGHIERA_LIBERTY, 0xffffffff, c - h, c + h, floor, floor + 1, .07f, true);
            }
            if (type == RealFacades.WINDOW && !grand && r % 7 == 1 && b.use() == RealMap.HOME) conditioner(c + h + .5f, y0 + .1f);
            if (type == RealFacades.WINDOW && look == Look.POPOLARE && r % 5 == 2) pots(c, h, y0);
        }

        private void conditioner(float s, float y) {
            if (s + .5f > f.length) return;
            pen.box(T.CEMENTO, 0xfff0f0ec, s, s + .72f, y, y + .52f, .08f, .36f, RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN);
            pen.pane(T.CONDIZIONATORE, 0xffffffff, s, s + .72f, y, y + .52f, .36f, false);
        }
        private void pots(float c, float h, float y) {
            for (int i = -1; i <= 1; i++) { float s = c + i * h * .6f; pen.box(T.COTTO, 0xffffffff, s - .11f, s + .11f, y, y + .16f, -.08f, .1f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP); pen.cross(T.PIANTA, 0xffffffff, s, y + .16f, .01f, .3f, .38f); }
        }

        /** triangular, or curved, over a window or a door */
        private void pediment(float c, float w, float y, float h, float d, boolean curved) {
            pen.box(T.PIETRA, stone, c - w, c + w, y, y + .13f, 0, d, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN);
            int n = curved ? 3 : 1;
            float t = .12f;
            for (int side = -1; side <= 1; side += 2) for (int i = 0; i < n; i++) {
                float a = 1 - (float) i / n, e = 1 - (float) (i + 1) / n, ya = curved ? (float) Math.sqrt(1 - a * a * .999f) : 1 - a, ye = curved ? (float) Math.sqrt(1 - e * e * .999f) : 1 - e;
                pen.bar(T.PIETRA, stone, c + side * w * a, y + .13f + ya * h, c + side * w * e, y + .13f + ye * h, t, 0, d);
                pen.tri(T.PIETRA, RealColours.mix(stone, 0xff505050, .12f), c + side * w * a, y + .13f + ya * h, c + side * w * e, y + .13f + ye * h, c, y + .13f, .05f);
            }
        }

        private void balcony(float c, float h, int y, int r, int storey) {
            boolean rich = look == Look.NOBILE || look == Look.REALE, modern = look == Look.MODERNO;
            float w = modern ? f.bay / 2 - .06f : Math.min(h + (rich ? .62f : .5f), f.bay / 2 - .05f), d = modern ? 1.15f : rich ? .95f : .82f;
            if (c - w < 0 && !f.startCorner()) w = c; if (c + w > f.length && !f.endCorner()) w = Math.min(w, f.length - c);
            var slab = modern ? T.CEMENTO : T.MARMO;
            int tone = modern ? 0xffe8e4dc : RealColours.mix(stone, 0xffc8c0b0, .3f);
            pen.box(slab, tone, c - w, c + w, y - .13f, y, 0, d, RealPen.ALL);
            if (!modern) {
                pen.box(T.PIETRA, stone, c - w + .05f, c + w - .05f, y - .22f, y - .13f, 0, d - .07f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.DOWN);
                int n = Math.max(2, Math.round(w * 2 / .75f));
                for (int i = 0; i < n; i++) {                // carved brackets, deep at the top and shallow at the foot
                    float s = c - w + .16f + (w * 2 - .32f) * i / (n - 1);
                    pen.box(T.PIETRA, stone, s - .09f, s + .09f, y - .42f, y - .22f, 0, d * .78f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.DOWN);
                    pen.box(T.PIETRA, stone, s - .08f, s + .08f, y - .62f, y - .42f, 0, d * .42f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.DOWN);
                    if (rich) pen.box(T.PIETRA, stone, s - .07f, s + .07f, y - .82f, y - .62f, 0, d * .2f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.DOWN);
                }
            }
            float e = d - .06f;
            if (modern && seed % 3 == 0) {                    // solid parapet
                pen.box(T.INTONACO, RealColours.mix(plaster, 0xffffffff, .25f), c - w, c + w, y, y + .95f, e - .06f, e + .04f, RealPen.ALL);
                for (int q = -1; q <= 1; q += 2) pen.box(T.INTONACO, RealColours.mix(plaster, 0xffffffff, .25f), q < 0 ? c - w : c + w - .1f, q < 0 ? c - w + .1f : c + w, y, y + .95f, 0, e - .06f, RealPen.LEFT | RealPen.RIGHT | RealPen.UP);
            } else {
                var iron = rich ? seed % 2 == 0 ? T.RINGHIERA_RICCA : T.RINGHIERA_LIBERTY : look == Look.LIBERTY ? T.RINGHIERA_LIBERTY : T.RINGHIERA_DRITTA;
                if (rich || look == Look.POPOLARE && seed % 4 == 1) {      // goose-breast railing: it swells below
                    float[] hy = {0, .28f, .62f, 1}, hd = {0, .17f, .1f, 0};
                    for (int i = 0; i < 3; i++) pen.rail(iron, c - w + .04f, c + w - .04f, y + hy[i], y + hy[i + 1], e + hd[i] - .08f, e + hd[i + 1] - .08f, hy[i], hy[i + 1]);
                    e -= .08f;
                } else pen.rail(iron, c - w + .04f, c + w - .04f, y, y + 1, e, e, 0, 1);
                pen.across(iron, c - w + .04f, y, y + 1, .02f, e); pen.across(iron, c + w - .04f, y, y + 1, .02f, e);
                pen.box(T.FERRO, 0xffffffff, c - w + .02f, c + w - .02f, y + .99f, y + 1.04f, e - .03f, e + .03f, RealPen.FRONT | RealPen.UP | RealPen.DOWN | RealPen.BACK);
            }
            if (b.use() != RealMap.HOME || rich) { if (rich && r % 3 == 0) pen.cross(T.PIANTA, 0xffffffff, c - w + .3f, y, d * .5f, .5f, .8f); return; }
            if (r % 4 == 0) for (int i = 0; i < 2; i++) { float s = c + (i == 0 ? -1 : 1) * (w - .28f); pen.box(T.COTTO, 0xffffffff, s - .14f, s + .14f, y, y + .25f, d * .4f, d * .4f + .28f, RealPen.FRONT | RealPen.BACK | RealPen.LEFT | RealPen.RIGHT | RealPen.UP); pen.cross(T.PIANTA, 0xffffffff, s, y + .25f, d * .4f + .14f, .42f, .6f); }
            if (r % 5 == 1 && storey > 0) {                    // the washing, hung outside the railing
                int[] cloth = {0xfff4f4f0, 0xff7aa2c8, 0xffd87a70, 0xfff0d890, 0xff88b090, 0xff30405c};
                float s = c - w + .12f;
                for (int i = 0; s < c + w - .3f; i++) { int q = RealNaplesGenerator.hash(r, i, 3); float l = .3f + q % 4 * .1f; pen.pane(T.INTERNO, cloth[q % 6], s, Math.min(s + l, c + w - .08f), y + .95f - .45f - q % 3 * .12f, y + .95f, d + .1f, true); s += l + .06f; }
                pen.box(T.INTERNO, 0xffd0d0d0, c - w, c + w, y + .94f, y + .96f, d + .08f, d + .1f, RealPen.FRONT | RealPen.UP | RealPen.DOWN);
            }
        }

        // -------------------------------------------------- the ground floor
        private static final int[] WOOD = {0xff7a4a2c, 0xff5c3520, 0xff3f5a48, 0xff8a5c38, 0xff4c2c1e, 0xff34506a};

        private void filler(float c, int bay, int y, int type) {
            float h = RealFacades.groundHalf(type), y0 = y + RealFacades.groundSill(type), y1 = y0 + RealFacades.groundHeight(type);
            int r = RealNaplesGenerator.hash(f.id + bay * 17, 3, 42);
            hole(c, h, RealFacades.groundSill(type) == 0 ? y - .5f : y0, y1, .2f, 0xffb8b2a8);
            if (RealFacades.groundSill(type) == 0) threshold(c, h, y);
            switch (type) {
                case RealFacades.ARCH -> {                   // the arcade: open arches and the niches of the kings
                    float spring = y1 - h;
                    pen.arch(T.PIPERNO_BUGNATO, 0xffffffff, c, h, spring, h, .2f, .12f, T.PIETRA, 0xffd8d4cc);
                    pen.pane(T.PIPERNO, 0xffb4b0aa, c - h, c + h, y - .5f, y1, -.19f, false);
                    pen.box(T.PIETRA, 0xffd8d4cc, c - h - .12f, c + h + .12f, spring - .16f, spring, -.19f, .1f, RealPen.FRONT | RealPen.UP | RealPen.DOWN | RealPen.LEFT | RealPen.RIGHT);
                    pen.pane(T.INFISSO, 0xff6a5844, c - .7f, c + .7f, y + .02f, y + 3.4f, -.15f, false); pen.pane(T.VETRO, 0xff9aa0a4, c - .7f, c + .7f, y + .02f, y + 3.4f, -.17f, false);
                }
                case RealFacades.SHUTTER -> {
                    int[] tones = {0xffc4c8cc, 0xffa8b0b4, 0xff6e8c7c, 0xff8894a8, 0xffb8a890};
                    pen.pane(T.SERRANDA, tones[r % 5], c - h, c + h, y - .4f, y1 - .32f, -.12f, true);
                    pen.box(T.INTERNO, 0xffb0b4b8, c - h, c + h, y1 - .32f, y1, -.16f, -.02f, RealPen.FRONT | RealPen.DOWN);
                    surround(c, h, y, y1, .16f, .05f, look == Look.MODERNO ? T.MARMO : T.PIPERNO, 0xffffffff, false);
                }
                case RealFacades.BASSO -> {                  // a home on the street: wooden doors, glass above, a curtain
                    int wood = WOOD[r % 6];
                    pen.pane(T.PORTA_LEGNO, wood, c - h, c, y, y + 1.75f, -.12f, true); pen.pane(T.PORTA_LEGNO, wood, c, c + h, y, y + 1.75f, -.12f, true);
                    pen.box(T.LEGNO, wood, c - h, c + h, y + 1.75f, y + 1.84f, -.16f, -.08f, RealPen.FRONT | RealPen.DOWN | RealPen.UP);
                    pen.pane(T.INFISSO_MODERNO, wood, c - h, c + h, y + 1.84f, y1, -.12f, true); pen.glass(T.VETRO, 0xffffffff, c - h, c + h, y + 1.84f, y1, -.13f);
                    surround(c, h, y, y1, .17f, .06f, T.PIPERNO, 0xffffffff, false);
                    pen.box(T.PIPERNO, 0xffffffff, c - h - .1f, c + h + .1f, y - .2f, y + .07f, -.1f, .18f, RealPen.FRONT | RealPen.UP | RealPen.LEFT | RealPen.RIGHT);
                    if (r % 3 == 0) { float s = c + h + .34f; pen.box(T.COTTO, 0xffffffff, s - .18f, s + .18f, y - .1f, y + .34f, .12f, .46f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP); pen.cross(T.PIANTA, 0xffffffff, s, y + .34f, .29f, .55f, .85f); }
                }
                default -> {
                    pen.pane(T.INFISSO_MODERNO, 0xffe6dcc8, c - h, c + h, y0, y1, -.16f, true); pen.glass(T.VETRO, 0xffffffff, c - h, c + h, y0, y1, -.17f);
                    pen.pane(T.GRATA, 0xffffffff, c - h, c + h, y0, y1, .0f, true);
                    surround(c, h, y0, y1, .16f, .07f, look == Look.NOBILE || look == Look.REALE ? T.PIETRA : T.PIPERNO, look == Look.NOBILE || look == Look.REALE ? stone : 0xffffffff, true);
                }
            }
        }

        /** the way into the courtyard: an arch of dark piperno, and on the street the two great leaves turned against the walls */
        private void androne(float c, float h, int y, boolean street) {
            float y1 = y + RealFacades.archHeight(level0 - y), spring = y1 - Math.min(h, (y1 - y) * .3f);
            hole(c, h, y - .5f, y1, .5f, 0xffa8a4a0);
            pen.arch(lower, lowerTint, c, h, spring, h, .5f, .24f, T.PIPERNO, 0xffffffff);
            for (int q = -1; q <= 1; q += 2) {
                pen.box(T.PIPERNO, 0xffffffff, q < 0 ? c - h - .24f : c + h, q < 0 ? c - h : c + h + .24f, y - .3f, spring, 0, .08f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT);
                pen.box(T.PIPERNO, 0xffffffff, q < 0 ? c - h - .32f : c + h - .04f, q < 0 ? c - h + .04f : c + h + .32f, spring - .16f, spring, -.1f, .14f, RealPen.ALL);
                if (street && h > 1) {
                    pen.leaf(T.PORTONE, WOOD[seed / 7 % 6], c + q * (h - .02f), -.5f, c + q * (h - .1f), -.5f - h, y, spring);
                    pen.box(T.PIPERNO, 0xffd8d4ce, c + q * (h + .12f) - .16f, c + q * (h + .12f) + .16f, y - .3f, y + .62f, .06f, .34f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP);       // the stone that kept the wheels off the wall
                }
            }
            pen.box(T.PIPERNO, 0xffffffff, c - .17f, c + .17f, y1 - .04f, y1 + .36f, .02f, .16f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN);
        }

        private void door(float c, int y) {
            float h = doorHalf(c), y1 = y + RealFacades.doorHeight(look, level0 - y), way = Math.min(.56f, h);
            int wood = look == Look.MODERNO ? 0xff6e5a48 : WOOD[seed / 7 % 6];
            boolean church = look == Look.CHIESA, rich = look == Look.NOBILE || look == Look.REALE || church;
            var t = rich && seed % 3 != 0 ? T.PIETRA : T.PIPERNO;
            int tint = t == T.PIETRA ? stone : 0xffffffff;
            threshold(c, h, y);
            hole(c, h, y - .5f, y1, .45f, t == T.PIETRA ? RealColours.mix(stone, 0xff808080, .2f) : 0xffa8a4a0);
            if (look == Look.MODERNO) {                      // aluminium and glass, held open
                pen.pane(T.INFISSO_MODERNO, 0xff9a9ea2, c - h, c - way, y, y1, -.25f, true); pen.glass(T.VETRO, 0xffffffff, c - h, c - way, y, y1, -.26f);
                pen.pane(T.INFISSO_MODERNO, 0xff9a9ea2, c + way, c + h, y, y1, -.25f, true); pen.glass(T.VETRO, 0xffffffff, c + way, c + h, y, y1, -.26f);
                surround(c, h, y, y1, .2f, .06f, T.MARMO, 0xffcfc2ac, false);
                pen.box(T.CEMENTO, 0xffe4e0d8, c - h - .3f, c + h + .3f, y1 + .3f, y1 + .42f, 0, .9f, RealPen.ALL);
                return;
            }
            if (h > way + .05f) {                             // the great door stays shut, its wicket is open
                pen.pane(T.PORTONE, wood, c - h, c - way, y, y1, -.28f, true); pen.pane(T.PORTONE, wood, c + way, c + h, y, y1, -.28f, true);
            }
            boolean arch = look == Look.NOBILE && y1 - y > 2.9f;
            if (arch) pen.arch(lower, lowerTint, c, h, y1 - h * .55f, h * .55f, .28f, .1f, t, tint);
            float lintel = Math.min(y1, y + 2.5f);
            if (y1 - lintel > .1f) pen.pane(T.PORTONE, wood, c - way, c + way, lintel, y1, -.28f, true);
            pen.leaf(T.PORTONE, wood, c - way, -.3f, c - way + .16f, -.3f - way * 1.7f, y, lintel);    // the open leaf, turned into the hall
            // the hall wall on the other side: the thickness of the house is not open to the eye
            pen.leaf(T.INTERNO, 0xffe8e2d4, c + way + .01f, -.28f, c + way + .02f, -.3f - way * 1.7f, y, lintel);
            if (!rich) {
                surround(c, h, y, y1, .24f, .09f, T.PIPERNO, 0xffffffff, false);
                pen.box(T.PIPERNO, 0xffffffff, c - .16f, c + .16f, y1 - .06f, y1 + .34f, .02f, .16f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN);
            } else {
                float w = church ? .42f : .36f, cap = y1 + .12f;
                for (int q = -1; q <= 1; q += 2) {           // half columns on plinths
                    float s = c + q * (h + w / 2 + .04f);
                    pen.box(t, tint, s - w / 2 - .05f, s + w / 2 + .05f, y - .1f, y + .55f, 0, .34f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.UP);
                    pen.column(t, tint, s, w / 2, y + .55f, y1 - .2f, .02f);
                    pen.box(t, tint, s - w / 2 - .05f, s + w / 2 + .05f, y1 - .2f, cap, 0, .32f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.DOWN);
                }
                pen.box(t, tint, c - h - w - .1f, c + h + w + .1f, cap, cap + .28f, 0, .3f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.DOWN);
                pen.box(t, tint, c - h - w - .2f, c + h + w + .2f, cap + .28f, cap + .4f, 0, .42f, RealPen.ALL);
                if (church && Math.abs(c - f.length / 2) < f.length * .22f && f.length > 9) {
                    pediment(c, h + w + .2f, cap + .4f, 1.05f, .42f, false);
                    float ry = cap + 3.4f;
                    if (ry + 2.6f < top) pen.pane(T.ROSONE, 0xffffffff, c - 1.9f, c + 1.9f, ry - 1.5f, ry + 2.3f, .04f, false);
                } else if (church) pediment(c, h + w + .2f, cap + .4f, .8f, .42f, true);
                else if (cap + .8f < level0) pen.pane(T.FREGIO, tint, c - .6f, c + .6f, cap + .4f, Math.min(level0 - .4f, cap + 1), .08f, false);
            }
            for (int q = -1; q <= 1; q += 2) if (look == Look.NOBILE && f.length > 8) pen.lamp(c + q * (h + .85f), y + 2.5f);
        }

        private static final int[] SIGN = {0xff5a3420, 0xffa83228, 0xff2f5c3c, 0xffd07a28, 0xff3c7a44, 0xff2c9a50, 0xff2c4c84, 0xff24242a, 0xff1f3f78, 0xff2f8088, 0xff3a7ab0, 0xffc49a3a, 0xff50565c, 0xffb05a80, 0xff6a4a30};

        private void shop(float c, float h, int y, int category) {
            float y1 = y + shopHeight(y), way = Math.min(.55f,h);
            int colour = SIGN[Math.clamp(category, 0, SIGN.length - 1)], r = RealNaplesGenerator.hash(f.id, Math.round(c), 8);
            boolean wooden = r % 3 == 0;
            var t = wooden ? T.LEGNO : look == Look.MODERNO ? T.MARMO : T.PIPERNO;
            int tint = wooden ? RealColours.mix(colour, 0xff8a6a4a, .3f) : look == Look.MODERNO ? 0xffd8cdb8 : 0xffffffff;
            float base = RealShutterModel.threshold(f,c,h,y);
            float sill = base + .42f;
            threshold(c, h, y);
            float doorStep = RealShutterModel.doorway(f,c,h,y);
            pen.box(T.PIETRA, 0xffc7bfb4, c-way, c+way, y-.61f, doorStep, -.44f, .18f, RealPen.ALL);
            if (h>way) {
                pen.box(T.PIETRA, 0xffc7bfb4, c-h, c-way, y-.61f, base, -.44f, .18f, RealPen.ALL);
                pen.box(T.PIETRA, 0xffc7bfb4, c+way, c+h, y-.61f, base, -.44f, .18f, RealPen.ALL);
            }
            for (float edge : new float[]{c-h, c+h}) {
                pen.box(T.INTERNO, 0xff555960, edge-.05f, edge+.05f, base, y1, -.04f, .115f, RealPen.ALL);
            }
            hole(c, h, y - .5f, y1, .3f, 0xffb8b2a8);
            pen.box(t, tint, c - h - .2f, c - h, y - .6f, y1, 0, .1f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT);
            pen.box(t, tint, c + h, c + h + .2f, y - .6f, y1, 0, .1f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT);
            for (int q = -1; q <= 1; q += 2) {               // two windows on a low wooden base, the door open between them
                float a = q < 0 ? c - h : c + way, e = q < 0 ? c - way : c + h;
                if (e - a < .15f) continue;
                pen.box(T.LEGNO, RealColours.mix(colour, 0xff302820, .35f), a, e, y - .6f, sill, -.16f, -.06f, RealPen.FRONT | RealPen.UP | RealPen.LEFT | RealPen.RIGHT | RealPen.BACK);
                pen.glass(T.VETRINA, 0xffffffff, a, e, sill, y1 - .1f, -.1f);
                pen.box(T.INTERNO, 0xff9a9a98, a, e, y1 - .12f, y1, -.16f, -.04f, RealPen.FRONT | RealPen.DOWN | RealPen.BACK);
                float p = q < 0 ? e - .06f : a;
                pen.box(T.INTERNO, 0xff9a9a98, p, p + .06f, y - .6f, y1, -.16f, -.04f, RealPen.FRONT | RealPen.LEFT | RealPen.RIGHT | RealPen.BACK);
            }
            // the sign board: StreetNameRenderer writes the real name on it
            pen.box(T.INSEGNA, colour, c - h - .2f, c + h + .2f, y1, y1 + .55f, 0, .16f, RealPen.LEFT | RealPen.RIGHT | RealPen.UP | RealPen.DOWN);
            pen.pane(T.INSEGNA, colour, c - h - .2f, c + h + .2f, y1, y1 + .55f, .16f, false);
            boolean awning = category <= 4 || category == 8 || category == 13 ? r % 5 < 3 : r % 5 == 0;
            if (awning) pen.awning(T.TENDONE, RealColours.mix(colour, 0xffffffff, .1f), c - h - .1f, c + h + .1f, y1 - .02f, y1 - .5f, .12f, 1.25f);
        }
    }
}
