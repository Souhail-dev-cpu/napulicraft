package dev.napuli;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** Cards use the same club roster and played results as the season calendar. */
final class FootballCardBook {
    private static final String[] FIRST_NAMES = {"Gennaro", "Ciro", "Antonio", "Salvatore", "Luca", "Fabio", "Marco",
            "Matteo", "Luigi", "Giuseppe", "Alessandro", "Enzo", "Andrea", "Dario", "Vincenzo"};
    private static final String[] SURNAMES = {"Russo", "Greco", "Marino", "Esposito", "Vitale", "Rizzo", "Leone",
            "Ferraro", "Caputo", "Romano", "De Luca", "Coppola", "Ricci", "Costa", "Bruno"};
    private static final List<FootballDivisions.Division> DIVISIONS = List.of(FootballDivisions.Division.A,
            FootballDivisions.Division.B, FootballDivisions.Division.C, FootballDivisions.Division.D);

    private static final List<String> COUNTRIES = List.of(java.util.Locale.getISOCountries());
    private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<String> NATIONALITY =
            net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.<String>builder().persistent(com.mojang.serialization.Codec.STRING)
                    .copyOnDeath().buildAndRegister(Napuli.id("football_career_nationality"));

    private FootballCardBook() {}

    static String nationality(ServerPlayer player) { return player.getAttachedOrElse(NATIONALITY, "IT"); }

    static int setNationality(ServerPlayer player, String country) {
        String code = country.toUpperCase(java.util.Locale.ROOT);
        if (!COUNTRIES.contains(code)) return 0;
        player.setAttached(NATIONALITY, code);
        NapoliNotice.show(player, net.minecraft.network.chat.Component.translatable("napuli.football.cards.nationality_set", code));
        return 1;
    }

    static final List<String> LEGACY_CLUBS = List.of("napoli", "juventus", "inter", "milan", "roma", "lazio",
            "bari", "palermo", "spezia", "venezia", "sorrento", "avellino", "benevento", "casertana",
            "partenope", "mergellina", "centro", "fuorigrotta");
    private static final Map<String, Integer> LEGACY_NUMBERS = Map.ofEntries(
            Map.entry("napoli", 90), Map.entry("juventus", 95), Map.entry("inter", 100), Map.entry("milan", 105),
            Map.entry("roma", 110), Map.entry("lazio", 115), Map.entry("bari", 60), Map.entry("palermo", 65),
            Map.entry("spezia", 70), Map.entry("venezia", 75), Map.entry("sorrento", 30), Map.entry("avellino", 35),
            Map.entry("benevento", 40), Map.entry("casertana", 45), Map.entry("partenope", 0), Map.entry("mergellina", 5),
            Map.entry("centro", 10), Map.entry("fuorigrotta", 15));

    static int variant(String club, int slot) {
        int legacy = LEGACY_CLUBS.indexOf(club);
        if (legacy >= 0 && slot < 5) return legacy * 5 + slot;
        if (legacy >= 0 && slot < FootballLineup.SIZE) return 90 + legacy * 6 + slot - 5;
        if (legacy >= 0) return 198 + Math.floorMod(legacy + slot - FootballLineup.SIZE, 18);
        int pool = NapoliResident.Role.FOOTBALL_PLAYER.variants();
        return Math.floorMod(club.hashCode() + slot * 19, pool);
    }

    static String personKey(FootballCards.Card card) {
        String portrait = card.identity().portrait();
        String[] parts = portrait.split("/", 3);
        return parts.length == 3 && parts[0].equals("football") ? parts[2] : portrait;
    }

    static int npcOverall(String club, int slot) {
        var foreign = WorldLeagues.club(club);
        if (foreign != null) return foreign.strength() + Math.floorMod(club.hashCode() + slot * 7, 7) - 3;
        return 50 + FootballDivisions.division(club).ordinal() * 9 + Math.floorMod(club.hashCode() * 31 + slot * 7, 8);
    }

