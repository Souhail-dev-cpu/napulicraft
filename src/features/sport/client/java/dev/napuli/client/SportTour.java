package dev.napuli.client;

import dev.napuli.*;
import dev.napuli.SportAction.Move;
import java.util.function.Consumer;
import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;

/** Photo tour of the sports: the sheets of the gestures, then the real play. */
public final class SportTour {
    static void photo(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, "reale-sport_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {}); }
    private static int at, index;
    private static final java.util.List<Move> MOVES = java.util.Arrays.stream(Move.values()).filter(m -> SportMotion.clip(m) != null).filter(m -> System.getProperty("napuli.gesti", "").isEmpty() || java.util.List.of(System.getProperty("napuli.gesti").split(",")).contains(m.name())).toList();

    /** one sheet for each gesture */
    public static boolean gestures(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server) {
        if (t == 0) server.accept(SportStage::arrive);
        if (t == 140) { mc.options.fov().set(47); server.accept(SportStage::row); }
        if (t < 200) { at = 200; return false; }
        int u = t - at, view = index % 2;
        var move = MOVES.get(index / 2);
        // side on, then from the front
        if (u == 0) server.accept(p -> SportStage.face(view == 0 ? 90 : 0));
        if (u > 6 && u <= 6 + move.ticks) { int k = u - 6; server.accept(p -> SportStage.stagger(move, false, k)); }
        if (u == 8 + move.ticks) photo(mc, "gesto_" + move.name().toLowerCase(java.util.Locale.ROOT) + "_" + (view == 0 ? "lato" : "fronte"));
        if (u == 16 + move.ticks) { at = t + 1; if (++index == MOVES.size() * 2) { server.accept(SportStage::clear); mc.options.fov().set(70); return true; } }
        return false;
    }

    private static final int SCENES = 7, LONG = 74, STEP = 3;
    public static boolean pitch(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server) {
        if (t == 0) server.accept(SportStage::pitch);
        if (t == 160) server.accept(SportStage::kickoff);
        if (t < 220) return false;
        int u = t - 220, n = u / LONG, k = u % LONG;
        if (n < SCENES) {
            if (n == 0 && k == 0) mc.options.fov().set(48);
            if (k == 0) server.accept(p -> SportStage.scene(p, n));
            if (k >= 4 && k % STEP == 0) photo(mc, "calcio_" + n + "_" + String.format("%02d", k));
            return false;
        }
        int m = n - SCENES;
        if (m == 0 && k == 0) mc.options.fov().set(70);
        if (m == 0 && k == 0) server.accept(SportStage::play);
        if (m == 0) return false;
        if (m <= 3) {
            if (k == 0) server.accept(p -> SportStage.own(p, m - 1));
            if (k == 8 && m == 1) server.accept(p -> SportStage.own(p, "calcio tira"));
            if (k == 6 && m == 2) server.accept(p -> SportStage.own(p, "calcio testa"));
            if (k == 8 && m == 3) server.accept(p -> SportStage.own(p, "calcio scivolata"));
            if (k >= 6 && k < 48 && k % 2 == 0) photo(mc, "mio_" + m + "_" + String.format("%02d", k));
            return false;
        }
        if (k == 0) server.accept(SportStage::leave);
        return k == 20;
    }
    private static final int BASKET = 6;
    private static void hold(KeyMapping key, boolean down) { key.setDown(down); }
    /** the football grounds, one picture each */
    public static boolean grounds(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server) {
        // the first of each ground waits for the chunks
        int u = t < 340 ? 0 : t < 340 + 6 * 45 ? 1 + (t - 340) / 45 : t < 340 + 270 + 340 ? 7 : 8 + (t - 950) / 45;
        if (System.getenv("NAPULI_LUCE") != null) { // the light of the stadium, over and over
            if (t == 0) server.accept(p -> SportStage.ground(p, 9));
            if (t % 150 == 149) { int n = t / 150; Screenshot.grab(mc.gameDirectory, "reale-luce_" + n + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {}); server.accept(SportStage::light); }
            return t > 910;
        }
        int from = u == 0 ? 0 : u < 7 ? 340 + (u - 1) * 45 : u == 7 ? 610 : 950 + (u - 8) * 45, long_ = u == 0 || u == 7 ? 330 : 40;
        if (u >= SportStage.GROUNDS) return true;
        if (t == from) server.accept(p -> SportStage.ground(p, u));
        if (t == from + long_) Screenshot.grab(mc.gameDirectory, "reale-campo_" + String.format("%02d", u) + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
        return false;
    }
    public static boolean basket(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server) {
        if (t == 0) server.accept(SportStage::court);
        if (t < 260) return false;
        int u = t - 260, n = u / 64, k = u % 64;
        if (n < BASKET) {
            if (k == 0) { mc.options.fov().set(n == 0 ? 60 : 50); server.accept(p -> SportStage.basket(p, n)); }
            if (k > 0 && k < 50) server.accept(p -> SportStage.basketStep(p, n, k));
            if (n == 0 ? k == 20 || k == 40 || k == 60 : k >= 4 && k < 52 && k % 2 == 0) photo(mc, "basket_" + n + "_" + String.format("%02d", k));
            return false;
        }
        int m = n - BASKET;
        if (m == 0) { if (k == 0) { mc.options.fov().set(70); server.accept(SportStage::challenge); } if (k == 40) photo(mc, "basket_sfida"); return false; }
        if (m <= 3) {
            if (k == 0) server.accept(p -> SportStage.mine(p, m - 1));
            // walk with the ball; shoot with the right timing; jump at the other's shot
            hold(mc.options.keyUp, m == 1 && k > 4 && k < 40);
            hold(FootballControlsClient.SHOOT, m == 2 && k >= 8 && k < 17 || m == 3 && k >= 14 && k < 18);
            if (k >= 4 && k < 52 && k % 2 == 0) photo(mc, "basket_mio" + m + "_" + String.format("%02d", k));
            if (k == 60) server.accept(SportStage::score);
            return false;
        }
        if (k == 0) server.accept(p -> SportStage.own(p, "basket esci"));
        return k == 20;
    }
    private SportTour() {}
}
