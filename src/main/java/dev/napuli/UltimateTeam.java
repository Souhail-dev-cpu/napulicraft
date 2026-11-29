package dev.napuli;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import static dev.napuli.UltimatePromotions.Edition;

final class UltimateTeam {
    private static final String ROOT = "ultimateteam";
    private static final int PAGE_SIZE = 24;
    private static final int DAILY_REWARDS = 8;
    private static final DateTimeFormatter PROMO_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final List<FootballLineup.Position> POSITIONS = FootballLineup.POSITIONS;

    record Owned(Edition edition, int copies) {
        static final Codec<Owned> CODEC = RecordCodecBuilder.create(i -> i.group(
                Edition.CODEC.fieldOf("edition").forGetter(Owned::edition),
                Codec.intRange(1, Integer.MAX_VALUE).fieldOf("copies").forGetter(Owned::copies)).apply(i, Owned::new));
    }

    record Club(int credits, Map<String, Owned> collection, List<String> lineup, int wins, int draws, int losses,
                long rewardDay, int paidMatches) {
        static final Codec<Club> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("credits").forGetter(Club::credits),
                Codec.unboundedMap(Codec.STRING, Owned.CODEC).fieldOf("collection").forGetter(Club::collection),
                Codec.STRING.listOf(5, FootballLineup.SIZE).fieldOf("lineup").forGetter(Club::lineup),
                Codec.INT.fieldOf("wins").forGetter(Club::wins), Codec.INT.fieldOf("draws").forGetter(Club::draws),
                Codec.INT.fieldOf("losses").forGetter(Club::losses), Codec.LONG.fieldOf("reward_day").forGetter(Club::rewardDay),
                Codec.INT.fieldOf("paid_matches").forGetter(Club::paidMatches)).apply(i, Club::new));

        Club {
            collection = Map.copyOf(collection);
            lineup = List.copyOf(lineup);
        }

        static Club starter() {
            var starters = UltimatePromotions.squad("partenope");
            return new Club(100, collect(Map.of(), starters), starters.stream().map(Edition::id).toList(),
                    0, 0, 0, -1, 0);
        }

        Club expanded() {
            if (lineup.size() == FootballLineup.SIZE) return this;
            var next = new ArrayList<>(lineup);
            var holdings = new HashMap<>(collection);
            var defaults = UltimatePromotions.squad("partenope");
            for (int slot = lineup.size(); slot < FootballLineup.SIZE; slot++) {
                var card = defaults.get(slot);
                holdings.putIfAbsent(card.id(), new Owned(card, 1));
                next.add(card.id());
            }
            return new Club(credits, holdings, next, wins, draws, losses, rewardDay, paidMatches);
        }

        Club ownCareerCard(Edition card) {
            var prior = collection.get(card.id());
            if (prior != null && prior.edition.equals(card)) return this;
            var holdings = new HashMap<>(collection);
            holdings.put(card.id(), new Owned(card, prior == null ? 1 : prior.copies));
            return new Club(credits, holdings, lineup, wins, draws, losses, rewardDay, paidMatches);
        }

        Club refreshSpecials(Map<String, UltimateSpecials.Drop> drops, long today) {
            Map<String, Owned> updated = null;
            for (var item : collection.entrySet()) {
                var owned = item.getValue();
                var card = UltimateSpecials.current(drops, owned.edition, today);
                if (card == owned.edition) continue;
                if (updated == null) updated = new HashMap<>(collection);
                updated.put(item.getKey(), new Owned(card, owned.copies));
            }
            return updated == null ? this : new Club(credits, updated, lineup, wins, draws, losses, rewardDay, paidMatches);
        }

        Club buy(int price, List<Edition> cards) {
            if (price < 0 || credits < price || cards.isEmpty()) return this;
            return new Club(credits - price, collect(collection, cards), lineup, wins, draws, losses, rewardDay, paidMatches);
        }

        Club place(int slot, String id) {
            var owned = collection.get(id);
            if (owned == null || !UltimatePromotions.matches(slot, owned.edition.card())) return this;
            for (int i = 0; i < lineup.size(); i++) {
                var other = collection.get(lineup.get(i));
                if (i != slot && other != null && other.edition.player().equals(owned.edition.player())) return this;
            }
            var next = new ArrayList<>(lineup);
            next.set(slot, id);
            return new Club(credits, collection, next, wins, draws, losses, rewardDay, paidMatches);
        }

        List<Edition> squad() {
            return lineup.stream().map(collection::get).map(Owned::edition).toList();
        }

        int rewardsUsed(long day) { return day == rewardDay ? paidMatches : 0; }

        Club finish(int result, int reward, long day) {
            return new Club(credits + reward, collection, lineup, wins + (result > 0 ? 1 : 0),
                    draws + (result == 0 ? 1 : 0), losses + (result < 0 ? 1 : 0), day,
                    rewardsUsed(day) + (reward > 0 ? 1 : 0));
        }

        private static Map<String, Owned> collect(Map<String, Owned> previous, List<Edition> received) {
            var next = new HashMap<>(previous);
            for (var card : received)
                next.compute(card.id(), (id, owned) -> owned == null ? new Owned(card, 1)
                        : new Owned(card, Math.min(Integer.MAX_VALUE - 1, owned.copies) + 1));
            return next;
        }
    }

    enum Pack {
        BASE("Pacchetto base", 40, 3), PROMO("Pacchetto promo", 95, 4), WEEKLY("Squadra della settimana", 85, 3);
        final String label;
        final int price;
        final int size;

        Pack(String label, int price, int size) {
            this.label = label;
            this.price = price;
            this.size = size;
        }

        List<Edition> draw(List<Edition> featured, Random random) {
            if (this != BASE && featured.isEmpty()) return List.of();
            var cards = new ArrayList<Edition>();
            var people = new HashSet<String>();
            if (this != BASE) {
                var card = featured.get(random.nextInt(featured.size()));
                cards.add(card);
                people.add(card.player());
            }
            while (cards.size() < size) {
                var base = UltimatePromotions.base();
                var card = base.get(random.nextInt(base.size()));
                if (people.add(card.player())) cards.add(card);
            }
            return List.copyOf(cards);
        }
    }

    record Published(String name, List<Edition> squad) {
        List<Edition> eleven() {
            if (squad.size() == FootballLineup.SIZE) return squad;
            var upgraded = new ArrayList<>(squad);
            var starters = UltimatePromotions.squad("partenope");
            for (int slot = squad.size(); slot < FootballLineup.SIZE; slot++) upgraded.add(starters.get(slot));
            return List.copyOf(upgraded);
        }

        static final Codec<Published> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Published::name),
                Edition.CODEC.listOf(5, FootballLineup.SIZE).fieldOf("squad").forGetter(Published::squad)).apply(i, Published::new));
    }

    static final AttachmentType<Club> CLUB = AttachmentRegistry.<Club>builder().persistent(Club.CODEC)
            .copyOnDeath().buildAndRegister(Napuli.id("ultimate_club"));
    static final AttachmentType<Long> LAUNCH = AttachmentRegistry.<Long>builder().persistent(Codec.LONG)
            .buildAndRegister(Napuli.id("ultimate_launch"));
    static final AttachmentType<Map<String, Published>> PUBLISHED = AttachmentRegistry.<Map<String, Published>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Published.CODEC)).buildAndRegister(Napuli.id("ultimate_published"));

    private static final AttachmentType<Map<String, Edition>> CAREER_CARDS = AttachmentRegistry.<Map<String, Edition>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Edition.CODEC)).buildAndRegister(Napuli.id("ultimate_career_cards"));

    static void syncCareer(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return;
        var membership = p.getAttached(CityLeague.MEMBER);
        if (membership == null) return;
        var team = FootballDivisions.club(membership.team());
        if (team == null) return;
        var profile = FootballPractice.cardProfile(p, 0);
        var division = FootballDivisions.division(team.id());
        var card = new FootballCards.Card(profile.name(), profile.role(), team.name(), division.name(), profile.overall(),
                FootballPractice.careerMatches(p), FootballPractice.careerGoals(p), 0, 0, team.id(), profile.identity());
        String player = profile.identity().portrait();
        UltimateSpecials.recordDebut(p.level(), player);
        var edition = new Edition("career/" + player + "/" + team.id(), player, "Carriera", "", card);
        var directory = p.level().getAttachedOrElse(CAREER_CARDS, Map.of());
        if (!edition.equals(directory.get(player))) {
            var updated = new HashMap<>(directory);
            updated.put(player, edition);
            p.level().setAttached(CAREER_CARDS, Map.copyOf(updated));
        }
        var club = p.getAttachedOrCreate(CLUB, Club::starter);
        var updated = club.ownCareerCard(edition);
        if (updated != club) p.setAttached(CLUB, updated);
    }

    static void register() {
        UltimateSpecials.register();
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 200 != 0) return;
            var city = server.getLevel(NapoliMap.LEVEL);
            if (city != null) city.players().forEach(UltimateTeam::syncCareer);
        });
        PayloadTypeRegistry.clientboundPlay().register(UltimateGallery.TYPE, UltimateGallery.STREAM);
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            dispatcher.register(Commands.literal(ROOT).executes(c -> route(c.getSource().getPlayerOrException(), "", ""))
                    .then(Commands.argument("azione", StringArgumentType.word())
                            .executes(c -> route(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "azione"), ""))
                            .then(Commands.argument("dettaglio", StringArgumentType.greedyString())
                                    .executes(c -> route(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "azione"),
                                            StringArgumentType.getString(c, "dettaglio"))))));
            dispatcher.register(Commands.literal("calcio").then(Commands.literal("ultimate")
                    .executes(c -> route(c.getSource().getPlayerOrException(), "", ""))));
        });
    }

    private static int route(ServerPlayer p, String action, String detail) {
        if (!CityCompanion.inCity(p) || !p.isAlive() || p.isSpectator())
            return CityCompanion.fail(p, "Ultimate Team è disponibile a Napoli.");
        if (!ServerPlayNetworking.canSend(p, UltimateGallery.TYPE))
            return CityCompanion.fail(p, "Aggiorna Napulicraft per aprire Ultimate Team.");
        syncCareer(p);
        var existing = p.getAttachedOrCreate(CLUB, Club::starter);
        long today = UltimateSpecials.today();
        var club = existing.expanded().refreshSpecials(UltimateSpecials.stored(p.level()), today);
        if (club != existing) p.setAttached(CLUB, club);
        long launch = p.level().getAttachedOrElse(LAUNCH, today);
        if (!p.level().hasAttached(LAUNCH)) p.level().setAttached(LAUNCH, launch);
        var promo = UltimatePromotions.release(today - launch);
        return switch (action) {
            case "" -> hub(p, club, promo, launch);
            case "collezione" -> collection(p, club, -1, page(detail));
            case "rosa" -> formation(p, club);
            case "carriera" -> directory(p, page(detail));
            case "ingaggia" -> recruit(p, club, detail);
            case "club" -> clubCards(p, detail);
            case "cartellini" -> clubGallery(p, detail);
            case "scegli" -> choose(p, club, detail);
            case "schiera" -> place(p, club, detail);
            case "negozio" -> store(p, club, promo, launch);
            case "promo" -> preview(p, promo, launch);
            case "calendario" -> calendar(p, promo, launch);
            case "eventi" -> specialCalendar(p, today);
            case "evento" -> specialPreview(p, launch, today, detail);
            case "carte_evento" -> specialCards(p, launch, today, detail);
            case "offerta_evento" -> specialOffer(p, club, launch, today, detail);
            case "compra_evento" -> specialPurchase(p, club, launch, today, detail);
            case "tabellone" -> europeBoard(p, launch, today, detail);
            case "totw" -> gallery(p, "Squadra della settimana", "Edizioni dai risultati del campionato", cmd("negozio"),
                    "", "", weekly(p.level()).stream().map(e -> entry(e, 0, "")).toList());
            case "offerta" -> offer(p, club, promo, pack(detail));
            case "compra" -> buy(p, club, promo, detail);
            case "girone" -> clubs(p, detail);
            case "avversari" -> detail.equals("player") || detail.startsWith("player ")
                    ? opponents(p, club, today, true, page(detail.substring(6).strip()))
                    : opponents(p, club, today, false, 0);
            case "pubblica" -> publish(p, club, true);
            case "ritira" -> publish(p, club, false);
            case "partita" -> play(p, club, today, detail);
            default -> CityCompanion.fail(p, "Azione Ultimate Team sconosciuta.");
        };
    }

    private static int hub(ServerPlayer p, Club club, UltimatePromotions.Release promo, long launch) {
        return CityCompanion.show(p, "ultimate/home", "Ultimate Team", List.of(
                row("Il tuo club", club.credits + " crediti · " + club.wins + " V / " + club.draws + " N / " + club.losses + " P", ""),
                row("Rosa titolare", "4-3-3 · " + UltimateMatch.overall(club.squad()) + " OVR", cmd("rosa")),
                row("Collezione", club.collection.size() + " edizioni possedute", cmd("collezione")),
                row("Negozio pacchetti", "Crediti guadagnati in partita", cmd("negozio")),
                row("Carte dei tesserati", "Calciatori della città", cmd("carriera")),
                row(promo.label(), "20 carte · fino al " + date(launch + promo.nextDay() - 1), cmd("promo")),
                row("Calendario promo", "Uscite ed eventi speciali", cmd("calendario")),
                row("Simula contro NPC", "Dalla Serie D alla Serie A", cmd("avversari")),
                row("Sfida le rose dei giocatori", "Rose pubblicate, anche offline", cmd("avversari player"))));
    }

    private static int formation(ServerPlayer p, Club club) {
        var entries = new ArrayList<CompanionBoard.Entry>();
        var lineup = club.squad();
        for (int i = 0; i < POSITIONS.size(); i++) {
            var player = lineup.get(i);
            entries.add(row(player.card().name(), POSITIONS.get(i).code() + " · " + player.card().overall() + " OVR · " + player.label(),
                    cmd("scegli " + i)));
        }
        boolean published = published(p.level()).containsKey(playerKey(p));
        entries.add(row(published ? "Aggiorna rosa pubblicata" : "Pubblica la rosa", "Consenti agli altri giocatori di sfidare questa formazione",
                cmd("pubblica")));
        if (published) entries.add(row("Ritira la rosa pubblicata", "Rimuovila dalla lista degli avversari", cmd("ritira")));
        var starters = lineup.stream().map(Edition::player).collect(java.util.stream.Collectors.toSet());
        club.collection().values().stream().map(Owned::edition).filter(e -> !starters.contains(e.player()))
                .sorted(Comparator.comparingInt((Edition e) -> e.card().overall()).reversed().thenComparing(Edition::id))
                .filter(e -> starters.add(e.player())).limit(7)
                .forEach(e -> entries.add(row(e.card().name(), e.card().overall() + " OVR · " + e.label(), "")));
        entries.add(row("Indietro", "", ROOT));
        return CityCompanion.show(p, "ultimate/formation", "Rosa titolare · " + UltimateMatch.overall(lineup) + " OVR", entries);
    }

    private static int choose(ServerPlayer p, Club club, String detail) {
        String[] args = detail.split(" ", 2);
        int slot = number(args[0]);
        if (slot < 0 || slot >= POSITIONS.size()) return CityCompanion.fail(p, "Ruolo non valido.");
        return collection(p, club, slot, args.length == 2 ? page(args[1]) : 0);
    }

    private static int place(ServerPlayer p, Club club, String detail) {
        String[] args = detail.split(" ", 2);
        if (args.length != 2) return CityCompanion.fail(p, "Scegli una carta dalla collezione.");
        var next = club.place(number(args[0]), args[1]);
        if (next == club) return CityCompanion.fail(p, "Carta non disponibile per questo ruolo o calciatore già schierato.");
        p.setAttached(CLUB, next);
        return formation(p, next);
    }

    private static int collection(ServerPlayer p, Club club, int slot, int requestedPage) {
        var cards = club.collection.values().stream().filter(o -> slot < 0 || UltimatePromotions.matches(slot, o.edition.card()))
                .sorted(Comparator.<Owned>comparingInt(o -> o.edition.card().overall()).reversed()
                        .thenComparing(o -> o.edition.card().name()).thenComparing(o -> o.edition.id())).toList();
        int pages = Math.max(1, (cards.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.min(requestedPage, pages - 1);
        String command = cmd(slot < 0 ? "collezione" : "scegli " + slot);
        var entries = cards.subList(page * PAGE_SIZE, Math.min(cards.size(), (page + 1) * PAGE_SIZE)).stream()
                .map(o -> entry(o.edition, o.copies, slot < 0 ? "" : cmd("schiera " + slot + " " + o.edition.id()))).toList();
        return gallery(p, slot < 0 ? "Collezione" : POSITIONS.get(slot).name(), cards.size() + " edizioni · gruppo " + (page + 1) + "/" + pages,
                slot < 0 ? ROOT : cmd("rosa"), page > 0 ? command + " " + (page - 1) : "",
                page + 1 < pages ? command + " " + (page + 1) : "", entries);
    }

    private static int store(ServerPlayer p, Club club, UltimatePromotions.Release promo, long launch) {
        return board(p, "Pacchetti · " + club.credits + " crediti", List.of(
                row(Pack.BASE.label, "40 crediti · 3 carte base", cmd("offerta base")),
                row(Pack.PROMO.label, "95 crediti · 1 " + promo.label() + " + 3 base", cmd("offerta promo")),
                row(Pack.WEEKLY.label, "85 crediti · 1 carta della settimana + 2 base", cmd("offerta weekly")),
                row("Sfoglia le 20 carte promo", "Disponibili fino al " + date(launch + promo.nextDay() - 1), cmd("promo")),
                row("Sfoglia la Squadra della settimana", "Dai risultati del campionato", cmd("totw")),
                row("Eventi speciali", "Promo live, festive e premi", cmd("eventi"))), ROOT);
    }

    private static int preview(ServerPlayer p, UltimatePromotions.Release promo, long launch) {
        return gallery(p, promo.label(), "20 carte · OVR fino a " + promo.ceiling() + " · fino al " + date(launch + promo.nextDay() - 1),
                cmd("negozio"), "", "", promo.cards().stream().map(e -> entry(e, 0, "")).toList());
    }

    private static int calendar(ServerPlayer p, UltimatePromotions.Release current, long launch) {
        var entries = new ArrayList<CompanionBoard.Entry>();
        entries.add(row("Eventi speciali", "Future Stars, Europa, festività e premi", cmd("eventi")));
        var release = current;
        for (int i = 0; i < 6; i++) {
            entries.add(row(release.label(),
                    date(launch + release.firstDay()) + " → " + date(launch + release.nextDay() - 1)
                            + " · 20 carte · max " + release.ceiling() + " OVR", i == 0 ? cmd("promo") : ""));
            release = UltimatePromotions.release(release.nextDay());
        }
        return board(p, "Calendario promo", entries, ROOT);
    }

    private static int offer(ServerPlayer p, Club club, UltimatePromotions.Release promo, Pack pack) {
        if (pack == null) return CityCompanion.fail(p, "Pacchetto sconosciuto.");
        if (pack == Pack.WEEKLY && weekly(p.level()).isEmpty())
            return CityCompanion.fail(p, "La Squadra della settimana attende i primi risultati del campionato.");
        String edition = pack == Pack.PROMO ? promo.label() : pack.label;
        String purchase = cmd("compra " + pack.name().toLowerCase(java.util.Locale.ROOT));
        if (pack == Pack.PROMO) purchase += " " + promo.id();
        boolean affordable = club.credits >= pack.price;
        return board(p, edition, List.of(
                row(pack.size + " carte", "Costo " + pack.price + " crediti · saldo " + club.credits, ""),
                row(affordable ? "Compra e apri" : "Crediti insufficienti",
                        affordable ? "Tutte le carte vanno in collezione. Le copie si accumulano."
                                : "Guadagna crediti con una partita simulata.", affordable ? purchase : "")), cmd("negozio"));
    }

    private static int buy(ServerPlayer p, Club club, UltimatePromotions.Release promo, String detail) {
        String[] args = detail.split(" ", 2);
        var pack = pack(args[0]);
        if (pack == null || club.credits < pack.price) return CityCompanion.fail(p, "Pacchetto non disponibile o crediti insufficienti.");
        if (pack == Pack.PROMO && (args.length != 2 || !args[1].equals(Long.toString(promo.id()))))
            return offer(p, club, promo, pack);
        var featured = switch (pack) {
            case BASE -> List.<Edition>of();
            case PROMO -> promo.cards();
            case WEEKLY -> weekly(p.level());
        };
        var received = pack.draw(featured, new Random());
        var next = club.buy(pack.price, received);
        if (next == club) return CityCompanion.fail(p, "Pacchetto non disponibile.");
        p.setAttached(CLUB, next);
        return gallery(p, pack.label, "Carte aggiunte · saldo " + next.credits + " crediti", cmd("negozio"), "", "",
                received.stream().map(e -> entry(e, next.collection.get(e.id()).copies, "")).toList());
    }

    private static List<Edition> liveSquad(ServerLevel level, List<Edition> squad, long day) {
        var editions = UltimateSpecials.stored(level);
        return squad.stream().map(card -> UltimateSpecials.current(editions, card, day)).toList();
    }

    private static String specialTitle(UltimateSpecials.Window window) {
        return switch (window.kind()) {
            case SEASON -> window.kind().label + " · Stagione " + window.edition();
            case ROAD -> window.kind().label + (window.edition() < 0 ? " · Stagione " + -window.edition() : "");
            case YEAR, CHRISTMAS, NEW_YEAR, EASTER, VALENTINE -> window.kind().label + " " + window.edition();
            default -> window.kind().label;
        };
    }

    private static int specialCalendar(ServerPlayer p, long today) {
        var season = CityLeague.season(p.level());
        UltimateSpecials.seasonComplete(p.level(), season, today);
        var rows = new ArrayList<CompanionBoard.Entry>();
        var windows = UltimateSpecials.windows(p.level(), today);
        for (var window : windows) {
            rows.add(row(specialTitle(window), date(window.start()) + " – " + date(window.end() - 1)
                    + " · " + window.kind().count + " carte", window.active(today) ? cmd("evento " + window.id()) : ""));
        }
        if (windows.stream().noneMatch(w -> w.kind() == UltimateSpecials.Kind.SEASON))
            rows.add(row("Team of the Season", "12 premi alla chiusura del campionato", ""));
        var past = UltimateSpecials.stored(p.level()).values().stream().map(UltimateSpecials.Drop::window)
                .filter(w -> w.end() <= today).sorted(Comparator.comparingLong(UltimateSpecials.Window::start).reversed())
                .limit(8).toList();
        for (var window : past) rows.add(row(specialTitle(window), "Edizione passata · " + date(window.start()),
                cmd("evento " + window.id())));
        return board(p, "Eventi speciali", rows, cmd("negozio"));
    }

    private static int specialPreview(ServerPlayer p, long launch, long today, String key) {
        var drop = UltimateSpecials.find(p.level(), launch, today, key);
        if (drop == null) {
            var window = UltimateSpecials.windows(p.level(), today).stream().filter(w -> w.id().equals(key)).findFirst().orElse(null);
            if (window == null || !window.active(today)) return CityCompanion.fail(p, "Edizione non disponibile.");
            return board(p, specialTitle(window), List.of(row("Selezione in attesa",
                    window.kind() == UltimateSpecials.Kind.FUTURE
                            ? "Servono almeno 20 giovani fra 17 e 23 anni con due presenze registrate."
                            : "Servono almeno 12 calciatori con due presenze registrate nell’anno precedente.", "")), cmd("eventi"));
        }
        var window = drop.window();
        var rows = new ArrayList<CompanionBoard.Entry>();
        rows.add(row("Sfoglia " + drop.cards().size() + " carte", "OVR e attributi aggiornati", cmd("carte_evento " + key)));
        if (window.active(today))
            rows.add(row("Pacchetto dell’evento", "95 crediti · 1 carta evento e 3 base", cmd("offerta_evento " + key)));
        else rows.add(row("Pacchetti conclusi", "Le carte possedute restano in collezione", ""));
        switch (window.kind()) {
            case FUTURE -> rows.add(row("Proiezione e forma", "17–23 anni. Le prestazioni di campionato possono aggiungere fino a +5 nei primi 28 giorni.", ""));
            case ROAD -> rows.add(row("Tabelloni europei", "Coppe simulate · +1 ai quarti, +2 in semifinale, +2 vincendo la finale", cmd("tabellone " + key)));
            case SEASON, YEAR -> rows.add(row("Classifica sportiva", "Presenze, voto medio, gol e assist", ""));
            default -> {}
        }
        return board(p, specialTitle(window), rows, cmd("eventi"));
    }

    private static int specialCards(ServerPlayer p, long launch, long today, String key) {
        var drop = UltimateSpecials.find(p.level(), launch, today, key);
        if (drop == null) return CityCompanion.fail(p, "Edizione non disponibile.");
        return gallery(p, specialTitle(drop.window()), drop.cards().size() + " carte · " + date(drop.window().start())
                + " – " + date(drop.window().end() - 1), cmd("evento " + key), "", "",
                drop.liveCards(today).stream().map(e -> entry(e, 0, "")).toList());
    }

    private static int specialOffer(ServerPlayer p, Club club, long launch, long today, String key) {
        var drop = UltimateSpecials.find(p.level(), launch, today, key);
        if (drop == null || !drop.window().active(today)) return CityCompanion.fail(p, "Pacchetto evento non disponibile.");
        boolean affordable = club.credits >= Pack.PROMO.price;
        return board(p, specialTitle(drop.window()), List.of(
                row("4 carte", "1 dell’evento e 3 base · 95 crediti · saldo " + club.credits, ""),
                row(affordable ? "Compra e apri" : "Crediti insufficienti", "Carte aggiunte alla tua collezione",
                        affordable ? cmd("compra_evento " + key) : "")), cmd("evento " + key));
    }

    private static int specialPurchase(ServerPlayer p, Club club, long launch, long today, String key) {
        var drop = UltimateSpecials.find(p.level(), launch, today, key);
        if (drop == null || !drop.window().active(today) || club.credits < Pack.PROMO.price)
            return CityCompanion.fail(p, "Pacchetto evento non disponibile o crediti insufficienti.");
        var cards = Pack.PROMO.draw(drop.liveCards(today), new Random());
        var updated = club.buy(Pack.PROMO.price, cards);
        if (updated == club) return CityCompanion.fail(p, "Pacchetto evento non disponibile.");
        p.setAttached(CLUB, updated);
        return gallery(p, specialTitle(drop.window()), "Carte aggiunte · saldo " + updated.credits + " crediti",
                cmd("evento " + key), "", "", cards.stream().map(e -> entry(e, updated.collection.get(e.id()).copies, "")).toList());
    }

    private static int europeBoard(ServerPlayer p, long launch, long today, String key) {
        var drop = UltimateSpecials.find(p.level(), launch, today, key);
        if (drop != null && drop.window().edition() < 0)
            return ContinentalFootball.board(p, ContinentalFootball.campaign(p.level(), -drop.window().edition()));
        if (drop == null || drop.ties().isEmpty()) return CityCompanion.fail(p, "Tabellone non disponibile.");
        var rows = new ArrayList<CompanionBoard.Entry>();
        long elapsed = today - drop.window().start();
        for (int cup = 0; cup < UltimateEurope.CUPS.size(); cup++) {
            rows.add(row(UltimateEurope.CUPS.get(cup), "Torneo simulato · andata e ritorno fino alla finale", ""));
            for (var tie : drop.ties()) {
                if (tie.cup() != cup || tie.round() > 0 && elapsed < (tie.round() == 1 ? 3 : 7)) continue;
                boolean ended = tie.resolved(elapsed);
                String score = ended ? " " + tie.homeGoals() + "–" + tie.awayGoals() + " " : " – ";
                rows.add(row(CityLeague.name(tie.home()) + score + CityLeague.name(tie.away()),
                        tie.roundName() + (ended ? " · " + CityLeague.name(tie.winner()) + (tie.homeGoals() == tie.awayGoals()
                                ? " ai rigori" : tie.round() == 2 ? " campione" : " passa") : " · In programma"), ""));
            }
        }
        return board(p, "Road to the Final · Tabelloni", rows, cmd("evento " + key));
    }

    private static List<Edition> weekly(ServerLevel level) {
        var fixtures = new HashMap<>(level.getAttachedOrElse(CityLeague.ARCHIVE, Map.of()));
        CityLeague.season(level).fixtures().forEach(f -> fixtures.put(f.id(), f));
        int current = (int) Math.floorDiv(NapoliBroadcast.day(level), 7);
        var weeks = fixtures.values().stream().filter(f -> f.completedDay() >= 0 && f.state().equals("played"))
                .map(f -> (int) Math.floorDiv(f.completedDay(), 7)).filter(week -> week <= current).distinct()
                .sorted(Comparator.comparingInt((Integer w) -> w == current ? Integer.MIN_VALUE : w).reversed()).toList();
        for (int week : weeks) {
            var cards = FootballCardBook.teamOfWeek(fixtures.values(), week);
            var editions = cards.stream().filter(card -> !card.identity().portrait().isBlank()).map(card -> {
                String player = FootballCardBook.personKey(card);
                return new Edition("totw/" + week + "/" + player, player, "Squadra della settimana", "weekly", card);
            }).toList();
            if (!editions.isEmpty()) return editions;
        }
        return List.of();
    }

    private static Map<String, Published> published(ServerLevel level) { return level.getAttachedOrElse(PUBLISHED, Map.of()); }

    private static String playerKey(ServerPlayer p) { return p.getUUID().toString(); }

    private static int publish(ServerPlayer p, Club club, boolean publish) {
        var snapshots = new HashMap<>(published(p.level()));
        if (publish) snapshots.put(playerKey(p), new Published(p.getGameProfile().name(), club.squad()));
        else snapshots.remove(playerKey(p));
        p.level().setAttached(PUBLISHED, Map.copyOf(snapshots));
        return formation(p, club);
    }

    private static int opponents(ServerPlayer p, Club club, long day, boolean players, int requestedPage) {
        var entries = new ArrayList<CompanionBoard.Entry>();
        int left = DAILY_REWARDS - club.rewardsUsed(day);
        entries.add(row("Partite con premio rimaste oggi: " + left, "Vittoria 40 · pareggio 25 · sconfitta 15 crediti", ""));
        if (players) {
            var rivals = published(p.level()).entrySet().stream().filter(e -> !e.getKey().equals(playerKey(p)))
                    .sorted(Comparator.comparing((Map.Entry<String, Published> e) -> e.getValue().name).thenComparing(Map.Entry::getKey)).toList();
            int page = Math.min(requestedPage, Math.max(0, (rivals.size() - 1) / PAGE_SIZE));
            if (rivals.isEmpty()) entries.add(row("Nessuna rosa avversaria pubblicata", "La pubblicazione si gestisce nella rosa titolare", ""));
            for (var rival : rivals.subList(page * PAGE_SIZE, Math.min(rivals.size(), (page + 1) * PAGE_SIZE)))
                entries.add(row(rival.getValue().name, UltimateMatch.overall(liveSquad(p.level(), rival.getValue().eleven(), day)) + " OVR · Rosa pubblicata",
                        cmd("partita giocatore " + rival.getKey())));
            if (page > 0) entries.add(row("Pagina precedente", "", cmd("avversari player " + (page - 1))));
            if ((page + 1) * PAGE_SIZE < rivals.size()) entries.add(row("Pagina successiva", "", cmd("avversari player " + (page + 1))));
        } else {
            for (var division : FootballDivisions.Division.values()) {
                for (String group : FootballDivisions.groups(division))
                    entries.add(row(FootballDivisions.groupName(group), FootballDivisions.group(group).size() + " società", cmd("girone " + group)));
            }
        }
        return board(p, players ? "Rose dei giocatori" : "Squadre NPC", entries, ROOT);
    }

    private static int clubs(ServerPlayer p, String group) {
        var entries = new ArrayList<CompanionBoard.Entry>();
        for (var club : FootballDivisions.group(group)) {
            entries.add(row(club.name(), UltimateMatch.overall(UltimatePromotions.squad(club.id())) + " OVR · Vedi formazione",
                    cmd("club " + club.id())));
        }
        if (entries.isEmpty()) return CityCompanion.fail(p, "Girone non disponibile.");
        return board(p, FootballDivisions.groupName(group), entries, cmd("avversari"));
    }

    private static int clubCards(ServerPlayer p, String id) {
        var club = FootballDivisions.club(id);
        if (club == null) return CityCompanion.fail(p, "Club non disponibile.");
        var entries = new ArrayList<CompanionBoard.Entry>();
        for (int slot = 0; slot < FootballLineup.SIZE; slot++) {
            var card = UltimatePromotions.squad(id).get(slot).card();
            entries.add(row(card.name(), POSITIONS.get(slot).code() + " · " + card.overall() + " OVR · Base", ""));
        }
        entries.add(row("Simula", "Affronta la formazione 4-3-3", cmd("partita npc " + id)));
        entries.add(row("Carte", "Vedi le statistiche della rosa", cmd("cartellini " + id)));
        var roster = UltimatePromotions.roster(id);
        for (int slot = FootballLineup.SIZE; slot < roster.size(); slot++) {
            var card = roster.get(slot).card();
            entries.add(row(card.name(), FootballLineup.rosterPosition(slot).code() + " · " + card.overall() + " OVR", ""));
        }
        entries.add(row("Indietro", "", cmd("girone " + club.group())));
        return CityCompanion.show(p, "ultimate/formation", club.name() + " · " + FootballDivisions.groupName(club.group()), entries);
    }

    private static int clubGallery(ServerPlayer p, String id) {
        var club = FootballDivisions.club(id);
        if (club == null) return CityCompanion.fail(p, "Club non disponibile.");
        return gallery(p, club.name(), FootballDivisions.groupName(club.group()), cmd("club " + id), "", "",
                UltimatePromotions.roster(id).stream().map(e -> entry(e, 0, "")).toList());
    }

    private static int directory(ServerPlayer p, int requestedPage) {
        var cards = p.level().getAttachedOrElse(CAREER_CARDS, Map.of()).values().stream()
                .sorted(Comparator.comparing((Edition e) -> e.card().name()).thenComparing(Edition::id)).toList();
        int page = Math.min(requestedPage, Math.max(0, (cards.size() - 1) / PAGE_SIZE));
        int end = Math.min(cards.size(), (page + 1) * PAGE_SIZE);
        var entries = new ArrayList<CompanionBoard.Entry>();
        if (cards.isEmpty()) entries.add(row("Nessun tesserato", "Le carte compaiono quando i giocatori firmano un contratto.", ""));
        for (var e : cards.subList(page * PAGE_SIZE, end)) {
            boolean owned = p.getAttached(CLUB).collection().containsKey(e.id());
            entries.add(row(e.card().name(), e.card().club() + " · Serie " + e.card().division() + " · " + e.card().overall()
                    + " OVR · " + (owned ? "In collezione" : "40 crediti"), owned ? "" : cmd("ingaggia " + e.player())));
        }
        if (page > 0) entries.add(row("Pagina precedente", "", cmd("carriera " + (page - 1))));
        if (end < cards.size()) entries.add(row("Pagina successiva", "", cmd("carriera " + (page + 1))));
        return board(p, "Carte dei tesserati", entries, ROOT);
    }

    private static int recruit(ServerPlayer p, Club club, String player) {
        var card = p.level().getAttachedOrElse(CAREER_CARDS, Map.of()).get(player);
        if (card == null || club.collection.containsKey(card.id()) || club.credits < 40)
            return CityCompanion.fail(p, "Carta già posseduta, non disponibile o crediti insufficienti.");
        var next = club.buy(40, List.of(card));
        p.setAttached(CLUB, next);
        return gallery(p, "Nuovo tesserato", "Carta aggiunta alla collezione", cmd("carriera"), "", "",
                List.of(entry(card, 1, "")));
    }

    private static int play(ServerPlayer p, Club club, long day, String detail) {
        String[] args = detail.split(" ", 2);
        if (args.length != 2) return CityCompanion.fail(p, "Scegli un avversario.");
        String id = args[1];
        Published rival = null;
        if (args[0].equals("npc")) {
            var npc = FootballDivisions.club(id);
            if (npc != null) rival = new Published(npc.name(), UltimatePromotions.squad(id));
        } else if (args[0].equals("giocatore") && !id.equals(playerKey(p))) {
            rival = published(p.level()).get(id);
        }
        if (rival == null) return CityCompanion.fail(p, "Rosa avversaria non disponibile.");

        var match = UltimateMatch.simulate(club.squad(), liveSquad(p.level(), rival.eleven(), day), new Random());
        int result = Integer.compare(match.home(), match.away());
        int reward = club.rewardsUsed(day) >= DAILY_REWARDS ? 0 : result > 0 ? 40 : result == 0 ? 25 : 15;
        var next = club.finish(result, reward, day);
        p.setAttached(CLUB, next);
        var entries = new ArrayList<CompanionBoard.Entry>();
        entries.add(row("La tua rosa " + match.home() + " - " + match.away() + " " + rival.name,
                match.homeShots() + "–" + match.awayShots() + " tiri · "
                        + (reward == 0 ? "Amichevole · premi giornalieri esauriti" : "+" + reward + " crediti"), ""));
        for (var goal : match.goals()) entries.add(row(goal.minute() + "′ · " + goal.player(), goal.home() ? "La tua rosa" : rival.name, ""));
        entries.add(row("Scegli un altro avversario", "Saldo " + next.credits + " crediti",
                cmd(args[0].equals("npc") ? "avversari" : "avversari player")));
        return board(p, "Risultato 11 contro 11", entries, ROOT);
    }

    private static UltimateGallery.Entry entry(Edition e, int copies, String select) {
        String badge = switch (e.style()) {
            case "tuono" -> e.label().contains("Squadra 2") ? "Tuono · S2" : "Tuono · S1";
            case "marea" -> "Marea Alta";
            case "vicoli" -> e.label().contains("Squadra 2") ? "Vicoli · S2" : "Vicoli · S1";
            case "vesuvio" -> "Vesuvio";
            case "future" -> e.label().replace("Future Stars · ", "FS · ");
            case "road" -> switch (e.label()) {
                case "Champions League" -> "RTTF · UCL";
                case "Europa League" -> "RTTF · UEL";
                default -> "RTTF · UECL";
            };
            case "natale" -> "Natale";
            case "capodanno" -> "Capodanno";
            case "pasqua" -> "Pasqua";
            case "valentino" -> "San Valentino";
            case "tots" -> "TOTS";
            case "toty" -> "TOTY";
            case "weekly" -> "TOTW";
            default -> e.label();
        };
        int editionStart = e.label().indexOf(" · Ed. ");
        if (editionStart >= 0) badge += " · E" + e.label().substring(editionStart + 7);
        return new UltimateGallery.Entry(e.card(), e.style(), badge, copies, select);
    }

    private static int gallery(ServerPlayer p, String title, String subtitle, String back, String previous, String next,
                               List<UltimateGallery.Entry> entries) {
        ServerPlayNetworking.send(p, new UltimateGallery(title, subtitle, back, previous, next, entries));
        return 1;
    }

    private static CompanionBoard.Entry row(String label, String detail, String command) {
        return new CompanionBoard.Entry(label, detail, command);
    }

    private static int board(ServerPlayer p, String title, List<CompanionBoard.Entry> entries) {
        return CityCompanion.show(p, "ultimate", title, entries);
    }

    private static int board(ServerPlayer p, String title, List<CompanionBoard.Entry> entries, String back) {
        var rows = new ArrayList<>(entries);
        rows.add(row("Indietro", "", back));
        return board(p, title, rows);
    }

    private static String cmd(String action) { return ROOT + " " + action; }
    private static String date(long day) { return PROMO_DATE.format(LocalDate.ofEpochDay(day)); }

    private static Pack pack(String key) {
        return switch (key) {
            case "base" -> Pack.BASE;
            case "promo" -> Pack.PROMO;
            case "weekly" -> Pack.WEEKLY;
            default -> null;
        };
    }

    private static int page(String value) { return Math.max(0, number(value)); }

    private static int number(String value) {
        try { return Integer.parseInt(value); }
        catch (NumberFormatException ignored) { return -1; }
    }

    private UltimateTeam() {}
}
