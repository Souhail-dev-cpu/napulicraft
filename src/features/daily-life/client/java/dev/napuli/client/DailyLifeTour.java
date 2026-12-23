package dev.napuli.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.napuli.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.*;
import net.minecraft.client.input.*;
import net.minecraft.server.level.ServerPlayer;

/** Photo tour of the things of every day, played with the mouse and the keyboard like a person would. */
public final class DailyLifeTour {
    private static int phase = Integer.getInteger("napuli.realtest.phase", 0), at;
    private static int seen;
    private static void photo(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, "reale-giorno_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {}); }
    private static MouseButtonEvent left(double x, double y) { return new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0)); }
    private static void press(net.minecraft.client.gui.screens.Screen s, String label) {
        for (var c : s.children()) if (c instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().startsWith(label)) {
            if (!b.active) throw new AssertionError("Button off: " + label);
            s.mouseClicked(left(b.getX() + b.getWidth() / 2., b.getY() + b.getHeight() / 2.), false); s.mouseReleased(left(b.getX() + 2, b.getY() + 2)); return;
        }
        throw new AssertionError("No button " + label + " in " + s);
    }
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); Napuli.LOGGER.info("[REALTEST] ok: {}", what); }
    private static <T> T screen(Minecraft mc, Class<T> type) { var s = mc.gui.screen(); if (!type.isInstance(s)) throw new AssertionError("Expected " + type.getSimpleName() + ", got " + s); return type.cast(s); }

    /** true when it is over */
    public static boolean step(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server) {
        int u = t - at;
        switch (phase) {
            case 0 -> { // the station
                if (u == 0) server.accept(p -> DailyLifeStage.station(p, 0));
                if (u == 160) photo(mc, "distributore");
                if (u == 162) server.accept(p -> DailyLifeStage.station(p, 1));
                if (u == 200) photo(mc, "distributore_vicino");
                if (u == 202) server.accept(p -> DailyLifeStage.station(p, 2));
                if (u == 240) { photo(mc, "pompa"); Napuli.LOGGER.info("[REALTEST] aiming at {} {} screen {}", mc.hitResult.getType(), mc.hitResult.getLocation(), mc.gui.screen()); mc.options.keyUse.setDown(true); KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT)); }
                if (u == 243) mc.options.keyUse.setDown(false);
                if (u == 260) { photo(mc, "schermo_pompa"); screen(mc, PumpScreen.class).onClose(); server.accept(DailyLifeStage::fill); }
                if (u == 330) server.accept(DailyLifeStage::filled);
                if (u == 350) server.accept(DailyLifeStage::away);
                if (u == 380) KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_K));
                if (u >= 383 && u <= 413 && u % 5 == 0) photo(mc, "telecomando" + u);
                if (u == 420) server.accept(DailyLifeStage::rang);
                if (u == 430) next(t);
            }
            case 1 -> { // the speed camera
                if (u == 0) server.accept(p -> DailyLifeStage.camera(p, 0));
                if (u == 160) photo(mc, "autovelox");
                if (u == 162) server.accept(p -> DailyLifeStage.camera(p, 1));
                if (u == 200) photo(mc, "cartello");
                if (u == 202) server.accept(p -> DailyLifeStage.camera(p, 2));
                if (u == 230) { check(mc.player.getVehicle() instanceof CityVehicle, "At the wheel"); mc.options.keyUp.setDown(true); if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); }
                if (u == 265) photo(mc, "cruscotto");
                if (u == 270) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (u > 270 && seen == 0 && mc.player.getVehicle() != null) { var v = mc.player.getVehicle(); DailyLifeStage.shown = v.position().subtract(v.getPosition(0)).horizontalDistance() * 72; }
                if (u > 270 && u < 420) server.accept(DailyLifeStage::watchFine);
                if (DailyLifeStage.flashed) { DailyLifeStage.flashed = false; seen = t; }
                if (seen > 0 && (t == seen + 1 || t == seen + 8)) photo(mc, "flash" + (t - seen));
                if (u == 420) { mc.options.keyUp.setDown(false); mc.options.setCameraType(CameraType.FIRST_PERSON); if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); server.accept(DailyLifeStage::fined); }
                if (u == 440) mc.getConnection().sendCommand("multe");
                if (u == 460) photo(mc, "multe");
                if (u == 462) { mc.gui.screen().onClose(); mc.getConnection().sendCommand("mezzi"); }
                if (u == 482) photo(mc, "mezzi");
                if (u == 484) { mc.gui.screen().onClose(); mc.getConnection().sendCommand("vicino"); }
                if (u == 504) photo(mc, "vicino");
                if (u == 506) { mc.gui.screen().onClose(); server.accept(DailyLifeStage::phone); }
                if (u == 516) { mc.options.keyUse.setDown(true); KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT)); }
                if (u == 519) mc.options.keyUse.setDown(false);
                if (u == 545 && mc.gui.screen() instanceof PhoneScreen s) { s.go("service_city"); }
                if (u == 565) { screen(mc, PhoneScreen.class); photo(mc, "telefono"); }
                if (u == 570) { mc.gui.screen().onClose(); next(t); }
            }
            case 2 -> { // the ricevitoria
                if (u == 0) server.accept(DailyLifeStage::tobacconist);
                if (u == 100) server.accept(DailyLifeStage::inside);
                if (u == 140) photo(mc, "banco");
                if (u == 142) server.accept(DailyLifeStage::counter);
                if (u == 158) server.accept(DailyLifeStage::counter);
                if (u == 160) { photo(mc, "tabaccaio"); mc.options.keyUse.setDown(true); KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT)); }
                if (u == 163) mc.options.keyUse.setDown(false);
                if (u == 180) {
                    var s = screen(mc, LottoScreen.class);
                    int x = (s.width - Math.min(396, s.width - 16)) / 2 + 14, y = (s.height - Math.min(232, s.height - 16)) / 2 + 62;
                    for (int n : new int[] {48, 77, 5}) s.mouseClicked(left(x + (n - 1) % 10 * 19 + 9, y + (n - 1) / 10 * 12 + 6), false);
                    check(s.chosen().equals(Set.of(5, 48, 77)), "Three numbers marked with the mouse: " + s.chosen());
                }
                if (u == 185) photo(mc, "lotto_gioca");
                if (u == 187) { var s = screen(mc, LottoScreen.class); press(s, "Gioca 1"); }
                if (u == 205) { var s = screen(mc, LottoScreen.class); check(s.view().tickets().size() == 1 && s.tab() == 2, "The ticket is in the pocket"); server.accept(DailyLifeStage::fix); }
                if (u == 215) server.accept(DailyLifeStage::evening);
                if (u == 300) { mc.getConnection().sendCommand("lotto"); }
                if (u == 320) { photo(mc, "lotto_schedine"); var s = screen(mc, LottoScreen.class); check(s.view().tickets().getFirst().won() > 0, "The ticket has won: " + s.view().tickets()); press(s, "Incassa"); }
                if (u == 335) press(mc.gui.screen(), "Estrazioni");
                if (u == 345) { photo(mc, "lotto_estrazioni"); press(mc.gui.screen(), "Gratta"); }
                if (u == 355) { photo(mc, "gratta_banco"); press(mc.gui.screen(), "Compra · 5"); }
                if (u == 370) { mc.gui.screen().onClose(); server.accept(DailyLifeStage::hold); }
                if (u == 385) { mc.options.keyUse.setDown(true); KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT)); }
                if (u == 388) mc.options.keyUse.setDown(false);
                if (u == 400) { var s = screen(mc, ScratchScreen.class); photo(mc, "gratta_nuovo"); }
                if (u > 402 && u < 470 && mc.gui.screen() instanceof ScratchScreen s && !s.finished()) {
                    int k = (u - 403) / 4, f = (u - 403) % 4, all = s.view().winning().size() + s.view().cells().size() / 2;
                    if (k < all) { var p = s.spot(k); if (f == 0) s.mouseClicked(left(p[0], p[1] + 3), false); else for (int q = 0; q < 6; q++) s.mouseDragged(left(p[0] + (q % 2 == 0 ? 44 : 0), p[1] + (f - 1) * 9 + q * 2), 1, 1); }
                    if (k == 7 && f == 2) photo(mc, "gratta_meta");
                }
                if (u == 472) { var s = screen(mc, ScratchScreen.class); check(s.finished(), "The foil is off"); photo(mc, "gratta_finito"); s.onClose(); }
                if (u == 480) server.accept(DailyLifeStage::scratched);
                if (u == 490) next(t);
            }
            case 3 -> { // a rod on the seafront
                if (u == 0) server.accept(DailyLifeStage::shore);
                if (u == 120) { mc.options.keyUse.setDown(true); KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT)); }
                if (u == 123) mc.options.keyUse.setDown(false);
                if (u == 170) { photo(mc, "pesca"); check(mc.player.fishing != null, "The line is in the water"); }
                if (u > 170 && u < 900 && DailyLifeStage.bites) { DailyLifeStage.bites = false; mc.options.keyUse.setDown(true); KeyMapping.click(InputConstants.Type.MOUSE.getOrCreate(InputConstants.MOUSE_BUTTON_RIGHT)); at = t - 900; }
                else if (u > 170 && u < 900) server.accept(DailyLifeStage::watchHook);
                if (u == 900 && !DailyLifeStage.landed) at = t - 901;
                if (u == 903) mc.options.keyUse.setDown(false);
                if (u == 925) photo(mc, "pescato");
                if (u == 930) server.accept(DailyLifeStage::catchOf);
                if (u == 940) { server.accept(DailyLifeStage::basket); }
                if (u == 950) mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                if (u == 965) photo(mc, "cesto");
                if (u == 970) { mc.gui.screen().onClose(); mc.getConnection().sendCommand("pesca"); }
                if (u == 990) photo(mc, "record");
                if (u == 995) next(t);
            }
            case 4 -> { if (u == 0) { mc.gui.setScreen(null); server.accept(DailyLifeStage::everyShop); } if (u == 100) next(t); }
            default -> { return true; }
        }
        return false;
    }
    private static void next(int t) { phase++; at = t + 1; }
    private DailyLifeTour() {}
}
