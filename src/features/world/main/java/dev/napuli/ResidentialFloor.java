package dev.napuli;

import dev.napuli.RealNaplesGenerator.Canvas;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Flats in the unassigned wings. Reserve the complete footprint, its entrance and a
 * continuous gallery before building any of it, even when it spans several chunks. */
final class ResidentialFloor {
    private static final String[] FLAT = {
            "#########",
            "#FSkO#Wu#",
            "#....#..#",
            "#>t<.#.L#",
            "#....#|##",
            "##|#....#",
            "#A.g#..D#",
            "#l.G#.pD#",
            "#####|###"
    };
    private static final int WIDTH=9, PERIOD=11;

    private static int height(RealMap map, RealMap.Building b, int id, int left, int top) {
        int lowest=Integer.MAX_VALUE;
        for (int dx=-1;dx<=WIDTH;dx++) for(int dz=-1;dz<=WIDTH;dz++) {
            int x=left+dx,z=top+dz;
            if (map.buildingId(x,z)!=id || map.wall(x,z)!=0) return 0;
            if (b.way()==RealMap.STAIR && x>=b.stairX() && x<b.stairX()+6 && z>=b.stairZ() && z<b.stairZ()+6
                    || b.ladder() && Math.abs(x-b.stairX())+Math.abs(z-b.stairZ())<=2) return 0;
            lowest=Math.min(lowest,RealFacades.top(map,b,x,z));
        }
        return lowest;
    }

    static void column(Canvas c, RealMap map, RealMap.Building b, int id, int x, int z, int floor, int ceiling, int storey) {
        int u=Math.floorMod(x-b.stairX()-7,PERIOD), v=Math.floorMod(z-b.stairZ()-7,PERIOD);
        int left=x-u, top=z-v;
        if (u>=WIDTH || v>=WIDTH) {
            if (u==9 && v==4 || v==9 && u==4) c.set(x,ceiling-1,z,RealDecor.get("plafoniera"));
            return;
        }
        int limit=c.apartmentRoofs.computeIfAbsent(RealPlaces.key(left,top),key->height(map,b,id,left,top));
        if (limit<floor+4) {
            // Narrow, slanted ends stay open. Only fit a run of cabinets against a real exterior wall.
            if (u==4 && v==4) c.set(x,ceiling-1,z,RealDecor.get("plafoniera"));
            if (u<2 || u>5 || map.wall(x,z-1)==0 || map.wall(x,z-1)==RealMap.DOOR) return;
            for (int dx=2-u;dx<=5-u;dx++) {
                if (map.buildingId(x+dx,z-1)!=id || map.wall(x+dx,z-1)==0 || map.wall(x+dx,z-1)==RealMap.DOOR) return;
                for (int dz=0;dz<3;dz++) if (map.buildingId(x+dx,z+dz)!=id || map.wall(x+dx,z+dz)!=0
                        || RealFacades.top(map,b,x+dx,z+dz)<floor+4
                        || b.way()!=RealMap.NO_STAIR && Math.abs(x+dx-b.stairX())<=6 && Math.abs(z+dz-b.stairZ())<=6) return;
            }
            RealInteriors.piece(c,"FSKO".charAt(u-2),x,floor+1,z,Direction.SOUTH,id,ceiling);
            return;
        }
        char k=FLAT[v].charAt(u);
        int y=floor+1;
        if (k=='#') c.fill(x,y,ceiling-1,z,RealGround.PARETE);
        else if (k=='|') {
            c.fill(x,y+2,ceiling-1,z,RealGround.PARETE);
            RealRooms.leaf(c,x,y,z,v==8?Blocks.DARK_OAK_DOOR:Blocks.BIRCH_DOOR,Direction.NORTH);
        } else if (k=='g' || k=='G') {
            c.set(x,y,z,RealDecor.get((id+storey)%2==0?"letto_blu":"letto_sabbia")
                    .setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH)
                    .setValue(BlockStateProperties.BED_PART,k=='g'?BedPart.FOOT:BedPart.HEAD));
        } else if (k=='u') {
            c.set(x,y,z,NapoliShower.tray());
            c.set(x,y+1,z,NapoliShower.column());
        } else if (k=='k') c.set(x,y,z,NapoliFurniture.facing(NapoliFurniture.WORKTOP.defaultBlockState(),Direction.SOUTH));
        else if (k!='.') {
            var facing=switch(k) {
                case 'A','>' -> Direction.EAST;
                case 'D','<','L' -> Direction.WEST;
                default -> Direction.SOUTH;
            };
            if (k=='>' || k=='<') c.set(x,y,z,RealInteriors.own("sedia_imbottita",facing));
            else RealInteriors.piece(c,k,x,y,z,facing,id+storey,ceiling);
        }
        if (v<=3) c.set(x,floor,z,u>=6?RealGround.GRES:RealGround.CEMENTINE);
        if ((u==2 || u==6) && (v==2 || v==6))
            c.set(x,ceiling-1,z,RealDecor.get("plafoniera"));
    }

    private ResidentialFloor() {}
}
