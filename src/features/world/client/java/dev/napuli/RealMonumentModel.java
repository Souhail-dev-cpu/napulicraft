package dev.napuli;

import static dev.napuli.RealNaplesGenerator.SEA;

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

/** Domes, vaults, mouldings and round columns of the monuments, drawn on their true curve. Elsewhere: a plain block or a column on the block's axis. */
final class RealMonumentModel extends WrapperBlockStateModel {
    private final boolean column;
    RealMonumentModel(BlockStateModel wrapped, boolean column) { super(wrapped); this.column = column; }
    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) { return null; }

    private static final RealFacades.Front[] PORTICO = new RealFacades.Front[3];
    static {
        for (int i = 0; i < 3; i++) {
            double u1 = i == 1 ? -RealShapes.PW : i == 0 ? RealShapes.PW : -RealShapes.PW, v1 = i == 0 ? RealShapes.PB : RealShapes.PF, u2 = i == 1 ? RealShapes.PW : u1, v2 = i == 2 ? RealShapes.PB : RealShapes.PF;
            PORTICO[i] = front(at(u1, v1, true), at(u1, v1, false), at(u2, v2, true), at(u2, v2, false), at(0, -4, true), at(0, -4, false));
        }
    }
    private static double at(double u, double v, boolean x) { return x ? RealShapes.FX + RealShapes.TX * u + RealShapes.AX * v : RealShapes.FZ + RealShapes.TZ * u + RealShapes.AZ * v; }
    /** a line whose outside is away from the given point */
    private static RealFacades.Front front(double x1, double z1, double x2, double z2, double ix, double iz) {
        boolean turn = (z2 - z1) * (ix - x1) - (x2 - x1) * (iz - z1) > 0;
        return turn ? RealFacades.Front.free((float) x2, (float) z2, (float) x1, (float) z1) : RealFacades.Front.free((float) x1, (float) z1, (float) x2, (float) z2);
    }

    @Override
    public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        var map = RealMap.get();
        var b = map.building(x, z);
        String style = b == null ? "" : b.style();
        var pen = new RealPen(out, level, pos);
        if (column) { column(pen, level, pos, state, style); return; }
        float test = RealShapes.skin(style, x + .5, z + .5, false);
        double ring = Math.hypot(x + .5 - RealShapes.EX, z + .5 - RealShapes.EZ);
        boolean arm = style.equals("sfp") && y < SEA + b.base() + 15;
        if (Float.isNaN(test) && !arm) { super.emitQuads(out, level, pos, state, random, cull); return; }
        int floor = SEA + b.base();
        if (arm) { arm(pen, map, x, y - floor, z, floor, ring); return; }
        boolean glass = state.is(RealGround.GLASSROOF);
        if (!level.getBlockState(pos.above()).is(state.getBlock())) skin(pen, style, x, z, floor, glass, false, glass);
        if (!glass && !level.getBlockState(pos.below()).is(state.getBlock())) skin(pen, style, x, z, floor, false, true, false);
        if (style.equals("sfp") && Math.hypot(x + .5 - RealShapes.DX, z + .5 - RealShapes.DZ) > 23) portico(pen, map, x, y - floor, z, floor);
    }

    private static void skin(RealPen pen, String style, int x, int z, int floor, boolean glass, boolean inside, boolean both) {
        float[] h = new float[4];
        for (int i = 0; i < 4; i++) { h[i] = RealShapes.skin(style, x + (i & 1), z + (i >> 1), inside); if (Float.isNaN(h[i])) return; h[i] += floor; }
        boolean dome = style.equals("galleria") || Math.hypot(x + .5 - RealShapes.DX, z + .5 - RealShapes.DZ) < 23;
        boolean rib = false;
        if (style.equals("galleria")) {
            double px = x + .5 - 76.8, pz = z + .5 + 284.2, d = Math.hypot(px, pz), a = Math.atan2(pz, px) * 8 / Math.PI;
            rib = d <= 18.6 ? Math.abs(a - Math.rint(a)) * d * Math.PI / 8 < .5 : Math.floorMod((int) Math.floor(Math.max(Math.abs(px), Math.abs(pz))), 5) == 0;
        }
        T t = glass ? rib ? T.LAMIERA : T.LAMINA : inside ? T.INTERNO : dome ? T.PIETRA : T.LASTRICO;
        int tint = glass ? rib ? 0xff8c949a : 0xffffffff : inside ? 0xffe9e4d8 : dome ? 0xffa9a7a4 : 0xffd8d4cc;
        pen.sheet(t, tint, x, z, h, !inside, both || glass, glass && !rib);
    }

    /** the true line may run just outside the plan of OpenStreetMap: each piece is drawn by the first cell of the building behind it */
    private static boolean mine(RealMap map, double px, double pz, double ix, double iz, int x, int z) {
        for (int i = 0; i < 26; i++) {
            int a = (int) Math.floor(px + ix * i * .1), b = (int) Math.floor(pz + iz * i * .1);
            var building = map.building(a, b);
            if (building != null && building.style().equals("sfp")) return a == x && b == z;
        }
        return false;
    }

    /** the entablature and the pediment over the six columns */
    private static void portico(RealPen pen, RealMap map, int x, int up, int z, int floor) {
        for (int i = 0; i < 3; i++) {
            var f = PORTICO[i];
            float mid = (x + .5f - f.x) * f.dx + (z + .5f - f.z) * f.dz, a = 999, b = -999;
            for (float s = Math.max(0, mid - 2); s < Math.min(f.length, mid + 2); s += .05f) if (mine(map, f.x(s + .025f, 0), f.z(s + .025f, 0), -f.nx, -f.nz, x, z)) { a = Math.min(a, s); b = Math.max(b, s + .05f); }
            if (b <= a) continue;
            pen.on(f);
            if (up == 16) {
                pen.box(T.PIETRA, 0xffe8e4da, a, b, floor + 16, floor + 16.9f, -1.6f, .12f, RealPen.FRONT | RealPen.DOWN);
                pen.box(T.PIETRA, 0xfff2eee4, a, b, floor + 16.9f, floor + 18.3f, -.2f, 0, RealPen.FRONT);
                pen.box(T.DENTELLI, 0xfff2eee4, a, b, floor + 18.3f, floor + 18.7f, 0, .28f, RealPen.FRONT | RealPen.DOWN);
                pen.box(T.PIETRA, 0xfff6f2e8, a, b, floor + 18.7f, floor + 19.1f, 0, .6f, RealPen.FRONT | RealPen.UP | RealPen.DOWN);
                if (i == 1) {
                    float ya = gable(f, a), yb = gable(f, b);
                    pen.face(T.PIETRA, 0xffeeeadf, a, b, floor + 19.1f, floor + ya, floor + yb, 0);
                    pen.bar(T.PIETRA, 0xfff6f2e8, a, floor + ya - .1f, b, floor + yb - .1f, .5f, 0, .65f);
                }
            }
        }
    }
    private static float gable(RealFacades.Front f, float s) { return RealShapes.skin("sfp", f.x(s, -.1f), f.z(s, -.1f), false); }

    /** one metre of the curved entablature of the colonnade */
    private static void arm(RealPen pen, RealMap map, int x, int up, int z, int floor, double ring) {
        if (up == 10) {
            double mid = Math.atan2(z + .5 - RealShapes.EZ, x + .5 - RealShapes.EX), step = .05 / RealShapes.R, from = 9, to = -9;
            for (double a = mid - 1.2 / RealShapes.R; a < mid + 1.2 / RealShapes.R; a += step) {
                double ca = Math.cos(a + step / 2), sa = Math.sin(a + step / 2);
                if (mine(map, RealShapes.EX + ca * RealShapes.RIM, RealShapes.EZ + sa * RealShapes.RIM, ca, sa, x, z)) { from = Math.min(from, a); to = Math.max(to, a + step); }
            }
            if (to - from > .0005 && to - from < .1) {
                double r = RealShapes.RIM;
                var f = front(RealShapes.EX + Math.cos(from) * r, RealShapes.EZ + Math.sin(from) * r, RealShapes.EX + Math.cos(to) * r, RealShapes.EZ + Math.sin(to) * r, RealShapes.EX + Math.cos(from) * (r + 5), RealShapes.EZ + Math.sin(from) * (r + 5));
                pen.on(f);
                float l = f.length;
                pen.box(T.PIETRA, 0xffb4b1ac, 0, l, floor + 10, floor + 10.8f, -1.9f, 0, RealPen.FRONT | RealPen.DOWN);
                pen.box(T.PIETRA, 0xffbebab4, 0, l, floor + 10.8f, floor + 11.9f, 0, .05f, RealPen.FRONT);
                pen.box(T.PIETRA, 0xffc8c4be, 0, l, floor + 11.9f, floor + 12.3f, 0, .5f, RealPen.FRONT | RealPen.UP | RealPen.DOWN);
                pen.box(T.PIETRA, 0xffb4b1ac, 0, l, floor + 12.3f, floor + 13.3f, -.3f, 0, RealPen.FRONT | RealPen.BACK);
                pen.box(T.PIETRA, 0xffc8c4be, 0, l, floor + 13.3f, floor + 13.5f, -.4f, .1f, RealPen.FRONT | RealPen.BACK | RealPen.UP | RealPen.DOWN);
                pen.box(T.PIETRA, 0xffa5a29d, l / 2 - .04f, l / 2 + .04f, floor + 12.4f, floor + 13.2f, 0, .02f, RealPen.FRONT);
            }
            if (ring > RealShapes.RIM + .5) pen.flat(T.LASTRICO, 0xffe8e2d4, x, z, floor + 10, false);
        }
        if (up == 12 && ring > RealShapes.RIM) pen.flat(T.LASTRICO, 0xffffffff, x, z, floor + 12.3f, true);
    }

    // ------------------------------------------------------------------ columns
    private static void column(RealPen pen, BlockAndTintGetter level, BlockPos pos, BlockState state, String style) {
        double[] a = RealShapes.column(style, pos.getX(), pos.getZ());
        float cx = a == null ? pos.getX() + .5f : (float) a[0], cz = a == null ? pos.getZ() + .5f : (float) a[1], r = a == null ? .42f : (float) a[2], y = pos.getY();
        boolean foot = !level.getBlockState(pos.below()).is(state.getBlock()), head = !level.getBlockState(pos.above()).is(state.getBlock());
        int stone = a != null && a[2] < .6 ? 0xffb4b0ac : 0xfff2eee6;                                  // grey piperno outside, pale marble at the portico
        float low = y + (foot ? .32f : 0), high = y + 1 - (head ? .4f : 0);
        pen.drum(T.SCANALATO, stone, cx, cz, r, r, low, high);
        if (foot) { pen.drum(T.PIETRA, stone, cx, cz, r * 1.28f, r * 1.28f, y, y + .16f); pen.drum(T.PIETRA, stone, cx, cz, r * 1.28f, r, y + .16f, y + .32f); }
        if (head) { pen.drum(T.PIETRA, stone, cx, cz, r, r * 1.34f, high, high + .22f); pen.drum(T.PIETRA, stone, cx, cz, r * 1.4f, r * 1.4f, high + .22f, y + 1); }
    }
}
