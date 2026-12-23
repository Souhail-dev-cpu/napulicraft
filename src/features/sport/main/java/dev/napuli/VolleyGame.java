package dev.napuli;

import dev.napuli.SportAction.Move;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Volleyball, three against three in the street or six against six in a hall: three touches a side, never two in a row by the same hands, a rally is a
 * point whoever serves. With six everybody keeps his place: 0 and 3 are the hitters of the left, 1 the middle, 2 the opposite, 4 the libero, 5 the setter.
 */
final class VolleyGame extends NetGame {
    static final double NET = 2.43, BALL = .15;
    static final int TO = 15;
    static final int BUMP = 0, SET = 1, SPIKE = 2, DIVE = 3, OVER_NET = 4;
    /** touches of the side that has the ball, who touched last, who tossed it */
    int count, side, lastMan = -1, tossAt = -1, serving; final int[] turn = new int[2];
    int spikes, blocks, dives, aces, faults, netted;
    private final int[] jumped = java.util.stream.IntStream.generate(() -> -99).limit(12).toArray();
    static final int LEFT = 0, MIDDLE = 1, OPPOSITE = 2, SECOND = 3, LIBERO = 4, SETTER = 5;
    final int each; final boolean six; int to = TO; private int blocker = -1;
    private float skill(Man m) { return m.skill >= 0 ? m.skill : skill; }

    VolleyGame(ServerLevel city, Place place) { this(city, place, 3); }
    VolleyGame(ServerLevel city, Place place, int each) { super(city, place, each, 9, 4.5, NET, BALL, "palla_volley"); this.each = each; six = each == 6; for (var m : men) m.home = base(m, false); }
    private Vec3 base(Man m, boolean receive) {
        int s = sign(m.side);
        if (six) { var p = (receive ? RECEIVE : DEFENCE)[m.slot]; return new Vec3(s * p[0], 0, p[1]); }
        return switch (m.slot) { case 0 -> new Vec3(s * (receive ? 4.2 : 2.2), 0, -2.5); case 1 -> new Vec3(s * (receive ? 4.2 : 2.2), 0, 2.5); default -> new Vec3(s * 6.8, 0, 0); };
    }
    private static final double[][] RECEIVE = {{5.8, -3}, {1.7, -1.2}, {2.6, 3.7}, {5.9, 3}, {6.9, 0}, {1.3, 1.2}}, DEFENCE = {{1.6, -3}, {1.4, 0}, {1.6, 3}, {5.5, -3.2}, {7.1, 0}, {5, 3}};
    /** how unwilling somebody is to take a ball that is not of his trade, in metres */
    private double trade(Man m, int kind) {
        if (!six) return m.player == null && m.slot == 2 ? kind == SET ? 1.5 : kind == SPIKE ? 1 : 0 : 0;
        return switch (kind) { case SET -> m.slot == SETTER ? -5 : m.slot == LIBERO ? 0 : 1; case SPIKE -> m.slot <= OPPOSITE ? 0 : m.slot == SECOND ? 2.5 : 9; default -> m.slot == SETTER ? 3 : m.slot == MIDDLE ? 1.5 : m.slot == LIBERO ? -.8 : 0; };
    }
    @Override void restart() { turn[0] = turn[1] = 0; }

