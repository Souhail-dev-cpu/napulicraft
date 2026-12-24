package dev.napuli;

import java.util.ArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** What was prepared in advance so that the city does not have to stop and read must say the same as the city itself. */
public final class MapSpeedGameTest {
    @GameTest(maxTicks = 800) public void theKnownHeightsAreThoseOfTheMap(GameTestHelper h) {
        var map = RealMap.get(); var wrong = new ArrayList<String>();
        RealMap.Known.HEIGHTS.int2ObjectEntrySet().stream().sorted(java.util.Comparator.comparingInt(e -> (e.getIntKey() >> 26) * 64 + ((short) e.getIntKey() >> 10))).forEach(e -> {
            int x = e.getIntKey() >> 16, z = (short) e.getIntKey();
            if (map.ground(x, z) != map.street(x, z)) wrong.add(x + " " + z + ": " + map.street(x, z) + " instead of " + map.ground(x, z));
        });
        h.assertTrue(RealMap.Known.HEIGHTS.size() > 1000, "The list of heights is empty");
        h.assertTrue(wrong.isEmpty(), wrong.size() + " old heights, run tools/citta/altezze.mjs: " + wrong.stream().limit(6).toList());
        h.succeed();
    }

    @GameTest(maxTicks = 400) public void theFarOutlineCoversTheCity(GameTestHelper h) {
        var map = RealMap.get(); var low = new ArrayList<String>();
        for (int x = -900; x < 900; x += 7) for (int z = -900; z < 100; z += 7) if (!RealGrounds.plot(x, z)) {
            var b = map.building(x, z); int top = b == null ? map.ground(x, z) : b.base() + b.height();
            if (map.outline(x, z) < top) low.add(x + " " + z);
        }
        h.assertTrue(low.isEmpty(), "Lower than the city, run tools/citta/sagoma.mjs: " + low.stream().limit(6).toList());
        h.succeed();
    }

    /** the server, the client and the map thread read together while tiles come and go */
    @GameTest(maxTicks = 800) public void manyThreadsReadTheSameMap(GameTestHelper h) throws Exception {
        var map = RealMap.get(); var pool = Executors.newFixedThreadPool(4); var sums = new ArrayList<java.util.concurrent.Future<Long>>();
        for (int t = 0; t < 4; t++) sums.add(pool.submit(() -> { long sum = 0; for (int x = -3000; x < 3000; x += 97) for (int z = -3000; z < 900; z += 89) sum = sum * 31 + map.ground(x, z) + map.buildingId(x, z); return sum; }));
        long first = sums.getFirst().get(60, TimeUnit.SECONDS);
        for (var s : sums) h.assertTrue(s.get(60, TimeUnit.SECONDS) == first, "Two threads read two cities");
        pool.shutdown();
        h.succeed();
    }
}
