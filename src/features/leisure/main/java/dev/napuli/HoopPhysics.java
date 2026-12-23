package dev.napuli;

import java.util.ArrayList;
import java.util.List;

/** The basketball machine: ring, board and netting of the cabinet. Metres, z away from the player, y from the floor. */
public final class HoopPhysics {
    public static final double RIM = .165, BALL = .092, HOOP_Z = 1.95, HOOP_Y = 2.12, BOARD_Z = 2.19, HAND_Y = 1.42, HAND_Z = -.12, WALL = .44;
    static final double STEP = 1 / 240.;
    public static final int SECONDS = 60, LAST = 15;
    public static final class Toss {
        public final List<float[]> frames = new ArrayList<>();
        public final List<float[]> sounds = new ArrayList<>();
        public boolean in;
        public double when;
    }
    /** the arm speed that goes in from the middle is at about .62 */
    public static double speed(double power) { return 4.35 + 2.6 * Math.clamp(power, 0, 1); }
    public static Toss play(double power, double aim) {
        var toss = new Toss();
        double v = speed(power), up = Math.toRadians(57), a = Math.clamp(aim, -.25, .25);
        double x = 0, y = HAND_Y, z = HAND_Z, vx = v * StrictMath.cos(up) * StrictMath.sin(a), vz = v * StrictMath.cos(up) * StrictMath.cos(a), vy = v * StrictMath.sin(up);
        int quiet = 0;
        for (int step = 0; step < 240 * 3; step++) {
            if (step % 4 == 0) toss.frames.add(new float[] {(float) x, (float) y, (float) z});
            double was = y;
            vy -= 9.81 * STEP;
            x += vx * STEP; y += vy * STEP; z += vz * STEP;
            float t = (float) (step * STEP);
            if (z > BOARD_Z - BALL && y > HOOP_Y - .1 && y < HOOP_Y + .62 && vz > 0) { z = BOARD_Z - BALL; vz *= -.52; toss.sounds.add(new float[] {t, 1}); }
            if (z > BOARD_Z + .35 && vz > 0) vz *= -.3;
            if (Math.abs(x) > WALL - BALL && x * vx > 0) vx *= -.35;
            // the iron
            double dx = x, dz = z - HOOP_Z, flat = Math.sqrt(dx * dx + dz * dz);
            if (flat > 1e-6) {
                double cx = dx / flat * RIM, cz = dz / flat * RIM, ex = dx - cx, ey = y - HOOP_Y, ez = dz - cz, d = Math.sqrt(ex * ex + ey * ey + ez * ez);
                if (d < BALL && d > 1e-6) {
                    ex /= d; ey /= d; ez /= d;
                    double into = vx * ex + vy * ey + vz * ez;
                    x += ex * (BALL - d); y += ey * (BALL - d); z += ez * (BALL - d);
                    if (into < 0) { vx -= 1.55 * into * ex; vy -= 1.55 * into * ey; vz -= 1.55 * into * ez; if (into < -.4) toss.sounds.add(new float[] {t, 2}); }
                }
            }
            if (!toss.in && was >= HOOP_Y && y < HOOP_Y && flat < RIM) { toss.in = true; toss.when = t; toss.sounds.add(new float[] {t, 3}); vx *= .25; vz *= .25; vy *= .6; }
            // the sloping net brings the ball back to the hands
            double bed = .82 + Math.max(0, z) * .13;
            if (y < bed && vy < 0) { y = bed; vy *= -.38; vz = vz * .7 - .45; vx *= .8; if (++quiet > 5) break; toss.sounds.add(new float[] {t, 0}); }
            if (z < -.1 && y < 1) break;
        }
        return toss;
    }
    private HoopPhysics() {}
}
