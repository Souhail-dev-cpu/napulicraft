package dev.napuli;

import java.util.function.IntConsumer;
import net.minecraft.world.phys.Vec3;

/** The five exercises of a basketball team: shots from five spots, slalom, passes to who calls, one against one in defence, shuttle run. */
final class HoopsDrill {
    static final int SHOTS = 0, SLALOM = 1, PASSES = 2, STOPS = 3, SHUTTLE = 4;
    static final int[] TIME = {100 * 20, 14 * 20, 70 * 20, 90 * 20, 34 * 20}, REPS = {10, 10, 10, 5, 10};
    final BasketMatch g; final BasketMatch.Man p; final int what; final IntConsumer done;
    int tries, good, t; private int wait = 40, called = -1, since; private boolean over;
    /** where the ring on the floor is, in the coordinates of the court; null = nowhere */
    Vec3 target;

    HoopsDrill(BasketMatch g, BasketMatch.Man p, int what, IntConsumer done) {
        this.g = g; this.p = p; this.what = what; this.done = done; g.referee = false; g.owner = -1; g.dead = 0; g.poss = p.side;
        for (var m : g.men) m.idle = true;
        if (what == SHOTS) { g.basket = (m, n) -> { if (m == p) rep(n > 0 && near); }; g.missed = () -> { if (g.shooter == g.index(p)) rep(false); }; }
        if (what == STOPS) { g.basket = (m, n) -> rep(false); g.missed = () -> { boolean on = pressed; if (!on) g.say(p, "Stagli addosso!"); rep(on); }; }
        next();
    }
    /** a miss counts as a stop only if he was on the man who shot */
    private boolean pressed;
    private boolean near = true, waiting;
    private Vec3 spot(int i) { double a = Math.toRadians(new int[] {-78, -40, 0, 40, 78}[i / 2 % 5]); return BasketMatch.court(new Vec3(Math.sin(a) * 6, 0, Math.cos(a) * 6), p.side); }
    static Vec3 gate(int i) { return new Vec3(-10.5 + i * 2.3, 0, i % 2 == 0 ? 2 : -2); }
    private static Vec3 line(int i) { return new Vec3(i % 2 == 0 ? 7 : -7, 0, 0); }
    static Vec3 mate(int i) { return new Vec3[] {new Vec3(3, 0, -5.5), new Vec3(5.5, 0, -1.8), new Vec3(5.5, 0, 1.8), new Vec3(3, 0, 5.5)}[i]; }
    /** where it begins */
    Vec3 start() { return switch (what) { case SHOTS -> spot(0); case SLALOM -> new Vec3(-12.5, 0, 0); case PASSES -> new Vec3(-2, 0, 0); case STOPS -> new Vec3(-9, 0, 0); default -> new Vec3(-7, 0, 0); }; }

    private void rep(boolean well) {
        if (over || waiting && what != SLALOM && what != SHUTTLE) return; tries++; if (well) good++; g.say(p, (well ? "Bene! " : "No · ") + good + "/" + tries); waiting = true; wait = what == STOPS ? 50 : 24;
        if (tries >= REPS[what]) end();
    }
    private void end() { if (over) return; over = true; g.owner = g.target = g.shooter = -1; done.accept(what == STOPS ? good * 2 : good); }
    /** the next repetition */
    private void next() {
        waiting = false; near = true; int me = g.index(p);
        switch (what) {
            case SHOTS -> target = spot(tries);
            case SLALOM -> { target = gate(tries); if (g.owner != me) g.take(me); }
            case PASSES -> { called = (called + 1 + g.random.nextInt(3)) % 4; if (called < 0) called = 0; since = t; target = mate(called); g.take(me); var m = g.men[p.side * BasketMatch.EACH + slot(called)]; g.say(m, "Qua!"); g.play(g.index(m), SportAction.Move.CATCH_HIGH); }
            case STOPS -> {
                target = null; var foe = g.guard(p); foe.idle = false; foe.busy = 0; foe.planAt = 0; g.live = false; g.shooter = g.target = -1; g.shot = null;
                var at = new Vec3(-4.5, 0, g.random.nextDouble() * 6 - 3); foe.npc.setPos(g.place.world(at)); foe.at = at; since = t; g.take(g.index(foe));
            }
            default -> target = line(tries);
        }
    }
    /** the four mates are the slots that are not the pupil's */
    private int slot(int i) { return i < p.slot ? i : i + 1; }

    void tick() {
        if (over) return; t++; int me = g.index(p);
        if (t > TIME[what]) { end(); return; }
        if (waiting) { if (--wait <= 0) next(); if (what != SLALOM && what != SHUTTLE) return; }
        double far = target == null ? 9 : Math.hypot(p.at.x - target.x, p.at.z - target.z);
        // nobody else is there to say that a shot has gone wrong
        if ((what == SHOTS || what == STOPS) && g.live && g.touched && g.ball.y < .5) { g.live = false; rep(what == STOPS && pressed); if (over || waiting) return; }
        switch (what) {
            case SHOTS -> { if (g.shot == null) near = far < 1.5; if (g.owner < 0 && !g.live && far < 1.1) g.take(me); if (g.owner == me && g.shot == null && t % 40 == 0 && !near) g.say(p, "Tira dal cerchio"); }
            case SLALOM -> { if (g.owner != me && Math.hypot(g.ball.x - p.at.x, g.ball.z - p.at.z) < 1.6) g.take(me); if (far < .85 && g.owner == me) step(); }
            case PASSES -> {
                if (g.owner >= 0 && g.owner != me) { rep(g.men[g.owner].side == p.side && g.men[g.owner].slot == slot(called)); g.owner = -1; }
                else if (t - since > 75) rep(false);
                for (int i = 0; i < 2; i++) { var d = g.men[(1 - p.side) * BasketMatch.EACH + i]; if (d.npc != null) { g.run(d, new Vec3(1.6 + i, 0, Math.sin((t + i * 47) * .06) * 4.6), .16); g.face(d, p.at.subtract(d.at), 30); } }
            }
            case STOPS -> { if (g.shot != null) pressed = Math.hypot(p.at.x - g.guard(p).at.x, p.at.z - g.guard(p).at.z) < 2.3; if (g.owner == me) rep(true); else if (t - since > 13 * 20 && !g.live) { g.say(p, "Tempo!"); rep(true); } if (waiting) { g.guard(p).idle = true; g.owner = -1; } }
            default -> { if (Math.abs(p.at.x - target.x) < .8) step(); }
        }
    }
    private void step() { tries++; good++; g.say(p, good + "/" + REPS[what]); if (tries >= REPS[what]) end(); else target = what == SLALOM ? gate(tries) : line(tries); }
    int left() { return Math.max(0, (TIME[what] - t + 19) / 20); }
}
