package dev.napuli.client;

import dev.napuli.CompanionBoard;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;

/** Before a try-out: the court or the pitch from above, with the places on it. A click on one and the trial match begins. */
final class RoleScreen extends NapoliScreen {
    /** across and along, from 0 to 1; the goal, the ring or the net is at the top */
    private static final double[][] BASKET = {{.5, .8}, {.8, .55}, {.2, .55}, {.36, .36}, {.63, .2}}, VOLLEY = {{.18, .3}, {.5, .24}, {.82, .3}, {.2, .68}, {.5, .84}, {.8, .66}},
            FOOTBALL = {{.5, .92}, {.64, .76}, {.27, .44}, {.73, .44}, {.5, .14}, {.12, .7}, {.36, .76}, {.88, .7}, {.5, .59}, {.17, .22}, {.83, .22}};
    /** when the name does not fit */
    private static final String[] VOLLEY_SHORT = {"Schiacc.", "Centrale", "Opposto", "2° schiacc.", "Libero", "Palleggio"}, FOOTBALL_SHORT = {"POR", "DC", "CC", "CC", "ATT", "TS", "DC", "TD", "CDC", "AS", "AD"};
    private int shown = -1;
    private final CompanionBoard board; private final String sport; private final double[][] at; private int x, y, w, h;
    RoleScreen(CompanionBoard board) { super(board.title()); this.board = board; sport = board.page().substring(board.page().lastIndexOf('/') + 1); at = sport.equals("basket") ? BASKET : sport.equals("calcio") ? FOOTBALL : VOLLEY; }
    @Override protected Component subtitle() { return Component.translatable("napuli.squadre.role"); }
    @Override protected void init() {
        layout(430, 300); y = top + 40; h = bottom - 40 - y; w = Math.min(panelWidth - 24, Math.round(h * (sport.equals("calcio") ? 1.35f : 1.5f))); x = left + (panelWidth - w) / 2;
        var e = board.entries(); int n = Math.min(at.length, e.size() - 1), wide = Math.min(110, w / (sport.equals("calcio") ? 4 : 3) - 4), high = h < 170 ? 16 : 22;
        for (int i = 0; i < n; i++) {
            var entry = e.get(i); final int at0 = i; int px = Math.clamp(x + (int) (w * at[i][0]) - wide / 2, x + 2, x + w - wide - 2), py = Math.clamp(y + (int) (h * at[i][1]) - high / 2, y + 1, y + h - high - 1);
            var b = new Button(px, py, wide, high, entry.title(), k -> command(entry.command()), s -> s.get()) {
                @Override protected void extractContents(GuiGraphicsExtractor g) {
                    boolean on = active && (isHovered() || isFocused()); int x = getX(), y = getY(); g.fill(x + 1, y + 2, x + getWidth() + 1, y + getHeight() + 2, 0x66101a22); g.fill(x, y, x + getWidth(), y + getHeight(), on ? HOVER : active ? PANEL : 0xb0122630); if (on) border(g, x, y, getWidth(), getHeight(), GOLD);
                    if (isHovered() || isFocused()) shown = at0; String s = getMessage().getString(); if (font.width(s) > getWidth() - 6 && !sport.equals("basket")) s = (sport.equals("calcio") ? FOOTBALL_SHORT : VOLLEY_SHORT)[at0]; s = fit(font, s, getWidth() - 6); g.text(font, s, x + (getWidth() - font.width(s)) / 2, y + (getHeight() - 8) / 2, on ? GOLD : active ? TEXT : 0xff8199a3, false);
                }
            };
            b.active = !entry.command().isEmpty(); addRenderableWidget(b);
        }
        button(left + panelWidth - 92, bottom - 27, 80, Component.translatable("napuli.ui.screen.back"), () -> command(e.getLast().command()));
    }
    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        boolean basket = sport.equals("basket"), foot = sport.equals("calcio"); int line = foot ? 0xff8fc49a : 0xffe9d9bd;
        if (foot) for (int i = 0; i < 8; i++) g.fill(x, y + h * i / 8, x + w, y + h * (i + 1) / 8, i % 2 == 0 ? 0xff2f6b3f : 0xff34754a); else { g.fill(x, y, x + w, y + h, 0xffb98a55); for (int i = 0; i < w; i += 9) g.fill(x + i, y, x + i + 1, y + h, 0xffae7f4b); }
        if (shown >= 0 && shown < board.entries().size()) { var e = board.entries().get(shown); g.text(font, fit(font, e.title().getString(), panelWidth - 116), left + 12, bottom - 29, GOLD, false); g.text(font, fit(font, e.detail().getString(), panelWidth - 116), left + 12, bottom - 17, MUTED, false); }
        border(g, x, y, w, h, line); int c = x + w / 2;
        if (basket) {
            int kw = w * 33 / 100, kh = h * 42 / 100; g.fill(c - kw / 2, y, c + kw / 2, y + kh, 0xffa2553a); border(g, c - kw / 2, y, kw, kh, line);
            for (int a = 0; a <= 180; a += 2) { double r = Math.toRadians(a); int px = c + (int) (Math.cos(r) * w * .45), py = y + h * 11 / 100 + (int) (Math.sin(r) * h * .62); g.fill(px, py, px + 2, py + 2, line); }
            g.fill(c - 14, y + 7, c + 14, y + 9, 0xffffffff); border(g, c - 5, y + 9, 10, 8, 0xffe0622a);
        } else if (foot) { border(g, c - w / 5, y, w * 2 / 5, h / 7, line); border(g, c - w / 5, y + h - h / 7, w * 2 / 5, h / 7, line); g.fill(x, y + h / 2, x + w, y + h / 2 + 1, line); border(g, c - h / 10, y + h * 2 / 5, h / 5, h / 5, line); }
        else { g.fill(x, y, x + w, y + 3, 0xfff5f1e7); for (int i = 0; i < w; i += 6) g.fill(x + i, y + 3, x + i + 1, y + 8, 0xfff5f1e7); g.fill(x, y + h / 3 + 10, x + w, y + h / 3 + 12, line); }
    }
    private void command(String what) { if (what.isEmpty()) return; onClose(); if (minecraft.getConnection() != null) minecraft.getConnection().sendCommand(what); }
}
