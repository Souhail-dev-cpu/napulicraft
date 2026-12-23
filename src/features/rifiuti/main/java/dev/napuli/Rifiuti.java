package dev.napuli;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;

/** The sorted waste of the city: which bag on which evening, bins along the walls, how dirty each neighbourhood is. */
final class Rifiuti {
    enum Kind {
        UMIDO("Umido", "umido", "avanzi, bucce, fondi di caffè, tovaglioli unti"), PLASTICA("Plastica e metalli", "plastica", "bottiglie, vaschette, lattine, buste"), CARTA("Carta e cartone", "carta", "giornali, scatole, cartone della pizza pulito"), VETRO("Vetro", "vetro", "bottiglie e barattoli, senza tappo"), RESTO("Indifferenziato", "resto", "piatti rotti, spugne, lettiera, scontrini");
        final String label, id, what; Kind(String label, String id, String what) { this.label = label; this.id = id; this.what = what; }
    }
    /** from Monday to Sunday */
    private static final Kind[] WEEK = {Kind.UMIDO, Kind.PLASTICA, Kind.UMIDO, Kind.CARTA, Kind.VETRO, Kind.UMIDO, Kind.RESTO}; private static final String[] DAYS = {"Lunedì", "Martedì", "Mercoledì", "Giovedì", "Venerdì", "Sabato", "Domenica"};
    /** the bags go down between eight and eleven in the evening, then the lorry passes until two */
    static final long OPEN = 14000, CLOSE = 17000, LAST = 20000; static final int FINE = 50, DUMPED = 100, REFUND = 2;
    static int weekday(long day) { return Hud.FIRST_DAY.plusDays(day).getDayOfWeek().ordinal(); }
    static Kind kind(long day) { return WEEK[weekday(day)]; }
    static boolean open(long t) { return t >= OPEN && t < CLOSE; }
    static boolean strike(long day) { return Math.floorMod(day * 31 + 9, 23) == 0; }

