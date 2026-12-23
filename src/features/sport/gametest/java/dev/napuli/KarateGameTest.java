package dev.napuli;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;

/** Kumite and kata: points, sweep, warnings, whole matches; the form in time, too early, and with the wrong technique. */
public final class KarateGameTest {
    private static Vec3 centre(GameTestHelper h) {
        var c = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(0, 40, 0)));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) h.getLevel().getChunk((BlockPos.containing(c).getX() >> 4) + x, (BlockPos.containing(c).getZ() >> 4) + z);
        return c;
    }
    private static NapoliResident man(Duel d) { var npc = NapoliResident.create(d.city, NapoliResident.Role.PASSERBY, BlockPos.containing(d.centre), 0); npc.setNoAi(true); npc.setPos(d.centre); d.city.addFreshEntity(npc); return npc; }
    private static KarateMatch match(GameTestHelper h, float a, float b) { var d = new KarateMatch(h.getLevel(), centre(h), 3.4); for (int i = 0; i < 2; i++) { d.f[i].npc = man(d); d.f[i].skill = i == 0 ? a : b; d.place(i, d.corner(i)); } return d; }
    private static KarateMatch ready(GameTestHelper h) { var d = match(h, 1, 1); d.pause = 1; d.tick(); close(d); return d; }
    private static void close(KarateMatch d) { for (int i = 0; i < 2; i++) { d.f[i].idle = true; d.place(i, d.centre.add(i == 0 ? -.7 : .7, 0, 0)); d.f[i].stamina = 100; } }
    private static void end(Duel d) { for (var s : d.f) if (s.npc != null) s.npc.discard(); }
    private static void combo(KarateMatch d, String keys) { for (int t = 0, k = 0; t < 70; t++) { if (k < keys.length() && d.f[0].busy <= 2 && d.f[0].buffer < 0 && t % 3 == 0) d.act(0, keys.charAt(k++) == 'H' ? Duel.HEAVY : Duel.LIGHT, 0); d.tick(); } }

    @GameTest public void everyTechniqueHasItsPoints(GameTestHelper h) {
        String[] keys = {"L", "H", "HH", "LLLL"}; int[] points = {1, 2, 3, 3};
        for (int i = 0; i < keys.length; i++) {
            var d = ready(h);
            combo(d, keys[i]);
            h.assertTrue(d.f[0].points == points[i], keys[i] + " is worth " + d.f[0].points + " swept " + d.swept);
            h.assertTrue(d.senshu == 0 && d.f[0].hp == 100 && d.f[1].hp == 100, "Senshu to who scores first, nobody is hurt");
            end(d);
        }
        h.succeed();
    }
    @GameTest public void guardInTimeOpensTheOther(GameTestHelper h) {
        var d = ready(h); d.act(0, Duel.HEAVY, 0); d.tick(); d.tick(); d.act(1, Duel.GUARD, 0); for (int t = 0; t < 6; t++) d.tick();
        h.assertTrue(d.parried == 1 && d.f[0].points == 0 && d.f[0].stun > 8, "Parried " + d.parried);
        d.act(1, Duel.LIGHT, 0); for (int t = 0; t < 40; t++) d.tick();
        h.assertTrue(d.f[1].points >= 1 && d.senshu == 1, "The answer scores " + d.f[1].points);
        end(d); h.succeed();
    }
    @GameTest public void fromFarAwayNothingArrives(GameTestHelper h) {
        var d = ready(h); d.place(0, d.centre.add(-3, 0, 0)); d.place(1, d.centre.add(3, 0, 0)); combo(d, "LH");
        h.assertTrue(d.f[0].points == 0, "Out of reach"); end(d); h.succeed();
    }
    @GameTest(maxTicks = 200) public void theBetterOneWinsMostMatches(GameTestHelper h) {
        int won = 0, total = 0;
        for (int m = 0; m < 12; m++) {
            var d = match(h, .95f, .1f); int t = 0; boolean[] over = {false}; int[] who = {-1};
            d.finished = (s, w) -> { if (w) who[0] = s == d.f[0] ? 0 : 1; over[0] = true; };
            while (!over[0] && t++ < 9000) d.tick();
            h.assertTrue(over[0], "The match ends"); total += d.f[0].points + d.f[1].points; if (who[0] == 0) won++;
            end(d);
        }
        Napuli.LOGGER.info("[KARATE] better one won {}/12, points a match {}", won, total / 12);
        h.assertTrue(won >= 8 && total > 24, "Won " + won + " points " + total); h.succeed();
    }
    private static Kata form(GameTestHelper h, Kata.Form f, int shift, int wrong) {
        var d = new Kata(h.getLevel(), centre(h), 3.4, f, 7); d.f[1].npc = man(d); d.place(1, d.centre);
        for (int t = 0; t < 2000 && d.over == 0; t++) { var v = d.view(1); if (v[1] == Duel.GRIP && v[13] == 0 && d.since == f.beat / 2 + shift) d.act(1, (v[12] + wrong) % 3, 0); d.tick(); }
        end(d); return d;
    }
    @GameTest public void theFormInTimePassesAndOutOfTimeDoesNot(GameTestHelper h) {
        for (var f : Kata.Form.values()) {
            var good = form(h, f, 0, 0); h.assertTrue(good.mark > 9.5 && good.clean == good.steps(), f + " in time " + good.mark);
            var early = form(h, f, -9, 0); h.assertTrue(early.mark < 7 && early.clean == 0, f + " too early " + early.mark);
            var other = form(h, f, 0, 1); h.assertTrue(other.mark < 5.5, f + " wrong technique " + other.mark);
            var still = form(h, f, 999, 0); h.assertTrue(still.mark < 5.5, f + " doing nothing " + still.mark);
        }
        h.succeed();
    }
}
