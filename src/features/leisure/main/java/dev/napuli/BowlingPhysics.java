package dev.napuli;

import java.util.ArrayList;
import java.util.List;

/**
 * One delivery on a regulation lane, in metres: x across, d from the foul line to the pins.
 * The first two thirds are oiled and the ball slides, on the dry boards the spin bites and the ball hooks.
 */
public final class BowlingPhysics {
    public static final double LANE = 18.29, HALF = .533, BALL = .1085, PIN = .0605, TALL = .381, ROW = .2640, GAP = .3048, DECK = LANE + 3 * ROW + .3;
    static final double STEP = 1 / 480., OIL = 12, BITE = 1.05;
    private static final double BALL_KG = 6.6, PIN_KG = 1.53, TOUCH = BALL + PIN;

    public record Hit(float time, int kind, float force) {}
    public static final class Roll {
        /** ball x, y, d, turn and for each pin x, y, d, lean direction, lean */
        public final List<float[]> frames = new ArrayList<>();
        public final List<Hit> sounds = new ArrayList<>();
        /** pins still standing after the delivery, bit 0 = head pin */
        public int standing;
        public boolean gutter;
        public double seconds, impact;
    }
    public static double pinX(int pin) { int row = row(pin); return (pin - row * (row + 1) / 2 - row / 2.) * GAP; }
    public static double pinD(int pin) { return LANE + row(pin) * ROW; }
    private static int row(int pin) { return pin == 0 ? 0 : pin < 3 ? 1 : pin < 6 ? 2 : 3; }
    public static double speed(double power) { return 4.6 + 5.2 * Math.clamp(power, 0, 1); }

