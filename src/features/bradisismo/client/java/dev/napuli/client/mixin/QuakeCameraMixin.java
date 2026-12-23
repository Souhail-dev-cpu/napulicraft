package dev.napuli.client.mixin;

import dev.napuli.client.BradisismoClient;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** last of the camera's rules: whatever it looks at, it trembles */
@Mixin(value = Camera.class, priority = 1500)
abstract class QuakeCameraMixin {
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow public abstract Vec3 position();
    @Shadow public abstract float yRot();
    @Shadow public abstract float xRot();

    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void napuli$quake(float partialTick, CallbackInfo ci) {
        var o = BradisismoClient.offset(partialTick); if (o == null) return;
        setRotation(yRot() + o[0], xRot() + o[1]); setPosition(position().add(o[2], o[3], o[4]));
    }
}
