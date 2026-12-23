package dev.napuli;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record CafeView(String name, String dish, int price, int balance, int counter, int tables,
                       int queue, int cover, boolean ready) implements CustomPacketPayload {
    public static final Type<CafeView> TYPE = new Type<>(Napuli.id("cafe_view"));
    static final StreamCodec<FriendlyByteBuf,CafeView> CODEC = StreamCodec.of(
        (b,v) -> b.writeUtf(v.name).writeUtf(v.dish).writeVarInt(v.price).writeVarInt(v.balance)
                .writeVarInt(v.counter).writeVarInt(v.tables).writeVarInt(v.queue).writeVarInt(v.cover).writeBoolean(v.ready),
        b -> new CafeView(b.readUtf(),b.readUtf(),b.readVarInt(),b.readVarInt(),b.readVarInt(),
                b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean()));
    @Override public Type<CafeView> type() { return TYPE; }
}
