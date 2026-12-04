package dev.napuli.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.napuli.client.VicoliInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Minecraft.class)
abstract class VicoliUseMixin {
    @WrapWithCondition(method = "handleKeybinds", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;releaseUsingItem(Lnet/minecraft/world/entity/player/Player;)V"))
    private boolean napuli$releaseManualUse(MultiPlayerGameMode gameMode, Player player) {
        return !VicoliInventoryScreen.holdMenuUse(player);
    }
}
