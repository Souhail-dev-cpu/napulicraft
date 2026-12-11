package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The western district has its own kitchen on its street network. */
final class PartenopePizzeria {
    static final BlockPos ENTRANCE = new BlockPos(-334, 64, -23);

    static void build(ServerLevel city) {
        var first = ENTRANCE.offset(0, -1, -3);
        var last = ENTRANCE.offset(8, 4, 3);
        city.getChunkAt(ENTRANCE);
        // Existing saves may have a player-built shop or roadside structure here.
        for (var pos : BlockPos.betweenClosed(first, last)) {
            var state = city.getBlockState(pos);
            if (CityProperty.playerPlaced(city, pos) || CityProperty.home(city, pos)
                    || !state.getFluidState().isEmpty()
                    || !(state.canBeReplaced() || pos.getY() == first.getY()
                    && (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)))) {
                Napuli.LOGGER.info("Pizzeria del Rione: lotto occupato a {} ({})", pos.toShortString(), state);
                return;
            }
        }
        for (var pos : BlockPos.betweenClosed(first, last)) {
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            if (y == first.getY()) put(city, pos, Blocks.STONE_BRICKS);
            else if (x != first.getX()) {
                boolean wall = x == first.getX() + 1 || x == last.getX() || z == first.getZ() || z == last.getZ();
                boolean door = x == first.getX() + 1 && z == ENTRANCE.getZ() && y < ENTRANCE.getY() + 2;
                if (y == last.getY()) put(city, pos, Blocks.BRICKS);
                else if (wall && !door) put(city, pos, y == ENTRANCE.getY() + 1 && Math.abs(z - ENTRANCE.getZ()) == 2
                        ? Blocks.GLASS : Blocks.SMOOTH_SANDSTONE);
            }
        }
        put(city, ENTRANCE.offset(6, 0, -2), NapoliKitchen.BLOCKS.get("forno_legna_portatile"));
        put(city, ENTRANCE.offset(6, 0, -1), NapoliKitchen.BLOCKS.get("tavolo_pizzaiolo"));
        put(city, ENTRANCE.offset(3, 0, 2), Blocks.SMOOTH_QUARTZ);
        put(city, ENTRANCE.offset(4, 0, 2), Blocks.SMOOTH_QUARTZ);
        NapoliEmploymentMap.sign(city, ENTRANCE.north(), "PIZZERIA", "DEL RIONE", "Forno a legna", "Consegne");
        CityVenues.registerPizzeria(city, ENTRANCE);
        Napuli.LOGGER.info("Pizzeria del Rione: ingresso registrato a {}", ENTRANCE.toShortString());
    }

    private static void put(ServerLevel city, BlockPos pos, Block block) {
        city.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private PartenopePizzeria() {}
}
