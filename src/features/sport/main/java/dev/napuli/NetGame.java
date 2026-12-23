package dev.napuli;

import dev.napuli.SportAction.Move;
import java.util.function.BiConsumer;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

/**
 * What volleyball and tennis have in common: two sides, a net, and a ball that flies on a known curve, so that everybody can run where it will be.
 * Coordinates of the court: x along it (side 0 has x < 0, the net is x = 0), y over the ground, z across.
 */
abstract class NetGame {
    static final double G = 9.81 / 400, LATE = 2.5;
    static final int SERVE = 1, TOSS = 2, PLAY = 3, YOURS = 4, OVER = 5, WAIT = 0;
    /** the middle of the court in the city and the direction of its long side */
    record Place(Vec3 middle, double dx, double dz) {
        Vec3 world(Vec3 v) { return middle.add(dx * v.x - dz * v.z, v.y, dz * v.x + dx * v.z); }
        Vec3 way(Vec3 v) { return new Vec3(dx * v.x - dz * v.z, v.y, dz * v.x + dx * v.z); }
        Vec3 local(Vec3 w) { return localWay(w.subtract(middle)); }
        /** dx, dz may be shorter than one: a court smaller than the rules say */
        Vec3 localWay(Vec3 w) { double k = 1 / (dx * dx + dz * dz); return new Vec3((dx * w.x + dz * w.z) * k, w.y, (-dz * w.x + dx * w.z) * k); }
    }
    static final class Man {
        NapoliResident npc; ServerPlayer player; int side, slot;
        Vec3 at = Vec3.ZERO, motion = Vec3.ZERO, before, home = Vec3.ZERO;
        int busy, hitAt = -1, kind; Vec3 aim; Move ready; int readyAt = -99;
        String said = ""; int saidAt = -99;
        /** a player of a team: how good he is, from 0 to 1; -1 = as good as the street game says */
        float skill = -1, serve = .5f, receive = .5f, set = .5f, attack = .5f, block = .5f;
        int points, aces, blocks, bumps, sets, errors;
        /** a player of a team: body, character, how steady he is when the ball weighs, how eagerly he throws himself */
        Athletes.Athlete who; float calm, press;
        void be(Athletes.Athlete a, float shift) {
            var s = a.skills(); float all = 0; for (int v : s) all += HallTeam.value(v, shift) / 5; skill = all; who = a; calm = a.temper().calm; press = a.temper().press;
            // the touches count from the middle: what he does better than the rest of his game, and worse
            serve = .5f + HallTeam.value(s[0], shift) - all; receive = .5f + HallTeam.value(s[1], shift) - all; set = .5f + HallTeam.value(s[2], shift) - all; attack = .5f + HallTeam.value(s[3], shift) - all; block = .5f + (HallTeam.value(s[4], shift) - all) * .7f + (a.spring() - .5f) * .3f;
        }
        /** rallies in which nobody looks for somebody who let the ball go by */
        int cold;
        LivingEntity body() { return player != null ? player : npc; }
        String name() { return player != null ? player.getGameProfile().name() : npc.getName().getString(); }
    }
    /** a throw: where from, how fast, since when */
    record Curve(Vec3 from, Vec3 speed, double since) {
        Vec3 at(double t) { double s = Math.max(0, t - since); return from.add(speed.scale(s)).add(0, -G * s * s / 2, 0); }
        double fall(double t) { return speed.y - G * (t - since); }
        /** when it comes down to this height, or -1 */
        double down(double height) { double d = speed.y * speed.y + 2 * G * (from.y - height); return d < 0 ? -1 : since + (speed.y + Math.sqrt(d)) / G; }
        double top() { return speed.y <= 0 ? from.y : from.y + speed.y * speed.y / (2 * G); }
        /** when it passes over the net, or -1 */
        double cross() { double t = speed.x == 0 ? -1 : -from.x / speed.x; return t > 1e-6 ? since + t : -1; }
    }
    static Curve arc(Vec3 from, Vec3 to, double top, double now) {
        double vy = Math.sqrt(2 * G * Math.max(.05, top - from.y)), t = (vy + Math.sqrt(2 * G * Math.max(.05, top - to.y))) / G;
        return new Curve(from, new Vec3((to.x - from.x) / t, vy, (to.z - from.z) / t), now);
    }
    /** as flat as this speed allows, but over the net by that much */
    static Curve shot(Vec3 from, Vec3 to, double speed, double net, double now) {
        Curve c = null;
        for (double t = Math.clamp(to.subtract(from).horizontalDistance() / speed, 3, 60); t < 90; t += .5) {
            c = new Curve(from, new Vec3((to.x - from.x) / t, (to.y - from.y) / t + G * t / 2, (to.z - from.z) / t), now);
            double x = c.cross();
            if (net < 0 || x < 0 || c.at(x).y >= net) break;
        }
        return c;
    }

