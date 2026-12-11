package dev.napuli;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;

/** The local ground, its stands and the adjacent preparation and training buildings. */
final class FuorigrottaSports {
    static final BlockPos PARKING = new BlockPos(445, 64, 58);
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Block BLUE = CityBlocks.vanilla("blue_concrete");
    private static final Block PALE = CityBlocks.vanilla("light_blue_concrete");
    private static final Block RUBBER = CityBlocks.vanilla("gray_concrete");
    private static final Set<Block> OLD_PAVILION = Set.of(Blocks.BRICKS, Blocks.GLASS, Blocks.SMOOTH_QUARTZ,
            Blocks.SMOOTH_QUARTZ_SLAB, Blocks.POLISHED_DEEPSLATE, Blocks.SEA_LANTERN, Blocks.LANTERN, BLUE);
    private final ServerLevel city;

    private FuorigrottaSports(ServerLevel city) { this.city = city; }

    static void upgrade(ServerLevel city) {
        FootballGround.build(city);
        var work = new FuorigrottaSports(city);
        work.clearCanopy(new BlockPos(363, 64, 4));
        work.clearCanopy(new BlockPos(352, 64, 17));
        work.field();
        work.moveParking();
        work.stand();
        work.gym();
        work.changingRooms();
        work.reception();
    }

    private void clearCanopy(BlockPos start) {
        for (var at : BlockPos.betweenClosed(start, start.offset(4, 4, 2)))
            if (OLD_PAVILION.contains(city.getBlockState(at).getBlock())) put(at, Blocks.AIR);
    }

    private void field() {
        // Keep the playable rectangle clear. The covered team benches sit outside the touchline opposite the stands.
        for (int x : new int[]{374, 416}) {
            fill(x - 4, 63, 59, x + 4, 63, 62, Blocks.SMOOTH_STONE);
            for (int offset : new int[]{-4, 4}) {
                fill(x + offset, 64, 62, x + offset, 66, 62, Blocks.POLISHED_DEEPSLATE);
                put(x + offset, 65, 61, CityBlocks.vanilla("light_blue_stained_glass_pane"));
            }
            fill(x - 4, 65, 62, x + 4, 66, 62, CityBlocks.vanilla("light_blue_stained_glass"));
            fill(x - 3, 64, 61, x + 3, 64, 61, Blocks.SMOOTH_QUARTZ_STAIRS);
            fill(x - 4, 67, 60, x + 4, 67, 62, Blocks.SMOOTH_QUARTZ_SLAB);
            fill(x - 4, 66, 62, x + 4, 66, 62, BLUE);
        }
        // A paved spectator and maintenance route links the main buildings and the south garden.
        fill(357, 63, 4, 374, 63, 6, Blocks.POLISHED_ANDESITE);
        fill(357, 63, 7, 359, 63, 62, Blocks.POLISHED_ANDESITE);
        fill(358, 63, 62, 440, 63, 63, Blocks.POLISHED_ANDESITE);
        fill(FootballGround.MAX_X + 4, 63, 8, FootballGround.MAX_X + 6, 63, 62, Blocks.POLISHED_ANDESITE);
        for (int x : new int[]{367, 379, 391, 407, 419, 431}) {
            for (int z : new int[]{7, 59}) {
                if (city.getBlockState(new BlockPos(x, 64, z)).isAir())
                    put(x, 64, z, Blocks.POLISHED_DEEPSLATE_WALL);
            }
        }
    }

    private void moveParking() {
        var oldMarker = new BlockPos(416, 64, 34);
        var sign = oldMarker.above();
        // The earlier waypoint was inside the playing area. Move its generated sign and post together.
        if (!CityProperty.playerPlaced(city, oldMarker) && !CityProperty.playerPlaced(city, sign)
                && city.getBlockEntity(sign) instanceof SignBlockEntity text
                && text.getText(SignTextSlot.FRONT).getMessages(false).getFirst().getString().equals("P · MOTORINI")) {
            city.setBlock(sign, Blocks.AIR.defaultBlockState(), FLAGS);
            if (city.getBlockState(oldMarker).is(Blocks.OAK_FENCE)) put(oldMarker, Blocks.AIR);
        }
        fill(442, 63, 58, 448, 63, 60, Blocks.POLISHED_ANDESITE);
        CityPlayerImprovements.parking(city, city.getChunkAt(PARKING.east(2)));
    }

