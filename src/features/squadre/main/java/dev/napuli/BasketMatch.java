package dev.napuli;

import dev.napuli.SportAction.Move;
import java.util.function.BiConsumer;
import net.minecraft.core.Direction;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

/**
 * Basketball, five against five on the whole court: twenty-four seconds, two and three points, passes that can be cut, rebounds, help in defence.
 * Coordinates of the court: x along it (side 0 attacks towards +x), y over the ground, z across. The street game of one against one is BasketGame.
 */
final class BasketMatch {
    static final int EACH = 5, POINT = 0, GUARD = 1, WING = 2, POWER = 3, PIVOT = 4;
    static final double HALF = 14, WIDE = 7.5, RING = HALF - 1.575, BALL = BasketGame.BALL, RIM = BasketGame.RIM, RIM_Y = BasketGame.RIM_Y, G = BasketGame.GRAVITY;
    static final int CLOCK = 24 * 20;
    private static final double LATE = 2.5;
    /** the five places outside, seen from the ring: across, away from the board. One is always free: whoever cuts leaves his and comes out into the empty one */
    private static final double[][] OUTSIDE = {{0, 8.4}, {5.9, 5.9}, {-5.9, 5.9}, {6.7, .5}, {-6.7, .5}};

    private static float trait(Man m, java.util.function.ToDoubleFunction<Temper> what) { return m.temper == null ? 0 : (float) what.applyAsDouble(m.temper); }
    /** who has a cool head shoots with a hand in his face as if nobody were there; it weighs more when the match is close and nearly over */
    private float nerve(Man m) { return 1 - trait(m, t -> t.calm) * (clock < 40 * 20 && Math.abs(points[0] - points[1]) <= 4 ? 1 : .4f); }

    static final class Man {
        final int side, slot;
        NapoliResident npc; ServerPlayer player;
        Vec3 at = Vec3.ZERO, motion = Vec3.ZERO, before, spot = Vec3.ZERO;
        boolean idle; int station = -1, cutting; int cold, busy, jump = -99, rest, planAt, tried; boolean drive;
        /** from 0 to 1 */
        float shoot = .5f, handle = .5f, pass = .5f, guard = .5f, legs = .5f;
        int points, shots, made, assists, rebounds, steals, blocks, passes, lost, beaten;
        String said = ""; int saidAt = -99, asks = -999;
        Man(int side, int slot) { this.side = side; this.slot = slot; }
        LivingEntity body() { return player != null ? player : npc; }
        String name() { return player != null ? player.getGameProfile().name() : npc == null ? "" : npc.getName().getString(); }
        void skill(float all) { shoot = handle = pass = guard = legs = all; }
        /** his body and his character; a player brings his own */
        Athletes.Athlete who; float power = .5f, spring = .5f; Temper temper;
        void be(Athletes.Athlete a, float shift) {
            var s = a.skills(); shoot = HallTeam.value(s[0], shift); handle = HallTeam.value(s[1], shift); pass = HallTeam.value(s[2], shift); guard = HallTeam.value(s[3], shift); legs = HallTeam.value(s[4], shift); who = a; power = a.power(); spring = a.spring(); temper = a.temper();
        }
    }

    final NetGame.Place place; final Man[] men = new Man[EACH * 2];
    final RandomSource random = RandomSource.create();
    private final Display.ItemDisplay marker; private final SportBall roll = new SportBall();
    final int[] points = new int[2];
    Vec3 ball = new Vec3(0, BALL, 0), velocity = Vec3.ZERO;
    /** the side that attacks, who has the ball, who shot it, where a pass goes */
    int poss, owner = -1, shooter = -1, target = -1, passer = -1, ticks, held, clock, shotClock = CLOCK, over, dead, inbounder = -1;
    private int passed, cut = -1, assist = -1, assistAt, stopped, possessions, lastHit;
    private int arranged = -99, arrangedFor = -9; private Man big;
    Vec3 line = Vec3.ZERO;
    Move shot; int shotAt, letGo; boolean live, touched, scored, three;
    /** drills switch these off */
    boolean referee = true;
    BiConsumer<Integer, Integer> finished = (a, b) -> {};
    /** who scored, how many: for the drills */
    BiConsumer<Man, Integer> basket = (m, n) -> {};
    Runnable missed = () -> {};
    int cuts, steals, blocks, turnovers, late;

    BasketMatch(ServerLevel city, NetGame.Place place, int length) {
        this.place = place; clock = length;
        for (int i = 0; i < men.length; i++) men[i] = new Man(i / EACH, i % EACH);
        marker = SportBall.create(city, "palla_basket", .2f); marker.setPos(place.world(ball)); city.addFreshEntity(marker);
        poss = random.nextInt(2);
    }
    void close() { marker.discard(); }

