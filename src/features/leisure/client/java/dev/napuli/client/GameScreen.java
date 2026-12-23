package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;

/** Menu, scoreboard and hands of every game of the hall: aim with the mouse, hold to load, let go to play. */
public final class GameScreen extends NapoliScreen {
    private final GameTable table;
    private final GameTable.Kind kind;
    private boolean leaving, hid;
    private int menuFor = -9, level = 1;
    private double mx, my;
    private long pressed;
    private double angle, side, follow, nudge, from, spin;
    private double[] white;
    private String note = "";
    private int noteScore;
    private long noted;
    private boolean dragging;
    private double[] dart = {0, 0}, bat = {0, .8};
    private double swungAt = -1;
    private int swungPitch, wait;

    GameScreen(GameTable table) { super(Component.literal(table.label())); this.table = table; kind = table.kind(); }
    static void register() { GameTable.opener = t -> Minecraft.getInstance().gui.setScreen(new GameScreen(t)); GameFilm.register(); }

    private static GameScreen on(GameTable t) { return Minecraft.getInstance().gui.screen() instanceof GameScreen g && g.table == t ? g : null; }
    /** what the local player is doing with the cue, for the renderer */
    static double[] cueAim(GameTable t) { var g = on(t); return g != null && g.myTurn() ? new double[] {g.angle, g.power()} : null; }
    static double[] cueBall(GameTable t) { var g = on(t); return g != null && g.myTurn() && g.state().hand ? g.white : null; }
    static double[] laneBall(GameTable t) { var g = on(t); return g != null && g.kind == GameTable.Kind.BOWLING && g.myTurn() ? new double[] {g.from} : null; }
    static double[] batAim() { return Minecraft.getInstance().gui.screen() instanceof GameScreen g ? g.bat : new double[] {0, .8}; }
    static double swinging(GameTable t, float delta) { var g = on(t); return g == null || g.swungAt < 0 || g.swungPitch != t.last().n ? 0 : Math.clamp((GameFilm.now(t, delta) - g.swungAt) / BattingPhysics.SWING, 0, 1); }

    private GameTable.State state() { return table.shown(); }
    private UUID me() { return minecraft.player.getUUID(); }
    private boolean playing() { return state().phase != GameTable.FREE && state().plays(me()); }
    private boolean myTurn() { return state().phase == GameTable.PLAY && state().turnOf(me()); }
    private void send(int what, double... v) { var list = new ArrayList<Float>(); for (double d : v) list.add((float) d); ClientPlayNetworking.send(new GameTable.Act(table.getId(), what, list)); }

    // ---------------------------------------------------------------- the menu
    @Override protected void init() {
        layout(300, 190);
        var s = state();
        boolean menu = menu();
        menuFor = menu ? s.phase * 10 + (playing() ? 1 : 0) : -1;
        if (!menu) return;
        int x = left + 14, w = panelWidth - 28, y = top + 62;
        if (s.phase == GameTable.WAIT) {
            if (playing()) { button(x, y + 40, w, Component.literal("Annulla"), this::onClose); return; }
            button(x, y, w, Component.literal("Sfida " + s.who[0] + "  ·  €" + kind.price), () -> join(GameTable.FRIEND));
        } else if (s.phase == GameTable.PLAY || s.phase == GameTable.SHOT) {
            button(x, y + 40, w, Component.literal("Guarda e basta"), this::onClose); return;
        } else {
            if (kind == GameTable.Kind.BATTUTA) for (int i = 0; i < 3; i++) {
                int k = i;
                var b = button(x + i * (w / 3), y, w / 3 - 4, Component.literal(BattingPhysics.SPEEDS[i] + " km/h"), () -> { level = k; rebuildWidgets(); });
                if (level == i) markSelected(b);
            }
            if (kind == GameTable.Kind.BATTUTA) y += 24;
            if (kind.alone) { button(x, y, w, Component.literal((s.phase == GameTable.OVER && s.mode == GameTable.ALONE ? "Ancora" : "Gioca da solo") + "  ·  €" + kind.price), () -> join(GameTable.ALONE)); y += 24; }
            if (kind.versus) {
                button(x, y, w, Component.literal((s.phase == GameTable.OVER && s.mode == GameTable.REGULAR ? "Rivincita con " : "Contro ") + kind.regular() + "  ·  €" + kind.price), () -> join(GameTable.REGULAR)); y += 24;
                button(x, y, w, Component.literal("Con un amico  ·  €" + kind.price + " a testa"), () -> join(GameTable.FRIEND)); y += 24;
            }
        }
        button(x, bottom - 27, w, Component.literal("Esci"), this::onClose);
    }
    private boolean menu() { var s = state(); return s.phase == GameTable.FREE || s.phase == GameTable.OVER || s.phase == GameTable.WAIT || !s.plays(me()); }
    private void join(int mode) { send(GameTable.JOIN, mode, level); }

