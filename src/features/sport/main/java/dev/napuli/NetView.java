package dev.napuli;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What who plays volleyball or tennis sees: sport, moment, points, serve, games, what to do with the ball, touches, ticks to it. See NetGame.view. */
public record NetView(int[] v, String rival, String said) implements CustomPacketPayload {
    public static final Type<NetView> TYPE = new Type<>(Napuli.id("net_view"));
    static final StreamCodec<RegistryFriendlyByteBuf, NetView> CODEC = StreamCodec.of((b, d) -> { for (int i = 0; i < 10; i++) b.writeShort(d.v[i]); b.writeUtf(d.rival, 64); b.writeUtf(d.said, 96); },
            b -> { var v = new int[10]; for (int i = 0; i < 10; i++) v[i] = b.readShort(); return new NetView(v, b.readUtf(64), b.readUtf(96)); });
    @Override public Type<NetView> type() { return TYPE; }
    /** the buttons: 0 first, 1 second, 2 dive; dir: 1 ahead, 2 back */
    public record Act(int what, int dir) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(Napuli.id("net_act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((b, a) -> { b.writeByte(a.what); b.writeByte(a.dir); }, b -> new Act(b.readUnsignedByte(), b.readUnsignedByte()));
        @Override public Type<Act> type() { return TYPE; }
    }
}
