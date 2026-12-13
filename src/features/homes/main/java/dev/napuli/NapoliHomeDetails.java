package dev.napuli;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Shared entrance and furnishing details for the different sizes of generated homes. */
final class NapoliHomeDetails {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final List<Direction> SIDES = List.of(Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST);

    private NapoliHomeDetails() {}

    static void historic(ServerLevel city) {
        var homes = new HashSet<BlockPos>();
        var work = new HouseWork(city, pos -> true);
        for (var home : NapoliMergellina.allHouses()) registered(work, homes, home);
        for (var home : CityLivingHomes.PUBLIC_HOMES) registered(work, homes, home);
        for (var home : CityProperty.authoredHomes(city)) {
            var min = home.min();
            var max = home.max();
            if (!NapoliAtlas.ORIGINAL.contains(min.getX(), min.getZ())
                    || !NapoliAtlas.ORIGINAL.contains(max.getX(), max.getZ())
                    || (min.getX() == -70 && min.getZ() == -26)
                    || !homes.add(min.atY(63))) continue;
            int width = max.getX() - min.getX() + 1;
            int depth = max.getZ() - min.getZ() + 1;
            int stride = width == 11 && depth == 12 ? 4 : 5;
            work.house(min.getX(), 64, min.getZ(), width, depth,
                    Math.max(1, (max.getY() - 64) / stride), stride, false);
        }
    }

    private static void registered(HouseWork work, Set<BlockPos> homes, NapoliMergellina.House home) {
        if (!homes.add(new BlockPos(home.x(), 63, home.z()))) return;
        work.house(home.x(), home.ground(), home.z(), home.width(), home.depth(),
                home.floors(), home.style() < 0 ? 4 : 5, false);
    }

    static void atlas(ServerLevel city, Predicate<BlockPos> local, int x, int y, int z, int floors, boolean shop) {
        new HouseWork(city, local).house(x, y, z, 22, 24, floors, 5, shop);
    }

    private record HouseWork(ServerLevel city, Predicate<BlockPos> local) {
        void house(int x, int y, int z, int width, int depth, int floors, int stride, boolean shop) {
            if (width < 7 || depth < 8) return;
            int variant = Math.floorMod(x * 23 + z * 53 + (x >> 2) * 3 + (z >> 3), 4);
            for (Direction side : SIDES) facade(x, y, z, width, depth, floors, stride, side, variant);
            if (shop) return;
            for (Direction side : SIDES) {
                int span = side.getAxis() == Direction.Axis.Z ? width : depth;
                var face = edge(x, y, z, width, depth, side);
                var along = side.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
                for (int offset = 1; offset < span - 1; offset++) {
                    var door = face.relative(along, offset);
                    if (!local.test(door) || !isDoor(door)) continue;
                    for (int d = 1; d <= 3; d++)
                        furnish(door.relative(side.getOpposite(), d), CityBlocks.vanilla("brown_carpet"));
                    for (int sign : new int[]{-1, 1}) {
                        var support = door.relative(along, sign * 2).above(2);
                        var lamp = support.relative(side);
                        if (local.test(support) && solid(support) && safe(lamp) && safe(lamp.below())) {
                            city.setBlock(lamp, Blocks.POLISHED_ANDESITE_SLAB.defaultBlockState(), FLAGS);
                            city.setBlock(lamp.below(), Blocks.LANTERN.defaultBlockState()
                                    .setValue(LanternBlock.HANGING, true), FLAGS);
                        }
                    }
                }
            }
            var reserved = new HashSet<BlockPos>();
            var home = CityLivingHomes.at(new BlockPos(x + 2, y, z + 2));
            if (home != null && ApartmentRooms.applies(home)) return;
            if (home != null) {
                for (var use : CityLivingHomes.points(home)) {
                    reserved.add(use.block());
                    reserved.add(use.stand());
                }
            }
            for (int floor = 0; floor < floors; floor++) {
                int base = y + floor * stride;
                // Fit the alcove against a side wall and leave its aisle open.
                boolean furnished = false;
                for (int parity = 0; parity < 2 && !furnished; parity++) {
                    boolean east = (variant + parity) % 2 == 0;
                    int wall = east ? x + width - 1 : x;
                    Direction inward = east ? Direction.WEST : Direction.EAST;
                    for (int row : new int[]{3, 6, 9, 13, 17}) {
                        if (row + 3 >= depth - 1) continue;
                        BlockPos back = new BlockPos(wall, base, z + row);
                        if (alcove(back, inward, variant, reserved)) {
                            furnished = true;
                            break;
                        }
                    }
                }
            }
        }

