package dev.napuli;

import com.mojang.math.Transformation;
import dev.napuli.SportAction.Move;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import org.joml.*;

/**
 * Petrol served by somebody: cap off, gun from the pump, into the filler, the litres run, everything back in its place. The same steps
 * whoever does the job; a resident decides them by himself ({@link #work}), a player by clicking the vehicle and the pump.
 */
final class FuelService {
    /** thousandths of a euro more for a litre when somebody else does it */
    static final int EXTRA = 150;
    static final int AT_PUMP = 0, IN_HAND = 1, IN_TANK = 2;
    private static final int HOSE = 9;

    final ServerLevel city; final PetrolStations.Station station; final Mob vehicle;
    LivingEntity worker;
    /** who pays: a player, or the resident at the wheel */
    final ServerPlayer customer; final NapoliResident driver;
    /** euro asked for, 0 = full; what the tank still takes */
    final double euro, room; final int milli;
    /** self service: who pays does it with his own hands, and the pump stops at the amount chosen */
    final boolean self;
    double litres; boolean open, flowing, wiped, finished, closing;
    int gun = AT_PUMP, busy, age, idle;
    private Runnable then; private int thenAt;
    private final List<Display.ItemDisplay> props = new ArrayList<>(), hose = new ArrayList<>();
    private Display.ItemDisplay cap, mouth, nozzle;
    private int capTurn;
    private final Vec3 start;

    FuelService(ServerLevel city, PetrolStations.Station s, Mob vehicle, LivingEntity worker, ServerPlayer customer, NapoliResident driver, double euro, double room) {
        this.city = city; station = s; this.vehicle = vehicle; this.worker = worker; this.customer = customer; this.driver = driver; this.euro = euro; this.room = room;
        self = customer != null && worker == customer; milli = s.milli() + (self ? 0 : EXTRA); start = vehicle.position();
    }
    double price() { return litres * milli / 1000; }
    /** litres to give */
    double wanted() { double l = euro == 0 ? room : java.lang.Math.min(room, euro * 1000 / milli); return customer == null || finished ? l : java.lang.Math.min(l, NapoliStreet.cash(customer) * 1000. / milli); }

    // ---------------------------------------------------------------- places
    private boolean bike() { return vehicle instanceof Motorino; }
    private Vec3 world(double x, double y, double z) {
        var lean = vehicle instanceof CityVehicle c ? c.lean(vehicle.position(), vehicle.getYRot()) : ((Motorino) vehicle).lean(vehicle.position(), vehicle.getYRot());
        return VehicleCabin.world(vehicle.position(), vehicle.getYRot(), lean.apply(new Vec3(x, y, z)));
    }
    /** the flank of the vehicle towards the pump: +1 right, -1 left */
    private int flank() { var p = holster(); return world(1, 1, 0).distanceToSqr(p) < world(-1, 1, 0).distanceToSqr(p) ? 1 : -1; }
    Vec3 filler() { return bike() ? world(flank() * .25, .9, -.52) : world(flank() * 1.085, .885, -1.54); }
    Vec3 outward() { var a = world(0, 1, 0); return world(flank(), 1, 0).subtract(a).multiply(1, 0, 1).normalize(); }
    /** where the gun hangs: the pump nearer to the tank */
    Vec3 holster() {
        var side = station.out().getClockWise(); var m = Vec3.atBottomCenterOf(station.pumps());
        double u = (vehicle.getX() - m.x) * side.getStepX() + (vehicle.getZ() - m.z) * side.getStepZ() > 0 ? 1.55 : -1.55;
        return m.add(side.getStepX() * u + station.out().getStepX() * .12, 1.05, side.getStepZ() * u + station.out().getStepZ() * .12);
    }
    Vec3 atFiller() { return filler().add(outward().scale(.66)).with(net.minecraft.core.Direction.Axis.Y, vehicle.getY()); }
    Vec3 atPump() { var h = holster(); return new Vec3(h.x + station.out().getStepX() * .75, station.at().getY(), h.z + station.out().getStepZ() * .75); }
    Vec3 atWindow() { return bike() ? world(flank() * .85, 0, .35) : world(flank() * 1.55, 0, .35); }
    Vec3 atWindscreen() { return world(flank() * 1.46, 0, 1.5); }
    private Vec3 hand() {
        double a = java.lang.Math.toRadians(worker.yBodyRot); var f = new Vec3(-java.lang.Math.sin(a), 0, java.lang.Math.cos(a)); var r = new Vec3(-f.z, 0, f.x);
        return worker.position().add(f.scale(.5)).add(r.scale(.3)).add(0, .92, 0);
    }

