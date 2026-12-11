package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.time.LocalDate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerLevel;

import static dev.napuli.UltimatePromotions.Edition;

final class UltimateSpecials {
    private static final AttachmentType<Long> CALENDAR_ORIGIN = AttachmentRegistry.<Long>builder()
            .persistent(Codec.LONG).buildAndRegister(Napuli.id("ultimate_calendar_origin"));
    private static final int LIVE_CYCLE = 56, YOUTH_TRACKING_DAYS = 28;
    private static final int AWARD_SIZE = 12, PROMO_SIZE = 20, MAX_LIVE_BOOST = 5;

    static long calendarOrigin(ServerLevel city) {
        return city.getAttachedOrCreate(CALENDAR_ORIGIN, () -> {
            // Recover the mapping between the two clocks from an existing campaign.
            var campaign = ContinentalFootball.latestCalendarCampaign(city);
            if (campaign != null) return campaign.published() - campaign.opened();
            return city.getAttachedOrElse(SPECIAL_LAUNCH, city.getAttachedOrElse(UltimateTeam.LAUNCH,
                    Hud.FIRST_DAY.toEpochDay()));
        });
    }

    static long today(ServerLevel city) { return calendarOrigin(city) + NapoliBroadcast.day(city); }

    enum Kind {
        FUTURE("Future Stars", "future", PROMO_SIZE), ROAD("Road to the Final", "road", PROMO_SIZE),
        CHRISTMAS("Natale sui Vicoli", "natale", PROMO_SIZE), NEW_YEAR("Capodanno sul Golfo", "capodanno", PROMO_SIZE),
        EASTER("Pasqua Partenopea", "pasqua", PROMO_SIZE), VALENTINE("San Valentino", "valentino", PROMO_SIZE),
        SEASON("Team of the Season", "tots", AWARD_SIZE), YEAR("Team of the Year", "toty", AWARD_SIZE);

        final String label, style;
        final int count;

        Kind(String label, String style, int count) {
            this.label = label;
            this.style = style;
            this.count = count;
        }
    }

    record Window(Kind kind, int edition, long start, long end) {
        String id() { return kind.style + "_" + edition; }
        boolean active(long today) { return today >= start && today < end; }

