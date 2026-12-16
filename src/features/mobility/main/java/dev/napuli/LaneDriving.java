package dev.napuli;

import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Driving along the real streets, which run in every direction: the car keeps to the right of the street line and turns
 * gradually. Where the lane is blocked or ends, RoadDriving looks for a way around block by block.
 */
final class LaneDriving {
    private static final class State {
        BlockPos goal;
        List<Vec3> lane = List.of();
        int next;
        double speed;
        long since = -1, offUntil;
        boolean traffic, centre;
        BlockPos tried;
        Vec3 still;
        long stillSince, asked;
        int retries, back;
    }
    private static final AttachmentType<State> LANE = AttachmentRegistry.create(Napuli.id("street_lane"));
    private static final int PATIENCE = 60;
    /** the levels that hold the streets of the real map */
    static final java.util.Set<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>> CITIES = new java.util.HashSet<>(java.util.Set.of(NapoliMap.LEVEL));

    private static final AttachmentType<Long> GUIDED = AttachmentRegistry.create(Napuli.id("lane_guided"));

    static void register() {}
    /** it has just followed a surveyed lane: braking beside a wall is then no crash */
    static boolean guided(Entity vehicle) { return vehicle.level().getGameTime() - vehicle.getAttachedOrElse(GUIDED, Long.MIN_VALUE / 2) < 10; }
    static void forget(Entity vehicle) { vehicle.removeAttached(LANE); }

    /** null when the lane is of no use here */
    static RoadDriving.Result advance(Entity vehicle, ServerLevel city, BlockPos goal, double speed) {
        if (!CITIES.contains(city.dimension())) return null;
        var s = vehicle.getAttachedOrCreate(LANE, State::new);
        long now = city.getGameTime();
        if (now < s.offUntil) return null;
        var at = vehicle.position();
        if (s.back > 0) {
            s.back--;
            if (reverse(vehicle, city, at)) return RoadDriving.Result.ADVANCING;
            s.back = 0;
        }
        if (!goal.equals(s.tried)) { s.tried = goal.immutable(); s.centre = false; s.retries = 0; }
        if (!goal.equals(s.goal)) {
            s.goal = goal.immutable();
            s.lane = CityNetwork.lanes(s.centre ? 0 : 1.7, vehicle.getBbWidth() / 2 + .3, CityRoutes.driveNodes(vehicle, goal, null));
            if (!s.lane.isEmpty() && asphalt(s.lane.getLast(), Vec3.atBottomCenterOf(goal))) {
                s.lane = new java.util.ArrayList<>(s.lane);
                s.lane.add(Vec3.atBottomCenterOf(goal));
            }
            // already on the last stretch
            if (s.lane.size() == 1) s.lane = List.of(at, s.lane.getFirst());
            s.next = start(s.lane, at);
            if (s.next < 0) return giveUp(s, now, 60);
        }
        while (s.next < s.lane.size() && passed(s, at)) s.next++;
        if (s.next >= s.lane.size()) {
            boolean there = s.lane.getLast().subtract(Vec3.atBottomCenterOf(goal)).horizontalDistanceSqr() < 3.2 * 3.2;
            s.goal = null;
            if (there) return RoadDriving.Result.ARRIVED;
            s.offUntil = now + 100;
            return null;
        }
        var target = ahead(s, at, 2.2 + s.speed * 5);
        var offset = target.subtract(at).multiply(1, 0, 1);
        float wanted = (float) Math.toDegrees(Math.atan2(-offset.x, offset.z)), turn = Mth.wrapDegrees(wanted - vehicle.getYRot());
        float yaw = vehicle.getYRot() + Math.clamp(turn, -11, 11);
        var direction = Vec3.directionFromRotation(0, yaw);
        RoadTraffic.signal(vehicle, direction, now);
        var pedestrians = RoadTraffic.watchPedestrians(city, vehicle, direction, 4 + s.speed * 4, Math.max(s.speed, speed * .5));
        if (RoadTraffic.crossing(city, vehicle, direction) != RoadTraffic.Crossing.CLEAR) return waiting(s, now, true);
        double limit = speed * (city.isRaining() ? .76 : 1);
        double bend = bend(s, at, 5 + s.speed * 8);
        if (bend > .35) limit = Math.min(limit, bend > 1 ? .2 : .3);
        if (Math.abs(turn) > 35) limit = Math.min(limit, .12);
        double gap = Math.min(pedestrians.gap(), RoadDriving.trafficGap(city, vehicle, direction, 3.5 + s.speed * 6));
        double allowed = Math.min(limit, Math.sqrt(.17 * Math.max(0, gap - .75)));
        s.speed = Mth.approach((float) s.speed, (float) allowed, allowed < s.speed ? .085f : .03f);
        double step = Math.min(s.speed, allowed);
        if (step < .001) {
            // somebody is caught between the bumper and a wall: give way
            if (s.since >= 0 && now - s.since > 30 && pedestrians.gap() < .75 && s.retries < 3) { s.retries++; s.back = 16; s.since = -1; s.speed = 0; return RoadDriving.Result.WAITING; }
            return waiting(s, now, pedestrians.clearing()); }
        var next = at.add(direction.scale(step));
        double y = surface(city, next.x, next.z, at.y);
        if (Double.isNaN(y) || !bodyFits(city, vehicle, next, direction, Math.max(y, at.y), s.centre)) {
            // a corner taken too tight, or a wall that juts out: back a little, then along the middle of the street
            if (s.since >= 0 && now - s.since > 12 && s.retries < 3) { s.retries++; s.centre = true; s.back = 22; s.goal = null; s.since = -1; s.speed = 0; return RoadDriving.Result.WAITING; }
            return waiting(s, now, false);
        }
        var motion = new Vec3(next.x - at.x, Math.clamp(y - at.y, -.35, .35), next.z - at.z);
        if (!RoadTraffic.clearStep(city, vehicle, vehicle.getBoundingBox(), vehicle.getBoundingBox().move(motion), .05)) return waiting(s, now, false);
        glide(vehicle, motion, yaw);
        s.since = -1;
        return RoadDriving.Result.ADVANCING;
    }

