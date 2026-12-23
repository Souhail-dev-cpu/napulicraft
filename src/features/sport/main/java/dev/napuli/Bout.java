package dev.napuli;

import dev.napuli.SportAction.Move;
import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/**
 * Boxing and kickboxing: three rounds of a minute. A light and a heavy blow, one after the other in time, make the combinations;
 * a guard raised at the last moment turns the blow away and leaves the other open; whoever goes down has ten seconds to stand up.
 */
final class Bout extends Duel {
    /** body = it lands on the ribs or on the legs, not on the head */
    record Strike(Move move, String name, double damage, double reach, double breath, boolean body) {}
    private static final Strike JAB = new Strike(Move.JAB, "Jab", 4, 1.6, 5, false), CROSS = new Strike(Move.STRAIGHT, "Diretto", 7, 1.6, 8, false), HOOK = new Strike(Move.HOOK, "Gancio", 9, 1.45, 9, false),
            UPPERCUT = new Strike(Move.UPPERCUT, "Montante", 12, 1.4, 12, false), LIVER = new Strike(Move.BODY_HOOK, "Gancio al fegato", 9, 1.4, 10, true),
            TEEP = new Strike(Move.FRONT_KICK, "Calcio frontale", 8, 1.95, 10, true), LOW = new Strike(Move.LOW_KICK, "Low kick", 8, 1.8, 10, true), ROUND = new Strike(Move.ROUND_KICK, "Calcio circolare", 11, 1.85, 13, true),
            HIGH = new Strike(Move.HIGH_KICK, "Calcio alto", 16, 1.8, 17, false), SPIN = new Strike(Move.SPIN_KICK, "Calcio girato", 18, 1.9, 20, true);
    /** L = light, H = heavy: what the last blows so far lead to */
    static final Map<String, Strike> BOXING = Map.of("L", JAB, "LL", CROSS, "LLL", HOOK, "LLLH", UPPERCUT, "LLH", LIVER, "LH", UPPERCUT, "H", CROSS, "HL", HOOK, "HLH", UPPERCUT, "HH", LIVER),
            KICKING = Map.of("L", JAB, "LL", CROSS, "LLL", HOOK, "LLLH", HIGH, "LLH", ROUND, "LH", LOW, "H", ROUND, "HL", CROSS, "HLH", HIGH, "HH", SPIN);
    static final int ROUNDS = 3, ROUND_TICKS = 1200, REST = 140, PARRY = 5;

    int round = 1, left = ROUND_TICKS, pause = 60, down = -1, counted;
    private int up = -1;
    /** for the tests */
    int thrown, landed, blocked, parried, dodged, longest;

    Bout(ServerLevel city, Vec3 centre, double half, Art art) { super(city, centre, half, art); }
    private Map<String, Strike> combos() { return art == Art.BOXE ? BOXING : KICKING; }

