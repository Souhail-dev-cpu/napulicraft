package dev.napuli;

import dev.napuli.SportAction.Move;
import java.util.List;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;

/**
 * One against one under a street hoop, to eleven: one point inside the arc, two from outside, and who takes the ball from the other
 * has to bring it out first. Coordinates of the half court: x sideways, y over the ground, z from under the ring towards the middle.
 */
final class BasketGame {
    static final double RIM_Y = 3.05, RIM = .29, BALL = .19, ARC = 6.6, GRAVITY = 9.81 / 400;
    static final double BOARD_Z = -.38 , WIDTH = 7.2, FAR = 14.2, NEAR = -1.9;
    static final int TO = 11, BEST = 9;
    /** ticks between the ball moved here and the ball seen: the gestures start at once, the ball glides behind */
    private static final double LATE = 2.5;
    /** a line through points: tick, value, tick, value... */
    private static double path(double t, double... p) { if (t <= p[0]) return p[1]; for (int i = 2; i < p.length; i += 2) if (t <= p[i]) return Mth.lerp((t - p[i - 2]) / (p[i] - p[i - 2]), p[i - 1], p[i + 1]); return p[p.length - 1]; }

    /** the place of the hoop in the city: ring = the point of the ground under the ring, out = towards the middle of the court */
    record Hoop(Vec3 ring, double outX, double outZ) {
        Vec3 world(Vec3 v) { return new Vec3(ring.x + outX * v.z - outZ * v.x, ring.y + v.y, ring.z + outZ * v.z + outX * v.x); }
        Vec3 way(Vec3 v) { return new Vec3(outX * v.z - outZ * v.x, v.y, outZ * v.z + outX * v.x); }
        Vec3 local(Vec3 w) { double x = w.x - ring.x, z = w.z - ring.z; return new Vec3(-outZ * x + outX * z, w.y - ring.y, outX * x + outZ * z); }
        Vec3 localWay(Vec3 w) { return new Vec3(-outZ * w.x + outX * w.z, w.y, outX * w.x + outZ * w.z); }
    }
    static final class Side {
        NapoliResident npc; ServerPlayer player;
        Vec3 at = Vec3.ZERO, motion = Vec3.ZERO, before;
        int points, busy, rest, jump = -99, air = -1, plan, planAt; Vec3 goal = Vec3.ZERO;
        LivingEntity body() { return player != null ? player : npc; }
        String name() { return player != null ? player.getGameProfile().name() : npc.getName().getString(); }
    }

    final Hoop hoop;
    final Side[] side = {new Side(), new Side()};
    final RandomSource random = RandomSource.create();
    private final Display.ItemDisplay marker;
    private final SportBall roll = new SportBall();
    Vec3 ball = new Vec3(0, BALL, 7.5), velocity = Vec3.ZERO;
    /** who has the ball, who shot it last, who alone may pick it up after a basket (-1 = anybody) */
    int owner = -1, shooter = -1, only = -1, ticks, held;
    boolean clear;
    /** the shot in progress */
    Move shot; int shotAt, letGo; boolean released, live, touched, scored, two;
    int over, stopped;
    int shots, made, blocks, steals, rebounds, dunks, layups;
    java.util.function.BiConsumer<Side, Boolean> finished = (s, w) -> {};

    BasketGame(ServerLevel city, Hoop hoop) {
        this.hoop = hoop;
        marker = SportBall.create(city, "palla_basket", .2f);
        marker.setPos(hoop.world(ball));
        city.addFreshEntity(marker);
        clear = false;
    }
    void close() { marker.discard(); }

