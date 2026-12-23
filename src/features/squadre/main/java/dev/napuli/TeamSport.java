package dev.napuli;

import java.util.*;

/** The team sports that are played in a hall: roles, what one is good at, clubs of the season 2026-27, exercises. Football has its own: see CityLeague. */
enum TeamSport {
    BASKET("Basket", "basket", 5, "Serie A", "Serie C Campania",
            List.of(new Role("Playmaker", "Porta su la palla e fa giocare gli altri", 3, 3, 2, 1, 1), new Role("Guardia", "Tira da fuori e corre in contropiede", 3, 2, 2, 2, 1), new Role("Ala piccola", "Un po' di tutto, sui due lati del campo", 2, 2, 2, 2, 2), new Role("Ala grande", "Rimbalzi, blocchi e tiro dalla media", 2, 1, 1, 3, 3), new Role("Centro", "Sotto canestro: schiacciate, rimbalzi, stoppate", 2, 1, 1, 3, 3)),
            new String[] {"Tiro", "Palleggio", "Passaggio", "Difesa", "Atletica"},
            new String[] {"Dieci tiri da cinque posti", "Slalom palla in mano", "Dieci passaggi al compagno giusto", "Uno contro uno: ferma l'attacco", "Navetta fra le linee"}) {
        @Override List<Club> clubs() { return BASKET_CLUBS; }
    },
    VOLLEY("Pallavolo", "pallavolo", 6, "SuperLega", "Serie C Campania",
            List.of(new Role("Schiacciatore", "Attacca da posto quattro e riceve", 2, 3, 1, 3, 2), new Role("Centrale", "Muro e primo tempo", 2, 1, 1, 3, 3), new Role("Opposto", "Il braccio più forte della squadra", 3, 1, 1, 3, 2), new Role("Secondo schiacciatore", "Riceve, difende e attacca dalla seconda linea", 2, 3, 1, 3, 1), new Role("Libero", "Solo ricezione e difesa", 0, 4, 2, 0, 0), new Role("Palleggiatore", "Il regista: il secondo tocco è suo", 2, 1, 4, 1, 1)),
            new String[] {"Battuta", "Ricezione", "Alzata", "Attacco", "Muro"},
            new String[] {"Dieci battute in campo", "Dieci palle dell'allenatore da ricevere", "Dieci alzate per lo schiacciatore", "Dieci schiacciate", "Dieci attacchi da murare o difendere"}) {
        @Override List<Club> clubs() { return VOLLEY_CLUBS; }
    };

    /** weight of the five skills in the overall */
    record Role(String name, String what, int... weights) {}
    record Club(String id, String name, boolean top, float strength) {
        Halls hall() { for (var h : Halls.values()) if (h.club.equals(id)) return h; return null; }
    }
    private static final List<Club> BASKET_CLUBS = List.of(top("b_milano", "Olimpia Milano", .9f), top("b_bologna", "Virtus Bologna", .9f), top("b_venezia", "Reyer Venezia", .8f), top("b_trento", "Trentino Basket", .76f), top("b_tortona", "Derthona Tortona", .77f), top("b_napoli", "Napoli Basketball", .74f),
            top("b_trieste", "Trieste", .74f), top("b_reggio", "Reggio Emilia", .72f), top("b_varese", "Varese", .68f), top("b_treviso", "Treviso", .67f), top("b_cantu", "Cantù", .67f), top("b_udine", "Udine", .66f), top("b_scafati", "Scafati", .63f), top("b_verona", "Verona", .63f), top("b_maxima", "Maxima Roma", .65f), top("b_bcroma", "BC Roma", .62f),
            low("b_camaldoli", "Basket Camaldoli", .46f), low("b_mugnano", "Basket Mugnano", .44f), low("b_pozzuoli", "Basket Pozzuoli", .48f), low("b_portici", "Basket Portici", .42f), low("b_casoria", "Basket Casoria", .4f), low("b_bagnoli", "Basket Bagnoli", .38f), low("b_vomero", "Basket Vomero", .45f), low("b_nola", "Basket Nola", .36f)),
            VOLLEY_CLUBS = List.of(top("v_perugia", "Perugia", .92f), top("v_trento", "Trentino Volley", .9f), top("v_civitanova", "Civitanova", .85f), top("v_verona", "Verona Volley", .83f), top("v_piacenza", "Piacenza", .82f), top("v_modena", "Modena", .8f), top("v_milano", "Milano Volley", .76f), top("v_monza", "Monza", .7f), top("v_cisterna", "Cisterna", .69f), top("v_padova", "Padova", .67f), top("v_cuneo", "Cuneo", .65f), top("v_prata", "Prata di Pordenone", .63f),
            top("v_napoli", "Napoli Volley", .68f), top("v_salerno", "Salerno Volley", .62f),
            low("v_cangiani", "Pallavolo Pro Cangiani", .46f), low("v_vomero", "Volley Vomero", .47f), low("v_pianura", "Volley Pianura", .42f), low("v_marano", "Volley Marano", .44f), low("v_ercolano", "Volley Ercolano", .4f), low("v_aversa", "Volley Aversa", .48f), low("v_pompei", "Volley Pompei", .38f), low("v_secondigliano", "Volley Secondigliano", .37f));
    private static Club top(String id, String name, float strength) { return new Club(id, name, true, strength); }
    private static Club low(String id, String name, float strength) { return new Club(id, name, false, strength); }

