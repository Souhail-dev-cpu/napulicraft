package dev.napuli;

import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.*;

/** Bounded street pursuit. Vehicles only receive radio sightings, never a hidden player's location. */
final class PoliceVehicles {
    static final String TAG="napuli_police_vehicle";
    private static final AttachmentType<UUID> DRIVER=AttachmentRegistry.<UUID>builder().persistent(UUIDUtil.CODEC).buildAndRegister(Napuli.id("police_vehicle_driver"));
    private static final AttachmentType<Boolean> LEGACY=AttachmentRegistry.<Boolean>builder().persistent(com.mojang.serialization.Codec.BOOL).buildAndRegister(Napuli.id("police_vehicle_persistent_driver"));
    private static final AttachmentType<Drive> DRIVE=AttachmentRegistry.create(Napuli.id("police_vehicle_drive"));
    private static final AttachmentType<Long> REST=AttachmentRegistry.create(Napuli.id("police_vehicle_rest"));
    private static final Map<ServerLevel,Set<Entity>> RETIRING=new WeakHashMap<>();
    private static final class Drive {
        UUID suspect;BlockPos goal,planned;long observed,repath,parkedUntil;List<BlockPos> route;int next=1,role;
        Drive(UUID suspect,BlockPos goal,long observed,List<BlockPos> route){this.suspect=suspect;this.goal=this.planned=goal;this.observed=observed;this.route=route;}
    }
    static boolean managed(Entity vehicle){return vehicle!=null&&(vehicle.entityTags().contains(TAG)||vehicle instanceof Motorino m&&m.policeVehicle()||vehicle instanceof CityVehicle c&&c.policeVehicle());}
    static boolean riding(Entity officer){return managed(officer.getVehicle());}
    static UUID identity(UUID officer){return UUID.nameUUIDFromBytes(("napuli:police_vehicle:"+officer).getBytes(StandardCharsets.UTF_8));}
    static UUID owner(Entity vehicle){return vehicle.getAttached(DRIVER);}
    static void taken(Entity vehicle){detach(vehicle);}
    private static void detach(Entity vehicle) {
        vehicle.removeAttached(DRIVE);
        var queue=RETIRING.get((ServerLevel)vehicle.level());
        if (queue!=null) queue.remove(vehicle);
    }
    static boolean mayBoard(Entity vehicle,Entity passenger){return passenger instanceof NapoliResident npc&&npc.role()==NapoliResident.Role.CARABINIERE&&(vehicle.level().isClientSide()||passenger.getUUID().equals(vehicle.getAttached(DRIVER)));}
    private static NapoliResident driver(Entity vehicle){var id=vehicle.getAttached(DRIVER);var actor=id==null?null:((ServerLevel)vehicle.level()).getEntity(id);if(actor instanceof NapoliResident npc)return npc;return vehicle.getPassengers().stream().filter(p->p instanceof NapoliResident).map(p->(NapoliResident)p).findFirst().orElse(null);}
    static boolean saved(Entity vehicle){return vehicle.getAttachedOrElse(LEGACY,false);}
    static String mode(int role){return (role&1)==0?"scooter":"car";}
    static double speed(Entity vehicle){return vehicle instanceof Motorino?RoadDriving.POLICE_SPEED+.03:RoadDriving.POLICE_SPEED;}
    static boolean road(ServerLevel city,BlockPos at){
        if(!city.hasChunkAt(at)||!NapoliResidentHomes.walkable(city,at)||CityLivingHomes.at(at)!=null||CityProperty.home(city,at)||Math.abs(at.getY()-CityStreets.walkingHeight(at.getX(),at.getZ())-1)>1)return false;
        return RoadDriving.paved(city,at) && CityStreets.paved(at.getX(),at.getZ());
    }
    static List<BlockPos> path(BlockPos from,BlockPos goal){
        var streets=CityRoutes.streets(from,goal,null);
        if (streets.size()<2 || streets.getFirst().distSqr(from)>26*26 || streets.getLast().distSqr(goal)>80*80)
            return List.of();
        var points=new ArrayList<>(CityMobility.route(streets,from));if(points.size()>3){var a=Vec3.atBottomCenterOf(points.get(1));var edge=Vec3.atBottomCenterOf(points.get(2)).subtract(a);double t=Vec3.atBottomCenterOf(from).subtract(a).dot(edge)/Math.max(.01,edge.lengthSqr());if(t>0&&t<1)points.remove(1);}return List.copyOf(points);
    }
    private static int count(ServerLevel city){int n=0;for(var e:CityEntities.vehicles(city))if(managed(e)&&!VehicleTheft.taken(e))n++;return n;}
    static boolean pursue(NapoliResident officer,ServerPlayer suspect,BlockPos known,long observed,int role){
        var city=(ServerLevel)officer.level();long now=city.getGameTime();
        if(riding(officer)){var vehicle=officer.getVehicle();var d=vehicle.getAttached(DRIVE);if(d==null||!d.suspect.equals(suspect.getUUID())){requestStop(officer);return true;}d.goal=known.immutable();d.observed=observed;d.role=role;return true;}
        if(officer.isPassenger()||role>3||now<officer.getAttachedOrElse(REST,0L)||known.distToCenterSqr(officer.position())<24*24||!road(city,officer.blockPosition())||count(city)>=CityLifeConfig.settings.policeVehicleLimit)return false;
        var route=path(officer.blockPosition(),known);if(route.size()<2||CityJourneys.known(city,identity(officer.getUUID())))return false;
        var vehicle=create(city,officer,role>=2?"car":mode(role));if(vehicle==null)return false;
        if(!VehicleAccess.board(officer,vehicle)){vehicle.discard();return false;}
        course(vehicle,suspect,known,observed,route);vehicle.getAttached(DRIVE).role=role;officer.getNavigation().stop();PoliceDispatch.invalidate(city);return true;
    }
    static void course(Entity vehicle,ServerPlayer suspect,BlockPos known,long observed,List<BlockPos> route){var d=new Drive(suspect.getUUID(),known.immutable(),observed,route);d.repath=vehicle.level().getGameTime()+20;vehicle.setAttached(DRIVE,d);}
    static Entity create(ServerLevel city,NapoliResident officer,String mode){
        if(VehicleTheft.missing(city,officer.getUUID())||CityJourneys.known(city,identity(officer.getUUID()))||!city.areEntitiesActuallyLoadedAndTicking(net.minecraft.world.level.ChunkPos.containing(officer.blockPosition())))return null;
        var vehicle=mode.equals("scooter")?Napuli.MOTORINO.create(city,EntitySpawnReason.EVENT):Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);if(vehicle==null)return null;
        vehicle.setUUID(identity(officer.getUUID()));vehicle.addTag(TAG);vehicle.setAttached(DRIVER,officer.getUUID());vehicle.setPos(officer.position());
        ServiceReturn.depart(vehicle);
        vehicle.setAttached(LEGACY,!PolicePatrols.managed(officer)&&NapoliCivicLife.profile(city,officer.getUUID())==null);
        if(vehicle instanceof Motorino bike)bike.configurePolice();else if(vehicle instanceof CityVehicle car)car.configurePolice();
        vehicle.setCustomName(Component.literal(mode.equals("scooter")?"Carabinieri · Moto":"Carabinieri · Auto"));vehicle.setCustomNameVisible(true);
        if(RealSlope.blocked(city,vehicle,vehicle.getBoundingBox())||!city.getEntities(vehicle,vehicle.getBoundingBox(),e->e.isAlive()&&e!=officer&&!e.isSpectator()).isEmpty())return null;
        return city.addFreshEntity(vehicle)?vehicle:null;
    }
    static boolean drive(Entity vehicle,ServerLevel city){
        if(VehicleTheft.taken(vehicle))return false;
        if(!managed(vehicle))return false;
        if(ServiceReturn.tick(vehicle,city))return true;
        var npc=driver(vehicle);var d=vehicle.getAttached(DRIVE);long now=city.getGameTime();
        var suspect=d==null?null:city.getServer().getPlayerList().getPlayer(d.suspect);
        if(d!=null&&d.parkedUntil>0){vehicle.setDeltaMovement(Vec3.ZERO);if(now>=d.parkedUntil||suspect==null||!Carabinieri.isWanted(suspect)||suspect.level()!=city||npc==null||!npc.isAlive())release(vehicle,city);return true;}
        if(npc==null||!npc.isAlive()||npc.getVehicle()!=vehicle||d==null||suspect==null||suspect.level()!=city||!suspect.isAlive()||!Carabinieri.isWanted(suspect)||Carabinieri.isJailed(suspect)||city.players().stream().noneMatch(p->p.distanceToSqr(vehicle)<128*128)){release(vehicle,city);return true;}
        if(d.goal.distToCenterSqr(vehicle.position())<6*6||VehicleMechanics.of(vehicle).disabled()){if(!VehicleMechanics.of(vehicle).disabled()&&park(vehicle,city,npc,d))return true;release(vehicle,city);return true;}
        if(now>=d.repath && d.goal.distSqr(d.planned)>4*4){var route=path(vehicle.blockPosition(),d.goal);if(route.size()<2){release(vehicle,city);return true;}d.route=route;d.planned=d.goal;d.next=1;d.repath=now+40;}
        if(d.next>=d.route.size()){release(vehicle,city);return true;}
        var progress = RoadDriving.followRoute(vehicle,city,d.route,d.next,speed(vehicle) * VehicleMechanics.of(vehicle).speedFactor(),1.15);
        d.next = progress.next();
        d.route = progress.route();
        if (RoadDriving.stoppedFor(vehicle, now, 200)) release(vehicle, city);
        return true;
    }
    static boolean roadblock(Entity vehicle){var d=vehicle.getAttached(DRIVE);return d!=null&&d.parkedUntil>0&&d.role>=2;}
    private static boolean park(Entity vehicle,ServerLevel city,NapoliResident npc,Drive d){
        if (!(vehicle instanceof CityVehicle) || !road(city,vehicle.blockPosition())) return false;
        RoadDriving.stop(vehicle);
        if (!VehicleAccess.leave(npc,vehicle,d.goal)) return false;
        npc.setAttached(REST,city.getGameTime()+400);
        vehicle.setDeltaMovement(Vec3.ZERO);
        d.parkedUntil=city.getGameTime()+300;
        if (d.role>=2) {
            vehicle.setYRot(vehicle.getYRot()+90);
            vehicle.setCustomName(Component.literal("Carabinieri · Posto di blocco"));
        }
        return true;
    }
    /** Keep the nearest available car when a pursuit becomes a prisoner transfer. */
    static CityVehicle claimEscort(ServerPlayer p) {
        var city=p.level();
        var cars=city.getEntitiesOfClass(CityVehicle.class,p.getBoundingBox().inflate(80),car -> {
            var drive=car.getAttached(DRIVE);
            return car.isAlive() && !ServiceReturn.active(car) && car.policeVehicle() && car.serviceKind()==0 && car.taxiId()==null
                    && !VehicleTheft.taken(car) && !car.mechanics().disabled() && !RoadsideMechanic.onFlatbed(car)
                    && (drive==null || drive.suspect.equals(p.getUUID())) && car.distanceToSqr(p)<=80*80
                    && RoadDriving.paved(city,car.blockPosition())
                    && car.getPassengers().stream().allMatch(passenger -> mayBoard(car,passenger));
        });
        cars.sort(Comparator.comparingDouble(p::distanceToSqr));
        for (var car : cars) {
            // Return the regular patrol officer to duty. Only the temporary escort travels to prison.
            if (!releaseDriver(car,city)) continue;
            detach(car);
            car.removeAttached(DRIVER);
            car.removeAttached(LEGACY);
            car.removeTag(TAG);
            car.configureEscort(p.getUUID());
            car.setCustomName(Component.literal(PhoneServices.ESCORT));
            RoadDriving.stop(car);
            return car;
        }
        return null;
    }

    static boolean releaseDriver(Entity vehicle,ServerLevel city) {
        var npc=driver(vehicle);
        if (npc==null || npc.getVehicle()!=vehicle) return true;
        RoadDriving.stop(vehicle);
        if (!VehicleAccess.leave(npc,vehicle,null)) return false;
        npc.setAttached(REST,city.getGameTime()+160);
        npc.getNavigation().stop();
        if(npc.isAlive()&&!npc.isRemoved())npc.resumePatrol();
        return true;
    }
    private static void release(Entity vehicle,ServerLevel city){
        if(VehicleTheft.taken(vehicle))return;
        RoadDriving.stop(vehicle);
        var officer = driver(vehicle);
        if (ServiceReturn.active(vehicle) || vehicle.isRemoved()) return;
        detach(vehicle);
        if (officer != null && officer.isAlive() && !VehicleMechanics.of(vehicle).disabled()) {
            ServiceReturn.patrol(vehicle, officer);
        } else if (releaseDriver(vehicle,city)) vehicle.discard();
        PoliceDispatch.invalidate(city);
    }
    static void requestStop(NapoliResident officer){if(riding(officer)&&!VehicleTheft.taken(officer.getVehicle()))RETIRING.computeIfAbsent((ServerLevel)officer.level(),k->new HashSet<>()).add(officer.getVehicle());}
    static void finish(ServerPlayer suspect){var city=suspect.level();var all=new ArrayList<Entity>();for(var e:CityEntities.vehicles(city)){var drive=e.getAttached(DRIVE);if(managed(e)&&drive!=null&&drive.suspect.equals(suspect.getUUID()))all.add(e);}for(var e:all)release(e,city);}
    static void register(){
        ServerTickEvents.END_SERVER_TICK.register(server->{for(var city:server.getAllLevels()){var pending=RETIRING.remove(city);if(pending!=null)for(var e:pending)release(e,city);}});
        // Entity-section callbacks must not remove passengers while Minecraft is iterating that section.
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,city)->{if(managed(entity)&&(entity.getRemovalReason()==null||!entity.getRemovalReason().shouldDestroy()))RETIRING.computeIfAbsent(city,k->new HashSet<>()).add(entity);});
        ServerEntityEvents.ENTITY_LOAD.register((entity,city)->{if(managed(entity)&&entity.getAttached(DRIVER)==null)RETIRING.computeIfAbsent(city,k->new HashSet<>()).add(entity);});
        ServerLifecycleEvents.SERVER_STOPPING.register(server->{for(var city:server.getAllLevels()){var all=new ArrayList<Entity>();for(var e:CityEntities.vehicles(city))if(managed(e))all.add(e);for(var e:all)release(e,city);}});
        ServerLifecycleEvents.SERVER_STOPPED.register(server->RETIRING.clear());
    }
    private PoliceVehicles(){}
}