    // ---------------------------------------------------------------- once a tick
    void tick() {
        ticks++;
        for (var s : side) look(s);
        if (over > 0) { party(); show(); return; }
        for (int i = 0; i < 2; i++) if (side[i].player == null) think(i);
        if (owner >= 0) carry(); else fly();
        show();
    }
    private void look(Side s) {
        if (s.body() == null) return;
        s.at = hoop.local(s.body().position());
        if (s.player != null) { s.motion = s.before == null ? Vec3.ZERO : flat(s.at.subtract(s.before)); s.before = s.at; }
        if (s.busy > 0) s.busy--;
    }
    private void show() { roll.move(marker, hoop.world(ball), BALL); }
    private static Vec3 flat(Vec3 v) { return new Vec3(v.x, 0, v.z); }
    /** from the ground under the ring */
    static double range(Vec3 at) { return Math.hypot(at.x, at.z); }
    static boolean outside(Vec3 at) { return range(at) > ARC || Math.abs(at.x) > 6.1; }
    Vec3 facing(Side s) {
        if (s.player != null) return flat(hoop.localWay(s.player.getLookAngle())).normalize();
        double a = Math.toRadians(s.npc.getYRot());
        return flat(hoop.localWay(new Vec3(-Math.sin(a), 0, Math.cos(a))));
    }
    /** the right hand side of somebody who looks that way */
    private static Vec3 right(Vec3 way) { return new Vec3(way.z, 0, -way.x); }
    void play(int who, Move move, boolean left) { SportAction.play(side[who].body(), move, left); }
    private void sound(SoundEvent sound, float volume, float pitch) { var at = hoop.world(ball); CityEffects.sound((ServerLevel) marker.level(), null, net.minecraft.core.BlockPos.containing(at), sound, SoundSource.PLAYERS, volume, pitch); }

    // ---------------------------------------------------------------- the ball in the hands
    void take(int who) {
        boolean change = owner < 0 && shooter >= 0 && shooter != who || only == who;
        owner = who; held = 0; shot = null; live = false; only = -1; shooter = -1; stopped = 0;
        velocity = Vec3.ZERO;
        var s = side[who];
        s.plan = 0; s.goal = s.at; side[1 - who].plan = 0;
        if (change) clear = true;
        if (clear && outside(s.at)) clear = false;
    }
    private void carry() {
        var s = side[owner];
        held++;
        if (clear && outside(s.at)) clear = false;
        if (Math.abs(s.at.x) > WIDTH + .8 || s.at.z > FAR + 2 || s.at.z < NEAR - .8) { turnover(); return; }
        var way = facing(s); var right = right(way);
        if (shot != null) { shooting(s, way, right); return; }
        boolean moves = s.motion.horizontalDistance() > .02;
        stopped = moves ? 0 : stopped + 1;
        if (stopped > 14) {
            ball = s.at.add(way.scale(.42)).add(0, 1.12, 0);
            if (ticks % 10 == 0 && s.busy == 0) play(owner, Move.HOLD_BALL, false);
            return;
        }
        // the ball leaves the hand at the third tick of the gesture and is back at the end of it
        int beat = held % 10;
        if (beat == 1) play(owner, Move.DRIBBLE, false);
        double p = Mth.positiveModulo((beat - 1 + LATE - 3) / 10., 1), q = Math.abs(1 - 2 * p);
        if (beat == 8) sound(GameSounds.BOUNCE, .5f, .95f + random.nextFloat() * .1f);
        ball = s.at.add(way.scale(.42)).add(right.scale(.34)).add(s.motion.scale(1.5)).with(net.minecraft.core.Direction.Axis.Y, s.at.y + BALL + .62 * q * (2 - q));
    }
    private void turnover() { int other = 1 - owner; owner = -1; shooter = -1; shot = null; live = false; only = other; ball = new Vec3(0, BALL, 7.4); velocity = Vec3.ZERO; }

