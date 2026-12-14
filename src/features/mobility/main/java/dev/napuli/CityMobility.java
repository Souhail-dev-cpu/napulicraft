package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.*;

/** Physical resident trips and persistent parking records for vehicles out of circulation. */
final class CityMobility {
    static final String TAG="napuli_citizen_vehicle";
    private static final int TRAFFIC_COOLDOWN = 600;
    private static final int IDLE_GRACE_TICKS = 40;
    private static final AttachmentType<Long> WAIT_AT_CURB = AttachmentRegistry.create(Napuli.id("wait_at_curb"));
    record Owned(String kind,BlockPos parked){
        static final Codec<Owned> CODEC=RecordCodecBuilder.create(i->i.group(Codec.STRING.fieldOf("kind").forGetter(Owned::kind),BlockPos.CODEC.fieldOf("parked").forGetter(Owned::parked)).apply(i,Owned::new));
    }
    record Ride(String kind,CityJourneys.Journey road,int next,BlockPos goal){
        static final Codec<Ride> CODEC=RecordCodecBuilder.create(i->i.group(Codec.STRING.fieldOf("kind").forGetter(Ride::kind),CityJourneys.Journey.CODEC.fieldOf("road").forGetter(Ride::road),Codec.INT.fieldOf("next").forGetter(Ride::next),BlockPos.CODEC.fieldOf("goal").forGetter(Ride::goal)).apply(i,Ride::new));
    }
    static final AttachmentType<Map<String,Owned>> OWNED=AttachmentRegistry.<Map<String,Owned>>builder().persistent(Codec.unboundedMap(Codec.STRING,Owned.CODEC)).buildAndRegister(Napuli.id("citizen_vehicles"));
    static final AttachmentType<Map<String,Ride>> RIDES=AttachmentRegistry.<Map<String,Ride>>builder().persistent(Codec.unboundedMap(Codec.STRING,Ride.CODEC)).buildAndRegister(Napuli.id("citizen_drives"));
    private static final AttachmentType<UUID> DRIVER=AttachmentRegistry.<UUID>builder()
            .persistent(net.minecraft.core.UUIDUtil.CODEC).buildAndRegister(Napuli.id("citizen_vehicle_driver"));
    private static final AttachmentType<Long> WALK=AttachmentRegistry.create(Napuli.id("citizen_walk_until"));
    private static final AttachmentType<Boolean> LEAVING=AttachmentRegistry.create(Napuli.id("citizen_vehicle_leaving"));
    static boolean managed(Entity vehicle){return vehicle!=null&&(vehicle.entityTags().contains(TAG)||vehicle instanceof Motorino m&&m.residentOwned()||vehicle instanceof CityVehicle c&&c.residentOwned());}
    static boolean mayBoard(Entity vehicle,Entity actor){return vehicle.level().isClientSide()?actor instanceof NapoliResident:actor.getUUID().equals(vehicle.getAttached(DRIVER));}
    static UUID identity(UUID owner){return UUID.nameUUIDFromBytes(("napuli:personal_vehicle:"+owner).getBytes(StandardCharsets.UTF_8));}
    static UUID owner(Entity vehicle){return vehicle.getAttached(DRIVER);}
    static String preference(NapoliCivicLife.Citizen c,long day){
        if(c.age(day)<18||c.profession()!=null&&c.profession().category==CityProfessions.Category.SECURITY)return "public";
        int n=Math.floorMod(c.id().hashCode(),10);return n<3?"scooter":n<5?"car":"public";
    }
    static double speed(String kind){return kind.equals("car")?.35:.32;}
    static Ride ride(ServerLevel city,UUID id){return city.getAttachedOrElse(RIDES,Map.of()).get(id.toString());}
    static boolean inTransit(ServerLevel city,UUID id){return ride(city,id)!=null;}
    static void cancel(ServerLevel city,UUID id){var r=ride(city,id);var vehicle=city.getEntity(identity(id));if(r!=null&&vehicle!=null)park(city,id,new Owned(r.kind(),vehicle.blockPosition()));putRide(city,id,null);}
    static BlockPos position(ServerLevel city,UUID id){
        var r=ride(city,id);
        if(r==null)return null;
        var vehicle=city.getEntity(identity(id));
        if(vehicle!=null)return vehicle.blockPosition();
        var resident=NapoliCivicLife.profile(city,id);
        return resident!=null&&resident.spawned()&&!r.road().route().isEmpty()
                ?r.road().route().getFirst():CityJourneys.sample(r.road(),city.getGameTime());
    }
    private static void putRide(ServerLevel city,UUID id,Ride value){var all=new HashMap<>(city.getAttachedOrElse(RIDES,Map.of()));if(value==null)all.remove(id.toString());else all.put(id.toString(),value);city.setAttached(RIDES,Map.copyOf(all));}
    private static void park(ServerLevel city, UUID id, Owned value) {
        var saved = city.getAttachedOrElse(OWNED, Map.of());
        var key = id.toString();
        if (value.equals(saved.get(key))) return;
        var updated = new HashMap<>(saved);
        updated.put(key, value);
        city.setAttached(OWNED, Map.copyOf(updated));
    }
    static boolean western(BlockPos p){return p.getX()>=-550&&p.getX()<=-325&&p.getZ()>=-200&&p.getZ()<=208&&Math.abs(p.getY()-64)<=12;}
    static List<BlockPos> streets(BlockPos from,BlockPos to){
        var streets=CityRoutes.streets(from,to,null);
        if (western(from) && western(to) && !streets.isEmpty() && streets.getFirst().distSqr(streets.getLast()) < 48*48)
            return List.of();
        return streets;
    }
    private static BlockPos curb(BlockPos road,BlockPos other){
        int dx=Integer.compare(other.getX(),road.getX()),dz=Integer.compare(other.getZ(),road.getZ());
        int offset=western(road)?3:1;
        int x=road.getX()-dz*offset,z=road.getZ()+dx*offset;
        return new BlockPos(x,CityStreets.walkingHeight(x,z)+1,z);
    }
    static List<BlockPos> route(List<BlockPos> streets,BlockPos parked){
        if(streets.size()<2)return List.of();var points=new ArrayList<BlockPos>();points.add(parked);
        for(int i=0;i<streets.size();i++){
            var at=streets.get(i);var a=streets.get(Math.max(0,i-1));var b=streets.get(Math.min(streets.size()-1,i+1));
            double dx=b.getX()-a.getX(),dz=b.getZ()-a.getZ(),length=Math.max(1,Math.hypot(dx,dz));
            double laneOffset = western(at) ? 2 : 1.35;
            int x=at.getX()-(int)Math.round(dz/length*laneOffset),z=at.getZ()+(int)Math.round(dx/length*laneOffset);
            if (i == 0) {
                // A bay ahead of the nominal curb still needs a forward merge,
                // otherwise the first waypoint asks the driver to move sideways.
                double along = ((parked.getX()-at.getX())*dx + (parked.getZ()-at.getZ())*dz) / length;
                double merge = Math.min(length, 5 + Math.max(0,along));
                x += (int)Math.round(dx / length * merge);
                z += (int)Math.round(dz / length * merge);
            }
            points.add(new BlockPos(x,CityStreets.walkingHeight(x,z)+1,z));
        }
        var end=streets.getLast();var before=streets.get(streets.size()-2);points.add(curb(end,end.offset(end.getX()-before.getX(),0,end.getZ()-before.getZ())));
        return List.copyOf(points);
    }
    private static CityJourneys.Journey journey(List<BlockPos> points,long now,String kind){return new CityJourneys.Journey(points,now,now+Math.max(1,(long)Math.ceil(CityJourneys.length(points)/speed(kind))),points.getLast(),now);}
    private static int count(ServerLevel city){int n=0;for(var entity:CityEntities.vehicles(city))if(managed(entity)&&!VehicleTheft.taken(entity))n++;return n;}
    private static boolean street(ServerLevel city,BlockPos p){return city.hasChunkAt(p)&&NapoliResidentHomes.walkable(city,p)&&CityLivingHomes.at(p)==null&&!CityProperty.home(city,p);}
    private static BlockPos parking(ServerLevel city, List<BlockPos> roads, String kind) {
        var road = roads.getFirst();
        var curb = curb(road,roads.get(1));
        var layout = layout(kind);
        if (!city.hasChunkAt(curb)) return curb;
        // A wide car needs both rows of tyres on the road. Move inwards from
        // the curb before trying the next bay along this same street.
        var forward = Direction.getApproximateNearest(roads.get(1).getX()-road.getX(),0,roads.get(1).getZ()-road.getZ());
        var inward = Direction.getApproximateNearest(road.getX()-curb.getX(),0,road.getZ()-curb.getZ());
        for (int offset : new int[]{0,5,-5}) for (int step=0;step<=1;step++) {
            var at = curb.relative(forward,offset).relative(inward,step);
            if (street(city,at) && RoadDriving.departure(city,at,roads.getLast(),layout)!=null) return at;
        }
        return null;
    }