    final ServerLevel city; final Place place; final Man[] men;
    final double half, wide, tape, radius;
    final RandomSource random = RandomSource.create();
    private final Display.ItemDisplay marker, spot;
    private final SportBall roll = new SportBall();
    final int[] points = new int[2];
    Curve curve; Vec3 ball = new Vec3(0, 1, 0); int ticks, server, over, pause = 40, last = -1; boolean live;
    /** who should play the ball next, where and when */
    int next = -1; Vec3 where = Vec3.ZERO; double when;
    float skill = .5f;
    BiConsumer<Man, Boolean> finished = (m, w) -> {};
    int rallies, touches, longest, rally;

    NetGame(ServerLevel city, Place place, int each, double half, double wide, double net, double radius, String model) {
        this.city = city; this.place = place; this.half = half; this.wide = wide; this.tape = net; this.radius = radius;
        men = new Man[each * 2];
        for (int i = 0; i < men.length; i++) { men[i] = new Man(); men[i].side = i / each; men[i].slot = i % each; }
        marker = SportBall.create(city, model, (float) radius); marker.setPos(place.world(ball)); city.addFreshEntity(marker);
        spot = SportBall.create(city, "segno_palla", 0); spot.setPos(place.world(new Vec3(0, -3, 0))); city.addFreshEntity(spot);
    }
    void close() { marker.discard(); spot.discard(); }
    /** -1 for side 0, +1 for side 1 */
    static int sign(int side) { return side == 0 ? -1 : 1; }
    static Vec3 flat(Vec3 v) { return new Vec3(v.x, 0, v.z); }
    static double away(Vec3 a, Vec3 b) { return Math.hypot(a.x - b.x, a.z - b.z); }
    boolean inside(Vec3 v) { return Math.abs(v.x) <= half + radius && Math.abs(v.z) <= wide + radius; }
    double error(double much) { return Math.clamp(random.nextGaussian(), -2.2, 2.2) * much; }
    void say(Man m, String what) { m.said = what; m.saidAt = ticks; }
    void say(int side, String what) { for (var m : men) if (m.side == side) say(m, what); }
    void sound(SoundEvent s, float volume, float pitch) { CityEffects.sound(city, null, net.minecraft.core.BlockPos.containing(place.world(ball)), s, SoundSource.NEUTRAL, volume, pitch); }
    void play(Man m, Move move, boolean left) { m.ready = null; SportAction.play(m.body(), move, left); }
    void ready(Man m, Move loop) { if (m.busy > 0 || m.ready == loop && ticks - m.readyAt < loop.ticks) return; m.ready = loop; m.readyAt = ticks; SportAction.play(m.body(), loop, false); }

    abstract void brain(Man m);
    abstract void hit(Man m);
    abstract void landed(Vec3 at);
    abstract void nextServe();
    abstract void act(Man m, int what, int dir);
    abstract int[] view(Man m);

    void tick() {
        ticks++;
        for (var m : men) {
            if (m.body() == null) continue;
            m.at = place.local(m.body().position());
            if (m.player != null) { m.motion = m.before == null ? Vec3.ZERO : flat(m.at.subtract(m.before)); m.before = m.at; }
            if (m.busy > 0) m.busy--;
        }
        if (over > 0) { if (++over > 160) { over = 0; points[0] = points[1] = 0; restart(); nextServe(); } }
        else if (pause > 0 && --pause == 0) nextServe();
        for (var m : men) if (m.npc != null && m.player == null) brain(m);
        if (over == 0) for (var m : men) if (m.hitAt >= 0 && ticks >= m.hitAt) { m.hitAt = -1; hit(m); }
        if (curve != null) fly();
        boolean show = live && next >= 0;
        roll.move(marker, place.world(ball).add(0, .035, 0), radius);
        spot.setPos(place.world(show ? new Vec3(where.x, .03, where.z) : new Vec3(0, -3, 0)));
    }
    void restart() {}
    private void fly() {
        var was = ball; ball = curve.at(ticks);
        if (was.x * ball.x < 0 && live) {
            double y = Mth.lerp(was.x / (was.x - ball.x), was.y, ball.y);
            if (y < tape + radius * .6 && Math.abs(ball.z) < wide + .8) { netted(y); return; }
        }
        if (ball.y <= radius) {
            double t = curve.down(radius); var at = curve.at(t < 0 ? ticks : t); var v = curve.speed.add(0, -G * (Math.max(t, curve.since) - curve.since), 0);
            ball = new Vec3(at.x, radius, at.z);
            curve = new Curve(ball, bounced(v), ticks);
            if (v.y < -.08) sound(GameSounds.BOUNCE, .6f, 1.1f);
            if (live) landed(ball);
        }
    }
    Vec3 bounced(Vec3 v) { return Math.abs(v.y) < .07 ? new Vec3(v.x * .9, 0, v.z * .9) : new Vec3(v.x * .7, -v.y * .62, v.z * .7); }
    void netted(double y) {
        double side = Math.signum(curve.from.x); if (side == 0) side = 1;
        ball = new Vec3(side * (radius + .05), Math.min(ball.y, tape), ball.z);
        curve = new Curve(ball, new Vec3(-curve.speed.x * .08, 0, curve.speed.z * .15), ticks);
        sound(GameSounds.SWISH, .8f, .7f); next = -1; touchedNet();
    }
    void touchedNet() {}

