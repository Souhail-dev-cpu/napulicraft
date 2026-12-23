package dev.napuli.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.client.AspettoClient;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tan and tattoos also on the arm seen in first person. */
@Mixin(AvatarRenderer.class)
abstract class AspettoHandMixin {
    @Inject(method = "submitHand", at = @At("TAIL"))
    private void napuli$mark(PoseStack pose, SubmitNodeCollector out, int light, Identifier skin, ModelPart arm, boolean sleeve, CallbackInfo info) { var t = AspettoClient.hand(); if (t != null) out.order(1).submitModelPart(arm, pose, RenderTypes.entityTranslucent(t), light, OverlayTexture.NO_OVERLAY, null); }
}
