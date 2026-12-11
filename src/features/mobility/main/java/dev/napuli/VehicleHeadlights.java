package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.*;

/** Short-lived vanilla light sources: only empty cells, no chunk forcing, saved ownership for crash recovery. */
public final class VehicleHeadlights {
    private static final AttachmentType<Set<BlockPos>> OWNED=AttachmentRegistry.<Set<BlockPos>>builder().persistent(BlockPos.CODEC.listOf().xmap(Set::copyOf,List::copyOf)).buildAndRegister(Napuli.id("headlight_cells"));
    private static final Map<ServerLevel,Set<BlockPos>> ACTIVE=new WeakHashMap<>();
    private static final double[] BEAM_DISTANCES={.7,3,7};
    private record LitVehicle(Entity entity,double priority,boolean playerAboard){}
    private static void clear(ServerLevel city,BlockPos at){
        var chunk=city.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
        if(chunk==null)return;
        if(chunk.getBlockState(at).is(Blocks.LIGHT)&&!CityProperty.playerPlaced(city,at))
            city.setBlock(at,Blocks.AIR.defaultBlockState(),18);
        var owned=chunk.getAttached(OWNED);
        if(owned==null||!owned.contains(at))return;
        var cells=new HashSet<>(owned);
        cells.remove(at);
        if(cells.isEmpty())chunk.removeAttached(OWNED);
        else chunk.setAttached(OWNED,Set.copyOf(cells));
    }
    static void cleanChunk(ServerLevel city,LevelChunk chunk){
        var cells=chunk.getAttached(OWNED);
        if(cells==null)return;
        for(var at:cells)if(chunk.getBlockState(at).is(Blocks.LIGHT)&&!CityProperty.playerPlaced(city,at)){chunk.setBlockState(at,Blocks.AIR.defaultBlockState(),18);city.getChunkSource().getLightEngine().checkBlock(at);chunk.markUnsaved();}
        chunk.removeAttached(OWNED);
        var active=ACTIVE.get(city);
        if(active!=null&&!Collections.disjoint(active,cells)){
            var remaining=new HashSet<>(active);
            remaining.removeAll(cells);
            if(remaining.isEmpty())ACTIVE.remove(city);
            else ACTIVE.put(city,Set.copyOf(remaining));
        }
    }
    public static void update(ServerLevel city){
        var previous=ACTIVE.getOrDefault(city,Set.of());
        var players=city.players();
        if(players.isEmpty()&&previous.isEmpty())return;
        var wanted=new HashSet<BlockPos>();
        var cars=new ArrayList<LitVehicle>();
        if(!players.isEmpty())for(var e:CityEntities.vehicles(city)){
            if(!VehicleMechanics.supported(e)||!e.isAlive()||!VehicleMechanics.of(e).headlights())continue;
            double priority=Double.POSITIVE_INFINITY;
            boolean aboard=false;
            for(var player:players){
                double distance=player.distanceToSqr(e);
                boolean driver=player.getVehicle()==e;
                aboard|=driver;
                if(distance<64*64)priority=Math.min(priority,distance-(driver?10000:0));
            }
            if(Double.isFinite(priority))cars.add(new LitVehicle(e,priority,aboard));
        }
        cars.sort(Comparator.comparingDouble(LitVehicle::priority));
        int npcLights=0;
        for(var car:cars){
            if(!car.playerAboard()&&npcLights++>=8)continue;
            var e=car.entity();
            double nose=e instanceof CityVehicle sedan?sedan.cabin().length()/2:.95;
            Vec3 front=VehicleCabin.world(e.position(),e.getYRot(),new Vec3(0,.8,nose));
            var forward=Vec3.directionFromRotation(0,e.getYRot());
            for(double distance:BEAM_DISTANCES){
                var end=front.add(forward.scale(distance));boolean loaded=true;for(int step=0;step<=Math.ceil(distance);step++)if(!city.hasChunkAt(BlockPos.containing(front.lerp(end,Math.min(1,step/distance))))){loaded=false;break;}if(!loaded)break;
                var hit=city.clip(new ClipContext(front,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,e));
                if(hit.getType()!=HitResult.Type.MISS)break;var at=BlockPos.containing(end);
                if(!city.hasChunkAt(at)||CityProperty.playerPlaced(city,at))continue;
                if(previous.contains(at)&&city.getBlockState(at).is(Blocks.LIGHT)||city.isEmptyBlock(at))wanted.add(at);
            }
        }
        if(previous.equals(wanted))return;
        for(var at:previous)if(!wanted.contains(at))clear(city,at);
        var iterator=wanted.iterator();
        while(iterator.hasNext()){
            var at=iterator.next();
            if(previous.contains(at))continue;
            var chunk=city.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
            if(chunk==null||!city.setBlock(at,Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL,14),18)){
                iterator.remove();
                continue;
            }
            var cells=new HashSet<>(chunk.getAttachedOrElse(OWNED,Set.of()));
            cells.add(at);
            chunk.setAttached(OWNED,Set.copyOf(cells));
        }
        if(wanted.isEmpty())ACTIVE.remove(city);
        else ACTIVE.put(city,Set.copyOf(wanted));
    }
    static Set<BlockPos> active(ServerLevel city){return ACTIVE.getOrDefault(city,Set.of());}
    static void register(){
        ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%4==0)for(var city:s.getAllLevels())update(city);});
        ServerChunkEvents.CHUNK_LOAD.register((city,chunk,newChunk)->cleanChunk(city,chunk));
        ServerChunkEvents.CHUNK_UNLOAD.register(VehicleHeadlights::cleanChunk);
        ServerLifecycleEvents.SERVER_STOPPING.register(s->{for(var city:s.getAllLevels()){for(var at:ACTIVE.getOrDefault(city,Set.of()))clear(city,at);ACTIVE.remove(city);}});
    }
    private VehicleHeadlights(){}
}
