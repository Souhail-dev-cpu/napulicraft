package dev.napuli;

import java.util.ArrayList;
import java.util.List;

/**
 * An eight-foot table, in metres: x across, z along, the balls are broken from z = +.56 towards -z.
 * Server and clients run the same shot from the same numbers, so everybody sees the same balls.
 */
public final class PoolPhysics {
    public static final double HALF_W = .56, HALF_L = 1.12, R = .028575;
    static final double STEP = 1 / 600., SLIDE = .2 * 9.81, ROLL = .0135 * 9.81, SPIN_LOSS = 11, CUSHION = .78, BALLS = .955;
    /** centre x, centre z, catching radius */
    public static final double[][] POCKETS = pockets();
    /** the ends of the rubber, where a badly aimed ball rattles */
    private static final double SIDE_MOUTH = .066, CORNER_MOUTH = .083;
    private static final double[][] JAWS = jaws();

    public record Hit(float time, int kind, float force, float x, float z) {}
    /** what happened: positions at 60 frames a second and everything the rules need to know */
    public static final class Shot {
        public final List<float[]> frames = new ArrayList<>();
        public final List<Hit> sounds = new ArrayList<>();
        public final List<Integer> potted = new ArrayList<>();
        public final List<Integer> pockets = new ArrayList<>();
        public int first = -1;
        public double[] end;
        public double seconds;
        /** rolling of every ball, a quaternion per ball and frame */
        public final List<float[]> turns = new ArrayList<>();
    }

