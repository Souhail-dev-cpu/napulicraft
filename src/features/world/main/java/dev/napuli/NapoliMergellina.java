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
        String address() { var zone = zone(this); return name + (zone.isEmpty() ? "" : " · " + zone) + " · " + civic(); }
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

    /** quotations of 2026 in euro a square metre: the prices of the game are a fiftieth of the real ones, like the days of work they take */
    private enum Zone {
        POSILLIPO("Posillipo", 6500), CHIAIA("Chiaia", 5600), VOMERO("Vomero", 4850), MERGELLINA("Mergellina", 4500), PIZZOFALCONE("Pizzofalcone", 4200), CORSO("Corso Vittorio Emanuele", 3900),
        MUNICIPIO("Municipio", 3600), DECUMANI("Centro storico", 3200), PORTO("Porto", 3000), VICARIA("Vicaria", 2300), FERROVIA("Mercato", 2000), SANITA("Sanità", 1900), ARENACCIA("Arenaccia", 1750);
        final String title; final int euro;
        Zone(String title, int euro) { this.title = title; this.euro = euro; }
        int price(int metres) { return Math.round(metres * euro / 500f) * 10; }
    }
    private static final java.util.Map<String, Zone> ZONES = new java.util.HashMap<>();
    private static House sold(String id, String name, Zone zone, int metres) { ZONES.put(id, zone); return new House(id, name, zone.price(metres)); }
    /** the quarter a home for sale is in, or "" */
    static String zone(House h) { var z = ZONES.get(h.id()); return z == null ? "" : z.title; }

    /** the old houses of Mergellina: a family can live there, and some are for sale */
    private static final List<House> CLASSIC = List.of(
            sold("leone", "Casa del Leone", Zone.MERGELLINA, 50), sold("chiara", "Casa delle Terrazze", Zone.MERGELLINA, 70),
            sold("golfo", "Casa sul Golfo", Zone.MERGELLINA, 95), sold("limoni", "Casa dei Limoni", Zone.MERGELLINA, 60),
            sold("approdo", "Casa dell’Approdo", Zone.MERGELLINA, 80), sold("giardini", "Casa dei Giardini", Zone.CHIAIA, 75),
            sold("ponente", "Casa di Ponente", Zone.MERGELLINA, 105));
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
        Zone[] zones = {Zone.MUNICIPIO, Zone.CORSO, Zone.CHIAIA, Zone.DECUMANI, Zone.PORTO, Zone.CHIAIA, Zone.VICARIA, Zone.CORSO, Zone.CHIAIA, Zone.VOMERO, Zone.DECUMANI, Zone.PORTO, Zone.VOMERO, Zone.VICARIA,
                Zone.SANITA, Zone.VOMERO, Zone.POSILLIPO, Zone.ARENACCIA, Zone.FERROVIA, Zone.VOMERO, Zone.ARENACCIA, Zone.CHIAIA, Zone.VOMERO, Zone.POSILLIPO, Zone.CHIAIA, Zone.MUNICIPIO, Zone.POSILLIPO, Zone.PIZZOFALCONE};
        int[] metres = {65, 75, 80, 45, 55, 110, 50, 90, 70, 85, 60, 70, 95, 65, 45, 75, 90, 55, 60, 110, 70, 100, 65, 120, 130, 55, 140, 85};
        return Stream.concat(CLASSIC.stream(), IntStream.range(0, 28)
                .mapToObj(i -> sold("viva_" + (i + 1), names[i % 7] + " " + (i / 7 + 1), zones[i], metres[i]))).toList();
    }
    private NapoliMergellina() {}

    static List<House> allHouses() { return Stream.concat(PROPERTIES.stream(), RESIDENCES.stream()).toList(); }
    static House residence(String id) { return RESIDENCES.stream().filter(house -> house.id().equals(id)).findFirst().orElseThrow(); }
    static House familyHome() { return residence("sole"); }
}
