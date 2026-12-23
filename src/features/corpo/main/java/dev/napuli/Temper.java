package dev.napuli;

/** The character of an athlete: what he does with the ball when nobody tells him, and how much he works when nobody looks. */
enum Temper {
    GENEROUS("Altruista", "Cerca sempre il compagno", .3f, -.14f, 0, 0, 1.05f),
    SELFISH("Accentratore", "Quando la palla è sua, tira", -.2f, .2f, -.15f, 0, .95f),
    FIERCE("Grintoso", "Su ogni pallone, anche quando non serve", 0, 0, .5f, -.15f, 1.1f),
    COOL("Freddo", "Più pesa la palla, meno gli trema la mano", 0, .03f, 0, .6f, 1),
    WORKER("Gran lavoratore", "Resta in palestra quando gli altri vanno a casa", .06f, 0, .15f, 0, 1.45f),
    LAZY("Pigro", "Talento tanto, voglia poca", 0, .06f, -.4f, .15f, .5f),
    HOTHEAD("Testa calda", "Un giorno fenomeno, un giorno disastro", -.06f, .1f, .25f, -.5f, .9f);

    final String title, what;
    /** more passes, more shots, more pressure on who has the ball, steadier under pressure: 0 = like anybody; work: how fast he grows */
    final float pass, shoot, press, calm, work;
    Temper(String title, String what, float pass, float shoot, float press, float calm, float work) { this.title = title; this.what = what; this.pass = pass; this.shoot = shoot; this.press = press; this.calm = calm; this.work = work; }
    private static final Temper[] ALL = values();
    static Temper of(int seed) { return ALL[Math.floorMod(seed, ALL.length)]; }
}