    // ---------------------------------------------------------------- the two rings
    static int dir(int side) { return side == 0 ? 1 : -1; }
    /** seen from under the ring that this side attacks: x across, z away from the board */
    static Vec3 hoop(Vec3 v, int side) { return new Vec3(v.z, v.y, RING - dir(side) * v.x); }
    static Vec3 court(Vec3 h, int side) { return new Vec3(dir(side) * (RING - h.z), h.y, h.x); }
    static Vec3 courtWay(Vec3 h, int side) { return new Vec3(-dir(side) * h.z, h.y, h.x); }
    static Vec3 ring(int side) { return new Vec3(dir(side) * RING, 0, 0); }
    static double range(Vec3 at, int side) { return Math.hypot(at.z, RING - dir(side) * at.x); }
    static boolean beyond(Vec3 at, int side) { var h = hoop(at, side); return Math.hypot(h.x, h.z) > 6.75 || Math.abs(h.x) > 6.6; }
    private static Vec3 flat(Vec3 v) { return new Vec3(v.x, 0, v.z); }
    private static double away(Vec3 a, Vec3 b) { return Math.hypot(a.x - b.x, a.z - b.z); }
    private static Vec3 right(Vec3 way) { return new Vec3(-way.z, 0, way.x); }
    private static double path(double t, double... p) { if (t <= p[0]) return p[1]; for (int i = 2; i < p.length; i += 2) if (t <= p[i]) return Mth.lerp((t - p[i - 2]) / (p[i] - p[i - 2]), p[i - 1], p[i + 1]); return p[p.length - 1]; }
    int index(Man m) { return m.side * EACH + m.slot; }
    Man guard(Man m) { return men[(1 - m.side) * EACH + m.slot]; }
    void say(Man m, String what) { m.said = what; m.saidAt = ticks; }
    private void say(int side, String what) { for (var m : men) if (m.side == side) say(m, what); }
    void play(int who, Move move) { SportAction.play(men[who].body(), move, false); }
    private void sound(SoundEvent s, float volume, float pitch) { CityEffects.sound((ServerLevel) marker.level(), null, net.minecraft.core.BlockPos.containing(place.world(ball)), s, SoundSource.PLAYERS, volume, pitch); }
    Vec3 facing(Man m) {
        if (m.player != null) return flat(place.localWay(m.player.getLookAngle())).normalize();
        double a = Math.toRadians(m.npc.getYRot()); return flat(place.localWay(new Vec3(-Math.sin(a), 0, Math.cos(a))));
    }
    /** the nearest rival, in metres */
    double gap(Man m) { double best = 9; for (var o : men) if (o.side != m.side && o.body() != null) best = Math.min(best, away(o.at, m.at)); return best; }

    // ---------------------------------------------------------------- once a tick
    void tick() {
        ticks++;
        for (var m : men) {
            if (m.body() == null) continue;
            m.at = place.local(m.body().position());
            if (m.player != null) { m.motion = m.before == null ? Vec3.ZERO : flat(m.at.subtract(m.before)); m.before = m.at; }
            if (m.busy > 0) m.busy--;
        }
        if (over > 0) { over--; if (ball.y > BALL + .02 || velocity.lengthSqr() > 1e-4) for (int i = 0; i < 8; i++) part(.125); show(); return; }
        if (dead > 0) { if (--dead == 0) inbound(); }
        else if (referee) {
            if (clock > 0) clock--;
            if (clock == 0 && !(live && !scored) && shot == null) { end(); return; }
            if (owner >= 0 && shot == null && --shotClock <= 0) { late++; for (var m : men) if (m.cold > 0) m.cold--; men[owner].cold = 4; say(poss, "Ventiquattro secondi!"); turnover(1 - poss, ball); }
        }
        for (var m : men) if (m.npc != null && !m.idle) think(m);
        if (dead > 0) hold(); else if (owner >= 0) carry(); else if (target >= 0) passing(); else fly();
        show();
    }
    private void show() { roll.move(marker, place.world(ball), BALL); }
    private void hold() { if (inbounder >= 0 && dead < 12) { var m = men[inbounder]; ball = m.at.add(facing(m).scale(.4)).add(0, 1.1, 0); } }

    // ---------------------------------------------------------------- dead ball
    void turnover(int side, Vec3 where) {
        owner = shooter = target = -1; shot = null; live = false; velocity = Vec3.ZERO; poss = side; dead = 34; turnovers++; possessions++; shotClock = CLOCK;
        // from the nearest line
        double x = Math.clamp(where.x, -HALF + .6, HALF - .6), z = Math.clamp(where.z, -WIDE + .4, WIDE - .4);
        line = Math.abs(where.x) > HALF - 1 ? new Vec3(Math.signum(where.x) * (HALF - .4), 0, z) : new Vec3(x, 0, Math.signum(z == 0 ? 1 : z) * (WIDE - .3));
        call();
    }
    /** the nearest resident goes and gets it; a player only when there is nobody else */
    private void call() {
        inbounder = -1; double best = 1e9;
        for (var m : men) if (m.side == poss && m.body() != null) { double d = away(m.at, line) + (m.player != null ? 60 : 0) + (m.slot == PIVOT ? 3 : 0); if (d < best) { best = d; inbounder = index(m); } }
        if (inbounder < 0) dead = 1;
    }
    private void inbound() { if (inbounder >= 0) { take(inbounder); inbounder = -1; } else { ball = new Vec3(0, BALL, 0); velocity = Vec3.ZERO; } }
    void start() { dead = 40; line = new Vec3(-dir(poss) * .6, 0, 0); call(); }

    void take(int who) {
        var m = men[who];
        if (m.side != poss) { poss = m.side; possessions++; shotClock = CLOCK; }
        else if (live || touched && shooter >= 0) shotClock = Math.max(shotClock, 14 * 20);
        owner = who; held = 0; shot = null; live = false; shooter = target = -1; stopped = 0; cut = -1; velocity = Vec3.ZERO; m.drive = false; m.planAt = 0;
        if (m.player != null) say(m, "Palla a te!");
    }

    // ---------------------------------------------------------------- the ball in the hands
    private void carry() {
        var m = men[owner]; held++;
        if (Math.abs(m.at.x) > HALF + .5 || Math.abs(m.at.z) > WIDE + .5) { if (held > 14 || m.player != null && held > 30) { say(m, "Fuori!"); m.lost++; turnover(1 - m.side, m.at); return; } }
        var way = facing(m); var right = right(way);
        if (shot != null) { shooting(m, way, right); return; }
        stopped = m.motion.horizontalDistance() > .02 ? 0 : stopped + 1;
        if (stopped > 14) { ball = m.at.add(way.scale(.42)).add(0, 1.12, 0); if (ticks % 10 == 0 && m.busy == 0) play(owner, Move.HOLD_BALL); return; }
        int beat = held % 10; if (beat == 1) play(owner, Move.DRIBBLE);
        double p = Mth.positiveModulo((beat - 1 + LATE - 3) / 10., 1), q = Math.abs(1 - 2 * p);
        if (beat == 8) sound(GameSounds.BOUNCE, .4f, .95f + random.nextFloat() * .1f);
        ball = m.at.add(way.scale(.42)).add(right.scale(.34)).add(m.motion.scale(1.5)).with(Direction.Axis.Y, m.at.y + BALL + .62 * q * (2 - q));
    }

