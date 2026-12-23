package dev.napuli;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What a player on the basketball court may do now. clear = he still has to take the ball out of the arc */
public record BasketControls(int situation, int mine, int theirs, boolean clear, String rival) implements CustomPacketPayload {
    public static final int BALL = 0, DEFEND = 1, LOOSE = 2, SHOOTING = 3, OVER = 4;
    public static final Type<BasketControls> TYPE = new Type<>(Napuli.id("basket_controls"));
    static final StreamCodec<ByteBuf, BasketControls> CODEC = StreamCodec.of((b, v) -> {
        b.writeByte(v.situation); b.writeByte(v.mine); b.writeByte(v.theirs); b.writeBoolean(v.clear);
        net.minecraft.network.codec.ByteBufCodecs.stringUtf8(64).encode(b, v.rival);
    }, b -> new BasketControls(b.readUnsignedByte(), b.readUnsignedByte(), b.readUnsignedByte(), b.readBoolean(), net.minecraft.network.codec.ByteBufCodecs.stringUtf8(64).decode(b)));
    @Override public Type<BasketControls> type() { return TYPE; }

    /** the keys: 0 shot or block, 1 the shot is let go, 2 steal, 3 feint */
    public record Act(int what) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(Napuli.id("basket_act"));
        static final StreamCodec<ByteBuf, Act> CODEC = StreamCodec.of((b, v) -> b.writeByte(v.what), b -> new Act(b.readUnsignedByte()));
        @Override public Type<Act> type() { return TYPE; }
    }
}
