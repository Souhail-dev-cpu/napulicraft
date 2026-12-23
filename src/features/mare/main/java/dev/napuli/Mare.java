package dev.napuli;

import com.google.gson.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The beaches of the city: sunbeds under the brolly, sun on the skin, boats for hire, and somebody who pulls out whoever drinks. */
final class Mare {
    record Beach(String id, String name, int entry, int brolly, Vec3 look, Vec3 at, List<double[]> spots, Vec3 desk, Vec3 tower, List<Vec3> cabins, List<Vec3> boats) {
        int bed() { return entry + brolly; } float yaw() { return CityScenes.yaw(look.x, look.z); }
        Vec3 bed(int i, int side) { var s = spots.get(i); return CityScenes.on(s[0] + look.z * .62 * side, s[1] - look.x * .62 * side); }
    }
    static final int PEDALO = 12, GOZZO = 35, HIRE = 12000;
    static Item CREAM; private static List<Beach> beaches;
    static List<Beach> beaches() {
        if (beaches == null) {
            var all = new ArrayList<Beach>();
            try (var in = new InputStreamReader(Mare.class.getResourceAsStream("/data/napuli/lidi.json"), StandardCharsets.UTF_8)) {
                for (var e : JsonParser.parseReader(in).getAsJsonArray()) { var o = e.getAsJsonObject(); var spots = new ArrayList<double[]>(); for (var s : o.getAsJsonArray("spots")) spots.add(new double[] {s.getAsJsonArray().get(0).getAsDouble(), s.getAsJsonArray().get(1).getAsDouble(), s.getAsJsonArray().get(2).getAsDouble()});
                    all.add(new Beach(o.get("id").getAsString(), o.get("name").getAsString(), o.get("entry").getAsInt(), o.get("brolly").getAsInt(), new Vec3(n(o, "look", 0), 0, n(o, "look", 1)), CityScenes.on(n(o, "at", 0), n(o, "at", 1)), spots, CityScenes.on(n(o, "desk", 0), n(o, "desk", 1)), CityScenes.on(n(o, "tower", 0), n(o, "tower", 1)), list(o, "cabins", true), list(o, "boats", false))); }
            } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
            beaches = List.copyOf(all);
        }
        return beaches;
    }
    private static double n(JsonObject o, String k, int i) { return o.getAsJsonArray(k).get(i).getAsDouble(); }
    private static List<Vec3> list(JsonObject o, String k, boolean ground) { var l = new ArrayList<Vec3>(); for (var e : o.getAsJsonArray(k)) { var a = e.getAsJsonArray(); double x = a.get(0).getAsDouble(), z = a.get(1).getAsDouble(); l.add(ground ? CityScenes.on(x, z) : new Vec3(x, 62.9, z)); } return l; }
    static Beach nearest(ServerPlayer p) { return beaches().stream().min(Comparator.comparingDouble(b -> b.at.distanceToSqr(p.position()))).orElseThrow(); }
    static Beach here(ServerPlayer p) { var b = nearest(p); return b.at.distanceTo(p.position()) < 75 ? b : null; }

    // ---------------------------------------------------------------- the weather that counts on a beach
    /** the sea keeps the warmth of the summer until November and is coldest in February */
    private static final double[] SEA = {14.4, 13.8, 14.1, 15.6, 18.8, 22.6, 25.4, 26.4, 24.6, 21.6, 18.4, 15.9};
    static double sea(java.time.LocalDate d) { int m = d.getMonthValue() - 1; double f = (d.getDayOfMonth() - 15) / 30.; int o = f < 0 ? (m + 11) % 12 : (m + 1) % 12; return SEA[m] + (SEA[o] - SEA[m]) * Math.abs(f); }
    static int air(ServerLevel city) { return CityWeather.degrees(city.getSeed(), NapoliBroadcast.day(city), NapoliBroadcast.time(city)); }
    static boolean bad(ServerLevel city) { return city.isRaining() || city.isThundering(); }
    static boolean open(ServerLevel city) { long t = NapoliBroadcast.time(city); return t > 1800 && t < 13200 && !bad(city); }
    /** 0 in the dark or in the rain, 1 at noon in July */
    static float sun(long time, int degrees, boolean bad, boolean cloudy) { if (bad || time < 900 || time > 12600) return 0; double high = Math.sin(Math.PI * (time - 900) / 11700.); return (float) (high * Math.clamp((degrees - 2) / 27., .25, 1) * (cloudy ? .45 : 1)); }

