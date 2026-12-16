package dev.napuli;

import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Road signs, stops, lamps, bins, benches... modelled in Blockbench (tools/real-map/street_furniture.js). */
public final class StreetFurniture {
    private StreetFurniture() {}

    static final Map<String, Block> BLOCKS = new LinkedHashMap<>();

    /** A piece that faces the street; the front of every model looks north. */
    static class Piece extends HorizontalDirectionalBlock {
        private final VoxelShape north, east;
        Piece(Properties properties, double[] box) {
            super(properties);
            north = Block.box(box[0], box[1], box[2], box[3], box[4], box[5]);
            east = Block.box(box[2], box[1], box[0], box[5], box[4], box[3]);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }
        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(FACING).getAxis() == Direction.Axis.Z ? north : east;
        }
    }

    /** Stops, metro totems and the marble street plates carry the real name. */
    static final class NamedPiece extends Piece implements EntityBlock {
        NamedPiece(Properties properties, double[] box) { super(properties, box); }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Name(pos, state); }
    }

    public static final class Name extends BlockEntity {
        private String text = "";
        public Name(BlockPos pos, BlockState state) { super(NAME, pos, state); }
        public String text() { return text; }
        public Name with(String value) { text = value; return this; }
        @Override protected void loadAdditional(ValueInput in) { super.loadAdditional(in); text = in.getStringOr("nome", ""); }
        @Override protected void saveAdditional(ValueOutput out) { super.saveAdditional(out); out.putString("nome", text); }
        @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
        @Override public CompoundTag getUpdateTag(HolderGetter.Provider registries) { return saveCustomOnly(registries); }
    }

    private static void piece(String id, int light, double... box) { add(id, light, false, box); }
    private static void named(String id, int light, double... box) { add(id, light, true, box); }
    private static void add(String id, int light, boolean named, double[] box) {
        var key = ResourceKey.create(Registries.BLOCK, Napuli.id(id));
        var properties = BlockBehaviour.Properties.of().setId(key).strength(1.2f, 6).sound(id.equals("targa_via") || id.equals("fontanella") ? BlockSoundSets.STONE : BlockSoundSets.METAL)
                .noOcclusion().lightLevel(state -> light);
        Block block = named ? new NamedPiece(properties, box) : new Piece(properties, box);
        Registry.register(BuiltInRegistries.BLOCK, key, block);
        var item = ResourceKey.create(Registries.ITEM, Napuli.id(id));
        Registry.register(BuiltInRegistries.ITEM, item, new BlockItem(block, new Item.Properties().setId(item).useBlockDescriptionPrefix()));
        BLOCKS.put(id, block);
    }

    static {
        piece("palo_segnale", 0, 7, 0, 7, 9, 16, 9);
        piece("palo_lampione", 0, 6.5, 0, 6.5, 9.5, 16, 9.5);
        for (var sign : new String[] {"segnale_stop", "segnale_precedenza", "segnale_divieto_accesso", "segnale_divieto_sosta", "segnale_senso_unico",
                "segnale_pedonale", "segnale_parcheggio", "segnale_taxi"}) piece(sign, 0, 2, 0, 5, 14, 16, 9);
        piece("semaforo", 7, 4, 0, 3, 12, 20, 10);
        named("palina", 0, 4, -16, 6, 12, 24, 10);
        named("pensilina", 9, -12, -16, 2, 28, 18, 15);
        named("insegna_metro", 12, 2, -16, 6, 14, 24, 10);
        piece("lampione", 15, 4, 0, 4, 12, 16, 12);
        piece("panchina", 0, -4, 0, 3, 20, 15, 14);
        piece("cestino", 0, 4, 0, 4, 12, 14, 12);
        piece("campana", 0, 0, 0, 0, 16, 24, 16);
        piece("cassonetto", 0, -3, 0, 1, 19, 20, 15);
        piece("cabina", 9, 1, 0, 1, 15, 32, 15);
        piece("buca_lettere", 0, 3, 0, 4, 13, 22, 12);
        piece("fontanella", 0, 4, 0, 4, 12, 19, 13);
        piece("idrante", 0, 5, 0, 5, 11, 13, 11);
        piece("dissuasore", 0, 5, 0, 5, 11, 14, 11);
        piece("croce_farmacia", 12, 1, 0, 6, 15, 16, 10);
        piece("statua", 0, 2, -16, 4, 14, 24, 12);
        named("statua_equestre", 0, 0, 0, 0, 16, 16, 16);   // drawn at twice the size by StreetNameRenderer
        named("targa_via", 0, -4, 3, 14, 20, 13, 16);
        named("insegna_negozio", 9, -15, 3, 14, 31, 14, 16);
    }
    public static final BlockEntityType<Name> NAME = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Napuli.id("nome_strada"),
            FabricBlockEntityTypeBuilder.create(Name::new, BLOCKS.values().stream().filter(NamedPiece.class::isInstance).toArray(Block[]::new)).build());

    static void register() {}

    static BlockState state(String id, int facing) {
        return BLOCKS.get(id).defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, RealNaplesGenerator.dir(facing));
    }
}
