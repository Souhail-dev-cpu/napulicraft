package dev.napuli;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;

/** The register of the homes. Each one is a flat on one storey of a real building, see {@link RealPlaces} and {@link RealRooms}. */
final class NapoliMergellina {
    record House(String id, String name, int price, RealPlaces.Unit unit) {
        House(String id, String name, int price) { this(id, name, price, RealPlaces.unit(id)); }
        int x() { return unit.x(); }
        int z() { return unit.z(); }
        int width() { return unit.width(); }
        int depth() { return unit.depth(); }
        int ground() { return unit.y(); }
        int civic() { return 1 + Math.floorMod(id.hashCode(), 98); }
        String address() { return name + " · " + civic(); }
        /** the cell of the front door */
        BlockPos door() { return unit.door(); }
        /** the landing in front of it */
        BlockPos entrance() { return door().relative(RealRooms.out(unit)); }
        /** where one waits or is seen off, on the landing but out of the way of the door */
        BlockPos landing() { return unit.path().size() > 1 ? unit.path().get(unit.path().size() - 2) : entrance(); }
        BlockPos inside() { return door().relative(RealRooms.out(unit).getOpposite()); }
        /** the street in front of the building */
        BlockPos street() { return unit.street(); }
        /** 1 = on the landing, further away = in the street */
        BlockPos approach(int steps) { return steps <= 1 ? landing() : street(); }
        BlockPos sign() { return entrance().above(2); }
        boolean contains(BlockPos p) { return unit.contains(p); }
        @Override public boolean equals(Object o) { return o instanceof House h && h.id.equals(id); }
        @Override public int hashCode() { return id.hashCode(); }
    }

    /** the old houses of Mergellina: a family can live there, and some are for sale */
    private static final List<House> CLASSIC = List.of(
            new House("leone", "Casa del Leone", 240), new House("chiara", "Casa delle Terrazze", 360),
            new House("golfo", "Casa sul Golfo", 490), new House("limoni", "Casa dei Limoni", 295),
            new House("approdo", "Casa dell’Approdo", 410), new House("giardini", "Casa dei Giardini", 455),
            new House("ponente", "Casa di Ponente", 540));
    static final List<House> PROPERTIES = properties();
    private static final List<House> RESIDENCES = List.of(
            new House("corte", "Corte di Mergellina", 0), new House("marina", "Casa dei Marinai", 0),
            new House("terrazza", "Casa del Vico", 0), new House("corallo", "Casa del Corallo", 0),
            new House("sole", "Casa del Sole", 0), new House("pergola", "Casa della Pergola", 0),
            new House("pini", "Casa dei Pini", 0));
    /** the lodging that comes with a job */
    static final House WORKER_HOME = new House("posto", "Alloggio dei lavoratori", 0);
    /** where a newcomer's family can live */
    static final List<House> FAMILY = Stream.concat(CLASSIC.stream(), RESIDENCES.stream()).toList();

    private static List<House> properties() {
        String[] names = {"Vico Azzurro", "Casa del Glicine", "Villa Partenope", "Corte dei Musicisti", "Loft del Porto", "Attico Vesuvio", "Casa del Corno"};
        return Stream.concat(CLASSIC.stream(), IntStream.range(0, 28)
                .mapToObj(i -> new House("viva_" + (i + 1), names[i % 7] + " " + (i / 7 + 1), 590 + i * 45))).toList();
    }
    private NapoliMergellina() {}

    static List<House> allHouses() { return Stream.concat(PROPERTIES.stream(), RESIDENCES.stream()).toList(); }
    static House residence(String id) { return RESIDENCES.stream().filter(house -> house.id().equals(id)).findFirst().orElseThrow(); }
    static House familyHome() { return residence("sole"); }
}
