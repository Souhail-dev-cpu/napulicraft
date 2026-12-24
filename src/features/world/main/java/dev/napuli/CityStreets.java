package dev.napuli;

/** The streets of the real map, answered from the survey without loading chunks. */
final class CityStreets {
    private CityStreets() {}

    /** the paving block at this point: feet stand one above it */
    static int walkingHeight(int x, int z) { return RealNaplesGenerator.street(RealMap.get(), x, z); }

    /** open ground where one walks: no building, sea or pool */
    static boolean open(int x, int z) {
        var map = RealMap.get();
        if (!map.inside(x, z) || map.buildingId(x, z) != 0) return false;
        int surface = map.surface(x, z);
        return surface != RealMap.SEA && surface != RealMap.POOL;
    }

    static boolean open(net.minecraft.core.BlockPos feet) {
        int x=feet.getX(), z=feet.getZ();
        return open(x,z) && Math.abs(RealNaplesGenerator.SEA + RealMap.get().ground(x,z) + 1 - feet.getY())<=1
                || RealStructures.roadAt(x,feet.getY(),z);
    }

    static boolean paved(int x, int z) {
        if (!open(x, z)) return false;
        return switch (RealMap.get().surface(x, z)) {
            case RealMap.GRASS, RealMap.PITCH, RealMap.ROCK, RealMap.SAND, RealMap.BALLAST, RealMap.TRACK -> false;
            default -> true;
        };
    }

    /** where cars drive */
    static boolean road(int x, int z) {
        if (!open(x, z)) return false;
        return switch (RealMap.get().surface(x, z)) {
            case RealMap.ROAD, RealMap.LINE, RealMap.CROSSING, RealMap.TRAM, RealMap.BASOLI -> true;
            default -> false;
        };
    }

    static boolean water(int x, int z) {
        var map = RealMap.get();
        return map.inside(x, z) && map.buildingId(x, z) == 0 && map.surface(x, z) == RealMap.SEA;
    }
}
