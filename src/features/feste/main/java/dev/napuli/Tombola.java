package dev.napuli;

import java.util.*;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;

/** The real tombola: ninety numbers called with the names of the smorfia, cards of fifteen, a pot made only of what everybody puts in. */
public final class Tombola {
    public static final String[] PRIZES = {"Ambo", "Terno", "Quaterna", "Cinquina", "Tombola"};
    static final int[] SHARE = {10, 15, 20, 25, 30};
    public static final int MARK = 1, AUTO = 2, FAST = 3, LEAVE = 4;

    /** 27 cells, three rows of nine, 0 where the card is blank: five numbers a row, every ten in its own column */
    static int[] card(RandomSource dice) {
        while (true) {
            var c = new int[27]; var used = new int[9];
            for (int r = 0; r < 3; r++) { var cols = new ArrayList<>(IntStream.range(0, 9).boxed().toList()); for (int i = 0; i < 4; i++) cols.remove(dice.nextInt(cols.size())); for (int col : cols) { c[r * 9 + col] = -1; used[col]++; } }
            boolean full = true; for (int u : used) full &= u > 0; if (!full) continue;
            for (int col = 0; col < 9; col++) {
                int low = col == 0 ? 1 : col * 10, high = col == 8 ? 90 : col * 10 + 9; var some = new TreeSet<Integer>(); while (some.size() < used[col]) some.add(low + dice.nextInt(high - low + 1));
                for (int r = 0; r < 3; r++) if (c[r * 9 + col] < 0) c[r * 9 + col] = some.pollFirst();
            }
            return c;
        }
    }
    /** 0 nothing, 2 ambo … 5 cinquina, 6 the whole card */
    static int best(int[] card, Set<Integer> marked) {
        int best = 0, all = 0; for (int r = 0; r < 3; r++) { int n = 0; for (int i = 0; i < 9; i++) if (card[r * 9 + i] > 0 && marked.contains(card[r * 9 + i])) n++; best = Math.max(best, n); all += n; }
        return all == 15 ? 6 : best < 2 ? 0 : best;
    }