    // ---------------------------------------------------------------- the serve
    @Override void nextServe() {
        if (drill >= 0) { launch(); return; }
        serving = server * each + turn[server] % each; if (six && serving % each == LIBERO) { turn[server]++; serving = server * each + turn[server] % each; } live = false; curve = null; next = -1; count = 0; lastMan = -1; tossAt = -1; rally = 0;
        for (var m : men) { m.hitAt = -1; m.busy = 0; if (m == men[serving]) put(m, new Vec3(sign(m.side) * 9.5, 0, 1)); else if (m.player != null) { if (away(m.at, base(m, true)) > 5) put(m, base(m, m.side != server)); } }
        hold(); men[serving].busy = men[serving].player != null ? 0 : 24;
    }
    private void hold() { var m = men[serving]; ball = m.at.add(-sign(m.side) * .35, 1.15, 0); }
    private void toss(Man m) {
        tossAt = ticks; play(m, Move.TOSS, false);
        var from = ball; double t = 11; // up and back to the hand
        curve = new Curve(from, new Vec3(-sign(m.side) * .25 / t, (2.5 - from.y) / t + G * t / 2, 0), ticks + 2);
    }
    /** off = ticks from the best moment */
    private void strike(Man m, double off) {
        play(m, Move.SERVE_HIT, false); m.busy = 12;
        double q = Math.max(0, 1 - Math.max(0, Math.abs(off) - 1) * .22); int s = sign(m.side);
        var to = m.player != null ? looks(m, 6.3) : new Vec3(-s * (4 + random.nextDouble() * 4), radius, (random.nextDouble() - .5) * 7);
        q = Math.clamp(q + (m.serve - .5) * .3, 0, 1);
        double e = m.player != null ? .25 + (1 - q) * 2.2 : .9 - .5 * skill(m);
        to = to.add(error(e), 0, error(e));
        ball = new Vec3(ball.x, Math.max(2.1, ball.y), ball.z);
        // a poor contact does not even get over
        boolean poor = q < .35 && random.nextFloat() < .6f;
        curve = shot(ball, to, .46 + .1 * q, poor ? -1 : NET + .25 + random.nextDouble() * .3, ticks);
        if (poor) curve = new Curve(ball, curve.speed().multiply(.7, .6, .7), ticks);
        live = true; tossAt = -1; side = m.side; count = 3; lastMan = serving; last = m.side; touches++; rally = 1;
        sound(GameSounds.BOUNCE, 1, 1.3f); plan();
        if (m.player != null) say(m, q > .9 ? "Battuta perfetta!" : off < 0 ? "Battuta: presto" : "Battuta: tardi");
    }

    // ---------------------------------------------------------------- who goes for it
    private void plan() {
        next = -1; if (curve == null || !live) return;
        double t = curve.down(radius); var end = curve.at(t); double x = curve.cross();
        boolean passes = x > 0 && x < t;
        int team = passes ? 1 - (curve.from().x < 0 ? 0 : 1) : curve.from().x < 0 ? 0 : 1;
        if (team != side) { side = team; count = 0; lastMan = -1; }
        if (count >= 3 && !passes) return;
        // what they will do with it, and how high
        int kind = count == 0 ? BUMP : count == 1 ? SET : curve.top() > 3.3 && Math.abs(end.x) < 4.2 ? SPIKE : OVER_NET;
        double height = kind == SPIKE ? 2.85 : kind == SET ? 2.1 : .85;
        double at = curve.down(height); if (at < ticks + 2 || kind == SET && curve.top() < 2.3) { at = curve.down(.85); if (kind != BUMP) kind = kind == SPIKE ? OVER_NET : BUMP; }
        if (at < 0) at = t - 1;
        var p = curve.at(at);
        int best = -1; double cost = 1e9;
        for (int i = 0; i < men.length; i++) {
            var m = men[i]; if (m.side != team || i == lastMan || m.body() == null) continue;
            double c = away(m.at, p) * (m.player != null ? .5 : 1) + trade(m, kind); if (m == pupil) c = -50;
            if (c < cost) { cost = c; best = i; }
        }
        next = best; where = kind == SPIKE ? new Vec3(p.x + sign(team) * .35, 0, p.z) : p; when = at;
        if (best < 0) return;
        men[best].kind = kind; men[best].hitAt = -1;
        // out by a good margin: a resident lets it go
        out = count == 0 && men[best].player == null && !inside(end) && (Math.abs(end.x) > half + .5 || Math.abs(end.z) > wide + .5) && random.nextFloat() < .4f + .5f * skill(men[best]);
        if (men[best].player != null) say(men[best], kind == SPIKE ? "TUA! Schiaccia" : kind == SET ? "TUA! Alza" : "TUA!");
    }
    private boolean out;