    static String npcId(String club, int slot) { return "npc/" + club + "/" + slot; }

    static FootballCards.Profile npc(String club, int slot, int assists) {
        int overall = npcOverall(club, slot);
        int nameIndex = LEGACY_NUMBERS.containsKey(club)
                ? (LEGACY_NUMBERS.get(club) + slot) * 17 : Math.floorMod(31 * club.hashCode() + slot * 17, 225);
        String name = FIRST_NAMES[Math.floorMod(nameIndex, FIRST_NAMES.length)] + " "
                + SURNAMES[Math.floorMod(nameIndex / FIRST_NAMES.length, SURNAMES.length)];
        var foreign = WorldLeagues.club(club);
        String country = foreign == null ? "IT" : foreign.country();
        if (foreign != null) {
            String[] names = switch (country) {
                case "GB" -> new String[]{"Daniel", "Oliver", "James", "Theo", "Ryan", "Ethan", "Isaac", "Louis"};
                case "ES" -> new String[]{"Álvaro", "Hugo", "Iker", "Pablo", "Adrián", "Sergio", "Diego", "Mateo"};
                case "DE" -> new String[]{"Lukas", "Jonas", "Felix", "Finn", "Niklas", "Leon", "Emil", "Anton"};
                default -> new String[]{"Lucas", "Théo", "Hugo", "Mathis", "Nolan", "Yanis", "Jules", "Noé"};
            };
            String[] surnames = switch (country) {
                case "GB" -> new String[]{"Walker", "Ward", "Bennett", "Wilson", "Turner", "Hughes", "Hall", "Brooks"};
                case "ES" -> new String[]{"García", "Vega", "Serrano", "Ruiz", "Molina", "Torres", "Gil", "Ramos"};
                case "DE" -> new String[]{"Weber", "Fischer", "Klein", "Vogel", "Wagner", "Koch", "Bauer", "Keller"};
                default -> new String[]{"Martin", "Moreau", "Dubois", "Laurent", "Mercier", "Fontaine", "Bernard", "Diallo"};
            };
            name = names[nameIndex % names.length] + " " + surnames[(nameIndex / 8) % surnames.length];
        }
        if (slot == 3) {
            switch (club) {
                case "napoli" -> { name = "Nicolás Vega"; country = "AR"; }
                case "inter" -> { name = "Rafael Nunes"; country = "BR"; }
                case "roma" -> { name = "Hugo Moreau"; country = "FR"; }
                case "venezia" -> { name = "Diego Molina"; country = "ES"; }
            }
        }
        var line = FootballLineup.rosterPosition(slot).line();
        var ratings = switch (line) {
            case KEEPER -> List.of(overall - 8, overall - 16, overall + 14, overall + 7, overall + 3);
            case DEFENSE -> List.of(overall - 4, overall - 9, overall + 8, overall + 6, overall - 1);
            case ATTACK -> List.of(overall + 5, overall + 9, overall - 12, overall - 4, overall + 2);
            default -> List.of(overall + 3, overall - 1, overall - 5, overall - 2, overall + 5);
        };
        var base = FootballStats.Ratings.fromSnapshot(ratings);
        int passing = Math.clamp(overall + (line == FootballLineup.Line.MIDFIELD ? 8 : -4), 1, 99);
        int dribbling = Math.clamp(overall + (line == FootballLineup.Line.ATTACK ? 8 : line == FootballLineup.Line.MIDFIELD ? 3 : -9), 1, 99);
        var attributes = new FootballStats.Ratings(base.pace(), base.shooting(), base.defense(), base.strength(),
                base.stamina(), passing, dribbling);
        String portrait = "football/" + variant(club, slot);
        if (slot >= 5 || !LEGACY_CLUBS.contains(club)) portrait += "/" + npcId(club, slot);
        var identity = new FootballCards.Identity(country, portrait, attributes.snapshot());
        return new FootballCards.Profile(name, switch (line) {
            case KEEPER -> "napuli.football.stats.keeper";
            case DEFENSE -> "napuli.football.role.defense";
            case ATTACK -> "napuli.football.role.attack";
            default -> "napuli.football.role.midfield";
        }, overall, assists, identity);
    }

