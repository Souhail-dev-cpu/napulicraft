package dev.napuli;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Local, loaded street routing and steering shared by the road vehicles driven by the city. */
final class RoadDriving {
    enum Result { ADVANCING, WAITING, ARRIVED }
    record Stop(BlockPos position, Direction facing) {}
    static final double TAXI_SPEED = .54, AMBULANCE_SPEED = .63, POLICE_SPEED = .59;
    static final double DELIVERY_SPEED = .48, TOW_EMPTY_SPEED = .73, TOW_LOADED_SPEED = .55;
    static final int TAXI_DISPATCH_TICKS = 100, AMBULANCE_DISPATCH_TICKS = 140;

    private static final TagKey<Block> PAVEMENT = TagKey.create(Registries.BLOCK, Napuli.id("road_surfaces"));
    private static final AttachmentType<Steering> STEERING = AttachmentRegistry.create(Napuli.id("road_steering"));
    private static final AttachmentType<ServiceRoute> SERVICE_ROUTE = AttachmentRegistry.create(Napuli.id("service_route"));
    private static final TicketType SERVICE_TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, Napuli.id("street_service"),
            new TicketType(100, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED));
    private static final int SEARCH_RADIUS = 42, SEARCH_BUDGET = 1800;
    private static final int DETOUR_RADIUS = 68, DETOUR_BUDGET = 5400;
    private static final int YIELD_TICKS = 220;
    private static final int TRAFFIC_REVIEW_TICKS = 32;
    private static final int LOOK_AHEAD = 10;
    private static final double BRAKING = .085;
    private static final int[] STEP_HEIGHTS = {0, 1, -1};
    private static final int[] STOP_HEIGHTS = {0, 1, -1, 2, -2, 3, -3};
    private static final int[] SIDES = {-1, 1};

    private static final class Steering {
        BlockPos target, routeStart;
        List<Leg> route = List.of();
        int next;
        long retry, reviewAt, stoppedSince = -1, priorityUntil, detourUntil, progressAt;
        long noRouteAt = -1;
        double speed, closest;
        PullOver yielding;
        final Map<Leg, Long> blocked = new HashMap<>();
    }

    private static final class ServiceRoute {
        BlockPos target, waypoint, avoided;
        long nextPlan, avoidUntil;
    }

    record Progress(List<BlockPos> route, int next) {}

    /** Replan between junctions after local steering fails. Always retain the original parking spot. */
    static Progress followRoute(Entity vehicle, ServerLevel city, List<BlockPos> route, int next, double speed, double tolerance) {
        var goal = route.get(next);
        var result = advance(vehicle,city,goal,speed,tolerance);
        if (result == Result.ARRIVED) return new Progress(route,next+1);
        long now = city.getGameTime();
        var state = vehicle.getAttached(STEERING);
        if (next+1 < route.size() && missedWaypoint(vehicle,state,now)) {
            state.detourUntil=now+160;
            state.stoppedSince=-1;
            var destination = route.getLast();
            if (destination.distToCenterSqr(vehicle.position()) > 40*40 && goal.distSqr(vehicle.blockPosition()) > 8*8) {
                var streets = serviceStreets(city,vehicle,destination,speed,goal);
                if (streets.size() > 2 && streets.stream().noneMatch(at -> at.distSqr(goal)<8*8)) {
                    var alternate = new ArrayList<>(CityMobility.route(streets,vehicle.blockPosition()));
                    alternate.set(alternate.size()-1,destination);
                    return new Progress(List.copyOf(alternate),streets.getFirst().distSqr(vehicle.blockPosition())<12*12 ? 2 : 1);
                }
            }
            // No parallel avenue. Rejoin the same route just beyond the obstruction.
            return new Progress(route,next+1);
        }
        return new Progress(route,next);
    }

    static Result serviceTrip(Entity vehicle, ServerLevel city, BlockPos goal, double speed, double tolerance) {
        var trip = vehicle.getAttachedOrCreate(SERVICE_ROUTE, ServiceRoute::new);
        long now = city.getGameTime();
        if (Math.floorMod(now + vehicle.getId(), 20) == 0) keepServiceArea(city, vehicle.blockPosition());
        if (!goal.equals(trip.target)) {
            trip.target = goal.immutable();
            trip.waypoint = trip.avoided = null;
            trip.nextPlan = now;
        }
        if (now >= trip.avoidUntil) trip.avoided = null;
        if (trip.waypoint == null && now >= trip.nextPlan && goal.distToCenterSqr(vehicle.position()) > 52 * 52) {
            trip.nextPlan = now + 60;
            var route = serviceStreets(city, vehicle, goal, speed, trip.avoided);
            if (route.size() > 1) {
                // the route begins behind the vehicle, which may come back past that point only after a turn
                var candidate = route.stream().skip(1).filter(p -> p.distToCenterSqr(vehicle.position()) > 14 * 14).findFirst().orElse(route.getLast());
                if (!candidate.equals(trip.avoided)) trip.waypoint = candidate;
            }
        }
        var waypoint = trip.waypoint;
        if (LaneDriving.blocked(vehicle, city, goal)) {
            trip.avoided = waypoint;
            trip.avoidUntil = now + 240;
            trip.waypoint = waypoint = null;
            trip.nextPlan = now;
        }
        if (vehicle instanceof CityVehicle car && RoadTraffic.emergency(car)
                && Math.floorMod(now + car.getId(), 10) == 0)
            RoadTraffic.makeWay(city, car, waypoint == null ? goal : waypoint, now);
        // The lane of a real street ends a few blocks before its goal: there the next stretch takes over in time.
        boolean lanes = LaneDriving.CITIES.contains(city.dimension());
        var result = advance(vehicle, city, waypoint == null ? goal : waypoint, speed, waypoint == null ? tolerance : lanes ? 8 : 4);
        if (waypoint == null) return result;
        if (result == Result.ARRIVED) {
            trip.waypoint = null;
            trip.nextPlan = now;
        } else if (missedWaypoint(vehicle,vehicle.getAttached(STEERING),now)) {
            trip.avoided = waypoint;
            trip.avoidUntil = now + 240;
            trip.waypoint = null;
            trip.nextPlan = now;
        }
        return result == Result.ARRIVED ? Result.ADVANCING : result;
    }

    private static boolean missedWaypoint(Entity vehicle, Steering state, long now) {
        if (resolvingTraffic(vehicle,now)) return false;
        // A lane closed for a moment is no reason to look for another street: on the real map the next one can be far away.
        if (vehicle.level() instanceof ServerLevel city && LaneDriving.CITIES.contains(city.dimension()))
            return stoppedFor(vehicle,now,240) || now-state.progressAt >= 400;
        return state.noRouteAt == now
                || stoppedFor(vehicle,now,60) || now-state.progressAt >= 160;
    }

    static void keepServiceArea(ServerLevel city, BlockPos position) {
        // A radius of two ticks entities at the anchor only. Moving services need the next chunk too.
        city.getChunkSource().addTicketWithRadius(SERVICE_TICKET, ChunkPos.containing(position), 3);
    }

    static void register() {} // Register service tickets before Minecraft freezes the registry.

    static Stop findStop(ServerLevel city, BlockPos center, BlockPos goal, VehicleCabin.Layout layout,
                         int radius, int minDistance, BiPredicate<BlockPos, Direction> permitted) {
        Stop best = null;
        double score = radius * radius + 1;
        var pos = new BlockPos.MutableBlockPos();
        for (int ring = 0; ring <= radius && ring * ring < score; ring++) {
            for (int dz = -ring; dz <= ring; dz++) {
                int stride = Math.abs(dz) == ring ? 1 : Math.max(1, ring * 2);
                for (int dx = -ring; dx <= ring; dx += stride) {
                    int horizontal = dx * dx + dz * dz;
                    if (horizontal < minDistance * minDistance || horizontal >= score) continue;
                    int x = center.getX() + dx, z = center.getZ() + dz;
                    for (int dy : STOP_HEIGHTS) {
                        double distance = horizontal + dy * dy;
                        if (distance >= score) continue;
                        var at = pos.set(x, center.getY() + dy, z);
                        var facing = departure(city, at, goal, layout, permitted);
                        if (facing != null) {
                            best = new Stop(at.immutable(), facing);
                            score = distance;
                        }
                    }
                }
            }
        }
        return best;
    }

    private record Leg(BlockPos position, Direction heading) {}
    private record Node(Leg leg, int cost, double estimate) {}
    private record Plan(List<Leg> legs, int cost) {}
    private record Delay(AABB box, int cost) {}
    private record PullOver(UUID other, Vec3 forward, long until) {}

    /** the vehicle is somewhere else: what it knew of the street around it no longer holds */
    static void forget(Entity vehicle) {
        vehicle.removeAttached(STEERING);
        vehicle.removeAttached(SERVICE_ROUTE);
        LaneDriving.forget(vehicle);
    }

    static void stop(Entity vehicle) {
        vehicle.setDeltaMovement(Vec3.ZERO);
        var state = vehicle.getAttached(STEERING);
        if (state != null) state.speed = 0;
    }

    static boolean stoppedFor(Entity vehicle, long now, int ticks) {
        var state = vehicle.getAttached(STEERING);
        return state != null && !resolvingTraffic(vehicle, now)
                && state.stoppedSince >= 0 && now - state.stoppedSince >= ticks;
    }

    static boolean resolvingTraffic(Entity vehicle, long now) {
        var state = vehicle.getAttached(STEERING);
        return state != null && (now < state.priorityUntil || state.yielding != null && now < state.yielding.until());
    }

    static boolean noRoute(Entity vehicle, BlockPos goal) {
        var state = vehicle.getAttached(STEERING);
        return state != null && goal.equals(state.target) && state.noRouteAt >= 0;
    }

    /** A nearby booking can be across a barrier or on a disconnected road.
     * Ignore the passenger who just got out, but require a complete drivable path. */
    static boolean canServe(ServerLevel city, CityVehicle vehicle, BlockPos pickup) {
        double speed=vehicle.ambulance() ? AMBULANCE_SPEED : TAXI_SPEED;
        var costs=new TravelCosts(city,vehicle,speed,true,null,city.getGameTime(),false);
        var forward=Vec3.directionFromRotation(0,vehicle.getYRot());
        var legs=route(costs,pickup,2,forward,Map.of()).legs();
        var end=legs.isEmpty() ? vehicle.position() : Vec3.atBottomCenterOf(legs.getLast().position());
        return reachedDestination(city,vehicle,end,pickup,2);
    }

    /** Fixed routes only leave their line for a physical obstruction, never for a crossing pedestrian. */
    static boolean closedAhead(ServerLevel city, Entity vehicle, Vec3 motion) {
        if (LaneDriving.CITIES.contains(city.dimension())) return LaneDriving.closedAhead(city, vehicle, motion);
        var area = vehicle.getBoundingBox().deflate(.04).expandTowards(motion);
        if (!city.hasChunksAt(Mth.floor(area.minX),Mth.floor(area.minZ),Mth.floor(area.maxX),Mth.floor(area.maxZ)))
            return false;
        return city.getBlockCollisions(vehicle,area).iterator().hasNext()
                || !city.getEntities(vehicle,area,other -> parked(other,city.getGameTime())).isEmpty();
    }

    static List<BlockPos> remainingRoute(Entity vehicle) {
        var state = vehicle.getAttached(STEERING);
        if (state == null || state.next >= state.route.size()) return List.of();
        return state.route.subList(state.next,state.route.size()).stream().map(Leg::position).toList();
    }

    static boolean paved(ServerLevel city, BlockPos feet) {
        if (!city.hasChunkAt(feet)) return false;
        var surface=city.getBlockState(feet.below());
        return surface.is(PAVEMENT)
                && city.getFluidState(feet).isEmpty() && !CityProperty.home(city, feet) && CityLivingHomes.at(feet) == null;
    }

    static boolean fits(ServerLevel city, BlockPos feet, double width, double height) {
        return fits(city, Vec3.atBottomCenterOf(feet), width, height, null);
    }

    static Direction departure(ServerLevel city, BlockPos at, BlockPos goal) {
        return departure(city, at, goal, VehicleCabin.layout(0));
    }

    static Direction departure(ServerLevel city, BlockPos at, BlockPos goal, VehicleCabin.Layout layout) {
        return departure(city, at, goal, layout, (position, direction) -> true);
    }

    static Direction departure(ServerLevel city, BlockPos at, BlockPos goal, VehicleCabin.Layout layout,
                               BiPredicate<BlockPos, Direction> permitted) {
        if (!fits(city, at, layout.width(), layout.height())) return null;
        var position = Vec3.atBottomCenterOf(at);
        Direction best = null;
        double score = Double.POSITIVE_INFINITY;
        for (var direction : Direction.Plane.HORIZONTAL) {
            var ahead = at.relative(direction);
            var distance = ahead.distSqr(goal);
            if (distance >= score) continue;
            if (!paved(city, ahead) && !paved(city, ahead.above()) && !paved(city, ahead.below())) continue;
            if (!clear(city, null, CityVehicle.roadBox(position, direction.toYRot(), layout))) continue;
            if (!permitted.test(at, direction)) continue;
            best = direction;
            score = distance;
        }
        return best;
    }

    private static boolean fits(ServerLevel city, Vec3 position, double width, double height, Entity vehicle) {
        if (!paved(city, BlockPos.containing(position))) return false;
        double half = width / 2;
        if (!wheelsOnRoad(city, position, width)) return false;
        var envelope = new AABB(position.x - half, position.y, position.z - half, position.x + half, position.y + height, position.z + half);
        return clear(city, vehicle, envelope);
    }

    static boolean clear(ServerLevel city, Entity vehicle, AABB box) {
        return city.hasChunksAt(Mth.floor(box.minX),Mth.floor(box.minZ),Mth.floor(box.maxX),Mth.floor(box.maxZ))
                && !RealSlope.blocked(city, vehicle, box);
    }

    static boolean wheelsOnRoad(ServerLevel city, Vec3 position, double width) {
        double tire = width * .335;
        for (int x : SIDES) for (int z : SIDES) {
            var contact = BlockPos.containing(position.x + x * tire, position.y, position.z + z * tire);
            if (!paved(city, contact) && !paved(city, contact.below()) && !paved(city, contact.above())) return false;
        }
        return true;
    }

    static Result advance(Entity vehicle, ServerLevel city, BlockPos destination, double speed, double tolerance) {
        var state = vehicle.getAttachedOrCreate(STEERING, Steering::new);
        if (vehicle instanceof CityVehicle car && car.boarding() || vehicle instanceof Motorino bike && bike.boarding()) {
            stop(vehicle);
            state.stoppedSince = -1;
            state.progressAt = city.getGameTime();
            return Result.WAITING;
        }
        var position = vehicle.position();
        long now = city.getGameTime();
        boolean emergency = RoadTraffic.emergency(vehicle);
        if (!emergency && state.yielding==null && EmergencyTraffic.giveWay(city,vehicle,speed)) {
            // Resume the same destination from the actual position after the maneuver.
            state.route = List.of();
            state.noRouteAt = -1;
            state.stoppedSince = -1;
            state.progressAt = now;
            state.priorityUntil = now+2;
            state.retry = 0;
            state.speed = 0;
            return Result.WAITING;
        }
        if (state.yielding == null && LaneDriving.CITIES.contains(city.dimension()) && destination.distToCenterSqr(position) > 7 * 7) {
            if (emergency) {
                RoadTraffic.respond(city, vehicle, now);
                if (awaitingPullOver(vehicle, city, now)) {
                    RoadTraffic.signal(vehicle, Vec3.directionFromRotation(0, vehicle.getYRot()), now);
                    return waitForTraffic(vehicle, state, now);
                }
            }
            // Between two rows of cars the responder follows the corridor, not its own lane.
            var lane = emergency && EmergencyCorridor.guide(city, vehicle, destination, now) != null ? null : LaneDriving.advance(vehicle, city, destination, speed);
            if (lane != null && lane != Result.ARRIVED) {
                state.target = null;
                state.route = List.of();
                state.noRouteAt = -1;
                if (lane == Result.WAITING) return LaneDriving.forTraffic(vehicle) ? waitForTraffic(vehicle, state, now) : waiting(vehicle, state, now);
                state.progressAt = now;
                state.stoppedSince = -1;
                return lane;
            }
        }
        if (state.yielding == null && reachedDestination(city, vehicle, position, destination, tolerance)) {
            if (emergency) EmergencyCorridor.cancel(vehicle,now);
            vehicle.setDeltaMovement(Vec3.ZERO);
            state.noRouteAt = -1;
            state.stoppedSince = -1;
            state.route = List.of();
            state.retry = 0;
            state.reviewAt = 0;
            return Result.ARRIVED;
        }
        if (emergency) RoadTraffic.respond(city,vehicle,now);
        if (!destination.equals(state.target)) {
            state.target = destination.immutable();
            state.closest = Double.POSITIVE_INFINITY;
            state.progressAt = now;
            state.noRouteAt = -1;
            state.stoppedSince = -1;
            if (state.yielding == null) {
                state.route = List.of();
                state.retry = 0;
                state.reviewAt = 0;
            }
        }
        if (emergency && state.yielding==null) {
            var aim=EmergencyCorridor.guide(city,vehicle,destination,now);
            if (aim!=null) {
                state.route=List.of();
                state.retry=0;
                state.noRouteAt=-1;
                state.progressAt=now;
                var motion=aim.subtract(position);
                var direction=motion.normalize();
                RoadTraffic.signal(vehicle,direction,now);
                if (awaitingPullOver(vehicle,city,now)) return waitForTraffic(vehicle,state,now);
                float yaw=(float)Math.toDegrees(Math.atan2(-direction.x,direction.z));
                return driveStep(vehicle,city,state,Math.min(.46,speed),tolerance,now,motion,yaw);
            }
        }
        double remaining = Math.sqrt(destination.distToCenterSqr(position));
        if (remaining+.75 < state.closest) {
            state.closest=remaining;
            state.progressAt=now;
        }
        int previous = state.next;
        while (state.next < state.route.size()
                && (reached(position, state.route.get(state.next).position(), .035) || passedStraightLeg(position, state))) state.next++;
        // Backing up to the last junction and driving around a closure are progress too.
        if (state.next > previous) state.progressAt = now;
        if (state.next < state.route.size() && obstruction(city,vehicle,state,now)) {
            // Replace the whole approach now, before passing the last usable turn.
            state.route = List.of();
            state.yielding = null;
            state.detourUntil = now + 160;
            state.retry = now;
            stop(vehicle);
        }
        if (state.yielding != null) {
            var other = city.getEntity(state.yielding.other());
            if (other != null && other.isAlive() && now < state.yielding.until()
                    && other.position().subtract(position).dot(state.yielding.forward())
                            > -RoadTraffic.halfLength(vehicle) - RoadTraffic.halfLength(other) - .8) {
                if (state.next >= state.route.size()) {
                    stop(vehicle);
                    return Result.WAITING;
                }
                return follow(vehicle, city, state, speed, tolerance, now);
            }
            state.yielding = null;
            state.route = List.of();
            state.retry = now;
            state.stoppedSince = -1;
        }

        if (awaitingPullOver(vehicle, city, now)) {
            RoadTraffic.signal(vehicle,Vec3.directionFromRotation(0,vehicle.getYRot()),now);
            return waitForTraffic(vehicle, state, now);
        }
        boolean needsRoute = state.next >= state.route.size();
        boolean delayed = state.stoppedSince >= 0 && now - state.stoppedSince >= 20;
        if (needsRoute || delayed && now >= state.reviewAt) {
            var forward = Vec3.directionFromRotation(0, vehicle.getYRot());
            RoadTraffic.signal(vehicle, forward, now);
            if (now < state.retry) {
                RoadTraffic.watchPedestrians(city, vehicle, forward, 4, speed);
                return waiting(vehicle, state, now);
            }
            state.blocked.values().removeIf(until -> until <= now);
            state.reviewAt = now + TRAFFIC_REVIEW_TICKS + Math.floorMod(vehicle.getId(), 7);
            var opposing = delayed ? oncoming(city, vehicle, forward, now) : null;
            if (opposing != null && !RoadTraffic.goesFirst(vehicle, opposing, now)
                    && startPullOver(city, vehicle, state, destination, speed, tolerance, opposing, forward, now)) {
                return follow(vehicle, city, state, speed, tolerance, now);
            }
            if (needsRoute || opposing == null) {
                var costs = new TravelCosts(city, vehicle, speed, delayed || state.noRouteAt >= 0 || now<state.detourUntil, null, now);
                var candidate = route(costs, destination, tolerance, forward, state.blocked);
                if (needsRoute && !costs.detour && candidate.legs().isEmpty()) {
                    // A trip may start inside a dead end, without a previous route to invalidate.
                    state.detourUntil = now + 160;
                    costs = new TravelCosts(city,vehicle,speed,true,null,now);
                    candidate = route(costs,destination,tolerance,forward,state.blocked);
                }
                if (needsRoute || fasterRoute(costs, candidate, state, destination, tolerance)) {
                    takeRoute(vehicle, state, candidate);
                }
            }
            if (state.next >= state.route.size()) {
                state.noRouteAt = now;
                state.retry = now + 8 + Math.floorMod(vehicle.getId(), 5);
                RoadTraffic.watchPedestrians(city, vehicle, forward, 4, speed);
                return waiting(vehicle, state, now);
            }
        }
        return follow(vehicle, city, state, speed, tolerance, now);
    }

    private static boolean startPullOver(ServerLevel city, Entity vehicle, Steering state, BlockPos destination, double speed,
                                         double tolerance, Entity opposing, Vec3 forward, long now) {
        var costs = new TravelCosts(city, vehicle, speed, true, opposing, now);
        var pullOver = route(costs, destination, tolerance, forward, state.blocked);
        if (pullOver.legs().isEmpty()) return false;
        takeRoute(vehicle, state, pullOver);
        state.yielding = new PullOver(opposing.getUUID(), forward, now + YIELD_TICKS);
        return true;
    }

    private static void takeRoute(Entity vehicle, Steering state, Plan plan) {
        state.noRouteAt = -1;
        state.route = plan.legs();
        state.routeStart = vehicle.blockPosition();
        state.next = 0;
        state.retry = 0;
    }

    private static boolean fasterRoute(TravelCosts costs, Plan alternative, Steering state, BlockPos goal, double tolerance) {
        if (alternative.legs().isEmpty()) return false;
        var end = alternative.legs().getLast().position();
        var oldEnd = state.route.getLast().position();
        if (distance(end, goal) > Math.max(tolerance, distance(oldEnd, goal)) + 1) return false;
        var from = new Leg(costs.vehicle.blockPosition(), costs.vehicle.getDirection());
        int current = 0;
        for (int i = state.next; i < state.route.size(); i++) {
            var next = state.route.get(i);
            if (next.position().equals(from.position())) continue;
            int penalty = costs.penalty(next);
            if (penalty < 0) return true;
            current += costs.edge(from, next) + penalty;
            from = next;
        }
        double proposed = alternative.cost() + estimate(end, goal, tolerance, costs.cruise);
        double original = current + estimate(oldEnd, goal, tolerance, costs.cruise);
        return original - proposed >= Math.max(100, original * .15);
    }

    private static boolean passedStraightLeg(Vec3 position, Steering state) {
        int next = state.next;
        if (next + 1 >= state.route.size()) return false;
        var current = state.route.get(next);
        var following = state.route.get(next + 1);
        if (current.heading() != following.heading() || current.position().getY() != following.position().getY()) return false;
        var before = next == 0 ? state.routeStart : state.route.get(next - 1).position();
        var step = following.position().subtract(current.position());
        var previousStep = current.position().subtract(before);
        if (previousStep.getX() != step.getX() || previousStep.getZ() != step.getZ()) return false;
        var along = Vec3.atLowerCornerOf(step);
        var offset = position.subtract(Vec3.atBottomCenterOf(current.position()));
        return offset.dot(along) >= 0 && Math.abs(offset.y) < .8 && Math.abs(RoadTraffic.cross(along, offset)) < .12;
    }

    private static Vec3 straightTarget(Vec3 position, Steering state) {
        var current = state.route.get(state.next);
        var target = Vec3.atBottomCenterOf(current.position());
        var offset = target.subtract(position);
        for (int i = state.next + 1; i < Math.min(state.next + 3, state.route.size()); i++) {
            var following = state.route.get(i);
            var point = Vec3.atBottomCenterOf(following.position());
            var along = point.subtract(target);
            if (following.heading() != current.heading() || along.y != 0 || along.dot(offset) <= 0
                    || Math.abs(RoadTraffic.cross(along, offset)) >= .12) break;
            target = point;
        }
        return target;
    }

    private static Result follow(Entity vehicle, ServerLevel city, Steering state, double speed, double tolerance, long now) {
        var position = vehicle.position();
        var leg = state.route.get(state.next);
        Vec3 target = straightTarget(position, state);
        Vec3 offset = target.subtract(position);
        return driveStep(vehicle,city,state,speed,tolerance,now,offset,leg.heading().toYRot());
    }

    private static Result driveStep(Entity vehicle,ServerLevel city,Steering state,double speed,double tolerance,
                                    long now,Vec3 offset,float yaw) {
        var position=vehicle.position();
        Vec3 direction = offset.multiply(1, 0, 1).normalize();
        RoadTraffic.signal(vehicle, direction, now);
        var pedestrians = RoadTraffic.watchPedestrians(city, vehicle, direction, 4 + state.speed * 4, Math.max(state.speed, speed * .5));
        var crossing = RoadTraffic.crossing(city, vehicle, direction);
        if (crossing == RoadTraffic.Crossing.EXIT_OCCUPIED) return waiting(vehicle, state, now);
        if (crossing == RoadTraffic.Crossing.YIELD) return waitForTraffic(vehicle, state, now);
        double speedLimit = speed * (city.isRaining() ? .76 : 1);
        for (int i = state.next + 1; i < Math.min(state.next + 3, state.route.size()); i++) {
            if (state.route.get(i).heading() != state.route.get(state.next).heading()) {
                speedLimit = Math.min(speedLimit, loadedTow(vehicle) ? .18 : .24);
                break;
            }
        }
        if (direction.dot(Vec3.directionFromRotation(0, yaw)) < -.65) speedLimit = Math.min(speedLimit, .19);
        float turn = Mth.wrapDegrees(yaw - vehicle.getYRot());
        if (direction.horizontalDistanceSqr() > 0 && !orient(city, vehicle, turn))
            return blocked(city,vehicle,state,speed,tolerance,now);
        if (Math.abs(turn) > 25) {
            stop(vehicle);
            return Result.ADVANCING;
        }
        double gap = Math.min(pedestrians.gap(), trafficGap(city, vehicle, direction, 3.5 + state.speed * 6));
        double allowed = Math.min(speedLimit, Math.sqrt(2 * BRAKING * Math.max(0, gap - .75)));
        state.speed = Mth.approach((float) state.speed, (float) allowed, allowed < state.speed ? (float) BRAKING : .044f);
        double step = Math.min(Math.min(state.speed, allowed), offset.horizontalDistance());
        if (step < .001) {
            if (pedestrians.clearing() && pedestrians.gap() <= .75) return waitForTraffic(vehicle, state, now);
            if (state.stoppedSince>=0 && now-state.stoppedSince>=12 && oncoming(city,vehicle,direction,now)==null)
                return blocked(city,vehicle,state,speed,tolerance,now);
            return waiting(vehicle,state,now);
        }

        var motion = direction.scale(step);
        if (!wheelsOnRoad(city, position.add(motion), vehicle.getBbWidth())) {
            return blocked(city,vehicle,state,speed,tolerance,now);
        }
        var box = vehicle.getBoundingBox();
        if (!RoadTraffic.clearStep(city, vehicle, box, box.move(motion), .05))
            return waiting(vehicle, state, now);
        vehicle.move(MoverType.SELF, motion.add(0, -.06, 0));
        vehicle.setDeltaMovement(Vec3.ZERO);
        if (vehicle.position().subtract(position).horizontalDistanceSqr() < .00001)
            return blocked(city,vehicle,state,speed,tolerance,now);
        state.stoppedSince = -1;
        return Result.ADVANCING;
    }

    static boolean parked(Entity other, long now) {
        return RoadTraffic.vehicle(other) && RoadTraffic.obstacle(other)
                && !RoadTraffic.activeDriver(other,now) && RoadTraffic.movement(other,now).horizontalDistanceSqr() < .0025;
    }

    private static boolean obstruction(ServerLevel city, Entity vehicle, Steering state, long now) {
        int end = Math.min(state.next + LOOK_AHEAD, state.route.size());
        var area = vehicle.getBoundingBox().inflate(LOOK_AHEAD + 2, 2, LOOK_AHEAD + 2);
        var parked = city.getEntities(vehicle,area,other -> parked(other,now));
        var last = state.next == 0 ? state.routeStart : state.route.get(state.next-1).position();
        var heading = state.next == 0 ? vehicle.getDirection() : state.route.get(state.next-1).heading();
        for (int i=state.next; i<end; i++) {
            var leg = state.route.get(i);
            if (!open(city,vehicle,leg,parked)
                    || heading != leg.heading() && !canTurn(city,vehicle,last,parked)) return true;
            heading = leg.heading();
            last = leg.position();
        }
        return false;
    }

    /** The actual turn or step failed despite a clear grid. Avoid that maneuver
     * and compute its replacement in this tick, without moving twice. */
    private static Result blocked(ServerLevel city, Entity vehicle, Steering state, double speed, double tolerance, long now) {
        if (state.next>=state.route.size()) {
            EmergencyCorridor.cancel(vehicle,now);
            return waiting(vehicle,state,now);
        }
        if (state.yielding != null) {
            state.yielding = null;
            state.priorityUntil = 0;
        }
        var failed = state.route.get(state.next);
        state.blocked.values().removeIf(until -> until <= now);
        state.blocked.put(failed,now+40);
        state.detourUntil = now+160;
        var forward = Vec3.directionFromRotation(0,vehicle.getYRot());
        var costs = new TravelCosts(city,vehicle,speed,true,null,now);
        takeRoute(vehicle,state,route(costs,state.target,tolerance,forward,state.blocked));
        if (state.route.isEmpty()) {
            state.noRouteAt = now;
            state.retry = now+8+Math.floorMod(vehicle.getId(),5);
        }
        return waiting(vehicle,state,now);
    }

    private static boolean awaitingPullOver(Entity vehicle, ServerLevel city, long now) {
        return !city.getEntities(vehicle, vehicle.getBoundingBox().inflate(20, 1, 20), other -> {
            if (!RoadTraffic.vehicle(other) || !other.isAlive()) return false;
            if (EmergencyTraffic.clearingFor(other,vehicle)) return true;
            var steering = other.getAttached(STEERING);
            return steering != null && steering.yielding != null && now < steering.yielding.until()
                    && steering.yielding.other().equals(vehicle.getUUID()) && steering.next < steering.route.size();
        }).isEmpty();
    }

    private static Entity oncoming(ServerLevel city, Entity vehicle, Vec3 forward, long now) {
        Entity closest = null;
        double distance = 10;
        for (var other : city.getEntities(vehicle, vehicle.getBoundingBox().inflate(10, .5, 10),
                actor -> RoadTraffic.vehicle(actor) && RoadTraffic.activeDriver(actor, now))) {
            var steering = other.getAttached(STEERING);
            if (steering != null && steering.yielding != null && now < steering.yielding.until()) continue;
            var offset = other.position().subtract(vehicle.position());
            double ahead = offset.dot(forward);
            double clearance = RoadTraffic.halfWidth(vehicle) + RoadTraffic.halfWidth(other) + .25;
            if (ahead <= 0 || ahead >= distance || Math.abs(RoadTraffic.cross(forward, offset)) >= clearance
                    || Vec3.directionFromRotation(0, other.getYRot()).dot(forward) > -.75) continue;
            closest = other;
            distance = ahead;
        }
        return closest;
    }

    static boolean orient(ServerLevel city, Entity vehicle, float difference) {
        float yaw = vehicle.getYRot() + Math.clamp(difference, -15, 15);
        if (vehicle instanceof CityVehicle car && Math.abs(difference) > .01) {
            var box = CityVehicle.roadBox(vehicle.position(), yaw, car.cabin());
            if (!clear(city, vehicle, box) || !RoadTraffic.clearStep(city, vehicle, vehicle.getBoundingBox(), box, .05)) return false;
        }
        vehicle.setYRot(yaw);
        if (vehicle instanceof LivingEntity living) {
            living.setYBodyRot(yaw);
            living.setYHeadRot(yaw);
        }
        return true;
    }

    private static Result waiting(Entity vehicle, Steering state, long now) {
        stop(vehicle);
        if (state.stoppedSince < 0) state.stoppedSince = now;
        return Result.WAITING;
    }

    private static Result waitForTraffic(Entity vehicle, Steering state, long now) {
        stop(vehicle);
        state.priorityUntil = now + 2;
        state.stoppedSince = -1;
        return Result.WAITING;
    }

    private static boolean reached(Vec3 point, BlockPos destination, double tolerance) {
        var offset = Vec3.atBottomCenterOf(destination).subtract(point);
        return offset.horizontalDistanceSqr() <= tolerance * tolerance && Math.abs(offset.y) <= Math.max(.8, tolerance * .45);
    }

    static boolean loadedTow(Entity vehicle) {
        return vehicle instanceof CityVehicle car && car.towTruck() && car.winchProgress() >= 1;
    }

    static List<BlockPos> serviceStreets(ServerLevel city, Entity vehicle, BlockPos destination, double speed, BlockPos avoided) {
        long now = city.getGameTime();
        boolean loaded = loadedTow(vehicle);
        var traffic = city.getEntities(vehicle, vehicle.getBoundingBox().inflate(64, 3, 64),
                actor -> RoadTraffic.vehicle(actor) && RoadTraffic.obstacle(actor));
        return CityRoutes.streets(vehicle, destination, (a, b) -> {
            int extra = avoided != null && b.distSqr(avoided) < 8 * 8 ? 160 : 0;
            if (a.distToCenterSqr(vehicle.position()) > 72 * 72 && b.distToCenterSqr(vehicle.position()) > 72 * 72) return extra;
            var start = Vec3.atBottomCenterOf(a);
            var end = Vec3.atBottomCenterOf(b);
            double length = end.subtract(start).horizontalDistance();
            var along = end.subtract(start).multiply(1, 0, 1).normalize();
            var heading = Direction.fromYRot(Math.toDegrees(Math.atan2(-along.x, along.z)));
            for (var other : traffic) {
                var offset = other.position().subtract(start);
                double across = Math.abs(RoadTraffic.cross(along, offset));
                double ahead = offset.dot(along);
                if (Math.abs(offset.y) > 4 || across > 3.2 || ahead < 0 || ahead >= length) continue;
                double moving = RoadTraffic.movement(other, now).horizontalDistance();
                extra += (int)Math.ceil(speed * (moving < .075 ? 55 : moving < speed * .65 ? 14 : 4));
            }
            for (int step = 1; step <= 4; step++) {
                var sample = BlockPos.containing(start.lerp(end, step / 5.0));
                if (!city.hasChunkAt(sample)) continue;
                if (!paved(city,sample)) {
                    if (!paved(city,sample.above()) && !paved(city,sample.below())) extra += 32;
                    continue;
                }
                var leg = new Leg(sample, heading);
                var box = envelope(vehicle, leg);
                if (!clear(city, vehicle, box)) extra += 24;
                else if (loaded && !roomy(city, vehicle, leg, box)) extra += 8;
            }
            return extra;
        });
    }

    private static boolean reachedDestination(ServerLevel city, Entity vehicle, Vec3 point, BlockPos destination, double tolerance) {
        if (!reached(point, destination, tolerance)) return false;
        if (!(vehicle instanceof CityVehicle car) || !(car.ambulance() || car.taxiId() != null && paved(city, destination))) return true;
        var target = Vec3.atBottomCenterOf(destination);
        if (!city.hasChunkAt(destination)) return false;
        return city.clip(new ClipContext(point.add(0, 1, 0), target.add(0, 1, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, vehicle)).getType() == HitResult.Type.MISS;
    }

    static double trafficGap(ServerLevel city, Entity vehicle, Vec3 direction, double lookAhead) {
        double gap = Double.POSITIVE_INFINITY;
        var ahead = vehicle.getBoundingBox().expandTowards(direction.scale(lookAhead)).inflate(.14, .2, .14);
        double halfWidth = RoadTraffic.halfWidth(vehicle);
        double halfLength = RoadTraffic.halfLength(vehicle);
        for (var other : city.getEntities(vehicle, ahead, RoadTraffic::obstacle)) {
            Vec3 offset = other.position().subtract(vehicle.position());
            double middle = offset.dot(direction);
            if (middle <= 0) continue;
            double combined = halfWidth + other.getBbWidth() / 2;
            double side = Math.abs(offset.x * direction.z - offset.z * direction.x);
            if (side < combined + .12) {
                double front = halfLength + Math.abs(direction.x) * other.getBoundingBox().getXsize() / 2
                        + Math.abs(direction.z) * other.getBoundingBox().getZsize() / 2;
                gap = Math.min(gap, middle - front);
            }
        }
        return gap;
    }

    /** Costs are in tenths of a tick so route comparisons include both driving time and delays. */
    private static final class TravelCosts {
        final ServerLevel city;
        final Entity vehicle, opposing;
        final boolean detour, loaded;
        final int cruise, radius, budget;
        final List<Entity> blockers;
        final List<Delay> delays = new ArrayList<>();
        final Map<Leg, Integer> traversal = new HashMap<>();
        final Map<BlockPos, Boolean> turns = new HashMap<>();

        TravelCosts(ServerLevel city, Entity vehicle, double speed, boolean detour, Entity opposing, long now) {
            this(city,vehicle,speed,detour,opposing,now,detour);
        }

        TravelCosts(ServerLevel city, Entity vehicle, double speed, boolean detour, Entity opposing, long now, boolean avoidQueue) {
            this.city = city;
            this.vehicle = vehicle;
            this.detour = detour;
            this.opposing = opposing;
            loaded = loadedTow(vehicle);
            cruise = (int)Math.ceil(10 / Math.max(.10, speed * (city.isRaining() ? .76 : 1)));
            boolean widerSearch = opposing == null && (detour || vehicle instanceof CityVehicle car && car.towTruck());
            radius = widerSearch ? DETOUR_RADIUS : opposing == null ? SEARCH_RADIUS : 18;
            budget = widerSearch ? DETOUR_BUDGET : SEARCH_BUDGET;
            int reach = opposing == null ? 25 : radius + 3;
            var traffic = city.getEntities(vehicle, vehicle.getBoundingBox().inflate(reach, 2, reach), RoadTraffic::obstacle);
            var stopped = new ArrayList<Entity>();
            boolean siren = VehicleMechanics.of(vehicle).siren() && !avoidQueue;
            for (var other : traffic) {
                // A responding driver first gives moving traffic time to pull aside.
                // Penalising the current lane here sends the ambulance into the very
                // shoulder that the other driver is about to use. A stalled driver
                // will still be considered on the subsequent detour search.
                if (siren && RoadTraffic.vehicle(other) && RoadTraffic.activeDriver(other,now)
                        && !RoadTraffic.emergency(other) && !(other instanceof CityVehicle car && car.kind()>1)) continue;
                double motion = RoadTraffic.vehicle(other) ? RoadTraffic.movement(other, now).horizontalDistance()
                        : other.getDeltaMovement().horizontalDistance();
                boolean queued = motion < .075 || motion > 1.5;
                // Staff at permanent posts cannot respond to a warning. Plan around them on the first pass.
                boolean staff=other instanceof NapoliResident npc && npc.isNoAi()
                        && (npc.role()==NapoliResident.Role.SHIFT_WORKER || npc.role()==NapoliResident.Role.SHIFT_LEAD);
                if (staff || parked(other,now) || avoidQueue && (queued || opposing == other)) stopped.add(other);
                if (RoadTraffic.vehicle(other)) delays.add(new Delay(other.getBoundingBox().inflate(.30, .1, .30),
                        queued ? 55 : motion < speed * .65 ? 14 : 4));
            }
            blockers = stopped;
        }

        int penalty(Leg leg) {
            return traversal.computeIfAbsent(leg, step -> {
                var box = openEnvelope(city, vehicle, step, blockers);
                if (box == null) return -1;
                int cost = surfaceCost(city, step.position()) * 3;
                var heading = step.heading();
                var side = heading.getClockWise();
                if (RoadTraffic.sideStreet(city, step.position(), heading, side)
                        || RoadTraffic.sideStreet(city, step.position(), heading, side.getOpposite())) cost += 10;
                for (var delay : delays) if (delay.box().intersects(box)) cost += delay.cost();
                if (loaded && !roomy(city, vehicle, step, box)) cost += Math.max(12, cruise / 2);
                return cost;
            });
        }

        int edge(Leg from, Leg to) {
            boolean reverse = from.heading() == to.heading()
                    && (to.position().getX() - from.position().getX()) * to.heading().getStepX()
                     + (to.position().getZ() - from.position().getZ()) * to.heading().getStepZ() < 0;
            int cost = reverse ? Math.max(cruise, 54) : cruise;
            if (from.heading() != to.heading())
                cost += (from.heading().getOpposite() == to.heading() ? 132 : 76) + (loaded ? 36 : 0);
            return cost + Math.abs(to.position().getY() - from.position().getY()) * (loaded ? 42 : 18);
        }
    }

    private static Plan route(TravelCosts road, BlockPos destination, double tolerance, Vec3 forward, Map<Leg, Long> blocked) {
        var start = new Leg(road.vehicle.blockPosition(), road.vehicle.getDirection());
        var queue = new PriorityQueue<Node>(Comparator.comparingDouble(Node::estimate)
                .thenComparing(Comparator.comparingInt(Node::cost).reversed()));
        Map<Leg, Integer> costs = new HashMap<>();
        Map<Leg, Leg> previous = new HashMap<>();
        double closest = distance(start.position(), destination);
        Leg best = start;
        costs.put(start, 0);
        queue.add(new Node(start, 0, road.opposing == null ? estimate(start.position(), destination, tolerance, road.cruise) : 0));

        for (int visited = 0; !queue.isEmpty() && visited < road.budget;) {
            var node = queue.remove();
            var leg = node.leg();
            if (node.cost() != costs.get(leg)) continue;
            visited++;
            var at = leg.position();
            double remaining = distance(at, destination);
            if (road.opposing == null) {
                if (remaining < closest) { closest = remaining; best = leg; }
                if (reachedDestination(road.city, road.vehicle, Vec3.atBottomCenterOf(at), destination, tolerance)) { best = leg; break; }
            } else if (awayFromTraffic(road.vehicle, road.opposing, leg, forward)) {
                best = leg;
                break;
            }
            for (var direction : Direction.Plane.HORIZONTAL) {
                var ahead = at.relative(direction);
                boolean reverse = road.detour && direction == leg.heading().getOpposite();
                boolean turn = !reverse && leg.heading() != direction;
                if (Math.abs(ahead.getX() - start.position().getX()) > road.radius || Math.abs(ahead.getZ() - start.position().getZ()) > road.radius
                        || turn && !road.turns.computeIfAbsent(at, pos -> canTurn(road.city, road.vehicle, pos, road.blockers))) continue;
                for (int dy : STEP_HEIGHTS) {
                    var next = ahead.offset(0, dy, 0);
                    var move = new Leg(next, reverse ? leg.heading() : direction);
                    if (blocked.containsKey(move) || Math.abs(next.getY() - start.position().getY()) > 10) continue;
                    int penalty = road.penalty(move);
                    if (penalty < 0) continue;
                    int cost = node.cost() + road.edge(leg, move) + penalty;
                    if (cost < costs.getOrDefault(move, Integer.MAX_VALUE)) {
                        previous.put(move, leg);
                        costs.put(move, cost);
                        queue.add(new Node(move, cost, cost + (road.opposing == null ? estimate(next, destination, tolerance, road.cruise) : 0)));
                    }
                    break;
                }
            }
        }
        var path = new ArrayList<Leg>();
        for (var p = best; !p.equals(start); p = previous.get(p)) path.add(p);
        Collections.reverse(path);
        // The graph uses block centres. A vehicle just inside the last block
        // can still be outside the actual arrival radius, or halfway into a turn.
        var position = road.vehicle.position();
        boolean finish = path.isEmpty() && road.opposing == null
                && reachedDestination(road.city,road.vehicle,Vec3.atBottomCenterOf(start.position()),destination,tolerance);
        boolean turning = !path.isEmpty() && path.getFirst().heading()!=start.heading();
        if ((finish || turning) && !reached(position,start.position(),.035)
                && !blocked.containsKey(start) && road.penalty(start)>=0) path.addFirst(start);
        return new Plan(path, costs.get(best));
    }

    private static boolean awayFromTraffic(Entity vehicle, Entity opposing, Leg leg, Vec3 forward) {
        var at = Vec3.atBottomCenterOf(leg.position());
        var heading = Vec3.directionFromRotation(0, leg.heading().toYRot());
        double shoulder = Math.abs(RoadTraffic.cross(forward, heading)) > .5 ? RoadTraffic.halfLength(vehicle) : RoadTraffic.halfWidth(vehicle);
        return at.subtract(vehicle.position()).dot(forward) < 1
                && Math.abs(RoadTraffic.cross(forward, at.subtract(opposing.position()))) > shoulder + RoadTraffic.halfWidth(opposing) + .55;
    }

    private static boolean open(ServerLevel city, Entity vehicle, Leg leg, List<Entity> blockers) {
        return openEnvelope(city,vehicle,leg,blockers)!=null;
    }

    private static AABB openEnvelope(ServerLevel city, Entity vehicle, Leg leg, List<Entity> blockers) {
        var position = Vec3.atBottomCenterOf(leg.position());
        if (!paved(city,leg.position()) || !wheelsOnRoad(city,position,vehicle.getBbWidth())) return null;
        var box = envelope(vehicle, leg.heading(), position);
        if (!clear(city,vehicle,box)) return null;
        if (!blockers.isEmpty()) {
            // Match the pedestrian corridor and the .75 braking distance used by follow().
            var clearance=box.inflate(.2,.1,.2).expandTowards(leg.heading().getStepX()*.55,0,leg.heading().getStepZ()*.55);
            if (intersectsTraffic(clearance,blockers)) return null;
        }
        return box;
    }

    private static AABB envelope(Entity vehicle, Leg leg) {
        return envelope(vehicle,leg.heading(),Vec3.atBottomCenterOf(leg.position()));
    }

    private static AABB envelope(Entity vehicle, Direction heading, Vec3 position) {
        return vehicle instanceof CityVehicle car ? CityVehicle.roadBox(position, heading.toYRot(), car.cabin())
                : vehicle.getBoundingBox().move(position.subtract(vehicle.position()));
    }

    private static boolean roomy(ServerLevel city, Entity vehicle, Leg leg, AABB box) {
        var side = leg.heading().getClockWise();
        var offset = new Vec3(side.getStepX(), 0, side.getStepZ()).scale(RoadTraffic.halfWidth(vehicle) + .75);
        var point = Vec3.atBottomCenterOf(leg.position());
        return paved(city, BlockPos.containing(point.add(offset))) && paved(city, BlockPos.containing(point.subtract(offset)))
                && clear(city, vehicle, box.inflate(Math.abs(side.getStepX()) * .45, 0, Math.abs(side.getStepZ()) * .45));
    }

    private static boolean intersectsTraffic(AABB box, List<Entity> traffic) {
        for (var other : traffic) if (other.getBoundingBox().intersects(box)) return true;
        return false;
    }

    private static boolean canTurn(ServerLevel city, Entity vehicle, BlockPos at, List<Entity> blockers) {
        if (!(vehicle instanceof CityVehicle car)) return true;
        var layout = car.cabin();
        double radius = Math.hypot(layout.width(), layout.length()) / 2;
        var p = Vec3.atBottomCenterOf(at);
        var turn = new AABB(p.x - radius, p.y, p.z - radius, p.x + radius, p.y + layout.height(), p.z + radius);
        return clear(city, vehicle, turn) && !intersectsTraffic(turn, blockers);
    }

    private static int surfaceCost(ServerLevel city, BlockPos feet) {
        var surface = city.getBlockState(feet.below());
        return surface.is(Blocks.STONE_BRICKS) || surface.is(Blocks.SMOOTH_STONE) ? 2 : 0;
    }

    private static double distance(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()) + Math.abs(a.getY() - b.getY()) * 1.4;
    }

    private static double estimate(BlockPos a, BlockPos b, double tolerance, int cruise) {
        double x = Math.abs(a.getX() - b.getX()), z = Math.abs(a.getZ() - b.getZ());
        double horizontal = Math.max(Math.max(x, z) - tolerance, x + z - tolerance * Math.sqrt(2));
        double vertical = Math.abs(a.getY() - b.getY()) - Math.max(.8, tolerance * .45);
        return cruise * Math.max(0, horizontal) + 18 * Math.max(0, vertical);
    }

    private RoadDriving() {}
}
