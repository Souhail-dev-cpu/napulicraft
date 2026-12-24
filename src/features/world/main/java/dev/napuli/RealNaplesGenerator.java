package dev.napuli;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * Naples at 1:1 (one block = one metre): terrain, streets, real building outlines, façades and street furniture.
 * Every column only depends on {@link RealMap}, so chunks are built on the worldgen threads without touching neighbours.
 */
public final class RealNaplesGenerator extends ChunkGenerator {
    static final MapCodec<RealNaplesGenerator> CODEC = Biome.CODEC.fieldOf("biome").xmap(RealNaplesGenerator::new, g -> g.biome);
    /** water surface block; a street h metres above the sea has its paving at SEA + h */
    static final int SEA = 62, BOTTOM = 30;
    private final Holder<Biome> biome;

    static void register() { Registry.register(BuiltInRegistries.CHUNK_GENERATOR, Napuli.id("napoli_reale"), CODEC); }

    RealNaplesGenerator(Holder<Biome> biome) {
        super(new FixedBiomeSource(biome));
        this.biome = biome;
    }

    // ------------------------------------------------------------------ palette
    private static Block b(String name) { return CityBlocks.vanilla(name); }
    static BlockState s(String name) { return b(name).defaultBlockState(); }

    private static final class Palette {
        // ochre, pompeian red, rose, cream, grey-white, orange, tuff, white, piperno, brick
        static final BlockState[][] PLASTER = {
                {CityMaterials.OCHRE.defaultBlockState(), s("yellow_terracotta")}, {s("red_terracotta"), s("red_terracotta")},
                {CityMaterials.CORAL.defaultBlockState(), s("pink_terracotta")}, {s("smooth_sandstone"), s("smooth_sandstone")},
                {s("white_terracotta"), s("white_terracotta")}, {s("orange_terracotta"), s("terracotta")},
                {s("cut_sandstone"), s("sandstone")}, {s("calcite"), s("calcite")}, {s("polished_andesite"), s("andesite")}, {s("bricks"), s("bricks")}};
        static final BlockState STONE = s("stone"), BASE = s("polished_andesite"), COURSE = s("smooth_stone"), QUOIN = s("smooth_quartz"),
                FLOOR = s("spruce_planks"), ROOF = s("light_gray_concrete"), COPPI = CityMaterials.COPPI.defaultBlockState(), GLASS = s("tinted_glass"),
                SHOP = s("glass"), SHUTTERED = s("light_gray_concrete"), AIR = Blocks.AIR.defaultBlockState(), LIGHT = s("light").setValue(BlockStateProperties.LEVEL, 11),
                SLAB = s("smooth_stone_slab"), BARS = s("iron_bars"), SHUTTER = s("dark_oak_trapdoor").setValue(BlockStateProperties.OPEN, true),
                GREEN_SHUTTER = s("warped_trapdoor").setValue(BlockStateProperties.OPEN, true), BROWN_SHUTTER = s("spruce_trapdoor").setValue(BlockStateProperties.OPEN, true),
                WATER = s("water"), SAND = s("sand"), BEDROCK = s("bedrock"), TUFF = s("tuff_bricks"), DIRT = s("dirt");
        static final BlockState[] AWNING = {s("red_concrete"), s("green_concrete"), s("blue_concrete"), s("black_concrete"), s("white_concrete"), s("brown_concrete")};
    }

    static BlockState plaster(int colour, int x, int y, int z) {
        var p = Palette.PLASTER[colour];
        return p[patch(x, y, z) ? 1 : 0];
    }

    /** broad weathering patches, never single speckles */
    static boolean patch(int x, int y, int z) { return hash(x >> 2, y >> 2, z >> 2) % 5 == 0; }

    static int hash(int a, int b, int c) {
        int h = a * 73428767 ^ b * 912931 ^ c * 42317861;
        h = (h ^ h >>> 13) * 1274126177;
        return (h ^ h >>> 16) & 0x7fffffff;
    }

