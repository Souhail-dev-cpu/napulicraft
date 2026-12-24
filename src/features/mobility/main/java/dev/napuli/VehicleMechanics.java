package dev.napuli;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.Shapes;

/** Server-authoritative condition, controls and collision energy; clients only request horn/light actions. */
public final class VehicleMechanics {
    private static final SoundEvent SIREN = sound("vehicle.siren");
    public static final SoundEvent CAR_ENGINE=sound("vehicle.car_engine"),BIKE_ENGINE=sound("vehicle.bike_engine"),CAR_HORN=sound("vehicle.car_horn"),BIKE_HORN=sound("vehicle.bike_horn"),CRASH=sound("vehicle.crash");
    private static final AttachmentType<Map<String,Float>> CONDITION=AttachmentRegistry.<Map<String,Float>>builder().persistent(Codec.unboundedMap(Codec.STRING,Codec.floatRange(.05f,1f))).buildAndRegister(Napuli.id("vehicle_condition"));
    public record Control(int action) implements CustomPacketPayload {
        public static final Type<Control> TYPE=new Type<>(Napuli.id("vehicle_control"));
        public static final StreamCodec<ByteBuf,Control> CODEC=ByteBufCodecs.VAR_INT.map(Control::new,Control::action);
        @Override public Type<Control> type(){return TYPE;}
    }
    private final Mob vehicle;
    private Vec3 previousPosition,previousMotion=Vec3.ZERO;
    private long lastCrash=Long.MIN_VALUE/2,lastHorn=Long.MIN_VALUE/2,lastLights=Long.MIN_VALUE/2;
    private int lightMode;
    private float observedCondition=1;
    private float fuel=1;
    // the last steps of the driver: one packet is one tick on his side, however late it arrives
    private final double[] pace=new double[5];private int steps;private long lastStep;
    private long locateUntil;
    public VehicleMechanics(Mob vehicle){this.vehicle=vehicle;}
    private static SoundEvent sound(String key){return net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT,Napuli.id(key),SoundEvent.createVariableRangeEvent(Napuli.id(key)));}
    public static VehicleMechanics of(Entity e){return e instanceof CityVehicle car?car.mechanics():e instanceof Motorino bike?bike.mechanics():null;}
    public static boolean supported(Entity e){return e instanceof CityVehicle c&&c.kind()==0||e instanceof Motorino m&&!m.inParade();}
    public float condition(){return vehicle.getMaxHealth()==0?1:Math.clamp(vehicle.getHealth()/vehicle.getMaxHealth(),0,1);}
    public boolean disabled(){return condition()<=.1001f;}
    boolean stationary(){return previousMotion.horizontalDistanceSqr()<=.05*.05&&vehicle.getDeltaMovement().horizontalDistanceSqr()<=.05*.05;}
    public float speedFactor(){return disabled()?0:(.35f+.65f*condition())*(dry()?Fuel.DRY_SPEED:1);}
    /** 0 to 1; vehicles that do not care about petrol are always full */
    public float fuel(){int shown=flags()>>8&255;return vehicle.level().isClientSide()?shown==0?1:(shown-1)/100f:fuel;}
    void fuel(float value){fuel=Math.clamp(value,0,1);}
    public boolean gauge(){return (flags()>>8&255)!=0;}
    private boolean dry(){return (flags()>>8&255)==1;}
    /** km/h over the last ticks, the way the dashboard shows it */
    /** km/h, the same number the driver reads on the dashboard: the middle one of his last five steps */
    int speed(){
        if(steps<pace.length||vehicle.level().getGameTime()-lastStep>10)return 0;
        double[] sorted=pace.clone();java.util.Arrays.sort(sorted);
        return (int)Math.round(sorted[pace.length/2]*72);
    }
    void step(double metres){pace[steps++%pace.length]=metres;if(steps>1000000)steps=pace.length;lastStep=vehicle.level().getGameTime();}
    /** two beeps and the lights, as with the key */
    void locate(){if(!(vehicle.level() instanceof ServerLevel city))return;locateUntil=city.getGameTime()+34;soundHorn(4,1.6f,1.3f);}
    public boolean engineRunning(){return (flags()&2)!=0;}
    public boolean headlights(){return (flags()&1)!=0;}
    private long sirenUntil, nextTone;
    public boolean siren() { return (flags() & 4) != 0; }
    void respond(ServerLevel city, long now) {
        if (disabled() || VehicleTheft.taken(vehicle)) return;
        sirenUntil = now+2;
        if (!siren()) flags(flags() | 4);
        if (now < nextTone) return;
        nextTone = now+16;
        CityEffects.sound(city,null,vehicle.getX(),vehicle.getY()+1,vehicle.getZ(),SIREN,SoundSource.HOSTILE,1.3f,1);
    }
    private int flags(){return vehicle instanceof CityVehicle c?c.mechanicalFlags():((Motorino)vehicle).mechanicalFlags();}
    private void flags(int value){if(vehicle instanceof CityVehicle c)c.setMechanicalFlags(value);else ((Motorino)vehicle).setMechanicalFlags(value);}
    public void save(net.minecraft.world.level.storage.ValueOutput out){out.putInt("vehicle_lights_mode",lightMode);out.putFloat("vehicle_fuel",fuel);}
    public void load(net.minecraft.world.level.storage.ValueInput in){lightMode=Math.clamp(in.getIntOr("vehicle_lights_mode",0),0,2);fuel=Math.clamp(in.getFloatOr("vehicle_fuel",1),0,1);}
    public void tick(){
        if(!(vehicle.level() instanceof ServerLevel city)||!supported(vehicle))return;
        if(!vehicle.isAlive()){flags(0);return;}
        Vec3 current=vehicle.position(),motion=previousPosition==null?Vec3.ZERO:current.subtract(previousPosition);previousPosition=current;
        if(motion.length()>2){previousMotion=Vec3.ZERO;return;}
        if(previousMotion.horizontalDistance()>.24&&motion.horizontalDistance()<previousMotion.horizontalDistance()*.35){
            Vec3 probe=previousMotion.multiply(1,0,1).normalize().scale(.09);
            var box=vehicle.getBoundingBox().move(probe).deflate(.015,.03,.015);
            if(RealSlope.blocked(city,vehicle,box)){if(!LaneDriving.guided(vehicle))impact(previousMotion.horizontalDistance());}
            else for(var other:city.getEntities(vehicle,box,e->supported(e)&&!e.isPassengerOfSameVehicle(vehicle)&&e.isAlive())){impact(previousMotion.horizontalDistance());var m=of(other);if(m!=null)m.impact(previousMotion.horizontalDistance()*.8);break;}
        }
        previousMotion=motion;
        boolean thirsty=Fuel.uses(vehicle);
        if(thirsty&&vehicle.getControllingPassenger() instanceof ServerPlayer driver&&!driver.isCreative()&&motion.horizontalDistanceSqr()>.0004){
            float before=fuel;fuel=Fuel.after(vehicle,fuel,motion.horizontalDistance());Fuel.drive(driver,vehicle,before,fuel);
        }
        boolean running=!disabled()&&(vehicle.isVehicle()||motion.horizontalDistanceSqr()>.0004);
        long time=NapoliBroadcast.time(city);boolean dark=time>=12500&&time<=23500||city.isRaining();
        boolean lights=condition()>.15f&&(lightMode==1||lightMode==0&&running&&dark);
        boolean responding=city.getGameTime()<sirenUntil && !disabled() && !VehicleTheft.taken(vehicle);
        if(city.getGameTime()<locateUntil){lights=condition()>.15f&&(locateUntil-city.getGameTime())/5%2==0;if(locateUntil-city.getGameTime()==22)soundHorn(4,1.6f,1.3f);}
        flags((lights?1:0)|(running?2:0)|(responding?4:0)|(thirsty?1+(fuel<=0?0:Math.max(1,Math.round(fuel*100)))<<8:0));
        if(condition()<.35f&&vehicle.tickCount%12==0)city.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE,vehicle.getX(),vehicle.getY()+.9,vehicle.getZ(),2,.12,.1,.12,.02);
        if(vehicle.tickCount%20==0&&Math.abs(observedCondition-condition())>.001){remember();observedCondition=condition();}
    }
    /** Restrict driven cars against other physical vehicles; transit retains its dedicated right-of-way logic. */
    public Vec3 limitMotion(Vec3 requested){
        if(!supported(vehicle)||!(vehicle.getControllingPassenger() instanceof Player)||requested.horizontalDistanceSqr()<.0001)return requested;
        var others=vehicle.level().getEntities(vehicle,vehicle.getBoundingBox().expandTowards(requested).inflate(2.6,.05,2.6),e->RoadTraffic.vehicle(e)&&e.isAlive()&&!e.isPassengerOfSameVehicle(vehicle));
        if(others.isEmpty())return requested;
        // Sweep the bumpers too, even when the centre box is still clear.
        // Terrain is handled by Entity.move and its normal step solver.
        var shapes=others.stream().flatMap(e->RoadContact.body(e).stream()).map(Shapes::create).toList();
        double x=requested.x,z=requested.z;
        var body=RoadContact.body(vehicle);
        for(var box:body) x=Shapes.collide(Direction.Axis.X,box,shapes,x);
        for(var box:body) z=Shapes.collide(Direction.Axis.Z,box.move(x,0,0),shapes,z);
        return new Vec3(x,requested.y,z);
    }
    public void moved(Vec3 requested,Vec3 actual){
        if(!supported(vehicle)||vehicle.level().isClientSide()||Math.abs(actual.y)>.12||requested.horizontalDistance()<.22)return;
        double loss=Math.hypot(Math.max(0,Math.abs(requested.x)-Math.abs(actual.x)),Math.max(0,Math.abs(requested.z)-Math.abs(actual.z)));
        if(loss>.16&&impact(loss)){
            var contact=requested.multiply(1,0,1).normalize().scale(.09);
            var probes=RoadContact.body(vehicle).stream().map(box->box.move(contact).inflate(.02)).toList();
            for(var other:vehicle.level().getEntities(vehicle,vehicle.getBoundingBox().inflate(2.8,.15,2.8),
                    e->supported(e)&&e.isAlive()&&!e.isPassengerOfSameVehicle(vehicle))){
                if(RoadContact.body(other).stream().anyMatch(box->probes.stream().anyMatch(box::intersects))) of(other).impact(loss*.8);
            }
        }
    }
    public boolean impact(double normalSpeed){
        if(!(vehicle.level() instanceof ServerLevel city)||!supported(vehicle)||vehicle.tickCount<10||!Double.isFinite(normalSpeed)||normalSpeed<=.2||city.getGameTime()-lastCrash<12)return false;
        lastCrash=city.getGameTime();double severity=Math.min(.85,Math.pow(normalSpeed-.16,2)*2.3*(vehicle instanceof Motorino?1.3:1));
        float remaining=Math.max(.05f,condition()-(float)severity);vehicle.setHealth(vehicle.getMaxHealth()*remaining);
        vehicle.setDeltaMovement(vehicle.getDeltaMovement().multiply(.15,1,.15));
        if(vehicle instanceof RadioVehicle set&&(!set.closed()||disabled()))set.setStation(Radio.OFF);
        city.playSound(null,vehicle.getX(),vehicle.getY(),vehicle.getZ(),CRASH,SoundSource.NEUTRAL,(float)Math.min(1.8,.5+normalSpeed),.9f+vehicle.getRandom().nextFloat()*.15f);
        city.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,vehicle.getX(),vehicle.getY()+.65,vehicle.getZ(),8,.5,.2,.5,.08);
        remember();Patente.crash(vehicle,normalSpeed);return true;
    }
    public boolean fall(double distance){if(distance>3)impact(Math.min(1,Math.sqrt((distance-3)*.08)));return false;}
    private void remember(){
        if(vehicle instanceof CityVehicle car&&car.personalCar())return;
        if(!(vehicle.level() instanceof ServerLevel city))return;var world=city.getServer().overworld();var all=new HashMap<>(world.getAttachedOrElse(CONDITION,Map.of()));
        if(condition()>=.999f)all.remove(vehicle.getUUID().toString());else all.put(vehicle.getUUID().toString(),Math.clamp(condition(),.05f,1f));world.setAttached(CONDITION,Map.copyOf(all));
    }
    static void restore(Entity e){if(!(e instanceof Mob mob)||!(e.level() instanceof ServerLevel city)||!supported(e))return;Float value=city.getServer().overworld().getAttachedOrElse(CONDITION,Map.of()).get(e.getUUID().toString());if(value!=null)mob.setHealth(mob.getMaxHealth()*value);}
    public static boolean control(ServerPlayer p,int action){
        if(!(p.getVehicle() instanceof Mob mob)||!supported(mob)||mob.getControllingPassenger()!=p||!p.isAlive()||p.isSpectator())return false;
        var m=of(mob);long now=p.level().getGameTime();
        if(action==0)return m.horn();
        if(action!=1||now-m.lastLights<5)return false;m.lastLights=now;m.lightMode=m.headlights()?2:1;m.flags((m.flags()&~1)|(m.lightMode==1&&m.condition()>.15f?1:0));return true;
    }
    public boolean horn(){
        return soundHorn(12, 1.8f, 1);
    }
    boolean courtesyHorn() {
        return soundHorn(12, .9f, 1.35f);
    }
    boolean trafficHorn(boolean secondBeep) {
        return soundHorn(secondBeep ? 4 : 12, 1.8f, secondBeep ? .89f : 1.12f);
    }
    private boolean soundHorn(int cooldown, float volume, float pitch) {
        if (!(vehicle.level() instanceof ServerLevel city) || disabled() || city.getGameTime() - lastHorn < cooldown) return false;
        lastHorn = city.getGameTime();
        city.playSound(null, vehicle.getX(), vehicle.getY() + .7, vehicle.getZ(),
                vehicle instanceof Motorino ? BIKE_HORN : CAR_HORN, SoundSource.NEUTRAL, volume, pitch);
        return true;
    }
    long lastHornTick(){return lastHorn;}
    boolean repairCondition(float amount){
        if(!(vehicle.level() instanceof ServerLevel city)||!vehicle.isAlive()||!stationary()||vehicle.getHealth()>=vehicle.getMaxHealth())return false;
        vehicle.setHealth(Math.min(vehicle.getMaxHealth(),vehicle.getHealth()+vehicle.getMaxHealth()*amount));
        remember();city.playSound(null,vehicle.blockPosition(),SoundEvents.ANVIL_USE,SoundSource.NEUTRAL,.4f,1.4f);
        return true;
    }
    public static InteractionResult repair(Player p,Mob vehicle,InteractionHand hand){
        if(supported(vehicle)&&Fuel.pour(p,vehicle,p.getItemInHand(hand)))return InteractionResult.SUCCESS;
        if(!supported(vehicle)||!p.isSecondaryUseActive()||!p.getItemInHand(hand).is(Items.IRON_INGOT))return InteractionResult.PASS;
        if(p.level().isClientSide())return InteractionResult.SUCCESS;
        if(p.distanceToSqr(vehicle)>16||!of(vehicle).repairCondition(.25f))return InteractionResult.FAIL;
        if(!p.getAbilities().instabuild)p.getItemInHand(hand).shrink(1);
        return InteractionResult.SUCCESS;
    }
    static void register(){
        PayloadTypeRegistry.serverboundPlay().register(Control.TYPE,Control.CODEC);ServerPlayNetworking.registerGlobalReceiver(Control.TYPE,(packet,ctx)->control(ctx.player(),packet.action()));VehicleHeadlights.register();
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((e,source)->{if(!supported(e)||!(e.level() instanceof ServerLevel city))return;var world=city.getServer().overworld();var all=new HashMap<>(world.getAttachedOrElse(CONDITION,Map.of()));if(all.remove(e.getUUID().toString())!=null)world.setAttached(CONDITION,Map.copyOf(all));});
    }
}
