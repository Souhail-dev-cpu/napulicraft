package dev.napuli.client.mixin;

import dev.napuli.client.PhysiqueClient;
import dev.napuli.client.SportActionClient;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Football shirts and helmets are drawn with a model of their own: give it the pose of the resident who wears them. */
@Mixin(HumanoidModel.class)
abstract class SportArmorModelMixin {
    @Inject(method = "createMesh", at = @At("RETURN"))
    private static void napuli$belly(CubeDeformation size, float down, CallbackInfoReturnable<MeshDefinition> made) { PhysiqueClient.belly(made.getReturnValue(), PhysiqueClient.BELLY, 20, size); }
    /** the chest piece is cut out of the whole figure and loses the belly on the way */
    @Inject(method = "createArmorMeshSet(Ljava/util/function/Function;Ljava/util/Map;Lnet/minecraft/client/model/geom/builders/CubeDeformation;Lnet/minecraft/client/model/geom/builders/CubeDeformation;)Lnet/minecraft/client/renderer/entity/ArmorModelSet;", at = @At("RETURN"))
    private static void napuli$shirt(Function<CubeDeformation, MeshDefinition> figure, Map<?, ?> parts, CubeDeformation inner, CubeDeformation outer, CallbackInfoReturnable<ArmorModelSet<MeshDefinition>> made) { PhysiqueClient.belly(made.getReturnValue().chest(), PhysiqueClient.BELLY, 20, outer); }
    @Inject(method = "<init>(Lnet/minecraft/client/model/geom/ModelPart;Ljava/util/function/Function;)V", at = @At("TAIL"))
    private void napuli$hide(ModelPart root, Function<?, ?> type, CallbackInfo callback) { PhysiqueClient.flat((HumanoidModel<?>) (Object) this); }
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void napuli$dress(HumanoidRenderState state, CallbackInfo callback) { PhysiqueClient.flat((HumanoidModel<?>) (Object) this); SportActionClient.dress((HumanoidModel<?>) (Object) this, state); }
}