    // ---------------------------------------------------------------- the touch
    @Override void hit(Man m) {
        int i = index(m); var way = curve == null ? null : curve.at(ticks);
        if (way == null || !live || lastMan == i || m.side != side && way.x * sign(m.side) < -.4) return;
        if (m.side != side) { side = m.side; count = 0; }
        if (count >= 3) return;
        boolean dive = m.kind == DIVE;
        double d = away(way, m.at), reach = dive ? 2.1 : m.player != null ? 1.55 : 1.15;
        if (d > reach || way.y > 3.5) return;
        ball = way; double ideal = m.kind == SPIKE ? 2.85 : m.kind == SET ? 2.05 : .85, q;
        if (m.player != null) q = 1.12 - Math.max(0, d - .55) * .55 - Math.max(0, Math.abs(way.y - ideal) - .2) * .55;
        else q = 1 - (1 - of(m)) * .55 * random.nextDouble() - Math.max(0, curve.speed().horizontalDistance() - .3) * (1.5 - of(m)) * random.nextDouble();
        q += ((m.kind == SPIKE ? m.attack : m.kind == SET ? m.set : m.receive) - .5) * .3;
        if (m.who != null) { if (points[0] + points[1] > to * 1.3) q += m.calm * .14; if (m.calm < -.3f) q += (random.nextDouble() - .5) * .3; }
        if (dive) { q *= .7; dives++; }
        q = Math.clamp(q, 0, 1);
        int s = sign(m.side); count++; lastMan = i; last = m.side; touches++; rally++;
        int kind = m.kind == DIVE ? BUMP : m.kind; if (count == 3 && kind != SPIKE) kind = OVER_NET;
        String word = ""; blocker = -1; if (kind == SET && q > .5) m.sets++; if (kind == BUMP && q > .5) m.bumps++;
        switch (kind) {
            case BUMP -> { double e = .25 + (1 - q) * 2.6; curve = arc(ball, new Vec3(s * 1.3 + error(e), 2.05, .4 + error(e)), 4.7 - (1 - q), ticks); word = q > .75 ? "Bel bagher!" : "Bagher"; }
            case SET -> { double e = .15 + (1 - q) * 1.3; double z = mate(i); curve = arc(ball, new Vec3(s * Math.max(.5, .95 + error(e)), 2.05, z + error(e)), 4.6, ticks); word = q > .75 ? "Alzata perfetta!" : "Alzata"; }
            case OVER_NET -> { var to = m.player != null ? looks(m, 6) : new Vec3(-s * (4 + random.nextDouble() * 4), radius, (random.nextDouble() - .5) * 7); double e = .5 + (1 - q) * 1.6; curve = arc(ball, to.add(error(e), 0, error(e)), Math.max(3.9, ball.y + .8), ticks); if (curve.at(curve.cross()).y < NET + .3 && q > .2) curve = arc(ball, to, 5, ticks); word = "Di là"; }
            default -> { spikes++; word = spike(m, q, s); }
        }
        if (m.player != null) say(m, word);
        if (m == pupil && (drill == 1 || drill == 2 || drill == 4)) rep(q > (drill == 4 ? .3 : .55));
        sound(GameSounds.BOUNCE, kind == SPIKE ? 1.4f : .8f, kind == SPIKE ? .8f : 1.35f);
        plan();
    }
    private double mate(int from) { // the hitter farthest from the setter, on his side of the court
        if (six) { // left, middle or right: the same answer as long as nobody touches the ball
            int a = from / each * each, r = new java.util.Random(rallies * 7919L + rally * 31L).nextInt(100);
            for (int k = LEFT; k <= OPPOSITE; k++) if (men[a + k].player != null && r < 58 && men[a + k].cold <= 0) return HIT[k];
            r = r * 7 % 100; return HIT[r < 42 ? LEFT : r < 62 ? MIDDLE : OPPOSITE];
        }
        // more often than not it goes to whoever is at the keys
        if ((rallies * 7 + rally) % 5 < 3) for (int i = 0; i < 6; i++) if (i != from && men[i].player != null && men[i].side == men[from].side) return men[i].at.z >= 0 ? 2.7 : -2.7;
        double best = 2.7, far = -1; for (int i = 0; i < 6; i++) if (i != from && men[i].side == men[from].side) { double z = men[i].at.z >= 0 ? 2.7 : -2.7, d = Math.abs(men[i].at.x) < 6 ? Math.abs(z - men[from].at.z) + (men[i].player != null ? 2 : 0) : -.5; if (d > far) { far = d; best = z; } }
        return best;
    }
    private static final double[] HIT = {-2.9, 0, 2.9};
    private String spike(Man m, double q, int s) {
        Vec3 to;
        if (m.player != null) to = looks(m, Math.clamp(5.2 + m.player.getXRot() * -.06, 3, 8));
        else { to = null; double gap = -1; for (int k = 0; k < 6; k++) { var c = new Vec3(-s * (3.5 + random.nextDouble() * 4.6), radius, (random.nextDouble() - .5) * 8); double g = 99; for (var o : men) if (o.side != m.side) g = Math.min(g, away(o.at, c)); if (g > gap && (to == null || random.nextFloat() < .3f + .7f * of(m))) { gap = g; to = c; } } }
        if (drill == 4 && m.side != pupil.side) { boolean net = Math.abs(pupil.at.x) < 2.2; to = net ? new Vec3(-s * 5.5, radius, pupil.at.z * .9) : new Vec3(pupil.at.x, radius, pupil.at.z).add((random.nextDouble() - .5) * 2.2, 0, (random.nextDouble() - .5) * 2.6); q = Math.min(q, .55); }
        double e = m.player != null ? .2 + (1 - q) * 1.9 : .25 + (1 - q) * 1.6; to = to.add(error(e), 0, error(e));
        var c = shot(ball, to, .42 + .2 * q, q < .25 ? -1 : NET + .16, ticks);
        double x = c.cross(); var over = c.at(x);
        // hands over the net on the way
        for (int i = 0; i < men.length; i++) if (men[i].side != m.side) {
            double t = x - jumped[i]; if (t < 3 || t > 13 || Math.abs(men[i].at.x) > 1.5) continue;
            if (Math.abs(men[i].at.z - over.z) > .75 || over.y > NET + .75 || random.nextFloat() > (men[i].player != null ? .8f : six ? .16f + .26f * skill(men[i]) : .3f + .25f * skill) + (men[i].block - .5f) * .4f) continue;
            blocks++; men[i].blocks++; blocker = i; over = new Vec3(s * .06, over.y, over.z); curve = new Curve(over, new Vec3(s * (.06 + random.nextDouble() * .16), random.nextDouble() * .2 - .04, (random.nextDouble() - .5) * .1), ticks);
            ball = over; side = 1 - m.side; last = men[i].side; count = 3; lastMan = -1; say(men[i], "MURO!"); say(m, "Murato!");
            sound(GameSounds.BOUNCE, 1.4f, .7f); blocked = true; if (drill == 4 && men[i] == pupil) rep(true); return "Murato!";
        }
        curve = c; return q > .8 ? "SCHIACCIATA!" : "Schiacciata";
    }
    /** who plays with somebody at the keys does his best */
    private float of(Man m) { if (m.skill >= 0) return m.skill; for (var o : men) if (o.player != null && o.side == m.side) return Math.min(.97f, skill + .3f); return skill; }
    private boolean blocked;
    private int index(Man m) { for (int i = 0; i < men.length; i++) if (men[i] == m) return i; return -1; }

