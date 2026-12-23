package dev.napuli;

import dev.napuli.SportAction.Move;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/** The form, alone on the mat: one technique after another on the beat, turning along the lines on the floor; five judges give the mark. */
final class Kata extends Duel {
    /** what the hands ask: punch, kick, block */
    private record Step(int key, Move move, String name, int heading, double forward) {}
    enum Form {
        SHODAN("Heian Shodan", 28, "B-90,0 P-90,1 B90,1 P90,0 P90,1 B0,1 A0,1 A0,1 A0,1 B90,1 P90,1 B-90,1 P-90,1 B180,1 P180,1 P180,1 P180,1 S90,1 S135,1 S-90,1 S-135,1"),
        NIDAN("Heian Nidan", 25, "A-90,1 P-90,0 P-90,0 A90,1 P90,0 P90,0 K180,0 S0,1 S0,1 S0,1 P0,1 S90,1 S135,1 S-90,1 S-135,1 A180,1 K180,1 P180,0 A180,0 K180,1 P180,0 B180,1 B90,1 A135,1 B-90,1 A-135,1"),
        BASSAI("Bassai Dai", 21, "A0,2 B180,0 A180,0 A0,1 B0,0 A90,0 S90,0 P90,0 A90,0 P90,0 A90,0 S0,1 S0,1 S0,1 S0,-1 K0,0 S180,0 S180,1 P180,1 A180,1 P180,1 B180,1 K-90,1 B-90,0 P-90,0 K90,1 B90,0 P90,0 B180,1 S135,1 S-135,1");
        final String title; final int beat; final Step[] steps;
        Form(String title, int beat, String text) {
            this.title = title; this.beat = beat;
            var words = text.split(" "); steps = new Step[words.length];
            for (int i = 0; i < words.length; i++) {
                var w = words[i].substring(1).split(","); int h = Integer.parseInt(w[0]); double go = Double.parseDouble(w[1]) * .72;
                steps[i] = switch (words[i].charAt(0)) {
                    case 'P' -> new Step(LIGHT, Move.OI_ZUKI, "Oi-zuki", h, go); case 'K' -> new Step(HEAVY, Move.FRONT_KICK, "Mae-geri", h, go);
                    case 'A' -> new Step(GUARD, Move.AGE_UKE, "Age-uke", h, go); case 'S' -> new Step(GUARD, Move.SHUTO_UKE, "Shuto-uke", h, go); default -> new Step(GUARD, Move.GEDAN_BARAI, "Gedan-barai", h, go);
                };
            }
        }
        /** the one asked for with this belt */
        static Form of(int belt) { return belt < 2 ? SHODAN : belt < 4 ? NIDAN : BASSAI; }
    }
    final Form form; final double pass;
    int step = -1, since, pause = 80; private boolean done;
    double sum, mark = -1; int clean; private double heading; private Vec3 spot;

    Kata(ServerLevel city, Vec3 centre, double half, Form form, double pass) { super(city, centre, half, Art.KATA); this.form = form; this.pass = pass; spot = centre; }
    private Step now() { return step < 0 || step >= form.steps.length ? null : form.steps[step]; }
    int steps() { return form.steps.length; }
    double at() { return Math.min(1, since / (double) form.beat); }

