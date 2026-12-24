package dev.napuli;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A patrol driver or a second ambulance crew member covers the last metres on foot. */
final class PatrolPickup {
    private static final AttachmentType<PatrolPickup> PICKUP = AttachmentRegistry.create(Napuli.id("patrol_pickup"));
    private static final AttachmentType<CityVehicle> CAR = AttachmentRegistry.create(Napuli.id("pickup_car"));
    private final PrisonWalk officerPath = new PrisonWalk(), passengerPath = new PrisonWalk();
    private NapoliResident officer;
    private BlockPos stop, requestedAt, curb, rejected;
    private long reviewAt, retry, lastStep;
    private Vec3 observed;
    private boolean returning, recall;

    static boolean onFoot(NapoliResident npc) {
        var car=npc.getAttached(CAR);
        var pickup=car==null ? null : car.getAttached(PICKUP);
        return pickup!=null && pickup.officer==npc && car.isAlive() && car.level()==npc.level();
    }

    static boolean collecting(CityVehicle car) {
        var pickup=car.getAttached(PICKUP);
        return pickup!=null && pickup.officer!=null;
    }

    static Vec3 position(CityVehicle car) {
        return collecting(car) ? car.getAttached(PICKUP).officer.position() : car.position();
    }

    static NapoliResident recall(CityVehicle car) {
        var pickup = car.removeAttached(PICKUP);
        if (pickup == null || pickup.officer == null) return null;
        pickup.officer.removeAttached(CAR);
        return pickup.officer;
    }

    static void clear(CityVehicle car) {
        var pickup=car.removeAttached(PICKUP);
        if (pickup!=null && pickup.officer!=null) pickup.officer.discard();
    }

