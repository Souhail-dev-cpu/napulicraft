package dev.napuli;

import java.util.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

/** Walks a resident about the forecourt, round the vehicles and the pumps. */
final class PumpWalker {
    /** a rectangle on the ground: middle, direction of its long side, half length and half width */
    record Box(double x, double z, double dx, double dz, double l, double w) {
        Vec3 corner(int a, int b, double y) { double u = a * (l + .02), v = b * (w + .02); return new Vec3(x + dx * u - dz * v, y, z + dz * u + dx * v); }
        boolean crossed(Vec3 a, Vec3 b) {
            double t0 = 0, t1 = 1, ax = a.x - x, az = a.z - z, bx = b.x - a.x, bz = b.z - a.z;
            double[] p = {ax * dx + az * dz, -ax * dz + az * dx}, d = {bx * dx + bz * dz, -bx * dz + bz * dx}, h = {l, w};
            for (int i = 0; i < 2; i++) {
                if (Math.abs(d[i]) < 1e-9) { if (Math.abs(p[i]) >= h[i]) return false; continue; }
                double s = (-h[i] - p[i]) / d[i], e = (h[i] - p[i]) / d[i]; if (s > e) { double q = s; s = e; e = q; }
                t0 = Math.max(t0, s); t1 = Math.min(t1, e);
            }
            return t1 - t0 > 1e-3;
        }
        static Box of(Entity v, double margin) {
            double a = Math.toRadians(v.getYRot()); boolean bike = v instanceof Motorino;
            return new Box(v.getX(), v.getZ(), -Math.sin(a), Math.cos(a), (bike ? 1.05 : 2.3) + margin, (bike ? .3 : 1.08) + margin);
        }
    }
    private final Mob body; private final PetrolStations.Station station;
    private int stuck; private double motion;
    PumpWalker(Mob body, PetrolStations.Station s) { this.body = body; station = s; }

    /** a step towards the place; true when he stands there and looks at "look" */
    boolean to(Vec3 goal, Vec3 look, FuelService service) {
        var here = body.position();
        double left = Math.hypot(goal.x - here.x, goal.z - here.z);
        if (left > .09) {
            var next = way(here, goal, service);
            double d = Math.hypot(next.x - here.x, next.z - here.z);
            motion = Math.min(.17, motion + .03);
            double step = Math.min(motion, d), sx = (next.x - here.x) / Math.max(d, 1e-6) * step, sz = (next.z - here.z) / Math.max(d, 1e-6) * step;
            turn(sx, sz, 24);
            body.move(MoverType.SELF, new Vec3(sx, -.2, sz));
            stuck = body.position().multiply(1, 0, 1).distanceToSqr(here.multiply(1, 0, 1)) < step * step * .2 ? stuck + 1 : 0;
            if (stuck > 30) { body.setPos(goal); stuck = 0; }
            return false;
        }
        motion = 0;
        return turn(look.x - here.x, look.z - here.z, 20);
    }
    private boolean turn(double x, double z, float most) {
        float yaw = (float) Math.toDegrees(Math.atan2(-x, z)), off = Mth.wrapDegrees(yaw - body.getYRot());
        body.setYRot(body.getYRot() + Math.clamp(off, -most, most)); body.setYBodyRot(body.getYRot()); body.setYHeadRot(body.getYRot());
        return Math.abs(off) <= most;
    }
    /** the next corner on the shortest way round */
    private Vec3 way(Vec3 from, Vec3 to, FuelService service) {
        var side = station.out().getClockWise(); var m = Vec3.atBottomCenterOf(station.pumps());
        var walls = new ArrayList<Box>(); var bends = new ArrayList<Vec3>();
        walls.add(new Box(m.x, m.z, side.getStepX(), side.getStepZ(), 2.78, .78));
        if (service != null) walls.add(Box.of(service.vehicle, .3));
        for (var w : walls) { var wide = new Box(w.x, w.z, w.dx, w.dz, w.l + .06, w.w + .06); for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) bends.add(wide.corner(a, b, from.y)); }
        if (clear(walls, from, to)) return to;
        int n = bends.size(); double[] cost = new double[n]; int[] back = new int[n]; boolean[] seen = new boolean[n];
        for (int i = 0; i < n; i++) { cost[i] = clear(walls, from, bends.get(i)) ? from.distanceTo(bends.get(i)) : 1e9; back[i] = -1; }
        double best = 1e9; int end = -1;
        for (int k = 0; k < n; k++) {
            int c = -1; for (int i = 0; i < n; i++) if (!seen[i] && cost[i] < 1e9 && (c < 0 || cost[i] < cost[c])) c = i;
            if (c < 0) break;
            seen[c] = true;
            if (clear(walls, bends.get(c), to) && cost[c] + bends.get(c).distanceTo(to) < best) { best = cost[c] + bends.get(c).distanceTo(to); end = c; }
            for (int i = 0; i < n; i++) if (!seen[i] && clear(walls, bends.get(c), bends.get(i)) && cost[c] + bends.get(c).distanceTo(bends.get(i)) < cost[i]) { cost[i] = cost[c] + bends.get(c).distanceTo(bends.get(i)); back[i] = c; }
        }
        if (end < 0) return to;
        while (back[end] >= 0) end = back[end];
        return bends.get(end);
    }
    /** standing right beside the car or the pump is allowed: only what goes through them is not */
    private static boolean clear(List<Box> walls, Vec3 a, Vec3 b) { for (var w : walls) if (w.crossed(a, b)) return false; return true; }
}
