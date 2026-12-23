package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;

/** The calendar, the bins of the map, which of the five one is looking at, and a street that gets dirty by itself. */
public final class RifiutiGameTest {
    @GameTest public void calendar(GameTestHelper h) {
        var seen = EnumSet.noneOf(Rifiuti.Kind.class); for (long d = 0; d < 7; d++) seen.add(Rifiuti.kind(d)); h.assertTrue(seen.size() == 5 && Rifiuti.weekday(0) == 3, "week " + seen + " first " + Rifiuti.weekday(0)); // the first of January 2026 is a Thursday
        var k = Rifiuti.kind(3); var other = Rifiuti.Kind.values()[(k.ordinal() + 1) % 5]; h.assertTrue(Rifiuti.wrong(k, k, 3, 15000) == null && Rifiuti.wrong(k, k, 3, 5000) != null && Rifiuti.wrong(k, other, 3, 15000) != null && Rifiuti.wrong(other, other, 3, 15000) != null, "rules"); h.assertTrue(!Rifiuti.when(3, other).isEmpty(), "never collected"); h.succeed();
    }
    @GameTest public void bins(GameTestHelper h) {
        var all = java.util.stream.IntStream.range(0, Rifiuti.PLACES.size()).mapToObj(Rifiuti::chosen).filter(Objects::nonNull).toList(); var map = RealMap.get(); int stuck = 0, n = 0; for (var b : all) if (b.i() % 9 == 0) { for (var k : Rifiuti.Kind.values()) { var lid = Rifiuti.lid(b, k, .3); h.assertTrue(map.buildingId((int) Math.floor(lid.x), (int) Math.floor(lid.z)) == 0, "bin in a wall " + b); var eye = Rifiuti.lid(b, k, 2).add(0, 1.62, 0); var f = Vec3.directionFromRotation(0, b.yaw()); h.assertTrue(Rifiuti.bin(b, eye, f.scale(-1)) == k, "looking at " + k + " found " + Rifiuti.bin(b, eye, f.scale(-1))); }
            n++; var w = Raccolta.way(b); if (w.points().size() < 6) stuck++; for (var p : w.points()) h.assertTrue(map.buildingId((int) Math.floor(p.x), (int) Math.floor(p.z)) == 0, "the lorry goes through a wall at " + p); } int clear = all.size(); Napuli.LOGGER.info("[RIFIUTI] {} bins, {} away from doors, {} of {} without a lane", Rifiuti.PLACES.size(), clear, stuck, n); h.assertTrue(clear > 400, "clear " + clear); h.assertTrue(stuck == 0, stuck + " of " + n + " bins cannot be reached"); h.succeed();
    }
    @GameTest public void dirt(GameTestHelper h) {
        h.assertTrue(Rifiuti.later(20, 0, 10) > 55 && Rifiuti.later(20, 0, 500) <= 95 && Rifiuti.later(20, 5, 5) == 20, "dirt " + Rifiuti.later(20, 0, 10)); int clean = 0, dirty = 0, bad = 0; var map = RealMap.get(); for (int i = -55; i < 55; i++) for (int j = -110; j < 0; j++) { if (Netturbino.spot(i, j, 5, 5) != null) clean++; var at = Netturbino.spot(i, j, 5, 90); if (at != null) { dirty++; if (map.buildingId((int) Math.floor(at.x), (int) Math.floor(at.z)) != 0) bad++; } }
        h.assertTrue(dirty > clean * 5 && dirty > 300 && bad == 0, clean + " " + dirty + " " + bad); var a = Rifiuti.House.NEW.at(4); var b = a.at(9); h.assertTrue(b.total() > a.total() && b.piles().get(0) <= 4 && b.less(0).total() == b.total() - 1 && b.at(9).equals(b), "house " + b); h.succeed();
    }
}
