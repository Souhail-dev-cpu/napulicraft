package dev.napuli;

/**
 * Table football as in every Italian bar: keeper, two backs, five in the middle, three forwards on each side.
 * x across (the rods slide), z along; side 0 stands at +z and shoots towards -z.
 */
public final class FoosballPhysics {
    public static final double HALF_W = .34, HALF_L = .57, GOAL = .105, R = .0175, FOOT = .024;
    /** z of the rods of side 0, keeper first; the other side is mirrored */
    public static final double[] RODS = {.495, .355, .07, -.213};
    public static final int[] MEN = {1, 2, 5, 3};
    private static final double[] GAP = {0, .24, .118, .185}, SLIDE = {.10, .20, .085, .135};
    static final int GOALS = 6;

    public double x, z, vx, vz;
    /** -1..1 for each side, and what is left of the kick in seconds */
    public final double[] slide = new double[2], want = new double[2], kick = new double[2];
    double still;
    final java.util.Random random;
    int touched = -1;
    boolean knocked, walled;

    FoosballPhysics(long seed) { random = new java.util.Random(seed); serve(random.nextInt(2)); }
    void serve(int side) { x = HALF_W - R - .01; z = (random.nextDouble() - .5) * .02; vx = -.9; vz = (side == 0 ? .3 : -.3) * (.6 + random.nextDouble()); still = 0; }

    public static double man(int side, int rod, int man, double slide) { return ((man - (MEN[rod] - 1) / 2.) * GAP[rod] + slide * SLIDE[rod]) * (side == 0 ? 1 : -1); }
    public static double rod(int side, int rod) { return side == 0 ? RODS[rod] : -RODS[rod]; }

    /** one tick; returns the side that scored or -1 */
    int tick() {
        knocked = walled = false;
        for (int step = 0; step < 10; step++) {
            double dt = .005;
            for (int s = 0; s < 2; s++) {
                double move = Math.clamp(want[s] - slide[s], -4.2 * dt, 4.2 * dt);
                slide[s] = Math.clamp(slide[s] + move, -1, 1);
                kick[s] = Math.max(0, kick[s] - dt);
            }
            double was = z;
            x += vx * dt; z += vz * dt;
            double drag = 1 - .35 * dt;
            vx *= drag; vz *= drag;
            if (Math.abs(x) > HALF_W - R) { x = Math.signum(x) * (HALF_W - R); if (Math.abs(vx) > .25) walled = true; vx *= -.8; }
            if (Math.abs(z) > HALF_L - R) {
                if (Math.abs(x) < GOAL - R * .4) { if (Math.abs(z) > HALF_L + R) return z < 0 ? 0 : 1; }
                else { z = Math.signum(z) * (HALF_L - R); if (Math.abs(vz) > .25) walled = true; vz *= -.75; }
            }
            // corners are raised: the ball never dies there
            if (Math.abs(z) > .5 && Math.abs(x) > .2) { vx -= Math.signum(x) * .5 * dt; vz -= Math.signum(z) * .5 * dt; }
            for (int s = 0; s < 2; s++) for (int r = 0; r < 4; r++) {
                double at = rod(s, r), dz = z - at;
                boolean crossed = (was - at) * dz < 0;
                double reach = R + (kick[s] > 0 ? .034 : .012);
                if (Math.abs(dz) > reach && !crossed) continue;
                for (int m = 0; m < MEN[r]; m++) {
                    double dx = x - man(s, r, m, slide[s]);
                    if (Math.abs(dx) > FOOT / 2 + R) continue;
                    double ahead = s == 0 ? -1 : 1;
                    if (kick[s] > 0 && (dz * ahead > -.022)) {
                        double hard = 3.9 + random.nextDouble() * 1.2;
                        vz = ahead * hard; vx = dx * 46 + (want[s] - slide[s]) * .5 + (random.nextDouble() - .5) * .25; z = at + ahead * (R + .013);
                    } else {
                        // a still man stops most of it
                        double from = crossed ? Math.signum(was - at) : Math.signum(dz);
                        if (from == 0) from = ahead;
                        z = at + from * (R + .012);
                        vz = from * Math.abs(vz) * .32; vx = vx * .7 + dx * 6;
                    }
                    touched = s; knocked = true;
                }
            }
            // the tables of the hall lean a little: the ball always finds a foot
            still = Math.hypot(vx, vz) < .22 ? still + dt : 0;
            if (still > .7) { vx = (random.nextDouble() - .5) * .7; vz = (random.nextBoolean() ? .5 : -.5) * (.6 + random.nextDouble()); still = 0; }
        }
        return -1;
    }
    /** the regular on the other side: follows the ball with the nearest man, shoots when it is in front of him */
    void think(int side, double skill) {
        double ahead = side == 0 ? -1 : 1, best = 9, to = slide[side];
        int rod = 0;
        for (int r = 0; r < 4; r++) {
            double gap = (z - rod(side, r)) * ahead;
            // the rod the ball is coming to
            if (gap > -.04 && gap < best) { best = gap; rod = r; }
        }
        double soon = Math.min(.25, Math.abs(z - rod(side, rod)) / Math.max(.4, Math.abs(vz))), aim = Math.clamp(x + vx * soon, -HALF_W, HALF_W), near = 9;
        for (int m = 0; m < MEN[rod]; m++) {
            double home = man(side, rod, m, 0), need = (aim - home) / (SLIDE[rod] * (side == 0 ? 1 : -1));
            if (Math.abs(need) <= 1.1 && Math.abs(need - slide[side]) < near) { near = Math.abs(need - slide[side]); to = need; }
        }
        double lazy = .035 + .16 * skill;
        want[side] += (Math.clamp(to, -1, 1) - want[side]) * lazy;
        if (best < .05 && best > -.02 && kick[side] <= 0 && random.nextDouble() < .25 + .4 * skill) kick[side] = .16;
    }
    /** everything the clients draw, in one number */
    long pack() {
        long a = Math.round((Math.clamp(x, -.5, .5) + .5) * 4095), b = Math.round((Math.clamp(z, -.7, .7) + .7) / 1.4 * 4095), c = Math.round((slide[0] + 1) * 511), d = Math.round((slide[1] + 1) * 511);
        return a | b << 12 | c << 24 | d << 34 | Math.round(Math.min(1, kick[0] / .16) * 15) << 44 | Math.round(Math.min(1, kick[1] / .16) * 15) << 48;
    }
    /** ball x, ball z, slide 0, slide 1, kick 0, kick 1 */
    public static float[] unpack(long v) {
        return new float[] {(v & 4095) / 4095f - .5f, (v >> 12 & 4095) / 4095f * 1.4f - .7f, (v >> 24 & 1023) / 511f - 1, (v >> 34 & 1023) / 511f - 1, (v >> 44 & 15) / 15f, (v >> 48 & 15) / 15f};
    }
}