    // ---------------------------------------------------------------- passes
    /** the mate one looks at; a resident passes to whoever it wants */
    boolean pass(int who) {
        var m = men[who]; if (owner != who || shot != null || m.busy > 4) return false;
        var way = facing(m); int best = -1; double most = .35;
        for (var o : men) if (o != m && o.side == m.side && o.body() != null) { var d = flat(o.at.subtract(m.at)); double a = d.normalize().dot(way) - d.horizontalDistance() * .012; if (a > most) { most = a; best = index(o); } }
        if (best < 0) { say(m, "Nessuno da quella parte"); return false; }
        pass(who, best); return true;
    }
    private void pass(int who, int to) {
        var m = men[who]; var o = men[to];
        play(who, Move.CHEST_PASS); m.busy = 10; m.passes++; if (m.npc != null && range(m.at, m.side) < 10 && random.nextFloat() < .34f) cutNow(m); passer = who; target = to; owner = -1; shot = null; passed = ticks; cut = -1; assist = who; assistAt = ticks;
        var from = m.at.add(facing(m).scale(.4)).add(0, 1.35, 0); ball = from;
        double t = Math.max(4, away(from, o.at) / .62); lead = o.at.add(o.motion.scale(Math.min(t, 8) * .8)).add(0, 1.3, 0); arrive = t; origin = from;
        sound(SoundEvents.WOOL.hitSound().orElseThrow().value(), .6f, 1.2f);
    }
    private Vec3 lead = Vec3.ZERO, origin = Vec3.ZERO; private double arrive;
    private void passing() {
        var o = men[target]; double t = (ticks - passed) / arrive;
        // it bends a little after who runs
        lead = lead.lerp(new Vec3(o.at.x, 1.3, o.at.z), .22);
        ball = origin.lerp(lead, Math.min(1, t)).add(0, Math.sin(Math.PI * Math.min(1, t)) * arrive * .022, 0);
        for (var d : men) if (d.side != o.side && d.body() != null && d.busy < 8 && index(d) != cut && t > .12 && t < .97) {
            double far = away(d.at, ball); if (far > .75) continue;
            cut = index(d); float odds = .16f + .4f * d.guard - .22f * men[passer].pass + (d.player != null ? .15f : 0);
            if (random.nextFloat() < odds) { cuts++; steals++; d.steals++; men[passer].lost++; play(index(d), Move.STEAL); say(d, "Intercettata!"); say(men[passer], "Intercettata…"); target = -1; assist = -1; take(index(d)); return; }
        }
        if (t < 1) return;
        if (away(o.at, ball) < 1.35) { int to = target; play(to, Move.HOLD_BALL); take(to); return; }
        target = -1; velocity = lead.subtract(origin).normalize().scale(.3); touched = true; shooter = -1;
    }

