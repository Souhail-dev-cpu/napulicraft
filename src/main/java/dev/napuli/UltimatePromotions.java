package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

final class UltimatePromotions {
    private static final int CARDS_PER_RELEASE = 20;
    private static final int[] ROLE_QUOTAS = {3, 4, 0, 8, 5};
    private static final List<Window> CALENDAR = List.of(
            new Window("Tuono sul Golfo · Squadra 1", "tuono", 7, 0),
            new Window("Tuono sul Golfo · Squadra 2", "tuono", 7, 1),
            new Window("Marea Alta", "marea", 14, 0),
            new Window("Notte dei Vicoli · Squadra 1", "vicoli", 7, 0),
            new Window("Notte dei Vicoli · Squadra 2", "vicoli", 7, 1),
            new Window("Fuoco del Vesuvio", "vesuvio", 14, 0));
    private static final int CYCLE_DAYS = CALENDAR.stream().mapToInt(Window::days).sum();
    private static final List<Edition> BASE = buildBase();
    private static final java.util.Map<String, List<Edition>> FOREIGN = java.util.Arrays.stream(WorldLeagues.League.values())
            .flatMap(l -> l.clubs.stream()).collect(java.util.stream.Collectors.toUnmodifiableMap(WorldLeagues.Club::id,
                    club -> buildRoster(club.id(), club.name(), WorldLeagues.League.valueOf(club.league()).label)));

    record Edition(String id, String player, String label, String style, FootballCards.Card card) {
        static final Codec<Edition> CODEC =
                RecordCodecBuilder.create(i -> i.group(
                        Codec.STRING.fieldOf("id").forGetter(Edition::id),
                        Codec.STRING.fieldOf("player").forGetter(Edition::player),
                        Codec.STRING.fieldOf("label").forGetter(Edition::label),
                        Codec.STRING.fieldOf("style").forGetter(Edition::style),
                        FootballCards.Card.STORAGE.fieldOf("card").forGetter(Edition::card)).apply(i, Edition::new));
    }

    private record Window(String label, String style, int days, int rosterGroup) {}
    record Release(long id, String label, long firstDay, long nextDay, int ceiling, List<Edition> cards) {}

    static List<Edition> base() { return BASE; }

    private static final java.util.Map<String, List<Edition>> TEAMS = BASE.stream().collect(
            java.util.stream.Collectors.groupingBy(e -> e.card.clubId(), java.util.stream.Collectors.toUnmodifiableList()));

    static List<Edition> squad(String club) {
        var roster = roster(club);
        return roster.subList(0, Math.min(FootballLineup.SIZE, roster.size()));
    }

    static List<Edition> roster(String club) {
        return TEAMS.getOrDefault(club, FOREIGN.getOrDefault(club, List.of()));
    }

    static Release release(long daysSinceLaunch) {
        long age = Math.max(0, daysSinceLaunch);
        long cycle = age / CYCLE_DAYS;
        long start = cycle * CYCLE_DAYS;
        for (int i = 0; i < CALENDAR.size(); i++) {
            var window = CALENDAR.get(i);
            long end = start + window.days;
            if (age < end) return create(cycle, i, window, start, end);
            start = end;
        }
        throw new IllegalStateException("Incomplete Ultimate Team calendar");
    }

    private static Release create(long cycle, int index, Window window, long start, long end) {
        long id = cycle * CALENDAR.size() + index;
        int ceiling = (int) Math.min(96, 85 + start / 14);
        long seed = cycle * 97139 + window.style.hashCode();
        var cards = new ArrayList<Edition>(CARDS_PER_RELEASE);
        String label = cycle == 0 ? window.label : window.label + " · Ed. " + (cycle + 1);
        // Each squad has three keepers, four defenders, eight midfielders and five forwards.
        for (int position : new int[]{0, 1, 3, 4}) {
            var pool = new ArrayList<>(BASE.stream().filter(e -> matches(position, e.card)).toList());
            var random = new Random(seed + position);
            Collections.shuffle(pool, random);
            int count = ROLE_QUOTAS[position];
            int offset = window.rosterGroup * count;
            for (int j = offset; j < offset + count; j++) {
                var base = pool.get(j);
                int target = Math.max(base.card.overall() + 1, ceiling - random.nextInt(5));
                var card = base.card.withOverall(Math.min(ceiling, target));
                cards.add(new Edition("promo/" + id + "/" + base.player, base.player, label, window.style, card));
            }
        }
        Collections.shuffle(cards, new Random(seed + id));
        return new Release(id, label, start, end, ceiling, List.copyOf(cards));
    }

    static boolean matches(int slot, FootballCards.Card card) {
        return FootballLineup.accepts(slot, card);
    }

    private static List<Edition> buildBase() {
        var cards = new ArrayList<Edition>();
        for (var division : FootballDivisions.Division.values()) {
            for (var club : division.clubs) {
                cards.addAll(buildRoster(club.id(), club.name(), division.name()));
            }
        }
        return List.copyOf(cards);
    }

    private static List<Edition> buildRoster(String id, String name, String division) {
        var cards = new ArrayList<Edition>(FootballLineup.ROSTER_SIZE);
        for (int slot = 0; slot < FootballLineup.ROSTER_SIZE; slot++) {
            var p = FootballCardBook.npc(id, slot, 0);
            var card = new FootballCards.Card(p.name(), p.role(), name, division, p.overall(), 0, 0, 0, 0, id, p.identity());
            String player = FootballCardBook.personKey(card);
            cards.add(new Edition("base/" + player, player, "Base", "", card));
        }
        return List.copyOf(cards);
    }

    private UltimatePromotions() {}
}
