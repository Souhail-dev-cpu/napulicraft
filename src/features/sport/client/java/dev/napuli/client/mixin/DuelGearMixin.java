package dev.napuli.client.mixin;

import dev.napuli.client.DuelClient;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidMobRenderer.class)
abstract class DuelGearMixin {
    @Inject(method = "extractHumanoidRenderState", at = @At("TAIL"))
    private static void napuli$gear(LivingEntity entity, HumanoidRenderState state, float partial, ItemModelResolver items, CallbackInfo callback) { DuelClient.dress(entity, state); }
}
