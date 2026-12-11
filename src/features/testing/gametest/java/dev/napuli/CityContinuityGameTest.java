package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.BlockPos;

public final class CityContinuityGameTest {
    @GameTest public void footballSpecialsUseFixedHolidayDatesAndAwardQuotas(GameTestHelper h) {
        long launch = java.time.LocalDate.of(2026, 12, 20).toEpochDay();
        var schedule = UltimateSpecials.schedule(launch, launch);
        var christmas = schedule.stream().filter(w -> w.kind() == UltimateSpecials.Kind.CHRISTMAS && w.active(launch)).findFirst().orElseThrow();
        h.assertTrue(christmas.end() == launch + 7, "Christmas opens for seven days on December 20");
        var newYear = schedule.stream().filter(w -> w.kind() == UltimateSpecials.Kind.NEW_YEAR).findFirst().orElseThrow();
        h.assertTrue(newYear.edition() == 2027 && newYear.active(java.time.LocalDate.of(2027, 1, 1).toEpochDay()),
                "The New Year event spans the calendar boundary");
        var valentine = schedule.stream().filter(w -> w.kind() == UltimateSpecials.Kind.VALENTINE).findFirst().orElseThrow();
        h.assertTrue(valentine.active(java.time.LocalDate.of(2027, 2, 14).toEpochDay()), "Valentine's Day is inside its own event");
        h.assertTrue(UltimateSpecials.easter(2027).equals(java.time.LocalDate.of(2027, 3, 28)), "Easter is calculated per year");
        var annual = schedule.stream().filter(w -> w.kind() == UltimateSpecials.Kind.YEAR).findFirst().orElseThrow();
        h.assertTrue(annual.edition() == 2026 && annual.end() - annual.start() == 14,
                "January rewards the previous calendar year for two weeks");

        var performances = new HashMap<String, UltimateForm>();
        var pool = UltimatePromotions.base().subList(0, 24);
        for (int i = 0; i < pool.size(); i++) {
            var card = pool.get(i);
            performances.put(card.player(), new UltimateForm(card.card(), 6, i, 2, i == pool.size() - 1 ? 510 : 465));
        }
        var season = new UltimateSpecials.Window(UltimateSpecials.Kind.SEASON, 4, launch, launch + 14);
        for (var period : List.of(annual, season)) {
            var award = UltimateSpecials.awards(period, performances);
            h.assertTrue(award.cards().size() == 12 && award.cards().getFirst().player().equals(pool.getLast().player()),
                    "Exactly twelve cards are ranked from the supplied period, led by the strongest performance");
            h.assertTrue(award.cards().stream().map(UltimatePromotions.Edition::id).distinct().count() == 12,
                    "Entries are unique and identify their own period");
        }
        h.assertTrue(UltimateSpecials.awards(season, Map.of()) == null, "Missing annual or seasonal evidence never supplies filler");
        h.succeed();
    }

    @GameTest public void footballFutureStarsForecastAndPersistLiveBoosts(GameTestHelper h) {
        long start = java.time.LocalDate.of(2026, 11, 29).toEpochDay();
        var pool = UltimatePromotions.base().stream().filter(e -> {
            int age = UltimateSpecials.youthAge(e.player(), start, Map.of());
            return age >= 17 && age <= 23;
        }).limit(25).toList();
        var form = new HashMap<String, UltimateForm>();
        for (var entry : pool) form.put(entry.player(), new UltimateForm(entry.card(), 6, 4, 3, 462));
        var window = new UltimateSpecials.Window(UltimateSpecials.Kind.FUTURE, (int) start, start, start + 14);
        var edition = UltimateSpecials.future(window, form, Map.of(), 88);
        h.assertTrue(UltimateSpecials.youthAge("player/test", start, Map.of("player/test", start)) == 17
                        && UltimateSpecials.youthAge("player/test", start - 1, Map.of("player/test", start)) == -1,
                "Career eligibility uses the fictional debut birthday and never precedes signing");
        h.assertTrue(edition.cards().size() == 20 && edition.cards().stream().allMatch(e ->
                        e.card().overall() > e.card().baseOverall() && e.card().games() == 6),
                "Twenty eligible young players get forecasts from their appearances");
        var first = edition.cards().getFirst();
        var featured = new UltimateSpecials.Drop(window, edition.cards(), Map.of(first.player(), 16), List.of());
        var club = UltimateTeam.Club.starter().buy(0, List.of(first, first));
        var refreshed = club.refreshSpecials(Map.of(window.id(), featured), start + 5);
        var owned = refreshed.collection().get(first.id());
        h.assertTrue(owned.copies() == 2 && owned.edition().card().overall() == first.card().overall() + 2,
                "A rise updates purchased copies without granting duplicates or changing their IDs");
        h.assertTrue(refreshed.refreshSpecials(Map.of(window.id(), featured), start + 6) == refreshed,
                "The same form data cannot apply a boost twice");

        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var stored = UltimateSpecials.Drop.CODEC.encodeStart(ops, featured).getOrThrow();
        h.assertTrue(UltimateSpecials.Drop.CODEC.parse(ops, stored).getOrThrow().equals(featured),
                "The edition, forecasts and progress can all be restored");
        h.succeed();
    }

