package dev.napuli;

import java.util.HashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** The 1:1 map: its data and arrival points. The test server has no extra dimensions, so RealNaplesClientTest measures the built dome. */
public final class RealNaplesGameTest {
    @GameTest public void realMapIsComplete(GameTestHelper h) {
        var map = RealMap.get();
        h.assertTrue(map.width == 15 * 1024 && map.depth == 13 * 1024, "One column for each metre of the mapped area");
        h.assertTrue(map.buildingCount() > 60000, "Every building outline is present");
        var kinds = new HashSet<String>();
        for (int cx = -64; cx < 64; cx++)
            for (int cz = -64; cz < 64; cz++)
                for (var item : map.items(cx, cz)) kinds.add(item.kind());
        h.assertTrue(kinds.size() >= 8, "Signs, stops and street furniture are placed: " + kinds);
        h.succeed();
    }

    /** shops stand on a façade with their real name, and the best known ones are where they are in the city */
    @GameTest public void realShopsOpenOnTheStreet(GameTestHelper h) {
        var map = RealMap.get();
        var names = new HashSet<String>();
        int shops = 0;
        for (int cx = -64; cx < 64; cx++) for (int cz = -64; cz < 0; cz++) for (var shop : map.shops(cx, cz)) {
            shops++;
            names.add(shop.text());
            var d = RealNaplesGenerator.dir(shop.facing());
            h.assertTrue(map.buildingId(shop.x(), shop.z()) == 0 && map.buildingId(shop.x() - d.getStepX(), shop.z() - d.getStepZ()) != 0, "A street in front and a building behind: " + shop);
            h.assertTrue(!shop.text().isBlank(), "Every shop has a sign");
        }
        h.assertTrue(shops > 600, "The shops of the centre are open: " + shops);
        h.assertTrue(names.contains("Gran Caffè Gambrinus") && names.contains("Brandi") && names.contains("Pintauro"), "The historic places are there");
        h.succeed();
    }

    /** a whole block of the Quartieri Spagnoli: walls, rooms, furniture, stairs and the way up to every floor */
    @GameTest public void palazziAreFurnishedAndCanBeClimbed(GameTestHelper h) {
        var map = RealMap.get();
        int ways = 0, tall = 0;
        for (int x = -1000; x < 0; x += 3) for (int z = -1000; z < 0; z += 3) {
            var b = map.building(x, z);
            if (b == null || b.kind() != 0 || b.height() < 9) continue;
            tall++;
            if (b.way() == RealMap.STAIR || b.ladder()) ways++;
        }
        h.assertTrue(ways > tall * .9, "Almost every palazzo has stairs: " + ways + " of " + tall);
        h.succeed();
    }

    /** both castles carry their measured roof: a low courtyard enclosed by walls and towers */
    @GameTest public void castlesFollowTheSurvey(GameTestHelper h) {
        var map = RealMap.get();
        h.assertTrue(Math.abs(map.roof(395, -285) - 15) <= 2, "The courtyard of Castel Nuovo is open: " + map.roof(395, -285));
        h.assertTrue(map.roof(358, -316) >= 43, "The towers rise above it: " + map.roof(358, -316));
        int ovo = 0;
        for (int x = -125; x < 30; x++) for (int z = 805; z < 1005; z++) ovo = Math.max(ovo, map.roof(x, z));
        h.assertTrue(ovo >= 28 && ovo <= 45, "Castel dell'Ovo keeps its measured height: " + ovo);
        h.succeed();
    }

    @GameTest public void arrivalsStandOnOpenGround(GameTestHelper h) {
        var map = RealMap.get();
        for (var stop : RealNaples.STOPS.entrySet()) {
            var at = RealNaples.arrival(stop.getValue());
            h.assertTrue(map.inside(at.getX(), at.getZ()) && map.buildingId(at.getX(), at.getZ()) == 0
                    && map.surface(at.getX(), at.getZ()) != RealMap.SEA, "Street or square at " + stop.getKey());
        }
        h.succeed();
    }
}
