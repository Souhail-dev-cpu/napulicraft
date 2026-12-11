package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/** League appearances for a single award period. */
record UltimateForm(FootballCards.Card card, int games, int goals, int assists, int ratings) {
    static final Codec<UltimateForm> CODEC = RecordCodecBuilder.create(i -> i.group(
            FootballCards.Card.STORAGE.fieldOf("card").forGetter(UltimateForm::card),
            Codec.INT.fieldOf("games").forGetter(UltimateForm::games),
            Codec.INT.fieldOf("goals").forGetter(UltimateForm::goals),
            Codec.INT.fieldOf("assists").forGetter(UltimateForm::assists),
            Codec.INT.fieldOf("ratings").forGetter(UltimateForm::ratings)).apply(i, UltimateForm::new));

    static final Comparator<Map.Entry<String, UltimateForm>> RANKING =
            Comparator.<Map.Entry<String, UltimateForm>>comparingDouble(e -> e.getValue().score()).reversed()
                    .thenComparing(Map.Entry::getKey);

    private double score() {
        return average() + Math.min(18, (goals * 9.0 + assists * 6.0) / Math.max(1, games))
                + Math.min(16, Math.log1p(games) * 4);
    }

    int average() { return Math.round(ratings / (float) games); }

    FootballCards.Card snapshot(int overall) {
        return new FootballCards.Card(card.name(), card.role(), card.club(), card.division(), card.baseOverall(),
                games, goals, assists, average(), card.clubId(), card.identity(), overall);
    }

    private UltimateForm add(UltimateForm row) {
        return new UltimateForm(row.card, games + row.games, goals + row.goals, assists + row.assists, ratings + row.ratings);
    }

    static Map<String, UltimateForm> collect(Collection<CityLeague.Fixture> fixtures) {
        var table = new HashMap<String, UltimateForm>();
        fixtures.stream().filter(f -> f.state().equals("played"))
                .sorted(Comparator.comparingLong(CityLeague.Fixture::completedDay).thenComparing(CityLeague.Fixture::id))
                .forEach(fixture -> addTo(table, fixture));
        return table;
    }

    static void addTo(Map<String, UltimateForm> table, CityLeague.Fixture fixture) {
        forEach(fixture, (key, row) -> table.merge(key, row, UltimateForm::add));
    }

    static void forEach(CityLeague.Fixture fixture, BiConsumer<String, UltimateForm> output) {
        FootballCardBook.participants(fixture).forEach((id, player) -> {
            var profile = player.profile();
            if (!profile.known() || player.ticks() < 600 || profile.overall() < 1) return;
            String club = player.side() == 0 ? fixture.home() : fixture.away();
            var division = FootballDivisions.division(club);
            if (division == null) return;
            var identity = profile.identity();
            if (identity.portrait().isBlank()) {
                if (id.startsWith("npc/")) {
                    int slot = Integer.parseInt(id.substring(id.lastIndexOf('/') + 1));
                    identity = FootballCardBook.npc(club, slot, 0).identity();
                } else {
                    identity = new FootballCards.Identity("", "player/" + id, identity.ratings());
                }
            }
            var card = new FootballCards.Card(profile.name(), profile.role(), CityLeague.name(club), division.name(),
                    profile.overall(), 0, 0, 0, 0, club, identity);
            output.accept(FootballCardBook.personKey(card),
                    new UltimateForm(card, 1, player.goals(), profile.assists(), FootballCardBook.matchRating(fixture, player)));
        });
    }
}
