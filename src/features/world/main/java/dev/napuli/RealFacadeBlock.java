package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A cell of an outer wall of the 1:1 map. What is seen depends on where it stands: see {@link RealFacades}. */
final class RealFacadeBlock extends Block {
    enum Kind implements StringRepresentable {
        MURO, FINESTRA, VARCO;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    static final EnumProperty<Kind> KIND = EnumProperty.create("tipo", Kind.class);
    static final RealFacadeBlock BLOCK = register0();
    static final BlockState WALL = BLOCK.defaultBlockState(), WINDOW = WALL.setValue(KIND, Kind.FINESTRA), WAY = WALL.setValue(KIND, Kind.VARCO);

    private static RealFacadeBlock register0() {
        var key = ResourceKey.create(Registries.BLOCK, Napuli.id("facciata"));
        return Registry.register(BuiltInRegistries.BLOCK, key, new RealFacadeBlock(BlockBehaviour.Properties.of().setId(key).mapColor(MapColor.TERRACOTTA_YELLOW)
                .strength(2.5f, 1200).requiresCorrectToolForDrops().sound(BlockSoundSets.STONE).noLootTable().dynamicShape()
                .isValidSpawn((state, level, pos, type) -> false).isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos, box) -> false)));
    }
    static void register() {
        var item = ResourceKey.create(Registries.ITEM, Napuli.id("facciata"));
        Registry.register(BuiltInRegistries.ITEM, item, new BlockItem(BLOCK, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
    }

    private RealFacadeBlock(Properties properties) { super(properties); registerDefaultState(stateDefinition.any().setValue(KIND, Kind.MURO)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(KIND); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return state.getValue(KIND) == Kind.VARCO ? Shapes.empty() : Shapes.block(); }
    @Override protected boolean skipRendering(BlockState state, BlockState neighbour, net.minecraft.core.Direction side) {
        return !RealNaples.SMOOTH && state == WINDOW && neighbour == WINDOW || super.skipRendering(state, neighbour, side);
    }
    @Override protected VoxelShape getOcclusionShape(BlockState state) { return state.getValue(KIND) == Kind.MURO ? Shapes.block() : Shapes.empty(); }
    @Override protected int getLightDampening(BlockState state) { return state.getValue(KIND) == Kind.MURO ? 15 : 0; }
    @Override protected boolean propagatesSkylightDown(BlockState state) { return state.getValue(KIND) != Kind.MURO; }
}
