package dev.napuli;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local right of way. A stale signal from a parked, stolen or unloaded car expires by itself. */
final class RoadTraffic {
    enum Crossing { CLEAR, YIELD, EXIT_OCCUPIED }
    record Pedestrians(double gap, boolean clearing) {}

    private static final int LOCAL_TRAFFIC_LIMIT = 4;
    private static final int STALL_TICKS = 240;
    private static final AttachmentType<Intent> APPROACH = AttachmentRegistry.create(Napuli.id("traffic_approach"));
    private static final AttachmentType<Long> LAST_SIREN = AttachmentRegistry.create(Napuli.id("last_siren"));
    private static final AttachmentType<Progress> PROGRESS = AttachmentRegistry.create(Napuli.id("traffic_progress"));
    private static final AttachmentType<Warning> WARNING = AttachmentRegistry.create(Napuli.id("traffic_warning"));
    private static final AttachmentType<Refuge> REFUGE = AttachmentRegistry.create(Napuli.id("traffic_refuge"));
    private static final AttachmentType<Long> REFUGE_RETRY = AttachmentRegistry.create(Napuli.id("traffic_refuge_retry"));
    private static final double LOOK_AHEAD = 9;
    private static final String[] COMPLAINTS = {
            "Uè, levate 'a miezo, mannaggia 'a miseria!",
            "Jammo, spùstate! Ma che cazzo fai 'mmiez' 'a via?",
            "Uè, strunz', ce sta 'o marciapiede! Famme passà!"
    };
    private static final Pedestrians NO_PEDESTRIAN = new Pedestrians(Double.POSITIVE_INFINITY, false);
    private record Intent(Vec3 direction, Vec3 position, Vec3 movement, long first, long tick) {}
    private static final class Progress {
        Vec3 position;
        long since;
    }
    private record Warning(UUID pedestrian, long since, long politeAt, long secondBeep, long cooldown) {}
    private record Refuge(UUID vehicle, Vec3 direction, BlockPos position, long expires) {}

    static boolean vehicle(Entity entity) { return entity instanceof CityVehicle || entity instanceof Motorino; }

    static boolean obstacle(Entity other) {
        return other.isAlive() && !other.isSpectator() && !other.isPassenger()
                && (other instanceof LivingEntity || vehicle(other));
    }

