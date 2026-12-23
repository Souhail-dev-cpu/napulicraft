package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The papers of who drives: the licence with its twenty points, the insurance with its class, the car pound. */
public final class Patente {
    static final int THEORY_PRICE = 15, ROAD_PRICE = 40, COURSE_PRICE = 60, POINTS = 20, TOW_PRICE = 75, DOUBLE = 42, COVER = 30;
    record Papers(boolean theory, boolean car, int points, int rank, long cover, long crash, long stopped, boolean warned) {
        static final Papers NONE = new Papers(false, false, POINTS, 14, -1, -99, -1, false);
        static final Codec<Papers> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.BOOL.fieldOf("theory").forGetter(Papers::theory), Codec.BOOL.fieldOf("car").forGetter(Papers::car), Codec.INT.fieldOf("points").forGetter(Papers::points), Codec.INT.fieldOf("rank").forGetter(Papers::rank), Codec.LONG.fieldOf("cover").forGetter(Papers::cover), Codec.LONG.fieldOf("crash").forGetter(Papers::crash), Codec.LONG.fieldOf("stopped").forGetter(Papers::stopped), Codec.BOOL.fieldOf("warned").forGetter(Papers::warned)).apply(i, Papers::new));
        Papers passed(boolean t, boolean c, int p) { return new Papers(t, c, p, rank, cover, crash, stopped, warned); } Papers insured(int r, long until) { return new Papers(theory, car, points, r, until, crash, stopped, warned); } Papers crashed(long day) { return new Papers(theory, car, points, rank, cover, day, stopped, warned); } Papers seen(long day, boolean w) { return new Papers(theory, car, points, rank, cover, crash, day, w); }
    }
    static final AttachmentType<Papers> PAPERS = AttachmentRegistry.<Papers>builder().persistent(Papers.CODEC).copyOnDeath().buildAndRegister(Napuli.id("patente"));
    /** the car of the school: the sign on the roof, no owner's list, gone when the lesson is over */
    public static final AttachmentType<Boolean> SCHOOL = AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL.cast(), AttachmentSyncPredicate.all()).buildAndRegister(Napuli.id("scuola_guida"));
    record Towed(int id, float condition, float fuel, long day) { static final Codec<Towed> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Towed::id), Codec.FLOAT.fieldOf("condition").forGetter(Towed::condition), Codec.FLOAT.fieldOf("fuel").forGetter(Towed::fuel), Codec.LONG.fieldOf("day").forGetter(Towed::day)).apply(i, Towed::new)); }
    /** kept by the city, not by the player: the owner may be away when the truck comes */
    static final AttachmentType<Map<String, List<Towed>>> POUND = AttachmentRegistry.<Map<String, List<Towed>>>builder().persistent(Codec.unboundedMap(Codec.STRING, Towed.CODEC.listOf())).buildAndRegister(Napuli.id("deposito_auto"));

    static Papers of(ServerPlayer p) { return p.getAttachedOrElse(PAPERS, Papers.NONE); }
    static void set(ServerPlayer p, Papers x) { p.setAttached(PAPERS, x); }
    static long today(ServerPlayer p) { var city = p.level().getServer().getLevel(RealNaples.LEVEL); return NapoliBroadcast.day(city == null ? p.level() : city); }
    static boolean mayDrive(ServerPlayer p, Mob m) { var x = of(p); return m instanceof Motorino ? x.theory : x.car; }
    static boolean insured(ServerPlayer p) { return of(p).cover >= today(p); }
    /** euro for thirty days: the fourteenth class pays three times the first */
    static int premium(int rank) { return 18 + rank * 3; }

    static void theory(ServerPlayer p, boolean ok) { var x = of(p); if (ok) { set(p, x.passed(true, x.car, Math.max(1, x.points <= 0 ? POINTS : x.points))); p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, .6f, 1.2f); NapoliNotice.show(p, DailyLife.line("Teoria superata! Il motorino lo puoi già portare; per la macchina manca la guida.")); } else NapoliNotice.show(p, DailyLife.line("Bocciato alla teoria. Ripassa e riprova.")); }
    static void lose(ServerPlayer p, int points, String why) {
        var x = of(p); if (!x.theory && !x.car || points <= 0) return; int left = Math.max(0, x.points - points); set(p, left == 0 ? x.passed(false, false, 0) : x.passed(x.theory, x.car, left));
        NapoliNotice.show(p, DailyLife.line(left == 0 ? "Punti finiti: patente ritirata. Si ricomincia dalla scuola guida." : "−" + points + " punti: " + why + ". Te ne restano " + left + "."));
    }
    /** what the law takes for the speed: three points from ten over, six from forty over */
    static int points(int over) { return over <= 10 ? 0 : over <= 40 ? 3 : over <= 60 ? 6 : 10; }

    // ---------------------------------------------------------------- "Patente e libretto"
    private static final Map<UUID, Long> HELMET = new HashMap<>();
    private static NapoliResident officer(ServerPlayer p, ServerLevel city, double reach) { for (var n : Carabinieri.carabinieri(city, p.blockPosition(), reach)) if (n.hasLineOfSight(p)) return n; return null; }
    static void helmet(ServerPlayer p, ServerLevel city) { long day = today(p); if (Objects.equals(HELMET.get(p.getUUID()), day)) return; var n = officer(p, city, 18); if (n == null) return; HELMET.put(p.getUUID(), day); NpcSpeech.say(p, n, Component.literal("Giuvino', 'o casco! Pure ncopp' 'o monopattino!")); SpeedCameras.ticket(p, "Monopattino senza casco", 50); }
    static void check(ServerPlayer p, ServerLevel city) {
        if (!(p.getVehicle() instanceof Mob m) || m.getControllingPassenger() != p || !VehicleMechanics.supported(m) || !Fuel.own(m) || m.hasAttached(SCHOOL)) return; var x = of(p); long day = today(p); if (x.stopped == day) return; var n = officer(p, city, 14); if (n == null || p.getRandom().nextInt(3) != 0) return; control(p, m, n);
    }
    static void control(ServerPlayer p, Mob m, NapoliResident n) {
        var x = of(p); long day = today(p); boolean licence = mayDrive(p, m), cover = insured(p); if (n != null) n.animate(CityGestures.Gesture.WAVE, 40);
        if (licence && cover) { set(p, x.seen(day, x.warned)); if (n != null) NpcSpeech.say(p, n, Component.literal("Patente e libretto... Tutto a posto, jate.")); p.sendOverlayMessage(Component.literal("Controllo documenti: in regola")); return; }
        if (!x.warned) { set(p, x.seen(day, true)); if (n != null) NpcSpeech.say(p, n, Component.literal("Pe' sta vota chiudo n'uocchio. Miettete a posto.")); NapoliNotice.show(p, DailyLife.line((licence ? "" : "Non hai la patente. ") + (cover ? "" : "Non sei assicurato. ") + "Per stavolta è un avviso: la prossima è multa. Apri /patente.")); return; }
        set(p, x.seen(day, true)); if (n != null) NpcSpeech.say(p, n, Component.literal("E no eh! Accussì nun va bene.")); if (!licence) SpeedCameras.ticket(p, "Guida senza patente", 150); if (!cover) SpeedCameras.ticket(p, "Veicolo senza assicurazione", 120);
    }

    // ---------------------------------------------------------------- the insurance
    static int insure(ServerPlayer p) {
        var x = of(p); long day = today(p); if (x.cover >= day + 3) return CityCompanion.fail(p, DailyLife.line("Sei coperto fino al " + Hud.date(x.cover) + ".")); int rank = x.cover < 0 ? x.rank : Math.clamp(x.rank + (x.crash > x.cover - COVER ? 2 : -1), 1, 18), price = premium(rank);
        if (NapoliStreet.cash(p) < price) return CityCompanion.fail(p, DailyLife.line("Ti servono " + price + " €.")); NapoliStreet.credit(p, -price, "insurance", "Assicurazione"); set(p, x.insured(rank, Math.max(day, x.cover) + COVER)); return menu(p);
    }
    /** a crash serious enough for the form to fill in together: at most one a day */
    static void crash(Mob m, double hit) {
        if (hit < .34 || !(m.getControllingPassenger() instanceof ServerPlayer p)) return; if (m.hasAttached(SCHOOL)) { Esame.crash(p); return; } if (!Fuel.own(m) || p.level().dimension() != RealNaples.LEVEL) return; var x = of(p); long day = today(p); if (x.crash == day) return; set(p, x.crashed(day));
        if (insured(p)) { NapoliNotice.show(p, DailyLife.line("Botta! Constatazione amichevole firmata: i danni li paga l'assicurazione, ma al rinnovo sali di due classi.")); return; } int due = Math.min(NapoliStreet.cash(p), 60 + (int) (hit * 80)); NapoliStreet.credit(p, -due, "insurance", "Danni senza assicurazione"); NapoliNotice.show(p, DailyLife.line("Botta! Senza assicurazione i danni li paghi tu: " + due + " €."));
    }

    // ---------------------------------------------------------------- double parking
    enum Place { FINE, KERB, DOUBLE }
    /** a car in the carriageway is parked well only when the kerb is right beside it */
    static Place parking(int x, int z) { var map = RealMap.get(); if (!road(map, x, z)) return Place.FINE; for (int r = 1; r <= 3; r++) for (int k = 0; k < 8; k++) { int dx = (int) Math.round(Math.cos(k * Math.PI / 4) * r), dz = (int) Math.round(Math.sin(k * Math.PI / 4) * r); if (Math.hypot(dx, dz) <= 3.05 && !road(map, x + dx, z + dz)) return Place.KERB; } return Place.DOUBLE; }
    static boolean road(RealMap map, int x, int z) { int s = map.surface(x, z); return s == RealMap.ROAD || s == RealMap.TRAM; }
    static final int FIRST = 1200, THEN = 3000; private static final Map<UUID, Integer> STANDING = new HashMap<>();
    /** called every two seconds for every private car */
    static void parked(CityVehicle car) {
        if (!(car.level() instanceof ServerLevel city) || city.dimension() != RealNaples.LEVEL) return; var id = car.getUUID(); if (car.isVehicle() || car.isPassenger() || car.getDeltaMovement().horizontalDistance() > .02 || parking(car.getBlockX(), car.getBlockZ()) != Place.DOUBLE) { STANDING.remove(id); return; }
        var owner = city.getServer().getPlayerList().getPlayer(car.personalOwner()); if (owner == null || owner.level() == city && owner.distanceToSqr(car) < 14 * 14) return; int t = STANDING.merge(id, 40, Integer::sum);
        if (t == FIRST) { SpeedCameras.ticket(owner, "Sosta in doppia fila" + street(car), DOUBLE); NapoliNotice.show(owner, DailyLife.line("Il vigile ti ha multato: macchina in doppia fila" + street(car) + ". Spostala o arriva il carro attrezzi.")); } if (t >= THEN) { STANDING.remove(id); tow(car, city, owner); }
    }
    private static String street(Entity e) { var s = DailyLife.street(e.blockPosition()); return s.isEmpty() ? "" : ", " + s; }
    static List<Towed> pound(ServerPlayer p) { return p.level().getServer().overworld().getAttachedOrElse(POUND, Map.of()).getOrDefault(p.getUUID().toString(), List.of()); }
    private static void pound(ServerPlayer p, List<Towed> l) { var w = p.level().getServer().overworld(); var all = new HashMap<>(w.getAttachedOrElse(POUND, Map.of())); if (l.isEmpty()) all.remove(p.getUUID().toString()); else all.put(p.getUUID().toString(), List.copyOf(l)); w.setAttached(POUND, Map.copyOf(all)); }
    static void tow(CityVehicle car, ServerLevel city, ServerPlayer owner) {
        var l = new ArrayList<>(pound(owner)); l.add(new Towed(l.stream().mapToInt(Towed::id).max().orElse(0) + 1, car.mechanics().condition(), car.mechanics().fuel(), today(owner))); pound(owner, l); MyVehicles.forget(city, car.getUUID()); NapoliNotice.show(owner, DailyLife.line("Il carro attrezzi si è portato la macchina" + street(car) + ". Sta al deposito: " + TOW_PRICE + " € da /patente."));
        if (city.players().stream().anyMatch(p -> p.distanceToSqr(car) < 110 * 110)) RIDES.add(new Ride(city, car)); else car.discard();
    }
    /** the truck with the car on its back leaves along the street; only theatre, the car is already in the books of the pound */
    private static final class Ride {
        final CityVehicle truck, car; final List<Vec3> way = new ArrayList<>(); double gone; int age;
        Ride(ServerLevel city, CityVehicle car) {
            this.car = car; car.setAttached(SCHOOL, true); truck = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT); truck.serviceKind(3); truck.setNoAi(true); truck.snapTo(car.getX(), car.getY(), car.getZ(), car.getYRot(), 0); truck.setYBodyRot(car.getYRot()); truck.setYHeadRot(car.getYRot()); city.addFreshEntity(truck); car.startRiding(truck, true, true); truck.winchProgress(1);
            var f = Vec3.directionFromRotation(0, car.getYRot()); way.add(car.position()); for (var b : CityRoutes.drive(BlockPos.containing(car.position().add(f.scale(10))), BlockPos.containing(car.position().add(f.scale(160))))) way.add(new Vec3(b.getX() + .5, 0, b.getZ() + .5)); if (way.size() < 2) way.add(car.position().add(f.scale(40)));
        }
        boolean tick() {
            if (++age < 50) return true; gone += Math.min(.38, (age - 50) * .01); double left = gone; for (int i = 1; i < way.size(); i++) { var a = way.get(i - 1); var b = way.get(i); double d = Math.hypot(b.x - a.x, b.z - a.z); if (left > d) { left -= d; continue; } double k = left / Math.max(.01, d), x = Mth.lerp(k, a.x, b.x), z = Mth.lerp(k, a.z, b.z); float yaw = Mth.rotLerp(.2f, truck.getYRot(), CityScenes.yaw(b.x - a.x, b.z - a.z)); truck.setPos(x, CityScenes.on(x, z).y, z); truck.setYRot(yaw); truck.setYBodyRot(yaw); truck.setYHeadRot(yaw); if (age < 700) return true; break; } end(); return false;
        }
        void end() { car.discard(); truck.discard(); }
    }
    private static final List<Ride> RIDES = new ArrayList<>(); static boolean towing() { return !RIDES.isEmpty(); }
    static int redeem(ServerPlayer p, int id) {
        var l = new ArrayList<>(pound(p)); var t = l.stream().filter(x -> x.id == id).findFirst().orElse(null); if (t == null) return 0; if (NapoliStreet.cash(p) < TOW_PRICE) return CityCompanion.fail(p, DailyLife.line("Ti servono " + TOW_PRICE + " €.")); NapoliStreet.credit(p, -TOW_PRICE, "fine", "Deposito auto"); l.remove(t); pound(p, l);
        var item = CarItem.packed(t.condition, t.fuel); NapoliKitchen.give(p, item); NapoliNotice.show(p, DailyLife.line("Ecco le chiavi: la macchina è nel tuo inventario, mettila su strada. E stavolta accostala al marciapiede.")); return menu(p);
    }

    // ---------------------------------------------------------------- pages
    static int menu(ServerPlayer p) {
        var x = of(p); var rows = new ArrayList<CompanionBoard.Entry>(); boolean city = CityCompanion.inCity(p);
        rows.add(new CompanionBoard.Entry(x.car ? "Patente B · " + x.points + " punti" : x.theory ? "Teoria superata · " + x.points + " punti" : x.points == 0 ? "Patente ritirata" : "Senza patente", x.car ? "Motorino e macchina. Autovelox e controlli tolgono punti; a zero si rifà tutto." : x.theory ? "Puoi guidare il motorino. Per la macchina serve l'esame di guida." : "Se ti fermano è multa. Quiz e guida si fanno a scuola guida.", ""));
        rows.add(Uffici.row(p, "guida", "Scuola guida")); long day = today(p); rows.add(new CompanionBoard.Entry(x.cover >= day ? "Assicurato fino al " + Hud.date(x.cover) + " · classe " + x.rank : "Assicurazione · " + premium(x.cover < 0 ? x.rank : Math.clamp(x.rank + (x.crash > x.cover - COVER ? 2 : -1), 1, 18)) + " € per " + COVER + " giorni", "Bonus malus: trenta giorni senza botte e scendi di una classe, una botta e sali di due", x.cover >= day + 3 || !city ? "" : "patente assicura"));
        for (var t : pound(p)) rows.add(new CompanionBoard.Entry("Automobile al deposito · " + TOW_PRICE + " €", "Portata via il " + Hud.date(t.day) + " per doppia fila. Serbatoio " + Math.round(t.fuel * 100) + "%", "patente ritira/" + t.id)); int n = p.getAttachedOrElse(SpeedCameras.FINES, List.of()).size(); rows.add(new CompanionBoard.Entry(n == 0 ? "Nessuna multa" : n == 1 ? "Una multa da pagare" : n + " multe da pagare", "Prima le paghi, meno costano", "multe")); return CityCompanion.show(p, "patente", "Patente e assicurazione", rows);
    }
    static int school(ServerPlayer p) {
        if (!Uffici.in(p, "guida")) return 0; var x = of(p); var rows = new ArrayList<CompanionBoard.Entry>();
        if (!x.theory) rows.add(new CompanionBoard.Entry("Esame di teoria · " + THEORY_PRICE + " €", Quiz.QUESTIONS + " affermazioni vero o falso, " + Quiz.ERRORS + " errore al massimo, cinque minuti. Quello vero ne ha trenta con tre errori.", "patente teoria")); else if (!x.car) rows.add(new CompanionBoard.Entry("Esame di guida · " + ROAD_PRICE + " €", "Con l'esaminatore a fianco: percorso in città, limite di 50, freni, precedenze e parcheggio tra i birilli.", "patente guida")); else rows.add(new CompanionBoard.Entry("Hai la patente B", x.points + " punti su " + POINTS, ""));
        if (x.theory && x.points <= POINTS - 6) rows.add(new CompanionBoard.Entry("Corso recupero punti · " + COURSE_PRICE + " €", "Sei punti in più", "patente corso")); rows.add(new CompanionBoard.Entry("Assicurazione, multe e deposito", "Tutte le carte di chi guida", "patente")); return CityCompanion.show(p, "scuolaguida", "Scuola guida · in tasca " + NapoliStreet.cash(p) + " €", rows);
    }
    private static boolean pay(ServerPlayer p, int n, String what) { if (NapoliStreet.cash(p) < n) { CityCompanion.fail(p, DailyLife.line("Ti servono " + n + " €.")); return false; } NapoliStreet.credit(p, -n, "school", what); return true; }
    static int act(ServerPlayer p, String a) {
        var x = of(p); return switch (a.split("/")[0]) {
            case "assicura" -> insure(p); case "teoria" -> { if (!Uffici.in(p, "guida") || x.theory || !pay(p, THEORY_PRICE, "Esame di teoria")) yield 0; Quiz.start(p); yield 1; }
            case "corso" -> { if (!Uffici.in(p, "guida") || !x.theory || x.points > POINTS - 6 || !pay(p, COURSE_PRICE, "Recupero punti")) yield 0; set(p, x.passed(true, x.car, x.points + 6)); yield school(p); }
            case "guida" -> { var o = Uffici.of(p); if (o == null || !o.kind().equals("guida") || !x.theory || x.car || Esame.taking(p)) yield 0; if (NapoliStreet.cash(p) < ROAD_PRICE) yield CityCompanion.fail(p, DailyLife.line("Ti servono " + ROAD_PRICE + " €.")); if (!Esame.start(p, o)) yield CityCompanion.fail(p, DailyLife.line("La strada qui fuori è occupata: riprova tra un minuto.")); NapoliStreet.credit(p, -ROAD_PRICE, "school", "Esame di guida"); yield 1; }
            case "ritira" -> { try { yield redeem(p, Integer.parseInt(a.split("/")[1])); } catch (RuntimeException e) { yield 0; } } default -> menu(p); };
    }
    static void register() {
        Quiz.register(); Esame.register(); PAPERS.identifier();
        CommandRegistrationCallback.EVENT.register((d, r, e) -> d.register(Commands.literal("patente").executes(c -> menu(c.getSource().getPlayerOrException())).then(Commands.argument("azione", StringArgument.greedyString()).executes(c -> act(c.getSource().getPlayerOrException(), StringArgument.getString(c, "azione"))))));
        ServerTickEvents.END_SERVER_TICK.register(s -> { RIDES.removeIf(r -> !r.tick()); if (s.getTickCount() % 40 != 13) return; var city = s.getLevel(RealNaples.LEVEL); if (city != null) for (var p : city.players()) if (p.getVehicle() != null) check(p, city); });
        ServerEntityEvents.ENTITY_LOAD.register((e, l) -> { if (e instanceof CityVehicle v && v.hasAttached(SCHOOL) && !Esame.mine(v) && RIDES.stream().noneMatch(r -> r.car == v) && v.tickCount > 0) v.discard(); }); ServerLifecycleEvents.SERVER_STOPPING.register(s -> { RIDES.forEach(Ride::end); RIDES.clear(); STANDING.clear(); HELMET.clear(); });
    }
    private Patente() {}
}