    /** Stuck for good, across an alley or against a wall: back into the lane a few metres further on. */
    static boolean rejoin(Entity vehicle, ServerLevel city, BlockPos goal) {
        if (!CITIES.contains(city.dimension())) return false;
        var s = vehicle.getAttachedOrCreate(LANE, State::new);
        long now = city.getGameTime();
        var at = vehicle.position();
        // a service that has only just set off again, or that waits where it was sent, is not stuck
        boolean waiting = now - s.asked > 5 || goal.distToCenterSqr(at) < 16 * 16;
        s.asked = now;
        if (waiting || s.still == null || s.still.distanceToSqr(at) > 1.5 * 1.5) { s.still = at; s.stillSince = now; }
        if (now - s.stillSince < 200 || now % 20 != 0) return false;
        boolean queue = !city.getEntities(vehicle, vehicle.getBoundingBox().inflate(5), RoadTraffic::vehicle).isEmpty();
        if (queue && now - s.stillSince < 500) return false;
        var lane = CityNetwork.lanes(1.7, vehicle.getBbWidth() / 2 + .3, CityRoutes.driveNodes(vehicle, goal, null));
        int from = start(lane, at);
        if (from < 0) return false;
        for (int i = Math.max(0, from - 1); i + 1 < lane.size(); i++) {
            Vec3 a = lane.get(i), b = lane.get(i + 1);
            var direction = b.subtract(a).multiply(1, 0, 1);
            double length = direction.length();
            if (length < .01) continue;
            direction = direction.scale(1 / length);
            for (double t = 0; t < length; t++) {
                var p = a.lerp(b, t / length);
                double far = p.subtract(at).horizontalDistance();
                if (far < 3 || far > 24 || p.subtract(at).dot(direction) < 0) continue;
                double y = surface(city, p.x, p.z, at.y + (p.y - at.y));
                if (Double.isNaN(y)) continue;
                float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
                p = new Vec3(p.x, y, p.z);
                if (!bodyFits(city, vehicle, p, direction, y) || !city.getEntities(vehicle, vehicle.getBoundingBox().move(p.subtract(at)).inflate(1.2, 0, 1.2), RoadTraffic::obstacle).isEmpty()) continue;
                RoadDriving.forget(vehicle);
                vehicle.teleportTo(city, p.x, p.y, p.z, java.util.Set.of(), yaw, 0, true);
                return true;
            }
        }
        return false;
    }
    private static boolean reverse(Entity vehicle, ServerLevel city, Vec3 at) {
        var direction = Vec3.directionFromRotation(0, vehicle.getYRot()).reverse();
        var next = at.add(direction.scale(.14));
        double y = surface(city, next.x, next.z, at.y);
        if (Double.isNaN(y) || !bodyFits(city, vehicle, next, direction, Math.max(y, at.y))) return false;
        var motion = new Vec3(next.x - at.x, Math.clamp(y - at.y, -.35, .35), next.z - at.z);
        if (!RoadTraffic.clearStep(city, vehicle, vehicle.getBoundingBox(), vehicle.getBoundingBox().move(motion), .05)) return false;
        RoadTraffic.signal(vehicle, direction, city.getGameTime());
        glide(vehicle, motion, vehicle.getYRot());
        return true;
    }
    /** moves along a surveyed lane: what stands beside it has been measured, so only the checks above can stop the body */
    static void glide(Entity vehicle, Vec3 motion, float yaw) {
        vehicle.setAttached(GUIDED, vehicle.level().getGameTime());
        vehicle.setYRot(yaw);
        if (vehicle instanceof LivingEntity living) { living.setYBodyRot(yaw); living.setYHeadRot(yaw); }
        boolean before = vehicle.noPhysics;
        vehicle.noPhysics = true;
        vehicle.move(MoverType.SELF, motion);
        vehicle.noPhysics = before;
        vehicle.setOnGround(true);
        vehicle.setDeltaMovement(Vec3.ZERO);
    }

