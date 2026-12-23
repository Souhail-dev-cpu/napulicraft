package dev.napuli;

import java.util.*;

import static dev.napuli.UltimatePromotions.Edition;

/**
 * How well eleven cards know each other: up to three points a man, thirty-three for the side. Two, four and seven of the same club are worth one,
 * two and three; three, five and eight of the same championship as well; two, five and eight of the same country, but only abroad: here almost
 * everybody is Italian. Each point is one more OVR on the pitch.
 */
final class UltimateChemistry {
    static final int MAX = 3, FULL = MAX * FootballLineup.SIZE;
    private static int step(long count, int one, int two, int three) { return count >= three ? 3 : count >= two ? 2 : count >= one ? 1 : 0; }

    static int[] of(List<Edition> squad) {
        var clubs = new HashMap<String, Integer>(); var leagues = new HashMap<String, Integer>(); var countries = new HashMap<String, Integer>();
        for (var e : squad) {
            var c = e.card();
            clubs.merge(c.clubId(), 1, Integer::sum); leagues.merge(c.division(), 1, Integer::sum);
            if (!c.identity().country().equals("IT")) countries.merge(c.identity().country(), 1, Integer::sum);
        }
        var points = new int[squad.size()];
        for (int i = 0; i < points.length; i++) {
            var c = squad.get(i).card();
            // his own card gets on with everybody
            points[i] = squad.get(i).id().startsWith("career/") ? MAX : Math.min(MAX, step(clubs.getOrDefault(c.clubId(), 0), 2, 4, 7)
                    + step(leagues.getOrDefault(c.division(), 0), 3, 5, 8) + step(countries.getOrDefault(c.identity().country(), 0), 2, 5, 8));
        }
        return points;
    }
    static int total(List<Edition> squad) { return Arrays.stream(of(squad)).sum(); }
    /** the cards as they play together */
    static List<Edition> together(List<Edition> squad) {
        var points = of(squad); var out = new ArrayList<Edition>(squad.size());
        for (int i = 0; i < points.length; i++) {
            var e = squad.get(i);
            out.add(new Edition(e.id(), e.player(), e.label(), e.style(), e.card().withOverall(Math.min(FootballRatings.MAX, e.card().overall() + points[i]))));
        }
        return List.copyOf(out);
    }

    /** the strongest eleven one owns, chemistry included: the best of each place first, then every single change that helps */
    static List<String> best(Collection<Edition> owned) {
        var places = new ArrayList<List<Edition>>();
        for (int slot = 0; slot < FootballLineup.SIZE; slot++) {
            int s = slot;
            places.add(owned.stream().filter(e -> UltimatePromotions.matches(s, e.card())).sorted(Comparator.comparingInt((Edition e) -> e.card().overall()).reversed().thenComparing(Edition::id)).toList());
        }
        List<Edition> winner = null; int most = -1;
        // from the best players, and from each club one has many of
        var starts = new ArrayList<String>(); starts.add("");
        owned.stream().collect(java.util.stream.Collectors.groupingBy(e -> e.card().clubId(), TreeMap::new, java.util.stream.Collectors.counting())).entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(4).forEach(e -> starts.add(e.getKey()));
        for (var club : starts) {
            var eleven = new ArrayList<Edition>(); var used = new HashSet<String>();
            for (var place : places) {
                var pick = place.stream().filter(e -> !used.contains(e.player())).max(Comparator.comparingInt((Edition e) -> e.card().overall() + (!club.isEmpty() && e.card().clubId().equals(club) ? 9 : 0))).orElse(null);
                if (pick == null) { eleven = null; break; }
                used.add(pick.player()); eleven.add(pick);
            }
            if (eleven == null) continue;
            int value = value(eleven);
            for (boolean better = true; better; ) {
                better = false;
                for (int slot = 0; slot < eleven.size(); slot++) for (var e : places.get(slot).subList(0, Math.min(40, places.get(slot).size()))) {
                    int s = slot; var old = eleven.get(slot);
                    if (e == old || java.util.stream.IntStream.range(0, eleven.size()).anyMatch(new Taken(eleven, s, e))) continue;
                    eleven.set(slot, e); int now = value(eleven);
                    if (now > value) { value = now; better = true; } else eleven.set(slot, old);
                }
            }
            if (value > most) { most = value; winner = List.copyOf(eleven); }
        }
        return winner == null ? List.of() : winner.stream().map(Edition::id).toList();
    }
    private record Taken(List<Edition> eleven, int slot, Edition e) implements java.util.function.IntPredicate {
        @Override public boolean test(int i) { return i != slot && eleven.get(i).player().equals(e.player()); }
    }
    private static int value(List<Edition> eleven) { return eleven.stream().mapToInt(e -> e.card().overall()).sum() + total(eleven); }
    private UltimateChemistry() {}
}
