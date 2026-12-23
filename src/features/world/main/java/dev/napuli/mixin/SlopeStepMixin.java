package dev.napuli.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.napuli.RealSlope;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Going down a steep slope the feet graze the corner of the earth beside them: it is the ground itself, not a wall, and nobody is sent back for it. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class SlopeStepMixin {
    @ModifyReturnValue(method = "isEntityCollidingWithAnythingNew", at = @At("RETURN"))
    private boolean napuli$corner(boolean hit, @Local(argsOnly = true) Entity entity, @Local(argsOnly = true, ordinal = 0) double x, @Local(argsOnly = true, ordinal = 1) double y, @Local(argsOnly = true, ordinal = 2) double z) { return hit && !RealSlope.onlyGround(entity, x, y, z); }
}
