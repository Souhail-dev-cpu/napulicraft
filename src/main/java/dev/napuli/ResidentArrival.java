package dev.napuli;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** When a first or an offscreen arrival needs an entity, introduce it outside the player's view. */
final class ResidentArrival {
    static boolean unobserved(ServerLevel city, BlockPos pos) {
        var target = Vec3.atBottomCenterOf(pos).add(0, 1, 0);
        for (var player : city.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            var eye = player.getEyePosition();
            var offset = target.subtract(eye);
            double distance = offset.lengthSqr();
            if (distance < 12*12) return false;
            if (distance > 72*72 || player.getLookAngle().dot(offset.normalize()) < .35) continue;
            if (city.clip(new ClipContext(eye, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                    .getType() == HitResult.Type.MISS) return false;
        }
        return true;
    }

    private ResidentArrival() {}
}
