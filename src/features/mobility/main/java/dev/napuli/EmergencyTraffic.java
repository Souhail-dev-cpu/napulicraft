package dev.napuli;

import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Temporary lane changes. The trip, its passengers and its destination stay with the original driver. */
final class EmergencyTraffic {
    private static final AttachmentType<EmergencyTraffic> PASSAGE = AttachmentRegistry.create(Napuli.id("emergency_passage"));
    private static final AttachmentType<Long> RETRY = AttachmentRegistry.create(Napuli.id("emergency_passage_retry"));
    private static final int RANGE = 26;
    private final Vec3 forward;
    private final Vec3 lateral;
    private final long started;
    private final UUID responder;
    private final Vec3 travel;
    private Shift shift;
    private double progress;
    private boolean returning;
    private long lastMove;
    private long mergeSince=-1;

    private record Shift(Vec3 start, Vec3 along, Vec3 across, boolean compact) {
        Vec3 point(double t) {
            return start.add(along.scale(t)).add(across.scale(t*t*(3-2*t)));
        }
        float yaw(Vec3 forward, double t) {
            var tangent=along.add(across.scale(6*t*(1-t)));
            if (tangent.dot(forward)<0) tangent=tangent.reverse();
            float yaw=(float)Math.toDegrees(Math.atan2(-tangent.x,tangent.z));
            if (!compact) return yaw;
            // In a queue the rear corners cannot swing into the adjacent row.
            float straight=(float)Math.toDegrees(Math.atan2(-forward.x,forward.z));
            return straight+Math.clamp(net.minecraft.util.Mth.wrapDegrees(yaw-straight),-9f,9f);
        }
    }

    private EmergencyTraffic(Vec3 forward, Shift shift, Entity responder, long now) {
        travel=shift.start().subtract(responder.position()).dot(forward)>=0 ? forward : forward.reverse();
        this.forward=forward;
        this.shift=shift;
        this.lateral=shift.across();
        this.responder=responder.getUUID();
        lastMove=started=now;
    }

    static boolean yielding(Entity vehicle) { return vehicle.hasAttached(PASSAGE); }

    static boolean clearingFor(Entity vehicle, Entity responder) {
        var passage=vehicle.getAttached(PASSAGE);
        return passage!=null && !passage.returning && passage.progress<1
                && responder.level().getGameTime()-passage.lastMove<=2
                && responder.getUUID().equals(passage.responder)
                && vehicle.distanceToSqr(responder)<100;
    }

    static boolean giveWay(ServerLevel city, Entity vehicle, double speed) {
        long now=city.getGameTime();
        var passage=vehicle.getAttached(PASSAGE);
        if (passage==null) {
            if (!RoadTraffic.sirensNearby(city,now) || speed<=0 || VehicleTheft.taken(vehicle)) return false;
            var side=EmergencyCorridor.side(city,vehicle,now);
            // Real streets are often too narrow to pull over: whoever cannot drives on ahead of the siren up to the first gap.
            boolean narrow=LaneDriving.CITIES.contains(city.dimension());
            if (now<vehicle.getAttachedOrElse(RETRY,0L)) {
                if (side==null || narrow) return false;
                RoadDriving.stop(vehicle);
                return true;
            }
            var forward=RoadTraffic.heading(vehicle);
            if (Vec3.directionFromRotation(0,vehicle.getYRot()).dot(forward)<.97) return false;
            var responder=side!=null ? side.responder(city) : approaching(city,vehicle,vehicle.position(),forward,now,false);
            if (responder==null) return false;
            passage=side==null ? plan(city,vehicle,forward,responder,now) : queueShift(city,vehicle,forward,responder,side,now);
            if (passage==null) {
                if (side!=null && !narrow) {
                    // The car ahead may still be making room. Do not cut into the reserved lane.
                    vehicle.setAttached(RETRY,now+3);
                    RoadDriving.stop(vehicle);
                    return true;
                }
                // In a narrow lane continue to the next bay. The head-on planner can also back into one.
                vehicle.setAttached(RETRY,now+5);
                return false;
            }
            vehicle.setAttached(PASSAGE,passage);
        }
        if (passage.tick(city,vehicle,speed,now)) return true;
        vehicle.removeAttached(PASSAGE);
        vehicle.setAttached(RETRY,now+4);
        return false;
    }

