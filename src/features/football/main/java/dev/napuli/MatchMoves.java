package dev.napuli;

import dev.napuli.SportAction.Move;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * What the bodies do in a match: the ball leaves when the foot arrives, the keeper reads the flight and dives, defenders slide,
 * high balls are headed, the wings cross, whoever scores celebrates. All in the coordinates of the pitch (goals at the ends of x).
 */
final class MatchMoves {
    private static final int XI = FootballLineup.SIZE;
    enum Restart { THROW, CORNER, GOAL_KICK, KICKOFF }

    private final FootballPractice.Game g;
    private final RandomSource random = RandomSource.create();
    /** ticks in which a resident is taken by a gesture, how he moves meanwhile and where he looks */
    private final int[] busy = new int[FootballLineup.TOTAL], rest = new int[FootballLineup.TOTAL];
    private final Vec3[] carry = new Vec3[FootballLineup.TOTAL], face = new Vec3[FootballLineup.TOTAL], run = new Vec3[FootballLineup.TOTAL];
    private final int[] running = new int[FootballLineup.TOTAL];

    MatchMoves(FootballPractice.Game game) { g = game; }

    // ---------------------------------------------------------------- the foot and the ball
    private Runnable strike;
    private int strikeIn, striker = -1;
    /** the ball is in the hands of its owner: a keeper, or whoever takes a throw-in */
    boolean hands;

    /** start the swing now; the ball goes when the foot gets there */
    void strike(int slot, Move move, boolean left, Vec3 way, Runnable ball) {
        play(slot, move, left);
        striker = slot; strikeIn = Math.max(1, move.contact - 1); strike = ball;
        if (g.team[slot] != null) hold(slot, move.contact + 4, Vec3.ZERO, way);
    }
    boolean striking() { return strike != null; }
    /** true while the swing goes on */
    boolean swing() {
        if (strike == null) return false;
        if (g.owner != striker) { strike = null; return false; }
        if (--strikeIn > 0) return true;
        var ball = strike;
        strike = null;
        ball.run();
        hands = false;
        return true;
    }
    void lost() { strike = null; hands = false; restart = null; }
    /** where a resident taken by a gesture looks; null when he is free */
    Vec3 facing(int slot) { return busy(slot) && face[slot] != null && face[slot].horizontalDistanceSqr() > .01 ? FootballPractice.flat(face[slot]) : null; }
    boolean waiting() { return restart != null; }

    net.minecraft.world.entity.LivingEntity body(int slot) { return g.players[slot] != null ? g.players[slot].player : g.team[slot]; }
    void play(int slot, Move move, boolean left) { SportAction.play(body(slot), move, left); }
    private void hold(int slot, int ticks, Vec3 motion, Vec3 look) { busy[slot] = ticks; carry[slot] = motion; face[slot] = look; }
    boolean busy(int slot) { return busy[slot] > 0; }
    void free(int slot) { busy[slot] = 0; run[slot] = null; if (save != null && save.slot == slot) save = null; if (header != null && header.slot == slot) header = null; if (slide != null && slide.slot == slot) slide = null; }
    /** a run with a purpose: to the far post, to the corner flag */
    void send(int slot, Vec3 to, int ticks) { run[slot] = to; running[slot] = ticks; }
    Vec3 errand(int slot) {
        if (restart != null && restart.slot == slot) return restart.spot;
        if (run[slot] == null || running[slot]-- <= 0) { run[slot] = null; return null; }
        return run[slot];
    }
    /** move the resident through his gesture */
    void carry(int slot) {
        var npc = g.team[slot];
        busy[slot]--;
        g.motion[slot] = Vec3.ZERO;
        if (carry[slot].lengthSqr() > 1e-6) {
            npc.move(net.minecraft.world.entity.MoverType.SELF, g.venue.worldWay(FootballPractice.flat(carry[slot])));
            carry[slot] = carry[slot].scale(save != null && save.slot == slot && save.t >= save.contact ? .7 : .94);
        }
        if (save != null && save.slot == slot) npc.setPos(npc.getX(), g.venue.y() + save.lift(), npc.getZ());
        else if (npc.getY() != g.venue.y()) npc.setPos(npc.getX(), g.venue.y(), npc.getZ());
        if (face[slot] != null && face[slot].horizontalDistanceSqr() > .001) {
            float angle = FootballPractice.yaw(g.venue.worldWay(face[slot]));
            npc.setYRot(npc.getYRot() + Math.clamp(net.minecraft.util.Mth.wrapDegrees(angle - npc.getYRot()), -40f, 40f));
            npc.setYBodyRot(npc.getYRot());
            npc.setYHeadRot(npc.getYRot());
        }
    }

