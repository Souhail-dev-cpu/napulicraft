package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;

/** Photo tour of the games hall: the building from outside and inside, then every game played for real. */
public final class GameHallTour {
    private static final double X = -5662, Z = 1686;
    private static final double[][] ROOMS = {{44, 7, 40, 130, 12}, {38, 3, 27, 90, 0}, {27.5, 1, 27, 100, 6}, {7, 1.2, 25, 180, 4}, {15.6, 1.4, 1.6, -45, 14}, {24, .6, 23.5, 160, 8}, {24, .6, 27, 20, 4}, {22, 1.5, 9, 180, 8}, {4, 5, -2, 215, 16}};
    private static int at;
    private static GameTable table;
    private static final List<String> DONE = new ArrayList<>();
    private static void photo(Minecraft mc, String name) { Screenshot.grab(mc.gameDirectory, "reale-sala_" + name + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {}); }

    /** true when it is over */
    public static boolean step(Minecraft mc, int t, Consumer<Consumer<ServerPlayer>> server) {
        double ground = GameHall.corner().getY();
        if (t == 0) server.accept(p -> { p.setGameMode(GameType.CREATIVE); go(p, ground, ROOMS[0]); });
        if (t < 170) return false;
        int i = (t - 170) / 26, f = (t - 170) % 26;
        if (i < ROOMS.length) { if (f == 0) server.accept(p -> { p.getAbilities().flying = true; p.onUpdateAbilities(); go(p, ground, ROOMS[i]); }); if (f == 22) photo(mc, "luogo" + i); return false; }
        int k = t - 170 - ROOMS.length * 26;
        var kinds = GameTable.Kind.values();
        int game = k / 520, u = k % 520;
        if (game >= kinds.length) { Napuli.LOGGER.info("[REALTEST] games played: {}", DONE); if (DONE.size() < kinds.length) throw new AssertionError("Not every game was played: " + DONE); return true; }
        var kind = kinds[game];
        if (u == 0) server.accept(p -> {
            var all = p.level().getEntitiesOfClass(GameTable.class, p.getBoundingBox().inflate(80), g -> g.kind() == kind);
            if (all.isEmpty()) throw new AssertionError("No " + kind);
            var g = all.getFirst();
            var to = kind == GameTable.Kind.BILIARDO ? g.toWorld(0, 0, 2) : kind == GameTable.Kind.BILIARDINO ? g.toWorld(1, 0, 0) : g.toWorld(0, 0, kind == GameTable.Kind.BOWLING ? 1.4 : 1);
            p.getAbilities().flying = false; p.onUpdateAbilities();
            p.teleportTo(p.level(), to.x, to.y, to.z, Set.of(), 180, 0, true);
        });
        if (u == 20) { table = mc.level.getEntitiesOfClass(GameTable.class, mc.player.getBoundingBox().inflate(6), g -> g.kind() == kind).stream().min(Comparator.comparingDouble(g -> g.distanceToSqr(mc.player))).orElseThrow(); GameTable.opener.accept(table); }
        if (u == 34) photo(mc, kind.name().toLowerCase() + "_menu");
        if (u == 500 && (GameView.active() || mc.gui.screen() != null || table.shown().phase != GameTable.FREE && table.shown().phase != GameTable.OVER)) throw new AssertionError(kind + ": leaving does not leave: " + table.shown().phase);
        if (!(mc.gui.screen() instanceof GameScreen screen)) { if (u > 20 && u < 490) throw new AssertionError(kind + ": the screen has closed at " + u); return false; }
        if (u == 36) screen.choose(kind.versus && kind != GameTable.Kind.FRECCETTE ? GameTable.REGULAR : GameTable.ALONE, 1);
        var s = table.shown();
        boolean mine = s.phase == GameTable.PLAY && s.turnOf(mc.player.getUUID());
        if (u == 70 && s.phase < GameTable.PLAY) throw new AssertionError(kind + " did not start");
        switch (kind) {
            case BOWLING -> { if (u == 72) screen.hold(-.012, .7); if (u == 84) photo(mc, "bowling_mira"); if (u == 86) { screen.let(); screen.play(-.1, -.004, .86, -.35); } if (u == 100 || u == 128 || u == 150) photo(mc, "bowling_tiro" + u); if (u > 150 && u % 9 == 0 && u < 330) photo(mc, "bowling_fine" + u); }
            case BILIARDO -> { if (mine && u % 100 == 90 && u < 400) screen.hold(s.breaking ? 0 : aim(s), .55); if (u % 100 == 97) photo(mc, "biliardo" + u); if (mine && u % 100 == 98 && u < 400) { screen.let(); if (s.breaking) screen.play(0, .95, 0, 0); else screen.play(aim(s), .5, 0, 0); } if (u % 100 == 10 || u % 100 == 40) photo(mc, "biliardo" + u); }
            case BATTUTA -> {
                var film = GameFilm.of(table);
                if (s.phase == GameTable.SHOT && film.pitch != null && film.hit == null && film.time(0) > BattingPhysics.WINDUP + film.pitch.flight() - BattingPhysics.SWING - .05) screen.strike(film.pitch.x(), film.pitch.y() - .015);
                if (GameScreen.swinging(table, 0) > 0 || film.hit != null && film.time(0) < BattingPhysics.WINDUP + film.pitch.flight() + .3) photo(mc, "battuta_giro" + u);
                if (u > 90 && u % 40 == 0 && u < 330) photo(mc, "battuta" + u);
            }
            case FRECCETTE -> { if (mine && u % 30 == 0 && u < 400) screen.play(u % 60 == 0 ? 0 : .01, u % 60 == 0 ? .103 : 0); if (u == 95 || u == 128 || u == 160) photo(mc, "freccette" + u); }
            case BILIARDINO -> { if (u == 130 || u == 200 || u == 300) photo(mc, "biliardino" + u); }
            case CANESTRO -> { if (u > 100 && u % 12 == 0 && u < 390) screen.play(.5, 0); if (u == 150 || u == 158 || u == 260) photo(mc, "canestro" + u); }
        }
        // the same with a real mouse: point, hold, let go
        if (kind != GameTable.Kind.BILIARDINO && kind != GameTable.Kind.BATTUTA) {
            if (u == 400) { mouse = 0; moved = 0; }
            if (u >= 400 && u < 478 && mouse == 0 && mine) { count = table.last().n; mouse = u; double[] to = point(kind, s, screen); mx = to[0]; my = to[1]; screen.mouseMoved(mx, my); screen.mouseClicked(button(), false); }
            if (mouse > 0 && u == mouse + 9) { photo(mc, "mouse_" + kind.name().toLowerCase()); screen.mouseReleased(button()); }
            if (mouse > 0 && u == mouse + 16) { if (table.last().n == count) throw new AssertionError(kind + ": the mouse plays nothing"); moved = 1; }
            if (u == 479 && moved == 0) Napuli.LOGGER.info("[REALTEST] {} was not my turn long enough for the mouse", kind);
            if (moved == 1 && mouse > 0) { mouse = -1; Napuli.LOGGER.info("[REALTEST] {} played with the mouse: {}", kind, Arrays.toString(table.last().p)); }
        }
        if (u == 480) { DONE.add(kind + " " + Arrays.toString(s.score) + " " + s.note); if (kind != GameTable.Kind.BILIARDINO && kind != GameTable.Kind.BILIARDO && Arrays.stream(s.score).sum() == 0 && (s.pins.length == 0 || s.pins[0].length == 0)) throw new AssertionError(kind + ": no points " + s.note); }
        if (u == 488) screen.keyPressed(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, 0, false));
        if (u == 489 && mc.gui.screen() != screen && s.phase != GameTable.OVER) throw new AssertionError("One Esc must only ask");
        if (u == 489) screen.keyPressed(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, 0, false));
        return false;
    }
    private static int mouse, count, moved;
    private static double mx, my;
    private static net.minecraft.client.input.MouseButtonEvent button() { return new net.minecraft.client.input.MouseButtonEvent(mx, my, new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0)); }
    private static double[] point(GameTable.Kind kind, GameTable.State s, GameScreen screen) {
        int w = screen.width, h = screen.height;
        return switch (kind) {
            case BOWLING -> GameView.project(.05, 0, -9, w, h);
            case FRECCETTE -> GameView.project(0, DartRules.HEIGHT, 0, w, h);
            case CANESTRO -> GameView.project(0, 2.12, -HoopPhysics.HOOP_Z, w, h);
            default -> { double a = aim(s); yield GameView.project(s.balls[0] + Math.sin(a) * .4, .82, s.balls[1] - Math.cos(a) * .4, w, h); }
        };
    }
    private static double aim(GameTable.State s) { return PoolPhysics.think(s.balls, s.group[s.turn], .9, new Random(2)).angle(); }
    private static void go(ServerPlayer p, double ground, double[] v) { p.teleportTo(p.level().getServer().getLevel(RealNaples.LEVEL), X + v[0], ground + v[1], Z + v[2], Set.of(), (float) v[3], (float) v[4], true); }
}