    // ---------------------------------------------------------------- the point
    @Override void touchedNet() { netted++; say(last, "Rete!"); }
    @Override void landed(Vec3 at) {
        if (drill >= 0) { live = false; next = -1; int fell = at.x < 0 ? 0 : 1; boolean in = inside(at); rep(drill == 0 || drill == 3 ? in && fell != pupil.side && last == pupil.side : drill == 4 && (blocker >= 0 && men[blocker] == pupil ? in && fell != pupil.side : !in && last != pupil.side)); return; }
        for (int i = 0; i < men.length; i++) if (next == i && men[i].player != null && men[i].hitAt < 0) men[i].cold = 3; else if (men[i].cold > 0) men[i].cold--;
        live = false; next = -1; longest = Math.max(longest, rally); rallies++;
        int fell = at.x < 0 ? 0 : 1; boolean in = inside(at); int to = in ? 1 - fell : 1 - last;
        if (rally == 1) { if (to == server) aces++; else faults++; }
        if (blocker >= 0 && men[blocker].side == to) men[blocker].points++; else if (lastMan >= 0 && men[lastMan].side == to) { men[lastMan].points++; if (rally == 1) men[lastMan].aces++; } else if (lastMan >= 0) men[lastMan].errors++; blocker = -1;
        String how = blocked ? "Punto! Muro vincente" : !in ? "Fuori!" : rally == 1 && to == server ? "ACE!" : fell == last && to != last ? "Punto regalato" : "PUNTO!"; blocked = false;
        point(to, how);
    }
    private void point(int to, String how) {
        points[to]++; say(to, how); say(1 - to, how.equals("PUNTO!") ? "Punto loro" : "Punto loro: " + how.replace("Punto! ", "").toLowerCase(java.util.Locale.ROOT)); pause = 50;
        if (to != server) { server = to; turn[to]++; }
        for (var m : men) m.hitAt = -1;
        boolean end = points[to] >= this.to && points[to] - points[1 - to] >= 2 || points[to] >= this.to + 2;
        if (!end) return;
        over = 1; pause = 0;
        for (var m : men) { play(m, m.side == to ? Move.CELEBRATE : Move.DESPAIR, false); m.busy = 44; say(m, m.side == to ? "VITTORIA!" : "Sconfitta"); finished.accept(m, m.side == to); }
    }

