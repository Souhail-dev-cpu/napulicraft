package dev.napuli.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.napuli.NapoliMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.server.Main;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Main.class)
abstract class DedicatedWorldStartupMixin {
    @WrapOperation(method = "main", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/LevelStorageSource;validateAndCreateAccess(Ljava/lang/String;)Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;"))
    private static LevelStorageSource.LevelStorageAccess napuli$selectSave(
            LevelStorageSource storage, String name, Operation<LevelStorageSource.LevelStorageAccess> open) throws IOException {
        if (name.equals("world") && napuli$isUnused(storage.getLevelPath(name))) {
            name = "napoli";
        }
        var save = open.call(storage, name);
        // Main saves a fresh level.dat before starting the dedicated server thread.
        Path root = save.getLevelDirectory().path();
        Path marker = root.resolve(NapoliMap.PRIMARY_WORLD_MARKER);
        if (!save.hasWorldData() && Files.notExists(root.resolve("dimensions"))
                && Files.notExists(root.resolve("region")) && Files.notExists(marker)) {
            try {
                Files.createFile(marker);
            } catch (IOException e) {
                save.safeClose();
                throw e;
            }
        }
        return save;
    }

    @Unique
    private static boolean napuli$isUnused(Path path) throws IOException {
        if (Files.notExists(path)) return true;
        if (!Files.isDirectory(path) || Files.isSymbolicLink(path)) return false;
        try (var contents = Files.list(path)) {
            return contents.findAny().isEmpty();
        }
    }
}
