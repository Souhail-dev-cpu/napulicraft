package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Contact with actual paving, including slabs, bridges and roads below street level. */
final class RoadContact {
    private RoadContact() {}

    private static double surface(Level level, BlockPos.MutableBlockPos pos, int x, int z, double y) {
        pos.set(x, Mth.floor(y + 1), z);
        if (!level.hasChunkAt(pos)) return Double.NaN;
        for (int by = pos.getY(); by >= Mth.floor(y - 2.5); by--) {
            var state = level.getBlockState(pos.setY(by));
            if (RealGround.street(state)) return by + (RealGround.pavingStep(state) ? .5 : 1);
            if (!state.isAir() && !state.getCollisionShape(level, pos).isEmpty()) break;
        }
        return Double.NaN;
    }

    /** A square collision box rests on its highest corner, not just the block under its centre. */
    static double support(Level level, AABB box) {
        double top = Double.NEGATIVE_INFINITY;
        var pos = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(box.minX + 1e-6); x <= Mth.floor(box.maxX - 1e-6); x++)
            for (int z = Mth.floor(box.minZ + 1e-6); z <= Mth.floor(box.maxZ - 1e-6); z++) {
                double h = surface(level, pos, x, z, box.minY);
                if (h > top) top = h;
            }
        return top;
    }

    /** A diagonal move can meet the next full block and its half slab at once.
     * Allow the tyres to lift only when the entire swept approach is paved. */
    static double rise(CityVehicle car, Vec3 motion) {
        var box = car.getBoundingBox();
        var level = car.level();
        var next = box.move(motion.x, 0, motion.z);
        double rise = support(level, next) - box.minY;
        if (rise <= .001 || rise > 1.50001 || Math.abs(support(level, box) - box.minY) > .001) return 0;
        var swept = box.minmax(next).deflate(1e-6);
        for (var hit : level.getBlockCollisions(car, swept)) {
            var at = BlockPos.containing(hit.bounds().getCenter());
            if (!RealGround.street(level.getBlockState(at))) return 0;
        }
        return level.noCollision(car, swept.move(0, rise, 0)) ? rise : 0;
    }

    private static AABB bumper(CityVehicle car, Vec3 direction) {
        double half = .85;
        var centre = car.position().add(direction.scale(car.cabin().length()/2 - half));
        return new AABB(centre.x-half,centre.y+.12,centre.z-half,
                centre.x+half,centre.y+car.getBbHeight(),centre.z+half);
    }

    private static boolean obstructed(CityVehicle car, AABB box) {
        var level = car.level();
        for (var hit : level.getBlockCollisions(car,box)) {
            var at = BlockPos.containing(hit.bounds().getCenter());
            if (hit.bounds().maxY > car.getY()+1.50001 || !RealGround.street(level.getBlockState(at))) return true;
        }
        return false;
    }

    static java.util.List<AABB> body(net.minecraft.world.entity.Entity vehicle) {
        if (!(vehicle instanceof CityVehicle car) || !car.compactBody()) return java.util.List.of(vehicle.getBoundingBox());
        var forward = Vec3.directionFromRotation(0,car.getYRot());
        return java.util.List.of(car.getBoundingBox(),bumper(car,forward),bumper(car,forward.reverse()));
    }

    /** Test the leading end only so the driver can back away from a wall. */
    static boolean bumperBlocked(CityVehicle car, Vec3 motion) {
        var forward = Vec3.directionFromRotation(0,car.getYRot());
        var box = bumper(car,forward.dot(motion)<0 ? forward.reverse() : forward);
        return obstructed(car,box.move(motion.x,0,motion.z));
    }

    static boolean parkingSpace(CityVehicle car) {
        if (RealSlope.here(car.level())) return true;
        var forward = Vec3.directionFromRotation(0,car.getYRot());
        for (var direction : new Vec3[]{ forward,forward.reverse() }) {
            var box = bumper(car,direction);
            if (obstructed(car,box) || !car.level().getEntities(car,box,RoadTraffic::obstacle).isEmpty()) return false;
        }
        return true;
    }

    /** Interpolate the four neighbouring block tops for a wheel approaching a slab. */
    private static double wheel(Level level, BlockPos.MutableBlockPos pos, Vec3 p) {
        int x = Mth.floor(p.x - .5), z = Mth.floor(p.z - .5);
        double fx = p.x - .5 - x, fz = p.z - .5 - z, height = 0;
        for (int a=0; a<=1; a++) for (int b=0; b<=1; b++) {
            double h = surface(level, pos, x+a, z+b, p.y);
            if (!Double.isFinite(h) || Math.abs(h - p.y) > 1.55) h = p.y;
            height += h * (a==0 ? 1-fx : fx) * (b==0 ? 1-fz : fz);
        }
        return height;
    }

    static RealSlope.Lean lean(Level level, Vec3 at, float yaw, double width, double length) {
        var pos = new BlockPos.MutableBlockPos();
        double centre = surface(level,pos,Mth.floor(at.x),Mth.floor(at.z),at.y);
        if (!Double.isFinite(centre) || Math.abs(centre-at.y)>1.55) return RealSlope.Lean.LEVEL;
        double front=0, side=0, sum=0;
        for (int i=0; i<4; i++) {
            int across = i%2==0 ? -1 : 1, along = i<2 ? 1 : -1;
            var p = VehicleCabin.world(at,yaw,new Vec3(across*width,0,along*length));
            double h = wheel(level,pos,p) - at.y;
            front += along*h;
            side += across*h;
            sum += h;
        }
        if (Math.abs(front)+Math.abs(side)+Math.abs(sum)<.001) return RealSlope.Lean.LEVEL;
        return new RealSlope.Lean((float)Math.clamp(Math.atan2(front,4*length),-.42,.42),
                (float)Math.clamp(Math.atan2(side,4*width),-.24,.24), (float)Math.clamp(sum/4,-.48,.24));
    }
}