    // ---------------------------------------------------------------- on the sand
    static final class Lido extends NeighbourGroup {
        final Beach b; final boolean open; private final Set<Integer> taken = new HashSet<>(); private int rescued = -9999;
        private static final String[] TALK = {"Mettiteve 'a crema, ca 'o sole è malamente!", "Cocco bello! Cocco frisco!", "Peppì, nun t'alluntanà!", "Doie ore doppo magnato, po' te faje 'o bagno.", "Ma 'a vulite abbassà 'sta radio?", "Che bella jurnata, me pare austo.", "Chi tene 'o ppane c' 'a parmigiana?"};
        Lido(ServerLevel city, Beach b) {
            super(city, BlockPos.containing(b.at)); this.b = b; open = open(city); float sea = b.yaw(); String[] c = {"blu", "giallo", "rosso", "verde"}; int col = Math.floorMod(b.id.hashCode(), 4), warm = air(city), people = !open ? 0 : warm > 25 ? 15 : warm > 19 ? 10 : warm > 13 ? 6 : 3;
            for (int i = 0; i < b.spots.size(); i++) {
                var s = b.spots.get(i); int k = b.entry > 0 ? col + (int) s[2] % 2 : col + i; CityScenes.prop(this, open ? "ombrellone_" + c[k & 3] : "ombrellone_chiuso", CityScenes.on(s[0], s[1]), sea);
                if (open) for (int side = -1; side <= 1; side += 2) CityScenes.prop(this, "lettino_" + c[k & 3], b.bed(i, side), sea);
                if (i * 7 % b.spots.size() < people && open) { int side = i % 2 * 2 - 1; var bed = b.bed(i, side); taken.add(i * 2 + (side + 1) / 2); var n = CityScenes.person(this, bed, sea, i * 29 + b.id.hashCode() % 40, "Bagnante", TALK[i % TALK.length]); recline(n, bed, sea); }
            }
            if (open) {
                CityScenes.prop(this, "torretta_bagnino", b.tower, sea); var side = CityScenes.on(b.tower.x + b.look.z * 1.5, b.tower.z - b.look.x * 1.5); var guard = CityScenes.person(this, side, sea, 11, "Salvatore, il bagnino", "Uocchio 'a bandiera: si è rossa nun se trase a mare."); guard.talk = p -> NpcSpeech.say(p, guard, Component.literal(water(city)));
                CityScenes.prop(this, "ombrellone_" + c[col & 3], CityScenes.on(b.desk.x + 1.1, b.desk.z), sea); var desk = CityScenes.person(this, b.desk, sea, 36, b.entry > 0 ? "Donna Assunta" : "Gegè dei lettini", b.entry > 0 ? "Buongiorno! Ingresso, lettino e doccia calda." : "'A spiaggia è 'e tutte quante, 'o lettino è d' 'o mio."); desk.talk = p -> menu(p);
                for (int i = 0; i < b.boats.size(); i++) { var d = CityScenes.prop(this, i == 2 ? "gozzo_azzurro" : i == 0 ? "pedalo_rosso" : "pedalo_blu", b.boats.get(i).add(0, .24, 0), sea); d.setViewRange(1.6f); }
            }
            for (int i = 0; i < b.cabins.size(); i++) CityScenes.prop(this, new String[] {"cabina_blu", "cabina_gialla", "cabina_rossa"}[i % 3], b.cabins.get(i), sea);
        }
        static void recline(net.minecraft.world.entity.LivingEntity n, Vec3 bed, float yaw) { double a = Math.toRadians(yaw); Sdraiati.lie(n, new Vec3(bed.x + Math.sin(a) * .12, bed.y + .40, bed.z - Math.cos(a) * .12), yaw, 1.0f); }
        @Override void tick() {
            super.tick(); if (age % 40 == 7 && open != open(level)) { CityScenes.close("mare_" + b.id); return; } if (!open || people.isEmpty()) return;
            if (age % 340 == 60) say(level.getRandom().nextInt(people.size()), TALK[level.getRandom().nextInt(TALK.length)], CityGestures.Gesture.WAVE);
            if (age % 10 == 0 && age - rescued > 600) for (var p : level.players()) if (p.isInWater() && p.getAirSupply() <= 0 && p.position().distanceToSqr(b.tower) < 90 * 90) { rescued = age; var to = CityScenes.on(b.tower.x, b.tower.z); p.teleportTo(level, to.x, to.y, to.z, Set.of(), b.yaw() + 180, 0, true); p.setAirSupply(p.getMaxAirSupply()); p.setHealth(Math.max(p.getHealth(), 6)); say(people.size() - 2, "Respira! Respira! E la prossima volta 'a ciambella!", CityGestures.Gesture.SHOUT); NapoliNotice.show(p, DailyLife.line("Il bagnino ti ha tirato fuori dall'acqua.")); CityPress.report(level, "Cronaca", at, "Salvataggio a " + b.name + ": il bagnino riporta a riva un bagnante."); }
        }
    }
    static String water(ServerLevel city) { double t = sea(Feste.date(city)); return (t < 17 ? "Acqua fredda: " : t < 22 ? "Acqua fresca: " : "Acqua 'na meraviglia: ") + Math.round(t) + " gradi. " + (t < 17 ? "Doie bracciate e ascite, ca ve pigliate 'o catarro." : "Bandiera bianca, stateve accorte."); }

