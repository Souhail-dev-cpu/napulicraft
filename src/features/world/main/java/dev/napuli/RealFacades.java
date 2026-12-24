package dev.napuli;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.io.DataInputStream;
import java.io.IOException;

/**
 * The façades of the 1:1 map. Walls are straight lines taken from the real plan, whatever their angle; each line is cut into
 * pieces of about one metre, and each piece belongs to the nearest outline cell of its building. The blocks in those cells only
 * collide and stop the light: RealFacadeModel draws the wall, the windows and the mouldings on the line itself.
 * Everything here is a function of the position, so server and client always agree.
 */
final class RealFacades {
    private RealFacades() {}

    static final int SEA = RealNaplesGenerator.SEA;
    /** shop categories in the order used by tools/real-map/uses.mjs */
    static final String[] CATS = {"bar", "pizzeria", "ristorante", "friggitoria", "alimentari", "farmacia", "ufficio", "abbigliamento", "tabacchi", "barbiere", "elettronica", "libreria", "officina", "fiori", "bottega"};
    /** holes on the ground floor: the front door, a shop (SHOP + category), then those invented for the empty bays */
    static final int DOOR = 1, SHOP = 16, SHUTTER = 2, GRATE = 3, BASSO = 4, ARCH = 5;
    /** the arch of an androne: on the street, with its great doors open, and on the courtyard */
    static final int ANDRONE = 6, CORTILE = 7;

    /** one straight wall; the street is on the side of (nx, nz); s runs from (x, z) along (dx, dz) */
    static final class Front {
        final int id, corners, units, bays;
        final float x, z, dx, dz, nx, nz, length, step, bay;
        final int[] kind;
        private int crest = -1;
        final float[] at, half;

        private Front(int id, float x, float z, float x2, float z2, int corners, int[] kind, float[] at, float[] half) {
            this.id = id; this.x = x; this.z = z; this.corners = corners; this.kind = kind; this.at = at; this.half = half;
            length = (float) Math.hypot(x2 - x, z2 - z);
            dx = (x2 - x) / length; dz = (z2 - z) / length; nx = dz; nz = -dx;
            units = Math.max(1, Math.round(length)); step = length / units;
            bays = length < 2.3f ? 0 : Math.max(1, Math.round(length / 3.5f)); bay = length / Math.max(1, bays);
        }
        /** a line that belongs to no building */
        static Front free(float x1, float z1, float x2, float z2) { return new Front(0, x1, z1, x2, z2, 0, new int[0], new float[0], new float[0]); }
        /** the part of the line inside a cell, or null */
        float[] through(int cx, int cz) {
            float a = 0, b = length;
            for (int k = 0; k < 2; k++) {
                float o = k == 0 ? x - cx : z - cz, v = k == 0 ? dx : dz;
                if (Math.abs(v) < 1e-5f) { if (o < 0 || o > 1) return null; continue; }
                float p = -o / v, q = (1 - o) / v;
                a = Math.max(a, Math.min(p, q)); b = Math.min(b, Math.max(p, q));
            }
            return b - a > .01f ? new float[] {a, b} : null;
        }
        float x(float s, float d) { return x + dx * s + nx * d; }
        float z(float s, float d) { return z + dz * s + nz * d; }
        float centre(int b) { return (b + .5f) * bay; }
        /** a church front is one straight screen: the height most of its roof reaches */
        private int crest(RealMap map) {
            if (crest >= 0) return crest;
            int[] h = new int[Math.min(64, units)];
            for (int i = 0; i < h.length; i++) { float s = (i + .5f) * length / h.length; int x = floor(x(s, -1.6f)), z = floor(z(s, -1.6f)); h[i] = map.buildingId(x, z) == id ? map.roof(x, z) : 0; }
            java.util.Arrays.sort(h);
            return crest = h[h.length * 3 / 4];
        }
        boolean startCorner() { return (corners & 1) != 0; }
        boolean endCorner() { return (corners & 2) != 0; }
    }

