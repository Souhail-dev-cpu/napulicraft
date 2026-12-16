package dev.napuli;

/**
 * The curved surfaces of the monuments as plain functions: domes, glass vaults, round columns, the arms of the colonnade.
 * The blocks underneath only give the volume; RealMonumentModel draws these surfaces at their true place.
 */
final class RealShapes {
    private RealShapes() {}
    static final float NONE = Float.NaN;

    // Piazza del Plebiscito: one circle fits both arms; the basilica stands on the axis A, its front runs along T
    static final double EX = -28.5, EZ = 28, R = 66.9, AX = .843, AZ = -.538, TX = .538, TZ = .843;
    static final double FX = -80.7, FZ = 55.1, DX = FX - AX * 34, DZ = FZ - AZ * 34;
    /** the portico of the basilica: half its width, its front and its back along the axis */
    static final double PW = 14.5, PF = .6, PB = -9.5;
    /** the circles the two rows of Doric columns stand on */
    static final double ROW1 = R + .6, ROW2 = R + 4.9, RIM = R - .1;

    static double u(double x, double z) { return (x - FX) * TX + (z - FZ) * TZ; }
    static double v(double x, double z) { return (x - FX) * AX + (z - FZ) * AZ; }

    /** height above the floor of the building of the outer (or inner) skin at an exact point, NaN where there is none */
    static float skin(String style, double x, double z, boolean inside) {
        if (style.equals("sfp")) {
            double d = Math.hypot(x - DX, z - DZ);
            if (d <= 23.2) {
                double r = inside ? 18.6 : 21.2, low = inside ? 32 : 34, high = inside ? 18.5 : 20;
                return (float) (low + high * Math.sqrt(Math.max(0, 1 - d * d / (r * r))));
            }
            double across = Math.abs(u(x, z));
            if (across <= PW + 1.5 && v(x, z) > PB - 1.5 && v(x, z) < PF + 1.5) return inside ? 16 : (float) (19.2 + Math.max(0, 7.2 - across * .47));
            double k = Math.min(Math.hypot(x - DX - TX * 26, z - DZ - TZ * 26), Math.hypot(x - DX + TX * 26, z - DZ + TZ * 26));
            return k < 10 ? (float) (19 + 9 * Math.sqrt(Math.max(0, 1 - k * k / 74))) : NONE;
        }
        if (!style.equals("galleria")) return NONE;
        double px = x - 76.8, pz = z + 284.2, d = Math.hypot(px, pz);
        if (d <= 18.6) return (float) (35 + 23 * Math.sqrt(Math.max(0, 1 - d * d / (18.6 * 18.6))));
        double w = Math.min(Math.abs(px * .998 + pz * .062), Math.abs(-px * .045 + pz * .999));
        return (float) (25 + 8 * Math.sqrt(Math.max(0, 1 - w * w / (8.8 * 8.8))));
    }

    /** axis x, axis z and radius of the free-standing column whose axis falls in this cell; null when there is none */
    static double[] column(String style, int x, int z) {
        if (!style.equals("sfp")) return null;
        double cx = x + .5, cz = z + .5, a = Math.atan2(cz - EZ, cx - EX);
        for (double row : new double[] {ROW1, ROW2}) {
            double step = 3.7 / (R + 1), k = Math.rint(a / step) * step, px = EX + Math.cos(k) * row, pz = EZ + Math.sin(k) * row;
            if (Math.floor(px) == x && Math.floor(pz) == z && !(Math.abs(u(px, pz)) < 16 && v(px, pz) > -14)) return new double[] {px, pz, .56};
        }
        double b = Math.rint(Math.atan2(cz - DZ, cx - DX) / (2 * Math.PI) * 34) * 2 * Math.PI / 34, qx = DX + Math.cos(b) * 15.2, qz = DZ + Math.sin(b) * 15.2;
        if (Math.floor(qx) == x && Math.floor(qz) == z) return new double[] {qx, qz, .62};
        double across = u(cx, cz), at = 1.9 + 4.1 * Math.max(0, Math.rint((Math.abs(across) - 1.9) / 4.1));
        if (at > 11) return null;
        double s = Math.signum(across) * at, px = FX + TX * s - AX * .75, pz = FZ + TZ * s - AZ * .75;
        return Math.floor(px) == x && Math.floor(pz) == z ? new double[] {px, pz, .78} : null;
    }
}
