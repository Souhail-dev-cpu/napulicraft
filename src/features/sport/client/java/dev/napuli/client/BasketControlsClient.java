package dev.napuli.client;

import dev.napuli.BasketControls;
import dev.napuli.Napuli;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.*;
import net.minecraft.network.chat.Component;

/** The basketball court on screen: score, keys, and the bar that tells when to let the shot go. Same keys as football. */
final class BasketControlsClient {
    private static BasketControls now;
    private static int remaining, charge = -1, let = -1, letFor;
    private static boolean shot, steal, feint;
    private static CameraType before;
    /** the best moment to let go, and how long the bar is */
    private static final int TOP = 9, BAR = 15;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(BasketControls.TYPE, (packet, ctx) -> { now = packet; remaining = 12; });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null) remaining = 0; else if (remaining > 0) remaining--;
            if (visible() && before == null) { before = mc.options.getCameraType(); if (before.isFirstPerson()) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
            else if (!visible() && before != null) { if (mc.level != null) mc.options.setCameraType(before); before = null; }
            boolean free = visible() && mc.gui.screen() == null;
            boolean a = free && FootballControlsClient.SHOOT.isDown(), b = free && FootballControlsClient.INTERCEPT.isDown(), c = free && FootballControlsClient.CROSS.isDown();
            if (a && !shot) { act(0); charge = now.situation() == BasketControls.BALL && !now.clear() ? 0 : -1; }
            else if (charge >= 0) {
                charge++;
                if (!a || charge > BAR) { act(1); let = charge; letFor = 24; charge = -1; }
            }
            if (letFor > 0) letFor--;
            if (b && !steal) act(2);
            if (c && !feint) act(3);
            shot = a; steal = b; feint = c;
        });
        HudElementRegistry.addLast(Napuli.id("basket_controls"), g -> {
            if (!visible()) return;
            var font = Minecraft.getInstance().font;
            var score = Component.translatable("napuli.basket.score", now.mine(), now.theirs(), now.rival());
            var state = Component.translatable("napuli.basket." + switch (now.situation()) {
                case BasketControls.BALL -> now.clear() ? "clear" : "ball"; case BasketControls.SHOOTING -> "shooting"; case BasketControls.DEFEND -> "defend"; case BasketControls.OVER -> "over"; default -> "loose"; });
            var keys = switch (now.situation()) {
                case BasketControls.BALL, BasketControls.SHOOTING -> new Component[] {label("shoot", FootballControlsClient.SHOOT), label("feint", FootballControlsClient.CROSS)};
                case BasketControls.DEFEND, BasketControls.LOOSE -> new Component[] {label("block", FootballControlsClient.SHOOT), label("steal", FootballControlsClient.INTERCEPT)};
                default -> new Component[0];
            };
            int w = Math.max(font.width(score), font.width(state)), x = 6, y = 56;
            for (var k : keys) w = Math.max(w, font.width(k));
            g.fill(x - 4, y - 4, x + w + 5, y + 24 + 11 * keys.length, 0xee15222e);
            g.fill(x - 4, y - 4, x + w + 5, y - 2, 0xffe07a32);
            g.text(font, score, x, y, 0xfff4d7b8, true);
            g.text(font, state, x, y + 12, 0xffaaddb6, false);
            for (int i = 0; i < keys.length; i++) g.text(font, keys[i], x, y + 25 + 11 * i, 0xffe5ffc9, true);
            // the shot: green is the top of the jump
            int at = charge >= 0 ? charge : letFor > 0 ? let : -1;
            if (at < 0) return;
            int W = 90, X = g.guiWidth() / 2 - W / 2, Y = g.guiHeight() / 2 + 34;
            g.fill(X - 1, Y - 1, X + W + 1, Y + 7, 0xee15222e);
            g.fill(X + W * (TOP - 2) / BAR, Y, X + W * (TOP + 2) / BAR, Y + 6, 0xff8a7430);
            g.fill(X + W * (TOP - 1) / BAR, Y, X + W * (TOP + 1) / BAR, Y + 6, 0xff46b266);
            int m = X + W * Math.min(at, BAR) / BAR;
            g.fill(m - 1, Y - 2, m + 1, Y + 8, 0xffffffff);
            if (charge < 0) { var said = Component.translatable("napuli.basket." + (Math.abs(let - TOP) <= 1 ? "perfect" : let < TOP ? "early" : "late")); g.text(font, said, g.guiWidth() / 2 - font.width(said) / 2, Y + 11, Math.abs(let - TOP) <= 1 ? 0xff8df0a8 : 0xffffc27a, true); }
        });
    }
    static boolean visible() { return remaining > 0 && now != null; }
    private static void act(int what) { ClientPlayNetworking.send(new BasketControls.Act(what)); }
    private static Component label(String what, KeyMapping key) { return Component.translatable("napuli.basket.hud." + what, key.getTranslatedKeyMessage()); }
    private BasketControlsClient() {}
}
