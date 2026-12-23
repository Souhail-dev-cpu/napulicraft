package dev.napuli.client.mixin;

import dev.napuli.client.DuelClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During a match the mouse buttons are blows: nothing is used, nothing is mined. */
@Mixin(Minecraft.class)
abstract class DuelHandsMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void napuli$noUse(CallbackInfo callback) { if (DuelClient.fighting() || dev.napuli.client.NetClient.playing()) callback.cancel(); }
    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void napuli$noMining(boolean down, CallbackInfo callback) { if (DuelClient.fighting() || dev.napuli.client.NetClient.playing()) callback.cancel(); }
}
