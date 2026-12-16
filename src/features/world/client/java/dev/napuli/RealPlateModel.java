package dev.napuli;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The marble street plates lie on the real wall; a shop sign is already part of the shop front. Elsewhere the plain model is used. */
final class RealPlateModel extends WrapperBlockStateModel {
    private final boolean shop;
    RealPlateModel(BlockStateModel wrapped, boolean shop) { super(wrapped); this.shop = shop; }
    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) { return null; }

    @Override
    public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        var d = state.getValue(HorizontalDirectionalBlock.FACING);
        var behind = level.getBlockState(pos.relative(d.getOpposite())).is(RealFacadeBlock.BLOCK) || level.getBlockState(pos.relative(d.getOpposite(), 2)).is(RealFacadeBlock.BLOCK);
        var spot = behind || shop ? RealFacades.spot(RealMap.get(), pos.getX(), pos.getZ(), d.getStepX(), d.getStepZ()) : null;
        if (spot == null) { super.emitQuads(out, level, pos, state, random, cull); return; }
        if (shop) return;
        var pen = new RealPen(out, level, pos);
        pen.on(spot.front());
        float s = spot.s(), y = pos.getY() + .5f;
        pen.box(RealPen.T.MARMO, 0xffa8a298, s - .74f, s + .74f, y - .29f, y + .29f, 0, .025f, RealPen.ALL);
        pen.box(RealPen.T.MARMO, 0xfff6f2ea, s - .71f, s + .71f, y - .26f, y + .26f, .02f, .04f, RealPen.FRONT);
    }
}
