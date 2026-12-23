package dev.napuli.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.napuli.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.*;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

/** Screens of the ricevitoria, of the petrol pump and of the scratch cards, and the key of the car. */
public final class DailyLifeClient {
    public static KeyMapping remote;

    static void register(KeyMapping.Category category) {
        remote = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.napuli.vehicle.remote", InputConstants.KEY_K, category));
        ClientPlayNetworking.registerGlobalReceiver(PetrolStations.View.TYPE, (v, ctx) -> { ctx.client().gui.setScreen(new PumpScreen(v)); });
        ClientPlayNetworking.registerGlobalReceiver(ScratchCard.View.TYPE, (v, ctx) -> ctx.client().gui.setScreen(new ScratchScreen(v)));
        ClientPlayNetworking.registerGlobalReceiver(Lotto.View.TYPE, (v, ctx) -> {
            if (ctx.client().gui.screen() instanceof LottoScreen open) open.update(v); else ctx.client().gui.setScreen(new LottoScreen(v));
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (remote.consumeClick()) if (mc.player != null && mc.getConnection() != null) mc.getConnection().sendCommand("mezzi telecomando");
        });
    }
    static void sound(net.minecraft.core.Holder<SoundEvent> s, float pitch, float volume) { sound(s.value(), pitch, volume); }
    static void sound(SoundEvent s, float pitch, float volume) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(s), pitch, volume)); }
    private DailyLifeClient() {}
}
