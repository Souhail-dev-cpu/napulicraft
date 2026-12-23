package dev.napuli;

import dev.napuli.RealPlaces.Unit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;

/** How people on foot get about: along real streets, and up the stairs of a building along the way that was walked when it was chosen. */
final class RealWay {
    private RealWay() {}

    /** does one get there, or away from there, only through an androne? */
    static boolean closed(BlockPos p) {
        var home = unit(p) != null ? unit(p) : stairs(p);
        return !Androni.out(home == null ? p : home.street()).isEmpty();
    }
    static Unit unit(BlockPos p) {
        for (var unit : RealPlaces.near(p)) if (unit.contains(p)) return unit;
        return null;
    }
    private static double distance(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX(), dy = (a.getY() - b.getY()) * 3, dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
    private static int closest(Unit unit, BlockPos p) {
        int best = 0;
        for (int i = 1; i < unit.path().size(); i++) if (distance(unit.path().get(i), p) < distance(unit.path().get(best), p)) best = i;
        return best;
    }
    /** the unit whose stairs or corridor one is standing on */
    private static Unit stairs(BlockPos p) {
        Unit best = null;
        double near = 6;
        for (var unit : RealPlaces.near(p)) {
            int i = closest(unit, p);
            double d = distance(unit.path().get(i), p);
            if (i > 0 && d < near) { near = d; best = unit; }
        }
        return best;
    }

    /** the next place to walk to, a few steps away when the goal is far or upstairs */
    static BlockPos step(BlockPos at, BlockPos goal) {
        Unit from = unit(at), to = unit(goal);
        if (to != null && to == from) return goal;
        if (to != null) {
            int i = closest(to, at);
            if (distance(to.path().get(i), at) < 6 && (from == null || i > 0)) {
                if (i == to.path().size() - 1) return distance(to.path().get(i), at) < 1.6 ? goal : to.path().get(i);
                return to.path().get(i + 1);
            }
        }
        var leaving = from != null ? from : stairs(at);
        if (leaving != null) {
            // from a room one first goes to the landing
            if (from != null && distance(leaving.door(), at) > 1.6) return leaving.door();
            int i = from != null ? leaving.path().size() - 1 : closest(leaving, at);
            return i > 0 ? leaving.path().get(i - 1) : outside(at, to == null ? goal : to.street());
        }
        return outside(at, to == null ? goal : to.street());
    }
    private static boolean sameYard(List<BlockPos> leave, BlockPos goal) { var other = Androni.out(goal); return !other.isEmpty() && other.getLast().equals(leave.getLast()); }
    /** the first point of the way that is not yet reached */
    private static BlockPos next(List<BlockPos> way, BlockPos at) {
        int near = 0;
        for (int i = 1; i < way.size(); i++) if (distance(way.get(i), at) <= distance(way.get(near), at)) near = i;
        return way.get(Math.min(way.size() - 1, distance(way.get(near), at) < 1.6 ? near + 1 : near));
    }
    private static BlockPos outside(BlockPos at, BlockPos goal) {
        // out of a closed courtyard one goes through its androne, and into one as well
        var leave = Androni.out(at);
        if (!leave.isEmpty() && !leave.getLast().equals(at) && !sameYard(leave, goal)) return next(leave, at);
        var enter = Androni.out(goal);
        if (!enter.isEmpty() && leave.isEmpty()) {
            var in = new ArrayList<>(enter);
            Collections.reverse(in);
            if (at.distSqr(in.getFirst()) < 8 * 8) { in.add(goal); return next(in, at); }
            goal = in.getFirst();
        }
        if (at.distSqr(goal) < 30 * 30) return goal;
        var route = CityRoutes.between(at, goal);
        // skip the nodes behind one's back
        for (int i = 0; i < route.size(); i++) {
            var p = route.get(i);
            if (p.distSqr(at) < 5 * 5) continue;
            if (i + 1 < route.size() && route.get(i + 1).distSqr(at) < route.get(i + 1).distSqr(p)) continue;
            return p;
        }
        return goal;
    }

    /** the whole way between two places, for journeys out of sight and for the navigator */
    static List<BlockPos> whole(BlockPos from, BlockPos to) {
        Unit origin = unit(from), destination = unit(to);
        if (origin != null && origin == destination || from.distSqr(to) < 20 * 20 && origin == null && destination == null) return List.of(from.immutable(), to.immutable());
        var points = new ArrayList<BlockPos>();
        points.add(from.immutable());
        BlockPos start = from, end = to;
        if (origin != null) { var out = new ArrayList<>(origin.path()); Collections.reverse(out); points.addAll(out); start = origin.street(); }
        if (destination != null) end = destination.street();
        var leave = Androni.out(start);
        var enter = new ArrayList<>(Androni.out(end));
        if (leave.isEmpty() || !sameYard(leave, end)) {
            Collections.reverse(enter);
            points.addAll(leave);
            if (!leave.isEmpty()) start = leave.getLast();
            if (!enter.isEmpty()) end = enter.getFirst();
            if (start.distSqr(end) > 20 * 20) points.addAll(CityRoutes.between(start, end));
            points.addAll(enter);
        }
        if (destination != null) points.addAll(destination.path());
        points.add(to.immutable());
        return List.copyOf(points);
    }
}
