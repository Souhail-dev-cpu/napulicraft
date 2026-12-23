package dev.napuli.client.mixin;

import dev.napuli.client.SportActionClient;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Football shirts and helmets are drawn with a model of their own: give it the pose of the resident who wears them. */
@Mixin(HumanoidModel.class)
abstract class SportArmorModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void napuli$dress(HumanoidRenderState state, CallbackInfo callback) { SportActionClient.dress((HumanoidModel<?>) (Object) this, state); }
}
