package dev.napuli;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Pavings and roof coverings of the 1:1 map, each with its half block for the slopes. The drawing spans several metres: see RealGroundModel. */
final class RealGround {
    private RealGround() {}

    /** pavings and lawns that follow the slope of the street: see RealSlope */
    interface Sloped {}
    private static final class Paving extends Block implements Sloped {
        Paving(Properties p) { super(p.dynamicShape().forceSolidOn()); }
        @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return bent(super.getCollisionShape(state, level, pos, context), level, pos, context); }
    }
    private static final class HalfPaving extends SlabBlock implements Sloped {
        HalfPaving(Properties p) { super(p.dynamicShape().forceSolidOn()); }
        @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return bent(super.getCollisionShape(state, level, pos, context), level, pos, context); }
    }
    private static VoxelShape bent(VoxelShape plain, BlockGetter level, BlockPos pos, CollisionContext context) {
        var slope = RealSlope.shape(level, pos, context);
        return slope == null ? plain : slope;
    }
    private static final Set<String> SLOPED = Set.of("basolato", "marciapiede", "lastricato", "asfalto", "striscia_stradale", "cubetti_di_porfido", "banchina", "massicciata", "piperno_levigato", "prato");

    /** block -> its texture in block/facciata and the metres it covers */
    record Cover(String texture, int metres, int tint) {}
    static final Map<Block, Cover> COVERS = new LinkedHashMap<>();
    private static final Map<Block, Block> HALF = new LinkedHashMap<>();

    static final BlockState BASOLI = add("basolato", "basoli", 4, MapColor.COLOR_GRAY), SIDEWALK = add("marciapiede", "marciapiede", 4, MapColor.STONE),
            PLAZA = add("lastricato", "piazza", 4, MapColor.STONE), ASPHALT = add("asfalto", "asfalto", 4, MapColor.COLOR_BLACK), STRIPE = add("striscia_stradale", "striscia", 2, MapColor.SNOW),
            SETTS = add("cubetti_di_porfido", "cubetti", 4, MapColor.COLOR_GRAY), QUAY = add("banchina", "banchina", 4, MapColor.STONE), STEPS = add("pietra_di_scala", "scala_pietra", 2, MapColor.STONE),
            BALLAST = add("massicciata", "ghiaia", 2, MapColor.DIRT), LASTRICO = add("lastrico_solare", "lastrico", 4, MapColor.STONE), COTTO = add("pavimento_di_cotto", "cotto", 2, MapColor.TERRACOTTA_ORANGE),
            TILES = add("tetto_di_coppi", "coppi", 2, MapColor.TERRACOTTA_ORANGE), WALL = add("muro_intonacato", "intonaco", 4, MapColor.TERRACOTTA_YELLOW),
            PARETE = add("parete", "interno", 2, MapColor.QUARTZ), PARQUET = add("parquet", "@parquet", 2, MapColor.WOOD), PARQUET_DARK = add("parquet_scuro", "@parquet_scuro", 2, MapColor.PODZOL),
            GRANIGLIA = add("graniglia", "@graniglia", 2, MapColor.SAND), CEMENTINE = add("cementine", "@cementine", 2, MapColor.SAND), GRES = add("gres", "@gres", 2, MapColor.STONE),
            SCACCHI = add("marmo_a_scacchi", "@marmo_scacchi", 2, MapColor.QUARTZ), MARMO = add("marmo_bianco", "marmo", 2, MapColor.QUARTZ), PIPERNO = add("piperno_levigato", "piperno", 2, MapColor.STONE),
            BUGNATO = add("piperno_bugnato", "piperno_bugnato", 2, MapColor.STONE), PIETRA = add("pietra_calcarea", "pietra", 2, MapColor.SAND, 0xffece2cc), TUFO = add("blocchi_di_tufo", "tufo", 2, MapColor.SAND),
            CEMENTO = add("cemento_a_vista", "cemento", 2, MapColor.STONE), CHIOSCO = add("parete_di_chiosco", "@chiosco", 2, MapColor.COLOR_GREEN), LAMIERA = add("lastra_di_lega", "lamiera", 2, MapColor.METAL),
            PITCH = add("prato_campo", "@prato_campo", 2, MapColor.GRASS), PITCH_DARK = add("prato_campo_scuro", "@prato_campo_scuro", 2, MapColor.GRASS), TRACK = add("pista_atletica", "@pista_atletica", 2, MapColor.COLOR_RED),
            CREMA = add("intonaco_crema", "intonaco", 4, MapColor.SAND, 0xffefdcae);
    /** the lawns: grass that lies on the slope instead of climbing it in steps of a metre */
    static final BlockState LAWN = lawn();
    private static BlockState lawn() {
        var key = ResourceKey.create(Registries.BLOCK, Napuli.id("prato"));
        var block = Registry.register(BuiltInRegistries.BLOCK, key, new Paving(BlockBehaviour.Properties.of().setId(key).mapColor(MapColor.GRASS).strength(.6f).sound(BlockSoundSets.GRASS)));
        var item = ResourceKey.create(Registries.ITEM, Napuli.id("prato"));
        Registry.register(BuiltInRegistries.ITEM, item, new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
        COVERS.put(block, new Cover("block/grass_block_top", 1, 0xffffffff));
        return block.defaultBlockState();
    }
    /** surfaces and columns that RealMonumentModel draws on their true curve */
    static final Block DOME = plain("cupola", MapColor.STONE), GLASSROOF = plain("copertura_di_vetro", MapColor.METAL), COLUMN = plain("colonna", MapColor.QUARTZ);

    private static BlockState add(String id, String texture, int metres, MapColor colour) { return add(id, texture, metres, colour, 0xffffffff); }
    private static BlockState add(String id, String texture, int metres, MapColor colour, int tint) {
        String path = texture.startsWith("@") ? "block/interni/" + texture.substring(1) : "block/facciata/" + texture;
        var block = block(id, false, colour);
        COVERS.put(block, new Cover(path, metres, tint));
        var slab = block(id + "_mezzo", true, colour);
        COVERS.put(slab, new Cover(path, metres, tint));
        HALF.put(block, slab);
        return block.defaultBlockState();
    }

    private static Block plain(String id, MapColor colour) { return block(id, BlockBehaviour.Properties.of().noOcclusion().isViewBlocking((s, l, p, b) -> false), false, colour); }
    private static Block block(String id, boolean half, MapColor colour) { return block(id, BlockBehaviour.Properties.of(), half, colour); }
    private static Block block(String id, BlockBehaviour.Properties base, boolean half, MapColor colour) {
        var key = ResourceKey.create(Registries.BLOCK, Napuli.id(id));
        var properties = base.setId(key).mapColor(colour).strength(1.8f, 6).requiresCorrectToolForDrops().sound(BlockSoundSets.STONE);
        var block = Registry.register(BuiltInRegistries.BLOCK, key, SLOPED.contains(id) || SLOPED.contains(id.replace("_mezzo", "")) ? half ? new HalfPaving(properties) : new Paving(properties) : half ? new SlabBlock(properties) : id.equals("copertura_di_vetro") ? new net.minecraft.world.level.block.TransparentBlock(properties) {} : new Block(properties));
        var item = ResourceKey.create(Registries.ITEM, Napuli.id(id));
        Registry.register(BuiltInRegistries.ITEM, item, new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
        return block;
    }

    static BlockState half(BlockState full) { return HALF.get(full.getBlock()).defaultBlockState(); }
    private static final Set<Block> STREET = Set.of(ASPHALT.getBlock(), STRIPE.getBlock(), BASOLI.getBlock(),
            SIDEWALK.getBlock(), SETTS.getBlock(), PLAZA.getBlock(), half(ASPHALT).getBlock(), half(STRIPE).getBlock(),
            half(BASOLI).getBlock(), half(SIDEWALK).getBlock(), half(SETTS).getBlock(), half(PLAZA).getBlock());
    static boolean street(BlockState state) { return STREET.contains(state.getBlock()); }
    static boolean pavingStep(BlockState state) {
        return state.getBlock() instanceof HalfPaving && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM;
    }
    static void register() {}
}
