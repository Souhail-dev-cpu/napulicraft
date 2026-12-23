package dev.napuli.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.napuli.client.PhysiqueClient;
import dev.napuli.client.SportActionClient;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerModel.class)
abstract class SportPlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"))
    private void napuli$sport(AvatarRenderState state, CallbackInfo callback) {
        // sleeves, trousers and jacket hang on their limb and follow it by themselves
        boolean posed = SportActionClient.pose((PlayerModel) (Object) this, state.id, state.ageInTicks), shaped = PhysiqueClient.shape((PlayerModel) (Object) this, state);
        SportActionClient.wearing((PlayerModel) (Object) this, state.id, posed || shaped);
        dev.napuli.client.ReclineClient.pose((PlayerModel) (Object) this, state.id);
        dev.napuli.client.BiciClient.pose((PlayerModel) (Object) this, state.id, state.ageInTicks);
    }
    @Inject(method = "createMesh", at = @At("RETURN"))
    private static void napuli$jacket(CubeDeformation size, boolean slim, CallbackInfoReturnable<MeshDefinition> made) { PhysiqueClient.belly(made.getReturnValue(), PhysiqueClient.JACKET, 36, size.extend(.25f)); }
    /** what is in the hand follows the forearm */
    @Inject(method = "translateToHand(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("TAIL"))
    private void napuli$forearm(AvatarRenderState state, HumanoidArm arm, PoseStack stack, CallbackInfo callback) {
        var limb = ((PlayerModel) (Object) this).getArm(arm); var bend = (SportActionClient.Bend) (Object) limb;
        // a thick arm does not hold a thick sandwich
        if (limb.xScale != 1 || limb.yScale != 1 || limb.zScale != 1) stack.scale(1 / limb.xScale, 1, 1 / limb.zScale);
        if (bend.napuli$angle() == 0) return;
        stack.translate(0, bend.napuli$joint() / 16, 0);
        stack.rotate(new Quaternionf().rotationX(bend.napuli$angle()));
        stack.translate(0, -bend.napuli$joint() / 16, 0);
    }
}
