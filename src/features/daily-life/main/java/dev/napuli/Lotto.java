package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;

/**
 * The Lotto with in-game euro: ten wheels, five numbers out of ninety on each, drawn every evening at eight.
 * Real prizes: 11.23, 250, 4500, 120000 and six million times the stake, divided by the combinations played.
 */
public final class Lotto {
    public static final String[] WHEELS = {"Bari", "Cagliari", "Firenze", "Genova", "Milano", "Napoli", "Palermo", "Roma", "Torino", "Venezia", "Tutte"};
    public static final String[] BETS = {"Estratto", "Ambo", "Terno", "Quaterna", "Cinquina"};
    static final double[] PAYS = {11.23, 250, 4500, 120000, 6000000};
    public static final int ALL = 10, NAPLES = 5, MOST = 10;
    static final int CLOSE = 13500, DRAW = 14000, KEEP = 12;
    /** won: -1 still to be drawn */
    public record Ticket(int id, long day, int wheel, int bet, int stake, List<Integer> numbers, int won, boolean paid) {
        static final Codec<Ticket> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Ticket::id), Codec.LONG.fieldOf("day").forGetter(Ticket::day), Codec.INT.fieldOf("wheel").forGetter(Ticket::wheel), Codec.INT.fieldOf("bet").forGetter(Ticket::bet),
                Codec.INT.fieldOf("stake").forGetter(Ticket::stake), Codec.INT.listOf().fieldOf("numbers").forGetter(Ticket::numbers), Codec.INT.fieldOf("won").forGetter(Ticket::won), Codec.BOOL.fieldOf("paid").forGetter(Ticket::paid)).apply(i, Ticket::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Ticket> STREAM = StreamCodec.of((b, t) -> { b.writeVarInt(t.id); b.writeVarLong(t.day); b.writeByte(t.wheel); b.writeByte(t.bet); b.writeVarInt(t.stake); DailyLife.write(b, t.numbers); b.writeVarInt(t.won + 1); b.writeBoolean(t.paid); },
                b -> new Ticket(b.readVarInt(), b.readVarLong(), b.readByte(), b.readByte(), b.readVarInt(), DailyLife.read(b), b.readVarInt() - 1, b.readBoolean()));
        Ticket settle(int prize) { return new Ticket(id, day, wheel, bet, stake, numbers, prize, false); }
        Ticket cashed() { return new Ticket(id, day, wheel, bet, stake, numbers, won, true); }
    }
    public record Draw(long day, List<Integer> numbers) {
        static final Codec<Draw> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(Draw::day), Codec.INT.listOf().fieldOf("numbers").forGetter(Draw::numbers)).apply(i, Draw::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Draw> STREAM = StreamCodec.of((b, d) -> { b.writeVarLong(d.day); DailyLife.write(b, d.numbers); }, b -> new Draw(b.readVarLong(), DailyLife.read(b)));
        public List<Integer> wheel(int i) { return numbers.subList(i * 5, i * 5 + 5); }
    }
    static final AttachmentType<List<Draw>> DRAWS = AttachmentRegistry.<List<Draw>>builder().persistent(Draw.CODEC.listOf()).buildAndRegister(Napuli.id("lotto_draws"));
    static final AttachmentType<Map<String, List<Ticket>>> TICKETS = AttachmentRegistry.<Map<String, List<Ticket>>>builder().persistent(Codec.unboundedMap(Codec.STRING, Ticket.CODEC.listOf())).buildAndRegister(Napuli.id("lotto_tickets"));
    static final AttachmentType<Integer> DREAM = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("lotto_dream"));

    public record View(boolean counter, long day, int clock, int cash, int dream, List<Draw> draws, List<Ticket> tickets) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Napuli.id("lotto_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> { b.writeBoolean(v.counter); b.writeVarLong(v.day); b.writeVarInt(v.clock); b.writeVarInt(v.cash); b.writeVarInt(v.dream);
            Draw.STREAM.apply(ByteBufCodecs.list(8)).encode(b, v.draws); Ticket.STREAM.apply(ByteBufCodecs.list(KEEP)).encode(b, v.tickets); },
                b -> new View(b.readBoolean(), b.readVarLong(), b.readVarInt(), b.readVarInt(), b.readVarInt(), Draw.STREAM.apply(ByteBufCodecs.list(8)).decode(b), Ticket.STREAM.apply(ByteBufCodecs.list(KEEP)).decode(b)));
        @Override public Type<View> type() { return TYPE; }
    }
    public static final int PLAY = 0, CASH = 1, SCRATCH = 2;
    public record Act(int what, int wheel, int bet, int stake, List<Integer> numbers) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(Napuli.id("lotto_act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::what, ByteBufCodecs.VAR_INT, Act::wheel, ByteBufCodecs.VAR_INT, Act::bet, ByteBufCodecs.VAR_INT, Act::stake, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MOST)), Act::numbers, Act::new);
        @Override public Type<Act> type() { return TYPE; }
    }

    // ---------------------------------------------------------------- the rules
    static long choose(int n, int k) { if (k > n) return 0; long r = 1; for (int i = 1; i <= k; i++) r = r * (n - k + i) / i; return r; }
    /** euro for a ticket if so many of its numbers come out on one wheel */
    public static double prize(int bet, int stake, int played, int hits, int wheel) { return choose(hits, bet + 1) * PAYS[bet] * stake / choose(played, bet + 1) / (wheel == ALL ? 10 : 1); }
    static int settle(Ticket t, Draw d) {
        double sum = 0;
        for (int w = 0; w < 10; w++) if (t.wheel == ALL || t.wheel == w) sum += prize(t.bet, t.stake, t.numbers.size(), (int) d.wheel(w).stream().filter(t.numbers::contains).count(), t.wheel);
        return (int) Math.min(6_000_000, sum);
    }
    static Draw draw(long day, RandomSource dice) {
        var out = new ArrayList<Integer>();
        for (int w = 0; w < 10; w++) { var five = new LinkedHashSet<Integer>(); while (five.size() < 5) five.add(1 + dice.nextInt(90)); out.addAll(five); }
        return new Draw(day, List.copyOf(out));
    }
    /** the evening a ticket sold now takes part in */
    static long evening(ServerLevel level) { return NapoliBroadcast.day(level) + (NapoliBroadcast.time(level) < CLOSE ? 0 : 1); }
    static List<Draw> draws(ServerLevel level) { return level.getServer().overworld().getAttachedOrElse(DRAWS, List.of()); }
    static List<Ticket> tickets(ServerLevel level, UUID player) { return level.getServer().overworld().getAttachedOrElse(TICKETS, Map.of()).getOrDefault(player.toString(), List.of()); }
    private static void keep(ServerLevel level, UUID player, List<Ticket> tickets) {
        var world = level.getServer().overworld();
        var all = new HashMap<>(world.getAttachedOrElse(TICKETS, Map.of()));
        all.put(player.toString(), List.copyOf(tickets));
        world.setAttached(TICKETS, Map.copyOf(all));
    }
    static boolean play(ServerPlayer p, int wheel, int bet, int stake, List<Integer> numbers) {
        if (wheel < 0 || wheel > ALL || bet < 0 || bet >= BETS.length || stake < 1 || stake > 50 || numbers.size() <= bet || numbers.size() > MOST || new HashSet<>(numbers).size() != numbers.size() || numbers.stream().anyMatch(n -> n < 1 || n > 90)) return false;
        if (NapoliStreet.cash(p) < stake) { NapoliNotice.show(p, DailyLife.line("Ti mancano " + (stake - NapoliStreet.cash(p)) + " €.")); return false; }
        var mine = new ArrayList<>(tickets(p.level(), p.getUUID()));
        while (mine.size() >= KEEP) {
            var old = mine.stream().filter(t -> t.won == 0 || t.paid).findFirst().orElse(null);
            if (old == null) { NapoliNotice.show(p, DailyLife.line("Hai già " + KEEP + " schedine in tasca: incassa o aspetta l'estrazione.")); return false; }
            mine.remove(old);
        }
        var sorted = numbers.stream().sorted().toList();
        mine.add(new Ticket(mine.stream().mapToInt(Ticket::id).max().orElse(0) + 1, evening(p.level()), wheel, bet, stake, sorted, -1, false));
        NapoliStreet.credit(p, -stake, "lotto", BETS[bet] + " su " + WHEELS[wheel]);
        keep(p.level(), p.getUUID(), mine);
        return true;
    }
    static int cash(ServerPlayer p) {
        var mine = new ArrayList<>(tickets(p.level(), p.getUUID()));
        int sum = 0;
        for (int i = 0; i < mine.size(); i++) if (mine.get(i).won > 0 && !mine.get(i).paid && NapoliStreet.canCredit(p, sum + mine.get(i).won)) { sum += mine.get(i).won; mine.set(i, mine.get(i).cashed()); }
        if (sum == 0) return 0;
        keep(p.level(), p.getUUID(), mine);
        NapoliStreet.credit(p, sum, "lotto_win", "Ricevitoria");
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, .6f, 1);
        NapoliNotice.show(p, DailyLife.line("Incassati " + sum + " €."));
        return sum;
    }
    /** the evening draw: wheels turned, tickets settled, winners told */
    static Draw evening(ServerLevel city, long day, RandomSource dice) {
        var world = city.getServer().overworld();
        var d = draw(day, dice);
        var past = new ArrayList<>(draws(city));
        past.add(d);
        while (past.size() > 6) past.removeFirst();
        world.setAttached(DRAWS, List.copyOf(past));
        pay(city, d);
        return d;
    }
    static void pay(ServerLevel city, Draw d) {
        var world = city.getServer().overworld();
        long day = d.day();
        for (var e : world.getAttachedOrElse(TICKETS, Map.of()).entrySet()) {
            int won = 0, settled = 0;
            var mine = new ArrayList<>(e.getValue());
            for (int i = 0; i < mine.size(); i++) if (mine.get(i).won < 0 && mine.get(i).day <= day) { var t = mine.get(i).settle(settle(mine.get(i), d)); mine.set(i, t); won += t.won; settled++; }
            if (settled == 0) continue;
            var id = UUID.fromString(e.getKey());
            keep(city, id, mine);
            var p = city.getServer().getPlayerList().getPlayer(id);
            if (p != null) NapoliNotice.show(p, DailyLife.line("Lotto, ruota di Napoli: " + text(d.wheel(NAPLES)) + ". " + (won > 0 ? "Hai vinto " + won + " €! Si incassa in ricevitoria." : "Niente da fare, sarà pe' dimane.")));
            if (won >= 200) CityPress.report(city, "costume", p == null ? RealNaples.arrival(new RealNaples.Stop(0, 0, 0)) : p.blockPosition(), "Lotto - vinti " + won + " euro in una ricevitoria del centro");
        }
    }
    public static String text(List<Integer> numbers) { return String.join("  ", numbers.stream().map(String::valueOf).toList()); }

    // ---------------------------------------------------------------- the counter
    static boolean counter(ServerPlayer p) {
        var street = SalesRooms.address(p);
        if (p.level().dimension() != SalesRooms.LEVEL || street == null) return false;
        var shop = SalesRooms.find(street, null);
        return shop != null && shop.kind().equals("tabacchi");
    }
    static int open(ServerPlayer p) {
        ServerPlayNetworking.send(p, new View(counter(p), evening(p.level()), (int) NapoliBroadcast.time(p.level()), NapoliStreet.cash(p), p.getAttachedOrElse(DREAM, 0), draws(p.level()), tickets(p.level(), p.getUUID())));
        return 1;
    }
    static void act(ServerPlayer p, Act a) {
        if (!counter(p) || !p.isAlive()) return;
        if (a.what == PLAY && play(p, a.wheel, a.bet, a.stake, a.numbers)) p.level().playSound(null, p.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, .7f, 1.2f);
        if (a.what == CASH) cash(p);
        if (a.what == SCRATCH && a.bet >= 0 && a.bet < ScratchCard.Series.values().length) buy(p, ScratchCard.Series.values()[a.bet]);
        open(p);
    }
    static boolean buy(ServerPlayer p, ScratchCard.Series s) {
        if (NapoliStreet.cash(p) < s.price) { NapoliNotice.show(p, DailyLife.line("Costa " + s.price + " €.")); return false; }
        if (!p.getInventory().add(ScratchCard.print(s, p.getRandom()))) { NapoliNotice.show(p, DailyLife.line("Non hai posto in tasca.")); return false; }
        NapoliStreet.credit(p, -s.price, "scratch", s.title);
        return true;
    }
    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(View.TYPE, View.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Act.TYPE, (a, ctx) -> act(ctx.player(), a));
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("lotto").executes(c -> open(c.getSource().getPlayerOrException()))));
        // a night's sleep brings a number, as every grandmother knows
        EntitySleepEvents.STOP_SLEEPING.register((e, pos) -> {
            if (!(e instanceof ServerPlayer p) || !p.level().isBrightOutside()) return;
            int n = 1 + p.getRandom().nextInt(90);
            p.setAttached(DREAM, n);
            NapoliNotice.show(p, DailyLife.line("Hai sognato «" + Smorfia.name(n) + "»: fa " + n + ". Quasi quasi te lo giochi."));
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 40 != 11) return;
            var city = server.getLevel(RealNaples.LEVEL);
            if (city == null) return;
            long due = NapoliBroadcast.day(city) - (NapoliBroadcast.time(city) >= DRAW ? 0 : 1);
            var past = draws(city);
            if (past.isEmpty() || past.getLast().day() < due) evening(city, due, city.getRandom());
            // somebody has turned the clock back: the wheels follow the calendar
            else if (past.getLast().day() > due + 1) server.overworld().setAttached(DRAWS, List.of());
        });
    }
    private Lotto() {}
}
