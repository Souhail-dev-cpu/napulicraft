package dev.napuli;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record FootballStats(String home, String away, int homeGoals, int awayGoals, Line profile, List<Line> lineup)
        implements CustomPacketPayload {
    public record Ratings(int pace, int shooting, int defense, int strength, int stamina, int passing, int dribbling) {
        public static final int UNRATED = -1;

        public Ratings(int pace, int shooting, int defense, int strength, int stamina) {
            this(pace, shooting, defense, strength, stamina, UNRATED, UNRATED);
        }

        public static Ratings fromSnapshot(List<Integer> values) {
            return new Ratings(at(values, 0), at(values, 1), at(values, 2), at(values, 3), at(values, 4),
                    at(values, 5), at(values, 6));
        }

        private static int at(List<Integer> values, int i) { return i < values.size() ? values.get(i) : UNRATED; }

        public List<Integer> snapshot() { return List.of(pace, shooting, defense, strength, stamina, passing, dribbling); }

        public int physical() {
            if (strength < 0 || stamina < 0) return UNRATED;
            return (strength + stamina + 1) / 2;
        }

        public int[] faceValues() { return new int[]{pace, shooting, passing, dribbling, defense, physical()}; }

        Ratings withBoost(int points) {
            return new Ratings(boost(pace, points), boost(shooting, points), boost(defense, points),
                    boost(strength, points), boost(stamina, points), boost(passing, points), boost(dribbling, points));
        }

        private static int boost(int value, int points) {
            return value == UNRATED ? value : Math.min(FootballRatings.MAX, value + points);
        }
        public int overall() {
            return shooting == UNRATED ? UNRATED : (pace + shooting + defense + strength + stamina + 2) / 5;
        }
    }

    public record Line(String name, String role, String club, int side, boolean npc, int matches,
                       Ratings ratings, int goals, int shots, int passes, int recoveries, FootballKeeperRatings keeper) {
        Line(String name, String role, String club, int side, boolean npc, int matches, Ratings ratings,
             int goals, int shots, int passes, int recoveries) {
            this(name, role, club, side, npc, matches, ratings, goals, shots, passes, recoveries, null);
        }

        public int overall() { return keeper == null ? ratings.overall() : keeper.overall(); }

        public int[] faceValues() { return keeper == null ? ratings.faceValues() : keeper.values(); }
        private static final StreamCodec<ByteBuf, Line> CODEC = StreamCodec.of(
                (buf, row) -> {
                    ByteBufCodecs.STRING_UTF8.encode(buf, row.name);
                    ByteBufCodecs.STRING_UTF8.encode(buf, row.role);
                    ByteBufCodecs.STRING_UTF8.encode(buf, row.club);
                    buf.writeByte(row.side);
                    buf.writeBoolean(row.npc);
                    writeInts(buf, row.matches);
                    for (int rating : row.ratings.snapshot()) buf.writeByte(rating);
                    writeInts(buf, row.goals, row.shots, row.passes, row.recoveries);
                    if (FootballKeeperRatings.ROLE.equals(row.role)) row.keeper.write(buf);
                },
                buf -> {
                    String name = ByteBufCodecs.STRING_UTF8.decode(buf);
                    String role = ByteBufCodecs.STRING_UTF8.decode(buf);
                    return new Line(name, role, ByteBufCodecs.STRING_UTF8.decode(buf), buf.readByte(), buf.readBoolean(),
                            readInt(buf), new Ratings(buf.readByte(), buf.readByte(), buf.readByte(), buf.readByte(),
                            buf.readByte(), buf.readByte(), buf.readByte()), readInt(buf), readInt(buf), readInt(buf), readInt(buf),
                            FootballKeeperRatings.ROLE.equals(role) ? FootballKeeperRatings.read(buf) : null);
                });
    }

    public static final Type<FootballStats> TYPE = new Type<>(Napuli.id("football_stats"));
    private static final StreamCodec<ByteBuf, List<Line>> LINEUP = Line.CODEC.apply(ByteBufCodecs.list(FootballLineup.TOTAL));
    static final StreamCodec<ByteBuf, FootballStats> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, FootballStats::home,
            ByteBufCodecs.STRING_UTF8, FootballStats::away,
            ByteBufCodecs.VAR_INT, FootballStats::homeGoals,
            ByteBufCodecs.VAR_INT, FootballStats::awayGoals,
            Line.CODEC, FootballStats::profile, LINEUP, FootballStats::lineup, FootballStats::new);

    private static void writeInts(ByteBuf buf, int... values) {
        for (int value : values) ByteBufCodecs.VAR_INT.encode(buf, value);
    }
    private static int readInt(ByteBuf buf) { return ByteBufCodecs.VAR_INT.decode(buf); }
    public boolean live() { return !lineup.isEmpty(); }
    @Override public Type<FootballStats> type() { return TYPE; }
}
