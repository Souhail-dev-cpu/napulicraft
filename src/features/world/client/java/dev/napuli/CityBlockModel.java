package dev.napuli;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/** Recolour the baked cubes and slabs without moving their faces or changing their culling. */
final class CityBlockModel extends WrapperBlockStateModel {
    private final Material.Baked surface, base, trim;
    private final int tint;

    static BlockStateModel bake(BlockStateModel model, BlockState state, ModelBaker baker) {
        if (state == RealFacadeBlock.WALL) return new CityBlockModel(model, baker, "quartz_block_side", -1, true);
        var cover = RealGround.COVERS.get(state.getBlock());
        if (cover == null) return model;
        // Full blocks and all three slab states share the same cover.
        String texture = switch (cover.texture()) {
            case "block/facciata/asfalto" -> "gray_concrete_powder";
            case "block/facciata/striscia" -> "white_concrete";
            case "block/facciata/basoli" -> "deepslate_tiles";
            case "block/facciata/cubetti" -> "tuff_bricks";
            case "block/facciata/marciapiede", "block/facciata/scala_pietra" -> "polished_andesite";
            case "block/facciata/piazza", "block/facciata/lastrico" -> "smooth_stone";
            case "block/facciata/banchina", "block/facciata/piperno_bugnato" -> "stone_bricks";
            case "block/facciata/ghiaia" -> "gravel";
            case "block/facciata/piperno" -> "andesite";
            case "block/facciata/coppi" -> "bricks";
            case "block/facciata/tufo" -> "sandstone";
            case "block/facciata/intonaco", "block/facciata/pietra", "block/facciata/marmo" -> "quartz_block_side";
            default -> null;
        };
        if (texture == null && state != RealGround.LAWN && state != RealGround.PARETE && cover.tint() == -1) return model;
        return new CityBlockModel(model, baker, texture, cover.tint(), false);
    }

    private CityBlockModel(BlockStateModel model, ModelBaker baker, String texture, int tint, boolean facade) {
        super(model);
        this.tint = tint;
        surface = texture == null ? null : material(baker, texture);
        base = facade ? material(baker, "stone_bricks") : null;
        trim = facade ? material(baker, "smooth_stone") : null;
    }

    private static Material.Baked material(ModelBaker baker, String texture) {
        return baker.materials().get(new Material(Identifier.withDefaultNamespace("block/" + texture)), () -> "Napoli 1:1");
    }

    @Override public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return null; // Plaster colours and grass tint depend on the block position.
    }

    @Override public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state,
                                    RandomSource random, Predicate<Direction> cull) {
        var material = surface;
        int colour = tint;
        if (state == RealGround.LAWN) {
            colour = BiomeColors.getAverageGrassColor(level, pos) | 0xff000000;
        } else if (state == RealFacadeBlock.WALL || state == RealGround.WALL || state == RealGround.PARETE) {
            var map = RealMap.get();
            int x = pos.getX(), y = pos.getY(), z = pos.getZ(), id = map.buildingId(x, z);
            if (id != 0) {
                var building = map.byId(id);
                colour = state == RealGround.PARETE ? RealColours.room(id) : RealColours.plaster(building, id);
                if (state == RealFacadeBlock.WALL) {
                    if (y <= RealNaplesGenerator.SEA + building.base() + 1) {
                        material = base;
                        colour = 0xffcac5bd;
                    } else if (y == RealFacades.level(building, 0) - 1 || y == RealFacades.top(map, building, x, z)) {
                        material = trim;
                        colour = RealColours.mix(colour, 0xffffffff, .7f);
                    }
                }
            }
        }
        var finish = material;
        int paint = colour;
        out.pushTransform(q -> {
            if (finish != null) q.materialBake(finish, MutableQuadView.BAKE_LOCK_UV);
            if (state != RealGround.LAWN || q.tintIndex() == 0) q.tintIndex(-1).multiplyColor(paint);
            return true;
        });
        try {
            super.emitQuads(out, level, pos, state, random, cull);
        } finally {
            out.popTransform();
        }
    }
}
