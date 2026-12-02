package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Wider approaches and new blocks around the existing district anchors. */
final class NapoliCityScale {
    private final ServerLevel level;

    private NapoliCityScale(ServerLevel level) { this.level = level; }

    static void build(ServerLevel level) {
        var city = new NapoliCityScale(level);
        city.centro();
        city.quartieri();
        city.plebiscito();
        city.waterfront();
        city.municipio();
        Napuli.LOGGER.info("Napoli v18: expanded Centro, Quartieri, Plebiscito, waterfront and Municipio");
    }

    private void centro() {
        paving(-33, -251, 35, -208, false);
        paving(-6, -251, 6, -205, true);
        palazzo(-29, -247, 16, 12, 4, "yellow_terracotta");
        palazzo(-12, -247, 15, 12, 3, "white_terracotta");
        palazzo(13, -247, 19, 12, 4, "pink_terracotta");
        palazzo(16, -229, 18, 11, 3, "orange_terracotta");
        lamp(-19, -227);
        lamp(20, -213);
        sign(-8, -212, "PIAZZA DANTE", "Verso il Convitto");
        sign(9, -231, "VIA TOLEDO", "Piazza Dante");
    }

    private void quartieri() {
        paving(-128, -70, -68, -22, false);
        paving(-126, -53, -64, -46, true);
        paving(-108, -65, -103, -24, true);
        palazzo(-124, -69, 14, 12, 3, "red_terracotta");
        palazzo(-101, -69, 15, 12, 4, "yellow_terracotta");
        palazzo(-124, -42, 14, 13, 4, "pink_terracotta");
        palazzo(-101, -42, 15, 13, 3, "orange_terracotta");
        lamp(-116, -46);
        lamp(-92, -46);
        sign(-78, -45, "QUARTIERI", "Vico dei balconi");
    }

    static void completeStreetFronts(ServerLevel level) {
        var city = new NapoliCityScale(level);
        city.workshop(-86, -69, 9, CityBlocks.vanilla("orange_terracotta"), Blocks.LOOM);
        city.workshop(-86, -42, 8, CityBlocks.vanilla("white_terracotta"), Blocks.CARTOGRAPHY_TABLE);
        city.workshop(338, 11, 8, CityBlocks.vanilla("yellow_terracotta"), Blocks.STONECUTTER);
    }

    private void workshop(int x, int z, int width, Block wall, Block workbench) {
        int front = z + 10;
        // Only infill an empty, level plot beside a surviving party wall.
        if (!level.getBlockState(new BlockPos(x - 1, 66, z + 3)).isSolidRender()) return;
        for (int bx = x; bx < x + width; bx++) {
            for (int bz = z; bz <= front + 1; bz++) {
                BlockPos ground = new BlockPos(bx, 63, bz);
                if (!level.getBlockState(ground).isSolidRender() || CityProperty.playerPlaced(level, ground)) return;
                for (int dy = 1; dy <= 6; dy++)
                    if (!level.getBlockState(ground.above(dy)).isAir()) return;
            }
        }
        rectangle(x, 63, z, x + width - 1, front, Blocks.POLISHED_ANDESITE);
        for (int y = 64; y < 68; y++) {
            for (int bx = x; bx < x + width; bx++) {
                put(bx, y, z, wall);
                if (bx == x + 2 && y < 66) continue;
                boolean display = bx >= x + 4 && bx < x + width - 1 && y <= 66 && y >= 65;
                put(bx, y, front, display ? Blocks.GLASS : wall);
            }
            for (int bz = z; bz <= front; bz++) {
                put(x, y, bz, wall);
                put(x + width - 1, y, bz, wall);
            }
        }
        rectangle(x, 68, z, x + width - 1, front, Blocks.BRICKS);
        rectangle(x, 68, front + 1, x + width - 1, front + 1, Blocks.SMOOTH_SANDSTONE_SLAB);
        put(x + 2, 64, z + 1, workbench);
        put(x + 3, 64, z + 1, Blocks.BARREL);
        put(x + width - 2, 64, front - 2, Blocks.BOOKSHELF);
        put(x + width - 2, 65, front - 2, Blocks.LANTERN);
        NapoliExpansion.ensureDoor(level, new BlockPos(x + 2, 64, front), net.minecraft.core.Direction.SOUTH);
    }

    private void plebiscito() {
        // Frame the existing monument axes with two broader pedestrian approaches.
        paving(-32, -1, 24, 13, false);
        paving(-33, 40, 27, 48, false);
        for (int x = -32; x <= 26; x++) {
            for (int z : new int[]{8, 10, 41, 43})
                if (Math.floorMod(x, 8) < 6) replacePaving(x, z, Blocks.POLISHED_DIORITE);
        }
        for (int x : new int[]{-31, -7, 11, 26}) lamp(x, 44);
        sign(-29, 7, "PIAZZA DEL", "PLEBISCITO");
    }

    private void waterfront() {
        // Keep the view towards the bay open and follow the existing shoreline.
        for (int x = -107; x <= 175; x++) {
            int edge = x <= 73 ? 56 : 60;
            for (int z = 51; z <= edge; z++) {
                Block surface = z == edge ? Blocks.CALCITE
                        : Math.floorMod(x, 9) <= 1 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE;
                BlockPos pos = new BlockPos(x, 63, z);
                if (x >= 74 && z >= 57 && level.getBlockState(pos).is(Blocks.WATER)
                        && level.getBlockState(pos.above()).isAir()) {
                    put(x, 62, z, Blocks.STONE_BRICKS);
                    put(x, 63, z, surface);
                } else {
                    replacePaving(x, z, surface);
                }
            }
            if (Math.floorMod(x, 24) == 8) lamp(x, edge - 1);
        }
        sign(72, 54, "LUNGOMARE", "Mergellina / Porto");
    }