    static Map<String, CityLeague.Participant> simulate(CityLeague.Fixture fixture, int home, int away, Random random) {
        var players = new HashMap<String, CityLeague.Participant>();
        for (int side : new int[]{0, 5}) {
            String club = side == 0 ? fixture.home() : fixture.away();
            int[] goals = new int[FootballLineup.SIZE], assists = new int[FootballLineup.SIZE];
            for (int g = 0; g < (side == 0 ? home : away); g++) {
                int scorer = random.nextInt(3) == 0 ? 1 + random.nextInt(FootballLineup.SIZE - 1)
                        : new int[]{4, 9, 10}[random.nextInt(3)];
                goals[scorer]++;
                if (random.nextInt(5) != 0) {
                    int creator = 1 + random.nextInt(FootballLineup.SIZE - 2);
                    if (creator >= scorer) creator++;
                    assists[creator]++;
                }
            }
            for (int i = 0; i < FootballLineup.SIZE; i++)
                players.put(npcId(club, i), new CityLeague.Participant(side, 3000, goals[i],
                        3 + random.nextInt(16), random.nextInt(7), npc(club, i, assists[i])));
        }
        return Map.copyOf(players);
    }

    private record Totals(FootballCards.Profile profile, String team, int games, int goals, int assists, int ratings) {
        Totals add(FootballCards.Profile next, String club, int scored, int created, int rating) {
            return new Totals(next, club, games + 1, goals + scored, assists + created, ratings + rating);
        }
        int average() { return Math.round(ratings / (float) games); }
        int ranking() { return average() + goals * 7 + assists * 5; }
        FootballCards.Card card(String playerId, String division) {
            var identity = profile.identity();
            if (playerId.startsWith("npc/") && !identity.portrait().startsWith("football/")) {
                String[] key = playerId.split("/");
                int slot = Integer.parseInt(key[2]);
                var modern = npc(team, slot, 0).identity();
                identity = new FootballCards.Identity(identity.country().isEmpty() ? "IT" : identity.country(), modern.portrait(),
                        identity.ratings().isEmpty() ? modern.ratings() : identity.ratings());
            } else if (identity.equals(FootballCards.Identity.UNKNOWN)) {
                identity = new FootballCards.Identity("", "player/" + playerId, List.of());
            }
            return new FootballCards.Card(profile.name(), profile.role(), CityLeague.name(team), division,
                    profile.overall(), games, goals, assists, average(), team, identity);
        }
    }

    static Map<String, CityLeague.Participant> participants(CityLeague.Fixture fixture) {
        if (!fixture.players().isEmpty()) return fixture.players();
        return simulate(fixture, fixture.homeGoals(), fixture.awayGoals(), new Random(fixture.id().hashCode()));
    }

    static int matchRating(CityLeague.Fixture fixture, CityLeague.Participant row) {
        int margin = fixture.homeGoals() - fixture.awayGoals();
        if (row.side() == 5) margin = -margin;
        int result = Integer.compare(margin, 0) * 5;
        return Math.clamp(60 + result + row.goals() * 10 + row.profile().assists() * 7
                + Math.min(10, row.passes() / 2) + Math.min(10, row.recoveries() * 2), 10, 100);
    }

    private static FootballDivisions.Division fixtureDivision(CityLeague.Fixture fixture) {
        int slash = fixture.id().indexOf('/');
        if (slash >= 0 && slash + 2 < fixture.id().length() && fixture.id().charAt(slash + 2) == '_') {
            char tier = fixture.id().charAt(slash + 1);
            if (tier >= 'A' && tier <= 'D') return FootballDivisions.Division.valueOf(String.valueOf(tier));
        }
        return FootballDivisions.division(fixture.home());
    }

