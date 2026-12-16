package dev.napuli.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.napuli.RealSlope;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Who walks on a slope stands a little inside the block that carries it: no reason to jump out of it. */
@Mixin(MoveControl.class)
abstract class SlopeWalkMixin {
    @Shadow @Final protected Mob mob;
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/shapes/VoxelShape;isEmpty()Z"))
    private boolean napuli$noHop(boolean empty) { return empty || RealSlope.grounded(mob); }
}
