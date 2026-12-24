package dev.napuli;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/**
 * The real plan of Naples, one cell per metre: ground material, height above the sea, building, façade role.
 * Built by tools/real-map from OpenStreetMap (c) OpenStreetMap contributors, ODbL 1.0, and the laser survey of the
 * Citta Metropolitana di Napoli, CC BY-SA 4.0. Origin: Piazza del Plebiscito. Tiles of 1024 m are read when first needed.
 */
final class RealMap {
    static final int PLAZA = 0, SEA = 1, ROAD = 2, SIDEWALK = 3, BASOLI = 4, STEPS = 5, GRASS = 6, PARK_PATH = 7, TRAM = 8,
            CROSSING = 9, LINE = 10, QUAY = 11, ROCK = 12, SAND = 13, BALLAST = 14, PITCH = 15, TRACK = 16, POOL = 17;
    /** façade roles of an outline cell */
    static final int PIER = 1, WINDOW = 2, CORNER = 3, DOOR = 4, SHOP = 5;
    /** uses of a building */
    static final int HOME = 0, OFFICE = 1, SCHOOL = 2, HOSPITAL = 3, HOTEL = 4, CHURCH = 5, WAREHOUSE = 6, MUSEUM = 7, STATION = 8, GARAGE = 9, STORE = 10;
    /**
     * way up: none; a six metre stair well whose north-west corner is (stairX, stairZ); LADDER + 0..3 = a ladder on the wall to
     * the north, east, south, west. Churches: ALTAR + 0..3 = the altar is at (stairX, stairZ) and the entrance lies on that side.
     */
    static final int NO_STAIR = 0, STAIR = 1, LADDER = 2, ALTAR = 6;

    record Building(int base, int height, int levels, int colour, int kind, String style, String name, int use, int stairX, int stairZ, int way) {
        boolean ladder() { return way >= LADDER && way < ALTAR; }
    }
    record Item(String kind, int x, int z, int facing, String text) {}

    private static final int SIZE = 1024, CELLS = SIZE * SIZE;
    /** a tile takes about twelve megabytes: a tenth of the memory of the game at most */
    private static final int KEEP = (int) Math.clamp(Runtime.getRuntime().maxMemory() / 10 / (12L << 20), 14, 72);
    /** who opens tiles and for how long, for the measuring tour */
    private static final boolean WATCH = Boolean.getBoolean("napuli.realtest");
    final int x0, z0, width, depth;
    private final int columns;
    /** a tile is handed over whole from the thread that read it to the others */
    private final java.util.concurrent.atomic.AtomicReferenceArray<Tile> grid;
    private final Set<String> present = new HashSet<>();
    private final Building[] buildings;
    private final Object[] locks;
    private volatile int clock;

    private static final class Tile {
        static final Tile SEA_ONLY = new Tile();
        byte[] surface, low, high, idLow, idHigh, wall, inner, roof;
        int[] palette;
        final Int2ObjectOpenHashMap<List<Item>> items = new Int2ObjectOpenHashMap<>(), shops = new Int2ObjectOpenHashMap<>();
        RealFacades.Lines lines;
        int used;
    }

    private static final class Holder { static final RealMap MAP = new RealMap(); }
    static RealMap get() { return Holder.MAP; }

