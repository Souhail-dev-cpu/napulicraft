package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record FootballCards(int week, int currentWeek, boolean weekly, List<Card> cards) implements CustomPacketPayload {
    public enum Rarity {
        BRONZE("bronze", 0xffd59364), SILVER("silver", 0xffc1d5e1), GOLD("gold", 0xffedc363);
        public final String key;
        public final int color;
        Rarity(String key, int color) { this.key = key; this.color = color; }
        public static Rarity of(int overall) { return overall >= 75 ? GOLD : overall >= 65 ? SILVER : BRONZE; }
    }

    public record Identity(String country, String portrait, List<Integer> ratings) {
        static final Identity UNKNOWN = new Identity("", "", List.of());
        static final Codec<Identity> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("country").forGetter(Identity::country),
                Codec.STRING.fieldOf("portrait").forGetter(Identity::portrait),
                Codec.INT.listOf(0, 7).fieldOf("ratings").forGetter(Identity::ratings)).apply(i, Identity::new));
        static final StreamCodec<ByteBuf, Identity> STREAM = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Identity::country, ByteBufCodecs.STRING_UTF8, Identity::portrait,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(7)), Identity::ratings, Identity::new);
    }

    public record Profile(String name, String role, int overall, int assists, Identity identity) {
        Profile(String name, String role, int overall, int assists) {
            this(name, role, overall, assists, Identity.UNKNOWN);
        }
        static final Profile LEGACY = new Profile("", "", 0, 0);
        static final Codec<Profile> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Profile::name),
                Codec.STRING.fieldOf("role").forGetter(Profile::role),
                Codec.INT.fieldOf("overall").forGetter(Profile::overall),
                Codec.INT.fieldOf("assists").forGetter(Profile::assists),
                Identity.CODEC.optionalFieldOf("identity", Identity.UNKNOWN).forGetter(Profile::identity)).apply(i, Profile::new));
        boolean known() { return !name.isEmpty(); }
    }

    public record Card(String name, String role, String club, String division, int baseOverall,
                       int games, int goals, int assists, int average, String clubId, Identity identity, int overall) {
        Card(String name, String role, String club, String division, int baseOverall,
             int games, int goals, int assists, int average, String clubId, Identity identity) {
            this(name, role, club, division, baseOverall, games, goals, assists, average, clubId, identity, baseOverall);
        }

        Card weeklyVersion() {
            int upgrade = baseOverall >= 85 ? 1 : 2;
            int target = Math.min(FootballRatings.MAX, Math.max(80, baseOverall + upgrade));
            return withOverall(target);
        }

        Card withOverall(int target) {
            if (overall == target) return this;
            return new Card(name, role, club, division, baseOverall, games, goals, assists, average, clubId, identity, target);
        }

        public int overallBoost() { return overall - baseOverall; }

        public FootballKeeperRatings keeperBase() {
            return FootballKeeperRatings.ROLE.equals(role) ? FootballKeeperRatings.forClub(clubId, baseOverall) : null;
        }

        public FootballKeeperRatings keeperRatings() {
            var base = keeperBase();
            return base == null || overallBoost() == 0 ? base : base.withBoost(overallBoost());
        }

        public FootballStats.Ratings baseRatings() { return FootballStats.Ratings.fromSnapshot(identity.ratings()); }

        public FootballStats.Ratings ratings() {
            var base = baseRatings();
            return overallBoost() == 0 ? base : base.withBoost(overallBoost());
        }

        public Rarity rarity() { return Rarity.of(overall); }

        static final Codec<Card> STORAGE = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Card::name),
                Codec.STRING.fieldOf("role").forGetter(Card::role),
                Codec.STRING.fieldOf("club").forGetter(Card::club),
                Codec.STRING.fieldOf("division").forGetter(Card::division),
                Codec.INT.fieldOf("base").forGetter(Card::baseOverall),
                Codec.INT.fieldOf("games").forGetter(Card::games),
                Codec.INT.fieldOf("goals").forGetter(Card::goals),
                Codec.INT.fieldOf("assists").forGetter(Card::assists),
                Codec.INT.fieldOf("average").forGetter(Card::average),
                Codec.STRING.fieldOf("club_id").forGetter(Card::clubId),
                Identity.CODEC.fieldOf("identity").forGetter(Card::identity),
                Codec.intRange(1, 99).fieldOf("overall").forGetter(Card::overall)).apply(i, Card::new));

        static final StreamCodec<ByteBuf, Card> EDITION_STREAM = StreamCodec.of((buf, card) -> {
            encodeBase(buf, card);
            ByteBufCodecs.VAR_INT.encode(buf, card.overall);
        }, buf -> Card.decodeBase(buf).withOverall(ByteBufCodecs.VAR_INT.decode(buf)));

        private static void encodeBase(ByteBuf buf, Card card) {
            for (String value : List.of(card.name, card.role, card.club, card.division))
                ByteBufCodecs.STRING_UTF8.encode(buf, value);
            for (int value : new int[]{card.baseOverall, card.games, card.goals, card.assists, card.average})
                ByteBufCodecs.VAR_INT.encode(buf, value);
            ByteBufCodecs.STRING_UTF8.encode(buf, card.clubId);
            Identity.STREAM.encode(buf, card.identity);
        }

        private static final StreamCodec<ByteBuf, Card> CODEC = StreamCodec.of(Card::encodeBase, Card::decodeBase);

        private static Card decodeBase(ByteBuf buf) {
            return new Card(ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
                ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf),
                ByteBufCodecs.STRING_UTF8.decode(buf), Identity.STREAM.decode(buf));
        }
    }

    public static final Type<FootballCards> TYPE = new Type<>(Napuli.id("football_cards"));
    static final StreamCodec<ByteBuf, FootballCards> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FootballCards::week, ByteBufCodecs.VAR_INT, FootballCards::currentWeek,
            ByteBufCodecs.BOOL, FootballCards::weekly,
            Card.CODEC.apply(ByteBufCodecs.list(128)), FootballCards::cards, FootballCards::new);

    public FootballCards {
        // The weekly flag identifies the edition. The packet and saved results carry the original ratings.
        cards = weekly ? cards.stream().map(Card::weeklyVersion).toList() : List.copyOf(cards);
    }

    @Override public Type<FootballCards> type() { return TYPE; }
}
