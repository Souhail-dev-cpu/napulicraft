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
    private static void clear(ServerLevel city,BlockPos at){
        if(!city.hasChunkAt(at))return;if(city.getBlockState(at).is(Blocks.LIGHT)&&!CityProperty.playerPlaced(city,at))city.setBlock(at,Blocks.AIR.defaultBlockState(),18);
        var chunk=city.getChunkAt(at);var cells=new HashSet<>(chunk.getAttachedOrElse(OWNED,Set.of()));cells.remove(at);if(cells.isEmpty())chunk.removeAttached(OWNED);else chunk.setAttached(OWNED,Set.copyOf(cells));
    }
    static void cleanChunk(ServerLevel city,LevelChunk chunk){
        var cells=Set.copyOf(chunk.getAttachedOrElse(OWNED,Set.of()));
        for(var at:cells)if(chunk.getBlockState(at).is(Blocks.LIGHT)&&!CityProperty.playerPlaced(city,at)){chunk.setBlockState(at,Blocks.AIR.defaultBlockState(),18);city.getChunkSource().getLightEngine().checkBlock(at);chunk.markUnsaved();}
        chunk.removeAttached(OWNED);var active=new HashSet<>(ACTIVE.getOrDefault(city,Set.of()));active.removeAll(cells);ACTIVE.put(city,Set.copyOf(active));
    }
    public static void update(ServerLevel city){
        var previous=ACTIVE.getOrDefault(city,Set.of());var wanted=new HashSet<BlockPos>();var cars=new ArrayList<Entity>();
        if(!city.players().isEmpty())for(var e:city.getAllEntities())if(VehicleMechanics.supported(e)&&e.isAlive()&&VehicleMechanics.of(e).headlights()&&city.players().stream().anyMatch(p->p.distanceToSqr(e)<64*64))cars.add(e);
        cars.sort(Comparator.comparingDouble(e->city.players().stream().mapToDouble(p->p.distanceToSqr(e)-(p.getVehicle()==e?10000:0)).min().orElse(0)));
        int npcLights=0;
        for(var e:cars){if(e.getPassengers().stream().noneMatch(p->p instanceof net.minecraft.world.entity.player.Player)&&npcLights++>=8)continue;double nose=e instanceof CityVehicle?VehicleCabin.layout(0).length()/2:.95;Vec3 front=VehicleCabin.world(e.position(),e.getYRot(),new Vec3(0,.8,nose));
            for(double distance:new double[]{.7,3,7}){
                var end=front.add(Vec3.directionFromRotation(0,e.getYRot()).scale(distance));boolean loaded=true;for(int step=0;step<=Math.ceil(distance);step++)if(!city.hasChunkAt(BlockPos.containing(front.lerp(end,Math.min(1,step/distance))))){loaded=false;break;}if(!loaded)break;
                var hit=city.clip(new ClipContext(front,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,e));
                if(hit.getType()!=HitResult.Type.MISS)break;var at=BlockPos.containing(end);
                if(!city.hasChunkAt(at)||CityProperty.playerPlaced(city,at))continue;
                if(previous.contains(at)&&city.getBlockState(at).is(Blocks.LIGHT)||city.isEmptyBlock(at))wanted.add(at);
            }
        }
        for(var at:previous)if(!wanted.contains(at))clear(city,at);
        for(var at:wanted)if(!previous.contains(at)){
            city.setBlock(at,Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL,14),18);var chunk=city.getChunkAt(at);var cells=new HashSet<>(chunk.getAttachedOrElse(OWNED,Set.of()));cells.add(at);chunk.setAttached(OWNED,Set.copyOf(cells));
        }ACTIVE.put(city,Set.copyOf(wanted));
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
