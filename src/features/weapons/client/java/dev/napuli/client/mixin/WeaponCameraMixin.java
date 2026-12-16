package dev.napuli.client.mixin;

import dev.napuli.client.WeaponClient;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Camera.class)
abstract class WeaponCameraMixin {
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void napuli$aimFov(float partialTick, CallbackInfoReturnable<Float> callback) {
        callback.setReturnValue(WeaponClient.zoom(callback.getReturnValueF(), partialTick));
    }
}
