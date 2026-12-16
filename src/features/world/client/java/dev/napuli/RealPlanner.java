package dev.napuli;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/**
 * Development tool (-Dnapuli.planner=true): reads tools/real-map/luoghi_richiesti.txt, finds every place on the generated
 * city, walks to it from the street, and writes data/napuli/real_map/luoghi.json.
 */
final class RealPlanner {
    private static final int SEA = RealNaplesGenerator.SEA;
    private final ServerLevel level;
    private final RealMap map = RealMap.get();
    private final RealWalk walk;
    private final JsonObject points = new JsonObject(), shops = new JsonObject(), units = new JsonObject(), grounds = new JsonObject();
    private final Set<String> taken = new HashSet<>();
    private final List<int[]> grown = new ArrayList<>();       // ground rectangles
    private final List<int[]> rooms = new ArrayList<>();       // x, y, z, width, depth of the units already chosen
    private final java.util.Map<Integer, List<BlockPos>> ways = new java.util.HashMap<>();       // by building: cells walked to reach them
    private boolean insideUnit(int a, int h, int c) { for (var r : rooms) if (h >= r[1] - 1 && h <= r[1] + 2 && a >= r[0] && a < r[0] + r[3] && c >= r[2] && c < r[2] + r[4]) return true; return false; }
    private int failed, tries;
    private final java.util.Map<String, Integer> tried = new java.util.HashMap<>();

    private RealPlanner(ServerLevel level) { this.level = level; walk = new RealWalk(level); }


    private static RealPlanner running;
    private final java.util.ArrayDeque<String[]> todo = new java.util.ArrayDeque<>();

    /** one place for each call, so that chunks can be unloaded in between; @return true when the table is written */
    static boolean step(ServerLevel level, Path request, Path out) throws IOException {
        if (running == null) {
            running = new RealPlanner(level);
            var lines = Files.readAllLines(request);
            for (var pass : List.of("terreno", "punto", "prato", "tetto", "negozio", "sala", "casa")) for (var line : lines) {
                var w = line.trim().split("\\s+");
                if (w.length >= 4 && w[0].equals(pass)) running.todo.add(w);
            }
        }
        if (level.getChunkSource().getLoadedChunksCount() > 5200) return false;       // let the old ones go first
        if (!running.todo.isEmpty()) { running.place(running.todo.poll()); if (running.todo.size() % 40 == 0) Napuli.LOGGER.info("[REALTEST] PLANNER still {}", running.todo.size()); return false; }
        var root = new JsonObject();
        root.add("points", running.points); root.add("shops", running.shops); root.add("units", running.units); root.add("grounds", running.grounds);
        Files.writeString(out, new GsonBuilder().create().toJson(root).replace("},\"", "},\n\"").replace("],\"", "],\n\""));
        Napuli.LOGGER.info("[REALTEST] PLANNER points {} shops {} units {} grounds {} failed {}", running.points.size(), running.shops.size(), running.units.size(), running.grounds.size(), running.failed);
        return true;
    }

    private void place(String[] w) {
        String kind = w[0], id = w[1];
        int x = Integer.parseInt(w[2]), z = Integer.parseInt(w[3]);
        String option = w.length > 4 ? w[4] : "";
        tries = 0;
        boolean ok = switch (kind) {
            case "terreno" -> ground(id, x, z, Integer.parseInt(w[4]), Integer.parseInt(w[5]));
            case "punto" -> point(id, x, z, option);
            case "prato" -> meadow(id, x, z, Integer.parseInt(option));
            case "tetto" -> roof(id, x, z);
            case "negozio" -> shop(id, x, z, option);
            default -> unit(id, x, z, Integer.parseInt(option), kind.equals("sala"));
        };
        if (!ok && tries == 8 && tried.merge(id, 8, Integer::sum) < 96) { todo.addFirst(w); return; }
        if (!ok) { failed++; Napuli.LOGGER.warn("[REALTEST] PLANNER no place for {}", String.join(" ", w)); }
    }

    private static JsonArray json(BlockPos p) { var a = new JsonArray(); a.add(p.getX()); a.add(p.getY()); a.add(p.getZ()); return a; }
    private static JsonArray json(int... v) { var a = new JsonArray(); for (int i : v) a.add(i); return a; }

