package dev.napuli.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.napuli.NapoliMap;
import java.nio.file.Files;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LevelLoadListener;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.ServerLevelData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class NapoliPrimaryWorldMixin {
    @Shadow @Final protected LevelStorageSource.LevelStorageAccess storageSource;
    @Shadow private long nextTickTimeNanos;
    @Unique private boolean napuli$primaryCity;

    @Inject(method = "createLevels", at = @At("HEAD"))
    private void napuli$choosePrimaryWorld(CallbackInfo ci) {
        napuli$primaryCity = (Object) this instanceof DedicatedServer
                && Files.isRegularFile(storageSource.getLevelDirectory().path().resolve(NapoliMap.PRIMARY_WORLD_MARKER));
    }

    // Keep vanilla's primary-world initialization while using the city generator and dimension key.
    @ModifyArg(method = "createLevels", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/core/Registry;getValue(Lnet/minecraft/resources/ResourceKey;)Ljava/lang/Object;"))
    private ResourceKey<LevelStem> napuli$primaryStem(ResourceKey<LevelStem> original) {
        return napuli$primaryCity ? NapoliMap.STEM : original;
    }

    @ModifyExpressionValue(method = {"createLevels", "overworld"}, at = @At(value = "FIELD", target =
            "Lnet/minecraft/world/level/Level;OVERWORLD:Lnet/minecraft/resources/ResourceKey;"), require = 3)
    private ResourceKey<Level> napuli$primaryLevel(ResourceKey<Level> original) {
        return napuli$primaryCity ? NapoliMap.LEVEL : original;
    }

    @ModifyExpressionValue(method = "createLevels", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/core/Registry;entrySet()Ljava/util/Set;"))
    private Set<Map.Entry<ResourceKey<LevelStem>, LevelStem>> napuli$secondaryLevels(
            Set<Map.Entry<ResourceKey<LevelStem>, LevelStem>> entries) {
        if (!napuli$primaryCity) return entries;
        var enabled = new LinkedHashSet<>(entries);
        // The overworld entry applies vanilla border settings to the already-created primary level.
        enabled.removeIf(entry -> entry.getKey() == NapoliMap.STEM
                || entry.getKey() == LevelStem.NETHER || entry.getKey() == LevelStem.END);
        return enabled;
    }

    @Inject(method = "setInitialSpawn", at = @At("HEAD"), cancellable = true)
    private static void napuli$setCitySpawn(ServerLevel level, ServerLevelData data, boolean bonusChest,
                                            boolean debug, LevelLoadListener listener, CallbackInfo ci) {
        if (level.dimension() != NapoliMap.LEVEL) return;
        data.setSpawn(LevelData.RespawnData.of(NapoliMap.LEVEL, NapoliMap.ENTRANCE, 0, 0));
        ci.cancel();
    }

    // NapoliWorldLoadMixin prepares the city before vanilla loads its spawn chunks.
    @Inject(method = "loadLevel", at = @At("RETURN"))
    private void napuli$prepareCity(CallbackInfo ci) {
        if (!napuli$primaryCity) return;
        // The watchdog may sample the deadline before the run loop sets it for the first tick.
        nextTickTimeNanos = Util.getNanos();
    }
}