    @Override void tick() {
        super.tick();
        for (var s : f) if (s.body() == null) return;
        for (int i = 0; i < 2; i++) {
            var s = f[i];
            if (ticks > s.comboTill) s.combo = 0;
            if (s.guard < 0 && s.strike == null) s.stamina = Math.min(100, s.stamina + (s.busy > 0 ? .1 : .45));
            if (s.player != null) pace(s.player, down == i || s.stun > 6 || pause > 0 ? .02 : s.guard >= 0 ? .5 : .8);
        }
        if (over > 0) { over++; for (int i = 0; i < 2; i++) idle(i, corner(i)); return; }
        if (pause > 0) {
            for (int i = 0; i < 2; i++) idle(i, corner(i));
            if (--pause == 0) sound(centre, SoundEvents.BELL_BLOCK, 1.4f, 1.3f);
            return;
        }
        if (down >= 0) { count(); return; }
        for (int i = 0; i < 2; i++) { if (f[i].player == null) think(i); land(i); }
        for (int i = 0; i < 2 && down < 0; i++) {
            var s = f[i];
            if (s.buffer >= 0 && s.busy <= 0 && s.stun <= 0) { int b = s.buffer; s.buffer = -1; attack(i, b == HEAVY, s.bufferDir); }
            if (s.busy == 0 && s.stun == 0) pose(i, s.guard >= 0 ? Move.GUARD : Move.STANCE);
        }
        if (down < 0 && --left <= 0) endRound();
    }
    private void idle(int i, Vec3 to) {
        var s = f[i];
        if (s.npc != null && s.player == null) { walk(i, to, .1); face(s, to(i), 20); }
        if (s.busy == 0 && over == 0) pose(i, Move.STANCE);
    }
    private void endRound() {
        sound(centre, SoundEvents.BELL_BLOCK, 1.4f, 1.3f);
        for (var s : f) { s.hp = Math.min(100, s.hp + 22); s.stamina = 100; s.strike = null; s.guard = -1; s.chain = s.plan = ""; s.buffer = -1; }
        if (round == ROUNDS) { end(f[0].points == f[1].points ? f[0].hp >= f[1].hp ? 0 : 1 : f[0].points > f[1].points ? 0 : 1, "ai punti"); return; }
        round++; left = ROUND_TICKS; pause = REST;
    }
    private void end(int winner, String how) {
        over = 1;
        for (var s : f) { s.strike = null; s.guard = -1; }
        say(winner, "Hai vinto " + how + "!"); say(1 - winner, "Hai perso " + how);
        if (down != winner) play(winner, Move.CELEBRATE, false);
        finished.accept(f[winner], true); finished.accept(f[1 - winner], false);
    }

    // ---------------------------------------------------------------- what they do
    @Override void act(int who, int what, int dir) {
        var s = f[who];
        if (over > 0) return;
        if (down == who) { if (what == LIGHT || what == HEAVY) s.rise++; return; }
        if (down >= 0 || pause > 0) { if (what == GUARD) s.guard = ticks; if (what == OPEN) s.guard = -1; return; }
        switch (what) {
            case LIGHT, HEAVY -> { if (s.busy > 0 || s.stun > 0) { if (s.busy <= 6 && s.stun <= 3) { s.buffer = what; s.bufferDir = dir; } } else attack(who, what == HEAVY, dir); }
            case GUARD -> { if (s.guard < 0) s.guard = ticks; }
            case OPEN -> s.guard = -1;
            case DODGE -> dodge(who, dir);
        }
    }
    void attack(int who, boolean heavy, int dir) {
        var s = f[who]; var way = to(who);
        if (s.stun > 0 || s.busy > 0 || s.strike != null) return;
        if (ticks > s.chainTill) s.chain = "";
        var all = combos(); String next = s.chain + (heavy ? 'H' : 'L');
        if (!all.containsKey(next)) next = heavy ? "H" : "L";
        var blow = art == Art.KICKBOXING && next.equals("H") && dir == BACK ? TEEP : all.get(next);
        s.chain = next; s.guard = -1;
        s.tired = s.stamina < blow.breath ? 1 : 0;
        s.stamina = Math.max(0, s.stamina - blow.breath);
        s.strike = blow; s.landsAt = ticks + blow.move.contact;
        boolean last = !all.containsKey(next + 'L') && !all.containsKey(next + 'H');
        s.busy = blow.move.contact + (heavy ? 5 : 2) + (last ? 5 : 0) + s.tired * 5;
        s.chainTill = ticks + s.busy + 11;
        thrown++;
        play(who, blow.move, false);
        sound(s.at, SoundEvents.PLAYER_ATTACK_SWEEP, .35f, heavy ? .8f : 1.25f);
        // the step that brings the blow home
        double d = gap(), want = blow.reach > 1.7 ? 1.45 : 1.1;
        if (d > want && d < 2.5 && faces(who)) shove(who, way.scale(Math.min(.42, (d - want) * (s.player != null ? .5 : .34))));
    }
    void dodge(int who, int dir) {
        var s = f[who];
        if (s.busy > 2 || s.stun > 0 || s.stamina < 12 || s.strike != null) return;
        s.stamina -= 14; s.safe = 7; s.busy = 9; s.guard = -1; s.chain = "";
        var way = to(who); var side = right(way);
        if (dir == LEFT || dir == RIGHT) { play(who, Move.SLIP, dir == LEFT); shove(who, side.scale(dir == RIGHT ? .3 : -.3)); }
        else { play(who, Move.BACK_STEP, false); shove(who, way.scale(-.4)); }
        sound(s.at, SoundEvents.PLAYER_ATTACK_WEAK, .4f, 1.4f);
    }

