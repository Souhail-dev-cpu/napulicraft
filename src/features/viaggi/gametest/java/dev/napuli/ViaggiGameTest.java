package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Timetable, ways and holidays. */
public final class ViaggiGameTest {
    @GameTest public void shipsStayOnTheSeaAndPlanesOnTheirRunway(GameTestHelper h) {
        for (var v : Viaggi.voyages()) {
            h.assertTrue(v.leave - v.arrive >= 800, v.id + " stays long enough");
            var b = v.berth();
            for (int t = 0; t < Viaggi.DAY; t += 10) {
                double phase = v.phase(t); if (phase < 0) continue;
                var p = v.at(t);
                if (v.plane()) { h.assertTrue(p.y() > 100 && p.y() < 1500, v.id + " height " + p.y()); continue; }
                for (int a = -1; a <= 1; a++) { var q = p.point(0, 0, a * v.halfLength() * .8); h.assertTrue(RealCoast.sea((int) Math.floor(q.x), (int) Math.floor(q.z)), v.id + " aground at " + t + " " + q); }
                if (v.docked(t)) h.assertTrue(Math.hypot(p.x() - b.x(), p.z() - b.z()) < 1, v.id + " is at the quay");
            }
        }
        h.succeed();
    }
    @GameTest public void everyWayIsOnDryGround(GameTestHelper h) {
        var map = RealMap.get();
        for (var id : List.of("sirena", "regina", "sirena_citta", "regina_citta", "partenope", "aliscafo", "aliscafo_citta", "aeroporto")) {
            var way = Viaggi.walk(id); h.assertTrue(way != null && way.size() > 1, id);
            for (var p : way) h.assertTrue(!RealCoast.sea((int) Math.floor(p.x), (int) Math.floor(p.z)) && map.building((int) Math.floor(p.x), (int) Math.floor(p.z)) == null, id + " " + p);
        }
        h.assertTrue(Viaggi.sights().size() >= 20, "Sights " + Viaggi.sights().size());
        h.succeed();
    }
    @GameTest public void familiesGoOnHolidayAndComeBack(GameTestHelper h) {
        var city = h.getLevel(); var census = city.getAttached(NapoliCivicLife.CENSUS); var trips = city.getAttached(Holidays.TRIPS); long time = city.getOverworldClockTime();
        var clock = city.getServer().createCommandSourceStack().withLevel(city).withSuppressedOutput();
        try {
            long day = 40; city.getServer().getCommands().performPrefixedCommand(clock, "time set " + (day * 24000 + 100));
            var people = new ArrayList<NapoliCivicLife.Citizen>(); long born = day - 30L * CityLifeConfig.settings.daysPerYear;
            for (int i = 0; i < 60; i++) people.add(new NapoliCivicLife.Citizen(UUID.randomUUID(), "Prova " + i, i % 2 == 1, born, i < 30 ? 900 : 5, 0, "", "", "", false));
            city.setAttached(NapoliCivicLife.CENSUS, new NapoliCivicLife.Census(day, people)); city.setAttached(Holidays.TRIPS, Map.of());
            var all = new HashMap<String, Holidays.Trip>();
            h.assertTrue(Holidays.plan(city, NapoliCivicLife.census(city), all, day), "Somebody leaves");
            h.assertTrue(all.size() >= 2 && all.size() <= 5, "Not the whole city " + all.size());
            for (var e : all.entrySet()) {
                var c = NapoliCivicLife.profile(city, UUID.fromString(e.getKey())); var t = e.getValue();
                h.assertTrue(c.balance() < 900 && c.balance() >= 600, "Only who can afford it pays " + c.balance());
                h.assertTrue(t.back() > t.leave() && t.back() - t.leave() < 3L * Viaggi.DAY && Viaggi.voyage(t.out()) != null && Viaggi.voyage(t.home()) != null, "There and back " + t);
            }
            city.setAttached(Holidays.TRIPS, Map.copyOf(all));
            var first = all.entrySet().iterator().next(); var id = UUID.fromString(first.getKey());
            h.assertTrue(!Holidays.away(city, id), "Still here in the morning");
            city.getServer().getCommands().performPrefixedCommand(clock, "time set " + (first.getValue().leave() + 50));
            h.assertTrue(Holidays.away(city, id) && CityResidentSafety.absent(city, id) && !CityResidentSafety.returning(city, id), "Away, not in hospital");
            city.getServer().getCommands().performPrefixedCommand(clock, "time set " + (first.getValue().back() + 5));
            Holidays.tick(city);
            h.assertTrue(!Holidays.away(city, id) && Holidays.story(city, id) != null, "Back with a story " + Holidays.story(city, id));
        } finally {
            if (census == null) city.removeAttached(NapoliCivicLife.CENSUS); else city.setAttached(NapoliCivicLife.CENSUS, census);
            if (trips == null) city.removeAttached(Holidays.TRIPS); else city.setAttached(Holidays.TRIPS, trips);
            city.getServer().getCommands().performPrefixedCommand(clock, "time set " + time);
        }
        h.succeed();
    }
}
