package dev.napuli;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What who fights sees of it (Duel.view), the name of the other and the last thing that happened. */
public record DuelView(int[] v, String rival, String said) implements CustomPacketPayload {
    public static final Type<DuelView> TYPE = new Type<>(Napuli.id("duel_view"));
    static final StreamCodec<RegistryFriendlyByteBuf, DuelView> CODEC = StreamCodec.of((b, d) -> { b.writeVarIntArray(d.v); b.writeUtf(d.rival, 64); b.writeUtf(d.said, 96); }, b -> new DuelView(b.readVarIntArray(24), b.readUtf(64), b.readUtf(96)));
    @Override public Type<DuelView> type() { return TYPE; }

    public record Act(int what, int dir) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(Napuli.id("duel_act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((b, a) -> { b.writeByte(a.what); b.writeByte(a.dir); }, b -> new Act(b.readUnsignedByte(), b.readUnsignedByte()));
        @Override public Type<Act> type() { return TYPE; }
    }
    /** who wears what: entity, outfit, entity, outfit... */
    public record Gear(int[] worn) implements CustomPacketPayload {
        public static final Type<Gear> TYPE = new Type<>(Napuli.id("duel_gear"));
        static final StreamCodec<RegistryFriendlyByteBuf, Gear> CODEC = StreamCodec.of((b, g) -> b.writeVarIntArray(g.worn), b -> new Gear(b.readVarIntArray(64)));
        @Override public Type<Gear> type() { return TYPE; }
        /** the outfits: gloves and shorts in two colours, white jackets by belt, the blue one of the opponent */
        public static final int RED = 1, BLUE = 2, BLUE_GI = 3, RACKET = 4, AKA = 5, AO = 6, WHITE_GI = 10;
    }
    /** what the coach asks: matches won in each sport, and the belt */
    public record Menu(int[] won, int belt, int karate) implements CustomPacketPayload {
        public static final Type<Menu> TYPE = new Type<>(Napuli.id("duel_menu"));
        static final StreamCodec<RegistryFriendlyByteBuf, Menu> CODEC = StreamCodec.of((b, m) -> { b.writeVarIntArray(m.won); b.writeByte(m.belt); b.writeByte(m.karate); }, b -> new Menu(b.readVarIntArray(8), b.readUnsignedByte(), b.readUnsignedByte()));
        @Override public Type<Menu> type() { return TYPE; }
    }
    public static final List<String> BELTS = List.of("bianca", "gialla", "arancione", "verde", "blu", "marrone", "nera");
}