    private void stand() {
        for (int row = 0; row < 6; row++) {
            int y = 64 + row;
            for (int x = 375; x <= 423; x++) {
                boolean aisle = Math.abs(x - 399) <= 1 || Math.abs(x - 381) <= 1 || Math.abs(x - 417) <= 1;
                if (aisle) stair(x, y, 8 - row, Blocks.POLISHED_ANDESITE_STAIRS, Direction.NORTH);
                else stair(x, y, 8 - row, row % 2 == 0 ? Blocks.SMOOTH_QUARTZ_STAIRS : Blocks.PRISMARINE_STAIRS,
                        Direction.NORTH);
            }
        }
        fill(375, 69, 0, 423, 69, 2, Blocks.POLISHED_ANDESITE);
        fill(375, 70, 0, 423, 70, 0, Blocks.IRON_BARS);
        for (int x : new int[]{375, 387, 411, 423}) {
            fill(x, 64, 0, x, 76, 0, Blocks.POLISHED_DEEPSLATE);
            fill(x, 76, 1, x, 76, 9, Blocks.POLISHED_DEEPSLATE);
        }
        fill(374, 77, -1, 424, 77, 9, Blocks.SMOOTH_QUARTZ_SLAB);
        fill(374, 76, 9, 424, 76, 9, BLUE);
        for (int x = 378; x <= 420; x += 7) put(x, 76, 4, Blocks.SEA_LANTERN);
        for (int x : new int[]{376, 421})
            for (int row = 0; row < 6; row++) put(x, 65 + row, 8 - row, Blocks.IRON_BARS);
    }

    private void gym() {
        // Take down the old glass shell before extending it, keeping the interactive machines where they are.
        clearShell(349, 5, 357, 16, 72);
        shell(345, 4, 359, 16, 73, 353, 355);
        for (int x = 346; x <= 358; x++) for (int z = 5; z <= 15; z++) {
            if (Math.abs(x - 353) <= 1 || z >= 13) continue;
            put(x, 63, z, RUBBER);
        }
        for (var machine : PublicGym.Machine.values()) installMachine(machine);
        for (int z : new int[]{6, 10}) {
            for (int dy = 0; dy < 3; dy++) put(345, 65 + dy, z, CityBlocks.vanilla("light_gray_stained_glass"));
        }
        for (int z = 6; z <= 12; z += 3) {
            put(347, 64, z, Blocks.POLISHED_ANDESITE);
            put(347, 65, z, Blocks.POTTED_FERN);
        }
        fill(358, 64, 9, 358, 64, 12, Blocks.SMOOTH_STONE_SLAB);
        fill(352, 63, 16, 356, 63, 18, Blocks.POLISHED_ANDESITE);
    }

    private void installMachine(PublicGym.Machine machine) {
        var station = machine.station;
        var old = city.getBlockState(station);
        if (old.isAir() || old.is(Blocks.SMOOTH_STONE_SLAB)) put(station, machine.block);
        if (city.getBlockState(station).is(machine.block))
            put(station.below(), CityBlocks.vanilla("cyan_terracotta"));
    }