    /** the lines of one tile, found by cell */
    static final class Lines {
        private final Front[] fronts;
        private final Int2IntOpenHashMap head = new Int2IntOpenHashMap();
        private int[] front = new int[4096], unit = new int[4096], next = new int[4096];
        private int count;

        Lines(DataInputStream in, int ox, int oz, int[] palette, java.util.function.IntBinaryOperator wallOf) throws IOException {
            fronts = new Front[in.readInt()];
            for (int i = 0; i < fronts.length; i++) {
                int id = palette[in.readUnsignedShort()];
                float x1 = ox + in.readShort() / 16f, z1 = oz + in.readShort() / 16f, x2 = ox + in.readShort() / 16f, z2 = oz + in.readShort() / 16f;
                int corners = in.readUnsignedByte(), n = in.readUnsignedByte();
                int[] kind = new int[n]; float[] at = new float[n], half = new float[n];
                for (int k = 0; k < n; k++) { kind[k] = in.readUnsignedByte(); at[k] = in.readUnsignedShort() / 16f; half[k] = in.readUnsignedByte() / 16f; }
                var arches = Androni.arches(x1, z1, id);
                if (!arches.isEmpty()) {
                    int m = n + arches.size();
                    kind = java.util.Arrays.copyOf(kind, m); at = java.util.Arrays.copyOf(at, m); half = java.util.Arrays.copyOf(half, m);
                    for (int k = n; k < m; k++) { var arch = arches.get(k - n); kind[k] = arch.street() ? ANDRONE : CORTILE; at[k] = arch.at(); half[k] = arch.half(); }
                }
                var f = fronts[i] = new Front(id, x1, z1, x2, z2, corners, kind, at, half);
                for (int u = 0; u < f.units; u++) claim(f, i, u, ox, oz, wallOf);
            }
        }

        /** the outline cell that carries this metre of wall: the closest one within two cells */
        private void claim(Front f, int i, int u, int ox, int oz, java.util.function.IntBinaryOperator wallOf) {
            float s = (u + .5f) * f.step, px = f.x(s, -.5f), pz = f.z(s, -.5f), best = 5;
            int cx = (int) Math.floor(px), cz = (int) Math.floor(pz), cell = -1;
            if (cx < ox || cz < oz || cx >= ox + 1024 || cz >= oz + 1024) return;
            for (int k = 0; k < 25; k++) {
                int x = cx + NEAR[k * 2], z = cz + NEAR[k * 2 + 1];
                float u1 = x + .5f - px, v1 = z + .5f - pz;
                if (u1 * u1 + v1 * v1 > best * best + .01f || x < ox || z < oz || x >= ox + 1024 || z >= oz + 1024 || wallOf.applyAsInt(x, z) != f.id) continue;
                float d = (float) Math.hypot(u1, v1);
                if (d < best || d == best && before(x, z, ox, oz, cell)) { best = d; cell = (z - oz) << 10 | x - ox; }
            }
            if (cell < 0) return;
            if (++count >= front.length) { int n = front.length * 2; front = java.util.Arrays.copyOf(front, n); unit = java.util.Arrays.copyOf(unit, n); next = java.util.Arrays.copyOf(next, n); }
            front[count] = i; unit[count] = u; next[count] = head.put(cell, count);
        }

        /** of two cells equally far the western one, then the northern one, as it always was */
        private static boolean before(int x, int z, int ox, int oz, int cell) { int a = x - ox, b = cell & 1023; return cell < 0 || a < b || a == b && z - oz < cell >> 10; }
        private static final int[] NEAR = java.util.stream.IntStream.range(0, 25).boxed().sorted(java.util.Comparator.comparingInt(k -> (k / 5 - 2) * (k / 5 - 2) + (k % 5 - 2) * (k % 5 - 2))).flatMapToInt(k -> java.util.stream.IntStream.of(k / 5 - 2, k % 5 - 2)).toArray();

        void drop(int cell) { head.remove(cell); }
        int first(int cell) { return head.get(cell); }
        int next(int piece) { return next[piece]; }
        Front front(int piece) { return fronts[front[piece]]; }
        int unit(int piece) { return unit[piece]; }
    }

