package dev.napuli.client.mixin;

import dev.napuli.RealSlope;
import dev.napuli.client.SlopeTile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Lightmap;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The shadow lies on the slope of the street, in small tiles each at its own height, instead of cutting through it. */
@Mixin(EntityRenderer.class)
abstract class SlopeShadowMixin<T extends Entity, S extends EntityRenderState> {
    @Shadow protected abstract float getShadowStrength(S state);
    @Unique private static final int NAPULI$TILES = 6;

    @Inject(method = "extractShadow", at = @At("TAIL"))
    private void napuli$onTheSlope(S state, Minecraft minecraft, Level level, CallbackInfo callback) {
        float radius = state.shadowRadius;
        if (radius <= 0 || !RealSlope.here(level) || !minecraft.options.entityShadows().get() || state.isInvisible) return;
        double ground = RealSlope.height(state.x, state.z);
        if (Double.isNaN(ground) || Math.abs(state.y - ground) > 1.5) return;
        state.shadowPieces.clear();
        float pow = (float) ((1 - state.distanceToCameraSq / 256) * getShadowStrength(state)), side = radius * 2 / NAPULI$TILES;
        int light = level.getMaxLocalRawBrightness(BlockPos.containing(state.x, ground + 1, state.z));
        if (pow <= 0 || light <= 3) return;
        float bright = Lightmap.getBrightness(level.dimensionType(), light);
        for (int i = 0; i < NAPULI$TILES; i++) for (int k = 0; k < NAPULI$TILES; k++) {
            float x = i * side - radius, z = k * side - radius;
            double nw = RealSlope.height(state.x + x, state.z + z), ne = RealSlope.height(state.x + x + side, state.z + z), sw = RealSlope.height(state.x + x, state.z + z + side), se = RealSlope.height(state.x + x + side, state.z + z + side);
            double low = Math.min(Math.min(nw, ne), Math.min(sw, se)), high = Math.max(Math.max(nw, ne), Math.max(sw, se));
            if (Double.isNaN(low) || high - low > side * 1.5 || Math.abs(low - ground) > radius) continue;
            float alpha = Math.clamp((pow - (float) Math.max(0, state.y - low) * .5f) * .5f * bright, 0, 1);
            state.shadowPieces.add(new EntityRenderState.ShadowPiece(x, (float) (low - state.y) + .012f, z, new SlopeTile(side, (float) (nw - low), (float) (ne - low), (float) (sw - low), (float) (se - low)), alpha));
        }
    }
}