    /** x at the foul line, angle in radians, power 0..1, spin -1..1; standing: the pins on the deck */
    public static Roll play(int standing, double x0, double angle, double power, double spin, long seed) {
        var random = new java.util.Random(seed);
        var roll = new Roll();
        double x = Math.clamp(x0, -HALF + .05, HALF - .05), d = 0, v = speed(power);
        double a = Math.clamp(angle, -.12, .12) + (random.nextDouble() - .5) * .0016;
        double vx = v * StrictMath.sin(a), vd = v * StrictMath.cos(a), y = BALL, turn = 0;
        double[] px = new double[10], pd = new double[10], pvx = new double[10], pvd = new double[10], lean = new double[10], way = new double[10], fall = new double[10], py = new double[10];
        boolean[] there = new boolean[10], hit = new boolean[10];
        for (int i = 0; i < 10; i++) { there[i] = (standing >> i & 1) != 0; px[i] = pinX(i) + (random.nextDouble() - .5) * .004; pd[i] = pinD(i) + (random.nextDouble() - .5) * .004; }
        boolean gutter = false, gone = false;
        roll.sounds.add(new Hit(0, 0, (float) power));
        double impact = -1, quiet = 0;
        int step = 0;
        for (; step < 480 * 12; step++) {
            double t = step * STEP;
            if (step % 8 == 0) {
                var f = new float[4 + 50];
                f[0] = (float) x; f[1] = (float) y; f[2] = gone ? 99 : (float) d; f[3] = (float) turn;
                for (int i = 0; i < 10; i++) { int o = 4 + i * 5; f[o] = (float) px[i]; f[o + 1] = there[i] ? (float) py[i] : -9; f[o + 2] = (float) pd[i]; f[o + 3] = (float) way[i]; f[o + 4] = (float) lean[i]; }
                roll.frames.add(f);
            }
            if (!gone) {
                if (!gutter && d < LANE - .05) {
                    double bite = spin * (d < OIL ? .10 : BITE);
                    vx += bite * STEP;
                    vd = Math.max(2.5, vd - (d < OIL ? .12 : .42) * STEP);
                }
                x += vx * STEP; d += vd * STEP; turn += Math.hypot(vx, vd) * STEP / BALL;
                if (!gutter && Math.abs(x) > HALF - .012 && d < DECK) {
                    gutter = true; roll.gutter = d < LANE - .2;
                    roll.sounds.add(new Hit((float) t, 2, .7f));
                }
                if (gutter) { double g = Math.signum(x) * (HALF + .118); vx = 0; x += (g - x) * .06; y += (BALL - .085 - y) * .05; vd = Math.max(1.6, vd - .3 * STEP); }
                if (d > DECK + .35) { gone = true; roll.sounds.add(new Hit((float) t, 3, .8f)); if (impact < 0) impact = t; }
            }
            boolean busy = false;
            for (int i = 0; i < 10; i++) if (there[i]) {
                if (!gone && !gutter && py[i] < .25) {
                    double nx = px[i] - x, nd = pd[i] - d, l = Math.hypot(nx, nd);
                    // a leaning pin is met lower and wider
                    if (l < TOUCH && l > 1e-6) {
                        nx /= l; nd /= l;
                        double into = (vx - pvx[i]) * nx + (vd - pvd[i]) * nd;
                        px[i] = x + nx * TOUCH; pd[i] = d + nd * TOUCH;
                        if (into > 0) {
                            double j = into * 1.72 / (1 / BALL_KG + 1 / PIN_KG);
                            vx -= j / BALL_KG * nx; vd -= j / BALL_KG * nd;
                            pvx[i] += j / PIN_KG * nx; pvd[i] += j / PIN_KG * nd;
                            strike(i, hit, way, fall, pvx, pvd, into, random);
                            if (impact < 0) impact = t;
                            roll.sounds.add(new Hit((float) t, 1, (float) Math.min(1, into / 7)));
                        }
                    }
                }
                if (!hit[i]) continue;
                busy |= Math.hypot(pvx[i], pvd[i]) > .12 || lean[i] < 1.5 && lean[i] > 0;
                double s = Math.hypot(pvx[i], pvd[i]);
                // slides on the base first, on its side afterwards
                double drag = (lean[i] > 1.3 ? 3.4 : 1.7) * STEP;
                if (s > drag) { pvx[i] -= pvx[i] / s * drag; pvd[i] -= pvd[i] / s * drag; } else pvx[i] = pvd[i] = 0;
                px[i] += pvx[i] * STEP; pd[i] += pvd[i] * STEP;
                fall[i] += (6 + 24 * Math.sin(Math.min(lean[i], Math.PI / 2))) * STEP;
                if (lean[i] < Math.PI / 2) lean[i] = Math.min(Math.PI / 2, lean[i] + fall[i] * STEP);
                // the kickbacks throw pins across the deck again
                double wall = HALF + .26;
                if (Math.abs(px[i]) > wall && pd[i] < DECK + .5) { px[i] = Math.signum(px[i]) * wall; pvx[i] *= -.62; }
                if (Math.abs(px[i]) > HALF + .03) py[i] = Math.max(-.09, py[i] - 1.2 * STEP);
                if (pd[i] > DECK + .1) { py[i] -= 3 * STEP; pd[i] = Math.min(pd[i], DECK + .7); if (py[i] < -.6) { there[i] = false; } }
                // a falling pin sweeps its whole length
                double reach = TALL * Math.sin(lean[i]), hx = StrictMath.sin(way[i]), hd = StrictMath.cos(way[i]);
                for (int k = 0; k < 10; k++) if (k != i && there[k]) {
                    double qx = px[k] - px[i], qd = pd[k] - pd[i], along = Math.clamp(qx * hx + qd * hd, 0, reach), nx = qx - hx * along, nd = qd - hd * along, l = Math.hypot(nx, nd), near = hit[k] && lean[k] > .8 ? .075 : PIN + .052;
                    if (l >= near || l < 1e-6) continue;
                    nx /= l; nd /= l;
                    // the tip moves faster than the base
                    double tip = lean[i] < 1.5 ? fall[i] * along * .8 : 0;
                    double into = (pvx[i] + hx * tip - pvx[k]) * nx + (pvd[i] + hd * tip - pvd[k]) * nd;
                    if (into <= .05) continue;
                    double j = into * .78;
                    pvx[i] -= j * nx; pvd[i] -= j * nd; pvx[k] += j * nx; pvd[k] += j * nd;
                    if (into > .32) { strike(k, hit, way, fall, pvx, pvd, into, random); roll.sounds.add(new Hit((float) t, 1, (float) Math.min(.8, into / 6))); }
                    else if (!hit[k]) { pvx[k] = pvd[k] = 0; }
                }
            }
            if (gone) { quiet = busy ? 0 : quiet + STEP; if (quiet > .5 || t > impact + 4.2) break; }
        }
        for (int i = 0; i < 10; i++) if (there[i] && !hit[i]) roll.standing |= 1 << i;
        roll.seconds = step * STEP; roll.impact = impact;
        return roll;
    }
    private static void strike(int i, boolean[] hit, double[] way, double[] fall, double[] vx, double[] vd, double into, java.util.Random random) {
        double w = StrictMath.atan2(vx[i], vd[i]) + (random.nextDouble() - .5) * .5;
        if (!hit[i]) { hit[i] = true; way[i] = w; fall[i] = 2.2 + into * 1.3; }
    }