    // ------------------------------------------------------------------ what a building looks like
    enum Look { POPOLARE, NOBILE, LIBERTY, MODERNO, CHIESA, CAPANNONE, REALE }

    static Look look(RealMap.Building b, int id, float x, float z) {
        if (b.kind() == 1) return Look.CHIESA;
        if (b.style().equals("reale") || b.style().equals("carlo")) return Look.REALE;
        int h = RealNaplesGenerator.hash(id, 11, 5) % 100;
        if (b.height() < 13 && (b.use() == RealMap.WAREHOUSE || b.use() == RealMap.GARAGE || b.use() == RealMap.STORE)) return Look.CAPANNONE;
        if (b.height() > 33) return Look.MODERNO;
        boolean old = x > -1250 && x < 1950 && z > -3100 && z < 950 && !(x < -600 && z < -300), hill = x > -3000 && x <= 0 && z > -2300 && z < 1000;
        if (old) return b.height() >= 15 && h < 38 || b.use() == RealMap.MUSEUM || b.use() == RealMap.HOTEL ? Look.NOBILE : h > 90 && b.height() > 18 ? Look.MODERNO : Look.POPOLARE;
        if (hill) return h < 42 ? Look.LIBERTY : h < 52 ? Look.POPOLARE : Look.MODERNO;
        return b.levels() <= 3 ? h < 60 ? Look.POPOLARE : Look.MODERNO : h < 88 ? Look.MODERNO : Look.POPOLARE;
    }

    /** y of the paving outside, at a point of the wall */
    static int street(RealMap map, Front f, float s) { return RealNaplesGenerator.street(map, floor(f.x(s, .9f)), floor(f.z(s, .9f))); }
    static int floor(float v) { return (int) Math.floor(v); }

    /** y of the lowest paving around an outline cell: the wall starts right above it */
    static int low(RealMap map, RealMap.Building b, int id, int x, int z) {
        int low = SEA + b.base();
        for (int k = 0; k < 4; k++) { var d = RealNaplesGenerator.dir(k); int nx = x + d.getStepX(), nz = z + d.getStepZ(); if (map.buildingId(nx, nz) != id) low = Math.min(low, RealNaplesGenerator.street(map, nx, nz)); }
        return low;
    }

    /** y of the roof block of a building at a cell */
    static int top(RealMap map, RealMap.Building b, int x, int z) {
        int measured = map.roof(x, z);
        if (b.kind() == 1 && measured > 0 && map.wall(x, z) != 0) {
            var lines = map.lines(x, z);
            int p = lines == null ? 0 : lines.first(RealMap.at(x, z)), crest = p == 0 ? 0 : lines.front(p).crest(map);
            if (crest > 0) measured = crest;
        }
        int gf = RealNaplesGenerator.groundFloor(b);
        return SEA + b.base() + (measured > 0 ? Math.max(measured, gf + 1) : b.height());
    }

    /** how high the next building covers this wall; far below the ground when nothing stands there */
    static int covered(RealMap map, Front f, float s) {
        int x = floor(f.x(s, .8f)), z = floor(f.z(s, .8f)), id = map.buildingId(x, z);
        if (id == 0 || id == f.id) return -999;
        var b = map.byId(id);
        return !RealLandmarks.plainFront(b) ? -999 : top(map, b, x, z) + (b.kind() == 2 ? -999 : 0);
    }

    // ------------------------------------------------------------------ windows above the ground floor
    static final int NONE = 0, WINDOW = 1, FRENCH = 2, BALCONY = 3, TALL = 4;

    static int storeys(RealMap.Building b, int top) { return Math.max(0, (top - SEA - b.base() - RealNaplesGenerator.groundFloor(b) - 1 + 1) / 4); }
    /** y of the floor surface of a storey above the ground floor */
    static int level(RealMap.Building b, int storey) { return SEA + b.base() + RealNaplesGenerator.groundFloor(b) + 1 + 4 * storey; }

