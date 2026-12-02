package dev.napuli.mixin;

import dev.napuli.NapoliMap;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class NapoliWorldLoadMixin {
    // All dimensions exist here, before the dedicated server announces readiness or starts its watchdog.
    @Inject(method = "loadLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;prepareLevels()V"))
    private void napuli$prepareStartingCity(CallbackInfo ci) {
        NapoliMap.prepareInitialSpawn((MinecraftServer)(Object)this);
    }
}
