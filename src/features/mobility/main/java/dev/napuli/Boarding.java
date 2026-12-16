package dev.napuli;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Temporary, vehicle-local motion. Finished seats need no interpolation and no extra network packets. */
final class Boarding {
    private record Entry(Vec3 start, int tick, int duration, double height, boolean fromOutside) {}
    private Map<UUID, Entry> active;

    void begin(Entity vehicle, Entity rider, boolean outside) {
        if (!(rider instanceof LivingEntity) || VehicleMechanics.supported(rider)) return;
        Vec3 local = local(vehicle,rider.position());
        // New chunks can introduce a passenger and vehicle together with no previous visible position.
        if (Math.abs(local.y)>2 || local.horizontalDistanceSqr()>16*16) return;
        boolean scooter = vehicle instanceof Motorino;
        double height = outside && scooter ? .34 : outside ? .12 : .08;
        int duration = !outside ? 8 : scooter ? 11 : vehicle instanceof CityVehicle car && car.kind()>0
                ? Math.clamp((int)(local.horizontalDistance()*4)+12,18,44) : 14;
        if (active==null) active=new HashMap<>();
        active.put(rider.getUUID(),new Entry(local,vehicle.tickCount,duration,height,outside));
    }

    void end(Entity rider) {
        if (active!=null) {
            active.remove(rider.getUUID());
            if (active.isEmpty()) active=null;
        }
    }

    // Keep an AI driver at the curb while somebody is still outside the body.
    // Once through a coach door passengers may continue down the aisle in motion.
    boolean entering(Entity vehicle) {
        if (active == null) return false;
        boolean coach = vehicle instanceof CityVehicle car && car.kind()>0;
        for (var entry : active.values()) {
            if (!entry.fromOutside || entry.start.horizontalDistanceSqr() <= 1) continue;
            int duration = coach ? (entry.duration+1)/2 : entry.duration;
            if (vehicle.tickCount - entry.tick < duration) return true;
        }
        return false;
    }

    static Vec3 local(Entity vehicle, Vec3 point) {
        Vec3 offset = point.subtract(vehicle.position());
        double yaw = Math.toRadians(vehicle.getYRot());
        double c = Math.cos(yaw), s = Math.sin(yaw);
        return new Vec3(-c*offset.x-s*offset.z,offset.y,-s*offset.x+c*offset.z);
    }

    Vec3 at(Entity vehicle, Entity rider, Vec3 seat) {
        if (active==null) return seat;
        var entry=active.get(rider.getUUID());
        if (entry==null) return seat;
        int ticks=vehicle.tickCount-entry.tick;
        if (ticks>=entry.duration || ticks<0 || entry.start.distanceToSqr(seat)<.0025) {
            end(rider);
            return seat;
        }
        double t=(double)ticks/entry.duration;
        Vec3 position;
        if (entry.fromOutside && vehicle instanceof CityVehicle car && car.kind()>0
                && Math.abs(entry.start.x)>car.cabin().width()/2) {
            // Enter by the nearest end of the carriage before turning into the aisle.
            double side = Math.copySign(car.cabin().width()*.5,entry.start.x);
            double z = Math.copySign(car.cabin().length()*.5-1.05,entry.start.z);
            Vec3 door = new Vec3(side,car.cabin().floor(),z);
            Vec3 aisle = new Vec3(0,car.cabin().floor(),z);
            Vec3 row = new Vec3(0,car.cabin().floor(),seat.z);
            position = t<.34 ? entry.start.lerp(door,smooth(t/.34))
                    : t<.51 ? door.lerp(aisle,smooth((t-.34)/.17))
                    : t<.80 ? aisle.lerp(row,smooth((t-.51)/.29))
                    : row.lerp(seat,smooth((t-.80)/.20));
        } else {
            position = entry.start.lerp(seat,smooth(t));
        }
        return position.add(0,entry.height*16*t*t*(1-t)*(1-t),0);
    }

    private static double smooth(double t) { return t*t*(3-2*t); }
}
