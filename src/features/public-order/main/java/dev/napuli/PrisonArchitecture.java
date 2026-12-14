package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Service wings on a covered concourse, with an independent, walled sports and garden court. */
final class PrisonArchitecture extends NapoliPrison {
    private static final Block BASE=Blocks.POLISHED_DEEPSLATE, STONE=Blocks.TUFF_BRICKS;
    private static final Block GLASS=CityBlocks.vanilla("light_blue_stained_glass");
    private static final Block OCHRE=CityBlocks.vanilla("yellow_terracotta"), BLUE=CityBlocks.vanilla("cyan_terracotta");
    private final ServerLevel world;
    private final boolean street;

    PrisonArchitecture(ServerLevel world) {
        super(world);
        this.world=world;
        street=!PrisonCampus.inside(world);
    }

    @Override void set(BlockPos pos,BlockState state) {
        if (street && (CityProperty.playerPlaced(world,pos)
                || world.getBlockEntity(pos) instanceof Container chest && !chest.isEmpty())) return;
        if (state.isAir() && world.isEmptyBlock(pos)) return;
        super.set(pos,state);
    }

    void gatehouse() {
        fill(WEST,64,NORTH,EAST,81,SOUTH,Blocks.AIR);
        fill(WEST,63,NORTH,EAST,63,SOUTH,Blocks.GRASS_BLOCK);
        fill(134,63,8,138,63,77,Blocks.POLISHED_ANDESITE);
        for (int z:new int[]{18,37,56,74}) {
            fill(121,63,z-1,153,63,z+1,Blocks.SMOOTH_STONE);
            for (int x:new int[]{126,146}) {
                facing(x,64,z+2,Blocks.SPRUCE_STAIRS,Direction.SOUTH);
                facing(x+1,64,z+2,Blocks.SPRUCE_STAIRS,Direction.SOUTH);
                fill(x+2,64,z-2,x+2,66,z-2,BASE);
                put(x+2,67,z-2,Blocks.LANTERN);
            }
        }
        for (int z=24;z<74;z+=9) for (int x:new int[]{125,131,141,148}) tree(x,z);
        room(129,9,143,15,63,70,Blocks.SMOOTH_SANDSTONE);
        fill(129,69,9,143,69,9,BASE);
        fill(129,70,8,143,70,15,Blocks.STONE_BRICK_SLAB);
        for (int x:new int[]{129,134,138,143}) fill(x,64,9,x,68,9,STONE);
        for (int x:new int[]{130,139}) {
            fill(x,65,9,x+3,67,9,GLASS);
            fill(x,64,14,x+3,64,14,Blocks.DARK_OAK_PLANKS);
            put(x,65,14,Blocks.LECTERN);
            put(x+2,68,8,Blocks.LANTERN);
            put(x,69,12,Blocks.SEA_LANTERN);
        }
        fill(135,64,9,137,67,9,Blocks.AIR);
        fill(135,63,10,137,63,10,BLUE);
        sign(136,68,8,Direction.NORTH,"CASA","CIRCONDARIALE","POGGIOREALE","Ingresso");
        sign(134,65,8,Direction.NORTH,"Visitatori","Portineria","→");
        for (int i=0;i<3;i++) facing(135+i,69,8,CityBlocks.vanilla(
                new String[]{"red","white","green"}[i]+"_wall_banner"),Direction.NORTH);
    }

    /** The transfer happens on the blue threshold, before the closed door at the back of reception. */
    void gatehouseDoor() {
        var entrance=PrisonCampus.THRESHOLD.south(4);
        for (int dy=0;dy<2;dy++) {
            var half=entrance.above(dy);
            if (!world.isEmptyBlock(half) || !world.getBlockState(half.south()).is(Blocks.SMOOTH_SANDSTONE)
                    || CityProperty.playerPlaced(world,half) || CityProperty.playerPlaced(world,half.south())) return;
        }
        var black=CityBlocks.vanilla("black_concrete");
        put(entrance.south(),black);
        put(entrance.south().above(),black);
        door(entrance,Direction.NORTH);
        for (int dx=-1;dx<=1;dx++) for (int dy=0;dy<=2;dy++) {
            var frame=entrance.offset(dx,dy,0);
            if (world.isEmptyBlock(frame)) put(frame,dy==2 ? BASE : STONE);
        }
    }