    @GameTest public void footballRoadToFinalBoostsOnlyClubsThatAdvance(GameTestHelper h) {
        var ties = UltimateEurope.build(471, UltimateEurope.qualifiers(CityLeague.schedule(1, 0)));
        h.assertTrue(ties.size() == 21 && ties.stream().map(UltimateEurope.Tie::winner).allMatch(id -> FootballDivisions.club(id) != null),
                "Three eight-club tournaments play seven ties each");
        for (int cup = 0; cup < UltimateEurope.CUPS.size(); cup++) {
            int index = cup;
            var bracket = ties.stream().filter(tie -> tie.cup() == index).toList();
            var champion = bracket.getLast().winner();
            h.assertTrue(bracket.stream().mapToInt(tie -> tie.bonus(champion, 2)).sum() == 0
                            && bracket.stream().mapToInt(tie -> tie.bonus(champion, 3)).sum() == 1
                            && bracket.stream().mapToInt(tie -> tie.bonus(champion, 7)).sum() == 3
                            && bracket.stream().mapToInt(tie -> tie.bonus(champion, 12)).sum() == 5,
                    "Bonuses are applied once on the dates of advancement");
            var eliminated = bracket.getFirst();
            String eliminatedClub = eliminated.home().equals(eliminated.winner()) ? eliminated.away() : eliminated.home();
            h.assertTrue(bracket.stream().mapToInt(tie -> tie.bonus(eliminatedClub, 90)).sum() == 0,
                    "An eliminated club never receives bonuses for later rounds");
        }
        h.succeed();
    }

    @GameTest public void footballContinentalQualifiersAndLiveResultsUseTheSameCampaign(GameTestHelper h) {
        var premier = WorldLeagues.League.PREMIER;
        int rounds = WorldLeagues.rounds(premier);
        var english = WorldLeagues.fixtures(premier, 3);
        h.assertTrue(rounds == 38 && english.size() == 380
                && english.stream().map(f -> List.of(f.home(), f.away())).distinct().count() == 380,
                "Each English club plays every opponent home and away");
        h.assertTrue(WorldLeagues.standings(premier, 3, 5).stream().allMatch(f -> f.played() == 5),
                "The table only shows results from completed matchdays");

        var previous = CityLeague.schedule(3, 0).fixtures().stream()
                .filter(f -> FootballDivisions.group("A").stream().anyMatch(c -> c.id().equals(f.home())))
                .map(f -> new CityLeague.Fixture(f.id(), f.home(), f.away(), f.day(), f.home().equals("napoli") ? 3 : 0,
                        f.away().equals("napoli") ? 3 : 0, 3000, "played", Map.of(), f.day())).toList();
        var campaign = ContinentalFootball.create(4, 40, 20000, previous);
        var englishChampion = WorldLeagues.standings(premier, 3, rounds).getFirst().team();
        h.assertTrue(campaign.clubs().stream().distinct().count() == 24 && campaign.clubs().getFirst().equals("napoli")
                && campaign.clubs().contains(englishChampion) && FootballDivisions.division(englishChampion) == null,
                "Previous domestic results select 24 unique entrants and foreign champions have no career contract");
        for (int round = 0; round < 3; round++) {
            var snapshot = campaign.matches();
            for (var match : snapshot) {
                if (match.round() != round) continue;
                var f = match.fixture();
                campaign = ContinentalFootball.update(campaign, new CityLeague.Fixture(f.id(), f.home(), f.away(), f.day(),
                        1, 0, 3000, "played", Map.of(), f.day() + 1));
            }
        }
        h.assertTrue(campaign.matches().size() == 21 && campaign.matches().stream().noneMatch(m -> m.winner().isEmpty()),
                "Finalized results produce three complete brackets");
        var champion = campaign.matches().stream().filter(m -> m.cup() == 0 && m.round() == 2).findFirst().orElseThrow();
        var loser = campaign.matches().getFirst().fixture().away();
        h.assertTrue(ContinentalFootball.boosts(campaign).get(champion.winner()) == 5
                && !ContinentalFootball.boosts(campaign).containsKey(loser),
                "Road bonuses use actual bracket advancement instead of scheduled outcomes");
        var window = new UltimateSpecials.Window(UltimateSpecials.Kind.ROAD, -4, 20000, 20014);
        var card = UltimatePromotions.squad(champion.winner()).getFirst();
        var drop = new UltimateSpecials.Drop(window, List.of(card), ContinentalFootball.boosts(campaign), List.of());
        h.assertTrue(drop.live(card, 20001).card().overall() == Math.min(99, card.card().overall() + 5),
                "Live Road cards read the persisted bracket boost");
        var codec = ContinentalFootball.Campaign.CODEC;
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        h.assertTrue(codec.parse(ops, codec.encodeStart(ops, campaign).getOrThrow()).getOrThrow().equals(campaign),
                "The full campaign and historical results survive serialization");
        h.succeed();
    }

    @GameTest public void footballUltimatePromotionsRotateAndGrow(GameTestHelper h) {
        var first = UltimatePromotions.release(0);
        var second = UltimatePromotions.release(7);
        h.assertTrue(first.equals(UltimatePromotions.release(6)) && second.equals(UltimatePromotions.release(13)),
                "Each of the paired squads is available for seven days");
        h.assertTrue(first.cards().stream().noneMatch(a -> second.cards().stream().anyMatch(b -> b.player().equals(a.player()))),
                "Team 1 and Team 2 feature different players");
        int ceiling = first.ceiling();
        for (long day = 0; day < 560; ) {
            var release = UltimatePromotions.release(day);
            h.assertTrue(release.firstDay() == day && (release.nextDay() - day == 7 || release.nextDay() - day == 14),
                    "Every promo window is contiguous and lasts one or two weeks");
            h.assertTrue(release.cards().stream().map(UltimatePromotions.Edition::player).distinct().count() == 20,
                    "Every release has exactly twenty distinct players");
            h.assertTrue(release.ceiling() >= ceiling && release.ceiling() <= 96
                            && release.cards().stream().allMatch(c -> c.card().overall() <= release.ceiling()
                                && c.card().overall() > c.card().baseOverall()),
                    "The promo power curve increases gradually and always respects its cap");
            ceiling = release.ceiling();
            day = release.nextDay();
        }
        h.succeed();
    }

