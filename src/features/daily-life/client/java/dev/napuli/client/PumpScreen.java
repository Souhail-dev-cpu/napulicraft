package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The machine at the pump: how much, and who does it. The filling itself happens outside, with the gun in the hand. */
public final class PumpScreen extends NapoliScreen {
    private static final int[] SEGMENTS = {0b1110111, 0b0100100, 0b1011101, 0b1101101, 0b0101110, 0b1101011, 0b1111011, 0b0100101, 0b1111111, 0b1101111};
    private final PetrolStations.View view;
    /** euro under the mouse, -1 = none: the display shows what they buy */
    private int shown = -1;
    private final List<net.minecraft.client.gui.components.AbstractWidget> amounts = new ArrayList<>();
    /** somebody else does it, for a little more */
    private boolean served;

    PumpScreen(PetrolStations.View v) { super(Component.literal(v.brand())); view = v; served = v.served(); }
    boolean served() { return served; }
    void choose(int euro) { ClientPlayNetworking.send(new PetrolStations.Serve(view.at(), view.vehicle(), euro, !served)); onClose(); }
    private int milli() { return view.milli() + (served ? PetrolStations.SERVED_EXTRA : 0); }
    private boolean vehicle() { return view.vehicle() >= 0; }
    private double room() { return Math.max(0, (1 - view.fuel()) * view.tank()); }
    /** what fits in the tank and in the wallet */
    private double most() { return Math.min(room(), view.cash() * 1000. / milli()); }
    private double litres() { return shown < 0 ? 0 : shown == 0 ? most() : Math.min(most(), shown * 1000. / milli()); }
    @Override protected Component subtitle() { return Component.literal(vehicle() ? view.name() + " · in tasca " + view.cash() + " €" : "Nessun tuo mezzo accanto alla pompa · in tasca " + view.cash() + " €"); }

    @Override protected void init() {
        layout(300, 206);
        int x = left + 14, w = panelWidth - 28, y = bottom - 58;
        int q = w / 5;
        amounts.clear();
        int[] euro = {5, 10, 15, 20, 0};
        for (int i = 0; i < 5; i++) {
            int e = euro[i];
            var b = button(x + i * q, y, q - 3, Component.literal(e == 0 ? "Pieno" : e + " €"), () -> choose(e));
            b.active = vehicle() && most() > .05 && view.cash() >= Math.max(1, e);
            amounts.add(b);
        }
        q = w / 3;
        int can = PetrolStations.cost(5, view.milli()) + 3;
        int h = view.attendant().isEmpty() ? w / 2 : q;
        button(x, bottom - 27, h - 4, Component.literal("Tanica " + can + " €"), () -> ClientPlayNetworking.send(new PetrolStations.Fill(view.at(), -1, 5))).active = view.cash() >= can;
        if (!view.attendant().isEmpty()) button(x + q, bottom - 27, q - 4, Component.literal(served ? "Fai da te" : "Servito"), () -> { served = !served; rebuildWidgets(); }).active = vehicle();
        button(x + w - h, bottom - 27, h - 4, Component.literal("Chiudi"), this::onClose);
    }
    private int[] trigger() { return new int[] {left + 14, bottom - 84, panelWidth - 28, 21}; }
    private void digits(GuiGraphicsExtractor g, String s, int right, int y, int size, int on) {
        int w = 7 * size, x = right;
        for (int i = s.length() - 1; i >= 0; i--) {
            char c = s.charAt(i);
            if (c == ',') { x -= 2 * size; g.fill(x, y + 11 * size, x + size, y + 12 * size, on); continue; }
            x -= w;
            int m = SEGMENTS[c - '0'], a = x + size, b = x + 5 * size;
            int[][] seg = {{a, y, b, y + size}, {x, y + size, x + size, y + 5 * size + size / 2}, {b, y + size, b + size, y + 5 * size + size / 2}, {a, y + 5 * size + size / 2, b, y + 6 * size + size / 2}, {x, y + 6 * size + size / 2, x + size, y + 11 * size}, {b, y + 6 * size + size / 2, b + size, y + 11 * size}, {a, y + 11 * size, b, y + 12 * size}};
            // order: top, upper left, upper right, middle, lower left, lower right, bottom
            int[] bit = {0, 1, 2, 3, 4, 5, 6};
            for (int k = 0; k < 7; k++) g.fill(seg[k][0], seg[k][1], seg[k][2], seg[k][3], (m >> bit[k] & 1) != 0 ? on : 0xff9fae93);
        }
    }
    @Override protected void extractPanel(GuiGraphicsExtractor g, int mx, int my, float delta) {
        shown = -1;
        int[] euro = {5, 10, 15, 20, 0};
        for (int i = 0; i < amounts.size(); i++) if (amounts.get(i).active && amounts.get(i).isMouseOver(mx, my)) shown = euro[i];
        double litres = litres();
        int x = left + 14, y = top + 40, w = panelWidth - 28;
        g.fill(x, y, x + w, y + 78, 0xff20262a);
        g.fill(x + 3, y + 3, x + w - 3, y + 75, 0xffaebca2);
        int right = x + w - 60, ink = 0xff1c241c;
        digits(g, String.format(Locale.ITALY, "%.2f", litres * milli() / 1000), right, y + 8, 2, ink);
        g.text(font, "EURO", right + 12, y + 24, ink, false);
        digits(g, String.format(Locale.ITALY, "%.2f", litres), right, y + 41, 2, ink);
        g.text(font, "LITRI", right + 12, y + 57, ink, false);
        g.text(font, PetrolStations.euro(milli()), x + 9, y + 9, ink, false);
        g.text(font, served ? "servito" : "self", x + 9, y + 20, ink, false);
        if (vehicle()) {
            double now = Math.min(1, view.fuel() + litres / view.tank());
            g.text(font, "Serbatoio", x + 9, y + 42, ink, false);
            g.fill(x + 9, y + 53, x + 75, y + 61, ink);
            g.fill(x + 10, y + 54, x + 10 + (int) (64 * now), y + 60, now < .16 ? 0xffc2452c : 0xff4c8a4a);
            g.text(font, Math.round(now * 100) + "%", x + 9, y + 64, ink, false);
        }
        var t = trigger();
        boolean on = vehicle() && most() > .05;
        g.fill(t[0], t[1], t[0] + t[2], t[1] + t[3], on ? 0xff28633f : SURFACE);
        String s = !vehicle() ? "Fermati qui accanto col tuo mezzo" : room() < .05 ? "Il serbatoio è già pieno" : served ? "Quanto? Ci pensa " + view.attendant() : "Quanto? Poi tocca a te: tappo e pistola";
        g.text(font, s, t[0] + (t[2] - font.width(s)) / 2, t[1] + 7, on ? 0xffffffff : MUTED, false);
    }
}
