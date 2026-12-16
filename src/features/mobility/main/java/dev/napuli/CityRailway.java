package dev.napuli;

import dev.napuli.RealNaplesGenerator.Canvas;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;

/** Tunnels, stations, lifts and stop signs of the network, drawn together with the city. */
final class CityRailway {
    /** half side of the station hall, and where the lift stands from its middle */
    static final int HALL = 9, LIFT = 7;
    private static final double TUNNEL = 4.1, CURVE = 7.9;
    record Track(CityNetwork.Line line, Vec3 from, Vec3 to) {}
    private record Station(CityNetwork.Stop stop, List<CityNetwork.Line> lines) {}
    private record Level(int floor, List<Track> tracks, List<Vec3> curves, List<Station> halls) {}

    private static final class Index {
        static final Map<Long, List<Track>> TRACKS = new HashMap<>();
        static final Map<Long, List<Vec3>> CURVES = new HashMap<>();
        static final Map<Long, List<Station>> STATIONS = new HashMap<>();
        static {
            var seen = new HashSet<String>();
            for (var line : CityNetwork.lines()) {
                if (line.mode() != CityNetwork.Mode.METRO) continue;
                for (var f : CityNetwork.plan(line).frames()) {
                    if (f.from().distanceTo(f.to()) < .01 || !seen.add(line.id() + f.from() + f.to())) continue;
                    var track = new Track(line, f.from(), f.to());
                    chunks(Math.min(f.from().x, f.to().x) - 6, Math.min(f.from().z, f.to().z) - 6, Math.max(f.from().x, f.to().x) + 6, Math.max(f.from().z, f.to().z) + 6,
                            k -> TRACKS.computeIfAbsent(k, n -> new ArrayList<>()).add(track));
                    chunks(f.to().x - 9, f.to().z - 9, f.to().x + 9, f.to().z + 9, k -> CURVES.computeIfAbsent(k, n -> new ArrayList<>()).add(f.to()));
                }
            }
            for (var stop : CityNetwork.stops()) {
                var station = new Station(stop, CityNetwork.lines().stream().filter(l -> l.stops().contains(stop.id())).toList());
                if (station.lines().isEmpty()) continue;
                var at = stop.metro() ? stop.centre() : stop.curb();
                int reach = stop.metro() ? HALL + 3 : 4;
                var keys = new HashSet<Long>();
                chunks(at.getX() - reach, at.getZ() - reach, at.getX() + reach, at.getZ() + reach, keys::add);
                keys.add(ChunkPos.pack(stop.post().getX() >> 4, stop.post().getZ() >> 4));
                for (long k : keys) STATIONS.computeIfAbsent(k, n -> new ArrayList<>()).add(station);
            }
        }
        private static void chunks(double x1, double z1, double x2, double z2, java.util.function.LongConsumer each) {
            for (int x = (int) Math.floor(x1) >> 4; x <= (int) Math.floor(x2) >> 4; x++) for (int z = (int) Math.floor(z1) >> 4; z <= (int) Math.floor(z2) >> 4; z++) each.accept(ChunkPos.pack(x, z));
        }
    }

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), GLASS = Blocks.GLASS.defaultBlockState(), LAMP = Blocks.SEA_LANTERN.defaultBlockState();
    /** the art stations each have their own colour; Toledo is the blue one */
    private static final String[] COLOURS = {"orange", "green", "red", "cyan", "yellow", "purple", "lime", "magenta"};
    private static BlockState tiles(CityNetwork.Stop stop, int x, int y, int z, int floor) {
        if (stop.id().equals("toledo_metro")) return CityBlocks.vanilla(RealNaplesGenerator.hash(x, y, z) % 3 == 0 ? "light_blue_concrete" : y - floor > 3 ? "blue_concrete" : "cyan_concrete").defaultBlockState();
        if (y - floor == 3) return CityBlocks.vanilla(COLOURS[Math.floorMod(stop.id().hashCode(), COLOURS.length)] + "_concrete").defaultBlockState();
        return RealGround.MARMO;
    }

    static void place(Canvas c) {
        if (Boolean.getBoolean("napuli.planner")) return;
        long key = ChunkPos.pack(c.x1 >> 4, c.z1 >> 4);
        var tracks = Index.TRACKS.getOrDefault(key, List.of());
        var stations = Index.STATIONS.getOrDefault(key, List.of());
        if (!tracks.isEmpty() || stations.stream().anyMatch(s -> s.stop().metro()))
            for (var line : CityNetwork.lines()) {
                if (line.mode() != CityNetwork.Mode.METRO) continue;
                var own = new Level(line.level(), tracks.stream().filter(t -> t.line() == line).toList(),
                        Index.CURVES.getOrDefault(key, List.of()).stream().filter(p -> (int) p.y == line.level() + 1).toList(),
                        stations.stream().filter(s -> s.lines().contains(line)).toList());
                if (!own.tracks.isEmpty() || !own.halls.isEmpty()) dig(c, own);
            }
        for (var s : stations) {
            if (s.stop().metro()) lift(c, s);
            var lines = String.join(" ", s.lines().stream().filter(l -> l.mode() != CityNetwork.Mode.METRO).map(CityNetwork.Line::id).toList());
            if (!lines.isEmpty()) sign(c, "palina", s.stop().post(), s.stop().curb(), lines + " · " + s.stop().name());
        }
    }

    private static double distance(int x, int z, Vec3 a, Vec3 b) {
        double dx = b.x - a.x, dz = b.z - a.z, t = Math.clamp(((x + .5 - a.x) * dx + (z + .5 - a.z) * dz) / Math.max(.001, dx * dx + dz * dz), 0, 1);
        return Math.hypot(x + .5 - a.x - t * dx, z + .5 - a.z - t * dz);
    }

    private static void dig(Canvas c, Level l) {
        for (int x = c.x1; x < c.x1 + 16; x++) for (int z = c.z1; z < c.z1 + 16; z++) {
            double rail = 99, curve = 99;
            boolean east = false;
            for (var t : l.tracks) { double d = distance(x, z, t.from(), t.to()); if (d < rail) { rail = d; east = Math.abs(t.to().x - t.from().x) > Math.abs(t.to().z - t.from().z); } }
            if (rail > TUNNEL) for (var p : l.curves) curve = Math.min(curve, Math.hypot(x + .5 - p.x, z + .5 - p.z));
            Station hall = null;
            int edge = 0;
            for (var s : l.halls) { var m = s.stop().centre(); int d = Math.max(Math.abs(x - m.getX()), Math.abs(z - m.getZ())); if (d <= HALL) { hall = s; edge = d; } }
            boolean open = rail < TUNNEL || curve < CURVE || hall != null && edge < HALL;
            if (!open && rail > TUNNEL + 1 && curve > CURVE + 1 && hall == null) continue;
            int f = l.floor;
            boolean platform = hall != null && rail > 2.4;
            c.set(x, f, z, platform ? RealGround.GRES : rail < 2.4 ? RealGround.BALLAST : RealGround.CEMENTO);
            for (int y = f + 1; y <= f + 5; y++) c.set(x, y, z, open ? AIR : hall != null ? tiles(hall.stop(), x, y, z, f) : RealGround.CEMENTO);
            c.set(x, f + 6, z, open && (hall != null ? x % 4 == 0 && z % 3 == 0 : Math.floorMod(x + z, 9) == 0 && rail > 1.5 && rail < 2.6) ? LAMP : hall != null ? RealGround.PARETE : RealGround.CEMENTO);
            if (rail < .55 && curve > 1) c.set(x, f + 1, z, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, east ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH));
        }
        for (var s : l.halls) {
            var m = s.stop().centre();
            String line = CityNetwork.lines().stream().filter(k -> k.mode() == CityNetwork.Mode.METRO && k.level() == l.floor).findFirst().orElseThrow().id();
            sign(c, "palina", new BlockPos(m.getX() + LIFT - 3, l.floor + 1, m.getZ() + LIFT), s.stop().boarding(CityNetwork.line(line)), line + " · " + s.stop().name());
            for (int i = 0; i < 2; i++) {
                int x = m.getX() - 7, z = m.getZ() + (i == 0 ? 6 : -6);
                if (c.has(x, z)) c.set(x, l.floor + 1, z, StreetFurniture.state("panchina", 1));
                if (c.has(x, z + 1)) c.set(x, l.floor + 1, z + 1, StreetFurniture.state("cestino", 1));
            }
        }
    }

    /** the glass cabin on the pavement and its shaft down to the platforms: the way out is to the north */
    private static void lift(Canvas c, Station s) {
        var shaft = s.stop().lift();
        var levels = s.lines().stream().filter(l -> l.mode() == CityNetwork.Mode.METRO).map(CityNetwork.Line::level).toList();
        int bottom = Collections.min(levels) + 1, street = shaft.getY();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int x = shaft.getX() + dx, z = shaft.getZ() + dz;
            if (!c.has(x, z)) continue;
            boolean middle = dx == 0 && dz == 0, door = dx == 0 && dz == -1, corner = dx != 0 && dz != 0;
            for (int y = bottom; y <= street + 2; y++) {
                int above = y;
                boolean hall = levels.stream().anyMatch(l -> above > l && above <= l + 5), gate = levels.stream().anyMatch(l -> above == l + 1 || above == l + 2) || y == street || y == street + 1;
                c.set(x, y, z, middle ? Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH) : door && gate ? AIR
                        : corner && (hall || y >= street) ? RealGround.LAMIERA : hall || y >= street ? GLASS : RealGround.CEMENTO);
            }
            c.set(x, street + 3, z, middle ? LAMP : RealGround.LAMIERA);
        }
        sign(c, "insegna_metro", shaft.offset(2, 0, -2), shaft.north(6), "M · " + s.stop().name());
    }

    private static void sign(Canvas c, String kind, BlockPos foot, BlockPos reader, String text) {
        if (!c.has(foot.getX(), foot.getZ())) return;
        var d = reader.subtract(foot);
        int f = Math.abs(d.getX()) > Math.abs(d.getZ()) ? d.getX() > 0 ? 1 : 3 : d.getZ() > 0 ? 2 : 0;
        c.set(foot.getX(), foot.getY(), foot.getZ(), AIR);
        RealFurniture.named(c, kind, foot.getX(), foot.getY() + 1, foot.getZ(), f, text);
    }
    private CityRailway() {}
}