    // ---------------------------------------------------------------- shots
    /** the legs load: a drive to the ring becomes a lay-up or a dunk, everything else a jump shot */
    boolean shoot(int who) {
        var s = side[who];
        if (owner != who || shot != null || over > 0 || s.busy > 0) return false;
        double d = range(s.at);
        if (clear) return false;
        var towards = flat(s.at).normalize().scale(-1);
        boolean drives = s.motion.horizontalDistance() > .1 && s.motion.normalize().dot(towards) > .5 && s.at.z > -.2;
        shot = drives && d < 2.6 && s.motion.horizontalDistance() > .19 && d > .7 && (s.player != null || random.nextFloat() < .35f) ? Move.DUNK : drives && d < 3.8 || d < 1.3 ? Move.LAYUP : Move.JUMP_SHOT;
        shotAt = ticks; released = false; letGo = -1;
        two = outside(s.at);
        play(who, shot, false);
        s.busy = shot.ticks - 4;
        if (s.player != null) {
            double run = shot == Move.JUMP_SHOT ? 0 : Math.max(0, d - .75) / (shot.contact + 2);
            var push = hoop.way(towards.scale(run));
            s.player.setDeltaMovement(push.x, 0, push.z); s.player.syncVelocity = true;
        }
        return true;
    }
    /** the wrist: the nearer to the top of the jump, the cleaner */
    void release(int who) { if (owner == who && shot == Move.JUMP_SHOT && letGo < 0) letGo = ticks - shotAt; }
    int shotAge() { return shot == null ? -1 : ticks - shotAt; }

    private void shooting(Side s, Vec3 way, Vec3 right) {
        int t = ticks - shotAt, contact = shot.contact;
        var towards = flat(s.at).normalize().scale(-1);
        if (s.npc != null) { face(s, towards); if (shot != Move.JUMP_SHOT) step(s, towards.scale(Math.max(0, range(s.at) - (shot == Move.DUNK ? .55 : .75)) / Math.max(1, contact + 1 - t))); }
        else if (t == (shot == Move.JUMP_SHOT ? 5 : 4)) {
            var v = s.player.getDeltaMovement();
            s.player.setDeltaMovement(v.x, shot == Move.DUNK ? .52 : .42, v.z); s.player.syncVelocity = true;
        }
        // where the hands of the gesture are; the leap is in the gesture for a resident, in his legs for a player
        double g = t + LATE, high, ahead, rise;
        switch (shot) {
            case DUNK -> { high = path(g, 0, 1.05, 3.5, .8, 8, 2.35, 10, 2.2); ahead = path(g, 3.5, .35, 8, .2, 10, .55); rise = path(g, 3.5, -.2, 8, 1.02); }
            case LAYUP -> { high = path(g, 0, 1.05, 6, 1.1, 10, 2.2); ahead = path(g, 0, .42, 10, .28); rise = path(g, 6, -.15, 10, .62); }
            default -> { high = path(g, 0, 1.08, 3, .95, 6, 1.9, 9, 2.25); ahead = path(g, 0, .42, 6, .3, 9, .28); rise = path(g, 3, -.15, 6, .12, 9, .5); }
        }
        ball = s.at.add(way.scale(ahead)).add(right.scale(shot == Move.JUMP_SHOT ? .06 : .16)).add(0, high + (s.npc != null ? rise : 0), 0);
        if (shot == Move.JUMP_SHOT) {
            // who lets it go early or late still throws it, only worse
            if (s.player != null ? letGo < 0 && t < contact + 5 || letGo >= 0 && t < Math.max(contact - 3, letGo) : t < contact) return;
            throwAt(s, s.player == null ? 0 : letGo < 0 ? contact + 6 : letGo);
        } else if (t >= contact) {
            shots++;
            int who = owner;
            var rival = side[1 - who];
            if (shot == Move.DUNK) {
                dunks++;
                ball = new Vec3(0, RIM_Y + .16, 0); velocity = new Vec3(0, -.42, 0);
                sound(GameSounds.RIM, 1, .8f);
            } else {
                layups++;
                // soft on the board or straight over the ring
                double close = Math.max(0, 1.6 - flat(rival.at.subtract(s.at)).horizontalDistance());
                double error = random.nextGaussian() * (.045 + close * .05);
                double flight = 9;
                velocity = new Vec3((-ball.x + error) / flight, (RIM_Y + .12 - ball.y) / flight + GRAVITY * (flight + 1) / 2 + .01, (-ball.z + random.nextGaussian() * (.04 + close * .04)) / flight);
            }
            away();
        }
    }
    private void away() { shooter = owner; owner = -1; released = true; live = true; touched = false; scored = false; shot = null; clear = false; }
    /** speed and angle that go in, spoilt by the hand, the distance and whoever stands in front */
    private void throwAt(Side s, int when) {
        shots++;
        double d = range(new Vec3(ball.x, 0, ball.z));
        double close = Math.max(0, 1.8 - flat(side[1 - owner].at.subtract(s.at)).horizontalDistance());
        double off = s.player == null ? 0 : when - BEST;
        double spread = (s.player == null ? .017 + d * .0012 : Math.abs(off) <= 1 ? .004 + d * .0004 : .012 + d * .001) + close * .012 * (ticks - side[1 - owner].jump < 12 ? 1.8 : 1);
        double error = random.nextGaussian() * spread + (Math.abs(off) <= 1 ? 0 : Math.signum(off) * (Math.abs(off) - 1) * .017);
        velocity = aim(ball, .9 + Math.max(0, 3 - d) * .06).scale(1 + error).yRot((float) (random.nextGaussian() * spread * .55));
        away();
    }
    /** the throw that passes through the middle of the ring; angle = of the arm, in radians */
    static Vec3 aim(Vec3 from, double angle) {
        var way = flat(from).scale(-1);
        double d = way.horizontalDistance(), h = RIM_Y + .02 - from.y, k = d * Math.tan(angle) - h;
        double speed = Math.sqrt(GRAVITY * d * d / (2 * Math.cos(angle) * Math.cos(angle) * Math.max(.05, k)));
        return way.normalize().scale(speed * Math.cos(angle)).add(0, speed * Math.sin(angle), 0);
    }

