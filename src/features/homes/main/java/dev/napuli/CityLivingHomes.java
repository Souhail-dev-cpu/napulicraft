package dev.napuli;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;

/** Every home of the city with its rooms and stable use points, shared by players and the simulation. */
final class CityLivingHomes {
    static final List<NapoliMergellina.House> PUBLIC_HOMES = IntStream.range(0, 28)
            .mapToObj(i -> new NapoliMergellina.House("public_" + i, "Corte dei residenti " + (i + 1), 0)).toList();
    private static final class Catalogue {
        static final List<NapoliMergellina.House> ALL = Stream.of(NapoliMergellina.allHouses(), List.of(NapoliMergellina.WORKER_HOME), PUBLIC_HOMES, DistrictLife.homes())
                .flatMap(List::stream).toList();
        static final Map<String, NapoliMergellina.House> IDS = ALL.stream().collect(Collectors.toUnmodifiableMap(NapoliMergellina.House::id, h -> h));
    }
    static List<NapoliMergellina.House> all() { return Catalogue.ALL; }
    static NapoliMergellina.House find(String id) { return Catalogue.IDS.get(id); }
    /** null when the unit is not a home */
    static NapoliMergellina.House known(String unit) { return Catalogue.IDS.get(unit); }

    private static final Map<NapoliMergellina.House, List<UsePoint>> POINTS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<Long, List<NapoliMergellina.House>> CHUNKS = new java.util.concurrent.ConcurrentHashMap<>();
    static List<NapoliMergellina.House> inChunk(ChunkPos chunk) {
        return CHUNKS.computeIfAbsent(chunk.pack(), k -> RealPlaces.near(chunk.x(), chunk.z()).stream()
                .filter(u -> u.x() - 1 <= chunk.getMaxBlockX() && u.x() + u.width() >= chunk.getMinBlockX() && u.z() - 1 <= chunk.getMaxBlockZ() && u.z() + u.depth() >= chunk.getMinBlockZ())
                .map(u -> known(u.id())).filter(java.util.Objects::nonNull).toList());
    }
    static NapoliMergellina.House at(BlockPos position) {
        var unit = RealWay.unit(position);
        return unit == null ? null : known(unit.id());
    }

    enum Room { KITCHEN, BATHROOM, LIVING, DOUBLE_BEDROOM, CHILD_BEDROOM, STUDY, LAUNDRY, BALCONY }
    enum Furniture { STOVE, FRIDGE, SINK, SHOWER, TOILET, SOFA, TV, BED, WARDROBE, DESK, WASHER, TABLE }
    record UsePoint(Room room, Furniture furniture, BlockPos block, BlockPos stand) {}
    static List<UsePoint> points(NapoliMergellina.House h) { return POINTS.computeIfAbsent(h, home -> RealRooms.points(home.unit())); }
    static UsePoint use(NapoliMergellina.House h, Furniture f) {
        return points(h).stream().filter(p -> p.furniture() == f).findFirst().orElseThrow();
    }
    static BlockPos bed(NapoliMergellina.House h, Room room) { return bed(h,room,0).block(); }
    static UsePoint bed(NapoliMergellina.House h, Room room,int index) {
        return points(h).stream().filter(p -> p.furniture() == Furniture.BED && p.room() == room).skip(index).findFirst().orElseThrow();
    }

    static net.minecraft.world.level.block.state.BlockState facing(UsePoint point, net.minecraft.world.level.block.state.BlockState state) {
        int dx = point.stand().getX() - point.block().getX(), dz = point.stand().getZ() - point.block().getZ();
        if (dx == 0 && dz == 0) return state;
        var front = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        return NapoliFurniture.facing(state, front);
    }
    private CityLivingHomes() {}
}
