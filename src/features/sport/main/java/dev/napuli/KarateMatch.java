package dev.napuli;

import dev.napuli.SportAction.Move;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * Kumite by the rules of the world federation: a clean punch is yuko, one point; a kick to the body waza-ari, two; a kick to the head, or a blow to
 * somebody who has been swept down, ippon, three. The referee stops at every point. Eight points ahead ends it, and on a draw wins who scored first.
 */
final class KarateMatch extends Duel {
    record Tech(Move move, String name, int worth, double reach, double breath, boolean body) {}
    private static final Tech KIZAMI = new Tech(Move.KIZAMI, "Kizami-zuki", 1, 1.75, 7, false), GYAKU = new Tech(Move.GYAKU, "Gyaku-zuki", 1, 1.85, 9, true), BARAI = new Tech(Move.LOW_KICK, "Ashi-barai", 0, 1.6, 12, true),
            MAE = new Tech(Move.FRONT_KICK, "Mae-geri", 2, 2.05, 13, true), MAWASHI = new Tech(Move.ROUND_KICK, "Mawashi-geri", 2, 1.95, 14, true), JODAN = new Tech(Move.HIGH_KICK, "Mawashi-geri jodan", 3, 1.9, 19, false),
            URA = new Tech(Move.SPIN_KICK, "Ushiro-mawashi-geri", 3, 1.95, 23, false), DOWN_PUNCH = new Tech(Move.DOWN_PUNCH, "Gyaku-zuki a terra", 3, 2.1, 6, true);
    /** L = punch, H = kick */
    static final Map<String, Tech> COMBOS = Map.of("L", KIZAMI, "LL", GYAKU, "LLL", BARAI, "LLH", JODAN, "LH", MAWASHI, "H", MAE, "HL", GYAKU, "HH", URA, "HLH", JODAN);
    static final int TIME = 2400, LEAD = 8, PARRY = 5, WINDOW = 14;
    static final String[] WARNINGS = {"", "Chui 1", "Chui 2", "Chui 3", "Hansoku-chui", "Hansoku"};

    int left = TIME, pause = 90, senshu = -1;
    private final Tech[] tech = new Tech[2];
    final int[] warned = new int[2], lies = new int[2];
    private int worth, scorer = -1, call = -1; private String how = "";
    int thrown, scored, blocked, parried, swept;

    KarateMatch(ServerLevel city, Vec3 centre, double half) { super(city, centre, half, Art.KARATE); }
    private Vec3 start(int who) { return centre.add(who == 0 ? -1.15 : 1.15, 0, 0); }

