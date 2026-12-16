package dev.napuli.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.napuli.PistolaItem;
import dev.napuli.client.WeaponClient;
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
abstract class WeaponHandsMixin {
    @Shadow
    private void submitPlayerArm(PoseStack pose, SubmitNodeCollector collector, int light, float height, float swing,
                                 InteractionHand hand, HumanoidArm arm, PlayerRenderState player) { throw new AssertionError(); }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void napuli$weaponPose(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
                                  float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack,
                                  float height, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo callback) {
        var avatar = player.avatarRenderState;
        if (hands.isScoping || avatar == null || avatar.isUsingItem || !(stack.getItem() instanceof PistolaItem firearm)) return;
        callback.cancel();

        var profile = firearm.profile();
        boolean main = hand == InteractionHand.MAIN_HAND;
        var arm = main ? avatar.mainArm : avatar.mainArm.getOpposite();
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float aim = WeaponClient.aim(hand, profile, partialTick);
        float recoil = WeaponClient.recoil(hand, profile, partialTick);
        float reload = WeaponClient.reload(hand, profile, partialTick);
        float lift = phase(reload, 0, .24f) * (1 - phase(reload, .69f, 1));
        float settle = phase(reload, .68f, .8f) * (1 - phase(reload, .8f, .98f));
        float roll = switch (profile) {
            case PISTOL -> -22;
            case REVOLVER -> 37;
            case CARBINE -> -16;
        };
        float tilt = switch (profile) {
            case PISTOL -> 21;
            case REVOLVER -> 12;
            case CARBINE -> 29;
        };
        float aimedX = switch (profile) {
            case PISTOL, REVOLVER -> -.08f;
            case CARBINE -> -.075f;
        };
        float aimedY = switch (profile) {
            case PISTOL -> -.39f;
            case REVOLVER -> -.37f;
            case CARBINE -> -.32f;
        };

        if (!avatar.isInvisible) {
            pose.pushPose();
            pose.translate(side * (-.45f * aim - .09f * lift), .12f * aim - .16f * lift, .13f * recoil);
            submitPlayerArm(pose, collector, light, height, 0, hand, arm, player);
            pose.popPose();
            var otherStack = main ? hands.offHandItem : hands.mainHandItem;
            if (otherStack.isEmpty() && (lift > .05f || aim > .55f)) {
                pose.pushPose();
                pose.translate(side * (.32f * aim + .40f * lift), .01f + .06f * aim + .13f * settle, -.08f * lift);
                pose.rotateDegrees(Axis.XP, -9 * lift);
                submitPlayerArm(pose, collector, light, 0, 0,
                        main ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, arm.getOpposite(), player);
                pose.popPose();
            }
        }

        pose.pushPose();
        pose.translate(side * (Mth.lerp(aim, .56f, aimedX) - .12f * lift),
                Mth.lerp(aim, -.52f - .6f * height, aimedY) - .22f * lift + .06f * settle,
                Mth.lerp(aim, -.72f, -.65f) + .17f * recoil + .09f * lift);
        pose.rotateDegrees(Axis.YP, side * (13 * (1 - aim) + (profile == PistolaItem.Profile.REVOLVER ? 29 : 14) * lift));
        pose.rotateDegrees(Axis.XP, 15 * recoil - tilt * lift + 9 * settle);
        pose.rotateDegrees(Axis.ZP, side * (roll * lift + 3 * recoil));
        var model = main ? hands.mainHandRenderState : hands.offHandRenderState;
        model.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }

    private static float phase(float at, float start, float end) {
        float amount = Math.clamp((at - start) / (end - start), 0, 1);
        return amount * amount * (3 - 2 * amount);
    }
}
