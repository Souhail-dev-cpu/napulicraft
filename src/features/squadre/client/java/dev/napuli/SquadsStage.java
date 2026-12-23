package dev.napuli;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** What the photo tour of the teams does on the server. */
public final class SquadsStage {
    public static volatile boolean ready; public static volatile Vec3 goal, look; public static volatile boolean passing; public static volatile int owner = -9, me = -1, kind = -1, left = 99, toss = -1, moment = -1; public static volatile double range = 9, gap;
    private static Halls hall;
    public static void go(ServerPlayer p, String name) { hall = Halls.valueOf(name); ready = false; p.setGameMode(GameType.SPECTATOR); SportStage.time(p.level(), 4200); var m = hall.middle(); SportStage.look(p, m.x, m.y + 4, m.z, m.x + 3, m.y + 2, m.z); }
    public static void check() { ready = Squads.open(hall) != null; }
    /** in the coordinates of the court */
    public static void see(ServerPlayer p, double x, double y, double z, double tx, double ty, double tz) { p.setGameMode(GameType.SPECTATOR); var pl = hall.place(); var a = pl.world(new Vec3(x, y - 1.62, z)); var b = pl.world(new Vec3(tx, ty, tz)); SportStage.look(p, a.x, a.y, a.z, b.x, b.y, b.z); }
    public static void door(ServerPlayer p) { p.setGameMode(GameType.SPECTATOR); var d = hall.door(); var m = hall.middle(); SportStage.look(p, d.getX() + .5 + (d.getX() + .5 - m.x) * .15, d.getY() + .4, d.getZ() + .5 + (d.getZ() + .5 - m.z) * .5, d.getX() + .5, d.getY() + 1, d.getZ() + .5); }
    public static void gym(ServerPlayer p) { p.setGameMode(GameType.SPECTATOR); var a = hall.machines().get(0); var b = hall.machines().get(5); double cx = (a.getX() + b.getX()) / 2. + .5, cz = (a.getZ() + b.getZ()) / 2. + .5; var m = hall.middle(); var way = new Vec3(m.x - cx, 0, m.z - cz).normalize(); SportStage.look(p, cx + way.x * 6, a.getY() + 1.2, cz + way.z * 6 - 3, cx, a.getY() + .7, cz); }
    public static void in(ServerPlayer p) { p.setGameMode(GameType.SURVIVAL); var w = hall.place().world(new Vec3(0, 0, hall.width() + 1.4)); SportStage.go(p, w.x, w.y, w.z, 0, 0); }
    /** the five bodies side by side, with a shirt on */
    public static void bodies(ServerPlayer p) {
        var pl = hall.place(); for (var b : Build.values()) { var w = pl.world(new Vec3(-1, 0, (b.ordinal() - 2) * 1.5)); var n = NapoliResident.spawn(p.level(), NapoliResident.Role.FOOTBALL_PLAYER, net.minecraft.core.BlockPos.containing(w), 0); n.setNoAi(true); n.setEmploymentAppearance(NapoliResident.Role.FOOTBALL_PLAYER, b.ordinal() * 9); n.setPos(w); var l = pl.way(new Vec3(-1, 0, 0)); float yaw = (float) Math.toDegrees(Math.atan2(-l.x, l.z)); n.setYRot(yaw); n.setYBodyRot(yaw); n.setYHeadRot(yaw); n.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, FootballKits.shirt("b_camaldoli", false, false)); n.setCustomName(net.minecraft.network.chat.Component.literal(b.title)); n.setCustomNameVisible(true); Physique.dress(n, b); }
        see(p, -5.6, 1.6, 0, -1, 1, 0);
    }
    /** the ones who train go out of the picture */
    public static void clear() { var o = Squads.open(hall); if (o != null) o.people.forEach(n -> n.setPos(n.getX(), -60, n.getZ())); }
    public static void alone(ServerPlayer p) { p.setGameMode(GameType.SURVIVAL); var o = Squads.open(hall); if (o != null) o.people.forEach(n -> n.setPos(n.getX(), -60, n.getZ())); var a = hall.place().world(new Vec3(-hall.length() + 2, 0, hall.width() + 1.6)); SportStage.look(p, a.x, a.y, a.z, a.x + hall.place().way(new Vec3(0, 0, -1)).x, a.y + 1.62, a.z + hall.place().way(new Vec3(0, 0, -1)).z); p.setGameMode(GameType.SURVIVAL); }
    public static void body(ServerPlayer p, int fat, int muscle) { Physique.set(p, fat, muscle); }
    public static void shirt(ServerPlayer p) { p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, FootballKits.shirt("b_camaldoli", false, false)); }
    /** the steepest street near the hall, from the top */
    public static void slope(ServerPlayer p) {
        var m = hall.middle(); double best = 0; Vec3 from = m, way = new Vec3(1, 0, 0); for (int x = -90; x <= 90; x += 4) for (int z = -90; z <= 90; z += 4) for (int k = 0; k < 8; k++) { double a = k * Math.PI / 4, X = m.x + x, Z = m.z + z, h0 = RealSlope.height(X, Z), h1 = RealSlope.height(X + Math.cos(a) * 9, Z + Math.sin(a) * 9), h2 = RealSlope.height(X + Math.cos(a) * 18, Z + Math.sin(a) * 18); if (Double.isNaN(h0) || Double.isNaN(h1) || Double.isNaN(h2)) continue; double d = Math.min(h0 - h1, h1 - h2); if (d > best && d < 3) { best = d; from = new Vec3(X, h0, Z); way = new Vec3(Math.cos(a), 0, Math.sin(a)); } }
        Napuli.LOGGER.info("[REALTEST] slope {} at {} way {}", best, from, way); SportStage.look(p, from.x, from.y + .1, from.z, from.x + way.x * 5, from.y + 1.4, from.z + way.z * 5); p.setGameMode(GameType.SURVIVAL);
    }
    public static void member(ServerPlayer p, String club, int role) { var s = TeamSport.with(club); Squads.career(p, s, new Squads.Career(club, role, List.of(72, 70, 68, 71, 73), 6, 4, 38, 11)); }
    public static void football(ServerPlayer p) { SportStage.pitch(p); p.setGameMode(GameType.SURVIVAL); }
    public static void tell(String what) { var o = Squads.open(hall); if (o == null) return; if (o.basket != null) { var g = o.basket; for (var m : g.men) if (m.player != null) Napuli.LOGGER.info("[REALTEST] {}: {}-{} points {} assists {} rebounds {} steals {} shots {}/{} lost {}", what, g.points[0], g.points[1], m.points, m.assists, m.rebounds, m.steals, m.made, m.shots, m.lost); } if (o.volley != null) for (var m : o.volley.men) if (m.player != null) Napuli.LOGGER.info("[REALTEST] {}: {}-{} points {} bumps {} sets {} blocks {} errors {}", what, o.volley.points[0], o.volley.points[1], m.points, m.bumps, m.sets, m.blocks, m.errors); }
    /** once a tick: where somebody who knows the game would go */
    public static void think(ServerPlayer p) {
        var h = Squads.PLAYING.get(p.getUUID()); if (h == null) { goal = null; owner = -9; moment = -1; return; } var pl = h.place;
        if (h.basket != null) {
            var g = h.basket; passing = h.drill != null && h.now.drill == HoopsDrill.PASSES; me = h.slot(p); var m = g.men[me]; owner = g.owner; moment = g.moment(me); range = BasketMatch.range(m.at, 0); gap = g.gap(m); Vec3 to;
            if (h.drill != null) to = h.drill.target != null && h.now.drill != HoopsDrill.PASSES ? h.drill.target : h.now.drill == HoopsDrill.STOPS ? g.guard(m).at.lerp(BasketMatch.ring(1), .16) : m.at;
            else if (owner == me) to = range > 6.2 ? BasketMatch.court(new Vec3(m.at.z * .7, 0, 5), 0) : m.at.add(BasketMatch.ring(0).subtract(m.at).normalize().scale(2));
            else if (g.poss == 0) to = BasketMatch.court(new Vec3(5.2, 0, 4.6), 0); else to = g.guard(m).at.lerp(BasketMatch.ring(1), .16);
            if (g.owner < 0 && g.dead == 0 && g.target < 0 && h.drill == null) to = g.ball.add(g.velocity.scale(4));
            goal = pl.world(new Vec3(to.x, 0, to.z)); var l = h.drill != null && h.now.drill == HoopsDrill.PASSES && h.drill.target != null ? h.drill.target.subtract(m.at) : g.poss == 0 ? BasketMatch.ring(0).subtract(m.at) : g.ball.subtract(m.at); look = pl.way(new Vec3(l.x, 0, l.z));
        } else {
            var g = h.volley; NetGame.Man m = null; for (var o : g.men) if (o.player == p) m = o; if (m == null) return; me = m.slot; int s = NetGame.sign(m.side); moment = g.view(m)[1]; boolean mine = g.live && g.next >= 0 && g.men[g.next] == m;
            var l = mine ? g.where.add(-s * .1, 0, 0) : m.home; goal = pl.world(new Vec3(l.x, 0, l.z)); look = pl.way(new Vec3(-s, 0, -.15)); left = mine ? (int) (g.when - g.ticks) : 99; kind = mine ? m.kind : -1; toss = g.tossAt < 0 ? -1 : g.ticks - g.tossAt;
        }
    }
    private SquadsStage() {}
}
