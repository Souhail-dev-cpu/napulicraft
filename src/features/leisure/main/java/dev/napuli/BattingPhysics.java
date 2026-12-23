package dev.napuli;

/**
 * The batting cage: the machine stands fourteen metres away, the ball drops and slows on its way like a real one,
 * and what the bat sends back depends on when and where it meets the ball. x to the batter's right, z towards the batter.
 */
public final class BattingPhysics {
    public static final double MACHINE = 14, RELEASE = 1.35, G = 9.81, MASS = .145, WINDUP = 1.1, SWING = .13;
    public static final int[] SPEEDS = {75, 100, 125};
    /** how far from the middle of the bat the ball may be, and how early or late the swing */
    static final double WIDE = .27, HIGH = .078, LATE = .052;
    private static final double DRAG = .5 * 1.2 * .0042 * .36 / MASS;

    public record Pitch(double kmh, double x, double y) {
        double speed() { return kmh / 3.6; }
        /** exactly the speed on the machine, all the way to the plate */
        public double flight() { return MACHINE / speed(); }
        /** position after t seconds: straight to the point it was thrown at, on a falling curve */
        public double[] at(double t) {
            double k = t / flight(), T = flight();
            double vy = (y - RELEASE + .5 * G * T * T) / T;
            return new double[] {x * k, RELEASE + vy * t - .5 * G * t * t, MACHINE * (1 - k)};
        }
        boolean strike() { return Math.abs(x) < .24 && y > .5 && y < 1.12; }
    }
    static Pitch pitch(int level, java.util.Random random) {
        return new Pitch(SPEEDS[level], (random.nextDouble() - .5) * .42, .6 + random.nextDouble() * .48);
    }

    public enum Outcome { PRESA, STRIKE, FOUL, A_TERRA, VALIDA, VOLATA, FUORICAMPO }
    /** exit speed in km/h, launch and spray in degrees (spray positive to the right), metres in the open air */
    public record Hit(Outcome outcome, double kmh, double launch, double spray, double metres) {}
    static final Hit TAKEN = new Hit(Outcome.PRESA, 0, 0, 0, 0);

    /** when: seconds between the bat crossing the plate and the ball (negative early); aim: middle of the bat */
    public static Hit swing(Pitch pitch, double when, double aimX, double aimY) {
        double dx = (pitch.x - aimX) / WIDE, dy = (pitch.y - aimY) / HIGH, dt = when / (LATE * Math.min(1.7, 130 / pitch.kmh));
        if (Math.abs(dx) > 1 || Math.abs(dy) > 1 || Math.abs(dt) > 1) return new Hit(Outcome.STRIKE, 0, 0, 0, 0);
        double sweet = (1 - dx * dx * .55) * (1 - dy * dy * .7) * (1 - dt * dt * .25);
        double kmh = sweet * (118 + .38 * pitch.kmh);
        // under the ball it goes up, over it goes into the ground; early is pulled to the left
        double launch = 13 + dy * 46, spray = dt * 58 + dx * 6;
        double metres = fly(kmh / 3.6, Math.toRadians(launch), pitch.y);
        var outcome = Math.abs(spray) > 45 ? Outcome.FOUL : launch < 4 ? Outcome.A_TERRA : metres > 98 && launch > 12 ? Outcome.FUORICAMPO : launch > 34 || metres > 72 ? Outcome.VOLATA : Outcome.VALIDA;
        return new Hit(outcome, kmh, launch, spray, metres);
    }
    static double fly(double v, double launch, double y) {
        double vx = v * StrictMath.cos(launch), vy = v * StrictMath.sin(launch), x = 0, step = .01;
        for (int i = 0; i < 1200 && y > 0; i++) {
            double s = Math.sqrt(vx * vx + vy * vy);
            vx -= DRAG * s * vx * step; vy -= (G * (vy > 0 || s > 20 ? .82 : 1) + DRAG * s * vy) * step;
            x += vx * step; y += vy * step;
        }
        return x;
    }
    static int points(Outcome o) {
        return switch (o) { case FUORICAMPO -> 10; case VALIDA -> 5; case VOLATA -> 3; case A_TERRA -> 1; default -> 0; };
    }
    private BattingPhysics() {}
}