    @Override public void tick() {
        super.tick();
        if (table.isRemoved() || minecraft.player == null || minecraft.player.distanceToSqr(table) > 44 * 44) { super.onClose(); return; }
        var s = state();
        int now = menu() ? s.phase * 10 + (playing() ? 1 : 0) : -1;
        if (now != menuFor) { rebuildWidgets(); pressed = 0; leaving = false; side = follow = spin = nudge = 0; }
        boolean show = playing() && s.phase >= GameTable.PLAY;
        if (show && !hid && !minecraft.gui.hud.isHidden()) { minecraft.gui.hud.toggle(); hid = true; }
        if (show) camera();
        if (wait > 0) wait--;
        if (kind == GameTable.Kind.BILIARDO && myTurn()) {
            if (s.hand) { if (white == null) white = new double[] {s.balls[0], s.balls[1]}; } else white = null;
            if (table.level().getGameTime() % 3 == 0) { if (white != null) send(GameTable.AIM, angle, power(), white[0], white[1]); else send(GameTable.AIM, angle, power()); }
        } else if (kind == GameTable.Kind.BILIARDO) white = null;
        if (kind == GameTable.Kind.BILIARDINO && show && s.phase == GameTable.PLAY) {
            var p = GameView.onFloor(mx, my, width, height, .79);
            if (p != null) send(GameTable.AIM, Math.clamp(p[0] / .30, -1, 1), pressed != 0 ? 1 : 0);
        }
    }

    // ---------------------------------------------------------------- cameras
    private void camera() {
        var s = state();
        var film = GameFilm.of(table);
        int seat = Math.max(0, s.seat(me()));
        switch (kind) {
            case BILIARDO -> GameView.look(table, 1.0, 2.75, 0, -.02, .79, 0, 45, false);
            case BILIARDINO -> { int k = seat == 0 ? 1 : -1; GameView.look(table, 0, 2.02, .92 * k, 0, .79, .05 * k, 48, false); }
            case FRECCETTE -> GameView.look(table, 0, DartRules.HEIGHT + .02, 1.55, 0, DartRules.HEIGHT, 0, 24, false);
            case CANESTRO -> GameView.look(table, 0, 1.72, .62, 0, 1.78, -1.9, 66, false);
            case BATTUTA -> GameView.look(table, .1, 1.95, 3.3, -.3, .75, -9, 46, true);
            case BOWLING -> {
                double t = film.time(0);
                boolean rolling = s.phase == GameTable.SHOT && film.roll != null && t >= 0;
                if (!rolling) { GameView.look(table, from * .5 + .72, 1.95, 2.7, .1, .3, -9, 50, true); break; }
                var f = film.roll.frames.get((int) Math.clamp(t * 60, 0, film.roll.frames.size() - 1));
                double d = f[2] > 50 ? BowlingPhysics.LANE : Math.min(f[2], BowlingPhysics.LANE);
                if (t > film.roll.seconds + .1) GameView.look(table, 0, 1.2, -14.9, 0, .25, -18.7, 48, false);
                else GameView.look(table, 0, 1.5 - .1 * d / 18, Math.max(-14.9, 2.4 - d), 0, .25, -Math.max(9, Math.min(18.6, d + 6)), 48, d < .6);
            }
        }
    }
    private double power() {
        if (pressed == 0) return 0;
        double t = (System.nanoTime() - pressed) / 1e9 / (kind == GameTable.Kind.CANESTRO ? .85 : 1.35);
        // up and down again until it is let go
        double k = t % 2;
        return k < 1 ? k : 2 - k;
    }