    // ---------------------------------------------------------------- the residents
    @Override void brain(Man m) {
        int i = index(m), s = sign(m.side);
        if (over > 0) { step(m, Vec3.ZERO); return; }
        if (!live) {
            if (i == serving && pause == 0) {
                face(m, new Vec3(-s, 0, 0), 30);
                if (tossAt < 0) { hold(); if (m.busy == 0) toss(m); }
                else if (ticks - tossAt == 10) strikeAt = ticks + 3;
                if (strikeAt == ticks) { strikeAt = -1; strike(m, 0); }
                return;
            }
            run(m, base(m, m.side != server), .13); face(m, new Vec3(-s, 0, 0), 20); if (m.motion.horizontalDistance() < .03) ready(m, Move.VOLLEY_READY); return;
        }
        double speed = .2 + .06 * skill(m) + .012 * m.press;
        if (i == next && !out) {
            var goal = where; double left = when - ticks;
            if (m.kind == SPIKE) { // wait three metres back, then two long steps and up
                if (left > 17) goal = new Vec3(where.x + s * 2.2, 0, where.z); else speed = .23;
            }
            var to = flat(goal.subtract(m.at)); double far = to.horizontalDistance();
            var move = m.kind == SPIKE ? Move.SPIKE : m.kind == SET ? Move.VOLLEY_SET : Move.BUMP;
            int lead = (int) Math.round(move.contact - LATE);
            if (m.busy == 0 && m.hitAt < 0) {
                if (left <= 7 && far > 1 && far < 2.3 + m.press * .5 && where.y < 1.2 && m.kind != SPIKE && m.kind != SET) { m.kind = DIVE; m.hitAt = (int) Math.ceil(when); m.busy = 32; play(m, Move.BUMP_DIVE, false); face(m, to, 180); m.aim = to.scale(.75 / Math.max(3, left)); return; }
                if (left <= lead) { if (far < 1.2) { m.hitAt = Math.max(ticks + 1, (int) Math.round(when)); play(m, move, false); m.busy = move.ticks - 4; } }
            }
            if (m.kind == DIVE) { if (m.busy > 24) step(m, m.aim); return; }
            if (far > 1.2 && m.kind != SPIKE) face(m, to, 40); else face(m, m.kind == SET ? new Vec3(-s * .2, 0, mate(i) > m.at.z ? 1 : -1) : new Vec3(-s, 0, 0), 25);
            run(m, goal, speed);
            if (m.busy == 0 && m.motion.horizontalDistance() < .04) ready(m, Move.VOLLEY_READY);
            return;
        }
        // the others: at the net against an attack, near the hitter to cover him, back home
        var goal = base(m, false);
        if (m.busy > 24 && m.kind == DIVE) return;
        boolean attack = side != m.side && next >= 0 && men[next].kind == SPIKE && count == 2;
        if (attack) {
            boolean blocker = six ? m.slot == MIDDLE || m.slot != SECOND && m.slot < LIBERO && Math.abs(HIT[m.slot] - where.z) < 3 : m.slot < 2 && Math.abs(m.at.z - where.z) <= Math.abs(men[m.side * 3 + 1 - m.slot].at.z - where.z);
            if (blocker) {
                goal = new Vec3(s * .75, 0, where.z + (!six || Math.abs(where.z) < 1.5 && m.slot == MIDDLE ? 0 : m.slot == MIDDLE ? where.z > 0 ? -.45 : .45 : where.z > 0 ? .4 : -.4));
                if (m.busy == 0 && when - ticks <= 3 && away(m.at, goal) < .9 && random.nextFloat() < .25f + .5f * skill(m)) { jumped[i] = ticks; m.busy = 16; play(m, Move.BLOCK, false); }
            } else goal = new Vec3(s * 6, 0, m.slot == 2 ? -where.z * .5 : -where.z * .8);
        } else if (six) {
            if (side == m.side && m.slot <= OPPOSITE && count >= 1) goal = new Vec3(s * (m.slot == MIDDLE ? 2.7 : 3.4), 0, HIT[m.slot] * 1.1);
            else if (side == m.side && m.slot == SETTER) goal = new Vec3(s * 1.3, 0, .8);
            else if (side == m.side && count == 0) goal = base(m, true);
        } else if (side != m.side) goal = new Vec3(s * (m.slot == 2 ? 6.6 : 4.6), 0, m.slot == 2 ? 0 : m.slot == 0 ? -2.4 : 2.4);
        else if (count == 1 && m.slot < 2) goal = new Vec3(s * 3.3, 0, m.slot == 0 ? -3 : 3);
        run(m, goal, .17); face(m, flat(ball.subtract(m.at)), 20);
        if (m.busy == 0 && m.motion.horizontalDistance() < .04) ready(m, Move.VOLLEY_READY);
    }
    private int strikeAt = -1;

