package dev.napuli;

import java.util.LinkedHashSet;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;

/** Building materials first, then street furniture and the rest of the mod's placeable blocks. */
final class CityBlockTab {
    static final Identifier ID = Napuli.id("blocchi");

    private CityBlockTab() {}

    static void register() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, ID, FabricCreativeModeTab.builder()
                .title(Component.translatable("itemGroup.napuli.blocchi"))
                .icon(() -> new ItemStack(CityMaterials.MAJOLICA))
                .displayItems((params, out) -> display(out))
                .build());
    }

    private static void display(CreativeModeTab.Output out) {
        // Resolve after registration, including features initialised after the tab itself.
        var blocks = new LinkedHashSet<Block>();
        blocks.add(RealFacadeBlock.BLOCK);
        blocks.addAll(CityMaterials.ALL);
        blocks.add(RealGround.COLUMN);
        blocks.add(RealGround.DOME);
        blocks.add(RealGround.GLASSROOF);
        blocks.add(RealDecor.get("scala_di_marmo").getBlock());
        blocks.addAll(RealGround.COVERS.keySet());
        blocks.addAll(StreetFurniture.BLOCKS.values());
        for (var block : BuiltInRegistries.BLOCK) {
            if (BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Napuli.MOD_ID)) blocks.add(block);
        }
        for (var block : blocks) {
            if (!(block.asItem() instanceof BlockItem item)) continue;
            out.accept(item);
            if (block == RealFacadeBlock.BLOCK) {
                // The window shares the wall's block ID. VARCO is an empty passage.
                var window = new ItemStack(item);
                window.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(RealFacadeBlock.KIND, RealFacadeBlock.Kind.FINESTRA));
                window.set(DataComponents.ITEM_NAME, Component.translatable("block.napuli.facciata_finestra"));
                window.set(DataComponents.ITEM_MODEL, Napuli.id("copertura_di_vetro"));
                out.accept(window);
            }
        }
    }
}
