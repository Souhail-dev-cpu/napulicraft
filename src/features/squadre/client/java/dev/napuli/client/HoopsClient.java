package dev.napuli.client;

import dev.napuli.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.network.chat.Component;

/** Five against five on screen: score and clocks at the top, keys on the left, the bar of the shot under the player. The keys are the ones of football. */
public final class HoopsClient {
    private static final int MOMENT = 0, US = 1, THEM = 2, CLOCK = 3, ACTION = 4, POINTS = 5, ASSISTS = 6, REBOUNDS = 7, DRILL = 8, REPS = 9, TOP = 9, BAR = 15;
    private static HoopsView now; private static int remaining, charge = -1, let = -1, letFor, saidFor; private static String said = ""; private static final boolean[] was = new boolean[4]; private static CameraType before;

    public static boolean playing() { return remaining > 0 && now != null; }
    /** what the photo tour has to know */
    public static int moment() { return playing() ? now.v()[MOMENT] : -1; }
    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HoopsView.TYPE, (packet, ctx) -> { now = packet; remaining = 12; if (!packet.said().isEmpty()) { said = packet.said(); saidFor = 5; } });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null) remaining = 0; else if (remaining > 0) remaining--; if (saidFor > 0) saidFor--; if (letFor > 0) letFor--;
            if (playing() && before == null) { before = mc.options.getCameraType(); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
            else if (!playing() && before != null) { if (mc.level != null) mc.options.setCameraType(before); before = null; charge = -1; }
            boolean free = playing() && mc.gui.screen() == null; KeyMapping[] keys = {FootballControlsClient.SHOOT, FootballControlsClient.INTERCEPT, FootballControlsClient.CROSS, FootballControlsClient.PASS};
            boolean[] is = new boolean[4]; for (int i = 0; i < 4; i++) is[i] = free && keys[i].isDown();
            if (is[0] && !was[0]) { act(0); charge = now.v()[MOMENT] == 0 ? 0 : -1; }
            else if (charge >= 0) { charge++; if (!is[0] || charge > BAR) { act(1); let = charge; letFor = 24; charge = -1; } }
            if (is[1] && !was[1]) act(2); if (is[2] && !was[2]) act(3); if (is[3] && !was[3]) act(4);
            System.arraycopy(is, 0, was, 0, 4);
        });
        HudElementRegistry.addLast(Napuli.id("hoops"), HoopsClient::draw);
    }
    private static void act(int what) { ClientPlayNetworking.send(new BasketControls.Act(what)); }
    private static String key(KeyMapping k) { return k.getTranslatedKeyMessage().getString(); }
    private static String t(String key, Object... with) { return Component.translatable("napuli.hoops." + key, with).getString(); }
    private static void draw(GuiGraphicsExtractor g) {
        if (!playing()) return; var f = Minecraft.getInstance().font; int[] v = now.v(); int c = g.guiWidth() / 2; boolean drill = v[DRILL] == 1;
        // score: name points | clock | points name
        int w = Math.min(130, g.guiWidth() / 2 - 100), y = 7; if (w < 70) { w = 70; y = 7; }
        g.fill(c - w, y - 3, c + w, y + 22, 0xe015222e); g.fill(c - w, y - 3, c + w, y - 2, 0xffe07a32);
        String time = v[CLOCK] / 60 + ":" + (v[CLOCK] % 60 < 10 ? "0" : "") + v[CLOCK] % 60; g.text(f, time, c - f.width(time) / 2, y + 1, v[CLOCK] <= 10 ? 0xffff8a70 : 0xffffffff, true);
        if (drill) {
            String a = f.plainSubstrByWidth(now.them(), w * 2 - 16), b = v[US] + " / " + v[REPS]; g.text(f, b, c + w - 6 - f.width(b), y + 1, 0xffffe9b0, true); g.text(f, a, c - f.width(a) / 2, y + 12, 0xffc9d6dc, false);
        } else {
            String a = f.plainSubstrByWidth(now.us(), w - 22), b = f.plainSubstrByWidth(now.them(), w - 22); g.text(f, a, c - 20 - f.width(a), y + 12, 0xffffffff, false); g.text(f, b, c + 20, y + 12, 0xffffffff, false);
            String p = "" + v[US], q = "" + v[THEM]; g.text(f, p, c - 22 - f.width(p), y + 1, 0xffffe9b0, true); g.text(f, q, c + 22, y + 1, 0xffffe9b0, true); String s = "" + v[ACTION]; g.text(f, s, c - f.width(s) / 2, y + 12, v[ACTION] <= 5 ? 0xffff8a70 : 0xffe0a860, false);
        }
        String[] lines = switch (v[MOMENT]) {
            case 0, 3 -> new String[] {t("shoot", key(FootballControlsClient.SHOOT)), t("pass", key(FootballControlsClient.PASS)), t("feint", key(FootballControlsClient.CROSS))};
            case 1 -> new String[] {t("block", key(FootballControlsClient.SHOOT)), t("steal", key(FootballControlsClient.INTERCEPT))};
            case 2 -> new String[] {t("rebound", key(FootballControlsClient.SHOOT))};
            case 5 -> new String[] {t("ask", key(FootballControlsClient.PASS))};
            default -> new String[0];
        };
        String title = t("moment." + v[MOMENT]), mine = t("mine", v[POINTS], v[ASSISTS], v[REBOUNDS]); int wide = f.width(title), x = 6, top = y + 32; if (!drill) wide = Math.max(wide, f.width(mine)); for (var s : lines) wide = Math.max(wide, f.width(s));
        int high = 13 + 11 * lines.length + (drill ? 0 : 11); g.fill(x - 4, top - 4, x + wide + 5, top + high, 0xee15222e); g.fill(x - 4, top - 4, x + wide + 5, top - 2, 0xffe07a32); g.text(f, title, x, top, 0xfff4d7b8, true);
        for (int i = 0; i < lines.length; i++) g.text(f, lines[i], x, top + 13 + 11 * i, 0xffe5ffc9, true); if (!drill) g.text(f, mine, x, top + 13 + 11 * lines.length, 0xffb7cdd3, false);
        if (saidFor > 0) g.text(f, said, c - f.width(said) / 2, g.guiHeight() - 62, 0xffffffff, true);
        int at = charge >= 0 ? charge : letFor > 0 ? let : -1; if (at < 0) return;
        int W = 90, X = c - W / 2, Y = g.guiHeight() - 46; g.fill(X - 1, Y - 1, X + W + 1, Y + 7, 0xee15222e); g.fill(X + W * (TOP - 2) / BAR, Y, X + W * (TOP + 2) / BAR, Y + 6, 0xff8a7430); g.fill(X + W * (TOP - 1) / BAR, Y, X + W * (TOP + 1) / BAR, Y + 6, 0xff46b266);
        int m = X + W * Math.min(at, BAR) / BAR; g.fill(m - 1, Y - 2, m + 1, Y + 8, 0xffffffff);
    }
    private HoopsClient() {}
}
