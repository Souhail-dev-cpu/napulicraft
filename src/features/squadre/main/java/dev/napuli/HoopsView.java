package dev.napuli;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What who plays in a basketball team sees. v: moment, us, them, seconds left, seconds of the action, points, assists, rebounds, 1 = exercise, tries. */
public record HoopsView(int[] v, String us, String them, String said) implements CustomPacketPayload {
    public static final Type<HoopsView> TYPE = new Type<>(Napuli.id("hoops_view"));
    static final StreamCodec<RegistryFriendlyByteBuf, HoopsView> CODEC = StreamCodec.of((b, d) -> { for (int i = 0; i < 10; i++) b.writeShort(d.v[i]); b.writeUtf(d.us, 64); b.writeUtf(d.them, 64); b.writeUtf(d.said, 96); },
            b -> { var v = new int[10]; for (int i = 0; i < 10; i++) v[i] = b.readShort(); return new HoopsView(v, b.readUtf(64), b.readUtf(64), b.readUtf(96)); });
    @Override public Type<HoopsView> type() { return TYPE; }
}
