package dev.napuli;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Local, loaded street routing and steering shared by the road vehicles driven by the city. */
final class RoadDriving {
    enum Result { ADVANCING, WAITING, ARRIVED }

    private static final TagKey<Block> PAVEMENT = TagKey.create(Registries.BLOCK, Napuli.id("road_surfaces"));
    private static final AttachmentType<Steering> STEERING = AttachmentRegistry.create(Napuli.id("road_steering"));
    private static final int SEARCH_RADIUS = 42, SEARCH_BUDGET = 1800;
    private static final int AMBULANCE_DETOUR_RADIUS = 68, AMBULANCE_DETOUR_BUDGET = 5400;
    private static final int YIELD_TICKS = 220;
    private static final double BRAKING = .085;

    private static final class Steering {
        BlockPos target;
        List<Leg> route = List.of();
        int next;
        long retry, stoppedSince = -1, priorityUntil;
        double speed;
        PullOver yielding;
        final Map<Leg, Long> blocked = new HashMap<>();
    }

    private record Leg(BlockPos position, Direction heading) {}
    private record Node(Leg leg, int cost, double estimate) {}
    private record PullOver(UUID other, Vec3 forward, long until) {}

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

    static boolean paved(ServerLevel city, BlockPos feet) {
        return city.hasChunkAt(feet) && city.getBlockState(feet.below()).is(PAVEMENT)
                && city.getFluidState(feet).isEmpty() && !CityProperty.home(city, feet) && CityLivingHomes.at(feet) == null;
    }

    static boolean fits(ServerLevel city, BlockPos feet, double width, double height) {
        return fits(city, Vec3.atBottomCenterOf(feet), width, height, null);
    }

    static Direction departure(ServerLevel city, BlockPos at, BlockPos goal) {
        return departure(city, at, goal, VehicleCabin.layout(0));
    }