    private static boolean accessible(CityVehicle car,Vec3 feet) {
        return Math.abs(car.getY()-feet.y)<1.25 && car.position().distanceToSqr(feet)<=3.75*3.75
                && car.level().clip(new ClipContext(car.position().add(0,1,0),feet.add(0,1,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,car)).getType()==HitResult.Type.MISS;
    }

    static boolean canBoard(ServerPlayer p,CityVehicle car) {
        return p.getUUID().equals(car.taxiOwner()) && car.serviceKind()==2 && !car.mechanics().disabled()
                && !collecting(car) && car.passengerCount()==0 && accessible(car,p.position());
    }

    static void tick(ServerLevel city,CityVehicle car,ServerPlayer p,PhoneServices.Taxi ride) {
        var pickup=car.getAttachedOrCreate(PICKUP,PatrolPickup::new);
        if (pickup.officer!=null) {
            RoadDriving.stop(car);
            pickup.walk(city,car,p);
            return;
        }
        if (!PhoneServices.ensureRideDriver(car,city,ride) || car.mechanics().disabled()) {
            RoadDriving.stop(car);
            return;
        }
        pickup.approach(city,car,p,ride);
    }

    private void approach(ServerLevel city,CityVehicle car,ServerPlayer p,PhoneServices.Taxi ride) {
        long now=city.getGameTime();
        if (!car.ambulance() && canBoard(p,car)) {
            RoadDriving.stop(car);
            if (PhoneServices.boardTaxi(p,car)) clear(car);
            return;
        }
        if (stop==null) {
            stop=ride.pickup();
            if (car.ambulance() && !PoliceRescue.active(p) && stop.distToCenterSqr(p.position())<=7*7)
                requestedAt=p.blockPosition();
        }
        boolean stuck=RoadDriving.stoppedFor(car,now,60);
        boolean tryOnFoot=stuck && car.distanceToSqr(p)<24*24;
        // A nearby car can reach the old stop before the periodic route review. If the
        // caller has left that street, drive to their new position before sending anyone out.
        boolean moved = requestedAt!=null && requestedAt.distSqr(p.blockPosition())>4;
        if (now>=reviewAt && (requestedAt==null || moved || stuck && !tryOnFoot)
                || moved && requestedAt.distSqr(p.blockPosition())>=36 && now>=reviewAt-15)
            chooseStop(city,car,p,stuck);
        double speed=(car.ambulance() ? RoadDriving.AMBULANCE_SPEED : RoadDriving.POLICE_SPEED)*car.mechanics().speedFactor();
        // After a failed exit, actually drive towards the new stop before trying to dismount again.
        if ((!tryOnFoot || now<retry)
                && RoadDriving.serviceTrip(car,city,stop,speed,1.15)!=RoadDriving.Result.ARRIVED) return;
        RoadDriving.stop(car);
        if (now<retry || !VehicleAccess.stopped(car)) return;
        retry=now+20;
        var driver=car.ambulance() ? AmbulanceCrew.responder(car) : car.serviceDriver();
        if (driver==null) return;
        curb=doorstep(city,car,p,driver);
        if (curb==null) {
            chooseStop(city,car,p,true);
            return;
        }
        officer=driver;
        officer.setAttached(CAR,car);
        VehicleAccess.leaveAt(officer,curb);
        observed=officer.position();
        lastStep=now;
        if (car.ambulance() && stop.distToCenterSqr(car.position())>4*4) {
            stop=curb;
            PhoneServices.ambulanceStop(p,car,stop,false);
        }
    }

    private void chooseStop(ServerLevel city,CityVehicle car,ServerPlayer p,boolean obstructed) {
        reviewAt=city.getGameTime()+20;
        requestedAt=p.blockPosition();
        var next=RoadDriving.findStop(city,requestedAt,car.blockPosition(),car.cabin(),28,3,
                (at,direction) -> (!obstructed || !at.closerThan(stop,5) && (rejected==null || !at.closerThan(rejected,4)))
                        && PhoneServices.vacant(city,at,direction,car.cabin(),car));
        if (next==null) {
            rejected=null;
            return;
        }
        rejected=obstructed ? stop : null;
        stop=next.position();
        if (car.ambulance()) PhoneServices.ambulanceStop(p,car,stop,false);
    }

    /** Choose a clear exit with a walkable route all the way back. */
    private static BlockPos doorstep(ServerLevel city,CityVehicle car,ServerPlayer p,NapoliResident driver) {
        var choices = VehicleAccess.doors(car,driver,p.blockPosition());
        choices.removeIf(at -> !accessible(car,Vec3.atBottomCenterOf(at))
                || !VehicleAccess.withinReach(car,Vec3.atBottomCenterOf(at)));
        return PlayerNavigator.walkingToAny(city,PrisonWalk.floor(city,p),choices,3072);
    }

    private void walk(ServerLevel city,CityVehicle car,ServerPlayer p) {
        if (!officer.isAlive() || officer.isRemoved()) { clear(car); return; }
        if (!returning) {
            if (officer.position().distanceToSqr(observed)>.25) {
                lastStep=city.getGameTime();
                observed=officer.position();
            }
            if (!PoliceTactics.canGrab(officer,p)) {
                if (car.distanceToSqr(p)>36*36 || city.getGameTime()-lastStep>100) {
                    returning=true;
                    recall=true;
                } else {
                    var target=PrisonWalk.floor(city,p);
                    if (CityMovement.beforeMove(officer,target)) officerPath.step(city,officer,target);
                    return;
                }
            } else {
                if (car.ambulance() && !AmbulanceCrew.assist(car,p)) return;
                returning=true;
            }
        }
        boolean accompany=!recall && (!car.ambulance() || AmbulanceCrew.escort(car));
        if ((!accompany || officer.distanceToSqr(p)<9) && CityMovement.beforeMove(officer,curb))
            officerPath.step(city,officer,curb);
        if (accompany && (!passengerPath.step(city,p,curb) || !accessible(car,p.position()))) return;
        if (!accessible(car,officer.position())) return;
        if (!VehicleAccess.board(officer,car,true)) {
            if (city.getGameTime()%10 == 0) VehicleAccess.approach(officer,car);
            return;
        }
        officer.removeAttached(CAR);
        officer=null;
        if (recall) {
            recall=returning=false;
            chooseStop(city,car,p,true);
            return;
        }
        clear(car);
        if (accompany) PhoneServices.boardTaxi(p,car);
        else PhoneServices.ambulanceStop(p,car,stop,true);
    }
}