    private void changingRooms() {
        // Close the old open-sided alcove with a full roof and connect its entrance to the running lane.
        for (BlockPos at : BlockPos.betweenClosed(349, 64, 17, 352, 68, 24)) {
            if (OLD_PAVILION.contains(city.getBlockState(at).getBlock())) put(at, Blocks.AIR);
        }
        shell(345, 18, 352, 26, 69, 348, 350);
        for (int z : new int[]{19, 21, 23}) {
            put(346, 64, z, Blocks.BARREL);
            put(346, 65, z, Blocks.BARREL);
        }
        for (int z = 20; z <= 23; z++) put(351, 64, z, Blocks.OAK_SLAB);
        var shower = new BlockPos(346, 64, 25);
        if (city.isEmptyBlock(shower) && city.isEmptyBlock(shower.above())
                && !CityProperty.playerPlaced(city, shower) && !CityProperty.playerPlaced(city, shower.above()))
            NapoliShower.place(city, shower);
        fill(348, 63, 27, 352, 63, 28, Blocks.POLISHED_ANDESITE);
        fill(352, 63, 25, 352, 63, 28, Blocks.POLISHED_ANDESITE);
    }

    private void reception() {
        clearShell(361, -5, 370, 3, 69);
        shell(361, -5, 370, 3, 70, 364, 366);
        // Existing counter and the clerk's position remain usable.
        fill(363, 63, 3, 367, 63, 6, Blocks.POLISHED_ANDESITE);
        fill(364, 68, 4, 366, 68, 5, Blocks.SMOOTH_QUARTZ_SLAB);
        for (int x : new int[]{363, 367}) put(x, 66, 3, Blocks.SEA_LANTERN);
    }

    private void clearShell(int x1, int z1, int x2, int z2, int roof) {
        for (var at : BlockPos.betweenClosed(x1 - 1, 64, z1 - 1, x2 + 1, roof + 1, z2 + 1)) {
            boolean wall = at.getX() == x1 || at.getX() == x2 || at.getZ() == z1 || at.getZ() == z2;
            boolean top = at.getY() >= roof - 1;
            if ((wall || top) && OLD_PAVILION.contains(city.getBlockState(at).getBlock())) put(at, Blocks.AIR);
        }
    }

    private void shell(int x1, int z1, int x2, int z2, int roof, int door1, int door2) {
        fill(x1, 63, z1, x2, 63, z2, Blocks.SMOOTH_STONE);
        for (var at : BlockPos.betweenClosed(x1, 64, z1, x2, roof - 1, z2)) {
            int x = at.getX(), y = at.getY(), z = at.getZ();
            boolean sideX = x == x1 || x == x2;
            boolean sideZ = z == z1 || z == z2;
            if (!sideX && !sideZ) continue;
            if (z == z2 && x >= door1 && x <= door2 && y <= 66) continue;
            boolean pilaster = sideX && sideZ || (sideX ? (z - z1) % 4 == 0 : (x - x1) % 4 == 0);
            boolean window = y >= 66 && y < roof - 1 && !pilaster;
            put(at, y == roof - 1 ? BLUE : y == 64 ? Blocks.POLISHED_ANDESITE
                    : window ? CityBlocks.vanilla("light_blue_stained_glass") : Blocks.BRICKS);
        }
        fill(x1 - 1, roof, z1 - 1, x2 + 1, roof, z2 + 1, Blocks.SMOOTH_QUARTZ_SLAB);
        fill(x1, roof + 1, z1, x2, roof + 1, z2, Blocks.POLISHED_DEEPSLATE);
        for (int z = z1 + 2; z < z2; z += 4) {
            for (int x = x1 + 2; x <= x2 - 2; x += 4) put(x, roof - 1, z, Blocks.SEA_LANTERN);
        }
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, Block block) {
        for (var pos : BlockPos.betweenClosed(x1, y1, z1, x2, y2, z2)) put(pos, block);
    }

    private void stair(int x, int y, int z, Block block, Direction facing) {
        var at = new BlockPos(x, y, z);
        if (writable(at)) city.setBlock(at, block.defaultBlockState().setValue(StairBlock.FACING, facing), FLAGS);
    }

    private void put(int x, int y, int z, Block block) { put(new BlockPos(x, y, z), block); }

    private void put(BlockPos at, Block block) {
        if (writable(at)) city.setBlock(at, block.defaultBlockState(), FLAGS);
    }

    private boolean writable(BlockPos at) {
        return !CityProperty.playerPlaced(city, at) && city.getBlockEntity(at) == null;
    }
}
