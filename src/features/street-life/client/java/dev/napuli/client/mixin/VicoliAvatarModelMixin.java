package dev.napuli.client.mixin;

import dev.napuli.client.VicoliUsePose;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class VicoliAvatarModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void napuli$poseSupply(AvatarRenderState state, CallbackInfo callback) {
        VicoliUsePose.pose((PlayerModel) (Object) this, state);
        dev.napuli.client.GameTableRenderer.pose((PlayerModel) (Object) this, state);
        dev.napuli.client.SlopeFeet.settle((PlayerModel) (Object) this, state);
    }
}
