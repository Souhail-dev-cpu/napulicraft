package dev.napuli;

import dev.napuli.SportAction.Move;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * Judo: take hold of the jacket, break the other's balance by pulling at the right beat, then throw. A clean throw is ippon and ends it;
 * two half ones, waza-ari, are worth the same.
 */
final class JudoMatch extends Duel {
    enum Throw {
        OSOTO("O-soto-gari", Move.OSOTO, Move.FALL_BACK, 40, 62, 0), SEOI("Ippon-seoi-nage", Move.SEOI, Move.FALL_OVER, 34, 55, 1.75), SWEEP("De-ashi-barai", Move.SWEEP, Move.FALL_SIDE, 18, 72, 0);
        final String title; final Move tori, uke; final int ippon, wazaari; final double carries;
        Throw(String title, Move tori, Move uke, int ippon, int wazaari, double carries) { this.title = title; this.tori = tori; this.uke = uke; this.ippon = ippon; this.wazaari = wazaari; this.carries = carries; }
        static Throw of(int dir) { return dir == BACK ? SEOI : dir == LEFT || dir == RIGHT ? SWEEP : OSOTO; }
    }
    static final int TIME = 2400;
    static final double CLOSE = .82;

    int left = TIME, pause = 70, grip = -1, throwing = -1, thrownAt, worth, beat = 26, held;
    private Throw kind; private float phase;
    int throwsMade, ippons, counters;
    String last = "";

    JudoMatch(ServerLevel city, Vec3 centre, double half) { super(city, centre, half, Art.JUDO); }
    /** where the marker is: 0..1 and back; the best moment is in the middle */
    double marker() { double t = phase % 2; return t > 1 ? 2 - t : t; }

    @Override void tick() {
        super.tick();
        for (var s : f) if (s.body() == null) return;
        for (var s : f) { s.stamina = Math.min(100, s.stamina + .3); if (s.player != null) pace(s.player, pause > 0 || throwing >= 0 || grip >= 0 || over > 0 ? .02 : .75); }
        if (throwing >= 0) { flight(); return; }
        if (over > 0) { over++; return; }
        if (pause > 0) {
            for (int i = 0; i < 2; i++) { if (f[i].player == null) { walk(i, start(i), .09); face(f[i], to(i), 20); } if (f[i].busy == 0) pose(i, Move.JUDO_STANCE); }
            if (pause == 40) for (int i = 0; i < 2; i++) { play(i, Move.REI, false); f[i].busy = 30; }
            if (--pause == 0) for (int i = 0; i < 2; i++) say(i, "Hajime!");
            return;
        }
        left--;
        if (left <= 0 && f[0].points != f[1].points) { end(f[0].points > f[1].points ? 0 : 1, "ai punti"); return; }
        for (int i = 0; i < 2; i++) if (flat(f[i].at.subtract(centre)).horizontalDistance() > half * 1.5) { matte("Fuori dal tatami"); return; }
        if (grip < 0) apart(); else hold();
    }
    private Vec3 start(int who) { return centre.add(who == 0 ? -1.4 : 1.4, 0, 0); }
    private void matte(String why) {
        grip = -1; pause = 45;
        for (int i = 0; i < 2; i++) { f[i].balance = 100; f[i].guard = -1; f[i].plan = ""; say(i, "Matte! " + why); if (f[i].player != null) place(i, start(i)); }
    }