    @Override void tick() {
        super.tick();
        for (var s : f) if (s.body() == null) return;
        for (int i = 0; i < 2; i++) {
            var s = f[i];
            if (s.guard < 0 && tech[i] == null) s.stamina = Math.min(100, s.stamina + (s.busy > 0 ? .1 : .42));
            if (s.guard >= 0) { s.stamina -= .12; if (ticks - s.guard > 50) s.guard = -1; }
            if (s.player != null) pace(s.player, pause > 0 || over > 0 || lies[i] > 0 || s.stun > 6 ? .02 : s.guard >= 0 ? .5 : .95);
        }
        if (over > 0) { over++; stand(); return; }
        if (pause > 0) {
            stand();
            if (pause == 60 && left == TIME) for (int i = 0; i < 2; i++) { play(i, Move.REI, false); f[i].busy = 30; }
            if (--pause == 0) { for (int i = 0; i < 2; i++) say(i, "Hajime!"); sound(centre, SoundEvents.NOTE_BLOCK_BASS.value(), .8f, 1.4f); }
            return;
        }
        left--;
        for (int i = 0; i < 2; i++) {
            if (lies[i] > 0) { if (--lies[i] == 0) { play(i, Move.GET_UP, false); f[i].busy = 20; f[i].safe = 22; } else pose(i, Move.LYING); }
            else if (f[i].player == null) think(i);
            land(i);
        }
        // a kick already on its way still counts: the best technique of the combination is given
        if (call >= 0 && ticks >= call && (scorer < 0 || tech[scorer] == null)) { yame(); return; }
        for (int i = 0; i < 2 && call < 0; i++) if (Math.max(Math.abs(f[i].at.x - centre.x), Math.abs(f[i].at.z - centre.z)) > half + .45) { warn(i, "fuori dal tatami"); return; }
        for (int i = 0; i < 2; i++) {
            var s = f[i];
            if (s.buffer >= 0 && s.busy <= 0 && s.stun <= 0 && lies[i] == 0) { int b = s.buffer; s.buffer = -1; attack(i, b == HEAVY); }
            if (s.busy == 0 && s.stun == 0 && lies[i] == 0) pose(i, s.guard >= 0 ? Move.KARATE_GUARD : Move.KARATE_STANCE);
        }
        if (left <= 0 && call < 0) {
            int a = f[0].points, b = f[1].points;
            end(a != b ? a > b ? 0 : 1 : senshu >= 0 ? senshu : warned[0] != warned[1] ? warned[0] < warned[1] ? 0 : 1 : random.nextInt(2), a != b ? "ai punti" : senshu >= 0 ? "per senshu" : "per hantei");
        }
    }
    private void stand() {
        for (int i = 0; i < 2; i++) {
            var s = f[i];
            if (lies[i] > 0) { if (--lies[i] == 0) { play(i, Move.GET_UP, false); s.busy = 22; } else pose(i, Move.LYING); continue; }
            if (s.npc != null && s.player == null && s.busy == 0) { walk(i, start(i), .11); face(s, to(i), 20); }
            if (s.busy == 0 && over == 0) pose(i, Move.KARATE_STANCE);
        }
    }
    private void reset(int rest) {
        pause = rest; call = -1; scorer = -1; worth = 0;
        for (int i = 0; i < 2; i++) { var s = f[i]; tech[i] = null; s.guard = -1; s.chain = s.plan = ""; s.buffer = -1; s.stun = 0; if (lies[i] > 12) lies[i] = 12; if (s.player != null && s.at.distanceTo(start(i)) > .7) place(i, start(i)); }
    }
    private void yame() {
        var s = f[scorer]; s.points += worth; scored++;
        if (senshu < 0 && f[1 - scorer].points == 0) senshu = scorer;
        String call = worth == 1 ? "Yuko" : worth == 2 ? "Waza-ari" : "Ippon";
        say(scorer, call + "! " + how + " +" + worth); say(1 - scorer, "Yame! " + call + " per l'altro");
        sound(s.at, worth == 3 ? SoundEvents.PLAYER_LEVELUP : SoundEvents.EXPERIENCE_ORB_PICKUP, .5f, worth == 3 ? 1.5f : 1.1f);
        int who = scorer;
        if (s.points - f[1 - who].points >= LEAD) { reset(0); end(who, "per distacco"); return; }
        reset(56);
    }
    private void warn(int who, String why) {
        say(who, WARNINGS[++warned[who]] + ": " + why); say(1 - who, "Yame! L'altro è uscito");
        if (warned[who] >= 5) { reset(0); end(1 - who, "per hansoku"); return; }
        reset(50);
        place(who, start(who));
    }
    private void end(int winner, String how) {
        over = 1;
        say(winner, "Hai vinto " + how + "!"); say(1 - winner, "Hai perso " + how);
        play(winner, Move.REI, false); play(1 - winner, Move.REI, false);
        finished.accept(f[winner], true); finished.accept(f[1 - winner], false);
    }

