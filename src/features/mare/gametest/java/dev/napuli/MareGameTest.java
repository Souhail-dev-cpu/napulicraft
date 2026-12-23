package dev.napuli;

import java.time.LocalDate;
import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;

/** Sun, cream and dives, small ills and their cures, and what the barber writes on a face. */
public final class MareGameTest {
    @GameTest public void theSunAndTheSea(GameTestHelper h) {
        h.assertTrue(Mare.sea(LocalDate.of(2026, 8, 15)) > 25 && Mare.sea(LocalDate.of(2026, 2, 10)) < 15, "warm in August, cold in February");
        h.assertTrue(Mare.sun(6700, 30, false, false) > .9 && Mare.sun(6700, 30, true, false) == 0 && Mare.sun(15000, 30, false, false) == 0 && Mare.sun(6700, 8, false, false) < .4, "the sun is the summer one");
        h.assertTrue(Mare.beaches().size() == 9 && Mare.beaches().stream().allMatch(b -> b.boats().size() == 3 && b.spots().size() >= 9), "nine beaches"); h.succeed();
    }
    @GameTest public void tanAndSunburn(GameTestHelper h) {
        var bare = PhoneServicesGameTest.player(h, "Bianco"); var creamed = PhoneServicesGameTest.player(h, "Cremato"); bare.setGameMode(GameType.SURVIVAL); creamed.setGameMode(GameType.SURVIVAL); Aspetto.cream(creamed);
        for (int i = 0; i < 150; i++) { Aspetto.sun(bare, 1); Aspetto.sun(creamed, 1); }
        Napuli.LOGGER.info("[MARE] 150 s of July: bare tan {} burn {}, with cream tan {} burn {}", Aspetto.tan(bare), Aspetto.burn(bare), Aspetto.tan(creamed), Aspetto.burn(creamed));
        h.assertTrue(Aspetto.burn(bare) > 30 && Aspetto.burn(creamed) == 0 && Aspetto.tan(creamed) > 10 && Aspetto.tan(bare) > Aspetto.tan(creamed), "cream saves the skin and slows the tan"); h.assertTrue((Aspetto.look(bare) >> 17) != 0, "and it shows"); h.succeed();
    }
    @GameTest public void divesAreJudged(GameTestHelper h) {
        var head = Tuffi.judge(11, 1, 80, false); var low = Tuffi.judge(3, 0, 0, false); var belly = Tuffi.judge(9, 0, 30, false);
        h.assertTrue(head.mark() > 7.5 && head.mark() <= 10 && low.mark() < 4 && belly.style() == Tuffi.Style.BELLY && belly.mark() < head.mark() - 3, "marks " + head + low + belly); h.assertTrue(Tuffi.judge(60, 9, 80, false).mark() <= 10, "never more than ten"); h.succeed();
    }
    @GameTest public void coldFeastAndCure(GameTestHelper h) {
        var p = PhoneServicesGameTest.player(h, "Malaticcio"); p.setGameMode(GameType.SURVIVAL);
        for (int i = 0; i < 30; i++) Salute.chill(p, 5); h.assertTrue(Salute.ill(p) == Salute.Ill.RAFFREDDORE || Salute.ill(p) == Salute.Ill.INFLUENZA, "rain brings a cold"); int before = Salute.left(p); h.assertTrue(!Salute.medicine(p, "digestivo") && Salute.medicine(p, "sciroppo") && Salute.left(p) < before / 2, "the right medicine only"); Salute.heals(p);
        for (int i = 0; i < 20 && Salute.ill(p) == Salute.Ill.SANO; i++) Salute.ate(p, new ItemStack(Items.COOKED_BEEF)); h.assertTrue(Salute.ill(p) == Salute.Ill.INDIGESTIONE, "too much is too much"); h.assertTrue(Salute.medicine(p, "digestivo") && Salute.ill(p) == Salute.Ill.SANO, "the digestive settles it");
        var q = PhoneServicesGameTest.player(h, "Moderato"); q.setGameMode(GameType.SURVIVAL); for (int i = 0; i < 3; i++) Salute.ate(q, new ItemStack(Items.COOKED_BEEF)); h.assertTrue(Salute.ill(q) == Salute.Ill.SANO, "three steaks do no harm"); h.succeed();
    }
    @GameTest public void theBarbersBill(GameTestHelper h) {
        int was = Aspetto.style(0, 0, 0, 0), now = Aspetto.style(2, 1, 5, 1); h.assertTrue(Aspetto.price(was, now) == Aspetto.CUT + Aspetto.DYE + Aspetto.TRIM + Aspetto.TATTOO_PRICE[0] && Aspetto.price(now, now) == 0 && Aspetto.price(now, Aspetto.style(2, 1, 5, 0)) == Aspetto.LASER, "bill");
        for (int hair = 0; hair < Aspetto.HAIR.length; hair++) for (int t = 0; t < 256; t += 17) { int s = Aspetto.style(hair, 7, 6, t), l = Aspetto.pack(s, 15, 7); h.assertTrue(Aspetto.hair(l & 0x1ffff) == hair && Aspetto.ink(l) == 7 && Aspetto.beard(l) == 6 && Aspetto.tattoos(l & 0x1ffff) == t, "packed and back"); } h.succeed();
    }
    @GameTest public void officesWithATrade(GameTestHelper h) {
        h.assertTrue(Uffici.ALL.size() >= 27, "offices " + Uffici.ALL.size()); for (var o : Uffici.ALL) { var s = RealMap.get().shops(o.x() >> 4, o.z() >> 4).stream().filter(i -> i.x() == o.x() && i.z() == o.z()).findFirst().orElse(null); h.assertTrue(s != null && s.kind().equals("ufficio") && ShopHours.front(s).name().equals(o.name()), "a real office at " + o); } h.succeed();
    }
}
