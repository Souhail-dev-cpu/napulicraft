package dev.napuli.client.mixin;

import dev.napuli.VicoliItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItems.class)
abstract class VicoliHandItemMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void napuli$extractSupply(LocalPlayer player, float partialTick, FirstPersonHandsAndItemsRenderState state, CallbackInfo callback) {
        if (!player.isUsingItem()) return;
        var stack = player.getUseItem();
        var form = VicoliItems.form(stack);
        if (form == null) return;
        boolean main = player.getUsedItemHand() == InteractionHand.MAIN_HAND;
        if (main) state.mainHandItem = stack;
        else state.offHandItem = stack;
        if (form.usesBothArms()) state.handRenderSelection = FirstPersonHandsAndItemsRenderState.HandRenderSelection.RENDER_BOTH_HANDS;
        boolean right = main == (player.getMainArm() == HumanoidArm.RIGHT);
        var model = main ? state.mainHandRenderState : state.offHandRenderState;
        var display = right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        model.clear();
        Minecraft.getInstance().getItemModelResolver().updateForLiving(model, VicoliItems.handModel(stack, form), display, player);
    }
}