    final String title, id, first, second; final int each; final List<Role> roles; final String[] skills, drills;
    TeamSport(String title, String id, int each, String first, String second, List<Role> roles, String[] skills, String[] drills) {
        this.title = title; this.id = id; this.each = each; this.first = first; this.second = second; this.roles = roles; this.skills = skills; this.drills = drills;
    }
    abstract List<Club> clubs();
    List<Club> division(boolean top) { return clubs().stream().filter(c -> c.top == top).toList(); }
    String division(Club c) { return c.top ? first : second; }
    Club club(String id) { return clubs().stream().filter(c -> c.id.equals(id)).findFirst().orElse(null); }
    static TeamSport of(String id) { for (var s : values()) if (s.id.equals(id)) return s; return null; }
    static TeamSport with(String club) { return club.startsWith("b_") ? BASKET : club.startsWith("v_") ? VOLLEY : null; }

    // ---------------------------------------------------------------- the season, worked out and not kept: the same day always tells the same story
    static final int SEASON = 18;
    record Game(String home, String away) {}
    record Row(Club club, int points, int played, int won, int scored, int conceded) {}
    /** once round for the sixteen of the first division, there and back for the eight of the second */
    List<List<Game>> rounds(boolean top) {
        var clubs = division(top); int n = clubs.size(); var out = new ArrayList<List<Game>>();
        for (int leg = 0; leg < (top ? 1 : 2); leg++) for (int r = 0; r < n - 1; r++) {
            var day = new ArrayList<Game>();
            for (int i = 0; i < n / 2; i++) {
                var a = clubs.get(i == 0 ? n - 1 : (r + i) % (n - 1)).id; var b = clubs.get((r + n - 1 - i) % (n - 1)).id;
                boolean turned = (i == 0 ? r : i) % 2 == 1 ^ leg == 1; day.add(turned ? new Game(b, a) : new Game(a, b));
            }
            out.add(List.copyOf(day));
        }
        return out;
    }
    /** what the score is when nobody of us has played: like the matches on the court, four minutes or one set to fifteen */
    int[] simulate(String key, Club home, Club away) {
        var r = new Random(key.hashCode() * 31L + 17); double edge = home.strength - away.strength + .04;
        if (this == BASKET) { int a = (int) Math.round(17 + edge * 16 + r.nextGaussian() * 4.2), b = (int) Math.round(17 - edge * 16 + r.nextGaussian() * 4.2); a = Math.max(6, a); b = Math.max(6, b); if (a == b) { if (r.nextDouble() < .5 + edge) a += 2; else b += 2; } return new int[] {a, b}; }
        boolean won = r.nextDouble() < Math.clamp(.5 + edge * 1.7, .05, .95); int less = Math.clamp((int) Math.round(10.5 - Math.abs(edge) * 9 + r.nextGaussian() * 2.6), 3, 13); return won ? new int[] {15, less} : new int[] {less, 15};
    }
}
