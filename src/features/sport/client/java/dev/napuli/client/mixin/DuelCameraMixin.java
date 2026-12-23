package dev.napuli.client.mixin;

import dev.napuli.client.DuelClient;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class DuelCameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "alignWithEntity", at = @At("HEAD"))
    private void napuli$lock(float partial, CallbackInfo callback) { DuelClient.aim(partial); }
    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void napuli$shoulder(float partial, CallbackInfo callback) {
        if (!detached || !DuelClient.locked()) return;
        DuelClient.follow(partial);
        setRotation(DuelClient.viewYaw(), DuelClient.viewPitch());
        setPosition(DuelClient.eye());
    }
}
