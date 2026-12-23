package dev.napuli;

import dev.napuli.SportAction.Move;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Tennis one against one on a singles court: fifteen, thirty, forty, advantage; two balls to serve, one bounce to answer; first to two games. */
final class TennisGame extends NetGame {
    static final double NET = .95, BALL = .07, BOX = 6.4;
    static final int GAMES = 2, DRIVE = 0, LOB = 1, SMASH = 2;
    final int[] games = new int[2];
    int bounces, tossAt = -1, balls, served, struck, aces, faults, winners;
    private int strikeAt = -1; private boolean serve; private double boxZ;

    TennisGame(ServerLevel city, Place place) { super(city, place, 1, 11.885, 4.115, NET, BALL, "palla_tennis"); for (var m : men) m.home = new Vec3(sign(m.side) * 12.2, 0, 0); }
    @Override void restart() { games[0] = games[1] = 0; server = random.nextInt(2); served = 0; }
    @Override Vec3 bounced(Vec3 v) { return Math.abs(v.y) < .05 ? new Vec3(v.x * .92, 0, v.z * .92) : new Vec3(v.x * .6, -v.y * .62, v.z * .6); }

    // ---------------------------------------------------------------- the serve
    /** from the right for an even score, from the left for an odd one */
    private double corner() { return (points[0] + points[1]) % 2 == 0 ? 1 : -1; }
    private Vec3 from() { int s = sign(server); return new Vec3(s * 12.1, 0, -s * corner() * 1.2); }
    @Override void nextServe() {
        live = false; curve = null; next = -1; bounces = 0; tossAt = strikeAt = -1; rally = 0; serve = false;
        put(men[server], from()); var r = men[1 - server]; int s = sign(r.side);
        r.home = new Vec3(s * 12.4, 0, -s * corner() * 2.4);
        if (r.player != null && away(r.at, r.home) > 5) put(r, r.home);
        men[server].busy = men[server].player != null ? 0 : 26; for (var m : men) m.hitAt = -1; hold();
    }
    private void hold() { var m = men[server]; ball = m.at.add(-sign(m.side) * .35, 1.2, 0); }
    private void toss(Man m) {
        tossAt = ticks; play(m, Move.TOSS, false); double t = 11;
        curve = new Curve(ball, new Vec3(-sign(m.side) * .3 / t, (2.65 - ball.y) / t + G * t / 2, 0), ticks + 2);
    }
    private void strike(Man m, double off) {
        play(m, Move.SERVE_HIT, false); m.busy = 10; int s = sign(m.side);
        double q = Math.max(0, 1 - Math.max(0, Math.abs(off) - 1) * .24); boxZ = s * corner(); // the box across
        double e = m.player != null ? .2 + (1 - q) * 1.5 : (balls == 0 ? .75 : .4) - .3 * skill;
        double z = boxZ * (.7 + random.nextDouble() * 2.7);
        if (m.player != null) { var l = looks(m, 5); z = l.z * boxZ > .3 ? l.z : boxZ * 1.2; }
        var to = new Vec3(-s * (5.3 + error(e)), radius, z + error(e));
        ball = new Vec3(ball.x, Math.max(2.35, ball.y), ball.z);
        curve = shot(ball, to, balls == 0 ? .8 + .28 * q : .66, q < .3 ? NET - .2 : NET + .12, ticks);
        live = true; serve = true; tossAt = -1; bounces = 0; last = m.side; rally = 1; touches++; struck = ticks;
        sound(GameSounds.BAT, .8f, 1.5f); plan();
        if (m.player != null) say(m, q > .9 ? "Servizio perfetto!" : off < 0 ? "Servizio: presto" : "Servizio: tardi");
    }