    // ---------------------------------------------------------------- the player
    /** 0 pass or set, 1 spike or block, 2 dive; the same first button serves */
    @Override void act(Man m, int what, int dir) {
        int i = index(m); if (over > 0) return;
        if (!live) {
            if (i != serving || pause > 0) return;
            if (tossAt < 0) { hold(); toss(m); } else if (ticks - tossAt > 3 && strikeAt < 0) { off = ticks - tossAt - 11; if (Math.abs(off) < 8) strike(m, off); }
            return;
        }
        if (m.busy > 0 || m.hitAt >= 0) return;
        if (what == 1) {
            boolean mine = curve.at(ticks + 7).x * sign(m.side) > -.2 && lastMan != i && !(side != m.side && next >= 0);
            play(m, mine ? Move.SPIKE : Move.BLOCK, false); m.busy = 15; if (m.player.onGround()) leap(m.player, .46, new Vec3(mine ? -sign(m.side) * .08 : 0, 0, 0));
            if (!mine) { jumped[i] = ticks; return; }
            m.kind = SPIKE; m.hitAt = meet(m, 4, 13, 2.85, 2.1, 3.5, 1.5); if (m.hitAt < 0) say(m, "A vuoto"); return;
        }
        if (what == 2) {
            var to = flat(where.subtract(m.at)); var way = next == i || to.horizontalDistance() < 4 && side == m.side ? to.normalize() : flat(place.localWay(m.player.getLookAngle())).normalize();
            play(m, Move.BUMP_DIVE, false); m.busy = 26; leap(m.player, .12, way.scale(.42)); m.kind = DIVE; var stay = m.motion; m.motion = way.scale(.32); m.hitAt = meet(m, 3, 12, .5, .1, 1.6, 2.1); m.motion = stay; return;
        }
        if (lastMan == i) { say(m, "Non due volte di fila!"); return; }
        int low = meet(m, 2, 9, .85, .25, 1.6, 1.55), high = meet(m, 2, 9, 2.1, 1.5, 2.7, 1.35);
        boolean set = high >= 0 && (count == 1 || low < 0);
        m.kind = set ? SET : BUMP; m.hitAt = set ? high : low; m.busy = m.hitAt < 0 ? 8 : m.hitAt - ticks + 5; play(m, set ? Move.VOLLEY_SET : Move.BUMP, false);
        if (m.hitAt < 0) say(m, side == m.side && next == i && away(where, m.at) < 1.6 ? "Troppo presto" : "Troppo lontano");
    }
    // ---------------------------------------------------------------- training
    /** 0 serve, 1 reception, 2 set, 3 spike, 4 block and defence; -1 = a match */
    int drill = -1, tries, good; Man pupil; int reps = 10; java.util.function.IntConsumer trained = n -> {};
    void train(int what, Man who) { drill = what; pupil = who; tries = good = 0; live = false; pause = 40; over = 0; curve = null; points[0] = points[1] = 0; }
    private void rep(boolean well) {
        tries++; if (well) good++; points[pupil.side] = good; points[1 - pupil.side] = tries - good; say(pupil, well ? "Bene! " + good + "/" + tries : "No · " + good + "/" + tries); live = false; next = -1; pause = 42;
        if (tries >= reps) { int n = good; drill = -1; pupil = null; over = 1; pause = 0; trained.accept(n); }
    }
    private void launch() {
        int s = sign(pupil.side); count = 0; lastMan = -1; tossAt = -1; rally = 1; next = -1; rallies++; blocker = -1; for (var m : men) { m.hitAt = -1; m.busy = 0; }
        var at = pupil.at; double z = Math.clamp(pupil.at.z, -3.4, 3.4);
        if (drill == 0) { server = pupil.side; serving = index(pupil); live = false; curve = null; put(pupil, new Vec3(s * 9.5, 0, 1)); hold(); return; }
        live = true; serving = -1; server = 1 - pupil.side;
        switch (drill) {
            case 1 -> { ball = new Vec3(-s * 9, 2.5, (random.nextDouble() - .5) * 5); curve = shot(ball, new Vec3(s * Math.clamp(Math.abs(at.x) + (random.nextDouble() - .5) * 2.4, 4, 8), radius, Math.clamp(z + (random.nextDouble() - .5) * 3.4, -3.9, 3.9)), .44, NET + .5, ticks); side = last = 1 - pupil.side; count = 3; }
            case 2 -> { ball = new Vec3(s * 6.4, .9, (random.nextDouble() - .5) * 6); curve = arc(ball, new Vec3(s * (1.2 + random.nextDouble()), 2.05, .4 + (random.nextDouble() - .5) * 2.4), 4.9, ticks); side = last = pupil.side; count = 1; lastMan = pupil.side * each + (pupil.slot == each - 2 ? 0 : each - 2); }
            default -> { int who = drill == 3 ? pupil.side : 1 - pupil.side, k = sign(who); double to = drill == 3 ? six && pupil.slot <= OPPOSITE ? HIT[pupil.slot] : pupil.at.z >= 0 ? 2.7 : -2.7 : six && pupil.slot <= OPPOSITE ? HIT[pupil.slot] : z > 1.4 ? 2.9 : z < -1.4 ? -2.9 : 0;
                ball = new Vec3(k * 1.2, 2.1, to > 1.5 ? -1 : 1); curve = arc(ball, new Vec3(k * .95, 2.05, to), 4.7, ticks); side = last = who; count = 2; lastMan = who * each + each - 1; if (men[lastMan] == pupil) lastMan = who * each; }
        }
        sound(GameSounds.BOUNCE, 1, 1.3f); plan();
    }

