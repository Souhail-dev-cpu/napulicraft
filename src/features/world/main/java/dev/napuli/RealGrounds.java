package dev.napuli;

import dev.napuli.RealNaplesGenerator.Canvas;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The large grounds built by hand, with rooms and machines that the game rules know by heart: the prison of Poggioreale, the
 * sports centre of Fuorigrotta, the aqueduct with the crypt and the tuff quarry. They are drawn once, in their own coordinates
 * (street level = 64), and set down on a plot of the real map that {@link RealPlaces} knows.
 */
final class RealGrounds {
    private RealGrounds() {}
    static final int FEET = 64;

    /** drawn area in its own coordinates, and the corner that stands on the plot; level = the plot is flattened first */
    enum Ground {
        CARCERE(121, 60, 8, 153, 82, 77, 121, 8, true),
        CENTRO_SPORTIVO(346, 62, -3, 466, 80, 63, 347, -13, true),
        MINIERA(245, 47, -66, 290, 69, -29, 270, -46, false),
        SOTTERRANEA(-23, 39, -130, 32, 49, -104, -19, -125, false);

        final int x1, y1, z1, x2, y2, z2, originX, originZ;
        final boolean level;
        Ground(int x1, int y1, int z1, int x2, int y2, int z2, int originX, int originZ, boolean level) {
            this.x1 = x1; this.y1 = y1; this.z1 = z1; this.x2 = x2; this.y2 = y2; this.z2 = z2; this.originX = originX; this.originZ = originZ; this.level = level;
        }
        String id() { return name().toLowerCase(java.util.Locale.ROOT); }
        private BlockPos plot() { return this == SOTTERRANEA ? RealPlaces.point("sotterranea") : RealPlaces.ground(id()); }
        int dx() { return plot().getX() - originX; }
        int dy() { return plot().getY() - FEET; }
        int dz() { return plot().getZ() - originZ; }
        /** from the coordinates of the drawing to the city */
        BlockPos at(int x, int y, int z) { return new BlockPos(x + dx(), y + dy(), z + dz()); }
        boolean placed() { return this == SOTTERRANEA ? RealPlaces.hasPoint("sotterranea") : RealPlaces.hasGround(id()); }
    }

    // ------------------------------------------------------------------ plots
    private record Plot(int x1, int z1, int x2, int z2, int ground) {}
    private static final class Plots {
        static final List<Plot> ALL = new ArrayList<>();
        static {
            if (!Boolean.getBoolean("napuli.planner")) for (var g : Ground.values()) if (g.level && g.placed())
                ALL.add(new Plot(g.x1 + g.dx() - 2, g.z1 + g.dz() - 2, g.x2 + g.dx() + 2, g.z2 + g.dz() + 2, g.plot().getY() - 1 - RealNaplesGenerator.SEA));
        }
    }
    /** the way from the street to the prison, through the green: the drive, the forecourt and the last steps on foot; -1 elsewhere */
    static int access(int x, int z) {
        if (x < 2557 || x > 2577 || z < -2535 || z > -2498) return -1;
        if (x >= 2559 && x <= 2569 && z <= -2511) return RealMap.ROAD;
        if (x >= 2562 && x <= 2573 && z >= -2511 && z <= -2503) return RealMap.ROAD;
        return x >= 2571 && x <= 2575 && z > -2503 ? RealMap.PLAZA : -1;
    }
    /** metres above the sea here, once the plots have been levelled */
    static int level(int x, int z, int ground) {
        for (var p : Plots.ALL) if (x >= p.x1 && x <= p.x2 && z >= p.z1 && z <= p.z2) return p.ground;
        return ground == 33 && RealLandmarks.infield(x, z) ? 32 : ground;
    }
    /** the pitch and the lawn of the sports centre were laid over a stretch of road: nobody drives there any more */
    static boolean pitch(int x, int z) {
        var g = Ground.CENTRO_SPORTIVO;
        return !Boolean.getBoolean("napuli.planner") && g.placed() && x >= g.x1 + g.dx() && x <= g.x2 + g.dx() && z >= g.z1 + g.dz() && z <= g.z2 + g.dz();
    }
    static boolean plot(int x, int z) {
        for (var p : Plots.ALL) if (x >= p.x1 && x <= p.x2 && z >= p.z1 && z <= p.z2) return true;
        return false;
    }
    static boolean plots(int x1, int z1, int x2, int z2) {
        for (var p : Plots.ALL) if (p.x1 <= x2 && p.x2 >= x1 && p.z1 <= z2 && p.z2 >= z1) return true;
        return false;
    }