    private static Entity approaching(ServerLevel city,Entity vehicle,Vec3 lane,Vec3 forward,long now,boolean waiting) {
        Entity nearest=null;
        double closest=RANGE;
        for (var other:city.getEntities(vehicle,vehicle.getBoundingBox().inflate(RANGE,1,RANGE),
                e -> RoadTraffic.vehicle(e) && RoadTraffic.obstacle(e))) {
            var direction=RoadTraffic.sirenDirection(other,now);
            if (direction==null || Math.abs(forward.dot(direction))<.85 || Math.abs(lane.y-other.getY())>1.3) continue;
            var offset=lane.subtract(other.position());
            double ahead=offset.dot(direction);
            double tail=RoadTraffic.halfLength(vehicle)+RoadTraffic.halfLength(other)+2;
            // The re-entry arc ends six blocks farther along the lane.
            if (direction.dot(forward)>0) tail+=6;
            if (ahead<(waiting ? -tail : 0) || ahead>=closest
                    || Math.abs(RoadTraffic.cross(direction,offset))>RoadTraffic.halfWidth(other)+RoadTraffic.halfWidth(vehicle)+.45)
                continue;
            if (city.clip(new ClipContext(other.position().add(0,1,0),lane.add(0,1,0),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,other)).getType()!=HitResult.Type.MISS) continue;
            nearest=other;
            closest=ahead;
        }
        return nearest;
    }

    /** The one we made way for is still on this stretch, even while it steers around something and points elsewhere. */
    private boolean stillPassing(ServerLevel city,Entity vehicle,Vec3 lane,long now) {
        var other=city.getEntity(responder);
        if (other==null || !other.isAlive() || RoadTraffic.sirenDirection(other,now)==null) return false;
        var offset=lane.subtract(other.position());
        double ahead=offset.dot(travel);
        double tail=RoadTraffic.halfLength(vehicle)+RoadTraffic.halfLength(other)+(travel.dot(forward)>0 ? 8 : 2);
        return ahead>=-tail && ahead<RANGE && Math.abs(offset.y)<=1.3
                && Math.abs(RoadTraffic.cross(travel,offset))<=RoadTraffic.halfWidth(other)+RoadTraffic.halfWidth(vehicle)+2;
    }

    private static EmergencyTraffic plan(ServerLevel city,Entity vehicle,Vec3 forward,Entity responder,long now) {
        var right=new Vec3(-forward.z,0,forward.x);
        var relative=vehicle.position().subtract(responder.position());
        double width=RoadTraffic.halfWidth(vehicle)+RoadTraffic.halfWidth(responder);
        double side=relative.dot(right);
        boolean oncoming=relative.dot(forward)<0;
        // Prefer the right edge, without cutting across the approaching responder.
        for (int sign:new int[]{1,-1}) {
            if (side*sign<-.5) continue;
            for (double margin:new double[]{.65,.32}) for (double run:new double[]{6,4}) {
                var across=right.scale(sign*(width+margin-side*sign));
                double length=oncoming && -relative.dot(forward)<run+9 ? -run : run;
                var shift=new Shift(vehicle.position(),forward.scale(length),across,false);
                if (free(city,vehicle,forward,shift)) return new EmergencyTraffic(forward,shift,responder,now);
            }
        }
        return null;
    }

    private static EmergencyTraffic queueShift(ServerLevel city,Entity vehicle,Vec3 forward,Entity responder,
                                                EmergencyCorridor.Side side,long now) {
        double width=RoadTraffic.halfWidth(vehicle)+RoadTraffic.halfWidth(responder);
        for (double margin:new double[]{.65,.32}) {
            var across=side.shift(vehicle.position(),width+margin);
            if (across.lengthSqr()<.01) return null;
            for (double run:new double[]{3,1.5,.7}) {
                var shift=new Shift(vehicle.position(),forward.scale(run),across,true);
                if (free(city,vehicle,forward,shift)) return new EmergencyTraffic(forward,shift,responder,now);
            }
        }
        return null;
    }