    // ---------------------------------------------------------------- the ball in the air
    private void fly() {
        final int N = 8;
        for (int i = 0; i < N; i++) if (part(1. / N)) break;
        if (live) for (int i = 0; i < 2; i++) if (i != shooter && blocked(i)) return;
        if (!live || touched || ball.y < 2.4 && velocity.y < 0) catching();
        if (owner < 0 && (Math.abs(ball.x) > WIDTH + .5 || ball.z > FAR || ball.z < NEAR - .6)) {
            int last = shooter;
            only = last < 0 ? only : 1 - last; shooter = -1; live = false;
            ball = new Vec3(Math.clamp(ball.x, -3, 3), BALL, 7.4); velocity = Vec3.ZERO;
        }
    }
    private boolean part(double dt) {
        double was = ball.y;
        velocity = velocity.add(0, -GRAVITY * dt, 0);
        ball = ball.add(velocity.scale(dt));
        // the board
        if (ball.y > 2.86 - BALL * .5 && ball.y < 3.94 + BALL * .5 && Math.abs(ball.x) < .92 + BALL * .5) {
            if (velocity.z < 0 && ball.z - BALL < BOARD_Z && ball.z > BOARD_Z - .3) { ball = new Vec3(ball.x, ball.y, BOARD_Z + BALL); velocity = velocity.multiply(.92, .95, -.62); hit(GameSounds.RIM, .7f, .6f); }
            else if (velocity.z > 0 && ball.z + BALL > BOARD_Z - .06 && ball.z < BOARD_Z) { ball = new Vec3(ball.x, ball.y, BOARD_Z - .06 - BALL); velocity = velocity.multiply(.9, .9, -.5); }
        }
        // the iron
        double flat = Math.hypot(ball.x, ball.z);
        if (flat > 1e-6) {
            var e = ball.subtract(ball.x / flat * RIM, RIM_Y, ball.z / flat * RIM);
            double d = e.length(), r = BALL * .8;
            if (d < r && d > 1e-6) {
                e = e.scale(1 / d);
                double into = velocity.dot(e);
                ball = ball.add(e.scale(r - d));
                if (into < 0) { velocity = velocity.subtract(e.scale(1.5 * into)); if (into < -.05) hit(GameSounds.RIM, .8f, 1); touched = true; }
            }
        }
        if (was >= RIM_Y && ball.y < RIM_Y && flat < RIM && live && !scored) { basket(); velocity = velocity.multiply(.15, .5, .15); }
        if (ball.y < BALL) {
            ball = new Vec3(ball.x, BALL, ball.z);
            if (velocity.y < -.06) { if (velocity.y < -.12) sound(GameSounds.BOUNCE, .7f, .9f); velocity = velocity.multiply(.86, -.66, .86); }
            else velocity = velocity.multiply(.985, 0, .985);
            touched = true;
        }
        return owner >= 0;
    }
    private int lastHit;
    private void hit(SoundEvent sound, float volume, float pitch) { touched = true; if (ticks != lastHit) sound(sound, volume, pitch); lastHit = ticks; }
    private void basket() {
        scored = true; live = false; made++;
        sound(GameSounds.SWISH, 1, 1);
        var s = side[shooter];
        s.points += two ? 2 : 1;
        only = 1 - shooter;
        shooter = -1;
        if (s.points >= TO) { over = 90; finished.accept(s, true); finished.accept(side[only], false); }
    }
    private void catching() {
        int best = -1; double near = 1.05;
        for (int i = 0; i < 2; i++) {
            var s = side[i];
            if (s.body() == null || only >= 0 && only != i || i == shooter && !touched) continue;
            double d = flat(ball.subtract(s.at)).horizontalDistance(), reach = ticks - s.jump < 12 ? 3 : 2.25;
            if (ball.y - s.at.y > reach || scored && ball.y > 1.4) continue;
            if (d < near) { near = d; best = i; }
        }
        if (best < 0) return;
        if (shooter >= 0) rebounds++;
        if (ball.y > 1.7) { play(best, Move.CATCH_HIGH, false); side[best].busy = 8; }
        take(best);
    }

