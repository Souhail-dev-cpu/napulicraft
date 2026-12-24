package dev.napuli;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * The androni: the vaulted passages between the street and the closed courtyards of the palazzi. The real plan does not have them,
 * so tools/citta/androni.mjs finds every courtyard one cannot walk out of and draws its way through the houses; here it is built.
 */
final class Androni {
    private Androni() {}
    private static final int SEA = RealNaplesGenerator.SEA;

    /** x, z: the cells along the middle, from the courtyard to the street; y: their floor as metres above the sea; wide: 1 for three metres, 0 for one */
    record Passage(int[] x, int[] z, int[] y, int[] dir, int wide, int yard, int street) {
        int length() { return x.length; }
        /** where the feet are, i = -1 is the courtyard and i = length the street */
        BlockPos at(int i) {
            int k = Math.clamp(i, 0, length() - 1), d = i - k;
            var way = RealNaplesGenerator.dir(dir[k]);
            return new BlockPos(x[k] + way.getStepX() * d, SEA + (i < 0 ? yard : i >= length() ? street : y[k]) + 1, z[k] + way.getStepZ() * d);
        }
    }
    /** an arch on a façade: how far along it, how wide, and whether it is the street side with the great doors */
    record Arch(float at, float half, boolean street) {}

    private static final List<Passage> ALL = new ArrayList<>();
    private static final Map<String, List<Arch>> ARCHES = new HashMap<>();
    /** what the passages do to a cell: 3 floor, 2 side wall, 1 kept free; then how near the middle, the passage and the place along it */
    private static final Int2IntOpenHashMap CELLS = new Int2IntOpenHashMap();
    /** the courtyard cell in front of a passage */
    private static final Int2IntOpenHashMap MOUTHS = new Int2IntOpenHashMap();
    /** a closed courtyard: the ground it lies in and how many cells it has */
    private record Yard(int x1, int z1, int x2, int z2, int cells) {}
    private static final Map<Long, List<Yard>> YARDS = new HashMap<>();

    private static int key(int x, int z) { return (x + 8192) << 14 | z + 8192; }

