package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** Small, bounded alternatives when a scheduled action cannot actually happen. */
final class CityRoutines {
    record Work(long day,int periods) {
        static final Codec<Work> CODEC=RecordCodecBuilder.create(i->i.group(Codec.LONG.fieldOf("day").forGetter(Work::day),Codec.INT.fieldOf("periods").forGetter(Work::periods)).apply(i,Work::new));
    }
    static final AttachmentType<Map<String,Work>> WORK=AttachmentRegistry.<Map<String,Work>>builder().persistent(Codec.unboundedMap(Codec.STRING,Work.CODEC)).buildAndRegister(Napuli.id("work_attendance"));
    static void attendance(ServerLevel city,NapoliCivicLife.Citizen c,Map<String,Work> attendance){
        var entity=city.getEntity(c.id());
        var workshop=CityPrivateWorkshop.worksite(city,c);
        var district=DistrictLife.district(c);boolean market=district!=null&&DistrictCulture.selling(city,c,district);
        if(entity!=null&&(c.profession()==null||(workshop!=null?workshop:CityOccupations.workplace(c)).distToCenterSqr(entity.position())>144&&!market&&!CityOccupations.kind(c).equals("courier")&&!CityOccupations.kind(c).equals("cleaner")))return;
        if(entity==null&&c.profession()!=null&&!CityJourneys.at(city,c,CitySimulation.destination(city,c),8))return;
        var id=c.id().toString();
        long day=NapoliBroadcast.day(city);
        var previous=attendance.get(id);
        var entry=new Work(day,Math.min(32,previous==null||previous.day()!=day?1:previous.periods()+1));
        attendance.put(id,entry);
    }
    static int performance(ServerLevel city,UUID id,long day){var work=city.getAttachedOrElse(WORK,Map.of()).get(id.toString());return work!=null&&work.day()==day?work.periods():0;}
    static BlockPos sheltered(ServerLevel city,NapoliResident npc,BlockPos goal){
        if(!city.isRaining()||goal.distToCenterSqr(npc.position())<100||!city.canSeeSky(npc.blockPosition()))return goal;
        // Choose an actual dry, walkable waypoint toward the destination, without loading chunks.
        BlockPos best=null;double score=Double.MAX_VALUE;
        for(var p:BlockPos.betweenClosed(npc.blockPosition().offset(-6,0,-6),npc.blockPosition().offset(6,0,6)))
            if(city.hasChunkAt(p)&&!city.canSeeSky(p)&&NapoliResidentHomes.walkable(city,p)&&p.distSqr(goal)<npc.blockPosition().distSqr(goal)
                    &&NapoliMergellina.PROPERTIES.stream().noneMatch(h->h.contains(p)&&!h.contains(goal))){
                double distance=p.distSqr(goal);if(distance<score){best=p.immutable();score=distance;}
            }
        return best==null?goal:best;
    }
    /** the next point of the way: out of the rooms, down the stairs, along the real streets and up again */
    static BlockPos localGoal(ServerLevel city,NapoliResident npc,BlockPos goal){return RealWay.step(npc.blockPosition(),goal);}
    static void register(){}
    private CityRoutines(){}
}