    private void tree(int x,int z) {
        fill(x,64,z,x,67,z,Blocks.OAK_LOG);
        var leaves=Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT,true);
        for (int y=67;y<=70;y++) for (int i=-2;i<=2;i++) for (int j=-2;j<=2;j++)
            if (Math.abs(i)+Math.abs(j)<=Math.min(3,71-y) && (i!=0 || j!=0 || y>67))
                set(new BlockPos(x+i,y,z+j),leaves);
    }

    void build() {
        // Keep the original numbered cells, stairs, reception, infirmary and yard intact.
        for (int x:new int[]{40,232}) fill(x,64,25,x,73,128,STONE);
        fill(40,64,25,120,73,25,STONE);
        fill(154,64,25,232,73,25,STONE);
        fill(40,64,128,232,73,128,STONE);
        for (int x:new int[]{60,80,100,172,192,212}) {
            fill(x,64,26,x,71,48,STONE);
            fill(x,64,54,x,71,77,STONE);
        }
        for (int x:new int[]{40,232}) {
            fill(x-1,74,25,x+1,74,128,BASE);
            for (int z:new int[]{25,76,128}) tower(x,z);
        }
        for (int z:new int[]{25,128}) {
            for (int x:new int[]{41,154}) fill(x,74,z-1,x+77,74,z+1,BASE);
            if (z==128) fill(119,74,z-1,153,74,z+1,BASE);
        }
        for (int x:new int[]{80,136,192}) tower(x,128);
        for (int start:new int[]{41,150}) {
            int end=start==41 ? 124 : 231;
            fill(start,63,49,end,63,53,Blocks.SMOOTH_STONE);
            fill(start,63,51,end,63,51,start==41 ? OCHRE : BLUE);
            fill(start,70,49,end,70,53,BASE);
            for (int x=start+2;x<end;x+=5) {
                fill(x,70,50,x+2,70,52,GLASS);
                put(x+1,69,51,Blocks.SEA_LANTERN);
            }
        }
        // Open the two cross passages in the old inner perimeter.
        for (int x:new int[]{120,150}) {
            fill(x,64,50,x==120 ? 124 : 153,68,52,Blocks.AIR);
            fill(x,63,50,x+3,63,52,Blocks.POLISHED_ANDESITE);
        }
        for (int x:new int[]{122,150}) fill(x,67,50,x,68,52,BASE);
        fill(120,64,53,121,68,77,Blocks.AIR);
        fill(151,64,53,152,68,77,Blocks.AIR);
        fill(150,64,53,150,68,77,STONE);
        fill(122,64,53,122,68,77,STONE);
        for (int x:new int[]{120,151}) {
            fill(x,63,53,x+1,63,80,Blocks.POLISHED_ANDESITE);
            fill(x,69,53,x+1,69,77,BASE);
            for (int z=56;z<=76;z+=5) put(x,69,z,Blocks.SEA_LANTERN);
        }
        fill(153,64,26,153,69,48,STONE);
        fill(120,64,26,121,69,48,STONE);
        fill(151,64,26,152,69,48,STONE);
        for (var room:PrisonRoom.values()) wing(room);
        sign(122,67,54,Direction.SOUTH,"Sport e orti","↓");
        sign(123,67,51,Direction.EAST,"ALA OVEST","Mensa · Cucina","Lavoro · Arte","←");
        sign(149,67,51,Direction.WEST,"ALA EST","Libri · Scuola","Gioco · Sport","→");
        sports();
    }

    /** A public route above the existing roof. No opening connects the two sides of the visiting room. */
    void publicGallery() {
        fill(44,71,49,228,71,54,BASE);
        fill(45,72,50,227,75,53,Blocks.AIR);
        fill(45,71,51,227,71,52,Blocks.SMOOTH_STONE);
        for (int z:new int[]{49,54}) fill(44,72,z,228,74,z,Blocks.GLASS);
        for (int x:new int[]{44,228}) fill(x,72,50,x,74,53,Blocks.GLASS);
        for (int x=46;x<228;x+=6) {
            put(x,71,50,Blocks.SEA_LANTERN);
            put(x,71,53,Blocks.SEA_LANTERN);
        }
        for (var r:PrisonRoom.values()) {
            int x=r.x, edge=r.side<0 ? 49 : 54, end=edge+r.side*7;
            Direction face=r.side<0 ? Direction.SOUTH : Direction.NORTH;
            fill(x-7,71,Math.min(edge,end),x+7,71,Math.max(edge,end),Blocks.GLASS);
            fill(x-6,72,edge,x+6,74,edge,Blocks.AIR);
            fill(x-7,72,end,x+7,74,end,Blocks.GLASS);
            for (int d:new int[]{-7,7}) {
                fill(x+d,72,Math.min(edge,end),x+d,74,Math.max(edge,end),Blocks.GLASS);
                fill(x+d,72,edge,x+d,74,edge,x<136 ? OCHRE : BLUE);
                put(x+d,75,edge,Blocks.LANTERN);
            }
            sign(x-7,73,edge-r.side,face,r.name,r.service);
        }
        // Windows into the upper gallery and a glass bridge over the exercise yard.
        fill(133,71,49,139,74,49,Blocks.GLASS);
        fill(126,71,50,146,71,56,Blocks.GLASS);
        fill(127,72,54,145,74,54,Blocks.AIR);
        fill(126,72,57,146,74,57,Blocks.GLASS);
        for (int x:new int[]{126,146}) fill(x,72,54,x,74,56,Blocks.GLASS);
        for (int x:new int[]{131,141}) {
            fill(x,72,49,x,74,49,BASE);
            put(x,75,49,Blocks.LANTERN);
            sign(x,73,50,Direction.SOUTH,"PORTINERIA","Colloqui","e uscita","Clic destro");
        }
        sign(131,66,12,Direction.NORTH,"VISITATORI","Prenota qui","il colloquio","Clic destro");
        sign(141,66,12,Direction.NORTH,"VISITATORI","Galleria","panoramica","Clic destro");
        // Three numbered booths with a continuous counter and separate approaches.
        for (int x:new int[]{201,203}) fill(x,64,35,x,66,39,GLASS);
        for (int i=0;i<3;i++) {
            int x=200+2*i;
            put(x,63,35,OCHRE);
            put(x,63,39,BLUE);
            put(x,68,37,BASE);
            put(x,69,37,Blocks.SEA_LANTERN);
            sign(x,68,36,Direction.NORTH,"COLLOQUI","Posto "+(i+1));
            sign(x,68,38,Direction.SOUTH,"COLLOQUI","Posto "+(i+1));
        }
    }

    private void tower(int x,int z) {
        fill(x-2,64,z-2,x+2,73,z+2,BASE);
        room(x-3,z-3,x+3,z+3,74,80,Blocks.SMOOTH_SANDSTONE);
        for (int d:new int[]{-3,3}) {
            fill(x-2,76,z+d,x+2,78,z+d,GLASS);
            fill(x+d,76,z-2,x+d,78,z+2,GLASS);
        }
        fill(x-4,80,z-4,x+4,80,z+4,BASE);
        put(x,79,z,Blocks.SEA_LANTERN);
        for (int d:new int[]{-3,3}) for (int k:new int[]{-3,3}) put(x+d,74,z+k,Blocks.SEA_LANTERN);
    }

    private void wing(PrisonRoom r) {
        int x=r.x, front=r.door().getZ(), end=front+r.side*23;
        int north=Math.min(front,end),south=Math.max(front,end);
        Block stripe=r.staff ? BASE : x<136 ? OCHRE : BLUE;
        Direction outward=r.side>0 ? Direction.NORTH : Direction.SOUTH;
        room(x-9,north,x+9,south,63,71,Blocks.SMOOTH_SANDSTONE);
        fill(x-8,63,north+1,x+8,63,south-1,Blocks.SMOOTH_STONE);
        fill(x-9,64,front,x+9,64,front,STONE);
        fill(x-9,68,front,x+9,68,front,stripe);
        for (int d:new int[]{-9,-2,2,9}) fill(x+d,64,front,x+d,70,front,STONE);
        for (int d:new int[]{-7,4}) {
            fill(x+d,65,front,x+d+3,67,front,GLASS);
            for (int z=north+3;z<south;z+=6) {
                fill(x+d,71,z,x+d+3,71,z+2,GLASS);
                put(x+d,70,z,Blocks.SEA_LANTERN);
            }
        }
        fill(x-1,64,front,x+1,67,front,stripe);
        door(r.door(),outward);
        sign(x,67,front-r.side,outward,r.name,r.service,r.staff ? "Riservato" : "Apri la porta");
        for (int d:new int[]{-2,2}) put(x+d,66,front-r.side,Blocks.LANTERN);
        fill(x-8,66,end,x+8,67,end,GLASS);
        fill(x-8,64,end-r.side,x+8,64,end-r.side,Blocks.QUARTZ_BRICKS);
        for (int d:new int[]{-7,7}) put(x+d,65,end-r.side,Blocks.POTTED_FERN);
        for (int i=0;i<r.stations.length;i++) {
            var pos=r.station(i);
            put(pos,r.stations[i]);
            put(pos.below(),stripe);
        }
        for (int d:new int[]{-5,5}) for(int depth:new int[]{9,14,19}) furnish(r,d,depth);
        if (r==PrisonRoom.MESS || r==PrisonRoom.DINING) {
            fill(x-6,64,front+r.side*4,x+6,64,front+r.side*4,Blocks.SMOOTH_QUARTZ);
            for(int i:new int[]{-5,0,5}) put(r.at(i,4).above(),i==0 ? Blocks.CAKE : Blocks.BARREL);
        }
        if (r==PrisonRoom.CHAPEL) {
            put(r.at(0,20),Blocks.LECTERN);
            fill(x,65,end,x,69,end,Blocks.GOLD_BLOCK);
            fill(x-1,68,end,x+1,68,end,Blocks.GOLD_BLOCK);
        }
        if (r==PrisonRoom.SCHOOL) fill(x-5,65,end,x+5,68,end,Blocks.DARK_PRISMARINE);
        if (r==PrisonRoom.VISITS) {
            fill(x-8,65,front-11,x+8,67,front-11,GLASS);
            fill(x-8,64,front-11,x+8,64,front-11,Blocks.SMOOTH_QUARTZ);
        }
        if (r==PrisonRoom.LIBRARY || r==PrisonRoom.SCHOOL) put(r.at(0,5),Blocks.LECTERN);
    }

    private void furnish(PrisonRoom r,int d,int depth) {
        var p=r.at(d,depth);
        int x=p.getX(),z=p.getZ();
        switch (r) {
            case BARRACKS -> {
                var bed=CityBlocks.vanilla("blue_bed").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST);
                set(p,bed.setValue(BlockStateProperties.BED_PART,BedPart.FOOT));
                set(p.east(),bed.setValue(BlockStateProperties.BED_PART,BedPart.HEAD));
                put(p.east(2),Blocks.BARREL);
                put(p.east(2).above(),Blocks.LANTERN);
                fill(x-2,64,z,x-2,65,z,Blocks.SPRUCE_PLANKS);
            }
            case LIBRARY -> {
                fill(x-2,64,z,x+2,66,z,Blocks.BOOKSHELF);
                put(p.south(2),Blocks.LECTERN);
            }
            case KITCHEN, LAUNDRY, WORKSHOP -> {
                fill(x-2,64,z,x+2,64,z,Blocks.SMOOTH_QUARTZ);
                for (int i=0;i<3;i++) put(p.offset(i*2-2,0,0),r.stations[i]);
                put(p.above(),Blocks.LANTERN);
            }
            case FITNESS -> {
                fill(x-2,64,z,x+2,64,z,Blocks.POLISHED_ANDESITE_SLAB);
                for(int i:new int[]{-2,2}) put(p.offset(i,1,0),Blocks.POLISHED_BLACKSTONE);
                fill(x-1,65,z,x+1,65,z,Blocks.IRON_BARS);
            }
            case MUSIC -> {
                fill(x-2,64,z,x+2,64,z,Blocks.NOTE_BLOCK);
                put(p,Blocks.JUKEBOX);
                facing(x,64,z-1,Blocks.SPRUCE_STAIRS,Direction.NORTH);
            }
            case CHAPEL -> {
                for(int i=-2;i<=2;i++) facing(x+i,64,z,Blocks.DARK_OAK_STAIRS,Direction.NORTH);
            }
            default -> {
                fill(x-2,64,z,x+2,64,z,Blocks.SPRUCE_SLAB);
                for (int i:new int[]{-1,1}) {
                    facing(x+i,64,z-1,Blocks.SPRUCE_STAIRS,Direction.NORTH);
                    facing(x+i,64,z+1,Blocks.SPRUCE_STAIRS,Direction.SOUTH);
                }
                switch (r) {
                    case SCHOOL, OFFICE -> put(p,Blocks.LECTERN);
                    case ART -> put(p,Blocks.CARTOGRAPHY_TABLE);
                    case RECREATION -> {
                        put(p,Blocks.CHISELED_QUARTZ_BLOCK);
                        put(p.above(),CityBlocks.vanilla("black_carpet"));
                    }
                    case LOUNGE -> put(p,Blocks.BOOKSHELF);
                    default -> {}
                }
            }
        }
    }

    private void sports() {
        fill(41,63,78,231,63,86,Blocks.SMOOTH_STONE);
        for (int z:new int[]{80,85,124,125}) fill(44,63,z,228,63,z,Blocks.POLISHED_ANDESITE);
        for (int x:new int[]{45,95,120,152,177,227}) {
            fill(x-1,63,87,x+1,63,123,Blocks.POLISHED_ANDESITE);
            for (int z:new int[]{86,122}) {
                fill(x+2,64,z,x+2,71,z,BASE);
                fill(x+1,72,z,x+3,72,z,Blocks.SEA_LANTERN);
            }
        }
        for (int x:new int[]{70,202}) {
            fill(x-21,63,92,x+21,63,119,x==70 ? CityBlocks.vanilla("green_terracotta") : OCHRE);
            for (int k:new int[]{-21,0,21}) fill(x+k,63,92,x+k,63,119,Blocks.CALCITE);
            for (int z:new int[]{92,119}) fill(x-21,63,z,x+21,63,z,Blocks.CALCITE);
            for (int k:new int[]{-21,21}) {
                for (int z:new int[]{103,108}) fill(x+k,64,z,x+k,66,z,Blocks.QUARTZ_PILLAR);
                fill(x+k,67,103,x+k,67,108,Blocks.QUARTZ_PILLAR);
            }
            for(int i=-18;i<=18;i++) facing(x+i,64,90,Blocks.SPRUCE_STAIRS,Direction.NORTH);
        }
        for (int x:new int[]{100,157}) {
            for(int z=94;z<=118;z+=4) {
                fill(x,64,z,x+14,64,z,Blocks.MOSS_BLOCK);
                for(int i=0;i<15;i++) put(x+i,65,z,i%3==0 ? Blocks.POPPY : Blocks.FERN);
            }
            put(x,64,91,Blocks.COMPOSTER);
            put(x+14,64,91,Blocks.WATER_CAULDRON);
        }
        for (int x:new int[]{125,147}) for (int z:new int[]{91,100,109,118}) tree(x,z);
        fill(131,63,90,141,63,120,Blocks.SMOOTH_STONE);
        for (int x:new int[]{130,142}) for (int z=93;z<=117;z+=6) {
            fill(x,64,z,x,67,z,Blocks.SMOOTH_SANDSTONE);
            put(x,68,z,Blocks.LANTERN);
        }
        fill(130,69,92,142,69,118,GLASS);
        for(int z=95;z<=115;z+=5) for(int x:new int[]{132,140})
            facing(x,64,z,Blocks.SPRUCE_STAIRS,x==132 ? Direction.WEST : Direction.EAST);
    }
}
