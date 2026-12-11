package dev.napuli;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static dev.napuli.UltimatePromotions.Edition;

final class UltimateMatch {
    record Goal(int minute, boolean home, String player) {}
    record Result(int home, int away, int homeShots, int awayShots, List<Goal> goals) {}
    private record Tactics(double buildup, double marking, double keeping, double stamina) {}

    static int overall(List<Edition> cards) {
        return (int) Math.round(cards.stream().mapToInt(e -> e.card().overall()).average().orElse(0));
    }

    static Result simulate(List<Edition> home, List<Edition> away, Random random) {
        var homeTactics = tactics(home);
        var awayTactics = tactics(away);
        var goals = new ArrayList<Goal>();
        int homeGoals = 0, awayGoals = 0, homeShots = 0, awayShots = 0;
        for (int phase = 0; phase < 24; phase++) {
            int minute = 1 + phase * 90 / 24 + random.nextInt(3);
            double control = Math.clamp(.5 + (homeTactics.buildup - awayTactics.buildup
                    - fatigue(homeTactics, minute) + fatigue(awayTactics, minute)) / 125, .16, .84);
            boolean homePossession = random.nextDouble() < control;
            var attackers = homePossession ? home : away;
            var attack = homePossession ? homeTactics : awayTactics;
            var defense = homePossession ? awayTactics : homeTactics;
            int slot = switch (random.nextInt(10)) {
                case 0 -> new int[]{1, 5, 6, 7}[random.nextInt(4)];
                case 1, 2, 3 -> new int[]{2, 3, 8}[random.nextInt(3)];
                case 4, 5, 6 -> random.nextBoolean() ? 9 : 10;
                default -> 4;
            };
            var shooter = attackers.get(slot).card();
            var ratings = shooter.ratings();
            double opening = .26 + (attack.buildup * .4 + ratings.dribbling() * .35 + ratings.pace() * .25
                    - defense.marking - fatigue(attack, minute)) / 165;
            if (random.nextDouble() >= Math.clamp(opening, .08, .65)) continue;
            if (homePossession) homeShots++;
            else awayShots++;
            double finish = .26 + (ratings.shooting() * .80 + ratings.strength() * .20
                    - defense.keeping - fatigue(attack, minute)) / 145;
            if (random.nextDouble() >= Math.clamp(finish, .05, .72)) continue;
            if (homePossession) homeGoals++;
            else awayGoals++;
            goals.add(new Goal(minute, homePossession, shooter.name()));
        }
        return new Result(homeGoals, awayGoals, homeShots, awayShots, List.copyOf(goals));
    }

    private static double fatigue(Tactics team, int minute) {
        return Math.max(0, minute - 45) / 45.0 * (100 - team.stamina) * .22;
    }

    private static Tactics tactics(List<Edition> squad) {
        var keeper = squad.getFirst().card().keeperRatings();
        double buildup = 0, marking = 0, stamina = 0;
        for (int slot = 1; slot < FootballLineup.SIZE; slot++) {
            var ratings = squad.get(slot).card().ratings();
            switch (FootballLineup.position(slot).line()) {
                case DEFENSE -> {
                    marking += (ratings.defense() * .65 + ratings.strength() * .12) / 4;
                    buildup += ratings.passing() * .10 / 4;
                }
                case MIDFIELD -> {
                    buildup += (ratings.passing() * .51 + ratings.dribbling() * .22) / 3;
                    marking += ratings.defense() * .23 / 3;
                }
                case ATTACK -> buildup += ratings.pace() * .10 / 3;
                default -> throw new IllegalStateException("Multiple keepers in the starting lineup");
            }
            stamina += ratings.stamina() / 10.0;
        }
        buildup += keeper.kicking() * .07;
        double keeping = keeper.reflexes() * .35 + keeper.positioning() * .25 + keeper.diving() * .25 + keeper.handling() * .15;
        return new Tactics(buildup, marking, keeping, stamina);
    }

    private UltimateMatch() {}
}
