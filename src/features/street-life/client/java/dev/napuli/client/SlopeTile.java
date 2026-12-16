package dev.napuli.client;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A piece of shadow whose four corners have their own height: what the plain square under a shadow cannot say. */
public final class SlopeTile extends VoxelShape {
    public final float side, nw, ne, sw, se;
    public SlopeTile(float side, float nw, float ne, float sw, float se) {
        super(new BitSetDiscreteVoxelShape(1, 1, 1));
        this.side = side; this.nw = nw; this.ne = ne; this.sw = sw; this.se = se;
    }
    @Override public DoubleList getCoords(Direction.Axis axis) { return DoubleArrayList.wrap(new double[] {0, axis == Direction.Axis.Y ? 1 : side}); }
}
