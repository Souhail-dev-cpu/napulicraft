package dev.napuli;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The real sports halls of Naples where a club of the game is at home: inside the outline of the building the storeys go away and there are
 * a parquet floor, stands where there is room for them, and the machines of the club. Done once, the first time somebody comes near.
 */
enum Halls {
    /** where Napoli Basketball plays; the lower western wing is the volleyball court */
    PALABARBUTO("PalaBarbuto", "b_napoli", -5846.5, 1502, true, 1, -5873, 1466, -5805, 1538, -5855, 1472, new int[] {-5868, 1494, 0, 3}, true),
    BARBUTO_OVEST("PalaBarbuto, ala ovest", "v_napoli", -5894, 1504, true, 1, -5930, 1466, -5874, 1538, -5903, 1489, new int[] {-5914, 1499, 0, 2}, false),
    CAMALDOLI("Palestra dei Camaldoli", "b_camaldoli", -2025.5, -3857.5, false, .87, -2042, -3877, -2010, -3839, -2030, -3875, new int[] {-2037, -3869, 0, 2}, false),
    MUGNANO("Palazzetto di Mugnano", "b_mugnano", -3300.5, -7246, false, .9, -3326, -7264, -3289, -7228, -3303, -7264, new int[] {-3310, -7254, 0, 3}, false),
    CANGIANI("Polisportiva Pro Cangiani", "v_cangiani", -2400, -3089, true, 1, -2418, -3101, -2382, -3079, -2386, -3086, new int[] {-2413, -3094, 0, 2}, false);

    final String title, club; final double x, z, scale; final boolean along; final int x1, z1, x2, z2; final int[] gym; final boolean stands; private final int dx, dz;
    Halls(String title, String club, double x, double z, boolean along, double scale, int x1, int z1, int x2, int z2, int doorX, int doorZ, int[] gym, boolean stands) {
        this.title = title; this.club = club; this.x = x; this.z = z; this.along = along; this.scale = scale; this.x1 = x1; this.z1 = z1; this.x2 = x2; this.z2 = z2; dx = doorX; dz = doorZ; this.gym = gym; this.stands = stands;
    }
    TeamSport sport() { return TeamSport.with(club); }
    RealMap.Building building() { return RealMap.get().building((int) Math.floor(x), (int) Math.floor(z)); }
    int floor() { return RealNaplesGenerator.SEA + building().base() + 1; }
    Vec3 middle() { return new Vec3(x, floor(), z); }
    BlockPos block() { return BlockPos.containing(middle()); }
    /** on the pavement in front of the door */
    BlockPos door() { return DailyLife.ground(dx, dz); }
    NetGame.Place place() { return new NetGame.Place(middle(), along ? scale : 0, along ? 0 : scale); }
    double far(BlockPos p) { return Math.hypot(p.getX() - x, p.getZ() - z); }
    boolean inside(BlockPos p) { return p.getX() >= x1 && p.getX() <= x2 && p.getZ() >= z1 && p.getZ() <= z2 && Math.abs(p.getY() - floor()) < 12 && RealMap.get().building(p.getX(), p.getZ()) == building(); }
    double length() { return sport() == TeamSport.BASKET ? 14 : 9; }
    double width() { return sport() == TeamSport.BASKET ? 7.5 : 4.5; }
    static Halls at(BlockPos p) { for (var h : values()) if (h.inside(p)) return h; return null; }
    static Halls of(String club) { for (var h : values()) if (h.club.equals(club)) return h; return null; }

    /** where the six machines stand */
    List<BlockPos> machines() {
        var out = new ArrayList<BlockPos>(); for (int i = 0; i < PublicGym.Machine.values().length; i++) out.add(new BlockPos(gym[0] + i * gym[2], floor(), gym[1] + i * gym[3])); return out;
    }
    /** seats of the stands, from the first row, looking at the court */
    List<BlockPos> seats() {
        var out = new ArrayList<BlockPos>(); if (!stands) return out;
        for (int r = 1; r < ROWS; r += 2) for (int s = -1; s <= 1; s += 2) for (int a = -16; a <= 16; a++) if (Math.abs(a) > 1) out.add(new BlockPos((int) Math.floor(x) + a, floor() + r / 2 + 1, (int) Math.floor(z) + s * (FIRST + r) - (s < 0 ? 1 : 0)));
        return out;
    }
    private static final int FIRST = 11, ROWS = 8;

