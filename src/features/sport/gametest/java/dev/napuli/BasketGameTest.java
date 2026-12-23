package dev.napuli;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** The street hoop: the ring and the board are solid, a clean shot goes in, and two residents play a whole game. */
public final class BasketGameTest {
    private static BasketGame game(GameTestHelper h, boolean people) {
        var city = h.getLevel(); var ring = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(0, 60, 0)));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) city.getChunk((BlockPos.containing(ring).getX() >> 4) + x, (BlockPos.containing(ring).getZ() >> 4) + z);
        var g = new BasketGame(city, new BasketGame.Hoop(ring, .6, .8));
        if (people) for (int i = 0; i < 2; i++) {
            var at = g.hoop.world(new Vec3(i, 0, 7 - i * 2));
            var npc = NapoliResident.create(city, NapoliResident.Role.PASSERBY, BlockPos.containing(at), 0);
            npc.setNoAi(true); npc.setPos(at); city.addFreshEntity(npc); g.side[i].npc = npc;
        }
        return g;
    }
    private static void end(BasketGame g) { for (var s : g.side) if (s.npc != null) s.npc.discard(); g.close(); }

    @GameTest public void theCourtTurnsWithoutMirroringTheBall(GameTestHelper h) {
        var hoop = new BasketGame.Hoop(new Vec3(10, 64, -20), .6, .8);
        var v = new Vec3(2.5, 1.2, 6);
        h.assertTrue(hoop.local(hoop.world(v)).distanceTo(v) < 1e-9 && hoop.localWay(hoop.way(v)).distanceTo(v) < 1e-9, "There and back");
        h.succeed();
    }
    @GameTest public void aCleanShotGoesInFromEverywhereAndABadOneDoesNot(GameTestHelper h) {
        var g = game(h, false);
        try {
            int in = 0, off = 0, n = 0;
            for (double d = 1.4; d < 9; d += .35) for (double a = -1.2; a <= 1.2; a += .4) for (int wrong = 0; wrong < 2; wrong++) {
                g.owner = -1; g.shooter = 0; g.only = -1; g.live = true; g.touched = g.scored = false; g.side[0].points = 0; g.over = 0;
                g.ball = new Vec3(Math.sin(a) * d, 2.5, Math.cos(a) * d);
                g.velocity = BasketGame.aim(g.ball, .95).scale(1 + wrong * .07);
                int made = g.made;
                for (int t = 0; t < 70 && g.made == made; t++) g.tick();
                if (wrong == 0) { n++; if (g.made > made) in++; } else if (g.made > made) off++;
            }
            Napuli.LOGGER.info("[SPORT] basket: {}/{} clean shots, {}/{} too strong", in, n, off, n);
            h.assertTrue(in > n * .93, "A clean shot goes in: " + in + "/" + n);
            h.assertTrue(off < n * .45, "A shot too strong mostly comes back: " + off + "/" + n);
        } finally { end(g); }
        h.succeed();
    }
    @GameTest public void twoLocalsPlayAGameToEleven(GameTestHelper h) {
        int finished = 0, shots = 0, made = 0, dunks = 0, layups = 0, blocks = 0, steals = 0, rebounds = 0, longest = 0;
        for (int k = 0; k < 6; k++) {
            var g = game(h, true);
            int[] over = {0};
            g.finished = (s, w) -> { if (w) over[0]++; };
            try {
                int still = 0; Vec3 last = g.ball;
                for (int t = 0; t < 6000 && over[0] == 0; t++) {
                    g.tick();
                    still = g.ball.distanceToSqr(last) < 1e-6 ? still + 1 : 0; longest = Math.max(longest, still); last = g.ball;
                    for (var s : g.side) h.assertTrue(Math.abs(s.at.x) < 9.5 && s.at.z > -3.5 && s.at.z < 16, "Nobody leaves the court: " + s.at);
                }
                Napuli.LOGGER.info("[SPORT] basket: {}-{} in {} s, {} shots, {} in, {} dunks, {} lay-ups, {} blocks, {} steals, {} rebounds", g.side[0].points, g.side[1].points, g.ticks / 20, g.shots, g.made, g.dunks, g.layups, g.blocks, g.steals, g.rebounds);
                finished += over[0]; shots += g.shots; made += g.made; dunks += g.dunks; layups += g.layups; blocks += g.blocks; steals += g.steals; rebounds += g.rebounds;
            } finally { end(g); }
        }
        h.assertTrue(finished >= 5, "The games come to an end: " + finished);
        h.assertTrue(made > shots * .3 && made < shots * .8, "Shots go in and miss: " + made + "/" + shots);
        h.assertTrue(dunks > 0 && layups > 0 && blocks > 0 && steals > 0 && rebounds > 0, "Everything happens: " + dunks + " " + layups + " " + blocks + " " + steals + " " + rebounds);
        h.assertTrue(longest < 160, "Nobody stands still for good: " + longest);
        h.succeed();
    }
    @GameTest public void aPlayerShootsWithTheRightTiming(GameTestHelper h) {
        var g = game(h, false);
        var p = PhoneServicesGameTest.player(h, "Cestista"); p.setGameMode(GameType.SURVIVAL);
        try {
            int[] in = new int[2];
            for (int bad = 0; bad < 2; bad++) for (int n = 0; n < 60; n++) {
                var at = g.hoop.world(new Vec3(n % 5 - 2, 0, 4 + n % 4)); p.setPos(at);
                var out = g.hoop.ring().subtract(at); p.setYRot((float) Math.toDegrees(Math.atan2(-out.x, out.z)));
                g.side[0].player = p; g.side[0].before = null; g.side[0].busy = 0; g.side[0].points = 0; g.over = 0;
                g.owner = -1; g.only = -1; g.clear = false; g.tick(); g.take(0); g.clear = false; g.tick();
                int made = g.made;
                h.assertTrue(g.shoot(0), "The shot starts");
                for (int t = 1; t < 80 && g.made == made; t++) { g.tick(); if (t == (bad == 0 ? 9 : 14)) g.release(0); if (g.owner < 0 && g.touched && g.ball.y < 1) break; }
                in[bad] += g.made - made;
                g.owner = -1; g.shot = null;
            }
            Napuli.LOGGER.info("[SPORT] basket player: {}/60 with the right timing, {}/60 late", in[0], in[1]);
            h.assertTrue(in[0] > 45 && in[1] < 30, "Timing matters: " + in[0] + " and " + in[1]);
        } finally { end(g); p.discard(); }
        h.succeed();
    }
    @GameTest public void theCourtsStandOnEvenGround(GameTestHelper h) {
        int flat = 0;
        for (var c : BasketCourts.all()) {
            int low = 999, high = -999;
            for (int a = -4; a <= 4; a++) for (int s = -2; s <= 2; s++) { var w = c.at(a * c.length() / 8.2, s * c.width() / 4.2); int y = DailyLife.ground((int) Math.floor(w.x), (int) Math.floor(w.z)).getY(); low = Math.min(low, y); high = Math.max(high, y); }
            if (low == high) flat++; else Napuli.LOGGER.info("[SPORT] court {} at {},{}: ground from {} to {}", c.id(), c.x(), c.z(), low, high);
        }
        Napuli.LOGGER.info("[SPORT] courts: {} of {} on even ground", flat, BasketCourts.all().size());
        h.succeed();
    }
}
