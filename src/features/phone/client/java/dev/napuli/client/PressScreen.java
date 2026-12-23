package dev.napuli.client;

import dev.napuli.CityPress;
import dev.napuli.CityWeather;
import dev.napuli.Napuli;
import dev.napuli.PressWriter;
import dev.napuli.PressWriter.Article;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;

/**
 * The two newspapers of Naples, laid out like real ones: a front page with a main story, a photo and the columns, then the city
 * pages, sport, the weather and the last page. Everything that is news can be clicked and read in full.
 * The sheet has its own size ({@link #W} x {@link #H}) and is enlarged by whole pixels, so the letters stay sharp.
 */
public final class PressScreen extends Screen {
    static final int W = 448, H = 312, BAR = 20;
    static final int FRONT = 0, CITY = 1, SPORT = 2, WEATHER = 3, LAST = 4;
    private static final String[] PAGES = {"Prima", "Cronaca", "Sport", "Meteo", "Svago"};
    private static final int INK = 0xff1f1c22, SOFT = 0xff5d5450, RULE = 0xff3b3438, HAIR = 0x663b3438;
    private static final int[] PAPER = {0xfff3eee0, 0xfff6e7d6}, ACCENT = {0xff14506e, 0xff8c2540}, SHADE = {0xffe5ddc8, 0xffecd6bf};

    private static CityPress latest;
    /** the last bulletin the server sent, for the television and the phone */
    static CityPress latest() { return latest; }

    private CityPress data;
    private int paper, page, list, lists = 1, part = -1;
    private Article reading;
    private List<Article> articles;
    private Article match;
    private int k = 2, gui = 3;
    private float ox, oy;
    private double mx, my;
    private record Spot(int x, int y, int w, int h, Runnable action) {}
    private final List<Spot> spots = new ArrayList<>();
    private final java.util.Map<String, Style> fonts = new java.util.HashMap<>();
    private final long opened = net.minecraft.util.Util.getMillis();