    /** what opens in this bay on this storey */
    static int window(RealMap map, Front f, RealMap.Building b, Look look, int bay, int storey, int top) {
        if (bay < 0 || bay >= f.bays || storey < 0) return NONE;
        float s = f.centre(bay);
        int y = level(b, storey);
        if (look == Look.CHIESA) return storey == (top - SEA - b.base() > 18 ? 1 : 0) && top - y > 7 && f.length > 5 && f.kind.length == 0 && covered(map, f, s) < y ? TALL : NONE;
        if (look == Look.REALE) return (storey == 1 || storey == 4) && y + 5 < top && f.length > 4 && covered(map, f, s) < y ? BALCONY : NONE;   // two storeys of ten metres each
        if (y + 3 > top + 1 || covered(map, f, s) >= y) return NONE;
        int h = RealNaplesGenerator.hash(f.id, bay, storey), over = y - street(map, f, s) - 1;
        if (over < 2) return over < -1 ? NONE : WINDOW;
        boolean tight = f.bay < 2.5f;
        return switch (look) {
            case NOBILE -> storey == 0 ? BALCONY : storey == 1 ? (bay + f.id) % 2 == 0 ? BALCONY : FRENCH : WINDOW;
            case LIBERTY -> bay % 3 == 1 || storey == 0 ? BALCONY : WINDOW;
            case MODERNO -> b.use() == RealMap.OFFICE || b.use() == RealMap.SCHOOL || b.use() == RealMap.HOSPITAL ? WINDOW : (bay + f.id % 3) % 3 == 0 ? WINDOW : BALCONY;
            case CAPANNONE -> WINDOW;
            default -> b.use() == RealMap.SCHOOL || b.use() == RealMap.HOSPITAL ? WINDOW : tight ? FRENCH : RealNaplesGenerator.hash(f.id, bay, 77) % 4 == 0 ? h % 5 == 0 ? FRENCH : WINDOW : BALCONY;
        };
    }

    /** half width, sill above the floor, height */
    static float half(Look look, int type) { return look == Look.REALE ? 1 : type == TALL ? .9f : look == Look.MODERNO ? type == BALCONY ? .85f : .75f : look == Look.CAPANNONE ? 1.1f : look == Look.NOBILE ? .62f : .55f; }
    static float sill(Look look, int type) { return type == WINDOW ? look == Look.CAPANNONE ? 1.5f : .95f : type == TALL ? .6f : 0; }
    static float height(Look look, int type) { return look == Look.REALE ? 4.3f : type == TALL ? 5f : type == WINDOW ? look == Look.MODERNO ? 1.4f : look == Look.CAPANNONE ? .9f : 1.6f : look == Look.NOBILE ? 2.55f : 2.35f; }

    /** what fills a ground-floor bay that has neither a real shop nor a door */
    static int ground(RealMap map, Front f, RealMap.Building b, Look look, int bay, int top) {
        if (bay < 0 || bay >= f.bays || look == Look.CHIESA) return NONE;
        float s = f.centre(bay);
        int street = street(map, f, s), ceiling = SEA + b.base() + Math.min(b.height(), RealNaplesGenerator.groundFloor(b)) + 1;
        if (covered(map, f, s) >= street + 1 || ceiling - street - 1 < 3 || street + 4 > top) return NONE;
        for (int i = 0; i < f.kind.length; i++) if (Math.abs(f.at[i] - s) < f.half[i] + (f.kind[i] == DOOR ? 1.5f : 1.2f)) return NONE;
        boolean yard = map.surface(floor(f.x(s, 1)), floor(f.z(s, 1))) == RealMap.GRASS;
        int h = RealNaplesGenerator.hash(f.id, bay, 999) % 100;
        if (look == Look.CAPANNONE) return h < 45 && f.bay > 2.8f ? SHUTTER : NONE;
        if (look == Look.REALE) return f.length > 6 ? ARCH : NONE;
        if (look == Look.NOBILE || yard || f.bay < 2.7f || b.use() != RealMap.HOME) return GRATE;
        return h < 46 ? SHUTTER : h < 72 ? BASSO : GRATE;
    }
    static float groundHalf(int type) { return type == ARCH ? 1.25f : type == SHUTTER ? 1.15f : type == BASSO ? .75f : .5f; }
    static float groundSill(int type) { return type == GRATE ? 1.15f : 0; }
    static float groundHeight(int type) { return type == ARCH ? 6.4f : type == SHUTTER ? 2.5f : type == BASSO ? 2.3f : 1.3f; }
    static float shopHeight(RealMap.Building b, int floor) { return Math.min(2.75f, level(b, 0) - floor - .35f); }
    static float doorHeight(Look look, int room) { return look == Look.CHIESA ? 4.4f : Math.min( look == Look.POPOLARE || look == Look.MODERNO || look == Look.CAPANNONE ? 2.75f : 3.4f, room - .45f); }
    /** as tall as the wall is open behind it */
    static float archHeight(int room) { return Math.min(3.3f, room - 1.05f); }
    static float doorHalf(Look look) { return look == Look.CHIESA ? 1.5f : look == Look.NOBILE || look == Look.REALE ? 1.35f : look == Look.LIBERTY ? 1.1f : .95f; }

