package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** The ten divisions of Ultimate Team, eight matches a season, and what there is to achieve on the way. */
final class UltimateDivision {
    static final int LAST = 10, MATCHES = 8, UP = 15, DOWN = 6;

    record Progress(int division, int season, int points, int played, int best, long day, Map<String, Integer> today, Set<String> claimed, int fieldWins) {
        static final Progress START = new Progress(LAST, 1, 0, 0, LAST, -1, Map.of(), Set.of(), 0);
        static final Codec<Progress> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("division").forGetter(Progress::division), Codec.INT.fieldOf("season").forGetter(Progress::season),
                Codec.INT.fieldOf("points").forGetter(Progress::points), Codec.INT.fieldOf("played").forGetter(Progress::played),
                Codec.INT.fieldOf("best").forGetter(Progress::best), Codec.LONG.fieldOf("day").forGetter(Progress::day),
                Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("today").forGetter(Progress::today),
                Codec.STRING.listOf().xmap(l -> (Set<String>) new HashSet<>(l), List::copyOf).fieldOf("claimed").forGetter(Progress::claimed),
                Codec.INT.optionalFieldOf("field_wins", 0).forGetter(Progress::fieldWins)).apply(i, Progress::new));
        Progress { today = Map.copyOf(today); claimed = Set.copyOf(claimed); }

        /** a new day: the daily goals start again */
        Progress on(long now) {
            if (now == day) return this;
            var kept = new HashSet<>(claimed); for (var g : Goal.values()) if (g.daily) kept.remove(g.name());
            return new Progress(division, season, points, played, best, now, Map.of(), kept, fieldWins);
        }
        Progress count(String what, int much) {
            var next = new HashMap<>(today); next.merge(what, much, Integer::sum);
            return new Progress(division, season, points, played, best, day, next, claimed, fieldWins);
        }
        Progress wonOnField() { return new Progress(division, season, points, played, best, day, today, claimed, fieldWins + 1); }
        Progress claim(Goal g) { var next = new HashSet<>(claimed); next.add(g.name()); return new Progress(division, season, points, played, best, day, today, next, fieldWins); }
    }
    static final AttachmentType<Progress> PROGRESS = AttachmentRegistry.<Progress>builder().persistent(Progress.CODEC).copyOnDeath().buildAndRegister(Napuli.id("ultimate_progress"));
    static Progress of(ServerPlayer p, long day) { return p.getAttachedOrElse(PROGRESS, Progress.START).on(day); }

    /** how strong the rivals are: from the Serie D to the best of the Serie A */
    static int level(int division) { return 54 + (LAST - division) * 3; }
    /** every match of a season has its rival, always the same however often one looks */
    static FootballDivisions.Club rival(ServerPlayer p, Progress g) {
        int wanted = level(g.division) + g.played % 3 - 1;
        var near = STRENGTH.entrySet().stream().sorted(Comparator.comparingInt((Map.Entry<String, Integer> e) -> Math.abs(e.getValue() - wanted)).thenComparing(Map.Entry::getKey)).limit(14).toList();
        var random = new Random(p.getUUID().getLeastSignificantBits() ^ g.season * 7919L ^ g.division * 104729L);
        var order = new ArrayList<>(near); Collections.shuffle(order, random);
        return FootballDivisions.club(order.get(g.played % order.size()).getKey());
    }
    private static final Map<String, Integer> STRENGTH = strength();
    private static Map<String, Integer> strength() {
        var all = new TreeMap<String, Integer>();
        for (var d : FootballDivisions.Division.values()) for (var c : d.clubs) all.put(c.id(), UltimateMatch.overall(UltimatePromotions.squad(c.id())));
        return Map.copyOf(all);
    }

    record Step(Progress progress, int credits, String news) {}
    /** result: 1, 0 or -1 */
    static Step play(Progress g, int result) {
        int points = g.points + (result > 0 ? 3 : result == 0 ? 1 : 0), played = g.played + 1;
        if (played < MATCHES) return new Step(new Progress(g.division, g.season, points, played, g.best, g.day, g.today, g.claimed, g.fieldWins), 0, "");
        int next = points >= UP ? Math.max(1, g.division - 1) : points <= DOWN ? Math.min(LAST, g.division + 1) : g.division;
        int prize = 20 + (LAST - g.division) * 12 + (points >= UP ? 40 : 0);
        String news = points >= UP ? g.division == 1 ? "Campione della Divisione 1!" : "Promosso in Divisione " + next + "!" : next > g.division ? "Retrocesso in Divisione " + next : "Resti in Divisione " + g.division;
        return new Step(new Progress(next, g.season + 1, 0, 0, Math.min(g.best, next), g.day, g.today, g.claimed, g.fieldWins), prize, news + " · " + points + " punti in stagione");
    }

    enum Goal {
        GIOCA(true, "Gioca 2 partite", 2, 12), VINCI(true, "Vinci una partita", 1, 18), GOL(true, "Segna 4 gol", 4, 15),
        CAMPO(false, "Vinci una partita giocata in campo", 1, 50), INTESA(false, "Porta la rosa a 30 di intesa e 60 OVR", 1, 40), ORO(false, "Schiera una rosa da 70 OVR", 70, 90),
        DIECI(false, "Vinci 10 partite", 10, 80), COLLEZIONE(false, "Raccogli 50 carte diverse", 50, 80),
        SETTIMA(false, "Raggiungi la Divisione 7", 1, 100), QUARTA(false, "Raggiungi la Divisione 4", 1, 200), PRIMA(false, "Raggiungi la Divisione 1", 1, 400);
        final boolean daily; final String label; final int target, prize;
        Goal(boolean daily, String label, int target, int prize) { this.daily = daily; this.label = label; this.target = target; this.prize = prize; }
        int now(Progress g, UltimateTeam.Club club) {
            int best = g.best; var squad = club.squad(); int overall = UltimateMatch.overall(squad);
            return Math.min(target, switch (this) {
                case GIOCA, VINCI, GOL -> g.today.getOrDefault(name(), 0);
                case CAMPO -> g.fieldWins;
                case INTESA -> overall >= 60 && UltimateChemistry.total(squad) >= 30 ? 1 : 0;
                case ORO -> overall;
                case DIECI -> club.wins();
                case COLLEZIONE -> club.collection().size();
                case SETTIMA -> best <= 7 ? 1 : 0;
                case QUARTA -> best <= 4 ? 1 : 0;
                case PRIMA -> best <= 1 ? 1 : 0;
            });
        }
        boolean ready(Progress g, UltimateTeam.Club club) { return !g.claimed.contains(name()) && now(g, club) >= target; }
    }
    private UltimateDivision() {}
}