    // ---------------------------------------------------------------- where to meet it: after the bounce, as it comes down again
    private Curve after() { double t = curve.down(radius); var v = curve.speed().add(0, -G * (t - curve.since()), 0); var at = curve.at(t); return new Curve(new Vec3(at.x, radius, at.z), bounced(v), Math.ceil(t)); }
    private void plan() {
        next = -1; if (curve == null || !live) return;
        int team = 1 - last; var m = men[team]; var end = curve.at(curve.down(radius)); var c = curve;
        out = false;
        if (bounces == 0) {
            if (end.x * sign(team) < 0) return; // it does not get there
            boolean good = serve ? Math.abs(end.x) < BOX + radius && end.z * boxZ > -radius && Math.abs(end.z) < wide + radius : inside(end);
            out = !good && random.nextFloat() < .3f + .6f * skill; c = after();
        }
        // a high one near the net is smashed out of the air
        double sky = curve.down(2.5);
        if (!serve && bounces == 0 && sky > ticks + 8 && curve.top() > 3.2 && Math.abs(curve.at(sky).x) < 7 && curve.at(sky).x * sign(team) > 0 && away(curve.at(sky), m.at) < (sky - ticks) * .2) { next = team; when = sky; where = curve.at(sky); m.kind = SMASH; tell(m); return; }
        double high = Math.min(.95, c.top() - .03), t = c.down(high); if (t < ticks + 1) t = Math.min(c.down(.3), ticks + 3);
        // too far to wait there: take it lower
        next = team; when = t; where = c.at(t); m.kind = DRIVE;
        double need = away(m.at, where) / .24; if (ticks + need > t) { double low = c.down(.35); if (low > t) { when = low; where = c.at(low); } }
        tell(m);
    }
    private boolean out;
    private void tell(Man m) { if (m.player != null) say(m, m.kind == SMASH ? "TUA! Smash" : "TUA!"); m.hitAt = -1; }

    // ---------------------------------------------------------------- the stroke
    @Override void hit(Man m) {
        if (curve == null || !live || last == m.side || serve && bounces == 0) return;
        var at = curve.at(ticks); double d = away(at, m.at); if (d > 2 || at.x * sign(m.side) < -.3) return;
        ball = at; int s = sign(m.side); double q;
        if (m.player != null) q = 1.1 - Math.max(0, Math.abs(d - .85) - .45) * .7 - Math.max(0, Math.abs(ball.y - (m.kind == SMASH ? 2.5 : .95)) - .4) * .5;
        else q = 1 - (1 - skill) * .6 * random.nextDouble() - Math.max(0, d - 1) * .3 - Math.max(0, curve.speed().horizontalDistance() - .5) * (1.2 - skill) * random.nextDouble();
        q = Math.clamp(q, 0, 1);
        Vec3 to; var o = men[1 - m.side];
        if (m.player != null) to = looks(m, m.aim == null ? 8.6 : m.aim.x);
        else { double z = o.at.z > 0 ? -1 : 1; to = new Vec3(-s * (6.5 + random.nextDouble() * 4), radius, random.nextFloat() < .35f + .5f * skill ? z * (1.8 + random.nextDouble() * 2) : (random.nextDouble() - .5) * 5); }
        double e = m.player != null ? .15 + (1 - q) * 2 : .5 + (1 - q) * 2.2 + Math.min(.9, rally * .05);
        to = to.add(error(e), 0, error(e));
        rally++; last = m.side; bounces = 0; serve = false; touches++; struck = ticks;
        if (m.kind == LOB) curve = arc(ball, new Vec3(-s * 10.3 + error(e), radius, to.z), 6.5, ticks);
        else curve = shot(ball, to, m.kind == SMASH ? .85 : .58 + .24 * q, q < .2 || m.player == null && random.nextFloat() < .1f - .08f * skill ? NET - .25 : NET + .18 + random.nextDouble() * .35, ticks);
        sound(GameSounds.BAT, m.kind == SMASH ? 1.2f : .7f, 1.45f + random.nextFloat() * .1f);
        if (m.player != null) say(m, q > .85 ? m.kind == SMASH ? "SMASH!" : m.kind == LOB ? "Gran pallonetto!" : "Colpo perfetto!" : q > .5 ? "Buono" : "Sporco");
        plan();
    }

