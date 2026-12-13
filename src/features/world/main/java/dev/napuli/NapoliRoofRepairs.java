package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WallSide;

/** Target the authored roof outlines and the old seafront palm footprints. */
final class NapoliRoofRepairs {
    static void initialize() {} // Register the completion marker before world data is decoded.
    private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Boolean> DONE =
            net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.<Boolean>builder()
                    .persistent(com.mojang.serialization.Codec.BOOL).buildAndRegister(Napuli.id("roof_repairs_74"));
    static void upgrade(ServerLevel city){
        if(city.getAttachedOrElse(DONE,false))return;
        for(var home:CityProperty.authoredHomes(city)){
            var a=home.min();var b=home.max();
            if(NapoliAtlas.ORIGINAL.contains(a.getX(),a.getZ()) && NapoliAtlas.ORIGINAL.contains(b.getX(),b.getZ()))
                for(int y=b.getY();y<=b.getY()+2;y++)rim(city,a.getX(),b.getX(),a.getZ(),b.getZ(),y);
        }
        for(var h:NapoliMergellina.PROPERTIES)rim(city,h.x(),h.x()+h.width()-1,h.z(),h.z()+h.depth()-1,73);
        laundry(city);
        palms(city);
        city.setAttached(DONE,true);
    }

    private static void write(ServerLevel city,BlockPos at,BlockState state){
        if(!CityProperty.playerPlaced(city,at) && !city.getBlockState(at).equals(state))
            city.setBlock(at,state,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
    }

    static void rim(ServerLevel city,int left,int right,int back,int front,int y){
        for(int x=left;x<=right;x++)for(int z=back;z<=front;z++){
            if(x!=left && x!=right && z!=back && z!=front)continue;
            var at=new BlockPos(x,y,z);
            var wall=city.getBlockState(at);
            if(!wall.is(Blocks.BRICK_WALL))continue;
            var floor=at.below();
            var support=city.getBlockState(floor);
            if(support.is(Blocks.BRICK_SLAB)||support.is(Blocks.SMOOTH_STONE_SLAB)||support.is(CityMaterials.COPPI_SLAB)){
                write(city,floor,support.setValue(SlabBlock.TYPE,net.minecraft.world.level.block.state.properties.SlabType.DOUBLE));
            }
            boolean n=city.getBlockState(at.north()).is(Blocks.BRICK_WALL),s=city.getBlockState(at.south()).is(Blocks.BRICK_WALL);
            boolean e=city.getBlockState(at.east()).is(Blocks.BRICK_WALL),w=city.getBlockState(at.west()).is(Blocks.BRICK_WALL);
            write(city,at,wall.setValue(BlockStateProperties.NORTH_WALL,n?WallSide.LOW:wall.getValue(BlockStateProperties.NORTH_WALL))
                    .setValue(BlockStateProperties.SOUTH_WALL,s?WallSide.LOW:wall.getValue(BlockStateProperties.SOUTH_WALL))
                    .setValue(BlockStateProperties.EAST_WALL,e?WallSide.LOW:wall.getValue(BlockStateProperties.EAST_WALL))
                    .setValue(BlockStateProperties.WEST_WALL,w?WallSide.LOW:wall.getValue(BlockStateProperties.WEST_WALL))
                    .setValue(BlockStateProperties.UP,!(n&&s&&!e&&!w || e&&w&&!n&&!s)||!city.isEmptyBlock(at.above())));
        }
    }

    private static void laundry(ServerLevel city){
        rim(city,-37,-24,-122,-117,90);
        for(int x:new int[]{-32,-27}){
            for(int z=-121;z<=-118;z++){
                var beam=new BlockPos(x,93,z);
                if(city.getBlockState(beam).is(Blocks.SPRUCE_FENCE))
                    write(city,beam,Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.Z));
                var cloth=beam.below();
                if(city.getBlockState(beam).is(Blocks.STRIPPED_SPRUCE_LOG)
                        && (city.getBlockState(cloth).is(CityBlocks.vanilla("white_wool"))||city.getBlockState(cloth).is(CityBlocks.vanilla("light_blue_wool"))))
                    write(city,cloth,Blocks.AIR.defaultBlockState());
                // Wall banners hang from the side of the beam, with their cloth below it.
                var side=beam.east();
                if((z==-120||z==-119) && city.getBlockState(beam).is(Blocks.STRIPPED_SPRUCE_LOG) && city.isEmptyBlock(side)){
                    write(city,side,(z==-120?CityBlocks.vanilla("white_wall_banner"):CityBlocks.vanilla("light_blue_wall_banner")).defaultBlockState()
                            .setValue(WallBannerBlock.FACING,Direction.EAST));
                }
            }
        }
        // Tie the four terrace corners to the existing building immediately below.
        for(int x:new int[]{-37,-24})for(int z:new int[]{-122,-117}){
            var foot=new BlockPos(x,88,z);
            int y=88;
            while(y>=64 && city.isEmptyBlock(foot.atY(y)))y--;
            if(y>=64)for(int level=y+1;level<=88;level++)write(city,foot.atY(level),Blocks.CUT_SANDSTONE.defaultBlockState());
        }
    }

    private static void palms(ServerLevel city){
        for(int x=-68;x<=68;x+=20){
            if(Math.abs(x)<8)continue;
            int z=49+(int)(9*Math.pow(Math.abs(x)/73.0,1.6));
            boolean obstructed=false;
            for(var pos:BlockPos.betweenClosed(x-2,68,z-3,x+4,72,z+3)){
                var state=city.getBlockState(pos);
                if(state.is(Blocks.BRICKS)||state.is(Blocks.BRICK_SLAB)||state.is(Blocks.QUARTZ_PILLAR))obstructed=true;
            }
            if(!obstructed)continue;
            for(var pos:BlockPos.betweenClosed(x-2,70,z-3,x+4,71,z+3)){
                int dx=Math.abs(pos.getX()-x-1),dz=Math.abs(pos.getZ()-z);
                boolean tip=dx+dz==3 && (dx==0||dz==0);
                if((tip?pos.getY()==70:pos.getY()==71 && dx+dz<=2) && city.getBlockState(pos).is(Blocks.JUNGLE_LEAVES))
                    write(city,pos,Blocks.AIR.defaultBlockState());
            }
            for(int y=64;y<=70;y++){
                var at=new BlockPos(x+(y>=69?1:0),y,z);
                if(city.getBlockState(at).is(Blocks.JUNGLE_LOG))write(city,at,Blocks.AIR.defaultBlockState());
            }
        }
    }
    private NapoliRoofRepairs(){}
}