    // ---------------------------------------------------------------- shots
    boolean shoot(int who) {
        var m = men[who]; if (owner != who || shot != null || over > 0 || dead > 0 || m.busy > 0) return false;
        double d = range(m.at, m.side); var towards = flat(ring(m.side).subtract(m.at)).normalize();
        boolean drives = m.motion.horizontalDistance() > .1 && m.motion.normalize().dot(towards) > .5 && RING - dir(m.side) * m.at.x > -.2;
        shot = drives && d < 2.6 && m.motion.horizontalDistance() > .19 && d > .7 && random.nextFloat() < (m.player != null ? .4f + m.legs * .6f : m.legs * .7f - .1f) ? Move.DUNK : drives && d < 3.8 || d < 1.3 ? Move.LAYUP : Move.JUMP_SHOT;
        shotAt = ticks; letGo = -1; three = beyond(m.at, m.side); play(who, shot); m.busy = shot.ticks - 4;
        if (m.player != null) {
            double run = shot == Move.JUMP_SHOT ? 0 : Math.max(0, d - .75) / (shot.contact + 2); var push = place.way(towards.scale(run));
            m.player.setDeltaMovement(push.x, 0, push.z); m.player.syncVelocity = true;
        }
        return true;
    }
    void release(int who) { if (owner == who && shot == Move.JUMP_SHOT && letGo < 0) letGo = ticks - shotAt; }
    private void shooting(Man m, Vec3 way, Vec3 right) {
        int t = ticks - shotAt, contact = shot.contact; var towards = flat(ring(m.side).subtract(m.at)).normalize();
        if (m.npc != null) { face(m, towards, 26); if (shot != Move.JUMP_SHOT) step(m, towards.scale(Math.max(0, range(m.at, m.side) - (shot == Move.DUNK ? .55 : .75)) / Math.max(1, contact + 1 - t))); }
        else if (t == (shot == Move.JUMP_SHOT ? 5 : 4)) { var v = m.player.getDeltaMovement(); m.player.setDeltaMovement(v.x, shot == Move.DUNK ? .52 : .42, v.z); m.player.syncVelocity = true; }
        double g = t + LATE, high, ahead, rise;
        switch (shot) {
            case DUNK -> { high = path(g, 0, 1.05, 3.5, .8, 8, 2.35, 10, 2.2); ahead = path(g, 3.5, .35, 8, .2, 10, .55); rise = path(g, 3.5, -.2, 8, 1.02); }
            case LAYUP -> { high = path(g, 0, 1.05, 6, 1.1, 10, 2.2); ahead = path(g, 0, .42, 10, .28); rise = path(g, 6, -.15, 10, .62); }
            default -> { high = path(g, 0, 1.08, 3, .95, 6, 1.9, 9, 2.25); ahead = path(g, 0, .42, 6, .3, 9, .28); rise = path(g, 3, -.15, 6, .12, 9, .5); }
        }
        ball = m.at.add(way.scale(ahead)).add(right.scale(shot == Move.JUMP_SHOT ? .06 : .16)).add(0, high + (m.npc != null ? rise : 0), 0);
        if (shot == Move.JUMP_SHOT) {
            if (m.player != null ? letGo < 0 && t < contact + 5 || letGo >= 0 && t < Math.max(contact - 3, letGo) : t < contact) return;
            loose(m, m.player == null ? 0 : letGo < 0 ? contact + 6 : letGo);
        } else if (t >= contact) {
            m.shots++; double close = Math.max(0, 1.6 - gap(m));
            if (shot == Move.DUNK) { ball = ring(m.side).add(0, RIM_Y + .16, 0); velocity = new Vec3(0, -.42, 0); sound(GameSounds.RIM, 1, .8f); }
            else {
                var h = hoop(ball, m.side); double e = (.065 - .045 * m.shoot) + close * .045 * Math.clamp(1 + (guard(m).power - m.power) * .9, .4, 1.6) * nerve(m), flight = 9;
                velocity = courtWay(new Vec3((-h.x + random.nextGaussian() * e) / flight, (RIM_Y + .12 - h.y) / flight + G * (flight + 1) / 2 + .01, (-h.z + random.nextGaussian() * e) / flight), m.side);
            }
            away();
        }
    }
    private void away() { shooter = owner; owner = -1; live = true; touched = false; scored = false; shot = null; }
    private void loose(Man m, int when) {
        m.shots++; var h = hoop(ball, m.side); double d = Math.hypot(h.x, h.z);
        var by = guard(m); double close = Math.max(0, 1.8 - gap(m)); boolean up = by.body() != null && ticks - by.jump < 12;
        double off = m.player == null ? 0 : when - BasketGame.BEST;
        double spread = (m.player == null ? .023 - .017 * m.shoot + d * .0008 : (Math.abs(off) <= 1 ? .003 + d * .0004 : .012 + d * .001) + (1 - m.shoot) * .009) + close * .012 * (up ? 1.8 : 1) * nerve(m);
        double error = random.nextGaussian() * spread + (Math.abs(off) <= 1 ? 0 : Math.signum(off) * (Math.abs(off) - 1) * .017);
        velocity = courtWay(BasketGame.aim(h, .9 + Math.max(0, 3 - d) * .06).scale(1 + error).yRot((float) (random.nextGaussian() * spread * .55)), m.side);
        if (m.player != null) say(m, Math.abs(off) <= 1 ? "Rilascio perfetto" : off < 0 ? "Troppo presto" : "Troppo tardi");
        away();
    }

    // ---------------------------------------------------------------- the ball in the air
    private void fly() {
        for (int i = 0; i < 8; i++) if (part(.125)) break;
        if (dead > 0 || owner >= 0) return;
        if (live) for (var m : men) if (shooter >= 0 && m.side != men[shooter].side && m.body() != null && blocked(m)) return;
        if (!live || touched || ball.y < 2.4 && velocity.y < 0) catching();
        if (owner < 0 && (Math.abs(ball.z) > WIDE + .3 || Math.abs(ball.x) > HALF + .3) && ball.y < 3 && !scored) {
            int last = shooter >= 0 ? men[shooter].side : poss; if (live && !touched && ball.y > .4) return;
            if (live) missed.run(); if (referee) turnover(1 - last, ball); else { live = false; velocity = Vec3.ZERO; }
        }
    }
    private boolean part(double dt) {
        double was = ball.y; velocity = velocity.add(0, -G * dt, 0); ball = ball.add(velocity.scale(dt));
        int side = ball.x > 0 ? 0 : 1; var b = hoop(ball, side); var v = new Vec3(velocity.z, velocity.y, -dir(side) * velocity.x); boolean changed = false; double z = BasketGame.BOARD_Z;
        if (b.y > 2.86 - BALL * .5 && b.y < 3.94 + BALL * .5 && Math.abs(b.x) < .92 + BALL * .5) {
            if (v.z < 0 && b.z - BALL < z && b.z > z - .3) { b = new Vec3(b.x, b.y, z + BALL); v = v.multiply(.92, .95, -.62); hit(.7f, .6f); changed = true; }
            else if (v.z > 0 && b.z + BALL > z - .06 && b.z < z) { b = new Vec3(b.x, b.y, z - .06 - BALL); v = v.multiply(.9, .9, -.5); changed = true; }
        }
        double far = Math.hypot(b.x, b.z);
        if (far > 1e-6) {
            var e = b.subtract(b.x / far * RIM, RIM_Y, b.z / far * RIM); double d = e.length(), r = BALL * .8;
            if (d < r && d > 1e-6) { e = e.scale(1 / d); double into = v.dot(e); b = b.add(e.scale(r - d)); if (into < 0) { v = v.subtract(e.scale(1.5 * into)); if (into < -.05) hit(.8f, 1); touched = true; } changed = true; }
        }
        if (was >= RIM_Y && b.y < RIM_Y && far < RIM && live && !scored && shooter >= 0 && side == men[shooter].side) { v = v.multiply(.15, .5, .15); ball = court(b, side); velocity = courtWay(v, side); score(); return dead > 0; }
        if (changed) { ball = court(b, side); velocity = courtWay(v, side); }
        if (ball.y < BALL) {
            ball = new Vec3(ball.x, BALL, ball.z);
            if (velocity.y < -.06) { if (velocity.y < -.12) sound(GameSounds.BOUNCE, .7f, .9f); velocity = velocity.multiply(.86, -.66, .86); } else velocity = velocity.multiply(.985, 0, .985);
            if (live && !scored && !touched) touched = true;
        }
        return owner >= 0;
    }
    private void hit(float volume, float pitch) { touched = true; if (ticks != lastHit) sound(GameSounds.RIM, volume, pitch); lastHit = ticks; }
    private void score() {
        scored = true; live = false; sound(GameSounds.SWISH, 1, 1);
        var m = men[shooter]; int worth = three ? 3 : 2; m.points += worth; m.made++; points[m.side] += worth;
        say(m, three ? "Da tre!" : "Canestro!");
        if (assist >= 0 && assist != shooter && men[assist].side == m.side && ticks - assistAt < 130) { men[assist].assists++; say(men[assist], "Assist!"); }
        assist = -1; basket.accept(m, worth);
        if (referee) { int side = 1 - m.side; poss = side; possessions++; shotClock = CLOCK; owner = target = -1; shooter = -1; dead = 46; line = new Vec3(dir(m.side) * (HALF - .3), 0, 1.6); call(); }
    }
    private void catching() {
        int best = -1; double near = 1.1;
        for (var m : men) {
            if (m.body() == null || index(m) == shooter && !touched) continue;
            double d = away(ball, m.at), reach = ticks - m.jump < 12 ? 3 : 2.3; if (ball.y - m.at.y > reach || scored && ball.y > 1.4) continue;
            d -= m.legs * .08 + m.spring * .1 + m.power * .06 + (m.slot >= POWER ? .12 : 0); if (d < near) { near = d; best = index(m); }
        }
        if (best < 0) return;
        if (live) { missed.run(); men[best].rebounds++; say(men[best], "Rimbalzo!"); }
        if (ball.y > 1.7) { play(best, Move.CATCH_HIGH); men[best].busy = 8; }
        take(best); assist = -1;
    }

