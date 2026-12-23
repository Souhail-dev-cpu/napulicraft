package dev.napuli.client;

import dev.napuli.GameTable;
import net.minecraft.world.phys.Vec3;

/** The camera of the games: fixed in the local metres of a table, eased from one place to the next. */
public final class GameView {
    private static GameTable table;
    private static double x, y, z, yaw, pitch, fov;
    private static boolean body;
    private static double tx, ty, tz, tyaw, tpitch, tfov;
    private static long last;
    private GameView() {}

    static void look(GameTable on, double cx, double cy, double cz, double ax, double ay, double az, double wide, boolean showBody) {
        double dx = ax - cx, dy = ay - cy, dz = az - cz;
        tx = cx; ty = cy; tz = cz; tfov = wide; body = showBody;
        tyaw = Math.atan2(dx, -dz); tpitch = -Math.atan2(dy, Math.hypot(dx, dz));
        if (table != on) { table = on; x = tx; y = ty; z = tz; yaw = tyaw; pitch = tpitch; fov = tfov; last = System.nanoTime(); }
    }
    static void ease() {
        long now = System.nanoTime();
        double k = 1 - Math.exp(-(now - last) / 1e9 * 9);
        last = now;
        x += (tx - x) * k; y += (ty - y) * k; z += (tz - z) * k; fov += (tfov - fov) * k; pitch += (tpitch - pitch) * k;
        yaw += Math.IEEEremainder(tyaw - yaw, 2 * Math.PI) * k;
    }
    static void close() { table = null; }
    static boolean on(GameTable t) { return table == t; }

    public static boolean active() { return table != null && !table.isRemoved(); }
    public static boolean showBody() { return body; }
    public static Vec3 position() { return table.toWorld(x, y, z); }
    public static float yaw() { return table.getYRot() + (float) Math.toDegrees(yaw); }
    public static float pitch() { return (float) Math.toDegrees(pitch); }
    public static float fov() { return (float) fov; }

    /** local metres to the screen, or null when behind the lens */
    static double[] project(double px, double py, double pz, int width, int height) {
        double dx = px - x, dy = py - y, dz = pz - z, sy = Math.sin(yaw), cy = Math.cos(yaw), sp = Math.sin(pitch), cp = Math.cos(pitch);
        double f = dx * sy * cp - dy * sp - dz * cy * cp, r = dx * cy + dz * sy, u = dx * sy * sp + dy * cp - dz * cy * sp;
        if (f < .05) return null;
        double k = height / 2. / Math.tan(Math.toRadians(fov) / 2) / f;
        return new double[] {width / 2. + r * k, height / 2. - u * k, k};
    }
    /** direction of the ray under a point of the screen */
    private static double[] ray(double mx, double my, int width, int height) {
        double k = Math.tan(Math.toRadians(fov) / 2) / (height / 2.), r = (mx - width / 2.) * k, u = (height / 2. - my) * k, sy = Math.sin(yaw), cy = Math.cos(yaw), sp = Math.sin(pitch), cp = Math.cos(pitch);
        return new double[] {sy * cp + r * cy + u * sy * sp, -sp + u * cp, -cy * cp + r * sy - u * cy * sp};
    }
    /** x and z under the cursor on a table h metres high */
    static double[] onFloor(double mx, double my, int width, int height, double h) {
        var d = ray(mx, my, width, height);
        if (Math.abs(d[1]) < 1e-5) return null;
        double t = (h - y) / d[1];
        return t < 0 ? null : new double[] {x + d[0] * t, z + d[2] * t};
    }
    /** x and y under the cursor on an upright plane */
    static double[] onWall(double mx, double my, int width, int height, double plane) {
        var d = ray(mx, my, width, height);
        if (Math.abs(d[2]) < 1e-5) return null;
        double t = (plane - z) / d[2];
        return t < 0 ? null : new double[] {x + d[0] * t, y + d[1] * t};
    }
}
