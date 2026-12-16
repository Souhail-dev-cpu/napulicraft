package dev.napuli.client;

import dev.napuli.EscortStep;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

final class EscortWalking {
    private static LocalPlayer walker;
    private static BlockPos target;
    private static int expires;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(EscortStep.TYPE,(packet,ctx) -> {
            walker = ctx.player();
            target = packet.target();
            expires = walker.tickCount + 12;
        });
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (walker == null) return;
            if (client.player != walker || walker.isPassenger() || !walker.isAlive()
                    || walker.tickCount >= expires || walker.blockPosition().distSqr(target) > 16) {
                walker = null;
                return;
            }
            // Vanilla travel handles step height, gravity, collision, footsteps and normal movement packets.
            var step = EscortStep.pace(walker.position(),target,.215);
            walker.setDeltaMovement(step.x,walker.getDeltaMovement().y,step.z);
        });
    }

    private EscortWalking() {}
}
