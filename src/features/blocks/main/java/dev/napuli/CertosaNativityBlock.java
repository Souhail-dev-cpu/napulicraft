package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CertosaNativityBlock extends Block {
    private static final String ID="presepe_certosa";
    private static final VoxelShape SHAPE=Block.box(1,0,1,15,13,15);
    static final Block BLOCK=Registry.register(BuiltInRegistries.BLOCK,Napuli.id(ID),new CertosaNativityBlock(
            BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK,Napuli.id(ID)))
                    .sound(BlockSoundSets.WOOD).strength(1.1F).noOcclusion()));

    static void register(){
        var key=ResourceKey.create(Registries.ITEM,Napuli.id(ID));
        Registry.register(BuiltInRegistries.ITEM,key,new BlockItem(BLOCK,new Item.Properties().setId(key).useBlockDescriptionPrefix()));
    }

    private CertosaNativityBlock(Properties properties){super(properties);}

    @Override
    protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){return SHAPE;}

    @Override
    protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(player instanceof ServerPlayer visitor)NapoliNotice.show(visitor,Component.translatable("napuli.certosa.presepe"));
        return InteractionResult.SUCCESS;
    }
}