    public PressScreen(CityPress news) {
        super(Component.literal("Edicola"));
        take(news);
        turn(news);
    }
    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CityPress.TYPE, (news, ctx) -> {
            var gui = ctx.client().gui;
            if (!news.printed()) latest = news;
            if (gui.screen() instanceof PressScreen reader && !(reader.data.printed() && news.open() < 0)) {
                reader.take(news);
                if (news.open() >= 0) reader.turn(news);
            } else if (news.open() >= 0) gui.setScreen(new PressScreen(news));
        });
    }
    private void take(CityPress news) { data = news; articles = null; }
    private void turn(CityPress news) {
        int open = news.open() % 10;
        paper = open == 1 ? 1 : 0;
        page = open == 2 ? WEATHER : open == 3 ? CITY : FRONT;
        list = 0;
        reading = null;
    }
    public int page() { return page; }
    public void show(int paper, int page, int article) {
        go(paper, page);
        write();
        reading = article < 0 ? null : articles.get(Math.min(article, articles.size() - 1));
    }
    private void go(int paper, int page) {
        if (this.paper != paper) articles = null;
        this.paper = paper; this.page = page;
        list = 0; reading = null;
    }
    private void sound() { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f, .8f)); }
    private void write() {
        if (articles != null) return;
        articles = PressWriter.articles(paper, data);
        match = PressWriter.match(paper, data);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g) {}
    @Override public void removed() {
        if (minecraft.player != null) ClientPlayNetworking.send(new CityPress.Close());
        super.removed();
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double x = (event.x() * gui - ox) / k, y = (event.y() * gui - oy) / k;
        for (var s : List.copyOf(spots)) if (x >= s.x && x < s.x + s.w && y >= s.y && y < s.y + s.h) { s.action.run(); return true; }
        if (event.isRightMouse() && reading != null) { reading = null; sound(); return true; }
        return super.mouseClicked(event, doubled);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0) return false;
        step(vertical < 0 ? 1 : -1);
        return true;
    }
    @Override public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT || key == com.mojang.blaze3d.platform.InputConstants.KEY_UP) { step(-1); return true; }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT || key == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN) { step(1); return true; }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && reading != null) { reading = null; sound(); return true; }
        return super.keyPressed(event);
    }
    private void step(int d) {
        if (reading != null) {
            int i = articles.indexOf(reading) + d;
            if (i >= 0 && i < articles.size()) { reading = articles.get(i); sound(); }
            return;
        }
        if (page == CITY && list + d >= 0 && list + d < lists) { list += d; sound(); return; }
        int next = page + d;
        if (next < 0 || next >= PAGES.length) return;
        go(paper, next);
        if (d < 0 && next == CITY) { write(); list = Math.max(0, (articles.size() + 5) / 6 - 1); }
        sound();
    }

    // ------------------------------------------------------------------ type
    private Style face(String name) {
        return fonts.computeIfAbsent(name, n -> Style.EMPTY.withFont(new FontDescription.Resource(Napuli.id(n + "_" + Math.clamp(k, 1, 4)))));
    }
    /** y is the line the letters stand on */
    private void type(GuiGraphicsExtractor g, String s, String face, int x, int y, int color) { g.text(font, Component.literal(s).withStyle(face(face)), x, y - 7, color, false); }
    private int size(String s, String face) { return font.width(Component.literal(s).withStyle(face(face))); }
    private void centre(GuiGraphicsExtractor g, String s, String face, int x, int y, int color) { type(g, s, face, x - size(s, face) / 2, y, color); }
    private String cut(String s, String face, int w) {
        if (size(s, face) <= w) return s;
        while (!s.isEmpty() && size(s + "…", face) > w) s = s.substring(0, s.length() - 1);
        return s.stripTrailing() + "…";
    }
    private List<String> wrap(String text, String face, int w) {
        var out = new ArrayList<String>();
        var line = new StringBuilder();
        for (var word : text.split(" ")) {
            if (!line.isEmpty() && size(line + " " + word, face) > w) { out.add(line.toString()); line.setLength(0); }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
        }
        if (!line.isEmpty()) out.add(line.toString());
        return out;
    }
    /** a block of lines; the last one gets dots when there is more. Returns the base line after the block. */
    private int block(GuiGraphicsExtractor g, String text, String face, int x, int y, int w, int step, int max, int color, boolean justify) {
        var rows = wrap(text, face, w);
        for (int i = 0; i < Math.min(max, rows.size()); i++) {
            String row = rows.get(i);
            boolean last = i == rows.size() - 1;
            if (i == max - 1 && !last) row = cut(row + " " + rows.get(i + 1), face, w);
            if (justify && !last && row.indexOf(' ') > 0) {
                var words = row.split(" ");
                int free = w;
                for (var word : words) free -= size(word, face);
                if (free <= words.length * 6) {
                    int at = x, used = 0;
                    for (int n = 0; n < words.length; n++) {
                        type(g, words[n], face, at + used, y, color);
                        at += size(words[n], face);
                        used = free * (n + 1) / Math.max(1, words.length - 1);
                    }
                    y += step;
                    continue;
                }
            }
            type(g, row, face, x, y, color);
            y += step;
        }
        return y;
    }
    private void rule(GuiGraphicsExtractor g, int x, int y, int w, int thick, int color) { g.fill(x, y, x + w, y + thick, color); }
    private boolean over(int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    private void open(int x, int y, int w, int h, Article a) { spots.add(new Spot(x, y, w, h, () -> { reading = a; sound(); })); }
    private void photo(GuiGraphicsExtractor g, String id, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xffe9e4d8);
        float cut = Math.max(0, (1 - h * 300f / (w * 188f)) / 2);
        g.blit(Napuli.id("textures/gui/giornale/" + id + ".png"), x, y, x + w, y + h, 0, 1, cut, 1 - cut);
        g.fill(x, y, x + w, y + 1, RULE); g.fill(x, y + h - 1, x + w, y + h, RULE); g.fill(x, y, x + 1, y + h, RULE); g.fill(x + w - 1, y, x + w, y + h, RULE);
    }

    // ------------------------------------------------------------------ the sheet
    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        var window = minecraft.getWindow();
        gui = Math.max(1, (int) window.getGuiScale());
        int pw = window.getWidth(), ph = window.getHeight();
        int zoom = Math.max(1, Math.min(pw / (W + 8), ph / (H + BAR + 6)));
        if (zoom != k) { k = zoom; fonts.clear(); }
        ox = (pw - W * k) / 2; oy = Math.max(0, (ph - (H + BAR) * k) / 2);
        mx = (g.mouseX() * (double) gui - ox) / k; my = (g.mouseY() * (double) gui - oy) / k;
        write();
        spots.clear();
        g.fill(0, 0, width, height, 0xa0100c0c);
        g.pose().pushMatrix();
        float s = k / (float) gui;
        g.pose().translate(ox / gui, oy / gui);
        g.pose().scale(s, s);
        g.fill(5, 5, W + 5, H + 5, 0x70000000);
        g.fill(2, 2, W + 2, H + 2, 0xffcfc5ae);
        g.fill(0, 0, W, H, PAPER[paper]);
        for (int i = 0; i < 6; i++) g.fill(i, 0, i + 1, H, (12 - i * 2) << 24);
        if (reading != null) story(g);
        else switch (page) {
            case CITY -> city(g);
            case SPORT -> sport(g);
            case WEATHER -> weather(g);
            case LAST -> last(g);
            default -> front(g);
        }
        bar(g);
        g.pose().popMatrix();
        super.extractRenderState(g);
    }

    private void key(GuiGraphicsExtractor g, String label, int x, int w, boolean on, boolean enabled, Runnable action) {
        int y = H + 4;
        boolean hot = enabled && over(x, y, w, 14);
        g.fill(x, y, x + w, y + 14, on ? ACCENT[paper] : hot ? 0xff4a4046 : 0xe02c262b);
        centre(g, label, "serif_bold_10", x + w / 2, y + 10, enabled ? 0xfff6efe0 : 0xff8b8284);
        if (enabled) spots.add(new Spot(x, y, w, 14, action));
    }
    private void bar(GuiGraphicsExtractor g) {
        for (int i = 0; i < 2; i++) { int n = i; key(g, PressWriter.NAMES[i], i * 56, 54, paper == i, !data.printed() || paper == i, () -> { go(n, page); sound(); }); }
        for (int i = 0; i < PAGES.length; i++) { int n = i; key(g, PAGES[i], 120 + i * 46, 44, page == i && reading == null, true, () -> { go(paper, n); sound(); }); }
        if (!data.printed()) key(g, "Compra € 1", 358, 60, false, true, () -> ClientPlayNetworking.send(new CityPress.Buy(paper)));
        key(g, "X", 422, 26, false, true, this::onClose);
    }

    private void folio(GuiGraphicsExtractor g, String section) {
        rule(g, 10, 20, W - 20, 1, RULE);
        type(g, String.valueOf(page + 1), "serif_bold_12", 12, 15, ACCENT[paper]);
        type(g, section.toUpperCase(java.util.Locale.ROOT), "serif_bold_10", 26, 15, INK);
        centre(g, PressWriter.NAMES[paper], "serif_bold_12", W / 2, 15, ACCENT[paper]);
        String date = day();
        type(g, date, "serif_italic_8", W - 12 - size(date, "serif_italic_8"), 15, SOFT);
    }
    private String day() {
        var d = java.time.LocalDate.of(2026, 1, 1).plusDays(data.day());
        return WeatherPanel.weekday(data.day(), true) + " " + d.getDayOfMonth() + " " + d.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ITALIAN) + " " + d.getYear();
    }

    private void front(GuiGraphicsExtractor g) {
        int accent = ACCENT[paper];
        // ears: the number of the paper on the left, the sky on the right
        g.fill(10, 9, 78, 37, SHADE[paper]);
        centre(g, "Anno " + (1 + data.day() / 365) + "  N. " + (1 + data.day() % 365), "serif_bold_8", 44, 19, INK);
        centre(g, "Una copia € 1", "serif_7", 44, 27, SOFT);
        centre(g, data.printed() ? "copia stampata" : "edizione delle " + data.clock(), "serif_7", 44, 34, SOFT);
        var today = data.days().getFirst();
        g.fill(W - 78, 9, W - 10, 37, SHADE[paper]);
        WeatherPanel.icon(g, WeatherPanel.icon(sky(), night()), W - 76, 14, 18);
        type(g, data.degrees() + "°", "serif_bold_12", W - 55, 24, INK);
        type(g, today.min() + "° / " + today.max() + "°", "serif_7", W - 55, 33, SOFT);
        spots.add(new Spot(W - 78, 9, 68, 28, () -> { go(paper, WEATHER); sound(); }));
        centre(g, PressWriter.NAMES[paper], "serif_bold_34", W / 2, 33, accent);
        rule(g, 10, 40, W - 20, 2, accent);
        centre(g, day() + "   ·   " + PressWriter.MOTTOS[paper], "serif_italic_8", W / 2, 50, SOFT);
        rule(g, 10, 54, W - 20, 1, RULE);

        // the main story
        var top = articles.getFirst();
        int left = 10, wide = 288;
        boolean hot = over(left, 56, wide, 150);
        type(g, top.kicker().toUpperCase(java.util.Locale.ROOT), "serif_bold_8", left, 64, accent);
        String face = wrap(top.title(), "serif_bold_22", wide).size() <= 2 ? "serif_bold_22" : "serif_bold_18";
        int y = block(g, top.title(), face, left, face.endsWith("22") ? 84 : 81, wide, face.endsWith("22") ? 21 : 18, 2, hot ? accent : INK, false);
        y = block(g, top.summary(), "serif_italic_10", left, y - (face.endsWith("22") ? 6 : 3), wide, 11, 2, SOFT, false) - 4;
        int height = Math.min(100, 206 - y);
        photo(g, top.photo(), left, y, height * 300 / 188, height);
        int col = left + height * 300 / 188 + 8, cw = left + wide - col;
        type(g, top.by(), "serif_italic_8", col, y + 7, SOFT);
        int rows = (height - 22) / 9;
        block(g, String.join(" ", top.body()), "serif_9", col, y + 18, cw, 9, rows, INK, true);
        type(g, "continua »", "serif_bold_8", left + wide - size("continua »", "serif_bold_8"), y + height, accent);
        open(left, 56, wide, y + height - 56, top);

        // the side column: weather and the match
        int sx = 308, sw = W - 10 - sx;
        g.fill(302, 58, 303, 206, HAIR);
        rule(g, sx, 58, sw, 2, accent);
        type(g, "IL TEMPO", "serif_bold_8", sx, 69, accent);
        var alert = today.alert();
        if (alert != CityWeather.Alert.VERDE) { g.fill(sx + sw - 62, 62, sx + sw, 71, alert.color); centre(g, "allerta " + alert.label, "serif_bold_8", sx + sw - 31, 69, 0xffffffff); }
        for (int i = 0; i < 3; i++) {
            var d = data.days().get(Math.min(i, data.days().size() - 1));
            int cx = sx + sw * i / 3 + sw / 6;
            centre(g, i == 0 ? "Oggi" : WeatherPanel.weekday(d.day(), false), "serif_bold_8", cx, 80, INK);
            WeatherPanel.icon(g, WeatherPanel.icon(d.sky(), false), cx - 10, 83, 20);
            centre(g, d.min() + "°/" + d.max() + "°", "serif_7", cx, 111, SOFT);
        }
        spots.add(new Spot(sx, 58, sw, 56, () -> { go(paper, WEATHER); sound(); }));
        rule(g, sx, 117, sw, 1, HAIR);
        type(g, "LO SPORT", "serif_bold_8", sx, 128, accent);
        boolean sportHot = over(sx, 118, sw, 88);
        int sy = block(g, match.title(), "serif_bold_12", sx, 141, sw, 12, 3, sportHot ? accent : INK, false);
        sy = block(g, match.summary(), "serif_italic_8", sx, sy, sw, 9, 2, SOFT, false);
        block(g, String.join(" ", match.body()), "serif_9", sx, sy + 2, sw, 9, Math.max(1, (208 - sy) / 9), INK, false);
        spots.add(new Spot(sx, 118, sw, 88, () -> { go(paper, SPORT); sound(); }));

        // three stories at the foot of the page
        rule(g, 10, 211, W - 20, 1, RULE);
        for (int i = 0; i < 3 && i + 1 < articles.size(); i++) {
            var a = articles.get(i + 1);
            int cx = 10 + i * 144, w = 140;
            boolean h = over(cx, 213, w, 96);
            if (i > 0) g.fill(cx - 3, 216, cx - 2, 306, HAIR);
            type(g, cut(a.kicker().toUpperCase(java.util.Locale.ROOT), "serif_bold_8", w - 4), "serif_bold_8", cx + 1, 221, accent);
            int yy = block(g, a.title(), "serif_bold_12", cx + 1, 234, w - 4, 12, 3, h ? accent : INK, false);
            block(g, a.body().getFirst(), "serif_9", cx + 1, yy, w - 4, 9, Math.max(1, (311 - yy) / 9), INK, true);
            open(cx, 213, w, 96, a);
        }
    }
    private CityWeather.Sky sky() { for (var s : CityWeather.Sky.values()) if (s.label.equals(data.weather())) return s; return CityWeather.Sky.SERENO; }
    private boolean night() { int h = Integer.parseInt(data.clock().substring(0, 2)); return h < 6 || h >= 19; }
    private int part() { int h = Integer.parseInt(data.clock().substring(0, 2)); return h < 6 ? 3 : h < 12 ? 0 : h < 18 ? 1 : 2; }

    private void city(GuiGraphicsExtractor g) {
        folio(g, paper == 0 ? "Cronaca di Napoli" : "'E fatte d''o juorno");
        int accent = ACCENT[paper];
        lists = Math.max(1, (articles.size() + 5) / 6);
        list = Math.min(list, lists - 1);
        for (int i = 0; i < 6 && list * 6 + i < articles.size(); i++) {
            var a = articles.get(list * 6 + i);
            int x = 10 + i % 2 * 218, y = 25 + i / 2 * 92, w = 210;
            boolean hot = over(x, y, w, 88);
            if (i % 2 == 1) g.fill(x - 5, y, x - 4, y + 86, HAIR);
            if (i >= 2) rule(g, x, y - 3, w, 1, HAIR);
            photo(g, a.photo(), x, y + 2, 82, 52);
            type(g, cut(a.stamp() + "  " + a.kicker(), "serif_bold_8", 122), "serif_bold_8", x + 88, y + 9, accent);
            int yy = block(g, a.title(), "serif_bold_12", x + 88, y + 21, 122, 12, 3, hot ? accent : INK, false);
            if (yy < y + 57) type(g, cut(a.by(), "serif_italic_8", 122), "serif_italic_8", x + 88, yy - 2, SOFT);
            block(g, a.summary() + " " + a.body().getFirst(), "serif_9", x, y + 65, w, 9, 3, INK, true);
            open(x, y, w, 88, a);
        }
        if (lists > 1) {
            String s = "« " + (list + 1) + " di " + lists + " »";
            centre(g, s, "serif_bold_8", W / 2, H - 4, accent);
            spots.add(new Spot(W / 2 - 40, H - 12, 40, 12, () -> { if (list > 0) { list--; sound(); } }));
            spots.add(new Spot(W / 2, H - 12, 40, 12, () -> { if (list + 1 < lists) { list++; sound(); } }));
        }
    }

    private void story(GuiGraphicsExtractor g) {
        var a = reading;
        int accent = ACCENT[paper];
        folio(g, a.desk());
        type(g, a.kicker().toUpperCase(java.util.Locale.ROOT), "serif_bold_10", 12, 33, accent);
        String face = wrap(a.title(), "serif_bold_22", W - 24).size() <= 2 ? "serif_bold_22" : "serif_bold_18";
        int step = face.endsWith("22") ? 22 : 18;
        int y = block(g, a.title(), face, 12, 34 + step - 3, W - 24, step, 2, INK, false);
        y = block(g, a.summary(), "serif_italic_10", 12, y - step + 14, W - 24, 12, 2, SOFT, false);
        rule(g, 12, y - 7, W - 24, 1, HAIR);
        type(g, a.by() + (a.stamp().isEmpty() ? "" : "   ·   " + a.stamp()), "serif_italic_8", 12, y + 3, SOFT);
        int top = y + 9, pw = 210, ph = Math.min(132, 226 - top);
        photo(g, a.photo(), 12, top, pw, ph);
        block(g, a.caption(), "serif_italic_8", 12, top + ph + 9, pw, 9, 1, SOFT, false);
        int x = 232, w = W - 12 - x, yy = top + 7;
        for (int i = 0; i < a.body().size(); i++) {
            String text = a.body().get(i);
            if (i == 0) {
                // the first letter of the story takes two lines
                String cap = text.startsWith("'") || text.startsWith("«") || text.startsWith("L'") ? text.substring(0, 2) : text.substring(0, 1);
                int cw = size(cap, "serif_bold_22") + 3;
                type(g, cap, "serif_bold_22", x, yy + 9, accent);
                var first = wrap(text.substring(cap.length()), "serif_9", w - cw);
                int n = Math.min(2, first.size());
                for (int r = 0; r < n; r++) { type(g, first.get(r), "serif_9", x + cw, yy, INK); yy += 11; }
                if (first.size() > n) yy = block(g, String.join(" ", first.subList(n, first.size())), "serif_9", x, yy, w, 11, 12, INK, true);
            } else yy = block(g, text, "serif_9", x + 6, yy + 3, w - 6, 11, 12, INK, true);
        }
        if (a.story() != null && a.story().located()) block(g, "Il luogo: " + a.story().where() + " (X " + a.story().x() + ", Z " + a.story().z() + ")", "serif_bold_8", x, Math.min(yy + 6, 232), w, 9, 2, accent, false);
        // three more stories to go on with
        rule(g, 12, 244, W - 24, 2, accent);
        int shown = 0, from = Math.max(0, articles.indexOf(a));
        for (int i = 1; i < articles.size() && shown < 3; i++) {
            var other = articles.get((from + i) % articles.size());
            int bx = 12 + shown * 143, bw = 138;
            boolean hot = over(bx, 248, bw, 46);
            photo(g, other.photo(), bx, 250, 54, 34);
            type(g, cut(other.kicker(), "serif_italic_8", bw - 60), "serif_italic_8", bx + 59, 256, SOFT);
            block(g, other.title(), "serif_bold_8", bx + 59, 266, bw - 60, 9, 3, hot ? accent : INK, false);
            open(bx, 248, bw, 46, other);
            shown++;
        }
        type(g, "« torna alla pagina", "serif_bold_8", 12, H - 5, accent);
        spots.add(new Spot(10, H - 14, 90, 13, () -> { reading = null; sound(); }));
        int at = articles.indexOf(a);
        if (at >= 0 && at + 1 < articles.size()) {
            String next = cut("Prossima: " + articles.get(at + 1).title(), "serif_bold_8", 200) + " »";
            int nx = W - 12 - size(next, "serif_bold_8");
            type(g, next, "serif_bold_8", nx, H - 5, accent);
            spots.add(new Spot(nx, H - 14, W - 12 - nx, 13, () -> step(1)));
        }
    }

    private void sport(GuiGraphicsExtractor g) {
        folio(g, "Sport");
        int accent = ACCENT[paper];
        type(g, match.kicker().toUpperCase(java.util.Locale.ROOT), "serif_bold_8", 12, 31, accent);
        int y = block(g, match.title(), "serif_bold_18", 12, 47, 262, 17, 2, INK, false);
        y = block(g, match.summary(), "serif_italic_10", 12, y - 4, 262, 11, 2, SOFT, false);
        photo(g, match.photo(), 12, y - 4, 128, 80);
        int yy = y + 4;
        for (var t : match.body()) yy = block(g, t, "serif_9", 146, yy, 128, 9, 5, INK, true) + 2;
        g.fill(282, 26, 283, 196, HAIR);
        type(g, "SERIE A", "serif_bold_10", 290, 33, accent);
        type(g, "PT", "serif_bold_8", 410, 33, SOFT); type(g, "G", "serif_bold_8", 428, 33, SOFT);
        int row = 45, fixture = 0, record = 0;
        for (var line : data.board()) {
            var p = line.split("[|]");
            if (p[0].equals("C") && p.length == 5) {
                if ((row - 45) / 11 % 2 == 0) g.fill(288, row - 8, W - 10, row + 3, SHADE[paper]);
                boolean us = p[2].contains("Napoli");
                type(g, p[1], "serif_bold_8", 290, row, SOFT);
                type(g, cut(p[2], us ? "serif_bold_8" : "serif_9", 100), us ? "serif_bold_8" : "serif_9", 302, row, us ? accent : INK);
                type(g, p[3], "serif_bold_8", 410, row, INK); type(g, p[4], "serif_9", 428, row, SOFT);
                row += 11;
            } else if (p[0].equals("F") && p.length == 4) {
                int fx = 290, fy = 159 + fixture++ * 10;
                if (fy > 199) continue;
                if (fixture == 1) type(g, "RISULTATI E PROSSIME GARE", "serif_bold_8", 290, 149, accent);
                type(g, cut(p[1] + " - " + p[2], "serif_9", 112), "serif_9", fx, fy, INK);
                type(g, p[3], "serif_bold_8", W - 12 - size(p[3], "serif_bold_8"), fy, INK);
            } else if (p[0].equals("R") && p.length == 4) {
                if (record == 0) {
                    rule(g, 10, 204, W - 20, 2, accent);
                    type(g, "SALA GIOCHI OLTREMARE", "serif_bold_10", 12, 216, accent);
                    String s = "I record da battere, Viale Kennedy";
                    type(g, s, "serif_italic_8", W - 12 - size(s, "serif_italic_8"), 216, SOFT);
                }
                int cx = 10 + record % 3 * 144, cy = 222 + record / 3 * 43;
                g.fill(cx, cy, cx + 138, cy + 39, SHADE[paper]);
                type(g, cut(p[1], "serif_9", 130), "serif_9", cx + 5, cy + 10, SOFT);
                type(g, p[3], "serif_bold_15", cx + 5, cy + 25, INK);
                type(g, cut(p[2], "serif_italic_8", 130), "serif_italic_8", cx + 5, cy + 35, accent);
                record++;
            }
        }
        if (row == 45) block(g, "La classifica arriva dopo la prima giornata.", "serif_9", 290, 46, 140, 10, 3, SOFT, false);
    }

    private void weather(GuiGraphicsExtractor g) {
        folio(g, "Il tempo");
        int accent = ACCENT[paper];
        var today = data.days().getFirst();
        int now = part(), shown = part < 0 ? now : part;
        var p = today.parts().get(shown);
        type(g, paper == 0 ? "Il bollettino" : "Che tiempo fa?", "serif_bold_18", 12, 38, INK);
        var alert = today.alert();
        String label = alert == CityWeather.Alert.VERDE ? "Nessuna allerta" : "Allerta " + alert.label;
        int aw = size(label, "serif_bold_10") + 12;
        g.fill(258 - aw, 26, 258, 40, alert.color);
        type(g, label, "serif_bold_10", 264 - aw, 36, 0xffffffff);
        for (int i = 0; i < 4; i++) {
            int n = i, x = 12 + i * 62;
            g.fill(x, 44, x + 60, 56, i == shown ? accent : SHADE[paper]);
            centre(g, i == now ? CityWeather.PARTS[i] + " •" : CityWeather.PARTS[i], "serif_bold_8", x + 30, 53, i == shown ? 0xffffffff : INK);
            spots.add(new Spot(x, 44, 60, 12, () -> { part = n; sound(); }));
        }
        WeatherPanel.map(g, new WeatherPanel.Text() {
            @Override public void draw(String text, int x, int y, int color, boolean bold) { type(g, text, bold ? "serif_bold_10" : "serif_9", x, y, color); }
            @Override public int width(String text, boolean bold) { return size(text, bold ? "serif_bold_10" : "serif_9"); }
        }, today, shown, 12, 58, 246, 160);
        // now, on the right
        int x = 266, w = W - 12 - x;
        boolean live = shown == now;
        WeatherPanel.icon(g, WeatherPanel.icon(live ? sky() : p.sky(), live ? night() : shown == 3), x, 26, 32);
        type(g, (live ? data.degrees() : p.degrees()) + "°", "serif_bold_34", x + 38, 53, INK);
        type(g, live ? data.weather() : p.sky().label, "serif_bold_12", x, 72, INK);
        String when = live ? "adesso, ore " + data.clock() : CityWeather.PARTS[shown].toLowerCase(java.util.Locale.ROOT) + " di oggi";
        type(g, when, "serif_italic_8", x + w - size(when, "serif_italic_8"), 72, SOFT);
        String[][] facts = {{"Vento", p.windName() + (p.wind() < 6 ? "" : "  " + p.wind() + " km/h")}, {"Mare", p.seaName()}, {"Umidità", p.humidity() + "%"},
                {"Pioggia", p.chance() + "%" + (p.rain() > 0 ? "  " + p.rain() + " mm" : "")}, {"Sole", "sorge 05:13, tramonta 18:47"}, {"Luna", WeatherPanel.moon(today.day()).getFirst()}};
        for (int i = 0; i < facts.length; i++) {
            int fy = 86 + i * 12;
            rule(g, x, fy - 9, w, 1, HAIR);
            type(g, facts[i][0], "serif_italic_8", x, fy, SOFT);
            type(g, facts[i][1], "serif_bold_8", x + w - size(facts[i][1], "serif_bold_8"), fy, INK);
        }
        rule(g, x, 149, w, 2, accent);
        block(g, data.forecast(), "serif_9", x, 161, w, 10, 6, INK, false);
        // the next days
        rule(g, 10, 223, W - 20, 1, RULE);
        for (int i = 0; i < data.days().size(); i++) {
            var d = data.days().get(i);
            int cx = 10 + i * 86, cw = 84;
            g.fill(cx, 227, cx + cw, 296, i == 0 ? SHADE[paper] : 0x14000000);
            g.fill(cx, 227, cx + cw, 229, d.alert().color);
            type(g, i == 0 ? "Oggi" : WeatherPanel.weekday(d.day(), true), "serif_bold_10", cx + 4, 239, INK);
            WeatherPanel.icon(g, WeatherPanel.icon(d.sky(), false), cx + 3, 242, 24);
            type(g, d.max() + "°", "serif_bold_15", cx + 32, 258, INK);
            type(g, d.min() + "°", "serif_9", cx + 60, 258, SOFT);
            type(g, d.sky().label, "serif_9", cx + 4, 276, INK);
            type(g, "pioggia " + d.chance() + "%", "serif_7", cx + 4, 285, 0xff2e6187);
            type(g, "attendibilità " + d.trust() + "%", "serif_7", cx + 4, 293, SOFT);
        }
        type(g, "Allerta per la zona 1: Piana campana, Napoli, isole, area vesuviana. Oltre il terzo giorno la previsione può cambiare.", "serif_7", 12, 306, SOFT);
    }

    private void last(GuiGraphicsExtractor g) {
        folio(g, paper == 0 ? "Tempo libero" : "'A pagina d''o spasso");
        int accent = ACCENT[paper];
        type(g, "L'oroscopo", "serif_bold_18", 12, 38, INK);
        for (int i = 0; i < 12; i++) {
            int x = 12 + i % 2 * 142, y = 50 + i / 2 * 31, w = 134;
            type(g, PressWriter.SIGNS[i], "serif_bold_8", x, y, accent);
            int luck = PressWriter.luck(i, data.seed(), data.day());
            for (int s = 0; s < 5; s++) { int sx = x + w - 34 + s * 7; g.fill(sx, y - 5, sx + 5, y, s < luck ? 0xffd39a1f : 0x30000000); }
            block(g, PressWriter.stars(paper, i, data.seed(), data.day()), "serif_9", x, y + 10, w, 9, 2, INK, false);
        }
        g.fill(296, 26, 297, 226, HAIR);
        int x = 304, w = W - 12 - x;
        g.fill(x, 26, x + w, 92, SHADE[paper]);
        type(g, "I numeri della smorfia", "serif_bold_10", x + 6, 38, accent);
        var numbers = PressWriter.smorfia(data.seed(), data.day());
        for (int i = 0; i < numbers.size(); i++) {
            var p = numbers.get(i).split(" - ", 2);
            type(g, p[0], "serif_bold_15", x + 6, 54 + i * 15, INK);
            type(g, cut(p[1], "serif_italic_10", w - 40), "serif_italic_10", x + 32, 54 + i * 15, SOFT);
        }
        type(g, "Il proverbio", "serif_bold_10", x, 106, accent);
        block(g, "«" + PressWriter.saying(data.seed(), data.day()) + "»", "serif_italic_10", x, 118, w, 12, 5, INK, false);
        photo(g, "vicoli", x, 160, w, 66);
        rule(g, 10, 234, W - 20, 2, accent);
        type(g, "Piccoli annunci", "serif_bold_12", 12, 248, INK);
        var ads = PressWriter.ads(paper, data.seed(), data.day());
        for (int i = 0; i < ads.size(); i++) {
            int ax = 10 + i * 108;
            if (i > 0) g.fill(ax - 3, 254, ax - 2, 306, HAIR);
            block(g, ads.get(i), "serif_9", ax + 2, 262, 100, 9, 5, INK, false);
        }
    }
}
