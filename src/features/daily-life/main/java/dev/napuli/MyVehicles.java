package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Mob;

/** "Where did I park?": every scooter and car of a player, with the way there and the beep of the key. */
public final class MyVehicles {
    static final double KEY_REACH = 48;
    record Car(UUID id, UUID owner, String dimension, BlockPos position, float fuel) {
        static final Codec<Car> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.CODEC.fieldOf("id").forGetter(Car::id), UUIDUtil.CODEC.fieldOf("owner").forGetter(Car::owner),
                Codec.STRING.fieldOf("dimension").forGetter(Car::dimension), BlockPos.CODEC.fieldOf("position").forGetter(Car::position), Codec.FLOAT.optionalFieldOf("fuel", 1f).forGetter(Car::fuel)).apply(i, Car::new));
    }
    static final AttachmentType<Map<String, Car>> CARS = AttachmentRegistry.<Map<String, Car>>builder().persistent(Codec.unboundedMap(Codec.STRING, Car.CODEC)).buildAndRegister(Napuli.id("owned_cars"));

    static Map<String, Car> cars(ServerLevel level) { return level.getServer().overworld().getAttachedOrElse(CARS, Map.of()); }
    static void observe(CityVehicle car) {
        if (car.tickCount % 40 != 0 || !(car.level() instanceof ServerLevel level) || car.personalOwner() == null || car.hasAttached(Patente.SCHOOL)) return;
        Patente.parked(car);
        if (!car.isAlive() || car.hasAttached(Patente.SCHOOL)) return;
        var now = new Car(car.getUUID(), car.personalOwner(), ScooterGarage.dimension(level), car.blockPosition().immutable(), Math.round(car.mechanics().fuel() * 100) / 100f);
        if (now.equals(cars(level).get(car.getUUID().toString()))) return;
        var all = new HashMap<>(cars(level));
        all.put(car.getUUID().toString(), now);
        level.getServer().overworld().setAttached(CARS, Map.copyOf(all));
    }
    static void forget(ServerLevel level, UUID id) {
        if (!cars(level).containsKey(id.toString())) return;
        var all = new HashMap<>(cars(level));
        all.remove(id.toString());
        level.getServer().overworld().setAttached(CARS, Map.copyOf(all));
    }

    record Owned(UUID id, String name, String dimension, BlockPos position, Mob loaded, float fuel) {}
    static List<Owned> of(ServerPlayer p) {
        var out = new ArrayList<Owned>();
        for (var b : p.level().getServer().overworld().getAttachedOrElse(ScooterGarage.BIKES, Map.of()).values()) {
            if (!b.owner().equals(p.getUUID()) || b.stored()) continue;
            var m = ScooterGarage.loaded(p.level(), b.id());
            out.add(new Owned(b.id(), "Motorino", m == null ? b.dimension() : ScooterGarage.dimension((ServerLevel) m.level()), m == null ? b.position() : m.blockPosition(), m, m == null ? -1 : m.mechanics().fuel()));
        }
        for (var c : cars(p.level()).values()) {
            if (!c.owner().equals(p.getUUID())) continue;
            CityVehicle found = null;
            for (var world : p.level().getServer().getAllLevels()) if (world.getEntity(c.id()) instanceof CityVehicle v) found = v;
            out.add(new Owned(c.id(), "Automobile", found == null ? c.dimension() : ScooterGarage.dimension((ServerLevel) found.level()), found == null ? c.position() : found.blockPosition(), found, found == null ? c.fuel() : found.mechanics().fuel()));
        }
        String here = ScooterGarage.dimension(p.level());
        out.sort(Comparator.comparing((Owned o) -> !o.dimension().equals(here)).thenComparingDouble(o -> o.position().distSqr(p.blockPosition())));
        return out;
    }
    static int menu(ServerPlayer p) {
        var rows = new ArrayList<CompanionBoard.Entry>();
        String here = ScooterGarage.dimension(p.level());
        for (var v : of(p)) {
            boolean same = v.dimension().equals(here);
            String street = same && CityCompanion.inCity(p) ? DailyLife.street(v.position()) : "";
            String detail = (street.isEmpty() ? v.position().toShortString() : street) + (v.fuel() < 0 ? "" : " · serbatoio " + Math.round(v.fuel() * 100) + "%");
            rows.add(new CompanionBoard.Entry(DailyLife.line(v.name() + " · " + (same ? DailyLife.away(p.blockPosition(), v.position()) : "in un altro mondo")), DailyLife.line(detail),
                    same ? "mezzi segui/" + v.id() : "", same ? "Suona" : "", same ? "mezzi suona/" + v.id() : ""));
        }
        if (rows.isEmpty()) rows.add(new CompanionBoard.Entry("Nessun mezzo parcheggiato", "Motorini e auto che hai messo su strada compaiono qui, anche se ti scordi dove li hai lasciati.", ""));
        rows.add(new CompanionBoard.Entry("Benzinaio più vicino", "La strada per fare il pieno.", "vicino benzinaio"));
        rows.add(new CompanionBoard.Entry("Deposito dei motorini", "Recupero e parcheggi custoditi.", "compagno motorini"));
        return CityCompanion.show(p, "mezzi", "I miei mezzi", rows);
    }
    static int action(ServerPlayer p, String value) {
        var parts = value.split("/", 2);
        if (parts[0].equals("telecomando")) return key(p);
        var id = parts.length < 2 ? null : CompanionMeetups.uuid(parts[1]);
        var v = of(p).stream().filter(o -> o.id().equals(id)).findFirst().orElse(null);
        if (v == null || !v.dimension().equals(ScooterGarage.dimension(p.level()))) return CityCompanion.fail(p, DailyLife.line("Questo mezzo non è più qui."));
        if (parts[0].equals("suona")) return ring(p, v) ? 1 : CityCompanion.fail(p, DailyLife.line("Troppo lontano per il telecomando: " + DailyLife.away(p.blockPosition(), v.position()) + "."));
        CityCompanion.pin(p, new CityCompanion.Goal("mezzo", v.position(), DailyLife.line(v.name())));
        NapoliNotice.show(p, DailyLife.line(v.name() + ": " + DailyLife.away(p.blockPosition(), v.position()) + ". Il GPS ti porta lì."));
        return 1;
    }
    private static boolean ring(ServerPlayer p, Owned v) {
        if (!(v.loaded() instanceof Mob m) || m.level() != p.level() || m.distanceToSqr(p) > KEY_REACH * KEY_REACH) return false;
        VehicleMechanics.of(m).locate();
        NapoliNotice.show(p, DailyLife.line(v.name() + ": " + DailyLife.away(p.blockPosition(), v.position())));
        return true;
    }
    /** the key in the pocket: the nearest vehicle within reach answers, otherwise the list opens */
    static int key(ServerPlayer p) {
        for (var v : of(p)) if (v.loaded() != p.getVehicle() && ring(p, v)) return 1;
        return menu(p);
    }
    static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> { if (e instanceof CityVehicle c && c.personalCar() && c.level() instanceof ServerLevel level) forget(level, c.getUUID()); });
        CommandRegistrationCallback.EVENT.register((d, r, s) -> d.register(Commands.literal("mezzi").executes(c -> menu(c.getSource().getPlayerOrException()))
                .then(Commands.argument("azione", StringArgument.greedyString()).executes(c -> action(c.getSource().getPlayerOrException(), StringArgument.getString(c, "azione"))))));
    }
    private MyVehicles() {}
}
