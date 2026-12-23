package dev.napuli;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** Move only world quads. Inventory models keep their original transforms. */
public final class SurfaceModel extends WrapperBlockStateModel {
    private SurfaceModel(BlockStateModel model) { super(model); }

    public static void register() {
        ModelLoadingPlugin.register(ctx -> ctx.modifyBlockModelAfterBake().register((model, context) ->
                FurnitureSurface.accessory(FurnitureSurface.name(context.state().getBlock()))
                        ? new SurfaceModel(model) : model));
    }

    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        // A single state can sit on different supports within the same render section.
        return null;
    }

    @Override public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
                                    RandomSource random, Predicate<Direction> cull) {
        float dy = (float) FurnitureSurface.offset(level, pos);
        if (dy == 0) {
            super.emitQuads(out, level, pos, state, random, cull);
            return;
        }
        out.pushTransform(q -> {
            for (int i = 0; i < 4; i++) q.pos(i, q.x(i), q.y(i) + dy, q.z(i));
            return true;
        });
        try {
            super.emitQuads(out, level, pos, state, random, cull);
        } finally {
            out.popTransform();
        }
    }
}