    private static BlockPos approach(ServerLevel city,NapoliResident npc,BlockPos at) {
        return Direction.Plane.HORIZONTAL.stream().map(side -> at.relative(side,2))
                .filter(p -> street(city,p) && PlayerNavigator.free(city,p))
                .min(Comparator.comparingDouble(p -> Math.sqrt(p.distToCenterSqr(npc.position()))
                        + (RoadDriving.paved(city,p)?2:0))).orElse(null);
    }
    static boolean commute(NapoliResident npc,ServerLevel city,NapoliCivicLife.Citizen c,BlockPos goal){
        if(VehicleTheft.missing(city,c.id()))return CityNetwork.commute(npc,city,goal);
        var current=ride(city,c.id());
        if (current != null) {
            var vehicle = npc.getVehicle();
            if (!managed(vehicle) || !c.id().equals(owner(vehicle))) {
                putRide(city, c.id(), null);
                npc.setAttached(WALK, city.getGameTime() + 200);
                return false;
            }
            npc.setActivity(NapoliHouseholds.Activity.COMMUTE);
            if (current.goal().distSqr(goal) <= 32 * 32) return true;
            // A new shift, delivery or appointment can change the destination mid-journey.
            var here = vehicle.blockPosition();
            if (here.distSqr(goal) > 32 * 32 && !VehicleMechanics.of(vehicle).disabled()) {
                var path = route(streets(here, goal), here);
                if (!path.isEmpty()) {
                    putRide(city, c.id(), new Ride(current.kind(), journey(path, city.getGameTime(), current.kind()),
                            1, goal.immutable()));
                    return true;
                }
            }
            finish(city, vehicle, current.kind(), 200);
            return true;
        }
        if(city.getAttachedOrElse(CityNetwork.NPC,Map.of()).containsKey(c.id().toString()))return CityNetwork.commute(npc,city,goal);
        if(npc.isPassenger()||npc.isSleeping()||CityPublicOrder.jailed(city,c.id()))return false;
        if(goal.distToCenterSqr(npc.position())<64*64||city.getGameTime()<npc.getAttachedOrElse(WALK,0L))return false;
        String kind=preference(c,NapoliBroadcast.day(city));
        if(CityLifeConfig.settings.citizenVehicleLimit==0||kind.equals("public")||kind.equals("scooter")&&city.isRaining())return CityNetwork.commute(npc,city,goal);
        int cost=kind.equals("car")?2:1;if(c.balance()<cost)return CityNetwork.commute(npc,city,goal);
        var owned=city.getAttachedOrElse(OWNED,Map.of()).get(c.id().toString());
        BlockPos start=owned==null?npc.blockPosition():owned.parked();var roads=streets(start,goal);
        if(roads.isEmpty()||start.distToCenterSqr(npc.position())>96*96)return CityNetwork.commute(npc,city,goal);
        if (owned == null || city.getEntity(identity(c.id())) == null && city.hasChunkAt(owned.parked())
                && RoadDriving.departure(city,owned.parked(),roads.getLast(),layout(owned.kind())) == null) {
            var mode = owned == null ? kind : owned.kind();
            var bay = parking(city,roads,mode);
            if (bay == null || bay.distToCenterSqr(npc.position()) > 96*96) return CityNetwork.commute(npc,city,goal);
            owned = new Owned(mode,bay);
            park(city,c.id(),owned);
        }
        var path=route(roads,owned.parked());if(path.isEmpty()||!street(city,owned.parked()))return CityNetwork.commute(npc,city,goal);
        var approach=approach(city,npc,owned.parked());
        if (approach==null) return CityNetwork.commute(npc,city,goal);
        if (owned.parked().distToCenterSqr(npc.position())>10) {
            npc.setActivity(NapoliHouseholds.Activity.COMMUTE);
            CityDomestic.move(npc,CityRoutines.localGoal(city,npc,approach));
            return true;
        }
        var vehicle = city.getEntity(identity(c.id()));
        boolean spawned = vehicle == null;
        if (spawned) vehicle = create(city, c, owned.kind(), owned.parked(), path.get(1));
        if (vehicle == null || VehicleMechanics.of(vehicle).disabled() || !vehicle.getPassengers().isEmpty()
                || !VehicleAccess.board(npc, vehicle)) {
            boolean retry = vehicle == null || !VehicleMechanics.of(vehicle).disabled() && !vehicle.isVehicle();
            if (spawned && vehicle != null) vehicle.discard();
            long now = city.getGameTime();
            if (retry && now < npc.getAttachedOrSet(WAIT_AT_CURB,now+160)) {
                npc.setActivity(NapoliHouseholds.Activity.WAIT);
                CityDomestic.move(npc,approach);
                return true;
            }
            npc.removeAttached(WAIT_AT_CURB);
            npc.setAttached(WALK, now + TRAFFIC_COOLDOWN);
            return CityNetwork.commute(npc, city, goal);
        }
        npc.removeAttached(WAIT_AT_CURB);
        putRide(city,c.id(),new Ride(owned.kind(),journey(path,city.getGameTime(),owned.kind()),1,goal.immutable()));
        CityOccupations.money(city,c.id(),-cost);WorkEconomy.revenue(city,cost);CityMovement.release(city,c.id());npc.setActivity(NapoliHouseholds.Activity.COMMUTE);return true;
    }
    static Entity create(ServerLevel city,NapoliCivicLife.Citizen c,String kind,BlockPos at){
        return create(city, c, kind, at, null);
    }

