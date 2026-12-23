package dev.napuli;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** The grounds of the football pitches: mown grass, the stand with its seats, what stops who runs into a net. Goals and lines are models: see SportsGrounds. */
final class SportsCentre {
    interface Brush { void set(int x, int y, int z, BlockState state); }
    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WALL = Blocks.BARRIER.defaultBlockState();
    static final int STAND_X1 = 381, STAND_X2 = 441;
    /** five rows of dots a letter, read from the pitch */
    private static final String[] NAPOLI = {"#...#..###..####...###..#.....###", "##..#.#...#.#...#.#...#.#......#.", "#.#.#.#####.####..#...#.#......#.", "#..##.#...#.#.....#...#.#......#.", "#...#.#...#.#......###..#####.###"};

    static final int PIT_X1 = 346, PIT_X2 = 359, PIT_Z1 = 42, PIT_Z2 = 62;
    /** the fighting corner: a roof on posts, the platform of the ring and what keeps the fighters on it. Ropes, mats and bags are models: see Dojo */
    private static void pit(int x, int z, Brush out) {
        for (int y = 64; y <= 74; y++) out.set(x, y, z, AIR);
        boolean edge = x == PIT_X1 || x == PIT_X2, post = edge && (z - PIT_Z1) % 10 == 0;
        out.set(x, 63, z, x >= 348 && x <= 356 && z >= 53 && z <= 61 ? RealGround.CEMENTO : RealGround.GRES);
        if (post) for (int y = 64; y < 71; y++) out.set(x, y, z, RealGround.LAMIERA);
        else if ((z - PIT_Z1) % 10 == 0) out.set(x, 70, z, RealGround.LAMIERA);
        else if (edge) out.set(x, 70, z, RealGround.half(RealGround.LAMIERA));
        out.set(x, 71, z, RealGround.half(RealGround.LAMIERA));
        if ((x == 350 || x == 354) && (z == 46 || z == 50 || z == 55 || z == 59)) out.set(x, 70, z, Blocks.SEA_LANTERN.defaultBlockState());
        if (x >= 349 && x <= 355 && z >= 45 && z <= 51) out.set(x, 64, z, RealGround.CEMENTO);
        else if (x >= 348 && x <= 356 && z >= 44 && z <= 52) for (int y = 65; y < 68; y++) out.set(x, y, z, WALL);
        if (edge && !post && z % 4 == 0) out.set(x, 67, z, Blocks.LIGHT.defaultBlockState());
    }

