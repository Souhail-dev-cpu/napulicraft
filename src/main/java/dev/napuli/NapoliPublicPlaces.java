package dev.napuli;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Finishes public sites that still share the Atlas' baseline geometry. */
final class NapoliPublicPlaces {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Set<Block> STONE = Set.of(Blocks.AIR, Blocks.SMOOTH_STONE, Blocks.SMOOTH_SANDSTONE,
            Blocks.STONE_BRICKS, Blocks.SMOOTH_QUARTZ, Blocks.CHISELED_QUARTZ_BLOCK, Blocks.CALCITE, Blocks.WATER);
    private final ServerLevel city;

    private NapoliPublicPlaces(ServerLevel city) {
        this.city = city;
    }

    static void upgrade(ServerLevel city) {
        var work = new NapoliPublicPlaces(city);
        work.capuana(work.prepare("capuana", 18, 17));
        work.sannazaro(work.prepare("sannazaro", 10, 10));
        work.virgiliano(work.prepare("virgiliano", 44, 51));
        work.martiri(work.prepare("martiri", 12, 12));
        work.squareGarden(work.prepare("cavour", 24, 19), true, 9, 3);
        work.squareGarden(work.prepare("carlo_iii", 23, 23), false, 7, 4);
        work.squareGarden(work.prepare("nazionale", 25, 19), true, 10, 4);
    }

    private BlockPos prepare(String id, int dx, int dz) {
        var p = NapoliDistrictLandmarks.site(id);
        for (int cx = (p.getX() - dx) >> 4; cx <= (p.getX() + dx) >> 4; cx++) {
            for (int cz = (p.getZ() - dz) >> 4; cz <= (p.getZ() + dz) >> 4; cz++)
                NapoliExpansion.generate(city, city.getChunk(cx, cz));
        }
        return p;
    }

    private void capuana(BlockPos origin) {
        // Keep the through route clear under the two decorated faces of the arch.
        for (int z : new int[]{-4, 4}) {
            for (int dx = -8; dx <= 8; dx++) {
                int edge = Math.abs(dx);
                int spring = edge >= 6 ? 2 : 9 + (5 - edge) / 2;
                for (int dy = spring; dy <= 14; dy++) {
                    var pos = origin.offset(dx, dy, z);
                    Block block = dy == spring || edge >= 6 ? Blocks.SMOOTH_QUARTZ : Blocks.CALCITE;
                    masonry(pos, block);
                }
                masonry(origin.offset(dx, 15, z), Blocks.CHISELED_QUARTZ_BLOCK);
                masonry(origin.offset(dx, 16, z), Blocks.SMOOTH_QUARTZ_SLAB);
            }
            int relief = z + Integer.signum(z);
            for (int dx = -8; dx <= 8; dx++) {
                masonry(origin.offset(dx, 14, relief), Blocks.SMOOTH_QUARTZ_SLAB);
                if (Math.abs(dx) == 7) for (int dy = 1; dy <= 12; dy++)
                    masonry(origin.offset(dx, dy, relief), Blocks.QUARTZ_PILLAR);
            }
            for (int side : new int[]{-1, 1}) {
                for (int dx = side * 11 - 3; dx <= side * 11 + 3; dx++) {
                    masonry(origin.offset(dx, 17, z), Blocks.TUFF_BRICKS);
                    masonry(origin.offset(dx, 20, z), Blocks.POLISHED_TUFF);
                }
            }
        }
        for (int dz = -17; dz <= 17; dz++) for (int dx = -4; dx <= 4; dx++)
            replace(origin.offset(dx, -1, dz), Blocks.POLISHED_ANDESITE.defaultBlockState(), STONE);
    }

