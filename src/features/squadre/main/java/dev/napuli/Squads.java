package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;

/** Careers in the team sports: try-out in the role one chooses, contract, training for members only, championship, pay. */
public final class Squads {
    /** skills: five, as TeamSport.skills */
    record Career(String club, int role, List<Integer> skills, int matches, int wins, int points, int assists) {
        static final Codec<Career> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("club").forGetter(Career::club), Codec.INT.fieldOf("role").forGetter(Career::role), Codec.INT.listOf().fieldOf("skills").forGetter(Career::skills),
                Codec.INT.fieldOf("matches").forGetter(Career::matches), Codec.INT.fieldOf("wins").forGetter(Career::wins), Codec.INT.fieldOf("points").forGetter(Career::points), Codec.INT.fieldOf("assists").forGetter(Career::assists)).apply(i, Career::new));
        Career with(String club, int role) { return new Career(club, role, skills, matches, wins, points, assists); }
        /** cap: as far as his body lets him; who is over it already keeps what he has */
        Career better(int skill, int by, int cap) { var s = new ArrayList<>(skills); s.set(skill, Math.max(s.get(skill), Math.min(cap, s.get(skill) + by))); return new Career(club, role, List.copyOf(s), matches, wins, points, assists); }
        Career played(boolean won, int points, int assists) { return new Career(club, role, skills, matches + 1, wins + (won ? 1 : 0), this.points + points, this.assists + assists); }
    }
    static final AttachmentType<Map<String, Career>> CAREERS = AttachmentRegistry.<Map<String, Career>>builder().persistent(Codec.unboundedMap(Codec.STRING, Career.CODEC)).copyOnDeath().buildAndRegister(Napuli.id("squadre_carriere"));
    /** what has been done on which day: try-outs, training, notices */
    private static final AttachmentType<Map<String, Long>> DAYS = AttachmentRegistry.<Map<String, Long>>builder().persistent(Codec.unboundedMap(Codec.STRING, Codec.LONG)).copyOnDeath().buildAndRegister(Napuli.id("squadre_giorni"));
    /** the matches played by somebody of us: they count instead of the one that is worked out */
    static final AttachmentType<Map<String, String>> RESULTS = AttachmentRegistry.<Map<String, String>>builder().persistent(Codec.unboundedMap(Codec.STRING, Codec.STRING)).buildAndRegister(Napuli.id("squadre_risultati"));
    static final int SESSIONS = 3, TOP_OVERALL = 66, TOP_MATCHES = 5, PASS = 50, PASS_TOP = 65;
    static final Map<UUID, HallTeam> PLAYING = new HashMap<>();
    private static final Map<Halls, HallTeam> OPEN = new EnumMap<>(Halls.class);
    private static final Map<Halls, Integer> WORK = new EnumMap<>(Halls.class);

    static HallTeam open(Halls h) { return OPEN.get(h); }
    static boolean isPlaying(net.minecraft.world.entity.player.Player p) { return PLAYING.containsKey(p.getUUID()); }
    static void view(ServerPlayer p, boolean far) { NetCourts.view(p, far); }
    static void note(ServerPlayer p, String text) { NapoliNotice.show(p, DailyLife.line(text)); }
    private static int no(ServerPlayer p, String text) { note(p, text); return 0; }
    static Career career(ServerPlayer p, TeamSport s) { return p.getAttachedOrElse(CAREERS, Map.of()).get(s.id); }
    /** null when he has no club now, even if he had one */
    static Career team(ServerPlayer p, TeamSport s) { var c = career(p, s); return c == null || c.club.isEmpty() ? null : c; }
    static void career(ServerPlayer p, TeamSport s, Career c) { var m = new HashMap<>(p.getAttachedOrElse(CAREERS, Map.of())); if (c == null) m.remove(s.id); else m.put(s.id, c); p.setAttached(CAREERS, Map.copyOf(m)); }
    static long mark(ServerPlayer p, String key) { return p.getAttachedOrElse(DAYS, Map.of()).getOrDefault(key, -1L); }
    static void mark(ServerPlayer p, String key, long day) { var m = new HashMap<>(p.getAttachedOrElse(DAYS, Map.of())); m.put(key, day); p.setAttached(DAYS, Map.copyOf(m)); }
    static long day(ServerLevel city) { return NapoliBroadcast.day(city); }

    /** what somebody without a team is worth in a role */
    static List<Integer> beginner(TeamSport s, int role) { var out = new ArrayList<Integer>(); for (int w : s.roles.get(role).weights()) out.add(46 + w * 4); return List.copyOf(out); }
    /** the same with the body he has chosen: some things come easier, some do not */
    static List<Integer> beginner(ServerPlayer p, TeamSport s, int role) { var b = Physique.build(p); if (b == null) return beginner(s, role); var out = new ArrayList<Integer>(); var plain = beginner(s, role); for (int i = 0; i < 5; i++) out.add(plain.get(i) + b.gift(s, i)); return List.copyOf(out); }
    /** what he does on court, as the numbers of his career tell it */
    static String style(TeamSport s, Career c) {
        if (c.matches == 0) return s.roles.get(c.role).name().toLowerCase(Locale.ROOT) + ", ancora da scoprire"; double points = c.points / (double) c.matches, assists = c.assists / (double) c.matches;
        return s == TeamSport.BASKET ? assists * 2.2 > points && assists >= 1.5 ? "regista: fai segnare gli altri" : points >= 8 ? "realizzatore: quando conta tiri tu" : "uomo squadra" : assists > points * 1.5 && assists >= 3 ? "regista: la palla passa da te" : points >= 4 ? "attaccante: la chiudi tu" : "uomo squadra";
    }
    /** what somebody did in a match, skill by skill: it is there that he grows */
    static int[] did(BasketMatch.Man m) { return new int[] {m.made * 2 + m.shots / 3, 1 + m.passes / 3, m.assists * 3 + m.passes / 4, m.steals * 3 + m.blocks * 3 + m.rebounds, 1 + m.rebounds + m.blocks}; }
    static int[] did(NetGame.Man m) { return new int[] {m.aces * 4 + 1, m.bumps / 2 + 1, m.sets / 2, m.points * 2, m.blocks * 4 + 1}; }
    static int overall(TeamSport s, int role, List<Integer> skills) { int sum = 0, all = 0; var w = s.roles.get(role).weights(); for (int i = 0; i < 5; i++) { sum += w[i] * skills.get(i); all += w[i]; } return Math.round(sum / (float) all); }
    static int overall(TeamSport s, Career c) { return overall(s, c.role, c.skills); }

    // ---------------------------------------------------------------- the championship
    static long season(long day) { return Math.floorDiv(day, TeamSport.SEASON); }
    static int round(long day) { return (int) Math.floorMod(day, (long) TeamSport.SEASON); }
    static String key(TeamSport s, long season, boolean top, int round, TeamSport.Game g) { return s.id + "/" + season + "/" + (top ? "A" : "C") + "/" + round + "/" + g.home(); }
    /** null = not played yet */
    static int[] result(ServerLevel city, TeamSport s, long season, boolean top, int round, TeamSport.Game g, long today) {
        String key = key(s, season, top, round, g), kept = city.getAttachedOrElse(RESULTS, Map.of()).get(key);
        if (kept != null) { var a = kept.split("-"); return new int[] {Integer.parseInt(a[0]), Integer.parseInt(a[1])}; }
        return season * TeamSport.SEASON + round < today ? s.simulate(key, s.club(g.home()), s.club(g.away())) : null;
    }
    static void keep(ServerLevel city, String key, int home, int away) {
        var m = new HashMap<>(city.getAttachedOrElse(RESULTS, Map.of())); long season = season(day(city)); m.keySet().removeIf(k -> Long.parseLong(k.split("/")[1]) < season - 1); m.put(key, home + "-" + away); city.setAttached(RESULTS, Map.copyOf(m));
    }
    static List<TeamSport.Row> table(ServerLevel city, TeamSport s, boolean top, long season, long today) {
        var rounds = s.rounds(top); var rows = new ArrayList<TeamSport.Row>();
        for (var c : s.division(top)) {
            int pts = 0, n = 0, w = 0, f = 0, a = 0;
            for (int r = 0; r < rounds.size(); r++) for (var g : rounds.get(r)) if (g.home().equals(c.id()) || g.away().equals(c.id())) {
                var score = result(city, s, season, top, r, g, today); if (score == null) continue; boolean home = g.home().equals(c.id()); int x = score[home ? 0 : 1], y = score[home ? 1 : 0]; n++; f += x; a += y; if (x > y) w++;
                pts += s == TeamSport.BASKET ? x > y ? 2 : 0 : x > y ? y >= 13 ? 2 : 3 : x >= 13 ? 1 : 0;
            }
            rows.add(new TeamSport.Row(c, pts, n, w, f, a));
        }
        rows.sort(Comparator.comparingInt((TeamSport.Row r) -> -r.points()).thenComparingInt(r -> -r.won()).thenComparingInt(r -> r.conceded() - r.scored()).thenComparing(r -> r.club().name())); return rows;
    }
    record Today(TeamSport.Game game, String key, boolean home, boolean played) { String them() { return home ? game.away() : game.home(); } }
    /** the match of this club today, or null on a day off */
    static Today today(ServerLevel city, TeamSport s, TeamSport.Club c) {
        long day = day(city); var rounds = s.rounds(c.top()); int r = round(day); if (r >= rounds.size()) return null;
        for (var g : rounds.get(r)) if (g.home().equals(c.id()) || g.away().equals(c.id())) return new Today(g, key(s, season(day), c.top(), r, g), g.home().equals(c.id()), result(city, s, season(day), c.top(), r, g, day) != null);
        return null;
    }
    static int appearance(TeamSport.Club c) { return c.top() ? 240 : 50; }
    static int bonus(TeamSport.Club c) { return c.top() ? 100 : 25; }

    // ---------------------------------------------------------------- pages
    private static CompanionBoard.Entry row(String title, String detail, String command) { return new CompanionBoard.Entry(title, detail, command); }
    static int home(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city")); var e = new ArrayList<CompanionBoard.Entry>();
        for (var s : TeamSport.values()) { var c = team(p, s); e.add(c == null ? row(s.title, "Non hai una squadra: fai un provino", "squadra sport " + s.id) : row(s.title + " · " + s.club(c.club).name(), s.roles.get(c.role).name() + " · " + overall(s, c) + " OVR · " + c.matches + " partite", "squadra sport " + s.id)); }
        var m = p.getAttached(CityLeague.MEMBER); e.add(m == null ? row("Calcio", "Non hai una squadra: fai un provino", "squadra sport calcio") : row("Calcio · " + CityLeague.name(m.team()), FootballPractice.roleLabel(p).getString() + " · " + FootballPractice.overall(p) + " OVR", "squadra sport calcio"));
        e.add(row("Ultimate Team", "Carte, rosa, stagioni", "calcio ultimate")); return CityCompanion.show(p, "squadre", "Le tue squadre", e);
    }
    static int page(ServerPlayer p, TeamSport s) {
        var e = new ArrayList<CompanionBoard.Entry>(); var c = team(p, s); String id = s.id;
        if (c != null) {
            var club = s.club(c.club); var t = today(p.level(), s, club); var hall = club.hall(); var sk = new StringBuilder(); for (int i = 0; i < 5; i++) sk.append(i == 0 ? "" : " · ").append(s.skills[i]).append(' ').append(c.skills.get(i));
            e.add(row(club.name() + " · " + s.roles.get(c.role).name() + " · " + overall(s, c) + " OVR", sk.toString(), ""));
            if (t == null) e.add(row("Oggi si riposa", "La nuova stagione comincia fra " + (TeamSport.SEASON - round(day(p.level()))) + " giorni", ""));
            else if (t.played) { var r = result(p.level(), s, season(day(p.level())), club.top(), round(day(p.level())), t.game, day(p.level())); e.add(row("Oggi: " + s.club(t.game.home()).name() + " " + r[0] + "–" + r[1] + " " + s.club(t.game.away()).name(), "Partita giocata", "")); }
            else e.add(row("Gioca la partita di oggi", (t.home ? "In casa" : "Trasferta (si gioca da voi)") + " contro " + s.club(t.them()).name() + " · " + appearance(club) + " € + " + bonus(club) + " € se vinci", "squadra partita " + id));
            e.add(row("Allenamento", "Cinque esercizi · oggi " + sessions(p, s) + "/" + SESSIONS + " · solo per chi è in squadra", "squadra allenamento " + id));
            e.add(row("I compagni", "Fisico, carattere, età e fin dove possono arrivare", "squadra rosa " + club.id()));
            if (t != null && !t.played) e.add(row("Gli avversari di oggi", s.club(t.them()).name() + ": chi sono e come giocano", "squadra rosa " + t.them()));
            e.add(row("Vai in palestra", hall.title + " · " + DailyLife.away(p.blockPosition(), hall.door()), "squadra vai " + club.id()));
            e.add(row("Statistiche", c.matches + " partite · " + c.wins + " vinte · " + c.points + " punti · " + c.assists + (s == TeamSport.BASKET ? " assist" : " alzate"), ""));
        }
        for (var club : s.clubs()) if (club.hall() != null && (c == null || !c.club.equals(club.id()))) e.add(row((c == null ? "Provino con " : "Cambia squadra: ") + club.name(), s.division(club) + " · " + club.hall().title + (club.top() ? " · servono " + TOP_OVERALL + " OVR e " + TOP_MATCHES + " partite" : ""), "squadra provino " + id + " " + club.id()));
        boolean top = c != null && s.club(c.club).top();
        for (boolean a : new boolean[] {top, !top}) { String d = a ? s.first : s.second, k = a ? "A" : "C"; e.add(row("Calendario · " + d, "Risultati e prossime giornate", "squadra calendario " + id + " " + k)); e.add(row("Classifica · " + d, s.division(a).size() + " squadre", "squadra classifica " + id + " " + k)); }
        e.add(s == TeamSport.BASKET ? row("Campetto", "Uno contro uno in strada", "basket") : row("Campo all'aperto", "Tre contro tre", "pallavolo")); if (c != null) e.add(row("Lascia la squadra", "Le abilità restano tue", "squadra lascia " + id)); e.add(row("Tutte le squadre", "Calcio, basket, pallavolo", "squadra"));
        return CityCompanion.show(p, "squadre/" + id, s.title, e);
    }
    static int calendar(ServerPlayer p, TeamSport s, boolean top) {
        var city = p.level(); long day = day(city), season = season(day); int now = round(day); var rounds = s.rounds(top); var e = new ArrayList<CompanionBoard.Entry>(); var c = team(p, s);
        // today and yesterday in full, of the other days only what is ours; without a club the next three
        var order = new ArrayList<Integer>(); order.add(now); order.add(now - 1); for (int r = 0; r < rounds.size(); r++) if (r != now && r != now - 1) order.add(r);
        for (int r : order) { if (r < 0 || r >= rounds.size()) continue; boolean whole = r == now || r == now - 1; long d = season * TeamSport.SEASON + r;
            for (var g : rounds.get(r)) { if (!whole && !(c != null ? g.home().equals(c.club) || g.away().equals(c.club) : r > now && r <= now + 2)) continue; var x = result(city, s, season, top, r, g, day); boolean mine = c != null && (g.home().equals(c.club) || g.away().equals(c.club)); e.add(row((mine ? "★ " : "") + s.club(g.home()).name() + (x == null ? " – " : " " + x[0] + "–" + x[1] + " ") + s.club(g.away()).name(), "Giornata " + (r + 1) + " · " + (d == day ? "oggi" : d < day ? "giocata" : "fra " + (d - day) + " giorni"), mine && d == day && x == null ? "squadra partita " + s.id : "")); } }
        e.add(row("Indietro", s.title, "squadra sport " + s.id)); return CityCompanion.show(p, "squadre/calendario/" + s.id, (top ? s.first : s.second) + " · stagione " + (season + 1), e);
    }
    static int roster(ServerPlayer p, String id) {
        var s = TeamSport.with(id); var club = s == null ? null : s.club(id); if (club == null) return no(p, "Questa squadra non c'è."); var e = new ArrayList<CompanionBoard.Entry>();
        for (var a : Athletes.roster(p.level(), s, club)) e.add(row(a.name() + " · " + s.roles.get(a.role()).name() + (a.bench() ? " (riserva)" : "") + " · " + a.overall(s) + " OVR", a.line(s) + ". " + a.temper().what + ".", ""));
        e.add(row("Indietro", s.title, "squadra sport " + s.id)); return CityCompanion.show(p, "squadre/rosa/" + id, club.name() + " · rosa", e);
    }
    static int standings(ServerPlayer p, TeamSport s, boolean top) {
        long day = day(p.level()); var e = new ArrayList<CompanionBoard.Entry>(); int n = 0; var c = team(p, s);
        for (var r : table(p.level(), s, top, season(day), day)) e.add(row(++n + ". " + (c != null && c.club.equals(r.club().id()) ? "★ " : "") + r.club().name() + " · " + r.points() + " pt", r.played() + " partite · " + r.won() + " vinte · " + r.scored() + "–" + r.conceded(), ""));
        e.add(row("Indietro", s.title, "squadra sport " + s.id)); return CityCompanion.show(p, "squadre/classifica/" + s.id, (top ? s.first : s.second) + " · classifica", e);
    }
    private static int sessions(ServerPlayer p, TeamSport s) { int n = 0; for (int i = 0; i < SESSIONS; i++) if (mark(p, "allena/" + s.id + "/" + i) == day(p.level())) n++; return n; }

    // ---------------------------------------------------------------- going there
    static int go(ServerPlayer p, String club) {
        var h = Halls.of(club); if (h == null) return no(p, "Questa squadra non ha una palestra in città."); if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city"));
        CityCompanion.pin(p, new CityCompanion.Goal(h.title, h.door(), DailyLife.line(h.title))); note(p, h.title + ": " + DailyLife.away(p.blockPosition(), h.door())); return 1;
    }
    /** the hall with its people, when one stands in it; otherwise the way there */
    private static HallTeam there(ServerPlayer p, String club, String why) {
        var h = Halls.of(club); if (h == null || !CityCompanion.inCity(p)) { go(p, club); return null; }
        var o = OPEN.get(h); if (o == null || !h.inside(p.blockPosition())) { go(p, club); note(p, why + " si fa al " + h.title + ": entra nel palazzetto e parla con il mister."); return null; }
        if (p.isPassenger() || p.isSpectator() || Carabinieri.isJailed(p) || FootballPractice.isPlaying(p) || BasketCourts.isPlaying(p) || NetCourts.isPlaying(p) || Dojo.isFighting(p) || isPlaying(p)) { note(p, "Finisci prima quello che stai facendo."); return null; }
        if (o.busy()) { note(p, "Il campo è occupato: aspetta che finiscano."); return null; } return o;
    }

    // ---------------------------------------------------------------- try-out
    static boolean may(ServerPlayer p, TeamSport s, TeamSport.Club club) { var c = career(p, s); return !club.top() || c != null && overall(s, c) >= TOP_OVERALL && c.matches >= TOP_MATCHES; }
    static int tryout(ServerPlayer p, TeamSport s, String id, int role) {
        var club = s.club(id); if (club == null || club.hall() == null) return no(p, "Questa squadra non fa provini."); var c = career(p, s); if (c != null && c.club.equals(id)) return no(p, "Giochi già qui.");
        if (!may(p, s, club)) return no(p, club.name() + " guarda solo chi ha almeno " + TOP_OVERALL + " OVR e " + TOP_MATCHES + " partite di campionato."); long day = day(p.level());
        if (mark(p, "passato/" + id) >= 0) return offer(p, s, club); if (mark(p, "provino/" + id) == day) return no(p, "Il provino di oggi non è andato: torna domani.");
        if (role < 0 && Physique.build(p) == null) return Physique.choose(p, id); // the body first: it decides what one can become
        if (role < 0) { // then: where do you play?
            var e = new ArrayList<CompanionBoard.Entry>(); for (int i = 0; i < s.roles.size(); i++) { var r = s.roles.get(i); e.add(row(r.name(), r.what(), "squadra provino " + s.id + " " + id + " " + i)); }
            e.add(row("Indietro", "", "squadra sport " + s.id)); return CityCompanion.show(p, "squadre/ruolo/" + s.id, "Provino · " + club.name(), e);
        }
        if (role >= s.roles.size()) return 0; var o = there(p, id, "Il provino"); if (o == null) return 0;
        var skills = c != null ? c.skills : beginner(p, s, role); mark(p, "ruolo/" + id, role); o.tryout(p, role, skills);
        note(p, "Provino da " + s.roles.get(role).name().toLowerCase(Locale.ROOT) + ": giochi con le riserve contro i titolari. Il mister ti guarda."); return 1;
    }
    private static int offer(ServerPlayer p, TeamSport s, TeamSport.Club club) {
        int role = (int) Math.max(0, mark(p, "ruolo/" + club.id())); return CityCompanion.show(p, "squadre/firma", club.name(), List.of(row("Firma con " + club.name(), s.division(club) + " · " + s.roles.get(role).name() + " · " + appearance(club) + " € a partita, " + bonus(club) + " € se vinci", "squadra firma " + club.id()), row("Ci penso", "L'offerta resta valida", "squadra sport " + s.id)));
    }
    static int sign(ServerPlayer p, String id) {
        var s = TeamSport.with(id); if (s == null) return 0; var club = s.club(id); if (club == null || mark(p, "passato/" + id) < 0 || !may(p, s, club)) return no(p, "Prima il provino."); int role = (int) mark(p, "ruolo/" + id); var c = career(p, s);
        career(p, s, c == null ? new Career(id, role, beginner(p, s, role), 0, 0, 0, 0) : c.with(id, role)); var m = new HashMap<>(p.getAttachedOrElse(DAYS, Map.of())); m.remove("passato/" + id); p.setAttached(DAYS, Map.copyOf(m));
        var shirt = FootballKits.shirt(id, false, false); shirt.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal("Maglia " + club.name())); if (!p.getInventory().add(shirt)) net.minecraft.world.level.block.Block.popResource(p.level(), p.blockPosition(), shirt);
        note(p, "Benvenuto al " + club.name() + "! Ora la palestra è anche tua: allenati e gioca una partita al giorno."); return page(p, s);
    }
    static int quit(ServerPlayer p, TeamSport s) { var c = team(p, s); if (c == null) return 0; career(p, s, c.with("", c.role)); return 1; }

    static int grade(HallTeam h, ServerPlayer p, int us, int them) {
        double g = 30 + (us > them ? 10 : 0);
        if (h.basket != null) for (var m : h.basket.men) if (m.player == p) { boolean tall = m.slot >= BasketMatch.POWER, play = m.slot == BasketMatch.POINT; g += m.points * 4.5 + m.assists * (play ? 9 : 6) + m.rebounds * (tall ? 6 : 4) + (m.steals + m.blocks) * 7 + Math.min(10, m.passes) - (m.shots - m.made) * 2 - m.lost * 3; }
        if (h.volley != null) for (var m : h.volley.men) if (m.player == p) g += m.points * 6 + m.aces * 3 + m.blocks * 5 + m.bumps * (m.slot == VolleyGame.LIBERO ? 5 : 3) + m.sets * (m.slot == VolleyGame.SETTER ? 3.5 : 2) - m.errors * 4;
        return (int) Math.clamp(Math.round(g), 0, 100);
    }
    /** the match is over */
    static void settle(HallTeam h, int us, int them) {
        var s = h.sport; for (var p : h.players()) {
            int grade = grade(h, p, us, them); var club = h.club();
            if (h.now.kind == HallTeam.TRYOUT) { judged(p, club.id(), club.name(), grade, club.top() ? PASS_TOP : PASS); if (mark(p, "passato/" + club.id()) >= 0) note(p, "Parla con il mister per firmare, oppure /squadra provino " + s.id + " " + club.id() + "."); }
            else if (h.now.kind == HallTeam.LEAGUE) {
                boolean won = us > them; int points = 0, assists = 0; if (h.basket != null) for (var m : h.basket.men) if (m.player == p) { points = m.points; assists = m.assists; } if (h.volley != null) for (var m : h.volley.men) if (m.player == p) { points = m.points; assists = m.sets; }
                var c = career(p, s).played(won, points, assists); int best = -1; int[] did = new int[5]; if (h.basket != null) for (var m : h.basket.men) if (m.player == p) did = did(m); if (h.volley != null) for (var m : h.volley.men) if (m.player == p) did = did(m);
                // he gets better at what he did most, as long as his body has room for it
                for (int i = 0; i < 5; i++) if (c.skills.get(i) < Physique.cap(p, s, i) && (best < 0 || did[i] > did[best])) best = i; boolean grows = grade >= 60 && best >= 0; if (grows) c = c.better(best, grade >= 85 ? 2 : 1, Physique.cap(p, s, best)); career(p, s, c);
                int pay = appearance(club) + (won ? bonus(club) : 0); NapoliStreet.credit(p, pay, "league", h.now.key);
                note(p, club.name() + " " + us + "–" + them + " " + s.club(h.now.them).name() + (won ? ". Vittoria! " : ". Peccato. ") + "Voto " + String.format(Locale.ITALIAN, "%.1f", 4 + grade * .06) + ", " + pay + " €" + (grows ? ", " + s.skills[best] + " " + c.skills.get(best) : "") + ".");
            }
        }
        if (h.now.kind == HallTeam.LEAGUE) {
            var who = new ArrayList<Athletes.Athlete>(); var did = new ArrayList<int[]>(); if (h.basket != null) for (var m : h.basket.men) if (m.who != null) { who.add(m.who); did.add(did(m)); } if (h.volley != null) for (var m : h.volley.men) if (m.who != null) { who.add(m.who); did.add(did(m)); }
            String news = Athletes.learn(h.level, s, who, did); if (!news.isEmpty()) for (var p : h.players()) note(p, "Crescono in campo: " + news + ".");
        }
        if (h.now.kind == HallTeam.LEAGUE) keep(h.level, h.now.key, h.now.home ? us : them, h.now.home ? them : us);
    }
    static void judged(ServerPlayer p, String club, String name, int grade, int needed) {
        if (grade >= needed) { mark(p, "passato/" + club, day(p.level())); note(p, "Provino superato: voto " + grade + " su " + needed + " richiesti. " + name + " ti vuole!"); }
        else { mark(p, "provino/" + club, day(p.level())); note(p, "Voto " + grade + ", ne servivano " + needed + ". Il mister: «Torna domani e fammi vedere di più.»"); }
    }
    /** who walks out of a match of the championship loses it */
    static void forfeit(ServerPlayer p, HallTeam h) {
        if (h.now.kind == HallTeam.LEAGUE && !h.now.settled && h.players().size() == 1) { int n = h.sport == TeamSport.BASKET ? 20 : 15; keep(h.level, h.now.key, h.now.home ? 0 : n, h.now.home ? n : 0); note(p, "Hai lasciato la partita: persa " + n + " a 0 a tavolino."); }
        else if (h.now.kind == HallTeam.TRYOUT && !h.now.settled) { mark(p, "provino/" + h.hall.club, day(h.level)); note(p, "Provino interrotto: riprova domani."); }
        h.leave(p);
    }

    // ---------------------------------------------------------------- match and training
    static int match(ServerPlayer p, TeamSport s) {
        var c = team(p, s); if (c == null || c.club.isEmpty()) return no(p, "Prima ti serve una squadra: /squadra sport " + s.id); var club = s.club(c.club); var t = today(p.level(), s, club); if (t == null) return no(p, "Oggi non si gioca: il campionato è fermo."); if (t.played) return no(p, "La partita di oggi è già stata giocata.");
        var here = OPEN.get(club.hall()); if (here != null && here.now.key.equals(t.key) && club.hall().inside(p.blockPosition()) && !isPlaying(p)) { if (here.join(p, c.role, c.skills)) { note(p, "Entri in campo con i tuoi compagni."); return 1; } return no(p, "Il tuo ruolo è occupato o si sta giocando un'azione: riprova fra poco."); }
        var o = there(p, club.id(), "La partita"); if (o == null) return 0; o.league(p, c.role, c.skills, t.them(), t.key, t.home); note(p, club.name() + " contro " + s.club(t.them()).name() + (s == TeamSport.BASKET ? ": quattro minuti, chi segna di più vince." : ": un set a 15.")); return 1;
    }
    static int training(ServerPlayer p, TeamSport s) {
        var c = team(p, s); if (c == null || c.club.isEmpty()) return no(p, "Gli allenamenti sono per chi è in squadra: fai prima un provino."); var e = new ArrayList<CompanionBoard.Entry>();
        for (int i = 0; i < 5; i++) e.add(row(s.skills[i] + " " + c.skills.get(i) + " · " + s.drills[i], "Più ne fai bene, più cresci", "squadra allenamento " + s.id + " " + i));
        e.add(row("Attrezzi", "Cyclette, vogatore, panca: una volta al giorno " + s.skills[4] + " +1", "")); e.add(row("Indietro", s.title, "squadra sport " + s.id)); return CityCompanion.show(p, "squadre/allenamento/" + s.id, "Allenamento · oggi " + sessions(p, s) + "/" + SESSIONS, e);
    }
    static int train(ServerPlayer p, TeamSport s, int what) {
        var c = team(p, s); if (c == null || c.club.isEmpty()) return no(p, "Gli allenamenti sono per chi è in squadra: fai prima un provino."); if (what < 0 || what > 4) return 0;
        if (sessions(p, s) >= SESSIONS) return no(p, "Per oggi basta: " + SESSIONS + " esercizi al giorno. Riposa."); var o = there(p, c.club, "L'allenamento"); if (o == null) return 0; o.train(p, c.role, c.skills, what); note(p, s.skills[what] + ": " + s.drills[what].toLowerCase(Locale.ROOT) + "."); return 1;
    }
    /** how much an exercise is worth: less and less near the top */
    static int gain(int good, int skill) { int g = good >= 9 ? 3 : good >= 6 ? 2 : good >= 3 ? 1 : 0; return skill >= 85 ? Math.min(g, 1) : skill >= 72 ? Math.min(g, 2) : g; }
    static void trained(ServerPlayer p, HallTeam h, int what, int good) {
        var s = h.sport; var c = team(p, s); h.finish(); if (c == null) return; for (int i = 0; i < SESSIONS; i++) if (mark(p, "allena/" + s.id + "/" + i) != day(h.level)) { mark(p, "allena/" + s.id + "/" + i, day(h.level)); break; }
        int cap = Physique.cap(p, s, what), old = c.skills.get(what); career(p, s, c.better(what, gain(good, old), cap)); int gain = career(p, s).skills.get(what) - old; p.causeFoodExhaustion(.6f); Physique.exercise(p, 90, 0); note(p, good + " su 10. " + s.skills[what] + (gain == 0 ? old >= cap && good >= 3 ? " " + old + ": col tuo fisico di più non si può." : " non cresce: riprova con più calma." : " +" + gain + ", ora " + career(p, s).skills.get(what) + "."));
    }
    /** the machines of a hall are for who plays there */
    static boolean machine(ServerPlayer p, net.minecraft.core.BlockPos at) {
        var h = Halls.at(at); if (h == null) return true; var c = team(p, h.sport()); if (c != null && c.club.equals(h.club)) return true;
        note(p, "Questa palestra è del " + h.sport().club(h.club).name() + ": per usarla devi essere in squadra. Il provino si chiede al mister."); return false;
    }
    static void machineDone(ServerPlayer p, net.minecraft.core.BlockPos at) {
        var h = Halls.at(at); if (h == null) return; var s = h.sport(); var c = team(p, s); if (c == null || mark(p, "attrezzi/" + s.id) == day(p.level())) return; mark(p, "attrezzi/" + s.id, day(p.level())); if (c.skills.get(4) < Math.min(90, Physique.cap(p, s, 4))) { career(p, s, c.better(4, 1, 99)); note(p, s.skills[4] + " +1 con gli attrezzi."); }
    }
    static void welcome(ServerPlayer p, HallTeam h) { var c = team(p, h.sport); boolean mine = c != null && c.club.equals(h.hall.club); note(p, h.hall.title + ", casa del " + h.club().name() + ". " + (mine ? "Parla con il mister per partita e allenamento." : "Parla con il mister per il provino.")); }

    // ---------------------------------------------------------------- football goes through the same door
    static final String[] LINES = {"DIFENSORE", "CENTROCAMPISTA", "ATTACCANTE"};
    static int football(ServerPlayer p) { return CityLeague.menu(p); }
    /** the contract without the try-out, for the photo tests */
    public static int signFootball(ServerPlayer p, String team) { return CityLeague.choose(p, team); }
    /** the exercises with the coach are for who has a club */
    static int footballDrill(ServerPlayer p, FootballGym.Drill drill) { return p.getAttached(CityLeague.MEMBER) == null ? no(p, "Gli esercizi con il mister sono per chi è in squadra: fai un provino da /squadra sport calcio. Gli attrezzi invece sono di tutti.") : FootballGym.start(p, drill); }
    private static String line(int slot) { return switch (FootballLineup.position(slot).line()) { case DEFENSE -> LINES[0]; case MIDFIELD -> LINES[1]; case ATTACK -> LINES[2]; default -> ""; }; }
    static int footballTryout(ServerPlayer p, String team, int slot) {
        if (FootballDivisions.club(team) == null || !CityCompanion.inCity(p)) return 0; if (!CityLeague.mayTry(p, team)) return no(p, "Offerta non disponibile per la tua carriera."); String name = CityLeague.name(team);
        if (mark(p, "passato/" + team) >= 0) return CityLeague.choose(p, team); if (mark(p, "provino/" + team) == day(p.level())) return no(p, "Il provino di oggi non è andato: torna domani."); String mine = p.getAttached(FootballPractice.POSITION);
        if (slot < 0) {
            var e = new ArrayList<CompanionBoard.Entry>(); for (int i = 0; i < FootballLineup.SIZE; i++) { var pos = FootballLineup.position(i); boolean ok = i > 0 && (mine == null || mine.equals(line(i))); e.add(row(pos.name(), i == 0 ? "I portieri non fanno carriera, per ora" : ok ? "Provino in questo ruolo" : "La tua carriera è in un altro reparto", ok ? "squadra provino calcio " + team + " " + i : "")); }
            e.add(row("Indietro", "", "calcio campionato")); return CityCompanion.show(p, "squadre/ruolo/calcio", "Provino · " + name, e);
        }
        if (slot < 1 || slot >= FootballLineup.SIZE || mine != null && !mine.equals(line(slot))) return 0; var roster = UltimatePromotions.roster(team).stream().map(UltimatePromotions.Edition::card).toList(); if (roster.size() < FootballLineup.SIZE) return 0;
        var first = roster.subList(0, FootballLineup.SIZE); var second = new ArrayList<>(first); for (int i = FootballLineup.SIZE; i < roster.size(); i++) for (int k = 0; k < FootballLineup.SIZE; k++) if (second.get(k) == first.get(k) && FootballLineup.rosterPosition(i).equals(FootballLineup.position(k))) { second.set(k, roster.get(i)); break; }
        var end = new FootballPractice.Special(p, "Riserve", "Titolari", List.copyOf(second), first, 1800, true, o -> {
            if (!o.finished()) { mark(p, "provino/" + team, day(p.level())); note(p, "Provino interrotto: riprova domani."); return; }
            int grade = (int) Math.clamp(34 + o.goals() * 18 + o.assists() * 12 + o.passes() * 3 + o.recoveries() * 5 + o.shots() * 3 + (o.home() > o.away() ? 10 : 0), 0, 100); FootballPractice.selectRole(p, line(slot)); judged(p, team, name, grade, 50); if (mark(p, "passato/" + team) >= 0) CityLeague.choose(p, team);
        });
        int ok = FootballPractice.startSpecial(end, slot, null); if (ok > 0) note(p, "Provino da " + FootballLineup.position(slot).name().toLowerCase(Locale.ROOT) + " con il " + name + ": giochi con le riserve contro i titolari."); return ok;
    }

    // ---------------------------------------------------------------- keys, commands, life of the halls
    static boolean act(ServerPlayer p, int what) {
        var h = PLAYING.get(p.getUUID()); if (h == null || h.basket == null) return false; var g = h.basket; int i = h.slot(p); if (i < 0) return true;
        switch (what) { case 0 -> { if (!g.shoot(i)) g.jump(i); } case 1 -> g.release(i); case 2 -> g.steal(i); case 3 -> g.feint(i); case 4 -> { if (g.owner == i) g.pass(i); else g.ask(i); } default -> {} } return true;
    }
    static boolean act(ServerPlayer p, int what, int dir) { var h = PLAYING.get(p.getUUID()); if (h == null || h.volley == null) return false; if (what < 3) for (var m : h.volley.men) if (m.player == p) h.volley.act(m, what, dir); return true; }
    private static int leave(ServerPlayer p) { var h = PLAYING.get(p.getUUID()); if (h == null) return 0; forfeit(p, h); return 1; }
    private interface Do { int run(ServerPlayer p, TeamSport s); }
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> each(String word, Do what) { var l = Commands.literal(word); for (var s : TeamSport.values()) l.then(Commands.literal(s.id).executes(c -> what.run(c.getSource().getPlayerOrException(), s))); return l; }
    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(HoopsView.TYPE, HoopsView.CODEC);
        CommandRegistrationCallback.EVENT.register((d, r, env) -> {
            var root = Commands.literal("squadra").executes(c -> home(c.getSource().getPlayerOrException())).then(Commands.literal("esci").executes(c -> leave(c.getSource().getPlayerOrException())));
            root.then(each("sport", Squads::page).then(Commands.literal("calcio").executes(c -> football(c.getSource().getPlayerOrException())))); root.then(each("partita", Squads::match));
            root.then(each("lascia", (p, s) -> { if (quit(p, s) == 0) return 0; note(p, "Hai lasciato la squadra."); return page(p, s); }));
            for (String w : new String[] {"calendario", "classifica"}) { var l = Commands.literal(w); for (var s : TeamSport.values()) { var x = Commands.literal(s.id); for (boolean top : new boolean[] {true, false}) x.then(Commands.literal(top ? "A" : "C").executes(c -> { var p = c.getSource().getPlayerOrException(); return w.equals("calendario") ? calendar(p, s, top) : standings(p, s, top); })); l.then(x); } root.then(l); }
            var t = Commands.literal("allenamento"); for (var s : TeamSport.values()) t.then(Commands.literal(s.id).executes(c -> training(c.getSource().getPlayerOrException(), s)).then(Commands.argument("n", IntegerArgument.integer(0, 4)).executes(c -> train(c.getSource().getPlayerOrException(), s, IntegerArgument.getInteger(c, "n"))))); root.then(t);
            var pr = Commands.literal("provino"); for (String id : new String[] {"basket", "pallavolo", "calcio"}) { var s = TeamSport.of(id); pr.then(Commands.literal(id).then(Commands.argument("club", StringArgument.word()).suggests(net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, c, b) -> { for (var h : Halls.values()) if (h.sport() == s) b.suggest(h.club); return b.buildFuture(); })).executes(c -> pro(c, s, -1)).then(Commands.argument("ruolo", IntegerArgument.integer(0, 10)).executes(c -> pro(c, s, IntegerArgument.getInteger(c, "ruolo")))))); } root.then(pr);
            root.then(Commands.literal("firma").then(Commands.argument("club", StringArgument.word()).executes(c -> sign(c.getSource().getPlayerOrException(), StringArgument.getString(c, "club")))));
            root.then(Commands.literal("rosa").then(Commands.argument("club", StringArgument.word()).executes(c -> roster(c.getSource().getPlayerOrException(), StringArgument.getString(c, "club")))));
            root.then(Commands.literal("vai").then(Commands.argument("club", StringArgument.word()).executes(c -> go(c.getSource().getPlayerOrException(), StringArgument.getString(c, "club")))));
            d.register(root);
        });
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> { if (level.isClientSide()) return InteractionResult.PASS; if (isPlaying(player)) return InteractionResult.FAIL; for (var o : OPEN.values()) if (o.level == level && entity instanceof NapoliResident n && o.people.contains(n)) return InteractionResult.FAIL; return InteractionResult.PASS; });
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, level, hand, pos, face) -> !level.isClientSide() && isPlaying(player) ? InteractionResult.FAIL : InteractionResult.PASS);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { OPEN.clear(); PLAYING.clear(); WORK.clear(); });
        ServerTickEvents.END_SERVER_TICK.register(server -> { var city = server.getLevel(RealNaples.LEVEL); if (city != null) tick(city, server.getTickCount()); });
    }
    private static int pro(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> c, TeamSport s, int role) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = c.getSource().getPlayerOrException(); String club = StringArgument.getString(c, "club"); return s == null ? footballTryout(p, club, role) : tryout(p, s, club, role);
    }
    private static void tick(ServerLevel city, int t) {
        if (t % 20 == 7) for (var h : Halls.values()) {
            boolean near = false; for (var p : city.players()) if (h.far(p.blockPosition()) < 90) near = true; var o = OPEN.get(h);
            if (!near) { if (o != null) { o.close(); OPEN.remove(h); } WORK.remove(h); } else if (o == null && h.loaded(city)) { if (h.built(city)) { WORK.remove(h); OPEN.put(h, new HallTeam(city, h)); } else WORK.putIfAbsent(h, 0); }
        }
        for (var e : WORK.entrySet()) if (e.getValue() >= 0 && e.getKey().loaded(city)) e.setValue(e.getKey().build(city, e.getValue()) ? -1 : e.getValue() + 1);
        for (var o : List.copyOf(OPEN.values())) o.tick();
        if (t % 200 == 31) for (var p : city.players()) for (var s : TeamSport.values()) { var c = team(p, s); if (c == null || c.club.isEmpty() || mark(p, "avviso/" + s.id) == day(city)) continue; mark(p, "avviso/" + s.id, day(city)); var g = today(city, s, s.club(c.club)); if (g != null && !g.played) note(p, s.title + ": oggi si gioca contro " + s.club(g.them()).name() + ". Ti aspettano al " + s.club(c.club).hall().title + "."); }
    }
    private Squads() {}
}