    // ---------------------------------------------------------------- the sunbed and what the sun does
    private record Lying(Vec3 at, boolean paid) {} private static final Map<UUID, Lying> LYING = new HashMap<>(); private static final Map<UUID, Long> PAID = new HashMap<>();
    static boolean paid(ServerPlayer p) { return PAID.getOrDefault(p.getUUID(), -1L) == NapoliBroadcast.day(p.level()); }
    static int menu(ServerPlayer p) {
        if (!CityCompanion.inCity(p)) return CityCompanion.fail(p, CityText.t("error.city")); var b = here(p); var rows = new ArrayList<CompanionBoard.Entry>(); var city = p.level(); int s = Math.round(sun(NapoliBroadcast.time(city), air(city), bad(city), CityWeather.now(city) == CityWeather.Sky.NUVOLOSO) * 100);
        rows.add(new CompanionBoard.Entry(b == null ? "Le spiagge di Napoli" : b.name, "Aria " + air(city) + "°, mare " + Math.round(sea(Feste.date(city))) + "°, sole " + s + "% · " + Aspetto.skin(p), ""));
        if (b != null && open(city)) {
            rows.add(new CompanionBoard.Entry(paid(p) ? "Il tuo lettino è pagato fino a stasera" : "Ombrellone e lettino · " + b.bed() + " €", paid(p) ? "Clicca su un lettino libero, oppure qui per andare al tuo" : b.entry > 0 ? "Ingresso, ombrellone, lettino e doccia, per tutto il giorno" : "La spiaggia è libera: paghi solo se vuoi il lettino", "mare lettino"));
            rows.add(new CompanionBoard.Entry("Stenditi sulla sabbia", b.entry > 0 ? "Qui si paga l'ingresso: solo col lettino" : "Gratis, col telo", b.entry > 0 ? "" : "mare sabbia"));
            rows.add(new CompanionBoard.Entry("Pedalò · " + PEDALO + " €", "Dieci minuti in due, si pedala e si dimagrisce", "mare noleggio pedalo")); rows.add(new CompanionBoard.Entry("Gozzo a motore · " + GOZZO + " €", "Dieci minuti in quattro, fino a dove vuoi", "mare noleggio gozzo"));
            rows.add(new CompanionBoard.Entry("Crema solare · 6 €", "Ti abbronzi più piano ma non ti bruci", "mare crema"));
        } else if (b != null) rows.add(new CompanionBoard.Entry("Adesso è chiuso", "Aperto dalle 7:50 alle 19:10, se non piove", ""));
        for (var x : beaches().stream().sorted(Comparator.comparingDouble(x -> x.at.distanceToSqr(p.position()))).toList()) if (x != b) rows.add(new CompanionBoard.Entry(x.name, (x.entry > 0 ? "Lido, " + x.bed() + " €" : "Spiaggia libera") + " · " + DailyLife.away(p.blockPosition(), BlockPos.containing(x.at)), "mare vai " + x.id));
        rows.add(new CompanionBoard.Entry("Tuffi", "Il tuo migliore: " + String.format(Locale.ITALY, "%.1f", p.getAttachedOrElse(Tuffi.BEST, 0f)) + " su 10 · testa in giù per il tuffo di testa, girati in aria, accovacciati per la bomba", "mare vai tuffi"));
        return CityCompanion.show(p, "mare", "Mare · in tasca " + NapoliStreet.cash(p) + " €", rows);
    }
    private static boolean pay(ServerPlayer p, int euro, String what) { if (NapoliStreet.cash(p) < euro) { CityCompanion.fail(p, DailyLife.line("Ti servono " + euro + " €.")); return false; } NapoliStreet.credit(p, -euro, "beach", what); return true; }
    static void lie(ServerPlayer p, Vec3 at, float yaw) { if (p.isPassenger()) p.stopRiding(); Lido.recline(p, at, yaw); if (p.isPassenger()) { LYING.put(p.getUUID(), new Lying(at, true)); p.connection.teleport(p.getX(), p.getY(), p.getZ(), yaw, 0); p.sendOverlayMessage(Component.literal("Ti stai rilassando al sole · accovacciati per alzarti")); } }
    static int bed(ServerPlayer p, int wanted) {
        var b = here(p); if (b == null || !open(p.level())) return CityCompanion.fail(p, DailyLife.line("Il lido è chiuso.")); if (!paid(p)) { if (!pay(p, b.bed(), b.name)) return 0; PAID.put(p.getUUID(), NapoliBroadcast.day(p.level())); }
        if (!(CityScenes.open("mare_" + b.id) instanceof Lido l)) return 0; int best = -1; double d = 1e9; for (int i = 0; i < b.spots.size() * 2; i++) { if (l.taken.contains(i)) continue; double q = b.bed(i / 2, i % 2 * 2 - 1).distanceToSqr(p.position()); if (wanted == i || wanted < 0 && q < d) { best = i; d = q; if (wanted == i) break; } }
        if (best < 0) return CityCompanion.fail(p, DailyLife.line("Quel lettino è occupato.")); lie(p, b.bed(best / 2, best % 2 * 2 - 1), b.yaw()); return 1;
    }
    private static int act(ServerPlayer p, String what, String arg) {
        var b = CityCompanion.inCity(p) ? here(p) : null; switch (what) {
            case "vai" -> { var t = arg.equals("tuffi") ? BlockPos.containing(beaches().stream().filter(x -> x.id.equals("marechiaro")).findFirst().orElseThrow().at) : beaches().stream().filter(x -> x.id.equals(arg)).map(x -> BlockPos.containing(x.desk)).findFirst().orElse(null); if (t == null) return 0; CityCompanion.pin(p, new CityCompanion.Goal("mare_" + arg, t, Component.literal(arg.equals("tuffi") ? "Tuffi a Marechiaro" : "Spiaggia"))); NapoliNotice.show(p, DailyLife.line("Segnato sul navigatore.")); return 1; }
            case "lettino" -> { return bed(p, -1); }
            case "sabbia" -> { if (b == null || b.entry > 0 || p.isInWater()) return CityCompanion.fail(p, DailyLife.line("Qui non ti puoi stendere.")); lie(p, p.position().subtract(0, .3, 0), b.yaw()); return 1; }
            case "crema" -> { if (b == null || !pay(p, 6, "Crema solare")) return 0; NapoliKitchen.give(p, new ItemStack(CREAM)); return menu(p); }
            case "noleggio" -> { if (b == null || !open(p.level())) return CityCompanion.fail(p, DailyLife.line("Le barche si noleggiano in spiaggia, di giorno.")); boolean pedal = arg.equals("pedalo"); if (hired(p) != null) return CityCompanion.fail(p, DailyLife.line("Hai già una barca a noleggio: prima riportala.")); if (!pay(p, pedal ? PEDALO : GOZZO, pedal ? "Pedalò" : "Gozzo")) return 0; launch(p, b, pedal); return 1; }
            default -> { return menu(p); }
        }
    }

