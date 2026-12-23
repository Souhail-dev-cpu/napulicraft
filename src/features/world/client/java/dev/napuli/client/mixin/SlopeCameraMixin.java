package dev.napuli.client.mixin;

import dev.napuli.RealSlope;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Going down a hill the ground behind the shoulders is higher than the eyes: the camera stays above it. */
@Mixin(Camera.class)
abstract class SlopeCameraMixin {
    @Shadow private boolean detached;
    @Shadow private Vec3 position;
    @Shadow private Entity entity;
    @Shadow protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("RETURN"))
    private void napuli$aboveGround(float partialTick, CallbackInfo ci) {
        if (!detached || entity == null || !RealSlope.here(entity.level())) return;
        double h = RealSlope.height(position.x, position.z) + .45;
        double y = h > position.y && h - position.y < 2.5 ? h : position.y;
        for (int i = 0; i < 6; i++, y += .25) if (!napuli$buried(y)) { if (y != position.y) setPosition(new Vec3(position.x, y, position.z)); return; }
    }
    /** is a corner of the picture inside a whole block? */
    private boolean napuli$buried(double y) {
        var level = entity.level(); for (int i = 0; i < 8; i++) { var at = BlockPos.containing(position.x + ((i & 1) - .5) * .4, y + ((i >> 1 & 1) - .5) * .4, position.z + ((i >> 2) - .5) * .4); if (level.getBlockState(at).isCollisionShapeFullBlock(level, at)) return true; }
        return false;
    }
}