    // ---------------------------------------------------------------- hands
    @Override public void mouseMoved(double x, double y) { mx = x; my = y; aim(); super.mouseMoved(x, y); }
    @Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) { mx = e.x(); my = e.y(); aim(); return super.mouseDragged(e, dx, dy); }
    private void aim() {
        if (menu() || !playing()) return;
        var s = state();
        switch (kind) {
            case BILIARDO -> {
                if (!myTurn() || s.balls.length < 32) return;
                var p = GameView.onFloor(mx, my, width, height, .79 + PoolPhysics.R);
                if (p == null) return;
                if (dragging && white != null) {
                    double x = Math.clamp(p[0], -PoolPhysics.HALF_W + .03, PoolPhysics.HALF_W - .03), z = Math.clamp(p[1], s.breaking ? .57 : -PoolPhysics.HALF_L + .03, PoolPhysics.HALF_L - .03);
                    if (PoolPhysics.free(s.balls, x, z, 0)) white = new double[] {x, z};
                } else if (pressed == 0) { double[] c = cue(); if (Math.hypot(p[0] - c[0], p[1] - c[1]) > .04) { angle = Math.atan2(p[0] - c[0], -(p[1] - c[1])); nudge = 0; } }
            }
            case BOWLING -> { if (myTurn() && pressed == 0) { var p = GameView.onFloor(mx, my, width, height, 0); if (p != null && p[1] < -.5) angle = Math.clamp(Math.atan2(p[0] - from, -p[1]), -.11, .11); } }
            case FRECCETTE -> { var p = GameView.onWall(mx, my, width, height, 0); if (p != null) dart = new double[] {Math.clamp(p[0], -.35, .35), Math.clamp(p[1] - DartRules.HEIGHT, -.35, .35)}; }
            case BATTUTA -> { var p = GameView.onWall(mx, my, width, height, 0); if (p != null && swinging(table, 0) == 0) bat = new double[] {Math.clamp(p[0], -.45, .45), Math.clamp(p[1], .35, 1.35)}; }
            case CANESTRO -> { var p = GameView.onWall(mx, my, width, height, -HoopPhysics.HOOP_Z); if (p != null) angle = Math.clamp(Math.atan2(p[0], HoopPhysics.HOOP_Z + .12), -.2, .2); }
            default -> {}
        }
    }
    private double[] cue() { var s = state(); return white != null ? white : new double[] {s.balls[0], s.balls[1]}; }

    @Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        mx = e.x(); my = e.y();
        if (menu() || !playing()) return super.mouseClicked(e, twice);
        leaving = false;
        if (e.isRightMouse()) { if (kind == GameTable.Kind.BILIARDO && state().hand && myTurn()) { dragging = true; aim(); } return true; }
        if (!e.isLeftMouse()) return true;
        if (kind == GameTable.Kind.BATTUTA) { swing(); return true; }
        if (kind == GameTable.Kind.BILIARDINO || myTurn() && wait == 0) { aim(); pressed = System.nanoTime(); }
        return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if (e.isRightMouse()) { dragging = false; return true; }
        if (pressed == 0 || !e.isLeftMouse()) return super.mouseReleased(e);
        double p = power();
        var at = sway();
        pressed = 0;
        if (!myTurn() || wait > 0) return true;
        switch (kind) {
            case BILIARDO -> { if (p < .03) return true; if (white != null) send(GameTable.SHOOT, angle, p, side, follow, white[0], white[1]); else send(GameTable.SHOOT, angle, p, side, follow); side = follow = 0; wait = 10; }
            case BOWLING -> { if (p < .05) return true; send(GameTable.SHOOT, from, angle, p, spin); wait = 10; }
            case FRECCETTE -> { send(GameTable.SHOOT, at[0], at[1]); wait = 6; }
            case CANESTRO -> { send(GameTable.SHOOT, p, angle); wait = 7; }
            default -> {}
        }
        return true;
    }
    @Override public boolean mouseScrolled(double x, double y, double h, double v) {
        if (kind == GameTable.Kind.BOWLING) spin = Math.clamp(spin + v * .1, -1, 1);
        if (kind == GameTable.Kind.BILIARDO) follow = Math.clamp(follow + v * .1, -1, 1);
        return true;
    }
    private void swing() {
        var film = GameFilm.of(table);
        if (state().phase != GameTable.SHOT || film.pitch == null || film.hit != null || swungPitch == table.last().n) return;
        float delta = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double contact = film.time(delta) + BattingPhysics.SWING, when = contact - BattingPhysics.WINDUP - film.pitch.flight();
        if (film.time(delta) < BattingPhysics.WINDUP - .25) return;
        swungAt = GameFilm.now(table, delta); swungPitch = table.last().n;
        film.swung(when, bat[0], bat[1]);
        send(GameTable.SHOOT, when, bat[0], bat[1]);
    }
    /** the hand is never still: it settles while the dart is held, then it tires */
    private double[] sway() {
        double t = System.nanoTime() / 1e9, held = pressed == 0 ? 0 : (System.nanoTime() - pressed) / 1e9, wide = pressed == 0 ? .030 : held < 1.1 ? .030 - .023 * held / 1.1 : Math.min(.034, .007 + (held - 1.1) * .012);
        return new double[] {dart[0] + wide * (Math.sin(t * 2.3) + .5 * Math.sin(t * 5.1 + 1)) / 1.5, dart[1] + wide * (Math.cos(t * 1.9) + .5 * Math.sin(t * 4.3)) / 1.5};
    }
    @Override public boolean keyPressed(KeyEvent e) {
        int k = e.key();
        if (!menu() && playing() && k != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            boolean l = k == com.mojang.blaze3d.platform.InputConstants.KEY_A || k == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT, r = k == com.mojang.blaze3d.platform.InputConstants.KEY_D || k == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT, u = k == com.mojang.blaze3d.platform.InputConstants.KEY_W || k == com.mojang.blaze3d.platform.InputConstants.KEY_UP, d = k == com.mojang.blaze3d.platform.InputConstants.KEY_S || k == com.mojang.blaze3d.platform.InputConstants.KEY_DOWN;
            if (kind == GameTable.Kind.BILIARDO) {
                if (k == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT || k == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT) angle += k == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT ? .0016 : -.0016;
                else if (l || r) side = Math.clamp(side + (r ? .1 : -.1), -1, 1);
                else if (u || d) follow = Math.clamp(follow + (u ? .1 : -.1), -1, 1);
            }
            if (kind == GameTable.Kind.BOWLING) {
                if (k == com.mojang.blaze3d.platform.InputConstants.KEY_LEFT || k == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT) spin = Math.clamp(spin + (k == com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT ? .1 : -.1), -1, 1);
                else if (l || r) { from = Math.clamp(from + (r ? .03 : -.03), -.45, .45); aim(); }
            }
            if (k == com.mojang.blaze3d.platform.InputConstants.KEY_SPACE && kind == GameTable.Kind.BATTUTA) swing();
            return true;
        }
        return super.keyPressed(e);
    }
    @Override public void onClose() {
        boolean running = playing() && (state().phase == GameTable.PLAY || state().phase == GameTable.SHOT);
        if (running && !leaving) { leaving = true; return; }
        super.onClose();
    }
    @Override public void removed() {
        if (minecraft.player != null && playing()) send(GameTable.LEAVE);
        if (hid && minecraft.gui.hud.isHidden()) minecraft.gui.hud.toggle();
        GameView.close();
        super.removed();
    }

    // ---------------------------------------------------------------- drawing
    @Override protected void extractFrame(GuiGraphicsExtractor g, int x, int y, float delta) {
        if (!menu()) return;
        if (!GameView.active()) g.fill(0, 0, width, height, 0x70081018);
        g.fill(left + 3, top + 3, left + panelWidth + 3, bottom + 3, 0x60000000);
        g.fill(left, top, left + panelWidth, bottom, 0xf0122630);
        g.fill(left, top, left + panelWidth, top + 2, GOLD);
    }
    @Override protected void extractPanel(GuiGraphicsExtractor g, int x, int y, float delta) {
        if (GameView.active()) GameView.ease();
        var s = state();
        if (menu()) {
            int tx = left + 14, w = panelWidth - 28;
            g.text(font, fit(font, table.label(), w), tx, top + 11, TEXT, false);
            if (s.phase == GameTable.OVER && s.who.length > 0) {
                boolean mine = s.winner >= 0 && s.winner < s.ids.length && s.ids[s.winner].equals(me().toString());
                String line = s.winner == -2 ? "Partita persa" : s.winner < 0 ? s.who.length == 2 ? "Pareggio" : "Partita finita" : s.who.length == 1 || mine ? "Hai vinto!" : "Ha vinto " + s.who[s.winner];
                g.text(font, line, tx, top + 25, mine ? SUCCESS : GOLD, false);
                var score = new StringBuilder();
                if (kind != GameTable.Kind.BILIARDO || s.who.length == 1) for (int i = 0; i < s.who.length; i++) score.append(i == 0 ? "" : "   ").append(s.who[i]).append(' ').append(s.score[i]).append(kind == GameTable.Kind.BILIARDO ? " tiri" : "");
                g.text(font, fit(font, score.toString(), w), tx, top + 37, TEXT, false);
                g.text(font, fit(font, s.note, w), tx, top + 49, MUTED, false);
            } else {
                g.text(font, fit(font, rules(), w), tx, top + 25, MUTED, false);
                String line = s.phase == GameTable.WAIT ? s.note : s.phase == GameTable.FREE ? "Il più forte qui: " + kind.regular() + ", " + kind.board.mark + " " + kind.board.unit : "Stanno giocando " + String.join(" e ", s.who);
                paragraph(g, Component.literal(line), tx, top + 39, w, 2, GOLD);
            }
            return;
        }
        switch (kind) {
            case BILIARDO -> pool(g, s);
            case BOWLING -> bowling(g, s);
            case BATTUTA -> batting(g, s, delta);
            case FRECCETTE -> darts(g, s);
            case BILIARDINO -> plainScore(g, s, "a " + 6);
            case CANESTRO -> hoop(g, s);
        }
        String hint = leaving ? "Premi ancora Esc per abbandonare la partita" : hint(s);
        if (!hint.isEmpty()) {
        int hw = Math.min(width - 12, font.width(hint) + 16);
        g.fill((width - hw) / 2, height - 19, (width + hw) / 2, height - 4, 0xb0081018);
        g.text(font, fit(font, hint, hw - 10), (width - Math.min(font.width(hint), hw - 10)) / 2, height - 15, leaving ? ERROR : MUTED, false);
        }
        // the server knows the result while the ball is still coming
        if (kind == GameTable.Kind.BATTUTA && !GameFilm.of(table).met(0)) return;
        if (!s.note.equals(note) || s.score.length > 0 && Arrays.stream(s.score).sum() != noteScore) { note = s.note; noteScore = Arrays.stream(s.score).sum(); noted = System.nanoTime(); }
        if (!note.isEmpty() && kind != GameTable.Kind.BILIARDO && (System.nanoTime() - noted) / 1e9 < 2.2) big(g, note, kind == GameTable.Kind.FRECCETTE ? height - 48 : kind == GameTable.Kind.BILIARDINO ? 26 : height / 4);
    }
    private String rules() {
        return switch (kind) {
            case BOWLING -> "Dieci turni, dieci birilli: strike e spare valgono di più.";
            case BILIARDO -> "Palla otto: piene o spezzate, la otto per ultima.";
            case BATTUTA -> "Dieci lanci: colpisci in tempo, un po' sotto la palla.";
            case FRECCETTE -> "Si parte da 301 e si chiude esatti a zero.";
            case BILIARDINO -> "Vince chi arriva prima a sei gol.";
            case CANESTRO -> "Un minuto: negli ultimi 15 secondi ogni canestro vale tre.";
        };
    }
    private String hint(GameTable.State s) {
        if (kind == GameTable.Kind.BATTUTA) return "Mouse: dove passa la mazza  ·  Clic: gira";
        if (kind == GameTable.Kind.BILIARDINO) return "Mouse: sposta le aste  ·  Clic: tira";
        if (!myTurn()) return s.phase == GameTable.SHOT || s.who.length < 2 ? "" : "Tocca a " + s.who[s.turn];
        return switch (kind) {
            case BILIARDO -> (s.hand ? "Destro: sposta la bianca  ·  " : "") + "Tieni premuto e lascia: tira  ·  WASD: effetto";
            case BOWLING -> "A/D: posizione  ·  Mouse: mira  ·  Frecce: effetto  ·  Tieni premuto e lascia";
            case FRECCETTE -> "Tieni premuto: la mano si ferma  ·  Lascia: tira";
            case CANESTRO -> "Tieni premuto e lascia nella zona verde";
            default -> "";
        };
    }
    private void big(GuiGraphicsExtractor g, String text, int y) {
        float k = font.width(text) * 2 > width - 20 ? 1 : 2;
        g.pose().pushMatrix();
        g.pose().translate(width / 2f, y);
        g.pose().scale(k, k);
        g.text(font, text, -font.width(text) / 2, 0, 0xffffe08a, true);
        g.pose().popMatrix();
    }
    private void dotted(GuiGraphicsExtractor g, double[] a, double[] b, int color, int gap) {
        if (a == null || b == null) return;
        double l = Math.hypot(b[0] - a[0], b[1] - a[1]);
        for (double t = 0; t < l; t += gap) { int x = (int) (a[0] + (b[0] - a[0]) * t / l), y = (int) (a[1] + (b[1] - a[1]) * t / l); g.fill(x, y, x + 1, y + 1, color); }
    }
    private void ring(GuiGraphicsExtractor g, double cx, double cy, double r, int color) {
        int n = (int) Math.max(12, r * 6);
        for (int i = 0; i < n; i++) { int x = (int) Math.round(cx + r * Math.cos(i * 2 * Math.PI / n)), y = (int) Math.round(cy + r * Math.sin(i * 2 * Math.PI / n)); g.fill(x, y, x + 1, y + 1, color); }
    }
    private void bar(GuiGraphicsExtractor g, double value, double good, double wide) {
        int w = 150, x = (width - w) / 2, y = height - 34;
        g.fill(x - 2, y - 2, x + w + 2, y + 9, 0xc0081018);
        for (int i = 0; i < w; i++) { double k = i / (double) w; g.fill(x + i, y, x + i + 1, y + 7, k > value ? 0xff24343d : good > 0 ? 0xffe8dcae : k < .5 ? 0xff7fd08a : k < .8 ? 0xffe8c65a : 0xffe0634a); }
        if (good > 0) { int a = x + (int) ((good - wide) * w), b = x + (int) ((good + wide) * w); g.fill(a, y - 2, a + 1, y + 9, 0xff49e06a); g.fill(b, y - 2, b + 1, y + 9, 0xff49e06a); g.fill(a, y + 7, b, y + 9, 0xff49e06a); }
    }
    private void spin(GuiGraphicsExtractor g, double x, double y, boolean flat) {
        int cx = width - 30, cy = height - 46, r = 14;
        for (int dy = -r; dy <= r; dy++) { int half = (int) Math.sqrt(r * r - dy * dy); g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, flat ? 0xff1c4a9c : 0xfff1eddd); }
        int px = cx + (int) Math.round(x * 9), py = cy - (int) Math.round(y * 9);
        g.fill(px - 2, py - 2, px + 3, py + 3, 0xffd0312a);
        String t = "effetto";
        g.text(font, t, cx - font.width(t) / 2, cy + r + 3, MUTED, true);
    }
    private void plainScore(GuiGraphicsExtractor g, GameTable.State s, String more) {
        int w = 0;
        for (var n : s.who) w = Math.max(w, font.width(n));
        w = Math.min(120, w) + 40;
        int x = 8;
        g.fill(x, 8, x + w, 12 + s.who.length * 13 + (more.isEmpty() ? 0 : 11), 0xc0081018);
        for (int i = 0; i < s.who.length; i++) {
            boolean on = s.turn == i && kind != GameTable.Kind.BILIARDINO;
            g.text(font, fit(font, s.who[i], w - 40), x + 6, 13 + i * 13, on ? GOLD : TEXT, false);
            String n = String.valueOf(s.score[i]);
            g.text(font, n, x + w - 6 - font.width(n), 13 + i * 13, SUCCESS, false);
        }
        if (!more.isEmpty()) g.text(font, more, x + 6, 13 + s.who.length * 13, MUTED, false);
    }

    private void pool(GuiGraphicsExtractor g, GameTable.State s) {
        int w = 190, x = (width - w) / 2;
        g.fill(x, 6, x + w, s.who.length == 2 ? 38 : 26, 0xc0081018);
        if (s.who.length == 2) for (int i = 0; i < 2; i++) {
            int px = i == 0 ? x + 6 : x + w / 2 + 6;
            g.text(font, fit(font, s.who[i], w / 2 - 10), px, 11, s.turn == i ? GOLD : TEXT, false);
            if (s.group[i] == 0) g.text(font, "aperto", px, 24, MUTED, false);
            else { int k = 0; for (int b = s.group[i] == 1 ? 1 : 9; b < (s.group[i] == 1 ? 8 : 16); b++) { boolean gone = PoolPhysics.down(s.balls, b); int c = HUES[(b - 1) % 8]; g.fill(px + k * 11, 24, px + k * 11 + 8, 32, gone ? 0xff24343d : b > 8 ? 0xfff1eddd : c); if (!gone && b > 8) g.fill(px + k * 11, 26, px + k * 11 + 8, 30, c); k++; } }
        } else g.text(font, "Tiri: " + s.score[0], x + 6, 12, TEXT, false);
        if (!s.note.isEmpty()) { int nw = font.width(s.note) + 12; g.fill((width - nw) / 2, 42, (width + nw) / 2, 55, 0xb0081018); g.text(font, s.note, (width - nw) / 2 + 6, 45, GOLD, false); }
        if (!myTurn() || s.balls.length < 32) return;
        double[] c = cue();
        double y = .79 + PoolPhysics.R, dx = Math.sin(angle), dz = -Math.cos(angle), best = 9;
        int hit = -1;
        for (int b = 1; b < 16; b++) if (!PoolPhysics.down(s.balls, b)) {
            double px = s.balls[b * 2] - c[0], pz = s.balls[b * 2 + 1] - c[1], along = px * dx + pz * dz, off = Math.abs(px * dz - pz * dx);
            if (along <= 0 || off >= 2 * PoolPhysics.R) continue;
            double t = along - Math.sqrt(4 * PoolPhysics.R * PoolPhysics.R - off * off);
            if (t < best) { best = t; hit = b; }
        }
        double wx = dx > 0 ? (PoolPhysics.HALF_W - PoolPhysics.R - c[0]) / dx : dx < 0 ? (-PoolPhysics.HALF_W + PoolPhysics.R - c[0]) / dx : 9, wz = dz > 0 ? (PoolPhysics.HALF_L - PoolPhysics.R - c[1]) / dz : dz < 0 ? (-PoolPhysics.HALF_L + PoolPhysics.R - c[1]) / dz : 9;
        if (Math.min(wx, wz) < best) { best = Math.min(wx, wz); hit = -1; }
        double gx = c[0] + dx * best, gz = c[1] + dz * best;
        var a = GameView.project(c[0], y, c[1], width, height);
        var e = GameView.project(gx, y, gz, width, height);
        dotted(g, a, e, 0xd0ffffff, 3);
        if (e != null) ring(g, e[0], e[1], e[2] * PoolPhysics.R, 0xe0ffffff);
        if (hit > 0) {
            double ox = s.balls[hit * 2], oz = s.balls[hit * 2 + 1], nx = (ox - gx) / (2 * PoolPhysics.R), nz = (oz - gz) / (2 * PoolPhysics.R), into = dx * nx + dz * nz;
            boolean wrong = s.who.length == 2 && !s.breaking && !PoolPhysics.legal(s.balls, hit, s.group[s.turn]);
            dotted(g, GameView.project(ox, y, oz, width, height), GameView.project(ox + nx * (.06 + .34 * into), y, oz + nz * (.06 + .34 * into), width, height), wrong ? 0xffff6a5a : 0xffffe08a, 2);
            double tx = dx - nx * into, tz = dz - nz * into;
            dotted(g, e, GameView.project(gx + tx * .22, y, gz + tz * .22, width, height), 0xa0ffffff, 3);
        }
        if (pressed != 0) bar(g, power(), 0, 0);
        spin(g, side, follow, false);
    }
    private static final int[] HUES = {0xffe9b824, 0xff1f4fae, 0xffcf2b25, 0xff5a2d86, 0xffe2701c, 0xff1d7a46, 0xff7e1f27, 0xff141414};

    private void bowling(GuiGraphicsExtractor g, GameTable.State s) {
        int cell = Math.min(26, (width - 100) / 12), name = 62, w = name + cell * 9 + cell * 3 / 2 + 30, x = (width - w) / 2, y = 6;
        for (int i = 0; i < s.who.length; i++) {
            var pins = Arrays.stream(s.pins[i]).boxed().toList();
            var marks = BowlingPhysics.marks(pins);
            var totals = BowlingPhysics.totals(pins);
            int now = s.turn == i ? BowlingPhysics.turn(pins)[0] : -1;
            g.fill(x, y, x + w, y + 24, 0xd0081018);
            g.text(font, fit(font, s.who[i], name - 8), x + 5, y + 8, s.turn == i ? GOLD : TEXT, false);
            for (int f = 0; f < 10; f++) {
                int cx = x + name + f * cell, cw = f == 9 ? cell * 3 / 2 : cell - 1;
                g.fill(cx, y + 1, cx + cw, y + 23, now == f ? 0xff2b4b58 : 0xff1d3540);
                int n = f == 9 ? 3 : 2, bw = cw / n;
                for (int b = 0; b < n; b++) { String m = marks[f * 2 + b]; int bx = cx + b * bw; if (b > 0 || f == 9) g.fill(bx, y + 1, bx + bw - 1, y + 11, 0xff14262f); g.text(font, m, bx + (bw - font.width(m)) / 2, y + 2, m.equals("X") || m.equals("/") ? GOLD : TEXT, false); }
                if (f < totals.size()) { String t = String.valueOf(totals.get(f)); g.text(font, t, cx + (cw - font.width(t)) / 2, y + 13, SUCCESS, false); }
            }
            String t = String.valueOf(s.score[i]);
            g.text(font, t, x + w - 15 - font.width(t) / 2, y + 8, SUCCESS, false);
            y += 26;
        }
        if (!myTurn()) return;
        // the line the ball would take, as far as the arrows and a little beyond
        for (double d = 0; d < 11.8; d += .35) {
            var p = GameView.project(from + Math.tan(angle) * d, .02, -d, width, height);
            if (p != null) { int r = Math.max(1, (int) (p[2] * .012)); g.fill((int) p[0] - r, (int) p[1] - 1, (int) p[0] + r, (int) p[1] + 1, d < 4.8 ? 0xffffe08a : 0x90ffe08a); }
        }
        var ball = GameView.project(from, BowlingPhysics.BALL, .15, width, height);
        if (ball != null) ring(g, ball[0], ball[1], ball[2] * BowlingPhysics.BALL, 0xffffffff);
        if (pressed != 0) bar(g, power(), 0, 0);
        spin(g, spin, 0, true);
    }

    private void batting(GuiGraphicsExtractor g, GameTable.State s, float delta) {
        g.fill(8, 8, 128, 59, 0xc0081018);
        g.text(font, "Lanci: " + s.left, 14, 13, TEXT, false);
        g.text(font, "Macchina: " + BattingPhysics.SPEEDS[s.level] + " km/h", 14, 46, GOLD, false);
        g.text(font, "Punti: " + s.score[0], 14, 24, SUCCESS, false);
        g.text(font, "Più lunga: " + s.thrown + " m", 14, 35, MUTED, false);
        // the strike zone and the sweet part of the bat
        double[] a = GameView.project(-.24, 1.12, 0, width, height), b = GameView.project(.24, .5, 0, width, height);
        if (a != null && b != null) border(g, (int) a[0], (int) a[1], (int) (b[0] - a[0]), (int) (b[1] - a[1]), 0x60ffffff);
        var c = GameView.project(bat[0], bat[1], 0, width, height);
        if (c != null) { int w = (int) (c[2] * .16), h = Math.max(2, (int) (c[2] * .035)); g.fill((int) c[0] - w, (int) c[1] - h, (int) c[0] + w, (int) c[1] + h, 0x4079d6df); border(g, (int) c[0] - w, (int) c[1] - h, w * 2, h * 2, 0xe079d6df); }
        var film = GameFilm.of(table);
        if (film.hit != null && film.hit.kmh() > 0 && film.met(delta) && GameFilm.now(table, delta) - film.hitStart < 2.6) {
            String t = "Lancio a " + (int) Math.round(film.pitch.kmh()) + " km/h";
            int w = font.width(t) + 12;
            g.fill((width - w) / 2, height / 4 + 20, (width + w) / 2, height / 4 + 34, 0xb0081018);
            g.text(font, t, (width - w) / 2 + 6, height / 4 + 23, TEXT, false);
        } else if (film.hit != null && film.hit.outcome() == BattingPhysics.Outcome.STRIKE && film.met(delta) && GameFilm.now(table, delta) - film.hitStart < 2.6) {
            double late = film.hitStart - film.start - BattingPhysics.WINDUP - film.pitch0();
            String t = late < -.04 ? "Troppo presto" : late > .04 ? "Troppo tardi" : "Mira sbagliata";
            g.text(font, t, (width - font.width(t)) / 2, height / 4 + 23, MUTED, true);
        }
    }
    private void darts(GuiGraphicsExtractor g, GameTable.State s) {
        plainScore(g, s, "Frecce: " + s.left);
        if (!myTurn()) return;
        var at = sway();
        var p = GameView.project(at[0], DartRules.HEIGHT + at[1], 0, width, height);
        if (p == null) return;
        int x = (int) p[0], y = (int) p[1], c = pressed == 0 ? 0xffffffff : 0xff49e06a;
        g.fill(x - 7, y, x - 2, y + 1, c); g.fill(x + 3, y, x + 8, y + 1, c); g.fill(x, y - 7, x + 1, y - 2, c); g.fill(x, y + 3, x + 1, y + 8, c); g.fill(x, y, x + 1, y + 1, 0xffff4a3a);
    }
    private void hoop(GuiGraphicsExtractor g, GameTable.State s) {
        long left = Math.clamp((s.until - table.level().getGameTime() + 19) / 20, 0, HoopPhysics.SECONDS);
        plainScore(g, s, "Tempo: " + left);
        bar(g, power(), .53, .12);
        var p = GameView.project(Math.tan(angle) * (HoopPhysics.HOOP_Z + .12), HoopPhysics.HOOP_Y + .3, -HoopPhysics.HOOP_Z, width, height);
        if (p != null) ring(g, p[0], p[1], 5, 0xffffe08a);
    }

    // ---------------------------------------------------------------- for the play-test
    public void choose(int mode, int level) { this.level = level; join(mode); }
    public void play(double... v) { send(GameTable.SHOOT, v); }
    public void hold(double aim, double pull) { angle = aim; pressed = pull <= 0 ? 0 : System.nanoTime() - (long) (pull * 1.35e9); }
    public void strike(double x, double y) { bat = new double[] {x, y}; swing(); }
    public void let() { pressed = 0; }
}
