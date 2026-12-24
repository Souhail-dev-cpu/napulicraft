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
public final class CityVehicle extends PathfinderMob implements RadioVehicle {
    @Override public boolean isAttackable() { return false; }
    @Override public boolean canBeHitByProjectile() { return false; }
    @Override public boolean hurtServer(ServerLevel city, net.minecraft.world.damagesource.DamageSource source, float amount) {
        return (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.getEntity() == null && !source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE))
                && super.hurtServer(city, source, amount);
    }
    static final String SERVICE_DRIVER = "napuli_service_driver";
    private static final int DRIVER_SEAT = -1;
    private static final String ROAMING = "napuli_traffic";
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
    private static final EntityDataAccessor<Integer> STATION = SynchedEntityData.defineId(CityVehicle.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> TALK_CUE = SynchedEntityData.defineId(CityVehicle.class, EntityDataSerializers.LONG);
    private final RadioTalk.Round talkRound = new RadioTalk.Round();
    private int rememberedStation = Radio.OFF;
    @Override public int station() { return entityData.get(STATION); }
    @Override public long talkCue() { return entityData.get(TALK_CUE); }
    @Override public void nextTalkCall() { entityData.set(TALK_CUE, RadioTalk.cue(level().getGameTime(), talkRound.next(getRandom()))); }
    @Override public void setStation(int station) {
        int previous = station();
        entityData.set(STATION, station);
        if (level().isClientSide() || station == previous) return;
        if (station == Radio.TALK) nextTalkCall();
        else entityData.set(TALK_CUE, (long) RadioTalk.NO_CALL);
    }
    /** the driver of an ordinary car; in a taxi the passenger asks and the driver changes the station */
    @Override public boolean tunes(Entity who) {
        if (!(who instanceof Player) || kind() != 0 || policeVehicle() || serviceKind() != 0) return false;
        return getControllingPassenger() == who || taxi() && hasPassenger(who);
    }
    @Override public boolean closed() { return true; }
    /** the car remembers the station: it comes back when the driver does, and goes silent when nobody is there to hear it */
    private void radio(Entity moved, boolean boarded) {
        if (boarded) {
            if (tunes(moved) && !radioOn() && rememberedStation != Radio.OFF) setStation(rememberedStation);
        } else if (radioOn() && getPassengers().stream().noneMatch(this::tunes)) {
            rememberedStation = station();
            setStation(Radio.OFF);
        }
    }
    int rememberedStation() { return rememberedStation; }
    void tune(int station) { rememberedStation = station; setStation(station); }
    private final VehicleMechanics mechanics=new VehicleMechanics(this);
    public VehicleMechanics mechanics(){return mechanics;}
    /** how the body lies on the slope of the street: the four wheels on the ground */
    public RealSlope.Lean lean(Vec3 at,float yaw) {
        var l = cabin();
        double width = l.width()/2-.07, length = l.length()/2-(kind()==0?.85:1.6);
        if (kind()==0 && !RealSlope.here(level())) return RoadContact.lean(level(),at,yaw,width,length);
        return RealSlope.lean(level(),at,yaw,width,length);
    }
    @Override public BlockPos blockPosition(){return RealSlope.feet(this,super.blockPosition());}
    int mechanicalFlags(){return entityData.get(MECHANICAL);}
    void setMechanicalFlags(int flags){entityData.set(MECHANICAL,flags);}
    @Override public void move(MoverType type,Vec3 requested) {
        var before = position();
        var motion = mechanics == null ? requested : mechanics.limitMotion(requested);
        if (mechanics != null && !noPhysics && compactBody() && (type==MoverType.SELF || type==MoverType.PLAYER)
                && motion.horizontalDistanceSqr()>.00001 && motion.horizontalDistanceSqr()<=1
                && RoadContact.bumperBlocked(this,motion)) motion = new Vec3(0,motion.y,0);
        boolean driving = mechanics != null && !noPhysics && kind()==0 && onGround() && !RealSlope.here(level())
                && (type==MoverType.SELF || type==MoverType.PLAYER) && motion.y<=0 && motion.y>=-.2
                && motion.horizontalDistanceSqr()>.00001 && motion.horizontalDistanceSqr()<=1;
        double rise = driving ? RoadContact.rise(this,motion) : 0;
        if (rise > 0) {
            // Move vertically first. Otherwise a simultaneous downhill Y
            // input can clip one axis against the next diagonal slab.
            super.move(type,new Vec3(0,rise,0));
            super.move(type,new Vec3(motion.x,0,motion.z));
            super.move(type,new Vec3(0,-.001,0));
        } else super.move(type,motion);
        if (driving && getY()<=before.y) {
            // Settle onto the next slab immediately, so the tyres can take the
            // following step without an airborne tick. Respect other collisions.
            double drop = getY()-RoadContact.support(level(),getBoundingBox());
            if (drop>.001 && drop<=1.50001) super.move(type,new Vec3(0,-drop-.001,0));
        }
        var actual = position().subtract(before);
        if (mechanics!=null && type==MoverType.PLAYER && !level().isClientSide()) mechanics.step(actual.horizontalDistance());
        if (mechanics!=null) mechanics.moved(requested,actual);
    }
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
        // The enclosing box of a rotated 4.6 m car is almost five metres
        // wide in a bend. Use the central body and test each end separately.
        if (compactBody()) return getDimensions(getPose()).makeBoundingBox(at);
        return roadBox(at, getYRot(), entityData == null ? VehicleCabin.layout(0) : cabin());
    }
    boolean compactBody() {
        return entityData != null && kind()==0 && serviceKind()==0 && (personalCar() || getControllingPassenger() instanceof Player)
                && !RealSlope.here(level());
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
        radio(p, true);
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
        radio(p, false);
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
    java.util.UUID personalOwner(){return entityData.get(PERSONAL_OWNER).map(EntityReference::getUUID).orElse(null);}
    boolean isOwner(Entity driver){return entityData.get(PERSONAL_OWNER).map(EntityReference::getUUID).filter(driver.getUUID()::equals).isPresent();}
    void configurePersonal(UUID owner){entityData.set(PERSONAL_OWNER,Optional.of(EntityReference.of(owner)));setNoAi(false);getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1);}
    private int stop;
    private BlockPos errand;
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
    long networkBlockedSince=-1;
    String networkKey(){return networkKey;}
    void configureNetwork(String key,int kind){networkKey=key;networkTick=level().getGameTime();entityData.set(KIND,kind);setNoGravity(true);getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.STEP_HEIGHT).setBaseValue(1.2);}
    @Override public boolean shouldBeSaved(){return (!roaming()||VehicleTheft.taken(this))&&(VehicleTheft.taken(this)||!PoliceVehicles.managed(this)||PoliceVehicles.saved(this))&&taxiId==null&&networkKey.isEmpty()&&super.shouldBeSaved();}
    @Override public boolean saveAsPassenger(net.minecraft.world.level.storage.ValueOutput out){return (!roaming()||VehicleTheft.taken(this))&&(VehicleTheft.taken(this)||!PoliceVehicles.managed(this)||PoliceVehicles.saved(this))&&taxiId==null&&networkKey.isEmpty()&&super.saveAsPassenger(out);}
    int remainingStop(){return stop;}
    boolean atStop(){return stop>0;}
    boolean roaming(){return entityTags().contains(ROAMING);}
    boolean atPlatform() {
        if (networkKey.isEmpty()) return atStop();
        var parts = networkKey.split("/");
        var line = CityNetwork.line(parts[0]);
        if (line == null) return false;
        var position = CityNetwork.position((ServerLevel)level(), line, Integer.parseInt(parts[1]));
        return !position.stop().isEmpty() && position.point().distanceToSqr(position()) <= 1;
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
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(KIND,0);b.define(CITIZEN,false);b.define(POLICE,false);b.define(STOLEN,false);b.define(CABIN,"");b.define(DOORS,false);b.define(TAXI,false);b.define(MECHANICAL,0);b.define(SERVICE,0);b.define(PERSONAL_OWNER,Optional.empty());b.define(WINCH,-1f);b.define(STATION,Radio.OFF);b.define(TALK_CUE,(long)RadioTalk.NO_CALL);}
    @Override protected void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput out){super.addAdditionalSaveData(out);mechanics.save(out);out.putBoolean("npc_vehicle_stolen",stolenVehicle());out.putBoolean("npc_vehicle_police",policeVehicle());out.putInt("city_kind",kind());out.putInt("city_stop",stop);out.putInt("napuli_station",radioOn()?station():rememberedStation);entityData.get(PERSONAL_OWNER).ifPresent(owner->out.store("personal_car_owner",UUIDUtil.CODEC,owner.getUUID()));if(serviceKind()!=0)out.putInt("city_service",serviceKind());if(towTruck()){out.putBoolean("city_tow_truck",true);out.putFloat("city_winch",winchProgress());}}
    @Override protected void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput in){super.readAdditionalSaveData(in);mechanics.load(in);entityData.set(STOLEN,in.getBooleanOr("npc_vehicle_stolen",false));entityData.set(POLICE,in.getBooleanOr("npc_vehicle_police",false));entityData.set(KIND,Math.clamp(in.getIntOr("city_kind",0),0,3));stop=in.getIntOr("city_stop",0);rememberedStation=in.getIntOr("napuli_station",Radio.OFF);in.read("personal_car_owner",UUIDUtil.CODEC).ifPresent(this::configurePersonal);serviceKind(in.getIntOr("city_service",in.getBooleanOr("city_tow_truck",false)?3:0));if(towTruck())winchProgress(in.getFloatOr("city_winch",-1));}
    private boolean reservesDriverSeat() {
        return kind() == 0 && !personalCar() && !stolenVehicle() && !residentOwned() && !policeVehicle() && !towTruck();
    }
    @Override public void tick(){
        super.tick();tickCabin();mechanics.tick();
        if (!level().isClientSide() && station() == Radio.TALK && RadioTalk.Round.over(talkCue(), level().getGameTime())) nextTalkCall();
        if(level().isClientSide()||!(level() instanceof ServerLevel city))return;
        if(ParadeCustody.patrol(this)){if (!ServiceReturn.tick(this,city)) ParadeCustody.removeUnassignedPatrol(city,this);return;}
        if(entityTags().contains(PumpCustomer.TAG))return;
        if(towTruck()){RoadsideMechanic.tickTruck(this,city);return;}
        if(RoadsideMechanic.onFlatbed(this))return;
        if(personalCar()){MyVehicles.observe(this);return;}
        if(VehicleTheft.tick(this,city))return;
        if(PoliceVehicles.drive(this,city))return;
        if(CityMobility.drive(this,city))return;
        if(PhoneServices.tickTaxi(this,city))return;
        if(!networkKey.isEmpty()){CityNetwork.drive(this,city);return;}
        if(city.dimension()!=NapoliMap.LEVEL){RoadDriving.stop(this);return;}
        if(city.players().stream().noneMatch(p->p.distanceToSqr(this)<ROAM*ROAM)){if(roaming()&&passengerCount()==0)retireTraffic();else RoadDriving.stop(this);return;}
        if(!ensureRouteDriver(city)){RoadDriving.stop(this);return;}
        if(stop>0){if(stop>1||!boarding())stop--;RoadDriving.stop(this);return;}
        if(kind()!=0)return;
        if(errand==null)errand=errand();
        if(RoadDriving.advance(this,city,errand,(CityAtmosphere.rush(NapoliBroadcast.time(city))?.3:.36)*mechanics.speedFactor(),3)==RoadDriving.Result.ARRIVED)errand=null;
        else if(passengerCount()==0&&RoadTraffic.gridlocked(this,city.getGameTime()))retireTraffic();
    }
    /** somewhere else in town, a few hundred metres on */
    private BlockPos errand(){
        double angle=getYRot()*Math.PI/180+(random.nextDouble()-.5)*2.4,far=250+random.nextInt(350);
        return CityRoutes.nearestRoad(BlockPos.containing(getX()-Math.sin(angle)*far,getY(),getZ()+Math.cos(angle)*far)).position();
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
        if (hand==InteractionHand.MAIN_HAND && p.isShiftKeyDown() && p.getMainHandItem().isEmpty()
                && getFirstPassenger() instanceof NapoliResident driver) {
            if (p instanceof net.minecraft.server.level.ServerPlayer visitor) CityConversation.open(visitor,driver);
            return InteractionResult.SUCCESS;
        }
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
    @Override protected float getRiddenSpeed(Player driver){return .52f*mechanics.speedFactor()*(hasAttached(Patente.SCHOOL)?.68f:1);}
    @Override protected void positionRider(Entity p,Entity.MoveFunction move){
        if(towTruck()&&VehicleMechanics.supported(p)){
            var at=RoadsideMechanic.rampPosition(this,winchProgress());
            move.accept(p,at.x,at.y,at.z);
            p.setYRot(net.minecraft.util.Mth.approachDegrees(p.getYRot(),getYRot(),12));
            if(p instanceof LivingEntity living){living.setYBodyRot(p.getYRot());living.setYHeadRot(p.getYRot());}
            return;
        }
        var seat = boarding.at(this,p,passengerLocation(p));
        var at=VehicleCabin.world(position(),getYRot(),lean(position(),getYRot()).apply(seat));move.accept(p,at.x,at.y,at.z);if(p instanceof NapoliResident npc){npc.setYBodyRot(getYRot());npc.setYHeadRot(getYRot());}
    }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity p){
        if(towTruck()&&VehicleMechanics.supported(p))return p.position();
        var at = VehicleAccess.dismount(this,p);
        return at != null ? at : super.getDismountLocationForPassenger(p);
    }
    static void register(){
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(server.getTickCount()%60!=0)return;
            var city=server.getLevel(NapoliMap.LEVEL);
            if(city==null)return;
            long time=NapoliBroadcast.time(city);
            int wanted=CityAtmosphere.rush(time)?6:time>15000||time<500?2:4;
            for(var player:city.players()){
                if(player.isSpectator()||player.getY()<RealNaplesGenerator.SEA-4)continue;
                int near=0;
                for(var entity:CityEntities.vehicles(city))if(entity instanceof CityVehicle car&&car.roaming()&&car.distanceToSqr(player)<ROAM*ROAM)near++;
                if(near<wanted)join(city,player);
            }
        });
    }
    private static final int ROAM=120;

    /** a car turns up in one of the streets around the player, out of sight or far enough away */
    private static void join(ServerLevel city,net.minecraft.server.level.ServerPlayer player){
        var nodes=CityRoutes.roads(player.blockPosition(),88);
        if(nodes.isEmpty())return;
        for(int attempt=0;attempt<8;attempt++){
            var node=nodes.get(city.getRandom().nextInt(nodes.size()));
            var ways=CityRoutes.neighbours(node);
            if(node.clear()<2.2||ways.isEmpty())continue;
            var at=node.position();
            double away=Math.sqrt(at.distSqr(player.blockPosition()));
            if(away<34||!city.hasChunkAt(at)||!city.isPositionEntityTicking(at)||away<64&&!ResidentArrival.unobserved(city,at))continue;
            var next=ways.get(city.getRandom().nextInt(ways.size()));
            var point=CityNetwork.lanes(1.7,1.2,List.of(node,next)).getFirst();
            double ground=LaneDriving.surface(city,point.x,point.z,point.y);
            float yaw=(float)Math.toDegrees(Math.atan2(node.x()-next.x(),next.z()-node.z()));
            if(Double.isNaN(ground)||!RoadTraffic.canJoin(city,new Vec3(point.x,ground,point.z),Direction.fromYRot(yaw),VehicleCabin.layout(0)))continue;
            var car=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            if(car==null)return;
            car.addTag(ROAMING);
            car.snapTo(point.x,ground,point.z,yaw,0);
            car.setCustomName(Component.literal("Auto di quartiere"));
            if(!LaneDriving.bodyFits(city,car,car.position(),Vec3.directionFromRotation(0,yaw),ground)||!city.addFreshEntity(car))continue;
            if(!car.ensureRouteDriver(city)){car.discard();continue;}
            return;
        }
    }

    private void retireTraffic(){discardServiceDrivers();discard();}
}