    // ---------------------------------------------------------------- before the grip
    private void apart() {
        for (int i = 0; i < 2; i++) {
            var s = f[i]; double d = gap();
            if (s.player == null) {
                face(s, to(i), 24);
                if (s.idle) step(i, Vec3.ZERO, CLOSE);
                else {
                if (ticks > s.sideTill) { s.side = random.nextInt(3) - 1; s.sideTill = ticks + 20 + random.nextInt(40); }
                step(i, to(i).scale(Math.clamp((d - 1.15) * .2, -.07, .08)).add(right(to(i)).scale(s.side * .04)), CLOSE);
                if (d < 1.5 && s.busy == 0 && random.nextFloat() < .02f + .05f * s.skill) reach(i);
                }
            }
            if (s.strike != null) s.strike = null;
            if (s.next == ticks && grip < 0) {
                if (gap() < 1.6 && faces(i) && f[1 - i].safe == 0) { take(i); return; }
                say(i, "Presa mancata");
            }
            if (s.busy == 0) pose(i, Move.JUDO_STANCE);
        }
    }
    private void reach(int who) { var s = f[who]; if (s.busy > 0) return; s.busy = 12; s.next = ticks + Move.REACH.contact; play(who, Move.REACH, false); double d = gap(); if (d > 1 && d < 2.2) shove(who, to(who).scale((d - 1) * .3)); }
    private void take(int who) {
        grip = who; held = 0; phase = random.nextFloat() * 2; beat = 26;
        sound(f[who].at, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1, 1);
        for (int i = 0; i < 2; i++) { f[i].busy = 0; f[i].guard = -1; f[i].next = ticks + 14 + random.nextInt(20); say(i, "Presa! Tira quando il segno è al centro"); }
        settle();
    }
    /** the two of them stand at arm's length, holding on */
    private void settle() {
        var middle = f[0].at.add(f[1].at).scale(.5); var way = to(0);
        if (Math.abs(gap() - CLOSE) < .04) return;
        for (int i = 0; i < 2; i++) {
            var at = middle.add(way.scale((i == 0 ? -.5 : .5) * CLOSE)).with(net.minecraft.core.Direction.Axis.Y, centre.y);
            if (f[i].player == null) { f[i].npc.setPos(at); f[i].at = at; }
            else if (f[i].at.distanceTo(at) > .25) { f[i].player.teleportTo(at.x, at.y, at.z); f[i].at = at; }
        }
    }

