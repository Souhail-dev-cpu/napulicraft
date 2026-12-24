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

/** One workshop crew. The empty trip home can yield to another call, a tow cannot. */
final class RoadsideMechanic {
    static final int PRICE = 40;
    private static final long REQUEST_TICKS = 6000;
    private static final int ROADSIDE_TICKS = 70, WORKSHOP_TICKS = 140, DISPATCH_INTERVAL = 10;
    private static final double EMPTY_SPEED = RoadDriving.TOW_EMPTY_SPEED, LOADED_SPEED = RoadDriving.TOW_LOADED_SPEED;
    private static final float WORKSHOP_CONDITION = .20f;
    private static final int RAMP_REACH = 6;
    static final BlockPos WORKSHOP = NapoliCast.GARAGE.west(2).south(2);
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
        boolean serves(ServerPlayer player, Request request) {
            return stage != Stage.RETURN && stage != Stage.REBOARD && request != null
                    && customer.equals(player.getUUID()) && vehicle.equals(request.vehicle());
        }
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

    private static final AttachmentType<BlockPos> IMPOUND = AttachmentRegistry.<BlockPos>builder()
            .persistent(BlockPos.CODEC).buildAndRegister(Napuli.id("impound_at"));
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
    private static final AttachmentType<Pickup> DROP_OFF = AttachmentRegistry.create(Napuli.id("roadside_workshop_dropoff"));
    private static final AttachmentType<Map<String, Collection>> COLLECTIONS = AttachmentRegistry.<Map<String, Collection>>builder()
            .persistent(Codec.unboundedMap(Codec.STRING, Collection.CODEC)).buildAndRegister(Napuli.id("roadside_workshop_collections"));
    private static final TicketType ROUTE_TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, Napuli.id("roadside_route"),
            new TicketType(90, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE
                    | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED));

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            var city = server.getLevel(NapoliMap.LEVEL);
            if (city == null || server.getTickCount() % DISPATCH_INTERVAL != 0) return;
            if (server.getTickCount() % 20 == 0) {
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
            dispatch(city, WORKSHOP, city.players());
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

    static void dispatch(ServerLevel city, BlockPos bay, List<ServerPlayer> callers) {
        if (callers.isEmpty()) return;
        long now = city.getGameTime();
        var truck = city.getEntity(identity(bay)) instanceof CityVehicle cab ? cab : null;
        var fleet = WORKSHOP.equals(bay) ? city.getAttached(FLEET) : null;
        var running = truck == null ? null : truck.getAttached(RUN);
        var calls = new ArrayList<ServiceCall<Mob>>();
        for (var player : callers) {
            if (player.level() != city) continue;
            if (city.hasAttached(COLLECTIONS) && CarItem.canUse(player)) collectDeferred(player);
            var request = player.getAttached(REQUEST);
            if (request == null || truck == null && fleet != null && fleet.working()) continue;
            if (running != null && running.serves(player, request) && running.stage().committed()) continue;
            if (!CarItem.canUse(player)) { cancel(player, "cancelled"); continue; }
            if (now >= request.expires()) { cancel(player, "expired"); continue; }
            if (!(city.getEntity(request.vehicle()) instanceof Mob vehicle) || !serviceable(player, vehicle)
                    || player.distanceToSqr(vehicle) > 24 * 24) { cancel(player, "vehicle_left"); continue; }
            var condition = VehicleMechanics.of(vehicle);
            if (condition.condition() >= 1) { cancel(player, "healthy"); continue; }
            if (running != null && running.stage() != Stage.RETURN || now < player.getAttachedOrElse(RETRY, 0L)
                    || !condition.stationary()) continue;
            if (NapoliStreet.cash(player) < PRICE) { cancel(player, "need_cash", PRICE); continue; }
            calls.add(new ServiceCall<>(player, vehicle, vehicle.blockPosition(), request.expires() - REQUEST_TICKS));
        }
        if (calls.isEmpty()) return;
        if (truck == null) truck = dispatchFromBay(city, bay);
        if (truck == null || truck.winchProgress() >= 0 || truck.getPassengers().size() != 1) return;
        var driver = worker(truck, city);
        if (driver == null || !driver.isAlive() || driver.getVehicle() != truck) return;
        calls.sort(ServiceCall.priority(truck.position(), now));
        for (var call : calls) {
            var vehicle = call.job();
            var player = call.customer();
            var pickup = pickup(city, vehicle, VehicleMechanics.of(vehicle).condition() <= WORKSHOP_CONDITION, truck, null);
            if (pickup == null) {
                player.setAttached(RETRY, now + 100);
                if (now - call.bookedAt() < 120) reply(player, "truck_access");
                continue;
            }
            player.removeAttached(RETRY);
            stage(truck, new Run(player.getUUID(), vehicle.getUUID(), pickup.stop(), pickup.facing(), Stage.APPROACH, now));
            reply(player, truck.blockPosition().equals(bay) ? "truck_on_way" : "truck_redirected");
            break;
        }
    }

    private static CityVehicle dispatchFromBay(ServerLevel city, BlockPos bay) {
        var fleet = WORKSHOP.equals(bay) ? city.getAttached(FLEET) : null;
        var anchor = fleet == null ? bay : fleet.lastPosition();
        keepLoaded(city, anchor);
        var chunk = ChunkPos.containing(anchor);
        if (!city.areEntitiesActuallyLoadedAndTicking(chunk)) return null;
        if (fleet != null && !anchor.equals(bay)) return null;
        if (city.getEntity(identity(bay)) != null) return null;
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

    private static Pickup pickup(ServerLevel city, Mob vehicle, boolean tow, CityVehicle truck, BlockPos previous) {
        var from = truck.blockPosition();
        var center = vehicle.blockPosition();
        if (tow) {
            Pickup best = null;
            double distance = Double.POSITIVE_INFINITY;
            for (var facing : Direction.Plane.HORIZONTAL) {
                for (int reach = RAMP_REACH - 1; reach <= RAMP_REACH + 1; reach++) {
                    for (int rise = -1; rise <= 1; rise++) {
                        var stop = center.relative(facing, reach).above(rise);
                        double score = stop.distSqr(from) + 32 * (Math.abs(reach - RAMP_REACH) + Math.abs(rise));
                        if (score >= distance || stop.equals(previous) || !truckStop(city, stop, facing, vehicle, truck)) continue;
                        var feet = Vec3.atBottomCenterOf(stop);
                        if (rampPosition(feet, facing.toYRot(), 0).distanceToSqr(vehicle.position()) > 2.25
                                || !rampClear(city, feet, facing.toYRot(), vehicle, null)) continue;
                        best = new Pickup(stop, facing);
                        distance = score;
                    }
                }
            }
            if (best != null) return best;
        }
        // The mechanic can leave the flatbed on a nearby street and finish this service on foot.
        var stop = RoadDriving.findStop(city, center, from, VehicleCabin.TOW_TRUCK, 28, 4,
                (at, direction) -> !at.equals(previous) && truckStop(city, at, direction, vehicle, truck));
        return stop == null ? null : new Pickup(stop.position(), stop.facing());
    }

    private static boolean truckStop(ServerLevel city, BlockPos at, Direction facing, Mob vehicle, CityVehicle truck) {
        var layout = VehicleCabin.TOW_TRUCK;
        return RoadDriving.fits(city, at, layout.width(), layout.height())
                && clear(city, vehicle, CityVehicle.roadBox(Vec3.atBottomCenterOf(at), facing.toYRot(), layout).inflate(.12,0,.12), truck)
                && !vehicle.getBoundingBox().intersects(CityVehicle.roadBox(Vec3.atBottomCenterOf(at), facing.toYRot(), layout));
    }

    static boolean impound(ServerLevel city, CityVehicle car, ServerPlayer owner) {
        return impound(city,car,owner,WORKSHOP);
    }

    static boolean impound(ServerLevel city, CityVehicle car, ServerPlayer owner, BlockPos bay) {
        if (!car.isOwner(owner) || car.isVehicle() || car.isPassenger() || !car.mechanics().stationary()) return false;
        var truck = city.getEntity(identity(bay)) instanceof CityVehicle cab ? cab : dispatchFromBay(city,bay);
        if (truck==null || truck.hasAttached(RUN) || truck.getPassengers().size()!=1 || worker(truck,city)==null) return false;
        var pickup = pickup(city,car,true,truck,null);
        if (pickup==null || rampPosition(Vec3.atBottomCenterOf(pickup.stop()),pickup.facing().toYRot(),0).distanceToSqr(car.position())>2.25)
            return false;
        truck.setAttached(IMPOUND,car.blockPosition());
        stage(truck,new Run(owner.getUUID(),car.getUUID(),pickup.stop(),pickup.facing(),Stage.APPROACH,city.getGameTime()));
        return true;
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
            // Give the dispatcher one pass after boarding before starting an empty trip.
            if (now - run.since() <= DISPATCH_INTERVAL) return;
            if (drive(truck, mechanic, city, bay, EMPTY_SPEED)) finishAtBay(truck, city, bay);
            return;
        }
        if (run.stage() == Stage.REBOARD) {
            if (board(truck, mechanic)) stage(truck, run.at(Stage.RETURN, now));
            return;
        }
        var violation=truck.getAttached(IMPOUND);
        if (run.stage() == Stage.APPROACH || run.stage() == Stage.INSPECT) {
            if (violation!=null && now%10==0) keepLoaded(city,violation);
            boolean cancelled=violation==null
                    ? player==null || !run.serves(player,player.getAttached(REQUEST)) || vehicle==null || !serviceable(player,vehicle)
                    : !(vehicle instanceof CityVehicle car) || !run.customer().equals(car.personalOwner())
                        || car.isPassenger() || car.isVehicle() || !car.mechanics().stationary()
                        || violation.distToCenterSqr(car.position())>4 || now-run.since()>18000;
            if (cancelled) {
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
                boolean tow = violation!=null || condition.condition() <= WORKSHOP_CONDITION;
                boolean moved = run.stop().distToCenterSqr(vehicle.position()) > 30 * 30;
                if (moved && condition.stationary() && now % 20 == 0) {
                    var updated = pickup(city, vehicle, tow, truck, null);
                    if (updated != null) stage(truck, new Run(run.customer(), run.vehicle(), updated.stop(), updated.facing(), Stage.APPROACH, now));
                    return;
                }
                boolean rampNearby = tow && rampPosition(Vec3.atBottomCenterOf(run.stop()), run.facing().toYRot(), 0)
                        .distanceToSqr(vehicle.position()) <= 2.25;
                if (drive(truck, mechanic, city, run.stop(), EMPTY_SPEED, rampNearby ? .18 : 1.4)
                        && (!rampNearby || face(truck, city, run.facing())
                        || now - run.since() > 900)) {
                    if (!VehicleAccess.leave(mechanic, truck, vehicle.blockPosition())) return;
                    moveWorker(mechanic, city, vehicle);
                    stage(truck, run.at(Stage.INSPECT, now));
                    if (violation==null) reply(player, "truck_here");
                } else if (now % 80 == 0 && RoadDriving.stoppedFor(truck, now, 160)) {
                    var alternate = pickup(city, vehicle, tow, truck, run.stop());
                    if (alternate != null) stage(truck, new Run(run.customer(), run.vehicle(), alternate.stop(), alternate.facing(), Stage.APPROACH, now));
                }
            }
            case INSPECT -> inspect(truck, city, run, mechanic, vehicle, player, now);
            case LOAD -> {
                if (truck.winchProgress() < 1) stepRamp(truck, vehicle, .025f);
                else if (board(truck, mechanic)) {
                    stage(truck, run.at(Stage.RETURN_LOADED, now));
                    if (player != null && violation==null) reply(player, "towing", bay.toShortString());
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
                    if (!VehicleAccess.leave(mechanic, truck, vehicle.blockPosition())) return;
                    vehicle.stopRiding();
                    truck.winchProgress(-1);
                    if (violation!=null && vehicle instanceof CityVehicle impounded) {
                        Patente.received(city,impounded,run.customer());
                        stage(truck,run.at(Stage.REBOARD,now));
                        return;
                    }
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
        if (!truck.hasAttached(IMPOUND) && condition.condition() > WORKSHOP_CONDITION) {
            mechanic.getNavigation().stop();
            finishRepair(player, vehicle, false);
            stage(truck, run.at(Stage.REBOARD, now));
            return;
        }
        if (vehicle.isVehicle()) { if (now % 100 == 0) reply(player, "leave_vehicle"); return; }
        var feet = rampPosition(truck, 0);
        var offset = feet.subtract(vehicle.position());
        if (offset.lengthSqr() > 2.25 || !rampClear(city, truck.position(), truck.getYRot(), vehicle, truck)) {
            if (offset.lengthSqr() <= 2.25 && now - run.since() <= 220) {
                if (now % 10 == 0) stepAside(city, truck, mechanic);
                return;
            }
            mechanic.getNavigation().stop();
            if (!truck.hasAttached(IMPOUND)) finishRepair(player, vehicle, false);
            stage(truck, run.at(Stage.REBOARD, now));
            return;
        }
        mechanic.getNavigation().stop();
        if (offset.lengthSqr() > .09 * .09) {
            if (!moveToRamp(city, vehicle, offset, truck)) {
                if (!truck.hasAttached(IMPOUND)) finishRepair(player, vehicle, false);
                stage(truck, run.at(Stage.REBOARD, now));
            }
            return;
        }
        truck.winchProgress(0);
        if (vehicle.startRiding(truck, false, false)) {
            stage(truck, run.at(Stage.LOAD, now));
            if (!truck.hasAttached(IMPOUND)) reply(player, "loading");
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
        return drive(truck, mechanic, city, goal, speed, .18);
    }

    private static boolean drive(CityVehicle truck, NapoliResident mechanic, ServerLevel city, BlockPos goal,
                                 double speed, double tolerance) {
        if (!board(truck, mechanic)) {
            RoadDriving.stop(truck);
            return false;
        }
        return RoadDriving.serviceTrip(truck, city, goal, speed, tolerance) == RoadDriving.Result.ARRIVED;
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
            if (RealSlope.blocked(city, cargo, box.deflate(.01))) return false;
            if (truck != null && !city.getEntities(cargo, box, other -> other != truck && RoadTraffic.obstacle(other)).isEmpty()) return false;
        }
        return true;
    }

    private static boolean clear(ServerLevel city, Entity actor, AABB volume, Entity ignored) {
        if (RealSlope.blocked(city, actor, volume.deflate(.01))) return false;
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
        if (VehicleAccess.board(worker, truck)) return true;
        if (truck.level().getGameTime() % 10 == 0) VehicleAccess.approach(worker, truck);
        return false;
    }

    private static void stage(CityVehicle truck, Run run) {
        if (run.stage()==Stage.REBOARD || run.stage()==Stage.RETURN) truck.removeAttached(IMPOUND);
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

    static PhonePacket.Service phoneStatus(ServerPlayer player){
        var request=player.getAttached(REQUEST);
        if(request==null)return null;
        var city=player.level();
        var truck=city.getEntity(identity(WORKSHOP));
        var run=truck==null?null:truck.getAttached(RUN);
        boolean assigned=run!=null&&run.serves(player,request);
        var title=t("phone.mechanic.button",PRICE);
        if(!assigned)return new PhonePacket.Service("mechanic",title,
                t(run!=null && run.stage()!=Stage.RETURN ? "phone.mechanic.queued" : "phone.service.status_dispatch"),null,true);
        boolean towing=run.stage().committed();
        var summary=t(towing?"phone.service.status_towing":"phone.service.status_approaching");
        return new PhonePacket.Service("mechanic",title,summary,towing?WORKSHOP:run.stop(),!towing);
    }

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
