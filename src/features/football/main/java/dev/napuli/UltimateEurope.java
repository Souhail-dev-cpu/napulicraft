package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

final class UltimateEurope {
    static final List<String> CUPS = List.of("Champions League", "Europa League", "Conference League");
    private static final int[] RESOLVE_DAY = {3, 7, 12};
    private static final int[] BOOSTS = {1, 2, 2};

    record Tie(int cup, int round, String home, String away, int homeGoals, int awayGoals, String winner) {
        static final Codec<Tie> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 2).fieldOf("cup").forGetter(Tie::cup),
                Codec.intRange(0, 2).fieldOf("round").forGetter(Tie::round),
                Codec.STRING.fieldOf("home").forGetter(Tie::home),
                Codec.STRING.fieldOf("away").forGetter(Tie::away),
                Codec.INT.fieldOf("home_goals").forGetter(Tie::homeGoals),
                Codec.INT.fieldOf("away_goals").forGetter(Tie::awayGoals),
                Codec.STRING.fieldOf("winner").forGetter(Tie::winner)).apply(i, Tie::new));

        boolean resolved(long elapsed) { return elapsed >= RESOLVE_DAY[round]; }
        String roundName() { return switch (round) { case 0 -> "Quarti"; case 1 -> "Semifinale"; default -> "Finale"; }; }
        int bonus(String club, long elapsed) { return resolved(elapsed) && winner.equals(club) ? BOOSTS[round] : 0; }
    }

    static List<Tie> build(long seed, List<String> qualifiers) {
        var output = new ArrayList<Tie>();
        var random = new Random(seed);
        for (int cup = 0; cup < CUPS.size(); cup++) {
            var clubs = new ArrayList<>(qualifiers.subList(cup * 8, (cup + 1) * 8));
            Collections.shuffle(clubs, random);
            for (int round = 0; round < 3; round++) {
                var winners = new ArrayList<String>();
                for (int n = 0; n < clubs.size(); n += 2) {
                    String home = clubs.get(n), away = clubs.get(n + 1);
                    var a = UltimatePromotions.squad(home);
                    var b = UltimatePromotions.squad(away);
                    var first = UltimateMatch.simulate(a, b, random);
                    int scoredHome = first.home(), scoredAway = first.away();
                    if (round < 2) {
                        var second = UltimateMatch.simulate(b, a, random);
                        scoredHome += second.away();
                        scoredAway += second.home();
                    }
                    String winner = scoredHome == scoredAway ? (random.nextBoolean() ? home : away)
                            : scoredHome > scoredAway ? home : away;
                    output.add(new Tie(cup, round, home, away, scoredHome, scoredAway, winner));
                    winners.add(winner);
                }
                clubs = winners;
            }
        }
        return List.copyOf(output);
    }

    static List<String> qualifiers(CityLeague.Season season) {
        var points = new java.util.HashMap<String, Integer>();
        for (var f : season.fixtures()) {
            if (!f.state().equals("played")) continue;
            points.merge(f.home(), Integer.compare(f.homeGoals(), f.awayGoals()) == 1 ? 3 : f.homeGoals() == f.awayGoals() ? 1 : 0, Integer::sum);
            points.merge(f.away(), Integer.compare(f.awayGoals(), f.homeGoals()) == 1 ? 3 : f.homeGoals() == f.awayGoals() ? 1 : 0, Integer::sum);
        }
        return java.util.stream.Stream.of(FootballDivisions.Division.A, FootballDivisions.Division.B)
                .flatMap(tier -> tier.clubs.stream().sorted(Comparator
                        .comparingInt((FootballDivisions.Club c) -> points.getOrDefault(c.id(), 0)).reversed()
                        .thenComparing(Comparator.comparingInt((FootballDivisions.Club c) ->
                                UltimateMatch.overall(UltimatePromotions.squad(c.id()))).reversed())
                        .thenComparing(FootballDivisions.Club::id)))
                .map(FootballDivisions.Club::id).limit(24).toList();
    }

    private UltimateEurope() {}
}
