package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** One patrol carries the three scripted riders from the traffic stop to Poggioreale. */
final class ParadeCustody {
    private static final String RIDER = "napuli_parade_detainee";
    private static final String ARRESTED = "napuli_patrol_detainee";
    private static final String OFFENCE = "CASCO";
    private static final int PICKUP_LIMIT = 520, DRIVE_LIMIT = 1800, INTAKE_LIMIT = 700;
    private static final double SPEED = RoadDriving.POLICE_SPEED;
    private static final VehicleCabin.Layout CABIN = VehicleCabin.layout(0);
    // The entrance is pedestrian. The patrol stops outside, on the forecourt.
    private static final BlockPos DROP_OFF = Carabinieri.RELEASE.offset(-5, 0, -9);
    private static final TicketType TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, Napuli.id("parade_custody_route"),
            new TicketType(90, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE
                    | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED));

    private enum Phase {
        DISPATCH, APPROACH, BOARD, DRIVE, INTAKE, SERVING;
        static final Codec<Phase> CODEC = Codec.STRING.xmap(Phase::valueOf, Phase::name);
        boolean collecting() { return this == DISPATCH || this == APPROACH || this == BOARD; }
    }

    private record Transfer(UUID bike, List<UUID> riders, BlockPos scene, BlockPos pickup, BlockPos patrolAt,
                            Phase phase, long since, String offence) {
        static final Codec<Transfer> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("motorino").forGetter(Transfer::bike),
                UUIDUtil.CODEC.listOf().fieldOf("riders").forGetter(Transfer::riders),
                BlockPos.CODEC.fieldOf("scene").forGetter(Transfer::scene),
                BlockPos.CODEC.fieldOf("pickup").forGetter(Transfer::pickup),
                BlockPos.CODEC.fieldOf("patrol").forGetter(Transfer::patrolAt),
                Phase.CODEC.fieldOf("phase").forGetter(Transfer::phase),
                Codec.LONG.fieldOf("since").forGetter(Transfer::since),
                Codec.STRING.optionalFieldOf("offence", OFFENCE).forGetter(Transfer::offence)).apply(i, Transfer::new));

        boolean parade() { return OFFENCE.equals(offence); }

        UUID patrolId() {
            return UUID.nameUUIDFromBytes(("napuli:parade_patrol:" + bike).getBytes(StandardCharsets.UTF_8));
        }

        Transfer at(Phase next, BlockPos position, long now) {
            return new Transfer(bike, riders, scene, pickup, position, next, now, offence);
        }

        Transfer track(BlockPos position) { return at(phase, position, since); }
    }

    static final AttachmentType<Transfer> TRANSFER = AttachmentRegistry.<Transfer>builder()
            .persistent(Transfer.CODEC).buildAndRegister(Napuli.id("parade_custody"));
    private static final AttachmentType<Boolean> PATROL = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("parade_custody_patrol"));

    static void register() { ServerTickEvents.END_LEVEL_TICK.register(ParadeCustody::tick); }

    static boolean busy(ServerLevel city) {
        if (city.hasAttached(TRANSFER)) return true;
        long now = city.getGameTime();
        return city.getAttachedOrElse(CityPublicOrder.INCIDENTS, Map.of()).values().stream()
                .anyMatch(incident -> OFFENCE.equals(incident.offence())
                        && (incident.release() > now || incident.release() < 0 && now + incident.release() < 6000));
    }

    static boolean stopped(ServerLevel city, Motorino bike) {
        var transfer = city.getAttached(TRANSFER);
        return transfer != null && transfer.bike().equals(bike.getUUID());
    }

    static boolean request(ServerLevel city, Motorino bike) {
        if (busy(city)) return false;
        var riders = bike.getPassengers().stream().filter(NapoliResident.class::isInstance)
                .map(NapoliResident.class::cast).filter(NapoliResident::isAlive).toList();
        if (riders.size() != 3) return false;
        var scene = bike.blockPosition();
        var transfer = new Transfer(bike.getUUID(), riders.stream().map(Entity::getUUID).toList(),
                scene, scene, scene, Phase.DISPATCH, city.getGameTime(), OFFENCE);
        city.setAttached(TRANSFER, transfer);
        for (var rider : riders) {
            rider.addTag(RIDER);
            rider.getNavigation().stop();
        }
        bike.setStation(Radio.OFF);
        bike.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    static boolean patrol(CityVehicle car) { return car.getAttachedOrElse(PATROL, false); }
    static boolean detainee(NapoliResident npc) {
        return npc.entityTags().contains(RIDER) || npc.entityTags().contains(ARRESTED);
    }

    static boolean requestArrest(ServerLevel city, NapoliResident suspect, String offence) {
        if (city.dimension() != NapoliMap.LEVEL || city.hasAttached(TRANSFER) || detainee(suspect)
                || !suspect.isAlive()) return false;
        var scene = suspect.blockPosition();
        city.setAttached(TRANSFER, new Transfer(suspect.getUUID(), List.of(suspect.getUUID()), scene, scene, scene,
                Phase.DISPATCH, city.getGameTime(), offence));
        if (suspect.isPassenger()) suspect.stopRiding();
        if (suspect.isSleeping()) suspect.stopSleeping();
        CityMovement.stand(suspect);
        CityResidentSafety.endRetaliation(suspect);
        suspect.setTarget(null);
        suspect.getNavigation().stop();
        suspect.addTag(ARRESTED);
        return true;
    }

    static void removeUnassignedPatrol(ServerLevel city, CityVehicle car) {
        var transfer = city.getAttached(TRANSFER);
        if (transfer == null || !car.getUUID().equals(transfer.patrolId())) {
            car.discardServiceDrivers();
            car.discard();
        }
    }

    static boolean mayBoard(CityVehicle car, Entity passenger) {
        if (!(car.level() instanceof ServerLevel city)) return false;
        var transfer = city.getAttached(TRANSFER);
        if (transfer == null || !car.getUUID().equals(transfer.patrolId())) return false;
        if (CityVehicle.serviceDriver(passenger)) return car.serviceDriver() == null;
        return car.passengerCount() < CABIN.seats().size() - 1 && transfer.riders().contains(passenger.getUUID());
    }

    static boolean hold(ServerLevel city, NapoliResident npc) {
        boolean marked = detainee(npc);
        if (!marked && npc.role() != NapoliResident.Role.GENNARO && npc.role() != NapoliResident.Role.CIRO
                && npc.role() != NapoliResident.Role.ENZO) return false;
        var incident = city.getAttachedOrElse(CityPublicOrder.INCIDENTS, Map.of()).get(npc.getStringUUID());
        if (!marked) {
            if (incident == null || !OFFENCE.equals(incident.offence()) || incident.release() == 0) return false;
            npc.addTag(RIDER);
        }
        if (incident != null && incident.release() != 0) {
            long now = city.getGameTime();
            boolean leaving = incident.release() > 0 && incident.release() <= now;
            if (leaving && !CityMovement.acquire(city, NapoliPrison.WING, npc.getUUID(), 30)) {
                npc.getNavigation().stop();
                return true;
            }
            CityPublicOrder.tickEntity(npc, city);
            if (leaving && !CityPublicOrder.jailed(city, npc.getUUID())) CityMovement.release(city, NapoliPrison.WING, npc.getUUID());
            return true;
        }
        var transfer = city.getAttached(TRANSFER);
        if (transfer == null || !transfer.riders().contains(npc.getUUID())) {
            if (npc.removeTag(ARRESTED)) return false;
            npc.discard();
        }
        return true;
    }

    private static void tick(ServerLevel city) {
        var transfer = city.getAttached(TRANSFER);
        if (transfer == null) return;
        long now = city.getGameTime();
        var riders = transfer.riders().stream().map(city::getEntity).filter(NapoliResident.class::isInstance)
                .map(NapoliResident.class::cast).filter(NapoliResident::isAlive).toList();
        if (now % 10 == 0) {
            keepLoaded(city, transfer.patrolAt());
            if (transfer.phase().collecting()) keepLoaded(city, transfer.scene());
            if (transfer.phase() == Phase.INTAKE || transfer.phase() == Phase.SERVING) {
                keepLoaded(city, NapoliPrison.WING);
                for (var rider : riders) keepLoaded(city, rider.blockPosition());
                var incidents = city.getAttachedOrElse(CityPublicOrder.INCIDENTS, Map.of());
                for (var id : transfer.riders()) {
                    var incident = incidents.get(id.toString());
                    if (incident != null) keepLoaded(city, incident.cell());
                }
            }
        }
        if (!city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(transfer.patrolAt()))) return;

        if (transfer.phase() == Phase.INTAKE) {
            intake(city, transfer, riders, now);
            return;
        }
        if (transfer.phase() == Phase.SERVING) {
            if (riders.stream().noneMatch(rider -> CityPublicOrder.jailed(city, rider.getUUID()))
                    && cellsLoaded(city, transfer)) finish(city, transfer, null);
            return;
        }
        var patrol = city.getEntity(transfer.patrolId()) instanceof CityVehicle car && car.isAlive() ? car : null;
        if (riders.isEmpty() || transfer.phase().collecting() && now - transfer.since() >= PICKUP_LIMIT) {
            finish(city, transfer, patrol);
            return;
        }
        if (patrol == null) {
            if (transfer.phase() != Phase.DISPATCH) {
                var scene = riders.getFirst().blockPosition();
                city.setAttached(TRANSFER, new Transfer(transfer.bike(), transfer.riders(), scene, scene, scene,
                        Phase.DISPATCH, now, transfer.offence()));
            } else if (now % 20 == 0) dispatch(city, transfer, now);
            return;
        }
        if (!ChunkPos.containing(patrol.blockPosition()).equals(ChunkPos.containing(transfer.patrolAt()))) {
            transfer = transfer.track(patrol.blockPosition());
            city.setAttached(TRANSFER, transfer);
        }
        if (!patrol.ensureDriver(city, NapoliResident.Role.CARABINIERE, Component.literal("Agente di scorta"))) {
            RoadDriving.stop(patrol);
            return;
        }
        switch (transfer.phase()) {
            case APPROACH -> approach(city, transfer, patrol, riders, now);
            case BOARD -> board(city, transfer, patrol, riders, now);
            case DRIVE -> drive(city, transfer, patrol, riders, now);
            default -> { }
        }
    }

    private static void dispatch(ServerLevel city, Transfer transfer, long now) {
        var pickup = PhoneServices.roadStop(city, transfer.scene(), DROP_OFF, CABIN);
        if (pickup == null) return;
        var from = PhoneServices.dispatchStop(city, pickup.position(), CABIN);
        if (from == null && now - transfer.since() >= 80) {
            for (var direction : Direction.Plane.HORIZONTAL) {
                var side = transfer.scene().relative(direction, 20);
                from = PhoneServices.roadStop(city, side, pickup.position(), CABIN);
                if (from != null && pickup.position().distSqr(from.position()) >= 12 * 12) break;
                from = null;
            }
        }
        if (from == null || !city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(from.position()))) return;
        var car = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT);
        if (car == null) return;
        var at = Vec3.atBottomCenterOf(from.position());
        car.setUUID(transfer.patrolId());
        car.setAttached(PATROL, true);
        car.serviceKind(2);
        car.snapTo(at.x, at.y, at.z, from.facing().toYRot(), 0);
        car.setCustomName(Component.literal("Carabinieri · Pattuglia di custodia"));
        if (!RealSlope.room(city,car) || !city.addFreshEntity(car)) return;
        city.setAttached(TRANSFER, new Transfer(transfer.bike(), transfer.riders(), transfer.scene(),
                pickup.position(), from.position(), Phase.APPROACH, now, transfer.offence()));
    }

    private static void approach(ServerLevel city, Transfer transfer, CityVehicle patrol, List<NapoliResident> riders, long now) {
        var result = RoadDriving.serviceTrip(patrol, city, transfer.pickup(), SPEED * patrol.mechanics().speedFactor(), 1.4);
        // In a narrow street the stopped scooter itself bars the way to the kerb: close by is close enough.
        boolean behind = RoadDriving.stoppedFor(patrol, now, 30) && patrol.blockPosition().distSqr(transfer.scene()) <= 9 * 9;
        if (result != RoadDriving.Result.ARRIVED && !behind) return;
        for (var rider : riders) {
            if (rider.isPassenger()) rider.stopRiding();
            rider.setNoAi(false);
        }
        if (city.getEntity(transfer.bike()) instanceof Motorino bike) bike.discard();
        city.setAttached(TRANSFER, transfer.at(Phase.BOARD, patrol.blockPosition(), now));
    }

    private static void board(ServerLevel city, Transfer transfer, CityVehicle patrol, List<NapoliResident> riders, long now) {
        RoadDriving.stop(patrol);
        for (var rider : riders) {
            if (rider.getVehicle() == patrol) continue;
            var door = door(city, patrol, rider, Set.of(), false);
            if (door == null) continue;
            if (Vec3.atBottomCenterOf(door).distanceToSqr(rider.position()) <= 2.2 * 2.2 && rider.hasLineOfSight(patrol)) {
                if (rider.startRiding(patrol, false, false)) rider.getNavigation().stop();
            } else if (now % 8 == 0) {
                CityDomestic.move(rider, door);
            }
        }
        if (riders.stream().allMatch(rider -> rider.getVehicle() == patrol))
            city.setAttached(TRANSFER, transfer.at(Phase.DRIVE, patrol.blockPosition(), now));
    }

    private static void drive(ServerLevel city, Transfer transfer, CityVehicle patrol, List<NapoliResident> riders, long now) {
        if (riders.stream().anyMatch(rider -> rider.getVehicle() != patrol)) {
            RoadDriving.stop(patrol);
            city.setAttached(TRANSFER, transfer.at(Phase.BOARD, patrol.blockPosition(), now));
            return;
        }
        var result = RoadDriving.serviceTrip(patrol, city, DROP_OFF, SPEED * patrol.mechanics().speedFactor(), 2.5);
        if (result == RoadDriving.Result.ARRIVED && dismount(city, patrol, riders)) {
            beginIntake(city, transfer, patrol, now);
        } else if (now - transfer.since() >= DRIVE_LIMIT || RoadDriving.stoppedFor(patrol, now, 300)) {
            // Same recovery as player custody when a blocked street prevents a normal arrival.
            if (recoverAtGate(city, riders)) beginIntake(city, transfer, patrol, now);
        }
    }

    private static boolean dismount(ServerLevel city, CityVehicle patrol, List<NapoliResident> riders) {
        Set<BlockPos> claimed = new HashSet<>();
        var doors = new ArrayList<BlockPos>();
        for (var rider : riders) {
            var at = door(city, patrol, rider, claimed, true);
            if (at == null) return false;
            claimed.add(at);
            doors.add(at);
        }
        for (int i = 0; i < riders.size(); i++) place(riders.get(i), doors.get(i));
        return true;
    }

    private static BlockPos door(ServerLevel city, CityVehicle car, NapoliResident rider, Set<BlockPos> claimed, boolean unloading) {
        BlockPos best = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (double side : new double[]{-2.0, 2.0, -2.8, 2.8}) for (double along : new double[]{-.9, .15, -1.9}) {
            var at = BlockPos.containing(VehicleCabin.world(car.position(), car.getYRot(), new Vec3(side, 0, along)));
            if (claimed.contains(at) || !PlayerNavigator.free(city, at)) continue;
            var feet = Vec3.atBottomCenterOf(at);
            var box = rider.getBoundingBox().move(feet.subtract(rider.position()));
            if (box.intersects(car.getBoundingBox()) || RealSlope.blocked(city, rider, box)
                    || unloading && !city.getEntities(rider, box, RoadTraffic::obstacle).isEmpty()) continue;
            double distance = at.distToCenterSqr(unloading ? Vec3.atBottomCenterOf(Carabinieri.RELEASE) : rider.position());
            if (distance < nearest) {
                nearest = distance;
                best = at;
            }
        }
        return best;
    }

    private static boolean recoverAtGate(ServerLevel city, List<NapoliResident> riders) {
        keepLoaded(city, Carabinieri.RELEASE);
        var spots = new ArrayList<BlockPos>();
        for (var at : List.of(Carabinieri.RELEASE.west(), Carabinieri.RELEASE.east(),
                Carabinieri.RELEASE, Carabinieri.RELEASE.north())) {
            if (PlayerNavigator.free(city, at)) spots.add(at);
        }
        if (spots.size() < riders.size()) return false;
        for (int i = 0; i < riders.size(); i++) place(riders.get(i), spots.get(i));
        return true;
    }

    private static void place(NapoliResident rider, BlockPos at) {
        rider.stopRiding();
        var point = Vec3.atBottomCenterOf(at);
        rider.snapTo(point.x, point.y, point.z, 0, 0);
        rider.getNavigation().stop();
    }

    private static void beginIntake(ServerLevel city, Transfer transfer, CityVehicle car, long now) {
        city.setAttached(TRANSFER, transfer.at(Phase.INTAKE, Carabinieri.RELEASE, now));
        car.discardServiceDrivers();
        car.discard();
        keepLoaded(city, NapoliPrison.WING);
    }

    private static void intake(ServerLevel city, Transfer transfer, List<NapoliResident> riders, long now) {
        var incidents = city.getAttachedOrElse(CityPublicOrder.INCIDENTS, Map.of());
        for (var rider : riders) {
            var incident = incidents.get(rider.getStringUUID());
            if (incident == null || incident.release() >= 0) continue;
            if (now + incident.release() >= INTAKE_LIMIT && PlayerNavigator.free(city, incident.cell()))
                place(rider, incident.cell());
            return;
        }
        for (var rider : riders) {
            var incident = incidents.get(rider.getStringUUID());
            if (incident != null && incident.release() != 0) continue;
            CityPublicOrder.detain(city, rider, transfer.offence(), Carabinieri.assignCell(city, rider));
            return;
        }
        if (transfer.parade() && !riders.isEmpty()) for (var observer : city.getPlayers(p -> Carabinieri.RELEASE.distToCenterSqr(p.position()) < 48 * 48)) {
            NapoliNotice.show(observer, Component.translatable("napuli.casco.carcere", riders.size()));
            Carabinieri.title(observer, "napuli.casco.carcere.title", "napuli.casco.carcere.sub");
        }
        if (riders.isEmpty() && cellsLoaded(city, transfer)) finish(city, transfer, null);
        else city.setAttached(TRANSFER, transfer.at(Phase.SERVING, Carabinieri.RELEASE, now));
    }

    private static boolean cellsLoaded(ServerLevel city, Transfer transfer) {
        var incidents = city.getAttachedOrElse(CityPublicOrder.INCIDENTS, Map.of());
        for (var id : transfer.riders()) {
            var incident = incidents.get(id.toString());
            if (incident != null && !city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(incident.cell()))) return false;
        }
        return true;
    }

    private static void finish(ServerLevel city, Transfer transfer, CityVehicle patrol) {
        if (patrol != null) {
            patrol.discardServiceDrivers();
            patrol.discard();
        }
        if (city.getEntity(transfer.bike()) instanceof Motorino bike) bike.discard();
        if (!transfer.parade()) for (var id : transfer.riders()) {
            if (city.getEntity(id) instanceof NapoliResident suspect) suspect.removeTag(ARRESTED);
        }
        city.removeAttached(TRANSFER);
    }

    private static void keepLoaded(ServerLevel city, BlockPos at) {
        city.getChunkSource().addTicketWithRadius(TICKET, ChunkPos.containing(at), 2);
    }

    private ParadeCustody() {}
}
