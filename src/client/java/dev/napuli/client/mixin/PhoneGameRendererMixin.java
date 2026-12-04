package dev.napuli.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.WrapWithCondition;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.client.PhonePhoto;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class PhoneGameRendererMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private RenderTarget mainRenderTarget;
    @Unique private PhonePhoto napuli$photo;

    @Inject(method = "extract", at = @At("HEAD"))
    private void napuli$selectLens(DeltaTracker tracker, boolean renderLevel, CallbackInfo ci) {
        napuli$photo = renderLevel ? PhonePhoto.active(minecraft) : null;
    }

    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/GameRenderer;shouldRenderBlockOutline()Z"))
    private boolean napuli$hideTargetOutline(boolean original) {
        return napuli$photo == null && original;
    }

    @WrapWithCondition(method = "renderLevel", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"))
    private boolean napuli$hideHeldItems(GameRenderer renderer, CameraRenderState camera, PlayerRenderState player,
                                         OptionsRenderState options, boolean postEffects) {
        return napuli$photo == null;
    }

    @WrapWithCondition(method = "renderLevel", require = 2, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V"),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobHurt(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V")
    })
    private boolean napuli$steadyLens(GameRenderer renderer, CameraRenderState camera, PoseStack pose) {
        return napuli$photo == null;
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER, target =
            "Lnet/minecraft/client/renderer/GameRenderer;applyPostEffects()V"))
    private void napuli$readWorldBeforeGui(CallbackInfo ci) {
        if (napuli$photo != null) napuli$photo.copyWorldFrame(minecraft, mainRenderTarget);
    }
}
