package dev.napuli;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A shared centre line for a queue, in the responding driver's frame of reference. */
final class EmergencyCorridor {
    private static final AttachmentType<EmergencyCorridor> ROUTE=AttachmentRegistry.create(Napuli.id("emergency_corridor"));
    private static final AttachmentType<Side> SIDE=AttachmentRegistry.create(Napuli.id("emergency_corridor_side"));
    private static final AttachmentType<Long> RETRY=AttachmentRegistry.create(Napuli.id("emergency_corridor_retry"));
    private static final int RANGE=26;
    private final UUID responder;
    private final Vec3 along, right;
    private final double centre;
    private double end, lastPosition;
    private long refreshed, lastProgress;
    private int alternate=1;

    record Side(EmergencyCorridor corridor, int sign) {
        Entity responder(ServerLevel city) { return city.getEntity(corridor.responder); }
        Vec3 shift(Vec3 position,double clearance) {
            double offset=(position.dot(corridor.right)-corridor.centre)*sign;
            return corridor.right.scale(sign*Math.max(0,clearance-offset));
        }
        boolean approaching(ServerLevel city, Entity car, long now) {
            var other=responder(city);
            if (other==null || !other.isAlive() || other.getAttached(ROUTE)!=corridor
                    || now-corridor.refreshed>2 || !VehicleMechanics.of(other).siren()) return false;
            double gap=other.position().subtract(car.position()).dot(corridor.along);
            return gap<RoadTraffic.halfLength(other)+RoadTraffic.halfLength(car)+3;
        }
    }

    private EmergencyCorridor(Entity responder,Vec3 along,double centre,long now) {
        this.responder=responder.getUUID();
        this.along=along;
        this.right=new Vec3(-along.z,0,along.x);
        this.centre=centre;
        end=lastPosition=responder.position().dot(along);
        lastProgress=refreshed=now;
    }

    static Side side(ServerLevel city,Entity car,long now) {
        var side=car.getAttached(SIDE);
        if (side==null || side.approaching(city,car,now)) return side;
        car.removeAttached(SIDE);
        return null;
    }

    static void cancel(Entity responder,long now) {
        if (responder.removeAttached(ROUTE)!=null) responder.setAttached(RETRY,now+30);
    }

    static Vec3 guide(ServerLevel city,Entity responder,BlockPos goal,long now) {
        var route=responder.getAttached(ROUTE);
        if (route==null && now<responder.getAttachedOrElse(RETRY,0L)) return null;
        var heading=responder.getDirection();
        var along=route==null ? new Vec3(heading.getStepX(),0,heading.getStepZ()) : route.along;
        var origin=responder.position();
        var distance=Vec3.atBottomCenterOf(goal).subtract(origin);
        double ahead=distance.dot(along);
        if (ahead<4 || ahead<Math.abs(RoadTraffic.cross(along,distance)) || !VehicleMechanics.of(responder).siren()) {
            cancel(responder,now);
            return null;
        }
        if (route==null || now>route.refreshed && now%5==0) {
            // Reserve sides for the entire queue before the first vehicle starts moving.
            var right=new Vec3(-along.z,0,along.x);
            var candidates=new ArrayList<Entity>();
            double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
            var area=responder.getBoundingBox().expandTowards(along.scale(Math.min(ahead,RANGE))).inflate(5,1,5);
            for (var car:city.getEntities(responder,area,e -> RoadTraffic.vehicle(e) && RoadTraffic.obstacle(e))) {
                if (RoadTraffic.emergency(car) || VehicleTheft.taken(car) || VehicleMechanics.of(car).disabled()
                        || car instanceof CityVehicle c && (c.kind()>1 || c.personalCar())
                        || !RoadTraffic.activeDriver(car,now) && !(car instanceof CityVehicle c && c.serviceDriver()!=null)
                        || EmergencyTraffic.yielding(car) || side(city,car,now)!=null) continue;
                var delta=car.position().subtract(origin);
                double front=delta.dot(along);
                if (front<1 || front>Math.min(ahead,RANGE) || Math.abs(delta.y)>1.2
                        || Math.abs(delta.dot(right))>4.5
                        || Math.abs(Vec3.directionFromRotation(0,car.getYRot()).dot(along))<.96) continue;
                if (city.clip(new ClipContext(origin.add(0,1,0),car.position().add(0,1,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,responder)).getType()!=HitResult.Type.MISS) continue;
                candidates.add(car);
                double x=car.position().dot(right);
                min=Math.min(min,x);
                max=Math.max(max,x);
            }
            candidates.sort(Comparator.comparingDouble((Entity car)->car.position().dot(along)).thenComparing(Entity::getUUID));
            if (route==null) {
                if (candidates.size()<2 || candidates.get(1).position().subtract(candidates.getFirst().position()).dot(along)>12
                        || Math.abs((min+max)/2-origin.dot(right))>2.5) {
                    responder.setAttached(RETRY,now+4);
                    return null;
                }
                route=new EmergencyCorridor(responder,along,(min+max)/2,now);
                responder.setAttached(ROUTE,route);
            }
            for (var car:candidates) {
                double x=car.position().dot(right)-route.centre;
                double width=RoadTraffic.halfWidth(car)+RoadTraffic.halfWidth(responder)+.65;
                if (Math.abs(x)>=width) continue;
                // Drivers already to either side stay on that side. A single file splits alternately.
                int sign=x<-.45 ? -1 : x>.45 ? 1 : route.alternate;
                if (Math.abs(x)<=.45) route.alternate=-sign;
                car.setAttached(SIDE,new Side(route,sign));
                route.end=Math.max(route.end,car.position().dot(along)+RoadTraffic.halfLength(car)+7);
            }
        }
        route.refreshed=now;
        double position=origin.dot(along);
        if (position>route.lastPosition+.5) {
            route.lastPosition=position;
            route.lastProgress=now;
        }
        if (position>=route.end || now-route.lastProgress>60) {
            cancel(responder,now);
            return null;
        }
        double offset=route.centre-origin.dot(route.right);
        double approach=Math.min(ahead,Math.max(1,Math.abs(offset)*2.5));
        var aim=origin.add(along.scale(approach)).add(route.right.scale(offset));
        // Keep checking for hard closures while steering down the temporary lane.
        double lookAhead=Math.min(10,Math.min(ahead,route.end-position));
        var box=responder.getBoundingBox().move(aim.subtract(origin))
                .expandTowards(along.scale(Math.max(0,lookAhead-approach)));
        if (!RoadDriving.clear(city,responder,box)) {
            cancel(responder,now);
            return null;
        }
        for (int step=0;step<=lookAhead-approach;step++) {
            var contact=aim.add(along.scale(step));
            if (!RoadDriving.paved(city,BlockPos.containing(contact))
                    || !RoadDriving.wheelsOnRoad(city,contact,responder.getBbWidth())) {
                cancel(responder,now);
                return null;
            }
        }
        return aim;
    }
}
