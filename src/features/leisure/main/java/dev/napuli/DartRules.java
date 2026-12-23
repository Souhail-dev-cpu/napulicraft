package dev.napuli;

/** A tournament board in metres from the bull: x to the right, y up. Three hundred and one, straight out. */
public final class DartRules {
    public static final int[] ORDER = {20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5};
    public static final double BULL = .00635, OUTER = .016, TREBLE = .107, DOUBLE = .170, RING = .008, HEIGHT = 1.73, OCHE = 2.37;
    static final int START = 301;

    /** points and multiplier (0 = off the board); 50 is a double twenty-five */
    public static int[] score(double x, double y) {
        double r = Math.sqrt(x * x + y * y);
        if (r <= BULL) return new int[] {25, 2};
        if (r <= OUTER) return new int[] {25, 1};
        if (r > DOUBLE) return new int[] {0, 0};
        double a = StrictMath.atan2(x, y) / (2 * Math.PI) * 20;
        int n = ORDER[Math.floorMod((int) Math.floor(a + .5), 20)];
        return new int[] {n, r > DOUBLE - RING ? 2 : r > TREBLE - RING && r <= TREBLE ? 3 : 1};
    }
    public static String name(int[] hit) {
        return hit[1] == 0 ? "fuori" : hit[0] == 25 ? hit[1] == 2 ? "centro 50" : "25" : (hit[1] == 3 ? "triplo " : hit[1] == 2 ? "doppio " : "") + hit[0];
    }
    static double[] spot(int number, int times) {
        if (number == 25) return new double[] {0, times == 2 ? 0 : .011};
        for (int i = 0; i < 20; i++) if (ORDER[i] == number) {
            double a = i * Math.PI / 10, r = times == 3 ? TREBLE - RING / 2 : times == 2 ? DOUBLE - RING / 2 : .135;
            return new double[] {r * StrictMath.sin(a), r * StrictMath.cos(a)};
        }
        return new double[2];
    }
    /** what a regular throws at with this much left */
    static double[] think(int left, double skill, java.util.Random random) {
        double[] t = left > 60 ? spot(random.nextInt(4) == 0 ? 19 : 20, 3) : left == 50 ? spot(25, 2) : left <= 20 ? spot(left, 1)
                : left % 3 == 0 ? spot(left / 3, 3) : left % 2 == 0 && left <= 40 ? spot(left / 2, 2) : spot(left > 40 ? 20 : left - 20 > 0 ? left - 20 : 1, 1);
        double wide = .034 - .022 * skill;
        return new double[] {t[0] + random.nextGaussian() * wide, t[1] + random.nextGaussian() * wide};
    }
    private DartRules() {}
}