    static {
        MOUTHS.defaultReturnValue(-1);
        try (var in = new InputStreamReader(Objects.requireNonNull(Androni.class.getResourceAsStream("/data/napuli/androni.json")), StandardCharsets.UTF_8)) {
            for (var e : JsonParser.parseReader(in).getAsJsonArray()) add(e.getAsJsonArray());
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static void add(JsonArray a) {
        String way = a.get(4).getAsString(), steps = a.get(5).getAsString();
        int n = way.length(), yard = a.get(2).getAsInt(), wide = a.get(3).getAsInt(), px = a.get(0).getAsInt(), pz = a.get(1).getAsInt(), h = yard, me = ALL.size();
        int[] x = new int[n], z = new int[n], y = new int[n], dir = new int[n];
        for (int i = 0; i < n; i++) {
            dir[i] = "NESW".indexOf(way.charAt(i));
            if (i > 0) { px += RealNaplesGenerator.dir(dir[i]).getStepX(); pz += RealNaplesGenerator.dir(dir[i]).getStepZ(); }
            h += "-=+".indexOf(steps.charAt(i)) - 1;
            x[i] = px; z[i] = pz; y[i] = h;
        }
        var p = new Passage(x, z, y, dir, wide, yard, h);
        ALL.add(p);
        var mouth = p.at(-1);
        MOUTHS.put(key(mouth.getX(), mouth.getZ()), me);
        var b = a.get(8).getAsJsonArray();
        var ground = new Yard(b.get(0).getAsInt(), b.get(1).getAsInt(), b.get(2).getAsInt(), b.get(3).getAsInt(), b.get(4).getAsInt());
        for (int cx = ground.x1 >> 4; cx <= ground.x2 >> 4; cx++) for (int cz = ground.z1 >> 4; cz <= ground.z2 >> 4; cz++) YARDS.computeIfAbsent(ChunkPos.pack(cx, cz), k -> new ArrayList<>()).add(ground);
        for (int end = 6; end < 8; end++) {
            var f = a.get(end).getAsJsonArray();
            ARCHES.computeIfAbsent(f.get(0).getAsInt() + " " + f.get(1).getAsInt() + " " + f.get(3).getAsInt(), k -> new ArrayList<>()).add(new Arch(f.get(2).getAsInt() / 16f, wide == 1 ? 1.25f : .7f, end == 7));
        }
        for (int i = 0; i < n; i++) for (int u = -wide - 2; u <= wide + 2; u++) for (int v = -wide - 2; v <= wide + 2; v++) {
            int far = Math.max(Math.abs(u), Math.abs(v)), value = (far <= wide ? 3 : far == wide + 1 ? 2 : 1) << 26 | 31 - u * u - v * v << 21 | me << 7 | i, k = key(x[i] + u, z[i] + v);
            if (value >> 21 > CELLS.get(k) >> 21) CELLS.put(k, value);
        }
    }

    static List<Passage> all() { return ALL; }
    /** the arches on the façade of this building that starts here */
    static List<Arch> arches(float x, float z, int id) { return ARCHES.getOrDefault(Math.round(x * 16) + " " + Math.round(z * 16) + " " + id, List.of()); }
    /** no furniture here: the passage, its walls and the metre beside them */
    static boolean near(int x, int z) { return CELLS.containsKey(key(x, z)); }
    /** on the way to somebody's door */
    static boolean way(int x, int z) { return Ways.CELLS.contains(key(x, z)); }
    static boolean inside(int x, int z) { return CELLS.get(key(x, z)) >> 26 == 3; }

    // ------------------------------------------------------------------ building
    static void build(RealNaplesGenerator.Canvas c) {
        var map = RealMap.get();
        for (int x = c.x1; x < c.x1 + 16; x++) for (int z = c.z1; z < c.z1 + 16; z++) {
            int v = CELLS.get(key(x, z));
            if (v == 0) continue;
            var b = map.building(x, z);
            if (b == null || b.kind() != 0 || !b.style().isEmpty()) continue;
            var p = ALL.get(v >> 7 & 0x3fff);
            int kind = v >> 26, i = v & 127, near = 31 - (v >> 21 & 31), y = SEA + p.y[i], base = SEA + b.base(), ceiling = base + RealNaplesGenerator.groundFloor(b);
            var at = new BlockPos(x, y + 1, z);
            if (c.get(x, base + 1, z).getBlock() instanceof LadderBlock || RealPlaces.near(at).stream().anyMatch(unit -> unit.storey() == 0 && unit.contains(at))) continue;
            // a passage far below the ground floor runs under it, any other takes its whole height
            int top = y + 4 < base ? y + 4 : ceiling - 1;
            if (kind == 3) floor(c, map, p, i, near, x, z, y, top, base);
            else if (map.wall(x, z) == 0 && !map.hall(x, z) && !RealInteriors.behindDoor(map, x, z) && !way(x, z)) {
                if (kind == 2) wall(c, map, b, x, z, y, top, base);
            }
        }
    }

    /** the cells people cross on the ground floor to get to a home or a workplace */
    private static final class Ways {
        static final it.unimi.dsi.fastutil.ints.IntOpenHashSet CELLS = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
        static {
            for (var unit : RealPlaces.units()) for (int k = 1; k < unit.path().size(); k++) {
                BlockPos a = unit.path().get(k - 1), b = unit.path().get(k);
                int n = Math.max(1, Math.max(Math.abs(b.getX() - a.getX()), Math.abs(b.getZ() - a.getZ())));
                int x = a.getX(), z = a.getZ();
                CELLS.add(key(x, z));
                for (int e = 1; e <= n; e++) {
                    // never only corner to corner: one cannot walk that way
                    int nx = Math.round(a.getX() + (b.getX() - a.getX()) * (float) e / n), nz = Math.round(a.getZ() + (b.getZ() - a.getZ()) * (float) e / n);
                    CELLS.add(key(nx, z)); CELLS.add(key(x, nz)); CELLS.add(key(nx, nz));
                    x = nx; z = nz;
                }
            }
        }
    }

    private static void floor(RealNaplesGenerator.Canvas c, RealMap map, Passage p, int i, int near, int x, int z, int y, int top, int base) {
        int before = i == 0 ? p.yard : p.y[i - 1], after = i == p.length() - 1 ? p.street : p.y[i + 1], h = p.y[i], wall = map.wall(x, z), last = p.length() - 1;
        c.fill(x, Math.min(y, base), y - 1, z, RealGround.MARMO);
        c.set(x, y, z, h > before ? step(p.dir[i]) : h > after ? step(p.dir[Math.min(last, i + 1)] + 2 & 3) : RealGround.BASOLI);
        // the outer walls stay where they are drawn, with a hole; the walls between two houses go away
        int id = map.buildingId(x, z);
        boolean front = wall != 0 && (i <= 3 && id == map.buildingId(p.x[0], p.z[0]) || last - i <= 3 && id == map.buildingId(p.x[last], p.z[last]));
        c.fill(x, y + 1, top, z, front ? RealFacadeBlock.WAY : RealInteriors.AIR);
        if (i == 0 && h < before && after >= h && wall != 0) c.set(x, y + 1, z, RealGround.half(RealGround.MARMO));
        if (front || i == 0 || i == last) return;
        boolean straight = p.dir[i] == p.dir[i - 1] && p.dir[i] == p.dir[i + 1];
        if (near == 0 && i % 7 == 3) c.set(x, top, z, RealDecor.get("plafoniera"));
        // the shoulders of the vault
        if (near == 1 && straight && top >= y + 4 && h == before && h == after)
            c.set(x, top, z, RealNaplesGenerator.s("smooth_quartz_stairs").setValue(StairBlock.FACING, Direction.getApproximateNearest(x - p.x[i], 0, z - p.z[i])).setValue(StairBlock.HALF, Half.TOP));
    }
    private static BlockState step(int dir) { return RealDecor.get("scala_di_marmo").setValue(BlockStateProperties.HORIZONTAL_FACING, RealNaplesGenerator.dir(dir)); }

    /** the side walls; where the rooms have their doors and the floor is level, a door leads into the passage as well */
    private static void wall(RealNaplesGenerator.Canvas c, RealMap map, RealMap.Building b, int x, int z, int y, int top, int base) {
        if (top < base) return;
        boolean door = y == base && RealInteriors.doorLine(b, map.buildingId(x, z), x, z);
        for (int h = base + 1; h <= top; h++) c.set(x, h, z, door && h <= base + 2 ? RealInteriors.AIR : RealGround.PARETE);
    }

    // ------------------------------------------------------------------ cities made before the androni
    static final AttachmentType<Boolean> BUILT = AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("androni"));

    static void done(net.minecraft.world.level.chunk.ChunkAccess chunk) { chunk.setAttached(BUILT, true); }

    /** opens the passages and clears the doorways of a chunk that already existed; what players built elsewhere is not touched */
    static boolean renew(net.minecraft.world.level.chunk.ChunkAccess chunk) {
        if (chunk.getAttachedOrElse(BUILT, false)) return false;
        var c = new RealNaplesGenerator.Canvas(chunk);
        RealInteriors.clearDoorways(c);
        build(c);
        done(chunk);
        return true;
    }
    static void register() {
        ServerChunkEvents.CHUNK_LOAD.register((city, chunk, fresh) -> { if (city.dimension() == RealNaples.LEVEL) renew(chunk); });
    }

    // ------------------------------------------------------------------ finding the way out
    /** the way from a closed courtyard to the open street, through one or more passages; empty when one already stands in the open */
    static List<BlockPos> out(BlockPos from) {
        var map = RealMap.get();
        var way = new ArrayList<BlockPos>();
        int x = from.getX(), z = from.getZ();
        for (int turn = 0; turn < 4; turn++) {
            int cell = CELLS.get(key(x, z)), found = -1, start = 0;
            if (cell >> 26 == 3 && map.buildingId(x, z) != 0) { found = cell >> 7 & 0x3fff; start = cell & 127; }
            else {
                var steps = yard(map, x, z);
                if (steps == null) return way;
                way.addAll(steps);
                var end = steps.getLast();
                found = MOUTHS.get(key(end.getX(), end.getZ()));
            }
            var p = ALL.get(found);
            for (int i = start; i < p.length(); i++) if (i == start || i == p.length() - 1 || p.dir[i] != p.dir[i + 1] || i % 8 == 0) way.add(p.at(i));
            var end = p.at(p.length());
            way.add(end);
            x = end.getX(); z = end.getZ();
        }
        return way;
    }

    /** the walk inside a courtyard to the mouth of its passage; null on open ground */
    private static List<BlockPos> yard(RealMap map, int x, int z) {
        int cells = 0;
        for (var y : YARDS.getOrDefault(ChunkPos.pack(x >> 4, z >> 4), List.of())) if (x >= y.x1 && x <= y.x2 && z >= y.z1 && z <= y.z2) cells = Math.max(cells, y.cells);
        // asked for places all over the city: only those beside a closed courtyard need the map
        if (cells == 0 || map.buildingId(x, z) != 0) return null;
        var previous = new Long2LongOpenHashMap();
        var queue = new ArrayDeque<BlockPos>();
        var start = new BlockPos(x, SEA + map.ground(x, z) + 1, z);
        previous.put(start.asLong(), start.asLong());
        queue.add(start);
        while (!queue.isEmpty() && previous.size() <= cells) {
            var at = queue.remove();
            if (MOUTHS.get(key(at.getX(), at.getZ())) >= 0) {
                var steps = new ArrayList<BlockPos>();
                for (var q = at; ; q = BlockPos.of(previous.get(q.asLong()))) { steps.add(q); if (q.equals(start)) break; }
                java.util.Collections.reverse(steps);
                var some = new ArrayList<BlockPos>();
                for (int i = 0; i < steps.size(); i++) if (i % 6 == 0 || i == steps.size() - 1) some.add(steps.get(i));
                return some;
            }
            for (var d : Direction.Plane.HORIZONTAL) {
                int a = at.getX() + d.getStepX(), b = at.getZ() + d.getStepZ();
                if (!map.inside(a, b) || map.buildingId(a, b) != 0 || map.surface(a, b) == RealMap.SEA || map.surface(a, b) == RealMap.POOL) continue;
                var next = new BlockPos(a, SEA + map.ground(a, b) + 1, b);
                if (Math.abs(next.getY() - at.getY()) > 1 || previous.containsKey(next.asLong())) continue;
                previous.put(next.asLong(), at.asLong());
                queue.add(next);
            }
        }
        return null;
    }
}
