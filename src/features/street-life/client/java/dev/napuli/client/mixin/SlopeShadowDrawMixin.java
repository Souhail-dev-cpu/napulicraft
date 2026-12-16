package dev.napuli.client.mixin;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.napuli.client.SlopeTile;
import net.minecraft.client.renderer.feature.ShadowFeatureRenderer;
import net.minecraft.util.ARGB;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShadowFeatureRenderer.class)
abstract class SlopeShadowDrawMixin {
    @Shadow private static void shadowVertex(Matrix4fc pose, VertexConsumer buffer, int color, float x, float y, float z, float u, float v) { throw new AssertionError(); }

    @Inject(method = "prepare", at = @At("HEAD"), cancellable = true)
    private void napuli$bent(ShadowFeatureRenderer.Submit submit, VertexConsumer builder, CallbackInfo callback) {
        if (submit.pieces().isEmpty() || !(submit.pieces().getFirst().shapeBelow() instanceof SlopeTile)) return;
        for (var piece : submit.pieces()) {
            var t = (SlopeTile) piece.shapeBelow();
            float x0 = piece.relativeX(), x1 = x0 + t.side, z0 = piece.relativeZ(), z1 = z0 + t.side, y = piece.relativeY(), k = -.5f / submit.radius();
            int color = ARGB.white(piece.alpha());
            shadowVertex(submit.pose(), builder, color, x0, y + t.nw, z0, x0 * k + .5f, z0 * k + .5f);
            shadowVertex(submit.pose(), builder, color, x0, y + t.sw, z1, x0 * k + .5f, z1 * k + .5f);
            shadowVertex(submit.pose(), builder, color, x1, y + t.se, z1, x1 * k + .5f, z1 * k + .5f);
            shadowVertex(submit.pose(), builder, color, x1, y + t.ne, z0, x1 * k + .5f, z0 * k + .5f);
        }
        callback.cancel();
    }
}