    /** one column of the sports centre, in the coordinates of its drawing */
    static void column(int x, int z, Brush out) {
        if (x >= PIT_X1 && x <= PIT_X2 && z >= PIT_Z1 && z <= PIT_Z2) { pit(x, z, out); return; }
        if (x < 360 || x > 466) return;
        boolean stand = x >= STAND_X1 - 2 && x <= STAND_X2 + 2 && z <= 5, parking = x >= 438 && x <= 450 && z >= 58;
        if (parking || z < 6 && !stand && x < 373) return;
        for (int y = 64; y <= 78; y++) out.set(x, y, z, AIR);
        if (z < 6) { stand(x, z, out); return; }
        // the grass, cut in bands of six metres
        boolean field = x >= 363 && x <= 459 && z >= 9 && z <= 57;
        BlockState floor = x > 462 || z > 59 ? z > 62 || x > 465 ? Blocks.GRASS_BLOCK.defaultBlockState() : RealGround.SIDEWALK : field && (x - 363) / 6 % 2 == 1 ? RealGround.PITCH_DARK : RealGround.PITCH;
        out.set(x, 63, z, floor);
        if (z > 62 || x > 465) for (int y = 64; y < 66; y++) out.set(x, y, z, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        // whoever runs into the net stops there
        boolean mouth = z >= 29 && z <= 37;
        if (mouth && (x == 461 || x == 361 || (x == 460 || x == 362) && (z == 29 || z == 37))) for (int y = 64; y < 66; y++) out.set(x, y, z, WALL);
        if (z == 7 && (x >= 399 && x <= 405 || x >= 417 && x <= 423)) for (int y = 64; y < 66; y++) out.set(x, y, z, WALL);
        if (z == 6 && x >= STAND_X1 && x <= STAND_X2 && !aisle(x)) out.set(x, 64, z, Blocks.IRON_BARS.defaultBlockState().setValue(CrossCollisionBlock.EAST, true).setValue(CrossCollisionBlock.WEST, true));
        if (Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0 && x < 463 && z < 60) out.set(x, 68, z, Blocks.LIGHT.defaultBlockState());
    }
    private static boolean aisle(int x) { return Math.floorMod(x - STAND_X1, 12) == 6; }

    private static void stand(int x, int z, Brush out) {
        out.set(x, 63, z, RealGround.CEMENTO);
        boolean column = z == -3 && Math.floorMod(x - STAND_X1, 12) == 0;
        out.set(x, 77, z, RealGround.half(RealGround.LAMIERA));
        if (Math.floorMod(x - STAND_X1, 12) == 0) out.set(x, 76, z, RealGround.LAMIERA);
        if (z == 5 && Math.floorMod(x - STAND_X1, 6) == 3) out.set(x, 76, z, Blocks.SEA_LANTERN.defaultBlockState());
        if (x < STAND_X1 || x > STAND_X2) return;
        int floor = Math.min(69, 69 - z);
        boolean end = x == STAND_X1 || x == STAND_X2;
        for (int y = 64; y < floor; y++) out.set(x, y, z, end ? RealGround.CREMA : RealGround.CEMENTO);
        if (z == -3) { for (int y = 64; y <= 76; y++) out.set(x, y, z, column ? RealGround.LAMIERA : y < 72 ? RealGround.CREMA : y == 72 ? RealGround.CEMENTO : AIR); return; }
        if (z < 0) { out.set(x, floor, z, RealGround.CEMENTO); if (end) out.set(x, floor + 1, z, RealGround.CREMA); return; }
        if (aisle(x)) { out.set(x, floor, z, Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH)); return; }
        out.set(x, floor, z, end ? RealGround.CREMA : RealGround.CEMENTO);
        if (end) { out.set(x, floor + 1, z, RealGround.CREMA); return; }
        int row = z, at = x - 411 + NAPOLI[0].length() / 2;
        boolean letter = row >= 0 && row < 5 && at >= 0 && at < NAPOLI[row].length() && NAPOLI[row].charAt(at) == '#';
        out.set(x, floor + 1, z, RealDecor.get(letter ? "sedile_stadio_bianco" : "sedile_stadio", Direction.SOUTH));
    }

    /** a city generated before the new pitches gets them the first time somebody comes near */
    static void renew(ServerLevel city) {
        var g = RealGrounds.Ground.CENTRO_SPORTIVO;
        var p = new BlockPos.MutableBlockPos();
        for (int x = PIT_X1; x <= g.x2; x++) for (int z = g.z1; z <= g.z2; z++)
            column(x, z, (a, y, b, s) -> { p.set(a + g.dx(), y + g.dy(), b + g.dz()); if (city.getBlockState(p) != s) city.setBlock(p, s, 2 | 16); });
    }
    private static boolean mown(ServerLevel city, BlockPos p) { var b = city.getBlockState(p); return b.is(RealGround.PITCH.getBlock()) || b.is(RealGround.PITCH_DARK.getBlock()); }
    static boolean old(ServerLevel city) { return !mown(city, RealGrounds.Ground.CENTRO_SPORTIVO.at(400, 63, 12)) || city.getBlockState(RealGrounds.Ground.CENTRO_SPORTIVO.at(PIT_X1, 70, PIT_Z1)) != RealGround.LAMIERA; }
    static boolean oldStadium(ServerLevel city) { return !mown(city, RealLandmarks.STADIUM.below()); }
    static void renewStadium(ServerLevel city) {
        var c = RealLandmarks.STADIUM; var p = new BlockPos.MutableBlockPos();
        for (int x = c.getX() - 69; x <= c.getX() + 69; x++) for (int z = c.getZ() - 69; z <= c.getZ() + 69; z++) {
            double cos = Math.cos(RealLandmarks.PITCH_TURN), sin = Math.sin(RealLandmarks.PITCH_TURN), u = (x - c.getX()) * cos + (z - c.getZ()) * sin, v = -(x - c.getX()) * sin + (z - c.getZ()) * cos;
            if (Math.abs(u) > RealLandmarks.PITCH_LENGTH + 7 || Math.abs(v) > RealLandmarks.PITCH_WIDTH + 6) continue;
            for (int y = 0; y < 8; y++) city.setBlock(p.set(x, c.getY() + y, z), AIR, 2 | 16);
            RealLandmarks.pitch((a, y, b, s) -> city.setBlock(p.set(a, y, b), s, 2 | 16), x, c.getY() - 1, z);
        }
    }
    private SportsCentre() {}
}
