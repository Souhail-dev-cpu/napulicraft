package dev.napuli;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** The server side of the photo tour of the petrol station: the attendant with a customer, then the player's own hands. */
public final class FuelStage {
    private static PetrolStations.Station station;
    private static Mob mine;
    private static int cash;
    private static void ok(boolean ok, String what) { Napuli.LOGGER.info("[REALTEST] {}: {}", ok ? "ok" : "FAILED", what); if (!ok) throw new AssertionError(what); }
    private static Vec3 cell(double along, double back) {
        var side = station.out().getClockWise(); var m = Vec3.atBottomCenterOf(station.at());
        return m.add(side.getStepX() * along - station.out().getStepX() * back, 0, side.getStepZ() * along - station.out().getStepZ() * back);
    }
    private static void eye(ServerPlayer p, Vec3 from, Vec3 to) {
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        p.stopRiding(); p.teleportTo(p.level().getServer().getLevel(RealNaples.LEVEL), from.x, from.y - 1.62, from.z, Set.of(), (float) Math.toDegrees(Math.atan2(-dx, dz)), (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))), true);
    }
    public static void arrive(ServerPlayer p) {
        var here = new BlockPos(-2706, 66, 1145);
        station = PetrolStations.all().stream().filter(s -> s.wide() > 7).min(Comparator.comparingDouble(s -> s.at().distSqr(here))).orElseThrow();
        p.setGameMode(GameType.SPECTATOR);
        p.level().getServer().getCommands().performPrefixedCommand(p.level().getServer().createCommandSourceStack().withSuppressedOutput(), "time set 4000");
        eye(p, cell(6, -7).add(0, 3.4, 0), cell(0, 1).add(0, 1, 0));
    }
    /** a customer at once; car or scooter as asked */
    public static void customer(ServerPlayer p, boolean bike) { ok(PetrolStations.open(station.id()), "The station stands"); PetrolStations.hurry(station.id(), bike); }
    public static boolean parked() { var c = PetrolStations.client(station.id()); return c != null && c.parked(); }
    /** beside the tank, from the pump's side or over the shoulder of who works */
    public static void near(ServerPlayer p) {
        var f = PetrolStations.service(station.id()); if (f == null) return;
        var t = f.filler(); var o = f.outward(); var along = new Vec3(-o.z, 0, o.x);
        if (along.dot(cell(0, 0).subtract(t)) < 0) along = along.scale(-1);
        eye(p, t.add(o.scale(1.9)).add(along.scale(-2.6)).add(0, .95, 0), t.add(o.scale(.6)).add(along.scale(.3)).add(0, .2, 0));
    }
    public static String state() { var f = PetrolStations.service(station.id()); return f == null ? "-" : f.open + "/" + f.gun + "/" + String.format("%.2f", f.litres); }
    public static boolean busy() { return PetrolStations.service(station.id()) != null; }

    /** the player with his own scooter, on foot beside it */
    public static void mine(ServerPlayer p) {
        PetrolStations.dismiss(station.id());
        p.setGameMode(GameType.SURVIVAL);
        NapoliStreet.credit(p, 500 - NapoliStreet.cash(p)); cash = 500;
        mine = Napuli.CITY_VEHICLE.create(p.level(), EntitySpawnReason.EVENT);
        ((CityVehicle) mine).configurePersonal(p.getUUID());
        var at = cell(-1.5, -1.6); mine.snapTo(at.x, at.y, at.z, station.out().toYRot() + 90, 0);
        p.level().addFreshEntity(mine); VehicleMechanics.of(mine).fuel(.2f);
        var a = station.cell(1, 0); var b = station.cell(1, 2);
        eye(p, Vec3.atBottomCenterOf(a).add(0, 1.62, 0), Vec3.atBottomCenterOf(b).add(0, 1.4, 0));
    }
    public static void beside(ServerPlayer p) { var f = PetrolStations.doing(p); ok(f != null && f.self, "The self service has started"); eye(p, f.atFiller().add(0, 1.62, 0), f.filler()); }
    public static void click(ServerPlayer p) { PumpJob.click(p, mine); Napuli.LOGGER.info("[REALTEST] {}", state()); }
    public static void pump(ServerPlayer p) { var f = PetrolStations.doing(p); eye(p, f.atPump().add(0, 1.62, 0), f.holster().add(0, .2, 0)); PumpJob.pump(p, station); Napuli.LOGGER.info("[REALTEST] {}", state()); }
    public static void back(ServerPlayer p) { var f = PetrolStations.doing(p); eye(p, f.atFiller().add(0, 1.62, 0), f.filler()); }
    public static void paid(ServerPlayer p) { ok(NapoliStreet.cash(p) == cash - 10 && VehicleMechanics.of(mine).fuel() > .45f, "Ten euro of petrol: tank " + VehicleMechanics.of(mine).fuel() + ", wallet " + NapoliStreet.cash(p)); mine.discard(); }
    private FuelStage() {}
}
