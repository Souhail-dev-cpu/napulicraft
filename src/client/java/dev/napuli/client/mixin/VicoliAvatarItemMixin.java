package dev.napuli.client.mixin;

import dev.napuli.VicoliItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class VicoliAvatarItemMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void napuli$extractSupply(Avatar avatar, AvatarRenderState state, float partialTick, CallbackInfo callback) {
        if (!avatar.isUsingItem()) return;
        var stack = avatar.getUseItem();
        var form = VicoliItems.form(stack);
        if (form == null) return;
        boolean right = (avatar.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND) == (avatar.getMainArm() == HumanoidArm.RIGHT);
        var model = right ? state.rightHandItemState : state.leftHandItemState;
        var display = right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        model.clear();
        Minecraft.getInstance().getItemModelResolver().updateForLiving(model, VicoliItems.handModel(stack, form), display, avatar);
        if (form.usesBothArms()) (right ? state.leftHandItemState : state.rightHandItemState).clear();
    }
}
