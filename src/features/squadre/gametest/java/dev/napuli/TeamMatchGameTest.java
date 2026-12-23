package dev.napuli;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;

/** Five against five and six against six, measured on whole matches between residents. */
public final class TeamMatchGameTest {
    static NetGame.Place place(GameTestHelper h) {
        var c = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(0, 70, 0)));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) h.getLevel().getChunk((BlockPos.containing(c).getX() >> 4) + x, (BlockPos.containing(c).getZ() >> 4) + z);
        return new NetGame.Place(c, .8, -.6);
    }
    static NapoliResident man(GameTestHelper h, Vec3 w) { var npc = NapoliResident.create(h.getLevel(), NapoliResident.Role.PASSERBY, BlockPos.containing(w), 0); npc.setNoAi(true); npc.setPos(w); h.getLevel().addFreshEntity(npc); return npc; }
    static BasketMatch basket(GameTestHelper h, float a, float b, int seconds) {
        var place = place(h); var g = new BasketMatch(h.getLevel(), place, seconds * 20);
        for (var m : g.men) { var w = place.world(new Vec3(-BasketMatch.dir(m.side) * (2 + m.slot), 0, (m.slot - 2) * 2.5)); m.npc = man(h, w); m.skill(m.side == 0 ? a : b); }
        g.start(); return g;
    }
    /** how close they stand: metres from an attacker to his nearest mate, from a defender to his nearest mate; how often five or more are inside one circle of 2.5 metres */
    static final class Space {
        double attack, defence; int n, all, five, half, fiveHalf;
        static double near(BasketMatch g, BasketMatch.Man m) { double best = 99; for (var o : g.men) if (o != m && o.side == m.side) best = Math.min(best, Math.hypot(o.at.x - m.at.x, o.at.z - m.at.z)); return best; }
        void look(BasketMatch g) {
            if (g.ticks % 5 != 0 || g.dead > 0 || g.over > 0) return; int most = 0; for (var m : g.men) { int c = 0; for (var o : g.men) if (Math.hypot(o.at.x - m.at.x, o.at.z - m.at.z) < 2.5) c++; most = Math.max(most, c); }
            all++; if (most >= 5) five++; if (g.owner < 0 || BasketMatch.hoop(g.men[g.owner].at, g.poss).z > 10) return; half++; if (most >= 5) fiveHalf++;
            for (var m : g.men) if (m.side == g.poss) attack += near(g, m); else defence += near(g, m); n += 5;
        }
        public String toString() { return String.format(java.util.Locale.ROOT, "attackers %.1f m apart, defenders %.1f m, five together %d%% of the play, %d%% in the half court", attack / n, defence / n, five * 100 / Math.max(1, all), fiveHalf * 100 / Math.max(1, half)); }
    }
    @GameTest(maxTicks = 400) public void aBasketMatchLooksLikeBasketball(GameTestHelper h) {
        int shots = 0, made = 0, threes = 0, points = 0, passes = 0, assists = 0, rebounds = 0, steals = 0, blocks = 0, late = 0, lost = 0, n = 10, better = 0; var space = new Space();
        for (int k = 0; k < n; k++) {
            float a = k < 5 ? .5f : .8f, b = k < 5 ? .5f : .35f; var g = basket(h, a, b, 240); var end = new int[] {-1, -1}; g.finished = (x, y) -> { end[0] = x; end[1] = y; }; int t = 0;
            while (end[0] < 0 && t++ < 16000) { g.tick(); space.look(g); }
            h.assertTrue(end[0] >= 0, "it ends"); if (k >= 5 && end[0] > end[1]) better++;
            var s = new StringBuilder(); for (var m : g.men) { shots += m.shots; made += m.made; points += m.points; threes += m.points - 2 * m.made; passes += m.passes; assists += m.assists; rebounds += m.rebounds; steals += m.steals; blocks += m.blocks; lost += m.lost; s.append(' ').append(m.points).append('/').append(m.assists).append('/').append(m.rebounds); }
            late += g.late; Napuli.LOGGER.info("[SQUADRE] basket {} - {} in {} s, points/assists/rebounds{}", end[0], end[1], t / 20, s);
            for (var m : g.men) m.npc.discard(); g.close();
        }
        Napuli.LOGGER.info("[SQUADRE] basket: shots {}, made {}% , threes {}, points a match {}, passes {}, assists {}, rebounds {}, steals {}, blocks {}, lost {}, 24s {}", shots / n, made * 100 / shots, threes / n, points / n, passes / n, assists / n, rebounds / n, steals / n, blocks / n, lost / n, late);
        Napuli.LOGGER.info("[SQUADRE] space: {}", space);
        h.assertTrue(space.attack / space.n > 4 && space.defence / space.n > 2.8 && space.five * 100 / space.all < 15, "nobody plays in a heap: " + space);
        h.assertTrue(made * 100 / shots >= 36 && made * 100 / shots <= 62, "percentage " + made * 100 / shots);
        h.assertTrue(points / n >= 24 && passes / n >= 20 && threes > 0 && blocks > 0 && steals > 0, "everything happens");
        h.assertTrue(better >= 4, "the better side wins " + better + " of 5");
        h.succeed();
    }
    static VolleyGame volley(GameTestHelper h, float a, float b) {
        var g = new VolleyGame(h.getLevel(), place(h), 6); for (var m : g.men) { m.npc = man(h, g.place.world(m.home)); m.skill = m.side == 0 ? a : b; } return g;
    }
    static void end(NetGame g) { for (var m : g.men) if (m.npc != null) m.npc.discard(); g.close(); }
    @GameTest(maxTicks = 400) public void sixAgainstSixKeepTheirPlaces(GameTestHelper h) {
        double touches = 0, rallies = 0; int spikes = 0, blocks = 0, sets = 0, by = 0, better = 0;
        for (int k = 0; k < 6; k++) {
            float a = k < 3 ? .5f : .85f, b = k < 3 ? .5f : .35f; var g = volley(h, a, b); int t = 0; while (g.over == 0 && t++ < 24000) g.tick();
            h.assertTrue(g.over > 0, "it ends"); touches += g.touches; rallies += g.rallies; spikes += g.spikes; blocks += g.blocks; if (k >= 3 && g.points[0] > g.points[1]) better++;
            var s = new StringBuilder(); for (var m : g.men) { sets += m.sets; if (m.slot == VolleyGame.SETTER) by += m.sets; s.append(' ').append(m.points).append('/').append(m.sets).append('/').append(m.bumps); }
            Napuli.LOGGER.info("[SQUADRE] volley {}-{} in {} s, rallies {}, points/sets/bumps{}", g.points[0], g.points[1], t / 20, g.rallies, s); end(g);
        }
        Napuli.LOGGER.info("[SQUADRE] volley: touches a rally {}, spikes {}, blocks {}, sets by the setter {}%", touches / rallies, spikes / rallies, blocks, by * 100 / Math.max(1, sets));
        h.assertTrue(touches / rallies > 4.5 && spikes / rallies > .8 && blocks > 0, "rallies"); h.assertTrue(by * 100 / sets > 65, "the setter sets"); h.assertTrue(better >= 2, "the better side wins");
        h.succeed();
    }
    @GameTest(maxTicks = 400) public void everyVolleyDrillEnds(GameTestHelper h) {
        for (int drill = 1; drill < 5; drill++) {
            var g = volley(h, .5f, .5f); var man = g.men[drill == 1 || drill == 4 ? VolleyGame.LIBERO : drill == 2 ? VolleyGame.SETTER : VolleyGame.LEFT]; var got = new int[] {-1}; g.trained = n -> got[0] = n; g.train(drill, man); int t = 0;
            while (got[0] < 0 && t++ < 6000) g.tick();
            Napuli.LOGGER.info("[SQUADRE] drill {}: {} of 10 in {} s", drill, got[0], t / 20); h.assertTrue(got[0] >= 1, "a resident does something in drill " + drill + ": " + got[0]); end(g);
        }
        h.succeed();
    }
}