    // ------------------------------------------------------------------ open air
    private boolean paved(int x, int z) {
        return switch (map.surface(x, z)) { case RealMap.PLAZA, RealMap.SIDEWALK, RealMap.BASOLI, RealMap.PARK_PATH, RealMap.QUAY -> true; default -> false; };
    }
    private int floor(int x, int z) { return RealNaplesGenerator.street(map, x, z); }
    private boolean inGrounds(int x, int z) { for (var g : grown) if (x >= g[0] - 14 && z >= g[1] - 14 && x < g[0] + g[2] + 14 && z < g[1] + g[3] + 14) return true; return false; }
    private boolean open(int x, int z) {
        if (map.buildingId(x, z) != 0 && !map.building(x, z).style().equals("galleria")) return false;
        int y = floor(x, z) + 1;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            level.getChunk(x + dx >> 4, z + dz >> 4);
            if (!NapoliResidentHomes.walkable(level, new BlockPos(x + dx, y, z + dz))) return false;
        }
        return true;
    }
    private boolean point(String id, int x, int z, String option) {
        for (int r = 0; r < 90; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz += Math.abs(dx) == r ? 1 : 2 * r) {
            int a = x + dx, b = z + dz;
            boolean gallery = option.equals("galleria");
            if (gallery ? map.building(a, b) == null || !map.building(a, b).style().equals("galleria") : map.buildingId(a, b) != 0 || !paved(a, b)) continue;
            if (option.equals("acqua") && !sea(a, b)) continue;
            if (inGrounds(a, b) || taken.contains(a + "," + b) || !open(a, b)) continue;
            for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) taken.add(a + i + "," + (b + j));
            points.add(id, json(a, floor(a, b) + 1, b));
            return true;
        }
        return false;
    }
    private boolean sea(int x, int z) {
        for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) if (map.surface(x + dx, z + dz) == RealMap.SEA && map.buildingId(x + dx, z + dz) == 0) return map.ground(x, z) <= 5;
        return false;
    }
    private boolean meadow(String id, int x, int z, int size) {
        int h = size / 2;
        for (int r = 0; r < 160; r++) for (int dx = -r; dx <= r; dx++) cell:for (int dz = -r; dz <= r; dz += Math.abs(dx) == r ? 1 : 2 * r) {
            int a = x + dx, b = z + dz, y = map.ground(a, b);
            for (int i = -h; i <= h; i++) for (int j = -h; j <= h; j++)
                if (map.surface(a + i, b + j) != RealMap.GRASS || map.buildingId(a + i, b + j) != 0 || Math.abs(map.ground(a + i, b + j) - y) > (size > 5 ? 1 : 2) || taken.contains(a + i + "," + (b + j))) continue cell;
            level.getChunk(a >> 4, b >> 4);
            for (int i = -h; i <= h; i++) for (int j = -h; j <= h; j++) taken.add(a + i + "," + (b + j));
            points.add(id, json(a, SEA + y + 1, b));
            return true;
        }
        return false;
    }
    private boolean roof(String id, int x, int z) {
        for (int r = 0; r < 200; r++) for (int dx = -r; dx <= r; dx++) cell:for (int dz = -r; dz <= r; dz += Math.abs(dx) == r ? 1 : 2 * r) {
            int a = x + dx, c = z + dz, i = map.buildingId(a, c);
            var b = map.byId(i);
            if (i == 0 || b.kind() != 0 || b.height() < 14 || !b.style().isEmpty() || RealRoofs.pitched(map, b, a, c)) continue;
            int y = RealFacades.top(map, b, a, c);
            for (int u = -2; u <= 10; u++) for (int v = -2; v <= 2; v++)
                if (map.buildingId(a + u, c + v) != i || map.wall(a + u, c + v) != 0 || RealFacades.top(map, b, a + u, c + v) != y || RealRoofs.pitched(map, b, a + u, c + v)) continue cell;
            for (int u = -1; u <= 9; u++) { level.getChunk(a + u >> 4, c >> 4); if (!NapoliResidentHomes.walkable(level, new BlockPos(a + u, y + 1, c))) continue cell; }
            points.add(id, json(a, y + 1, c));
            points.add(id + "_segno", json(a + 8, y + 1, c));
            return true;
        }
        return false;
    }

    /** a flat plot without buildings for a ground built by hand, as level as possible */
    private boolean ground(String id, int x, int z, int w, int d) {
        boolean small = w < 10;
        double best = 1e9;
        int[] found = null;
        for (int dx = -420; dx <= 420; dx += 6) for (int dz = -420; dz <= 420; dz += 6) {
            int a = x + dx, b = z + dz, cells = 0, built = 0, bad = 0, low = 999, high = -1, sum = 0;
            for (int i = -2; i < w + 2; i += small ? 1 : 4) for (int j = -2; j < d + 2; j += small ? 1 : 4) {
                cells++;
                int s = map.surface(a + i, b + j), g = map.ground(a + i, b + j);
                if (map.buildingId(a + i, b + j) != 0) built++;
                else if (s == RealMap.SEA) bad += 30;
                else if (s == RealMap.ROAD || s == RealMap.TRAM || s == RealMap.CROSSING || s == RealMap.LINE || s == RealMap.BALLAST) bad++;
                low = Math.min(low, g); high = Math.max(high, g); sum += g;
            }
            if (small && (built > 0 || bad > 0)) continue;
            double score = built * 9.0 + bad * 1.5 + (high - low) * cells * .12 + Math.hypot(dx, dz) * cells * .0012;
            if (score < best) { best = score; found = new int[] {a, b, Math.round((float) sum / cells), built, high - low}; }
        }
        if (found == null) return false;
        Napuli.LOGGER.info("[REALTEST] PLANNER ground {} at {} score {}", id, Arrays.toString(found), best);
        grown.add(new int[] {found[0], found[1], w, d});
        grounds.add(id, json(found[0], SEA + (small ? map.ground(found[0] + w / 2, found[1] + d) : found[2]) + 1, found[1]));
        return true;
    }

    // ------------------------------------------------------------------ shops
    private boolean shop(String id, int x, int z, String kinds) {
        var wanted = Arrays.asList(kinds.split(","));
        var near = new ArrayList<RealMap.Item>();
        for (int cx = (x >> 4) - 40; cx <= (x >> 4) + 40; cx++) for (int cz = (z >> 4) - 40; cz <= (z >> 4) + 40; cz++)
            for (var s : map.shops(cx, cz)) if (kinds.equals("tutti") || wanted.contains(s.kind())) near.add(s);
        near.sort(Comparator.comparingDouble(s -> Math.hypot(s.x() - x, s.z() - z)));
        for (var s : near.subList(0, Math.min(60, near.size()))) {
            if (taken.contains("shop" + s.x() + "," + s.z()) || inGrounds(s.x(), s.z())) continue;
            var d = RealNaplesGenerator.dir(s.facing());
            int inX = s.x() - d.getStepX(), inZ = s.z() - d.getStepZ(), house = map.buildingId(inX, inZ), y = SEA + map.ground(s.x(), s.z()) + 1;
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) level.getChunk((s.x() >> 4) + i, (s.z() >> 4) + j);
            BlockPos street = null;
            for (int e = 0; e < 4 && street == null; e++) { var p = new BlockPos(s.x() + d.getStepX() * e, SEA + map.ground(s.x() + d.getStepX() * e, s.z() + d.getStepZ() * e) + 1, s.z() + d.getStepZ() * e); if (map.buildingId(p.getX(), p.getZ()) == 0 && NapoliResidentHomes.walkable(level, p)) street = p; }
            if (street == null || house == 0) continue;
            int sx = -d.getStepZ(), sz = d.getStepX();
            RealWalk.Area area = (a, h, b) -> Math.abs(h - y) <= 1 && (map.buildingId(a, b) == house || map.buildingId(a, b) == 0) && Math.abs((a - s.x()) * sx + (b - s.z()) * sz) <= 3 && depth(s, d, a, b) >= -4 && depth(s, d, a, b) <= 8;
            // customers stop two or three steps inside; the shopkeeper stands as deep as one can get
            var in = walk.path(street, area, (a, h, b) -> map.buildingId(a, b) == house && map.wall(a, b) == 0 && depth(s, d, a, b) >= 3 && walkable(a, h, b), 4000);
            if (in.isEmpty()) continue;
            List<BlockPos> behind = List.of();
            for (int e = 8; e >= 4 && behind.isEmpty(); e--) { int deep = e; behind = walk.path(in.getLast(), area, (a, h, b) -> map.buildingId(a, b) == house && map.wall(a, b) == 0 && depth(s, d, a, b) == deep && walkable(a, h, b) && Math.abs(a - in.getLast().getX()) + Math.abs(b - in.getLast().getZ()) >= 2, 4000); }
            if (behind.isEmpty()) continue;
            taken.add("shop" + s.x() + "," + s.z());
            var o = new JsonObject();
            o.addProperty("name", s.text()); o.add("street", json(street)); o.add("inside", json(in.getLast())); o.add("counter", json(behind.getLast()));
            shops.add(id, o);
            return true;
        }
        return false;
    }
    private static int depth(RealMap.Item s, Direction d, int x, int z) { return -((x - s.x()) * d.getStepX() + (z - s.z()) * d.getStepZ()); }
    private boolean walkable(int x, int y, int z) { return NapoliResidentHomes.walkable(level, new BlockPos(x, y, z)); }

    // ------------------------------------------------------------------ rooms in real buildings
    private boolean unit(String id, int x, int z, int storey, boolean wide) {
        var seen = new HashSet<Integer>();
        int skip = tried.getOrDefault(id, 0), met = 0;
        for (int r = 0; r < 420; r += 4) for (int dx = -r; dx <= r; dx += 4) for (int dz = -r; dz <= r; dz += Math.abs(dx) == r || r == 0 ? 4 : 2 * r) {
            int house = map.buildingId(x + dx, z + dz);
            if (house == 0 || !seen.add(house)) continue;
            var b = map.byId(house);
            if (b.way() != RealMap.STAIR || b.kind() != 0 || !b.style().isEmpty() || b.use() == RealMap.GARAGE || b.use() == RealMap.STATION || inGrounds(x + dx, z + dz)) continue;
            for (int[] size : wide ? new int[][] {{3, 2}} : new int[][] {{3, 2}, {2, 3}})
                for (int i = -6; i <= 6; i++) for (int j = -6; j <= 6; j++)
                    for (int s = storey; s <= (storey == 0 ? wide ? 0 : 1 : 3); s++)
                        if (fits(b, house, i, j, size[0], size[1], s)) {
                            if (met++ < skip) continue;
                            if (tries == 8) return false;
                            tries++;
                            if (add(id, b, house, i, j, size[0], size[1], s)) return true;
                            break;
                        }
        }
        return false;
    }
    private boolean fits(RealMap.Building b, int house, int i, int j, int cols, int rows, int storey) {
        if (i <= 0 && i + cols > 0 && j <= 0 && j + rows > 0) return false;                      // the stairs are there
        int x = b.stairX() + i * 7, z = b.stairZ() + j * 7, gf = RealNaplesGenerator.groundFloor(b), floor = SEA + b.base() + (storey == 0 ? 0 : gf + 4 * (storey - 1));
        if (storey == 0 && gf < 5) return false;
        for (int[] c : new int[][] {{0, 0}, {cols * 7 - 2, 0}, {0, rows * 7 - 2}, {cols * 7 - 2, rows * 7 - 2}}) if (map.buildingId(x + c[0], z + c[1]) != house) return false;
        for (int u = 0; u < cols; u++) for (int v = 0; v < rows; v++) if (taken.contains(b.stairX() + "/" + b.stairZ() + "/" + (i + u) + "/" + (j + v) + "/" + storey)) return false;
        for (int u = 0; u < cols * 7 - 1; u++) for (int v = 0; v < rows * 7 - 1; v++) {
            int a = x + u, c = z + v;
            if (map.buildingId(a, c) != house || map.wall(a, c) != 0 || storey == 0 && map.hall(a, c) || RealFacades.top(map, b, a, c) < floor + 4) return false;
        }
        if (storey == 0) for (int cx = x - 10 >> 4; cx <= x + cols * 7 + 10 >> 4; cx++) for (int cz = z - 10 >> 4; cz <= z + rows * 7 + 10 >> 4; cz++)
            for (var s : map.shops(cx, cz)) {
                var d = RealNaplesGenerator.dir(s.facing());
                int ax = Math.min(s.x() - d.getStepX() * 9, s.x()) - Math.abs(d.getStepZ()) * 4, bx = Math.max(s.x() - d.getStepX() * 9, s.x()) + Math.abs(d.getStepZ()) * 4;
                int az = Math.min(s.z() - d.getStepZ() * 9, s.z()) - Math.abs(d.getStepX()) * 4, bz = Math.max(s.z() - d.getStepZ() * 9, s.z()) + Math.abs(d.getStepX()) * 4;
                if (ax <= x + cols * 7 && bx >= x - 1 && az <= z + rows * 7 && bz >= z - 1) return false;
            }
        return true;
    }
    private boolean add(String id, RealMap.Building b, int house, int i, int j, int cols, int rows, int storey) {
        int x = b.stairX() + i * 7, z = b.stairZ() + j * 7, gf = RealNaplesGenerator.groundFloor(b), y = SEA + b.base() + (storey == 0 ? 0 : gf + 4 * (storey - 1)) + 1, w = cols * 7 - 1, d = rows * 7 - 1;
        // nobody goes home through the rooms of somebody else
        for (var p : ways.getOrDefault(house, List.of())) if (p.getY() >= y - 1 && p.getY() <= y + 2 && p.getX() >= x - 1 && p.getX() <= x + w && p.getZ() >= z - 1 && p.getZ() <= z + d) return false;
        var doors = new ArrayList<BlockPos>();
        for (int a = x - 45; a < x + w + 45; a++) for (int c = z - 45; c < z + d + 45; c++) if (map.buildingId(a, c) == house && map.wall(a, c) == RealMap.DOOR) {
            var f = RealNaplesGenerator.dir(map.facing(a, c));
            for (int e = 1; e < 4; e++) {
                int p = a + f.getStepX() * e, q = c + f.getStepZ() * e;
                if (map.buildingId(p, q) != 0) break;
                level.getChunk(p >> 4, q >> 4);
                if (walkable(p, SEA + map.ground(p, q) + 1, q)) { doors.add(new BlockPos(p, SEA + map.ground(p, q) + 1, q)); break; }
            }
        }
        if (doors.isEmpty()) return false;
        for (int a = x - 45 >> 4; a <= x + w + 45 >> 4; a++) for (int c = z - 45 >> 4; c <= z + d + 45 >> 4; c++) level.getChunk(a, c);
        for (var start : doors.subList(0, Math.min(6, doors.size()))) {
            // the ring of doorways around the six rooms
            var way = walk.path(start, (a, h, c) -> (map.buildingId(a, c) == house || Math.abs(a - start.getX()) + Math.abs(c - start.getZ()) <= 4 && map.buildingId(a, c) == 0)
                            && !(h >= y - 1 && h <= y + 2 && a >= x && a < x + w && c >= z && c < z + d) && !insideUnit(a, h, c),
                    (a, h, c) -> h == y && (a == x - 1 || a == x + w) && c >= z && c < z + d && Math.floorMod(c - z, 7) == 2 || h == y && (c == z - 1 || c == z + d) && a >= x && a < x + w && Math.floorMod(a - x, 7) == 3, 60000);
            if (way.isEmpty() || way.size() > 170) continue;
            var door = way.getLast();
            var o = new JsonObject();
            o.add("at", json(x, y, z)); o.add("size", json(cols, rows)); o.addProperty("storey", storey); o.add("well", json(b.stairX(), b.stairZ())); o.add("door", json(door));
            var path = new JsonArray();
            for (int k = 0; k < way.size(); k++) {
                boolean turn = k == 0 || k == way.size() - 1 || k % 5 == 0;
                if (turn) path.add(json(way.get(k)));
            }
            o.add("path", path);
            units.add(id, o);
            rooms.add(new int[] {x, y, z, w, d});
            ways.computeIfAbsent(house, k -> new ArrayList<>()).addAll(way);
            for (int u = 0; u < cols; u++) for (int v = 0; v < rows; v++) taken.add(b.stairX() + "/" + b.stairZ() + "/" + (i + u) + "/" + (j + v) + "/" + storey);
            return true;
        }
        return false;
    }
}