    // ---------------------------------------------------------------- flight
    static final class Flight {
        Vec3 at, way; double curve;
        Flight(Vec3 at, Vec3 way, double curve) { this.at = at; this.way = way; this.curve = curve; }
        void step(double ground) {
            at = at.add(way);
            double up = way.y;
            if (at.y > ground || up > 0) up -= .036;
            if (at.y < ground) { at = new Vec3(at.x, ground, at.z); up = up < -.18 ? -up * .28 : 0; }
            way = FootballPractice.flat(way).yRot((float) curve).scale(at.y > ground ? .992 : .978).add(0, up, 0);
            curve *= .94;
        }
    }
    private Flight flight() { return new Flight(g.ball, g.velocity, g.curve); }
    /** a lofted ball that is at this height above the grass when it reaches the point */
    Vec3 loft(Vec3 to, double height, double speed) {
        var delta = FootballPractice.flat(to.subtract(g.ball));
        double d = delta.horizontalDistance();
        speed = Math.max(speed, d * .008 / .4);
        double time = Math.max(4, Math.log(1 - .008 * d / speed) / Math.log(.992));
        return delta.normalize().scale(speed).add(0, (height + g.venue.y() - g.ball.y + .018 * time * (time - 1)) / time, 0);
    }

    // ---------------------------------------------------------------- the keeper
    private static final class Save {
        int slot, t, contact, side, ticks; double lift, reach; boolean dive, high, done;
        double lift() {
            if (!dive || lift <= 0) return 0;
            double up = t <= contact ? Math.sin(Math.PI / 2 * t / contact) : Math.max(0, 1 - (t - contact) * (t - contact) / 49.);
            return lift * up;
        }
    }
    private Save save;
    int dives;
    /** how badly a keeper judges a hard ball far from him: 2.4 lets in about one shot in three */
    private static final double MISREAD = 2.4;
    private int shotAge;
    private double misread;
    private int sign(int slot) { return slot < XI ? 1 : -1; }
    /** the right hand of a man who looks up the pitch */
    private int right(int slot) { return sign(slot); }