    public record View(List<Integer> cards, List<Integer> called, List<Integer> marked, int stage, int pot, boolean auto, boolean fast, int won, String news, boolean over) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Napuli.id("tombola_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> { ints(b, v.cards); ints(b, v.called); ints(b, v.marked); b.writeVarInt(v.stage); b.writeVarInt(v.pot); b.writeBoolean(v.auto); b.writeBoolean(v.fast); b.writeVarInt(v.won); b.writeUtf(v.news, 200); b.writeBoolean(v.over); },
                b -> new View(ints(b), ints(b), ints(b), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readUtf(200), b.readBoolean()));
        private static void ints(FriendlyByteBuf b, List<Integer> v) { b.writeVarIntArray(v.stream().mapToInt(i -> i).toArray()); }
        private static List<Integer> ints(FriendlyByteBuf b) { return Arrays.stream(b.readVarIntArray(128)).boxed().toList(); }
        @Override public Type<View> type() { return TYPE; }
    }
    public record Act(int what, int number) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(Napuli.id("tombola_act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::what, ByteBufCodecs.VAR_INT, Act::number, Act::new);
        @Override public Type<Act> type() { return TYPE; }
    }

    static final class Game {
        final List<int[]> mine = new ArrayList<>(); final Map<String, List<int[]>> others = new LinkedHashMap<>(); final List<Integer> bag = new ArrayList<>(), called = new ArrayList<>(); final Set<Integer> marked = new TreeSet<>();
        final int pot; int stage, wait = 60, won; boolean auto, fast, over; String news = "Si comincia: attenti ai numeri!";
        Game(RandomSource dice, int cards) {
            for (int i = 0; i < cards; i++) mine.add(card(dice)); var names = new ArrayList<>(List.of("Zi' Totonno", "Zia Carmela", "Assunta", "Ciruzzo", "'O Prufessore", "Donna Amalia", "Rafele")); int all = cards;
            for (int i = 0; i < 5; i++) { var own = new ArrayList<int[]>(); int n = 1 + dice.nextInt(3); for (int k = 0; k < n; k++) own.add(card(dice)); others.put(names.remove(dice.nextInt(names.size())), own); all += n; }
            pot = all; for (int i = 1; i <= 90; i++) bag.add(i); for (int i = 89; i > 0; i--) Collections.swap(bag, i, dice.nextInt(i + 1));
        }
        /** what each prize is worth: small pots still pay something at every step, and never more than was put in */
        int prize(int k) { int before = 0; for (int i = 0; i < k; i++) before += prize(i); return k == 4 ? pot - before : Math.max(1, pot * SHARE[k] / 100); }
        static boolean has(List<int[]> cards, Set<Integer> marked, int stage) { for (var c : cards) if (best(c, marked) >= stage + 2) return true; return false; }
        /** the winners of the number just called are paid when the next one is about to come: whoever forgets to mark loses it */
        void settle() {
            if (called.isEmpty() || over) return; var all = new HashSet<>(called); var names = new ArrayList<String>(); boolean me = has(mine, marked, stage);
            for (var o : others.entrySet()) if (has(o.getValue(), all, stage)) names.add(o.getKey()); if (!me && names.isEmpty()) return;
            int worth = prize(stage), share = Math.max(1, worth / (names.size() + (me ? 1 : 0))); if (me) won += names.isEmpty() ? worth : share;
            news = PRIZES[stage] + "! " + (me ? names.isEmpty() ? "È tua: " + worth + " €" : "Divisa con " + String.join(", ", names) + ": " + share + " € a te" : String.join(" e ", names) + (names.size() == 1 ? " prende " : " prendono ") + worth + " €"); stage++; if (stage == 5) over = true;
        }
        void call() { settle(); if (over) return; if (bag.isEmpty()) { over = true; return; } int n = bag.removeLast(); called.add(n); if (auto && mine.stream().anyMatch(c -> Arrays.stream(c).anyMatch(x -> x == n))) marked.add(n); }
        boolean mark(int n) { if (!called.contains(n) || mine.stream().noneMatch(c -> Arrays.stream(c).anyMatch(x -> x == n))) return false; return marked.add(n); }
        View view() { return new View(mine.stream().flatMapToInt(Arrays::stream).boxed().toList(), List.copyOf(called), List.copyOf(marked), stage, pot, auto, fast, won, news, over); }
    }
    private static final Map<UUID, Game> GAMES = new HashMap<>();
    static Game of(ServerPlayer p) { return GAMES.get(p.getUUID()); }
    static boolean start(ServerPlayer p, int cards) {
        if (GAMES.containsKey(p.getUUID())) { send(p); return true; } if (NapoliStreet.cash(p) < cards) { CityCompanion.fail(p, DailyLife.line("Ti servono " + cards + " €.")); return false; }
        NapoliStreet.credit(p, -cards, "tombola", cards + (cards == 1 ? " cartella" : " cartelle")); GAMES.put(p.getUUID(), new Game(p.getRandom(), cards)); send(p); return true;
    }
    private static void send(ServerPlayer p) { if (ServerPlayNetworking.canSend(p, View.TYPE)) ServerPlayNetworking.send(p, GAMES.get(p.getUUID()).view()); }
    static void act(ServerPlayer p, Act a) {
        var g = GAMES.get(p.getUUID()); if (g == null) return;
        switch (a.what) { case MARK -> { if (g.mark(a.number)) p.playSound(SoundEvents.WOOD.placeSound().orElseThrow().value(), .5f, 1.6f); } case AUTO -> { g.auto = !g.auto; if (g.auto) for (int n : g.called) g.mark(n); } case FAST -> g.fast = !g.fast; case LEAVE -> { end(p, g); return; } default -> { return; } }
        send(p);
    }
    /** leaving keeps what was won; the cards stay on the table */
    private static void end(ServerPlayer p, Game g) { GAMES.remove(p.getUUID()); if (g.won > 0) { NapoliStreet.credit(p, g.won, "tombola", "Vincita"); NapoliNotice.show(p, DailyLife.line("Tombola: hai vinto " + g.won + " €.")); } }
    static void step(ServerPlayer p, Game g) {
        if (g.over || --g.wait > 0) return; int stage = g.stage; g.call(); g.wait = g.fast ? 34 : 72;
        if (g.stage > stage) p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, .8f, 1.2f); else p.level().playSound(null, p.blockPosition(), SoundEvents.BAMBOO_WOOD.hitSound().orElseThrow().value(), SoundSource.PLAYERS, .7f, 1.3f);
        send(p); if (g.over && g.won > 0) p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, .7f, 1.2f);
    }
    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(View.TYPE, View.CODEC); PayloadTypeRegistry.serverboundPlay().register(Act.TYPE, Act.CODEC); ServerPlayNetworking.registerGlobalReceiver(Act.TYPE, (a, ctx) -> act(ctx.player(), a));
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> { var g = GAMES.get(h.player.getUUID()); if (g != null) end(h.player, g); });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> GAMES.clear());
        ServerTickEvents.END_SERVER_TICK.register(s -> { for (var p : s.getPlayerList().getPlayers()) { var g = GAMES.get(p.getUUID()); if (g != null) step(p, g); } });
    }
    private Tombola() {}
}