    static boolean canJoin(ServerLevel city, Vec3 point, Direction heading, VehicleCabin.Layout layout) {
        var body = CityVehicle.roadBox(point, heading.toYRot(), layout).inflate(.18);
        var forward = new Vec3(heading.getStepX(), 0, heading.getStepZ());
        var mergeArea = body.expandTowards(forward.scale(5)).expandTowards(forward.scale(-3));
        var nearby = city.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, body.inflate(16, 1, 16),
                actor -> vehicle(actor) && obstacle(actor));
        if (nearby.size() >= LOCAL_TRAFFIC_LIMIT) return false;
        for (var other : nearby) {
            if (other.getBoundingBox().intersects(mergeArea)) return false;
        }
        return true;
    }

    static boolean gridlocked(Entity vehicle, long now) {
        var progress = vehicle.getAttachedOrCreate(PROGRESS, Progress::new);
        var position = vehicle.position();
        double dx = progress.position == null ? 1 : position.x - progress.position.x;
        double dz = progress.position == null ? 0 : position.z - progress.position.z;
        if (dx * dx + dz * dz >= 1 || EmergencyTraffic.yielding(vehicle)) {
            progress.position = position;
            progress.since = now;
        }
        return now - progress.since >= STALL_TICKS;
    }

    static void signal(Entity vehicle, Vec3 direction, long now) {
        if (direction.horizontalDistanceSqr() < .001) return;
        var old = active(vehicle, now);
        long first = old != null && direction.dot(old.direction()) > .7 ? old.first() : now;
        var movement = old == null ? measuredMovement(vehicle) : old.tick() == now ? old.movement()
                : vehicle.position().subtract(old.position()).scale(1.0 / (now - old.tick()));
        if (movement.horizontalDistanceSqr() > 1.5 * 1.5) movement = Vec3.ZERO;
        vehicle.setAttached(APPROACH, new Intent(direction, vehicle.position(), movement, first, now));
    }

    static boolean activeDriver(Entity vehicle, long now) { return active(vehicle, now) != null; }

    static boolean emergency(Entity vehicle) {
        if (ServiceReturn.active(vehicle)) return false;
        return vehicle instanceof CityVehicle car && (car.ambulance() || car.serviceKind()==2)
                || PoliceVehicles.managed(vehicle);
    }

    static void respond(ServerLevel city, Entity vehicle, long now) {
        var mechanics = VehicleMechanics.of(vehicle);
        mechanics.respond(city,now);
        if (mechanics.siren()) city.setAttached(LAST_SIREN,now);
    }

    static boolean sirensNearby(ServerLevel city, long now) {
        return city.getAttachedOrElse(LAST_SIREN,-10L) >= now-2;
    }

    /** where the vehicle points: the streets of the real map run in every direction, the old grid in four */
    static Vec3 heading(Entity vehicle) {
        if (vehicle.level() instanceof ServerLevel city && LaneDriving.CITIES.contains(city.dimension())) return Vec3.directionFromRotation(0, vehicle.getYRot());
        var side = vehicle.getDirection();
        return new Vec3(side.getStepX(), 0, side.getStepZ());
    }

    static Vec3 sirenDirection(Entity vehicle, long now) {
        var intent = active(vehicle,now);
        return intent != null && VehicleMechanics.of(vehicle).siren() ? intent.direction() : null;
    }

    private static Intent active(Entity vehicle, long now) {
        var intent = vehicle.getAttached(APPROACH);
        return intent != null && now - intent.tick() <= 2 && !VehicleTheft.taken(vehicle) ? intent : null;
    }

    static Vec3 movement(Entity vehicle, long now) {
        var intent = active(vehicle, now);
        return intent == null ? measuredMovement(vehicle) : intent.movement();
    }

    private static Vec3 measuredMovement(Entity actor) {
        var movement = new Vec3(actor.getX() - actor.xo, 0, actor.getZ() - actor.zo);
        return movement.horizontalDistanceSqr() <= 1.5 * 1.5 ? movement : Vec3.ZERO;
    }

    static boolean goesFirst(Entity vehicle, Entity other, long now) {
        int priority = Integer.compare(priority(vehicle), priority(other));
        if (priority != 0) return priority > 0;
        var self = active(vehicle, now);
        var opposing = active(other, now);
        if (self != null && opposing != null && self.first() != opposing.first()) return self.first() < opposing.first();
        return vehicle.getUUID().compareTo(other.getUUID()) < 0;
    }

    private static int priority(Entity vehicle) {
        if (VehicleMechanics.of(vehicle).siren()) return vehicle instanceof CityVehicle car && car.ambulance() ? 7 : 6;
        if (vehicle instanceof CityVehicle car) {
            if (car.kind() > 1) return 8;
            if (car.kind() == 1) return 5;
            if (car.ambulance()) return 4;
            if (car.serviceKind() == 2) return 3;
            if (car.towTruck() && RoadsideMechanic.onCall(car)) return 2;
        }
        return PoliceVehicles.managed(vehicle) ? 3 : 1;
    }

    static Crossing crossing(ServerLevel city, Entity vehicle, Vec3 direction) {
        if (direction.horizontalDistanceSqr() < .001) return Crossing.CLEAR;
        long now = city.getGameTime();
        var traffic = city.getEntities(vehicle, vehicle.getBoundingBox().inflate(LOOK_AHEAD + 6, .25, LOOK_AHEAD + 6),
                entity -> vehicle(entity) && obstacle(entity));
        boolean yield = false;
        for (var other : traffic) {
            var approaching = active(other, now);
            if (approaching == null) continue;
            Vec3 offset = other.position().subtract(vehicle.position());
            double across = cross(direction, approaching.direction());
            if (Math.abs(across) < .6) continue;
            double ahead = cross(offset, approaching.direction()) / across;
            double otherAhead = cross(offset, direction) / across;
            double body = halfLength(vehicle) + halfWidth(other) + .25;
            double otherBody = halfLength(other) + halfWidth(vehicle) + .25;
            if (ahead < -body || otherAhead < -otherBody || ahead > LOOK_AHEAD || otherAhead > LOOK_AHEAD) continue;
            if (ahead >= body && exitOccupied(vehicle, direction, ahead - halfWidth(other), ahead + halfWidth(other), traffic))
                return Crossing.EXIT_OCCUPIED;
            if (ahead < body && otherAhead >= otherBody) continue;
            if (ahead >= body && otherAhead >= otherBody) {
                double ourSpeed = movement(vehicle, now).dot(direction);
                double theirSpeed = Math.clamp(approaching.movement().dot(approaching.direction()), .14, 1.05);
                if (!VehicleMechanics.of(other).siren() && ourSpeed >= .12 && ourSpeed <= 1.1 && (ahead + body) / ourSpeed + 4 < (otherAhead - otherBody) / theirSpeed)
                    continue;
            }
            if (otherAhead < otherBody && ahead >= body || !goesFirst(vehicle, other, now)) yield = true;
        }
        if (queuedAtJunction(city, vehicle, direction, traffic, now)) return Crossing.EXIT_OCCUPIED;
        return yield ? Crossing.YIELD : Crossing.CLEAR;
    }

    private static boolean queuedAtJunction(ServerLevel city, Entity vehicle, Vec3 direction, List<Entity> traffic, long now) {
        var heading = Direction.fromYRot(Math.toDegrees(Math.atan2(-direction.x, direction.z)));
        var side = heading.getClockWise();
        boolean queueAhead = false;
        for (var other : traffic) {
            double ahead = other.position().subtract(vehicle.position()).dot(direction);
            if (ahead > halfLength(vehicle) + 2 && ahead < LOOK_AHEAD + 9 && queuedInLane(vehicle, other, direction)
                    && movement(other, now).horizontalDistanceSqr() < .10 * .10) {
                queueAhead = true;
                break;
            }
        }
        if (!queueAhead) return false;
        for (int step = 0; step <= LOOK_AHEAD; step++) {
            if (!junctionTile(city, vehicle.position().add(direction.scale(step)), heading, side)) continue;
            double entry = step - .5;
            while (step < LOOK_AHEAD + 4
                    && junctionTile(city, vehicle.position().add(direction.scale(step + 1)), heading, side)) step++;
            if (entry >= halfLength(vehicle) + .25 && exitOccupied(vehicle, direction, entry, step + .5, traffic)) return true;
        }
        return false;
    }

    private static boolean junctionTile(ServerLevel city, Vec3 point, Direction heading, Direction side) {
        var center = BlockPos.containing(point);
        return sideStreet(city, center, heading, side) || sideStreet(city, center, heading, side.getOpposite());
    }

    static boolean sideStreet(ServerLevel city, BlockPos center, Direction heading, Direction side) {
        var edge = center.relative(side, 4);
        return RoadDriving.paved(city, center) && RoadDriving.paved(city, edge) && RoadDriving.paved(city, edge.relative(side))
                && !RoadDriving.paved(city, edge.relative(heading, 3))
                && !RoadDriving.paved(city, edge.relative(heading.getOpposite(), 3));
    }

    private static boolean exitOccupied(Entity vehicle, Vec3 direction, double entry, double exit, List<Entity> traffic) {
        double clearDistance = exit + 2 * halfLength(vehicle) + .75;
        for (var other : traffic) {
            if (!queuedInLane(vehicle, other, direction)) continue;
            double ahead = other.position().subtract(vehicle.position()).dot(direction);
            double radius = projectedRadius(other.getBoundingBox(), direction);
            if (ahead + radius > entry && ahead - radius < clearDistance) return true;
        }
        return false;
    }

    private static boolean queuedInLane(Entity vehicle, Entity other, Vec3 direction) {
        var sideways = new Vec3(-direction.z, 0, direction.x);
        var offset = other.position().subtract(vehicle.position());
        return Math.abs(Vec3.directionFromRotation(0, other.getYRot()).dot(direction)) > .65
                && Math.abs(offset.dot(sideways)) < halfWidth(vehicle) + projectedRadius(other.getBoundingBox(), sideways) + .1;
    }

    /** Clear turning space as well as the next stretch of road, even when the driver has not yet lined up. */
    static void makeWay(ServerLevel city, CityVehicle car, BlockPos waypoint, long now) {
        var offset = Vec3.atBottomCenterOf(waypoint).subtract(car.position());
        var along = LaneDriving.CITIES.contains(city.dimension()) ? offset.multiply(1, 0, 1).normalize() : Math.abs(offset.x) >= Math.abs(offset.z)
                ? new Vec3(Math.signum(offset.x), 0, 0) : new Vec3(0, 0, Math.signum(offset.z));
        if (along.horizontalDistanceSqr() < .5) return;
        var radius = Math.hypot(car.cabin().width(), car.cabin().length()) * .5 + .4;
        var turn = new AABB(car.getX()-radius,car.getY(),car.getZ()-radius,
                car.getX()+radius,car.getY()+car.cabin().height(),car.getZ()+radius);
        var lane = turn.expandTowards(along.scale(Math.min(9, offset.horizontalDistance())));
        int requests = 0;
        for (var npc : city.getEntitiesOfClass(NapoliResident.class,lane,RoadTraffic::obstacle)) {
            if (npc.isNoAi() || npc.isSleeping() || !npc.hasLineOfSight(car)
                    || now < npc.getAttachedOrElse(REFUGE_RETRY,0L)
                    || !RoadDriving.paved(city,npc.blockPosition()) && !turn.intersects(npc.getBoundingBox())) continue;
            var refuge=npc.getAttached(REFUGE);
            if (refuge!=null && now<refuge.expires()) continue;
            findRefuge(city,npc,car,along,now,lane);
            if (++requests >= 4) break;
        }
    }

    static Pedestrians watchPedestrians(ServerLevel city, Entity vehicle, Vec3 direction, double lookAhead, double speed) {
        if (direction.horizontalDistanceSqr() < .001) return NO_PEDESTRIAN;
        long now = city.getGameTime();
        var corridor = vehicle.getBoundingBox().expandTowards(direction.scale(lookAhead)).inflate(2, .25, 2);
        double gap = Double.POSITIVE_INFINITY, blocking = Double.POSITIVE_INFINITY;
        boolean clearing = false;
        NapoliResident blocker = null;
        for (var npc : city.getEntitiesOfClass(NapoliResident.class, corridor, RoadTraffic::obstacle)) {
            var offset = npc.position().subtract(vehicle.position());
            double ahead = offset.dot(direction), side = cross(direction, offset);
            double width = halfWidth(vehicle) + npc.getBbWidth() / 2 + .2;
            if (ahead <= 0 || ahead > halfLength(vehicle) + lookAhead) continue;
            double distance = ahead - halfLength(vehicle) - projectedRadius(npc.getBoundingBox(), direction);
            var walked = measuredMovement(npc);
            if (walked.horizontalDistanceSqr() < .003) walked = npc.getDeltaMovement();
            if (walked.horizontalDistanceSqr() > .5 * .5) walked = Vec3.ZERO;
            double lateral = cross(direction, walked);
            double horizon = Math.clamp(distance / Math.max(.18, speed) + 4, 6, 18);
            boolean inLane = Math.abs(side) < width;
            // Give pedestrians in front of an ambulance or a custody transfer time to reach the sidewalk.
            if (inLane && now%6==0 && VehicleMechanics.of(vehicle).siren()
                    && !npc.isNoAi() && npc.hasLineOfSight(vehicle))
                findRefuge(city,npc,vehicle,direction,now,null);
            boolean entering = !inLane && Math.abs(lateral) > .035 && side * lateral < 0
                    && Math.abs(side) - width <= Math.abs(lateral) * horizon;
            if (!inLane && !entering) continue;
            var refuge = npc.getAttached(REFUGE);
            boolean crossingLane = Math.abs(lateral) > .045
                    && (Math.abs(side + lateral * 20) >= width || Math.abs(lateral) >= Math.abs(walked.dot(direction)));
            boolean leaving = entering || crossingLane
                    || refuge != null && now < refuge.expires() && npc.getNavigation().isInProgress();
            double adjusted = distance - (entering ? .65 : 0);
            if (adjusted < gap) {
                gap = adjusted;
                clearing = leaving;
            }
            if (inLane && !leaving && distance < blocking && npc.hasLineOfSight(vehicle)) {
                blocker = npc;
                blocking = distance;
            }
        }
        if (Math.floorMod(now + vehicle.getId(), 4) == 0) updateWarning(city, vehicle, direction, blocker, now);
        return Double.isFinite(gap) ? new Pedestrians(gap, clearing) : NO_PEDESTRIAN;
    }

    private static void updateWarning(ServerLevel city, Entity vehicle, Vec3 direction, NapoliResident blocker, long now) {
        var warning = vehicle.getAttached(WARNING);
        if (warning == null && blocker == null) return;
        if (warning == null) warning = new Warning(null, now, -1, -1, 0);
        var mechanics = VehicleMechanics.of(vehicle);
        if (warning.secondBeep() >= 0 && now >= warning.secondBeep()) {
            if (now - warning.secondBeep() <= 2) mechanics.trafficHorn(true);
            warning = new Warning(warning.pedestrian(), warning.since(), warning.politeAt(), -1, warning.cooldown());
        }
        if (blocker == null) {
            if (vehicle.hasAttached(WARNING)) vehicle.setAttached(WARNING, new Warning(null, now, -1, -1, warning.cooldown()));
            return;
        }
        if (!blocker.getUUID().equals(warning.pedestrian()))
            warning = new Warning(blocker.getUUID(), now, -1, warning.secondBeep(), warning.cooldown());
        if (now - warning.since() >= 6) {
            if (now >= warning.cooldown() && warning.politeAt() < 0 && mechanics.courtesyHorn()) {
                warning = new Warning(warning.pedestrian(), warning.since(), now, -1, warning.cooldown());
            } else if (now >= warning.cooldown() && warning.politeAt() >= 0 && now - warning.politeAt() >= 18
                    && mechanics.trafficHorn(false)) {
                warning = new Warning(warning.pedestrian(), now, -1, now + 4, now + 120);
                driverComplaint(city, vehicle);
            }
            findRefuge(city, blocker, vehicle, direction, now, null);
        }
        vehicle.setAttached(WARNING, warning);
    }

    private static void driverComplaint(ServerLevel city, Entity vehicle) {
        Entity driver = vehicle instanceof CityVehicle car ? car.serviceDriver() : null;
        if (driver == null) for (var passenger : vehicle.getPassengers()) {
            if (passenger instanceof NapoliResident && passenger.isAlive()) {
                driver = passenger;
                break;
            }
        }
        Entity speaker = driver == null || vehicle instanceof CityVehicle car && car.kind() > 0 ? vehicle : driver;
        var line = Component.literal(COMPLAINTS[city.getRandom().nextInt(COMPLAINTS.length)]);
        for (var viewer : city.players()) NpcSpeech.ambient(viewer, speaker, line);
    }

    private static void findRefuge(ServerLevel city, NapoliResident npc, Entity vehicle, Vec3 direction, long now, AABB occupied) {
        var current = npc.getAttached(REFUGE);
        if (current != null && now < current.expires() || npc.isNoAi() || npc.isSleeping() || npc.role().spirit()
                || Pickpocket.holding(npc) || now < npc.getAttachedOrElse(REFUGE_RETRY, 0L)) return;
        npc.setAttached(REFUGE_RETRY, now + 20);
        var forward = Direction.fromYRot(Math.toDegrees(Math.atan2(-direction.x, direction.z)));
        var side = forward.getClockWise();
        var nearby = city.getEntities(npc, npc.getBoundingBox().inflate(10, 2, 10), RoadTraffic::obstacle);
        Set<BlockPos> sidewalks = new HashSet<>(), shoulders = new HashSet<>();
        var start = npc.blockPosition();
        for (int across = -8; across <= 8; across++) {
            if (across == 0) continue;
            for (int along = -1; along <= 1; along++) {
                var column = start.relative(side, across).relative(forward, along);
                for (int dy : new int[]{0, 1, -1}) {
                    var feet = column.offset(0, dy, 0);
                    var point = Vec3.atBottomCenterOf(feet);
                    if (Math.abs(cross(direction, point.subtract(vehicle.position()))) < halfWidth(vehicle) + .9
                            || occupied!=null&&occupied.intersects(npc.getBoundingBox().move(point.subtract(npc.position())))
                            || !safeRefuge(city, npc, feet, point, nearby, now)) continue;
                    var floor = city.getBlockState(feet.below());
                    var spots = !RoadDriving.paved(city, feet) || floor.is(Blocks.SMOOTH_STONE) || floor.is(Blocks.STONE_BRICKS)
                            ? sidewalks : shoulders;
                    spots.add(feet);
                    break;
                }
            }
        }
        var navigation = npc.getNavigation();
        var path = sidewalks.isEmpty() ? null : navigation.createPath(sidewalks, 0);
        if ((path == null || !path.canReach()) && !shoulders.isEmpty()) path = navigation.createPath(shoulders, 0);
        if (path == null || !path.canReach() || !navigation.moveTo(path, 1.25)) return;
        npc.setAttached(REFUGE, new Refuge(vehicle.getUUID(), direction, path.getTarget(), now + 100));
    }

    private static boolean safeRefuge(ServerLevel city, NapoliResident npc, BlockPos feet, Vec3 point,
                                       List<Entity> nearby, long now) {
        if (!PlayerNavigator.free(city, feet) || !city.getFluidState(feet).isEmpty()
                || city.getBlockState(feet).is(BlockTags.RAILS) || CityProperty.home(city, feet) || CityLivingHomes.at(feet) != null)
            return false;
        var bounds = npc.getBoundingBox().move(point.subtract(npc.position())).inflate(.15, 0, .15);
        if (RealSlope.blocked(city, npc, bounds)) return false;
        for (var other : nearby) {
            if (other.getBoundingBox().intersects(bounds)) return false;
            var refuge = other.getAttached(REFUGE);
            if (refuge != null && now < refuge.expires() && refuge.position().equals(feet)) return false;
            var intent = vehicle(other) ? active(other, now) : null;
            if (intent == null || Math.abs(other.getY() - point.y) > 1.5) continue;
            var offset = point.subtract(other.position());
            double ahead = offset.dot(intent.direction());
            if (ahead > -halfLength(other) && ahead < halfLength(other) + LOOK_AHEAD
                    && Math.abs(cross(intent.direction(), offset)) < halfWidth(other) + .7) return false;
        }
        return true;
    }

    static boolean yieldOnFoot(NapoliResident npc, ServerLevel city) {
        var refuge = npc.getAttached(REFUGE);
        if (refuge == null) return false;
        long now = city.getGameTime();
        var vehicle = city.getEntity(refuge.vehicle());
        var offset = vehicle == null ? Vec3.ZERO : npc.position().subtract(vehicle.position());
        boolean there = Vec3.atBottomCenterOf(refuge.position()).distanceToSqr(npc.position()) < .9 * .9;
        if (vehicle == null || !vehicle.isAlive() || now >= refuge.expires()
                || offset.dot(refuge.direction()) < -halfLength(vehicle) - .8 || offset.lengthSqr() > 20 * 20
                || npc.isNoAi() || npc.isPassenger() || npc.isSleeping() || npc.getNavigation().isDone() && !there) {
            npc.removeAttached(REFUGE);
            return false;
        }
        if (there) npc.getNavigation().stop();
        npc.setActivity(NapoliHouseholds.Activity.WAIT);
        return true;
    }

    static boolean clearStep(ServerLevel city, Entity vehicle, AABB from, AABB to, double margin) {
        var sweep = new AABB(Math.min(from.minX, to.minX), Math.min(from.minY, to.minY), Math.min(from.minZ, to.minZ),
                Math.max(from.maxX, to.maxX), Math.max(from.maxY, to.maxY), Math.max(from.maxZ, to.maxZ)).inflate(margin, 0, margin);
        for(var other:city.getEntities(vehicle,sweep,RoadTraffic::obstacle)) {
            if(leavingOverlap(from,to,other.getBoundingBox()))continue;
            var motion=to.getCenter().subtract(from.getCenter());
            if(motion.horizontalDistanceSqr()>.000001&&!bodiesMeet(vehicle,new Vec3(vehicle.getX()+motion.x,0,vehicle.getZ()+motion.z),Math.atan2(-motion.x,motion.z),other,margin))continue;
            // A corner can sweep sideways beyond the forward pedestrian corridor.
            if(other instanceof NapoliResident npc) {
                motion=motion.multiply(1,0,1);
                var direction=motion.horizontalDistanceSqr()>.001?motion.normalize():Vec3.directionFromRotation(0,vehicle.getYRot());
                findRefuge(city,npc,vehicle,direction,city.getGameTime(),sweep);
            }
            return false;
        }
        return true;
    }

    /** the real outlines, which on a slanting street are much slimmer than the boxes around them */
    static boolean bodiesMeet(Entity vehicle, Vec3 at, double yaw, Entity other, double margin) {
        double[][] a = outline(at, yaw, halfWidth(vehicle) + margin, halfLength(vehicle) + margin);
        double[][] b = outline(other.position(), Math.toRadians(other.getYRot()), halfWidth(other), halfLength(other));
        for (var shape : new double[][][]{a, b}) for (int i = 0; i < 2; i++) {
            double nx = shape[i + 1][0] - shape[i][0], nz = shape[i + 1][1] - shape[i][1], a1 = 1e9, a2 = -1e9, b1 = 1e9, b2 = -1e9;
            for (var p : a) { double d = p[0] * nx + p[1] * nz; a1 = Math.min(a1, d); a2 = Math.max(a2, d); }
            for (var p : b) { double d = p[0] * nx + p[1] * nz; b1 = Math.min(b1, d); b2 = Math.max(b2, d); }
            if (a2 < b1 || b2 < a1) return false;
        }
        return true;
    }
    private static double[][] outline(Vec3 at, double yaw, double width, double length) {
        double fx = -Math.sin(yaw) * length, fz = Math.cos(yaw) * length, sx = Math.cos(yaw) * width, sz = Math.sin(yaw) * width;
        return new double[][]{{at.x + fx + sx, at.z + fz + sz}, {at.x + fx - sx, at.z + fz - sz}, {at.x - fx - sx, at.z - fz - sz}, {at.x - fx + sx, at.z - fz + sz}};
    }

    private static boolean leavingOverlap(AABB from, AABB to, AABB other) {
        if (!from.intersects(other)) return false;
        double before = overlap(from, other);
        double after = overlap(to, other);
        return after + .00001 < before;
    }

    private static double overlap(AABB a, AABB b) {
        return Math.max(0, Math.min(a.maxX, b.maxX) - Math.max(a.minX, b.minX))
                * Math.max(0, Math.min(a.maxZ, b.maxZ) - Math.max(a.minZ, b.minZ));
    }

    static double halfLength(Entity vehicle) {
        return vehicle instanceof CityVehicle car ? car.cabin().length() / 2 : halfWidth(vehicle);
    }

    static double halfWidth(Entity vehicle) { return vehicle.getBbWidth() / 2; }

    static double projectedRadius(AABB box, Vec3 direction) {
        return (Math.abs(direction.x) * box.getXsize() + Math.abs(direction.z) * box.getZsize()) / 2;
    }

    static double cross(Vec3 a, Vec3 b) { return a.x * b.z - a.z * b.x; }

    private RoadTraffic() {}
}
