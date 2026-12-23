package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.*;

/** What one table of the games hall is showing: the last shot replayed from its numbers, with its noises. */
final class GameFilm {
    private static final Map<GameTable, GameFilm> ALL = new WeakHashMap<>();
    static GameFilm of(GameTable table) { return ALL.computeIfAbsent(table, GameFilm::new); }

    final GameTable table;
    int seen;
    double start = -1e9;
    GameTable.Shot shot = new GameTable.Shot();
    PoolPhysics.Shot pool;
    BowlingPhysics.Roll roll;
    int after = 1023;
    BattingPhysics.Pitch pitch;
    BattingPhysics.Hit hit;
    double hitStart = -1e9;
    double[] bat = {0, .8}, hands = {-.6, 1.2, .12, -.6, 1.4, .2};
    int batter = -1;
    static GameFilm batter(int id) { for (var f : ALL.values()) if (f.batter == id && !f.table.isRemoved()) return f; return null; }
    record Ball(HoopPhysics.Toss toss, double start) {}
    final List<Ball> balls = new ArrayList<>();
    float[] was = new float[6], is = new float[6];
    private long live;
    private double heard;

    private GameFilm(GameTable table) { this.table = table; }
    static double now(GameTable t, float delta) { return (t.level().getGameTime() + delta) / 20.; }
    /** false from the click until the bat reaches the ball */
    boolean met(float delta) { return hit == null || now(table, delta) >= hitStart; }
    double time(float delta) { return now(table, delta) - start; }

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.level == null || mc.player == null || mc.isPaused()) return;
            for (var t : mc.level.getEntitiesOfClass(GameTable.class, mc.player.getBoundingBox().inflate(48))) of(t).tick();
        });
    }

    void tick() {
        double now = now(table, 0);
        batter = -1;
        var shown = table.shown();
        if (table.kind() == GameTable.Kind.BATTUTA && (shown.phase == GameTable.PLAY || shown.phase == GameTable.SHOT) && shown.ids.length > 0) {
            var p = table.level().getPlayerByUUID(java.util.UUID.fromString(shown.ids[0]));
            if (p != null) { batter = p.getId(); float turn = table.getYRot() + GameTableRenderer.batterTurn(this, 0); if (Math.abs(turn - p.yBodyRot) > 180) p.yBodyRot = turn; p.yBodyRotO = p.yBodyRot; p.yBodyRot = turn; p.yHeadRot = p.yHeadRotO = table.getYRot() + 8; }
        }
        var last = table.last();
        if (last.n != seen) take(last, now);
        long packed = table.live();
        was = is;
        if (packed != live) { live = packed; is = FoosballPhysics.unpack(packed); if (Math.abs(is[1] - was[1]) > .4) was = is; }
        double from = heard, to = now;
        heard = now;
        if (pool != null) for (var s : pool.sounds) if (in(start + s.time(), from, to)) sound(switch (s.kind()) { case 0 -> GameSounds.CUE; case 1 -> GameSounds.BALL; case 2 -> GameSounds.CUSHION; default -> GameSounds.POCKET; }, s.x(), .8, s.z(), s.kind() == 3 ? .7f : .08f + s.force() * .75f, .94f + s.force() * .1f);
        if (roll != null) {
            int knocks = 0;
            for (var s : roll.sounds) if (in(start + s.time(), from, to)) {
                if (s.kind() == 1) { if (s.force() > .3 && Math.abs(s.time() - roll.impact) < .02) sound(Integer.bitCount(shot.standing) > 3 ? GameSounds.PINS : GameSounds.PIN, 0, .3, -BowlingPhysics.LANE, 1.7f, 1); else if (knocks++ < 2) sound(GameSounds.PIN, 0, .3, -BowlingPhysics.LANE, .5f * s.force() + .2f, .9f + s.force() * .3f); }
                else sound(s.kind() == 0 ? GameSounds.ROLL : GameSounds.GUTTER, 0, .1, s.kind() == 0 ? -1.5 : -6, s.kind() == 3 ? .6f : 1.1f, s.kind() == 3 ? .7f : 1);
            }
        }
        for (var b : balls) for (var s : b.toss.sounds) if (in(b.start + s[0], from, to)) sound(s[1] == 3 ? GameSounds.SWISH : s[1] == 2 ? GameSounds.RIM : GameSounds.BOUNCE, 0, 1.8, -1.9, s[1] == 0 ? .35f : .8f, 1);
        balls.removeIf(b -> now - b.start > 3);
        if (pitch != null && in(start + .02, from, to)) sound(GameSounds.MACHINE, 0, 1.4, -13.5, 1.4f, 1);
        if (hit != null && in(hitStart, from, to)) sound(hit.outcome() == BattingPhysics.Outcome.STRIKE ? GameSounds.MISS : GameSounds.BAT, 0, 1, 0, 1.2f, .95f + (float) hit.kmh() / 900);
        if (table.kind() == GameTable.Kind.FRECCETTE && shot.n > 0 && in(start + .34, from, to)) sound(GameSounds.DART, 0, 1.7, 0, .8f, 1);
    }
    private static boolean in(double t, double from, double to) { return t > from && t <= to; }
    private void sound(SoundEvent what, double x, double y, double z, float volume, float pitch) {
        var at = table.toWorld(x, y, z);
        table.level().playLocalSound(at.x, at.y, at.z, what, SoundSource.BLOCKS, volume, pitch, false);
    }

    private void take(GameTable.Shot last, double now) {
        seen = last.n;
        // just played: from now, so nothing is skipped; found on arrival: where it really is
        double begin = now - last.at / 20. < .5 ? now : last.at / 20.;
        if (last.what == 3) {
            pitch = new BattingPhysics.Pitch(last.before[0], last.before[1], last.before[2]);
            swung(last.p[0], last.p[1], last.p[2]);
            shot = last;
            return;
        }
        shot = last; start = begin; heard = Math.min(heard, begin - .001);
        pool = null; roll = null; pitch = null;
        switch (table.kind()) {
            case BILIARDO -> pool = PoolPhysics.play(last.before, last.p[0], last.p[1], last.p[2], last.p[3]);
            case BOWLING -> {
                roll = BowlingPhysics.play(last.standing, last.p[0], last.p[1], last.p[2], last.p[3], last.seed);
                var s = table.shown();
                var pins = new ArrayList<Integer>();
                if (s.turn < s.pins.length) for (int n : s.pins[s.turn]) pins.add(n);
                pins.add(Integer.bitCount(last.standing) - Integer.bitCount(roll.standing));
                after = BowlingPhysics.turn(pins)[1] == 0 || roll.standing == 0 ? 1023 : roll.standing;
            }
            case BATTUTA -> { pitch = new BattingPhysics.Pitch(last.p[0], last.p[1], last.p[2]); hit = null; }
            case CANESTRO -> { if (balls.isEmpty() || now - balls.getLast().start > .1) balls.add(new Ball(HoopPhysics.play(last.p[0], last.p[1]), begin)); }
            default -> {}
        }
    }
    /** the bat of the local player moves at once; the server's answer to the same swing changes nothing */
    void swung(double when, double x, double y) {
        if (pitch == null || hit != null) return;
        hit = BattingPhysics.swing(pitch, when, x, y);
        bat = new double[] {x, y};
        hitStart = start + BattingPhysics.WINDUP + pitch.flight() + when;
        heard = Math.min(heard, hitStart - .001);
    }

    double pitch0() { return pitch == null ? 0 : pitch.flight(); }

    /** ball of the cage in local metres, or null */
    double[] baseball(float delta) {
        if (pitch == null) return null;
        double t = time(delta) - BattingPhysics.WINDUP, T = pitch.flight();
        if (t < 0) return null;
        boolean met = hit != null && hit.kmh() > 0 && now(table, delta) >= Math.max(hitStart, start + BattingPhysics.WINDUP + T);
        if (!met) {
            if (t > T + 3) return null;
            var p = pitch.at(Math.min(t, T * 1.13));
            // past the plate the net catches it
            double late = t - T * 1.13;
            return new double[] {p[0], late > 0 ? Math.max(.04, p[1] - 4.9 * late * late) : p[1], -p[2]};
        }
        double s = now(table, delta) - Math.max(hitStart, start + BattingPhysics.WINDUP + T), v = hit.kmh() / 3.6, up = Math.toRadians(hit.launch()), side = Math.toRadians(hit.spray());
        double vx = v * Math.cos(up) * Math.sin(side), vy = v * Math.sin(up), vz = -v * Math.cos(up) * Math.cos(side), x = pitch.x(), y = pitch.y();
        double wall = Math.min(vx == 0 ? 9 : ((vx > 0 ? 1.9 : -1.9) - x) / vx, Math.min(vz < 0 ? -15.5 / vz : 9, vy > 0 ? (3.8 - y) / vy : vy < 0 ? (.04 - y) / vy : 9));
        if (s < wall) return new double[] {x + vx * s, y + vy * s, vz * s};
        double late = s - wall;
        if (late > 2.5) return null;
        double px = x + vx * wall, py = y + vy * wall, pz = vz * wall;
        return new double[] {px - Math.signum(vx) * Math.min(.5, late * .7), Math.max(.04, py - 4.9 * late * late), pz + (py < .1 ? -Math.min(4, late * 6) : Math.min(.6, late))};
    }
}