    // ---------------------------------------------------------------- defence
    /** both hands up: it only helps when the ball passes there just then */
    boolean jump(int who) {
        var s = side[who];
        if (owner == who || s.busy > 0 || over > 0) return false;
        s.jump = ticks; s.busy = 14;
        play(who, Move.BLOCK, false);
        if (s.player != null && s.player.onGround()) { var v = s.player.getDeltaMovement(); s.player.setDeltaMovement(v.x, .42, v.z); s.player.syncVelocity = true; }
        return true;
    }
    private boolean blocked(int who) {
        var s = side[who];
        int t = ticks - s.jump;
        if (t < 3 || t > 11 || touched || velocity.y < -.05) return false;
        double top = s.player != null ? s.at.y + 2.35 : 2.35 + .6 * Math.sin(Math.PI * Math.clamp((t - 2) / 10., 0, 1));
        var hand = s.at.add(facing(s).scale(.3));
        if (flat(ball.subtract(hand)).horizontalDistance() > .55 || ball.y > top + .25 || ball.y < 1.4) return false;
        blocks++;
        var push = flat(ball.subtract(s.at)).normalize();
        velocity = push.scale(.16 + random.nextDouble() * .12).add((random.nextDouble() - .5) * .12, .06, 0);
        touched = true; live = false; shooter = 1 - who;
        sound(SoundEvents.WOOL.hitSound().orElseThrow().value(), 1, .8f);
        return true;
    }
    boolean steal(int who) {
        var s = side[who];
        if (owner != 1 - who || s.busy > 0 || over > 0 || shot != null) return false;
        s.busy = 22;
        play(who, Move.STEAL, false);
        double d = flat(ball.subtract(s.at)).horizontalDistance();
        if (d > 1.35 || facing(s).dot(flat(ball.subtract(s.at)).normalize()) < .2) return false;
        // easier when the ball is far from the hand than when he holds it to his chest
        double chance = stopped > 14 ? .12 : ball.y < .6 ? .5 : .3;
        if (side[owner].busy > 0) chance *= .4;
        if (random.nextDouble() > chance) return false;
        steals++;
        shooter = owner; owner = -1; live = false; touched = true; shot = null;
        take(who);
        return true;
    }
    /** shows the ball: a defender who falls for it is in the air when the real shot comes */
    boolean feint(int who) {
        var s = side[who];
        if (owner != who || shot != null || s.busy > 0 || over > 0) return false;
        s.busy = 8; stopped = 20;
        play(who, Move.CHEST_PASS, false);
        int rival = 1 - who;
        if (side[rival].player == null && flat(side[rival].at.subtract(s.at)).horizontalDistance() < 2.2 && random.nextFloat() < .5f) jump(rival);
        return true;
    }

