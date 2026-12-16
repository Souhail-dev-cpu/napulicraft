package dev.napuli.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.napuli.RealSlope;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Feet and wheels follow the slope of the streets of the 1:1 city instead of climbing its half steps. */
@Mixin(Entity.class)
abstract class SlopeMoveMixin {
    @ModifyReturnValue(method = "collide(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;", at = @At("RETURN"))
    private Vec3 napuli$follow(Vec3 got, @Local(argsOnly = true) Vec3 want) { return RealSlope.follow((Entity) (Object) this, want, got); }
}