    // ---------------------------------------------------------------- the steps, each one refused with a reason when it is not its turn
    String uncap() {
        if (busy > 0) return "";
        if (open) return gun == IN_HAND ? null : "Prendi la pistola alla pompa.";
        act(Move.CAP, 19, () -> { open = true; if (cap != null) place(cap, filler().add(outward().scale(.05)).add(0, -.2, 0), outward(), 0); sound(SoundEvents.WOODEN_BUTTON_CLICK_OFF, .5f, 1.4f); });
        capTurn = 19;
        mouth = prop("bocchettone"); cap = prop("tappo_benzina");
        place(mouth, filler(), outward(), 0); place(cap, filler().add(outward().scale(.03)), outward(), 0);
        return "";
    }
    String take() {
        if (busy > 0) return "";
        if (gun == IN_HAND) { if (litres > 0 && !enough()) return "Non basta ancora: rimetti la pistola nel serbatoio."; act(Move.NOZZLE_IN, 8, () -> { gun = AT_PUMP; hide(); sound(SoundEvents.IRON_TRAPDOOR_CLOSE, .6f, 1.2f); }); return ""; }
        if (!open) return "Prima togli il tappo del serbatoio.";
        if (gun == IN_TANK) return "La pistola è nel serbatoio.";
        if (litres > 0) return "Ora rimetti il tappo.";
        act(Move.NOZZLE_IN, 8, () -> { gun = IN_HAND; show(); sound(SoundEvents.IRON_TRAPDOOR_OPEN, .6f, 1.3f); });
        return "";
    }
    String insert() {
        if (busy > 0) return "";
        if (gun != IN_HAND) return "Prendi la pistola alla pompa.";
        act(Move.NOZZLE_IN, Move.NOZZLE_IN.contact, () -> { gun = IN_TANK; flowing = true; sound(SoundEvents.IRON_TRAPDOOR_OPEN, .5f, 1.7f); });
        return "";
    }
    String stop() {
        if (busy > 0 || gun != IN_TANK) return "";
        flowing = false;
        sound(SoundEvents.LEVER_CLICK, .7f, 1.2f);
        act(Move.NOZZLE_IN, 9, () -> gun = IN_HAND);
        return "";
    }
    String recap() {
        if (busy > 0) return "";
        if (gun != AT_PUMP) return "Riattacca la pistola alla pompa.";
        closing = true; capTurn = 20;
        if (cap != null) place(cap, filler().add(outward().scale(.03)), outward(), 0);
        act(Move.CAP, 20, () -> { open = false; if (cap != null) { cap.discard(); mouth.discard(); cap = mouth = null; } sound(SoundEvents.WOODEN_BUTTON_CLICK_ON, .5f, 1.1f); pay(); });
        return "";
    }
    void wipe() { if (busy > 0 || wiped || bike()) return; wiped = true; act(Move.WIPE, 40, () -> {}); sound(SoundEvents.WOOL.stepSound().orElseThrow().value(), .8f, 1.2f); }
    boolean enough() { return litres >= wanted() - .45; }
    /** one click of the worker on the vehicle: whatever comes next there */
    String next() {
        if (!open && litres == 0) return uncap();
        if (gun == IN_HAND) return litres > 0 && enough() ? "Riattacca la pistola alla pompa." : insert();
        if (gun == IN_TANK) return stop();
        return litres == 0 ? "Prendi la pistola alla pompa." : recap();
    }
    /** what has to be done now, for the line at the bottom of the screen */
    String task() {
        String what = finished || closing ? "Fatto!" : !open ? "Serbatoio: togli il tappo" : gun == AT_PUMP ? litres > 0 ? "Serbatoio: rimetti il tappo" : "Pompa: prendi la pistola"
                : gun == IN_HAND ? litres > 0 && enough() ? "Pompa: riattacca la pistola" : "Serbatoio: infila la pistola" : self ? "Clicca per fermarti" : "Clicca al punto giusto";
        return (gun == IN_TANK || litres > 0 ? String.format(Locale.ITALY, "%.2f", price()) + (euro == 0 ? " €" : " / " + (int) euro + " €") + " · " : euro == 0 ? "Pieno · " : (int) euro + " € · ") + what;
    }