    // ---------------------------------------------------------------- defence
    boolean jump(int who) {
        var m = men[who]; if (owner == who || m.busy > 0 || over > 0) return false;
        m.jump = ticks; m.busy = 14; play(who, Move.BLOCK);
        if (m.player != null && m.player.onGround()) { var v = m.player.getDeltaMovement(); m.player.setDeltaMovement(v.x, .42, v.z); m.player.syncVelocity = true; }
        return true;
    }
    private boolean blocked(Man m) {
        int t = ticks - m.jump; if (t < 3 || t > 11 || touched || velocity.y < -.05) return false;
        double top = m.player != null ? m.at.y + 2.35 : 2.3 + (.37 + .16 * m.legs + .3 * m.spring) * Math.sin(Math.PI * Math.clamp((t - 2) / 10., 0, 1)); var hand = m.at.add(facing(m).scale(.3));
        if (away(ball, hand) > .55 || ball.y > top + .25 || ball.y < 1.4) return false;
        blocks++; m.blocks++; say(m, "STOPPATA!"); say(men[shooter], "Stoppato!");
        velocity = flat(ball.subtract(m.at)).normalize().scale(.16 + random.nextDouble() * .12).add((random.nextDouble() - .5) * .12, .06, 0); touched = true; live = false; missed.run();
        sound(SoundEvents.WOOL.hitSound().orElseThrow().value(), 1, .8f); return true;
    }
    boolean steal(int who) {
        var m = men[who]; if (owner < 0 || men[owner].side == m.side || m.busy > 0 || over > 0 || shot != null || dead > 0) return false;
        m.busy = 22; play(who, Move.STEAL); var h = men[owner];
        double d = away(ball, m.at); if (d > 1.35 || facing(m).dot(flat(ball.subtract(m.at)).normalize()) < .2) return false;
        double odds = (stopped > 14 ? .12 : ball.y < .6 ? .42 : .24) * (.7 + .8 * m.guard) * (1.35 - .7 * h.handle) * Math.clamp(1 + (m.power - h.power) * .3, .8, 1.2); if (h.busy > 0) odds *= .4;
        if (random.nextDouble() > odds) { m.beaten++; return false; }
        steals++; m.steals++; h.lost++; say(m, "Palla rubata!"); say(h, "Te l'hanno rubata"); take(who); return true;
    }
    boolean feint(int who) {
        var m = men[who]; if (owner != who || shot != null || m.busy > 0 || over > 0) return false;
        m.busy = 8; stopped = 20; play(who, Move.CHEST_PASS); var g = guard(m);
        if (g.npc != null && away(g.at, m.at) < 2.2 && random.nextFloat() < .5f) jump(index(g)); return true;
    }
    /** without the ball: call for it */
    void ask(int who) { var m = men[who]; if (owner != who && poss == m.side && ticks - m.asks > 30) { m.asks = ticks; say(m, "Chiami palla"); } }

