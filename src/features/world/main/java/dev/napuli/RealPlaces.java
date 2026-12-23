package dev.napuli;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/**
 * Where the life of the city takes place on the real map: homes and workplaces inside real buildings, real shops, open air spots
 * and the big grounds built by hand. The table is made by RealPlanner, which walks to each place over the real blocks.
 */
final class RealPlaces {
    private RealPlaces() {}

    /**
     * Rooms of six metres set aside on one storey of a real building: (x, y, z) is the north-west corner at floor level (where the
     * feet are), door the way in, street the paving in front of the building, path the way from one to the other.
     */
    record Unit(String id, int x, int y, int z, int cols, int rows, int storey, long well, BlockPos door, BlockPos street, List<BlockPos> path) {
        int width() { return cols * 7 - 1; }
        int depth() { return rows * 7 - 1; }
        boolean contains(BlockPos p) { return p.getX() >= x && p.getX() < x + width() && p.getZ() >= z && p.getZ() < z + depth() && p.getY() >= y - 1 && p.getY() <= y + (storey == 0 ? 3 : 2); }
        BlockPos at(int dx, int dz) { return new BlockPos(x + dx, y, z + dz); }
    }
    /** a real shop: the paving outside, where customers stand and where the shopkeeper stands */
    record Shop(String id, String name, BlockPos street, BlockPos inside, BlockPos counter) {
        BlockPos entrance() { return street; }
        /** true for the counter itself, where one asks to be served */
        boolean served(BlockPos block) { return Math.abs(block.getY() - counter.getY()) <= 1 && block.distSqr(counter) <= 9; }
    }

    private static final class Table {
        static final Map<String, BlockPos> POINTS = new HashMap<>(), GROUNDS = new HashMap<>();
        static final Map<String, Unit> UNITS = new HashMap<>();
        static final Map<String, Shop> SHOPS = new HashMap<>();
        static final Long2ObjectOpenHashMap<List<Unit>> BY_WELL = new Long2ObjectOpenHashMap<>(), BY_CHUNK = new Long2ObjectOpenHashMap<>();
        static {
            var in = Boolean.getBoolean("napuli.planner") ? null : RealPlaces.class.getResourceAsStream("/data/napuli/real_map/luoghi.json");
            if (in != null) try (var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                var root = JsonParser.parseReader(reader).getAsJsonObject();
                for (var e : root.getAsJsonObject("points").entrySet()) POINTS.put(e.getKey(), pos(e.getValue().getAsJsonArray()));
                for (var e : root.getAsJsonObject("grounds").entrySet()) GROUNDS.put(e.getKey(), pos(e.getValue().getAsJsonArray()));
                for (var e : root.getAsJsonObject("shops").entrySet()) {
                    JsonObject s = e.getValue().getAsJsonObject();
                    SHOPS.put(e.getKey(), new Shop(e.getKey(), s.get("name").getAsString(), pos(s.getAsJsonArray("street")), pos(s.getAsJsonArray("inside")), pos(s.getAsJsonArray("counter"))));
                }
                for (var e : root.getAsJsonObject("units").entrySet()) {
                    JsonObject u = e.getValue().getAsJsonObject();
                    var at = pos(u.getAsJsonArray("at"));
                    var size = u.getAsJsonArray("size");
                    var well = u.getAsJsonArray("well");
                    var path = new ArrayList<BlockPos>();
                    for (var p : u.getAsJsonArray("path")) path.add(pos(p.getAsJsonArray()));
                    var unit = new Unit(e.getKey(), at.getX(), at.getY(), at.getZ(), size.get(0).getAsInt(), size.get(1).getAsInt(), u.get("storey").getAsInt(),
                            key(well.get(0).getAsInt(), well.get(1).getAsInt()), pos(u.getAsJsonArray("door")), path.getFirst(), List.copyOf(path));
                    UNITS.put(unit.id(), unit);
                    BY_WELL.computeIfAbsent(unit.well(), k -> new ArrayList<>()).add(unit);
                    // by chunk: the rooms and the whole way up to them
                    var chunks = new java.util.HashSet<Long>();
                    for (int cx = unit.x() - 2 >> 4; cx <= unit.x() + unit.width() + 1 >> 4; cx++) for (int cz = unit.z() - 2 >> 4; cz <= unit.z() + unit.depth() + 1 >> 4; cz++) chunks.add(ChunkPos.pack(cx, cz));
                    for (var p : unit.path()) for (int dx = -6; dx <= 6; dx += 6) for (int dz = -6; dz <= 6; dz += 6) chunks.add(ChunkPos.pack(p.getX() + dx >> 4, p.getZ() + dz >> 4));
                    for (long chunk : chunks) BY_CHUNK.computeIfAbsent(chunk, k -> new ArrayList<>()).add(unit);
                }
            } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        }
    }
    private static BlockPos pos(JsonArray a) { return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()); }
    /** buildings are recognised by the corner of their stair well, which does not depend on the order of the table of buildings */
    static long key(int stairX, int stairZ) { return (long) stairX << 32 | stairZ & 0xffffffffL; }

    // while the planner runs there is no table yet: everything is at the origin
    private static final boolean PLANNING = Boolean.getBoolean("napuli.planner");
    static BlockPos point(String id) { return PLANNING ? BlockPos.ZERO : found(Table.POINTS.get(id), id); }
    static Unit unit(String id) { return PLANNING ? new Unit(id, 0, 0, 0, 3, 2, 0, 0, new BlockPos(3, 0, -1), BlockPos.ZERO, List.of(BlockPos.ZERO)) : found(Table.UNITS.get(id), id); }
    static Iterable<Shop> businesses() { return Table.SHOPS.values(); }
    static Shop shop(String id) { return PLANNING ? new Shop(id, id, BlockPos.ZERO, BlockPos.ZERO, BlockPos.ZERO) : found(Table.SHOPS.get(id), id); }
    /** where the corner of a ground built by hand ended up */
    static BlockPos ground(String id) { return PLANNING ? BlockPos.ZERO : found(Table.GROUNDS.get(id), id); }
    static boolean hasPoint(String id) { return Table.POINTS.containsKey(id); }
    static boolean hasGround(String id) { return Table.GROUNDS.containsKey(id); }
    static List<Unit> units(long well) { return Table.BY_WELL.getOrDefault(well, List.of()); }
    /** the units in this chunk, or whose stairs are here */
    static List<Unit> near(BlockPos p) { return near(p.getX() >> 4, p.getZ() >> 4); }
    static List<Unit> near(int chunkX, int chunkZ) { return Table.BY_CHUNK.getOrDefault(ChunkPos.pack(chunkX, chunkZ), List.of()); }
    static Iterable<Unit> units() { return Table.UNITS.values(); }
    private static <T> T found(T value, String id) {
        if (value == null) throw new IllegalStateException("Missing place on the real map: " + id);
        return value;
    }
}