    private void act(Move move, int contact, Runnable at) {
        SportAction.play(worker, move, false);
        busy = move.ticks; then = at; thenAt = contact;
    }
    private void sound(SoundEvent s, float volume, float pitch) { city.playSound(null, vehicle.blockPosition(), s, SoundSource.PLAYERS, volume, pitch); }

    // ---------------------------------------------------------------- once a tick
    /** false when the service is over, or the vehicle has gone */
    boolean tick() {
        age++;
        if (finished) return --idle > 0;
        if (!vehicle.isAlive() || worker == null || !worker.isAlive() || vehicle.position().distanceToSqr(start) > 1.2 || customer != null && (customer.isRemoved() || !customer.isAlive() || self && customer.distanceToSqr(vehicle) > 144)) { broken(); return false; }
        if (busy > 0) { busy--; if (then != null && --thenAt <= 0) { var t = then; then = null; t.run(); } }
        if (capTurn > 0 && cap != null) {
            capTurn--;
            float angle = (closing ? -1 : 1) * (20 - capTurn) * .55f;
            cap.setTransformationInterpolationDelay(0);
            cap.setTransformation(new Transformation(null, new Quaternionf().rotationZ(angle), null, null));
        }
        if (flowing) flow();
        if (gun != AT_PUMP) draw();
        if (gun == IN_HAND && busy == 0 && age % 12 == 0) SportAction.play(worker, Move.NOZZLE_CARRY, false);
        if (gun == IN_TANK && busy == 0 && age % 14 == 0) SportAction.play(worker, Move.NOZZLE_HOLD, false);
        if (customer != null && !self && age % 4 == 0 && (flowing || litres > 0 && !closing)) customer.sendOverlayMessage(Component.literal(String.format(Locale.ITALY, "Servito · %.2f € · %.2f litri", price(), litres)));
        return true;
    }
    private void flow() {
        double rate = java.lang.Math.max(.035, room / 190), add = java.lang.Math.min(rate, room - litres);
        if (customer != null) add = java.lang.Math.min(add, java.lang.Math.max(0, NapoliStreet.cash(customer) * 1000. / milli - litres));
        // a resident lets go at the right cent, a player when he clicks
        if (self || !(worker instanceof ServerPlayer)) add = java.lang.Math.min(add, java.lang.Math.max(0, wanted() - litres));
        litres += add;
        if (customer != null && add > 0) { var m = VehicleMechanics.of(vehicle); m.fuel((float) java.lang.Math.min(1, m.fuel() + add / Fuel.tank(vehicle))); }
        if (age % 5 == 0) city.playSound(null, vehicle.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, .25f, .7f);
        if (add <= 1e-6) stop();
    }
    /** driven away with the gun in the tank, or somebody has gone */
    private void broken() {
        if (customer != null && !customer.isRemoved() && litres > .05) { charge(); PetrolStations.tell(customer, (self ? "Hai lasciato a metà: pagati " : "Sei ripartito senza aspettare: pagati ") + PetrolStations.cost(litres, milli) + " €."); }
        close();
    }
    int charge() {
        int due = java.lang.Math.min(NapoliStreet.cash(customer), PetrolStations.cost(litres, milli));
        if (due > 0) NapoliStreet.credit(customer, -due, "fuel", station.name() + (self ? "" : " · servito"));
        return due;
    }
    /** euro the worker earns from this customer; only players keep count */
    int earned;
    private void pay() {
        finished = true; idle = 26;
        if (customer != null) {
            int due = charge();
            PetrolStations.tell(customer, String.format(Locale.ITALY, "%.2f litri, %d €. Serbatoio al %d%%. Buon viaggio!", litres, due, java.lang.Math.round(VehicleMechanics.of(vehicle).fuel() * 100)));
        } else if (driver != null) SportAction.play(driver, Move.HAND_OVER, false);
        if (!(worker instanceof ServerPlayer)) SportAction.play(worker, Move.HAND_OVER, false);
        else if (self) SportAction.play(worker, Move.HAND_OVER, false);
        sound(SoundEvents.NOTE_BLOCK_BELL.value(), .5f, 1.3f);
        if (!self && worker instanceof ServerPlayer p) PumpJob.paid(p, this);
    }
    void close() { finished = true; idle = 0; props.forEach(Entity::discard); props.clear(); hide(); }