    @GameTest public void footballUltimateClubPersistsPackAccountingAndMatchStrength(GameTestHelper h) {
        var club = UltimateTeam.Club.starter();
        var legacyLineup = club.lineup().subList(0, 5);
        var legacy = new UltimateTeam.Club(73, club.collection(), legacyLineup, 3, 2, 1, 900, 4);
        var migrated = legacy.expanded();
        h.assertTrue(migrated.lineup().subList(0, 5).equals(legacyLineup)
                        && migrated.squad().size() == FootballLineup.SIZE && migrated.credits() == 73 && migrated.wins() == 3
                        && migrated.rewardsUsed(900) == 4,
                "A saved five-player team retains its starters, credits and record as it expands");
        var oldOpponent = new UltimateTeam.Published("Old rival", club.squad().subList(0, 5));
        h.assertTrue(oldOpponent.eleven().size() == FootballLineup.SIZE
                        && oldOpponent.eleven().subList(0, 5).equals(oldOpponent.squad()),
                "Previously published teams remain playable offline");
        var pack = UltimateTeam.Pack.PROMO;
        var promo = UltimatePromotions.release(0);
        var contents = pack.draw(promo.cards(), new Random(23));
        var upgraded = club.buy(pack.price, contents);
        h.assertTrue(upgraded.credits() == 5 && contents.size() == 4
                        && contents.stream().filter(e -> e.style().equals("tuono")).count() == 1
                        && contents.stream().allMatch(e -> upgraded.collection().containsKey(e.id())),
                "A purchase debits exactly once and grants a guaranteed promo card");
        h.assertTrue(upgraded.buy(pack.price, contents) == upgraded, "An unaffordable purchase cannot change the club");
        var firstMid = club.squad().get(2);
        var midPromo = new UltimatePromotions.Edition("test-mid", firstMid.player(), promo.label(), "tuono",
                firstMid.card().withOverall(84));
        var options = upgraded.buy(0, List.of(midPromo, midPromo));
        h.assertTrue(options.collection().get(midPromo.id()).copies() == 2 && options.place(3, midPromo.id()) == options
                        && options.place(4, midPromo.id()) == options,
                "Duplicates stack and the same player or the wrong position cannot be selected");
        var selected = options.place(2, midPromo.id()).finish(1, 40, 900);
        h.assertTrue(selected.squad().get(2).card().overall() == 84 && selected.rewardsUsed(900) == 1
                        && selected.rewardsUsed(901) == 0, "An upgraded edition can start and match credits reset daily");
        var json = com.mojang.serialization.JsonOps.INSTANCE;
        var saved = UltimateTeam.Club.CODEC.encodeStart(json, selected).getOrThrow();
        h.assertTrue(UltimateTeam.Club.CODEC.parse(json, saved).getOrThrow().equals(selected),
                "Credit balances, lineups, promo attributes and copies survive reloading");
        var snapshot = new UltimateTeam.Published("Rival", selected.squad());
        var encoded = UltimateTeam.Published.CODEC.encodeStart(json, snapshot).getOrThrow();
        h.assertTrue(UltimateTeam.Published.CODEC.parse(json, encoded).getOrThrow().equals(snapshot),
                "An offline rival keeps the lineup and editions that were published");
        int starterGoals = 0, strongerGoals = 0;
        var random = new Random(42);
        for (int i = 0; i < 250; i++) {
            var match = UltimateMatch.simulate(club.squad(), UltimatePromotions.squad("napoli"), random);
            h.assertTrue(match.home() + match.away() == match.goals().size()
                            && match.home() <= match.homeShots() && match.away() <= match.awayShots(),
                    "Goals reconcile with the result and the number of shots");
            starterGoals += match.home();
            strongerGoals += match.away();
        }
        h.assertTrue(strongerGoals > starterGoals * 2, "Stronger cards make a measurable difference in simulations");
        h.succeed();
    }