    // ---------------------------------------------------------------- ten frames
    /** throws in order; returns the running total of each complete frame */
    public static List<Integer> totals(List<Integer> pins) {
        var out = new ArrayList<Integer>();
        int i = 0, sum = 0;
        for (int frame = 0; frame < 10 && i < pins.size(); frame++) {
            int a = pins.get(i);
            if (a == 10) {
                if (i + 2 >= pins.size()) break;
                sum += 10 + pins.get(i + 1) + pins.get(i + 2); i++;
            } else {
                if (i + 1 >= pins.size()) break;
                int b = pins.get(i + 1);
                if (a + b == 10) { if (i + 2 >= pins.size()) break; sum += 10 + pins.get(i + 2); } else sum += a + b;
                i += 2;
            }
            out.add(sum);
        }
        return out;
    }
    /** frame in play 0..9 and ball 0..2 of that frame; frame 10 when the game is over */
    public static int[] turn(List<Integer> pins) {
        int i = 0;
        for (int frame = 0; frame < 9; frame++) {
            if (i >= pins.size()) return new int[] {frame, 0};
            if (pins.get(i) == 10) { i++; continue; }
            if (i + 1 >= pins.size()) return new int[] {frame, 1};
            i += 2;
        }
        int left = pins.size() - i;
        if (left < 2) return new int[] {9, left};
        boolean extra = pins.get(i) == 10 || pins.get(i) + pins.get(i + 1) == 10;
        return left == 2 && extra ? new int[] {9, 2} : new int[] {10, 0};
    }
    /** the marks as on the monitor: X, /, -, numbers; three cells in the last frame */
    public static String[] marks(List<Integer> pins) {
        var out = new String[21];
        java.util.Arrays.fill(out, "");
        int i = 0;
        for (int frame = 0; frame < 9 && i < pins.size(); frame++) {
            int a = pins.get(i++);
            if (a == 10) { out[frame * 2 + 1] = "X"; continue; }
            out[frame * 2] = mark(a);
            if (i < pins.size()) { int b = pins.get(i++); out[frame * 2 + 1] = a + b == 10 ? "/" : mark(b); }
        }
        int fresh = 10;
        for (int k = 18; k < 21 && i < pins.size(); k++) {
            int a = pins.get(i++);
            out[k] = a == fresh ? fresh == 10 ? "X" : "/" : mark(a);
            fresh = a == fresh ? 10 : fresh - a;
        }
        return out;
    }
    private static String mark(int n) { return n == 0 ? "-" : String.valueOf(n); }

    record Throw(double x, double angle, double power, double spin) {}
    /** a regular's delivery: at the pocket with a full deck, straight at what is left otherwise */
    static Throw think(int standing, double skill, java.util.Random random) {
        double off = (1 - skill) * .055 + .012;
        if (standing == 1023) {
            // a slow curve into the one-three pocket: walk the starting board until the line is right
            double from = -.3, power = .55 + random.nextGaussian() * .04, spin = .6 + random.nextGaussian() * .05;
            for (int i = 0; i < 8; i++) from -= arrival(from, 0, power, spin) - .075;
            return new Throw(from, random.nextGaussian() * off * .26, power, spin);
        }
        double x = 0, n = 0;
        for (int i = 0; i < 10; i++) if ((standing >> i & 1) != 0) { double w = 12 - row(i) * 2; x += pinX(i) * w; n += w; if (row(i) == 0) break; }
        double target = n == 0 ? 0 : x / n, from = -target * .5;
        return new Throw(from, StrictMath.atan((target - from) / LANE) + random.nextGaussian() * off * .2, .7, 0);
    }
    /** where the ball would meet the pins if nothing stood in its way */
    public static double arrival(double x0, double angle, double power, double spin) {
        double x = x0, d = 0, v = speed(power), vx = v * StrictMath.sin(angle), vd = v * StrictMath.cos(angle);
        while (d < LANE - TOUCH) {
            vx += spin * (d < OIL ? .10 : BITE) * STEP;
            vd -= (d < OIL ? .12 : .42) * STEP;
            x += vx * STEP; d += vd * STEP;
        }
        return x;
    }
    private BowlingPhysics() {}
}