    boolean loaded(ServerLevel city) { for (int cx = x1 >> 4; cx <= x2 >> 4; cx++) for (int cz = z1 >> 4; cz <= z2 >> 4; cz++) if (!city.hasChunk(cx, cz)) return false; return true; }
    boolean built(ServerLevel city) { return city.getBlockState(block().below()) == RealGround.PARQUET; }

    /** a slice of the building at a time: true when it is finished; the middle of the court comes last and says that all the rest is there */
    boolean build(ServerLevel city, int slice) {
        int x = x1 + slice; if (x > x2) { finish(city); return true; }
        var p = new BlockPos.MutableBlockPos(); for (int z = z1; z <= z2; z++) column(city, x, z, p); return false;
    }
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState CEILING = RealGround.half(RealGround.LAMIERA).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP);
    private void set(ServerLevel city, BlockPos p, BlockState s) { if (city.getBlockState(p) != s) city.setBlock(p, s, 2 | 16); }
    private void column(ServerLevel city, int x, int z, BlockPos.MutableBlockPos p) {
        var map = RealMap.get(); var b = map.building(x, z); if (b == null || b != building() || map.wall(x, z) != 0) return;
        int base = RealNaplesGenerator.SEA + b.base(), top = RealFacades.top(map, b, x, z);
        double u = (along ? x + .5 - this.x : z + .5 - this.z) / scale, v = (along ? z + .5 - this.z : x + .5 - this.x) / scale;
        boolean court = Math.abs(u) < length() + 1.6 && Math.abs(v) < width() + 1.6;
        if (!block().below().equals(new BlockPos(x, base, z))) set(city, p.set(x, base, z), court ? RealGround.PARQUET : RealGround.PARQUET_DARK);
        // the wall between the two courts of the PalaBarbuto, with a passage at each end
        if (this == PALABARBUTO && x == x1) { for (int y = base + 1; y < top; y++) set(city, p.set(x, y, z), y < base + 4 && (Math.floorMod(z, 26) < 3) ? AIR : RealGround.PARETE); return; }
        int row = stands && Math.abs(u) < 17 ? (int) Math.floor(Math.abs(v)) - FIRST : -1; if (row >= ROWS) row = -1;
        // where the roof of the next column is lower the wall between the two stays; the tiles of a pitched roof are not seen from below
        int low = top; for (var d : Direction.Plane.HORIZONTAL) { int a = x + d.getStepX(), c = z + d.getStepZ(); if (map.building(a, c) == b && map.wall(a, c) == 0) low = Math.min(low, RealFacades.top(map, b, a, c)); }
        boolean lamp = Math.floorMod(x, 5) == 2 && Math.floorMod(z, 5) == 2;
        for (int y = base + 1; y < top; y++) {
            if (y >= low) { set(city, p.set(x, y, z), RealGround.WALL); continue; }
            var s = AIR; int h = y - base;
            if (row >= 0) {
                int step = row / 2 + 1; boolean aisle = Math.abs(u) < 1;
                if (h <= step) s = aisle && h == step && row % 2 == 0 ? RealGround.half(RealGround.CEMENTO) : RealGround.CEMENTO;
                else if (h == step + 1 && row % 2 == 1 && !aisle) s = RealDecor.get(Math.floorMod(x, 7) < 4 ? "sedile_stadio" : "sedile_stadio_bianco", v > 0 ? Direction.NORTH : Direction.SOUTH);
            }
            if (s == AIR && y == Math.min(top, low) - 1) s = lamp ? RealDecor.get("plafoniera") : stands ? AIR : CEILING;
            if (s == AIR && h == 4 && Math.floorMod(x, 5) == 0 && Math.floorMod(z, 5) == 0) s = Blocks.LIGHT.defaultBlockState();
            set(city, p.set(x, y, z), s);
        }
    }
    private void finish(ServerLevel city) {
        var machines = PublicGym.Machine.values(); int i = 0;
        for (var at : machines()) { if (city.getBlockState(at).isAir()) { set(city, at.below(), RealGround.GRES); set(city, at, machines[i].block.defaultBlockState()); } i++; }
        set(city, block().below(), RealGround.PARQUET);
    }
}
