package dev.napuli;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Furniture, shop fittings and roof gear of the 1:1 map. Every model comes from tools/real-map/furniture_models.mjs. */
final class RealDecor {
    private RealDecor() {}
    private static final Map<String, BlockState> ALL = new LinkedHashMap<>();

    /** a thing with a front; its box is drawn for the front looking north */
    private static final class Piece extends Block {
        private final Map<Direction, VoxelShape> shapes;
        private final boolean solid;
        Piece(Properties p, VoxelShape shape, boolean solid) {
            super(p);
            shapes = Shapes.rotateHorizontal(shape);
            this.solid = solid;
            registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(BlockStateProperties.HORIZONTAL_FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite()); }
        @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING))); }
        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return FurnitureSurface.align(this, shapes.get(state.getValue(BlockStateProperties.HORIZONTAL_FACING)), level, pos); }
        @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return solid ? getShape(state, level, pos, context) : Shapes.empty(); }
    }

    static {
        for (var part : new String[]{"base", "telo", "testa"})
            piece("saracinesca_" + part, 0, 0, 6, 16, 16, 10, true, 0, false);
        piece("saracinesca_aperta", 0, 12, 5, 16, 16, 11, false, 0, false);
        for (var id : new String[] {"libreria", "scaffale_cibo", "scaffale_farmacia", "scaffale_elettronica", "scaffale_bottiglie", "scaffale_vestiti", "scaffale_attrezzi", "scaffale_ceramiche"}) piece(id, 0, 0, 4, 16, 16, 16, true, 0, true);
        piece("armadio", 0, 0, 1, 16, 16, 16, true, 0, true);
        piece("armadio_alto", 0, 0, 1, 16, 14, 16, true, 0, true);
        piece("comodino", 1, 0, 2, 15, 10, 16, true, 0, true);
        piece("transenna_comunale",0,0,4,16,16,12,true,2,false);
        piece("buca_stradale",0,0,0,16,10,16,true,0,false);
        piece("espresso_servito", 4,-3.4,4,12,1,12,false,0,false);
        piece("piattino_bar", 4,-3.4,4,12,-2.8,12,false,0,false);
        piece("tavolo", 0, 0, 0, 16, 12.6, 16, true, 0, true);
        piece("scrivania", 0, 0, 0, 16, 12, 16, true, 0, true);
        piece("banco_scuola", 0, 0, 1, 16, 11.8, 13, true, 0, true);
        piece("fornelli", 0, 0, 1, 16, 15, 16, true, 0, false);
        piece("lampadario", 2, 5, 2, 14, 16, 14, false, 14, false);
        piece("plafoniera", 1, 14, 4, 15, 16, 12, false, 14, false);
        piece("lampadario_chiesa", 1, 3, 1, 15, 16, 15, false, 15, false);
        for (var c : new String[] {"rosso", "blu", "lana"}) piece("tappeto_" + c, 0, 0, 0, 16, .5, 16, false, 0, true);
        for (var id : new String[] {"pianta_in_vaso", "fiori_in_vaso", "palma_in_vaso"}) piece(id, 4.5, 0, 4.5, 11.5, 14, 11.5, true, 0, true);
        piece("lavagna", 0, 1, 14, 16, 16, 16, true, 0, true);
        piece("cassa", 0, 0, 0, 16, 16, 16, true, 0, true);
        piece("scatolone", 1, 0, 1, 15, 11, 15, true, 0, true);
        piece("scaffale_frutta", 0, 0, 4, 16, 9, 16, true, 0, true);
        piece("appendiabiti_negozio", 0, 0, 4, 16, 15, 12, true, 0, true);
        piece("scaffale_fiori", 0, 0, 1, 16, 10, 16, true, 0, true);
        piece("bancone", 0, 0, 0, 16, 15.4, 16, true, 0, true);
        piece("bancone_vetrina", 0, 0, 2, 16, 15.4, 15, true, 0, true);
        piece("teca", 1, 0, 1, 15, 18, 15, true, 0, false);
        piece("busto", 3, 0, 3, 13, 28, 13, true, 0, false);
        piece("vaso_antico", 3, 0, 3, 13, 26, 13, true, 0, false);
        piece("altare", 0, 0, 1, 16, 15, 15, true, 0, false);
        piece("tabernacolo", 2, 0, 4, 14, 14, 12, true, 0, false);
        piece("candelabro", 1, 0, 6, 15, 14, 10, false, 12, false);
        piece("gradino_altare", 0, 0, 0, 16, 8, 16, true, 0, false);
        piece("ringhiera_scala", 0, 0, 7, 16, 16, 9, true, 0, false);
        piece("porta_interna", 0, 0, 0, 1.5, 16, 16, false, 0, true);
        piece("porta_interna_alta", 0, 0, 0, 1.5, 16, 16, false, 0, true);
        piece("antenna", 6.5, 0, 6.5, 9.5, 16, 9.5, true, 0, false);
        piece("parabola", 4, 0, 4, 12, 16, 9, true, 0, false);
        piece("serbatoio", 1, 0, 1, 15, 16, 15, true, 0, false);
        piece("comignolo", 2, 0, 2, 14, 16, 14, true, 0, false);
        piece("stendino", 0, 3, 7, 16, 14, 9, false, 0, true);
        piece("palo_stendino", 6, 0, 6, 10, 16, 10, true, 0, false);
        piece("sedile_stadio", 1, 0, 4, 15, 4.4, 14, true, 0, true);
        piece("sedile_stadio_bianco", 1, 0, 4, 15, 4.4, 14, true, 0, true);
        piece("sedile_stadio_celeste", 1, 0, 4, 15, 4.4, 14, true, 0, true);
        piece("banco_lavoro", 0, 0, 0, 16, 14, 16, true, 0, true);
        piece("ponte_officina", 0, 0, 2, 16, 11, 15, true, 0, false);
        keep("panca_chiesa", p -> new HomeFixtureBlock(p, Shapes.or(Block.box(0, 0, 3, 16, 7.6, 13), Block.box(0, 7, 11, 16, 16, 14)), HomeFixtureBlock.Action.SEAT), BlockSoundSets.WOOD, 0);
        keep("poltrona_barbiere", p -> new HomeFixtureBlock(p, Shapes.or(Block.box(2, 0, 2, 14, 8, 13), Block.box(3, 8, 11, 13, 20, 14)), HomeFixtureBlock.Action.SEAT), BlockSoundSets.WOOD, 0);
        keep("scala_di_marmo", p -> new StairBlock(RealGround.MARMO, p) {}, BlockSoundSets.STONE, 0);
        bed("blu", DyeColor.BLUE); bed("rosso", DyeColor.RED); bed("verde", DyeColor.GREEN); bed("sabbia", DyeColor.YELLOW);
    }

    private static void bed(String colour, DyeColor dye) { keep("letto_" + colour, p -> new BedBlock(dye, p), BlockSoundSets.WOOD, 0); }
    private static void piece(String id, double x1, double y1, double z1, double x2, double y2, double z2, boolean solid, int light, boolean wood) {
        keep(id, p -> new Piece(FurnitureSurface.accessory(id) ? p.dynamicShape() : p, Block.box(x1, y1, z1, x2, y2, z2), solid), wood ? BlockSoundSets.WOOD : BlockSoundSets.STONE, light);
    }
    private static void keep(String id, Function<BlockBehaviour.Properties, Block> factory, ResourceKey<net.minecraft.world.level.block.sounds.BlockSoundSet> sound, int light) {
        var key = ResourceKey.create(Registries.BLOCK, Napuli.id(id));
        var block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(BlockBehaviour.Properties.of().setId(key).strength(1.2f).noOcclusion().sound(sound).lightLevel(s -> light)
                .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, b) -> false)));
        var item = ResourceKey.create(Registries.ITEM, Napuli.id(id));
        Registry.register(BuiltInRegistries.ITEM, item, new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
        ALL.put(id, block.defaultBlockState());
    }

    static BlockState get(String id) { var s = ALL.get(id); if (s == null) throw new IllegalArgumentException(id); return s; }
    /** something of the mod that stands in a room, not the room itself */
    static boolean furniture(BlockState s) {
        return !s.isAir() && BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals(Napuli.MOD_ID) && !(s.getBlock() instanceof StairBlock)
                && !s.is(RealFacadeBlock.BLOCK) && !s.is(RealGround.PARETE.getBlock()) && !s.is(RealGround.MARMO.getBlock()) && !s.is(RealGround.PIETRA.getBlock());
    }
    static BlockState get(String id, Direction front) { return get(id).setValue(BlockStateProperties.HORIZONTAL_FACING, front); }
    static void register() {}
}
