package dev.napuli;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;

/** Christmas in the right weeks, honest tombola cards, a pot that nobody inflates, dishes that end. */
public final class FesteGameTest {
    @GameTest public void theCalendarOfTheFeasts(GameTestHelper h) {
        h.assertTrue(!Feste.christmas(LocalDate.of(2026, 12, 7)) && Feste.christmas(LocalDate.of(2026, 12, 8)) && Feste.christmas(LocalDate.of(2027, 1, 6)) && !Feste.christmas(LocalDate.of(2027, 1, 7)), "lights from the Immacolata to the Epiphany");
        h.assertTrue(Feste.lastDay(LocalDate.of(2026, 12, 31)) && !Feste.lastDay(LocalDate.of(2026, 12, 30)) && Feste.epiphany(LocalDate.of(2026, 1, 6)), "the last day");
        int gone = 0; for (long d = 0; d < 100; d++) if (Natale.thieves(d)) gone++; h.assertTrue(gone > 10 && gone < 30, "the tree is stolen now and then " + gone);
        h.assertTrue(Natale.lights().size() > 300, "streets with lights"); h.succeed();
    }
    @GameTest public void cardsOfTheTombola(GameTestHelper h) {
        var dice = RandomSource.create(7);
        for (int n = 0; n < 400; n++) {
            var c = Tombola.card(dice); h.assertTrue(Arrays.stream(c).filter(x -> x > 0).distinct().count() == 15, "fifteen different numbers");
            for (int r = 0; r < 3; r++) { int row = r; h.assertTrue(IntStream.range(0, 9).filter(i -> c[row * 9 + i] > 0).count() == 5, "five a row"); }
            for (int col = 0; col < 9; col++) { int k = col, before = 0, low = col == 0 ? 1 : col * 10, high = col == 8 ? 90 : col * 10 + 9; h.assertTrue(IntStream.range(0, 3).anyMatch(r -> c[r * 9 + k] > 0), "no empty column"); for (int r = 0; r < 3; r++) { int v = c[r * 9 + col]; if (v == 0) continue; h.assertTrue(v >= low && v <= high && v > before, "every ten in its column, growing"); before = v; } }
        }
        h.succeed();
    }
    /** what everybody wins is what everybody put in; playing for a year neither makes one rich nor robs him */
    @GameTest public void thePotIsZeroSum(GameTestHelper h) {
        var dice = RandomSource.create(11); long in = 0, out = 0; int games = 3000, won = 0;
        for (int n = 0; n < games; n++) {
            int cards = 1 + n % 3; var g = new Tombola.Game(dice, cards); g.auto = true; int all = 0; for (int k = 0; k < 5; k++) { h.assertTrue(g.prize(k) > 0, "every prize pays"); all += g.prize(k); } h.assertTrue(all == g.pot, "the prizes are the pot " + all + " " + g.pot);
            int calls = 0; while (!g.over && calls++ < 95) g.call(); h.assertTrue(g.over && g.stage == 5 && g.called.size() <= 90, "the game ends"); in += cards; out += g.won; if (g.won > 0) won++;
        }
        double back = out / (double) in; Napuli.LOGGER.info("[FESTE] tombola: {} games, {}% with a prize, {} euro back for every euro", games, won * 100 / games, Math.round(back * 100) / 100.); h.assertTrue(back > .9 && back < 1.1, "fair game " + back);
        var lazy = new Tombola.Game(dice, 1); while (!lazy.over) lazy.call(); h.assertTrue(lazy.won == 0 && lazy.marked.isEmpty(), "who does not mark does not win"); h.assertTrue(!lazy.mark(99), "only called numbers"); h.succeed();
    }
    @GameTest public void dishesComeInOrderAndEnd(GameTestHelper h) {
        var p = PhoneServicesGameTest.player(h, "Commensale"); p.level().removeAttached(Feste.TRIAL); for (var id : List.of("spaghetti_vongole", "capitone_fritto", "baccala_napoletana", "insalata_rinforzo", "struffoli", "roccoco", "susamielli", "lenticchie_cotechino")) h.assertTrue(Feste.dish(id).has(net.minecraft.core.component.DataComponents.FOOD), id + " can be eaten");
        h.assertTrue("spaghetti_vongole".equals(Tavolata.next(p)), "first the spaghetti " + Tavolata.next(p)); for (int i = 0; i < 7; i++) { h.assertTrue(Tavolata.next(p) != null, "course " + i); Tavolata.served(p); } h.assertTrue(Tavolata.next(p) == null, "then nonna has finished"); h.succeed();
    }
}
