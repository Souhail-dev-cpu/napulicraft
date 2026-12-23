package dev.napuli;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** What the photo tour of volleyball and tennis does on the server. */
public final class NetStage {
    private static NetCourts.Court court;
    /** where the player should run, for the tour that plays by itself; read by the client thread */
    public static volatile Vec3 goal, look; public static volatile int left = 99, kind = -1, moment = -1, toss = -1;

    public static void arrive(ServerPlayer p, String sport) {
        p.setGameMode(GameType.SPECTATOR); SportStage.time(p.level(), 4200); goal = null;
        court = NetCourts.nearest(NetCourts.Sport.valueOf(sport), new net.minecraft.core.BlockPos(0, 60, 0)); see(p, 0);
        Napuli.LOGGER.info("[REALTEST] {} court {} {}", sport, court.block(), court.length() + "x" + court.width());
    }
    public static void see(ServerPlayer p, int n) {
        boolean t = court.sport() == NetCourts.Sport.TENNIS; double k = t ? 1.25 : 1;
        double[][] v = {{-11 * k, 6 * k, 9 * k, 1, .6, 0}, {-4, 2.2, 8 * k, 1.5, 1.4, 0}, {-15 * k, 3.2, .5, 2, 1, 0}, {2.2, 1.7, 5.6 * k, 0, 1.5, 0}};
        var e = v[n]; var from = court.place().world(new Vec3(e[0], e[1] - 1.62, e[2])); var to = court.place().world(new Vec3(e[3], e[4], e[5]));
        SportStage.look(p, from.x, from.y, from.z, to.x, to.y, to.z);
    }
    /** beside one of them, close enough to see hands and racket */
    public static void follow(ServerPlayer p, int n) {
        var g = NetCourts.open(court.id()).game; var m = g.men[n]; int s = NetGame.sign(m.side);
        var from = g.place.world(m.at.add(-s * 2.6, 1.5 - 1.62, 2.2)); var to = g.place.world(m.at.add(0, 1.15, 0)); SportStage.look(p, from.x, from.y, from.z, to.x, to.y, to.z);
    }
    public static void near(ServerPlayer p) {
        p.setGameMode(GameType.SURVIVAL); var at = court.place().world(new Vec3(-2, 0, 7)); SportStage.go(p, at.x, at.y, at.z, 180, 0);
        SportStage.ok(NetCourts.open(court.id()) != null, "the court is open");
    }
    private static NetGame.Man man(ServerPlayer p) { for (var m : NetCourts.open(court.id()).game.men) if (m.player == p) return m; return null; }
    /** once a tick: what somebody good would do */
    public static void think(ServerPlayer p) {
        var g = NetCourts.open(court.id()).game; var m = man(p); if (m == null) { goal = null; return; }
        int s = NetGame.sign(m.side); boolean tennis = g instanceof TennisGame; moment = g.view(m)[1];
        boolean mine = g.live && g.next >= 0 && g.men[g.next] == m;
        var l = mine ? g.where.add(-s * (tennis ? -.2 : .1), 0, tennis ? -s * -.85 * (g.where.z > 0 ? 1 : -1) : 0) : g.live ? m.home : moment == NetGame.WAIT ? m.home : m.at;
        goal = g.place.world(new Vec3(l.x, 0, l.z)); look = g.place.way(new Vec3(-s, 0, -.15));
        left = mine ? (int) (g.when - g.ticks) : 99; kind = mine ? m.kind : -1;
        toss = g instanceof VolleyGame v ? v.tossAt < 0 ? -1 : g.ticks - v.tossAt : ((TennisGame) g).tossAt < 0 ? -1 : g.ticks - ((TennisGame) g).tossAt;
    }
    public static String tell(ServerPlayer p) { var g = NetCourts.open(court.id()).game; var m = man(p); return m == null ? "not playing" : java.util.Arrays.toString(g.view(m)) + " rallies " + g.rallies + " touches " + g.touches + " longest " + g.longest + " said " + m.said; }
    private NetStage() {}
}