    /** a drive or a forecourt that the street network does not know: asphalt all the way from the street to the goal */
    private static boolean asphalt(Vec3 from, Vec3 to) {
        double length = to.subtract(from).horizontalDistance();
        if (length < 3 || length > 45) return false;
        for (double t = 0; t <= length; t++) {
            var p = from.lerp(to, t / length);
            if (RealMap.get().surface(Mth.floor(p.x), Mth.floor(p.z)) != RealMap.ROAD) return false;
        }
        return true;
    }

    private static RoadDriving.Result waiting(State s, long now, boolean traffic) {
        s.speed = 0;
        s.traffic = traffic;
        if (s.since < 0) s.since = now;
        return now - s.since > (traffic ? PATIENCE * 7 : PATIENCE) ? giveUp(s, now, 160) : RoadDriving.Result.WAITING;
    }
    private static RoadDriving.Result giveUp(State s, long now, int ticks) { s.goal = null; s.speed = 0; s.since = -1; s.offUntil = now + ticks; return null; }

    /** stopped for someone who is crossing or goes first, not in front of a closure */
    static boolean forTraffic(Entity vehicle) { var s = vehicle.getAttached(LANE); return s != null && s.since >= 0 && s.traffic; }

    /** a wall, a works barrier or a parked vehicle across the next stretch of the street */
    static boolean closedAhead(ServerLevel city, Entity vehicle, Vec3 motion) {
        var direction = motion.multiply(1, 0, 1).normalize();
        double length = motion.horizontalDistance(), y = vehicle.getY();
        var parked = city.getEntities(vehicle, vehicle.getBoundingBox().expandTowards(motion).inflate(.5, 1, .5), other -> RoadDriving.parked(other, city.getGameTime()));
        for (double step = 1; step <= length; step++) {
            var at = vehicle.position().add(direction.scale(step));
            if (!city.hasChunkAt(BlockPos.containing(at))) return false;
            double ground = surface(city, at.x, at.z, y);
            if (Double.isNaN(ground) || !bodyFits(city, vehicle, at, direction, ground)) return true;
            y = ground;
            for (var other : parked) if (RoadTraffic.bodiesMeet(vehicle, at, Math.atan2(-direction.x, direction.z), other, .05)) return true;
        }
        return false;
    }