    private static double[][] pockets() {
        double c = .030, s = .052;
        return new double[][] {{-HALF_W - c, -HALF_L - c, .072}, {HALF_W + c, -HALF_L - c, .072}, {-HALF_W - s, 0, .058}, {HALF_W + s, 0, .058}, {-HALF_W - c, HALF_L + c, .072}, {HALF_W + c, HALF_L + c, .072}};
    }
    private static double[][] jaws() {
        var out = new ArrayList<double[]>();
        for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) {
            out.add(new double[] {x * HALF_W, z * SIDE_MOUTH});
            out.add(new double[] {x * HALF_W, z * (HALF_L - CORNER_MOUTH)});
            out.add(new double[] {x * (HALF_W - CORNER_MOUTH), z * HALF_L});
        }
        return out.toArray(double[][]::new);
    }

    /** the fifteen balls on the spot, the eight in the middle, a solid and a striped one in the corners */
    public static double[] rack(java.util.Random random) {
        var balls = new ArrayList<Integer>();
        for (int i = 1; i <= 15; i++) if (i != 8) balls.add(i);
        java.util.Collections.shuffle(balls, random);
        var order = new ArrayList<>(balls);
        order.add(4, 8);
        // the two corners of the last row
        if (order.get(10) < 8 == order.get(14) < 8) for (int i = 0; i < 14; i++)
            if (i != 4 && i != 10 && order.get(i) < 8 != order.get(14) < 8) { int a = order.get(i); order.set(i, order.get(14)); order.set(14, a); break; }
        var at = new double[32];
        at[1] = HALF_L / 2;
        int k = 0;
        for (int row = 0; row < 5; row++) for (int i = 0; i <= row; i++) {
            int ball = order.get(k++);
            at[ball * 2] = (i - row / 2.) * (2 * R + .0004) + (random.nextDouble() - .5) * .0002;
            at[ball * 2 + 1] = -HALF_L / 2 - row * (Math.sqrt(3) * R + .0004);
        }
        return at;
    }
    public static boolean down(double[] at, int ball) { return Double.isNaN(at[ball * 2]) || at[ball * 2] > 50; }
    static void sink(double[] at, int ball) { at[ball * 2] = 99; at[ball * 2 + 1] = 0; }
    /** power 0..1 of the arm, in metres a second */
    public static double speed(double power) { return .25 + 8.3 * StrictMath.pow(Math.clamp(power, 0, 1), 1.7); }

    public static Shot play(double[] before, double angle, double power, double side, double follow) { return play(before, angle, power, side, follow, true); }

    static Shot play(double[] before, double angle, double power, double side, double follow, boolean film) {
        var shot = new Shot();
        int n = before.length / 2;
        double[] x = new double[n], z = new double[n], vx = new double[n], vz = new double[n], wx = new double[n], wz = new double[n], wy = new double[n];
        boolean[] in = new boolean[n], moving = new boolean[n];
        for (int i = 0; i < n; i++) { in[i] = !down(before, i); x[i] = before[i * 2]; z[i] = before[i * 2 + 1]; }
        double v = speed(power), dx = StrictMath.sin(angle), dz = -StrictMath.cos(angle);
        vx[0] = v * dx; vz[0] = v * dz;
        // w is the speed the surface would roll at: equal to v when the ball rolls cleanly
        wx[0] = vx[0] * follow * 1.25; wz[0] = vz[0] * follow * 1.25;
        wy[0] = side * v * 1.1;
        moving[0] = true;
        shot.sounds.add(new Hit(0, 0, (float) (v / 8), (float) x[0], (float) z[0]));
        float[][] quat = new float[n][];
        for (int i = 0; i < n; i++) quat[i] = new float[] {0, 0, 0, 1};
        int every = 10;
        int max = (int) (16 / STEP), step = 0;
        for (; step < max; step++) {
            if (film && step % every == 0) film(shot, x, z, in, quat);
            boolean any = false;
            for (int i = 0; i < n; i++) if (in[i] && moving[i]) {
                double sx = vx[i] - wx[i], sz = vz[i] - wz[i], slip = Math.sqrt(sx * sx + sz * sz);
                if (slip > 3.5 * SLIDE * STEP) {
                    double k = SLIDE * STEP / slip;
                    vx[i] -= sx * k; vz[i] -= sz * k; wx[i] += sx * k * 2.5; wz[i] += sz * k * 2.5;
                } else {
                    double ax = (5 * vx[i] + 2 * wx[i]) / 7, az = (5 * vz[i] + 2 * wz[i]) / 7, s = Math.sqrt(ax * ax + az * az), k = s < 1e-9 ? 0 : Math.max(0, s - ROLL * STEP) / s;
                    vx[i] = wx[i] = ax * k; vz[i] = wz[i] = az * k;
                }
                double loss = SPIN_LOSS * R * STEP * 3;
                wy[i] = Math.abs(wy[i]) < loss ? 0 : wy[i] - Math.signum(wy[i]) * loss;
                double s = vx[i] * vx[i] + vz[i] * vz[i];
                if (s < 2e-5 && slip < .01) { vx[i] = vz[i] = wx[i] = wz[i] = wy[i] = 0; moving[i] = false; continue; }
                x[i] += vx[i] * STEP; z[i] += vz[i] * STEP;
                if (film) roll(quat[i], wx[i] * STEP / R, wz[i] * STEP / R, wy[i] * STEP / R);
                any = true;
            }
            if (!any) break;
            double t = step * STEP;
            for (int i = 0; i < n; i++) if (in[i] && moving[i]) {
                // a slow ball past the lip falls; a fast one may still rattle in the jaws
                double lip = vx[i] * vx[i] + vz[i] * vz[i] < .25 ? .008 : .075;
                for (int p = 0; p < 6; p++) {
                    double px = x[i] - POCKETS[p][0], pz = z[i] - POCKETS[p][1], r = POCKETS[p][2];
                    if (px * px + pz * pz < r * r || Math.abs(x[i]) > HALF_W + lip || Math.abs(z[i]) > HALF_L + lip) {
                        if (px * px + pz * pz >= r * r && p < 5) continue;
                        in[i] = false; moving[i] = false;
                        shot.potted.add(i); shot.pockets.add(nearest(x[i], z[i]));
                        shot.sounds.add(new Hit((float) t, 3, (float) Math.min(1, Math.hypot(vx[i], vz[i]) / 3), (float) x[i], (float) z[i]));
                        break;
                    }
                }
                if (!in[i]) continue;
                double fast = 0;
                if (Math.abs(z[i]) > SIDE_MOUTH && Math.abs(z[i]) < HALF_L - CORNER_MOUTH && Math.abs(x[i]) > HALF_W - R && x[i] * vx[i] > 0) {
                    fast = Math.abs(vx[i]);
                    x[i] = Math.signum(x[i]) * (HALF_W - R);
                    vz[i] = vz[i] * .93 + Math.signum(x[i]) * wy[i] * .22; wy[i] *= .6;
                    vx[i] *= -CUSHION; wx[i] *= -.35;
                } else if (Math.abs(x[i]) < HALF_W - CORNER_MOUTH && Math.abs(z[i]) > HALF_L - R && z[i] * vz[i] > 0) {
                    fast = Math.abs(vz[i]);
                    z[i] = Math.signum(z[i]) * (HALF_L - R);
                    vx[i] = vx[i] * .93 - Math.signum(z[i]) * wy[i] * .22; wy[i] *= .6;
                    vz[i] *= -CUSHION; wz[i] *= -.35;
                } else if (Math.abs(x[i]) > HALF_W - R || Math.abs(z[i]) > HALF_L - R) for (var jaw : JAWS) {
                    double jx = x[i] - jaw[0], jz = z[i] - jaw[1], d = Math.sqrt(jx * jx + jz * jz);
                    if (d >= R || d < 1e-9) continue;
                    jx /= d; jz /= d;
                    double into = vx[i] * jx + vz[i] * jz;
                    x[i] = jaw[0] + jx * R; z[i] = jaw[1] + jz * R;
                    if (into >= 0) continue;
                    vx[i] -= 1.6 * into * jx; vz[i] -= 1.6 * into * jz; wx[i] *= .5; wz[i] *= .5;
                    fast = -into;
                }
                if (fast > .06) shot.sounds.add(new Hit((float) t, 2, (float) Math.min(1, fast / 4), (float) x[i], (float) z[i]));
            }
            for (int i = 0; i < n; i++) if (in[i]) for (int j = i + 1; j < n; j++) if (in[j] && (moving[i] || moving[j])) {
                double ax = x[j] - x[i], az = z[j] - z[i], d2 = ax * ax + az * az;
                if (d2 >= 4 * R * R || d2 < 1e-12) continue;
                double d = Math.sqrt(d2), over = (2 * R - d) / 2;
                ax /= d; az /= d;
                x[i] -= ax * over; z[i] -= az * over; x[j] += ax * over; z[j] += az * over;
                double into = (vx[i] - vx[j]) * ax + (vz[i] - vz[j]) * az;
                if (into <= 0) continue;
                double k = into * (1 + BALLS) / 2;
                vx[i] -= k * ax; vz[i] -= k * az; vx[j] += k * ax; vz[j] += k * az;
                moving[i] = moving[j] = true;
                if (i == 0 && shot.first < 0) shot.first = j;
                if (into > .04) shot.sounds.add(new Hit((float) t, 1, (float) Math.min(1, into / 5), (float) x[i], (float) z[i]));
            }
        }
        if (film) film(shot, x, z, in, quat);
        shot.seconds = step * STEP;
        shot.end = new double[n * 2];
        for (int i = 0; i < n; i++) if (in[i]) { shot.end[i * 2] = x[i]; shot.end[i * 2 + 1] = z[i]; } else sink(shot.end, i);
        return shot;
    }
    private static int nearest(double x, double z) {
        int best = 0; double d = 9;
        for (int p = 0; p < 6; p++) { double k = Math.hypot(x - POCKETS[p][0], z - POCKETS[p][1]); if (k < d) { d = k; best = p; } }
        return best;
    }
    private static void film(Shot shot, double[] x, double[] z, boolean[] in, float[][] quat) {
        var f = new float[x.length * 2];
        var q = new float[x.length * 4];
        for (int i = 0; i < x.length; i++) { f[i * 2] = in[i] ? (float) x[i] : 99; f[i * 2 + 1] = in[i] ? (float) z[i] : 0; System.arraycopy(quat[i], 0, q, i * 4, 4); }
        shot.frames.add(f); shot.turns.add(q);
    }
    /** turn a ball that rolls by (a, b) radians along x and z, and c about the vertical */
    static void roll(float[] q, double a, double b, double c) {
        double hx = b / 2, hy = c / 2, hz = -a / 2;
        double nx = q[0] + hx * q[3] + hy * q[2] - hz * q[1], ny = q[1] + hy * q[3] + hz * q[0] - hx * q[2], nz = q[2] + hz * q[3] + hx * q[1] - hy * q[0], nw = q[3] - hx * q[0] - hy * q[1] - hz * q[2];
        double l = Math.sqrt(nx * nx + ny * ny + nz * nz + nw * nw);
        q[0] = (float) (nx / l); q[1] = (float) (ny / l); q[2] = (float) (nz / l); q[3] = (float) (nw / l);
    }

    // ---------------------------------------------------------------- the rules of the eight
    /** 0 open table, 1 solids (1-7), 2 stripes (9-15) */
    static boolean own(int ball, int group) { return ball != 0 && ball != 8 && (group == 0 || ball < 8 == (group == 1)); }
    static boolean cleared(double[] at, int group) {
        if (group == 0) return false;
        for (int b = 1; b < 16; b++) if (own(b, group) && !down(at, b)) return false;
        return true;
    }
    public static boolean legal(double[] at, int ball, int group) { return !down(at, ball) && (cleared(at, group) ? ball == 8 : own(ball, group)); }
    public static boolean free(double[] at, double x, double z, int except) {
        if (Math.abs(x) > HALF_W - R || Math.abs(z) > HALF_L - R) return false;
        for (int b = 0; b < 16; b++) if (b != except && !down(at, b) && Math.hypot(at[b * 2] - x, at[b * 2 + 1] - z) < 2 * R + .001) return false;
        return true;
    }
    private static boolean clear(double[] at, double x1, double z1, double x2, double z2, int... skip) {
        double dx = x2 - x1, dz = z2 - z1, l = Math.hypot(dx, dz);
        if (l < 1e-6) return true;
        dx /= l; dz /= l;
        balls:
        for (int b = 0; b < 16; b++) {
            if (down(at, b)) continue;
            for (int s : skip) if (s == b) continue balls;
            double px = at[b * 2] - x1, pz = at[b * 2 + 1] - z1, along = px * dx + pz * dz;
            if (along > -R && along < l + R && Math.abs(px * dz - pz * dx) < 2 * R - .001) return false;
        }
        return true;
    }

    public record Aim(double angle, double power, double side, double follow) {}
    /** what a regular of the hall would play; skill 0..1 */
    public static Aim think(double[] at, int group, double skill, java.util.Random random) {
        double cx = at[0], cz = at[1];
        record Idea(Aim aim, double worth) {}
        var ideas = new ArrayList<Idea>();
        for (int b = 1; b < 16; b++) if (legal(at, b, group)) for (int p = 0; p < 6; p++) {
            double gx = POCKETS[p][0] * .97, gz = POCKETS[p][1] * .985, tx = gx - at[b * 2], tz = gz - at[b * 2 + 1], far = Math.hypot(tx, tz);
            tx /= far; tz /= far;
            // side pockets do not take balls coming along the rail
            if ((p == 2 || p == 3) && Math.abs(tx) < .55) continue;
            double hx = at[b * 2] - tx * 2 * R, hz = at[b * 2 + 1] - tz * 2 * R, ax = hx - cx, az = hz - cz, run = Math.hypot(ax, az);
            if (run < 1e-4) continue;
            ax /= run; az /= run;
            double cut = ax * tx + az * tz;
            if (cut < .3 || !clear(at, cx, cz, hx, hz, 0, b) || !clear(at, at[b * 2], at[b * 2 + 1], gx, gz, 0, b)) continue;
            double speed = Math.min(5.5, Math.sqrt(2 * ROLL * (far + .35)) / cut * 1.25 + run * .28 + .35);
            double power = StrictMath.pow(Math.max(0, speed - .25) / 8.3, 1 / 1.7);
            ideas.add(new Idea(new Aim(StrictMath.atan2(ax, -az), power, 0, 0), cut * cut / (.35 + far) / (.6 + run)));
        }
        ideas.sort((a, b) -> Double.compare(b.worth, a.worth));
        Aim best = null;
        double top = -1;
        for (var idea : ideas.subList(0, Math.min(7, ideas.size()))) for (double follow : new double[] {0, .5, -.5}) {
            var aim = new Aim(idea.aim.angle, idea.aim.power, 0, follow);
            var shot = play(at, aim.angle, aim.power, 0, follow, false);
            double worth = good(at, shot, group) ? 2 + idea.worth + (hasNext(shot.end, group) ? 1.5 : 0) : 0;
            if (worth > top) { top = worth; best = aim; }
        }
        if (top < 1) {
            // nothing on: just touch a legal ball without giving the table away
            for (int i = 0; i < 90; i++) {
                double a = i * Math.PI / 45 + random.nextDouble() * .05;
                double power = .25 + random.nextDouble() * .2;
                var shot = play(at, a, power, 0, 0, false);
                double worth = shot.first > 0 && legal(at, shot.first, group) && !shot.potted.contains(0) ? shot.potted.contains(8) ? -.5 : .5 + (hasNext(shot.end, group) ? 0 : .3) : -1;
                if (worth > top) { top = worth; best = new Aim(a, power, 0, 0); }
            }
        }
        if (best == null) best = new Aim(StrictMath.atan2(-cx, cz), .4, 0, 0);
        double wrong = random.nextGaussian() * (.0125 - .0095 * skill);
        return new Aim(best.angle + wrong, Math.clamp(best.power * (1 + random.nextGaussian() * .05), .05, 1), 0, best.follow);
    }
    static boolean good(double[] at, Shot shot, int group) {
        if (shot.potted.contains(0) || shot.first < 0 || !legal(at, shot.first, group)) return false;
        if (shot.potted.contains(8)) return cleared(at, group);
        return shot.potted.stream().anyMatch(b -> own(b, group));
    }
    private static boolean hasNext(double[] at, int group) {
        if (down(at, 0)) return false;
        for (int b = 1; b < 16; b++) if (legal(at, b, group) && clear(at, at[0], at[1], at[b * 2], at[b * 2 + 1], 0, b)) return true;
        return false;
    }
    private PoolPhysics() {}
}
