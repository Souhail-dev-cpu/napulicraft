package dev.napuli;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** A printed copy: it opens on the edition of the day it was bought. Without one (creative menu) it is today's Golfo. */
final class NewspaperItem extends Item {
    NewspaperItem(Properties properties) { super(properties); }
    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer reader) {
            var stack = reader.getItemInHand(hand);
            var printed = CityPress.read(stack);
            if (printed.isPresent()) {
                if (ServerPlayNetworking.canSend(reader, CityPress.TYPE)) ServerPlayNetworking.send(reader, printed.get());
            } else CityPress.open(reader, 0);
            level.playSound(null, reader.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, .8f, .95f);
        }
        return InteractionResult.SUCCESS;
    }
}
