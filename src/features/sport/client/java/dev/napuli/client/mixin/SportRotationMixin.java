package dev.napuli.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.client.SportActionClient;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class SportRotationMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("TAIL"))
    private void napuli$leap(LivingEntityRenderState state, PoseStack stack, float bodyRot, float scale, CallbackInfo callback) { dev.napuli.client.PhysiqueClient.rotate(state, stack); dev.napuli.client.ReclineClient.rotate(state, stack); SportActionClient.rotate(state, stack); }
}
