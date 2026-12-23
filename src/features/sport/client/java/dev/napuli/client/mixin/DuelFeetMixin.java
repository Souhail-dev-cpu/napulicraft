package dev.napuli.client.mixin;

import dev.napuli.client.DuelClient;
import net.minecraft.client.player.*;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The keys to jump and to crouch are the dodge and the guard. */
@Mixin(KeyboardInput.class)
abstract class DuelFeetMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void napuli$feet(CallbackInfo callback) {
        if (dev.napuli.client.NetClient.dives()) keyPresses = new Input(keyPresses.forward(), keyPresses.backward(), keyPresses.left(), keyPresses.right(), false, keyPresses.shift(), keyPresses.sprint());
        if (DuelClient.fighting()) keyPresses = new Input(keyPresses.forward(), keyPresses.backward(), keyPresses.left(), keyPresses.right(), false, false, false);
    }
}
