package dev.napuli.client;

import dev.napuli.CityWeather;
import dev.napuli.Napuli;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** The pictures of the bulletin, the same in the newspapers and on television. */
final class WeatherPanel {
    private static final Identifier ICONS = Napuli.id("textures/gui/meteo.png"), MAP = Napuli.id("textures/gui/meteo_mappa.png");
    static final int WIND = 7;
    /** where the five zones are on the map (thousandths of its size), and how much warmer they are than the centre */
    private static final int[][] ZONES = {{370, 330, -2}, {565, 440, 0}, {165, 515, 0}, {275, 760, 1}, {800, 385, 1}};

    static void icon(GuiGraphicsExtractor g, int icon, int x, int y, int size) { g.blit(ICONS, x, y, x + size, y + size, icon / 8f, (icon + 1) / 8f, 0, 1); }
    static int icon(CityWeather.Sky sky, boolean night) { return night && sky.ordinal() < 2 ? 5 + sky.ordinal() : sky.ordinal(); }

    interface Text { void draw(String text, int x, int y, int color, boolean bold); int width(String text, boolean bold); }

    /** the map of the city with the sky of a part of the day over every zone */
    static void map(GuiGraphicsExtractor g, Text font, CityWeather.Day day, int part, int x, int y, int w, int h) {
        g.blit(MAP, x, y, x + w, y + h, 0, 1, 0, 1);
        var now = day.parts().get(part);
        for (int i = 0; i < ZONES.length; i++) {
            int zx = x + ZONES[i][0] * w / 1000, zy = y + ZONES[i][1] * h / 1000;
            var sky = now.sky();
            // the hills get the clouds first, the coast keeps the sun a little longer
            if (sky == CityWeather.Sky.VELATO && ZONES[i][2] > 0) sky = CityWeather.Sky.SERENO;
            String degrees = now.degrees() + ZONES[i][2] + "°";
            int tw = font.width(degrees, true);
            zx = Math.min(zx, x + w - 15 - tw);
            g.fill(zx - 9, zy - 9, zx + 13 + tw, zy + 9, 0xc8fffdf4);
            icon(g, icon(sky, part == 3), zx - 8, zy - 8, 16);
            font.draw(degrees, zx + 10, zy + 3, now.degrees() + ZONES[i][2] >= 28 ? 0xffb3341f : 0xff1f2a33, true);
        }
    }
    /** what the wind arrow says: where the air goes, not where it comes from */
    static String arrow(int from) { return new String[]{"↓", "↙", "←", "↖", "↑", "↗", "→", "↘"}[Math.floorMod(from, 8)]; }
    static String weekday(long day, boolean full) {
        var name = java.time.LocalDate.of(2026, 1, 1).plusDays(day).getDayOfWeek().getDisplayName(full ? java.time.format.TextStyle.FULL : java.time.format.TextStyle.SHORT, java.util.Locale.ITALIAN);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
    static List<String> moon(long day) { return List.of(new String[]{"Luna piena", "Gibbosa calante", "Ultimo quarto", "Luna calante", "Luna nuova", "Luna crescente", "Primo quarto", "Gibbosa crescente"}[(int) Math.floorMod(day, 8L)]); }
    private WeatherPanel() {}
}
