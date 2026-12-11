package dev.napuli;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record UltimateGallery(String title, String subtitle, String back, String previous, String next, List<Entry> entries)
        implements CustomPacketPayload {
    public record Entry(FootballCards.Card card, String style, String edition, int copies, String select) {
        static final StreamCodec<ByteBuf, Entry> STREAM = StreamCodec.composite(
                FootballCards.Card.EDITION_STREAM, Entry::card,
                ByteBufCodecs.STRING_UTF8, Entry::style,
                ByteBufCodecs.STRING_UTF8, Entry::edition,
                ByteBufCodecs.VAR_INT, Entry::copies,
                ByteBufCodecs.STRING_UTF8, Entry::select, Entry::new);
    }

    public static final Type<UltimateGallery> TYPE = new Type<>(Napuli.id("ultimate_gallery"));
    static final StreamCodec<ByteBuf, UltimateGallery> STREAM = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, UltimateGallery::title,
            ByteBufCodecs.STRING_UTF8, UltimateGallery::subtitle,
            ByteBufCodecs.STRING_UTF8, UltimateGallery::back,
            ByteBufCodecs.STRING_UTF8, UltimateGallery::previous,
            ByteBufCodecs.STRING_UTF8, UltimateGallery::next,
            Entry.STREAM.apply(ByteBufCodecs.list(32)), UltimateGallery::entries, UltimateGallery::new);

    @Override public Type<UltimateGallery> type() { return TYPE; }
}
