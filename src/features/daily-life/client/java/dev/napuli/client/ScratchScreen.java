package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

/** A scratch card in the hand: the foil comes off under the mouse, two pixels at a time. */
public final class ScratchScreen extends NapoliScreen {
    private static final int PX = 2, W = 44, H = 28;
    private final ScratchCard.View view;
    private final ScratchCard.Series series;
    private final boolean[][] foil;
    private final int[] gone;
    private final List<double[]> crumbs = new ArrayList<>();
    private double lastX, lastY;
    private boolean finished;
    private int since, rubbed;

    ScratchScreen(ScratchCard.View v) {
        super(Component.literal(ScratchCard.Series.values()[v.series()].title));
        view = v; series = ScratchCard.Series.values()[v.series()];
        foil = new boolean[view.winning().size() + view.cells().size() / 2][W / PX * (H / PX)];
        gone = new int[foil.length];
        for (var f : foil) Arrays.fill(f, true);
    }
    static Identifier art(ScratchCard.Series s) { return Napuli.id("textures/item/gratta_" + s.name().toLowerCase(Locale.ROOT) + ".png"); }
    static void face(GuiGraphicsExtractor g, ScratchCard.Series s, int x, int y, int w, int h) {
        int[][] shades = {{0xffb3202c, 0xffc63440, 0xffd8505a}, {0xff1f4a86, 0xff2f63a8, 0xffc96a34}, {0xff1f6b46, 0xff2c8558, 0xff3f9f6c}};
        var c = shades[s.ordinal()];
        g.fill(x, y, x + w, y + h, 0xfff3dca0);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, c[0]);
        for (int i = 0; i < 9; i++) g.fill(x + 2, y + h - 2 - (9 - i) * h / 18, x + w - 2, y + h - 2, i < 5 ? c[1] : c[2]);
        for (int i = x + 6; i < x + w - 6; i += 8) { g.fill(i, y + 4, i + 2, y + 5, 0x66ffffff); g.fill(i, y + h - 5, i + 2, y + h - 4, 0x66ffffff); }
    }
    boolean finished() { return finished; }
    ScratchCard.View view() { return view; }
    private int columns() { return series.cells > 9 ? 6 : 3; }
    /** left corner of a patch: the winning numbers above, then the numbers of the player */
    int[] spot(int i) {
        int won = view.winning().size();
        if (i < won) return new int[] {left + panelWidth - 16 - (won - i) * (W + 6), top + 34};
        int k = i - won, columns = columns(), x0 = left + (panelWidth - columns * (W + 8) + 8) / 2;
        return new int[] {x0 + k % columns * (W + 8), top + 88 + k / columns * (H + 6)};
    }
    private int rows() { return (series.cells + columns() - 1) / columns(); }
    @Override protected void init() {
        layout(columns() > 3 ? 336 : 236, 88 + rows() * (H + 6) + 40);
        if (finished) button(left + 14, bottom - 27, panelWidth - 28, Component.literal(view.won() > 0 ? "Incassa " + view.won() + " €" : "Butta il biglietto"), this::onClose);
        else button(left + 14, bottom - 27, panelWidth - 28, Component.literal("Gratta tutto"), () -> { for (var f : foil) Arrays.fill(f, false); finish(); });
    }
    @Override protected void extractFrame(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0xb309141c);
        face(g, series, left, top, panelWidth, panelHeight);
    }
    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.blit(art(series), left + 14, top + 12, left + 62, top + 60, 0, 1, 0, 1);
        g.text(font, series.title, left + 70, top + 14, 0xffffffff, true);
        g.text(font, "Numeri vincenti", spot(0)[0], top + 24, 0xffffe9a8, false);
        g.text(font, "I tuoi numeri", spot(view.winning().size())[0], top + 74, 0xffffe9a8, false);
        for (int i = 0; i < foil.length; i++) {
            var p = spot(i);
            boolean mine = i >= view.winning().size();
            int k = i - view.winning().size(), number = mine ? view.cells().get(k * 2) : view.winning().get(i);
            boolean hit = mine && finished && view.winning().contains(number);
            g.fill(p[0], p[1], p[0] + W, p[1] + H, hit ? 0xffffe27a : 0xfff8f2e2);
            String n = String.valueOf(number);
            g.text(font, n, p[0] + (W - font.width(n)) / 2, p[1] + (mine ? 5 : 10), 0xff2c2620, false);
            if (mine) { String e = view.cells().get(k * 2 + 1) + " €"; g.text(font, e, p[0] + (W - font.width(e)) / 2, p[1] + 16, hit ? 0xffa02818 : 0xff8a7d68, false); }
            var f = foil[i];
            int cols = W / PX;
            for (int y = 0; y < H / PX; y++) for (int x = 0; x < cols; x++) {
                if (!f[y * cols + x]) continue;
                int from = x; while (x + 1 < cols && f[y * cols + x + 1]) x++;
                g.fill(p[0] + from * PX, p[1] + y * PX, p[0] + (x + 1) * PX, p[1] + (y + 1) * PX, (y & 1) == 0 ? 0xffb9bfc6 : 0xffaeb4bc);
            }
            if (gone[i] == 0 && !finished) { String q = "€"; g.text(font, q, p[0] + (W - font.width(q)) / 2, p[1] + 10, 0xff858c95, false); }
            border(g, p[0] - 1, p[1] - 1, W + 2, H + 2, hit ? 0xffffc21a : 0x66000000);
        }
        for (var c : crumbs) g.fill((int) c[0], (int) c[1], (int) c[0] + 2, (int) c[1] + 2, 0xffa3a9b1);
        if (finished) {
            String s = view.won() > 0 ? "Hai vinto " + view.won() + " €!" : "Niente, sarà pe' n'ata vota.";
            int w = font.width(s) + 16, x = left + 70;
            g.fill(x - 4, top + 26, Math.min(x + w - 8, spot(0)[0] - 4), top + 40, 0xaa000000);
            g.text(font, fit(font, s, spot(0)[0] - x - 6), x, top + 29, view.won() > 0 ? 0xffffe27a : 0xffffffff, false);
        }
    }
    void rub(double mx, double my) {
        int cols = W / PX, rows = H / PX; boolean any = false;
        double steps = Math.max(1, Math.hypot(mx - lastX, my - lastY) / 2);
        for (int s = 0; s <= steps; s++) {
            double x = lastX + (mx - lastX) * s / steps, y = lastY + (my - lastY) * s / steps;
            for (int i = 0; i < foil.length; i++) {
                var p = spot(i);
                if (x < p[0] - 7 || y < p[1] - 7 || x > p[0] + W + 7 || y > p[1] + H + 7) continue;
                for (int cy = 0; cy < rows; cy++) for (int cx = 0; cx < cols; cx++) {
                    if (!foil[i][cy * cols + cx] || Math.hypot(p[0] + cx * PX + 1 - x, p[1] + cy * PX + 1 - y) > 5.5 + (cx * 7 + cy * 13) % 3) continue;
                    foil[i][cy * cols + cx] = false; gone[i]++; any = true;
                    if ((cx * 5 + cy * 3) % 11 == 0 && crumbs.size() < 90) crumbs.add(new double[] {p[0] + cx * PX, p[1] + cy * PX, (Math.random() - .5) * 2, -.6 - Math.random()});
                }
            }
        }
        lastX = mx; lastY = my;
        if (any && rubbed++ % 4 == 0) DailyLifeClient.sound(SoundEvents.BRUSH_GENERIC, 1.4f + (float) Math.random() * .2f, .5f);
        if (!finished) { boolean all = true; for (int n : gone) all &= n > cols * rows * .55; if (all) { for (var f : foil) Arrays.fill(f, false); finish(); } }
    }
    private void finish() {
        if (finished) return;
        finished = true;
        ClientPlayNetworking.send(new ScratchCard.Done());
        rebuildWidgets();
    }
    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (super.mouseClicked(e, twice)) return true;
        lastX = e.x(); lastY = e.y();
        rub(e.x(), e.y());
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { rub(e.x(), e.y()); return true; }
    @Override public void tick() {
        since++;
        crumbs.removeIf(c -> { c[0] += c[2]; c[1] += c[3]; c[3] += .5; return c[1] > height; });
    }
}
