package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;

final class NapoliEmploymentMap {
    private NapoliEmploymentMap() {}

    static void sign(ServerLevel level, BlockPos pos, String... lines) {
        put(level, pos, Blocks.OAK_SIGN);
        text(level, pos, lines);
    }

    static void text(ServerLevel level, BlockPos pos, String[] lines) {
        if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) return;
        var text = SignText.EMPTY.asMutable();
        for (int i = 0; i < lines.length; i++) text.setLine(i, Component.literal(lines[i]));
        sign.setText(text.asImmutable(), SignTextSlot.FRONT);
        sign.setText(text.asImmutable(), SignTextSlot.BACK);
        sign.setChanged();
    }

    private static void put(ServerLevel level, BlockPos p, Block block) {
        level.setBlock(p, block.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
