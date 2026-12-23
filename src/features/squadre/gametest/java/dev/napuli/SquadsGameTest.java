package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;

/** Teams: calendars, tables, halls inside the real buildings, try-out, contract, training for members only, a match that counts. */
public final class SquadsGameTest {
    @GameTest public void calendarsAreFair(GameTestHelper h) {
        for (var s : TeamSport.values()) for (boolean top : new boolean[] {true, false}) {
            var rounds = s.rounds(top); int n = s.division(top).size(); h.assertTrue(rounds.size() == (top ? n - 1 : 2 * (n - 1)) && rounds.size() < TeamSport.SEASON, "rounds " + rounds.size());
            var pairs = new HashMap<String, Integer>(); var home = new HashMap<String, Integer>();
            for (var r : rounds) { var seen = new HashSet<String>(); for (var g : r) { h.assertTrue(seen.add(g.home()) && seen.add(g.away()), "once a day"); pairs.merge(g.home().compareTo(g.away()) < 0 ? g.home() + g.away() : g.away() + g.home(), 1, Integer::sum); home.merge(g.home(), 1, Integer::sum); } h.assertTrue(seen.size() == n, "everybody plays"); }
            h.assertTrue(pairs.size() == n * (n - 1) / 2 && pairs.values().stream().allMatch(k -> k == (top ? 1 : 2)), "everybody meets everybody"); h.assertTrue(home.values().stream().allMatch(k -> Math.abs(k - rounds.size() / 2.) <= 2), "home matches " + home);
            var table = Squads.table(h.getLevel(), s, top, 0, TeamSport.SEASON); int won = table.stream().mapToInt(TeamSport.Row::won).sum(); h.assertTrue(won == rounds.size() * n / 2 && table.stream().allMatch(r -> r.played() == rounds.size()), "one winner a match");
            Napuli.LOGGER.info("[SQUADRE] {} {}: {} {} pt, last {} {} pt", s, top, table.getFirst().club().name(), table.getFirst().points(), table.getLast().club().name(), table.getLast().points());
        }
        h.succeed();
    }
    @GameTest public void theHallsFitInTheRealBuildings(GameTestHelper h) {
        var map = RealMap.get();
        for (var hall : Halls.values()) {
            var b = hall.building(); h.assertTrue(b != null && hall.sport() != null && hall.sport().club(hall.club) != null, hall + " is a building with a club"); int low = 999, out = 0, walls = 0; var place = hall.place();
            for (double x = -hall.length() - .8; x <= hall.length() + .8; x += .5) for (double z = -hall.width() - .8; z <= hall.width() + .8; z += .5) { var p = BlockPos.containing(place.world(new net.minecraft.world.phys.Vec3(x, 0, z))); if (map.building(p.getX(), p.getZ()) != b) out++; else { if (map.wall(p.getX(), p.getZ()) != 0) walls++; low = Math.min(low, RealFacades.top(map, b, p.getX(), p.getZ()) - hall.floor() + 1); } }
            int bad = 0; for (var m : hall.machines()) if (map.building(m.getX(), m.getZ()) != b || map.wall(m.getX(), m.getZ()) != 0) { bad++; Napuli.LOGGER.info("[SQUADRE] machine out {}", m); }
            long units = java.util.stream.StreamSupport.stream(RealPlaces.units().spliterator(), false).filter(u -> u.toString().contains("x=" + b.stairX() + ",") ).count();
            Napuli.LOGGER.info("[SQUADRE] {}: {} base {} height {} over the court {}, outside {}, in walls {}, machines out {}, homes {}, door {}, seats {}", hall, b.name(), b.base(), b.height(), low, out, walls, bad, RealPlaces.units(RealPlaces.key(b.stairX(), b.stairZ())).size(), hall.door(), hall.seats().size());
            h.assertTrue(out == 0 && walls == 0 && bad == 0 && low >= (hall.sport() == TeamSport.BASKET ? 7 : 6), hall + " outside " + out + " walls " + walls + " machines " + bad + " height " + low);
        }
        h.succeed();
    }
    private static HallTeam hall(GameTestHelper h, Halls where) {
        for (int x = where.x1 >> 4; x <= where.x2 >> 4; x++) for (int z = where.z1 >> 4; z <= where.z2 >> 4; z++) { h.getLevel().setChunkForced(x, z, true); h.getLevel().getChunk(x, z); } return new HallTeam(h.getLevel(), where);
    }
    private static void free(GameTestHelper h, HallTeam t) { var w = t.hall; t.close(); for (int x = w.x1 >> 4; x <= w.x2 >> 4; x++) for (int z = w.z1 >> 4; z <= w.z2 >> 4; z++) h.getLevel().setChunkForced(x, z, false); }
    /** a player who never moves must not stop the match, whatever happens */
    @GameTest(maxTicks = 600) public void nobodyWaitsForAPlayerWhoStandsStill(GameTestHelper h) {
        var where = Halls.CANGIANI; var t = hall(h, where); var p = PhoneServicesGameTest.player(h, "Statua"); int stuck = 0; Squads.sign(p, where.club); if (Squads.career(p, where.sport()) == null) { Squads.mark(p, "ruolo/" + where.club, 1); Squads.judged(p, where.club, "", 80, 50); Squads.sign(p, where.club); }
        for (int n = 0; n < 24; n++) {
            for (int i = 0; i < 200; i++) t.tick(); t.league(p, n % 6, Squads.beginner(where.sport(), 1), where.club, "prova/" + n, true); int k = 0; while (!t.now.settled && k++ < 16000) t.tick();
            if (!t.now.settled) { stuck++; var g = t.volley; Napuli.LOGGER.info("[SQUADRE] stuck role {} {}-{} live {} next {} serve {} ticks {} when {} tossAt {} pause {}", n % 6, g.points[0], g.points[1], g.live, g.next, g.server, g.ticks, g.when, g.tossAt, g.pause); for (var m : g.men) Napuli.LOGGER.info("[SQUADRE] stuck {} {} at {} busy {} hitAt {} cold {} {}", m.side, m.slot, m.at, m.busy, m.hitAt, m.cold, m.player != null); }
            for (int i = 0; i < 120; i++) t.tick();
        }
        free(h, t); h.assertTrue(stuck == 0, "matches that never end: " + stuck); h.succeed();
    }
    @GameTest(maxTicks = 600) public void fromTheTryoutToTheMatch(GameTestHelper h) {
        for (var where : new Halls[] {Halls.CAMALDOLI, Halls.CANGIANI}) {
            var s = where.sport(); var t = hall(h, where); var p = PhoneServicesGameTest.player(h, "Provino" + where.ordinal()); var city = h.getLevel(); int k = 0;
            for (int i = 0; i < 400; i++) t.tick(); h.assertTrue(!t.busy() && t.people.size() >= s.each * 2 + 1, "the team trains: " + t.people.size());
            // somebody who only stands there does not get in
            t.tryout(p, 1, Squads.beginner(s, 1)); h.assertTrue(Squads.isPlaying(p) && t.players().size() == 1, "in the match"); while (!t.now.settled && k++ < 12000) t.tick();
            if (t.basket != null) { var g = t.basket; Napuli.LOGGER.info("[SQUADRE] state kind {} clock {} action {} dead {} owner {} target {} shooter {} live {} touched {} scored {} shot {} at {} over {} ball {} poss {} inb {} ticks {} points {} {}", t.now.kind, g.clock, g.shotClock, g.dead, g.owner, g.target, g.shooter, g.live, g.touched, g.scored, g.shot, g.ticks - g.shotAt, g.over, g.ball, g.poss, g.inbounder, g.ticks, g.points[0], g.points[1]); }
            h.assertTrue(t.now.settled && Squads.mark(p, "provino/" + where.club) >= 0 && Squads.mark(p, "passato/" + where.club) < 0, "who does nothing is not taken: " + Squads.grade(t, p, 0, 0) + " " + where + " settled " + t.now.settled + " after " + k + " marks " + Squads.mark(p, "provino/" + where.club) + " " + Squads.mark(p, "passato/" + where.club) + " far " + where.far(p.blockPosition()) + " " + p.isAlive() + p.isPassenger() + p.isSpectator() + (p.level() == city)); h.assertTrue(Squads.sign(p, where.club) == 0, "no contract"); for (int i = 0; i < 100; i++) t.tick(); h.assertTrue(!t.busy() && !Squads.isPlaying(p), "the hall is free again");
            // passed
            Squads.mark(p, "ruolo/" + where.club, 1); Squads.judged(p, where.club, "", 80, 50); Squads.sign(p, where.club); var c = Squads.career(p, s); h.assertTrue(c != null && c.club().equals(where.club) && c.role() == 1, "signed"); h.assertTrue(Squads.may(p, s, s.club(s == TeamSport.BASKET ? "b_napoli" : "v_napoli")) == false, "the first division wants more");
            h.assertTrue(Squads.machine(p, where.machines().getFirst()) && !Squads.machine(PhoneServicesGameTest.player(h, "Altro"), where.machines().getFirst()), "machines for members");
            // training makes better
            int before = c.skills().get(4); Squads.trained(p, t, 4, 10); h.assertTrue(Squads.career(p, s).skills().get(4) == before + 3, "+3"); for (int i = 0; i < 60; i++) t.tick();
            // the match: paid, kept, in the table
            var club = s.club(where.club); var game = s.rounds(false).get(2).stream().filter(g -> g.home().equals(club.id()) || g.away().equals(club.id())).findFirst().orElseThrow(); boolean home = game.home().equals(club.id()); String key = Squads.key(s, Squads.season(Squads.day(city)), false, 2, game); int cash = NapoliStreet.cash(p);
            t.league(p, 1, Squads.career(p, s).skills(), home ? game.away() : game.home(), key, home); k = 0; while (!t.now.settled && k++ < 24000) t.tick(); h.assertTrue(t.now.settled && city.getAttachedOrElse(Squads.RESULTS, Map.of()).containsKey(key), "the result is kept"); h.assertTrue(NapoliStreet.cash(p) >= cash + Squads.appearance(club) && Squads.career(p, s).matches() == 1, "paid " + (NapoliStreet.cash(p) - cash));
            if (t.basket != null) for (var m : t.basket.men) Napuli.LOGGER.info("[SQUADRE] who {} {} {} at {} shots {} made {} passes {} lost {} skill {} npc {}", where, m.side, m.slot, m.at, m.shots, m.made, m.passes, m.lost, m.shoot, m.npc == null ? "P" : m.npc.tickCount);
            if (t.volley != null) for (var m : t.volley.men) Napuli.LOGGER.info("[SQUADRE] who {} {} {} at {} points {} bumps {} sets {} err {} skill {}", where, m.side, m.slot, m.at, m.points, m.bumps, m.sets, m.errors, m.skill);
            Napuli.LOGGER.info("[SQUADRE] {} {} in {} s", where, city.getAttached(Squads.RESULTS).get(key), k / 20);
            Squads.forfeit(p, t); h.assertTrue(!Squads.isPlaying(p), "out"); free(h, t);
        }
        h.succeed();
    }
    /** a robot does the exercises of basketball: who stands in the right place gets points, who stands still does not */
    @GameTest(maxTicks = 600) public void everyBasketDrillCanBeDone(GameTestHelper h) {
        int stops = 0, rounds = 0;
        for (int what = 0; what < 5; what++) for (boolean tries : new boolean[] {true, false}) for (int again = 0; again < (what == 3 && tries ? 12 : 1); again++) {
            var g = new BasketMatch(h.getLevel(), TeamMatchGameTest.place(h), 9999); g.dead = 0; int role = 1; var m = g.men[role]; var p = PhoneServicesGameTest.player(h, "Allievo"); m.player = p; for (float x : new float[] {m.shoot = m.handle = m.pass = m.guard = m.legs = .6f}) ;
            for (var o : g.men) if (o != m && (what == 2 && (o.side == 0 || o.slot < 2) || what == 3 && o.side == 1 && o.slot == role)) { var at = what == 3 ? new net.minecraft.world.phys.Vec3(-4, 0, 0) : o.side == 0 ? HoopsDrill.mate(o.slot < role ? o.slot : o.slot - 1) : new net.minecraft.world.phys.Vec3(1.6, 0, 0); o.npc = TeamMatchGameTest.man(h, g.place.world(at)); o.at = at; }
            var got = new int[] {-1}; var d = new HoopsDrill(g, m, what, n -> got[0] = n); var at = d.start(); int t = 0, held = 0;
            while (got[0] < 0 && t++ < 4000) {
                if (tries) { var goal = what == 3 ? g.guard(m).at.lerp(BasketMatch.ring(1), .16) : what == 2 ? d.start() : d.target; if (goal != null) { var w = goal.subtract(at); double far = w.horizontalDistance(); at = at.add(far < .25 ? w : w.scale(.25 / far)); } }
                var look = what == 2 && d.target != null ? d.target.subtract(at) : what == 3 ? g.ball.subtract(at) : BasketMatch.ring(0).subtract(at); var w = g.place.world(at); var l = g.place.way(look); p.setPos(w); p.setYRot(HallTeam.yaw(l.x, l.z)); p.setXRot(0); g.tick(); d.tick();
                if (!tries) continue; if (what == 0 && g.owner == role && g.shot == null && t % 5 == 0 && Math.hypot(d.target.x - at.x, d.target.z - at.z) < .4) { g.shoot(role); held = 0; } if (what == 0 && g.shot != null && ++held == BasketGame.BEST) g.release(role); if (what == 2 && g.owner == role && t % 7 == 0) g.pass(role); if (what == 3 && t % 24 == 0) g.steal(role);
            }
            Napuli.LOGGER.info("[SQUADRE] basket drill {} {}: {} in {} s", what, tries ? "done" : "standing still", got[0], t / 20); h.assertTrue(got[0] >= 0, "it ends"); if (what == 3 && tries) { stops += got[0]; rounds++; } else if (tries) h.assertTrue(got[0] >= 4, "drill " + what + " can be done: " + got[0]); else h.assertTrue(got[0] <= (what == 3 ? 8 : what == 2 ? 1 : 2), "standing still is not enough in " + what + ": " + got[0]);
            for (var o : g.men) if (o.npc != null) o.npc.discard(); g.close();
        }
        Napuli.LOGGER.info("[SQUADRE] one against one: {} of 10 on average", stops / (double) rounds); h.assertTrue(stops >= rounds * 4.5, "one can stop the attack about every other time: " + stops / (double) rounds);
        h.succeed();
    }
}
