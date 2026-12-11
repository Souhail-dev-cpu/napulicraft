package dev.napuli.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.napuli.VicoliItems;
import dev.napuli.client.VicoliUsePose;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
abstract class VicoliHandsRendererMixin {
    @Shadow
    private void submitPlayerArm(PoseStack pose, SubmitNodeCollector collector, int light, float height, float swing,
                                 InteractionHand hand, HumanoidArm arm, PlayerRenderState player) { throw new AssertionError(); }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void napuli$poseSupply(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
                                   float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack,
                                   float height, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo callback) {
        var avatar = player.avatarRenderState;
        if (hands.isScoping || avatar == null || !avatar.isUsingItem) return;
        boolean main = avatar.useItemHand == InteractionHand.MAIN_HAND;
        var useStack = main ? hands.mainHandItem : hands.offHandItem;
        var form = VicoliItems.form(useStack);
        if (form == null) return;
        boolean active = hand == avatar.useItemHand;
        if (!active && !form.usesBothArms()) return;
        callback.cancel();
        var arm = hand == InteractionHand.MAIN_HAND ? avatar.mainArm : avatar.mainArm.getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float elapsed = form.ticks() - hands.useItemRemainingTicks + partialTick;
        float amount = VicoliUsePose.amount(form, elapsed);
        float wrist = VicoliUsePose.wristMotion(form, elapsed);
        var gesture = VicoliUsePose.gesture(form);
        pose.pushPose();
        pose.translate(side * ((active ? gesture.x() - .56f : -.37f) * amount + (active ? .046f * wrist : 0)),
                (active ? gesture.y() + .53f : .24f) * amount, -.12f * amount);
        if (!avatar.isInvisible) submitPlayerArm(pose, collector, light, 0, 0, hand, arm, player);
        pose.popPose();
        if (!active) return;
        pose.pushPose();
        pose.translate(side * (Mth.lerp(amount, .56f, gesture.x()) + .046f * wrist),
                Mth.lerp(amount, -.52f - .6f * height, gesture.y()), Mth.lerp(amount, -.72f, gesture.z()));
        pose.rotateDegrees(Axis.YP, side * Mth.lerp(amount, 45, gesture.yaw()));
        pose.rotateDegrees(Axis.XP, gesture.pitch() * amount + 7 * wrist);
        pose.rotateDegrees(Axis.ZP, side * gesture.roll() * amount);
        float scale = switch (form) {
            case SMOKE -> .39f;
            case TABLET, BUCCAL -> .82f;
            default -> .58f;
        };
        pose.scale(scale, scale, scale);
        var model = main ? hands.mainHandRenderState : hands.offHandRenderState;
        model.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