    private void municipio() {
        paving(277, -9, 348, 62, false);
        paving(275, -4, 348, 4, true);
        paving(306, 3, 315, 63, true);
        palazzo(294, 11, 12, 16, 3, "white_terracotta");
        palazzo(318, 11, 20, 16, 4, "light_gray_terracotta");
        palazzo(319, 34, 25, 16, 3, "yellow_terracotta");
        lamp(310, 22);
        lamp(310, 48);
        sign(310, 7, "MUNICIPIO", "Verso Beverello");
    }

    private void palazzo(int x, int z, int width, int depth, int floors, String colour) {
        int endX = x + width - 1, endZ = z + depth - 1, roof = 64 + floors * 5;
        for (BlockPos p : BlockPos.betweenClosed(x, 64, z, endX, roof, endZ + 1))
            if (!level.getBlockState(p).isAir()) return;

        Block facade = CityBlocks.vanilla(colour);
        rectangle(x, 63, z, endX, endZ, Blocks.SPRUCE_PLANKS);
        for (int y = 64; y <= roof; y++) {
            int floor = (y - 64) % 5;
            Block band = y == roof ? Blocks.BRICKS : floor == 4 ? Blocks.CALCITE : facade;
            for (int bx = x; bx <= endX; bx++) {
                int bay = (bx - x) % 4;
                boolean entrance = Math.abs(bx - (x + width / 2)) <= 1 && y <= 66;
                boolean window = y < roof && (floor == 1 || floor == 2) && (bay == 1 || bay == 2);
                if (!entrance) put(bx, y, endZ, window ? Blocks.GLASS : band);
                put(bx, y, z, window ? Blocks.GLASS : band);
                if (floor == 0 && y > 64 && y < roof && bay > 0 && bx < endX)
                    put(bx, y, endZ + 1, Blocks.BRICK_SLAB);
                if (floor == 1 && y > 65 && bay > 0 && bx < endX)
                    put(bx, y, endZ + 1, Blocks.IRON_BARS);
            }
            for (int bz = z; bz <= endZ; bz++) {
                put(x, y, bz, band);
                put(endX, y, bz, band);
            }
            if (floor == 4 || y == roof) rectangle(x + 1, y, z + 1, endX - 1, endZ - 1,
                    y == roof ? Blocks.BRICKS : Blocks.SPRUCE_PLANKS);
        }
        for (int y = 64; y < roof; y++) {
            BlockPos landing = new BlockPos(x + 1, y, z + 2);
            level.setBlock(landing, Blocks.LADDER.defaultBlockState().setValue(
                    net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                    net.minecraft.core.Direction.EAST), Block.UPDATE_CLIENTS);
        }
        for (int y = 69; y < roof; y += 5) {
            put(endX - 2, y, z + 2, Blocks.BOOKSHELF);
            put(endX - 3, y, z + 2, Blocks.BARREL);
            put(x + 2, y + 3, endZ - 2, Blocks.LANTERN);
        }
        put(x + 2, 67, endZ - 2, Blocks.LANTERN);
        put(endX - 2, 64, endZ - 2, Blocks.BARREL);
    }

    private void paving(int minX, int minZ, int maxX, int maxZ, boolean road) {
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++)
            replacePaving(x, z, road ? Blocks.POLISHED_DEEPSLATE
                    : Math.floorMod(x + 3 * z, 13) == 0 ? Blocks.ANDESITE : Blocks.POLISHED_ANDESITE);
    }

    private void replacePaving(int x, int z, Block material) {
        BlockPos pos = new BlockPos(x, 63, z);
        if (!level.getBlockState(pos.above()).isAir()) return;
        Block old = level.getBlockState(pos).getBlock();
        if (old == Blocks.SAND || old == Blocks.STONE_BRICKS || old == Blocks.SMOOTH_STONE
                || old == Blocks.POLISHED_ANDESITE || old == Blocks.ANDESITE || old == Blocks.TUFF
                || old == Blocks.POLISHED_DEEPSLATE) put(x, 63, z, material);
    }

    private void lamp(int x, int z) {
        BlockPos pos = new BlockPos(x, 64, z);
        if (!level.getBlockState(pos.below()).isSolidRender()) return;
        for (int y = 0; y <= 3; y++) if (!level.getBlockState(pos.above(y)).isAir()) return;
        for (int y = 64; y < 67; y++) put(x, y, z, Blocks.DEEPSLATE_BRICK_WALL);
        put(x, 67, z, Blocks.LANTERN);
    }

    private void sign(int x, int z, String first, String second) {
        BlockPos pos = new BlockPos(x, 64, z);
        if (level.getBlockState(pos).isAir()) NapoliEmploymentMap.sign(level, pos, first, second);
    }

    private void rectangle(int x, int y, int z, int endX, int endZ, Block block) {
        for (int bx = x; bx <= endX; bx++) for (int bz = z; bz <= endZ; bz++) put(bx, y, bz, block);
    }

    private void put(int x, int y, int z, Block block) {
        level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