    @GameTest public void footballCardsFollowWeeklyResultsAndDivisionQuotas(GameTestHelper h) {
        var fixtures = new ArrayList<CityLeague.Fixture>();
        var sampled = new HashSet<FootballDivisions.Division>();
        for (var match : CityLeague.schedule(1, 0).fixtures()) {
            if (!sampled.add(FootballDivisions.division(match.home()))) continue;
            long seed = match.id().hashCode();
            var participants = FootballCardBook.simulate(match, 2, 1, new Random(seed));
            for (int side : new int[]{0, 5}) {
                var rows = participants.values().stream().filter(row -> row.side() == side).toList();
                int goals = side == 0 ? 2 : 1;
                h.assertTrue(rows.size() == FootballLineup.SIZE && rows.stream().mapToInt(CityLeague.Participant::goals).sum() == goals,
                        "Each simulated match scores exactly the goals on its scoreboard");
                h.assertTrue(rows.stream().mapToInt(row -> row.profile().assists()).sum() <= goals,
                        "Each simulated goal has at most one assist");
            }
            h.assertTrue(participants.equals(FootballCardBook.simulate(match, 2, 1, new Random(seed))),
                    "Identical simulated results produce identical player records");
            fixtures.add(new CityLeague.Fixture(match.id(), match.home(), match.away(), match.day(),
                    2, 1, 3000, "played", participants, 6));
        }

        var standout = new FootballCards.Profile("Test Star", "napuli.football.role.attack", 61, 3);
        var player = new CityLeague.Participant(0, 3000, 5, 20, 8, standout);
        var actual = new CityLeague.Fixture("played-by-human", "partenope", "fuorigrotta", 0,
                8, 0, 3000, "played", Map.of("human", player), 6);
        fixtures.add(actual);
        var quietMatch = new CityLeague.Participant(0, 1800, 0, 2, 0,
                new FootballCards.Profile(standout.name(), standout.role(), standout.overall(), 0));
        fixtures.add(new CityLeague.Fixture("draw-by-human", "partenope", "mergellina", 0,
                0, 0, 3000, "played", Map.of("human", quietMatch), 6));
        fixtures.add(new CityLeague.Fixture("next-week", "partenope", "fuorigrotta", 0,
                8, 0, 3000, "played", Map.of("human", player), 7));
        fixtures.add(new CityLeague.Fixture("in-progress", "partenope", "fuorigrotta", 0,
                8, 0, 2999, "playing", Map.of("human", player), 6));

        var cards = FootballCardBook.teamOfWeek(fixtures, 0);
        var quotas = Map.of("A", 10L, "B", 4L, "C", 4L, "D", 2L);
        h.assertTrue(cards.size() == 20, "A full selection contains twenty cards");
        quotas.forEach((division, count) -> h.assertTrue(cards.stream().filter(card -> card.division().equals(division))
                .count() == count, "Division quota is respected for " + division));
        var top = cards.get(18);
        h.assertTrue(top.name().equals("Test Star") && top.games() == 2 && top.goals() == 5 && top.assists() == 3
                && top.average() == 81 && top.baseOverall() == 61 && top.overall() == 80,
                "A human player earns a boosted card based on the live result");
        h.assertTrue(cards.stream().allMatch(card -> card.overall() >= 80 && card.overall() <= 99),
                "The weekly selection respects the edition's rating range");
        h.assertTrue(FootballCardBook.teamOfWeek(fixtures, 1).size() == 1,
                "Completion day places a result in one week and incomplete divisions leave open spots");

        var wire = io.netty.buffer.Unpooled.buffer();
        try {
            var packet = new FootballCards(0, 1, true, cards);
            FootballCards.CODEC.encode(wire, packet);
            h.assertTrue(FootballCards.CODEC.decode(wire).equals(packet), "All twenty cards reach the client with their stats");
        } finally { wire.release(); }
        h.assertTrue(FootballCards.Rarity.of(64) == FootballCards.Rarity.BRONZE
                        && FootballCards.Rarity.of(65) == FootballCards.Rarity.SILVER
                        && FootballCards.Rarity.of(74) == FootballCards.Rarity.SILVER
                        && FootballCards.Rarity.of(75) == FootballCards.Rarity.GOLD,
                "Card tiers follow the established overall cutoffs");
        var old = com.mojang.serialization.JsonOps.INSTANCE;
        var stored = CityLeague.Fixture.CODEC.encodeStart(old, new CityLeague.Fixture("legacy", "partenope", "fuorigrotta",
                0, 0, 0, 3000, "played", Map.of("legacy-player", new CityLeague.Participant(0, 3000, 0)))).getOrThrow();
        var legacy = CityLeague.Fixture.CODEC.parse(old, stored).getOrThrow();
        h.assertTrue(legacy.completedDay() == -1 && !legacy.players().get("legacy-player").profile().known(),
                "Saves created before cards load with optional fields missing");
        h.succeed();
    }

    @GameTest public void footballCalendarGroupsLeagueFixturesByDayAndShowsLiveStatus(GameTestHelper h) {
        var schedule = CityLeague.schedule(3, 10);
        for (var division : FootballDivisions.Division.values()) {
            for (String group : FootballDivisions.groups(division)) {
                var fixtures = schedule.fixtures().stream().filter(f -> FootballDivisions.club(f.home()).group().equals(group)).toList();
                var calendar = CityLeague.calendar(3, 10, "", division, fixtures, false);
                int clubs = FootballDivisions.group(group).size();
                h.assertTrue(calendar.rounds().stream().filter(r -> r.day() < 17).mapToInt(r -> r.matches().size()).sum() == clubs / 2
                                && calendar.rounds().stream().anyMatch(r -> r.day() == 17),
                        "Each group has its own chronological rounds");
                h.assertTrue(calendar.rounds().getFirst().matches().stream().allMatch(m -> m.status() == FootballBoards.Status.TODAY
                                && !m.playable()), "Today's fixtures are visible but spectators cannot start someone else's match");
            }
        }
        var live = new CityLeague.Fixture("3/a", "napoli", "inter", 10, 2, 1, 200, "playing", Map.of());
        var completed = new CityLeague.Fixture("3/b", "napoli", "milan", 9, 1, 0, 3000, "played", Map.of());
        var later = new CityLeague.Fixture("3/c", "lazio", "napoli", 12, 0, 0, 0, "scheduled", Map.of());
        var calendar = CityLeague.calendar(3, 11, "napoli", FootballDivisions.Division.A, List.of(later, completed, live), false);
        var playing = calendar.rounds().get(calendar.preferredRound()).matches().getFirst();
        h.assertTrue(calendar.preferredRound() == 1 && playing.playable() && playing.homeGoals() == 2
                        && playing.status() == FootballBoards.Status.PLAYING,
                "The calendar opens on a resumable personal match with its live score");
        h.assertTrue(!calendar.rounds().getFirst().matches().getFirst().playable()
                        && !calendar.rounds().getLast().matches().getFirst().playable(),
                "Final and future matches cannot be started");
        h.succeed();
    }