    // ---------------------------------------------------------------- the point
    @Override void touchedNet() { if (serve) fault("Rete"); else { say(last, "Rete!"); lose(last, "Rete"); } }
    private void fault(String why) {
        live = false; serve = false; next = -1; faults++;
        if (balls == 0) { balls = 1; say(server, why + ": seconda palla"); pause = 34; } else { balls = 0; lose(server, "Doppio fallo"); }
    }
    @Override void landed(Vec3 at) {
        int fell = at.x < 0 ? 0 : 1; bounces++;
        if (bounces == 1) {
            if (serve) { if (fell == server || Math.abs(at.x) > BOX + radius || at.z * boxZ < -radius || Math.abs(at.z) > wide + radius) { fault(fell == server ? "Rete" : "Fuori"); return; } balls = 0; }
            else if (fell == last || !inside(at)) { say(last, "Fuori!"); lose(last, "Fuori"); return; }
            int kept = next; plan(); if (next < 0) next = kept; return;
        }
        if (rally == 1) aces++; else winners++;
        lose(1 - last, rally == 1 ? "ACE!" : "Vincente!");
    }
    private void lose(int who, String how) {
        live = false; next = -1; serve = false; balls = 0; rallies++; longest = Math.max(longest, rally); pause = 56;
        int won = 1 - who; points[won]++; for (var m : men) m.hitAt = -1;
        String tell = how.equals("Doppio fallo") ? how : how;
        if (points[won] >= 4 && points[won] - points[who] >= 2) {
            games[won]++; points[0] = points[1] = 0; server = 1 - server; served++;
            say(won, "GIOCO! " + games[won] + "-" + games[who]); say(who, "Gioco suo, " + games[who] + "-" + games[won]);
            if (games[won] == GAMES) { over = 1; pause = 0; for (var m : men) { play(m, m.side == won ? Move.CELEBRATE : Move.DESPAIR, false); m.busy = 44; finished.accept(m, m.side == won); } }
        } else { say(won, tell + " Punto tuo"); say(who, tell + " Punto suo"); }
    }
    static String call(int a, int b) { if (a >= 3 && b >= 3) return a == b ? "40" : a > b ? "V" : "-"; return String.valueOf(new int[] {0, 15, 30, 40}[Math.min(a, 3)]); }

    // ---------------------------------------------------------------- the resident
    /** hand = which side of the body the ball passes: +1 right */
    private double hand(Man m, Vec3 at) { return (at.z - m.at.z) * -sign(m.side); }
    @Override void brain(Man m) {
        int s = sign(m.side);
        if (over > 0) { step(m, Vec3.ZERO); return; }
        if (!live) {
            if (m.side == server && pause == 0) {
                face(m, new Vec3(-s, 0, 0), 30);
                if (tossAt < 0) { hold(); if (m.busy == 0) toss(m); } else if (ticks - tossAt == 10) strikeAt = ticks + 3;
                if (strikeAt == ticks) { strikeAt = -1; strike(m, 0); }
                return;
            }
            run(m, m.home, .13); face(m, new Vec3(-s, 0, 0), 20); if (m.motion.horizontalDistance() < .03) ready(m, Move.TENNIS_READY); return;
        }
        if (next == m.side && !out) {
            // beside the ball, not on it
            double hand = hand(m, where) >= 0 ? 1 : -1; boolean smash = m.kind == SMASH;
            var goal = new Vec3(where.x + s * (smash ? .1 : .25), 0, where.z + s * hand * (smash ? .15 : .85));
            double left = when - ticks, far = away(m.at, goal);
            var move = smash ? Move.SMASH : hand > 0 ? Move.FOREHAND : Move.BACKHAND;
            if (m.busy == 0 && left <= move.contact - LATE && far < 1.3) { m.hitAt = Math.max(ticks + 1, (int) Math.round(when)); play(m, move, false); m.busy = move.ticks - 5; }
            if (far > 1.6) face(m, flat(goal.subtract(m.at)), 40); else face(m, new Vec3(-s, 0, 0), 30);
            // the eyes of a beginner need a moment
            if (ticks - struck > 9 - 7 * skill) run(m, goal, .2 + .07 * skill); else step(m, m.motion.scale(.8));
            if (m.busy == 0 && m.motion.horizontalDistance() < .04) ready(m, Move.TENNIS_READY);
            return;
        }
        run(m, new Vec3(s * 12, 0, live && curve != null ? Math.clamp(ball.z * .3, -1.2, 1.2) : 0), .17); face(m, new Vec3(-s, 0, 0), 25);
        if (m.busy == 0 && m.motion.horizontalDistance() < .04) ready(m, Move.TENNIS_READY);
    }

