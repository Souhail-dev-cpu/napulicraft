package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/** Who one is going out with, when she says yes, the churches and the villa on flat ground, and the hours of the house. */
public final class MatrimonioGameTest {
    @GameTest public void love(GameTestHelper h) {
        var p = PhoneServicesGameTest.player(h, "Sposo"); p.setGameMode(GameType.SURVIVAL); h.assertTrue(Amore.of(p) == null, "nobody yet"); NapoliDialogue.together(p, NapoliResident.Role.LUCIA, 40); NapoliDialogue.together(p, NapoliResident.Role.SOFIA, 70);
        var l = Amore.of(p); h.assertTrue(l != null && l.role().equals("sofia") && l.stage() == Amore.DATING && l.dates() == 0, "the dearest " + l); NapoliDialogue.warm(p, NapoliResident.Role.SOFIA, 50, 0); h.assertTrue(NapoliDialogue.bond(p, NapoliResident.Role.SOFIA).interest() == 100, "warmer, up to a hundred");
        h.assertTrue(!Amore.ready(l, 100) && !Amore.ready(l.out(1, true).out(2, true).out(3, true), 79) && Amore.ready(l.out(1, true).out(2, true).out(3, true), 80), "three evenings and eighty"); h.assertTrue(l.out(4, false).dates() == 0 && l.out(4, false).lastDate() == 4, "a short evening does not count");
        Amore.set(p, l.book(12, 1, 0)); Amore.jealous(p, NapoliResident.Role.SOFIA); h.assertTrue(Amore.of(p).mood() == 70, "with her it is fine"); Amore.jealous(p, NapoliResident.Role.GIUSY); h.assertTrue(Amore.of(p).mood() == 55 && Amore.of(p).stage() == Amore.BOOKED && Amore.of(p).day() == 12 && Amore.of(p).size() == 1, "with others it is heard");
        NapoliDialogue.cold(p, NapoliResident.Role.SOFIA); h.assertTrue(!NapoliDialogue.bond(p, NapoliResident.Role.SOFIA).dating(), "over"); p.getInventory().add(new ItemStack(Amore.ANELLO)); h.assertTrue(!Amore.held(p, Amore.ANELLO).isEmpty() && Amore.held(p, Amore.BOUQUET).isEmpty(), "in the pocket"); h.succeed();
    }
    /** nobody sits inside a wall or a step lower than the bride */
    @GameTest public void grounds(GameTestHelper h) {
        var map = RealMap.get(); var bad = new ArrayList<String>();
        for (var c : Nozze.CHURCHES) for (double back = -1; back <= 17; back++) for (int side = -4; side <= 4; side++) { var v = c.at(back, side); int x = (int) Math.floor(v.x), z = (int) Math.floor(v.z); if (map.buildingId(x, z) != 0 || Math.abs(v.y - c.altar().y) > 1.01) bad.add(c.id() + " " + back + " " + side + " " + map.buildingId(x, z) + " " + (v.y - c.altar().y)); }
        var mid = CityScenes.on(Nozze.VILLA.x, Nozze.VILLA.z); for (int x = -10; x <= 10; x++) for (int z = -7; z <= 7; z++) { var v = CityScenes.on(mid.x + x, mid.z + z); int s = map.surface((int) Math.floor(v.x), (int) Math.floor(v.z)); if (v.y != mid.y || map.buildingId((int) Math.floor(v.x), (int) Math.floor(v.z)) != 0 || s == RealMap.SEA || s == RealMap.ROAD) bad.add("villa " + x + " " + z); }
        for (var a : Amore.PLACES) if (map.buildingId((int) Math.floor(a.x()), (int) Math.floor(a.z())) != 0) bad.add(a.id()); if (map.buildingId((int) Math.floor(Amore.GOLD[0]), (int) Math.floor(Amore.GOLD[1])) != 0) bad.add("orefice");
        h.assertTrue(bad.isEmpty(), "ground " + bad.size() + " " + bad.stream().limit(12).toList()); h.succeed();
    }
    @GameTest public void house(GameTestHelper h) {
        int away = 0, bed = 0; for (long t = 0; t < 24000; t += 500) { var f = Coniuge.at(t); if (f == null) away++; if (f == CityLivingHomes.Furniture.BED) bed++; } h.assertTrue(away > 6 && away < 14 && bed > 12, "work and sleep " + away + " " + bed);
        for (long d = 0; d < 7; d++) h.assertTrue(!Coniuge.supper(d).isEmpty() && Coniuge.supper(d).has(net.minecraft.core.component.DataComponents.FOOD), "supper " + d); h.succeed();
    }
}