    /** does daylight come in through this cell of the wall? */
    static boolean lit(RealMap map, int x, int y, int z) {
        var lines = map.lines(x, z);
        if (lines == null) return false;
        for (int p = lines.first(RealMap.at(x, z)); p != 0; p = lines.next(p)) {
            var f = lines.front(p);
            if (f.bays == 0) continue;
            float s = (lines.unit(p) + .5f) * f.step;
            int bay = Math.min(f.bays - 1, (int) (s / f.bay));
            if (Math.abs(f.centre(bay) - s) > .56f) continue;
            var b = map.byId(f.id);
            int top = top(map, b, x, z), storey = Math.floorDiv(y - level(b, 0), 4);
            var look = look(b, f.id, f.x, f.z);
            for (int q = Math.max(0, storey - 1); q <= storey; q++) {
                int type = window(map, f, b, look, bay, q, top), r = y - level(b, q);
                if (type != NONE && r >= floor(sill(look, type)) && r < sill(look, type) + height(look, type) - .2f) return true;
            }
        }
        return false;
    }

    /** where a sign hangs: the wall, the place along it, and the shop it belongs to (or -1) */
    record Spot(Front front, float s, int shop) {}
    static Spot spot(RealMap map, int x, int z, int nx, int nz) {
        var f = nearest(map, x, z, nx, nz);
        if (f == null) return null;
        float s = Math.clamp((x + .5f - f.x) * f.dx + (z + .5f - f.z) * f.dz, 0, f.length);
        int best = -1;
        for (int i = 0; i < f.kind.length; i++) if (f.kind[i] >= SHOP && (best < 0 || Math.abs(f.at[i] - s) < Math.abs(f.at[best] - s))) best = i;
        if (best < 0 && f.bays > 0) s = Math.clamp(Math.round(s / f.bay) * f.bay, Math.min(.85f, f.length / 2), Math.max(f.length - .85f, f.length / 2));   // plates hang between two windows
        return new Spot(f, s, best);
    }

    /** the wall nearest to a point, seen from the street: for signs that have to lie flat on it */
    static Front nearest(RealMap map, int x, int z, int nx, int nz) {
        Front best = null;
        float bd = 3.2f;
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
            var lines = map.lines(x + a, z + b);
            if (lines == null) continue;
            for (int p = lines.first(RealMap.at(x + a, z + b)); p != 0; p = lines.next(p)) {
                var f = lines.front(p);
                if (f.nx * nx + f.nz * nz < .45f) continue;
                float s = Math.clamp((x + .5f - f.x) * f.dx + (z + .5f - f.z) * f.dz, 0, f.length), d = (float) Math.hypot(f.x(s, 0) - x - .5f, f.z(s, 0) - z - .5f);
                if (d < bd) { bd = d; best = f; }
            }
        }
        return best;
    }
}
