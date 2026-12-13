package dev.napuli;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.LevelChunk;

/** Recognizable Neapolitan facades and usable interiors, upgraded one loaded chunk at a time. */
final class CityArchitecture {
    static final AttachmentType<Boolean> FITTED=AttachmentRegistry.<Boolean>builder().persistent(Codec.BOOL).buildAndRegister(Napuli.id("home_architecture_v1"));
    private static final AttachmentType<Boolean> FINISHES = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("residential_finishes_v2"));
    private static final AttachmentType<Boolean> INTERIOR_DOORS=AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("home_interior_doors"));
    private static final AttachmentType<Boolean> OVENS = AttachmentRegistry.<Boolean>builder()
            .persistent(Codec.BOOL).buildAndRegister(Napuli.id("residential_oven_fronts"));
    private final ServerLevel city;
    private final LevelChunk chunk;
    private final Set<BlockPos> passages=new HashSet<>();
    private CityArchitecture(ServerLevel city,LevelChunk chunk){this.city=city;this.chunk=chunk;}
    static int storey(NapoliMergellina.House h){return h.style()<0?4:5;}
    static int roof(NapoliMergellina.House h){return h.ground()+h.floors()*storey(h);}
    static void register(){}
    static void fit(ServerLevel city,LevelChunk chunk){
        if(CityLifeConfig.settings.preserveExistingMap)return;
        boolean fitted = chunk.getAttachedOrElse(FITTED,false);
        boolean doors = chunk.getAttachedOrElse(INTERIOR_DOORS,false);
        boolean finished = chunk.getAttachedOrElse(FINISHES, false);
        boolean ovens = chunk.getAttachedOrElse(OVENS,false);
        if(fitted && doors && finished && ovens)return;
        if(NapoliAtlas.ORIGINAL.contains(chunk.getPos().getMiddleBlockX(),chunk.getPos().getMiddleBlockZ())&&!NapoliInteriors.upgradedWorkplaces(city))return;
        if(!NapoliAtlas.ORIGINAL.contains(chunk.getPos().getMiddleBlockX(),chunk.getPos().getMiddleBlockZ())&&NapoliExpansion.revision(chunk)<1)return;
        if (!ovens) {
            for (var home : CityLivingHomes.inChunk(chunk.getPos())) orientOvens(city, chunk, home);
            chunk.setAttached(OVENS,true);
        }
        if ((fitted && doors && finished) || CityProperty.playerBuiltInChunk(city,chunk.getPos())) return;
        var builder=new CityArchitecture(city,chunk);
        for(var home:CityLivingHomes.inChunk(chunk.getPos())) {
            if (!fitted || !finished) builder.house(home);
            if (!doors || !finished) builder.compactBathroomDoors(home);
        }
        if (!fitted) {
            for(var home:CityProperty.classicHomes(chunk.getPos()))builder.classic(home);
            chunk.setAttached(FITTED,true);
        }
        chunk.setAttached(INTERIOR_DOORS,true);
        chunk.setAttached(FINISHES, true);
    }
    private static void orientOvens(ServerLevel city, LevelChunk chunk, NapoliMergellina.House home) {
        var stove = CityLivingHomes.use(home, CityLivingHomes.Furniture.STOVE);
        for (int i=0; i<=2; i++) {
            var pos = stove.block().east(i);
            if (!ChunkPos.containing(pos).equals(chunk.getPos()) || CityProperty.playerPlaced(city,pos)) continue;
            var state = chunk.getBlockState(pos);
            if (!state.is(Blocks.SMOKER) && !state.is(Blocks.FURNACE)
                    && !(state.getBlock() instanceof KitchenStationBlock.WoodOven)) continue;
            var aligned = CityLivingHomes.facing(stove,state);
            if (aligned != state) city.setBlock(pos,aligned,Block.UPDATE_CLIENTS);
        }
    }

    static void finishNew(ServerLevel city,NapoliMergellina.House home){
        for(int x=(home.x()-1)>>4;x<=(home.x()+home.width())>>4;x++)for(int z=(home.z()-1)>>4;z<=(home.z()+home.depth()+1)>>4;z++){
            var chunk=city.getChunkSource().getChunkNow(x,z);
            if(chunk!=null&&!CityProperty.playerBuiltInChunk(city,chunk.getPos())) {
                var builder = new CityArchitecture(city,chunk);
                builder.house(home);
                builder.compactBathroomDoors(home);
            }
        }
    }

    private void compactBathroomDoors(NapoliMergellina.House home) {
        if (home.style() < 0 || home.id().startsWith("atlas_") || !exists(home)) return;
        for (int z : new int[]{4, 7}) {
            var opening = new BlockPos(home.x() + 6, home.ground(), home.z() + z);
            if (!ours(opening) || !ours(opening.above()) || !chunk.getBlockState(opening).isAir()
                    || !chunk.getBlockState(opening.above()).isAir()
                    || !city.hasChunkAt(opening.north()) || !city.hasChunkAt(opening.south())
                    || !bathroomJamb(opening.north()) || !bathroomJamb(opening.south())) continue;
            door(opening, Direction.EAST);
        }
    }
    private boolean bathroomJamb(BlockPos pos) {
        var foot = city.getBlockState(pos);
        return (foot.is(Blocks.CALCITE) || foot.is(Blocks.STRIPPED_OAK_WOOD))
                && city.getBlockState(pos.above()).is(Blocks.CALCITE);
    }
    static void fitAddedHome(ServerLevel city,LevelChunk chunk,NapoliMergellina.House home){new CityArchitecture(city,chunk).house(home);}
    private boolean ours(BlockPos p){return ChunkPos.containing(p).equals(chunk.getPos())&&!CityProperty.playerPlaced(city,p)&&chunk.getBlockEntity(p)==null;}
    private boolean facade(BlockState state){return state.is(Blocks.SMOOTH_SANDSTONE)||state.is(Blocks.CUT_SANDSTONE)||state.is(Blocks.TERRACOTTA)||state.is(Blocks.BRICKS)||state.is(Blocks.CALCITE)
            ||state.is(CityBlocks.vanilla("yellow_terracotta"))||state.is(CityBlocks.vanilla("pink_terracotta"))||state.is(CityBlocks.vanilla("white_terracotta"))||state.is(CityBlocks.vanilla("orange_terracotta"))
            ||state.is(CityMaterials.OCHRE)||state.is(CityMaterials.CORAL);}
    private boolean exists(NapoliMergellina.House h){
        int x=Math.clamp(h.x()+h.width()/2,chunk.getPos().getMinBlockX(),chunk.getPos().getMaxBlockX());
        int z=Math.clamp(h.z()+h.depth()/2,chunk.getPos().getMinBlockZ(),chunk.getPos().getMaxBlockZ());
        var base=chunk.getBlockState(new BlockPos(x,h.ground()-1,z));var ceiling=chunk.getBlockState(new BlockPos(x,h.ground()+storey(h)-1,z));
        return (base.is(Blocks.SPRUCE_PLANKS)||base.is(Blocks.STONE_BRICKS)||facade(base))&&(ceiling.is(Blocks.SPRUCE_PLANKS)||ceiling.is(Blocks.TUFF_BRICKS)||facade(ceiling)||ceiling.is(CityMaterials.MAJOLICA));
    }
    private void house(NapoliMergellina.House h){
        if(!exists(h))return;
        passages.clear();for(var point:CityLivingHomes.points(h)){passages.add(point.stand());passages.add(point.stand().above());}
        int g=h.ground(),top=roof(h),step=storey(h);Block paint=CityMaterials.facade(h.id().hashCode());
        for(int x=Math.max(h.x(),chunk.getPos().getMinBlockX());x<=Math.min(h.x()+h.width()-1,chunk.getPos().getMaxBlockX());x++)
            for(int z=Math.max(h.z(),chunk.getPos().getMinBlockZ());z<=Math.min(h.z()+h.depth()-1,chunk.getPos().getMaxBlockZ());z++){
                boolean edge=x==h.x()||x==h.x()+h.width()-1||z==h.z()||z==h.z()+h.depth()-1;
                if (!edge) {
                    for (int level = 0; level < h.floors(); level++) {
                        int base = g + level * step;
                        var foot = new BlockPos(x, base, z);
                        if (!ours(foot)) continue;
                        var block = chunk.getBlockState(foot);
                        if (block.is(Blocks.CALCITE) || block.is(Blocks.SMOOTH_SANDSTONE)) {
                            var head = foot.above(2);
                            if (ours(head) && chunk.getBlockState(head).is(block.getBlock()))
                                city.setBlock(foot, Blocks.STRIPPED_OAK_WOOD.defaultBlockState(), Block.UPDATE_CLIENTS);
                        }
                        if (block.getBlock() instanceof DoorBlock) lintel(foot);
                    }
                }
                if(edge)for(int y=g;y<top;y++){
                    var p=new BlockPos(x,y,z);if(!ours(p))continue;var old=chunk.getBlockState(p);
                    if(facade(old)||(y-g)%step==step-1&&old.is(Blocks.SPRUCE_PLANKS)){
                        Block material=y==g?Blocks.TUFF_BRICKS:(y-g)%step==step-1?Blocks.SMOOTH_SANDSTONE:paint;
                        boolean corner = (x == h.x() || x == h.x()+h.width()-1)
                                && (z == h.z() || z == h.z()+h.depth()-1);
                        if (corner && y > g) material = (y-g)%2 == 0 ? Blocks.CUT_SANDSTONE : Blocks.SMOOTH_SANDSTONE;
                        if (z == h.z()+h.depth()-1 && Math.abs(x-h.entrance().getX()) == 1 && y <= g+2)
                            material = Blocks.POLISHED_TUFF;
                        city.setBlock(p,material.defaultBlockState(),Block.UPDATE_CLIENTS);
                    }
                }
                var tile=new BlockPos(x,top,z);var state=chunk.getBlockState(tile);
                if(ours(tile)&&(state.is(Blocks.BRICK_SLAB)||state.is(Blocks.SMOOTH_STONE_SLAB)||state.is(CityMaterials.COPPI_SLAB))){
                    city.setBlock(tile,edge?CityMaterials.COPPI.defaultBlockState():CityMaterials.COPPI_SLAB.defaultBlockState(),Block.UPDATE_CLIENTS);
                }
                if (edge && ours(tile) && chunk.getBlockState(tile).is(CityMaterials.COPPI)) {
                    parapet(h, tile.above());
                }
            }
        var hood = CityLivingHomes.use(h, CityLivingHomes.Furniture.STOVE).block().above(2);
        if (ours(hood) && chunk.getBlockState(hood).is(NapoliFurniture.CAPPA)
                && chunk.getBlockState(hood.above(2)).isFaceSturdy(city, hood.above(2), Direction.DOWN)) {
            empty(hood.above(), Blocks.ANDESITE_WALL.defaultBlockState());
        }
        balcony(h);
        windows(h);
        if (h.id().startsWith("atlas_")) {
            for (int dz : new int[]{8, 10}) {
                var chair = new BlockPos(h.x()+4, g, h.z()+dz);
                if (ours(chair) && chunk.getBlockState(chair).getBlock() instanceof StairBlock)
                    city.setBlock(chair, NapoliFurniture.facing(NapoliFurniture.POLTRONA.defaultBlockState(),
                            Direction.EAST), Block.UPDATE_CLIENTS);
            }
        }
        var front=h.entrance().above(2);if(city.hasChunkAt(front.north())&&city.getBlockState(front.north()).isFaceSturdy(city,front.north(),Direction.SOUTH))
            empty(front,Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING,Direction.SOUTH));
        // Ground-floor ceramic kitchen flooring uses existing solid authored floors.
        for(int x=2;x<=5;x++)for(int z=2;z<=7;z++)floor(new BlockPos(h.x()+x,g-1,h.z()+z));
        if(h.id().startsWith("atlas_"))for(int level=0;level<h.floors();level++)rooms(h,g+level*5,level>0);
        if(h.style()>=0){
            var ladder=h.id().startsWith("atlas_")?new BlockPos(h.x()+1,top-1,h.z()+h.depth()-3):new BlockPos(h.x()+1,top-1,h.z()+1);
            var hatch=ladder.above();if(ours(hatch)&&chunk.getBlockState(ladder).is(Blocks.LADDER)&&chunk.getBlockState(hatch).is(CityMaterials.COPPI_SLAB))
                city.setBlock(hatch,Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING,Direction.SOUTH).setValue(TrapDoorBlock.HALF,Half.BOTTOM),Block.UPDATE_CLIENTS);
        }
    }
    private void lintel(BlockPos door) {
        var beam = door.above(2);
        if (!ours(beam)) return;
        var state = chunk.getBlockState(beam);
        if (state.is(Blocks.CALCITE) || state.is(Blocks.SMOOTH_SANDSTONE))
            city.setBlock(beam, Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private void parapet(NapoliMergellina.House home, BlockPos pos) {
        if (!ours(pos)) return;
        var old = chunk.getBlockState(pos);
        if (!old.isAir() && !old.is(Blocks.STONE_BRICK_WALL)) return;
        int x = pos.getX() - home.x(), z = pos.getZ() - home.z();
        int lastX = home.width() - 1, lastZ = home.depth() - 1;
        boolean alongX = z == 0 || z == lastZ;
        boolean alongZ = x == 0 || x == lastX;
        var wall = Blocks.STONE_BRICK_WALL.defaultBlockState()
                .setValue(BlockStateProperties.WEST_WALL, alongX && x > 0 ? WallSide.LOW : WallSide.NONE)
                .setValue(BlockStateProperties.EAST_WALL, alongX && x < lastX ? WallSide.LOW : WallSide.NONE)
                .setValue(BlockStateProperties.NORTH_WALL, alongZ && z > 0 ? WallSide.LOW : WallSide.NONE)
                .setValue(BlockStateProperties.SOUTH_WALL, alongZ && z < lastZ ? WallSide.LOW : WallSide.NONE)
                .setValue(BlockStateProperties.UP, alongX && alongZ || (alongX ? x : z) % 5 == 0);
        city.setBlock(pos, wall, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private void windows(NapoliMergellina.House h){
        int top=roof(h);for(int level=0;level<h.floors();level++)for(int dx=2;dx<h.width()-2;dx++)for(int dz:new int[]{0,h.depth()-1}){
            var window=new BlockPos(h.x()+dx,h.ground()+level*storey(h)+1,h.z()+dz);
            if(!ours(window))continue;var state=chunk.getBlockState(window);if(!state.is(Blocks.GLASS)&&!state.is(Blocks.GLASS_PANE))continue;
            for(int side:new int[]{-1,1})for(int y=window.getY();y<=Math.min(top-1,window.getY()+1);y++){
                var shutter=new BlockPos(window.getX()+side,y,window.getZ());if(ours(shutter)&&facade(chunk.getBlockState(shutter)))city.setBlock(shutter,Blocks.DARK_OAK_PLANKS.defaultBlockState(),Block.UPDATE_CLIENTS);
            }
        }
    }
    private void balconyShade(NapoliMergellina.House home, BlockPos exit) {
        // Leave the central run clear. Planters sit on the flush deck inside the railing.
        for (int dx : new int[]{3, home.width() - 4}) {
            var pot = new BlockPos(home.x() + dx, exit.getY(), exit.getZ() + 1);
            if (Math.abs(dx - home.width() / 2) < 2 || !ours(pot)) continue;
            if (chunk.getBlockState(pot.below()).is(Blocks.SMOOTH_SANDSTONE_SLAB))
                empty(pot, (dx % 2 == 0 ? Blocks.POTTED_RED_TULIP : Blocks.POTTED_FERN).defaultBlockState());
        }
        if (home.style() % 3 == 0 || home.width() < 12) return;
        var stripe = home.style() % 2 == 0 ? Blocks.BRICK_SLAB : Blocks.DARK_PRISMARINE_SLAB;
        for (int dx = -3; dx <= 3; dx++) {
            var mount = exit.east(dx).above(3);
            if (!city.hasChunkAt(mount) || !city.getBlockState(mount).isFaceSturdy(city, mount, Direction.SOUTH)) continue;
            var slab = (dx % 2 == 0 ? Blocks.SMOOTH_SANDSTONE_SLAB : stripe).defaultBlockState();
            var back = mount.south();
            if (!city.hasChunkAt(back)) continue;
            empty(back, slab.setValue(SlabBlock.TYPE, SlabType.DOUBLE));
            if (city.getBlockState(back).is(slab.getBlock()))
                empty(back.south(), slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        }
    }

    private void balcony(NapoliMergellina.House h){
        int y=h.ground()+storey(h);var exit=new BlockPos(h.x()+h.width()/2,y,h.z()+h.depth()-1);
        if (h.style() >= 0 && !h.id().startsWith("atlas_")) {
            door(exit, Direction.SOUTH);
            balconyShade(h, exit);
            int first = h.x() + 2, last = h.x() + h.width() - 3;
            for (int x = first; x <= last; x++) {
                var rail = new BlockPos(x, y, h.z() + h.depth() + 1);
                if (!ours(rail) || !chunk.getBlockState(rail).is(Blocks.SPRUCE_FENCE)) continue;
                var state = Blocks.SPRUCE_FENCE.defaultBlockState()
                        .setValue(FenceBlock.WEST, x > first)
                        .setValue(FenceBlock.EAST, x < last);
                if (x == first || x == last) {
                    var end = rail.north();
                    if (ours(end) && (chunk.getBlockState(end).isAir() || chunk.getBlockState(end).is(Blocks.SPRUCE_FENCE))
                            && chunk.getBlockState(end.below()).is(Blocks.SMOOTH_SANDSTONE_SLAB)) {
                        city.setBlock(end, Blocks.SPRUCE_FENCE.defaultBlockState()
                                .setValue(FenceBlock.NORTH, true).setValue(FenceBlock.SOUTH, true), Block.UPDATE_CLIENTS);
                        state = state.setValue(FenceBlock.NORTH, true);
                    }
                }
                city.setBlock(rail, state, Block.UPDATE_CLIENTS);
            }
        }
        for(int x=h.x()+1;x<h.x()+h.width()-1;x++)for(int z=h.z()+h.depth();z<=h.z()+h.depth()+1;z++){
            var pos=new BlockPos(x,y-1,z);if(ours(pos)&&chunk.getBlockState(pos).is(Blocks.SMOOTH_SANDSTONE_SLAB))
                city.setBlock(pos,Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP),Block.UPDATE_CLIENTS);
        }
    }
    private void rooms(NapoliMergellina.House h,int y,boolean upstairs){
        if(!upstairs){
            for(int z=1;z<=10;z++)for(int dy=0;dy<=3;dy++){
                if(dy>=2||z!=4&&z!=7)partition(new BlockPos(h.x()+6,y+dy,h.z()+z));
                if(dy>=2||z!=9)partition(new BlockPos(h.x()+10,y+dy,h.z()+z));
                if(z>=2&&(dy>=2||z!=9))partition(new BlockPos(h.x()+15,y+dy,h.z()+z));
            }
            door(new BlockPos(h.x()+6,y,h.z()+4),Direction.EAST);
            door(new BlockPos(h.x()+6,y,h.z()+7),Direction.EAST);
            door(new BlockPos(h.x()+15,y,h.z()+9),Direction.EAST);
        }
        door(new BlockPos(h.x()+10,y,h.z()+9),Direction.EAST);
        for(int x=7;x<=9;x++)for(int z=2;z<=9;z++)floor(new BlockPos(h.x()+x,y-1,h.z()+z));
        if(upstairs){
            // Preserve the furnished apartment layout and its existing beds, carpets and staircase.
            door(new BlockPos(h.x()+17,y,h.z()+9),Direction.EAST);
            door(new BlockPos(h.x()+11,y,h.z()+14),Direction.SOUTH);
            supported(new BlockPos(h.x()+8,y,h.z()+5),NapoliFurniture.facing(NapoliFurniture.WC.defaultBlockState(),Direction.WEST));
            supported(new BlockPos(h.x()+13,y,h.z()+18),NapoliFurniture.COFFEE_TABLE);
            supported(new BlockPos(h.x()+12,y,h.z()+19),NapoliFurniture.facing(NapoliFurniture.DIVANO.defaultBlockState(),Direction.NORTH));
            supported(new BlockPos(h.x()+18,y,h.z()+3),Blocks.BARREL);
            supported(new BlockPos(h.x()+18,y+1,h.z()+3),NapoliFurniture.LAMP);
        }
    }
    private void partition(BlockPos pos){if(!passages.contains(pos)&&ours(pos)&&chunk.getBlockState(pos).isAir())city.setBlock(pos,Blocks.CALCITE.defaultBlockState(),Block.UPDATE_CLIENTS);}
    private void door(BlockPos lower,Direction facing){
        var upper=lower.above();if(!ours(lower)||!ours(upper))return;
        var a=chunk.getBlockState(lower);var b=chunk.getBlockState(upper);
        if(!(a.isAir()||a.is(Blocks.CALCITE)||facade(a)||a.is(Blocks.GLASS)||a.is(Blocks.GLASS_PANE))||!(b.isAir()||b.is(Blocks.CALCITE)||facade(b)||b.is(Blocks.GLASS)||b.is(Blocks.GLASS_PANE)))return;
        var state=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,facing);
        city.setBlock(lower,state.setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER),Block.UPDATE_CLIENTS);
        city.setBlock(upper,state.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER),Block.UPDATE_CLIENTS);
        lintel(lower);
    }
    private void floor(BlockPos pos){if(ours(pos)&&chunk.getBlockState(pos).is(Blocks.SPRUCE_PLANKS))city.setBlock(pos,CityMaterials.MAJOLICA.defaultBlockState(),Block.UPDATE_CLIENTS);}
    private void supported(BlockPos pos,Block block){supported(pos,block.defaultBlockState());}
    private void supported(BlockPos pos,BlockState state){if(ours(pos)&&city.getBlockState(pos.below()).isFaceSturdy(city,pos.below(),Direction.UP))empty(pos,state);}
    private void empty(BlockPos pos,BlockState state){if(ours(pos)&&chunk.getBlockState(pos).isAir()&&!passages.contains(pos))city.setBlock(pos,state,Block.UPDATE_CLIENTS);}
    private void classic(CityProperty.Home h){
        var bounds=chunk.getPos();int minX=Math.max(h.min().getX(),bounds.getMinBlockX()),maxX=Math.min(h.max().getX(),bounds.getMaxBlockX()),minZ=Math.max(h.min().getZ(),bounds.getMinBlockZ()),maxZ=Math.min(h.max().getZ(),bounds.getMaxBlockZ());
        if(minX>maxX||minZ>maxZ)return;var paint=CityMaterials.facade(h.min().hashCode());
        for(int x=minX;x<=maxX;x++)for(int z=minZ;z<=maxZ;z++)if(x==h.min().getX()||x==h.max().getX()||z==h.min().getZ()||z==h.max().getZ())
            for(int y=Math.max(64,h.min().getY()+1);y<=h.max().getY();y++){var pos=new BlockPos(x,y,z);if(ours(pos)&&facade(chunk.getBlockState(pos)))city.setBlock(pos,paint.defaultBlockState(),Block.UPDATE_CLIENTS);}
    }
    private CityArchitecture(){throw new AssertionError();}
}
