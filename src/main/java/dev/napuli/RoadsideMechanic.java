package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static dev.napuli.CityText.t;

/** A service truck leaves its workshop, carries the original vehicle and returns under its own power. */
final class RoadsideMechanic {
    static final int PRICE = 12;
    private static final long REQUEST_TICKS = 6000;
    private static final int ROADSIDE_TICKS = 70, WORKSHOP_TICKS = 140;
    private static final double EMPTY_SPEED = .64, LOADED_SPEED = .48;
    private static final float WORKSHOP_CONDITION = .20f;
    private static final int RAMP_REACH = 6;
    static final BlockPos WORKSHOP = NapoliMunicipio.GARAGE.west(2).south(2);
    private static final Direction EXIT = Direction.SOUTH;

    record Request(UUID vehicle, long expires) {
        static final Codec<Request> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("vehicle").forGetter(Request::vehicle),
                Codec.LONG.fieldOf("expires").forGetter(Request::expires)).apply(i, Request::new));
    }

    private enum Stage {
        APPROACH, INSPECT, LOAD, RETURN_LOADED, UNLOAD, WORKSHOP, REBOARD, RETURN;
        static final Codec<Stage> CODEC = Codec.STRING.xmap(Stage::valueOf, Stage::name);
        boolean committed() { return this == LOAD || this == RETURN_LOADED || this == UNLOAD || this == WORKSHOP; }
    }

    static boolean onCall(CityVehicle truck) {
        var run = truck.getAttached(RUN);
        return run != null && (run.stage() == Stage.APPROACH || run.stage() == Stage.RETURN_LOADED);
    }

    private record Run(UUID customer, UUID vehicle, BlockPos stop, Direction facing, Stage stage, long since) {
        static final Codec<Run> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("customer").forGetter(Run::customer), UUIDUtil.CODEC.fieldOf("vehicle").forGetter(Run::vehicle),
                BlockPos.CODEC.fieldOf("stop").forGetter(Run::stop), Direction.CODEC.fieldOf("facing").forGetter(Run::facing),
                Stage.CODEC.fieldOf("stage").forGetter(Run::stage), Codec.LONG.fieldOf("since").forGetter(Run::since)).apply(i, Run::new));
        Run at(Stage next, long time) { return new Run(customer, vehicle, stop, facing, next, time); }
    }

    private record Fleet(BlockPos lastPosition, boolean working) {
        static final Codec<Fleet> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("position").forGetter(Fleet::lastPosition),
                Codec.BOOL.fieldOf("working").forGetter(Fleet::working)).apply(i, Fleet::new));
    }
    private record Pickup(BlockPos stop, Direction facing) {}
    private record Collection(UUID vehicle, BlockPos position) {
        static final Codec<Collection> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.CODEC.fieldOf("vehicle").forGetter(Collection::vehicle),
                BlockPos.CODEC.fieldOf("position").forGetter(Collection::position)).apply(i, Collection::new));
    }

    private static final AttachmentType<Request> REQUEST = AttachmentRegistry.<Request>builder()
            .persistent(Request.CODEC).buildAndRegister(Napuli.id("roadside_repair_request"));
    private static final AttachmentType<Run> RUN = AttachmentRegistry.<Run>builder()
            .persistent(Run.CODEC).buildAndRegister(Napuli.id("roadside_tow_run"));
    private static final AttachmentType<Fleet> FLEET = AttachmentRegistry.<Fleet>builder()
            .persistent(Fleet.CODEC).buildAndRegister(Napuli.id("roadside_tow_fleet"));
    private static final AttachmentType<BlockPos> BAY = AttachmentRegistry.<BlockPos>builder()
            .persistent(BlockPos.CODEC).buildAndRegister(Napuli.id("roadside_tow_bay"));
    private static final AttachmentType<UUID> CREW = AttachmentRegistry.<UUID>builder()
            .persistent(UUIDUtil.CODEC).buildAndRegister(Napuli.id("roadside_tow_crew"));
    private static final AttachmentType<UUID> TRUCK = AttachmentRegistry.<UUID>builder()
            .persistent(UUIDUtil.CODEC).buildAndRegister(Napuli.id("roadside_crew_truck"));
    private static final AttachmentType<Long> RETRY = AttachmentRegistry.create(Napuli.id("roadside_repair_retry"));
    private static final AttachmentType<TripPath> TRIP_PATH = AttachmentRegistry.create(Napuli.id("roadside_trip_path"));
    private static final class TripPath {
        BlockPos goal, waypoint, avoided;
        long nextPlan;
    }
    private static final AttachmentType<Pickup> DROP_OFF = AttachmentRegistry.create(Napuli.id("roadside_workshop_dropoff"));
    private static final AttachmentType<Map<String, Collection>> COLLECTIONS = AttachmentRegistry.<Map<String, Collection>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Collection.CODEC)).buildAndRegister(Napuli.id("roadside_workshop_collections"));
    private static final TicketType ROUTE_TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, Napuli.id("roadside_route"),
            new TicketType(90, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE
                    | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED));

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(NapoliMap.LEVEL);
            if (city != null && server.getTickCount() % 20 == 0) {
                var fleet = city.getAttached(FLEET);
                if (fleet != null && fleet.working() && city.getEntity(identity(WORKSHOP)) == null) {
                    var chunk = ChunkPos.containing(fleet.lastPosition());
                    keepLoaded(city, fleet.lastPosition());
                    if (city.areEntitiesActuallyLoadedAndTicking(chunk) && city.getEntity(identity(WORKSHOP)) == null)
                        city.removeAttached(FLEET);
                } else if (fleet == null && !city.players().isEmpty() && city.hasChunkAt(WORKSHOP)) {
                    dispatchFromBay(city, WORKSHOP);
                }
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, city) -> {
            if (entity instanceof CityVehicle truck && truck.towTruck() && WORKSHOP.equals(truck.getAttached(BAY))
                    && entity.getRemovalReason() != null && entity.getRemovalReason().shouldDestroy()) city.removeAttached(FLEET);
        });
    }

    static boolean request(ServerPlayer player) {
        if (pending(player)) return reply(player, "pending");
        var vehicle = target(player);
        if (vehicle == null) return reply(player, "no_vehicle");
        var condition = VehicleMechanics.of(vehicle);
        if (!condition.stationary()) return reply(player, "park_first");
        if (condition.condition() >= 1) return reply(player, "healthy");
        if (NapoliStreet.cash(player) < PRICE) return reply(player, "need_cash", PRICE);
        player.setAttached(REQUEST, new Request(vehicle.getUUID(), player.level().getGameTime() + REQUEST_TICKS));
        player.removeAttached(RETRY);
        Phones.feedback(player, t("phone.mechanic.ordered", vehicleName(vehicle), PRICE));
        return true;
    }

    private static Mob target(ServerPlayer player) {
        if (player.getVehicle() instanceof Mob mobility && serviceable(player, mobility)) return mobility;
        var start = player.getEyePosition();
        var end = start.add(player.getLookAngle().scale(8));
        return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(8, 3, 8),
                vehicle -> serviceable(player, vehicle) && player.distanceToSqr(vehicle) <= 64 && player.hasLineOfSight(vehicle)).stream()
                .min(Comparator.<Mob, Boolean>comparing(vehicle -> vehicle.getBoundingBox().clip(start, end).isEmpty())
                        .thenComparing(vehicle -> VehicleMechanics.of(vehicle).condition() >= 1)
                        .thenComparingDouble(player::distanceToSqr)).orElse(null);
    }

    private static boolean serviceable(ServerPlayer player, Mob vehicle) {
        if (!vehicle.isAlive() || vehicle.level() != player.level() || !VehicleMechanics.supported(vehicle)
                || CityMobility.managed(vehicle) || PoliceVehicles.managed(vehicle)) return false;
        if (vehicle instanceof CityVehicle car && (car.serviceKind() != 0 || car.taxiId() != null || !car.networkKey().isEmpty())) return false;
        var stolen = vehicle.getAttached(VehicleTheft.STOLEN);
        if (stolen != null && VehicleTheft.taken(vehicle)) return player.getUUID().equals(stolen.driver());
        if (vehicle instanceof CityVehicle car) return car.isOwner(player);
        var owner = vehicle.getAttached(ScooterGarage.OWNER);
        return player.getUUID().equals(owner) || owner == null && vehicle.getControllingPassenger() == player;
    }

    static void dispatch(ServerPlayer player) {
        collectDeferred(player);
        dispatch(player, WORKSHOP);
    }

    static void dispatch(ServerPlayer player, BlockPos bay) {
        var request = player.getAttached(REQUEST);
        if (request == null) return;
        var city = player.level();
        long now = city.getGameTime();
        var truck = city.getEntity(identity(bay)) instanceof CityVehicle cab ? cab : null;
        var fleet = WORKSHOP.equals(bay) ? city.getAttached(FLEET) : null;
        if (truck == null && fleet != null && fleet.working()) return;
        var running = truck == null ? null : truck.getAttached(RUN);
        if (running != null && running.customer().equals(player.getUUID()) && running.stage().committed()) return;
        if (!CarItem.canUse(player)) { cancel(player, "cancelled"); return; }
        if (now >= request.expires()) { cancel(player, "expired"); return; }
        if (!(city.getEntity(request.vehicle()) instanceof Mob vehicle) || !serviceable(player, vehicle)
                || player.distanceToSqr(vehicle) > 24 * 24) { cancel(player, "vehicle_left"); return; }
        var condition = VehicleMechanics.of(vehicle);
        if (condition.condition() >= 1) { cancel(player, "healthy"); return; }
        if (running != null || now < player.getAttachedOrElse(RETRY, 0L) || !condition.stationary()) return;
        player.setAttached(RETRY, now + 40);
        var pickup = pickup(city, vehicle, condition.condition() <= WORKSHOP_CONDITION, bay, null);
        if (pickup == null) { cancel(player, "truck_access"); return; }
        if (truck == null && bay.distToCenterSqr(player.position()) >= 16 * 16) truck = dispatchFromBay(city, bay);
        if (truck == null) return;
        var driver = worker(truck, city);
        if (driver == null || driver.getVehicle() != truck) return;
        stage(truck, new Run(player.getUUID(), vehicle.getUUID(), pickup.stop(), pickup.facing(), Stage.APPROACH, now));
        reply(player, "truck_on_way");
    }

    private static CityVehicle dispatchFromBay(ServerLevel city, BlockPos bay) {
        var fleet = WORKSHOP.equals(bay) ? city.getAttached(FLEET) : null;
        var anchor = fleet == null ? bay : fleet.lastPosition();
        keepLoaded(city, anchor);
        var chunk = ChunkPos.containing(anchor);
        if (!city.areEntitiesActuallyLoadedAndTicking(chunk)) return null;
        if (fleet != null && !anchor.equals(bay)) return null;
        if (city.getEntity(identity(bay)) != null || !ResidentArrival.unobserved(city, bay)) return null;
        var truck = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT);
        if (truck == null || !RoadDriving.fits(city, bay, VehicleCabin.TOW_TRUCK.width(), VehicleCabin.TOW_TRUCK.height())) return null;
        truck.setUUID(identity(bay));
        truck.serviceKind(3);
        truck.setAttached(BAY, bay);
        var at = Vec3.atBottomCenterOf(bay);
        truck.snapTo(at.x, at.y, at.z, EXIT.toYRot(), 0);
        if (!clear(city, truck, truck.getBoundingBox(), null) || !city.addFreshEntity(truck)) return null;
        var mechanic = NapoliResident.create(city, NapoliResident.Role.SHIFT_WORKER, bay, EXIT.toYRot());
        mechanic.setCustomName(t("phone.mechanic.driver"));
        mechanic.setAttached(TRUCK, truck.getUUID());
        truck.setAttached(CREW, mechanic.getUUID());
        if (city.addFreshEntity(mechanic) && mechanic.startRiding(truck, true, false)) {
            if (WORKSHOP.equals(bay)) city.setAttached(FLEET, new Fleet(bay, false));
            return truck;
        }
        mechanic.discard();
        truck.discard();
        return null;
    }

    private static Pickup pickup(ServerLevel city, Mob vehicle, boolean tow, BlockPos from, BlockPos previous) {
        var center = vehicle.blockPosition();
        if (tow) {
            return Direction.Plane.HORIZONTAL.stream().map(facing -> new Pickup(center.relative(facing, RAMP_REACH), facing))
                    .filter(option -> !option.stop().equals(previous))
                    .sorted(Comparator.comparingDouble(option -> option.stop().distSqr(from)))
                    .filter(option -> truckStop(city, option.stop(), option.facing(), vehicle)
                            && rampClear(city, Vec3.atBottomCenterOf(option.stop()), option.facing().toYRot(), vehicle, null))
                    .findFirst().orElse(null);
        }
        var candidates = new ArrayList<BlockPos>();
        for (var at : BlockPos.betweenClosed(center.offset(-9,-1,-9), center.offset(9,1,9))) {
            if (!at.equals(previous) && at.distSqr(center) >= 25 && at.distSqr(center) <= 81 && RoadDriving.paved(city, at)) candidates.add(at.immutable());
        }
        candidates.sort(Comparator.comparingDouble(center::distSqr));
        for (var stop : candidates) {
            for (var facing : Direction.Plane.HORIZONTAL) if (truckStop(city, stop, facing, vehicle)) return new Pickup(stop, facing);
        }
        return null;
    }

    private static boolean truckStop(ServerLevel city, BlockPos at, Direction facing, Mob vehicle) {
        var layout = VehicleCabin.TOW_TRUCK;
        return RoadDriving.fits(city, at, layout.width(), layout.height())
                && clear(city, vehicle, CityVehicle.roadBox(Vec3.atBottomCenterOf(at), facing.toYRot(), layout).inflate(.12,0,.12), null)
                && !vehicle.getBoundingBox().intersects(CityVehicle.roadBox(Vec3.atBottomCenterOf(at), facing.toYRot(), layout));
    }

    static void tickTruck(CityVehicle truck, ServerLevel city) {
        var bay = truck.getAttached(BAY);
        var run = truck.getAttached(RUN);
        if (bay == null || run == null) return;
        long now = city.getGameTime();
        if (now % 10 == 0) keepLoaded(city, truck.blockPosition());
        var chunk = ChunkPos.containing(truck.blockPosition());
        var last = city.getAttached(FLEET);
        if (WORKSHOP.equals(bay) && (last == null || !chunk.equals(ChunkPos.containing(last.lastPosition()))))
            city.setAttached(FLEET, new Fleet(truck.blockPosition(), true));

        var mechanic = worker(truck, city);
        var player = city.getServer().getPlayerList().getPlayer(run.customer());
        if (player != null && player.level() != city) player = null;
        var vehicle = city.getEntity(run.vehicle()) instanceof Mob mob ? mob : null;
        if (run.stage() == Stage.RETURN) {
            if (drive(truck, mechanic, city, bay, EMPTY_SPEED)) finishAtBay(truck, city, bay);
            return;
        }
        if (run.stage() == Stage.REBOARD) {
            if (board(truck, mechanic)) stage(truck, run.at(Stage.RETURN, now));
            return;
        }
        if (run.stage() == Stage.APPROACH || run.stage() == Stage.INSPECT) {
            if (player == null || !pending(player) || vehicle == null || !serviceable(player, vehicle)) {
                stage(truck, run.at(Stage.REBOARD, now));
                return;
            }
        }
        if (mechanic == null || !mechanic.isAlive() || vehicle == null || !vehicle.isAlive()) {
            if (player != null) cancel(player, "expired");
            return;
        }

        switch (run.stage()) {
            case APPROACH -> {
                var condition = VehicleMechanics.of(vehicle);
                boolean tow = condition.condition() <= WORKSHOP_CONDITION;
                boolean moved = tow ? !vehicle.blockPosition().relative(run.facing(), RAMP_REACH).equals(run.stop())
                        : run.stop().distToCenterSqr(vehicle.position()) > 10 * 10;
                if (moved && condition.stationary() && now % 20 == 0) {
                    var updated = pickup(city, vehicle, tow, truck.blockPosition(), null);
                    if (updated != null) stage(truck, new Run(run.customer(), run.vehicle(), updated.stop(), updated.facing(), Stage.APPROACH, now));
                    return;
                }
                if (drive(truck, mechanic, city, run.stop(), EMPTY_SPEED) && (!tow || face(truck, city, run.facing()))) {
                    mechanic.stopRiding();
                    moveWorker(mechanic, city, vehicle);
                    stage(truck, run.at(Stage.INSPECT, now));
                    reply(player, "truck_here");
                } else if (now % 80 == 0 && RoadDriving.stoppedFor(truck, now, 160)) {
                    var alternate = pickup(city, vehicle, tow, truck.blockPosition(), run.stop());
                    if (alternate != null) stage(truck, new Run(run.customer(), run.vehicle(), alternate.stop(), alternate.facing(), Stage.APPROACH, now));
                }
            }
            case INSPECT -> inspect(truck, city, run, mechanic, vehicle, player, now);
            case LOAD -> {
                if (truck.winchProgress() < 1) stepRamp(truck, vehicle, .025f);
                else if (board(truck, mechanic)) {
                    stage(truck, run.at(Stage.RETURN_LOADED, now));
                    if (player != null) reply(player, "towing", bay.toShortString());
                }
            }
            case RETURN_LOADED -> {
                var drop = workshopStop(truck, city, bay, vehicle, now);
                if (drop != null && drive(truck, mechanic, city, drop.stop(), LOADED_SPEED) && face(truck, city, drop.facing())
                        && rampClear(city, truck.position(), truck.getYRot(), vehicle, truck)) stage(truck, run.at(Stage.UNLOAD, now));
            }
            case UNLOAD -> {
                if (truck.winchProgress() > 0) stepRamp(truck, vehicle, -.025f);
                else {
                    vehicle.stopRiding();
                    truck.winchProgress(-1);
                    mechanic.stopRiding();
                    stage(truck, run.at(Stage.WORKSHOP, now));
                    if (player != null) reply(player, "workshop", vehicle.blockPosition().toShortString());
                }
            }
            case WORKSHOP -> {
                if (!beside(mechanic, vehicle)) {
                    if (now % 10 == 0) { moveWorker(mechanic, city, vehicle); truck.setAttached(RUN, run.at(Stage.WORKSHOP, now)); }
                    return;
                }
                mechanic.getLookControl().setLookAt(vehicle, 30, 30);
                if (now - run.since() < WORKSHOP_TICKS) { if (now % 25 == 0) mechanic.animate(CityGestures.Gesture.EXAMINE, 26); return; }
                if (player != null && NapoliStreet.cash(player) >= PRICE) finishRepair(player, vehicle, true);
                else {
                    collection(city, run.customer(), new Collection(vehicle.getUUID(), vehicle.blockPosition()));
                    if (player != null) reply(player, "need_cash", PRICE);
                }
                stage(truck, run.at(Stage.REBOARD, now));
            }
            default -> { }
        }
    }

    private static void inspect(CityVehicle truck, ServerLevel city, Run run, NapoliResident mechanic, Mob vehicle, ServerPlayer player, long now) {
        var condition = VehicleMechanics.of(vehicle);
        if (!condition.stationary() || !beside(mechanic, vehicle)) {
            if (now % 10 == 0) {
                moveWorker(mechanic, city, vehicle);
                truck.setAttached(RUN, run.at(Stage.INSPECT, now));
            }
            return;
        }
        mechanic.getLookControl().setLookAt(vehicle, 30, 30);
        if (now - run.since() < ROADSIDE_TICKS) {
            mechanic.getNavigation().stop();
            if (now % 25 == 0) mechanic.animate(CityGestures.Gesture.EXAMINE, 26);
            return;
        }
        if (condition.condition() > WORKSHOP_CONDITION) {
            mechanic.getNavigation().stop();
            finishRepair(player, vehicle, false);
            stage(truck, run.at(Stage.REBOARD, now));
            return;
        }
        if (vehicle.isVehicle()) { if (now % 100 == 0) reply(player, "leave_vehicle"); return; }
        if (!rampClear(city, truck.position(), truck.getYRot(), vehicle, truck)) {
            if (now % 10 == 0) stepAside(city, truck, mechanic);
            if (now - run.since() > 220) cancel(player, "truck_access");
            return;
        }
        mechanic.getNavigation().stop();
        var feet = rampPosition(truck, 0);
        var offset = feet.subtract(vehicle.position());
        if (offset.lengthSqr() > .09 * .09) {
            if (offset.lengthSqr() > 2.25 || !moveToRamp(city, vehicle, offset, truck)) cancel(player, "truck_access");
            return;
        }
        truck.winchProgress(0);
        if (vehicle.startRiding(truck, false, false)) {
            stage(truck, run.at(Stage.LOAD, now));
            reply(player, "loading");
        } else truck.winchProgress(-1);
    }

    private static boolean moveToRamp(ServerLevel city, Mob vehicle, Vec3 offset, CityVehicle truck) {
        var motion = offset.normalize().scale(Math.min(.04, offset.length()));
        var moved = vehicle.getBoundingBox().move(motion);
        if (!clear(city, vehicle, moved, truck)) return false;
        vehicle.move(MoverType.SELF, motion);
        return true;
    }

    private static boolean drive(CityVehicle truck, NapoliResident mechanic, ServerLevel city, BlockPos goal, double speed) {
        if (!board(truck, mechanic)) {
            RoadDriving.stop(truck);
            return false;
        }
        var path = truck.getAttachedOrCreate(TRIP_PATH, TripPath::new);
        long now = city.getGameTime();
        if (!goal.equals(path.goal)) {
            path.goal = goal;
            path.waypoint = path.avoided = null;
            path.nextPlan = now;
        }
        if (path.waypoint == null && now >= path.nextPlan && truck.blockPosition().distSqr(goal) > 56 * 56) {
            path.nextPlan = now + 60;
            var route = RoadDriving.serviceStreets(city, truck, goal, speed, path.avoided);
            if (route.size() > 1) {
                var first = route.getFirst();
                var waypoint = truck.blockPosition().distSqr(first) > 14 * 14 ? first : route.get(1);
                if (!waypoint.equals(path.avoided)) path.waypoint = waypoint;
            }
        }
        var waypoint = path.waypoint;
        var result = RoadDriving.advance(truck, city, waypoint == null ? goal : waypoint, speed, waypoint == null ? .18 : 4);
        if (waypoint == null) return result == RoadDriving.Result.ARRIVED;
        if (result == RoadDriving.Result.ARRIVED) {
            path.waypoint = null;
            path.nextPlan = now;
        } else if (RoadDriving.stoppedFor(truck, now, 120)) {
            path.avoided = waypoint;
            path.waypoint = null;
            path.nextPlan = now;
        }
        return false;
    }

    private static Pickup workshopStop(CityVehicle truck, ServerLevel city, BlockPos bay, Mob cargo, long now) {
        var standard = new Pickup(bay, EXIT.getOpposite());
        if (bay.distToCenterSqr(truck.position()) > 22 * 22) return standard;
        var chosen = truck.getAttached(DROP_OFF);
        if (chosen != null && !RoadDriving.stoppedFor(truck, now, 100)) return chosen;
        if (now % 10 != 0) return null;
        if (unloadSpace(city, truck, cargo, standard)) chosen = standard;
        else {
            var alternatives = new ArrayList<BlockPos>();
            for (var at : BlockPos.betweenClosed(bay.offset(-5,0,-1), bay.offset(5,0,9))) {
                if (at.distSqr(bay) <= 9 * 9 && RoadDriving.paved(city, at)) alternatives.add(at.immutable());
            }
            alternatives.sort(Comparator.comparingDouble(bay::distSqr));
            chosen = alternatives.stream().flatMap(at -> Direction.Plane.HORIZONTAL.stream().map(facing -> new Pickup(at, facing)))
                    .filter(drop -> unloadSpace(city, truck, cargo, drop)).findFirst().orElse(null);
        }
        if (chosen != null) truck.setAttached(DROP_OFF, chosen);
        return chosen;
    }

    private static boolean unloadSpace(ServerLevel city, CityVehicle truck, Mob cargo, Pickup drop) {
        var layout = truck.cabin();
        var at = Vec3.atBottomCenterOf(drop.stop());
        return RoadDriving.fits(city, drop.stop(), layout.width(), layout.height())
                && clear(city, truck, CityVehicle.roadBox(at, drop.facing().toYRot(), layout), cargo)
                && rampClear(city, at, drop.facing().toYRot(), cargo, truck);
    }

    private static boolean face(CityVehicle truck, ServerLevel city, Direction facing) {
        float turn = Mth.wrapDegrees(facing.toYRot() - truck.getYRot());
        return Math.abs(turn) < .1 || RoadDriving.orient(city, truck, turn) && Math.abs(turn) <= 15;
    }

    static Vec3 rampPosition(CityVehicle truck, float progress) {
        return rampPosition(truck.position(), truck.getYRot(), progress);
    }

    private static Vec3 rampPosition(Vec3 base, float rotation, float progress) {
        double p = Math.clamp(progress, 0, 1);
        return VehicleCabin.world(base, rotation, new Vec3(0, .88 * Math.min(1, p * 1.65), Mth.lerp(p, -RAMP_REACH, -1.02)));
    }

    private static boolean rampClear(ServerLevel city, Vec3 base, float rotation, Mob cargo, CityVehicle truck) {
        for (float progress : new float[]{0, .25f, .5f, .75f, 1}) {
            var at = rampPosition(base, rotation, progress);
            if (progress == 0 && !city.getBlockState(BlockPos.containing(at).below()).isSolid()) return false;
            var box = cargo instanceof CityVehicle car ? CityVehicle.roadBox(at, rotation, car.cabin())
                    : cargo.getBoundingBox().move(at.subtract(cargo.position()));
            if (city.getBlockCollisions(cargo, box.deflate(.01)).iterator().hasNext()) return false;
            if (truck != null && !city.getEntities(cargo, box, other -> other != truck && RoadTraffic.obstacle(other)).isEmpty()) return false;
        }
        return true;
    }

    private static boolean clear(ServerLevel city, Entity actor, AABB volume, Entity ignored) {
        if (city.getBlockCollisions(actor, volume.deflate(.01)).iterator().hasNext()) return false;
        return city.getEntities(actor, volume, other -> other != ignored && RoadTraffic.obstacle(other)).isEmpty();
    }

    private static void stepRamp(CityVehicle truck, Mob vehicle, float step) {
        truck.winchProgress(Math.clamp(truck.winchProgress() + step, 0, 1));
        truck.positionRider(vehicle);
    }

    private static boolean beside(NapoliResident worker, Mob cargo) { return worker.distanceToSqr(cargo) <= 3.9 * 3.9 && worker.hasLineOfSight(cargo); }

    private static void moveWorker(NapoliResident worker, ServerLevel city, Mob vehicle) {
        var center = vehicle.blockPosition();
        var spot = Direction.Plane.HORIZONTAL.stream().map(side -> center.relative(side, 2))
                .filter(at -> PlayerNavigator.free(city, at)).min(Comparator.comparingDouble(at -> at.distToCenterSqr(worker.position())));
        spot.ifPresent(at -> CityDomestic.move(worker, at));
    }

    private static void stepAside(ServerLevel city, CityVehicle truck, NapoliResident worker) {
        var spot = nearestSide(city, worker, truck, -4.7);
        if (spot != null) CityDomestic.move(worker, spot);
    }

    private static BlockPos nearestSide(ServerLevel city, NapoliResident worker, CityVehicle truck, double z) {
        var left = BlockPos.containing(VehicleCabin.world(truck.position(), truck.getYRot(), new Vec3(-2, 0, z)));
        var right = BlockPos.containing(VehicleCabin.world(truck.position(), truck.getYRot(), new Vec3(2, 0, z)));
        return List.of(left, right).stream().filter(at -> PlayerNavigator.free(city, at))
                .min(Comparator.comparingDouble(at -> at.distToCenterSqr(worker.position()))).orElse(null);
    }

    private static boolean board(CityVehicle truck, NapoliResident worker) {
        if (worker == null || !worker.isAlive()) return false;
        if (worker.getVehicle() == truck) return true;
        var city = (ServerLevel)truck.level();
        var door = nearestSide(city, worker, truck, 1.65);
        if (door == null) return false;
        if (door.distToCenterSqr(worker.position()) <= 2.8 && worker.startRiding(truck, false, false)) return true;
        if (city.getGameTime() % 10 == 0) CityDomestic.move(worker, door);
        return false;
    }

    private static void stage(CityVehicle truck, Run run) {
        truck.setAttached(RUN, run);
        if (run.stage() != Stage.RETURN_LOADED) truck.removeAttached(DROP_OFF);
        if (WORKSHOP.equals(truck.getAttached(BAY))) ((ServerLevel)truck.level()).setAttached(FLEET, new Fleet(truck.blockPosition(), true));
    }

    private static void finishAtBay(CityVehicle truck, ServerLevel city, BlockPos bay) {
        truck.removeAttached(RUN);
        if (bay.equals(WORKSHOP)) city.setAttached(FLEET, new Fleet(bay, false));
    }

    private static NapoliResident worker(CityVehicle truck, ServerLevel city) {
        var id = truck.getAttached(CREW);
        return id != null && city.getEntity(id) instanceof NapoliResident worker ? worker : null;
    }

    static boolean mayBoard(CityVehicle truck, Entity passenger) {
        if (passenger instanceof NapoliResident) return passenger.getUUID().equals(truck.getAttached(CREW));
        var run = truck.getAttached(RUN);
        return run != null && passenger.getUUID().equals(run.vehicle()) && truck.winchProgress() >= 0;
    }

    static boolean onFlatbed(Entity vehicle) { return vehicle.getVehicle() instanceof CityVehicle truck && truck.towTruck(); }
    static boolean assigned(NapoliResident worker) { return worker.hasAttached(TRUCK); }
    static boolean pending(ServerPlayer player) { return player.hasAttached(REQUEST); }

    private static void finishRepair(ServerPlayer player, Mob vehicle, boolean workshop) {
        if (NapoliStreet.cash(player) < PRICE) { cancel(player, "need_cash", PRICE); return; }
        if (VehicleMechanics.of(vehicle).repairCondition(1)) {
            player.removeAttached(REQUEST);
            player.removeAttached(RETRY);
            NapoliStreet.credit(player, -PRICE, "mechanic");
            WorkEconomy.revenue(player.level(), PRICE);
            if (workshop) reply(player, "collect", vehicleName(vehicle), PRICE, vehicle.blockPosition().toShortString());
            else reply(player, "repaired", vehicleName(vehicle), PRICE);
        } else cancel(player, "healthy");
    }

    private static void collectDeferred(ServerPlayer player) {
        var city = player.level();
        var collection = city.getAttachedOrElse(COLLECTIONS, Map.of()).get(player.getStringUUID());
        if (collection == null || NapoliStreet.cash(player) < PRICE) return;
        keepLoaded(city, collection.position());
        if (!city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(collection.position()))) return;
        collection(city, player.getUUID(), null);
        if (!(city.getEntity(collection.vehicle()) instanceof Mob vehicle) || !serviceable(player, vehicle)
                || collection.position().distToCenterSqr(vehicle.position()) > 4 * 4) return;
        finishRepair(player, vehicle, true);
    }

    private static void collection(ServerLevel city, UUID customer, Collection collection) {
        var updated = new HashMap<>(city.getAttachedOrElse(COLLECTIONS, Map.of()));
        if (collection == null) updated.remove(customer.toString());
        else updated.put(customer.toString(), collection);
        city.setAttached(COLLECTIONS, Map.copyOf(updated));
    }

    static void cancel(ServerPlayer player, String key, Object... args) {
        if (!pending(player)) return;
        var city = player.level().getServer().getLevel(NapoliMap.LEVEL);
        if (key.equals("cancelled") && city != null && city.getEntity(identity(WORKSHOP)) instanceof CityVehicle truck) {
            var run = truck.getAttached(RUN);
            if (run != null && run.customer().equals(player.getUUID()) && run.stage().committed()) { reply(player, "already_towing"); return; }
        }
        player.removeAttached(REQUEST);
        player.removeAttached(RETRY);
        reply(player, key, args);
    }

    private static void keepLoaded(ServerLevel city, BlockPos at) { city.getChunkSource().addTicketWithRadius(ROUTE_TICKET, ChunkPos.containing(at), 2); }
    static UUID identity(BlockPos bay) { return UUID.nameUUIDFromBytes(("napuli:tow_truck:" + bay.asLong()).getBytes(StandardCharsets.UTF_8)); }
    private static Component vehicleName(Entity vehicle) { return Component.translatable(vehicle instanceof Motorino ? "item.napuli.motorino" : "item.napuli.automobile"); }
    private static boolean reply(ServerPlayer player, String key, Object... args) { Phones.feedback(player, t("phone.mechanic." + key, args)); return false; }
    private RoadsideMechanic() {}
}