    // ---------------------------------------------------------------- the blow arrives
    private void land(int who) {
        var s = f[who]; var o = f[1 - who];
        if (s.strike == null || ticks < s.landsAt) return;
        var blow = s.strike; s.strike = null;
        if (gap() > blow.reach || !faces(who)) { s.busy += 3; return; }
        if (o.safe > 0) { dodged++; s.busy += 6; o.counter = 18; say(1 - who, "Schivata!"); return; }
        var hit = o.at.add(0, blow.body ? 1.05 : 1.6, 0);
        if (o.guard >= 0 && o.stun == 0 && faces(1 - who)) {
            int held = ticks - o.guard;
            if (held <= PARRY) {
                parried++; s.stun = 20; s.busy = 0; s.chain = s.plan = ""; s.buffer = -1; o.counter = 26; o.stamina = Math.min(100, o.stamina + 12); o.busy = 0;
                play(who, Move.STAGGER, false); say(1 - who, "Parata perfetta!"); say(who, "Parato!");
                sound(hit, SoundEvents.SHIELD_BLOCK.value(), .9f, 1.5f); spark(hit, 14);
                return;
            }
            blocked++; o.stamina -= blow.damage * 1.5; o.hp = Math.max(1, o.hp - blow.damage * .15);
            shove(1 - who, to(who).scale(.1));
            sound(hit, SoundEvents.SHIELD_BLOCK.value(), .5f, .9f);
            if (o.stamina <= 0) { o.stamina = 25; o.guard = -1; o.stun = 26; o.plan = ""; play(1 - who, Move.STAGGER, false); say(who, "Guardia rotta!"); say(1 - who, "Guardia rotta!"); }
            return;
        }
        landed++;
        s.combo = ticks <= s.comboTill ? s.combo + 1 : 1; s.comboTill = ticks + 24; longest = Math.max(longest, s.combo);
        boolean counter = s.counter > 0; s.counter = 0;
        double damage = blow.damage * (1 - Math.min(.45, (s.combo - 1) * .1)) * (counter ? 1.45 : 1) * (s.tired == 1 ? .55 : 1) * (s.player == null ? .55 + .45 * s.skill : 1) * (.835 + .3 * s.power);
        if (!between()) damage *= .6;
        o.hp -= damage; s.points++; o.combo = 0;
        o.stun = blow.damage > 8.5 || counter ? 12 : 8; o.busy = 0; o.strike = null; o.guard = -1; o.buffer = -1; o.chain = "";
        if (random.nextFloat() < .6f) o.plan = "";
        play(1 - who, blow.body ? Move.HIT_BODY : Move.HIT_HEAD, random.nextBoolean());
        shove(1 - who, to(who).scale(blow.damage * .014));
        say(who, (counter ? "Contrattacco! " : "") + blow.name + (s.combo > 1 ? " · combo x" + s.combo : ""));
        sound(hit, blow.damage > 8.5 ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK, .9f, .8f + random.nextFloat() * .15f); spark(hit, blow.damage > 8.5 ? 8 : 3);
        if (o.hp <= 0) knock(1 - who);
    }
    private void spark(Vec3 at, int n) { city.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, at.x, at.y, at.z, n, .12, .12, .12, .18); }

    private void knock(int who) {
        down = who; up = -1; counted = 0;
        var s = f[who]; s.hp = 0; s.downs++; s.rise = 0; s.stun = 0; s.busy = 0;
        f[1 - who].strike = null; f[1 - who].guard = -1; f[1 - who].plan = ""; f[1 - who].points += 4;
        play(who, Move.KNOCKDOWN, false); s.pose = Move.LYING; s.poseAt = ticks + Move.KNOCKDOWN.ticks - Move.LYING.ticks - 1;
        sound(s.at, SoundEvents.PLAYER_BIG_FALL, .8f, .8f);
        say(1 - who, "È a terra!"); say(who, "Rialzati!");
        float chance = s.downs == 1 ? .9f : s.downs == 2 ? .6f : .25f;
        s.next = s.player == null && s.downs < 4 && random.nextFloat() < chance ? 5 + random.nextInt(4) : 99;
    }
    int needed(Fighter s) { return 8 + 6 * s.downs; }
    private void count() {
        var s = f[down]; int other = 1 - down;
        if (up >= 0) {
            if (++up < Move.GET_UP.ticks) return;
            s.hp = Math.max(30, 60 - 12 * s.downs); s.stamina = 70; s.safe = 20; down = -1;
            return;
        }
        idle(other, corner(other));
        pose(down, Move.LYING);
        if (++counted % 20 == 0) sound(centre, SoundEvents.NOTE_BLOCK_HAT.value(), .8f, .7f);
        int count = counted / 20;
        if (s.player != null ? s.rise >= needed(s) && counted > 30 : count >= s.next) { up = 0; play(down, Move.GET_UP, false); say(down, "In piedi!"); return; }
        if (count >= 10) { sound(centre, SoundEvents.BELL_BLOCK, 1.5f, 1.1f); end(other, "per KO"); }
    }

    // ---------------------------------------------------------------- the residents
    private static final String[] BOX_PLANS = {"L", "LL", "LL", "LLL", "LLLH", "LLH", "LH", "H", "HL", "HLH"}, KICK_PLANS = {"L", "LL", "LLH", "LLLH", "LH", "LH", "H", "H", "HH", "HLH"};
    private void think(int who) {
        var s = f[who]; var o = f[1 - who]; var way = to(who); double d = gap();
        face(s, way, 26);
        if (s.idle) { step(who, Vec3.ZERO, .9); return; }
        if (s.stun > 0) { step(who, Vec3.ZERO, .9); return; }
        if (s.guard >= 0 && ticks > s.guardTill) s.guard = -1;
        // a blow is coming: one decision, once
        if (o.strike != null && s.seen != o.landsAt && s.busy == 0 && d < 2.4) {
            s.seen = o.landsAt;
            float r = random.nextFloat();
            if (r < .06f + .16f * s.skill) dodge(who, 2 + random.nextInt(3));
            else if (r < .26f + .5f * s.skill) { s.guard = random.nextFloat() < .28f * s.skill ? ticks : ticks - 20; s.guardTill = o.landsAt + 6 + random.nextInt(10); }
        }
        if (s.guard < 0 && s.busy == 0) {
            if (s.plan.isEmpty() && d < 2 && s.stamina > 24 && ticks > s.next && random.nextFloat() < (o.stun > 0 || s.counter > 0 ? .45f : (.035f + .06f * s.skill) * (1 + s.press))) {
                var plans = art == Art.BOXE ? BOX_PLANS : KICK_PLANS;
                s.plan = plans[random.nextInt(plans.length)];
            }
            if (!s.plan.isEmpty() && d < 2) { attack(who, s.plan.charAt(0) == 'H', STILL); s.plan = s.plan.substring(1); if (s.plan.isEmpty()) s.next = ticks + 14 + random.nextInt((int) (46 - 30 * s.skill)); }
        }
        if (ticks > s.sideTill) { s.side = random.nextInt(3) - 1; s.sideTill = ticks + 20 + random.nextInt(50); }
        double want = !s.plan.isEmpty() || s.strike != null ? 1.1 : s.stamina < 24 ? 2.6 : 1.75;
        step(who, way.scale(Math.clamp((d - want) * .22, -.1, .12)).add(right(way).scale(s.busy > 0 ? 0 : s.side * .05)), .9);
    }

    @Override int[] view(int who) {
        var a = f[who]; var b = f[1 - who];
        int phase = over > 0 ? OVER : pause > 0 ? WAIT : down == who ? DOWN : down >= 0 ? COUNT : FIGHT;
        return new int[] {art.ordinal(), phase, b.body() == null ? -1 : b.body().getId(), (int) Math.ceil(a.hp), (int) Math.ceil(b.hp), (int) a.stamina, (int) b.stamina, a.points, b.points, round, left / 20, a.combo,
                down >= 0 ? counted / 20 : pause / 20, down == who ? Math.min(100, 100 * a.rise / needed(a)) : 0, 0, 0};
    }
}