    // ---------------------------------------------------------------- how dirty it is
    record Zone(long day, int dirt) { static final Codec<Zone> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(Zone::day), Codec.INT.fieldOf("dirt").forGetter(Zone::dirt)).apply(i, Zone::new)); }
    private static final AttachmentType<Map<String, Zone>> ZONES = AttachmentRegistry.<Map<String, Zone>>builder().persistent(Codec.unboundedMap(Codec.STRING, Zone.CODEC)).buildAndRegister(Napuli.id("pulizia"));
    static String zone(int x, int z) { return (x >> 8) + "_" + (z >> 8); }
    static int start(String zone) { return 18 + Math.floorMod(zone.hashCode() * 31, 38); }
    static int later(int dirt, long from, long to) { for (long d = Math.max(from, to - 40); d < to && dirt < 95; d++) dirt += strike(d) ? 14 : 4; return Math.clamp(dirt, 0, 95); }
    static int dirt(ServerLevel city, int x, int z) { var k = zone(x, z); var v = city.getAttachedOrElse(ZONES, Map.of()).get(k); return v == null ? start(k) : later(v.dirt, v.day, NapoliBroadcast.day(city)); }
    static void dirt(ServerLevel city, int x, int z, int add) { int now = Math.clamp(dirt(city, x, z) + add, 0, 95); var all = new HashMap<>(city.getAttachedOrElse(ZONES, Map.of())); all.put(zone(x, z), new Zone(NapoliBroadcast.day(city), now)); city.setAttached(ZONES, Map.copyOf(all)); }
    static String looks(int dirt) { return dirt < 12 ? "uno specchio" : dirt < 30 ? "pulita" : dirt < 50 ? "così così" : dirt < 70 ? "sporca" : "uno schifo"; }

    // ---------------------------------------------------------------- the bins
    /** the height is in the file: reading it from the map would load the whole city at the start */
    record Bin(int i, int x, int z, int yaw, int ground, int road) { Vec3 at() { return new Vec3(x + .5, RealNaplesGenerator.SEA + ground + 1, z + .5); } Vec3 front(double d) { var f = Vec3.directionFromRotation(0, yaw); return CityScenes.on(x + .5 + f.x * d, z + .5 + f.z * d); } }
    /** for every stretch of street the places where the row could stand */
    static final List<List<Bin>> PLACES = read(); static final double STEP = .72;
    private static List<List<Bin>> read() {
        try (var in = new InputStreamReader(Rifiuti.class.getResourceAsStream("/data/napuli/bidoni.json"), StandardCharsets.UTF_8)) { var l = new ArrayList<List<Bin>>(); for (var place : JsonParser.parseReader(in).getAsJsonArray()) { var some = new ArrayList<Bin>(); for (var e : place.getAsJsonArray()) { var a = e.getAsJsonArray(); some.add(new Bin(l.size(), a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt(), a.get(4).getAsInt())); } l.add(List.copyOf(some)); } return List.copyOf(l); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    private static final Map<Integer, Optional<Bin>> CHOSEN = new java.util.concurrent.ConcurrentHashMap<>();
    /** the one that is really there; null where every wall has a door */
    static Bin chosen(int i) { return CHOSEN.computeIfAbsent(i, k -> PLACES.get(k).stream().filter(Rifiuti::clear).findFirst()).orElse(null); }
    /** no front door, shop or ground-floor home behind them: the doors of the houses are known only to the drawing of the fronts */
    static boolean clear(Bin b) {
        var map = RealMap.get(); int nx = b.yaw == -90 ? 1 : b.yaw == 90 ? -1 : 0, nz = b.yaw == 0 ? 1 : b.yaw == 180 ? -1 : 0; var f = RealFacades.nearest(map, b.x - nx, b.z - nz, nx, nz); if (f == null) return true; float s = (b.x + .5f - f.x) * f.dx + (b.z + .5f - f.z) * f.dz;
        for (int i = 0; i < f.kind.length; i++) if (Math.abs(f.at[i] - s) < f.half[i] + 2) return false; var house = map.building(b.x - nx, b.z - nz); if (house == null) return true; var look = RealFacades.look(house, f.id, f.x, f.z);
        for (int i = 0; i < f.bays; i++) { int g = RealFacades.ground(map, f, house, look, i, 999); if (g != RealFacades.NONE && g != RealFacades.GRATE && Math.abs(f.centre(i) - s) < RealFacades.groundHalf(g) + 1.9f) return false; } return true; }
    static Bin nearest(double x, double z) { return PLACES.stream().map(List::getFirst).sorted(Comparator.comparingDouble(b -> Math.hypot(b.x + .5 - x, b.z + .5 - z))).map(b -> chosen(b.i)).filter(Objects::nonNull).limit(4).min(Comparator.comparingDouble(b -> Math.hypot(b.x + .5 - x, b.z + .5 - z))).orElseThrow(); }
    /** the row from the left of who looks at it: wet, plastic, paper, glass, the rest */
    static Kind bin(Bin b, Vec3 eye, Vec3 look) {
        var f = Vec3.directionFromRotation(0, b.yaw); var right = new Vec3(f.z, 0, -f.x); var from = eye.subtract(b.at()); double d = from.dot(f), v = look.dot(f), side = from.dot(right); if (v < -.05) side += look.dot(right) * Math.min(4, (d - .3) / -v);
        return Kind.values()[Math.clamp((int) Math.floor(side / STEP + 2.5), 0, 4)];
    }
    static Vec3 lid(Bin b, Kind k, double out) { var f = Vec3.directionFromRotation(0, b.yaw); double s = (k.ordinal() - 2) * STEP; return CityScenes.on(b.x + .5 + f.x * out + f.z * s, b.z + .5 + f.z * out - f.x * s); }

    static final class Station extends NeighbourGroup {
        final Bin bin; final List<net.minecraft.world.entity.Display.ItemDisplay> bags = new ArrayList<>(); private int wanted; private NapoliResident neighbour;
        private static final String[] SAY = {"Scusate, ma ogge è 'o vrito o 'a carta?", "Io 'o cartone d' 'a pizza 'o metto cu 'a carta, ma sulo si è pulito.", "'E pannuline addó vanno? Int' 'o resto?", "Doppo 'e vinte, doppo 'e vinte! Primma fanno 'a multa.", "Si 'a facessimo tutte quante, 'sta via fosse 'nu salotto."};
        Station(ServerLevel city, Bin b) { super(city, BlockPos.containing(b.at())); bin = b; CityScenes.prop(this, "bidoni_differenziata", b.at(), b.yaw); fill(); }
        /** how many bags stand in front at this hour */
        int due() { long t = NapoliBroadcast.time(level), day = NapoliBroadcast.day(level); int dirt = dirt(level, bin.x, bin.z), old = strike(day) || strike(day - 1) ? 5 : dirt > 60 ? 2 : 0; if (t >= OPEN && t < LAST && !Raccolta.done(bin.i, day)) return Math.min(8, old + 2 + (int) ((Math.min(t, CLOSE) - OPEN) / 700)); return old; }
        void fill() {
            wanted = due(); var dice = new Random(bin.i * 977L + NapoliBroadcast.day(level)); var today = kind(NapoliBroadcast.day(level)); while (bags.size() > wanted) { var d = bags.removeLast(); props.remove(d); d.discard(); }
            for (int k = 0; k < wanted; k++) { double side = (k % 2 == 0 ? -1 : 1) * (2.15 + (k / 2 % 2) * .62) + dice.nextDouble() * .1, out = .1 + k / 4 * .55 + dice.nextDouble() * .15; int yaw = dice.nextInt(360); if (k < bags.size()) continue; var f = Vec3.directionFromRotation(0, bin.yaw); var at = CityScenes.on(bin.x + .5 + f.x * out + f.z * side, bin.z + .5 + f.z * out - f.x * side); boolean wall = RealMap.get().buildingId(Mth.floor(at.x), Mth.floor(at.z)) != 0; if (wall) at = CityScenes.on(bin.x + .5 + f.x * (.95 + out * .3) + f.z * side * .5, bin.z + .5 + f.z * (.95 + out * .3) - f.x * side * .5); bags.add(CityScenes.prop(this, "sacco_" + (k < 2 && wanted > 5 ? Kind.RESTO : today).id, at, yaw)); }
        }
        @Override void tick() {
            super.tick(); if (age % 100 == 50 && !Raccolta.at(bin.i)) fill(); boolean hour = open(NapoliBroadcast.time(level)) && bin.i % 2 == 0;
            if (hour && neighbour == null) { var at = bin.front(2.1); var b = lid(bin, kind(NapoliBroadcast.day(level)), 0); neighbour = CityScenes.person(this, at, CityScenes.yaw(b.x - at.x, b.z - at.z), bin.i * 7 + 3, "Vicino di casa", SAY[bin.i / 2 % SAY.length]); neighbour.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, bag(kind(NapoliBroadcast.day(level)))); } else if (!hour && neighbour != null) { people.remove(neighbour); neighbour.discard(); neighbour = null; }
            if (neighbour != null && age % 420 == 200) say(0, SAY[level.getRandom().nextInt(SAY.length)], CityGestures.Gesture.SHOUT);
        }
        /** the men of the lorry take one away */
        boolean take() { if (bags.isEmpty()) return false; var d = bags.removeLast(); props.remove(d); d.discard(); return true; }
    }
    static Station station(int i) { return CityScenes.open("bidoni_" + i) instanceof Station s ? s : null; }

    // ---------------------------------------------------------------- what is thrown away at home
    record House(long day, List<Integer> piles) { static final Codec<House> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("day").forGetter(House::day), Codec.INT.listOf().fieldOf("piles").forGetter(House::piles)).apply(i, House::new)); static final House NEW = new House(-1, List.of(1, 1, 0, 0, 1)); int total() { return piles.stream().mapToInt(n -> n).sum(); }
        House at(long today) { if (day < 0) return new House(today, piles); var l = new ArrayList<>(piles); for (long d = Math.max(day, today - 12); d < today; d++) for (int k = 0; k < 5; k++) if (k == 0 || Math.floorMod(d + k, 3) == 0) l.set(k, Math.min(4, l.get(k) + 1)); return new House(today, List.copyOf(l)); }
        House less(int k) { var l = new ArrayList<>(piles); l.set(k, Math.max(0, l.get(k) - 1)); return new House(day, List.copyOf(l)); } }
    private static final AttachmentType<House> HOUSE = AttachmentRegistry.<House>builder().persistent(House.CODEC).copyOnDeath().buildAndRegister(Napuli.id("spazzatura_casa"));
    static House house(ServerPlayer p) { return p.getAttachedOrElse(HOUSE, House.NEW).at(NapoliBroadcast.day(p.level())); }
    static boolean home(ServerPlayer p) { var h = CityLivingHomes.at(p.blockPosition()); return StarterHomes.inside(p, p.blockPosition()) || h != null && Coniuge.mine(p, h); }

    static Item BROOM, BAG; static Holder<SoundEvent> PRESS;
    /** a bag that remembers what is in it; swept = filled by a sweeper on duty */
    static ItemStack bag(Kind k) { return bag(k, false); }
    static ItemStack bag(Kind k, boolean swept) { var s = new ItemStack(BAG); var tag = new CompoundTag(); tag.putInt("rifiuto", k.ordinal()); tag.putBoolean("spazzato", swept); s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag)); s.set(DataComponents.CUSTOM_NAME, Component.literal(swept ? "Sacco dello spazzino" : "Sacchetto · " + k.label).withStyle(x -> x.withItalic(false))); return s; }
    static Kind kind(ItemStack s) { var t = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag(); return Kind.values()[Math.clamp(t.getIntOr("rifiuto", 4), 0, 4)]; }
    static boolean swept(ItemStack s) { return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getBooleanOr("spazzato", false); }

    /** null when everything is right */
    static String wrong(Kind bag, Kind bin, long day, long time) { return bag != bin ? "«" + bag.label + "» nel bidone sbagliato (" + bin.label.toLowerCase(Locale.ROOT) + ")" : bag != kind(day) ? "stasera si butta " + kind(day).label.toLowerCase(Locale.ROOT) + ", non " + bag.label.toLowerCase(Locale.ROOT) : !open(time) ? "sacchetto fuori orario: si butta dalle 20 alle 23" : null; }
    static void throwAway(ServerPlayer p, ItemStack held) {
        var city = p.level(); var b = nearest(p.getX(), p.getZ()); long day = NapoliBroadcast.day(city); var k = kind(held); boolean near = station(b.i) != null && b.at().distanceTo(p.position()) < 4.2;
        if (!near) { if (!p.isSecondaryUseActive()) { p.sendOverlayMessage(Component.literal("I bidoni più vicini: " + DailyLife.away(p.blockPosition(), BlockPos.containing(b.at())) + " (/rifiuti)")); return; } held.shrink(1); dirt(city, p.getBlockX(), p.getBlockZ(), 6); Netturbino.dump(city, p.position(), k); seen(p, "abbandono di rifiuti", DUMPED, .5f); return; }
        var into = bin(b, p.getEyePosition(), p.getLookAngle()); boolean swept = swept(held); held.shrink(1); var at = lid(b, into, .3); p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true); city.playSound(null, at.x, at.y + 1, at.z, SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("block.barrel.close")), net.minecraft.sounds.SoundSource.BLOCKS, .8f, .8f); city.playSound(null, at.x, at.y + 1, at.z, SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace(k == Kind.VETRO ? "block.glass.break" : "block.wool.place")), net.minecraft.sounds.SoundSource.BLOCKS, .9f, .8f);
        if (swept) { if (into == Kind.RESTO) Netturbino.emptied(p); else { NapoliNotice.show(p, DailyLife.line("Il sacco dello spazzino va nell'indifferenziato, l'ultimo a destra.")); NapoliKitchen.give(p, bag(Kind.RESTO, true)); } return; }
        var wrong = wrong(k, into, day, NapoliBroadcast.time(city)); if (wrong == null) { dirt(city, b.x, b.z, -2); NapoliStreet.credit(p, REFUND, "waste", "Sconto sulla tassa dei rifiuti"); p.sendOverlayMessage(Component.literal("Conferito: " + into.label + " · sconto TARI " + REFUND + " €")); } else { dirt(city, b.x, b.z, 3); seen(p, wrong, FINE, .4f); }
    }
    private static void seen(ServerPlayer p, String what, int fine, float chance) { if (p.getRandom().nextFloat() < chance) { SpeedCameras.ticket(p, "Rifiuti, " + what, fine); NapoliNotice.show(p, DailyLife.line("Il vigile ambientale ti ha visto: " + what + ".")); } else NapoliNotice.show(p, DailyLife.line(Character.toUpperCase(what.charAt(0)) + what.substring(1) + ". Stavolta non ti ha visto nessuno.")); }

    static final class Bag extends Item { Bag(Properties p) { super(p); }
        @Override public net.minecraft.world.InteractionResult use(net.minecraft.world.level.Level l, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) { if (player instanceof ServerPlayer p && CityCompanion.inCity(p)) throwAway(p, p.getItemInHand(hand)); return net.minecraft.world.InteractionResult.SUCCESS; } }

    // ---------------------------------------------------------------- the page
    private static CompanionBoard.Entry row(String a, String b, String c) { return new CompanionBoard.Entry(a, b, c); }
    static int page(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city")); var city = p.level(); long day = NapoliBroadcast.day(city), t = NapoliBroadcast.time(city); var today = kind(day); var rows = new ArrayList<CompanionBoard.Entry>(); int dirt = dirt(city, p.getBlockX(), p.getBlockZ());
        rows.add(row("Stasera: " + today.label, strike(day) ? "Sciopero: il camion oggi non passa" : "Dalle 20 alle 23 · " + today.what, "")); var b = nearest(p.getX(), p.getZ()); rows.add(row("Bidoni più vicini", DailyLife.away(p.blockPosition(), BlockPos.containing(b.at())) + " · da sinistra: umido, plastica, carta, vetro, resto", "rifiuti bidoni"));
        if (home(p)) { var h = house(p); for (var k : Kind.values()) if (h.piles.get(k.ordinal()) > 0) rows.add(row("Prendi: " + k.label + " · " + h.piles.get(k.ordinal()), k == today ? "È la sera giusta" : "Va buttato " + when(day, k), "rifiuti prendi" + k.ordinal())); if (h.total() == 0) rows.add(row("In casa è tutto pulito", "Niente da buttare", "")); } else rows.add(row("La spazzatura di casa", "Prendi i sacchetti da casa tua, da questa pagina: ne hai " + house(p).total(), ""));
        rows.add(row("Questa zona è " + looks(dirt), "Sporco " + dirt + " su 100. Cala se si spazza e quando passa il camion", "")); rows.add(row(Netturbino.on(p) ? "Finisci il turno da netturbino" : "Lavora da netturbino", Netturbino.status(p), Netturbino.on(p) ? "rifiuti fine" : "rifiuti turno")); rows.add(row("Il calendario", "Un giorno per ogni materiale", "rifiuti calendario")); return CityCompanion.show(p, "rifiuti", "Rifiuti e differenziata", rows);
    }
    static String when(long day, Kind k) { for (int i = 1; i < 8; i++) if (kind(day + i) == k) return i == 1 ? "domani sera" : DAYS[weekday(day + i)].toLowerCase(Locale.ROOT); return ""; }
    private static int calendar(ServerPlayer p) { var rows = new ArrayList<CompanionBoard.Entry>(); int now = weekday(NapoliBroadcast.day(p.level())); for (int i = 0; i < 7; i++) rows.add(row(DAYS[i] + ": " + WEEK[i].label + (i == now ? " · oggi" : ""), WEEK[i].what, "")); return CityCompanion.show(p, "rifiuti_calendario", "Il calendario della differenziata", rows); }
    static int act(ServerPlayer p, String what) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city")); if (what.startsWith("prendi") && what.length() == 7) { int k = Math.clamp(what.charAt(6) - '0', 0, 4); var h = house(p); if (!home(p) || h.piles.get(k) == 0) return page(p); p.setAttached(HOUSE, h.less(k)); NapoliKitchen.give(p, bag(Kind.values()[k])); return page(p); }
        return switch (what) { case "bidoni" -> { var b = nearest(p.getX(), p.getZ()); CityCompanion.pin(p, new CityCompanion.Goal("bidoni", BlockPos.containing(b.front(1.5)), Component.literal("Bidoni della differenziata"))); yield 1; } case "calendario" -> calendar(p); case "turno" -> Netturbino.start(p); case "fine" -> Netturbino.stop(p, true); default -> page(p); };
    }
    private static long told = -1;
    static void register() {
        BROOM = DailyLife.item("ramazza", Netturbino.Broom::new, new Item.Properties().stacksTo(1)); BAG = DailyLife.item("sacchetto", Bag::new, new Item.Properties().stacksTo(8)); PRESS = Nozze.sound("citta.pressa");
        CityScenes.add(() -> { var l = new ArrayList<CityScenes.Spot>(); for (var place : PLACES) { var b = place.getFirst(); l.add(new CityScenes.Spot("bidoni_" + b.i, b.at(), 76, c -> chosen(b.i) != null, c -> new Station(c, chosen(b.i)))); } return l; }); Netturbino.register(); Raccolta.register();
        ServerTickEvents.END_SERVER_TICK.register(s -> { if (s.getTickCount() % 200 != 70) return; var city = s.getLevel(NapoliMap.LEVEL); if (city == null || city.players().isEmpty()) return; long day = NapoliBroadcast.day(city); if (told == day) return; told = day; if (strike(day)) CityPress.report(city, "Città", DailyLife.ground(0, 0), "Sciopero della nettezza urbana: stanotte i sacchetti restano per strada"); for (var p : city.players()) { var h = house(p); p.setAttached(HOUSE, h); if (h.total() > 11 && StarterHomes.home(p) != null) NapoliNotice.show(p, DailyLife.line("In casa ci sono " + h.total() + " sacchetti da buttare: /rifiuti.")); } });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> told = -1);
        CommandRegistrationCallback.EVENT.register((d, r, e) -> { d.register(Commands.literal("rifiuti").executes(c -> page(c.getSource().getPlayerOrException())).then(Commands.argument("cosa", StringArgument.word()).executes(c -> act(c.getSource().getPlayerOrException(), StringArgument.getString(c, "cosa"))))); d.register(Commands.literal("netturbino").executes(c -> act(c.getSource().getPlayerOrException(), Netturbino.on(c.getSource().getPlayerOrException()) ? "fine" : "turno"))); });
    }
    private Rifiuti() {}
}
