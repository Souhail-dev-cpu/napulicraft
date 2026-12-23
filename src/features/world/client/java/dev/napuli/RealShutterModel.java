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

import net.minecraft.world.level.block.Block;
import dev.napuli.RealPen.T;

/** Project each moving row onto the same opening as the shop sign. Keep the
 * Blockbench model for stand-alone shutters with no mapped storefront. */
final class RealShutterModel extends WrapperBlockStateModel {
    private static final Block[] PARTS = {
        RealDecor.get("saracinesca_base").getBlock(), RealDecor.get("saracinesca_telo").getBlock(),
        RealDecor.get("saracinesca_testa").getBlock(), RealDecor.get("saracinesca_aperta").getBlock()
    };
    private final int row;

    static int row(Block block) {
        for (int i = 0; i < PARTS.length; i++) if (block == PARTS[i]) return i;
        return -1;
    }

    // Sample the continuous pavement along both edges of the stone apron.
    static float threshold(RealFacades.Front f, float s, float h, int floor) {
        float high = floor;
        int n = Math.max(2, (int)Math.ceil(h*8));
        for (int i=0; i<=n; i++) {
            float u = s-h+2*h*i/n;
            for (int j=0; j<3; j++) {
                float depth = .06f+j*.14f;
                double surface = RealSlope.height(f.x(u, depth), f.z(u, depth));
                if (Double.isFinite(surface)) high = Math.max(high, (float)surface);
            }
        }
        return Math.min(floor+.95f, high+.035f);
    }

    static float doorway(RealFacades.Front f, float s, float h, int floor) {
        return threshold(f,s,Math.min(.55f,h),floor);
    }

    RealShutterModel(BlockStateModel wrapped, int row) { super(wrapped); this.row = row; }
    @Override public int materialFlags() { return super.materialFlags() | 1; }
    @Override public int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) { return materialFlags(); }
    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) { return null; }

    @Override
    public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        var d = state.getValue(HorizontalDirectionalBlock.FACING);
        var map = RealMap.get();
        var spot = RealFacades.spot(map, pos.getX()+d.getStepX(), pos.getZ()+d.getStepZ(), d.getStepX(), d.getStepZ());
        if (spot == null || spot.shop() < 0) {
            super.emitQuads(out, level, pos, state, random, cull);
            return;
        }
        // Each shutter block replaces a WAY cell which can also own part of the angled wall.
        RealFacadeModel.emitFacade(out, level, pos, RealFacadeBlock.WAY);
        var f = spot.front();
        float s = f.at[spot.shop()], h = f.half[spot.shop()];
        int floor = RealFacades.street(map, f, s) + 1;
        float height = RealFacades.shopHeight(map.byId(f.id), floor);
        float top = floor + height;
        var pen = new RealPen(out, level, pos);
        pen.on(f);
        if (row >= 2) {
            pen.box(T.INTERNO, 0xff494c50, s-h, s+h, top-.14f, top, -.03f, .11f, RealPen.ALL);
            pen.box(T.INTERNO, 0xffadb2b4, s-h, s+h, top-.11f, top-.04f, .11f, .12f, RealPen.FRONT);
        }
        if (row == 3) return;
        float base = threshold(f,s,h,floor);
        float lo = base + row*(top-base)/3;
        float hi = base + (row+1)*(top-base)/3;
        if (hi <= lo) return;
        pen.pane(T.SERRANDA, 0xff9caab5, s-h, s+h, lo, hi, .042f, true);
        if (row == 0) {
            // The closed sill continues the side plinths across the recessed entry.
            float step = doorway(f,s,h,floor);
            if (base > step) {
                float way = Math.min(.55f,h);
                pen.box(T.PIETRA, 0xffc7bfb4, s-way, s+way, step, base, -.44f, .18f, RealPen.FRONT | RealPen.UP | RealPen.BACK);
            }
            float lock = base + .29f;
            pen.box(T.INTERNO, 0xff44494e, s-h, s+h, lock-.16f, lock-.05f, .04f, .065f, RealPen.ALL);
            pen.box(T.INTERNO, 0xffbcc2c4, s-.105f, s+.105f, lock-.18f, lock+.03f, .06f, .086f, RealPen.ALL);
            pen.box(T.INTERNO, 0xff272931, s-.025f, s+.025f, lock-.115f, lock-.045f, .086f, .09f, RealPen.FRONT);
        }
    }
}