    /** the gardens of the Villa Comunale where the farm hands and the carpenters work, and the goods depot at the port */
    static void yard(Canvas c) {
        if (Boolean.getBoolean("napuli.planner")) return;
        for (var at : WorkResources.trees()) {
            if (Math.abs(at.getX() - c.x1 - 8) > 11 || Math.abs(at.getZ() - c.z1 - 8) > 11) continue;
            c.set(at.getX(), at.getY() - 1, at.getZ(), Blocks.DIRT.defaultBlockState());
            for (int y = 3; y <= 5; y++) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
                if (Math.abs(x) + Math.abs(z) <= (y == 5 ? 2 : 3)) c.set(at.getX() + x, at.getY() + y, at.getZ() + z, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
            for (int y = 0; y < 4; y++) c.set(at.getX(), at.getY() + y, at.getZ(), Blocks.OAK_LOG.defaultBlockState());
        }
        var farm = WorkResources.farm();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            int px = farm.getX() + x, pz = farm.getZ() + z;
            boolean water = x == 0 && z == 0;
            c.set(px, farm.getY() - 2, pz, Blocks.DIRT.defaultBlockState());
            c.set(px, farm.getY() - 1, pz, water ? Blocks.WATER.defaultBlockState() : Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmlandBlock.MOISTURE, 7));
            c.set(px, farm.getY(), pz, water ? Blocks.AIR.defaultBlockState() : Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 7));
        }
        var bench = WorkResources.bench();
        c.set(bench.getX(), bench.getY(), bench.getZ(), Blocks.CRAFTING_TABLE.defaultBlockState());
        var beds = RealPlaces.point("aiuole");
        for (int i = 0; i < 6; i++) c.set(beds.getX() + i * 2, beds.getY() - 1, beds.getZ(), Blocks.GRASS_BLOCK.defaultBlockState());
        var depot = RealPlaces.point("deposito");
        if (c.has(depot.getX(), depot.getZ())) {
            var post = Blocks.OAK_SIGN.defaultBlockState();
            c.set(depot.getX(), depot.getY(), depot.getZ(), post);
            RealRooms.write(c, depot, post, "DEPOSITO PROVVISTE", "/quartiere incarico", "forno / mercato");
        }
    }

    static boolean underground(BlockPos p) {
        var g = Ground.SOTTERRANEA;
        int x = p.getX() - g.dx(), y = p.getY() - g.dy(), z = p.getZ() - g.dz();
        return x >= g.x1 && x <= g.x2 && y >= g.y1 && y <= g.y2 && z >= g.z1 && z <= g.z2;
    }

    // ------------------------------------------------------------------ the quarry
    static final BlockPos MINE = Ground.MINIERA.at(272, 64, -29);
    private record Vein(BlockPos pos, Block ore) {}
    private static final List<Vein> VEINS = veins();
    private static List<Vein> veins() {
        var out = new ArrayList<Vein>();
        for (int x = 246; x < 290; x += 2) {
            out.add(new Vein(Ground.MINIERA.at(x, 50, -65), Blocks.IRON_ORE));
            out.add(new Vein(Ground.MINIERA.at(x, 51, -65), x % 4 == 0 ? Blocks.COAL_ORE : Blocks.IRON_ORE));
            out.add(new Vein(Ground.MINIERA.at(x, 50, -46), Blocks.COPPER_ORE));
            out.add(new Vein(Ground.MINIERA.at(x, 51, -46), x % 4 == 0 ? Blocks.COAL_ORE : Blocks.COPPER_ORE));
        }
        return List.copyOf(out);
    }
    static boolean vein(BlockPos pos, Block block) { return VEINS.stream().anyMatch(v -> v.pos().equals(pos) && v.ore() == block); }
    static void refill(net.minecraft.server.level.ServerLevel level) {
        for (Vein v : VEINS) if (level.hasChunkAt(v.pos()) && level.getBlockState(v.pos()).isAir()) level.setBlock(v.pos(), v.ore().defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private record Drawing(BlockState[] palette, int[] cells, Map<BlockPos, List<String>> signs) {}
    private static final Map<Ground, Drawing> DRAWINGS = new java.util.concurrent.ConcurrentHashMap<>();

    private static synchronized Drawing drawing(Ground g) {
        return DRAWINGS.computeIfAbsent(g, k -> {
            try (var in = RealGrounds.class.getResourceAsStream("/data/napuli/real_map/" + g.id() + ".nbt")) {
                var tag = NbtIo.readCompressed(java.util.Objects.requireNonNull(in, g.id()), NbtAccounter.unlimitedHeap());
                var list = tag.getListOrEmpty("palette");
                var palette = new BlockState[list.size()];
                for (int i = 0; i < palette.length; i++) palette[i] = finish(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, list.getCompoundOrEmpty(i)));
                var signs = new HashMap<BlockPos, List<String>>();
                for (var t : tag.getListOrEmpty("signs")) {
                    var s = (CompoundTag) t;
                    var lines = new ArrayList<String>();
                    for (int i = 0; i < 4; i++) lines.add(s.getStringOr("l" + i, ""));
                    signs.put(new BlockPos(s.getIntOr("x", 0), s.getIntOr("y", 0), s.getIntOr("z", 0)), lines);
                }
                var cells = tag.getIntArray("cells").orElseThrow();
                return new Drawing(palette, cells, signs);
            } catch (IOException e) { throw new UncheckedIOException(e); }
        });
    }

    /** the plain blocks of the drawings in the stone and plaster of the real city */
    private static final Map<Block, BlockState> FINISH = new java.util.concurrent.ConcurrentHashMap<>();
    private static BlockState finish(BlockState state) {
        if (FINISH.isEmpty()) {
            FINISH.put(Blocks.TUFF_BRICKS, RealGround.TUFO); FINISH.put(Blocks.SMOOTH_SANDSTONE, RealGround.CREMA); FINISH.put(Blocks.CUT_SANDSTONE, RealGround.CREMA);
            FINISH.put(Blocks.POLISHED_DEEPSLATE, RealGround.PIPERNO); FINISH.put(Blocks.STONE_BRICKS, RealGround.BUGNATO); FINISH.put(Blocks.SMOOTH_STONE, RealGround.CEMENTO);
            FINISH.put(Blocks.SMOOTH_QUARTZ, RealGround.PIETRA); FINISH.put(Blocks.CALCITE, RealGround.PARETE); FINISH.put(Blocks.POLISHED_TUFF, RealGround.TUFO);
            FINISH.put(Blocks.CHISELED_TUFF_BRICKS, RealGround.TUFO); FINISH.put(Blocks.SANDSTONE, RealGround.TUFO); FINISH.put(Blocks.SPRUCE_PLANKS, RealGround.PARQUET);
        }
        return FINISH.getOrDefault(state.getBlock(), state);
    }

    static void place(Canvas c) {
        for (var g : Ground.values()) {
            if (!g.placed()) continue;
            int dx = g.dx(), dy = g.dy(), dz = g.dz();
            if (g.x1 + dx > c.x1 + 15 || g.x2 + dx < c.x1 || g.z1 + dz > c.z1 + 15 || g.z2 + dz < c.z1) continue;
            var d = drawing(g);
            int w = g.x2 - g.x1 + 1, h = g.y2 - g.y1 + 1;
            for (int x = Math.max(g.x1 + dx, c.x1); x <= Math.min(g.x2 + dx, c.x1 + 15); x++) for (int z = Math.max(g.z1 + dz, c.z1); z <= Math.min(g.z2 + dz, c.z1 + 15); z++)
                for (int y = 0; y < h; y++) {
                    int k = d.cells[((z - dz - g.z1) * w + x - dx - g.x1) * h + y];
                    if (k >= 0) c.set(x, y + g.y1 + dy, z, d.palette[k]);
                }
            if (g == Ground.CENTRO_SPORTIVO) for (int x = Math.max(g.x1 + dx, c.x1); x <= Math.min(g.x2 + dx, c.x1 + 15); x++) for (int z = Math.max(g.z1 + dz, c.z1); z <= Math.min(g.z2 + dz, c.z1 + 15); z++)
                SportsCentre.column(x - dx, z - dz, (a, y, b, s) -> c.set(a + dx, y + dy, b + dz, s));
            d.signs.forEach((p, lines) -> {
                var at = p.offset(dx, dy, dz);
                if (!c.has(at.getX(), at.getZ())) return;
                RealRooms.write(c, at, c.get(at.getX(), at.getY(), at.getZ()), lines.toArray(String[]::new));
            });
        }
    }
}