    // ---------------------------------------------------------------- what is seen
    private Display.ItemDisplay prop(String model) {
        var d = SportBall.create(city, model, 0);
        d.setPos(filler()); city.addFreshEntity(d); props.add(d);
        return d;
    }
    /** a thing whose front looks along "way" */
    private static void place(Display.ItemDisplay d, Vec3 at, Vec3 way, float pitch) {
        d.setPos(at); d.setYRot((float) java.lang.Math.toDegrees(java.lang.Math.atan2(-way.x, way.z))); d.setXRot(pitch);
    }
    private void show() {
        if (nozzle != null) return;
        nozzle = prop("pistola_benzina");
        for (int i = 0; i < HOSE; i++) hose.add(prop("tubo_benzina"));
        draw();
    }
    private void hide() { if (nozzle != null) nozzle.discard(); hose.forEach(Entity::discard); hose.clear(); nozzle = null; }
    private void draw() {
        if (nozzle == null) return;
        Vec3 at, way; float pitch;
        if (gun == IN_TANK || busy > 0 && open && gun == IN_HAND && worker.distanceToSqr(atFiller()) < 1.6) {
            way = outward().scale(-1); at = filler().add(outward().scale(gun == IN_TANK ? .3 : .46)).add(0, .06, 0); pitch = 4;
        } else {
            double a = java.lang.Math.toRadians(worker.yBodyRot); way = new Vec3(-java.lang.Math.sin(a), 0, java.lang.Math.cos(a)); at = hand(); pitch = 24;
        }
        place(nozzle, at, way, pitch);
        // the hose hangs from the pump to the back of the gun
        var from = holster().add(0, .55, 0); var to = at.subtract(way.scale(.19)).add(0, -.03, 0);
        double d = from.distanceTo(to), sag = java.lang.Math.min(java.lang.Math.min(from.y, to.y) - station.at().getY() - .06, java.lang.Math.max(.1, (4.2 - d) * .5));
        Vec3 last = from;
        for (int i = 1; i <= HOSE; i++) {
            double k = i / (double) HOSE; var p = from.lerp(to, k).add(0, -sag * 4 * k * (1 - k), 0);
            p = new Vec3(p.x, java.lang.Math.max(p.y, station.at().getY() + .04), p.z);
            var v = p.subtract(last); var piece = hose.get(i - 1);
            place(piece, last, v, (float) -java.lang.Math.toDegrees(java.lang.Math.atan2(v.y, v.horizontalDistance())));
            piece.setTransformationInterpolationDelay(0);
            piece.setTransformation(new Transformation(null, null, new Vector3f(1, 1, (float) v.length() * 1.04f), null));
            last = p;
        }
    }

    // ---------------------------------------------------------------- a resident at work
    private int stage;
    /** the attendant's own decisions; walk brings him somewhere and says when he is there */
    void work(PumpWalker walk) {
        if (finished || busy > 0) return;
        switch (stage) {
            case 0 -> { if (walk.to(atFiller(), filler(), this)) { uncap(); stage++; } }
            case 1 -> { if (walk.to(atPump(), holster(), this)) { take(); stage++; } }
            case 2 -> { if (walk.to(atFiller(), filler(), this)) { insert(); stage++; } }
            case 3 -> { if (gun == IN_HAND) stage++; else if (gun == IN_TANK && litres >= wanted() - 1e-3) stop(); }
            case 4 -> { if (walk.to(atPump(), holster(), this)) { take(); stage++; } }
            case 5 -> { if (bike() || walk.to(atWindscreen(), world(0, 1.4, .9), this)) { wipe(); stage++; } }
            case 6 -> { if (walk.to(atFiller(), filler(), this)) { recap(); stage++; } }
            default -> {}
        }
    }
}
