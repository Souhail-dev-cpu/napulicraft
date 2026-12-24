package dev.napuli;

import java.util.HashSet;
import java.util.List;
import net.fabricmc.fabric.api.client.creativetab.v1.FabricCreativeModeInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Opt-in creative inventory check in the photo tour's disposable world. */
final class CityBlockTabTest {
    private CityBlockTabTest() {}

    static List<ItemStack> open(Minecraft mc) {
        var screen = new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true);
        mc.gui.setScreen(screen);
        var tabs = (FabricCreativeModeInventoryScreen) screen;
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.getValue(CityBlockTab.ID);
        tabs.switchToPage(tabs.getPage(tab));
        tabs.setSelectedTab(tab);
        if (tabs.getSelectedTab() != tab || !screen.getMenu().canScroll()) throw new IllegalStateException("Missing blocks tab");
        var entries = screen.getMenu().items.stream().map(ItemStack::copy).toList();
        var missing = new HashSet<Block>();
        for (var block : BuiltInRegistries.BLOCK) {
            if (BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Napuli.MOD_ID)) missing.add(block);
        }
        int count = missing.size();
        for (var stack : entries) {
            if (!(stack.getItem() instanceof BlockItem item) || !BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Napuli.MOD_ID))
                throw new IllegalStateException("Unexpected creative entry " + stack);
            if (!missing.remove(item.getBlock()) && item.getBlock() != RealFacadeBlock.BLOCK)
                throw new IllegalStateException("Duplicate block " + stack);
            if (stack.getHoverName().getString().startsWith("block.napuli.")) throw new IllegalStateException("Missing name " + stack);
        }
        if (!missing.isEmpty() || entries.size() != count + 1) throw new IllegalStateException("Incomplete city palette " + missing);
        Napuli.LOGGER.info("[REALTEST] {} blocks, {} creative entries on page {}", count, entries.size(), tabs.getCurrentPage() + 1);
        return entries;
    }

    static void place(ServerPlayer player, List<ItemStack> entries) {
        var city = player.level();
        var base = player.blockPosition().atY(city.getMaxY() - 8);
        var expected = List.of(RealFacadeBlock.WALL, RealFacadeBlock.WINDOW, NapoliShower.tray(), NapoliShower.column());
        int placed = 0;
        for (var stack : entries) {
            var item = (BlockItem) stack.getItem();
            if (expected.stream().noneMatch(s -> s.is(item.getBlock()))) continue;
            var at = base.east(placed);
            city.setBlock(at.below(), Blocks.STONE.defaultBlockState(), 2);
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
            item.place(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit));
            if (city.getBlockState(at) != expected.get(placed++)) throw new IllegalStateException("Incorrect placement " + stack);
        }
        if (placed != expected.size()) throw new IllegalStateException("Missing wall, window or shower");
        Napuli.LOGGER.info("[REALTEST] ALL PASSED: creative blocks and placement");
    }
}