    private void sannazaro(BlockPos centre) {
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            int distance = dx * dx + dz * dz;
            if (distance > 64) continue;
            for (int dy = 1; dy <= 4; dy++) {
                var at = centre.offset(dx, dy, dz);
                replace(at, Blocks.AIR.defaultBlockState(), Set.of(Blocks.WATER));
            }
            if (distance >= 42) masonry(centre.offset(dx, 0, dz), Blocks.SMOOTH_QUARTZ);
            if (distance >= 54) masonry(centre.offset(dx, -1, dz), Blocks.POLISHED_DIORITE);
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            for (int depth = 1; depth <= 3; depth++) {
                var tail = centre.relative(direction, depth).above(depth == 1 ? 2 : 1);
                masonry(tail, depth == 3 ? Blocks.POLISHED_DIORITE_STAIRS : Blocks.CALCITE);
            }
        }
        masonry(centre.above(4), Blocks.CHISELED_QUARTZ_BLOCK);
        masonry(centre.above(8), Blocks.SMOOTH_QUARTZ);
        masonry(centre.above(9), Blocks.CALCITE);
        masonry(centre.above(10), Blocks.DIORITE_WALL);
        masonry(centre.above(9).east(), Blocks.IRON_BARS);
    }

    private void virgiliano(BlockPos centre) {
        // Replace the park template's fountain with a paved lookout and two higher platforms.
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            if (dx * dx + dz * dz > 56) continue;
            for (int dy = 0; dy <= 4; dy++) {
                var at = centre.offset(dx, dy, dz);
                replace(at, Blocks.AIR.defaultBlockState(), Set.of(Blocks.WATER,
                        Blocks.CHISELED_QUARTZ_BLOCK, Blocks.SMOOTH_QUARTZ));
            }
            path(centre.offset(dx, -1, dz), dapple(dx + dz));
        }
        for (int dz = 8; dz <= 51; dz++) for (int dx = -2; dx <= 2; dx++)
            path(centre.offset(dx, -1, dz), dapple(dx + dz));
        for (int side : new int[]{-1, 1}) {
            Direction uphill = side > 0 ? Direction.EAST : Direction.WEST;
            for (int dx = 7; dx < 26; dx++) for (int dz = -1; dz <= 2; dz++) {
                var floor = centre.offset(side * dx, -1, dz);
                path(floor, Blocks.GRAVEL);
                if (dx < 23) continue;
                path(floor.above(), Blocks.TUFF_BRICKS);
                if (dx > 23) path(floor.above(2), Blocks.TUFF_BRICKS);
                if (dx == 23 || dx == 24) replace(floor.above(dx - 22),
                        Blocks.POLISHED_TUFF_STAIRS.defaultBlockState().setValue(StairBlock.FACING, uphill),
                        Set.of(Blocks.AIR, Blocks.TUFF_BRICKS));
            }
            for (int dx = 26; dx <= 39; dx++) for (int dz = -5; dz <= 6; dz++) {
                var floor = centre.offset(side * dx, -1, dz);
                boolean perimeter = dx == 39 || dz == -5 || dz == 6;
                path(floor, Blocks.TUFF_BRICKS);
                path(floor.above(), Blocks.TUFF_BRICKS);
                path(floor.above(2), perimeter ? Blocks.CUT_SANDSTONE : Blocks.POLISHED_TUFF);
                if (perimeter) path(floor.above(3), dx % 4 == 0 ? Blocks.CUT_SANDSTONE : Blocks.IRON_BARS);
            }
            path(centre.offset(side * 2, 0, 43), Blocks.SMOOTH_SANDSTONE);
            path(centre.offset(side * 2, 1, 43), Blocks.LANTERN);
        }
    }

    private void martiri(BlockPos centre) {
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            if (Math.abs(dx) + Math.abs(dz) > 10) continue;
            path(centre.offset(dx, -1, dz), Blocks.POLISHED_ANDESITE);
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            var base = centre.relative(direction, 5);
            for (int side = -1; side <= 1; side++) {
                var plinth = base.relative(direction.getClockWise(), side);
                masonry(plinth, Blocks.CALCITE);
                masonry(plinth.relative(direction.getOpposite()), Blocks.CALCITE);
            }
            masonry(base.above(), Blocks.SMOOTH_SANDSTONE);
            masonry(base.relative(direction.getOpposite()).above(), Blocks.SMOOTH_SANDSTONE_STAIRS);
            masonry(base.relative(direction).above(), Blocks.CUT_SANDSTONE);
            masonry(base.relative(direction).above(2), Blocks.CHISELED_SANDSTONE);
        }
        masonry(centre.above(17), Blocks.SMOOTH_QUARTZ);
        masonry(centre.above(18), CityBlocks.vanilla("weathered_copper"));
        masonry(centre.above(19), CityBlocks.vanilla("exposed_copper"));
    }

    private void squareGarden(BlockPos centre, boolean eastWest, int length, int halfWidth) {
        // Beds flank the main footpath and leave a clear cross-connection in the middle.
        Direction along = eastWest ? Direction.EAST : Direction.SOUTH;
        Direction across = along.getClockWise();
        for (int step = -length * 2 - 2; step <= length * 2 + 2; step++) {
            for (int lane = -1; lane <= 1; lane++)
                path(centre.relative(along, step).relative(across, lane).below(), Blocks.POLISHED_ANDESITE);
            if (Math.abs(step) < 3) continue;
            for (int side : new int[]{-1, 1}) {
                var bed = centre.relative(along, step).relative(across, side * 5);
                for (int offset = 0; offset <= halfWidth; offset++) {
                    var floor = bed.relative(across, offset * side).below();
                    boolean border = offset == 0 || offset == halfWidth || Math.abs(step) == 3
                            || Math.abs(step) == length * 2;
                    if (Math.abs(step) <= length * 2) {
                        path(floor, border ? Blocks.CUT_SANDSTONE : Blocks.GRASS_BLOCK);
                        if (!border && (step + offset) % 7 == 0 && city.getBlockState(floor).is(Blocks.GRASS_BLOCK))
                            replace(floor.above(), Blocks.AZURE_BLUET.defaultBlockState(), Set.of(Blocks.AIR));
                    }
                }
                if (step == -length || step == length)
                    replace(bed.relative(across.getOpposite(), side), Blocks.OAK_STAIRS.defaultBlockState()
                            .setValue(StairBlock.FACING, side > 0 ? across : across.getOpposite()), Set.of(Blocks.AIR));
            }
        }
    }

    private static Block dapple(int sum) { return sum % 4 == 0 ? Blocks.POLISHED_TUFF : Blocks.GRAVEL; }

    private void path(BlockPos at, Block block) {
        var old = city.getBlockState(at);
        if (STONE.contains(old.getBlock()) || old.is(Blocks.GRASS_BLOCK) || old.is(BlockTags.LEAVES)
                || old.is(Blocks.SHORT_GRASS) || old.is(Blocks.GRAVEL))
            put(at, block.defaultBlockState());
    }

    private void masonry(BlockPos at, Block block) { replace(at, block.defaultBlockState(), STONE); }

    private void replace(BlockPos at, BlockState next, Set<Block> original) {
        if (original.contains(city.getBlockState(at).getBlock())) put(at, next);
    }

    private void put(BlockPos at, BlockState next) {
        if (!CityProperty.playerPlaced(city, at) && city.getBlockEntity(at) == null)
            city.setBlock(at, next, FLAGS);
    }
}
