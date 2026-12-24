package dev.napuli;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Additional road levels. A bridge does not replace the street passing beneath it. */
final class RealStructures {
    private RealStructures() {}
    private static final int TUNNEL=1, EDGE=2, LINE=4, LIGHT=8, PIER=16, STEP=32, STONE=64,
            RESTORE=128, MASONRY=256, PORTAL=512, KERB=1024;
    private static final Long2ObjectOpenHashMap<int[]> CHUNKS = new Long2ObjectOpenHashMap<>();

    static {
        try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Objects.requireNonNull(
                RealStructures.class.getResourceAsStream("/data/napuli/real_map/opere.gz")))))) {
            for (int n = in.readInt(); n > 0; n--) {
                long key = ChunkPos.pack(in.readShort(), in.readShort());
                var cells = new int[in.readUnsignedShort()];
                for (int i=0; i<cells.length; i++) cells[i] = in.readInt();
                CHUNKS.put(key,cells);
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), CONCRETE = RealNaplesGenerator.s("light_gray_concrete"),
            LINING = RealNaplesGenerator.s("smooth_stone"), RIB = RealNaplesGenerator.s("polished_andesite"),
            PARAPET = RealNaplesGenerator.s("stone_brick_wall"), LAMP = RealNaplesGenerator.s("sea_lantern"),
            COURSE = RealNaplesGenerator.s("stone_bricks"), TUFF = RealNaplesGenerator.s("tuff_bricks");

    /** A road can run below a solid building or above water. Check its actual level. */
    static boolean roadAt(int x, int feet, int z) {
        int[] entries = CHUNKS.get(ChunkPos.pack(x>>4,z>>4));
        if (entries == null || RealGrounds.plot(x,z)) return false;
        int cell = (x&15)<<4 | (z&15);
        for (int v : entries) {
            if ((v>>>24)!=cell || (v&EDGE)!=0 || RealNaplesGenerator.SEA + (v>>14&1023) - 31 != feet) continue;
            var building = RealMap.get().building(x,z);
            return building == null || (v&TUNNEL)!=0 && RealNaplesGenerator.SEA+building.base() >= feet+7;
        }
        return false;
    }

    static void build(RealNaplesGenerator.Canvas c, RealMap map) {
        var entries = CHUNKS.get(ChunkPos.pack(c.x1>>4,c.z1>>4));
        if (entries == null) return;
        // x:4, z:4, road level + 32:10, depth of arch - 1:3, details:11.
        for (int v : entries) {
            int x = c.x1 + (v >>> 28), z = c.z1 + (v >> 24 & 15);
            int y = RealNaplesGenerator.SEA + (v >> 14 & 1023) - 32;
            var building = map.building(x,z);
            int top = RealNaplesGenerator.SEA + (building == null ? map.ground(x,z) : building.base());
            boolean tunnel = (v & TUNNEL)!=0, edge = (v & EDGE)!=0;
            if (RealGrounds.plot(x,z) || building != null && (!tunnel || top < y+8)) continue;
            // The shallow mouths open onto the prison forecourt. A portal
            // wall here would close the driveway. Keep the deeper bore below it.
            if (tunnel && RealGrounds.access(x,z)>=0 && Math.abs(top-y)<=2) continue;
            if (tunnel) {
                boolean covered = top >= y+7, portal = (v & PORTAL)!=0;
                int roof = y + ((v & KERB)!=0 ? 5 : 6);
                if (edge) {
                    if (covered || portal || top>y+1) {
                        c.fill(x,y,roof,z,portal ? COURSE : LINING);
                        c.set(x,y+1,z,RIB);
                        c.set(x,y+2,z,portal ? RealGround.BUGNATO : CONCRETE);
                    }
                    continue;
                }
                c.fill(x,y+1,roof-1,z,AIR);
                if (covered || portal) {
                    c.set(x,roof,z,(v & LIGHT)!=0 ? LAMP : portal ? COURSE : RIB);
                } else c.fill(x,roof,Math.max(roof, top+2),z,AIR);
                if (y>top) c.fill(x,top+1,y-1,z,CONCRETE);
            } else {
                int gap = y-top;
                boolean historic = (v & MASONRY)!=0;
                var structure = historic ? TUFF : CONCRETE;
                if ((v & RESTORE)!=0 && building == null) {
                    int s = map.surface(x,z);
                    if (s==RealMap.ROAD || s==RealMap.LINE || s==RealMap.CROSSING || s==RealMap.SIDEWALK)
                        c.set(x,top,z,RealGround.BALLAST);
                }
                if ((v & PIER)!=0 || gap>0 && gap<4) {
                    c.fill(x,top+1,y-1,z,structure);
                    if (gap>=6) {
                        c.set(x,top+1,z,COURSE);
                        c.set(x,y-2,z,historic ? COURSE : RIB);
                    }
                }
                if (gap>1) c.fill(x,Math.max(top+1,y-1-(v >> 11 & 7)),y-1,z,structure);
                if (edge) {
                    c.set(x,y,z,historic ? COURSE : RIB);
                    c.set(x,y+1,z,historic ? PARAPET : CONCRETE);
                    continue;
                }
                // Remove the previous guardrails, foliage and the top of a cut at a ramp.
                c.fill(x,y+1,Math.max(y+5,top+2),z,AIR);
            }
            // Merge at grade with the existing zebra crossings and half steps
            // rather than painting over the last metre of the approach.
            int surface = map.surface(x,z);
            boolean joinsStreet = y==top && (surface==RealMap.LINE || surface==RealMap.CROSSING || surface==RealMap.ROAD);
            var paving = (v & STONE)!=0 ? RealGround.BASOLI : (v & LINE)!=0 || joinsStreet && surface!=RealMap.ROAD
                    ? RealGround.STRIPE : RealGround.ASPHALT;
            c.set(x,y,z,paving);
            if ((v & STEP)!=0 || joinsStreet && RealNaplesGenerator.halfStep(map,x,z,surface))
                c.set(x,y+1,z,RealGround.half(paving));
        }
    }
}
