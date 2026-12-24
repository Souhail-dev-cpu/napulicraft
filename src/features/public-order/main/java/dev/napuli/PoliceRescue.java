package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** Medical transfer under guard. The original sentence stays in CUSTODY until admission at the prison. */
final class PoliceRescue {
    // Absent = ordinary custody, false = waiting / ambulance, true = admitted to the ward.
    private static final AttachmentType<Boolean> ADMITTED=AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).copyOnDeath().buildAndRegister(Napuli.id("rescue_admitted"));
    private static final AttachmentType<PoliceRescue> TEAM=AttachmentRegistry.create(Napuli.id("rescue_team"));
    private static final AttributeModifier REST=new AttributeModifier(Napuli.id("rescue_rest"),-1,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private final PrisonWalk patientPath=new PrisonWalk(), medicPath=new PrisonWalk();
    private NapoliResident responder;
    private BlockPos bedside;
    private long reviewAt, lastProgress, lastCloser;
    private double closest=Double.POSITIVE_INFINITY;
    private Vec3 previous;
    private int treatment, retries;
    private boolean aboard;

    static void initialize() {
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->
                releaseTeam(handler.getPlayer()));
    }

    static boolean active(ServerPlayer p) { return p.hasAttached(ADMITTED); }
    static boolean inHospital(ServerPlayer p) { return p.getAttachedOrElse(ADMITTED,false); }
    static NapoliResident paramedic(ServerPlayer p) {
        var team=p.getAttached(TEAM);
        if (inHospital(p)) return team==null ? null : team.responder;
        var ride=p.getAttached(PhoneServices.TAXI);
        return ride!=null && p.level().getEntity(ride.id()) instanceof CityVehicle car
                && p.getUUID().equals(car.taxiOwner()) ? AmbulanceCrew.responder(car) : null;
    }

    static void start(ServerPlayer p) {
        if (p.isPassenger()) p.stopRiding();
        p.setAttached(ADMITTED,false);
        p.stopUsingItem();
        p.sendSystemMessage(message("call"));
    }

    private static Component message(String key) { return Component.translatable("napuli.cc.rescue."+key); }

    private static void rest(ServerPlayer p,boolean hold) {
        if (hold && p.isSprinting()) p.setSprinting(false);
        for (var key:List.of(Attributes.MOVEMENT_SPEED,Attributes.JUMP_STRENGTH)) {
            var attribute=p.getAttribute(key);
            if (hold && !attribute.hasModifier(REST.id())) attribute.addTransientModifier(REST);
            else if (!hold) attribute.removeModifier(REST.id());
        }
    }

    static void tick(ServerLevel city,ServerPlayer p) {
        if (city!=p.level()) {
            // Recover from an external dimension change without dropping the pending sentence.
            PhoneServices.endService(p,PhoneServices.MEDICAL);
            releaseTeam(p);
            p.removeAttached(ADMITTED);
            Carabinieri.tickCustody(city,p);
            return;
        }
        var team=p.getAttachedOrCreate(TEAM,PoliceRescue::new);
        long now=city.getGameTime();
        rest(p,true);
        if (inHospital(p)) {
            team.ward(city,p,now);
            return;
        }
        var ride=p.getAttached(PhoneServices.TAXI);
        var car=ride!=null && city.getEntity(ride.id()) instanceof CityVehicle v && v.ambulance()
                && p.getUUID().equals(v.taxiOwner()) ? v : null;
        if (p.isPassenger() && p.getVehicle()!=car) p.stopRiding();
        if (ride==null && now>=team.reviewAt) {
            team.reviewAt=now+20;
            PhoneServices.serviceRide(p,PhoneServices.MEDICAL,PhoneServices.clinicEntrance());
        }
        if (now%20==0) p.sendOverlayMessage(message(team.aboard ? "transit" : car!=null && PatrolPickup.collecting(car) ? "care" : "waiting"));
        // Unloaded or disabled vehicles and inaccessible streets must never leave a player immobilised.
        var position=car==null ? p.position() : PatrolPickup.position(car);
        if (team.previous==null || position.distanceToSqr(team.previous)>.25) {
            team.previous=position;
            team.lastProgress=now;
        }
        double remaining=team.aboard ? Math.sqrt(PhoneServices.clinicEntrance().distToCenterSqr(position))
                : p.position().distanceTo(position);
        if (car!=null && remaining+1<team.closest) {
            team.closest=remaining;
            team.lastCloser=now;
        }
        boolean yielding=car!=null && RoadDriving.resolvingTraffic(car,now);
        if (!yielding && now-team.lastProgress>600 || !yielding && now-team.lastProgress>200 && team.closest<Double.POSITIVE_INFINITY && now-team.lastCloser>1800
                || car!=null && car.mechanics().disabled()) {
            PhoneServices.endService(p,PhoneServices.MEDICAL);
            team.clearMedic();
            team.aboard=false;
            team.previous=null;
            team.closest=Double.POSITIVE_INFINITY;
            if (++team.retries<=1) p.sendSystemMessage(message("retry"));
            else team.discharge(p,false);
        }
    }

    static boolean canBoard(ServerPlayer p,CityVehicle car) {
        return car.ambulance() && p.getUUID().equals(car.taxiOwner()) && AmbulanceCrew.aided(car)
                && AmbulanceCrew.responder(car).getVehicle()==car && !PatrolPickup.collecting(car);
    }

    static void drive(ServerLevel city,ServerPlayer p,CityVehicle car,PhoneServices.Taxi ride) {
        var team=p.getAttachedOrCreate(TEAM,PoliceRescue::new);
        if (p.getVehicle()!=car) {
            if (team.aboard && p.distanceToSqr(car)<36 && canBoard(p,car)) {
                RoadDriving.stop(car);
                p.startRiding(car,true,false);
                return;
            }
            team.aboard=false;
            PatrolPickup.tick(city,car,p,ride);
            return;
        }
        if (!team.aboard) {
            team.aboard=true;
            team.closest=Double.POSITIVE_INFINITY;
        }
        if (!AmbulanceCrew.transport(car,city,PhoneServices.clinicEntrance(),6)) return;
        RoadDriving.stop(car);
        var medic = AmbulanceCrew.responder(car);
        if (medic == null || !VehicleAccess.leaveTogether(car,medic,p,PhoneServices.clinicEntrance())) return;
        team.responder=AmbulanceCrew.release(car);
        ServiceReturn.afterDuty(car, team.responder);
        team.responder.setGesture(CityGestures.Gesture.NONE);
        PhoneServices.endService(p,PhoneServices.MEDICAL);
        p.setAttached(ADMITTED,true);
        team.lastProgress=city.getGameTime();
        p.sendSystemMessage(message("hospital"));
    }

    private void ward(ServerLevel city,ServerPlayer p,long now) {
        if (lastProgress==0) lastProgress=now;
        var clinic=CityServices.place("doctor");
        if (responder==null || !responder.isAlive()) responder=AmbulanceCrew.create(city,p.getUUID(),p.blockPosition());
        var npc=responder;
        if (bedside==null && now>=reviewAt) {
            reviewAt=now+20;
            var from=PrisonWalk.floor(city,p);
            // straight for the bed: from the street of the real hospital a search in all directions would give up too soon
            bedside=List.of(clinic.south(2),clinic.south(3),clinic,clinic.east()).stream().map(at->RealSlope.stand(city,at))
                    .filter(at->PlayerNavigator.walking(city,from,at,4096).reached()).findFirst().orElse(null);
        }
        boolean timeout=now-lastProgress>=240+12*Math.sqrt(clinic.distSqr(p.blockPosition()));
        if (!timeout && bedside!=null && npc!=null) {
            var beside=bedside.east();
            if (CityMovement.beforeMove(npc,beside)) medicPath.step(city,npc,beside);
            if (!patientPath.step(city,p,bedside) || npc.distanceToSqr(p)>6.25) return;
        } else if (!timeout) return;
        // A modified ward may be sealed. In that case staff finish treatment at the entrance.
        if (treatment++==0 && npc!=null) {
            npc.setGesture(CityGestures.Gesture.EXAMINE);
            NpcSpeech.reply(p,npc,message("ward"));
        }
        if (treatment%20==0) {
            p.heal(2);
            hearts(p);
            p.sendOverlayMessage(Component.translatable("napuli.cc.rescue.progress",treatment*100/120));
        }
        if (treatment==88 && npc!=null) NpcSpeech.reply(p,npc,message("cleared"));
        if (treatment>=120) discharge(p,true);
    }

    private static void hearts(ServerPlayer p) {
        CityEffects.particles(p.level(),ParticleTypes.HEART,p.getX(),p.getY()+1.4,p.getZ(),2,.3,.2,.3,.05);
    }

    private void discharge(ServerPlayer p,boolean hospital) {
        p.heal(p.getMaxHealth());
        p.removeEffect(MobEffects.NAUSEA);
        VicoliMarket.treat(p);
        p.sendSystemMessage(message(hospital ? "discharged" : "onsite"));
        releaseTeam(p);
        p.removeAttached(ADMITTED);
        Carabinieri.tickCustody(p.level(),p);
    }

    private void clearMedic() {
        if (responder!=null && !ServiceReturn.recall(responder)) responder.discard();
        responder=null;
    }

    private static void releaseTeam(ServerPlayer p) {
        var team=p.removeAttached(TEAM);
        if (team!=null) team.clearMedic();
        rest(p,false);
    }
}