    private RealMap() {
        try (var json = new InputStreamReader(new GZIPInputStream(open("city.gz")), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(json).getAsJsonObject();
            var area = root.getAsJsonArray("area");
            x0 = n(area, 0); z0 = n(area, 1); width = n(area, 2); depth = n(area, 3);
            columns = width / SIZE;
            grid = new java.util.concurrent.atomic.AtomicReferenceArray<>(columns * (depth / SIZE));
            locks = new Object[grid.length()];
            for (int i = 0; i < locks.length; i++) locks[i] = new Object();
            for (var t : root.getAsJsonArray("tiles")) present.add(t.getAsString());
            var list = root.getAsJsonArray("buildings");
            buildings = new Building[list.size() + 1];
            for (int i = 0; i < list.size(); i++) {
                JsonArray b = list.get(i).getAsJsonArray();
                buildings[i + 1] = new Building(n(b, 0), n(b, 1), n(b, 2), n(b, 3), n(b, 4), b.get(5).getAsString().intern(), b.get(6).getAsString(), n(b, 7), n(b, 8), n(b, 9), n(b, 10));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read the real map of Naples", e);
        }
    }

    private static int n(JsonArray a, int i) { return a.get(i).getAsInt(); }

    private static java.io.InputStream open(String name) {
        var in = RealMap.class.getResourceAsStream("/data/napuli/real_map/" + name);
        if (in == null) throw new IllegalStateException("Missing real map file " + name);
        return in;
    }

    private Tile tile(int x, int z) {
        int i = (z - z0 >> 10) * columns + (x - x0 >> 10);
        var t = grid.get(i);
        if (t == null) return load(i);
        // written only once between two loads, so that the threads do not fight for it
        int now = clock;
        if (t.used != now) t.used = now;
        return t;
    }

    // ------------------------------------------------------------------ opened before anybody needs them
    private static final java.util.concurrent.ThreadPoolExecutor AHEAD = new java.util.concurrent.ThreadPoolExecutor(1, 1, 30, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>(), r -> {
        var thread = new Thread(r, "napuli-map"); thread.setDaemon(true); thread.setPriority(Thread.MIN_PRIORITY + 1); return thread;
    });
    static { AHEAD.allowCoreThreadTimeOut(true); }
    private final Set<Integer> asked = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** the plan is read while the menu is still on the screen */
    static void warm() { AHEAD.execute(() -> get().ahead(0, 0, 700)); }
    /** opens the tiles around a place in the background */
    void ahead(double x, double z, int radius) {
        for (int a = (int) x - radius >> 10; a <= (int) x + radius >> 10; a++) for (int b = (int) z - radius >> 10; b <= (int) z + radius >> 10; b++) {
            if (!inside(a << 10, b << 10)) continue;
            int i = (b - (z0 >> 10)) * columns + a - (x0 >> 10);
            var t = grid.get(i);
            if (t != null) t.used = clock;
            else if (asked.add(i)) AHEAD.execute(() -> { try { load(i); } finally { asked.remove(i); } });
        }
    }

    /** decoding takes a moment; the tile used longest ago is dropped, readers keep their own reference to it */
    private Tile load(int i) {
        long began = System.nanoTime();
        Tile t;
        synchronized (locks[i]) {
            // A different tile can evict this one between two reads of the grid.
            t = grid.get(i);
            if (t != null) return t;
            t = read(i);
            if (t == Tile.SEA_ONLY) grid.set(i, t);
            else keep(i, t);
        }
        if (WATCH && t != Tile.SEA_ONLY) watch(i, began);
        return t;
    }
    private void watch(int i, long began) {
        String thread = Thread.currentThread().getName();
        var by = new StringBuilder();
        if (thread.startsWith("Server") || thread.startsWith("Render")) StackWalker.getInstance().walk(s -> s.filter(f -> !f.getClassName().endsWith("RealMap")).limit(7).toList()).forEach(f -> by.append(" < ").append(f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1)).append('.').append(f.getMethodName()).append(':').append(f.getLineNumber()));
        Napuli.LOGGER.info("[MAPPA] {} opens {} {} in {} ms{}", thread, (x0 >> 10) + i % columns, (z0 >> 10) + i / columns, (System.nanoTime() - began) / 1_000_000, by);
    }
    private synchronized void keep(int i, Tile t) {
        int loaded = 0, oldest = -1;
        for (int k = 0; k < grid.length(); k++) if (k != i && grid.get(k) != null && grid.get(k) != Tile.SEA_ONLY) {
            loaded++;
            if (oldest < 0 || grid.get(k).used < grid.get(oldest).used) oldest = k;
        }
        if (loaded >= KEEP) grid.set(oldest, null);
        t.used = ++clock;
        grid.set(i, t);
    }
    private Tile read(int i) {
        int tx = (x0 >> 10) + i % columns, tz = (z0 >> 10) + i / columns;
        if (!present.contains(tx + "_" + tz)) return Tile.SEA_ONLY;
        var t = new Tile();
        try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(open("t_" + tx + "_" + tz + ".gz"), 1 << 16), 1 << 16))) {
            if (in.readInt() != 0x4e415033) throw new IllegalStateException("Unknown real map format");
            var json = JsonParser.parseString(new String(in.readNBytes(in.readInt()), StandardCharsets.UTF_8)).getAsJsonObject();
            for (var e : json.getAsJsonArray("furniture")) put(t.items, item(e.getAsJsonArray()));
            for (var e : json.getAsJsonArray("shops")) put(t.shops, streetFront(item(e.getAsJsonArray())));
            t.palette = new int[in.readInt()];
            for (int k = 0; k < t.palette.length; k++) t.palette[k] = in.readInt();
            for (int k = in.readInt(); k > 0; k--) {
                int x = (tx << 10) + in.readUnsignedShort(), z = (tz << 10) + in.readUnsignedShort();
                put(t.items, new Item("chioma", x, z, in.readUnsignedByte(), ""));
            }
            t.surface = in.readNBytes(CELLS); t.low = in.readNBytes(CELLS); t.high = in.readNBytes(CELLS); t.idLow = in.readNBytes(CELLS);
            t.idHigh = in.readNBytes(CELLS); t.wall = in.readNBytes(CELLS); t.inner = in.readNBytes(CELLS); t.roof = in.readNBytes(CELLS);
            var grades = GRADES.tile(tx, tz);
            if (grades != null) for (int entry : grades) {
                int cell = entry >> 10, height = entry & 1023;
                t.low[cell] = (byte) height;
                t.high[cell] = (byte) (height >> 8);
            }
            lanes(t, tx, tz);
            if (tx == -1 && tz == -1) {
                // Missing street entrances on two footprints with a ladder but no front door.
                t.wall[at(-279,-479)] = DOOR;
                t.wall[at(-245,-416)] = DOOR | (2 << 4);
                // Open a second front where the mapped door only serves an internal courtyard.
                t.wall[at(-215,-443)] = DOOR | (3 << 4);
                t.wall[at(-219,-429)] = DOOR | (3 << 4);
                t.wall[at(-118,-411)] = DOOR | (1 << 4);
                t.wall[at(-196,-372)] = DOOR;
                // Preserve ground-floor circulation from the stair to the street.
                hall(t, -198, -366, "EENNNNN");
                hall(t, -46, -360, "EEEEEEEEEESSS");
                hall(t, -166, -504, "SSSSS");
                hall(t, -36, -414, "SEEEEEEEEEE");
            }
            t.lines = new RealFacades.Lines(in, tx << 10, tz << 10, t.palette, (x, z) -> { int c = at(x, z); return (t.wall[c] & 15) == 0 ? 0 : t.palette[t.idLow[c] & 255 | (t.idHigh[c] & 255) << 8]; });
        } catch (IOException e) { throw new UncheckedIOException(e); }
        if (RealGrounds.plots(tx << 10, tz << 10, (tx << 10) + 1023, (tz << 10) + 1023)) level(t, tx << 10, tz << 10);
        return t;
    }

    /** clears the plots of the grounds built by hand: buildings that stood there go entirely */
    private static void level(Tile t, int ox, int oz) {
        var gone = new HashSet<Integer>();
        int empty = -1;
        for (int k = 0; k < t.palette.length; k++) if (t.palette[k] == 0) empty = k;
        for (int x = ox; x < ox + SIZE; x++) for (int z = oz; z < oz + SIZE; z++) if (RealGrounds.plot(x, z)) {
            int i = at(x, z), id = t.palette[t.idLow[i] & 255 | (t.idHigh[i] & 255) << 8], ground = RealGrounds.level(x, z, 0);
            if (id != 0) gone.add(id);
            t.low[i] = (byte) ground; t.high[i] = (byte) (ground >> 8);
            if (t.surface[i] == SEA || t.surface[i] == POOL || t.surface[i] == STEPS) t.surface[i] = SIDEWALK;
        }
        if (!gone.isEmpty() && empty >= 0) for (int i = 0; i < CELLS; i++) if (gone.contains(t.palette[t.idLow[i] & 255 | (t.idHigh[i] & 255) << 8])) {
            t.idLow[i] = (byte) empty; t.idHigh[i] = (byte) (empty >> 8);
            t.wall[i] = t.inner[i] = t.roof[i] = 0;
            t.surface[i] = SIDEWALK;
            t.lines.drop(i);
        }
        for (var all : List.of(t.items, t.shops)) for (var list : all.values()) list.removeIf(item -> RealGrounds.plot(item.x, item.z));
    }

    private static void hall(Tile tile, int x, int z, String steps) {
        for (int i = 0; i < steps.length(); i++) {
            switch (steps.charAt(i)) {
                case 'E' -> x++;
                case 'N' -> z--;
                case 'S' -> z++;
                default -> throw new IllegalArgumentException(steps);
            }
            int cell = at(x,z);
            if (tile.wall[cell] == 0) tile.wall[cell] = 16;
        }
    }

    /** Sparse road corrections from tools/real-map/audit.mjs, sorted by cell within each tile. */
    private static final class Edits {
        private final Int2ObjectOpenHashMap<int[]> tiles = new Int2ObjectOpenHashMap<>();
        Edits(String name) {
            try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(open(name))))) {
                for (int n = in.readInt(); n > 0; n--) {
                    int tx = in.readShort(), tz = in.readShort();
                    var entries = new int[in.readInt()];
                    for (int i = 0; i < entries.length; i++) entries[i] = in.readInt();
                    tiles.put(tx << 16 | tz & 0xffff, entries);
                }
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }
        int[] tile(int tx, int tz) { return tiles.get(tx << 16 | tz & 0xffff); }
    }

    private static final Edits GRADES = new Edits("pendenze.gz"), LANES = new Edits("corsie.gz");

    /** Reindex moved furniture before the chunks are drawn, including moves across a chunk boundary. */
    private static void lanes(Tile t, int tx, int tz) {
        var edits = LANES.tile(tx,tz);
        if (edits == null) return;
        var moved = new ArrayList<Item>();
        for (int entry : edits) {
            int cell = entry >>> 8, code = entry & 255;
            if (code >= 128) {
                t.surface[cell] = (byte) (code & 127);
                continue;
            }
            int x = (tx << 10) + (cell & 1023), z = (tz << 10) + (cell >> 10);
            var items = t.items.get((cell >> 14) << 6 | (cell & 1023) >> 4);
            if (items == null) continue;
            items.removeIf(item -> {
                if (item.x != x || item.z != z || item.kind.equals("targa_via")) return false;
                // Displacement in an 11 x 11 square. Its centre suppresses a redundant obstacle.
                if (code != 60) moved.add(new Item(item.kind, x + code / 11 - 5, z + code % 11 - 5, item.facing, item.text));
                return true;
            });
        }
        for (var item : moved) put(t.items,item);
    }

    static int roadHeight(int x, int z, int original) {
        var entries = GRADES.tile(x >> 10, z >> 10);
        if (entries == null) return original;
        int cell = at(x, z);
        int i = java.util.Arrays.binarySearch(entries, cell << 10);
        if (i < 0) i = -i - 1;
        return i < entries.length && entries[i] >> 10 == cell ? entries[i] & 1023 : original;
    }

    private static Item item(JsonArray f) {
        return new Item(f.get(0).getAsString(), n(f, 1), n(f, 2), n(f, 3), f.get(4).getAsString());
    }

    // Three POIs snapped to enclosed courtyards. Use the street side of the same building.
    private static Item streetFront(Item shop) {
        if (shop.x == -33 && shop.z == -407) return new Item(shop.kind, -33, -415, 0, shop.text);
        if (shop.x == -35 && shop.z == -388) return new Item(shop.kind, -35, -378, 2, shop.text);
        if (shop.x == -25 && shop.z == -483) return new Item(shop.kind, -28, -474, 2, shop.text);
        return shop;
    }

    private static void put(Int2ObjectOpenHashMap<List<Item>> to, Item item) { to.computeIfAbsent((item.z >> 4 & 63) << 6 | item.x >> 4 & 63, k -> new ArrayList<>()).add(item); }

    boolean inside(int x, int z) { return x >= x0 && z >= z0 && x < x0 + width && z < z0 + depth; }
    static int at(int x, int z) { return (z & 1023) << 10 | x & 1023; }

    int surface(int x, int z) {
        if (!inside(x, z)) return SEA;
        int added = RealGrounds.access(x, z);
        if (added >= 0) return added;
        var t = tile(x, z);
        return t.surface == null ? SEA : t.surface[at(x, z)];
    }
    int ground(int x, int z) {
        if (!inside(x, z)) return 0;
        var t = tile(x, z);
        if (t.surface == null) return 0;
        int i = at(x, z);
        return t.low[i] & 255 | (t.high[i] & 255) << 8;
    }
    int buildingId(int x, int z) {
        if (!inside(x, z)) return 0;
        var t = tile(x, z);
        if (t.surface == null) return 0;
        int i = at(x, z);
        return t.palette[t.idLow[i] & 255 | (t.idHigh[i] & 255) << 8];
    }
    Building building(int x, int z) { return buildings[buildingId(x, z)]; }
    Building byId(int id) { return buildings[id]; }
    private int wallByte(int x, int z) {
        if (!inside(x, z)) return 0;
        var t = tile(x, z);
        return t.surface == null ? 0 : t.wall[at(x, z)] & 255;
    }
    int wall(int x, int z) { return wallByte(x, z) & 15; }
    int facing(int x, int z) { return wallByte(x, z) >> 4; }
    /** part of the way from the front door to the stairs, kept clear on the ground floor */
    boolean hall(int x, int z) { return wallByte(x, z) == 16; }
    /** cells from the nearest outer wall, 1 on the wall itself, 15 at most */
    int inner(int x, int z) {
        if (!inside(x, z)) return 0;
        var t = tile(x, z);
        return t.surface == null ? 0 : t.inner[at(x, z)];
    }
    /** laser-measured roof in metres above the base of the building; 0 where the building has one flat height */
    int roof(int x, int z) {
        if (!inside(x, z)) return 0;
        var t = tile(x, z);
        return t.surface == null ? 0 : t.roof[at(x, z)] & 255;
    }
    /** metres above the sea of whatever stands here: a measured roof, or the street */
    int castleTop(int x, int z) { int r = roof(x, z); return r == 0 ? ground(x, z) : building(x, z).base() + r; }

    List<Item> items(int chunkX, int chunkZ) { return list(chunkX, chunkZ, false); }
    /** real shops, by the paving cell in front of their door: kind = category, text = name on the sign */
    List<Item> shops(int chunkX, int chunkZ) { return list(chunkX, chunkZ, true); }
    private List<Item> list(int cx, int cz, boolean shops) {
        if (!inside(cx << 4, cz << 4)) return List.of();
        var t = tile(cx << 4, cz << 4);
        return (shops ? t.shops : t.items).getOrDefault((cz & 63) << 6 | cx & 63, List.of());
    }
    /** the façade lines of the tile around this point; null at sea */
    RealFacades.Lines lines(int x, int z) { return inside(x, z) ? tile(x, z).lines : null; }
    /** the places the mod knows by their coordinates, see tools/citta/altezze.mjs */
    static final class Known {
        static final Int2ObjectOpenHashMap<Short> HEIGHTS = new Int2ObjectOpenHashMap<>();
        static {
            try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(open("altezze.gz"))))) {
                for (int i = in.readInt(); i > 0; i--) { int x = in.readShort(), z = in.readShort(), h = in.readUnsignedShort(); if (!RealGrounds.plot(x, z)) HEIGHTS.put(x << 16 | z & 0xffff, Short.valueOf((short) h)); }
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }
    }
    /** like ground, for lists of places all over the city: opens a tile only when the place is not in the list of the known ones */
    int street(int x, int z) {
        var known = Known.HEIGHTS.get(x << 16 | z & 0xffff);
        return known != null ? known & 0xffff : ground(x, z);
    }
    private static final class Outline {
        static final byte[] TOPS;
        static { try (var in = new GZIPInputStream(open("sagoma.gz"))) { TOPS = in.readAllBytes(); } catch (IOException e) { throw new UncheckedIOException(e); } }
    }
    /** metres above the sea of the highest thing within sixteen metres, for what is seen from far away: opens no tile */
    int outline(int x, int z) {
        if (!inside(x, z)) return 0;
        int i = ((z - z0 >> 4) * (width >> 4) + (x - x0 >> 4)) * 2;
        return (Outline.TOPS[i] & 255) << 8 | Outline.TOPS[i + 1] & 255;
    }
    int buildingCount() { return buildings.length - 1; }
}
