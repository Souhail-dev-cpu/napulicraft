package dev.napuli;

/** What the client may ask the real map about shores and heights. */
public final class RealCoast {
    public static boolean sea(int x, int z) { return RealMap.get().surface(x, z) == RealMap.SEA; }
    public static boolean near(int x, int z, int radius) {
        for (int i = 0; i < 8; i++) if (sea(x + (int) (radius * Math.cos(i * Math.PI / 4)), z + (int) (radius * Math.sin(i * Math.PI / 4)))) return true;
        return sea(x, z);
    }
    /** height in the world of the street or the roof at this place */
    public static int top(int x, int z) {
        var map = RealMap.get();
        if (!map.inside(x, z)) return 0;
        var b = map.building(x, z);
        return 63 + (b == null ? map.ground(x, z) : b.base() + b.height());
    }
    /** the highest thing around there, roughly, for what is seen from far away */
    public static int outline(int x, int z) { return 63 + RealMap.get().outline(x, z); }
    private RealCoast() {}
}