    // ---------------------------------------------------------------- the boats
    private static final Map<UUID, UUID> HIRED = new HashMap<>();
    static Barca hired(ServerPlayer p) { var id = HIRED.get(p.getUUID()); return id != null && p.level().getEntity(id) instanceof Barca b && b.isAlive() ? b : null; }
    static Barca launch(ServerPlayer p, Beach b, boolean pedal) {
        var city = p.level(); var at = b.boats.get(pedal ? 1 : 2).add(b.look.scale(4)); var boat = (pedal ? Napuli.PEDALO : Napuli.GOZZO).create(city, EntitySpawnReason.EVENT); boat.kind((pedal ? 0 : 2) + city.getRandom().nextInt(2)); boat.snapTo(at.x, 63, at.z, b.yaw(), 0); boat.renter = p.getUUID(); boat.until = city.getGameTime() + HIRE; city.addFreshEntity(boat); HIRED.put(p.getUUID(), boat.getUUID()); if (p.isPassenger()) p.stopRiding(); p.teleportTo(city, at.x, 63.6, at.z, Set.of(), b.yaw(), 0, true); p.startRiding(boat, true, true);
        NapoliNotice.show(p, DailyLife.line((pedal ? "Pedalò" : "Gozzo") + " tuo per dieci minuti. Riportalo vicino alla spiaggia e cliccalo accovacciato, oppure scendi a riva.")); return boat;
    }
    /** brought back or time over; far from the beach the boatman has to come and fetch it, and that is paid */
    static void returned(ServerLevel city, Barca boat, ServerPlayer who, boolean asked) {
        double far = beaches().stream().mapToDouble(b -> b.boats.stream().mapToDouble(v -> Math.hypot(v.x - boat.getX(), v.z - boat.getZ())).min().orElse(1e9)).min().orElse(1e9); if (asked && far > 40) { CityCompanion.fail(who, DailyLife.line("Riportala vicino a una spiaggia: mancano " + Math.round(far) + " metri.")); return; }
        if (who != null) { HIRED.remove(who.getUUID()); if (who.getVehicle() == boat) { var b = nearest(who); var to = CityScenes.on(b.tower.x, b.tower.z); who.stopRiding(); who.teleportTo(city, to.x, to.y, to.z, Set.of(), b.yaw() + 180, 0, true); } if (far > 40) { NapoliStreet.credit(who, -Math.min(20, NapoliStreet.cash(who)), "beach", "Recupero barca"); NapoliNotice.show(who, DailyLife.line("Tempo scaduto al largo: ti hanno recuperato col gommone, 20 €.")); } else NapoliNotice.show(who, DailyLife.line("Barca restituita. Alla prossima!")); }
        boat.ejectPassengers(); boat.discard();
    }

