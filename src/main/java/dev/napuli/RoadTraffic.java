package dev.napuli;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Local right of way. A stale signal from a parked, stolen or unloaded car expires by itself. */
final class RoadTraffic {
    private static final AttachmentType<Intent> APPROACH = AttachmentRegistry.create(Napuli.id("traffic_approach"));
    private static final double LOOK_AHEAD = 9;
    private record Intent(Vec3 direction, long first, long tick) {}

    static boolean vehicle(Entity entity) { return entity instanceof CityVehicle || entity instanceof Motorino; }

    static boolean obstacle(Entity other) {
        return other.isAlive() && !other.isSpectator() && !other.isPassenger()
                && (other instanceof LivingEntity || vehicle(other));
    }

    static void signal(Entity vehicle, Vec3 direction, long now) {
        if (direction.horizontalDistanceSqr() < .001) return;
        var old = active(vehicle, now);
        long first = old != null && direction.dot(old.direction()) > .7 ? old.first() : now;
        vehicle.setAttached(APPROACH, new Intent(direction, first, now));
    }

    static boolean activeDriver(Entity vehicle, long now) { return active(vehicle, now) != null; }

    private static Intent active(Entity vehicle, long now) {
        var intent = vehicle.getAttached(APPROACH);
        return intent != null && now - intent.tick() <= 2 && !VehicleTheft.taken(vehicle) ? intent : null;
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
        if (vehicle instanceof CityVehicle car) {
            if (!car.networkKey().isEmpty()) return 4; // Fixed routes have no space to pull aside.
            if (car.serviceKind() == 1) return 3;
            if (car.serviceKind() == 2) return 2;
        }
        return PoliceVehicles.managed(vehicle) ? 2 : 1;
    }

    static boolean yieldAtCrossing(ServerLevel city, Entity vehicle, Vec3 direction) {
        long now = city.getGameTime();
        for (var other : city.getEntities(vehicle, vehicle.getBoundingBox().inflate(LOOK_AHEAD, .25, LOOK_AHEAD),
                entity -> vehicle(entity) && obstacle(entity))) {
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
            if (ahead < body && otherAhead >= otherBody) continue;
            if (otherAhead < otherBody && ahead >= body || !goesFirst(vehicle, other, now)) return true;
        }
        return false;
    }

    static boolean clearStep(ServerLevel city, Entity vehicle, AABB from, AABB to, double margin) {
        var sweep = new AABB(Math.min(from.minX, to.minX), Math.min(from.minY, to.minY), Math.min(from.minZ, to.minZ),
                Math.max(from.maxX, to.maxX), Math.max(from.maxY, to.maxY), Math.max(from.maxZ, to.maxZ)).inflate(margin, 0, margin);
        return city.getEntities(vehicle, sweep, RoadTraffic::obstacle).stream().allMatch(other ->
                leavingOverlap(from, to, other.getBoundingBox()));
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
        return vehicle instanceof CityVehicle car ? VehicleCabin.layout(car.kind()).length() / 2 : halfWidth(vehicle);
    }

    static double halfWidth(Entity vehicle) { return vehicle.getBbWidth() / 2; }

    static double cross(Vec3 a, Vec3 b) { return a.x * b.z - a.z * b.x; }

    private RoadTraffic() {}
}
