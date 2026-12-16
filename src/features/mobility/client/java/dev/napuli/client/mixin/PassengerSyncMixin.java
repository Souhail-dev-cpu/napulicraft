package dev.napuli.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.napuli.CityVehicle;
import dev.napuli.Motorino;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPacketListener.class)
abstract class PassengerSyncMixin {
    @WrapOperation(method = "handleSetEntityPassengersPacket", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;ejectPassengers()V"))
    private void napuli$keepSeatedPassengers(Entity vehicle, Operation<Void> eject,
                                             ClientboundSetPassengersPacket packet) {
        if (!(vehicle instanceof CityVehicle || vehicle instanceof Motorino)) {
            eject.call(vehicle);
            return;
        }
        // Vanilla appends loaded riders in packet order below. Keep the matching
        // prefix of that order so another passenger never restarts our boarding.
        int[] ids = packet.getPassengers();
        int next = 0;
        for (var rider : vehicle.getPassengers()) {
            while (next < ids.length && vehicle.level().getEntity(ids[next]) == null) next++;
            if (next < ids.length && rider.getId() == ids[next]) next++;
            else rider.stopRiding();
        }
    }
}