    @Override void act(int who, int what, int dir) {
        var s = f[who];
        if (over > 0) return;
        if (pause > 0 || lies[who] > 0) { if (what == OPEN) s.guard = -1; return; }
        switch (what) {
            case LIGHT, HEAVY -> { if (s.busy > 0 || s.stun > 0) { if (s.busy <= 6 && s.stun <= 3) s.buffer = what; } else attack(who, what == HEAVY); }
            case GUARD -> { if (s.guard < 0 && s.stamina > 6) { s.guard = ticks; s.chain = ""; } }
            case OPEN -> s.guard = -1;
            case DODGE -> dodge(who, dir);
        }
    }
    void attack(int who, boolean heavy) {
        var s = f[who]; var way = to(who);
        if (s.stun > 0 || s.busy > 0 || tech[who] != null || call >= 0 && scorer != who) return;
        if (ticks > s.chainTill) s.chain = "";
        String next = s.chain + (heavy ? 'H' : 'L');
        if (!COMBOS.containsKey(next)) next = heavy ? "H" : "L";
        var t = lies[1 - who] > 0 && !heavy ? DOWN_PUNCH : COMBOS.get(next);
        s.chain = next; s.guard = -1;
        s.tired = s.stamina < t.breath ? 1 : 0; s.stamina = Math.max(0, s.stamina - t.breath);
        tech[who] = t; s.landsAt = ticks + t.move.contact;
        s.busy = t.move.contact + (heavy ? 6 : 3) + s.tired * 7; s.chainTill = ticks + s.busy + 9;
        thrown++;
        play(who, t.move, false);
        sound(s.at, SoundEvents.PLAYER_ATTACK_SWEEP, .3f, heavy ? .9f : 1.35f);
        double d = gap(), want = t.worth > 1 ? 1.5 : 1.25;
        // karate comes in from far away with one long step
        if (d > want && d < 3 && faces(who)) shove(who, way.scale(Math.min(.55, (d - want) * (s.player != null ? .5 : .36))));
    }
    void dodge(int who, int dir) {
        var s = f[who];
        if (s.busy > 2 || s.stun > 0 || s.stamina < 12 || tech[who] != null) return;
        s.stamina -= 12; s.safe = 7; s.busy = 8; s.guard = -1; s.chain = "";
        var way = to(who); var side = right(way);
        if (dir == LEFT || dir == RIGHT) { play(who, Move.SLIP, dir == LEFT); shove(who, side.scale(dir == RIGHT ? .32 : -.32)); }
        else { play(who, Move.BACK_STEP, false); shove(who, way.scale(-.45)); }
    }
    private void land(int who) {
        var s = f[who]; var o = f[1 - who]; var t = tech[who];
        if (t == null || ticks < s.landsAt) return;
        tech[who] = null;
        if (gap() > t.reach || !faces(who)) { s.busy += 4; return; }
        boolean lying = lies[1 - who] > 0;
        if (lying != (t == DOWN_PUNCH)) { s.busy += 3; return; }
        if (o.safe > 0) { s.busy += 7; o.counter = 20; say(1 - who, "Schivata!"); return; }
        var hit = o.at.add(0, lying ? .4 : t.body ? 1.1 : 1.6, 0);
        if (!lying && o.guard >= 0 && o.stun == 0 && faces(1 - who)) {
            if (ticks - o.guard <= PARRY) {
                parried++; s.stun = 18; s.busy = 0; s.chain = s.plan = ""; s.buffer = -1; o.counter = 26; o.busy = 0; o.stamina = Math.min(100, o.stamina + 10); o.guard = -1;
                play(1 - who, Move.AGE_UKE, false); play(who, Move.STAGGER, false); say(1 - who, "Uke! Contrattacca"); say(who, "Parato!"); sound(hit, SoundEvents.SHIELD_BLOCK.value(), .7f, 1.6f);
                return;
            }
            // a guard already up stops the first technique; each one after it finds it a little lower
            double hold = 1 - (s.chain.length() - 1) * .34 - (t.worth == 3 ? .1 : 0) - (o.stamina < 20 ? .3 : 0);
            if (random.nextDouble() < hold) { blocked++; o.stamina = Math.max(0, o.stamina - 9); sound(hit, SoundEvents.SHIELD_BLOCK.value(), .45f, 1.1f); s.busy += 2; return; }
            o.guard = -1;
        }
        // out of breath the technique has no kime: no point
        if (s.tired == 1 && t.worth > 0) { say(who, "Senza kime: niente punto"); return; }
        sound(hit, t.worth == 3 ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK, .9f, .95f);
        city.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, hit.x, hit.y, hit.z, 5, .1, .1, .1, .15);
        o.busy = 0; o.buffer = -1; o.chain = o.plan = ""; o.guard = -1; tech[1 - who] = null;
        s.combo = ticks <= s.comboTill ? s.combo + 1 : 1; s.comboTill = ticks + 24;
        if (t == BARAI) { swept++; lies[1 - who] = 40; if (call >= 0) call = ticks + 30; play(1 - who, Move.FALL_SIDE, false); o.pose = Move.LYING; o.poseAt = ticks + Move.FALL_SIDE.ticks - Move.LYING.ticks - 1; s.busy = 6; s.chain = ""; say(who, "Spazzata! Colpisci a terra"); say(1 - who, "Spazzato!"); return; }
        if (!lying) { o.stun = t.worth == 1 ? 5 : 12; play(1 - who, t.body ? Move.HIT_BODY : Move.HIT_HEAD, random.nextBoolean()); shove(1 - who, to(who).scale(.12)); }
        // while the combination goes on the referee waits, and gives the best technique of it
        if (scorer < 0 || scorer == who) call = ticks + (t.worth == 3 ? 8 : WINDOW);
        if (scorer == who && t.worth <= worth) return;
        if (scorer < 0 || scorer == who) { scorer = who; worth = t.worth; how = t.name; say(who, t.name + "!"); }
    }

    private static final String[] PLANS = {"L", "LL", "LL", "LLH", "LH", "H", "H", "HL", "HH", "LLL", "HLH"};
    private void think(int who) {
        var s = f[who]; var o = f[1 - who]; var way = to(who); double d = gap();
        face(s, way, 26);
        if (s.idle || s.stun > 0) { step(who, Vec3.ZERO, .85); return; }
        if (s.guard >= 0 && ticks > s.guardTill) s.guard = -1;
        if (tech[1 - who] != null && s.seen != o.landsAt && s.busy == 0 && d < 2.9) {
            s.seen = o.landsAt; float r = random.nextFloat(), alert = (.34f + .5f * s.skill) * (1 - .2f * (o.chain.length() - 1));
            if (r < alert * .22f) dodge(who, 2 + random.nextInt(3));
            else if (r < alert) { s.guard = random.nextFloat() < .3f * s.skill ? ticks : ticks - 20; s.guardTill = o.landsAt + 5 + random.nextInt(8); }
        }
        if (s.guard < 0 && s.busy == 0 && call < 0) {
            if (lies[1 - who] > 0) { if (s.plan.isEmpty() && random.nextFloat() < .08f + .2f * s.skill) s.plan = "L"; }
            else if (s.plan.isEmpty() && d < 2.6 && s.stamina > 26 && ticks > s.next && random.nextFloat() < (o.stun > 0 || s.counter > 0 ? .4f : (.025f + .05f * s.skill) * (1 + s.press))) s.plan = PLANS[random.nextInt(s.skill < .4f ? 7 : PLANS.length)];
            if (!s.plan.isEmpty() && d < 2.6) { attack(who, s.plan.charAt(0) == 'H'); s.plan = s.plan.substring(1); if (s.plan.isEmpty()) s.next = ticks + 16 + random.nextInt((int) (60 - 40 * s.skill)); }
        }
        if (ticks > s.sideTill) { s.side = random.nextInt(3) - 1; s.sideTill = ticks + 16 + random.nextInt(40); }
        // in and out, always on the toes
        double want = lies[1 - who] > 0 ? 1.4 : !s.plan.isEmpty() || tech[who] != null ? 1.3 : s.stamina < 24 ? 2.8 : 2.15 + Math.sin(ticks * .22 + who * 2) * .28;
        step(who, way.scale(Math.clamp((d - want) * .24, -.12, .13)).add(right(way).scale(s.busy > 0 ? 0 : s.side * .06)), .85);
    }

    @Override int[] view(int who) {
        var a = f[who]; var b = f[1 - who];
        int phase = over > 0 ? OVER : pause > 0 ? WAIT : lies[who] > 0 ? APART : FIGHT;
        return new int[] {art.ordinal(), phase, b.body() == null ? -1 : b.body().getId(), Math.min(100, a.points * 100 / LEAD), Math.min(100, b.points * 100 / LEAD), (int) Math.max(0, a.stamina), (int) Math.max(0, b.stamina), a.points, b.points,
                senshu < 0 ? 0 : senshu == who ? 1 : 2, Math.max(0, left / 20), a.combo, 0, warned[who], warned[1 - who], 0};
    }
}
