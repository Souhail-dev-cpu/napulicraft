package dev.napuli;

import java.util.Random;

/** The body somebody is born with: what comes easy, where he stops growing, how fast food settles on him. Nobody is good at everything. */
public enum Build {
    LANKY("Longilineo", "Alto e leggero: salta e corre a lungo, nei contrasti soffre", 191, .7f, .7f, 90, 76, 96, 97, 95, 1.045f, -.16f, .0f),
    QUICK("Scattante", "Piccolo e rapido: il primo passo è suo, di forza ne ha poca", 174, .85f, .85f, 99, 79, 90, 93, 99, .955f, -.05f, .1f),
    ATHLETIC("Atletico", "Equilibrato: cresce dappertutto, non è il primo in niente", 183, 1, 1.1f, 93, 91, 92, 92, 96, 1, 0, .35f),
    POWERFUL("Potente", "Muscoli e spinta: vince i contrasti, si stanca prima", 188, 1.1f, 1.4f, 86, 97, 88, 80, 92, 1.02f, .02f, 1),
    STOCKY("Robusto", "Largo e pesante: non lo sposti, ma ingrassa solo a guardare una sfogliatella", 181, 1.45f, 1.1f, 78, 99, 77, 86, 90, .99f, .34f, .6f);

    public final String title, what; final int cm, pace, strength, jump, stamina, touch;
    /** how fast one puts on fat, and muscle */
    final float eats, muscles;
    /** how tall and how wide a resident with this body is drawn */
    public final float tall, wide, brawn;
    Build(String title, String what, int cm, float eats, float muscles, int pace, int strength, int jump, int stamina, int touch, float tall, float wide, float brawn) {
        this.title = title; this.what = what; this.cm = cm; this.eats = eats; this.muscles = muscles; this.pace = pace; this.strength = strength; this.jump = jump; this.stamina = stamina; this.touch = touch; this.tall = tall; this.wide = wide; this.brawn = brawn;
    }
    private static final Build[] ALL = values();
    static Build of(int i) { return i >= 0 && i < ALL.length ? ALL[i] : null; }

    /** as far as this body can go; the sports call the same things with other names */
    int cap(String what) {
        return switch (what) { case "pace" -> pace; case "strength" -> strength; case "stamina" -> stamina; case "jump" -> jump; case "dribbling" -> touch; default -> 99; };
    }
    int cap(TeamSport s, int skill) {
        return s == TeamSport.BASKET ? switch (skill) { case 1 -> touch; case 3 -> Math.min(99, (pace + strength + 6) / 2); case 4 -> (pace + jump + stamina) / 3; default -> 99; }
                : switch (skill) { case 0 -> Math.min(99, strength + 8); case 1 -> Math.min(99, pace + 6); case 3 -> Math.min(99, (strength + jump) / 2 + 5); case 4 -> Math.min(99, jump + (cm - 180) / 3 + 3); default -> 99; };
    }
    /** what comes easy at the start: from -6 to +6 */
    int gift(String what) { int c = cap(what); return c >= 99 && !what.equals("pace") && !what.equals("strength") ? 0 : Math.clamp(Math.round((c - 90) * .55f), -6, 6); }
    int gift(TeamSport s, int skill) { int c = cap(s, skill); return Math.clamp(Math.round((c - 90) * .5f), -6, 5); }

    /** who plays where: the tall ones under the ring, the quick ones with the ball */
    static Build pick(TeamSport s, int role, Random r) {
        int[] w = s == TeamSport.BASKET ? new int[][] {{1, 6, 3, 0, 0}, {2, 4, 4, 1, 0}, {2, 1, 5, 2, 0}, {2, 0, 2, 4, 2}, {3, 0, 0, 3, 3}}[role]
                : new int[][] {{3, 1, 4, 2, 0}, {6, 0, 1, 2, 0}, {2, 0, 2, 5, 1}, {3, 1, 5, 1, 0}, {0, 6, 3, 0, 1}, {2, 3, 4, 0, 1}}[role];
        int sum = 0; for (int x : w) sum += x; int n = r.nextInt(sum); for (int i = 0; i < w.length; i++) if ((n -= w[i]) < 0) return ALL[i]; return ATHLETIC;
    }
    /** the body that goes with the numbers of a football card */
    static Build of(FootballStats.Ratings r, int seed) {
        int spread = Math.floorMod(seed * 31 + 7, 9) - 4, pace = r.pace() + spread, strength = r.strength() - spread, stamina = r.stamina();
        if (strength - pace > 16) return Math.floorMod(seed, 3) == 0 ? STOCKY : POWERFUL; if (strength - pace > 7) return POWERFUL; if (pace - strength > 9) return QUICK; if (stamina - strength > 5) return LANKY; return ATHLETIC;
    }
}