    @GameTest public void footballRostersUseUniqueLooksAndKeeperRatings(GameTestHelper h) {
        var portraits = new HashSet<String>();
        for (var division : FootballDivisions.Division.values()) {
            for (var club : division.clubs) {
                for (int slot = 0; slot < FootballLineup.ROSTER_SIZE; slot++) {
                    var profile = FootballCardBook.npc(club.id(), slot, 0);
                    var card = new FootballCards.Card(profile.name(), profile.role(), club.name(), division.name(),
                            profile.overall(), 0, 0, 0, 0, club.id(), profile.identity());
                    h.assertTrue(portraits.add(profile.identity().portrait()), "Each formula yields a unique roster portrait");
                    h.assertTrue(profile.identity().portrait().split("/")[1].equals(Integer.toString(FootballCardBook.variant(club.id(), slot))),
                            "The card uses the same look as the match");
                    var keeper = card.keeperRatings();
                    h.assertTrue((keeper != null) == (FootballLineup.rosterPosition(slot).line() == FootballLineup.Line.KEEPER), "Only keepers get specialized attributes");
                    if (keeper == null) continue;
                    h.assertTrue(keeper.overall() == card.baseOverall() && keeper.speed() < keeper.reflexes(),
                            "Keeper overall weighs goalkeeping rather than running speed");
                    var promo = card.weeklyVersion();
                    h.assertTrue(promo.keeperRatings().equals(keeper.withBoost(promo.overallBoost()))
                                    && promo.keeperBase().equals(keeper),
                            "The weekly upgrade applies to keeper attributes alone");
                }
            }
        }
        h.assertTrue(portraits.size() == 266 * FootballLineup.ROSTER_SIZE, "Every roster player has a distinct identity");
        h.succeed();
    }

    @GameTest public void footballWeeklyBoostPreservesBaseStatsAndCapsUpgrades(GameTestHelper h) {
        var baseRatings = new FootballStats.Ratings(69, 41, 97, 98, 72, 54, -1);
        var identity = new FootballCards.Identity("IT", "npc/2", baseRatings.snapshot());
        var base = new FootballCards.Card("Test Player", "napuli.football.role.defense", "Napoli", "A",
                76, 1, 0, 0, 81, "napoli", identity);
        var weekly = base.weeklyVersion();
        h.assertTrue(base.overall() == 76 && base.ratings().equals(baseRatings) && weekly.overall() == 80
                        && weekly.overallBoost() == 4 && weekly.baseRatings().equals(baseRatings),
                "A 76 base card reaches 80 with an independent four-point upgrade");
        var boosted = weekly.ratings();
        h.assertTrue(boosted.pace() == 73 && boosted.passing() == 58 && boosted.defense() == 99
                        && boosted.strength() == 99 && boosted.stamina() == 76 && boosted.dribbling() == -1,
                "Known values improve up to 99 and unknown legacy ratings stay unrated");
        h.assertTrue(boosted.physical() == 88 && weekly.baseRatings().physical() == 85,
                "Physical uses the two boosted sub-attributes, including individual caps");
        for (int[] example : new int[][]{{55, 80}, {77, 80}, {79, 81}, {82, 84}, {85, 86}, {98, 99}, {99, 99}}) {
            var row = new FootballCards.Card(base.name(), base.role(), base.club(), base.division(),
                    example[0], 1, 0, 0, 81, base.clubId(), identity);
            h.assertTrue(row.weeklyVersion().overall() == example[1], "Weekly OVR upgrade for " + example[0]);
            h.assertTrue(row.weeklyVersion().weeklyVersion().equals(row.weeklyVersion()),
                    "Reopening the weekly edition never stacks the boost");
        }
        var buffer = io.netty.buffer.Unpooled.buffer();
        try {
            var packet = new FootballCards(0, 0, false, List.of(base));
            FootballCards.CODEC.encode(buffer, packet);
            var decoded = FootballCards.CODEC.decode(buffer).cards().getFirst();
            h.assertTrue(decoded.overallBoost() == 0 && decoded.ratings().equals(baseRatings),
                    "A catalog packet still displays the original ratings");
        } finally { buffer.release(); }
        h.succeed();
    }

