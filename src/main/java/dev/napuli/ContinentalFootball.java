package dev.napuli;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

final class ContinentalFootball {
    private static final int CLUBS_PER_CUP = 8;
    private static final List<String> ROUNDS = List.of("Quarti", "Semifinali", "Finale");
    private static final int[] DEADLINE = {3, 7, 12};
    private static final int[] ROAD_BOOST = {1, 2, 2};

    record Match(int cup, int round, int slot, CityLeague.Fixture fixture, String winner) {
        static final Codec<Match> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 2).fieldOf("cup").forGetter(Match::cup),
                Codec.intRange(0, 2).fieldOf("round").forGetter(Match::round),
                Codec.intRange(0, 3).fieldOf("slot").forGetter(Match::slot),
                CityLeague.Fixture.CODEC.fieldOf("fixture").forGetter(Match::fixture),
                Codec.STRING.fieldOf("winner").forGetter(Match::winner)).apply(i, Match::new));
    }

    record Campaign(int season, long opened, long published, List<String> clubs, List<Match> matches) {
        static final Codec<Campaign> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("season").forGetter(Campaign::season),
                Codec.LONG.fieldOf("opened").forGetter(Campaign::opened),
                Codec.LONG.fieldOf("published").forGetter(Campaign::published),
                Codec.STRING.listOf(24, 24).fieldOf("clubs").forGetter(Campaign::clubs),
                Match.CODEC.listOf(12, 21).fieldOf("matches").forGetter(Campaign::matches)).apply(i, Campaign::new));
    }

    private static final AttachmentType<Map<String, Campaign>> CAMPAIGNS =
            AttachmentRegistry.<Map<String, Campaign>>builder()
                    .persistent(Codec.unboundedMap(Codec.STRING, Campaign.CODEC))
                    .buildAndRegister(Napuli.id("continental_football"));

    static boolean isFixture(String id) { return id.startsWith("eu/"); }

    static Campaign campaign(ServerLevel city, int season) {
        return city.getAttachedOrElse(CAMPAIGNS, Map.of()).get(Integer.toString(season));
    }

    static Campaign latestCalendarCampaign(ServerLevel city) {
        return city.getAttachedOrElse(CAMPAIGNS, Map.of()).values().stream()
                .max(java.util.Comparator.comparingInt(Campaign::season)).orElse(null);
    }

    static Campaign current(ServerLevel city) {
        var season = CityLeague.season(city);
        var existing = campaign(city, season.number());
        if (existing != null) return existing;
        long day = NapoliBroadcast.day(city);
        var previous = city.getAttachedOrElse(CityLeague.ARCHIVE, Map.of()).values().stream()
                .filter(f -> f.id().startsWith((season.number() - 1) + "/") && f.state().equals("played"))
                .toList();
        var created = create(season.number(), day, UltimateSpecials.today(city), previous);
        save(city, created);
        return created;
    }

    static Campaign create(int season, long day, long published, List<CityLeague.Fixture> previous) {
        int prior = season - 1;
        var italian = FootballDivisions.group("A").stream().map(FootballDivisions.Club::id).toList();
        var archived = previous.stream()
                .filter(f -> italian.contains(f.home()) && italian.contains(f.away()))
                .map(f -> new WorldLeagues.Fixture(0, f.home(), f.away(), f.homeGoals(), f.awayGoals())).toList();
        var italianMatches = archived.size() == italian.size() * (italian.size() - 1)
                ? archived : WorldLeagues.fixtures(italian, prior);
        var tables = new ArrayList<List<WorldLeagues.Standing>>();
        tables.add(WorldLeagues.standings(italian, italianMatches, Integer.MAX_VALUE));
        for (var league : WorldLeagues.League.values())
            tables.add(WorldLeagues.standings(league, prior, WorldLeagues.rounds(league)));

        var clubs = new ArrayList<String>();
        var matches = new ArrayList<Match>();
        // Positions in each domestic table, starting at zero. Italy has one more Conference berth.
        int[][][] berths = {
                {{0, 1}, {0, 1}, {0, 1}, {0}, {0}},
                {{2, 3}, {2, 3}, {2, 3}, {1}, {1}},
                {{4, 5}, {4}, {4}, {2, 3}, {2, 3}}
        };
        for (int cup = 0; cup < berths.length; cup++) {
            var entrants = new ArrayList<String>();
            for (int league = 0; league < tables.size(); league++)
                for (int rank : berths[cup][league]) entrants.add(tables.get(league).get(rank).team());
            clubs.addAll(entrants);
            Collections.shuffle(entrants, new Random(season * 8971L + cup));
            for (int slot = 0; slot < CLUBS_PER_CUP / 2; slot++)
                matches.add(match(season, day, cup, 0, slot, entrants.get(slot * 2), entrants.get(slot * 2 + 1)));
        }
        return new Campaign(season, day, published, List.copyOf(clubs), List.copyOf(matches));
    }

    private static Match match(int season, long day, int cup, int round, int slot, String home, String away) {
        String id = "eu/" + season + "/" + cup + "/" + round + "/" + slot;
        return new Match(cup, round, slot, new CityLeague.Fixture(id, home, away, day, 0, 0, 0, "scheduled", Map.of()), "");
    }

    static CityLeague.Fixture fixture(ServerLevel city, String id) {
        var campaign = campaignFor(city, id);
        if (campaign == null) return null;
        return campaign.matches().stream().map(Match::fixture).filter(f -> f.id().equals(id)).findFirst().orElse(null);
    }

    private static Campaign campaignFor(ServerLevel city, String id) {
        String[] parts = id.split("/", 4);
        return parts.length < 4 ? null : city.getAttachedOrElse(CAMPAIGNS, Map.of()).get(parts[1]);
    }

    static void put(ServerLevel city, CityLeague.Fixture f) {
        var campaign = campaignFor(city, f.id());
        if (campaign == null) return;
        var updated = update(campaign, f);
        save(city, updated);
        if (f.state().equals("played")) UltimateSpecials.continentalResult(city, updated);
    }

    static Campaign update(Campaign campaign, CityLeague.Fixture f) {
        var matches = new ArrayList<>(campaign.matches());
        for (int i = 0; i < matches.size(); i++) {
            var m = matches.get(i);
            if (!m.fixture().id().equals(f.id()) || !m.winner().isEmpty()) continue;
            String winner = "";
            if (f.state().equals("played")) {
                boolean homeWins = f.homeGoals() == f.awayGoals()
                        ? new Random(f.id().hashCode() * 163L + f.home().hashCode()).nextBoolean()
                        : f.homeGoals() > f.awayGoals();
                winner = homeWins ? f.home() : f.away();
            }
            matches.set(i, new Match(m.cup(), m.round(), m.slot(), f, winner));
            if (!winner.isEmpty() && m.round() < 2) {
                int opponentSlot = m.slot() ^ 1;
                var other = matches.stream().filter(x -> x.cup() == m.cup() && x.round() == m.round()
                        && x.slot() == opponentSlot && !x.winner().isEmpty()).findFirst().orElse(null);
                if (other != null) {
                    boolean first = m.slot() < other.slot();
                    matches.add(match(campaign.season(), f.completedDay(), m.cup(), m.round() + 1, m.slot() / 2,
                            first ? winner : other.winner(), first ? other.winner() : winner));
                }
            }
            break;
        }
        return new Campaign(campaign.season(), campaign.opened(), campaign.published(), campaign.clubs(), List.copyOf(matches));
    }

    static Map<String, Integer> boosts(Campaign campaign) {
        var boosts = new HashMap<String, Integer>();
        for (var m : campaign.matches())
            if (!m.winner().isEmpty()) boosts.merge(m.winner(), ROAD_BOOST[m.round()], Integer::sum);
        return Map.copyOf(boosts);
    }

    private static void save(ServerLevel city, Campaign campaign) {
        var copy = new HashMap<>(city.getAttachedOrElse(CAMPAIGNS, Map.of()));
        copy.put(Integer.toString(campaign.season()), campaign);
        city.setAttached(CAMPAIGNS, Map.copyOf(copy));
    }

    static List<CityLeague.Fixture> results(ServerLevel city) {
        return city.getAttachedOrElse(CAMPAIGNS, Map.of()).values().stream()
                .flatMap(c -> c.matches().stream()).filter(m -> !m.winner().isEmpty()).map(Match::fixture).toList();
    }

    static void tick(ServerLevel city) {
        long day = NapoliBroadcast.day(city);
        for (var campaign : city.getAttachedOrElse(CAMPAIGNS, Map.of()).values()) {
            var updated = campaign;
            for (int round = 0; round < 3; round++) {
                for (var m : updated.matches()) {
                    var f = m.fixture();
                    if (m.round() != round || !m.winner().isEmpty() || FootballPractice.activeFixture(city, f.id())
                            || day < Math.max(campaign.opened() + DEADLINE[round], f.day() + 1)) continue;
                    var random = new Random(f.id().hashCode());
                    var score = UltimateMatch.simulate(UltimatePromotions.squad(f.home()), UltimatePromotions.squad(f.away()), random);
                    double remaining = Math.clamp(1 - f.elapsed() / 3000.0, 0, 1);
                    updated = update(updated, new CityLeague.Fixture(f.id(), f.home(), f.away(), f.day(),
                            f.homeGoals() + (int) Math.round(remaining * score.home()),
                            f.awayGoals() + (int) Math.round(remaining * score.away()),
                            3000, "played", f.players(), Math.max(campaign.opened() + DEADLINE[round], f.day() + 1)));
                }
            }
            if (updated != campaign) {
                save(city, updated);
                UltimateSpecials.continentalResult(city, updated);
            }
        }
    }

    private static int enter(ServerPlayer player, String id, boolean play) {
        if (!CityCompanion.inCity(player) || player.isSpectator() || !player.isAlive() || Carabinieri.isJailed(player)) return 0;
        var f = fixture(player.level(), id);
        if (f == null || f.state().equals("played") || f.day() > NapoliBroadcast.day(player.level()))
            return CityCompanion.fail(player, "Questa partita europea non è disponibile.");
        if (play && !canPlay(player, f))
            return CityCompanion.fail(player, "Puoi scendere in campo solo con il tuo club italiano quando è qualificato.");
        return FootballPractice.startEuropean(player, f, play);
    }

    private static boolean canPlay(ServerPlayer p, CityLeague.Fixture f) {
        var membership = p.getAttached(CityLeague.MEMBER);
        return membership != null && FootballDivisions.division(membership.team()) == FootballDivisions.Division.A
                && CityLeague.side(p, f) >= 0;
    }

    static int media(ServerPlayer player) {
        if (!CityCompanion.inCity(player)) return CityCompanion.fail(player, "Il servizio sportivo è disponibile a Napoli.");
        var rows = new ArrayList<CompanionBoard.Entry>();
        rows.add(row("Coppe europee", "Calendario, risultati e tribuna dello stadio Maradona", "calcio europa"));
        for (var league : WorldLeagues.League.values())
            rows.add(row(league.label, "Classifica, calendario e risultati", leagueCommand(league)));
        return CityCompanion.show(player, "sport_internazionale", "Telenapoli · Calcio internazionale", rows);
    }

    private static String leagueCommand(WorldLeagues.League league) {
        return "calcio estero " + league.name().toLowerCase(Locale.ROOT);
    }

    private static int domestic(ServerPlayer p, WorldLeagues.League league, boolean previous, int requestedRound) {
        if (!CityCompanion.inCity(p)) return 0;
        var season = CityLeague.season(p.level());
        int edition = season.number() - (previous ? 1 : 0);
        int max = WorldLeagues.rounds(league);
        int played = previous ? max : WorldLeagues.playedRounds(season, NapoliBroadcast.day(p.level()), league);
        String command = leagueCommand(league) + (previous ? " precedente" : "");
        var rows = new ArrayList<CompanionBoard.Entry>();
        rows.add(row("Calcio internazionale", "Tutti i campionati e le coppe", "calcio estero"));
        if (requestedRound > 0) {
            int round = Math.clamp(requestedRound, 1, max);
            rows.add(row("Classifica", "Stagione " + edition, command));
            if (round > 1) rows.add(row("‹ Giornata " + (round - 1), "", command + " giornata " + (round - 1)));
            if (round < max) rows.add(row("Giornata " + (round + 1) + " ›", "", command + " giornata " + (round + 1)));
            for (var f : WorldLeagues.fixtures(league, edition))
                if (f.round() == round - 1) rows.add(row(CityLeague.name(f.home()) + " – " + CityLeague.name(f.away()),
                        round <= played ? f.homeGoals() + "–" + f.awayGoals() : "In programma", ""));
            return CityCompanion.show(p, "sport_internazionale/" + league.name() + (requestedRound > 0 ? "/giornate" : "/classifica"), league.label + " · Giornata " + round, rows);
        }
        rows.add(row("Calendario", played + " giornate giocate su " + max, command + " giornata " + Math.max(1, played)));
        rows.add(row(previous ? "Stagione corrente" : "Stagione precedente",
                previous ? "Classifica in corso" : "Classifica finale usata per le qualificazioni",
                leagueCommand(league) + (previous ? "" : " precedente")));
        int rank = 0;
        for (var s : WorldLeagues.standings(league, edition, played))
            rows.add(row(++rank + ". " + CityLeague.name(s.team()) + " · " + s.points() + " pt",
                    "PG " + s.played() + "  V " + s.wins() + "  N " + s.draws() + "  P " + s.losses()
                            + "  GF " + s.goals() + "  GS " + s.conceded() + "  DR " + s.difference(), ""));
        return CityCompanion.show(p, "sport_internazionale/" + league.name() + (requestedRound > 0 ? "/giornate" : "/classifica"), league.label + " · Stagione " + edition, rows);
    }

    static int board(ServerPlayer player, Campaign campaign) {
        if (campaign == null || !CityCompanion.inCity(player)) return 0;
        var rows = new ArrayList<CompanionBoard.Entry>();
        rows.add(row("Calcio internazionale", "Qualificate dalla classifica finale della stagione " + (campaign.season() - 1), "calcio estero"));
        var fixtures = campaign.matches().stream()
                .sorted(java.util.Comparator.comparingInt(Match::cup).thenComparingInt(Match::round).thenComparingInt(Match::slot)).toList();
        for (int cup = 0; cup < UltimateEurope.CUPS.size(); cup++) {
            rows.add(row(UltimateEurope.CUPS.get(cup), "Stadio Diego Armando Maradona · gara unica", ""));
            for (int round = 0; round < 3; round++) {
                for (var m : fixtures) {
                    if (m.cup() != cup || m.round() != round) continue;
                    var f = m.fixture();
                    String home = CityLeague.name(f.home()), away = CityLeague.name(f.away());
                    if (!m.winner().isEmpty()) {
                        String ending = CityLeague.name(m.winner()) + (round == 2 ? " campione" : " passa");
                        if (f.homeGoals() == f.awayGoals()) ending += " ai rigori";
                        rows.add(row(home + " " + f.homeGoals() + "–" + f.awayGoals() + " " + away,
                                ROUNDS.get(round) + " · " + ending, ""));
                    } else {
                        String status = f.state().equals("playing") ? " · In corso " + f.homeGoals() + "–" + f.awayGoals() : " · Giorno " + f.day();
                        rows.add(new CompanionBoard.Entry(Component.literal(home + " – " + away),
                                Component.literal(ROUNDS.get(round) + status + " · Guarda allo stadio"),
                                "calcio europa guarda " + f.id(), canPlay(player, f) ? "Gioca" : "",
                                canPlay(player, f) ? "calcio europa gioca " + f.id() : ""));
                    }
                }
            }
        }
        return CityCompanion.show(player, "sport_internazionale/europa", "Coppe europee · Stagione " + campaign.season(), rows);
    }

    private static CompanionBoard.Entry row(String title, String detail, String command) {
        return new CompanionBoard.Entry(title, detail, command);
    }

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            var abroad = Commands.literal("estero").executes(c -> media(c.getSource().getPlayerOrException()));
            for (var league : WorldLeagues.League.values()) {
                var node = Commands.literal(league.name().toLowerCase(Locale.ROOT))
                        .executes(c -> domestic(c.getSource().getPlayerOrException(), league, false, 0));
                var previous = Commands.literal("precedente")
                        .executes(c -> domestic(c.getSource().getPlayerOrException(), league, true, 0));
                node.then(matchday(league, false)).then(previous.then(matchday(league, true)));
                abroad.then(node);
            }
            var europe = Commands.literal("europa").executes(c -> {
                var p = c.getSource().getPlayerOrException();
                return CityCompanion.inCity(p) ? board(p, current(p.level())) : 0;
            });
            for (boolean play : new boolean[]{false, true})
                europe.then(Commands.literal(play ? "gioca" : "guarda")
                        .then(Commands.argument("partita", StringArgumentType.greedyString()).executes(c ->
                                enter(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "partita"), play))));
            dispatcher.register(Commands.literal("calcio").then(abroad).then(europe));
        });
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack>
    matchday(WorldLeagues.League league, boolean previous) {
        return Commands.literal("giornata").then(Commands.argument("turno",
                com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, WorldLeagues.rounds(league)))
                .executes(c -> domestic(c.getSource().getPlayerOrException(), league, previous,
                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "turno"))));
    }

    private ContinentalFootball() {}
}
