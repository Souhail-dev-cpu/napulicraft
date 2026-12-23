package dev.napuli;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** One continuous two-block top, with a separate cover for each guest. */
final class DiningTables {
    record Seat(BlockPos chair, Direction facing) {
        BlockPos cover() { return chair.relative(facing).above(); }
        BlockState setting() { return RealInteriors.own("kit_tavola", facing.getOpposite()); }
        BlockState chairState() { return RealInteriors.own("sedia_imbottita", facing); }
        void furnish(ServerLevel level) {
            level.setBlock(chair, chairState(), 2);
            level.setBlock(cover().below(), RealDecor.get("tavolo"), 2);
            level.setBlock(cover(), setting(), 2);
        }
    }

    static List<Seat> layout(BlockPos origin, ServerLevel level, boolean fresh) {
        var seats = new ArrayList<Seat>(8);
        for (int z : new int[]{7, 4}) for (int side : new int[]{-1, 1}) {
            var out = side < 0 ? Direction.WEST : Direction.EAST;
            var inner = new Seat(origin.offset(7 + side * 2, 0, z), out);
            var outer = new Seat(origin.offset(7 + side * 5, 0, z), out.getOpposite());
            var old = level.getBlockState(outer.cover());
            // Only extend intact old layouts, leaving custom blocks and active orders alone.
            boolean legacy = level.getBlockState(inner.chair()).isAir()
                    && level.getBlockState(inner.cover().below()).is(inner.chairState().getBlock())
                    && level.getBlockState(inner.cover()).isAir()
                    && level.getBlockState(outer.chair()).is(outer.chairState().getBlock())
                    && level.getBlockState(outer.cover().below()).is(RealDecor.get("tavolo").getBlock())
                    && (old.is(outer.setting().getBlock()) || served(old));
            for (Seat seat : List.of(inner, outer)) {
                if (fresh || legacy) seat.furnish(level);
                else clear(level, seat);
                seats.add(seat);
            }
        }
        return List.copyOf(seats);
    }

    private static boolean served(BlockState state) {
        return state.is(RealDecor.get("espresso_servito").getBlock()) || state.is(RealDecor.get("piattino_bar").getBlock());
    }

    static void clear(ServerLevel level, Seat seat) {
        if (served(level.getBlockState(seat.cover()))) level.setBlock(seat.cover(), seat.setting(), 2);
    }
}
