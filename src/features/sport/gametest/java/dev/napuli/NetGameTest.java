package dev.napuli;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;

/** Volleyball and tennis: the curve of the ball, whole matches between residents, and somebody who presses at the right moment. */
public final class NetGameTest {
    private static NetGame.Place place(GameTestHelper h) {
        var c = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(0, 70, 0)));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) h.getLevel().getChunk((BlockPos.containing(c).getX() >> 4) + x, (BlockPos.containing(c).getZ() >> 4) + z);
        return new NetGame.Place(c, .6, .8);
    }
    private static <T extends NetGame> T people(T g) {
        for (var m : g.men) { var w = g.place.world(m.home); var npc = NapoliResident.create(g.city, NapoliResident.Role.PASSERBY, BlockPos.containing(w), 0); npc.setNoAi(true); npc.setPos(w); g.city.addFreshEntity(npc); m.npc = npc; m.at = m.home; }
        return g;
    }
    private static void end(NetGame g) { for (var m : g.men) if (m.npc != null) m.npc.discard(); g.close(); }

    @GameTest public void theCurveGoesWhereItIsAimed(GameTestHelper h) {
        var a = new Vec3(-6, .85, 2); var b = new Vec3(4, .15, -3);
        var arc = NetGame.arc(a, b, 5, 10); double t = arc.down(.15);
        h.assertTrue(arc.at(t).distanceTo(b) < 1e-6 && Math.abs(arc.top() - 5) < 1e-9, "The arc lands there");
        var flat = NetGame.shot(new Vec3(-1, 2.85, 0), b, .6, 2.6, 0);
        h.assertTrue(flat.at(flat.cross()).y >= 2.6 && flat.at(flat.down(.15)).distanceTo(b) < 1e-6, "Over the net and in");
        var p = new NetGame.Place(new Vec3(5, 60, 5), .6, .8); h.assertTrue(p.local(p.world(a)).distanceTo(a) < 1e-9, "There and back");
        h.succeed();
    }
    @GameTest public void volleyballMatchesHaveRealRallies(GameTestHelper h) {
        double touches = 0, rallies = 0; int spikes = 0;
        for (int k = 0; k < 6; k++) {
            float skill = k < 2 ? .3f : k < 4 ? .55f : .9f; var g = people(new VolleyGame(h.getLevel(), place(h))); g.skill = skill; int t = 0;
            while (g.over == 0 && t++ < 20000) g.tick();
            Napuli.LOGGER.info("[SPORT] VOLLEY skill {}: {}-{} in {} s, {} rallies, {} touches, longest {}, spikes {}, blocks {}, dives {}, aces {}, serves lost {}, nets {}", skill, g.points[0], g.points[1], t / 20, g.rallies, g.touches, g.longest, g.spikes, g.blocks, g.dives, g.aces, g.faults, g.netted);
            h.assertTrue(g.over > 0 && Math.max(g.points[0], g.points[1]) >= 15, "It ends"); touches += g.touches; rallies += g.rallies; spikes += g.spikes; end(g);
        }
        h.assertTrue(touches / rallies > 4.5 && spikes / rallies > .8, "Rallies " + touches / rallies + ", spikes " + spikes / rallies);
        h.succeed();
    }
    @GameTest public void tennisMatchesHaveRealRallies(GameTestHelper h) {
        double strokes = 0, rallies = 0;
        for (int k = 0; k < 6; k++) {
            float skill = k < 2 ? .3f : k < 4 ? .55f : .9f; var g = people(new TennisGame(h.getLevel(), place(h))); g.skill = skill; int t = 0;
            while (g.over == 0 && t++ < 30000) g.tick();
            Napuli.LOGGER.info("[SPORT] TENNIS skill {}: {}-{} in {} s, {} points, {} strokes, longest {}, aces {}, faults {}, winners {}", skill, g.games[0], g.games[1], t / 20, g.rallies, g.touches, g.longest, g.aces, g.faults, g.winners);
            if (g.over == 0) Napuli.LOGGER.info("[SPORT] STUCK live {} pause {} ball {} curve {} next {} where {} when {} ticks {} men {} {} busy {} {} hitAt {} {} server {} toss {}", g.live, g.pause, g.ball, g.curve, g.next, g.where, g.when, g.ticks, g.men[0].at, g.men[1].at, g.men[0].busy, g.men[1].busy, g.men[0].hitAt, g.men[1].hitAt, g.server, g.tossAt);
            h.assertTrue(g.over > 0, "It ends"); strokes += g.touches; rallies += g.rallies; end(g);
        }
        h.assertTrue(strokes / rallies > 3 && strokes / rallies < 25, "Strokes a point " + strokes / rallies);
        h.assertTrue(TennisGame.call(3, 3).equals("40") && TennisGame.call(4, 3).equals("V") && TennisGame.call(1, 0).equals("15"), "How it is counted");
        h.succeed();
    }
    /** somebody at the keys who stands on the ring; early = ticks he presses before the ball arrives */
    private static int[] atTheKeys(GameTestHelper h, NetGame g, int early, double beside) {
        var man = g.men[g.men.length == 2 ? 0 : 2]; man.npc.discard(); man.npc = null;
        var p = PhoneServicesGameTest.player(h, "Campione"); man.player = p; g.put(man, man.home); g.server = 0; g.skill = .4f; g.pause = 10;
        int t = 0, wins = 0, lost = 0, had = 0; int[] was = {0, 0}; boolean pressed = false;
        while (g.over == 0 && t++ < 9000 && g.rallies < 24) {
            boolean serves = !g.live && g.view(man)[1] == NetGame.SERVE;
            if (serves) g.act(man, 0, 0);
            if (!g.live && g.view(man)[1] == NetGame.TOSS && g.curve != null && g.ticks - (g instanceof VolleyGame v ? v.tossAt : ((TennisGame) g).tossAt) == 11) g.act(man, 0, 0);
            if (g.live && g.next >= 0 && g.men[g.next] == man) {
                var w = g.where.add(NetGame.sign(0) * .2, 0, beside); var d = NetGame.flat(w.subtract(man.at)); double far = d.horizontalDistance();
                var to = far < .27 ? w : man.at.add(d.scale(.27 / far)); var at = g.place.world(new Vec3(to.x, 0, to.z)); p.setPos(at);
                var look = g.place.way(new Vec3(1, 0, .2)); p.setYRot((float) Math.toDegrees(Math.atan2(-look.x, look.z)));
                if (!pressed && g.when - g.ticks <= early) { pressed = true; had++; g.act(man, man.kind == VolleyGame.SPIKE && g instanceof VolleyGame ? 1 : 0, 0); }
            } else pressed = false;
            g.tick();
            for (var m : g.men) if (m == man && m.saidAt == g.ticks) Napuli.LOGGER.info("[SPORT] SAID {} {}: {} | ball {} at {} rally {}", g.getClass().getSimpleName(), g.ticks, m.said, g.ball, m.at, g.rally);
        }
        wins = g instanceof TennisGame n ? n.games[0] * 4 + n.points[0] : g.points[0]; lost = g instanceof TennisGame n ? n.games[1] * 4 + n.points[1] : g.points[1];
        p.discard(); man.player = null; end(g);
        return new int[] {wins, lost, had, g.longest};
    }
    @GameTest public void theRightMomentWinsPoints(GameTestHelper h) {
        var v = atTheKeys(h, people(new VolleyGame(h.getLevel(), place(h))), 7, 0); var bad = atTheKeys(h, people(new VolleyGame(h.getLevel(), place(h))), 25, 0);
        var n = atTheKeys(h, people(new TennisGame(h.getLevel(), place(h))), 7, .85); var late = atTheKeys(h, people(new TennisGame(h.getLevel(), place(h))), 30, .85);
        Napuli.LOGGER.info("[SPORT] KEYS volley in time {}-{} ({} balls, longest {}), too early {}-{}; tennis in time {}-{} ({} balls, longest {}), too early {}-{}", v[0], v[1], v[2], v[3], bad[0], bad[1], n[0], n[1], n[2], n[3], late[0], late[1]);
        h.assertTrue(v[0] >= 7 && n[0] > n[1], "In time he wins: " + v[0] + "-" + v[1] + ", " + n[0] + "-" + n[1]);
        h.assertTrue(late[0] < n[0] && (double) bad[0] / (bad[0] + bad[1]) < (double) v[0] / (v[0] + v[1]), "Too early he does not");
        h.succeed();
    }
    @GameTest public void theCourtsAreWhereTheyAreInTheCity(GameTestHelper h) {
        int flat = 0, n = 0;
        for (var c : NetCourts.all()) { n++; int y = c.y(), low = y, high = y; var p = c.place(); for (double a = -.5; a <= .5; a += .1) for (double b = -.5; b <= .5; b += .25) { var w = p.world(new Vec3(a * c.length(), 0, b * c.width())); int g = DailyLife.ground((int) Math.floor(w.x), (int) Math.floor(w.z)).getY(); low = Math.min(low, g); high = Math.max(high, g); }
            if (high - low <= 1) flat++; if (high - low > 3) Napuli.LOGGER.info("[SPORT] steep court {} at {}: {}", c.sport(), c.block(), high - low); }
        Napuli.LOGGER.info("[SPORT] courts {} flat {}", n, flat);
        h.assertTrue(n == 76, "76 courts: " + n); h.succeed();
    }
}