    private void watch(int slot) {
        var ratings = g.keeper(slot);
        if (ratings == null || g.team[slot] == null || busy(slot) || g.kicker >= 0 && g.kicker < XI == slot < XI) return;
        int dir = sign(slot);
        var keeper = g.position(slot);
        if (g.velocity.x * dir > -.12 || shotAge < Math.round(5 - (ratings.reflexes() - 75) * .1)) return;
        var f = flight();
        double line = slot < XI ? g.venue.minX() + .5 : g.venue.maxX() + .5, plane = keeper.x + dir * .2;
        int when = -1; Vec3 there = null, goal = null;
        for (int k = 1; k <= 30; k++) {
            var before = f.at;
            f.step(g.venue.y());
            if (there == null && (f.at.x - plane) * dir <= 0) { when = k; there = cross(before, f.at, plane); }
            if ((f.at.x - line) * dir <= 0) { goal = cross(before, f.at, line); break; }
        }
        if (there == null || goal == null || when > 9 || Math.abs(keeper.x - line) > 9 || Math.abs(there.z - keeper.z) > 5) return;
        double mid = g.venue.midZ() + .5;
        if (Math.abs(goal.z - mid) > g.venue.goalHalfWidth() + .6 || goal.y > g.venue.y() + g.venue.goalHeight() + .5) return;
        double speed = g.velocity.horizontalDistance(), height = there.y - g.venue.y();
        // he reads the flight, not perfectly: worse with a hard shot, a swerving one and few points of diving
        if (shotAge >= 0 && misread == 0) misread = (random.nextDouble() * 2 - 1) * Math.max(.25, MISREAD - ratings.diving() * .0125) * (.3 + Math.abs(there.z - keeper.z) * .5) * (.55 + speed * .5) + Math.signum(g.curve) * Math.min(.35, Math.abs(g.curve) * 9) + 1e-6;
        double off = there.z - keeper.z;
        var s = new Save();
        s.slot = slot;
        if (Math.abs(off) < .65 && height < 2.7) {
            if (when > 5) return;
            boolean up = height > 1.5;
            s.contact = up ? 5 : 4; s.ticks = 16; s.high = up; s.reach = .85;
            hold(slot, s.ticks, new Vec3(0, 0, off / Math.max(2, when)), new Vec3(dir, 0, 0));
            play(slot, up ? Move.CATCH_HIGH : Move.CATCH_LOW, false);
        } else {
            boolean high = height > .75;
            var move = high ? Move.DIVE_HIGH : Move.DIVE_LOW;
            if (when > move.contact + 1) return;
            double aim = off + misread;
            dives++;
            s.dive = true; s.high = high; s.contact = move.contact; s.ticks = move.ticks - 3;
            s.side = aim >= 0 ? 1 : -1;
            s.lift = high ? Math.clamp(height - .95, 0, .55 + (ratings.diving() - 60) * .02) : 0;
            s.reach = .42 + (ratings.handling() - 70) * .006;
            double travel = Math.clamp(Math.abs(aim) - 1.1, .1, 1.35 + (ratings.diving() - 70) * .03);
            hold(slot, s.ticks, new Vec3(0, 0, s.side * travel / move.contact * 1.2), new Vec3(dir, 0, 0));
            play(slot, move, s.side != right(slot));
        }
        save = s;
    }
    private static Vec3 cross(Vec3 a, Vec3 b, double x) { double k = Math.abs(b.x - a.x) < 1e-6 ? 1 : Math.clamp((x - a.x) / (b.x - a.x), 0, 1); return a.lerp(b, k); }
    private Vec3 gloves(Save s) {
        var at = g.position(s.slot);
        double stretch = s.dive ? 1.12 * Math.min(1, (double) s.t / s.contact) : 0;
        double height = s.dive ? s.high ? .95 : .3 : s.high ? 2.15 : .7;
        return new Vec3(at.x + sign(s.slot) * .25, at.y + height, at.z + s.side * stretch);
    }
    /** gloves on the ball: true when the flight is over or has changed */
    private boolean reach(Vec3 before) {
        var s = save;
        if (s == null || s.done || g.owner >= 0) return false;
        var hands = gloves(s);
        double tall = s.dive ? .52 : s.high ? .85 : .95;
        var on = nearest(before, g.ball, hands);
        if (Math.hypot(on.x - hands.x, on.z - hands.z) > s.reach || Math.abs(on.y - hands.y) > tall) return false;
        s.done = true;
        var ratings = g.keeper(s.slot);
        int handling = ratings == null ? 60 : ratings.handling();
        double speed = g.velocity.horizontalDistance();
        boolean holds = random.nextDouble() < Math.clamp(handling * .012 - speed * (s.dive ? .72 : .3), .08, .97);
        stopped(s.slot, on, holds, s.side);
        return true;
    }
    static Vec3 nearest(Vec3 a, Vec3 b, Vec3 to) {
        var way = b.subtract(a); double l = way.lengthSqr();
        return l < 1e-9 ? a : a.add(way.scale(Math.clamp(to.subtract(a).dot(way) / l, 0, 1)));
    }
    int saves;
    private void stopped(int slot, Vec3 on, boolean holds, int side) {
        saves++;
        sound(body(slot), SoundEvents.WOOL.hitSound().orElseThrow().value(), .9f, .7f);
        if (holds) { boolean theirs = g.kicker >= 0 && g.kicker < XI != slot < XI; if (theirs) g.recovered(slot); g.setOwner(slot); hands = true; g.ball = on; return; }
        // pushed away from the goal, towards the side he dives to
        g.kicker = slot; g.passInFlight = false; g.pickupDelay = 5; g.curve = 0;
        double z = side == 0 ? random.nextBoolean() ? 1 : -1 : side, speed = Math.min(.62, .22 + g.velocity.horizontalDistance() * .3);
        g.ball = on;
        g.velocity = new Vec3(sign(slot) * speed * (.35 + random.nextDouble() * .5), .12 + random.nextDouble() * .16, z * speed);
        misread = 0;
    }
    /** where the ball is while somebody holds it */
    Vec3 held(int slot, Vec3 look) {
        var at = g.position(slot);
        if (striker == slot && strike != null) return at.add(look.scale(-.1)).add(0, 2, 0);
        if (save != null && save.slot == slot && save.dive && save.t < 24) return new Vec3(at.x + look.x * .3, at.y + .22, at.z + save.side * .85);
        return at.add(look.scale(.42)).add(0, 1.02, 0);
    }

