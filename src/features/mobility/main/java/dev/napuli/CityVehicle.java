package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Low-frequency route decisions, server movement and bounded passenger capacity. */
public final class CityVehicle extends PathfinderMob {
    @Override public boolean isAttackable() { return false; }
    @Override public boolean canBeHitByProjectile() { return false; }
    @Override public boolean hurtServer(ServerLevel city, net.minecraft.world.damagesource.DamageSource source, float amount) {
        return (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.getEntity() == null && !source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE))
                && super.hurtServer(city, source, amount);
    }
    static final String SERVICE_DRIVER = "napuli_service_driver";
    private static final int DRIVER_SEAT = -1;
    private static final List<UUID> TRAFFIC_IDS = java.util.stream.IntStream.range(0, 5)
            .mapToObj(slot -> UUID.nameUUIDFromBytes(("napuli:city_vehicle:" + slot)
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8))).toList();
    private static final EntityDataAccessor<Integer> KIND=SynchedEntityData.defineId(CityVehicle.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CITIZEN=SynchedEntityData.defineId(CityVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> POLICE=SynchedEntityData.defineId(CityVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> STOLEN=SynchedEntityData.defineId(CityVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> CABIN=SynchedEntityData.defineId(CityVehicle.class,EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> DOORS=SynchedEntityData.defineId(CityVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> TAXI=SynchedEntityData.defineId(CityVehicle.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> MECHANICAL=SynchedEntityData.defineId(CityVehicle.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<EntityReference<LivingEntity>>> PERSONAL_OWNER =
            SynchedEntityData.defineId(CityVehicle.class, EntityDataSerializers.OPTIONAL_LIVING_ENTITY_REFERENCE);
    private static final EntityDataAccessor<Float> WINCH = SynchedEntityData.defineId(CityVehicle.class, EntityDataSerializers.FLOAT);
    private final VehicleMechanics mechanics=new VehicleMechanics(this);
    public VehicleMechanics mechanics(){return mechanics;}
    int mechanicalFlags(){return entityData.get(MECHANICAL);}
    void setMechanicalFlags(int flags){entityData.set(MECHANICAL,flags);}
    @Override public void move(MoverType type,Vec3 requested){var before=position();super.move(type,mechanics==null?requested:mechanics.limitMotion(requested));if(mechanics!=null)mechanics.moved(requested,position().subtract(before));}
    @Override public boolean causeFallDamage(double distance,float multiplier,net.minecraft.world.damagesource.DamageSource source){return mechanics.fall(distance);}
    private record Place(int seat,boolean standing,double z,boolean jump){}
    private Map<UUID,Place> places=new HashMap<>();
    private Map<UUID,Place> cabinBuffer;
    private final Boarding boarding = new Boarding();
    boolean boarding() { return boarding.entering(this); }
    private int doorTicks;
    private float doorProgress,previousDoorProgress;
    private static final EntityDataAccessor<Integer> SERVICE=SynchedEntityData.defineId(CityVehicle.class,EntityDataSerializers.INT);
    public int serviceKind(){return entityData.get(SERVICE);}
    void serviceKind(int kind){entityData.set(SERVICE,kind);}
    public boolean ambulance() { return serviceKind() == 1; }
    public boolean towTruck() { return serviceKind() == 3; }
    public float winchProgress() { return entityData.get(WINCH); }
    void winchProgress(float progress) { entityData.set(WINCH, progress); }
    public VehicleCabin.Layout cabin() {
        if (towTruck()) return VehicleCabin.TOW_TRUCK;
        return ambulance() ? VehicleCabin.AMBULANCE : VehicleCabin.layout(kind());
    }
    public boolean taxi(){return entityData.get(TAXI);}
    public float doorOpening(float delta){return net.minecraft.util.Mth.lerp(delta,previousDoorProgress,doorProgress);}
    public boolean standing(Entity passenger){var place=places.get(passenger.getUUID());return place!=null&&place.standing();}
    public boolean isDriverSeat(Entity passenger) {
        var place = places.get(passenger.getUUID());
        return place != null && (place.seat() == DRIVER_SEAT || kind() == 0 && !taxi() && place.seat() == 0);
    }
    public Vec3 passengerLocation(Entity passenger){
        var layout=cabin();var place=places.get(passenger.getUUID());
        int index=Math.max(0,getPassengers().indexOf(passenger));
        if (place != null && place.seat() == DRIVER_SEAT) return VehicleCabin.driverSeat(layout, kind());
        if (ambulance() && passenger instanceof NapoliResident) return layout.seat(3);
        if(place!=null&&place.standing())return new Vec3(0,layout.floor(),place.z());
        // The taxi passenger sits behind the cab driver's cockpit.
        return layout.seat(towTruck() && passenger instanceof NapoliResident ? 0 : taxi()?2:place==null?index:place.seat());
    }

    static boolean serviceDriver(Entity passenger) {
        return passenger instanceof NapoliResident && passenger.entityTags().contains(SERVICE_DRIVER);
    }

    NapoliResident serviceDriver() {
        for (var passenger : getPassengers())
            if (serviceDriver(passenger) && passenger.isAlive()) return (NapoliResident) passenger;
        return null;
    }

    int passengerCount() {
        int count = 0;
        for (var passenger : getPassengers()) {
            if (serviceDriver(passenger) || ambulance() && passenger instanceof NapoliResident npc && AmbulanceCrew.medic(npc)) continue;
            count++;
        }
        return count;
    }

    boolean ensureDriver(ServerLevel city, NapoliResident.Role role, Component name) {
        if (serviceDriver() != null) return true;
        var driver = NapoliResident.create(city, role, blockPosition(), getYRot());
        driver.addTag(SERVICE_DRIVER);
        driver.setNoAi(true);
        driver.setCustomName(name);
        if (!city.addFreshEntity(driver) || !driver.startRiding(this, false, false)) {
            driver.discard();
            return false;
        }
        positionRider(driver);
        return true;
    }

    boolean ensureRouteDriver(ServerLevel city) {
        var name = kind() == 3 ? "Macchinista" : "Conducente";
        return ensureDriver(city, NapoliResident.Role.SHIFT_WORKER, Component.literal(name));
    }

    void discardServiceDrivers() {
        for (var passenger : List.copyOf(getPassengers())) if (serviceDriver(passenger)) passenger.discard();
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose){var layout=entityData==null?VehicleCabin.layout(0):cabin();return EntityDimensions.scalable(layout.width(),layout.height());}
    @Override protected net.minecraft.world.phys.AABB makeBoundingBox(Vec3 at){
        return roadBox(at, getYRot(), entityData == null ? VehicleCabin.layout(0) : cabin());
    }
    static AABB roadBox(Vec3 at, float yaw, int kind) {
        return roadBox(at, yaw, VehicleCabin.layout(kind));
    }
    static AABB roadBox(Vec3 at, float yaw, VehicleCabin.Layout l) {
        double a=Math.toRadians(yaw),s=Math.abs(Math.sin(a)),c=Math.abs(Math.cos(a));
        double x=(c*l.width()+s*l.length())/2,z=(s*l.width()+c*l.length())/2;
        return new net.minecraft.world.phys.AABB(at.x-x,at.y,at.z-z,at.x+x,at.y+l.height(),at.z+z);
    }
    @Override public void setYRot(float yaw){super.setYRot(yaw);if(entityData!=null)setBoundingBox(makeBoundingBox(position()));}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);if(KIND.equals(key)||SERVICE.equals(key))refreshDimensions();
        if(CABIN.equals(key)&&level().isClientSide()){
            if (cabinBuffer == null) cabinBuffer = new HashMap<>();
            var previous = places;
            places = cabinBuffer;
            cabinBuffer = previous;
            places.clear();
            for(String row:entityData.get(CABIN).split(";")){if(row.isEmpty())continue;String[] fields=row.split(",");
                try{if(fields.length==4)places.put(UUID.fromString(fields[0]),new Place(Integer.parseInt(fields[1]),Boolean.parseBoolean(fields[2]),Integer.parseInt(fields[3])/100.0,false));}catch(IllegalArgumentException ignored){}
            }
            for (var rider : getPassengers()) {
                var old = previous.get(rider.getUUID());
                var next = places.get(rider.getUUID());
                if (old!=null && next!=null && (old.seat()!=next.seat() || old.standing()!=next.standing()))
                    boarding.begin(this,rider,false);
            }
        }
    }
    private void syncCabin(){var value=new StringBuilder();for(var p:getPassengers()){var at=places.get(p.getUUID());if(at!=null)value.append(p.getUUID()).append(',').append(at.seat()).append(',').append(at.standing()).append(',').append(Math.round(at.z()*100)).append(';');}entityData.set(CABIN,value.toString());}
    @Override protected void addPassenger(Entity p) {
        super.addPassenger(p);
        if (!serviceDriver(p) || p.distanceToSqr(this)>1) boarding.begin(this,p,true);
        if (level().isClientSide()) return;
        var layout = cabin();
        if (serviceDriver(p)) {
            places.put(p.getUUID(), new Place(DRIVER_SEAT, false, VehicleCabin.driverSeat(layout, kind()).z, false));
            if (boarding()) doorTicks = 35;
        } else {
            int seat = reservesDriverSeat() ? 1 : 0;
            while (seat < layout.seats().size()) {
                int candidate = seat;
                if (places.values().stream().noneMatch(place -> place.seat() == candidate)) break;
                seat++;
            }
            places.put(p.getUUID(), new Place(seat, false, layout.seat(seat).z, false));
            doorTicks = 35;
        }
        syncCabin();
        if (kind() > 0 && p instanceof net.minecraft.server.level.ServerPlayer player)
            player.sendOverlayMessage(Component.literal("Spazio: alzati/siediti · W/S: corridoio · Shift: scendi"));
    }
    @Override protected void removePassenger(Entity p) {
        boolean driverLeft = p == getControllingPassenger();
        super.removePassenger(p);
        boarding.end(p);
        if (driverLeft) setDeltaMovement(getDeltaMovement().multiply(0, 1, 0));
        if (level().isClientSide()) return;
        places.remove(p.getUUID());
        if (!serviceDriver(p)) doorTicks = 35;
        if (isOwner(p)) {
            // Invited NPCs wait for a clear door in CityPassengers.tick.
            for (var other : List.copyOf(getPassengers()))
                if (!(other instanceof NapoliResident npc && CityPassengers.hold(npc))) other.stopRiding();
        }
        if (driverLeft && getFirstPassenger() instanceof Player driver) {
            var old = places.get(driver.getUUID());
            if (old != null && old.seat() != 0) {
                boarding.begin(this,driver,false);
                places.put(driver.getUUID(), new Place(0, false, 0, false));
            }
        }
        syncCabin();
    }
    private void tickCabin(){
        previousDoorProgress=doorProgress;doorProgress=Math.clamp(doorProgress+(entityData.get(DOORS)?.12f:-.12f),0,1);
        if(level().isClientSide())return;
        if(doorTicks>0)doorTicks--;boolean stopped=position().subtract(getPosition(0)).horizontalDistanceSqr()<.0025;
        boolean station=kind()>0 && atPlatform();
        entityData.set(DOORS,stopped&&(doorTicks>0||kind()>0&&station));
        if(kind()==0)return;boolean changed=false;var layout=VehicleCabin.layout(kind());
        for(var entity:getPassengers())if(entity instanceof net.minecraft.server.level.ServerPlayer player){
            var old=places.get(player.getUUID());if(old==null)continue;var input=player.getLastClientInput();boolean stand=old.standing();double z=old.z();int seat=old.seat();
            if(input.jump()&&!old.jump()){
                if(stand){stand=false;double distance=Double.MAX_VALUE;for(int i=0;i<layout.seats().size();i++){int candidate=i;boolean used=places.entrySet().stream().anyMatch(e->!e.getKey().equals(player.getUUID())&&e.getValue().seat()==candidate);double d=Math.abs(layout.seat(i).z-z);if(!used&&d<distance){distance=d;seat=i;}}}
                else for(double offset:new double[]{0,.75,-.75,1.5,-1.5,2.25,-2.25,3,-3,3.75,-3.75}){double candidate=Math.clamp(layout.seat(seat).z+offset,-layout.aisleEnd(),layout.aisleEnd());if(places.entrySet().stream().noneMatch(e->!e.getKey().equals(player.getUUID())&&e.getValue().standing()&&Math.abs(e.getValue().z()-candidate)<.65)){stand=true;z=candidate;break;}}
            }
            if(stand){double step=(input.forward()?1:0)-(input.backward()?1:0);double proposed=Math.clamp(z+step*.1,-layout.aisleEnd(),layout.aisleEnd());
                if(places.entrySet().stream().noneMatch(e->!e.getKey().equals(player.getUUID())&&e.getValue().standing()&&Math.abs(e.getValue().z()-proposed)<.65))z=proposed;
            }
            if (stand!=old.standing() || seat!=old.seat()) boarding.begin(this,player,false);
            var value=new Place(seat,stand,z,input.jump());places.put(player.getUUID(),value);changed|=stand!=old.standing()||seat!=old.seat()||Math.abs(z-old.z())>.001;
        }if(changed)syncCabin();
    }
    public boolean stolenVehicle(){return entityData.get(STOLEN);}
    void setStolenVehicle(boolean value){entityData.set(STOLEN,value);}
    public boolean policeVehicle(){return entityData.get(POLICE);}
    void configurePolice(){entityData.set(POLICE,true);setNoAi(true);getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.2);}
    void configureEscort(UUID owner) {
        entityData.set(POLICE,false);
        serviceKind(2);
        configureTaxi(getUUID(),owner);
    }
    boolean residentOwned(){return entityData.get(CITIZEN);}
    void configureResident(){entityData.set(CITIZEN,true);getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.2);}
    boolean personalCar(){return entityData.get(PERSONAL_OWNER).isPresent();}
    boolean isOwner(Entity driver){return entityData.get(PERSONAL_OWNER).map(EntityReference::getUUID).filter(driver.getUUID()::equals).isPresent();}
    void configurePersonal(UUID owner){entityData.set(PERSONAL_OWNER,Optional.of(EntityReference.of(owner)));setNoAi(false);getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1);}
    private int stop,waypoint;
    static final double PARTENOPE_BUS_SPEED=.14;
    private String lastStop="";
    private long lastStopAt;
    private String networkKey="";
    private java.util.UUID taxiId,taxiOwner;
    java.util.UUID taxiId(){return taxiId;}
    java.util.UUID taxiOwner(){return taxiOwner;}
    void configureTaxi(java.util.UUID id,java.util.UUID owner){
        taxiId=id;taxiOwner=owner;entityData.set(TAXI,true);setNoAi(true);
        getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.2);
    }
    long networkTick;
    CityNetwork.Diversion diversion;
    private BlockPos localRejoin;
    long networkBlockedSince=-1;
    String networkKey(){return networkKey;}
    void configureNetwork(String key,int kind){networkKey=key;networkTick=level().getGameTime();entityData.set(KIND,kind);setNoGravity(true);getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT).setBaseValue(1.2);}
    @Override public boolean shouldBeSaved(){return (VehicleTheft.taken(this)||!PoliceVehicles.managed(this)||PoliceVehicles.saved(this))&&taxiId==null&&networkKey.isEmpty()&&super.shouldBeSaved();}
    @Override public boolean saveAsPassenger(net.minecraft.world.level.storage.ValueOutput out){return (VehicleTheft.taken(this)||!PoliceVehicles.managed(this)||PoliceVehicles.saved(this))&&taxiId==null&&networkKey.isEmpty()&&super.saveAsPassenger(out);}
    int remainingStop(){return stop;}
    boolean atStop(){return stop>0;}
    boolean atPlatform() {
        if (networkKey.isEmpty()) return atStop();
        var parts = networkKey.split("/");
        var line = CityNetwork.line(parts[0]);
        if (line == null) return false;
        var position = CityNetwork.position((ServerLevel)level(), line, Integer.parseInt(parts[1]));
        return !position.stop().isEmpty() && position.point().distanceToSqr(position()) <= 1;
    }
    double distanceToStop(BlockPos target){
        var points=route();Vec3 at=position();double distance=0;int index=Math.floorMod(waypoint,points.size());
        for(int leg=0;leg<=points.size();leg++){var end=points.get(index);boolean vertical=Math.abs(end.x-at.x)<1;double lane=target.getX()<-339?-341:-337;
            if(vertical&&Math.abs(at.x-lane)<2&&target.getZ()>=Math.min(at.z,end.z)&&target.getZ()<=Math.max(at.z,end.z))return distance+Math.abs(target.getZ()-at.z);
            distance+=at.distanceTo(end);at=end;index=(index+1)%points.size();
        }return distance;
    }
    public CityVehicle(EntityType<? extends CityVehicle> type, Level level) {
        super(type, level);
        // Spawn along a block axis until placement or routing supplies the vehicle's heading.
        setYRot(0);
        setYBodyRot(0);
        setYHeadRot(0);
        setNoAi(true);
        setPersistenceRequired();
    }
    public int kind(){return entityData.get(KIND);}
    @Override public boolean isPushable(){return !personalCar()&&!residentOwned()&&!policeVehicle()&&!towTruck()&&super.isPushable();}
    public static AttributeSupplier.Builder attributes(){return createMobAttributes().add(Attributes.MAX_HEALTH,100).add(Attributes.MOVEMENT_SPEED,.16).add(Attributes.FOLLOW_RANGE,48);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(KIND,0);b.define(CITIZEN,false);b.define(POLICE,false);b.define(STOLEN,false);b.define(CABIN,"");b.define(DOORS,false);b.define(TAXI,false);b.define(MECHANICAL,0);b.define(SERVICE,0);b.define(PERSONAL_OWNER,Optional.empty());b.define(WINCH,-1f);}
    @Override protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput out){super.addAdditionalSaveData(out);mechanics.save(out);out.putBoolean("npc_vehicle_stolen",stolenVehicle());out.putBoolean("npc_vehicle_police",policeVehicle());out.putInt("city_kind",kind());out.putInt("city_waypoint",waypoint);out.putInt("city_stop",stop);out.putString("city_last_stop",lastStop);out.putLong("city_last_stop_at",lastStopAt);entityData.get(PERSONAL_OWNER).ifPresent(owner->out.store("personal_car_owner",UUIDUtil.CODEC,owner.getUUID()));if(serviceKind()!=0)out.putInt("city_service",serviceKind());if(towTruck()){out.putBoolean("city_tow_truck",true);out.putFloat("city_winch",winchProgress());}}
    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput in){super.readAdditionalSaveData(in);mechanics.load(in);entityData.set(STOLEN,in.getBooleanOr("npc_vehicle_stolen",false));entityData.set(POLICE,in.getBooleanOr("npc_vehicle_police",false));entityData.set(KIND,Math.clamp(in.getIntOr("city_kind",0),0,3));waypoint=in.getIntOr("city_waypoint",0);stop=in.getIntOr("city_stop",0);lastStop=in.getStringOr("city_last_stop","");lastStopAt=in.getLongOr("city_last_stop_at",0);in.read("personal_car_owner",UUIDUtil.CODEC).ifPresent(this::configurePersonal);serviceKind(in.getIntOr("city_service",in.getBooleanOr("city_tow_truck",false)?3:0));if(towTruck())winchProgress(in.getFloatOr("city_winch",-1));}
    private List<Vec3> route(){
        if(kind()==2)return List.of(new Vec3(-345,64,-185),new Vec3(-345,64,190));
        return List.of(new Vec3(-341,64,-184),new Vec3(-341,64,199),new Vec3(-337,64,199),new Vec3(-337,64,-184));
    }
    private boolean reservesDriverSeat() {
        return kind() == 0 && !personalCar() && !stolenVehicle() && !residentOwned() && !policeVehicle() && !towTruck();
    }
    @Override public void tick(){
        super.tick();tickCabin();mechanics.tick();if(level().isClientSide()||!(level() instanceof ServerLevel city))return;
        if(ParadeCustody.patrol(this)){ParadeCustody.removeUnassignedPatrol(city,this);return;}
        if(towTruck()){RoadsideMechanic.tickTruck(this,city);return;}
        if(RoadsideMechanic.onFlatbed(this))return;
        if(personalCar())return;
        if(VehicleTheft.tick(this,city))return;
        if(PoliceVehicles.drive(this,city))return;
        if(CityMobility.drive(this,city))return;
        if(PhoneServices.tickTaxi(this,city))return;
        if(!networkKey.isEmpty()){CityNetwork.drive(this,city);return;}
        if(city.dimension()!=NapoliMap.LEVEL||city.players().stream().noneMatch(p->p.distanceToSqr(this)<112*112)
                ||!ensureRouteDriver(city)){RoadDriving.stop(this);return;}
        if(stop>0){if(stop>1 || !boarding())stop--;RoadDriving.stop(this);return;}
        if (kind()>0 && localRejoin==null && serveLocalStop(city,.14)) return;
        if(kind()>0&&CityEvents.active(city)&&CityEvents.event(NapoliBroadcast.day(city))==CityEvents.Event.STRIKE)return;
        var target=route().get(Math.floorMod(waypoint,route().size()));
        if (kind() == 0) {
            if (RoadDriving.advance(this, city, BlockPos.containing(target), .27 * mechanics.speedFactor(), .65) == RoadDriving.Result.ARRIVED) {
                waypoint++;
                stop = 5;
            } else retireIfBlocked(city);
            return;
        }
        var difference=target.subtract(position()).multiply(1,0,1);
        if(localRejoin==null && difference.length()<.35){waypoint++;stop=80;setDeltaMovement(Vec3.ZERO);return;}
        var motion=difference.normalize().scale(PARTENOPE_BUS_SPEED*(city.isRaining()?.8:1));
        var direction = difference.normalize();
        if (kind()==1 && localRejoin==null && difference.length()>16 && CityTransit.STOPS.stream()
                .noneMatch(z -> (z-getZ())*direction.z>0 && Math.abs(z-getZ())<16)
                && EmergencyTraffic.giveWay(city,this,PARTENOPE_BUS_SPEED)) {
            localRejoin=BlockPos.containing(target.subtract(difference).add(direction.scale(15)));
            return;
        }
        if (kind()==1 && (localRejoin!=null || RoadDriving.closedAhead(city,this,direction.scale(Math.min(6,difference.length()))))) {
            if (localRejoin==null) {
                double distance=Math.min(22,difference.length());
                if (Math.abs(direction.z)>.99) for (int z:CityTransit.STOPS) {
                    double ahead=(z-getZ())/direction.z;
                    if (ahead>.15 && ahead<distance) distance=ahead;
                }
                localRejoin=BlockPos.containing(position().add(direction.scale(distance)));
            }
            if (RoadDriving.advance(this,city,localRejoin,PARTENOPE_BUS_SPEED,.24)==RoadDriving.Result.ARRIVED) {
                localRejoin=null;
                serveLocalStop(city,.8);
            } else retireIfBlocked(city);
            return;
        }
        RoadTraffic.signal(this, direction, city.getGameTime());
        var pedestrians = RoadTraffic.watchPedestrians(city, this, direction, 4, motion.horizontalDistance());
        float yaw = (float)Math.toDegrees(Math.atan2(-motion.x,motion.z));
        if(!city.hasChunkAt(BlockPos.containing(position().add(motion.scale(20))))
                || pedestrians.gap() < .75 + motion.horizontalDistance() * 2
                || RoadTraffic.crossing(city, this, direction) != RoadTraffic.Crossing.CLEAR
                || !RoadTraffic.clearStep(city, this, getBoundingBox(), roadBox(position().add(motion), yaw, kind()), .07)){
            RoadDriving.stop(this);
            retireIfBlocked(city);
            return;
        }
        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
        setDeltaMovement(motion);move(MoverType.SELF,motion);setDeltaMovement(Vec3.ZERO);
    }
    private boolean serveLocalStop(ServerLevel city,double tolerance) {
        for (int z:CityTransit.STOPS) if (Math.abs(getZ()-z)<tolerance) {
            String key=(kind()==1 ? (getX()<-339 ? -341 : -337) : getBlockX())+"/"+z;
            if (key.equals(lastStop) && city.getGameTime()-lastStopAt<=1200) return false;
            lastStop=key;
            lastStopAt=city.getGameTime();
            stop=80;
            RoadDriving.stop(this);
            return true;
        }
        return false;
    }

    @Override protected boolean canAddPassenger(Entity passenger){
        if(ParadeCustody.patrol(this))return ParadeCustody.mayBoard(this,passenger);
        if(towTruck())return RoadsideMechanic.mayBoard(this,passenger);
        if(RoadsideMechanic.onFlatbed(this))return false;
        if(!level().isClientSide()&&CityPassengers.mayBoard(this,passenger))return true;
        if(personalCar())return passenger instanceof Player&&(isOwner(passenger)&&getPassengers().isEmpty()
                || getControllingPassenger()!=null&&getPassengers().size()<cabin().seats().size());
        if(VehicleTheft.taken(this))return passenger instanceof Player&&getPassengers().size()<cabin().seats().size();
        if(PoliceVehicles.managed(this))return getPassengers().isEmpty()&&PoliceVehicles.mayBoard(this,passenger);
        if(CityMobility.managed(this))return getPassengers().isEmpty()&&CityMobility.mayBoard(this,passenger);
        if(serviceDriver(passenger))return serviceDriver()==null;
        if(taxiId!=null)return passenger.getUUID().equals(taxiOwner)&&passengerCount()==0;
        return passengerCount()<cabin().seats().size()-(reservesDriverSeat()?1:0);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
        if(ParadeCustody.patrol(this))return InteractionResult.FAIL;
        if(towTruck()||RoadsideMechanic.onFlatbed(this))return InteractionResult.FAIL;
        var repaired=VehicleMechanics.repair(p,this,hand);if(repaired!=InteractionResult.PASS)return repaired;
        if(personalCar())return interactPersonal(p,hand);
        if(VehicleTheft.eligible(this))return VehicleTheft.interact(p,this,hand);
        if(hand!=InteractionHand.MAIN_HAND||p.isShiftKeyDown())return InteractionResult.PASS;
        if(CityMobility.managed(this)||PoliceVehicles.managed(this))return InteractionResult.PASS;
        if(taxiId!=null){if(p instanceof net.minecraft.server.level.ServerPlayer sp)PhoneServices.boardTaxi(sp,this);return InteractionResult.SUCCESS;}
        if(!networkKey.isEmpty()){if(p instanceof net.minecraft.server.level.ServerPlayer sp)CityNetwork.lineMenu(sp,networkKey.split("/")[0]);return InteractionResult.SUCCESS;}
        if(!level().isClientSide()&&canAddPassenger(p)&&p.startRiding(this)){
            stop=60;if(p instanceof net.minecraft.server.level.ServerPlayer sp)NapoliNotice.show(sp, Component.literal("Trasporto urbano automatico. Shift per scendere."));
        }
        return InteractionResult.SUCCESS;
    }
    private InteractionResult interactPersonal(Player player,InteractionHand hand){
        if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.PASS;
        if(level().isClientSide())return InteractionResult.SUCCESS;
        if(!(player instanceof net.minecraft.server.level.ServerPlayer server)||!CarItem.canUse(server))return InteractionResult.FAIL;
        if(player.isSecondaryUseActive())return CarItem.pack(server,this)?InteractionResult.SUCCESS:InteractionResult.FAIL;
        if(player.startRiding(this))return InteractionResult.SUCCESS;
        if(!isOwner(player)&&getControllingPassenger()==null)server.sendOverlayMessage(CityText.t("car.owner_only"));
        return InteractionResult.FAIL;
    }
    @Override public LivingEntity getControllingPassenger(){return getFirstPassenger() instanceof Player p&&(stolenVehicle()||isOwner(p))?p:null;}
    @Override protected void tickRidden(Player driver,Vec3 input){super.tickRidden(driver,input);setRot(driver.getYRot(),driver.getXRot()*.25f);yRotO=yBodyRot=yHeadRot=getYRot();}
    @Override protected Vec3 getRiddenInput(Player driver,Vec3 input){return mechanics.disabled()?Vec3.ZERO:new Vec3(0,0,driver.zza<0?driver.zza*.3:driver.zza);}
    @Override protected float getRiddenSpeed(Player driver){return .52f*mechanics.speedFactor();}
    @Override protected void positionRider(Entity p,Entity.MoveFunction move){
        if(towTruck()&&VehicleMechanics.supported(p)){
            var at=RoadsideMechanic.rampPosition(this,winchProgress());
            move.accept(p,at.x,at.y,at.z);
            p.setYRot(net.minecraft.util.Mth.approachDegrees(p.getYRot(),getYRot(),12));
            if(p instanceof LivingEntity living){living.setYBodyRot(p.getYRot());living.setYHeadRot(p.getYRot());}
            return;
        }
        var seat = boarding.at(this,p,passengerLocation(p));
        var at=VehicleCabin.world(position(),getYRot(),seat);move.accept(p,at.x,at.y,at.z);if(p instanceof NapoliResident npc){npc.setYBodyRot(getYRot());npc.setYHeadRot(getYRot());}
    }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity p){
        if(towTruck()&&VehicleMechanics.supported(p))return p.position();
        var at = VehicleAccess.dismount(this,p);
        return at != null ? at : super.getDismountLocationForPassenger(p);
    }
    static void register(){
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(server.getTickCount()%200!=0)return;var city=server.getLevel(NapoliMap.LEVEL);if(city==null||city.players().isEmpty())return;
            for(int slot=0;slot<TRAFFIC_IDS.size();slot++){
                int kind=slot<3?slot:0;
                var id=TRAFFIC_IDS.get(slot);
                if(slot>=3&&!CityAtmosphere.rush(NapoliBroadcast.time(city))){
                    if(city.getEntity(id) instanceof CityVehicle parked&&parked.passengerCount()==0&&!VehicleTheft.taken(parked))
                        parked.retireTraffic(city, slot);
                    continue;
                }
                var start=new BlockPos(kind==2?-345:kind==1?-337:-341,64,slot>=3?slot==3?-80:40:kind==0?-170:kind==1?-50:130);
                if(!city.hasChunkAt(start)||city.players().stream().noneMatch(p->start.distToCenterSqr(p.position())<96*96)||city.getEntity(id)!=null)continue;
                // Chunk ownership prevents respawning an already persisted but unloaded route vehicle.
                var marker=city.getAttachedOrElse(SPAWNED,java.util.Set.of());if(marker.contains(slot))continue;
                var heading = kind == 1 ? Direction.NORTH : Direction.SOUTH;
                var point = Vec3.atBottomCenterOf(start);
                var layout = VehicleCabin.layout(kind);
                if (!RoadTraffic.canJoin(city, point, heading, layout)) continue;
                var v=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);if(v==null)continue;
                v.setUUID(id);v.entityData.set(KIND,kind);v.waypoint=kind==1?3:1;v.snapTo(point.x,point.y,point.z,heading.toYRot(),0);
                v.setCustomName(Component.literal(kind==0?"Auto di quartiere":kind==1?"Bus · Linea Partenope":"Tram · Rione Partenope"));
                if (!city.noCollision(v) || !city.getEntities(v, v.getBoundingBox(), RoadTraffic::obstacle).isEmpty()) continue;
                if(!city.addFreshEntity(v))continue;
                if(!v.ensureRouteDriver(city)){v.discard();continue;}
                var updated=new java.util.HashSet<>(marker);updated.add(slot);city.setAttached(SPAWNED,java.util.Set.copyOf(updated));
            }
        });
    }

    private void retireIfBlocked(ServerLevel city) {
        if(passengerCount()!=0||!RoadTraffic.gridlocked(this,city.getGameTime()))return;
        int slot=TRAFFIC_IDS.indexOf(getUUID());
        if(slot>=0)retireTraffic(city,slot);
    }

    private void retireTraffic(ServerLevel city, int slot) {
        discardServiceDrivers();
        discard();
        var updated = new HashSet<>(city.getAttachedOrElse(SPAWNED, Set.of()));
        updated.remove(slot);
        city.setAttached(SPAWNED, Set.copyOf(updated));
    }

    private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<java.util.Set<Integer>> SPAWNED=
            net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.<java.util.Set<Integer>>builder()
                    .persistent(com.mojang.serialization.Codec.INT.listOf().xmap(java.util.Set::copyOf,List::copyOf)).buildAndRegister(Napuli.id("city_vehicles_spawned"));
}
