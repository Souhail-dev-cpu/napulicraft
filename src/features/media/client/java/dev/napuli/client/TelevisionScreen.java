package dev.napuli.client;

import static dev.napuli.CityText.t;
import dev.napuli.TelevisionProgram;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** An original broadcast driven by the city's fictional calendar. */
final class TelevisionScreen extends NapoliScreen {
    private final TelevisionProgram program;
    private int elapsed;
    TelevisionScreen(TelevisionProgram program) { super(Component.literal("TeleNapoli")); this.program = program; }
    static void register() { ClientPlayNetworking.registerGlobalReceiver(TelevisionProgram.TYPE, (p, c) -> c.client().gui.setScreen(new TelevisionScreen(p))); }
    @Override public void tick() { super.tick(); elapsed++; }
    @Override protected Component subtitle() { return t("screen.tv_channel." + program.channel()); }
    @Override protected void init() {
        layout(460, 292);
        button(left + 10, bottom - 26, panelWidth - 20, t("screen.tv_back"), this::onClose);
    }
    /** the map changes from one part of the day to the next while the announcer's text runs below */
    private void weather(GuiGraphicsExtractor g, int x, int y, int w, int end) {
        var news = PressScreen.latest();
        var today = news.days().getFirst();
        int part = elapsed / 80 % 4, side = 118, mapWidth = w - side - 8, mapHeight = Math.min(end - y - 34, mapWidth * 333 / 460);
        mapWidth = Math.min(mapWidth, mapHeight * 460 / 333);
        WeatherPanel.map(g, new WeatherPanel.Text() {
            @Override public void draw(String text, int tx, int ty, int color, boolean bold) { g.text(font, text, tx, ty - 7, color, false); }
            @Override public int width(String text, boolean bold) { return font.width(text); }
        }, today, part, x, y, mapWidth, mapHeight);
        g.fill(x, y, x + mapWidth, y + 12, 0xc0122630);
        g.text(font, dev.napuli.CityWeather.PARTS[part], x + 4, y + 2, ACCENT, false);
        String degrees = "adesso " + news.degrees() + "°";
        g.text(font, degrees, x + mapWidth - 4 - font.width(degrees), y + 2, TEXT, false);
        int sx = x + mapWidth + 8, sw = x + w - sx, row = mapHeight / news.days().size();
        for (int i = 0; i < news.days().size(); i++) {
            var d = news.days().get(i);
            int ry = y + i * row;
            g.fill(sx, ry, sx + sw, ry + row - 2, SURFACE);
            g.fill(sx, ry, sx + 2, ry + row - 2, d.alert().color);
            WeatherPanel.icon(g, WeatherPanel.icon(d.sky(), false), sx + 5, ry + (row - 18) / 2, 16);
            g.text(font, i == 0 ? "Oggi" : WeatherPanel.weekday(d.day(), false), sx + 26, ry + (row - 10) / 2, TEXT, false);
            String t = d.min() + "° / " + d.max() + "°";
            g.text(font, t, sx + sw - 4 - font.width(t), ry + (row - 10) / 2, GOLD, false);
        }
        g.fill(x, y + mapHeight + 4, x + w, end, SURFACE);
        String text = program.opponent() + "   +++   ";
        int width = Math.max(1, font.width(text)), shift = (int) ((elapsed * 1.4) % width);
        g.enableScissor(x + 4, y + mapHeight + 4, x + w - 4, end);
        for (int tx = -shift; tx < w; tx += width) g.text(font, text, x + 4 + tx, y + mapHeight + 4 + (end - y - mapHeight - 12) / 2, TEXT, false);
        g.disableScissor();
    }
    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        int x = left, y = top, w = panelWidth;
        boolean sport = program.channel().equals("SPORT") && !program.opponent().isEmpty();
        if (sport) {
            int fieldTop = y + 65, fieldBottom = bottom - 44, fieldHeight = fieldBottom - fieldTop;
            for (int stripe = 0; stripe < 10; stripe++) g.fill(x + 10 + stripe * (w - 20) / 10, fieldTop,
                    x + 10 + (stripe + 1) * (w - 20) / 10, fieldBottom, stripe % 2 == 0 ? 0xff247c40 : 0xff2c934d);
            g.fill(x + w / 2, fieldTop, x + w / 2 + 1, fieldBottom, 0xffe4eed9);
            g.fill(x + 10, fieldTop, x + w - 10, fieldTop + 1, 0xffe4eed9);
            g.fill(x + 10, fieldBottom - 1, x + w - 10, fieldBottom, 0xffe4eed9);
            int minute = Math.min(90, program.minute() + elapsed * 90 / Math.max(1, program.duration()));
            String score = "NAPOLI " + program.napoli() * minute / 90 + " – " + program.away() * minute / 90 + " "
                    + program.opponent().toUpperCase(java.util.Locale.ROOT) + "   " + minute + "'";
            g.text(font, fit(font, score, w - 24), x + 12, y + 47, TEXT, false);
            double time = (program.clock() + elapsed + delta) / 20.;
            for (int team = 0; team < 2; team++) for (int player = 0; player < 11; player++) {
                int px = x + 18 + (int)((player % 4 + 1) * (w - 40) / 5. + Math.sin(time * .6 + player + team) * 7);
                int py = fieldTop + 10 + (int)((player / 4. + team * .5) * (fieldHeight - 20) / 4 + Math.cos(time + player) * 5);
                g.fill(px, py, px + 4, py + 6, team == 0 ? 0xff61c6f2 : 0xfff3f3f3);
                g.fill(px, py, px + 4, py + 1, 0xffe3b98f);
            }
            int bx = x + w / 2 + (int)(Math.sin(time * .7) * (w - 80) / 3);
            int by = fieldTop + fieldHeight / 2 + (int)(Math.sin(time * 1.3) * (fieldHeight - 20) / 3);
            g.fill(bx, by, bx + 3, by + 3, 0xffffffff);
        } else if (program.channel().equals("WEATHER") && PressScreen.latest() != null) {
            weather(g, x + 12, y + 42, w - 24, bottom - 42);
        } else {
            Component text = switch (program.channel()) {
                case "NEWS" -> t("screen.tv_news");
                case "WEATHER" -> Component.literal(program.opponent());
                default -> t("screen.tv_no_match");
            };
            paragraph(g, text, x + 14, y + 50, w - 28, Math.max(1, (panelHeight - 100) / 11), TEXT);
        }
    }
}