    // ---------------------------------------------------------------- the residents' legs
    void step(Man m, Vec3 motion) {
        m.motion = motion;
        var to = m.at.add(motion);
        for (var o : men) if (o != m && o.body() != null && o.side == m.side) { var gap = flat(to.subtract(o.at)); double d = gap.horizontalDistance(); if (d < .8 && d > .01) to = to.add(gap.scale((.8 - d) * .5 / d)); }
        double x = Math.max(.45, sign(m.side) * to.x) * sign(m.side);
        to = new Vec3(x, 0, Math.clamp(to.z, -wide - 3, wide + 3));
        m.npc.setPos(place.world(to)); m.at = to;
    }
    void run(Man m, Vec3 to, double speed) {
        var d = flat(to.subtract(m.at)); double far = d.horizontalDistance();
        var wanted = far < .06 ? Vec3.ZERO : d.normalize().scale(Math.min(speed, far * .4));
        step(m, m.motion.lerp(wanted, .45));
    }
    void face(Man m, Vec3 way, float most) {
        var w = place.way(way); if (w.horizontalDistanceSqr() < 1e-5) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-w.x, w.z));
        m.npc.setYRot(m.npc.getYRot() + Math.clamp(Mth.wrapDegrees(yaw - m.npc.getYRot()), -most, most));
        m.npc.setYBodyRot(m.npc.getYRot()); m.npc.setYHeadRot(m.npc.getYRot());
    }
    void put(Man m, Vec3 at) {
        var w = place.world(at); var way = place.way(new Vec3(-sign(m.side), 0, 0)); float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        if (m.player != null) { m.player.stopRiding(); m.player.teleportTo(city, w.x, w.y, w.z, java.util.Set.of(), yaw, 12, true); m.before = null; }
        else { m.npc.setPos(w); m.npc.setYRot(yaw); m.npc.setYBodyRot(yaw); m.npc.setYHeadRot(yaw); }
        m.at = at; m.motion = Vec3.ZERO;
    }
    void leap(ServerPlayer p, double up, Vec3 way) { var v = p.getDeltaMovement(); var w = place.way(way); p.setDeltaMovement(v.x * .5 + w.x, up, v.z * .5 + w.z); p.syncVelocity = true; }
    /** where a player looks, on the other side: depth metres behind the net */
    Vec3 looks(Man m, double depth) {
        var l = place.localWay(m.player.getLookAngle()); int s = sign(m.side); double ahead = -s * l.x;
        double z = ahead < .15 ? ball.z : ball.z + l.z / ahead * (Math.abs(ball.x) + depth);
        return new Vec3(-s * depth, radius, Math.clamp(z, -wide + .35, wide - .35));
    }
    /** the best moment to meet the ball in the next few ticks, for somebody who stands there: tick, or -1 */
    int meet(Man m, int soonest, int latest, double height, double low, double high, double reach) {
        int best = -1; double cost = 99;
        for (int k = soonest; k <= latest; k++) {
            var b = curve.at(ticks + k); if (b.y < radius + .02) break;
            double d = away(b, m.at.add(m.motion.scale(Math.min(k, 4))));
            if (b.y < low || b.y > high || d > reach || b.x * sign(m.side) < -.35) continue;
            double c = d * .7 + Math.abs(b.y - height); if (c < cost) { cost = c; best = ticks + k; }
        }
        return best;
    }
    boolean between() { for (var m : men) if (m.player != null) return false; return true; }
    /** no blocks in the net: whoever stood by it would choke in them; it pushes back instead */
    void pushBack(double reach) {
        for (var p : city.players()) {
            if (p.isSpectator() || Math.hypot(place.middle().x - p.getX(), place.middle().z - p.getZ()) > 9) continue;
            var l = place.local(p.position()); if (Math.abs(l.z) > reach || l.y > 1 || l.y < -1) continue;
            double s = Math.signum(l.x); for (var m : men) if (m.player == p) s = sign(m.side);
            if (l.x * s > .38) continue;
            var back = place.way(new Vec3(s * Math.min(.5, .1 + .38 - l.x * s), 0, 0)); var v = p.getDeltaMovement(); p.setDeltaMovement(back.x, v.y, back.z); p.syncVelocity = true;
        }
    }
}