    /** the first point beyond the vehicle, -1 when the lane is too far away */
    private static int start(List<Vec3> lane, Vec3 at) {
        int best = -1;
        double near = 10 * 10;
        for (int i = 0; i + 1 < Math.min(lane.size(), 8); i++) {
            var a = lane.get(i); var d = lane.get(i + 1).subtract(a).multiply(1, 0, 1);
            double t = Math.clamp(at.subtract(a).dot(d) / Math.max(.001, d.lengthSqr()), 0, 1), far = a.add(d.scale(t)).subtract(at).horizontalDistanceSqr();
            if (far < near) { near = far; best = t <= 0 ? i : i + 1; }
        }
        return best;
    }
    private static boolean passed(State s, Vec3 at) {
        var p = s.lane.get(s.next);
        var offset = p.subtract(at).multiply(1, 0, 1);
        if (offset.horizontalDistanceSqr() < 1.1) return true;
        // a sharp corner is cut short: once beside the next stretch, the corner itself is behind
        if (s.next + 1 < s.lane.size() && offset.horizontalDistanceSqr() < 6 * 6) {
            var along = s.lane.get(s.next + 1).subtract(p).multiply(1, 0, 1);
            double t = -offset.dot(along) / Math.max(.001, along.lengthSqr());
            if (t > 0 && t < 1 && offset.add(along.scale(t)).lengthSqr() < 2.5 * 2.5) return true;
        }
        return s.next > 0 && offset.dot(p.subtract(s.lane.get(s.next - 1)).multiply(1, 0, 1)) <= 0;
    }
    /** a point of the lane this far ahead */
    private static Vec3 ahead(State s, Vec3 at, double distance) {
        var from = at;
        for (int i = s.next; i < s.lane.size(); i++) {
            var p = s.lane.get(i);
            if (i == s.next && i > 0) {
                var a = s.lane.get(i - 1); var d = p.subtract(a).multiply(1, 0, 1);
                from = a.add(d.scale(Math.clamp(at.subtract(a).dot(d) / Math.max(.001, d.lengthSqr()), 0, 1)));
            }
            double length = p.subtract(from).horizontalDistance();
            if (length >= distance) return from.lerp(p, distance / length);
            distance -= length;
            from = p;
        }
        return s.lane.getLast();
    }
    /** the sharpest turn of the lane, in radians, within this distance */
    private static double bend(State s, Vec3 at, double distance) {
        double sharpest = 0;
        for (int i = Math.max(1, s.next); i + 1 < s.lane.size() && s.lane.get(i).subtract(at).horizontalDistance() < distance; i++) {
            var a = s.lane.get(i).subtract(s.lane.get(i - 1)).multiply(1, 0, 1).normalize(); var b = s.lane.get(i + 1).subtract(s.lane.get(i)).multiply(1, 0, 1).normalize();
            sharpest = Math.max(sharpest, Math.acos(Math.clamp(a.dot(b), -1, 1)));
        }
        return sharpest;
    }

    /** height of what one drives on here, not more than a low step away; NaN at a wall or over a void */
    static double surface(ServerLevel city, double x, double z, double y) {
        double slope = RealSlope.ground(city, x, z, y, 1.05);
        if (!Double.isNaN(slope)) return slope;
        int bx = Mth.floor(x), bz = Mth.floor(z), top = Mth.floor(y) + 1;
        var pos = new BlockPos.MutableBlockPos(bx, top, bz);
        if (!city.hasChunkAt(pos)) return Double.NaN;
        for (int by = top; by >= top - 4; by--) {
            var shape = city.getBlockState(pos.setY(by)).getCollisionShape(city, pos);
            if (shape.isEmpty()) continue;
            double height = by + shape.max(net.minecraft.core.Direction.Axis.Y);
            return height <= y + 1.05 ? height : Double.NaN;
        }
        return Double.NaN;
    }
    /** the middle and the nose of the body, above the kerbs */
    static boolean bodyFits(ServerLevel city, Entity vehicle, Vec3 at, Vec3 direction, double y) { return bodyFits(city, vehicle, at, direction, y, false); }
    /** squeezing: mirrors folded, a hair from the walls on both sides */
    private static boolean bodyFits(ServerLevel city, Entity vehicle, Vec3 at, Vec3 direction, double y, boolean squeezing) {
        double half = squeezing ? .45 : vehicle.getBbWidth() * .38, nose = Math.max(0, RoadTraffic.halfLength(vehicle) - half);
        for (double along : new double[]{0, nose}) {
            double x = at.x + direction.x * along, z = at.z + direction.z * along;
            if (!city.hasChunkAt(BlockPos.containing(x, y, z))) return false;
            for (var shape : city.getBlockCollisions(vehicle, new AABB(x - half, y + 1.1, z - half, x + half, y + Math.max(1.3, vehicle.getBbHeight() - .1), z + half)))
                if (!hanging(city, BlockPos.containing(shape.bounds().getCenter()))) return false;
        }
        return true;
    }
    /** shop signs, awnings and branches over the street give way */
    private static boolean hanging(ServerLevel city, BlockPos at) {
        var state = city.getBlockState(at);
        return state.is(net.minecraft.tags.BlockTags.LEAVES)
                || !state.isCollisionShapeFullBlock(city, at) && city.getBlockState(at.below()).getCollisionShape(city, at.below()).isEmpty();
    }
    private LaneDriving() {}
}
