package dev.napuli;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Pavings whose drawing runs over several metres, bent to the slope of the street, and tiled roofs bent to their pitch.
 * Away from the 1:1 ground (blocks placed by players) the same block is a plain cube or slab.
 */
final class RealGroundModel extends WrapperBlockStateModel {
    private final TextureAtlasSprite sprite;
    private final int metres, tint;

    RealGroundModel(BlockStateModel wrapped, TextureAtlasSprite sprite, int metres, int tint) { super(wrapped); this.tint = tint; this.sprite = sprite; this.metres = metres; }
    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) { return null; }

    @Override
    public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        boolean slab = state.hasProperty(BlockStateProperties.SLAB_TYPE);
        float bottom = slab && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.TOP ? .5f : 0, height = slab && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM ? .5f : 1;
        var map = RealMap.get();
        int id = map.buildingId(x, z), tint = this.tint;
        boolean tall = id != 0 && (state.is(RealGround.WALL.getBlock()) || !map.byId(id).style().isEmpty());
        float[] h = null;
        if (state.is(RealGround.WALL.getBlock())) { if (id != 0) tint = RealColours.plaster(map.byId(id), id); }
        else if (state.is(RealGround.PARETE.getBlock())) { if (id != 0) tint = RealColours.room(id); }
        else if (state.is(RealGround.TILES.getBlock())) { if (id != 0) h = RealRoofs.bend(map, id, x, y, z); }
        else if (state.getBlock() instanceof RealGround.Sloped) h = RealSlope.bend(level, x, y, z);
        boolean street = h != null && !state.is(RealGround.TILES.getBlock()), lawn = state.is(RealGround.LAWN.getBlock());
        if (lawn) tint = net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level, pos) | 0xff000000;
        for (var d : Direction.values()) {
            if (d.getAxis() == Direction.Axis.Y) continue;
            if (id == 0 || !tall) { edge(out, level, d, x, y, z, bottom, height, lawn ? 0xffffffff : tint, h, cull.test(d), lawn); continue; }
            if (cull.test(d)) continue;
            side(out, d, x, y, z, bottom, height, tall ? round(level, pos, d, tint) : tint, h, tall);
        }
        if (!cull.test(Direction.DOWN) || bottom > 0) { out.square(Direction.DOWN, 0, 0, 1, 1, bottom); uv(out, x, z, tint); }
        boolean hidden = cull.test(Direction.UP) && height == 1 && !street;
        if (hidden) return;
        if (h == null) { out.square(Direction.UP, 0, 0, 1, 1, 1 - height); uv(out, x, z, tint); return; }
        float[] dark = {1, 1, 1, 1};
        var at = new BlockPos.MutableBlockPos();
        if (!state.is(RealGround.TILES.getBlock())) for (int i = 0; i < 4; i++) for (int a = -1; a <= 0; a++) for (int b = -1; b <= 0; b++)      // soft shadow at the foot of walls
            if (level.getBlockState(at.set(x + (i & 1) + a, y + 1, z + (i >> 1) + b)).isSolidRender()) dark[i] -= .12f;
        new RealPen(out, level, pos).cover(null, sprite, metres, tint, x, y, z, h, dark);
    }

    /**
     * One side of a ground block, from its own surface down to the surface beside it. Where a flat neighbour (a sill, a stair, a wall)
     * stands higher than the bent street, its hidden face is drawn from here: nothing else would close the gap.
     */
    private void edge(QuadEmitter out, BlockAndTintGetter level, Direction d, int x, int y, int z, float bottom, float height, int tint, float[] h, boolean covered, boolean lawn) {
        int nx = x + d.getStepX(), nz = z + d.getStepZ();
        // the two corners of this side, as seen from here and from the neighbour
        int a = d == Direction.EAST ? 1 : d == Direction.SOUTH ? 2 : 0, b = d == Direction.WEST ? 2 : d == Direction.NORTH ? 1 : 3;
        int na = d.getAxis() == Direction.Axis.X ? a ^ 1 : a ^ 2, nb = d.getAxis() == Direction.Axis.X ? b ^ 1 : b ^ 2;
        float ha = h == null ? bottom + height : h[a], hb = h == null ? bottom + height : h[b];
        var at = new BlockPos.MutableBlockPos();
        int top = Float.isNaN(RealSlope.corner(nx, nz, 0)) ? Integer.MIN_VALUE : RealSlope.top(RealMap.get(), nx, nz);
        // only the sections beside this one can be read while a section is drawn
        boolean sloped = top >= y - 1 && top <= y + 1 && RealSlope.carrier(level, nx, nz) != Integer.MIN_VALUE;
        if (sloped) {
            float fa = Math.max(bottom, RealSlope.corner(nx, nz, na) - y), fb = Math.max(bottom, RealSlope.corner(nx, nz, nb) - y);
            if (h == null && !covered) { fa = Math.min(fa, bottom + height); fb = Math.min(fb, bottom + height); }
            if (ha > fa + .004f || hb > fb + .004f) wall(out, d, false, x, y, z, Math.min(fa, ha), Math.min(fb, hb), ha, hb, tint, lawn);
            return;
        }
        float low = covered ? Math.min(1, bottom + height) : bottom;
        if (ha > low + .004f || hb > low + .004f) wall(out, d, false, x, y, z, low, low, Math.max(low, ha), Math.max(low, hb), tint, lawn);
        if (h == null || !covered || level.getBlockState(at.set(nx, y, nz)).is(RealFacadeBlock.BLOCK) || ha > .996f && hb > .996f) return;
        wall(out, d, true, x, y, z, Math.min(1, ha), Math.min(1, hb), 1, 1, RealColours.mix(0xffffffff, 0xff000000, .12f), false);
    }

    private TextureAtlasSprite soil, kerb;
    RealGroundModel with(TextureAtlasSprite soil, TextureAtlasSprite kerb) { this.soil = soil; this.kerb = kerb; return this; }

    /** a strip on the border of the cell between two heights; inward: it faces the cell itself */
    private void wall(QuadEmitter out, Direction d, boolean inward, int x, int y, int z, float la, float lb, float ha, float hb, int tint, boolean lawn) {
        boolean ns = d.getAxis() == Direction.Axis.Z;
        float plane = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        // counter-clockwise from outside: which end comes first depends on the side
        boolean flip = (d == Direction.SOUTH || d == Direction.WEST) == inward;
        var sprite = inward ? kerb : lawn ? soil : this.sprite;
        int metres = inward ? 2 : lawn ? 1 : this.metres;
        float[] s = flip ? new float[] {1, 1, 0, 0} : new float[] {0, 0, 1, 1}, v = flip ? new float[] {hb, lb, la, ha} : new float[] {ha, la, lb, hb};
        for (int i = 0; i < 4; i++) {
            out.pos(i, ns ? s[i] : plane, v[i], ns ? plane : s[i]);
            float down = metres - Math.floorMod(y, metres) - v[i];
            out.uv(i, sprite.getU((Math.floorMod(ns ? x : z, metres) + s[i]) / metres), sprite.getV(Math.clamp(down / metres, 0, 1))).color(i, tint);
        }
        out.cullFace(null).nominalFace(inward ? d.getOpposite() : d).emit();
    }

    /** the shade a smooth wall would have here: its direction is read from the solid cells within three metres */
    private static int round(BlockAndTintGetter level, BlockPos pos, Direction d, int tint) {
        float nx = d.getStepX() * 2, nz = d.getStepZ() * 2;
        var at = new BlockPos.MutableBlockPos();
        for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (a * a + b * b <= 10 && !level.getBlockState(at.set(pos.getX() + a, pos.getY(), pos.getZ() + b)).isSolidRender()) { nx += a; nz += b; }
        float n = Math.max(.01f, (float) Math.hypot(nx, nz));
        if (n < 1) { nx = d.getStepX(); nz = d.getStepZ(); n = 1; }
        nx /= n; nz /= n;
        return RealColours.mix(tint, 0xff000000, 1 - (nx * nx * .62f + nz * nz * .82f + (nx - nz) * .04f));
    }

    private void uv(QuadEmitter out, int x, int z, int tint) {
        for (int i = 0; i < 4; i++) out.uv(i, sprite.getU((Math.floorMod(x, metres) + out.x(i)) / metres), sprite.getV((Math.floorMod(z, metres) + out.z(i)) / metres)).color(i, tint);
        out.emit();
    }
    private void side(QuadEmitter out, Direction d, int x, int y, int z, float bottom, float height, int tint, float[] h, boolean tall) {
        out.square(d, 0, bottom, 1, bottom + height, 0);
        if (h != null) for (int i = 0; i < 4; i++) if (out.y(i) > bottom + .1f) out.pos(i, out.x(i), Math.max(bottom, h[(out.x(i) > .5f ? 1 : 0) + (out.z(i) > .5f ? 2 : 0)]), out.z(i));
        boolean ns = d.getAxis() == Direction.Axis.Z;
        // the taller wings stand on stepped cells: an even light keeps the steps from showing as ribs
        if (tall) out.shadeDirectionOverride(Direction.UP).ambientOcclusion(net.fabricmc.fabric.api.util.TriState.FALSE);
        for (int i = 0; i < 4; i++) out.uv(i, sprite.getU((Math.floorMod(ns ? x : z, metres) + (ns ? out.x(i) : out.z(i))) / metres), sprite.getV((metres - Math.floorMod(y, metres) - out.y(i)) / metres)).color(i, tint);
        out.emit();
    }
}
