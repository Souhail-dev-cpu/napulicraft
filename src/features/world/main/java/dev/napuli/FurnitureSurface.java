package dev.napuli;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Heights in model pixels. Resolve from the neighbour so old chunks need no rewrite. */
final class FurnitureSurface {
    private static final Set<String> ITEMS = Set.of("kit_tavola", "kit_scrivania", "computer_scrivania",
            "lampada_da_tavolo", "fiori_in_vaso", "pianta_in_vaso", "tabernacolo", "candelabro",
            "svuotatasche", "utensili_cucina", "microonde", "tostapane", "bollitore", "kit_bagno");

    static boolean accessory(String name) { return ITEMS.contains(name); }

    static String name(Block block) {
        var id = BuiltInRegistries.BLOCK.getKey(block);
        return id != null && id.getNamespace().equals("napuli") ? id.getPath() : "";
    }

    static double offset(BlockGetter level, BlockPos pos) {
        double top = switch (name(level.getBlockState(pos.below()).getBlock())) {
            case "tavolo" -> 12.6;
            case "scrivania" -> 12;
            case "banco_scuola" -> 11.8;
            case "comodino" -> 10;
            case "tavolino" -> 8.5;
            case "bancone", "bancone_vetrina" -> 15.4;
            case "altare" -> 15.2;
            case "banco_lavoro" -> 14;
            default -> 16;
        };
        return (top - 16) / 16;
    }

    static VoxelShape align(Block block, VoxelShape shape, BlockGetter level, BlockPos pos) {
        if (!accessory(name(block))) return shape;
        double dy = offset(level, pos);
        return dy == 0 ? shape : shape.move(0, dy, 0);
    }
}
