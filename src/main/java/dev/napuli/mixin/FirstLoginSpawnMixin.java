package dev.napuli.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Optional;
import net.minecraft.server.players.NameAndId;
import dev.napuli.NapoliMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.config.PrepareSpawnTask;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Vanilla selects the saved position first, then prepares chunks in the selected dimension. */
@Mixin(PrepareSpawnTask.class)
abstract class FirstLoginSpawnMixin {
    @Shadow @Final private MinecraftServer server;

    @Shadow @Final private NameAndId nameAndId;

    @WrapOperation(method = "start", at = @At(value = "INVOKE", ordinal = 0,
            target = "Ljava/util/Optional;orElse(Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object napuli$firstLogin(Optional<?> saved, Object fallback, Operation<Object> original) {
        return saved.isPresent() ? original.call(saved,fallback) : NapoliMap.firstLoginPosition(server,nameAndId.id());
    }
}
