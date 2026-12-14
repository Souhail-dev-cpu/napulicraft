package dev.napuli;

import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** Cosmetic acknowledgement of an action accepted by the server. */
public record WeaponAction(boolean offHand, boolean reloading, int ticks, int profile) implements CustomPacketPayload {
    public static final Type<WeaponAction> TYPE = new Type<>(Napuli.id("weapon_action"));
    private static final StreamCodec<ByteBuf, WeaponAction> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, WeaponAction::offHand,
            ByteBufCodecs.BOOL, WeaponAction::reloading,
            ByteBufCodecs.VAR_INT, WeaponAction::ticks,
            ByteBufCodecs.VAR_INT, WeaponAction::profile, WeaponAction::new);

    public InteractionHand hand() {
        return offHand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    static void send(ServerPlayer player, InteractionHand hand, boolean reloading, int ticks, PistolaItem.Profile profile) {
        if (ServerPlayNetworking.canSend(player, TYPE)) {
            ServerPlayNetworking.send(player, new WeaponAction(hand == InteractionHand.OFF_HAND,
                    reloading, ticks, profile.ordinal()));
        }
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Reload.TYPE, Reload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Reload.TYPE,
                (packet, context) -> PistolaItem.requestReload(context.player(),
                        packet.offHand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND));
    }

    @Override public Type<WeaponAction> type() {
        return TYPE;
    }

    public record Reload(boolean offHand) implements CustomPacketPayload {
        public static final Type<Reload> TYPE = new Type<>(Napuli.id("weapon_reload"));
        private static final StreamCodec<ByteBuf, Reload> CODEC = ByteBufCodecs.BOOL.map(Reload::new, Reload::offHand);

        @Override public Type<Reload> type() {
            return TYPE;
        }
    }
}