    // ---------------------------------------------------------------- holding on to each other
    private void hold() {
        held++; phase += 2f / beat;
        if (held % 5 == 0) settle();
        for (int i = 0; i < 2; i++) {
            var s = f[i];
            s.balance = Math.min(100, s.balance + .16);
            if (s.guard >= 0 && ticks - s.guard > 16) s.guard = -1;
            if (s.player == null) { face(s, to(i), 24); think(i); if (grip < 0 || throwing >= 0) return; }
            if (s.busy == 0) pose(i, Move.GRIP);
        }
        if (held > 600) matte("Passività");
    }
    private void think(int who) {
        var s = f[who]; var o = f[1 - who];
        if (s.idle || s.busy > 0 || ticks < s.next) return;
        double off = Math.abs(marker() - .5);
        if (o.balance < 30 + 22 * random.nextDouble() * (1.4 - s.skill)) { int dir = o.balance < 34 ? random.nextInt(2) + 1 : random.nextInt(3) == 0 ? LEFT : AHEAD; act(who, HEAVY, dir); s.next = ticks + 26; return; }
        if (s.balance < 55 && random.nextFloat() < .02f + .05f * s.skill) { act(who, GUARD, STILL); s.next = ticks + 24; return; }
        // the better he is, the nearer the middle he waits
        if (off < .09 + .2 * (1 - s.skill) && random.nextFloat() < .5f) { act(who, LIGHT, STILL); s.next = ticks + 16 + random.nextInt((int) (44 - 30 * s.skill)); }
    }
    @Override void act(int who, int what, int dir) {
        var s = f[who]; var o = f[1 - who];
        if (over > 0 || pause > 0 || throwing >= 0 || s.busy > 0) return;
        if (grip < 0) {
            if (what == LIGHT || what == HEAVY) reach(who);
            else if (what == DODGE && s.stamina > 15) { s.stamina -= 15; s.safe = 8; s.busy = 9; play(who, Move.BACK_STEP, false); shove(who, to(who).scale(-.35)); }
            return;
        }
        if (what == GUARD) { if (s.stamina < 12) return; s.stamina -= 10; s.guard = ticks; s.busy = 12; play(who, Move.BRACE, false); return; }
        if (what == LIGHT) {
            double off = Math.abs(marker() - .5);
            s.busy = 9; s.stamina = Math.max(0, s.stamina - 6);
            play(who, Move.PULL, random.nextBoolean());
            if (off > .24) { s.balance = Math.max(5, s.balance - 11); say(who, "Fuori tempo"); return; }
            double k = off < .1 ? 24 : 12; if (o.guard >= 0) k *= .35; if (s.stamina <= 0) k *= .5;
            o.balance = Math.max(0, o.balance - k); s.balance = Math.min(100, s.balance + 4);
            if (o.busy == 0) { play(1 - who, Move.SWAY, false); }
            say(who, off < .1 ? "Perfetto! Squilibrio" : "Squilibrio"); sound(o.at, SoundEvents.ARMOR_EQUIP_LEATHER.value(), .6f, 1.3f);
            beat = Math.max(15, beat - 1);
            // the pair moves with the pull
            var d = to(who).scale(-.12); for (int i = 0; i < 2; i++) shove(i, d);
            return;
        }
        if (what == HEAVY) launch(who, Throw.of(dir));
    }
    private void launch(int who, Throw t) {
        var s = f[who]; var o = f[1 - who];
        s.stamina = Math.max(0, s.stamina - 16);
        if (o.guard >= 0 && s.balance < 70 || s.balance < 25) { // the other was waiting for it
            counters++; say(who, "Contrattaccato!"); say(1 - who, "Contrattacco!");
            begin(1 - who, Throw.OSOTO, 1); return;
        }
        int value = o.balance <= t.ippon ? 2 : o.balance <= t.wazaari ? 1 : 0;
        if (value == 0) { s.balance = Math.max(5, s.balance - 26); s.busy = 18; play(who, Move.PULL, false); play(1 - who, Move.BRACE, false); o.busy = 10; say(who, t.title + ": è ancora in equilibrio"); return; }
        begin(who, t, value);
    }
    private void begin(int who, Throw t, int value) {
        throwing = who; kind = t; thrownAt = ticks; worth = value; throwsMade++; if (value == 2) ippons++;
        last = t.title;
        settle();
        play(who, t.tori, false); play(1 - who, t.uke, false);
        sound(f[who].at, SoundEvents.PLAYER_ATTACK_SWEEP, .7f, .7f);
    }
    private void flight() {
        int t = ticks - thrownAt, uke = 1 - throwing;
        if (t == kind.uke.contact) { // back on the mat
            var spot = f[uke].at.add(to(uke).scale(kind.carries));
            sound(spot, SoundEvents.PLAYER_BIG_FALL, 1, .7f); sound(spot, SoundEvents.PLAYER_SMALL_FALL, 1.2f, .6f);
            city.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, spot.x, spot.y + .1, spot.z, 8, .4, .02, .4, .02);
            f[throwing].points += worth;
            say(throwing, (worth == 2 ? "IPPON! " : "Waza-ari! ") + kind.title); say(uke, (worth == 2 ? "Ippon: " : "Waza-ari: ") + kind.title);
        }
        if (t == kind.uke.ticks - 1) {
            if (kind.carries > 0) { var s = f[uke]; var to = s.at.add(to(uke).scale(kind.carries));
                if (s.player != null) s.player.teleportTo(to.x, to.y, to.z); else s.npc.setPos(to); s.at = to; }
            f[uke].pose = null;
        }
        if (t >= kind.uke.ticks - 1 && t < 62) pose(uke, Move.LYING);
        if (t >= kind.tori.ticks && t < 62) pose(throwing, Move.JUDO_STANCE);
        if (t == 62) play(uke, Move.GET_UP, false);
        if (t < 62 + Move.GET_UP.ticks) return;
        int by = throwing; throwing = -1;
        if (f[by].points >= 2) { end(by, worth == 2 ? "per ippon" : "con due waza-ari"); return; }
        matte(kind.title);
    }
    private void end(int winner, String how) {
        over = 1; grip = -1;
        say(winner, "Hai vinto " + how + "!"); say(1 - winner, "Hai perso " + how);
        for (int i = 0; i < 2; i++) play(i, Move.REI, false);
        finished.accept(f[winner], true); finished.accept(f[1 - winner], false);
    }
    @Override int[] view(int who) {
        var a = f[who]; var b = f[1 - who];
        int phase = over > 0 ? OVER : pause > 0 || throwing >= 0 ? WAIT : grip >= 0 ? GRIP : APART;
        return new int[] {art.ordinal(), phase, b.body() == null ? -1 : b.body().getId(), (int) a.balance, (int) b.balance, (int) a.stamina, (int) b.stamina, a.points, b.points, 1, Math.max(0, left / 20), 0, 0, 0, (int) (this.phase % 2 * 1000), beat};
    }
}
