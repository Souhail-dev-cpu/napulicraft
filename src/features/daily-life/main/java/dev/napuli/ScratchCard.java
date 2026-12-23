package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/** Gratta e Vinci with in-game euro: match one of the winning numbers under the foil. */
public final class ScratchCard extends Item {
    public enum Series {
        CORNETTO("'O Cornetto", 1, 2, 6), VESUVIO("Vesuvio d'Oro", 2, 2, 9), TESORO("'O Tesoro", 5, 3, 12);
        public final String title; public final int price, winning, cells;
        Series(String title, int price, int winning, int cells) { this.title = title; this.price = price; this.winning = winning; this.cells = cells; }
        String id() { return "gratta_" + name().toLowerCase(Locale.ROOT); }
    }
    /** times the price, and how often */
    static final int[] PRIZES = {1, 2, 3, 5, 10, 20, 50, 200, 1000};
    static final double[] ODDS = {.13, .075, .03, .02, .01, .003, .0008, .00008, .00001};
    static final Map<Series, ScratchCard> ITEMS = new EnumMap<>(Series.class);
    final Series series;
    private ScratchCard(Series series, Properties p) { super(p); this.series = series; }

    /** cells = pairs (number, prize in euro) */
    public record View(int series, List<Integer> winning, List<Integer> cells, int won) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Napuli.id("scratch_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, View::series, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(4)), View::winning, ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(24)), View::cells, ByteBufCodecs.VAR_INT, View::won, View::new);
        @Override public Type<View> type() { return TYPE; }
    }
    public record Done() implements CustomPacketPayload {
        public static final Type<Done> TYPE = new Type<>(Napuli.id("scratch_done"));
        static final StreamCodec<RegistryFriendlyByteBuf, Done> CODEC = StreamCodec.unit(new Done());
        @Override public Type<Done> type() { return TYPE; }
    }

    static int prize(RandomSource dice) {
        double at = dice.nextDouble();
        for (int i = 0; i < PRIZES.length; i++) { at -= ODDS[i]; if (at < 0) return PRIZES[i]; }
        return 0;
    }
    /** a printed card: its numbers are decided here and never change */
    static ItemStack print(Series s, RandomSource dice) {
        int times = prize(dice);
        var numbers = new ArrayList<Integer>();
        while (numbers.size() < s.winning + s.cells) { int n = 1 + dice.nextInt(45); if (!numbers.contains(n)) numbers.add(n); }
        int[] winning = numbers.subList(0, s.winning).stream().mapToInt(i -> i).toArray(), cells = new int[s.cells * 2];
        for (int i = 0; i < s.cells; i++) { cells[i * 2] = numbers.get(s.winning + i); cells[i * 2 + 1] = s.price * PRIZES[Math.min(PRIZES.length - 1, (int) (dice.nextDouble() * dice.nextDouble() * (PRIZES.length + 2)))]; }
        if (times > 0) { int i = dice.nextInt(s.cells); cells[i * 2] = winning[dice.nextInt(s.winning)]; cells[i * 2 + 1] = s.price * times; }
        var tag = new CompoundTag();
        tag.putIntArray("winning", winning); tag.putIntArray("cells", cells);
        var stack = new ItemStack(ITEMS.get(s));
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }
    static View view(ItemStack stack) {
        if (!(stack.getItem() instanceof ScratchCard card)) return null;
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        var winning = tag.getIntArray("winning").orElse(new int[0]); var cells = tag.getIntArray("cells").orElse(new int[0]);
        if (winning.length != card.series.winning || cells.length != card.series.cells * 2) return null;
        int won = 0;
        for (int i = 0; i < cells.length; i += 2) for (int w : winning) if (w == cells[i]) won += Math.max(0, cells[i + 1]);
        return new View(card.series.ordinal(), Arrays.stream(winning).boxed().toList(), Arrays.stream(cells).boxed().toList(), Math.min(won, card.series.price * 1000));
    }
    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        var stack = p.getItemInHand(hand);
        // a card out of the creative menu is still to be printed
        if (view(stack) == null) { stack = print(series, p.getRandom()); p.setItemInHand(hand, stack); }
        ServerPlayNetworking.send(p, view(stack));
        return InteractionResult.SUCCESS;
    }
    /** the card in the hand has been scratched: it is thrown away and pays */
    static int collect(ServerPlayer p) {
        var stack = p.getMainHandItem();
        var v = view(stack);
        if (v == null || !p.isAlive()) return -1;
        stack.shrink(1);
        if (v.won() > 0) {
            NapoliStreet.credit(p, v.won(), "scratch_win", Series.values()[v.series()].title);
            p.level().playSound(null, p.blockPosition(), v.won() >= 50 ? SoundEvents.PLAYER_LEVELUP : SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, .7f, 1);
            if (v.won() >= 100 && p.level().dimension() == RealNaples.LEVEL) CityPress.report(p.level(), "costume", p.blockPosition(), "Gratta e Vinci - " + p.getGameProfile().name() + " vince " + v.won() + " euro");
        }
        return v.won();
    }
    static void register() {
        for (var s : Series.values()) ITEMS.put(s, (ScratchCard) DailyLife.item(s.id(), p -> new ScratchCard(s, p), new Properties().stacksTo(1)));
        PayloadTypeRegistry.clientboundPlay().register(View.TYPE, View.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Done.TYPE, Done.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Done.TYPE, (d, ctx) -> collect(ctx.player()));
    }
}
