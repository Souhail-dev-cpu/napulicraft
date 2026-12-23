package dev.napuli.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.napuli.client.GameView;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class GameCameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void napuli$gameView(float partialTick, CallbackInfo ci) {
        if (!GameView.active()) return;
        setRotation(GameView.yaw(), GameView.pitch());
        setPosition(GameView.position());
        detached = GameView.showBody();
    }
    @ModifyExpressionValue(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;calculateFov(F)F"))
    private float napuli$gameFov(float original) { return GameView.active() ? GameView.fov() : original; }
}