    // ------------------------------------------------------------------ one chunk
    /** writes only inside the chunk being generated */
    static final class Canvas {
        final ChunkAccess chunk;
        final java.util.Map<Long,Integer> apartmentRoofs = new java.util.HashMap<>();
        final int x1, z1;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        /** clients only, known shape, no side effects of the block that goes, no onPlace */
        private static final int LATE = 2 | 16 | 256 | 512;
        Canvas(ChunkAccess chunk) { this.chunk = chunk; x1 = chunk.getPos().getMinBlockX(); z1 = chunk.getPos().getMinBlockZ(); }
        boolean has(int x, int z) { return x >= x1 && z >= z1 && x < x1 + 16 && z < z1 + 16; }
        void set(int x, int y, int z, BlockState state) {
            if (!has(x, z) || y <= chunk.getMinY() || y >= chunk.getMaxY()) return;
            // a later piece can take the place of a sign that already had its text
            // in a chunk that is just being loaded a block may not ask the level for anything: the level would wait for that very chunk
            if (chunk.setBlockState(pos.set(x, y, z), state, LATE) instanceof BlockState old && old.hasBlockEntity() && !state.hasBlockEntity()) chunk.removeBlockEntity(pos);
        }
        void fill(int x, int y1, int y2, int z, BlockState state) { for (int y = y1; y <= y2; y++) set(x, y, z, state); }
        BlockState get(int x, int y, int z) { return chunk.getBlockState(pos.set(x, y, z)); }
    }

