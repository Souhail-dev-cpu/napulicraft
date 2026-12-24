package dev.napuli;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** One crew and one vehicle, from the dispatch kerb to the job and back. */
final class ServiceReturn {
    private static final AttachmentType<BlockPos> BASE = AttachmentRegistry.<BlockPos>builder()
            .persistent(BlockPos.CODEC).buildAndRegister(Napuli.id("dispatch_base"));
    private static final AttachmentType<ServiceReturn> TRIP = AttachmentRegistry.create(Napuli.id("return_trip"));
    private static final AttachmentType<ServiceReturn> CREW = AttachmentRegistry.create(Napuli.id("return_crew"));

    private final Entity vehicle;
    private final net.minecraft.world.phys.Vec3 handover;
    private final PrisonWalk walk = new PrisonWalk();
    private NapoliResident outside;
    private BlockPos door;
    private boolean working, parked;
    private long ready;

    private ServiceReturn(Entity vehicle) {
        this.vehicle = vehicle;
        handover = vehicle.position();
        ready = vehicle.level().getGameTime() + 30;
    }

    static void depart(Entity vehicle) {
        if (!vehicle.hasAttached(BASE)) vehicle.setAttached(BASE, vehicle.blockPosition().immutable());
    }

    static net.minecraft.world.phys.Vec3 handover(Entity vehicle) { return vehicle.getAttached(TRIP).handover; }
    static boolean active(Entity vehicle) { return vehicle.hasAttached(TRIP); }

    // The officer or paramedic stays with the person until the handover is complete.
    static void afterDuty(CityVehicle car, NapoliResident worker) {
        var trip = car.getAttachedOrCreate(TRIP, () -> new ServiceReturn(car));
        trip.working = true;
        trip.assign(worker);
    }

    private void assign(NapoliResident npc) {
        if (npc == null || npc.getVehicle() == vehicle) return;
        outside = npc;
        npc.setAttached(CREW, this);
    }

    static boolean recall(NapoliResident npc) {
        var trip = npc.getAttached(CREW);
        if (trip == null || !trip.vehicle.isAlive() || trip.vehicle.level() != npc.level()) return false;
        trip.working = false;
        if (!AmbulanceCrew.medic(npc)) npc.addTag(CityVehicle.SERVICE_DRIVER);
        return true;
    }

    static boolean returning(NapoliResident npc) {
        var trip = npc.getAttached(CREW);
        return trip != null && !trip.working && trip.vehicle.isAlive() && trip.vehicle.level() == npc.level();
    }

    static void start(CityVehicle car) {
        depart(car);
        RoadDriving.stop(car);
        RoadDriving.forget(car);
        var trip = car.getAttachedOrCreate(TRIP, () -> new ServiceReturn(car));
        trip.assign(PatrolPickup.recall(car));
        for (var rider : java.util.List.copyOf(car.getPassengers())) {
            if (!CityVehicle.serviceDriver(rider) && rider != AmbulanceCrew.responder(car)) rider.stopRiding();
        }
    }

    static void patrol(Entity vehicle, NapoliResident officer) {
        depart(vehicle);
        RoadDriving.stop(vehicle);
        RoadDriving.forget(vehicle);
        var trip = vehicle.getAttachedOrCreate(TRIP, () -> new ServiceReturn(vehicle));
        trip.assign(officer);
    }

    private boolean board(ServerLevel city, long now) {
        if (outside == null) return true;
        if (!outside.isAlive() || outside.level() != city) {
            outside = null;
            working = false;
            return true;
        }
        if (working) return false;
        if (VehicleAccess.board(outside, vehicle, !PoliceVehicles.managed(vehicle))) {
            outside.removeAttached(CREW);
            outside = null;
            return true;
        }
        if (door == null || now % 40 == 0) {
            door = VehicleAccess.doors(vehicle, outside, outside.blockPosition()).stream()
                    .filter(at -> VehicleAccess.withinReach(vehicle, net.minecraft.world.phys.Vec3.atBottomCenterOf(at)))
                    .findFirst().orElse(null);
        }
        if (door != null && CityMovement.beforeMove(outside,door)) walk.step(city, outside, door);
        return false;
    }

    static boolean tick(Entity vehicle, ServerLevel city) {
        var trip = vehicle.getAttached(TRIP);
        if (trip == null) return false;
        long now = city.getGameTime();
        if (VehicleTheft.taken(vehicle)) {
            if (trip.outside != null) trip.outside.removeAttached(CREW);
            vehicle.removeAttached(TRIP);
            return false;
        }
        if (!trip.parked) {
            if (!trip.board(city, now) || now < trip.ready) return true;
            var mechanics = VehicleMechanics.of(vehicle);
            if (mechanics.disabled()) return true;
            if (vehicle instanceof CityVehicle car && !PoliceVehicles.managed(vehicle) && car.serviceDriver() == null) {
                if (!car.ensureDriver(city, car.serviceKind()==2 ? NapoliResident.Role.CARABINIERE : NapoliResident.Role.SHIFT_WORKER,
                        net.minecraft.network.chat.Component.literal("Conducente"))) return true;
            }
            if (!vehicle.isVehicle()) return true;
            var base = vehicle.getAttached(BASE);
            if (RoadDriving.serviceTrip(vehicle, city, base, RoadDriving.TAXI_SPEED * mechanics.speedFactor(), 3.5)
                    != RoadDriving.Result.ARRIVED) return true;
            RoadDriving.stop(vehicle);
            trip.parked = true;
        }
        if (PoliceVehicles.managed(vehicle) && !PoliceVehicles.releaseDriver(vehicle,city)) return true;
        if (now % 10 != 0 || !ResidentArrival.unobserved(city, vehicle.blockPosition())) return true;
        if (vehicle instanceof CityVehicle car) {
            var medic = AmbulanceCrew.release(car);
            if (medic != null) medic.discard();
            car.discardServiceDrivers();
        }
        if (!vehicle.isVehicle()) vehicle.discard();
        return true;
    }
}