        static final Codec<Window> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.xmap(Kind::valueOf, Kind::name).fieldOf("kind").forGetter(Window::kind),
                Codec.INT.fieldOf("edition").forGetter(Window::edition),
                Codec.LONG.fieldOf("start").forGetter(Window::start),
                Codec.LONG.fieldOf("end").forGetter(Window::end)).apply(i, Window::new));
    }

    record Drop(Window window, List<Edition> cards, Map<String, Integer> form, List<UltimateEurope.Tie> ties) {
        static final Codec<Drop> CODEC = RecordCodecBuilder.create(i -> i.group(
                Window.CODEC.fieldOf("window").forGetter(Drop::window),
                Edition.CODEC.listOf(1, PROMO_SIZE).fieldOf("cards").forGetter(Drop::cards),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("form", Map.of()).forGetter(Drop::form),
                UltimateEurope.Tie.CODEC.listOf().optionalFieldOf("ties", List.of()).forGetter(Drop::ties)).apply(i, Drop::new));

        Drop {
            cards = List.copyOf(cards);
            form = Map.copyOf(form);
            ties = List.copyOf(ties);
        }

        Edition live(Edition edition, long day) {
            return live(edition, edition.card().overall(), day);
        }

        Edition live(Edition edition, int launchOverall, long day) {
            int boost = switch (window.kind) {
                case FUTURE -> Math.min(MAX_LIVE_BOOST, form.getOrDefault(edition.player(), 0) / 8);
                case ROAD -> window.edition() < 0 ? form.getOrDefault(edition.card().clubId(), 0)
                        : ties.stream().mapToInt(tie -> tie.bonus(edition.card().clubId(), day - window.start)).sum();
                default -> 0;
            };
            int target = Math.max(edition.card().overall(), Math.min(99, launchOverall + boost));
            return target == edition.card().overall() ? edition : new Edition(edition.id(), edition.player(), edition.label(),
                    edition.style(), edition.card().withOverall(target));
        }

        List<Edition> liveCards(long day) { return cards.stream().map(card -> live(card, day)).toList(); }
    }

    private static final AttachmentType<Map<String, Drop>> DROPS = AttachmentRegistry.<Map<String, Drop>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Drop.CODEC)).buildAndRegister(Napuli.id("ultimate_special_editions"));
    private static final Codec<Map<String, UltimateForm>> YEAR_TABLE = Codec.unboundedMap(Codec.STRING, UltimateForm.CODEC);
    private static final AttachmentType<Map<String, Map<String, UltimateForm>>> YEARS =
            AttachmentRegistry.<Map<String, Map<String, UltimateForm>>>builder()
                    .persistent(Codec.unboundedMap(Codec.STRING, YEAR_TABLE)).buildAndRegister(Napuli.id("ultimate_year_form"));

    private static final AttachmentType<Long> SPECIAL_LAUNCH = AttachmentRegistry.<Long>builder()
            .persistent(Codec.LONG).buildAndRegister(Napuli.id("ultimate_special_launch"));

    private static final AttachmentType<Map<String, Long>> CAREER_DEBUTS = AttachmentRegistry.<Map<String, Long>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Codec.LONG)).buildAndRegister(Napuli.id("ultimate_career_debuts"));

    static void recordDebut(ServerLevel level, String player) {
        var known = level.getAttachedOrElse(CAREER_DEBUTS, Map.of());
        if (known.containsKey(player)) return;
        var updated = new HashMap<>(known);
        updated.put(player, today(level));
        level.setAttached(CAREER_DEBUTS, Map.copyOf(updated));
    }

    static List<Window> windows(ServerLevel level, long day) {
        var list = schedule(level.getAttachedOrCreate(SPECIAL_LAUNCH, () -> day), day, calendarOrigin(level) - Hud.FIRST_DAY.toEpochDay());
        var continental = ContinentalFootball.current(level);
        var road = roadWindow(continental);
        if (road.active(day)) list.add(road);
        stored(level).values().stream().map(Drop::window).filter(w -> w.kind == Kind.SEASON && w.active(day)).forEach(list::add);
        list.sort(Comparator.comparing((Window w) -> !w.active(day)).thenComparingLong(Window::start).thenComparing(Window::id));
        return list;
    }

    static ArrayList<Window> schedule(long launch, long day) { return schedule(launch, day, 0); }

    private static ArrayList<Window> schedule(long launch, long day, long offset) {
        var events = new ArrayList<Window>();
        long cycle = Math.max(0, day - launch) / LIVE_CYCLE;
        for (long i = cycle; i <= cycle + 1; i++) {
            long start = launch + i * LIVE_CYCLE;
            events.add(new Window(Kind.FUTURE, (int) start, start, start + 14));
        }
        int year = LocalDate.ofEpochDay(day - offset).getYear();
        for (int y = year - 1; y <= year + 1; y++) {
            add(events, Kind.CHRISTMAS, y, LocalDate.of(y, 12, 20).plusDays(offset), 7);
            add(events, Kind.NEW_YEAR, y + 1, LocalDate.of(y, 12, 27).plusDays(offset), 7);
            add(events, Kind.VALENTINE, y, LocalDate.of(y, 2, 11).plusDays(offset), 7);
            add(events, Kind.EASTER, y, easter(y).minusDays(2).plusDays(offset), 7);
            add(events, Kind.YEAR, y - 1, LocalDate.of(y, 1, 8).plusDays(offset), 14);
        }
        events.removeIf(w -> w.end <= day || w.start > day + 370);
        return events;
    }

    private static void add(List<Window> events, Kind kind, int edition, LocalDate first, int days) {
        events.add(new Window(kind, edition, first.toEpochDay(), first.plusDays(days).toEpochDay()));
    }

    static LocalDate easter(int year) {
        // Gregorian computus (Meeus/Jones/Butcher).
        int a = year % 19, b = year / 100, c = year % 100;
        int d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7, m = (a + 11 * h + 22 * l) / 451;
        int n = h + l - 7 * m + 114;
        return LocalDate.of(year, n / 31, n % 31 + 1);
    }

    static Map<String, Drop> stored(ServerLevel level) { return level.getAttachedOrElse(DROPS, Map.of()); }

    static Drop find(ServerLevel level, long launch, long day, String id) {
        var existing = stored(level).get(id);
        if (existing != null) return existing;
        var window = windows(level, day).stream().filter(w -> w.id().equals(id) && w.active(day)).findFirst().orElse(null);
        if (window == null) return null;
        var drop = create(level, window, launch);
        if (drop != null) save(level, drop);
        return drop;
    }

    private static void save(ServerLevel level, Drop drop) {
        var copies = new HashMap<>(stored(level));
        copies.put(drop.window.id(), drop);
        level.setAttached(DROPS, Map.copyOf(copies));
    }

    private static Drop create(ServerLevel level, Window window, long launch) {
        int ceiling = (int) Math.min(96, 85 + Math.max(0, window.start - launch) / 14);
        return switch (window.kind) {
            case FUTURE -> future(window, recentForm(level), level.getAttachedOrElse(CAREER_DEBUTS, Map.of()), ceiling);
            case ROAD -> road(window, ContinentalFootball.campaign(level, -window.edition()), ceiling);
            case YEAR -> awards(window, level.getAttachedOrElse(YEARS, Map.of()).getOrDefault(Integer.toString(window.edition), Map.of()));
            case SEASON -> null;
            default -> holiday(window, ceiling);
        };
    }

    private static Map<String, UltimateForm> recentForm(ServerLevel level) {
        var results = new HashMap<>(level.getAttachedOrElse(CityLeague.ARCHIVE, Map.of()));
        CityLeague.season(level).fixtures().forEach(f -> results.put(f.id(), f));
        long newest = results.values().stream().filter(f -> f.state().equals("played"))
                .mapToLong(CityLeague.Fixture::completedDay).max().orElse(-1);
        return UltimateForm.collect(results.values().stream()
                .filter(f -> f.completedDay() >= 0 && f.completedDay() >= newest - 13).toList());
    }

    static int youthAge(String key, long date, Map<String, Long> careerDebuts) {
        var debut = careerDebuts.get(key);
        if (debut != null) {
            if (debut > date) return -1;
            var birthday = LocalDate.ofEpochDay(debut).minusYears(17);
            return java.time.Period.between(birthday, LocalDate.ofEpochDay(date)).getYears();
        }
        if (!key.startsWith("football/") && !key.startsWith("npc/")) return -1;
        int startingAge = 17 + Math.floorMod(key.hashCode(), 18);
        return startingAge + Math.max(0, LocalDate.ofEpochDay(date).getYear() - 2026);
    }

    static Drop future(Window window, Map<String, UltimateForm> league, Map<String, Long> careerDebuts, int ceiling) {
        var eligible = league.entrySet().stream().filter(row -> row.getValue().games() >= 2)
                .filter(row -> {
                    int age = youthAge(row.getKey(), window.start, careerDebuts);
                    return age >= 17 && age <= 23;
                }).sorted(UltimateForm.RANKING).limit(PROMO_SIZE).toList();
        if (eligible.size() != PROMO_SIZE) return null;
        var editions = new ArrayList<Edition>();
        for (var row : eligible) {
            var form = row.getValue();
            int age = youthAge(row.getKey(), window.start, careerDebuts);
            // Limited samples carry less weight than form sustained over several starts.
            double confidence = Math.min(1, form.games() / 8.0);
            int upside = 2 + (23 - age) / 2 + (int) Math.round(Math.max(0, (form.average() - 59) * .45) * confidence)
                    + Math.min(3, (form.goals() + form.assists()) * 3 / form.games());
            int forecast = Math.min(99, Math.max(form.card().baseOverall() + 1,
                    Math.min(ceiling, form.card().baseOverall() + upside)));
            editions.add(edition(window, row.getKey(), window.kind.label + " · " + age + " anni", form.snapshot(forecast)));
        }
        return new Drop(window, editions, Map.of(), List.of());
    }

    private static Window roadWindow(ContinentalFootball.Campaign campaign) {
        return new Window(Kind.ROAD, -campaign.season(), campaign.published(), campaign.published() + 14);
    }

    static void continentalResult(ServerLevel level, ContinentalFootball.Campaign campaign) {
        var existing = stored(level).get(roadWindow(campaign).id());
        if (existing == null) return;
        var updates = ContinentalFootball.boosts(campaign);
        if (!updates.equals(existing.form()))
            save(level, new Drop(existing.window(), existing.cards(), updates, List.of()));
    }

    private static Drop road(Window window, ContinentalFootball.Campaign campaign, int ceiling) {
        if (campaign == null) return null;
        var clubs = campaign.clubs();
        var cards = new ArrayList<Edition>();
        for (int cup = 0; cup < UltimateEurope.CUPS.size(); cup++) {
            var draw = new ArrayList<>(clubs.subList(cup * 8, cup * 8 + 8));
            Collections.shuffle(draw, new Random(window.start + cup));
            for (int n = 0; n < (cup == 2 ? 6 : 7); n++) {
                var candidate = UltimatePromotions.squad(draw.get(n)).get((n * 3 + cup) % FootballLineup.SIZE);
                var card = candidate.card();
                int ovr = Math.min(96, Math.max(card.baseOverall() + 1, ceiling - 4 + n % 4));
                cards.add(edition(window, candidate.player(), UltimateEurope.CUPS.get(cup), card.withOverall(ovr)));
            }
        }
        return new Drop(window, cards, ContinentalFootball.boosts(campaign), List.of());
    }

    private static Drop holiday(Window window, int ceiling) {
        var candidates = new ArrayList<>(UltimatePromotions.base());
        var random = new Random(window.start * 31 + window.kind.ordinal());
        Collections.shuffle(candidates, random);
        var cards = candidates.subList(0, PROMO_SIZE).stream().map(candidate -> {
            var card = candidate.card();
            int boost = Math.max(card.baseOverall() + 1, ceiling - random.nextInt(5));
            return edition(window, candidate.player(), window.kind.label, card.withOverall(Math.min(99, boost)));
        }).toList();
        return new Drop(window, cards, Map.of(), List.of());
    }

    static Drop awards(Window window, Map<String, UltimateForm> form) {
        var ranked = form.entrySet().stream().filter(e -> e.getValue().games() >= 2)
                .sorted(UltimateForm.RANKING).limit(AWARD_SIZE).toList();
        if (ranked.size() != AWARD_SIZE) return null;
        var cards = new ArrayList<Edition>();
        for (int rank = 0; rank < ranked.size(); rank++) {
            var row = ranked.get(rank);
            int overall = Math.min(99, Math.max(row.getValue().card().baseOverall() + 3, 96 - rank / 3));
            cards.add(edition(window, row.getKey(), window.kind.label, row.getValue().snapshot(overall)));
        }
        return new Drop(window, cards, Map.of(), List.of());
    }

    private static Edition edition(Window window, String key, String label, FootballCards.Card card) {
        return new Edition("special/" + window.id() + "/" + key, key, label, window.kind.style, card);
    }

    static Edition current(Map<String, Drop> records, Edition edition, long day) {
        if (!edition.id().startsWith("special/")) return edition;
        String[] key = edition.id().split("/", 3);
        if (key.length != 3) return edition;
        var drop = records.get(key[1]);
        if (drop == null) return edition;
        for (var original : drop.cards)
            if (original.id().equals(edition.id())) return drop.live(edition, original.card().overall(), day);
        return edition;
    }

    static void seasonComplete(ServerLevel level, CityLeague.Season season, long day) {
        if (season.fixtures().isEmpty() || season.fixtures().stream().anyMatch(f -> !f.state().equals("played"))) return;
        var window = new Window(Kind.SEASON, season.number(), day, day + 14);
        if (stored(level).containsKey(window.id())) return;
        var edition = awards(window, UltimateForm.collect(season.fixtures()));
        if (edition != null) save(level, edition);
    }

    static void record(ServerLevel level, List<CityLeague.Fixture> fixtures) {
        if (fixtures.isEmpty()) return;
        long day = today(level);
        int year = Hud.FIRST_DAY.plusDays(NapoliBroadcast.day(level)).getYear();
        String yearKey = Integer.toString(year);
        var years = new HashMap<>(level.getAttachedOrElse(YEARS, Map.of()));
        years.keySet().retainAll(Set.of(yearKey, Integer.toString(year - 1)));
        var table = new HashMap<>(years.getOrDefault(yearKey, Map.of()));
        var records = stored(level);
        var tracked = records.values().stream().filter(d -> d.window.kind == Kind.FUTURE
                && day >= d.window.start && day < d.window.start + YOUTH_TRACKING_DAYS).toList();
        var byPlayer = tracked.isEmpty() ? Map.<String, UltimateForm>of() : UltimateForm.collect(fixtures);
        fixtures.stream().sorted(Comparator.comparingLong(CityLeague.Fixture::completedDay).thenComparing(CityLeague.Fixture::id))
                .forEach(fixture -> UltimateForm.addTo(table, fixture));
        years.put(yearKey, Map.copyOf(table));
        level.setAttached(YEARS, Map.copyOf(years));

        if (tracked.isEmpty()) return;
        var updates = new HashMap<>(records);
        boolean changed = false;
        for (var drop : tracked) {
            var progress = new HashMap<>(drop.form);
            for (var card : drop.cards) {
                var latest = byPlayer.get(card.player());
                if (latest == null) continue;
                int points = latest.games() * (latest.average() >= 70 ? 2 : 1) + latest.goals() * 2 + latest.assists();
                progress.compute(card.player(), (key, old) -> Math.min(8 * MAX_LIVE_BOOST, (old == null ? 0 : old) + points));
            }
            if (progress.equals(drop.form)) continue;
            updates.put(drop.window.id(), new Drop(drop.window, drop.cards, progress, drop.ties));
            changed = true;
        }
        if (changed) level.setAttached(DROPS, Map.copyOf(updates));
    }

    // Initialize the attachment types before any persisted world is loaded.
    static void register() {}

    private UltimateSpecials() {}
}
