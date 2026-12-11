package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** Surface lanes, tram rails and walkable metro tunnels, authored only in the supplied loaded chunk. */
final class CityRailway {
    static final AttachmentType<Integer> FITTED=AttachmentRegistry.<Integer>builder().persistent(Codec.INT).buildAndRegister(Napuli.id("transport_chunk_revision"));
    private static final AttachmentType<Boolean> LEGACY_SHAFT_EXITS=AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("metro_shaft_exits_v1"));
    private static final AttachmentType<Boolean> PREVIOUS_SHAFT_EXITS=AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("metro_shaft_exits_v2"));
    static final AttachmentType<Boolean> SHAFT_EXITS=AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("metro_shaft_exits_v3"));
    private static final AttachmentType<Boolean> PREVIOUS_STOP_PROPS=AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("transport_stop_props_v1"));
    static final AttachmentType<Boolean> STOP_PROPS=AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("transport_stop_props_v2"));
    static final AttachmentType<Boolean> COACH_CLEARANCE=AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("transport_coach_clearance_v1"));
    static final AttachmentType<Boolean> PLATFORM_HEADROOM=AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("metro_platform_headroom_v1"));
    // Register the saved marker before any existing chunks are deserialized.
    static void register() {}
    record Track(CityNetwork.Line line,Vec3 from,Vec3 to){}
    private record ServedStop(CityNetwork.Stop stop,List<CityNetwork.Line> lines){}
    private static final class Index {
        static final Map<Long,List<Track>> TRACKS=index();
        static final List<ServedStop> STATIONS=CityNetwork.stops().stream().map(stop->new ServedStop(stop,
                CityNetwork.lines().stream().filter(line->line.stops().contains(stop.id())).toList()))
                .filter(stop->!stop.lines().isEmpty()).toList();
        static final Map<Long,List<ServedStop>> STATIONS_BY_CHUNK=stationChunks(STATIONS);
        static final Map<Long,Set<BlockPos>> CLEARANCES=clearances();
    }
    private static Map<Long,List<ServedStop>> stationChunks(List<ServedStop> stations){
        var index=new HashMap<Long,List<ServedStop>>();
        for(var station:stations){
            int x=station.stop().street().getX(),z=station.stop().street().getZ();
            for(int cx=(x-9)>>4;cx<=(x+9)>>4;cx++)
                for(int cz=(z-9)>>4;cz<=(z+9)>>4;cz++)
                    index.computeIfAbsent(ChunkPos.pack(cx,cz),ignored->new ArrayList<>()).add(station);
        }
        index.replaceAll((key,stops)->List.copyOf(stops));
        return Map.copyOf(index);
    }
    private static Map<Long,Set<BlockPos>> clearances(){
        var all=new HashMap<Long,Set<BlockPos>>();
        var stations=Index.STATIONS.stream().filter(s->s.lines().stream().anyMatch(l->l.mode()==CityNetwork.Mode.METRO))
                .map(s->s.stop().street()).toList();
        for(var line:CityNetwork.lines())if(line.mode()==CityNetwork.Mode.METRO)for(var frame:CityNetwork.plan(line).frames()){
            var corner=BlockPos.containing(frame.to());
            // Station manoeuvres have their own narrower clearance, to preserve the lift and platforms.
            if(stations.stream().anyMatch(s->Math.hypot(corner.getX()-s.getX(),corner.getZ()-s.getZ())<20))continue;
            for(int x=(corner.getX()-9)>>4;x<=(corner.getX()+9)>>4;x++)for(int z=(corner.getZ()-9)>>4;z<=(corner.getZ()+9)>>4;z++)all.computeIfAbsent(ChunkPos.pack(x,z),key->new HashSet<>()).add(corner);
        }
        return all;
    }
    /** Junction and platform chambers let a twelve metre coach turn without clipping the old tunnel walls. */
    static void repairCoachClearance(ServerLevel city,LevelChunk chunk){
        if(chunk.getAttachedOrElse(COACH_CLEARANCE,false))return;var w=new Writer(city,chunk);
        for(var corner:Index.CLEARANCES.getOrDefault(chunk.getPos().pack(),Set.of()))for(int x=w.minX;x<=w.maxX;x++)for(int z=w.minZ;z<=w.maxZ;z++){
            if(Math.hypot(x+.5-corner.getX(),z+.5-corner.getZ())>8.9)continue;int floor=corner.getY()-1;
            var base=chunk.getBlockState(new BlockPos(x,floor,z));if(!base.is(Blocks.LADDER)&&!base.is(Blocks.GLASS))w.put(x,floor,z,Blocks.POLISHED_ANDESITE,false);
            for(int y=floor+1;y<=floor+5;y++){var old=chunk.getBlockState(new BlockPos(x,y,z));if(!old.is(Blocks.LADDER)&&!old.is(Blocks.GLASS))w.put(x,y,z,Blocks.AIR,false);}
            var ceiling=chunk.getBlockState(new BlockPos(x,floor+6,z));if(!ceiling.is(Blocks.LADDER)&&!ceiling.is(Blocks.GLASS))w.put(x,floor+6,z,Math.floorMod(x+z,8)==0?Blocks.SEA_LANTERN:Blocks.STONE_BRICKS,false);
        }
        chunk.setAttached(COACH_CLEARANCE,true);
    }
    /**
     * A coach keeps its arriving heading while changing lane at a station. The 1.35 m lateral
     * offset plus its 6 m overhang crosses the old end wall seven blocks from the centre.
     * Extend the two axes only. The lift and platform fittings sit outside these pockets.
     */
    private static void repairPlatformHeadroom(ServerLevel city,LevelChunk chunk) {
        if(chunk.getAttachedOrElse(PLATFORM_HEADROOM,false))return;
        var w=new Writer(city,chunk);
        for(var served:Index.STATIONS_BY_CHUNK.getOrDefault(chunk.getPos().pack(),List.of())) {
            for(var line:served.lines()) {
                if(line.mode()!=CityNetwork.Mode.METRO)continue;
                var station=served.stop().street();
                int cx=station.getX(), cz=station.getZ(), floor=line.level();
                if(cx+9<w.minX || cx-9>w.maxX || cz+9<w.minZ || cz-9>w.maxZ)continue;
                for(int x=Math.max(w.minX,cx-9);x<=Math.min(w.maxX,cx+9);x++)
                    for(int z=Math.max(w.minZ,cz-9);z<=Math.min(w.maxZ,cz+9);z++) {
                        int dx=Math.abs(x-cx), dz=Math.abs(z-cz);
                        if(Math.max(dx,dz)<7 || Math.min(dx,dz)>3)continue;
                        for(int y=floor+1;y<=floor+4;y++) {
                            var at=new BlockPos(x,y,z);
                            var old=chunk.getBlockState(at);
                            if(old.is(Blocks.STONE_BRICKS)||old.is(Blocks.STONE)||old.is(Blocks.TUFF)
                                    ||old.is(Blocks.SANDSTONE))w.put(x,y,z,Blocks.AIR,false);
                        }
                    }
            }
        }
        chunk.setAttached(PLATFORM_HEADROOM,true);
    }
    private static Map<Long,List<Track>> index(){var result=new HashMap<Long,List<Track>>();var seen=new HashSet<String>();for(var l:CityNetwork.lines())for(var f:CityNetwork.plan(l).frames()){
        if(f.from().distanceTo(f.to())<.01)continue;String key=l.id()+"/"+f.from()+"/"+f.to();if(!seen.add(key))continue;int radius=l.mode()==CityNetwork.Mode.METRO?6:4;
        for(int x=((int)Math.floor(Math.min(f.from().x,f.to().x))-radius)>>4;x<=((int)Math.ceil(Math.max(f.from().x,f.to().x))+radius)>>4;x++)for(int z=((int)Math.floor(Math.min(f.from().z,f.to().z))-radius)>>4;z<=((int)Math.ceil(Math.max(f.from().z,f.to().z))+radius)>>4;z++)result.computeIfAbsent(ChunkPos.pack(x,z),k->new ArrayList<>()).add(new Track(l,f.from(),f.to()));
    }var all=new HashMap<Long,List<Track>>();result.forEach((k,v)->all.put(k,List.copyOf(v)));return Map.copyOf(all);}
    private static double distance(int x,int z,Vec3 a,Vec3 b){double dx=b.x-a.x,dz=b.z-a.z;double t=Math.clamp(((x+.5-a.x)*dx+(z+.5-a.z)*dz)/Math.max(.001,dx*dx+dz*dz),0,1);return Math.hypot(x+.5-a.x-t*dx,z+.5-a.z-t*dz);}
    private static boolean natural(BlockState s){return s.isAir()||s.is(Blocks.WATER)||s.is(Blocks.STONE)||s.is(Blocks.SANDSTONE)||s.is(Blocks.TUFF)||s.is(Blocks.DIRT)||s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.SAND);}
    static void fit(ServerLevel city,LevelChunk chunk){if(CityLifeConfig.settings.preserveExistingMap)return;NapoliExpansion.generate(city,chunk);if(((AttachmentTarget)chunk).getAttachedOrElse(FITTED,0)>=4){CityStreets.fit(city,chunk);repairCoachClearance(city,chunk);repairPlatformHeadroom(city,chunk);repairExits(city,chunk);repairStopProps(city,chunk);return;}CityStreets.fit(city,chunk);var w=new Writer(city,chunk);for(var t:Index.TRACKS.getOrDefault(chunk.getPos().pack(),List.of()))for(int x=w.minX;x<=w.maxX;x++)for(int z=w.minZ;z<=w.maxZ;z++){
        double d=distance(x,z,t.from(),t.to());if(t.line().mode()==CityNetwork.Mode.METRO){if(d>5.1)continue;int floor=t.line().level();w.put(x,floor,z,Blocks.STONE_BRICKS,false);for(int y=floor+1;y<=floor+5;y++)w.put(x,y,z,d<4.1||insideTunnel(chunk,t.line().level(),x,z)?Blocks.AIR:Blocks.STONE_BRICKS,false);w.put(x,floor+6,z,Math.floorMod(x+z,20)==0?Blocks.GLOWSTONE:Blocks.STONE_BRICKS,false);if(d<.55)w.rail(x,floor+1,z,Math.abs(t.to().x-t.from().x)>Math.abs(t.to().z-t.from().z));}
        else if(d<3.6&&NapoliExpansion.writable(x,z)&&!NapoliExpansion.water(x,z)){int floor=CityStreets.walkingHeight(x,z);var paving=CityStreets.paving(x,z);if(!(paving.getBlock() instanceof StairBlock))paving=Blocks.POLISHED_DEEPSLATE.defaultBlockState();w.state(x,floor,z,paving,true);for(int y=floor+1;y<=floor+3;y++)if(natural(chunk.getBlockState(new BlockPos(x,y,z))))w.put(x,y,z,Blocks.AIR,true);if(t.line().mode()==CityNetwork.Mode.TRAM&&d<.5)w.rail(x,floor+1,z,Math.abs(t.to().x-t.from().x)>Math.abs(t.to().z-t.from().z));}
    }
        for(var station:Index.STATIONS_BY_CHUNK.getOrDefault(chunk.getPos().pack(),List.of())){
            var s=station.stop();
            if(s.street().getX()+8<w.minX||s.street().getX()-8>w.maxX||s.street().getZ()+8<w.minZ||s.street().getZ()-8>w.maxZ)continue;
            var served=station.lines();
            int x=s.street().getX(),z=s.street().getZ(),ground=s.entrance().getY();
            for(var l:served)if(l.mode()==CityNetwork.Mode.METRO){for(int px=x-7;px<=x+7;px++)for(int pz=z-7;pz<=z+7;pz++){w.put(px,l.level(),pz,Blocks.POLISHED_ANDESITE,false);for(int y=l.level()+1;y<=l.level()+5;y++)w.put(px,y,pz,(Math.abs(px-x)==7||Math.abs(pz-z)==7)&&!passage(chunk,l,px,pz)?Blocks.STONE_BRICKS:Blocks.AIR,false);w.put(px,l.level()+6,pz,Math.floorMod(px+pz,9)==0?Blocks.SEA_LANTERN:Blocks.STONE_BRICKS,false);}w.sign(x+5,l.level()+1,z-4,l.id(),s.name(),"/trasporti", "Banchina");}
            int bottom=served.stream().filter(l->l.mode()==CityNetwork.Mode.METRO).mapToInt(CityNetwork.Line::level).min().orElse(ground);if(bottom<ground){for(int y=bottom+1;y<=ground+1;y++)for(int px=x+4;px<=x+6;px++)for(int pz=z+4;pz<=z+6;pz++){boolean opening=px==x+5&&pz==z+4&&(y>=ground||platformOpening(served,y));w.put(px,y,pz,opening||px==x+5&&pz==z+5?Blocks.AIR:Blocks.GLASS,false);}for(int y=bottom+1;y<=ground+1;y++)w.state(x+5,y,z+5,Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.NORTH),false);}
            w.sign(x+6,CityStreets.walkingHeight(x+6,z+5)+2,z+5,"FERMATA",s.name(),served.stream().map(CityNetwork.Line::id).reduce((a,b)->a+" "+b).orElse(""),"Tasto destro");w.put(x+6,CityStreets.walkingHeight(x+6,z+5)+1,z+5,Blocks.OAK_FENCE,true);w.put(x+6,CityStreets.walkingHeight(x+6,z+6)+1,z+6,Blocks.SMOOTH_STONE,true);w.put(x+6,CityStreets.walkingHeight(x+6,z+6)+2,z+6,Blocks.LANTERN,true);
        }
        ((AttachmentTarget)chunk).setAttached(FITTED,4);
        repairCoachClearance(city,chunk);
        repairPlatformHeadroom(city,chunk);
        repairExits(city,chunk);
        repairStopProps(city,chunk);
    }
    static void repairStopProps(ServerLevel city,LevelChunk chunk){
        if(chunk.getAttachedOrElse(STOP_PROPS,false))return;var w=new Writer(city,chunk);
        for(var station:Index.STATIONS_BY_CHUNK.getOrDefault(chunk.getPos().pack(),List.of())){
            var stop=station.stop();var at=stop.sign();if(!ChunkPos.containing(at).equals(chunk.getPos()))continue;var served=station.lines();
            if(!CityProperty.playerPlaced(city,at)&&chunk.getBlockEntity(at)==null&&(chunk.getBlockState(at).isAir()||chunk.getBlockState(at).is(Blocks.GLASS))){w.put(at.getX(),at.getY(),at.getZ(),Blocks.AIR,false);w.sign(at.getX(),at.getY(),at.getZ(),"FERMATA",stop.name(),served.stream().map(CityNetwork.Line::id).reduce((a,b)->a+" "+b).orElse(""),"Tasto destro");}
            if(chunk.getBlockState(at.below()).isAir())w.put(at.getX(),at.getY()-1,at.getZ(),Blocks.OAK_FENCE,true);
            var lamp=new BlockPos(stop.street().getX()+6,CityStreets.walkingHeight(stop.street().getX()+6,stop.street().getZ()+6)+2,stop.street().getZ()+6);
            if(ChunkPos.containing(lamp).equals(chunk.getPos())&&(chunk.getBlockState(lamp).isAir()||chunk.getBlockState(lamp).is(Blocks.GLASS)))w.put(lamp.getX(),lamp.getY(),lamp.getZ(),Blocks.LANTERN,false);
        }
        chunk.setAttached(STOP_PROPS,true);
    }
    private static boolean platformOpening(List<CityNetwork.Line> lines,int y){return lines.stream().anyMatch(l->l.mode()==CityNetwork.Mode.METRO&&y>=l.level()+1&&y<=l.level()+2);}
    static void repairExits(ServerLevel city,LevelChunk chunk){
        if(chunk.getAttachedOrElse(SHAFT_EXITS,false))return;var w=new Writer(city,chunk);
        for(var station:Index.STATIONS_BY_CHUNK.getOrDefault(chunk.getPos().pack(),List.of())){
            var stop=station.stop();int x=stop.street().getX(),z=stop.street().getZ();if(x+6<w.minX||x+4>w.maxX||z+6<w.minZ||z+4>w.maxZ)continue;
            var served=station.lines().stream().filter(l->l.mode()==CityNetwork.Mode.METRO).toList();if(served.isEmpty())continue;int bottom=served.stream().mapToInt(CityNetwork.Line::level).min().orElseThrow(),ground=stop.entrance().getY();
            for(int y=bottom+1;y<=ground+1;y++)for(int px=x+4;px<=x+6;px++)for(int pz=z+4;pz<=z+6;pz++){
                boolean center=px==x+5&&pz==z+5,opening=px==x+5&&pz==z+4&&(y>=ground||platformOpening(served,y));
                w.state(px,y,pz,center?Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.NORTH):(opening?Blocks.AIR:Blocks.GLASS).defaultBlockState(),false);
            }
        }
        chunk.setAttached(SHAFT_EXITS,true);
    }
    // Tunnel sections overlap at curves and junctions: another section's outside wall
    // must never fill a section that has already been excavated for the opposite track.
    private static boolean insideTunnel(LevelChunk chunk,int level,int x,int z){for(var track:Index.TRACKS.getOrDefault(chunk.getPos().pack(),List.of()))if(track.line().mode()==CityNetwork.Mode.METRO&&track.line().level()==level&&distance(x,z,track.from(),track.to())<4.1)return true;return false;}
    private static boolean passage(LevelChunk chunk,CityNetwork.Line line,int x,int z){for(var track:Index.TRACKS.getOrDefault(chunk.getPos().pack(),List.of()))if(track.line().id().equals(line.id())&&distance(x,z,track.from(),track.to())<4.1)return true;return false;}
    private static final class Writer {
        final ServerLevel city;final LevelChunk chunk;final int minX,maxX,minZ,maxZ;
        Writer(ServerLevel c,LevelChunk k){city=c;chunk=k;minX=k.getPos().getMinBlockX();maxX=k.getPos().getMaxBlockX();minZ=k.getPos().getMinBlockZ();maxZ=k.getPos().getMaxBlockZ();}
        void put(int x,int y,int z,Block b,boolean surface){state(x,y,z,b.defaultBlockState(),surface);}
        void state(int x,int y,int z,BlockState state,boolean surface){if(x<minX||x>maxX||z<minZ||z>maxZ||!NapoliAtlas.EXPANDED.contains(x,z))return;var p=new BlockPos(x,y,z);var old=chunk.getBlockState(p);if(old==state||CityProperty.playerPlaced(city,p)||chunk.getBlockEntity(p)!=null)return;if(state.isAir()&&old.is(Blocks.RAIL))return;if(surface&&!natural(old)&&!old.is(Blocks.POLISHED_DEEPSLATE)&&!old.is(Blocks.POLISHED_ANDESITE)&&!old.is(Blocks.SMOOTH_STONE)&&!(old.getBlock() instanceof StairBlock)&&!old.is(Blocks.RAIL))return;if(!surface&&!natural(old)&&!old.is(Blocks.POLISHED_DEEPSLATE)&&!old.is(Blocks.SMOOTH_STONE)&&!old.is(Blocks.STONE_BRICKS)&&!old.is(Blocks.POLISHED_ANDESITE)&&!old.is(Blocks.GLASS)&&!old.is(Blocks.RAIL)&&!old.is(Blocks.SEA_LANTERN)&&!old.is(Blocks.GLOWSTONE)&&!old.is(Blocks.LADDER))return;city.setBlock(p,state,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);}
        void rail(int x,int y,int z,boolean east){state(x,y,z,Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE,east?RailShape.EAST_WEST:RailShape.NORTH_SOUTH),false);}
        void sign(int x,int y,int z,String... lines){if(x<minX||x>maxX||z<minZ||z>maxZ||CityProperty.playerPlaced(city,new BlockPos(x,y,z)))return;var p=new BlockPos(x,y,z);if(!chunk.getBlockState(p).isAir())return;city.setBlock(p,Blocks.OAK_SIGN.defaultBlockState(),2);if(chunk.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign){var text=net.minecraft.world.level.block.entity.SignText.EMPTY.asMutable();for(int i=0;i<Math.min(4,lines.length);i++)text.setLine(i,net.minecraft.network.chat.Component.literal(lines[i]));sign.setText(text.asImmutable(),net.minecraft.world.level.block.entity.SignTextSlot.FRONT);sign.setText(text.asImmutable(),net.minecraft.world.level.block.entity.SignTextSlot.BACK);sign.setChanged();}}
    }
    private CityRailway(){}
}