    // ---------------------------------------------------------------- heads
    private static final class Header { int slot, t; }
    private Header header;
    private boolean weighed;
    private void heads() {
        if (header != null || g.ball.y < g.venue.y() + .8 && g.velocity.y < .1) return;
        var f = flight();
        for (int k = 0; k < Move.HEADER.contact - 1; k++) f.step(g.venue.y());
        double h = f.at.y - g.venue.y();
        if (h < 1.75 || h > 2.5) return;
        int best = -1; double near = 2.1 * 2.1;
        for (int i = 0; i < g.team.length; i++) {
            if (g.team[i] == null || i % XI == 0 || i == g.kicker || busy(i) || rest[i] > g.ticks) continue;
            double d = FootballPractice.flat(g.position(i).subtract(f.at)).lengthSqr();
            if (d < near) { near = d; best = i; }
        }
        if (best < 0 || weighed) return;
        weighed = random.nextFloat() < .3f; // not everybody jumps for every ball
        if (weighed) return;
        header = new Header(); header.slot = best; header.t = Move.HEADER.contact - 1;
        var way = FootballPractice.flat(f.at.subtract(g.position(best))).scale(1. / header.t);
        rest[best] = g.ticks + 50;
        hold(best, 17, way, forward(best));
        play(best, Move.HEADER, false);
    }
    private Vec3 forward(int slot) {
        int dir = sign(slot);
        double goal = slot < XI ? g.venue.maxX() + 1 : g.venue.minX();
        var at = g.position(slot);
        return Math.abs(goal - at.x) < 18 ? FootballPractice.flat(new Vec3(goal - at.x, 0, g.venue.midZ() + .5 - at.z)).normalize() : new Vec3(dir, 0, 0);
    }
    private void nod() {
        if (header == null || --header.t > 0) return;
        int slot = header.slot;
        header = null;
        var at = g.position(slot); double h = g.ball.y - g.venue.y();
        if (g.owner >= 0 || FootballPractice.flat(g.ball.subtract(at)).horizontalDistance() > 1.25 || h < 1.1 || h > 3) return;
        headed(slot, forward(slot), .74);
    }
    int headers;
    /** the forehead sends it on: at goal when it is near, away from the own goal, or down to a mate */
    void headed(int slot, Vec3 way, double power) {
        headers++;
        int dir = sign(slot);
        double goal = slot < XI ? g.venue.maxX() + 1 : g.venue.minX(), ahead = (goal - g.ball.x) * dir;
        boolean npc = g.team[slot] != null;
        assisted(slot);
        g.owner = slot;
        contact(slot, true);
        if (npc && ahead < 15) {
            g.npcStats[slot].shots++; g.shots++;
            var to = new Vec3(goal, 0, g.venue.midZ() + .5 + (random.nextDouble() * 2 - 1) * (g.venue.goalHalfWidth() - .3));
            g.kick(to.subtract(g.ball), power); g.velocity = g.velocity.add(0, .02 - (g.ball.y - g.venue.y() - 1) / Math.max(6, ahead / power) , 0);
        } else if (npc && ahead < 60) {
            int mate = mate(slot, 5, 18);
            if (mate >= 0) { var to = g.position(mate).add(g.movement(mate).scale(6)); g.pass(to); g.velocity = FootballPractice.flat(g.velocity).scale(.8).add(0, .04, 0); }
            else { g.kick(way, power); g.velocity = g.velocity.add(0, .16, 0); }
        } else { g.kick(way, power); g.velocity = g.velocity.add(0, npc ? .24 : .03, 0); }
        g.pickupDelay = 5;
    }
    /** a cross that is headed or volleyed straight away counts for who sent it */
    private void assisted(int slot) {
        int from = g.kicker;
        if (!g.passInFlight || from < 0 || from == slot || from < XI != slot < XI) return;
        if (g.players[from] == null) g.npcStats[from].passes++; else g.players[from].completedPasses++;
        g.assistSlot = from; g.assistReceiver = slot; g.assistAt = g.ticks;
    }
    private int mate(int slot, double from, double to) {
        int best = -1; double score = Double.NEGATIVE_INFINITY;
        for (int i = slot < XI ? 0 : XI; i < (slot < XI ? XI : g.team.length); i++) {
            if (i == slot || i % XI == 0) continue;
            var d = FootballPractice.flat(g.position(i).subtract(g.ball)); double l = d.horizontalDistance();
            if (l < from || l > to) continue;
            double s = d.x * sign(slot) * .5 - l * .2;
            if (s > score) { score = s; best = i; }
        }
        return best;
    }