        private void facade(int x, int y, int z, int width, int depth, int floors, int stride,
                Direction side, int variant) {
            int span = side.getAxis() == Direction.Axis.Z ? width : depth;
            var start = edge(x, y, z, width, depth, side);
            var along = side.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
            var shutters = switch (variant) {
                case 0 -> Blocks.SPRUCE_TRAPDOOR;
                case 1 -> Blocks.DARK_OAK_TRAPDOOR;
                case 2 -> Blocks.WARPED_TRAPDOOR;
                default -> Blocks.OAK_TRAPDOOR;
            };
            for (int step = 2; step < span - 2; step++) for (int floor = 0; floor < floors; floor++) {
                var column = start.relative(along, step).above(floor * stride);
                var pane = column.above();
                if (!local.test(column) || !glazed(pane) || !glazed(pane.above())) continue;
                if (solid(column)) putEmpty(column.relative(side), Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState());
                for (int sign : new int[]{-1, 1}) {
                    var jamb = pane.relative(along, sign);
                    if (!local.test(jamb) || !solid(jamb) || !solid(jamb.above())) continue;
                    BlockState shutter = shutters.defaultBlockState().setValue(TrapDoorBlock.FACING, side)
                            .setValue(TrapDoorBlock.OPEN, true);
                    putEmpty(jamb.relative(side), shutter);
                    putEmpty(jamb.relative(side).above(), shutter);
                }
            }
        }

        private boolean alcove(BlockPos back, Direction inward, int variant, Set<BlockPos> reserved) {
            var first = back.relative(inward);
            for (int dz = 0; dz <= 3; dz++) {
                var at = first.south(dz);
                var aisle = at.relative(inward);
                if (!local.test(at) || !local.test(aisle) || !local.test(back.south(dz)) || !solid(back.south(dz))
                        || reserved.contains(at) || reserved.contains(aisle)
                        || !freeFloor(at) || !freeFloor(aisle)) return false;
            }
            var cabinet = switch (variant) {
                case 0 -> Blocks.BOOKSHELF;
                case 1 -> NapoliFurniture.LAVATRICE;
                case 2 -> NapoliFurniture.WORKTOP;
                default -> NapoliFurniture.POLTRONA;
            };
            var accessory = switch (variant) {
                case 0 -> NapoliFurniture.SEDIA_SCRIVANIA;
                case 1 -> NapoliFurniture.LAUNDRY_BASKET;
                case 2 -> NapoliFurniture.RACCOLTA;
                default -> NapoliFurniture.COFFEE_TABLE;
            };
            furnish(first, cabinet);
            furnish(first.south(), accessory);
            furnish(first.south(3), Blocks.BOOKSHELF);
            furnish(first.south(3).above(), Blocks.BOOKSHELF);
            furnish(first.south(2).relative(inward), CityBlocks.vanilla(
                    variant == 1 ? "light_blue_carpet" : variant == 2 ? "green_carpet" : "orange_carpet"));
            return true;
        }

        private static BlockPos edge(int x, int y, int z, int width, int depth, Direction side) {
            return new BlockPos(x + (side == Direction.EAST ? width - 1 : 0), y,
                    z + (side == Direction.SOUTH ? depth - 1 : 0));
        }

        private boolean freeFloor(BlockPos pos) { return safe(pos) && safe(pos.above()) && solid(pos.below()); }
        private void furnish(BlockPos pos, Block block) {
            if (safe(pos) && solid(pos.below())) city.setBlock(pos, block.defaultBlockState(), FLAGS);
        }
        private void putEmpty(BlockPos pos, BlockState state) {
            if (safe(pos)) city.setBlock(pos, state, FLAGS);
        }
        private boolean safe(BlockPos pos) {
            return local.test(pos) && city.isEmptyBlock(pos) && !CityProperty.playerPlaced(city, pos);
        }
        private boolean solid(BlockPos pos) { return city.getBlockState(pos).isSolidRender(); }
        private boolean glazed(BlockPos pos) {
            var state = city.getBlockState(pos);
            return state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE);
        }
        private boolean isDoor(BlockPos pos) {
            if (!city.hasChunkAt(pos)) return false;
            var state = city.getBlockState(pos);
            return state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
        }
    }
}
