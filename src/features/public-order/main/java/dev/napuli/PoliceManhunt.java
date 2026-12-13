package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Radio descriptions come exclusively from sightings. A parked vehicle is a clue, not a player locator. */
final class PoliceManhunt {
    static void initialize() {} // Register persistent world data before loading the level.
    record Sighting(String vehicle,String description,BlockPos place,long at,Vec3 direction){
        static final Codec<Sighting> CODEC=RecordCodecBuilder.create(i->i.group(Codec.STRING.fieldOf("vehicle").forGetter(Sighting::vehicle),Codec.STRING.fieldOf("description").forGetter(Sighting::description),BlockPos.CODEC.fieldOf("place").forGetter(Sighting::place),Codec.LONG.fieldOf("at").forGetter(Sighting::at),Vec3.CODEC.fieldOf("direction").forGetter(Sighting::direction)).apply(i,Sighting::new));
    }
    static final AttachmentType<Map<String,Sighting>> SIGHTINGS=AttachmentRegistry.<Map<String,Sighting>>builder().persistent(Codec.unboundedMap(Codec.STRING,Sighting.CODEC)).buildAndRegister(Napuli.id("police_radio_sightings"));
    static String description(Entity e){return e instanceof Motorino?"Motorino "+e.getUUID().toString().substring(0,8):e instanceof CityVehicle car?new String[]{"Auto","Autobus","Tram","Metro"}[Math.clamp(car.kind(),0,3)]+" "+e.getUUID().toString().substring(0,8):"A piedi";}
    static Sighting last(ServerLevel city,UUID suspect){return city.getAttachedOrElse(SIGHTINGS,Map.of()).get(suspect.toString());}
    static void observe(ServerPlayer p){
        var city=p.level();var all=new HashMap<>(city.getAttachedOrElse(SIGHTINGS,Map.of()));var e=p.getVehicle();if(!(e instanceof Motorino||e instanceof CityVehicle))e=null;Vec3 velocity=e==null?p.getDeltaMovement():e.getDeltaMovement();var old=last(city,p.getUUID());
        if(e!=null&&old!=null&&city.getGameTime()>old.at()&&city.getGameTime()-old.at()<=20)velocity=p.position().subtract(Vec3.atBottomCenterOf(old.place())).scale(1d/(city.getGameTime()-old.at()));
        all.put(p.getUUID().toString(),new Sighting(e==null?"":e.getUUID().toString(),description(e),p.blockPosition(),city.getGameTime(),new Vec3(velocity.x,0,velocity.z)));
        all.values().removeIf(s->city.getGameTime()-s.at()>24000);while(all.size()>128)all.remove(all.entrySet().stream().min(Comparator.comparingLong(v->v.getValue().at())).orElseThrow().getKey());city.setAttached(SIGHTINGS,Map.copyOf(all));
    }
    static BlockPos goal(NapoliResident officer,ServerPlayer suspect,BlockPos known,int role){
        var city=(ServerLevel)officer.level();var sight=last(city,suspect.getUUID());if(sight==null)return known;
        if(role>=2&&city.getGameTime()-sight.at()<160&&sight.direction().horizontalDistanceSqr()>.0025){
            var direction=sight.direction().normalize();for(int distance:new int[]{24,18,12}){var ahead=BlockPos.containing(Vec3.atBottomCenterOf(sight.place()).add(direction.scale(distance)));for(int dx=-4;dx<=4;dx+=2)for(int dz=-4;dz<=4;dz+=2){var at=ahead.offset(dx,0,dz);if(PoliceVehicles.road(city,at))return at;}}
        }
        // Search only the reported scene. Finding the vehicle never reveals a dismounted driver.
        if(!sight.vehicle().isEmpty()&&city.getGameTime()-sight.at()<1200&&officer.blockPosition().distSqr(sight.place())<64*64)
            for(var vehicle:city.getEntities(officer,new net.minecraft.world.phys.AABB(sight.place()).inflate(24),e->e.getUUID().toString().equals(sight.vehicle())&&officer.hasLineOfSight(e)))return vehicle.blockPosition();
        return known;
    }
    private PoliceManhunt(){}
}
