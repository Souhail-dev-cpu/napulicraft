package dev.napuli.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.napuli.Phones;
import dev.napuli.client.PhonePhoto;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class PhoneCameraMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow public abstract Vec3 position();
    @Shadow public abstract Quaternionf rotation();
    @Shadow protected abstract void setPosition(Vec3 position);

    @ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/Options;getCameraType()Lnet/minecraft/client/CameraType;"))
    private CameraType napuli$useHandsetPerspective(CameraType original) {
        return PhonePhoto.active(minecraft) != null ? CameraType.FIRST_PERSON : original;
    }

    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void napuli$positionHandset(float partialTick, CallbackInfo ci) {
        if (PhonePhoto.active(minecraft) == null) return;
        var player = minecraft.player;
        boolean rightHand = player.getMainArm() == HumanoidArm.RIGHT;
        if (Phones.model(player.getMainHandItem()) == null && Phones.model(player.getOffhandItem()) != null) rightHand = !rightHand;

        var offset = new Vector3f(rightHand ? 0.18f : -0.18f, -0.23f, -0.36f).rotate(rotation());
        Vec3 eye = position();
        Vec3 lens = eye.add(offset.x, offset.y, offset.z);
        var hit = minecraft.level.clip(new ClipContext(eye, lens, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.MISS) {
            double safeDistance = Math.max(0, eye.distanceTo(hit.getLocation()) - 0.1);
            lens = eye.add(lens.subtract(eye).normalize().scale(safeDistance));
        }
        setPosition(lens);
    }

    @ModifyExpressionValue(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;calculateFov(F)F"))
    private float napuli$useLensFov(float original) {
        if (PhonePhoto.active(minecraft) == null) return original;
        var window = minecraft.getWindow();
        return PhonePhoto.lensFov(window.getWidth(), window.getHeight());
    }
}