    static final class Cream extends Item { Cream(Properties p) { super(p); } @Override public InteractionResult use(Level level, Player player, InteractionHand hand) { if (player instanceof ServerPlayer p) { Aspetto.cream(p); p.level().playSound(null, p.blockPosition(), SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("block.honey_block.place")), SoundSource.PLAYERS, .6f, 1.6f); p.sendOverlayMessage(Component.literal("Crema messa: protetto per mezza giornata")); p.getItemInHand(hand).hurtAndBreak(1, p, hand); } return InteractionResult.SUCCESS; } }
    private static void second(ServerPlayer p) {
        var city = p.level(); var l = LYING.get(p.getUUID()); if (l != null && !CityMovement.isSeat(p.getVehicle())) { LYING.remove(p.getUUID()); Sdraiati.up(p); l = null; }
        if (l != null) { float s = sun(NapoliBroadcast.time(city), air(city), bad(city), CityWeather.now(city) == CityWeather.Sky.NUVOLOSO); if (s > 0) Aspetto.sun(p, s); if (city.getGameTime() % 100 < 20 && p.getHealth() < p.getMaxHealth()) p.heal(.5f); }
        if (p.isInWater() && !p.isPassenger() && RealCoast.sea(p.getBlockX(), p.getBlockZ())) { double t = sea(Feste.date(city)); if (t < 19) Salute.chill(p, (float) (19 - t) * .16f); }
    }
    static void register() {
        CREAM = DailyLife.item("crema_solare", Cream::new, new Item.Properties().durability(5));
        CityScenes.add(() -> { var l = new ArrayList<CityScenes.Spot>(); for (var b : beaches()) l.add(new CityScenes.Spot("mare_" + b.id, b.at, 92, c -> true, c -> new Lido(c, b))); var m = beaches().stream().filter(b -> b.id.equals("marechiaro")).findFirst().orElseThrow(); l.add(new CityScenes.Spot("mare_tuffi", m.at, 70, Mare::open, c -> new Tuffi.Boys(c, CityScenes.on(m.at.x + m.look.z * 9, m.at.z - m.look.x * 9), m.at.add(m.look.scale(20))))); return l; });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer p) || player.isSecondaryUseActive() || !CityCompanion.inCity(p) || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS; var b = here(p); if (b == null || !(CityScenes.open("mare_" + b.id) instanceof Lido l) || !l.open) return InteractionResult.PASS;
            for (int i = 0; i < b.spots.size() * 2; i++) if (b.bed(i / 2, i % 2 * 2 - 1).distanceToSqr(hit.getLocation()) < .8) { if (paid(p)) bed(p, i); else menu(p); return InteractionResult.SUCCESS; } return InteractionResult.PASS;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> { boolean s = server.getTickCount() % 20 == 3; for (var p : server.getPlayerList().getPlayers()) if (p.isAlive() && CityCompanion.inCity(p)) { Tuffi.tick(p); if (s) second(p); } });
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("mare").executes(c -> menu(c.getSource().getPlayerOrException())).then(Commands.argument("cosa", net.minecraft.commands.arguments.StringArgument.word()).executes(c -> act(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.StringArgument.getString(c, "cosa"), "")).then(Commands.argument("quale", net.minecraft.commands.arguments.StringArgument.word()).executes(c -> act(c.getSource().getPlayerOrException(), net.minecraft.commands.arguments.StringArgument.getString(c, "cosa"), net.minecraft.commands.arguments.StringArgument.getString(c, "quale")))))));
    }
    private Mare() {}
}