    // ---------------------------------------------------------------- the residents
    void face(Man m, Vec3 way, float most) {
        if (way.horizontalDistanceSqr() < 1e-4) return; var w = place.way(way); float yaw = (float) Math.toDegrees(Math.atan2(-w.x, w.z));
        m.npc.setYRot(m.npc.getYRot() + Math.clamp(Mth.wrapDegrees(yaw - m.npc.getYRot()), -most, most)); m.npc.setYBodyRot(m.npc.getYRot()); m.npc.setYHeadRot(m.npc.getYRot());
    }
    private void step(Man m, Vec3 motion) {
        m.motion = motion; var to = m.at.add(motion);
        for (var o : men) if (o != m && o.body() != null) { var gap = flat(to.subtract(o.at)); double d = gap.horizontalDistance(); if (d < .85) to = to.add(d < .01 ? new Vec3(.08, 0, 0) : gap.scale((.85 - d) * .5 / d)); }
        to = new Vec3(Math.clamp(to.x, -HALF - .2, HALF + .2), 0, Math.clamp(to.z, -WIDE - .1, WIDE + .1)); m.npc.setPos(place.world(to)); m.at = to;
    }
    void run(Man m, Vec3 to, double speed) {
        var d = flat(to.subtract(m.at)); double far = d.horizontalDistance();
        step(m, m.motion.lerp(far < .08 ? Vec3.ZERO : d.normalize().scale(Math.min(speed * (.92 + .16 * m.legs), far * .3)), .3));
    }
    private void think(Man m) {
        int i = index(m);
        if (owner == i) { if (shot == null) attack(m, i); return; }
        if (m.busy > 6) { step(m, m.motion.scale(.8)); return; }
        if (dead > 0) {
            if (i == inbounder) { run(m, line, .27); face(m, dead < 12 ? new Vec3(-line.x, 0, -line.z) : m.motion, 30); return; }
        } else if (target == i) { run(m, lead, .22); face(m, flat(ball.subtract(m.at)), 40); return; }
        else if (owner < 0 && target < 0) {
            boolean up = live && !touched; int from = shooter >= 0 ? men[shooter].side : poss; boolean attacks = m.side == from;
            // under the ring one attacker and two defenders, one on each side of it; once it is loose the nearest of each team
            var to = up ? court(new Vec3((attacks ? 1.7 : m.slot % 2 == 0 ? 1.2 : -1.2) * (attacks && m.at.z * (ball.z) > 0 ? -1 : 1), 0, attacks ? 2.6 : 1.5), from) : ball.add(velocity.scale(5));
            int closer = 0; for (var o : men) if (o != m && o.side == m.side && o.body() != null && index(o) != shooter && away(o.at, to) - (up && o.slot >= POWER ? 2 : 0) < away(m.at, to) - (up && m.slot >= POWER ? 2 : 0)) closer++;
            if (i != shooter && closer < (up && !attacks ? 2 : 1) && away(m.at, to) < 9) {
                run(m, to, .25); face(m, flat(ball.subtract(m.at)), 30);
                if (touched && ball.y > 2.2 && ball.y < 3.2 && velocity.y < 0 && m.busy == 0 && away(ball, m.at) < .95 && random.nextFloat() < .5f) jump(i);
                return;
            }
            // the others hold their place: outside if they attack, between their man and the ring if they defend; the point goes back
            if (attacks) { var home = m.slot == POINT ? new Vec3(0, 0, 10.5) : m.station >= 0 ? new Vec3(OUTSIDE[m.station][0], 0, OUTSIDE[m.station][1]) : hoop(m.at, m.side); run(m, apart(m, court(home, m.side)), .17); face(m, flat(ball.subtract(m.at)), 24); }
            else { var g = guard(m); var ring = ring(from); double d = Math.max(.6, away(g.at, ring)); run(m, apart(m, g.at.lerp(ring, Math.min(.8, 1.5 / d))), .19); face(m, flat(ball.subtract(m.at)), 24); }
            return;
        }
        if (poss == m.side) support(m, i); else defend(m, i);
    }
    /** who has the ball, or is about to have it */
    private Man holder(int side) { int k = owner >= 0 ? owner : target >= 0 ? target : inbounder; return k >= 0 && men[k].side == side ? men[k] : null; }
    private void cutNow(Man m) { for (var o : men) if (o.side == m.side && o.cutting > ticks) return; m.cutting = ticks + 46; m.station = -1; m.spot = court(new Vec3(m.at.z > 0 ? .9 : -.9, 0, 1.1), m.side); }
    /** four outside and one inside: each to the nearest free place, never two in the same. The one with the ball holds his own, and so does a player wherever he stands */
    private void arrange(int side) {
        arranged = ticks; var h = holder(side); arrangedFor = h == null ? -1 : index(h); big = null;
        for (int s = EACH - 1; s >= 0; s--) { var m = men[side * EACH + s]; if (m != h && m.npc != null && !m.idle) { big = m; break; } }
        var free = new java.util.ArrayList<Integer>(); for (int k = 0; k < OUTSIDE.length; k++) free.add(k);
        for (var m : men) if (m.side == side && m.body() != null && (m == h || m.player != null)) {
            var p = hoop(m.at, side); if (p.z > 10) p = new Vec3(0, 0, 8.4); int near = -1; double best = m == h ? 99 : 3.4;
            for (int k : free) { double d = Math.hypot(p.x - OUTSIDE[k][0], p.z - OUTSIDE[k][1]); if (d < best) { best = d; near = k; } }
            if (near >= 0) { free.remove((Integer) near); m.station = near; } else m.station = -1;
        }
        var left = new java.util.ArrayList<Man>(); for (var m : men) if (m.side == side && m.npc != null && !m.idle && m != h && m != big && m.cutting <= ticks) left.add(m);
        if (big != null) big.station = -1;
        // all the ways to share the places out are few: the shortest run wins, and nobody moves without a reason
        int[] now = new int[left.size()], best = new int[left.size()]; share(left, free, 0, now, best, new double[] {1e9}, 0, h);
        for (int k = 0; k < left.size(); k++) left.get(k).station = best[k];
    }
    private void share(java.util.List<Man> who, java.util.List<Integer> free, int k, int[] now, int[] best, double[] least, double sum, Man h) {
        if (sum >= least[0]) return; if (k == who.size()) { least[0] = sum; System.arraycopy(now, 0, best, 0, now.length); return; }
        var m = who.get(k); var p = hoop(m.at, m.side); var b = h == null ? new Vec3(0, 0, 20) : hoop(h.at, m.side);
        for (int f : java.util.List.copyOf(free)) {
            double d = Math.hypot(p.x - OUTSIDE[f][0], p.z - OUTSIDE[f][1]) - (m.station == f ? 2.5 : 0) + Math.max(0, 4.6 - Math.hypot(b.x - OUTSIDE[f][0], b.z - OUTSIDE[f][1])) * 2;
            now[k] = f; free.remove((Integer) f); share(who, free, k + 1, now, best, least, sum + 4 + d, h); free.add(f);
        }
    }
    /** the same place, moved a little away from the mates who stand too near it */
    private Vec3 apart(Man m, Vec3 to) {
        var push = Vec3.ZERO; for (var o : men) if (o != m && o.side == m.side && o.body() != null) { var d = flat(m.at.subtract(o.at)); double l = d.horizontalDistance(); if (l > .05 && l < 2.8) push = push.add(d.scale((2.8 - l) / l)); }
        return to.add(push.scale(.8));
    }
    private void support(Man m, int i) {
        var h = holder(m.side); if (ticks - arranged > 24 || arrangedFor != (h == null ? -1 : index(h))) arrange(m.side);
        var ball = h == null ? hoop(this.ball, m.side) : hoop(h.at, m.side); var me = hoop(m.at, m.side); Vec3 to; double speed = .185;
        if (m.cutting > ticks) { to = hoop(m.spot, m.side); speed = .235; if (away(m.at, m.spot) < .7) { m.cutting = 0; arrange(m.side); } }
        else if (m == big) {
            // under the ring on the side without the ball; when nobody drives he comes up to the elbow now and then
            double far = Math.abs(ball.x) < 1.2 ? (m.spot.z * 1 > 0 ? 1 : -1) : -Math.signum(ball.x); boolean high = ball.z > 5 && (h == null || !h.drive) && (ticks / 90 + m.side) % 3 == 0;
            to = high ? new Vec3(far * 2.6, 0, 4.9) : new Vec3(far * 3.1, 0, 1.1); m.spot = court(to, m.side);
        } else if (m.station >= 0) {
            to = new Vec3(OUTSIDE[m.station][0], 0, OUTSIDE[m.station][1]);
            // now and then behind a defender who looks at the ball
            if (owner >= 0 && ball.z < 9.5 && away(m.at, court(to, m.side)) < 1 && random.nextFloat() < .0035f) cutNow(m);
        } else to = new Vec3(me.x, 0, Math.min(me.z, 8));
        // in the open court each keeps his lane: first wide, then down
        if (me.z > to.z + 4) { to = new Vec3(to.x, 0, me.z - 3.5); speed = .255; }
        var c = court(to, m.side); if (m.cutting <= ticks) c = apart(m, c); double far = away(c, m.at);
        run(m, c, speed); face(m, far > 1.6 ? m.motion : flat(this.ball.subtract(m.at)), 24);
    }
    private void defend(Man m, int i) {
        var g = guard(m); if (g.body() == null) { run(m, court(new Vec3(0, 0, 2.5), g.side), .2); return; }
        var ring = ring(g.side); double d = away(g.at, ring); boolean has = owner == index(g), helps = false; Vec3 to;
        if (has) to = g.at.lerp(ring, Math.min(.85, Math.clamp(d * .2, 1.0, 1.7) / Math.max(.6, d)));
        else {
            // one pass away: on the line of the pass, a step off; farther: a step or two towards the ring, never all in the paint
            var from = owner >= 0 ? men[owner].at : flat(ball); double pass = away(from, g.at); var in = flat(ring.subtract(g.at)).normalize(); var on = flat(from.subtract(g.at)).normalize();
            double sag = d < 3.5 ? .7 : pass < 7 ? 1.1 : Math.min(2.5, 1.1 + (pass - 7) * .3); to = g.at.add(in.scale(Math.min(sag, d * .7))).add(on.scale(pass < 7 ? .3 : .7));
            if (owner >= 0 && men[owner].side == g.side) { // help: the ball comes through and nobody is in front of it
                var h = men[owner]; double r = range(h.at, h.side); if (r < 4.6 && away(guard(h).at, h.at) > 1.7 && nearestHelp(h) == i) { to = h.at.lerp(ring(h.side), .4); helps = true; }
            }
            if (!helps && d > 3.5) to = apart(m, to);
        }
        run(m, to, has ? .215 + .025 * m.guard + .012 * trait(m, t -> t.press) : away(to, m.at) > 5 ? .26 : .22); face(m, flat((has ? g.at : ball).subtract(m.at)), 30);
        if (dead > 0) return;
        if (has && away(m.at, g.at) < 3 && ticks % 14 == i % 14 && m.busy == 0) play(i, Move.DEFEND);
        double near = away(ball, m.at);
        if (shot != null && m.busy == 0 && owner >= 0 && men[owner].side != m.side) { int t = ticks - shotAt; if (near < 1.8 && t == (shot == Move.JUMP_SHOT ? 4 : 3) && random.nextFloat() < .15f + .35f * m.guard) jump(i); }
        else if (has && m.busy == 0 && m.rest < ticks && near < 1.2 && random.nextFloat() < (.008f + .014f * m.guard) * (1 + trait(m, t -> t.press))) { m.rest = ticks + 90; steal(i); }
    }
    private int nearestHelp(Man h) { int best = -1; double near = 9; for (var o : men) if (o.side != h.side && o.slot != h.slot && o.body() != null) { double d = away(o.at, h.at.lerp(ring(h.side), .5)); if (d < near) { near = d; best = index(o); } } return best; }
    /** how many points a shot from here is worth */
    private double worth(Man m, Vec3 at, double gap) {
        double d = range(at, m.side); boolean far = beyond(at, m.side); double p = d < 1.8 ? .66 : d < 4 ? .48 : far ? d > 8.2 ? .16 : .36 : .41;
        return p * (.62 + .7 * m.shoot) * Math.clamp(.5 + gap * .3, .5, 1.1) * (far ? 3 : 2);
    }
    /** nobody stands on the way of the ball */
    private double lane(Vec3 from, Vec3 to, int side) {
        double worst = 9; var d = flat(to.subtract(from)); double l = Math.max(.1, d.horizontalDistance());
        for (var o : men) if (o.side != side && o.body() != null) { var r = flat(o.at.subtract(from)); double k = (r.x * d.x + r.z * d.z) / (l * l); if (k < .08 || k > .95) continue; worst = Math.min(worst, away(from.add(d.scale(k)), o.at)); }
        return worst;
    }
    private void attack(Man m, int i) {
        if (m.busy > 6) return;
        var ring = ring(m.side); var ahead = flat(ring.subtract(m.at)).normalize(); double d = range(m.at, m.side), gap = gap(m); var h = hoop(m.at, m.side); var g = guard(m);
        double left = referee ? Math.min(shotClock, Math.max(20, clock)) / (double) CLOCK : .6; if (left < .12) left = .12;
        if (held > 8 && held % 5 == 0 && m.busy == 0) {
            double mine = worth(m, m.at, gap) * (1 + trait(m, t -> t.shoot)), need = Mth.lerp(left, .45, 1.12); if (d > 9.5) mine = 0;
            int to = -1; double most = -9;
            for (var o : men) if (o != m && o.side == m.side && o.body() != null) {
                double far = away(o.at, m.at); if (far < 2.2 || far > 17) continue; double free = lane(m.at, o.at, m.side); if (free < .7) continue;
                double v = worth(o, o.at, gap(o)) * Math.min(1, .5 + free * .3) - far * .012; if (range(o.at, o.side) > 9.5) v = h.z > 12 && (m.slot >= POWER && o.slot <= GUARD) ? 1.3 : .2;
                if (o.player != null) v += o.cold > 0 && ticks - o.asks >= 60 ? -.3 : ticks - o.asks < 60 ? 2.5 : possessions % 2 == 0 ? .55 : .2;
                if (v > most) { most = v; to = index(o); }
            }
            if (mine >= need || left <= .13 && d < 9.5) { shoot(i); if (shot != null) return; }
            if (to >= 0 && (most > mine + .16 - trait(m, t -> t.pass) * .5 && random.nextFloat() < .22f + .3f * m.pass + trait(m, t -> t.pass) || most > 2.4) && (h.z < 10.5 || most >= 1.3)) { face(m, flat(men[to].at.subtract(m.at)), 180); pass(i, to); return; }
        }
        if (h.z > 9.2) { // bring it up, around who presses
            var way = new Vec3(dir(m.side), 0, Math.clamp(-m.at.z * .12, -.6, .6)); if (gap < 1.9 && flat(g.at.subtract(m.at)).normalize().dot(way) > .3) way = way.add(right(way).scale((i + possessions) % 2 == 0 ? .9 : -.9));
            run(m, m.at.add(way.normalize().scale(3)), .215); face(m, m.motion, 24); return;
        }
        if (m.planAt < ticks) {
            m.drive = lane(m.at, ring, m.side) > .8 || random.nextFloat() < .35f + .2f * m.handle + trait(m, t -> t.shoot) + (m.power - .5f) * .15f; m.planAt = ticks + 34 + random.nextInt(30);
            m.spot = m.at; double least = 99;
            for (var s : OUTSIDE) { var c = court(new Vec3(s[0], 0, s[1]), m.side); double v = away(c, m.at) + random.nextDouble() * 3; for (var o : men) if (o != m && o.side == m.side && o.body() != null) v += Math.max(0, 4.5 - away(o.at, c)) * 3; if (v < least) { least = v; m.spot = c; } }
        }
        if (m.drive) {
            var way = ahead; if (gap < 2 && flat(g.at.subtract(m.at)).normalize().dot(ahead) > .3) way = ahead.scale(.62).add(right(ahead).scale(m.planAt % 2 == 0 ? .8 : -.8)).normalize();
            run(m, m.at.add(way.scale(2)), .222 + .02 * m.handle); face(m, m.motion, 26);
            if (d < 2.5 && (gap > .9 || d < 1.5 || random.nextFloat() < .1f)) shoot(i);
        } else { run(m, m.spot, .19); face(m, away(m.spot, m.at) < .5 ? ahead : m.motion, 22); if (gap < 1.4 && m.rest < ticks && random.nextFloat() < .03f) { m.rest = ticks + 90; feint(i); } }
    }

    // ---------------------------------------------------------------- the end
    private void end() {
        if (points[0] == points[1]) { clock = 60 * 20; say(0, "Supplementare!"); say(1, "Supplementare!"); return; }
        int won = points[0] > points[1] ? 0 : 1; over = 100; owner = target = shooter = -1; shot = null; live = false; sound(SoundEvents.NOTE_BLOCK_BIT.value(), 2, .6f);
        for (var m : men) if (m.body() != null) { play(index(m), m.side == won ? Move.CELEBRATE : Move.DESPAIR); say(m, m.side == won ? "VITTORIA!" : "Sconfitta"); }
        finished.accept(points[0], points[1]);
    }
    /** ball, defend, free, shooting, over, a mate has it, dead */
    static final int YOURS = 0, DEFEND = 1, FREE = 2, SHOOTING = 3, OVER = 4, MATE = 5, DEAD = 6;
    int moment(int who) {
        if (over > 0) return OVER; if (dead > 0) return DEAD; if (owner == who) return shot != null ? SHOOTING : YOURS;
        if (owner >= 0 || target >= 0) return poss == men[who].side ? MATE : DEFEND; return live && shooter >= 0 && men[shooter].side != men[who].side ? DEFEND : FREE;
    }
}