    // ---------------------------------------------------------------- the residents
    private void face(Side s, Vec3 way) {
        if (way.horizontalDistanceSqr() < 1e-4) return;
        var w = hoop.way(way);
        float yaw = (float) Math.toDegrees(Math.atan2(-w.x, w.z));
        s.npc.setYRot(s.npc.getYRot() + Math.clamp(Mth.wrapDegrees(yaw - s.npc.getYRot()), -26f, 26f));
        s.npc.setYBodyRot(s.npc.getYRot()); s.npc.setYHeadRot(s.npc.getYRot());
    }
    private void step(Side s, Vec3 motion) {
        s.motion = motion;
        s.npc.move(MoverType.SELF, hoop.way(motion));
        if (s.npc.getY() != hoop.ring.y) s.npc.setPos(s.npc.getX(), hoop.ring.y, s.npc.getZ());
        s.at = hoop.local(s.npc.position());
        // two bodies, not one: shoulder to shoulder at the closest
        var rival = side[side[0] == s ? 1 : 0];
        if (rival.body() == null) return;
        var gap = flat(s.at.subtract(rival.at));
        double d = gap.horizontalDistance();
        if (d >= .95) return;
        var push = hoop.way(d < .01 ? new Vec3(.1, 0, 0) : gap.scale((.95 - d) * .5 / d));
        s.npc.move(MoverType.SELF, push);
        s.at = hoop.local(s.npc.position());
    }
    private void walk(Side s, Vec3 to, double speed) {
        var d = flat(to.subtract(s.at));
        var wanted = d.horizontalDistance() < .08 ? Vec3.ZERO : d.normalize().scale(Math.min(speed, d.horizontalDistance() * .3));
        step(s, s.motion.lerp(wanted, .3));
    }
    private void think(int who) {
        var s = side[who]; var rival = side[1 - who];
        if (s.npc == null) return;
        if (owner == who) { if (shot == null) attack(who, s, rival); return; }
        if (s.busy > 6) { s.motion = s.motion.scale(.8); step(s, s.motion); return; }
        if (owner < 0) {
            // the ball is free, or it is about to come down from the ring
            boolean mine = only < 0 || only == who;
            var to = live && !touched ? new Vec3(who == 0 ? .7 : -.7, 0, 1.5) : ball.add(velocity.scale(5));
            if (!mine) to = new Vec3(0, 0, 4.4);
            walk(s, to, .23);
            face(s, s.motion.horizontalDistance() > .05 && mine ? s.motion : flat(ball.subtract(s.at)));
            if (mine && touched && ball.y > 2.1 && ball.y < 3.1 && velocity.y < 0 && s.busy == 0 && flat(ball.subtract(s.at)).horizontalDistance() < .9) jump(who);
            return;
        }
        // between the man and the ring, closer the closer he gets
        var to = rival.at; double d = range(to);
        var stay = to.scale(Math.max(0, d - Math.clamp(d * .24, 1.2, 1.7)) / Math.max(.01, d));
        walk(s, stay, rival.player == null ? .205 : .235);
        face(s, flat(to.subtract(s.at)));
        if (ticks % 14 == who * 5 && s.busy == 0) play(who, Move.DEFEND, false);
        double gap = flat(ball.subtract(s.at)).horizontalDistance();
        if (shot != null && s.busy == 0) { int t = ticks - shotAt; if (gap < 1.7 && t == (shot == Move.JUMP_SHOT ? 4 : 3) && random.nextFloat() < (shot == Move.JUMP_SHOT ? .32f : .4f)) jump(who); }
        else if (s.busy == 0 && s.rest < ticks && gap < 1.2 && random.nextFloat() < .02f) { s.rest = ticks + 60; steal(who); }
    }
    private void attack(int who, Side s, Side rival) {
        if (s.busy > 6) return;
        if (clear) { walk(s, new Vec3(Math.clamp(s.at.x, -3, 3), 0, 7.6), .2); face(s, s.motion); return; }
        if (s.plan == 0 || held > s.planAt + 140) {
            // to the ring, or to a spot of his
            s.plan = random.nextFloat() < .5f ? 1 : 2; s.planAt = held;
            double a = (random.nextDouble() - .5) * 2.2, r = random.nextInt(3) == 0 ? 7.1 : 2.6 + random.nextDouble() * 3;
            s.goal = new Vec3(Math.sin(a) * r, 0, Math.cos(a) * r);
        }
        double gap = flat(rival.at.subtract(s.at)).horizontalDistance();
        boolean waits = held < s.planAt + 16;
        var ahead = flat(s.at).scale(-1).normalize();
        if (s.plan == 1) {
            // around the shoulder of the defender
            double block = flat(rival.at.subtract(s.at)).normalize().dot(ahead);
            var way = ahead; if (gap < 2.2 && block > .3) way = ahead.scale(.65).add(right(ahead).scale(who == 0 ? .75 : -.75)).normalize();
            walk(s, waits ? s.at : s.at.add(way.scale(2)), .24);
            face(s, waits ? ahead : s.motion);
            double d = range(s.at);
            if (d < 2.5 && !waits) { if (gap > 1.1 || random.nextFloat() < .2f || d < 1.5) shoot(who); }
            else if (gap < 1.1 && held > s.planAt + 60 && random.nextFloat() < .05f) { s.plan = 2; s.goal = s.at.add(ahead.scale(-1.2)); }
        } else {
            walk(s, waits ? s.at : s.goal, .2);
            boolean there = flat(s.goal.subtract(s.at)).horizontalDistance() < .4;
            face(s, there || waits ? ahead : s.motion);
            if (there) {
                if (gap < 1.5 && s.rest < ticks && random.nextFloat() < .06f) { s.rest = ticks + 80; feint(who); }
                else if (gap > 1.25 || held > s.planAt + 70 || random.nextFloat() < .04f) shoot(who);
            }
        }
    }

    // ---------------------------------------------------------------- the end
    private void party() {
        int t = 90 - over, winner = side[0].points >= TO ? 0 : 1;
        if (t == 0) { play(winner, Move.CELEBRATE, false); play(1 - winner, Move.DESPAIR, false); }
        if (t == 46 && side[winner].npc != null) play(winner, Move.CELEBRATE, true);
        for (int i = 0; i < 8; i++) part(.125);
        if (--over > 0) return;
        side[0].points = side[1].points = 0;
        only = 1 - winner; owner = -1; shooter = -1; live = false; clear = false;
        ball = new Vec3(0, BALL, 7.4); velocity = Vec3.ZERO;
    }
    int situation(int who) { return over > 0 ? BasketControls.OVER : owner == who ? shot != null ? BasketControls.SHOOTING : BasketControls.BALL : owner >= 0 ? BasketControls.DEFEND : live ? BasketControls.DEFEND : BasketControls.LOOSE; }
}
