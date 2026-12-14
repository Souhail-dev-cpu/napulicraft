package dev.napuli;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** The server selects the next walking target. The player retains control of the camera. */
public record EscortStep(BlockPos target) implements CustomPacketPayload {
    public static final Type<EscortStep> TYPE = new Type<>(Napuli.id("escort_step"));
    public Type<EscortStep> type() { return TYPE; }
    static void register() {
        StreamCodec<FriendlyByteBuf, EscortStep> codec = StreamCodec.of(
                (b,p) -> b.writeBlockPos(p.target), b -> new EscortStep(b.readBlockPos()));
        PayloadTypeRegistry.clientboundPlay().register(TYPE, codec);
    }

    public static Vec3 pace(Vec3 position, BlockPos target, double speed) {
        var offset = Vec3.atBottomCenterOf(target).subtract(position).multiply(1,0,1);
        return offset.lengthSqr() <= speed*speed ? offset : offset.normalize().scale(speed);
    }
}
