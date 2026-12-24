package dev.napuli;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells the clients that the city goes on. When it stands still, for a pause or for work, no match may end by itself on the screen. */
public record ServerBeat() implements CustomPacketPayload {
    public static final int EVERY = 2;
    public static final Type<ServerBeat> TYPE = new Type<>(Napuli.id("beat"));
    public static final StreamCodec<FriendlyByteBuf, ServerBeat> CODEC = StreamCodec.unit(new ServerBeat());
    @Override public Type<ServerBeat> type() { return TYPE; }
    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % EVERY == 0) for (var p : server.getPlayerList().getPlayers()) if (ServerPlayNetworking.canSend(p, TYPE)) ServerPlayNetworking.send(p, new ServerBeat());
        });
    }
}