    @GameTest public void footballContractSetsTheMainJobAndRates(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,1,players->{
            var p=players.getFirst();
            var previous=new NapoliEmployment.Work(NapoliEmployment.Contract.CLEANER.id(),1,2,Long.MIN_VALUE);
            p.setAttached(NapoliEmployment.WORK,previous);
            h.assertTrue(WorkCareer.selected(p)==NapoliEmployment.Contract.CLEANER,"The old job starts out active");
            p.setAttached(CityLeague.MEMBER,new CityLeague.Member("partenope",1));
            h.assertTrue(FootballEmployment.hasContract(p)&&WorkCareer.selected(p)==null,"Existing club members already have the football job");
            h.assertTrue(previous.equals(p.getAttached(NapoliEmployment.WORK)),"Previous work remains available for settlement");
            h.assertTrue(FootballEmployment.terms("napoli").appearancePay>FootballEmployment.terms("partenope").appearancePay,
                    "Contract levels pay different rates");
        });
        h.succeed();
    }

    @GameTest public void pedestriansCanPlanARouteAcrossTramRails(GameTestHelper h){
        var city=h.getLevel();var start=h.absolutePos(new BlockPos(1,2,1));var end=start.east(5);
        for(var p:BlockPos.betweenClosed(start.offset(-1,-1,-1),end.offset(1,-1,1)))city.setBlock(p,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(start.offset(-1,0,-1),end.offset(1,2,1)))city.setBlock(p,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),2);
        for(int x=-1;x<=6;x++)for(int y=0;y<2;y++)for(int z:new int[]{-1,1})city.setBlock(start.offset(x,y,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),2);
        city.setBlock(start.east(2),net.minecraft.world.level.block.Blocks.RAIL.defaultBlockState(),2);
        var npc=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_MAN,start,0);
        h.runAfterDelay(3,()->{try{var path=npc.getNavigation().createPath(end,0);h.assertTrue(path!=null&&path.canReach(),"Rails can be crossed on foot instead of permanently blocking commuters");}finally{npc.discard();}h.succeed();});
    }
    @GameTest public void historicalBakeryMigratesOnceAndSharesFiniteStock(GameTestHelper h){
        var city=h.getLevel();var old=city.removeAttached(BakeryStock.STOCK);var stocks=city.removeAttached(CityEconomy.STOCKS);
        try{
            CityEconomy.put(city,"forno",new CityEconomy.Stock(0,0,0,0,0));city.setAttached(BakeryStock.STOCK,new BakeryStock.Stock(2,3));
            var migrated=CityEconomy.stock(city,"forno");
            h.assertTrue(migrated.flour()==4&&migrated.bread()==3,"Legacy flour preserves its two-loaf yield");
            h.assertTrue(CityEconomy.stock(city,"forno").equals(migrated)&&city.getAttached(BakeryStock.STOCK)==null,"Importing legacy inventory is idempotent");
            h.assertTrue(BakeryStock.reserveBread(city,2)&&CityEconomy.buyMeals(city,"forno",2,100)==1,"Old and new customers draw from the same shelf");
            h.assertTrue(!BakeryStock.reserveBread(city,1)&&CityEconomy.stock(city,"forno").bread()==0,"Neither interface can oversell the last loaf");
            BakeryStock.deliver(city);h.assertTrue(CityEconomy.stock(city,"forno").flour()==8,"An old delivery job replenishes the unified supply chain");
        }finally{restore(city,BakeryStock.STOCK,old);restore(city,CityEconomy.STOCKS,stocks);}h.succeed();
    }
    @GameTest public void oldAndNewMemorySharePricesWithoutStackedDiscounts(GameTestHelper h){
        var city=h.getLevel();var before=city.removeAttached(CitySocial.BONDS);var npc=NapoliResident.spawn(city,NapoliResident.Role.MERCATANTE,h.absolutePos(new BlockPos(1,2,1)),0);
        try{
            HousingCapacityGameTest.withPlayers(h,1,players->{var p=players.getFirst();p.setAttached(NeighbourMemory.RELATIONS,Map.of(npc.getUUID().toString(),8));
                var bond=CitySocial.bond(city,npc.getUUID(),p.getUUID());h.assertTrue(bond.trust()==70&&bond.meetings()==3,"An established relationship survives the old memory format");
                h.assertTrue(p.getAttached(NeighbourMemory.RELATIONS).isEmpty(),"The imported relation cannot be applied a second time");
                int price=CityEconomy.price(p,npc.getUUID(),10);h.assertTrue(NeighbourMemory.price(p,npc,10)==price,"Every merchant uses one event and loyalty price calculation");
                int purchases=bond.purchases();NeighbourMemory.remember(p,npc,2);h.assertTrue(CitySocial.bond(city,npc.getUUID(),p.getUUID()).purchases()==purchases+1,"A legacy sale records one purchase");
            });
        }finally{npc.discard();restore(city,CitySocial.BONDS,before);}h.succeed();
    }
    @GameTest public void queuesRespectArrivalOrderAndReleaseDepartedActors(GameTestHelper h){
        var city=h.getLevel();var pos=h.absolutePos(new BlockPos(1,2,1));var actors=new ArrayList<NapoliResident>();
        try{
            for(int i=0;i<3;i++)actors.add(NapoliResident.spawn(city,NapoliResident.Role.CIVIC_MAN,pos.offset(i,0,0),0));
            var a=actors.get(0).getUUID();var b=actors.get(1).getUUID();var c=actors.get(2).getUUID();
            h.assertTrue(CityMovement.acquire(city,pos,a,100)&&!CityMovement.acquire(city,pos,b,100)&&!CityMovement.acquire(city,pos,c,100),"One person uses the counter and two people queue");
            CityMovement.release(city,a);h.assertTrue(!CityMovement.acquire(city,pos,c,100)&&CityMovement.acquire(city,pos,b,100),"The last arrival cannot jump the queue");
            actors.get(1).discard();h.assertTrue(CityMovement.acquire(city,pos,c,100),"A disconnected or removed actor does not block the line");
        }finally{for(var npc:actors){CityMovement.release(city,npc.getUUID());npc.discard();}}h.succeed();
    }
    @GameTest public void seatsHaveOneOccupantAndAreRemovedWhenTheyStand(GameTestHelper h){
        var city=h.getLevel();var pos=h.absolutePos(new BlockPos(2,2,2));var a=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_MAN,pos,0);var b=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_WOMAN,pos.east(),0);
        try{
            h.assertTrue(CityMovement.sit(a,pos)&&CityMovement.isSeat(a.getVehicle()),"Sitting attaches the resident to a real invisible seat");
            h.assertTrue(!CityMovement.sit(b,pos),"Two residents cannot occupy the same chair");
            var marker=a.getVehicle();CityMovement.stand(a);h.assertTrue(marker.isRemoved()&&!a.isPassenger()&&CityMovement.sit(b,pos),"Standing removes the marker and frees the chair");
        }finally{CityMovement.stand(a);CityMovement.stand(b);a.discard();b.discard();}h.succeed();
    }
    @GameTest public void personalRepairsChangeProductionAndChargeOnlyOnce(GameTestHelper h){
        var city=h.getLevel();var goals=city.removeAttached(CityPersonalGoals.GOALS);var census=city.removeAttached(NapoliCivicLife.CENSUS);var lives=city.removeAttached(CitySimulation.LIFE);
        try{
            long day=NapoliBroadcast.day(city);var c=new NapoliCivicLife.Citizen(UUID.randomUUID(),"Assunta",true,day-30L*CityLifeConfig.settings.daysPerYear,100,NapoliCivicLife.Job.BAKER.ordinal(),"","public_0","",false);
            city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(day,List.of(c)));
            CityPersonalGoals.put(city,c.id(),new CityPersonalGoals.Goal("oven",c.property(),day-3,"",false,0));
            h.assertTrue(CityPersonalGoals.ovenBroken(city),"An unresolved repair request blocks the production oven");
            CityPersonalGoals.tick(city);h.assertTrue(!CityPersonalGoals.ovenBroken(city)&&NapoliCivicLife.profile(city,c.id()).balance()==76,"The resident can pay a repairer after three days and production can resume");
            CityPersonalGoals.tick(city);h.assertTrue(NapoliCivicLife.profile(city,c.id()).balance()==76,"A completed objective cannot charge the resident twice");
            var g=CityPersonalGoals.goal(city,c.id());var json=CityPersonalGoals.Goal.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,g).getOrThrow();h.assertTrue(CityPersonalGoals.Goal.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow().equals(g),"The objective outcome survives reloads");
        }finally{restore(city,CityPersonalGoals.GOALS,goals);restore(city,NapoliCivicLife.CENSUS,census);restore(city,CitySimulation.LIFE,lives);}h.succeed();
    }
    @GameTest public void dinnerPortionsAndTemporaryInvitationsSurviveReloadAndEndOnce(GameTestHelper h){
        var city=h.getLevel();var parties=city.removeAttached(CityGatherings.PARTIES);var owners=city.removeAttached(NapoliProperties.OWNERS);var invitations=city.removeAttached(HouseGuests.INVITATIONS);
        try{
            HousingCapacityGameTest.withPlayers(h,4,players->{var host=players.get(0);var temporary=players.get(1);var permanent=players.get(2);var upgraded=players.get(3);var home=NapoliMergellina.PROPERTIES.get(15);long now=city.getGameTime();
                city.setAttached(NapoliProperties.OWNERS,Map.of(home.id(),host.getUUID()));HouseGuests.grant(city,home.id(),host.getUUID(),permanent);
                var guests=new HashMap<String,CityGatherings.Guest>();for(var p:players)guests.put(p.getUUID().toString(),new CityGatherings.Guest(p.getName().getString(),"accepted",false,false));
                var party=new CityGatherings.Party(home.id(),host.getUUID(),now,now+2400,4,false,Map.copyOf(guests));CityGatherings.put(city,party);CityGatherings.tick(city);
                h.assertTrue(HouseGuests.invited(city,home.id(),temporary.getUUID()),"A confirmed guest receives access during the event");
                h.assertTrue(CityGatherings.eat(city,temporary.getUUID())&&!CityGatherings.eat(city,temporary.getUUID()),"One guest consumes exactly one shared portion");
                var saved=CityGatherings.party(city,home.id());var json=CityGatherings.Party.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,saved).getOrThrow();CityGatherings.put(city,CityGatherings.Party.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow());
                h.assertTrue(!CityGatherings.eat(city,temporary.getUUID())&&CityGatherings.party(city,home.id()).portions()==3,"Reloading cannot reset consumed servings");
                HouseGuests.grant(city,home.id(),host.getUUID(),upgraded);CityGatherings.close(city,CityGatherings.party(city,home.id()));
                h.assertTrue(!HouseGuests.invited(city,home.id(),temporary.getUUID())&&HouseGuests.invited(city,home.id(),permanent.getUUID())&&HouseGuests.invited(city,home.id(),upgraded.getUUID()),"Ending a dinner revokes only its own permissions, including after a manual invitation upgrade");
                var ended=CityGatherings.party(city,home.id());CityGatherings.close(city,ended);h.assertTrue(CityGatherings.party(city,home.id()).equals(ended),"Closing the event twice cannot repeat settlement");
            });
        }finally{restore(city,CityGatherings.PARTIES,parties);restore(city,NapoliProperties.OWNERS,owners);restore(city,HouseGuests.INVITATIONS,invitations);}h.succeed();
    }
    @GameTest public void reputationSpreadsThroughNamedTellersInsteadOfTheWholeCity(GameTestHelper h){
        var city=h.getLevel();var stories=city.removeAttached(CityReputation.STORIES);var census=city.removeAttached(NapoliCivicLife.CENSUS);var bonds=city.removeAttached(CitySocial.BONDS);
        var pos=h.absolutePos(new BlockPos(1,2,1));var a=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_MAN,pos,0);var b=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_WOMAN,pos.east(2),0);var stranger=UUID.randomUUID();var subject=UUID.randomUUID();
        try{
            long day=NapoliBroadcast.day(city);var people=new ArrayList<NapoliCivicLife.Citizen>();for(var id:List.of(a.getUUID(),b.getUUID(),stranger))people.add(new NapoliCivicLife.Citizen(id,"Vicino",false,day-30L*CityLifeConfig.settings.daysPerYear,8,-1,"","public_0","",true));city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(day,people));
            a.setActivity(NapoliHouseholds.Activity.SOCIAL);b.setActivity(NapoliHouseholds.Activity.SOCIAL);
            String id=CityReputation.record(city,subject,a.getUUID(),"harm","qualcuno ha aggredito un vicino.",-15);
            h.assertTrue(CityReputation.influence(city,b.getUUID(),subject)==0,"A distant or uninformed neighbor starts without knowledge of the incident");
            CityReputation.spread(city,city.getGameTime()+1200);var story=city.getAttached(CityReputation.STORIES).get(id);var heard=story.knowers().get(b.getUUID().toString());
            h.assertTrue(heard!=null&&heard.confidence()==75&&heard.via().equals(a.getUUID().toString()),"A nearby conversation records its immediate teller and weaker confidence");
            h.assertTrue(!story.knowers().containsKey(stranger.toString())&&CityReputation.influence(city,stranger,subject)==0,"Census membership alone cannot reveal private events");
            h.assertTrue(CitySocial.price(city,b.getUUID(),subject,10)==11,"A credible negative report has a bounded price consequence");
            var json=CityReputation.Story.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,story).getOrThrow();h.assertTrue(CityReputation.Story.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow().equals(story),"Source, intermediaries and confidence survive reloads");
        }finally{a.discard();b.discard();restore(city,CityReputation.STORIES,stories);restore(city,NapoliCivicLife.CENSUS,census);restore(city,CitySocial.BONDS,bonds);}h.succeed();
    }
    @GameTest public void footballLeagueCalendarStandingsAndSuspendedParticipationArePersistent(GameTestHelper h){
        var city=h.getLevel();var old=city.removeAttached(CityLeague.SEASON);
        try{
            var s=CityLeague.schedule(3,20);city.setAttached(CityLeague.SEASON,s);
            h.assertTrue(s.fixtures().size()==4660 && s.fixtures().stream().map(f->List.of(f.home(),f.away())).distinct().count()==4660,
                    "Every group plays home and away with no duplicate fixture");
            h.assertTrue(s.fixtures().stream().allMatch(f->FootballDivisions.club(f.home()).group().equals(FootballDivisions.club(f.away()).group()))
                    && FootballDivisions.division("napoli")==FootballDivisions.Division.A,"Divisions are isolated and Napoli plays in Serie A");
            var serieC=FootballDivisions.Division.C;
            h.assertTrue(!serieC.qualifies(FootballPractice.Position.ATTACCANTE,58,4,2,16,6)
                    && !serieC.qualifies(FootballPractice.Position.ATTACCANTE,59,3,2,16,6)
                    && !serieC.qualifies(FootballPractice.Position.ATTACCANTE,59,4,0,16,6)
                    && serieC.qualifies(FootballPractice.Position.ATTACCANTE,59,4,2,0,0),
                    "Attackers need overall, appearances and goals");
            h.assertTrue(serieC.qualifies(FootballPractice.Position.CENTROCAMPISTA,59,4,0,16,0)
                    && !serieC.qualifies(FootballPractice.Position.CENTROCAMPISTA,59,4,9,15,6)
                    && serieC.qualifies(FootballPractice.Position.DIFENSORE,59,4,0,0,6)
                    && !serieC.qualifies(FootballPractice.Position.DIFENSORE,59,4,9,16,5),
                    "Midfielders and defenders qualify on their own match contributions");
            var f=CityLeague.begin(city,s.fixtures().getFirst());String player=UUID.randomUUID().toString();
            CityLeague.progress(city,f.id(),2,1,1200,Map.of(player,new CityLeague.Participant(0,800,1,4,3)));
            CityLeague.progress(city,f.id(),2,1,1000,Map.of(player,new CityLeague.Participant(0,600,0)));
            var resumed=CityLeague.fixture(city,f.id());h.assertTrue(resumed.elapsed()==1200&&resumed.players().get(player).ticks()==800&&resumed.players().get(player).goals()==1&&resumed.players().get(player).passes()==4&&resumed.players().get(player).recoveries()==3,"An older checkpoint cannot erase earned participation, passes or recoveries");
            CityLeague.complete(city,f.id());h.assertTrue(CityLeague.standings(CityLeague.season(city).fixtures()).stream().allMatch(r->r.played()==0),"A suspended match does not enter the standings");
            CityLeague.progress(city,f.id(),2,1,3000,Map.of());CityLeague.complete(city,f.id());CityLeague.complete(city,f.id());
            var row=CityLeague.standings(CityLeague.season(city).fixtures()).stream().filter(r->r.team().equals(f.home())).findFirst().orElseThrow();h.assertTrue(row.points()==3&&row.played()==1&&row.goals()==2,"One win counts once");
            var saved=CityLeague.season(city);var json=CityLeague.Season.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,saved).getOrThrow();h.assertTrue(CityLeague.Season.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow().equals(saved),"Calendar, standings and participant progress survive serialization");
        }finally{restore(city,CityLeague.SEASON,old);}h.succeed();
    }
    private static <T> void restore(net.minecraft.server.level.ServerLevel city,net.fabricmc.fabric.api.attachment.v1.AttachmentType<T> type,T value){if(value==null)city.removeAttached(type);else city.setAttached(type,value);}
}