    @Override
    public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random, StructureManager structures,
            WorldGenRegion region, Set<Holder<Biome>> biomes) {
        build(new Canvas(chunk));
        return CompletableFuture.completedFuture(chunk);
    }

    static void build(Canvas c) {
        var map = RealMap.get();
        for (int x = c.x1; x < c.x1 + 16; x++) for (int z = c.z1; z < c.z1 + 16; z++) column(c, map, x, z);
        for (int x = c.x1 - 6; x < c.x1 + 22; x++) for (int z = c.z1 - 6; z < c.z1 + 22; z++) if (map.wall(x, z) == RealMap.DOOR) doorway(c, map, x, z);
        int cx = c.x1 >> 4, cz = c.z1 >> 4;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            for (var shop : map.shops(cx + dx, cz + dz)) RealShops.place(c, map, shop);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            for (var item : map.items(cx + dx, cz + dz)) RealFurniture.place(c, map, item);
        RealFurniture.clearance(c, map);
        QuartieriPassages.build(c);
        Androni.build(c);
        Androni.done(c.chunk);
        RealRooms.signs(c, RealPlaces.near(cx, cz));
        RealGrounds.place(c);
        RealGrounds.yard(c);
        RealStructures.build(c, map);
        CityRailway.place(c);
        RealEntrances.build(c, map);
        if (cx >= 18 && cx <= 22 && cz >= -23 && cz <= -17)
            for (int x = c.x1; x < c.x1 + 16; x++) for (int z = c.z1; z < c.z1 + 16; z++) RealLandmarks.castleStairs(c, map, x, z);
    }

    /** the level people walk on at this point, as the y of the paving block */
    static int street(RealMap map, int x, int z) {
        var b = map.building(x, z);
        return SEA + (b != null && b.style().equals("galleria") ? b.base() : map.ground(x, z));
    }

    private static void column(Canvas c, RealMap map, int x, int z) {
        c.set(x, BOTTOM, z, Palette.BEDROCK);
        var building = map.building(x, z);
        int top = SEA + map.ground(x, z), surface = map.surface(x, z);
        if (building == null && surface == RealMap.SEA) {
            int floor = SEA - 5 - hash(x >> 3, 0, z >> 3) % 3;
            c.fill(x, BOTTOM + 1, floor - 1, z, Palette.STONE);
            c.set(x, floor, z, Palette.SAND);
            c.fill(x, floor + 1, SEA, z, Palette.WATER);
            return;
        }
        c.fill(x, BOTTOM + 1, top - 1, z, Palette.STONE);
        if (building != null) {
            int base = SEA + building.base();
            // walls reach down to the street on the low side of a slope; cellars are solid
            for (int y = Math.min(top, base); y <= Math.max(top, base); y++) c.set(x, y, z, y > base ? Palette.AIR : Palette.TUFF);
            if (RealLandmarks.column(c, map, building, x, z, base)) return;
            if (building.kind() == 2) { kiosk(c, map, building, x, z, base); return; }
            palazzo(c, map, building, x, z, base);
            return;
        }
        if (surface == RealMap.POOL) { c.set(x, top - 2, z, s("light_blue_terracotta")); c.set(x, top - 1, z, Palette.WATER); c.set(x, top, z, Palette.WATER); return; }
        c.set(x, top, z, paving(surface, x, z));
        if (top >= SEA+5 && (surface == RealMap.GRASS || surface == RealMap.PLAZA
                || surface == RealMap.ROAD || surface == RealMap.SIDEWALK || surface == RealMap.BASOLI
                || surface == RealMap.CROSSING || surface == RealMap.LINE)) {
            // A narrow strip between roads at different levels sometimes
            // cannot carry a bank. Face just the exposed cut in local stone.
            int low = top;
            for (var d : Direction.Plane.HORIZONTAL) {
                int a = x+d.getStepX(), b = z+d.getStepZ();
                int h = SEA+map.ground(a,b);
                if (h < low-1 && map.buildingId(a,b)==0 && map.surface(a,b)!=RealMap.SEA) low = h;
            }
            if (top-low >= 3) {
                for (int y=low+1; y<top; y++) c.set(x,y,z, y==top-1 || y%5==0
                        ? RealGround.BUGNATO : patch(x,y,z) ? RealGround.TUFO : Palette.TUFF);
            }
        }
        if (surface == RealMap.GRASS || surface == RealMap.PITCH) c.fill(x, top - 2, top - 1, z, Palette.DIRT);
        if (surface == RealMap.GRASS && !RealLandmarks.infield(x, z)) wild(c, x, top + 1, z);
        if (surface == RealMap.PITCH || surface == RealMap.GRASS && RealLandmarks.infield(x, z)) RealLandmarks.pitch(c::set, x, top, z);
        // half steps on the slopes: streets can be walked and driven without jumping
        if (halfStep(map, x, z, surface)) c.set(x, top + 1, z, half(surface, x, z));
        // a parapet along the sea
        if (surface != RealMap.ROCK && surface != RealMap.SAND && surface != RealMap.QUAY) for (var d : Direction.Plane.HORIZONTAL)
            if (map.inside(x + d.getStepX(), z + d.getStepZ()) && map.buildingId(x + d.getStepX(), z + d.getStepZ()) == 0 && map.surface(x + d.getStepX(), z + d.getStepZ()) == RealMap.SEA && map.ground(x, z) >= 2) {
                c.set(x, top + 1, z, RealGround.PIETRA);
                break;
            }
    }

    static boolean halfStep(RealMap map, int x, int z, int surface) {
        if (surface == RealMap.GRASS || surface == RealMap.PITCH || surface == RealMap.BALLAST
                || surface == RealMap.SAND || surface == RealMap.SEA || surface == RealMap.POOL) return false;
        int next = map.ground(x, z) + 1;
        for (var d : Direction.Plane.HORIZONTAL) {
            int a = x + d.getStepX(), e = z + d.getStepZ();
            // A retaining wall on the side must not suppress a step up the road.
            if (map.ground(a, e) == next && map.buildingId(a, e) == 0
                    && map.surface(a, e) != RealMap.SEA && map.surface(a, e) != RealMap.POOL) return true;
        }
        return false;
    }

    /** tufts and flowers, thicker away from the lawns that are mown */
    private static void wild(Canvas c, int x, int y, int z) {
        int h = hash(x, 9, z) % 100, thick = hash(x >> 4, 8, z >> 4) % 3;
        if (h < 10 * thick) c.set(x, y, z, s(h % 11 == 0 ? "poppy" : h % 13 == 0 ? "dandelion" : h % 3 == 0 ? "fern" : "short_grass"));
    }

    static BlockState paving(int surface, int x, int z) {
        return switch (surface) {
            case RealMap.ROAD -> RealGround.ASPHALT;
            case RealMap.LINE, RealMap.CROSSING -> RealGround.STRIPE;
            case RealMap.SIDEWALK -> RealGround.SIDEWALK;
            case RealMap.BASOLI -> RealGround.BASOLI;
            case RealMap.TRAM -> RealGround.BASOLI;
            case RealMap.STEPS -> RealGround.STEPS;
            case RealMap.GRASS -> RealGround.LAWN;
            case RealMap.PITCH -> s("grass_block");
            case RealMap.PARK_PATH -> RealGround.BALLAST;
            case RealMap.QUAY -> RealGround.QUAY;
            case RealMap.ROCK -> RealGround.PIPERNO;
            case RealMap.SAND -> s("sand");
            case RealMap.BALLAST -> RealGround.BALLAST;
            case RealMap.TRACK -> s("red_terracotta");
            default -> RealGround.PLAZA;
        };
    }

    private static BlockState half(int surface, int x, int z) {
        // Keep crossings, lane markings and stone paving visible on the uphill half block.
        return RealGround.half(surface == RealMap.TRACK ? RealGround.TRACK : paving(surface, x, z));
    }

    // ------------------------------------------------------------------ palazzi
    /** every entrance opens at street level; a few steps inside make up for the slope */
    private static void doorway(Canvas c, RealMap map, int x, int z) {
        var b = map.building(x, z);
        if (b.kind() == 2 || !RealLandmarks.plainFront(b)) return;
        var d = dir(map.facing(x, z));
        if (map.buildingId(x + d.getStepX(), z + d.getStepZ()) != 0) return;
        int out = SEA + map.ground(x + d.getStepX(), z + d.getStepZ()), base = SEA + b.base(), rise = base - out, high = b.kind() == 1 ? 4 : 3;
        if (b.kind() == 1 && rise < -2 && rise >= -6) {
            RealLandmarks.churchEntrance(c, map, x, z, d, out, base);
            return;
        }
        if (rise > 5 || rise < (groundFloor(b) == 5 ? -3 : -2)) return;
        // On steep descents the first step belongs in the threshold, before the upper floor.
        if (rise == -3) {
            out--;
            rise++;
        }
        int id = map.buildingId(x, z);
        for (int e = 0; e <= Math.abs(rise); e++) {
            int a = x - d.getStepX() * e, q = z - d.getStepZ() * e, y = out + Integer.signum(rise) * e;
            if (map.buildingId(a, q) != id || e > 0 && map.wall(a, q) != 0) return;
            if (b.ladder() && a == b.stairX() && q == b.stairZ()) continue;
            c.set(a, y, q, rise > 0 && e > 0 ? RealDecor.get("scala_di_marmo").setValue(BlockStateProperties.HORIZONTAL_FACING, d.getOpposite())
                    : rise < 0 && e < -rise ? RealGround.MARMO : RealGround.PIETRA);
            if (rise < 0) c.fill(a, Math.min(y, base), y - 1, q, RealGround.MARMO);
            c.fill(a, y + 1, e == 0 ? Math.min(y + high, base + groundFloor(b)) : Math.min(Math.max(y, base) + high, base + groundFloor(b) - 1), q, e == 0 ? RealFacadeBlock.WAY : Palette.AIR);
        }
        // a partition right behind the entrance would make it a door to nowhere
        int a = x - d.getStepX() * (Math.abs(rise) + 1), q = z - d.getStepZ() * (Math.abs(rise) + 1);
        if (!c.has(a, q) || map.buildingId(a, q) != id || map.wall(a, q) != 0) return;
        for (int y = base + 1; y <= base + 2; y++) if (c.get(a, y, q).is(RealGround.PARETE.getBlock())) {
            var at = new BlockPos(a, y, q);
            if (RealPlaces.near(at).stream().noneMatch(u -> u.contains(at) || u.contains(at.north()) || u.contains(at.south()) || u.contains(at.east()) || u.contains(at.west()))) c.set(a, y, q, Palette.AIR);
        }
    }

    static int groundFloor(RealMap.Building b) { return b.height() >= 9 ? 5 : 3; }
    static Direction dir(int facing) { return switch (facing) { case 0 -> Direction.NORTH; case 1 -> Direction.EAST; case 2 -> Direction.SOUTH; default -> Direction.WEST; }; }

    private static void kiosk(Canvas c, RealMap map, RealMap.Building b, int x, int z, int base) {
        c.set(x, base, z, Palette.COURSE);
        boolean wall = map.wall(x, z) != 0;
        for (int y = 1; y <= Math.min(3, b.height()); y++) c.set(x, base + y, z, wall ? (y == 2 ? Palette.SHOP : RealGround.CHIOSCO) : Palette.AIR);
        c.set(x, base + Math.min(3, b.height()) + 1, z, RealGround.half(RealGround.LAMIERA));
    }

    static void palazzo(Canvas c, RealMap map, RealMap.Building b, int x, int z, int base) {
        int measured = map.roof(x, z), gf = groundFloor(b), top = RealFacades.top(map, b, x, z), wall = map.wall(x, z), seed = map.buildingId(x, z);
        boolean stairwell = b.way()==RealMap.STAIR && x>=b.stairX() && x<b.stairX()+6
                && z>=b.stairZ() && z<b.stairZ()+6;
        if (stairwell) top = Math.max(top, base+b.height());
        boolean church = b.kind() == 1, royal = b.style().equals("reale");
        c.set(x, base, z, church ? RealGround.SCACCHI : RealGround.GRES);
        if (wall == 0) {
            if (church) RealInteriors.church(c, map, b, x, z, base, top);
            else RealInteriors.column(c, map, b, seed, x, z, base, top, gf);
            // where a wing is lower, the taller one shows its own wall
            if (measured > 0 && !stairwell) {
                int low = top;
                for (int f = 0; f < 4; f++) { int nx = x + dir(f).getStepX(), nz = z + dir(f).getStepZ(); if (map.buildingId(nx, nz) == seed && map.roof(nx, nz) > 0) low = Math.min(low, base + Math.max(map.roof(nx, nz), gf + 1)); }
                if (low<top) {
                    var units=RealPlaces.near(x>>4,z>>4);
                    for (int y=low; y<top; y++) {
                        var at = new BlockPos(x,y,z);
                        if (units.stream().noneMatch(u -> u.contains(at))) c.set(x,y,z,RealGround.WALL);
                    }
                }
            }
        } else {
            // the wall itself: RealFacadeModel draws it on the real line; it reaches down to the lowest street around
            int low = RealFacades.low(map, b, seed, x, z);
            for (int y = low + 1; y <= top + 1; y++) c.set(x, y, z, y < top && RealFacades.lit(map, x, y, z) ? RealFacadeBlock.WINDOW : RealFacadeBlock.WALL);
            if (b.style().equals("reale")) RealLandmarks.clockTower(c, x, z, top);
            return;
        }
        int inner = map.inner(x, z);
        if (RealRoofs.pitched(map, b, x, z)) { RealRoofs.column(c, map, b, x, z, top); return; }
        c.set(x, top, z, seed % 4 == 0 ? RealGround.COTTO : RealGround.LASTRICO);
        if (measured == 0) roofLife(c, map, x, z, top, seed, inner);
        if (royal) RealLandmarks.clockTower(c, x, z, top);
    }

    /** what you really see on Neapolitan roofs: water tanks, aerials, chimneys, laundry, a stair head */
    private static void roofLife(Canvas c, RealMap map, int x, int z, int top, int seed, int inner) {
        if (inner < 3) return;
        int h = hash(x, seed, z);
        var way = dir(seed & 3);
        if (h % 331 == 0) { c.set(x, top + 1, z, RealDecor.get("antenna", way)); return; }
        if (h % 419 == 0) { c.set(x, top + 1, z, RealDecor.get("serbatoio", way)); return; }
        if (h % 293 == 0) { c.set(x, top + 1, z, RealDecor.get("comignolo", way)); return; }
        if (h % 601 == 0) { c.set(x, top + 1, z, RealDecor.get("parabola", Direction.SOUTH)); return; }
        int a = Math.floorDiv(x, 9), e = Math.floorDiv(z, 9), g = hash(a, 7, e), i = Math.floorMod(x, 9);
        if (g % 9 == 0 && Math.floorMod(z, 9) == 4 && i >= 2 && i <= 6 && inner > 4) c.set(x, top + 1, z, RealDecor.get(i == 2 || i == 6 ? "palo_stendino" : "stendino", i == 2 || i == 6 ? Direction.NORTH : g % 2 == 0 ? Direction.NORTH : Direction.SOUTH));
    }

    // ------------------------------------------------------------------ generator plumbing
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {}
    @Override public void spawnOriginalMobs(WorldGenRegion region) {}
    @Override public void addDebugScreenInfo(BiConsumer<String, String> add, RandomState random, BlockPos feet, SamplerContext context) {
        add.accept("napoli_reale", "OpenStreetMap ODbL · LiDAR Citta Metropolitana di Napoli CC BY-SA · 1 blocco = 1 m");
    }
    @Override public int getGenDepth() { return 640; }
    @Override public int getSeaLevel() { return SEA; }
    @Override public int getMinY() { return -64; }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor heights, RandomState random) {
        var column = new NoiseColumn(heights.getMinY(), heights.getHeight());
        for (int y = BOTTOM; y <= SEA + RealMap.get().ground(x, z); y++) column.setSolid(y);
        return column;
    }

    static List<String> styles() { return List.of("sfp", "reale", "carlo", "galleria", "castello", "torre", "torretufo", "arco", "ovo", "rocca", "stadio"); }
}