    static List<FootballCards.Card> teamOfWeek(Collection<CityLeague.Fixture> fixtures, int week) {
        var cards = new ArrayList<FootballCards.Card>();
        var selected = new java.util.HashSet<String>();
        for (var division : DIVISIONS) {
            var table = new HashMap<String, Totals>();
            fixtures.stream().filter(f -> f.state().equals("played") && f.completedDay() >= 0
                            && Math.floorDiv(f.completedDay(), 7) == week && fixtureDivision(f) == division)
                    .sorted(Comparator.comparingLong(CityLeague.Fixture::completedDay).thenComparing(CityLeague.Fixture::id))
                    .forEach(f -> participants(f).forEach((id, row) -> {
                        if (!row.profile().known() || row.ticks() <= 0) return;
                        String club = row.side() == 0 ? f.home() : f.away();
                        var previous = table.getOrDefault(id, new Totals(row.profile(), club, 0, 0, 0, 0));
                        table.put(id, previous.add(row.profile(), club, row.goals(), row.profile().assists(), matchRating(f, row)));
                    }));
            int quota = switch (division) { case A -> 10; case B, C -> 4; case D -> 2; };
            table.entrySet().stream().sorted(Comparator.<Map.Entry<String, Totals>>comparingInt(e -> e.getValue().ranking())
                            .reversed().thenComparing(Comparator.comparingInt((Map.Entry<String, Totals> e) -> e.getValue().average())
                                    .reversed()).thenComparing(Map.Entry::getKey))
                    .filter(e -> !selected.contains(e.getKey())).limit(quota).forEach(e -> {
                        selected.add(e.getKey());
                        cards.add(e.getValue().card(e.getKey(), division.name()).weeklyVersion());
                    });
        }
        return List.copyOf(cards);
    }

    static int show(ServerPlayer player, boolean weekly, Integer requestedWeek) {
        if (player.level().dimension() != NapoliMap.LEVEL || !ServerPlayNetworking.canSend(player, FootballCards.TYPE)) return 0;
        var city = player.level();
        int currentWeek = Math.max(0, Math.toIntExact(Math.floorDiv(NapoliBroadcast.day(city), 7)));
        int week = currentWeek;
        var cards = new ArrayList<FootballCards.Card>();
        if (weekly) {
            var fixtures = new HashMap<>(city.getAttachedOrElse(CityLeague.ARCHIVE, Map.of()));
            CityLeague.season(city).fixtures().forEach(f -> fixtures.put(f.id(), f));
            if (requestedWeek != null) week = Math.min(week, requestedWeek);
            else {
                week = fixtures.values().stream().filter(f -> f.completedDay() >= 0 && Math.floorDiv(f.completedDay(), 7) < currentWeek)
                        .filter(f -> f.state().equals("played"))
                        .mapToInt(f -> Math.toIntExact(Math.floorDiv(f.completedDay(), 7))).max().orElse(currentWeek);
            }
            cards.addAll(teamOfWeek(fixtures.values(), week));
        } else {
            var member = player.getAttached(CityLeague.MEMBER);
            var division = member == null ? null : FootballDivisions.division(member.team());
            var own = FootballPractice.cardProfile(player, 0);
            cards.add(new FootballCards.Card(own.name(), own.role(), member == null ? "" : CityLeague.name(member.team()),
                    division == null ? "" : division.name(), own.overall(), 0, 0, 0, 0, member == null ? "" : member.team(), own.identity()));
            for (String club : LEGACY_CLUBS) {
                var team = FootballDivisions.club(club);
                for (int i = 0; i < 5; i++) {
                    var npc = npc(club, i, 0);
                    cards.add(new FootballCards.Card(npc.name(), npc.role(), team.name(), FootballDivisions.division(club).name(),
                            npc.overall(), 0, 0, 0, 0, club, npc.identity()));
                }
            }
        }
        ServerPlayNetworking.send(player, new FootballCards(week, currentWeek, weekly, cards));
        return 1;
    }
}
