package dev.napuli.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.napuli.CityVehicle;
import dev.napuli.Motorino;
import dev.napuli.NapoliMap;
import dev.napuli.NapoliResident;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerEntity.class)
abstract class PassengerTrackingMixin {
    @Shadow @Final private Entity entity;

    // When the rider is tracked first, the vehicle's own spawn bundle will send
    // its complete list. In the opposite order the new rider must resend it.
    @ModifyExpressionValue(method = "sendPairingData", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;isPassenger()Z"))
    private boolean napuli$vehicleKnownToViewer(boolean riding, ServerPlayer viewer) {
        if (!riding) return false;
        var vehicle = entity.getVehicle();
        if (vehicle == null) return false;
        if (entity.level().dimension() != NapoliMap.LEVEL && !(entity instanceof NapoliResident)
                && !(vehicle instanceof CityVehicle || vehicle instanceof Motorino)) return true;
        return vehicle == viewer || PlayerLookup.tracking(vehicle).contains(viewer);
    }
}
