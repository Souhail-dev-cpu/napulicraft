package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.Entity;

/** What the sun, the barber and the tattooist leave on a person: painted over his own skin and seen by everybody. */
public final class Aspetto {
    public static final String[] HAIR = {"Come sono", "Rasato", "Sfumatura", "Cresta", "Ricci", "Lunghi"}, INK = {"Neri", "Castani", "Biondi", "Rossi", "Grigi", "Meches", "Azzurri", "Platino"}, BEARD = {"Come sono", "Rasata", "Ombra", "Corta", "Lunga", "Baffi", "Pizzetto"},
            TATTOO = {"Tribale, braccio destro", "Rosa, braccio sinistro", "Vesuvio, spalla destra", "Cuore 'e mamma, spalla sinistra", "Corno sul collo", "Lacrima", "Il 10 sulla mano", "Scritta sull'avambraccio"};
    public static final int CUT = 15, DYE = 20, TRIM = 8, LASER = 150; public static final int[] TATTOO_PRICE = {90, 70, 120, 80, 50, 30, 30, 60};
    private static final AttachmentType<Float> TAN = kept("aspetto_abbronzatura"), BURN = kept("aspetto_scottatura");
    private static final AttachmentType<Long> CREAM = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).copyOnDeath().buildAndRegister(Napuli.id("aspetto_crema")), TRIMMED = AttachmentRegistry.<Long>builder().persistent(Codec.LONG).copyOnDeath().buildAndRegister(Napuli.id("aspetto_barba"));
    /** hair 3 bits, colour 3, beard 3, tattoos 8 */
    private static final AttachmentType<Integer> STYLE = AttachmentRegistry.<Integer>builder().persistent(Codec.INT).copyOnDeath().buildAndRegister(Napuli.id("aspetto_stile"));
    private static final AttachmentType<Integer> LOOK = AttachmentRegistry.<Integer>builder().syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()).buildAndRegister(Napuli.id("aspetto"));
    private static AttachmentType<Float> kept(String id) { return AttachmentRegistry.<Float>builder().persistent(Codec.FLOAT).copyOnDeath().buildAndRegister(Napuli.id(id)); }
    public static int hair(int s) { return Math.min(HAIR.length - 1, s & 7); } public static int ink(int s) { return s >> 3 & 7; } public static int beard(int s) { return Math.min(BEARD.length - 1, s >> 6 & 7); } public static int tattoos(int s) { return s >> 9 & 255; }
    public static int style(int hair, int ink, int beard, int tattoos) { return hair & 7 | (ink & 7) << 3 | (beard & 7) << 6 | (tattoos & 255) << 9; }
    /** what is drawn: the style, then four bits of tan and three of sunburn */
    public static int look(Entity e) { return e.getAttachedOrElse(LOOK, 0); }
    public static int pack(int style, int tan, int burn) { return style & 0x1ffff | Math.clamp(tan, 0, 15) << 17 | Math.clamp(burn, 0, 7) << 21; }
    static int style(ServerPlayer p) { return p.getAttachedOrElse(STYLE, 0); }
    static float tan(ServerPlayer p) { return p.getAttachedOrElse(TAN, 0f); }
    static float burn(ServerPlayer p) { return p.getAttachedOrElse(BURN, 0f); }
    static void set(ServerPlayer p, int style) { p.setAttached(STYLE, style); refresh(p); }
    static void refresh(ServerPlayer p) { int now = pack(style(p), Math.round(tan(p) * .15f), Math.round(burn(p) * .07f)); if (p.getAttachedOrElse(LOOK, 0) != now) p.setAttached(LOOK, now); }

    // ---------------------------------------------------------------- the sun
    static void cream(ServerPlayer p) { p.setAttached(CREAM, p.level().getGameTime() + 6000); }
    static boolean creamed(ServerPlayer p) { return p.getAttachedOrElse(CREAM, 0L) > p.level().getGameTime(); }
    /** one second on the sunbed; s from 0 to 1 */
    static void sun(ServerPlayer p, float s) {
        boolean cream = creamed(p); float tan = tan(p), burn = burn(p), before = burn; tan = Math.min(100, tan + s * (cream ? .13f : .20f) * (1 - tan / 130)); if (!cream && s > .3f) burn = Math.min(100, burn + (s - .3f) * .62f * (1 - tan / 115)); p.setAttached(TAN, tan); p.setAttached(BURN, burn); refresh(p);
        if (before < 35 && burn >= 35) NapoliNotice.show(p, DailyLife.line("Ti stai scottando: mettiti la crema o vai all'ombra.")); if (before < 70 && burn >= 70) { NapoliNotice.show(p, DailyLife.line("Sei rosso come un peperone! Per un po' ti farà male tutto.")); p.hurtServer(p.level(), p.level().damageSources().inFire(), 2); }
    }
    static String skin(ServerPlayer p) { float t = tan(p), b = burn(p); return b >= 70 ? "sei un peperone" : b >= 35 ? "ti sei scottato" : t < 10 ? "bianco come una mozzarella" : t < 35 ? "hai preso un po' di colore" : t < 70 ? "sei abbronzato" : "nero come d'agosto"; }
    /** once a minute: the skin forgets, the beard does not */
    private static void minute(ServerPlayer p) {
        float t = tan(p), b = burn(p); if (t > 0) p.setAttached(TAN, Math.max(0, t - .22f)); if (b > 0) p.setAttached(BURN, Math.max(0, b - 3)); if (b >= 70) p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, 1300, 0));
        long day = NapoliBroadcast.day(p.level()), when = p.getAttachedOrElse(TRIMMED, -1L); int s = style(p), kind = beard(s);
        if (when >= 0 && kind > 0) { long days = day - when; int grown = kind == 1 && days >= 2 ? 2 : kind == 2 && days >= 6 ? 3 : kind == 3 && days >= 14 ? 4 : kind; if (grown != kind) { p.setAttached(STYLE, style(hair(s), ink(s), grown, tattoos(s))); p.setAttached(TRIMMED, day); if (grown > 2) NapoliNotice.show(p, DailyLife.line("Ti sta crescendo la barba: un salto dal barbiere?")); } }
        refresh(p);
    }

    // ---------------------------------------------------------------- the chair
    public record View(int style, int look, int cash, boolean tattoos, boolean open) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Napuli.id("barbiere_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, View::style, ByteBufCodecs.VAR_INT, View::look, ByteBufCodecs.VAR_INT, View::cash, ByteBufCodecs.BOOL, View::tattoos, ByteBufCodecs.BOOL, View::open, View::new);
        @Override public Type<View> type() { return TYPE; }
    }
    public record Order(int style) implements CustomPacketPayload {
        public static final Type<Order> TYPE = new Type<>(Napuli.id("barbiere_order"));
        static final StreamCodec<RegistryFriendlyByteBuf, Order> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Order::style, Order::new);
        @Override public Type<Order> type() { return TYPE; }
    }
    /** what the work costs, whoever asks: the page and the till use the same sum */
    public static int price(int from, int to) {
        int sum = 0; if (hair(from) != hair(to)) sum += CUT; if (ink(from) != ink(to) && hair(to) + beard(to) > 0) sum += DYE; if (beard(from) != beard(to)) sum += TRIM;
        for (int i = 0; i < TATTOO.length; i++) { int a = tattoos(from) >> i & 1, b = tattoos(to) >> i & 1; if (a == 0 && b == 1) sum += TATTOO_PRICE[i]; if (a == 1 && b == 0) sum += LASER; } return sum;
    }
    private static final class Work { final int style, price; int left; Work(int style, int price, int left) { this.style = style; this.price = price; this.left = left; } }
    private static final Map<UUID, Work> WORK = new HashMap<>();
    static boolean busy(ServerPlayer p) { return WORK.containsKey(p.getUUID()); }
    static int open(ServerPlayer p) {
        var shop = shop(p); if (shop == null || busy(p)) return 0; if (!ServerPlayNetworking.canSend(p, View.TYPE)) return 0; ServerPlayNetworking.send(p, new View(style(p), look(p), NapoliStreet.cash(p), shop.name().toLowerCase(Locale.ROOT).contains("tattoo"), true)); return 1;
    }
    private static ShopHours.Front shop(ServerPlayer p) { if (p.level().dimension() != SalesRooms.LEVEL || SalesRooms.address(p) == null) return null; var s = SalesRooms.find(SalesRooms.address(p), null); return s != null && s.kind().equals("barbiere") ? s : null; }
    static boolean order(ServerPlayer p, int to) {
        int from = style(p), sum = price(from, to); if (shop(p) == null || busy(p) || (to & ~0x1ffff) != 0 || sum == 0) return false; if (NapoliStreet.cash(p) < sum) { CityCompanion.fail(p, DailyLife.line("Ti servono " + sum + " €.")); return false; }
        NapoliStreet.credit(p, -sum, "barber", "Barbiere"); int marks = Integer.bitCount(tattoos(from) ^ tattoos(to)); WORK.put(p.getUUID(), new Work(to, sum, 70 + marks * 50)); var chair = chair(p); if (chair != null) CityMovement.sitAt(p, chair); return true;
    }
    private static net.minecraft.core.BlockPos chair(ServerPlayer p) { var o = SalesRooms.origin(SalesRooms.address(p)); var seat = RealDecor.get("poltrona_barbiere", net.minecraft.core.Direction.NORTH).getBlock(); for (var b : net.minecraft.core.BlockPos.betweenClosed(o, o.offset(14, 2, 14))) if (p.level().getBlockState(b).is(seat)) return b.immutable(); return null; }
    private static void work(ServerPlayer p, Work w) {
        boolean needle = tattoos(style(p)) != tattoos(w.style); var barber = SalesRooms.address(p) == null ? null : ShopKeepers.of(SalesRooms.address(p));
        if (w.left % (needle ? 6 : 14) == 0) p.level().playSound(null, p.blockPosition(), needle ? SoundEvents.BEE_LOOP : SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, needle ? .25f : .6f, needle ? 1.9f : 1.25f); if (barber != null && w.left % 34 == 0) barber.animate(CityGestures.Gesture.CHOP, 34);
        if (--w.left > 0) return; WORK.remove(p.getUUID()); boolean beard = beard(style(p)) != beard(w.style); set(p, w.style); if (beard) p.setAttached(TRIMMED, NapoliBroadcast.day(p.level().getServer().getLevel(NapoliMap.LEVEL))); if (CityMovement.isSeat(p.getVehicle())) p.stopRiding();
        if (barber != null) NpcSpeech.say(p, barber, Component.literal(needle ? "Fatto. Niente mare pe' na semmana e pomata tutt' 'e juorne." : "Guardateve! Parite n'artista d' 'o cinema.")); p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, .4f, 1.7f);
    }
    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(View.TYPE, View.CODEC); PayloadTypeRegistry.serverboundPlay().register(Order.TYPE, Order.CODEC); ServerPlayNetworking.registerGlobalReceiver(Order.TYPE, (o, ctx) -> order(ctx.player(), o.style));
        ServerPlayConnectionEvents.JOIN.register((h, s, server) -> refresh(h.player)); ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> { var w = WORK.remove(h.player.getUUID()); if (w != null) NapoliStreet.credit(h.player, w.price, "barber", "Barbiere: rimborso"); });
        ServerTickEvents.END_SERVER_TICK.register(server -> { boolean minute = server.getTickCount() % 1200 == 77, second = server.getTickCount() % 20 == 9; for (var p : server.getPlayerList().getPlayers()) { var w = WORK.get(p.getUUID()); if (w != null) work(p, w); if (minute) minute(p); else if (second) refresh(p); } });
    }
    private Aspetto() {}
}
