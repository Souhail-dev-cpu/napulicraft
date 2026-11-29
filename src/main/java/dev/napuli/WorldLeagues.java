package dev.napuli;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Foreign first divisions are simulated on the same season calendar as Italy. */
final class WorldLeagues {
    enum League {
        PREMIER("Premier League", "GB", "Bournemouth:76, Arsenal:85, Aston Villa:80, Brentford:75, Brighton:78, Chelsea:84, Coventry City:72, Crystal Palace:78, Everton:76, Fulham:76, Hull City:70, Ipswich Town:71, Leeds United:75, Liverpool:87, Manchester City:87, Manchester United:82, Newcastle United:82, Nottingham Forest:77, Sunderland:74, Tottenham:81"),
        LALIGA("LaLiga", "ES", "Alavés:73, Athletic Club:81, Atlético Madrid:85, Barcelona:88, Celta Vigo:76, Deportivo:73, Elche:73, Espanyol:75, Getafe:75, Levante:73, Málaga:71, Osasuna:77, Racing Santander:74, Rayo Vallecano:76, Real Betis:81, Real Madrid:88, Real Sociedad:80, Sevilla:79, Valencia:78, Villarreal:82"),
        BUNDESLIGA("Bundesliga", "DE", "Augsburg:74, Bayer Leverkusen:84, Bayern München:88, Borussia Dortmund:85, Borussia Mönchengladbach:77, Eintracht Frankfurt:81, Elversberg:71, Freiburg:80, Hamburg:74, Hoffenheim:76, Köln:75, Mainz:77, Paderborn:72, RB Leipzig:84, Schalke 04:74, Stuttgart:82, Union Berlin:76, Werder Bremen:75"),
        LIGUE1("Ligue 1", "FR", "Angers:72, Auxerre:73, Brest:76, Le Havre:72, Le Mans:70, Lens:81, Lille:82, Lorient:74, Lyon:82, Marseille:84, Monaco:83, Nice:79, Paris FC:74, Paris Saint-Germain:88, Rennes:78, Strasbourg:79, Toulouse:76, Troyes:71");

        final String label, country;
        final List<Club> clubs;
        League(String label, String country, String spec) {
            this.label = label;
            this.country = country;
            this.clubs = java.util.Arrays.stream(spec.split(", ")).map(item -> {
                String[] pair = item.split(":", 2);
                return new Club(name().toLowerCase(java.util.Locale.ROOT) + "_" + slug(pair[0]), pair[0],
                        name(), country, Integer.parseInt(pair[1]));
            }).toList();
        }
    }

    record Club(String id, String name, String league, String country, int strength) {}
    private static final class Catalog {
        static final Map<String, Club> CLUBS = java.util.Arrays.stream(League.values())
                .flatMap(l -> l.clubs.stream()).collect(java.util.stream.Collectors.toUnmodifiableMap(Club::id, c -> c));
    }

    record Fixture(int round, String home, String away, int homeGoals, int awayGoals) {}
    record Standing(String team, int played, int wins, int draws, int losses, int goals, int conceded) {
        int points() { return wins * 3 + draws; }
        int difference() { return goals - conceded; }
        Standing add(int scored, int allowed) {
            return new Standing(team, played + 1, wins + (scored > allowed ? 1 : 0), draws + (scored == allowed ? 1 : 0),
                    losses + (scored < allowed ? 1 : 0), goals + scored, conceded + allowed);
        }
    }

    static Club club(String id) { return Catalog.CLUBS.get(id); }
    static int rounds(League league) { return (league.clubs.size() - 1) * 2; }

    static List<Fixture> fixtures(List<String> clubs, int season) {
        var rotation = new ArrayList<>(clubs);
        var matches = new ArrayList<Fixture>();
        for (int round = 0; round < clubs.size() - 1; round++) {
            for (int i = 0; i < clubs.size() / 2; i++) {
                String first = rotation.get(i), second = rotation.get(rotation.size() - 1 - i);
                String home = (round + i) % 2 == 0 ? first : second;
                String away = home.equals(first) ? second : first;
                matches.add(score(season, round, home, away));
                matches.add(score(season, round + clubs.size() - 1, away, home));
            }
            rotation.add(1, rotation.removeLast());
        }
        return matches.stream().sorted(Comparator.comparingInt(Fixture::round)).toList();
    }

    static List<Fixture> fixtures(League league, int season) {
        return fixtures(league.clubs.stream().map(Club::id).toList(), season);
    }

    static int playedRounds(CityLeague.Season season, long day, League league) {
        return (int) Math.clamp(day - season.opened(), 0, rounds(league));
    }

    static List<Standing> standings(List<String> clubs, List<Fixture> matches, int playedRounds) {
        var rows = new java.util.LinkedHashMap<String, Standing>();
        clubs.forEach(id -> rows.put(id, new Standing(id, 0, 0, 0, 0, 0, 0)));
        for (var f : matches)
            if (f.round < playedRounds && rows.containsKey(f.home) && rows.containsKey(f.away)) {
                rows.computeIfPresent(f.home, (id, row) -> row.add(f.homeGoals, f.awayGoals));
                rows.computeIfPresent(f.away, (id, row) -> row.add(f.awayGoals, f.homeGoals));
            }
        return rows.values().stream().sorted(Comparator.comparingInt(Standing::points).reversed()
                .thenComparing(Comparator.comparingInt(Standing::difference).reversed())
                .thenComparing(Comparator.comparingInt(Standing::goals).reversed()).thenComparing(Standing::team)).toList();
    }

    static List<Standing> standings(League league, int season, int playedRounds) {
        return standings(league.clubs.stream().map(Club::id).toList(), fixtures(league, season), playedRounds);
    }

    private static Fixture score(int season, int round, String home, String away) {
        var random = new Random(season * 19843L + round * 1559L + (home + "/" + away).hashCode());
        double margin = (strength(home) - strength(away)) * .059;
        return new Fixture(round, home, away, goals(random, Math.clamp(1.58 + margin, .36, 3.3)),
                goals(random, Math.clamp(1.20 - margin, .32, 3.2)));
    }

    private static int strength(String id) {
        var club = club(id);
        return club != null ? club.strength : UltimateMatch.overall(UltimatePromotions.squad(id));
    }

    private static int goals(Random random, double expected) {
        double bound = Math.exp(-expected), chance = random.nextDouble();
        int goals = 0;
        while (chance > bound && goals < 8) {
            goals++;
            chance *= random.nextDouble();
        }
        return goals;
    }

    private static String slug(String name) {
        return java.text.Normalizer.normalize(name.toLowerCase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^a-z0-9]+", "_").replaceAll("_$", "");
    }

    private WorldLeagues() {}
}