    /** eight seconds to serve, as in the rules: nobody waits for ever for a player who does not */
    static final int SERVE_TIME = 8 * 20; private int waited;
    private double off;
    @Override void tick() {
        super.tick();
        if (serving < 0) return;
        if (live || pause > 0 || over > 0 || men[serving].player == null) waited = 0;
        else if (++waited == SERVE_TIME - 60) say(men[serving], "Batti: tre secondi!");
        else if (waited >= SERVE_TIME) {
            waited = 0; tossAt = -1; curve = null; if (drill >= 0) { rep(false); return; }
            faults++; men[serving].errors++; rallies++; point(1 - server, "Otto secondi"); return;
        }
        if (!live && tossAt >= 0 && ticks - tossAt > 19) { tossAt = -1; curve = null; if (men[serving].player != null) say(men[serving], "Riprova la battuta"); hold(); }
        if (!live && tossAt < 0 && over == 0 && pause == 0) { hold(); if (men[serving].player != null && away(men[serving].at, new Vec3(sign(server) * 9.5, 0, 1)) > 4) put(men[serving], new Vec3(sign(server) * 9.5, 0, 1)); }
    }
    @Override int[] view(Man m) {
        int i = index(m);
        int s = over > 0 ? OVER : !live ? pause > 0 || i != serving ? WAIT : tossAt < 0 ? SERVE : TOSS : next == i ? YOURS : PLAY;
        return new int[] {0, s, points[m.side], points[1 - m.side], server == m.side ? 1 : 0, 0, 0, s == YOURS ? m.kind : -1, side == m.side ? count : 0, s == YOURS ? (int) (when - ticks) : 0};
    }
}
