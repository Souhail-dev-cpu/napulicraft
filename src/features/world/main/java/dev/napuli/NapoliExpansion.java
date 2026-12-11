package dev.napuli;

import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Deterministic, chunk-local city construction. Never requests or writes a neighboring chunk. */
public final class NapoliExpansion {
    static final int REVISION=1;
    private static final int BLOCK_SIZE=40;
    private static final int GEOMETRY_CELL_SHIFT=6;
    private static final int INDEXED_PADDING=22;
    private static final int FRONTAGE_HEADROOM_REVISION = 2;
    static final AttachmentType<Integer> GENERATED=AttachmentRegistry.<Integer>builder().persistent(Codec.INT).buildAndRegister(Napuli.id("atlas_chunk_revision"));
    private static final AttachmentType<Boolean> BUILDING_REFIT=AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_building_refit"));
    private static final AttachmentType<Boolean> SHELLS_FIXED=AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("city_shells_fixed"));
    static final AttachmentType<Boolean> ENTRANCES_FIXED=AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("city_entrances_fixed"));
    static final AttachmentType<Boolean> ARCHITECTURE = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_architecture_v1"));
    static final AttachmentType<Boolean> INTERIORS = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_interiors_v1"));
    static final AttachmentType<Boolean> FRONTAGES = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_frontages_v4"));
    static final AttachmentType<Integer> FRONTAGE_HEADROOM = AttachmentRegistry.<Integer>builder()
            .persistent(Codec.withAlternative(Codec.INT, Codec.BOOL, repaired -> repaired ? 1 : 0))
            .buildAndRegister(Napuli.id("atlas_frontage_headroom"));
    private static final AttachmentType<Boolean> RESIDENTIAL_FINISH = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_residential_finish"));
    private static final AttachmentType<Boolean> ARCADES = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_street_arcades"));
    private static final AttachmentType<Boolean> HOME_DETAILS = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_home_details"));
    private static final AttachmentType<Boolean> NEIGHBORHOOD_FINISH = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_neighborhood_finish"));
    private static final List<String> RESIDENTIAL_DISTRICTS = List.of(
            "pianura", "soccavo", "secondigliano", "ponticelli", "barra", "san_giovanni");
    private static final AttachmentType<Boolean> LEGACY_HOUSE_SECTIONS_FIXED = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_house_sections_v1"));
    static final AttachmentType<Boolean> HOUSE_SECTIONS_FIXED = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("atlas_house_sections_v2"));
    private static final AttachmentType<Long2ObjectOpenHashMap<PendingChunk>> PENDING=AttachmentRegistry.create(Napuli.id("atlas_pending_chunks"));
    private static final class PendingChunk {
        final LevelChunk chunk;
        long retryAt;
        PendingChunk(LevelChunk chunk){this.chunk=chunk;}
    }
    private static final AttachmentType<Set<String>> WALKERS=AttachmentRegistry.<Set<String>>builder().persistent(Codec.STRING.listOf().xmap(Set::copyOf,List::copyOf)).buildAndRegister(Napuli.id("atlas_walkers"));
    private static final int[][] COAST={{-2048,35},{-1920,65},{-1800,215},{-1700,455},{-1550,475},{-1400,450},{-1200,300},{-970,205},{-650,185},{-544,256},{480,135},{900,180},{1400,285},{1750,390},{2048,475}};
    private static final int COAST_START = COAST[0][0];
    private static final double[] COAST_HEIGHTS = new double[COAST[COAST.length - 1][0] - COAST_START + 1];
    static {
        for (int i = 0; i < COAST_HEIGHTS.length; i++) COAST_HEIGHTS[i] = interpolateCoast(COAST_START + i);
    }

    private static final class HeightCache {
        private static final int SIZE = 1 << 14;
        final long[] keys = new long[SIZE];
        final int[] heights = new int[SIZE];
    }
    // The terrain is deterministic. A bounded cache per caller avoids boxing and contention.
    private static final ThreadLocal<HeightCache> HEIGHTS = ThreadLocal.withInitial(HeightCache::new);

    static boolean writable(int x,int z){return NapoliAtlas.EXPANDED.contains(x,z)&&!NapoliAtlas.ORIGINAL.contains(x,z);}
    static double coast(int x) {
        int index = x - COAST_START;
        return index >= 0 && index < COAST_HEIGHTS.length ? COAST_HEIGHTS[index] : interpolateCoast(x);
    }
    private static double interpolateCoast(int x){for(int i=1;i<COAST.length;i++)if(x<=COAST[i][0]){var a=COAST[i-1];var b=COAST[i];return a[1]+(b[1]-a[1])*(double)(x-a[0])/(b[0]-a[0]);}return COAST[COAST.length-1][1];}
    static boolean water(int x,int z){return z>coast(x)&&Math.pow((x+1870)/56.0,2)+Math.pow((z-365)/48.0,2)>1;}
    static int terrain(int x,int z){
        double edge=Math.max(Math.max(NapoliAtlas.ORIGINAL.minX()-x,x-NapoliAtlas.ORIGINAL.maxX()+1),Math.max(NapoliAtlas.ORIGINAL.minZ()-z,z-NapoliAtlas.ORIGINAL.maxZ()+1));
        double hill=hill(x,z,-800,-310,42,420)+hill(x,z,-50,-640,27,240)+hill(x,z,-1480,300,19,260);
        return 63+(int)Math.round(hill*Math.clamp(edge/64,0,1));
    }
    private static double hill(int x,int z,int cx,int cz,int height,int spread){return height*Math.exp(-((double)(x-cx)*(x-cx)+(double)(z-cz)*(z-cz))/(spread*spread));}
    public static int height(int x, int z) {
        if (!writable(x, z)) return legacyHeight(x, z);
        var cache = HEIGHTS.get();
        long key = ChunkPos.pack(x, z);
        int index = (int) it.unimi.dsi.fastutil.HashCommon.mix(key) & (HeightCache.SIZE - 1);
        int previous = cache.heights[index];
        if (previous != 0 && cache.keys[index] == key) return previous;
        int height = CityStreets.adjusted(x, z) ? CityStreets.height(x, z) : legacyHeight(x, z);
        cache.keys[index] = key;
        cache.heights[index] = height;
        return height;
    }
    static int legacyHeight(int x,int z){
        if(NapoliAtlas.ORIGINAL.contains(x,z))return 63;
        var local=Geometry.PLACES.get(geometryCell(x,z));
        if(local!=null)for(var p:local)
            if(!p.original()&&p.near(x,z,7)&&p.kind()!=NapoliAtlas.Kind.PIER)return terrain(p.x(),p.z());
        return water(x,z)?63:terrain(x,z);
    }
    static int revision(LevelChunk chunk){return ((AttachmentTarget)chunk).getAttachedOrElse(GENERATED,0);}
    private static boolean intersects(LevelChunk c){var p=c.getPos();return writable(p.getMinBlockX(),p.getMinBlockZ())||writable(p.getMaxBlockX(),p.getMaxBlockZ());}
    static boolean generate(ServerLevel city,LevelChunk chunk){
        if(CityLifeConfig.settings.preserveExistingMap)return false;
        if(!intersects(chunk)||revision(chunk)>=REVISION)return false;
        // Old, unexplored saves may already contain player buildings outside the former town.
        if(CityProperty.playerBuiltInChunk(city,chunk.getPos())||custom(chunk)){
            chunk.setAttached(ARCADES, true);
            chunk.setAttached(ARCHITECTURE, true);
            chunk.setAttached(INTERIORS, true);
            chunk.setAttached(FRONTAGES, true);
            chunk.setAttached(SHELLS_FIXED, true);
            chunk.setAttached(BUILDING_REFIT,true);
            chunk.setAttached(RESIDENTIAL_FINISH, true);
            ((AttachmentTarget)chunk).setAttached(GENERATED,REVISION);
            ((AttachmentTarget)chunk).setAttached(ENTRANCES_FIXED,true);
            ((AttachmentTarget)chunk).setAttached(CityStreets.GRADED,CityStreets.REVISION);
            return false;
        }
        var w=new Writer(city,chunk);
        for(int x=w.minX;x<=w.maxX;x++)for(int z=w.minZ;z<=w.maxZ;z++){
            if(!writable(x,z))continue;int h=height(x,z);boolean sea=water(x,z);
            boolean promenade=Math.abs(z-coast(x))<5;
            boolean road=nearRoad(x,z,5);
            boolean lane=CityStreets.grid(x,z)||CityStreets.apron(x,z);
            if(sea){w.fill(x,60,z,x,60,z,Blocks.SAND);w.fill(x,61,z,x,63,z,Blocks.WATER);}
            else{w.fill(x,63,z,x,h-1,z,Blocks.TUFF);w.put(x,h,z,promenade?Blocks.SMOOTH_STONE:road||lane?Blocks.POLISHED_ANDESITE:Blocks.GRASS_BLOCK);}
            if(road||promenade||lane&&!sea){
                int floor=sea?65:h;BlockState paving=sea?Blocks.POLISHED_DEEPSLATE.defaultBlockState():CityStreets.paving(x,z);
                w.put(x,floor,z,paving);if(sea&&Math.floorMod(z,12)==0)w.fill(x,60,z,x,64,z,Blocks.STONE_BRICKS);
            }
        }
        // Small blocks with walk-through entrances, upper floors, ladders and usable furniture.
        for(int gx=Math.floorDiv(w.minX,BLOCK_SIZE)-1;gx<=Math.floorDiv(w.maxX,BLOCK_SIZE);gx++)for(int gz=Math.floorDiv(w.minZ,BLOCK_SIZE)-1;gz<=Math.floorDiv(w.maxZ,BLOCK_SIZE);gz++){
            int x=gx*BLOCK_SIZE+9,z=gz*BLOCK_SIZE+9;
            if(w.overlaps(x,z,x+21,z+23)&&houseAllowed(x,z)){int base=legacyHeight(x+11,z+24);int floors=3+Math.floorMod(gx*31+gz,3);w.house(x,base+1,z,22,24,floors,facade(gx+gz));
                if(w.includes(x,z))CityProperty.recordHome(city,new BlockPos(x,base+1,z),new BlockPos(x+21,base+floors*5+1,z+23));
            }
        }
        for(var p:NapoliAtlas.PLACES)if(!p.original()&&landmarkTouches(w,p))w.landmark(p);
        // Pocket gardens between blocks, rather than unbuilt sand at the map's edges.
        for(int x=w.minX;x<=w.maxX;x++)for(int z=w.minZ;z<=w.maxZ;z++)if(writable(x,z)&&!water(x,z)&&Math.floorMod(x,BLOCK_SIZE)==36&&Math.floorMod(z,BLOCK_SIZE)==36&&!nearPlace(x,z,15)&&!nearRoad(x,z,12))w.tree(x,height(x,z)+1,z);
        ((AttachmentTarget)chunk).setAttached(GENERATED,REVISION);
        ((AttachmentTarget)chunk).setAttached(ENTRANCES_FIXED,true);
        CityStreets.fit(city,chunk);
        upgradeArchitecture(city, chunk);
        upgradeInteriors(city, chunk);
        repairFrontages(city, chunk);
        repairShells(city, chunk);
        refitBuildings(city,chunk);
        finishResidences(city, chunk);
        WorkResources.fit(city, chunk);
        DistrictCharacter.fit(city, chunk);
        return true;
    }
    static boolean upgradeArchitecture(ServerLevel city, LevelChunk chunk) {
        if(CityLifeConfig.settings.preserveExistingMap)return false;
        if (!intersects(chunk) || revision(chunk) < REVISION || chunk.getAttachedOrElse(ARCHITECTURE, false)
                || CityProperty.playerBuiltInChunk(city, chunk.getPos())) return false;
        var w = new Writer(city, chunk);
        for (int gx = Math.floorDiv(w.minX, BLOCK_SIZE) - 1; gx <= Math.floorDiv(w.maxX, BLOCK_SIZE); gx++) {
            for (int gz = Math.floorDiv(w.minZ, BLOCK_SIZE) - 1; gz <= Math.floorDiv(w.maxZ, BLOCK_SIZE); gz++) {
                int x = gx * BLOCK_SIZE + 9, z = gz * BLOCK_SIZE + 9;
                if (!w.overlaps(x - 1, z - 1, x + 22, z + 26) || !houseAllowed(x, z)) continue;
                int floors = 3 + Math.floorMod(gx * 31 + gz, 3);
                w.palazzoTrim(x, legacyHeight(x + 11, z + 24) + 1, z, floors, gx + gz);
            }
        }
        for (var place : NapoliAtlas.PLACES) {
            if (!place.original() && w.overlaps(place.x() - place.radius(), place.z() - place.radius(),
                    place.x() + place.radius(), place.z() + place.radius())) w.landmarkTrim(place);
        }
        chunk.setAttached(ARCHITECTURE, true);
        return true;
    }

    static boolean upgradeInteriors(ServerLevel city, LevelChunk chunk) {
        if(CityLifeConfig.settings.preserveExistingMap)return false;
        if (!intersects(chunk) || revision(chunk) < REVISION || chunk.getAttachedOrElse(INTERIORS, false)
                || CityProperty.playerBuiltInChunk(city, chunk.getPos())) return false;
        var w = new Writer(city, chunk);
        var design = new NapoliInteriorLayout((x, y, z, state) -> {
            if (w.includes(x, z) && chunk.getBlockEntity(new BlockPos(x, y, z)) == null) w.put(x, y, z, state);
        });
        for (int gx = Math.floorDiv(w.minX, BLOCK_SIZE) - 1; gx <= Math.floorDiv(w.maxX, BLOCK_SIZE); gx++) {
            for (int gz = Math.floorDiv(w.minZ, BLOCK_SIZE) - 1; gz <= Math.floorDiv(w.maxZ, BLOCK_SIZE); gz++) {
                int x = gx * BLOCK_SIZE + 9, z = gz * BLOCK_SIZE + 9;
                if (!w.overlaps(x, z, x + 21, z + 23) || !houseAllowed(x, z)) continue;
                design.apartmentBlock(x, legacyHeight(x + 11, z + 24) + 1, z, 3 + Math.floorMod(gx * 31 + gz, 3));
            }
        }
        for (var place : NapoliAtlas.PLACES) {
            if (!place.original() && w.overlaps(place.x() - place.radius(), place.z() - place.radius(),
                    place.x() + place.radius(), place.z() + place.radius()))
                design.atlasLandmark(place, height(place.x(), place.z()) + 1);
        }
        for (var home : DistrictLife.homes()) {
            if (!w.includes(home.x() + 8, home.z() + 9)) continue;
            BlockPos shower = CityLivingHomes.use(home, CityLivingHomes.Furniture.SHOWER).block();
            if (w.includes(shower.getX(), shower.getZ()) && !CityProperty.playerPlaced(city, shower)
                    && !CityProperty.playerPlaced(city, shower.above()) && chunk.getBlockEntity(shower) == null
                    && city.isEmptyBlock(shower.above())) NapoliShower.place(city, shower);
        }
        chunk.setAttached(INTERIORS, true);
        return true;
    }

    static boolean repairFrontages(ServerLevel city, LevelChunk chunk) {
        if(CityLifeConfig.settings.preserveExistingMap)return false;
        if (!intersects(chunk) || revision(chunk) < REVISION || chunk.getAttachedOrElse(FRONTAGES, false)
                || CityProperty.playerBuiltInChunk(city, chunk.getPos())) return false;
        var writer = new Writer(city, chunk);
        for (int gx = Math.floorDiv(writer.minX, BLOCK_SIZE) - 1; gx <= Math.floorDiv(writer.maxX, BLOCK_SIZE); gx++) {
            for (int gz = Math.floorDiv(writer.minZ, BLOCK_SIZE) - 1; gz <= Math.floorDiv(writer.maxZ, BLOCK_SIZE); gz++) {
                int x = gx * BLOCK_SIZE + 9, z = gz * BLOCK_SIZE + 9;
                if (writer.overlaps(x, z, x + 21, z + 31) && houseAllowed(x, z))
                    writer.frontage(x, height(x + 11, z + 24) + 1, z, 3 + Math.floorMod(gx * 31 + gz, 3));
            }
        }
        for (var place : NapoliAtlas.PLACES) {
            if (!place.original() && writer.overlaps(place.x() - place.radius(), place.z() - place.radius(),
                    place.x() + place.radius(), place.z() + place.radius())) writer.landmarkSupports(place);
            if (!place.original() && place.kind() != NapoliAtlas.Kind.PIER) writer.walkableArrival(place.arrival());
        }
        chunk.setAttached(FRONTAGES, true);
        return true;
    }

    static void repairFrontageHeadroom(ServerLevel city,LevelChunk chunk) {
        if(CityLifeConfig.settings.preserveExistingMap||!chunk.getAttachedOrElse(FRONTAGES,false)
                ||chunk.getAttachedOrElse(FRONTAGE_HEADROOM,0)>=FRONTAGE_HEADROOM_REVISION
                ||CityProperty.playerBuiltInChunk(city,chunk.getPos()))return;
        var writer=new Writer(city,chunk);
        int gridX=Math.ceilDiv(writer.minX-20,BLOCK_SIZE);
        int gridZ=Math.ceilDiv(writer.minZ-33,BLOCK_SIZE);
        int door=gridX*BLOCK_SIZE+20,porch=gridZ*BLOCK_SIZE+33;
        if(writer.includes(door,porch)&&houseAllowed(door-11,porch-24)) {
            int y=legacyHeight(door,porch)+1;
            var oldCanopy=new BlockPos(door,y+2,porch);
            if (!CityProperty.playerPlaced(city,oldCanopy) && !CityProperty.playerPlaced(city,oldCanopy.above())) {
                var lower = chunk.getBlockState(oldCanopy);
                var upper = chunk.getBlockState(oldCanopy.above());
                if (lower.is(Blocks.SMOOTH_SANDSTONE) && upper.is(Blocks.LANTERN)) {
                    writer.put(door,y+2,porch,Blocks.AIR);
                    writer.put(door,y+3,porch,Blocks.SMOOTH_SANDSTONE);
                    writer.detail(door,y+4,porch,Blocks.LANTERN);
                } else if (lower.is(Blocks.CUT_SANDSTONE) && upper.is(Blocks.SMOOTH_SANDSTONE)
                        && approachRises(door, y, porch)) {
                    writer.put(door,y+2,porch,Blocks.AIR);
                }
            }
        }
        chunk.setAttached(FRONTAGE_HEADROOM, FRONTAGE_HEADROOM_REVISION);
    }

    private static boolean approachRises(int door, int y, int porch) {
        return CityStreets.walkingHeight(door, porch + 1) >= y;
    }

    private static boolean landmarkTouches(Writer w, NapoliAtlas.Place place) {
        int extent=place.radius()+16;
        return w.overlaps(place.x()-extent,place.z()-extent,place.x()+extent,place.z()+extent);
    }

    static void repairShells(ServerLevel city, LevelChunk chunk) {
        if (!intersects(chunk) || revision(chunk)<REVISION || chunk.getAttachedOrElse(SHELLS_FIXED,false)) return;
        if (CityProperty.playerBuiltInChunk(city,chunk.getPos())) return;
        var w=new Writer(city,chunk);
        for (int gx=Math.floorDiv(w.minX,BLOCK_SIZE)-1;gx<=Math.floorDiv(w.maxX,BLOCK_SIZE);gx++) {
            for (int gz=Math.floorDiv(w.minZ,BLOCK_SIZE)-1;gz<=Math.floorDiv(w.maxZ,BLOCK_SIZE);gz++) {
                int x=gx*BLOCK_SIZE+9,z=gz*BLOCK_SIZE+9;
                if (!w.overlaps(x,z,x+21,z+23)||!houseAllowed(x,z)) continue;
                int y=legacyHeight(x+11,z+24)+1, floors=3+Math.floorMod(gx*31+gz,3);
                Block wall=facade(gx+gz);
                int roof=y+floors*5;
                for(int bx=Math.max(x,w.minX);bx<=Math.min(x+21,w.maxX);bx++)
                    for(int bz=Math.max(z,w.minZ);bz<=Math.min(z+23,w.maxZ);bz++){
                        if(bx==x||bx==x+21||bz==z||bz==z+23) for(int by=y;by<roof;by++){
                            if(bz==z+23&&bx==x+11&&by<y+2)continue;
                            boolean window=(by-y)%5>=1&&(by-y)%5<=2
                                    && ((bz==z||bz==z+23)&&bx>=x+3&&bx<x+20&&(bx-x-3)%4==0
                                    || (bx==x||bx==x+21)&&bz>=z+4&&bz<z+22&&(bz-z-4)%5==0);
                            w.detail(bx,by,bz,window?Blocks.GLASS:wall);
                        }
                        w.detail(bx,roof,bz,Blocks.BRICK_SLAB);
                        w.detail(bx,y-1,bz,Blocks.STONE_BRICKS);
                    }
                var door=new BlockPos(x+11,y,z+23);
                if(w.includes(door.getX(),door.getZ()))ensureDoor(city,door,Direction.SOUTH);
            }
        }
        chunk.setAttached(SHELLS_FIXED,true);
    }

    /**
     * A previously skipped or interrupted chunk can leave an entire corner of a palazzo open.
     * Restore only vacant cells from the final plan, after verifying the neighboring building or its saved bounds.
     */
    static int repairHouseSections(ServerLevel city, LevelChunk chunk) {
        chunk.removeAttached(LEGACY_HOUSE_SECTIONS_FIXED);
        if (!intersects(chunk) || revision(chunk) < REVISION || chunk.getAttachedOrElse(HOUSE_SECTIONS_FIXED, false)
                || CityProperty.playerBuiltInChunk(city, chunk.getPos())) return 0;
        var writer = new Writer(city, chunk);
        int count = 0;
        boolean pendingEvidence = false;
        for (int gx = Math.floorDiv(writer.minX, BLOCK_SIZE) - 1; gx <= Math.floorDiv(writer.maxX, BLOCK_SIZE); gx++) {
            for (int gz = Math.floorDiv(writer.minZ, BLOCK_SIZE) - 1; gz <= Math.floorDiv(writer.maxZ, BLOCK_SIZE); gz++) {
                int x = gx * BLOCK_SIZE + 9, z = gz * BLOCK_SIZE + 9;
                if (!writer.overlaps(x, z, x + 21, z + 23) || !houseAllowed(x, z)) continue;
                int y = legacyHeight(x + 11, z + 24) + 1;
                int floors = 3 + Math.floorMod(gx * 31 + gz, 3);
                int damage = houseDamage(writer, x, y, z, floors);
                if (damage == 0) continue;
                if (!houseWritten(city, x, y, z, floors)) {
                    pendingEvidence = true;
                    continue;
                }

                Map<BlockPos, BlockState> plan = new LinkedHashMap<>();
                var planner = new Writer(city, chunk, plan);
                Block wall = facade(gx + gz);
                planner.house(x, y, z, 22, 24, floors, wall);
                new NapoliInteriorLayout(planner::put).apartmentBlock(x, y, z, floors);
                for (var entry : plan.entrySet()) {
                    BlockPos pos = entry.getKey();
                    BlockState state = entry.getValue();
                    if (state.isAir() || chunk.getBlockEntity(pos) != null) continue;
                    int offset = pos.getY() - y;
                    boolean floor = offset == -1 || offset >= 0 && offset % 5 == 4 || offset == floors * 5;
                    boolean perimeter = pos.getX() == x || pos.getX() == x + 21 || pos.getZ() == z || pos.getZ() == z + 23;
                    if (damage == 1 && !floor && !perimeter) continue;
                    var old = chunk.getBlockState(pos);
                    if (!old.isAir() && !(offset == -1 && (old.is(Blocks.SAND) || old.is(Blocks.SANDSTONE)))) continue;
                    writer.put(pos.getX(), pos.getY(), pos.getZ(), state);
                    count++;
                }
                writer.palazzoTrim(x, y, z, floors, gx + gz);
                writer.frontage(x, y, z, floors);
                writer.refitPalazzo(x, y, z, floors, wall);
                NapoliResidentialFinish.atlas(city, pos -> writer.includes(pos.getX(), pos.getZ()), x, y, z, floors);
                for (var home : CityLivingHomes.inChunk(chunk.getPos())) {
                    if (home.x() != x || home.z() != z) continue;
                    CityArchitecture.fitAddedHome(city, chunk, home);
                    NapoliHomeDecor.fitAddedHome(city, chunk, home);
                }
                NapoliHomeDetails.atlas(city, pos -> writer.includes(pos.getX(), pos.getZ()),
                        x, y, z, floors, atlasShop(x, z));
            }
        }
        if (!pendingEvidence) chunk.setAttached(HOUSE_SECTIONS_FIXED, true);
        return count;
    }

    private static int houseDamage(Writer w, int x, int y, int z, int floors) {
        int missingSections = 0, missingRoof = 0, missingFacade = 0;
        var cursor = new BlockPos.MutableBlockPos();
        for (int px = Math.max(x, w.minX); px <= Math.min(x + 21, w.maxX); px++) {
            for (int pz = Math.max(z, w.minZ); pz <= Math.min(z + 23, w.maxZ); pz++) {
                boolean roofMissing = w.chunk.getBlockState(cursor.set(px, y + floors * 5, pz)).isAir();
                if (roofMissing) {
                    missingRoof++;
                    if (w.chunk.getBlockState(cursor.set(px, y + 4, pz)).isAir()
                            && w.chunk.getBlockState(cursor.set(px, y + 9, pz)).isAir()) missingSections++;
                }
                if (px != x && px != x + 21 && pz != z && pz != z + 23) continue;
                for (int storey = 0; storey < floors; storey++) {
                    int base = y + storey * 5;
                    // The blank lintel and the blank floor band together identify a missing face,
                    // independently of the window or doorway at the same column.
                    if (w.chunk.getBlockState(cursor.set(px, base + 3, pz)).isAir()
                            && w.chunk.getBlockState(cursor.set(px, base + 4, pz)).isAir()) missingFacade++;
                }
                if (missingSections >= 4) return 2;
            }
        }
        return missingRoof >= 3 || missingFacade >= 2 ? 1 : 0;
    }

    private static boolean houseWritten(ServerLevel city, int x, int y, int z, int floors) {
        if (CityProperty.home(city, new BlockPos(x, y, z))) return true;
        var chunks = city.getChunkSource();
        for (int dx : new int[] {2, 18}) {
            for (int dz : new int[] {2, 20}) {
                var anchor = new BlockPos(x + dx, y + 4, z + dz);
                var chunk = chunks.getChunkNow(anchor.getX() >> 4, anchor.getZ() >> 4);
                if (chunk == null || !chunk.getBlockState(anchor).is(Blocks.SPRUCE_PLANKS)) continue;
                var roof = chunk.getBlockState(anchor.atY(y + floors * 5));
                if (roof.is(Blocks.BRICK_SLAB) || roof.is(CityMaterials.COPPI_SLAB) || roof.is(CityMaterials.COPPI))
                    return true;
            }
        }
        return false;
    }

    private static void revisitHouseNeighbours(ServerLevel city, LevelChunk chunk, Long2ObjectOpenHashMap<PendingChunk> pending) {
        var pos = chunk.getPos();
        for (int x = pos.x() - 1; x <= pos.x() + 1; x++) {
            for (int z = pos.z() - 1; z <= pos.z() + 1; z++) {
                if (x == pos.x() && z == pos.z()) continue;
                var neighbour = city.getChunkSource().getChunkNow(x, z);
                if (neighbour != null && intersects(neighbour) && revision(neighbour) >= REVISION
                        && !neighbour.getAttachedOrElse(HOUSE_SECTIONS_FIXED, false))
                    pending.computeIfAbsent(neighbour.getPos().pack(),ignored->new PendingChunk(neighbour));
            }
        }
    }


    static void ensureDoor(ServerLevel city, BlockPos lower, Direction facing) {
        var upper=lower.above();
        if (CityProperty.playerPlaced(city,lower)||CityProperty.playerPlaced(city,upper)) return;
        var bottom=city.getBlockState(lower);var top=city.getBlockState(upper);
        if ((!bottom.isAir()&&!(bottom.getBlock() instanceof DoorBlock))
                ||(!top.isAir()&&!(top.getBlock() instanceof DoorBlock)))return;
        if (bottom.getBlock() instanceof DoorBlock&&top.getBlock()==bottom.getBlock()
                &&bottom.getValue(DoorBlock.HALF)==DoubleBlockHalf.LOWER
                &&top.getValue(DoorBlock.HALF)==DoubleBlockHalf.UPPER)return;
        if (!city.getBlockState(lower.below()).isFaceSturdy(city,lower.below(),Direction.UP)) return;
        var door=Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING,facing);
        city.setBlock(lower,door.setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        city.setBlock(upper,door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
    }

    private static final class FacadeSettings {
        static final net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings PORTAL =
                new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings();
    }

    static void refitPortal(ServerLevel city,BlockPos origin,java.util.function.Predicate<BlockPos> includes) {
        var template=city.getStructureTemplateManager().get(Napuli.id("portale_piperno"));
        if(template.isEmpty())return;
        for(var material:List.of(Blocks.POLISHED_DEEPSLATE,Blocks.POLISHED_ANDESITE,Blocks.SMOOTH_SANDSTONE_SLAB,Blocks.CUT_SANDSTONE))
            for(var part:template.get().filterBlocks(origin,FacadeSettings.PORTAL,material)){
                var pos=part.pos();
                if(includes.test(pos)&&city.isEmptyBlock(pos)&&!CityProperty.playerPlaced(city,pos))
                    city.setBlock(pos,part.state(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            }
    }

    static void refitRegisteredHomes(ServerLevel city) {
        for(var home:NapoliMergellina.allHouses()) {
            var front=home.entrance();
            if(city.getBlockState(front.north()).getBlock() instanceof DoorBlock)
                refitPortal(city,front.west(2),pos->true);
        }
    }

    static void refitBuildings(ServerLevel city,LevelChunk chunk) {
        if(!intersects(chunk)||revision(chunk)<REVISION||chunk.getAttachedOrElse(BUILDING_REFIT,false))return;
        if(CityProperty.playerBuiltInChunk(city,chunk.getPos()))return;
        var w=new Writer(city,chunk);
        for(int gx=Math.floorDiv(w.minX,BLOCK_SIZE)-1;gx<=Math.floorDiv(w.maxX,BLOCK_SIZE);gx++)
            for(int gz=Math.floorDiv(w.minZ,BLOCK_SIZE)-1;gz<=Math.floorDiv(w.maxZ,BLOCK_SIZE);gz++){
                int x=gx*BLOCK_SIZE+9,z=gz*BLOCK_SIZE+9;
                if(!w.overlaps(x-1,z-1,x+22,z+25)||!houseAllowed(x,z))continue;
                int y=legacyHeight(x+11,z+24)+1;
                w.refitPalazzo(x,y,z,3+Math.floorMod(gx*31+gz,3),facade(gx+gz));
            }
        for(var place:NapoliAtlas.PLACES)
            if(!place.original()&&landmarkTouches(w,place))w.refitPublicFacade(place);
        chunk.setAttached(BUILDING_REFIT,true);
    }

    private static void finishResidences(ServerLevel city, LevelChunk chunk) {
        if (!intersects(chunk) || revision(chunk) < REVISION || chunk.getAttachedOrElse(RESIDENTIAL_FINISH, false)
                || CityProperty.playerBuiltInChunk(city, chunk.getPos())) return;
        var writer = new Writer(city, chunk);
        for (int gx = Math.floorDiv(writer.minX, BLOCK_SIZE) - 1; gx <= Math.floorDiv(writer.maxX, BLOCK_SIZE); gx++) {
            for (int gz = Math.floorDiv(writer.minZ, BLOCK_SIZE) - 1; gz <= Math.floorDiv(writer.maxZ, BLOCK_SIZE); gz++) {
                int x = gx * BLOCK_SIZE + 9, z = gz * BLOCK_SIZE + 9;
                if (!writer.overlaps(x, z, x + 21, z + 23) || !houseAllowed(x, z)) continue;
                NapoliResidentialFinish.atlas(city, pos -> writer.includes(pos.getX(), pos.getZ()),
                        x, legacyHeight(x + 11, z + 24) + 1, z, 3 + Math.floorMod(gx * 31 + gz, 3));
            }
        }
        chunk.setAttached(RESIDENTIAL_FINISH, true);
    }

    private static void finishHomeDetails(ServerLevel city, LevelChunk chunk) {
        if (!intersects(chunk) || revision(chunk) < REVISION || chunk.getAttachedOrElse(HOME_DETAILS, false)
                || CityProperty.playerBuiltInChunk(city, chunk.getPos())) return;
        var writer = new Writer(city, chunk);
        for (int gx = Math.floorDiv(writer.minX, BLOCK_SIZE) - 1; gx <= Math.floorDiv(writer.maxX, BLOCK_SIZE); gx++) {
            for (int gz = Math.floorDiv(writer.minZ, BLOCK_SIZE) - 1; gz <= Math.floorDiv(writer.maxZ, BLOCK_SIZE); gz++) {
                int x = gx * BLOCK_SIZE + 9, z = gz * BLOCK_SIZE + 9;
                if (!writer.overlaps(x - 1, z - 1, x + 22, z + 24) || !houseAllowed(x, z)) continue;
                NapoliHomeDetails.atlas(city, pos -> writer.includes(pos.getX(), pos.getZ()), x,
                        legacyHeight(x + 11, z + 24) + 1, z, 3 + Math.floorMod(gx * 31 + gz, 3), atlasShop(x, z));
            }
        }
        chunk.setAttached(HOME_DETAILS, true);
    }

    private static boolean atlasShop(int x, int z) {
        return DistrictLife.districts().stream().anyMatch(d -> d.business().x() == x && d.business().z() == z);
    }

    // Covered street-front galleries share the house wall and leave its central doorway open.
    private static void finishArcades(ServerLevel city, LevelChunk chunk) {
        if (!intersects(chunk) || revision(chunk) < REVISION || chunk.getAttachedOrElse(ARCADES, false)
                || CityProperty.playerBuiltInChunk(city, chunk.getPos())) return;
        var w = new Writer(city, chunk);
        for (int gx = Math.floorDiv(w.minX, BLOCK_SIZE) - 1; gx <= Math.floorDiv(w.maxX, BLOCK_SIZE); gx++) {
            for (int gz = Math.floorDiv(w.minZ, BLOCK_SIZE) - 1; gz <= Math.floorDiv(w.maxZ, BLOCK_SIZE); gz++) {
                int x = gx * BLOCK_SIZE + 9, z = gz * BLOCK_SIZE + 9;
                if (!w.overlaps(x, z + 24, x + 21, z + 26) || !houseAllowed(x, z)) continue;
                int y = legacyHeight(x + 11, z + 24) + 1;
                Block cornice = (gx + gz) % 2 == 0 ? Blocks.SMOOTH_SANDSTONE_SLAB : Blocks.STONE_BRICK_SLAB;
                for (int dx = 0; dx < 22; dx++) {
                    if (dx >= 8 && dx <= 14) continue;
                    for (int dz = 24; dz <= 26; dz++) {
                        int bx = x + dx, bz = z + dz;
                        if (!w.includes(bx, bz)) continue;
                        BlockPos foot = new BlockPos(bx, y, bz);
                        if (!chunk.getBlockState(foot.below()).isSolidRender()) continue;
                        if (!chunk.getBlockState(foot.above(3)).isAir()) continue;
                        if (dz == 26 && (dx == 0 || dx == 7 || dx == 15 || dx == 21)) {
                            if (!chunk.getBlockState(foot).isAir() || !chunk.getBlockState(foot.above()).isAir()
                                    || !chunk.getBlockState(foot.above(2)).isAir()) continue;
                            w.fill(bx, y, bz, bx, y + 2, bz, Blocks.SMOOTH_SANDSTONE);
                        }
                        w.put(bx, y + 3, bz, cornice);
                    }
                }
            }
        }
        chunk.setAttached(ARCADES, true);
    }

    private static void finishNeighborhood(ServerLevel city, LevelChunk chunk) {
        if (!intersects(chunk) || revision(chunk) < REVISION || chunk.getAttachedOrElse(NEIGHBORHOOD_FINISH, false)
                || CityProperty.playerBuiltInChunk(city, chunk.getPos())) return;
        var w = new Writer(city, chunk);
        for (int gx = Math.floorDiv(w.minX, BLOCK_SIZE) - 1; gx <= Math.floorDiv(w.maxX, BLOCK_SIZE); gx++) {
            for (int gz = Math.floorDiv(w.minZ, BLOCK_SIZE) - 1; gz <= Math.floorDiv(w.maxZ, BLOCK_SIZE); gz++) {
                int x = gx * BLOCK_SIZE + 9, z = gz * BLOCK_SIZE + 9;
                if (!w.overlaps(x, z, x + 21, z + 27) || !houseAllowed(x, z)) continue;
                for (int district = 0; district < RESIDENTIAL_DISTRICTS.size(); district++) {
                    var place = NapoliAtlas.find(RESIDENTIAL_DISTRICTS.get(district));
                    if (!place.near(x+11, z+12, 125)) continue;
                    int floor = legacyHeight(x+11,z+24)+1, floors = 3 + Math.floorMod(gx * 31 + gz, 3);
                    int civic = 11 + 2 * (gx - Math.floorDiv(place.x(), BLOCK_SIZE))
                            + Math.floorMod(gz, 2);
                    NapoliResidentialFinish.neighborhood(city, chunk, place.district(), district,
                            x, floor, z, floors, civic);
                    break;
                }
            }
        }
        chunk.setAttached(NEIGHBORHOOD_FINISH, true);
    }

    private static boolean custom(LevelChunk c){for(int x=c.getPos().getMinBlockX();x<=c.getPos().getMaxBlockX();x++)for(int z=c.getPos().getMinBlockZ();z<=c.getPos().getMaxBlockZ();z++)if(writable(x,z)&&c.getHeight(Heightmap.Types.WORLD_SURFACE,x&15,z&15)>63)return true;return !c.getBlockEntities().isEmpty();}
    static boolean nearPlace(int x, int z, int radius) {
        var local = radius<=INDEXED_PADDING?Geometry.PLACES.get(geometryCell(x,z)):NapoliAtlas.PLACES;
        if(local!=null)for (var place : local) if (place.near(x, z, radius)) return true;
        return false;
    }

    private record RoadSegment(int minX, int maxX, int minZ, int maxZ, int x, int z, double dx, double dz, double lengthSquared) {
        static RoadSegment between(NapoliAtlas.Road road) {
            var from = NapoliAtlas.find(road.from());
            var to = NapoliAtlas.find(road.to());
            double dx = to.x() - from.x(), dz = to.z() - from.z();
            return new RoadSegment(Math.min(from.x(), to.x()), Math.max(from.x(), to.x()),
                    Math.min(from.z(), to.z()), Math.max(from.z(), to.z()), from.x(), from.z(), dx, dz, dx * dx + dz * dz);
        }
        boolean near(int px, int pz, int radius) {
            if (px < minX - radius || px > maxX + radius || pz < minZ - radius || pz > maxZ + radius) return false;
            double t = Math.clamp(((px - x) * dx + (pz - z) * dz) / lengthSquared, 0, 1);
            return Math.hypot(px-x-t*dx,pz-z-t*dz)<radius;
        }
    }
    private static final class Geometry {
        static final List<RoadSegment> SEGMENTS=NapoliAtlas.ROADS.stream().map(RoadSegment::between).toList();
        static final Long2ObjectOpenHashMap<List<RoadSegment>> ROADS=new Long2ObjectOpenHashMap<>();
        static final Long2ObjectOpenHashMap<List<NapoliAtlas.Place>> PLACES=new Long2ObjectOpenHashMap<>();
        static {
            for(var road:SEGMENTS)index(ROADS,road.minX()-INDEXED_PADDING,road.minZ()-INDEXED_PADDING,
                    road.maxX()+INDEXED_PADDING,road.maxZ()+INDEXED_PADDING,road);
            for(var place:NapoliAtlas.PLACES){
                int radius=place.radius()+INDEXED_PADDING;
                index(PLACES,place.x()-radius,place.z()-radius,place.x()+radius,place.z()+radius,place);
            }
        }

        private static <T> void index(Long2ObjectOpenHashMap<List<T>> index,int minX,int minZ,int maxX,int maxZ,T entry){
            for(int x=minX>>GEOMETRY_CELL_SHIFT;x<=maxX>>GEOMETRY_CELL_SHIFT;x++)
                for(int z=minZ>>GEOMETRY_CELL_SHIFT;z<=maxZ>>GEOMETRY_CELL_SHIFT;z++)
                    index.computeIfAbsent(ChunkPos.pack(x,z),ignored->new ArrayList<>()).add(entry);
        }
    }

    private static long geometryCell(int x,int z){
        return ChunkPos.pack(x>>GEOMETRY_CELL_SHIFT,z>>GEOMETRY_CELL_SHIFT);
    }
    static boolean nearRoad(int x, int z, int radius) {
        var local=radius<=INDEXED_PADDING?Geometry.ROADS.get(geometryCell(x,z)):Geometry.SEGMENTS;
        if(local!=null)for (var road : local) if (road.near(x, z, radius)) return true;
        return false;
    }
    private static boolean clearLanding(int x,int z){for(var p:NapoliAtlas.PLACES)if(p.x()>=x-3&&p.x()<=x+25&&p.approachZ()>=z-3&&p.approachZ()<=z+29)return false;return true;}
    static boolean houseAllowed(int x,int z){return writable(x-4,z-4)&&writable(x+27,z+29)&&!water(x,z)&&!water(x+22,z+24)&&!nearPlace(x+11,z+12,15)&&!nearRoad(x+11,z+12,22)&&clearLanding(x,z)&&Math.abs(z-coast(x))>30&&Math.abs(legacyHeight(x,z)-legacyHeight(x+22,z+24))<12;}
    private static Block facade(int value){return switch(Math.floorMod(value,5)){case 0->Blocks.TERRACOTTA;case 1->block("yellow_terracotta");case 2->block("pink_terracotta");case 3->Blocks.BRICKS;default->Blocks.SMOOTH_SANDSTONE;};}
    private static Block block(String id){return CityBlocks.vanilla(id);}

    /** Repairs only the old doorway template in the supplied loaded chunk, once per save. */
    static int repairEntrances(ServerLevel city,LevelChunk chunk){
        if(CityLifeConfig.settings.preserveExistingMap)return 0;
        if(((AttachmentTarget)chunk).getAttachedOrElse(ENTRANCES_FIXED,false))return 0;
        int changed=0;var cp=chunk.getPos();
        if(revision(chunk)>=REVISION){
            for(int gx=Math.floorDiv(cp.getMinBlockX(),BLOCK_SIZE)-1;gx<=Math.floorDiv(cp.getMaxBlockX(),BLOCK_SIZE);gx++)
                for(int gz=Math.floorDiv(cp.getMinBlockZ(),BLOCK_SIZE)-1;gz<=Math.floorDiv(cp.getMaxBlockZ(),BLOCK_SIZE);gz++){
                    int x=gx*BLOCK_SIZE+9,z=gz*BLOCK_SIZE+9;
                    if(houseAllowed(x,z))changed+=repairEntrance(city,chunk,new BlockPos(x+11,legacyHeight(x+11,z+24)+1,z+23),facade(gx+gz),true);
                }
        }
        for(var h:CityLivingHomes.inChunk(cp))if(!h.id().startsWith("atlas_")&&h.style()>=0){
            var door=h.entrance().north();if(!ChunkPos.containing(door).equals(cp))continue;
            var wall=chunk.getBlockState(door.above(3)).getBlock();
            if(wall==h.wall()||wall==CityMaterials.facade(h.id().hashCode()))changed+=repairEntrance(city,chunk,door,wall,false);
        }
        ((AttachmentTarget)chunk).setAttached(ENTRANCES_FIXED,true);
        return changed;
    }

    private static int repairEntrance(ServerLevel city,LevelChunk chunk,BlockPos door,Block wall,boolean wide){
        if(!ChunkPos.containing(door).equals(chunk.getPos()))return 0;
        var lower=chunk.getBlockState(door);var upper=chunk.getBlockState(door.above());
        if(!lower.is(Blocks.OAK_DOOR)||lower.getValue(DoorBlock.HALF)!=DoubleBlockHalf.LOWER
                ||lower.getValue(DoorBlock.FACING)!=Direction.SOUTH||!upper.is(Blocks.OAK_DOOR)
                ||upper.getValue(DoorBlock.HALF)!=DoubleBlockHalf.UPPER
                ||upper.getValue(DoorBlock.FACING)!=lower.getValue(DoorBlock.FACING)
                ||!chunk.getBlockState(door.above(3)).is(wall))return 0;
        boolean finished=wide&&chunk.getBlockState(door.west(2)).is(Blocks.POLISHED_ANDESITE)&&chunk.getBlockState(door.east(2)).is(Blocks.POLISHED_ANDESITE);
        if(wide&&!finished&&(!chunk.getBlockState(door.west(2)).is(wall)||!chunk.getBlockState(door.east(2)).is(wall)))return 0;
        Block frame=finished?Blocks.POLISHED_DEEPSLATE:wall;
        int radius=wide?1:0;
        for(int dx=-radius;dx<=radius;dx++)for(int dy=0;dy<=2;dy++){
            var p=door.offset(dx,dy,0);
            if(!ChunkPos.containing(p).equals(chunk.getPos())||CityProperty.playerPlaced(city,p)||chunk.getBlockEntity(p)!=null)return 0;
            if((dx!=0||dy==2)&&!chunk.getBlockState(p).isAir()&&!chunk.getBlockState(p).is(frame))return 0;
        }
        int changed=0;
        for(int dx=-radius;dx<=radius;dx++)for(int dy=0;dy<=2;dy++)if(dx!=0||dy==2){
            var p=door.offset(dx,dy,0);
            if(chunk.getBlockState(p).isAir()){city.setBlock(p,frame.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);changed++;}
        }
        return changed;
    }
    static void register(){
        NapoliGround.register();
        // CHUNK_LOAD runs before the full-chunk future is completed. Editing through Level there
        // would wait on that same future; defer until the next server tick and cap the work per tick.
        ServerChunkEvents.CHUNK_LOAD.register((city, chunk, newlyGenerated) -> {
            if (city.dimension() != NapoliMap.LEVEL || CityLifeConfig.settings.preserveExistingMap) return;
            boolean atlas = NapoliAtlas.EXPANDED.contains(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ());
            if (atlas || !chunk.getAttachedOrElse(NapoliGround.FINISHED, false)) {
                var pending = city.getAttachedOrCreate(PENDING,Long2ObjectOpenHashMap::new);
                pending.put(chunk.getPos().pack(),new PendingChunk(chunk));
                if (atlas) revisitHouseNeighbours(city, chunk, pending);
            }
        });
        ServerChunkEvents.CHUNK_UNLOAD.register((city,chunk)->{
            var pending=city.getAttached(PENDING);
            if(pending==null)return;
            long key=chunk.getPos().pack();
            var queued=pending.get(key);
            if(queued!=null&&queued.chunk==chunk)pending.remove(key);
        });
        ServerTickEvents.START_SERVER_TICK.register(server->{var city=server.getLevel(NapoliMap.LEVEL);if(city==null)return;if(CityLifeConfig.settings.preserveExistingMap){city.removeAttached(PENDING);return;}var pending=city.getAttached(PENDING);if(pending==null||pending.isEmpty())return;
            boolean busy = CityLoading.pressure();
            if (busy && server.getTickCount() % 3 != 0) return;
            int limit = busy ? 1 : 4;
            long now=city.getGameTime();
            var batch=nextChunks(city,pending,limit,now);
            long began=System.nanoTime();int processed=0;
            for(var queued:batch){
                if(queued==null||processed>0&&System.nanoTime()-began>6_000_000)break;
                var chunk=queued.chunk;
                var loaded=city.getChunkSource().getChunkNow(chunk.getPos().x(),chunk.getPos().z());
                if(loaded==null){
                    queued.retryAt=now+10;
                    continue;
                }
                pending.remove(chunk.getPos().pack(),queued);
                if(loaded!=chunk)continue;
                processed++;
                if (!NapoliAtlas.EXPANDED.contains(chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ())) {
                    NapoliGround.finish(city, chunk);
                    continue;
                }
                if (generate(city, chunk)) revisitHouseNeighbours(city, chunk, pending);
                repairEntrances(city,chunk);
                // Grade saved streets before facade details can occupy the terrain being repaired.
                CityStreets.fit(city,chunk);
                upgradeArchitecture(city,chunk);
                upgradeInteriors(city,chunk);
                repairFrontages(city,chunk);
                repairFrontageHeadroom(city,chunk);
                repairShells(city,chunk);
                refitBuildings(city,chunk);
                finishResidences(city, chunk);
                repairHouseSections(city, chunk);
                finishNeighborhood(city, chunk);
                finishArcades(city, chunk);
                DistrictLife.fit(city,chunk);
                CityArchitecture.fit(city,chunk);
                CityRailway.fit(city,chunk);
                WorkResources.fit(city,chunk);
                CityPlayerImprovements.parking(city,chunk);
                DistrictCharacter.fit(city,chunk);
                finishHomeDetails(city, chunk);
                NapoliFootballLink.fit(city,chunk);
                NapoliGround.finish(city, chunk);
            }
        });
    }

    private static PendingChunk[] nextChunks(ServerLevel city,Long2ObjectOpenHashMap<PendingChunk> pending,int limit,long now){
        var closest=new PendingChunk[limit];
        var distances=new double[limit];
        Arrays.fill(distances,Double.POSITIVE_INFINITY);
        var players=city.players();
        int size=0;
        for(var queued:pending.values()){
            if(queued.retryAt>now)continue;
            if(players.isEmpty()){
                closest[size++]=queued;
                if(size==limit)break;
                continue;
            }
            var pos=queued.chunk.getPos();
            double distance=Double.POSITIVE_INFINITY;
            for(var player:players){
                double dx=player.getBlockX()-pos.getMiddleBlockX(),dy=player.getBlockY()-64;
                double dz=player.getBlockZ()-pos.getMiddleBlockZ();
                distance=Math.min(distance,dx*dx+dy*dy+dz*dz);
            }
            if(distance>=distances[limit-1])continue;
            int slot=limit-1;
            while(slot>0&&distance<distances[slot-1]){
                closest[slot]=closest[slot-1];
                distances[slot]=distances[slot-1];
                slot--;
            }
            closest[slot]=queued;
            distances[slot]=distance;
        }
        return closest;
    }

    private static final class Writer {
        final ServerLevel city;final LevelChunk chunk;final int minX,maxX,minZ,maxZ;
        final Map<BlockPos, BlockState> plan;
        private final BlockPos.MutableBlockPos scratch = new BlockPos.MutableBlockPos();
        Writer(ServerLevel city, LevelChunk chunk) { this(city, chunk, null); }
        Writer(ServerLevel city, LevelChunk chunk, Map<BlockPos, BlockState> plan) {
            this.city = city;
            this.chunk = chunk;
            this.plan = plan;
            var p = chunk.getPos();
            minX = p.getMinBlockX();
            maxX = p.getMaxBlockX();
            minZ = p.getMinBlockZ();
            maxZ = p.getMaxBlockZ();
        }
        boolean includes(int x,int z){return x>=minX&&x<=maxX&&z>=minZ&&z<=maxZ;}
        boolean overlaps(int x, int z, int endX, int endZ) {
            return x <= maxX && endX >= minX && z <= maxZ && endZ >= minZ;
        }

        private void detail(int x, int y, int z, Block block) {
            if (!includes(x, z) || !writable(x, z)) return;
            BlockPos pos = new BlockPos(x, y, z);
            if (city.isEmptyBlock(pos)) put(x, y, z, block);
        }

        private void detailBand(int x, int y, int z, int endX, Block block) {
            for (int px = Math.max(x, minX); px <= Math.min(endX, maxX); px++) detail(px, y, z, block);
        }

        void refitPalazzo(int x,int y,int z,int floors,Block wall){
            int front=z+23,roof=y+floors*5;
            var headroom = approachRises(x+11, y, front+1) ? new BlockPos(x+11, y+2, front+1) : null;
            refitPortal(city, new BlockPos(x+9, y, front+1),
                    pos -> includes(pos.getX(), pos.getZ()) && writable(pos.getX(), pos.getZ()) && !pos.equals(headroom));
            for(int px=x;px<=x+21;px++){
                replaceExterior(px,y,z,wall,Blocks.POLISHED_ANDESITE);
                replaceExterior(px,y,front,wall,Blocks.POLISHED_ANDESITE);
                detail(px,roof,z-1,Blocks.CUT_SANDSTONE_SLAB);
            }
            for(int pz=z;pz<=front;pz++){
                replaceExterior(x,y,pz,wall,Blocks.POLISHED_ANDESITE);
                replaceExterior(x+21,y,pz,wall,Blocks.POLISHED_ANDESITE);
                detail(x-1,roof,pz,Blocks.CUT_SANDSTONE_SLAB);
                detail(x+22,roof,pz,Blocks.CUT_SANDSTONE_SLAB);
            }
            for(int floor=0;floor<floors;floor++)
                for(int wx=x+3;wx<x+20;wx+=4)
                    detail(wx,y+floor*5,z-1,Blocks.SMOOTH_SANDSTONE_SLAB);
        }

        void refitPublicFacade(NapoliAtlas.Place p){
            int x=p.x(),z=p.z(),y=height(x,z)+1;
            int width,front,top;
            switch(p.kind()){
                case PALACE -> {width=p.id().equals("albergo")?96:p.id().equals("capodimonte")?84:52;front=z+19;top=y+23;}
                case CHURCH -> {width=32;front=z+15;top=y+22;}
                case MUSEUM -> {width=(p.radius()-6)*2;front=z+19;top=y+21;}
                default -> {return;}
            }
            int left=x-width/2;
            detailBand(left,top,front+1,left+width-1,Blocks.SMOOTH_QUARTZ_SLAB);
            for(int px=left+2;px<left+width-1;px+=5){
                if(Math.abs(px-x)<4)continue;
                detail(px,y+2,front+1,Blocks.POLISHED_ANDESITE_SLAB);
            }
        }

        private void replaceExterior(int x,int y,int z,Block original,Block replacement){
            if(!includes(x,z)||!writable(x,z))return;
            var pos=new BlockPos(x,y,z);
            if(chunk.getBlockState(pos).is(original))put(x,y,z,replacement);
        }


        void palazzoTrim(int x, int y, int z, int floors, int variant) {
            int front = z + 23, roof = y + floors * 5;
            Block trim = variant % 3 == 0 ? Blocks.CUT_SANDSTONE_SLAB : Blocks.SMOOTH_STONE_SLAB;
            Block shutters = variant % 2 == 0 ? Blocks.DARK_OAK_TRAPDOOR : Blocks.SPRUCE_TRAPDOOR;
            detailBand(x - 1, roof, front + 1, x + 22, trim);
            detailBand(x, y + 4, front + 1, x + 21, trim);
            for (int f = 1; f < floors; f++) {
                int level = y + f * 5;
                for (int wx = x + 3; wx < x + 20; wx += 4) {
                    detailBand(wx - 1, level, front + 1, wx + 1, trim);
                    detailBand(wx - 1, level, front + 2, wx + 1, trim);
                    detailBand(wx - 1, level + 1, front + 2, wx + 1, Blocks.IRON_BARS);
                    for (int side : new int[]{-1, 1}) {
                        var shutter = shutters.defaultBlockState().setValue(BlockStateProperties.OPEN, true)
                                .setValue(BlockStateProperties.HORIZONTAL_FACING, side < 0 ? Direction.EAST : Direction.WEST);
                        for (int row = 1; row <= 2; row++) {
                            BlockPos pos = new BlockPos(wx + side, level + row, front + 1);
                            if (includes(pos.getX(), pos.getZ()) && city.isEmptyBlock(pos)) put(pos.getX(), pos.getY(), pos.getZ(), shutter);
                        }
                    }
                    if (Math.floorMod(wx + level, 3) == 0) detail(wx, level + 1, front + 1, Blocks.POTTED_FERN);
                }
            }
            roofParapet(x, roof, z);
            for (int dy = 1; dy <= 4; dy++) detail(x + 3, roof + dy, z + 4, Blocks.BRICKS);
            detail(x + 3, roof + 5, z + 4, Blocks.BRICK_SLAB);
        }

        private void roofParapet(int x, int roof, int z) {
            int right = x + 21, front = z + 23;
            for (int px = x; px <= right; px++) {
                parapetBlock(px, roof, z, px > x, px < right, false, px == x || px == right);
                parapetBlock(px, roof, front, px > x, px < right, px == x || px == right, false);
            }
            for (int pz = z + 1; pz < front; pz++) {
                parapetBlock(x, roof, pz, false, false, true, true);
                parapetBlock(right, roof, pz, false, false, true, true);
            }
        }

        private void parapetBlock(int x, int roof, int z, boolean west, boolean east, boolean north, boolean south) {
            if (!includes(x, z)) return;
            var base = new BlockPos(x, roof, z);
            var top = base.above();
            var existing = chunk.getBlockState(top);
            var support = chunk.getBlockState(base);
            if ((!existing.isAir() && !existing.is(Blocks.BRICK_WALL))
                    || (!support.is(Blocks.BRICK_SLAB) && !support.is(Blocks.BRICKS))
                    || CityProperty.playerPlaced(city, top) || CityProperty.playerPlaced(city, base)) return;
            if (support.is(Blocks.BRICK_SLAB)) put(x, roof, z, Blocks.BRICKS);
            var low = net.minecraft.world.level.block.state.properties.WallSide.LOW;
            var none = net.minecraft.world.level.block.state.properties.WallSide.NONE;
            var state = Blocks.BRICK_WALL.defaultBlockState()
                    .setValue(BlockStateProperties.WEST_WALL, west ? low : none)
                    .setValue(BlockStateProperties.EAST_WALL, east ? low : none)
                    .setValue(BlockStateProperties.NORTH_WALL, north ? low : none)
                    .setValue(BlockStateProperties.SOUTH_WALL, south ? low : none)
                    .setValue(BlockStateProperties.UP, !(west && east || north && south));
            put(x, roof + 1, z, state);
        }

        void landmarkTrim(NapoliAtlas.Place place) {
            int x = place.x(), z = place.z(), r = place.radius(), y = height(x, z) + 1;
            switch (place.kind()) {
                case PALACE -> {
                    int width = place.id().equals("albergo") ? 96 : place.id().equals("capodimonte") ? 84 : 52;
                    monumentalFront(x, y, z + 20, width, 23, Blocks.SMOOTH_QUARTZ);
                    if (place.id().equals("donnanna")) {
                        for (int wing : new int[]{-1, 1}) {
                            int end = x + wing * 22;
                            for (int row = 0; row < 3; row++)
                                detailBand(end - 3, y + 24 + row, z + 16 - row, end + 3, Blocks.BRICK_SLAB);
                        }
                    }
                }
                case MUSEUM -> {
                    monumentalFront(x, y, z + 19, (r - 6) * 2, 21, Blocks.CUT_SANDSTONE);
                    if (place.id().equals("mann")) {
                        for (int dx = -10; dx <= 10; dx++) {
                            int crown = y + 22 + (10 - Math.abs(dx)) / 2;
                            for (int yy = y + 22; yy < crown; yy++)
                                detail(x + dx, yy, z + 20, Blocks.CUT_SANDSTONE);
                            detail(x + dx, crown, z + 20, Blocks.SMOOTH_QUARTZ_SLAB);
                        }
                    }
                }
                case CHURCH -> {
                    monumentalFront(x, y, z + 15, 32, 22, Blocks.SMOOTH_QUARTZ);
                    if (place.id().equals("duomo")) {
                        for (int dx : new int[]{-14, 14}) {
                            for (int dy = 19; dy <= 31; dy++) detail(x + dx, y + dy, z + 16, Blocks.QUARTZ_PILLAR);
                            detail(x + dx, y + 32, z + 16, Blocks.END_ROD);
                        }
                    }
                }
                case CLOISTER -> monumentalFront(x, y, z + 21, 50, 14, Blocks.CUT_SANDSTONE);
                case STATION -> monumentalFront(x, y, z - r + 28, (r - 4) * 2, 13, Blocks.SMOOTH_QUARTZ);
                case EXHIBITION -> monumentalFront(x, y, z - 8, 76, 16, Blocks.SMOOTH_SANDSTONE);
                case SCIENCE -> monumentalFront(x, y, z + 17, 72, 14, Blocks.CUT_SANDSTONE);
                case TOWERS -> {
                    for (int dx : new int[]{-39, 0, 36}) for (int dz : new int[]{-30, 22}) {
                        int roof = y + 28 + Math.floorMod(dx * 31 + dz, 24);
                        for (int side : new int[]{-9, 8}) for (int dy = 1; dy <= 5; dy++)
                            detail(x + dx + side, roof + dy, z + dz + 8, Blocks.IRON_BARS);
                        detailBand(x + dx - 10, roof + 1, z + dz + 9, x + dx + 9, Blocks.SMOOTH_QUARTZ_SLAB);
                    }
                }
                case STADIUM -> {
                    for (int dx : new int[]{-r + 12, r - 12}) for (int dz : new int[]{-30, 30}) {
                        for (int dy = 0; dy <= 24; dy++) detail(x + dx, y + dy, z + dz, Blocks.IRON_BARS);
                        detailBand(x + dx - 2, y + 25, z + dz, x + dx + 2, Blocks.SEA_LANTERN);
                    }
                }
                case CASTLE -> {
                    if (!place.id().equals("santelmo")) break;
                    for (int dx = -r + 6; dx <= r - 6; dx++) {
                        for (int dz = -r + 6; dz <= r - 6; dz++) {
                            double angle = Math.atan2(dz, dx);
                            double limit = (r - 4) * (.78 + .20 * Math.cos(6 * angle));
                            double margin = limit - Math.hypot(dx, dz);
                            if (margin < 2 || margin >= 3.5 || (Math.abs(dx) <= 4 && dz > 0)) continue;
                            detail(x + dx, y + 8, z + dz, Blocks.POLISHED_TUFF_SLAB);
                            if (Math.floorMod(dx + dz, 3) == 0) detail(x + dx, y + 9, z + dz, Blocks.TUFF_BRICK_WALL);
                        }
                    }
                }
                case CATACOMBS -> {
                    for (int dx : new int[]{-4, 4})
                        for (int dy = 0; dy < 5; dy++) detail(x + dx, y + dy, z + 20, Blocks.CHISELED_TUFF_BRICKS);
                    detailBand(x - 4, y + 5, z + 20, x + 4, Blocks.POLISHED_TUFF_SLAB);
                }
                case SQUARE, PARK, SEASIDE, RUINS -> {
                    for (int side : new int[]{-1, 1}) {
                        int px = x + side * (r - 5);
                        if (water(px, z + r - 5)) continue;
                        detail(px, y, z + r - 5, Blocks.OAK_STAIRS);
                        detail(px + side, y, z + r - 5, Blocks.POTTED_FERN);
                    }
                }
                case PIER -> {
                    for (int dz = -r + 8; dz < r; dz++)
                        for (int dx : new int[]{-5, 5}) detail(x + dx, 66, z + dz, Blocks.IRON_BARS);
                }
            }
        }

        private void monumentalFront(int x, int y, int z, int width, int height, Block stone) {
            int a = x - width / 2, b = a + width - 1;
            for (int level : new int[]{7, height - 1, height + 1})
                detailBand(a - 1, y + level, z + 1, b + 1, Blocks.SMOOTH_STONE_SLAB);
            for (int px = a + 2; px < b; px += 6) {
                if (Math.abs(px - x) < 4) continue;
                for (int dy = 0; dy <= height - 2; dy++) {
                    if (dy == 7) continue;
                    detail(px, y + dy, z + 1, dy == 1 ? Blocks.POLISHED_ANDESITE : stone);
                }
            }
            for (int dx = -4; dx <= 4; dx++) {
                int level = y + 6 + (4 - Math.abs(dx)) / 2;
                detail(x + dx, level, z + 2, stone);
                detail(x + dx, level + 1, z + 2, Blocks.SMOOTH_QUARTZ_SLAB);
            }
        }

        void put(int x,int y,int z,Block b){put(x,y,z,b.defaultBlockState());}
        void put(int x, int y, int z, BlockState state) {
            if (!includes(x, z) || !writable(x, z)) return;
            if (plan != null) {
                plan.put(new BlockPos(x, y, z), state);
            } else {
                var pos = scratch.set(x, y, z);
                if (chunk.getBlockState(pos) != state && !CityProperty.playerPlaced(city, pos))
                    city.setBlock(pos.immutable(), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        void fill(int x,int y,int z,int xx,int yy,int zz,Block b){if(yy<y)return;for(int px=Math.max(x,minX);px<=Math.min(xx,maxX);px++)for(int pz=Math.max(z,minZ);pz<=Math.min(zz,maxZ);pz++)for(int py=y;py<=yy;py++)put(px,py,pz,b);}
        void sign(int x,int y,int z,String... lines){put(x,y,z,Blocks.OAK_SIGN);if(!includes(x,z)||!writable(x,z))return;var pos=new BlockPos(x,y,z);if(chunk.getBlockEntity(pos) instanceof SignBlockEntity sign){var text=SignText.EMPTY.asMutable();for(int i=0;i<Math.min(4,lines.length);i++)text.setLine(i,net.minecraft.network.chat.Component.literal(lines[i]));sign.setText(text.asImmutable(),SignTextSlot.FRONT);sign.setText(text.asImmutable(),SignTextSlot.BACK);sign.setChanged();}}
        void nameSign(int x,int y,int z,String name){var lines=new ArrayList<String>();String line="";for(var word:name.split(" ")){if(!line.isEmpty()&&line.length()+word.length()+1>15){lines.add(line);line="";}line+=line.isEmpty()?word:" "+word;}if(!line.isEmpty())lines.add(line);if(lines.size()<4)lines.add("/napoli luoghi");sign(x,y,z,lines.toArray(String[]::new));}
        void tree(int x,int y,int z){fill(x,y,z,x,y+4,z,Blocks.OAK_LOG);for(int xx=x-3;xx<=x+3;xx++)for(int zz=z-3;zz<=z+3;zz++)if(Math.abs(xx-x)+Math.abs(zz-z)<=4)put(xx,y+5,zz,Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true));}
        void lamp(int x,int y,int z){fill(x,y,z,x,y+2,z,Blocks.STONE_BRICK_WALL);put(x,y+3,z,Blocks.LANTERN);}
        void frontage(int x, int y, int z, int floors) {
            roofParapet(x, y + floors * 5, z);
            int door = x + 11, front = z + 23;
            var masonry = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
            for (int dx = -1; dx <= 1; dx++) {
                frontageBlock(door + dx, y + 2, front, masonry);
                frontageBlock(door + dx, y - 1, front, Blocks.POLISHED_ANDESITE.defaultBlockState());
                if (dx != 0) for (int dy = 0; dy < 2; dy++)
                    frontageBlock(door + dx, y + dy, front, masonry);
            }
            detail(door, y + 3, front + 1, Blocks.SMOOTH_SANDSTONE);
            detail(door, y + 4, front + 1, Blocks.LANTERN);
            for (int floor = 0; floor < floors; floor++) {
                for (int height = 1; height <= 2; height++) {
                    int windowY = y + floor * 5 + height;
                    for (int wx = x + 3; wx < x + 20; wx += 4) {
                        connectWindow(wx, windowY, z, true);
                        connectWindow(wx, windowY, front, true);
                    }
                    for (int wz = z + 4; wz < z + 22; wz += 5) {
                        connectWindow(x, windowY, wz, false);
                        connectWindow(x + 21, windowY, wz, false);
                    }
                }
            }
            for (int f = 0; f < floors; f++) {
                int floor = y + f * 5;
                if (f > 0) {
                    for (int wx = x + 3; wx < x + 20; wx += 4) {
                        for (int side : new int[]{-1, 1}) {
                            detail(wx + side, floor - 1, front + 1, Blocks.CUT_SANDSTONE);
                            detail(wx + side, floor - 1, front + 2, Blocks.CUT_SANDSTONE_SLAB);
                            railing(wx + side, floor + 1, front + 1, false, false, true, true);
                        }
                        for (int edge = -1; edge <= 1; edge++)
                            railing(wx + edge, floor + 1, front + 2, edge < 1, edge > -1, edge != 0, false);
                    }
                }
                int ceiling = floor + (f + 1 == floors ? 5 : 4);
                suspendLamp(x + 19, floor + 2, z + 2, ceiling);
                for (int offset : new int[]{5, 12, 18}) {
                    suspendLamp(x + offset, floor + 3, z + 16, ceiling);
                    suspendLamp(x + offset, floor + 3, z + 7, ceiling);
                }
            }
            int previous = y - 1;
            for (int pz = front + 1; pz <= z + 31; pz++) {
                int terrain = NapoliExpansion.height(door, pz);
                int floor = Math.clamp(terrain, previous - 1, previous + 1);
                if (pz == front + 1) floor = y - 1;
                for (int px = door - 1; px <= door + 1; px++) {
                    for (int py = floor - 1; py <= floor + 2; py++) {
                        BlockState state = py < floor ? Blocks.STONE_BRICKS.defaultBlockState()
                                : py > floor ? Blocks.AIR.defaultBlockState()
                                : floor == previous ? Blocks.POLISHED_ANDESITE.defaultBlockState()
                                : Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,
                                        floor < previous ? Direction.NORTH : Direction.SOUTH);
                        frontageBlock(px, py, pz, state);
                    }
                    for (int py = floor + 3; py <= NapoliExpansion.height(px, pz); py++)
                        frontageBlock(px, py, pz, Blocks.AIR.defaultBlockState());
                }
                previous = floor;
            }
        }

        private void railing(int x, int y, int z, boolean east, boolean west, boolean north, boolean south) {
            if (!includes(x, z)) return;
            var state = chunk.getBlockState(new BlockPos(x, y, z));
            if (!state.isAir() && !state.is(Blocks.IRON_BARS)) return;
            put(x, y, z, Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.EAST, east)
                    .setValue(BlockStateProperties.WEST, west).setValue(BlockStateProperties.NORTH, north)
                    .setValue(BlockStateProperties.SOUTH, south));
        }

        private void suspendLamp(int x, int y, int z, int ceiling) {
            if (!includes(x, z)) return;
            var pos = new BlockPos(x, y, z);
            var state = chunk.getBlockState(pos);
            if (!state.is(Blocks.LANTERN) && !state.is(Blocks.SEA_LANTERN)) return;
            var anchor = chunk.getBlockState(new BlockPos(x, ceiling, z));
            if (anchor.isAir()) return;
            for (int yy = y + 1; yy < ceiling; yy++) detail(x, yy, z, block("iron_chain"));
            if (state.is(Blocks.LANTERN))
                put(x, y, z, state.setValue(BlockStateProperties.HANGING, true));
        }

        void landmarkSupports(NapoliAtlas.Place place) {
            int x = place.x(), z = place.z(), r = place.radius(), floor = height(x, z) + 1;
            if (place.kind() == NapoliAtlas.Kind.PALACE || place.kind() == NapoliAtlas.Kind.MUSEUM) {
                int upper = place.kind() == NapoliAtlas.Kind.PALACE ? 9 : place.id().equals("pietrarsa") ? 0 : 8;
                int halfWidth = place.kind() == NapoliAtlas.Kind.MUSEUM ? r - 6
                        : place.id().equals("albergo") ? 48 : place.id().equals("capodimonte") ? 42 : 26;
                for (int dx : new int[]{-halfWidth / 2, halfWidth / 2}) {
                    for (int dz = -11; dz <= 15; dz += 5)
                        suspendLamp(x + dx, floor + 5, z + dz, floor + (upper == 0 ? 21 : upper - 1));
                }
                if (upper > 0) for (int dz = -17; dz <= 18; dz++) {
                    for (int dx : new int[]{-5, 5}) {
                        var pos = new BlockPos(x + dx, floor + upper, z + dz);
                        if (includes(pos.getX(), pos.getZ()) && chunk.getBlockState(pos).is(Blocks.IRON_BARS))
                            railing(x + dx, floor + upper, z + dz, false, false, dz > -17, dz < 18);
                    }
                }
            }
            if (place.kind() == NapoliAtlas.Kind.STATION) {
                for (int side : new int[]{-1, 1}) for (int dz = -r + 10; dz < -r + 21; dz += 4)
                    suspendLamp(x + side * Math.min(r - 10, 13), floor + 5, z + dz, floor + 13);
            }
            if (place.kind() == NapoliAtlas.Kind.PIER) {
                for (int dz = -r + 8; dz < r; dz++) for (int dx : new int[]{-5, 5}) {
                    if (!includes(x + dx, z + dz)) continue;
                    var pos = new BlockPos(x + dx, 66, z + dz);
                    if (chunk.getBlockState(pos).is(Blocks.IRON_BARS))
                        railing(x + dx, 66, z + dz, false, false, dz > -r + 8, dz < r - 1);
                }
            }
            if (place.kind() == NapoliAtlas.Kind.STADIUM) {
                for (int dx : new int[]{-r + 12, r - 12}) for (int dz : new int[]{-30, 30})
                    detailBand(x + dx - 2, floor + 24, z + dz, x + dx + 2, Blocks.POLISHED_ANDESITE);
            }
            if (place.kind() == NapoliAtlas.Kind.CLOISTER) {
                for (int dx : new int[]{-20, 20}) for (int dz : new int[]{-9, 0, 9})
                    for (int y = floor + 1; y <= floor + 3; y++)
                        detail(x + dx, y, z + dz, Blocks.QUARTZ_PILLAR);
            }
            if (place.kind() == NapoliAtlas.Kind.CHURCH && !place.id().equals("duomo"))
                stitchDome(x, floor + 22, z - 2, 11, block("oxidized_copper"));
            if (place.kind() == NapoliAtlas.Kind.SCIENCE)
                stitchDome(x + 18, floor + 14, z, 17, block("light_gray_concrete"));
            if (place.kind() == NapoliAtlas.Kind.SEASIDE && !place.id().equals("nisida"))
                stitchDome(x, floor + 12, z - 4, 7, Blocks.TERRACOTTA);
            if (place.id().equals("capuana")) {
                for (int wing : new int[]{-11, 11}) for (int dz : new int[]{-5, 5})
                    detailBand(x + wing - 5, floor + 21, z + dz, x + wing + 5, Blocks.STONE_BRICKS);
            }
        }

        private void stitchDome(int x, int y, int z, int radius, Block material) {
            int squaredRadius = radius * radius;
            for (int px = Math.max(minX, x - radius); px <= Math.min(maxX, x + radius); px++) {
                for (int pz = Math.max(minZ, z - radius); pz <= Math.min(maxZ, z + radius); pz++) {
                    int dx = px - x, dz = pz - z;
                    int crossSection = squaredRadius - dx * dx - dz * dz;
                    if (crossSection < 0) continue;
                    int top = (int) Math.sqrt(crossSection);
                    int adjoining = top;
                    for (var direction : Direction.Plane.HORIZONTAL) {
                        int nx = dx + direction.getStepX(), nz = dz + direction.getStepZ();
                        int neighbor = squaredRadius - nx * nx - nz * nz;
                        if (neighbor >= 0) adjoining = Math.min(adjoining, (int) Math.sqrt(neighbor));
                    }
                    for (int row = adjoining; row < top; row++) detail(px, y + row, pz, material);
                }
            }
        }

        private void connectWindow(int x, int y, int z, boolean eastWest) {
            if (!includes(x, z)) return;
            var pos = new BlockPos(x, y, z);
            var state = chunk.getBlockState(pos);
            if (!state.is(Blocks.GLASS_PANE)) return;
            put(x, y, z, state.setValue(BlockStateProperties.EAST, eastWest)
                    .setValue(BlockStateProperties.WEST, eastWest).setValue(BlockStateProperties.NORTH, !eastWest)
                    .setValue(BlockStateProperties.SOUTH, !eastWest));
        }

        private void walkableArrival(BlockPos at) {
            if (!includes(at.getX(), at.getZ())) return;
            var floor = at.below();
            for (var pos : List.of(floor, at, at.above())) {
                var state = chunk.getBlockState(pos);
                if (CityProperty.playerPlaced(city, pos) || (!state.isAir() && !state.is(Blocks.GRASS_BLOCK)
                        && !state.is(Blocks.TUFF) && !state.is(Blocks.DIRT) && !state.is(Blocks.SAND)
                        && !state.is(Blocks.SANDSTONE) && !state.is(Blocks.SMOOTH_STONE)
                        && !state.is(Blocks.POLISHED_ANDESITE) && !state.is(Blocks.POLISHED_DEEPSLATE))) return;
            }
            put(floor.getX(), floor.getY(), floor.getZ(), Blocks.POLISHED_ANDESITE);
            put(at.getX(), at.getY(), at.getZ(), Blocks.AIR);
            put(at.getX(), at.getY() + 1, at.getZ(), Blocks.AIR);
        }

        private void frontageBlock(int x, int y, int z, BlockState state) {
            if (!includes(x, z)) return;
            var pos = new BlockPos(x, y, z);
            var old = chunk.getBlockState(pos);
            if (old.isAir() || old.is(Blocks.GRASS_BLOCK) || old.is(Blocks.DIRT) || old.is(Blocks.TUFF)
                    || old.is(Blocks.STONE_BRICK_STAIRS) || old.is(Blocks.STONE_BRICKS)
                    || old.is(Blocks.POLISHED_ANDESITE) || old.is(Blocks.SMOOTH_STONE))
                put(x, y, z, state);
        }

        void house(int x,int y,int z,int width,int depth,int floors,Block wall){
            fill(x,63,z,x+width-1,y-1,z+depth-1,Blocks.STONE_BRICKS);
            int eave=y+floors*5-1,right=x+width-1,front=z+depth-1;
            fill(x,y,z,right,eave,z,wall);
            fill(x,y,front,right,eave,front,wall);
            fill(x,y,z+1,x,eave,front-1,wall);
            fill(right,y,z+1,right,eave,front-1,wall);
            fill(x+1,y,z+1,right-1,eave,front-1,Blocks.AIR);
            for(int f=0;f<floors;f++){
                int floor=y+f*5;fill(x+1,floor-1,z+1,x+width-2,floor-1,z+depth-2,Blocks.SPRUCE_PLANKS);
                for(int wx=x+3;wx<x+width-2;wx+=4)for(int wy=floor+1;wy<=floor+2;wy++){put(wx,wy,z,Blocks.GLASS_PANE);put(wx,wy,z+depth-1,Blocks.GLASS_PANE);}
                for(int wz=z+4;wz<z+depth-2;wz+=5)for(int wy=floor+1;wy<=floor+2;wy++){put(x,wy,wz,Blocks.GLASS_PANE);put(x+width-1,wy,wz,Blocks.GLASS_PANE);}
                put(x+2,floor,z+2,f==0?Blocks.BARREL:Blocks.CRAFTING_TABLE);put(x+3,floor,z+2,Blocks.SMOKER);put(x+4,floor,z+2,Blocks.BARREL);
                put(x+width-3,floor,z+depth-3,Blocks.OAK_STAIRS);put(x+width-4,floor,z+depth-3,Blocks.OAK_STAIRS);put(x+width-3,floor+2,z+2,Blocks.LANTERN);
                var bed=block("white_bed").defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH);put(x+3,floor,z+6,bed.setValue(BedBlock.PART,BedPart.FOOT));put(x+3,floor,z+5,bed.setValue(BedBlock.PART,BedPart.HEAD));
            }
            for(int py=y;py<y+(floors-1)*5;py++){put(x+1,py,z+depth-3,Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.EAST));put(x+1,py,z+depth-2,Blocks.AIR);}
            int door=x+width/2;fill(door-1,y,z+depth-1,door+1,y+2,z+depth-1,wall);
            var state=Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING,Direction.SOUTH);put(door,y,z+depth-1,state.setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER));put(door,y+1,z+depth-1,state.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
            fill(x,y+floors*5,z,x+width-1,y+floors*5,z+depth-1,Blocks.BRICK_SLAB);

        }
        void landmark(NapoliAtlas.Place p){
            int x=p.x(),z=p.z(),r=p.radius(),y=height(x,z)+1;
            if(p.kind()!=NapoliAtlas.Kind.PIER){fill(x-r,63,z-r,x+r,y-1,z+r,Blocks.SANDSTONE);fill(x-r,y-1,z-r,x+r,y-1,z+r,Blocks.SMOOTH_STONE);}
            switch(p.kind()){
                case PARK->{for(int xx=x-r+4;xx<=x+r-4;xx+=12)for(int zz=z-r+4;zz<=z+r-4;zz+=12){if(Math.abs(xx-x)>4&&Math.abs(zz-z)>4){fill(xx-3,y-1,zz-3,xx+3,y-1,zz+3,Blocks.GRASS_BLOCK);tree(xx,y,zz);}}fountain(x,y,z,5);}
                case SQUARE->{if(p.id().equals("martiri")){fill(x-2,y,z-2,x+2,y+2,z+2,Blocks.QUARTZ_BLOCK);fill(x,y+3,z,x,y+16,z,Blocks.QUARTZ_PILLAR);for(int dx:new int[]{-4,4})for(int dz:new int[]{-4,4}){put(x+dx,y,z+dz,Blocks.SMOOTH_SANDSTONE_STAIRS);put(x+dx,y+1,z+dz,Blocks.CUT_SANDSTONE);}}
                    else if(p.id().equals("vanvitelli")){fill(x-4,y-1,z-4,x+4,y-1,z+4,Blocks.GRASS_BLOCK);tree(x,y,z);}
                    else if(p.id().equals("secondigliano")){market(x-9,y,z-4);market(x+9,y,z-4);}
                    else if(p.id().equals("sannazaro")){fountain(x,y,z,7);fill(x,y+4,z,x,y+7,z,Blocks.CALCITE);put(x,y+8,z,Blocks.CHISELED_QUARTZ_BLOCK);}
                    else if(p.id().equals("pianura")||p.id().equals("ponticelli")){hall(x-14,y,z-r+2,28,20,16,Blocks.CALCITE);tower(x+17,y,z-r+8,3,24);fill(x,y+17,z-r+20,x,y+23,z-r+20,Blocks.QUARTZ_PILLAR);fill(x-2,y+21,z-r+20,x+2,y+21,z-r+20,Blocks.QUARTZ_PILLAR);}
                    else{for(int dx:new int[]{-10,10})for(int dz:new int[]{-8,8}){fill(x+dx-4,y-1,z+dz-4,x+dx+4,y-1,z+dz+4,Blocks.GRASS_BLOCK);tree(x+dx,y,z+dz);put(x+dx+5,y,z+dz,Blocks.OAK_STAIRS);}if(p.id().equals("barra")){fill(x-2,y,z-2,x+2,y+2,z+2,Blocks.QUARTZ_BLOCK);fill(x,y+3,z,x,y+8,z,Blocks.STONE_BRICKS);}}
                }
                case CASTLE->{if(p.id().equals("capuana")){for(int dx:new int[]{-11,11})tower(x+dx,y,z,5,21);fill(x-7,y+13,z-3,x+7,y+19,z+3,Blocks.SMOOTH_SANDSTONE);fill(x-7,y,z-3,x-6,y+12,z+3,Blocks.STONE_BRICKS);fill(x+6,y,z-3,x+7,y+12,z+3,Blocks.STONE_BRICKS);}else star(x,y,z,r-4);}
                case CHURCH->{hall(x-16,y,z-19,32,35,22,Blocks.CALCITE);
                    if(p.id().equals("duomo")){for(int dx=-16;dx<=16;dx++)fill(x+dx,y+22,z+15,x+dx,y+22+(16-Math.abs(dx))/2,z+15,Blocks.QUARTZ_BLOCK);for(int dx=-4;dx<=4;dx++)for(int dy=-4;dy<=4;dy++)if(dx*dx+dy*dy<17)put(x+dx,y+15+dy,z+15,block("blue_stained_glass"));}
                    else{tower(x+20,y,z-14,4,p.id().equals("carmine")?39:29);dome(x,y+22,z-2,11,block("oxidized_copper"));fill(x-3,y+23,z+16,x+3,y+23,z+16,Blocks.QUARTZ_PILLAR);fill(x,y+22,z+16,x,y+30,z+16,Blocks.QUARTZ_PILLAR);}
                    for(int zz=z-8;zz<=z+8;zz+=4)for(int dx:new int[]{-9,9})fill(x+dx-3,y,zz,x+dx+3,y,zz,Blocks.SPRUCE_STAIRS);
                }
                case CLOISTER->{hall(x-25,y,z-24,50,46,14,Blocks.SMOOTH_SANDSTONE);fill(x-16,y,z-15,x+16,y+14,z+14,Blocks.AIR);fill(x-15,y-1,z-14,x+15,y-1,z+13,Blocks.MOSS_BLOCK);for(int off=-18;off<=18;off+=6){fill(x+off,y,z-17,x+off,y+7,z-17,Blocks.QUARTZ_PILLAR);fill(x+off,y,z+16,x+off,y+7,z+16,Blocks.QUARTZ_PILLAR);}fountain(x,y,z,4);}
                case PALACE->{int width=p.id().equals("albergo")?96:p.id().equals("capodimonte")?84:52;hall(x-width/2,y,z-22,width,42,23,facade(p.id().hashCode()));for(int col=x-width/2+4;col<x+width/2;col+=6)fill(col,y,z+19,col,y+15,z+19,Blocks.QUARTZ_PILLAR);if(p.id().equals("capodimonte"))for(int off=-40;off<=40;off+=16)tree(x+off,y,z-42);}
                case MUSEUM->{hall(x-r+6,y,z-23,(r-6)*2,43,21,p.id().equals("mann")?block("red_terracotta"):Blocks.BRICKS);for(int off=-18;off<=18;off+=6){put(x+off,y,z,Blocks.CHISELED_QUARTZ_BLOCK);put(x+off,y+1,z,Blocks.QUARTZ_PILLAR);put(x+off,y+2,z,Blocks.CHISELED_QUARTZ_BLOCK);}if(p.id().equals("pietrarsa"))for(int off=-25;off<=25;off+=10){fill(x+off,y,z-8,x+off,y,z+10,Blocks.RAIL);fill(x+off-1,y+1,z-7,x+off+1,y+3,z+2,block("black_concrete"));put(x+off,y+4,z-6,Blocks.CAMPFIRE);}}
                case CATACOMBS->{int floor=y-10;hall(x-19,floor,z-9,38,18,9,Blocks.TUFF_BRICKS);for(int dx=-12;dx<=12;dx+=8){fill(x+dx-2,floor,z-8,x+dx+2,floor+6,z+8,Blocks.AIR);fill(x+dx-3,floor,z-7,x+dx-3,floor+6,z+7,Blocks.TUFF);for(int zz=z-5;zz<=z+5;zz+=3){put(x+dx-2,floor,zz,Blocks.SKELETON_SKULL);put(x+dx+2,floor,zz,Blocks.SKELETON_SKULL);}}
                    for(int step=0;step<=10;step++){fill(x-2,y-step,z+20-step,x+2,y+2,z+20-step,Blocks.AIR);for(int dx=-2;dx<=2;dx++)put(x+dx,y-step-1,z+20-step,Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.SOUTH));}fill(x-2,floor,z+7,x+2,floor+4,z+10,Blocks.AIR);sign(x+4,y,z+21,"INGRESSO","Sale sotterranee","↓ Scale");
                }
                case STATION->{hall(x-r+4,y,z-r+4,(r-4)*2,25,13,Blocks.SMOOTH_QUARTZ);for(int dx=-30;dx<=30;dx+=10){fill(x+dx,y-1,z-10,x+dx,y-1,z+30,Blocks.STONE_BRICKS);fill(x+dx,y,z-10,x+dx,y,z+30,Blocks.RAIL);fill(x+dx+2,y+9,z-10,x+dx+5,y+9,z+30,Blocks.SMOOTH_QUARTZ_SLAB);}fill(x-7,y+1,z-5,x-4,y+4,z+19,Blocks.IRON_BLOCK);fill(x+4,y+1,z-3,x+7,y+4,z+25,block("blue_concrete"));}
                case TOWERS->{for(int dx:new int[]{-39,0,36})for(int dz:new int[]{-30,22}){int height=28+Math.floorMod(dx*31+dz,24);hall(x+dx-10,y,z+dz-10,20,20,height,block("light_gray_concrete"));for(int yy=y+2;yy<y+height-1;yy+=3)fill(x+dx-9,yy,z+dz+9,x+dx+8,yy+1,z+dz+9,block("light_blue_stained_glass"));}fountain(x,y,z,5);}
                case STADIUM->stadium(x,y,z,r);
                case EXHIBITION->{hall(x-38,y,z-35,76,28,16,Blocks.SMOOTH_SANDSTONE);fill(x-8,y,z+4,x+8,y+1,z+32,Blocks.WATER);for(int dx:new int[]{-30,30}){fill(x+dx,y,z+4,x+dx,y+25,z+4,Blocks.QUARTZ_PILLAR);for(int dz=12;dz<=32;dz+=10)tree(x+dx,y,z+dz);}}
                case SCIENCE->{hall(x-36,y,z-22,72,40,14,Blocks.BRICKS);dome(x+18,y+14,z,17,block("light_gray_concrete"));for(int off=-24;off<=0;off+=8){put(x+off,y,z,Blocks.REDSTONE_BLOCK);put(x+off,y+1,z,Blocks.REDSTONE_LAMP);put(x+off,y+1,z+1,Blocks.LEVER);}sign(x-16,y+2,z+16,"CORPOREA","Scienza e corpo","Planetario →");}
                case PIER->{fill(x-5,65,z-r,x+5,65,z+r,Blocks.STONE_BRICKS);for(int step=0;step<2;step++)for(int dx=-2;dx<=2;dx++)put(x+dx,64+step,z-r-2+step,Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.SOUTH));for(int dz=-r;dz<=r;dz+=12){fill(x-5,60,z+dz,x-5,64,z+dz,Blocks.STONE_BRICKS);fill(x+5,60,z+dz,x+5,64,z+dz,Blocks.STONE_BRICKS);lamp(x-5,66,z+dz);lamp(x+5,66,z+dz);}sign(x,66,z-r+3,"PONTILE NORD","BAGNOLI","Sul Golfo di Pozzuoli");}
                case RUINS->{for(int xx=-r+4;xx<=r-4;xx++)for(int zz=-r+4;zz<=r-4;zz++){double d=Math.hypot(xx,zz);if(zz<0&&d>12&&d<r-5){int tier=(int)(d-12)/4;fill(x+xx,y,z+zz,x+xx,y+tier,z+zz,Blocks.SANDSTONE);}}for(int dx:new int[]{-20,0,20})fill(x+dx,y,z+15,x+dx,y+9,z+15,Blocks.SANDSTONE_WALL);}
                case SEASIDE->{if(!p.id().equals("nisida")){hall(x-13,y,z-15,26,24,12,Blocks.CALCITE);dome(x,y+12,z-4,7,Blocks.TERRACOTTA);}fill(x-10,y-1,z+18,x+10,y-1,z+r,Blocks.STONE_BRICKS);for(int dx=-10;dx<=10;dx+=5)put(x+dx,y,z+r,Blocks.STONE_BRICK_WALL);if(p.id().equals("nisida"))sign(x,y,z+15,"NISIDA","Belvedere esterno","Accessi reali regolati");}
            }
            int sy=p.kind()==NapoliAtlas.Kind.PIER?66:y;
            nameSign(x,sy,z+r-1,p.name());
            var streets=NapoliAtlas.ROADS.stream().filter(road->road.from().equals(p.id())||road.to().equals(p.id())).limit(2).map(NapoliAtlas.Road::name).toList();
            if(!streets.isEmpty()){int sx=x+(p.kind()==NapoliAtlas.Kind.PIER?3:7),sz=p.kind()==NapoliAtlas.Kind.PIER?z-r+5:z+r+4;nameSign(sx,p.kind()==NapoliAtlas.Kind.PIER?sy:height(sx,sz)+1,sz,streets.getFirst());}
            if(p.kind()!=NapoliAtlas.Kind.PIER)for(int dx:new int[]{-r+2,r-2}){lamp(x+dx,y,z+r-3);put(x+dx+1,y,z+r-3,Blocks.OAK_STAIRS);}
        }
        void hall(int x,int y,int z,int width,int depth,int height,Block wall){
            int right=x+width-1,front=z+depth-1,roof=y+height;
            fill(x,y,z,right,roof-1,z,wall);
            fill(x,y,front,right,roof-1,front,wall);
            fill(x,y,z+1,x,roof-1,front-1,wall);
            fill(right,y,z+1,right,roof-1,front-1,wall);
            fill(x,y+height,z,right,roof,front,wall);
            fill(x+1,y,z+1,right-1,roof-1,front-1,Blocks.AIR);
            fill(x,y-1,z,right,y-1,front,Blocks.POLISHED_ANDESITE);
            for(int xx=x+3;xx<right-1;xx+=5)for(int yy=y+3;yy<roof-1;yy+=5){
                fill(xx,yy,z,xx+1,yy+2,z,Blocks.GLASS_PANE);
                fill(xx,yy,front,xx+1,yy+2,front,Blocks.GLASS_PANE);
            }
            fill(x+width/2-2,y,front,x+width/2+2,y+4,front,Blocks.AIR);
            var chain=block("iron_chain");
            var lantern=Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING,true);
            for(int xx=x+5;xx<=right;xx+=12){
                for(int yy=y+7;yy<roof;yy++)put(xx,yy,z+depth/2,chain);
                put(xx,y+6,z+depth/2,lantern);
            }
        }
        void fountain(int x,int y,int z,int radius){for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)if(dx*dx+dz*dz<=radius*radius){boolean rim=dx*dx+dz*dz>=(radius-1)*(radius-1);put(x+dx,y,z+dz,rim?Blocks.SMOOTH_QUARTZ:Blocks.WATER);}fill(x,y,z,x,y+3,z,Blocks.CHISELED_QUARTZ_BLOCK);put(x,y+4,z,Blocks.WATER);}
        void tower(int x,int y,int z,int radius,int height){for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)if(dx*dx+dz*dz<=radius*radius)fill(x+dx,y,z+dz,x+dx,y+height,z+dz,Blocks.STONE_BRICKS);for(int off=-radius;off<=radius;off+=2){put(x+off,y+height+1,z-radius,Blocks.STONE_BRICK_WALL);put(x+off,y+height+1,z+radius,Blocks.STONE_BRICK_WALL);}}
        void dome(int x,int y,int z,int r,Block b){for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){double d=dx*dx+dz*dz;if(d<=r*r){int h=(int)Math.sqrt(r*r-d);put(x+dx,y+h,z+dz,b);}}}
        void star(int x,int y,int z,int r){for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){double angle=Math.atan2(dz,dx),limit=r*(.78+.20*Math.cos(6*angle)),d=Math.hypot(dx,dz);if(d<=limit){fill(x+dx,y,z+dz,x+dx,y+7,z+dz,Blocks.TUFF_BRICKS);if(d>limit-2)fill(x+dx,y+8,z+dz,x+dx,y+11,z+dz,Blocks.STONE_BRICK_WALL);}}fill(x-3,y,z+r/2,x+3,y+5,z+r,Blocks.AIR);for(int zz=0;zz<=r/2;zz++)fill(x-2,y+Math.min(7,zz/2),z+r/2-zz,x+2,y+Math.min(7,zz/2),z+r/2-zz,Blocks.STONE_BRICK_STAIRS);}
        void stadium(int x,int y,int z,int r){for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){double ring=Math.sqrt(dx*dx/1.15+dz*dz*1.15);if(ring>r-23&&ring<r-4){int row=(int)(ring-(r-23))/2;fill(x+dx,y,z+dz,x+dx,y+row,z+dz,Blocks.POLISHED_ANDESITE);put(x+dx,y+row+1,z+dz,Math.floorMod(dx+dz,14)<2?Blocks.SMOOTH_STONE:block("blue_concrete"));}else if(Math.abs(dx)<=42&&Math.abs(dz)<=28){boolean line=Math.abs(dx)==42||Math.abs(dz)==28||dx==0||Math.abs(Math.hypot(dx,dz)-7)<.5||(Math.abs(dx)==30&&Math.abs(dz)<=15)||(Math.abs(dx)>=30&&Math.abs(dz)==15);put(x+dx,y-1,z+dz,line?Blocks.CALCITE:block("green_concrete"));}}fill(x-5,y,z+r-26,x+5,y+8,z+r,Blocks.AIR);for(int dx:new int[]{-42,42}){for(int dz:new int[]{-4,4})fill(x+dx,y,z+dz,x+dx,y+4,z+dz,Blocks.QUARTZ_PILLAR);fill(x+dx,y+4,z-4,x+dx,y+4,z+4,Blocks.QUARTZ_PILLAR);}sign(x,y+2,z+r-5,"DIEGO ARMANDO","MARADONA","Fuorigrotta","Pista e tribune");}
        void market(int x,int y,int z){for(int dx:new int[]{-4,4})fill(x+dx,y,z,x+dx,y+4,z+6,Blocks.SPRUCE_FENCE);for(int dx=-4;dx<=4;dx++)fill(x+dx,y+5,z,x+dx,y+5,z+6,dx%2==0?block("white_wool"):block("red_wool"));fill(x-3,y,z+3,x+3,y,z+3,Blocks.BARREL);}
    }
    private NapoliExpansion(){}
}