    // ---------------------------------------------------------------- slides
    private static final class Slide { int slot, t; Vec3 way; }
    private Slide slide;
    int slides;
    private void slides() {
        if (slide != null) {
            slide.t++;
            if (slide.t >= 3 && slide.t <= 9 && g.owner >= 0 && g.owner < XI != slide.slot < XI && !hands) {
                var foot = g.position(slide.slot).add(slide.way.scale(1));
                if (FootballPractice.flat(foot.subtract(g.ball)).horizontalDistance() < 1.05) { taken(slide.slot, slide.way); slide = null; return; }
            }
            if (slide.t > 9) slide = null;
            return;
        }
        if (g.owner < 0 || hands || g.pause > 0) return;
        for (int i = 0; i < g.team.length; i++) {
            if (g.team[i] == null || i % XI == 0 || i < XI == g.owner < XI || busy(i) || rest[i] > g.ticks) continue;
            var target = g.position(g.owner).add(g.movement(g.owner).scale(5));
            var d = FootballPractice.flat(target.subtract(g.position(i))); double l = d.horizontalDistance();
            if (l < 1.5 || l > 3 || random.nextFloat() > (FootballLineup.position(i).line() == FootballLineup.Line.DEFENSE ? .07f : .03f)) continue;
            slide(i, d.normalize());
            return;
        }
    }
    void slide(int slot, Vec3 way) {
        slides++;
        slide = new Slide(); slide.slot = slot; slide.way = way;
        rest[slot] = g.ticks + 140;
        if (g.team[slot] != null) hold(slot, 22, way.scale(.36), way);
        play(slot, Move.SLIDE, random.nextBoolean());
        var at = g.venue.world(g.position(slot));
        if (body(slot).level() instanceof ServerLevel city) CityEffects.particles(city, new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, city.getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - .5, at.z))), at.x, at.y + .1, at.z, 14, .4, .05, .4, .05);
        sound(body(slot), SoundEvents.GRASS.stepSound().orElseThrow().value(), .9f, .7f);
    }
    private void taken(int slot, Vec3 way) {
        int loser = g.owner;
        var seat = g.players[loser];
        if (seat != null && g.ticks < seat.protectedUntil) return; // a roulette leaves him on the grass
        boolean behind = g.movement(loser).horizontalDistanceSqr() > .01 && g.movement(loser).normalize().dot(way) > .8;
        if (behind && random.nextFloat() < .45f) {
            sound(body(slot), SoundEvents.NOTE_BLOCK_FLUTE.value(), .8f, 1.65f);
            if (seat != null) { seat.protectedUntil = g.ticks + 40; FootballPractice.say(seat.player, "foul"); }
            if (g.players[slot] != null) FootballPractice.say(g.players[slot].player, "foul");
            return;
        }
        g.interceptions++;
        g.recovered(slot);
        if (g.players[slot] != null || random.nextFloat() < .55f) { g.setOwner(slot); return; }
        g.setOwner(-1);
        g.velocity = way.yRot((random.nextFloat() - .5f) * 1.2f).scale(.42).add(0, .08, 0);
        g.pickupDelay = 5;
    }

    int feints; private int safe;
    /** a resident with a man on him sometimes leaves him behind */
    boolean dribbles(int slot) {
        if (g.ticks < safe) return true;
        if (rest[slot] > g.ticks || random.nextFloat() > .45f) return false;
        feints++;
        safe = g.ticks + 24; rest[slot] = g.ticks + 70;
        boolean left = random.nextBoolean();
        play(slot, random.nextInt(4) == 0 ? Move.ROULETTE : random.nextBoolean() ? Move.FEINT : Move.SIDE_STEP, left);
        g.motion[slot] = new Vec3(sign(slot) * .3, 0, (left ? -1 : 1) * sign(slot) * .3);
        return true;
    }

    // ---------------------------------------------------------------- what a player asks for
    private static final class Wish { int slot, wait, open; Move move; Vec3 way; }
    private Wish wish;
    private int diver = -1, diveT, diveSide; private boolean diveHigh;
    /** a header, a volley or a first-time shot: the kind follows from the height of the ball when it arrives */
    int aerial(FootballPractice.Seat seat, int slot) {
        if (g.owner >= 0 || seat.stamina < 8 || wish != null && wish.slot == slot) return 0;
        var p = g.where(seat.player); var move = seat.movement;
        var f = flight(); int when = -1; double h = 0;
        for (int k = 0; k <= 14 && when < 0; k++) {
            if (FootballPractice.flat(f.at.subtract(p.add(move.scale(k)))).horizontalDistance() < 1.35 && f.at.y - g.venue.y() < 3.1) { when = k; h = f.at.y - p.y; }
            f.step(g.venue.y());
        }
        if (when < 0) { FootballPractice.say(seat.player, "intercept_missed"); return 0; }
        wish = new Wish(); wish.slot = slot; wish.move = h > 1.3 ? Move.HEADER : h > .4 ? Move.VOLLEY : Move.DRIVE;
        wish.wait = Math.max(0, when - wish.move.contact + 1); wish.open = 12;
        return 1;
    }
    private void wishes() {
        if (diver >= 0) dives();
        if (wish == null) return;
        var seat = g.players[wish.slot];
        if (seat == null || g.owner >= 0) { wish = null; return; }
        if (wish.wait > 0) { wish.wait--; return; }
        if (wish.wait == 0) {
            wish.wait = -1;
            seat.stamina -= 8;
            play(wish.slot, wish.move, false);
            if (wish.move == Move.HEADER && seat.player.onGround()) { seat.player.push(0, .38, 0); seat.player.syncVelocity = true; }
            return;
        }
        if (--wish.open < 0) { wish = null; return; }
        if (wish.open > 12 - (wish.move.contact - 2)) return;
        var p = g.where(seat.player); double h = g.ball.y - p.y;
        if (FootballPractice.flat(g.ball.subtract(p)).horizontalDistance() > 1.6 || h > 3 || h < (wish.move == Move.HEADER ? 1 : -.2)) return;
        int slot = wish.slot; var kind = wish.move; wish = null;
        int rating = FootballPractice.shooting(seat.player);
        assisted(slot);
        g.owner = slot;
        var way = g.aimShot(slot, g.look(seat.player), rating);
        seat.shots++; g.shots++;
        if (kind == Move.HEADER) { headed(slot, way, .72 + FootballRatings.shotBoost(rating) * .5); double ahead = Math.abs((slot < XI ? g.venue.maxX() : g.venue.minX()) - g.ball.x); g.velocity = FootballPractice.flat(g.velocity).add(0, .05 - Math.max(0, h - 1) / Math.max(8, ahead), 0); }
        else { contact(slot, false); g.kick(way, 1.05 + FootballRatings.shotBoost(rating)); g.velocity = g.velocity.add(0, seat.player.getXRot() < -12 ? .16 : .02, 0); }
    }
    /** a player in goal throws himself: to the side he is pressing, or to the side of the ball */
    int dive(FootballPractice.Seat seat, int slot) {
        if (slot % XI != 0 || diver >= 0 || seat.stamina < 12 || g.ticks < seat.nextInterception || g.owner == slot) return 0;
        var p = seat.player; var keys = p.getLastClientInput();
        var look = g.look(p); var right = new Vec3(-look.z, 0, look.x);
        double ball = FootballPractice.flat(g.ball.subtract(g.where(p))).dot(right);
        diveSide = keys.right() == keys.left() ? ball >= 0 ? 1 : -1 : keys.right() ? 1 : -1;
        var f = flight(); for (int k = 0; k < 6; k++) f.step(g.venue.y());
        diveHigh = g.owner < 0 && f.at.y - g.venue.y() > .8 || p.getXRot() < -15;
        diver = slot; diveT = 0;
        seat.stamina -= 12; seat.nextInterception = g.ticks + 34;
        var way = g.venue.worldWay(right.scale(diveSide * .78));
        p.setDeltaMovement(way.x, diveHigh ? .34 : .12, way.z); p.syncVelocity = true;
        play(slot, diveHigh ? Move.DIVE_HIGH : Move.DIVE_LOW, diveSide < 0);
        return 1;
    }
    private void dives() {
        var seat = g.players[diver];
        if (seat == null || ++diveT > 13) { diver = -1; return; }
        if (g.owner >= 0) return;
        var p = g.where(seat.player); var look = g.look(seat.player); var right = new Vec3(-look.z, 0, look.x);
        var gloves = p.add(right.scale(diveSide * 1.1 * Math.min(1, diveT / 5.))).add(look.scale(.2)).add(0, diveHigh ? .95 : .3, 0);
        var on = nearest(g.ball.subtract(g.velocity), g.ball, gloves);
        if (Math.hypot(on.x - gloves.x, on.z - gloves.z) > .85 || Math.abs(on.y - gloves.y) > .8) return;
        boolean holds = random.nextDouble() < Math.clamp(FootballPractice.defending(seat.player) * .009 + .45 - g.velocity.horizontalDistance() * .45, .15, .95);
        int slot = diver; diver = -1;
        stopped(slot, on, holds, (int) Math.signum(gloves.z - p.z));
    }

    // ---------------------------------------------------------------- the ball goes out
    private static final class Dead { Restart kind; int slot, age; Vec3 spot; }
    private Dead restart;
    /** true when the match goes on with a throw-in, a corner or a goal kick */
    boolean out(Vec3 before) {
        if (g.kicker < 0) return false;
        boolean home = g.kicker < XI, ends = g.ball.x <= g.venue.minX() + .5 || g.ball.x >= g.venue.maxX() + .5;
        int side = home ? XI : 0; // who takes it
        var d = new Dead();
        double z = g.ball.z >= g.venue.midZ() + .5 ? g.venue.maxZ() - .2 : g.venue.minZ() + 1.2;
        if (!ends) { d.kind = Restart.THROW; d.spot = new Vec3(Math.clamp(g.ball.x, g.venue.minX() + 2, g.venue.maxX() - 1), g.venue.y(), z); }
        else {
            boolean left = g.ball.x <= g.venue.midX(), defends = left == home; // the last touch came from who defends this goal
            double edge = left ? g.venue.minX() + 1.3 : g.venue.maxX() - .3;
            if (defends) { d.kind = Restart.CORNER; d.spot = new Vec3(edge, g.venue.y(), z); }
            else { d.kind = Restart.GOAL_KICK; d.spot = new Vec3(edge + (left ? 4 : -4), g.venue.y(), g.venue.midZ() + .5 + Math.signum(g.ball.z - g.venue.midZ() - .5) * 2.2); }
        }
        d.slot = taker(side, d);
        if (d.slot < 0) return false;
        g.setOwner(-1);
        g.ball = d.spot;
        restart = d;
        if (d.kind == Restart.CORNER) for (int i = side; i < side + XI; i++) if (FootballLineup.position(i).line() == FootballLineup.Line.ATTACK && i != d.slot) send(i, box(i, i % 2 == 0 ? 1.5 : -2.5, 9), 140);
        return true;
    }
    private int taker(int side, Dead d) {
        if (d.kind == Restart.GOAL_KICK) return side;
        int best = -1; double near = Double.MAX_VALUE;
        for (int i = side + 1; i < side + XI; i++) {
            if (body(i) == null) continue;
            double l = FootballPractice.flat(g.position(i).subtract(d.spot)).horizontalDistance();
            if (g.players[i] != null) l = l < 16 ? l - 16 : 999; // a player who is about takes it himself
            if (l < near) { near = l; best = i; }
        }
        return best;
    }
    private Vec3 box(int slot, double off, double depth) { return new Vec3(slot < XI ? g.venue.maxX() + .5 - depth : g.venue.minX() + .5 + depth, g.venue.y(), g.venue.midZ() + .5 + off); }
    /** true while the ball waits to be put back in play */
    boolean dead() {
        if (restart == null) return false;
        var d = restart;
        g.ball = d.spot; g.velocity = Vec3.ZERO;
        if (body(d.slot) == null) { restart = null; return false; }
        double l = FootballPractice.flat(g.position(d.slot).subtract(d.spot)).horizontalDistance();
        d.age++;
        if (g.players[d.slot] != null) {
            if (l < 1.5) { restart = null; g.setOwner(d.slot); hands = d.kind == Restart.THROW; return true; }
            if (d.age > 160) restart = null;
            return true;
        }
        if (l > .75 && d.age < 130) return true;
        if (l > .75) { var to = g.venue.world(d.spot); g.team[d.slot].setPos(to.x, to.y, to.z); }
        restart = null;
        g.setOwner(d.slot);
        if (d.kind == Restart.KICKOFF) return true;
        int slot = d.slot;
        switch (d.kind) {
            case THROW -> {
                int mate = mate(slot, 4, 17);
                var to = mate < 0 ? g.ball.add(sign(slot) * 9, 0, g.ball.z > g.venue.midZ() ? -6 : 6) : g.position(mate).add(g.movement(mate).scale(10));
                hands = true;
                strike(slot, Move.THROW_IN, false, FootballPractice.flat(to.subtract(g.ball)).normalize(), () -> { g.ball = g.ball.with(net.minecraft.core.Direction.Axis.Y, g.venue.y() + 1.9); g.kick(to.subtract(g.ball), .4); g.velocity = loft(to, .4, .4); g.passInFlight = true; });
            }
            case CORNER -> cross(slot);
            case GOAL_KICK -> {
                var to = new Vec3(g.venue.midX() + .5 + sign(slot) * 4, g.venue.y(), g.venue.midZ() + .5 + (random.nextDouble() - .5) * 26);
                strike(slot, Move.DRIVE, false, FootballPractice.flat(to.subtract(g.ball)).normalize(), () -> { contact(slot, false); g.kick(to.subtract(g.ball), 1.05); g.velocity = loft(to, 1.9, 1.05); });
            }
            case KICKOFF -> {}
        }
        return true;
    }
    int crosses;
    /** curled from the wing to where a mate can jump for it */
    void cross(int slot) {
        crosses++;
        var at = box(slot, g.ball.z > g.venue.midZ() ? -1.2 : 2.2, 7.5);
        int best = -1; double near = 26 * 26;
        for (int i = slot < XI ? 1 : XI + 1; i < (slot < XI ? XI : g.team.length); i++) {
            if (i == slot || g.team[i] == null || FootballLineup.position(i).line() == FootballLineup.Line.DEFENSE) continue;
            double l = FootballPractice.flat(g.position(i).subtract(at)).lengthSqr();
            if (l < near) { near = l; best = i; }
        }
        // where the best placed mate can be when it comes down
        Vec3 to = at;
        if (best >= 0) { var run = FootballPractice.flat(at.subtract(g.position(best))); double l = run.horizontalDistance(); if (l > 5.5) to = g.position(best).add(run.scale(5.5 / l)); send(best, to, 45); }
        if (Math.abs(g.ball.x - to.x) + Math.abs(g.ball.z - to.z) < 6) to = at;
        cross(slot, to);
    }
    private void cross(int slot, Vec3 to) {
        // the inside of the right foot from the left wing, the left foot from the other
        boolean left = (g.ball.z > g.venue.midZ()) == slot < XI;
        strike(slot, Move.CROSS, !left, FootballPractice.flat(to.subtract(g.ball)).normalize(), () -> { contact(slot, false); g.kick(to.subtract(g.ball), .85); g.velocity = loft(to, 2.1, .85); g.passInFlight = true; g.passes++; });
    }

    // ---------------------------------------------------------------- goal!
    private boolean homeScored;
    /** the side that conceded starts again from the middle */
    void kickoff() {
        var velocity = Vec3.ZERO;
        g.setOwner(-1);
        g.velocity = velocity;
        for (int i = 0; i < busy.length; i++) busy[i] = 0;
        var d = new Dead();
        d.kind = Restart.KICKOFF;
        d.spot = new Vec3(g.venue.midX() + .5, g.venue.y(), g.venue.midZ() + .5);
        g.ball = d.spot;
        d.slot = taker(homeScored ? XI : 0, d);
        if (d.slot >= 0) restart = d;
    }
    void goal(boolean home, int scorer) {
        homeScored = home;
        g.pause = 64;
        restart = null; header = null; slide = null; wish = null;
        for (int i = 0; i < g.team.length; i++) run[i] = null;
        if (scorer < 0 || scorer < XI != home) scorer = home ? 4 : XI + 4;
        hero = scorer;
    }
    private int hero = -1;
    private void party() {
        int t = 64 - g.pause;
        if (hero < 0) return;
        if (t == 1) CityEffects.sound((ServerLevel) g.marker.level(), null, g.marker.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1.2f, 1.5f);
        boolean home = hero < XI;
        var at = g.position(hero);
        if (t == 2 && g.team[hero] != null) send(hero, new Vec3(home ? g.venue.maxX() - 3 : g.venue.minX() + 4, g.venue.y(), at.z > g.venue.midZ() ? Math.min(at.z + 9, g.venue.maxZ() - 2) : Math.max(at.z - 9, g.venue.minZ() + 3)), 16);
        if (t == 18) { if (g.team[hero] != null) hold(hero, 44, Vec3.ZERO, new Vec3(0, 0, at.z > g.venue.midZ() ? 1 : -1)); play(hero, Move.CELEBRATE, false); }
        int n = 0;
        for (int i = home ? 1 : XI + 1; i < (home ? XI : g.team.length) && n < 4; i++) {
            if (i == hero || g.team[i] == null || FootballLineup.position(i).line() == FootballLineup.Line.DEFENSE) continue;
            n++;
            if (t == 4) send(i, at.add((n - 2) * 1.6, 0, n % 2 == 0 ? 1.8 : -1.8), 26);
            if (t == 24 + n * 2 && !busy(i)) { hold(i, 38 - n * 2, Vec3.ZERO, FootballPractice.flat(at.subtract(g.position(i)))); play(i, Move.CELEBRATE, n % 2 == 0); }
        }
        for (int i = home ? XI : 0, k = 0; i < (home ? g.team.length : XI) && k < 4; i++) {
            if (g.team[i] == null || i % XI != 0 && FootballLineup.position(i).line() != FootballLineup.Line.DEFENSE) continue;
            k++;
            if (t == 12 + k * 4 && !busy(i) || i % XI == 0 && t == 34 && !busy(i)) { hold(i, Math.min(40, g.pause), Vec3.ZERO, g.position(i).subtract(g.ball)); play(i, Move.DESPAIR, false); }
        }
    }

    // ---------------------------------------------------------------- once a tick
    void always() {
        for (int slot = 0; slot < XI * 2; slot += XI) {
            if (g.team[slot] == null || busy(slot) || g.owner == slot || g.pause > 0) continue;
            double danger = Math.abs(g.ball.x - g.position(slot).x);
            if (danger < 30 && (g.ticks + slot) % 10 == 0 && g.motion[slot].horizontalDistance() < .05) play(slot, Move.KEEPER_READY, false);
        }
        if (save != null && ++save.t >= save.ticks) { save = null; }
        slides();
        if (g.pause > 0) party();
    }
    void kicked() { shotAge = 0; misread = 0; weighed = false; }
    /** after the ball has moved one step; true when somebody has changed its way */
    boolean flying(Vec3 before) {
        shotAge++;
        wishes();
        if (g.owner >= 0) return true;
        watch(0); watch(XI);
        if (reach(before)) return true;
        heads(); nod();
        return g.owner >= 0;
    }
    /** nobody may walk off with a ball that a diving keeper, a restart or the net has */
    boolean mayTake(int slot) { return !busy(slot) || save != null && save.slot == slot && save.t > 20; }

    void contact(int slot, boolean soft) { g.contactSound(body(slot), soft); }
    private static void sound(net.minecraft.world.entity.LivingEntity at, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        if (at != null && at.level() instanceof ServerLevel city) CityEffects.sound(city, null, at.blockPosition(), sound, SoundSource.PLAYERS, volume, pitch);
    }
}
