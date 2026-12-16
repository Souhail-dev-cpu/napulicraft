package dev.napuli;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.VegetationBlock;

/** Lamp posts, signs, benches, plants and the foot of the trees, lowered or raised to stand on the slope under them. */
final class RealSettledModel extends WrapperBlockStateModel {
    RealSettledModel(BlockStateModel wrapped) { super(wrapped); }

    static boolean stands(BlockState state) {
        var block = state.getBlock();
        return StreetFurniture.BLOCKS.containsValue(block) || block instanceof VegetationBlock || log(state);
    }
    /** by name: the tags are not there yet when the models are baked */
    private static boolean log(BlockState state) { return state.getBlock() instanceof RotatedPillarBlock && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().endsWith("_log"); }

    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) { return null; }

    @Override
    public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        float dy = 0;
        int x = pos.getX(), z = pos.getZ();
        if (!Float.isNaN(RealSlope.corner(x, z, 0))) {
            int up = pos.getY() - RealSlope.top(RealMap.get(), x, z);
            if (up >= 0 && up <= 7) {
                // standing in place of the half step, its foot is a block lower
                int foot = RealSlope.carrier(level, x, z), above = pos.getY() - foot - 1;
                if (foot == Integer.MIN_VALUE || above < 0) dy = 0;
                // a trunk keeps its length: its first block only reaches down to the ground
                else if (log(state)) for (int i = 0; above == 0 && i < 4; i++) dy = Math.min(dy, RealSlope.corner(x, z, i) - pos.getY() - .02f);
                else dy = (float) (RealSlope.height(x + .5, z + .5) - foot - 1);
            }
        }
        if (dy == 0) { super.emitQuads(out, level, pos, state, random, cull); return; }
        float move = dy;
        boolean trunk = log(state);
        out.pushTransform(q -> {
            for (int i = 0; i < 4; i++) if (!trunk || q.y(i) < .5f) q.pos(i, q.x(i), q.y(i) + move, q.z(i));
            return true;
        });
        super.emitQuads(out, level, pos, state, random, cull);
        out.popTransform();
    }
}
