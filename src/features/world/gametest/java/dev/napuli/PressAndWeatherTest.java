package dev.napuli;

import java.util.HashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;

/** The bulletin must look like the climate of Naples and must come true; the papers must always have something to say. */
public final class PressAndWeatherTest {
    @GameTest public void theClimateIsTheOneOfNaples(GameTestHelper h) {
        int rainy = 0, storms = 0, red = 0, days = 365 * 20;
        double january = 0, august = 0;
        int[] wet = new int[12];
        for (int d = 0; d < days; d++) {
            var day = CityWeather.day(77L, d);
            var date = Hud.FIRST_DAY.plusDays(d);
            h.assertTrue(day.min() < day.max() && day.parts().size() == 4, "A sensible day");
            if (day.sky().wet()) { rainy++; wet[date.getMonthValue() - 1]++; }
            if (day.sky() == CityWeather.Sky.TEMPORALE) storms++;
            if (day.alert() == CityWeather.Alert.ROSSA) red++;
            if (date.getMonthValue() == 1) january += (day.min() + day.max()) / 2.;
            if (date.getMonthValue() == 8) august += (day.min() + day.max()) / 2.;
            for (var p : day.parts()) h.assertTrue(p.sky().wet() == p.rain() > 0 && (!p.sky().wet() || p.chance() >= 70), "Rain is announced as rain");
        }
        h.assertTrue(rainy / 20. > 72 && rainy / 20. < 108, "Rainy days in a year: " + rainy / 20.);
        h.assertTrue(january / 620 > 6 && january / 620 < 12 && august / 620 > 23 && august / 620 < 29, "January " + january / 620 + ", August " + august / 620);
        h.assertTrue(wet[6] < wet[10] && wet[6] < wet[11] / 2, "July is dry");
        h.assertTrue(storms > 0 && red > 0 && red / 20. < 6, "Red alerts in a year: " + red / 20.);
        h.succeed();
    }

    @GameTest public void theForecastComesTrue(GameTestHelper h) {
        int right = 0, n = 1500;
        for (long d = 0; d < n; d++) {
            for (int ahead = 0; ahead < 3; ahead++) h.assertTrue(CityWeather.forecast(5L, d, ahead).parts().equals(CityWeather.day(5L, d).parts()), "Sure for two days");
            if (CityWeather.forecast(5L, d, 4).sky().wet() == CityWeather.day(5L, d).sky().wet()) right++;
        }
        h.assertTrue(right > n * .8 && right < n, "The fourth day is likely, not sure: " + right);
        for (long d = 0; d < 40; d++) for (long t = 0; t < 24000; t += 1500) {
            int now = CityWeather.degrees(5L, d, t);
            h.assertTrue(now >= Math.min(CityWeather.day(5L, d).min(), CityWeather.day(5L, d - 1).min()) - 1 && now <= CityWeather.day(5L, d).max() + 1, "Between the lowest and the highest");
            h.assertTrue(!CityWeather.speech(CityWeather.bulletin(5L, d), t).isBlank(), "The announcer has something to say");
        }
        h.succeed();
    }

    @GameTest public void bothPapersFillEveryPage(GameTestHelper h) {
        var city = h.getLevel();
        CityPress.report(city, "Cronaca", new net.minecraft.core.BlockPos(-1816, 66, 392), "Rogo spento. Intervento concluso.");
        CityPress.report(city, "Sport", new net.minecraft.core.BlockPos(-5700, 80, 1700), "Record di Ciro: 201 punti (Bowling).");
        for (int i = 0; i < 3; i++) CityPress.report(city, "Quartieri", new net.minecraft.core.BlockPos(1480, 67, -1272), "Scopa al Mercato - Scopa, Antonio " + i + " a 3 con Rosa.");
        var news = CityPress.edition(city, 0);
        h.assertTrue(news.stories().stream().filter(s -> s.contains("Scopa al Mercato")).count() == 1, "Only the last hand of cards");
        for (int paper = 0; paper < 2; paper++) for (long day = 0; day < 30; day++) {
            var on = new CityPress(paper, day, news.clock(), news.seed(), news.degrees(), news.weather(), news.forecast(), news.sport(), news.stories(), news.days(), news.board());
            var all = PressWriter.articles(paper, on);
            var titles = new HashSet<String>();
            h.assertTrue(all.size() >= 6, "Six stories at least");
            for (var a : all) {
                h.assertTrue(!a.title().isBlank() && !a.summary().isBlank() && a.body().size() >= 1 && titles.add(a.title() + a.stamp()), "A whole article: " + a.title());
                h.assertTrue(PressAndWeatherTest.class.getResource("/assets/napuli/textures/gui/giornale/" + a.photo() + ".png") != null, "The photo exists: " + a.photo());
            }
        }
        h.assertTrue(!PressWriter.articles(0, news).getFirst().title().equals(PressWriter.articles(1, news).getFirst().title()), "Two voices");
        // the printed copy survives saving
        var copy = CityPress.read(CityPress.copy(news, 1)).orElseThrow();
        h.assertTrue(copy.printed() && copy.open() == 11 && copy.day() == news.day() && copy.days().equals(news.days()) && copy.stories().contains(news.stories().getFirst()), "A copy keeps its edition");
        h.assertTrue(CityPress.SAVED.encodeStart(NbtOps.INSTANCE, copy).result().isPresent(), "Saved again");
        h.succeed();
    }
}