    private static AABB bounds(Entity vehicle,Vec3 position,float yaw) {
        return vehicle instanceof CityVehicle car ? CityVehicle.roadBox(position,yaw,car.cabin())
                : vehicle.getBoundingBox().move(position.subtract(vehicle.position()));
    }

    /** real streets climb: the manoeuvre follows the paving */
    private static Vec3 grounded(ServerLevel city,Vec3 point,double y) {
        if (!LaneDriving.CITIES.contains(city.dimension())) return point;
        double ground=LaneDriving.surface(city,point.x,point.z,y);
        return Double.isNaN(ground) ? point : new Vec3(point.x,ground,point.z);
    }

    private static boolean safe(ServerLevel city,Entity vehicle,Vec3 point,AABB box) {
        return RoadDriving.paved(city,BlockPos.containing(point))
                && RoadDriving.wheelsOnRoad(city,point,vehicle.getBbWidth())
                && RoadDriving.clear(city,vehicle,box);
    }

    private static boolean free(ServerLevel city,Entity vehicle,Vec3 forward,Shift shift) {
        double y=vehicle.getY();
        for (int i=1;i<=12;i++) {
            double t=i/12.0;
            var point=grounded(city,shift.point(t),y);
            y=point.y;
            var box=bounds(vehicle,point,shift.yaw(forward,t));
            if (!safe(city,vehicle,point,box)
                    || !city.getEntities(vehicle,box.inflate(.15,0,.15),RoadTraffic::obstacle).isEmpty()) return false;
        }
        return true;
    }

    private boolean tick(ServerLevel city,Entity vehicle,double speed,long now) {
        if (now-started>220) return false;
        if (progress>=1) {
            if (returning) return false;
            var lane=vehicle.position().subtract(lateral);
            // Check the whole corridor again, including a second vehicle in the convoy.
            if (EmergencyCorridor.side(city,vehicle,now)!=null || stillPassing(city,vehicle,lane,now)
                    || approaching(city,vehicle,lane,forward,now,true)!=null) {
                mergeSince=-1;
                RoadDriving.stop(vehicle);
                return true;
            }
            // A short gap on the way out is also the available gap for re-entry.
            var merge=new Shift(vehicle.position(),forward.scale(shift.compact()?shift.along().length():6),
                    lateral.reverse(),shift.compact());
            var behind=bounds(vehicle,lane,merge.yaw(forward,0)).expandTowards(forward.scale(-6));
            if (!city.getEntities(vehicle,behind,other -> RoadTraffic.vehicle(other) && RoadTraffic.obstacle(other)
                    && RoadTraffic.movement(other,now).dot(forward)>.05).isEmpty()
                    || !free(city,vehicle,forward,merge)) {
                // Allow traffic to clear. If the street has changed, let the navigator replan.
                RoadDriving.stop(vehicle);
                if (mergeSince<0) mergeSince=now;
                return now-mergeSince<40;
            }
            shift=merge;
            progress=0;
            returning=true;
        }
        double pace=Math.min(speed,shift.along().dot(forward)<0?.19:.36);
        double next=Math.min(1,progress+pace/Math.hypot(shift.along().length(),shift.across().length()*1.5));
        var target=grounded(city,shift.point(next),vehicle.getY());
        float yaw=shift.yaw(forward,next);
        var box=bounds(vehicle,target,yaw);
        var motion=target.subtract(vehicle.position());
        if (motion.length()>pace+.05 || !safe(city,vehicle,target,box)
                || !RoadTraffic.clearStep(city,vehicle,vehicle.getBoundingBox(),box,.08)) return false;
        RoadTraffic.signal(vehicle,shift.compact()?forward:motion.normalize(),now);
        vehicle.setYRot(yaw);
        if (vehicle instanceof LivingEntity living) {
            living.setYBodyRot(yaw);
            living.setYHeadRot(yaw);
        }
        if (LaneDriving.CITIES.contains(city.dimension())) LaneDriving.glide(vehicle,motion,yaw);
        else vehicle.move(MoverType.SELF,motion);
        vehicle.setDeltaMovement(Vec3.ZERO);
        lastMove=now;
        progress=next;
        return true;
    }
}