    // ---------------------------------------------------------------- the player
    /** 0 drive or serve, 1 lob; dir: 1 long, 2 short */
    @Override void act(Man m, int what, int dir) {
        if (over > 0) return;
        if (!live) {
            if (m.side != server || pause > 0) return;
            if (tossAt < 0) { hold(); toss(m); } else { double off = ticks - tossAt - 11; if (off > -8 && off < 8) strike(m, off); }
            return;
        }
        if (m.busy > 0 || m.hitAt >= 0 || what > 1) return;
        m.aim = new Vec3(dir == 1 ? 10.3 : dir == 2 ? 4 : 8.4, 0, 0);
        if (last == m.side || serve && bounces == 0) { var c = curve; if (last != m.side) { // the answer to a serve is prepared before the bounce
                curve = after(); int t = curve.since() > ticks + 9 ? -1 : wait(m); curve = c; swing(m, what, t); return; } m.busy = 6; play(m, Move.FOREHAND, false); return; }
        int t = meet(m, 2, 9, .95, .15, 2.9, 1.9);
        if (t < 0 && bounces == 0 && curve.down(radius) < ticks + 9) { var c = curve; curve = after(); t = wait(m); curve = c; }
        swing(m, what, t);
    }
    private int wait(Man m) { int from = Math.max(1, (int) curve.since() - ticks + 1); return meet(m, from, from + 9, .95, .15, 1.8, 1.9); }
    private void swing(Man m, int what, int t) {
        var at = t < 0 ? ball : curve.at(t); boolean smash = t >= 0 && curve.at(t).y > 2 && what == 0;
        m.kind = smash ? SMASH : what == 1 ? LOB : DRIVE; m.hitAt = t; m.busy = t < 0 ? 9 : t - ticks + 5;
        play(m, smash ? Move.SMASH : hand(m, at) >= 0 ? Move.FOREHAND : Move.BACKHAND, false);
        if (t < 0) say(m, next == m.side && away(where, m.at) < 2 ? "Troppo presto" : "Troppo lontano");
    }
    @Override void tick() {
        super.tick();
        if (!live && tossAt >= 0 && ticks - tossAt > 19) { tossAt = -1; curve = null; hold(); if (men[server].player != null) say(men[server], "Riprova il servizio"); }
        if (!live && tossAt < 0 && over == 0 && pause == 0) { hold(); if (men[server].player != null && away(men[server].at, from()) > 2.5) put(men[server], from()); }
    }
    @Override int[] view(Man m) {
        int a = m.side, b = 1 - a;
        int s = over > 0 ? OVER : !live ? pause > 0 || a != server ? WAIT : tossAt < 0 ? SERVE : TOSS : next == a ? YOURS : PLAY;
        return new int[] {1, s, points[a], points[b], server == a ? 1 : 0, games[a], games[b], s == YOURS ? m.kind : -1, balls, s == YOURS ? (int) (when - ticks) : 0};
    }
}
