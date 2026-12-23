package dev.napuli.client;

import dev.napuli.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.network.chat.Component;

/** Volleyball and tennis on this side: the two mouse buttons, the score, whose ball it is and when to play it. */
public final class NetClient {
    private static final int SPORT = 0, MOMENT = 1, MINE = 2, THEIRS = 3, SERVING = 4, GAMES = 5, HIS_GAMES = 6, KIND = 7, COUNT = 8, LEFT = 9;
    private static final int SERVE = 1, TOSS = 2, YOURS = 4, IDEAL = 11, BAR = 19;
    private static NetView now;
    private static int remaining, toss = -1, let = -1, letFor, saidFor;
    private static String said = "";
    private static float left;
    private static boolean jump;
    private static CameraType before;

    public static boolean playing() { return remaining > 0 && now != null; }
    /** the key to jump throws who plays volleyball to the ground */
    public static boolean dives() { return playing() && now.v()[SPORT] == 0; }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(NetView.TYPE, (packet, ctx) -> {
            now = packet; remaining = 12; left = packet.v()[LEFT];
            if (!packet.said().isEmpty()) { said = packet.said(); saidFor = 5; }
        });
        ClientTickEvents.START_CLIENT_TICK.register(mc -> {
            if (!playing() || mc.gui.screen() != null || mc.player == null) return;
            var o = mc.options; int dir = o.keyUp.isDown() ? 1 : o.keyDown.isDown() ? 2 : 0;
            while (o.keyAttack.consumeClick()) {
                if (toss >= 0) { let = toss; letFor = 22; toss = -1; } else if (now.v()[MOMENT] == SERVE) toss = 0;
                act(0, dir);
            }
            while (o.keyUse.consumeClick()) act(1, dir);
            boolean j = o.keyJump.isDown(); if (j && !jump && dives()) act(2, dir); jump = j;
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null) remaining = 0; else if (remaining > 0) remaining--;
            if (saidFor > 0) saidFor--; if (letFor > 0) letFor--; left--;
            if (toss >= 0 && ++toss > BAR + 2) toss = -1;
            if (playing() && before == null) { before = mc.options.getCameraType(); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
            else if (!playing() && before != null) { if (mc.level != null) mc.options.setCameraType(before); before = null; toss = -1; }
        });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, level, hand, pos, face) -> level.isClientSide() && playing() ? net.minecraft.world.InteractionResult.FAIL : net.minecraft.world.InteractionResult.PASS);
        HudElementRegistry.addLast(Napuli.id("net_game"), NetClient::draw);
    }
    private static void act(int what, int dir) { ClientPlayNetworking.send(new NetView.Act(what, dir)); }
    private static String t(String key, Object... with) { return Component.translatable("napuli.net." + key, with).getString(); }
    private static void centre(GuiGraphicsExtractor g, Font f, String s, int y, int colour) { g.text(f, s, (g.guiWidth() - f.width(s)) / 2, y, colour, true); }
    private static String call(int a, int b) { return a >= 3 && b >= 3 ? a == b ? "40" : a > b ? "V" : "-" : String.valueOf(new int[] {0, 15, 30, 40}[Math.min(a, 3)]); }

    private static void draw(GuiGraphicsExtractor g) {
        if (!playing()) return;
        var mc = Minecraft.getInstance(); var f = mc.font; var o = mc.options; int[] v = now.v(); boolean tennis = v[SPORT] == 1; int c = g.guiWidth() / 2, y = g.guiHeight() - 74;
        String me = tennis ? mc.player.getGameProfile().name() : t("us"), him = tennis ? now.rival() : t("them");
        String a = tennis ? call(v[MINE], v[THEIRS]) : "" + v[MINE], b = tennis ? call(v[THEIRS], v[MINE]) : "" + v[THEIRS];
        me = f.plainSubstrByWidth(me, 80); him = f.plainSubstrByWidth(him, 80);
        int w = 118; g.fill(c - w, y - 3, c + w, y + 11, 0xd015222e); g.fill(c - w, y - 3, c + w, y - 2, tennis ? 0xffd8e04a : 0xfff0a040);
        g.text(f, me, c - 34 - f.width(me), y, 0xffffffff, true); g.text(f, him, c + 34, y, 0xffffffff, true);
        g.text(f, a, c - 6 - f.width(a), y, 0xffffe9b0, true); g.text(f, "-", c - 2, y, 0xffb8c4cc, true); g.text(f, b, c + 7, y, 0xffffe9b0, true);
        int ballX = v[SERVING] == 1 ? c - w + 5 : c + w - 9; g.fill(ballX, y + 2, ballX + 4, y + 6, tennis ? 0xffd8e04a : 0xfff0f0e8);
        if (tennis) centre(g, f, t("games", v[GAMES], v[HIS_GAMES]), y - 13, 0xffc9d6dc);
        int up = tennis ? y - 26 : y - 15;
        boolean yours = v[MOMENT] == YOURS;
        if (yours && left < 40) { // the ring closes on the moment to press
            int c0 = c, up0 = up; c += 92; up = y - 40; int W = 90; float k = Math.clamp(left / 40f, 0, 1); boolean press = left >= 2 && left <= 9;
            g.fill(c - W / 2 - 1, up - 1, c + W / 2 + 1, up + 5, 0xee0e161d); g.fill(c - W / 2, up, c - W / 2 + Math.round(W * 9 / 40f), up + 4, 0xff2f7a45);
            int m = c - W / 2 + Math.round(W * k); g.fill(m - 1, up - 2, m + 1, up + 6, 0xffffffff);
            var pose = g.pose(); String word = press ? t("now") : t("yours"); pose.pushMatrix(); pose.translate(c - f.width(word), up - 22); pose.scale(2, 2); g.text(f, word, 0, 0, press ? 0xff7dff9a : 0xffffe04a, true); pose.popMatrix();
            c = c0; up = up0;
        }
        if (saidFor > 0 && !(yours && said.startsWith("TUA"))) centre(g, f, said, up - 4, 0xffffffff);
        int at = toss >= 0 ? toss : letFor > 0 ? let : -1;
        if (at >= 0) {
            int W = 100, X = c + 92 - W / 2, Y = y - 40; g.fill(X - 1, Y - 1, X + W + 1, Y + 7, 0xee15222e);
            g.fill(X + W * (IDEAL - 4) / BAR, Y, X + W * (IDEAL + 4) / BAR, Y + 6, 0xff8a7430); g.fill(X + W * (IDEAL - 1) / BAR, Y, X + W * (IDEAL + 1) / BAR, Y + 6, 0xff46b266);
            int m = X + W * Math.min(at, BAR) / BAR; g.fill(m - 1, Y - 2, m + 1, Y + 8, 0xffffffff);
        }
        // keys
        var one = o.keyAttack.getTranslatedKeyMessage(); var two = o.keyUse.getTranslatedKeyMessage(); var space = o.keyJump.getTranslatedKeyMessage();
        var lines = v[MOMENT] == SERVE || v[MOMENT] == TOSS ? new String[] {t("toss", one), t("strike", one), t("aim")}
                : tennis ? new String[] {t("drive", one), t("lob", two), t("depth", o.keyUp.getTranslatedKeyMessage(), o.keyDown.getTranslatedKeyMessage()), t("aim")} : new String[] {t("pass", one), t("spike", two), t("dive", space), t("aim")};
        String title = tennis ? "Tennis" : t("volley"); int wide = f.width(title), x = 6, top = 8; for (var s : lines) wide = Math.max(wide, f.width(s));
        g.fill(x - 4, top - 4, x + wide + 5, top + 13 + 11 * lines.length, 0xee15222e); g.fill(x - 4, top - 4, x + wide + 5, top - 2, tennis ? 0xffd8e04a : 0xfff0a040);
        g.text(f, title, x, top, 0xfff4d7b8, true); for (int i = 0; i < lines.length; i++) g.text(f, lines[i], x, top + 13 + 11 * i, 0xffe5ffc9, true);
    }
    private NetClient() {}
}