    @Override void tick() {
        super.tick();
        var s = f[1]; if (s.body() == null) return;
        if (s.player != null) pace(s.player, .02);
        if (over > 0) { over++; return; }
        if (pause > 0) { if (pause == 62) { play(1, Move.REI, false); s.busy = 30; } if (s.busy == 0) pose(1, Move.KARATE_STANCE); if (--pause == 0) next(); return; }
        // he goes where the form takes him
        var want = spot; var d = flat(want.subtract(s.at));
        if (d.horizontalDistance() > .06) { if (s.player != null) shove(1, d.scale(.24)); else { s.npc.setPos(s.at.add(d.scale(.3))); s.at = s.npc.position(); } }
        if (++since > form.beat) { if (!done) judge(-1); next(); }
        if (s.busy == 0) pose(1, Move.KARATE_STANCE);
    }
    private void next() {
        since = 0; done = false;
        if (++step >= form.steps.length) { finish(); return; }
        var t = form.steps[step]; heading = t.heading;
        double a = Math.toRadians(heading); var to = spot.add(-Math.sin(a) * t.forward, 0, Math.cos(a) * t.forward);
        double r = half - .5; spot = new Vec3(Math.clamp(to.x, centre.x - r, centre.x + r), centre.y, Math.clamp(to.z, centre.z - r, centre.z + r));
        if (f[1].npc != null && f[1].player == null) { var n = f[1].npc; n.setYRot(t.heading); n.setYBodyRot(t.heading); n.setYHeadRot(t.heading); }
    }
    @Override void act(int who, int what, int dir) { if (over > 0 || pause > 0 || done || now() == null || what > GUARD) return; judge(what); }
    /** best in the middle of the beat, with the right technique */
    private void judge(int what) {
        var t = now(); done = true;
        double off = Math.abs(at() - .5) * form.beat; boolean right = what == t.key;
        double k = !right ? 0 : off <= 2 ? 1 : off <= 4.5 ? .8 : off <= 8 ? .5 : .15;
        sum += k; if (k >= .8) clean++;
        if (what >= 0) { play(1, right ? t.move : what == LIGHT ? Move.OI_ZUKI : what == HEAVY ? Move.FRONT_KICK : Move.GEDAN_BARAI, step % 2 == 1); f[1].busy = 14; }
        var s = f[1].at;
        if (k >= .8) { sound(s, SoundEvents.PLAYER_ATTACK_SWEEP, .5f, 1.2f); if (step % 9 == 8 || step == form.steps.length - 1) { sound(s, SoundEvents.PLAYER_ATTACK_CRIT, .9f, .8f); verdict = "KIAI!"; } else verdict = k == 1 ? "Perfetto" : "Bene"; }
        else { verdict = what < 0 ? "Saltato" : !right ? "Tecnica sbagliata" : at() < .5 ? "In anticipo" : "In ritardo"; if (what >= 0) sound(s, SoundEvents.PLAYER_ATTACK_WEAK, .5f, .7f); }
    }
    private String verdict = "";
    private void finish() {
        over = 1; play(1, Move.REI, false);
        double k = sum / form.steps.length; var marks = new StringBuilder(); double total = 0, low = 99, high = 0;
        for (int i = 0; i < 5; i++) { double m = Math.round((5 + 5 * k + (random.nextDouble() - .5) * .4) * 10) / 10.0; m = Math.clamp(m, 5, 10); total += m; low = Math.min(low, m); high = Math.max(high, m); marks.append(m).append("  "); }
        mark = Math.round((total - low - high) / 3 * 100) / 100.0;
        say(1, form.title + ": " + mark + (mark >= pass ? " · superato!" : " · serviva " + pass));
        f[1].saidAt = ticks + 90;
        finished.accept(f[1], mark >= pass);
    }
    @Override int[] view(int who) {
        var t = now(); var s = f[1]; int n = form.steps.length;
        if (over == 0) { s.said = pause > 0 ? form.title : t == null ? "" : (step + 1) + "/" + n + " · " + t.name + (done ? " · " + verdict : ""); s.saidAt = ticks; }
        int score = step <= 0 ? 100 : (int) (100 * sum / Math.max(1, step + (done ? 1 : 0)));
        return new int[] {art.ordinal(), over > 0 ? OVER : pause > 0 ? WAIT : GRIP, -1, Math.min(100, score), (int) (pass * 10), 100, 0, clean, n, (int) heading, over > 0 ? 0 : Math.max(0, (n - step) * form.beat / 20), 0, t == null ? -1 : t.key, done ? 1 : 0, (int) (at() * 1000), form.beat * 2};
    }
}