    static Direction departure(ServerLevel city, BlockPos at, BlockPos goal, VehicleCabin.Layout layout) {
        if (!fits(city, at, layout.width(), layout.height())) return null;
        var position = Vec3.atBottomCenterOf(at);
        Direction best = null;
        double score = Double.POSITIVE_INFINITY;
        for (var direction : Direction.Plane.HORIZONTAL) {
            var ahead = at.relative(direction);
            if (!paved(city, ahead) || !paved(city, ahead.relative(direction))) continue;
            if (!clear(city, null, CityVehicle.roadBox(position, direction.toYRot(), layout))) continue;
            var distance = ahead.distSqr(goal);
            if (distance < score) { best = direction; score = distance; }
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

    private static boolean clear(ServerLevel city, Entity vehicle, AABB box) {
        for (double x : new double[]{box.minX, box.maxX}) for (double z : new double[]{box.minZ, box.maxZ})
            if (!city.hasChunkAt(BlockPos.containing(x, box.minY, z))) return false;
        return !city.getBlockCollisions(vehicle, box).iterator().hasNext();
    }

    private static boolean wheelsOnRoad(ServerLevel city, Vec3 position, double width) {
        double tire = width * .335;
        for (int x : new int[]{-1, 1}) for (int z : new int[]{-1, 1}) {
            var contact = BlockPos.containing(position.add(x * tire, 0, z * tire));
            if (!paved(city, contact) && !paved(city, contact.below()) && !paved(city, contact.above())) return false;
        }
        return true;
    }

    static Result advance(Entity vehicle, ServerLevel city, BlockPos destination, double speed, double tolerance) {
        var state = vehicle.getAttachedOrCreate(STEERING, Steering::new);
        var position = vehicle.position();
        long now = city.getGameTime();
        if (state.yielding == null && reachedDestination(city, vehicle, position, destination, tolerance)) {
            vehicle.setDeltaMovement(Vec3.ZERO);
            state.stoppedSince = -1;
            state.route = List.of();
            state.retry = 0;
            return Result.ARRIVED;
        }
        if (!destination.equals(state.target)) {
            state.target = destination.immutable();
            state.blocked.clear();
            if (state.yielding == null) {
                state.route = List.of();
                state.retry = 0;
            }
        }
        while (state.next < state.route.size() && reached(position, state.route.get(state.next).position(), .035)) state.next++;
        if (state.yielding != null) {
            var other = city.getEntity(state.yielding.other());
            if (other != null && other.isAlive() && now < state.yielding.until()
                    && other.position().subtract(position).dot(state.yielding.forward()) > -6) {
                if (state.next >= state.route.size()) {
                    stop(vehicle);
                    return Result.WAITING;
                }
                return follow(vehicle, city, state, speed, now);
            }
            state.yielding = null;
            state.route = List.of();
            state.retry = now;
            state.stoppedSince = -1;
        }

        if (awaitingPullOver(vehicle, city, now)) {
            state.priorityUntil = now + 2;
            return waiting(vehicle, state, now);
        }
        if (state.next >= state.route.size()) {
            if (now < state.retry) return waiting(vehicle, state, now);
            boolean detour = state.stoppedSince >= 0 && now - state.stoppedSince >= 16;
            state.blocked.values().removeIf(until -> until <= now);
            var forward = Vec3.directionFromRotation(0, vehicle.getYRot());
            RoadTraffic.signal(vehicle, forward, now);
            var opposing = detour ? oncoming(city, vehicle, forward, now) : null;
            if (opposing != null && !RoadTraffic.goesFirst(vehicle, opposing, now)) {
                state.route = route(city, vehicle, destination, tolerance, true, opposing, forward, state.blocked);
                if (!state.route.isEmpty()) state.yielding = new PullOver(opposing.getUUID(), forward, now + YIELD_TICKS);
            }
            if (state.yielding == null) state.route = route(city, vehicle, destination, tolerance, detour, null, forward, state.blocked);
            state.next = 0;
            state.retry = now + (state.route.isEmpty() ? 18 : 0);
            if (state.route.isEmpty()) return waiting(vehicle, state, now);
        }
        return follow(vehicle, city, state, speed, now);
    }

    private static Result follow(Entity vehicle, ServerLevel city, Steering state, double speed, long now) {
        var position = vehicle.position();
        var leg = state.route.get(state.next);
        Vec3 target = Vec3.atBottomCenterOf(leg.position());
        Vec3 offset = target.subtract(position);
        Vec3 direction = offset.multiply(1, 0, 1).normalize();
        RoadTraffic.signal(vehicle, direction, now);
        if (RoadTraffic.yieldAtCrossing(city, vehicle, direction)) return waiting(vehicle, state, now);
        double speedLimit = speed * (city.isRaining() ? .76 : 1);
        float yaw = leg.heading().toYRot();
        if (detoursAroundClosures(vehicle)) {
            if (now % 5 == 0 && !routeAheadOpen(city, vehicle, state)) return blocked(vehicle, state, now);
            if (state.next + 2 < state.route.size() && state.route.get(state.next + 2).heading() != leg.heading())
                speedLimit = Math.min(speedLimit, .24);
        }
        if (direction.dot(Vec3.directionFromRotation(0, yaw)) < -.65) speedLimit = Math.min(speedLimit, .19);
        float turn = Mth.wrapDegrees(yaw - vehicle.getYRot());
        if (direction.horizontalDistanceSqr() > 0 && !orient(city, vehicle, turn)) return blocked(vehicle, state, now);
        if (Math.abs(turn) > 25) {
            stop(vehicle);
            return Result.ADVANCING;
        }
        double gap = trafficGap(city, vehicle, direction, 2.8 + state.speed * 5);
        double allowed = Math.min(speedLimit, Math.sqrt(2 * BRAKING * Math.max(0, gap - .75)));
        state.speed = Mth.approach((float) state.speed, (float) allowed, allowed < state.speed ? (float) BRAKING : .044f);
        double step = Math.min(Math.min(state.speed, allowed), offset.horizontalDistance());
        if (step < .001) return waiting(vehicle, state, now);

        var motion = direction.scale(step);
        if (!wheelsOnRoad(city, position.add(motion), vehicle.getBbWidth())) {
            state.yielding = null;
            state.route = List.of();
            return waiting(vehicle, state, now);
        }
        var box = vehicle.getBoundingBox();
        if (!RoadTraffic.clearStep(city, vehicle, box, box.move(motion), .05))
            return waiting(vehicle, state, now);
        vehicle.move(MoverType.SELF, motion.add(0, -.06, 0));
        vehicle.setDeltaMovement(Vec3.ZERO);
        if (vehicle.position().subtract(position).horizontalDistanceSqr() < .00001) return blocked(vehicle, state, now);
        state.stoppedSince = -1;
        return Result.ADVANCING;
    }

    private static boolean routeAheadOpen(ServerLevel city, Entity vehicle, Steering state) {
        int end = Math.min(state.next + 4, state.route.size());
        for (int i = state.next; i < end; i++) {
            if (!open(city, vehicle, state.route.get(i), List.of())) {
                state.route = state.route.subList(0, i);
                return i != state.next;
            }
        }
        return true;
    }

    private static Result blocked(Entity vehicle, Steering state, long now) {
        if (detoursAroundClosures(vehicle) && state.yielding == null && state.next < state.route.size()
                && state.stoppedSince >= 0 && now - state.stoppedSince >= 12) {
            state.blocked.put(state.route.get(state.next), now + 90);
            state.route = List.of();
            state.retry = now + 4;
        }
        return waiting(vehicle, state, now);
    }

    private static boolean awaitingPullOver(Entity vehicle, ServerLevel city, long now) {
        return !city.getEntities(vehicle, vehicle.getBoundingBox().inflate(20, 1, 20), other -> {
            if (!RoadTraffic.vehicle(other) || !other.isAlive()) return false;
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
            var offset = other.position().subtract(vehicle.position());
            double ahead = offset.dot(forward);
            if (ahead <= 0 || ahead >= distance || Math.abs(RoadTraffic.cross(forward, offset)) > 2.2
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
        if (state.yielding == null && !state.route.isEmpty() && now - state.stoppedSince >= 16 && now >= state.retry) {
            state.route = List.of();
            state.retry = now + 1;
        }
        return Result.WAITING;
    }

    private static boolean reached(Vec3 point, BlockPos destination, double tolerance) {
        var offset = Vec3.atBottomCenterOf(destination).subtract(point);
        return offset.horizontalDistanceSqr() <= tolerance * tolerance && Math.abs(offset.y) <= Math.max(.8, tolerance * .45);
    }

    private static boolean isAmbulance(Entity vehicle) { return vehicle instanceof CityVehicle car && car.ambulance(); }
    private static boolean detoursAroundClosures(Entity vehicle) {
        return vehicle instanceof CityVehicle car && (car.ambulance() || car.towTruck());
    }

    private static boolean reachedDestination(ServerLevel city, Entity vehicle, Vec3 point, BlockPos destination, double tolerance) {
        if (!reached(point, destination, tolerance)) return false;
        if (!isAmbulance(vehicle)) return true;
        var target = Vec3.atBottomCenterOf(destination);
        if (!city.hasChunkAt(destination)) return false;
        return city.clip(new ClipContext(point.add(0, 1, 0), target.add(0, 1, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, vehicle)).getType() == HitResult.Type.MISS;
    }

    private static double trafficGap(ServerLevel city, Entity vehicle, Vec3 direction, double lookAhead) {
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

    private static List<Leg> route(ServerLevel city, Entity vehicle, BlockPos destination, double tolerance,
                                   boolean detour, Entity opposing, Vec3 forward, Map<Leg, Long> blocked) {
        var start = new Leg(vehicle.blockPosition(), vehicle.getDirection());
        var queue = new PriorityQueue<Node>(Comparator.comparingDouble(Node::estimate));
        Map<Leg, Integer> costs = new HashMap<>();
        Map<Leg, Leg> previous = new HashMap<>();
        Map<Leg, Boolean> usable = new HashMap<>();
        Map<BlockPos, Boolean> turns = new HashMap<>();
        boolean emergencyDetour = detour && opposing == null && detoursAroundClosures(vehicle);
        int radius = emergencyDetour ? AMBULANCE_DETOUR_RADIUS : opposing == null ? SEARCH_RADIUS : 18;
        int budget = emergencyDetour ? AMBULANCE_DETOUR_BUDGET : SEARCH_BUDGET;
        int trafficRadius = emergencyDetour ? 22 : opposing == null ? 13 : radius + 3;
        var blockers = detour ? city.getEntities(vehicle, vehicle.getBoundingBox().inflate(trafficRadius, 2, trafficRadius), RoadTraffic::obstacle) : List.<Entity>of();
        double initial = distance(start.position(), destination), closest = initial;
        Leg best = start;
        costs.put(start, 0);
        queue.add(new Node(start, 0, initial * 10));

        for (int visited = 0; !queue.isEmpty() && visited < budget; visited++) {
            var node = queue.remove();
            var leg = node.leg();
            if (node.cost() != costs.get(leg)) continue;
            var at = leg.position();
            double remaining = distance(at, destination);
            if (opposing == null) {
                if (remaining < closest) { closest = remaining; best = leg; }
                if (reachedDestination(city, vehicle, Vec3.atBottomCenterOf(at), destination, tolerance)) { best = leg; break; }
            } else if (awayFromTraffic(vehicle, opposing, leg, forward)) {
                best = leg;
                break;
            }
            for (var direction : Direction.Plane.HORIZONTAL) {
                var ahead = at.relative(direction);
                boolean reverse = detour && direction == leg.heading().getOpposite();
                boolean turn = !reverse && leg.heading() != direction;
                if (Math.abs(ahead.getX() - start.position().getX()) > radius || Math.abs(ahead.getZ() - start.position().getZ()) > radius
                        || turn && !turns.computeIfAbsent(at, pos -> canTurn(city, vehicle, pos, blockers))) continue;
                for (int dy : new int[]{0, 1, -1}) {
                    var next = ahead.offset(0, dy, 0);
                    var move = new Leg(next, reverse ? leg.heading() : direction);
                    if (blocked.containsKey(move) || Math.abs(next.getY() - start.position().getY()) > 10 || !usable.computeIfAbsent(move, p ->
                            open(city, vehicle, p, blockers))) continue;
                    int cost = node.cost() + (reverse ? 17 : turn ? 13 : 10) + Math.abs(dy) * 5 + surfaceCost(city, next);
                    if (cost < costs.getOrDefault(move, Integer.MAX_VALUE)) {
                        previous.put(move, leg);
                        costs.put(move, cost);
                        queue.add(new Node(move, cost, cost + (opposing == null ? distance(next, destination) * 10 : 0)));
                    }
                    break;
                }
            }
        }
        if (best.equals(start)) return List.of();
        var path = new ArrayList<Leg>();
        for (var p = best; !p.equals(start); p = previous.get(p)) path.add(p);
        Collections.reverse(path);
        return path;
    }

    private static boolean awayFromTraffic(Entity vehicle, Entity opposing, Leg leg, Vec3 forward) {
        var at = Vec3.atBottomCenterOf(leg.position());
        var heading = Vec3.directionFromRotation(0, leg.heading().toYRot());
        double shoulder = Math.abs(RoadTraffic.cross(forward, heading)) > .5 ? RoadTraffic.halfLength(vehicle) : RoadTraffic.halfWidth(vehicle);
        return at.subtract(vehicle.position()).dot(forward) < 1
                && Math.abs(RoadTraffic.cross(forward, at.subtract(opposing.position()))) > shoulder + RoadTraffic.halfWidth(opposing) + .55;
    }

    private static boolean open(ServerLevel city, Entity vehicle, Leg leg, List<Entity> blockers) {
        var position = Vec3.atBottomCenterOf(leg.position());
        if (!fits(city, position, vehicle.getBbWidth(), vehicle.getBbHeight(), vehicle)) return false;
        var envelope = vehicle instanceof CityVehicle car ? CityVehicle.roadBox(position, leg.heading().toYRot(), car.cabin())
                : vehicle.getBoundingBox().move(position.subtract(vehicle.position()));
        if (!clear(city, vehicle, envelope)) return false;
        var box = envelope.inflate(.15, .1, .15);
        return blockers.stream().noneMatch(other -> other.getBoundingBox().intersects(box));
    }

    private static boolean canTurn(ServerLevel city, Entity vehicle, BlockPos at, List<Entity> blockers) {
        if (!(vehicle instanceof CityVehicle car)) return true;
        var layout = car.cabin();
        double radius = Math.hypot(layout.width(), layout.length()) / 2;
        var p = Vec3.atBottomCenterOf(at);
        var turn = new AABB(p.x - radius, p.y, p.z - radius, p.x + radius, p.y + layout.height(), p.z + radius);
        return clear(city, vehicle, turn) && blockers.stream().noneMatch(other -> other.getBoundingBox().intersects(turn));
    }

    private static int surfaceCost(ServerLevel city, BlockPos feet) {
        var surface = city.getBlockState(feet.below());
        return surface.is(Blocks.STONE_BRICKS) || surface.is(Blocks.SMOOTH_STONE) ? 2 : 0;
    }

    private static double distance(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ()) + Math.abs(a.getY() - b.getY()) * 1.4;
    }

    private RoadDriving() {}
}