    private static VehicleCabin.Layout layout(String kind) {
        return kind.equals("scooter") ? VehicleCabin.SCOOTER : VehicleCabin.layout(0);
    }

    private static Entity create(ServerLevel city,NapoliCivicLife.Citizen c,String kind,BlockPos at,BlockPos goal){
        if(VehicleTheft.missing(city,c.id())||CityJourneys.known(city,identity(c.id()))||!city.hasChunkAt(at))return null;
        Direction heading = Direction.SOUTH;
        var position = Vec3.atBottomCenterOf(at);
        if (goal != null) {
            var layout = layout(kind);
            heading = RoadDriving.departure(city, at, goal, layout);
            if (heading == null || !RoadTraffic.canJoin(city, position, heading, layout)
                    || count(city) >= CityLifeConfig.settings.citizenVehicleLimit) return null;
        }
        var entity=kind.equals("scooter")?Napuli.MOTORINO.create(city,EntitySpawnReason.EVENT):Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);if(entity==null)return null;
        entity.setUUID(identity(c.id()));entity.addTag(TAG);entity.setAttached(DRIVER,c.id());
        entity.snapTo(position.x, position.y, position.z, heading.toYRot(), 0);
        if(entity instanceof Motorino bike)bike.configureResident();else if(entity instanceof CityVehicle car){car.configureResident();car.setNoAi(true);}
        entity.setCustomName(Component.literal((kind.equals("scooter")?"Motorino di ":"Auto di ")+c.name()));
        VehicleMechanics.restore(entity);
        if(city.getBlockCollisions(entity,entity.getBoundingBox()).iterator().hasNext()||!city.getEntities(entity,entity.getBoundingBox(),e->e.isAlive()&&!e.isSpectator()&&!e.getUUID().equals(c.id())).isEmpty())return null;
        return city.addFreshEntity(entity)?entity:null;
    }
    static boolean drive(Entity vehicle, ServerLevel city) {
        if (!managed(vehicle) || VehicleTheft.taken(vehicle)) return false;
        UUID id = vehicle.getAttached(DRIVER);
        if (id == null) {
            vehicle.discard();
            return true;
        }
        var r = ride(city, id);
        if (r == null) {
            RoadDriving.stop(vehicle);
            if (vehicle.tickCount >= IDLE_GRACE_TICKS && (!vehicle.isVehicle()
                    || vehicle.getFirstPassenger() instanceof NapoliResident npc && id.equals(npc.getUUID()))) {
                finish(city, vehicle, vehicle instanceof Motorino ? "scooter" : "car", TRAFFIC_COOLDOWN);
            }
            return true;
        }
        if (!(city.getEntity(id) instanceof NapoliResident npc) || !npc.isAlive() || npc.getVehicle() != vehicle) {
            if (!vehicle.isVehicle()) finish(city, vehicle, r.kind(), TRAFFIC_COOLDOWN);
            else RoadDriving.stop(vehicle);
            return true;
        }
        if (r.next() >= r.road().route().size() || VehicleMechanics.of(vehicle).disabled()) {
            finish(city, vehicle, r.kind(), 200);
            return true;
        }
        var point = r.road().route().get(r.next());
        var ahead = vehicle.position().add(Vec3.atBottomCenterOf(point).subtract(vehicle.position()).normalize().scale(1.5));
        long now = city.getGameTime();
        if (!city.hasChunkAt(BlockPos.containing(ahead))) {
            RoadDriving.stop(vehicle);
        } else {
            var progress = RoadDriving.followRoute(vehicle, city, r.road().route(), r.next(), speed(r.kind()) * VehicleMechanics.of(vehicle).speedFactor(),
                    western(point) ? .65 : 1.15);
            if (progress.next() != r.next() || progress.route() != r.road().route()) {
                var road = progress.route() == r.road().route() ? r.road() : journey(progress.route(),now,r.kind());
                putRide(city, id, new Ride(r.kind(), road, progress.next(), r.goal()));
                return true;
            }
        }
        if (RoadTraffic.gridlocked(vehicle, now)) finish(city, vehicle, r.kind(), TRAFFIC_COOLDOWN);
        return true;
    }
    private static void finish(ServerLevel city, Entity vehicle, String kind, int cooldown) {
        RoadDriving.stop(vehicle);
        UUID id = vehicle.getAttached(DRIVER);
        if (city.getEntity(id) instanceof NapoliResident npc) {
            var trip = ride(city, id);
            if (npc.getVehicle() == vehicle && !VehicleAccess.leave(npc, vehicle, trip == null ? null : trip.goal())) return;
            npc.setAttached(WALK, city.getGameTime() + cooldown);
        }
        park(city, id, new Owned(kind, vehicle.blockPosition()));
        putRide(city, id, null);
        vehicle.discard();
    }
    static boolean virtualize(NapoliResident npc,ServerLevel city){if(!managed(npc.getVehicle()))return false;virtualize(npc.getVehicle(),city);return true;}
    private static void virtualize(Entity vehicle,ServerLevel city){
        if(VehicleTheft.taken(vehicle))return;
        if(vehicle.getAttachedOrElse(LEAVING,false))return;vehicle.setAttached(LEAVING,true);UUID id=vehicle.getAttached(DRIVER);if(id==null){vehicle.discard();return;}
        rememberPosition(city,vehicle,id);
        for(var passenger:List.copyOf(vehicle.getPassengers()))if(passenger instanceof NapoliResident npc){npc.stopRiding();CityJourneys.unmaterialized(city,npc.getUUID());npc.discard();}
        vehicle.discard();
    }
    private static void rememberPosition(ServerLevel city,Entity vehicle,UUID owner){
        var ride=ride(city,owner);
        if(ride==null||ride.road().route().isEmpty())return;
        var points=new ArrayList<BlockPos>();
        points.add(vehicle.blockPosition());
        points.addAll(ride.road().route().subList(Math.min(ride.next(),ride.road().route().size()-1),ride.road().route().size()));
        putRide(city,owner,new Ride(ride.kind(),journey(List.copyOf(points),city.getGameTime(),ride.kind()),1,ride.goal()));
    }
    private static void tick(ServerLevel city){
        long now=city.getGameTime();int restored=0;
        for(var entry:List.copyOf(city.getAttachedOrElse(RIDES,Map.of()).entrySet())){
            UUID id=UUID.fromString(entry.getKey());var r=entry.getValue();var c=NapoliCivicLife.profile(city,id);
            if(c==null){putRide(city,id,null);continue;}if(c.spawned()||city.getEntity(identity(id))!=null)continue;
            if(now>=r.road().arrives() || r.road().route().size() < 2){
                park(city,id,new Owned(r.kind(),r.road().destination()));putRide(city,id,null);CityJourneys.put(city,id,CityJourneys.plan(r.road().destination(),r.goal(),now,80));continue;
            }
            var at=CityJourneys.sample(r.road(),now);
            if(restored>=2||!city.hasChunkAt(at)||city.getEntity(id)!=null||CityJourneys.known(city,id)||!mayRestore(city,at))continue;
            double traveled=CityJourneys.length(r.road().route())*Math.clamp((double)(now-r.road().departed())/Math.max(1,r.road().arrives()-r.road().departed()),0,1);int next=1;
            while(next<r.road().route().size()-1&&traveled>Math.sqrt(r.road().route().get(next-1).distSqr(r.road().route().get(next)))){traveled-=Math.sqrt(r.road().route().get(next-1).distSqr(r.road().route().get(next)));next++;}
            var vehicle=create(city,c,r.kind(),at,r.road().route().get(next));if(vehicle==null)continue;
            var npc=NapoliResident.create(city,c.woman()?NapoliResident.Role.CIVIC_WOMAN:NapoliResident.Role.CIVIC_MAN,at,0);npc.setUUID(id);npc.setCustomName(Component.literal(c.name()));npc.setCivicAge(c.age(NapoliBroadcast.day(city)));
            if(!city.addFreshEntity(npc)||!npc.startRiding(vehicle,true,false)){npc.discard();vehicle.discard();continue;}
            putRide(city,id,new Ride(r.kind(),r.road(),next,r.goal()));markMaterialized(city,id);restored++;
        }
    }
    static boolean mayRestore(ServerLevel city,BlockPos at){
        if (city.players().stream().noneMatch(p -> p.isAlive() && !p.isSpectator() && at.distToCenterSqr(p.position()) < 64 * 64)) return false;
        return ResidentArrival.unobserved(city, at) && new ResidentArrival.Limits(city).allows(at, 64);
    }
    static void markMaterialized(ServerLevel city,UUID id){var census=NapoliCivicLife.census(city);if(census!=null)city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(census.day(),census.people().stream().map(c->c.id().equals(id)?c.materialized():c).toList()));}
    static void register(){
        ServerTickEvents.END_LEVEL_TICK.register(city->{if(city.dimension()==NapoliMap.LEVEL&&city.getGameTime()%20==0)tick(city);});
        ServerEntityEvents.ENTITY_LOAD.register((entity, city) -> {
            if (!managed(entity) || VehicleTheft.taken(entity)) return;
            if (entity instanceof CityVehicle car) {
                car.configureResident();
                car.setNoAi(true);
            } else if (entity instanceof Motorino scooter) {
                scooter.configureResident();
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity,city)->{
            var owner=managed(entity)?owner(entity):null;
            if(owner!=null&&!entity.hasAttached(LEAVING)
                    && (entity.getRemovalReason()==null||!entity.getRemovalReason().shouldDestroy()))
                rememberPosition(city,entity,owner);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server->{
            var city=server.getLevel(NapoliMap.LEVEL);
            if(city!=null)for(var entity:CityEntities.vehicles(city)){
                var owner=managed(entity)?owner(entity):null;
                if(owner!=null)rememberPosition(city,entity,owner);
            }
        });
    }
    private CityMobility(){}
}
