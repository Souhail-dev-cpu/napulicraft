package dev.napuli.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.client.SportActionClient;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class SportPlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void napuli$sport(AvatarRenderState state, CallbackInfo callback) {
        // sleeves, trousers and jacket hang on their limb and follow it by themselves
        SportActionClient.wearing((PlayerModel) (Object) this, state.id, SportActionClient.pose((PlayerModel) (Object) this, state.id, state.ageInTicks));
    }
    /** what is in the hand follows the forearm */
    @Inject(method = "translateToHand(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("TAIL"))
    private void napuli$forearm(AvatarRenderState state, HumanoidArm arm, PoseStack stack, CallbackInfo callback) {
        var bend = (SportActionClient.Bend) (Object) ((PlayerModel) (Object) this).getArm(arm);
        if (bend.napuli$angle() == 0) return;
        stack.translate(0, bend.napuli$joint() / 16, 0);
        stack.rotate(new Quaternionf().rotationX(bend.napuli$angle()));
        stack.translate(0, -bend.napuli$joint() / 16, 0);
    }
}
