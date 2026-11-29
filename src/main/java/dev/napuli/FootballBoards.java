package dev.napuli;

import io.netty.buffer.ByteBuf;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class FootballBoards {
    private static final StreamCodec<ByteBuf, String> TEXT = ByteBufCodecs.STRING_UTF8;
    private static final StreamCodec<ByteBuf, Integer> NUMBER = ByteBufCodecs.VAR_INT;

    public enum Status { SCHEDULED, TODAY, DUE, PLAYING, FINAL }

    public record Match(String id, String home, String away, int homeColor, int awayColor,
                        int homeGoals, int awayGoals, Status status, boolean personal, boolean playable) {
        private static final StreamCodec<ByteBuf, Match> CODEC = StreamCodec.of((buf, match) -> {
            TEXT.encode(buf, match.id);
            TEXT.encode(buf, match.home);
            TEXT.encode(buf, match.away);
            buf.writeInt(match.homeColor);
            buf.writeInt(match.awayColor);
            NUMBER.encode(buf, match.homeGoals);
            NUMBER.encode(buf, match.awayGoals);
            buf.writeByte(match.status.ordinal());
            buf.writeBoolean(match.personal);
            buf.writeBoolean(match.playable);
        }, buf -> new Match(TEXT.decode(buf), TEXT.decode(buf), TEXT.decode(buf), buf.readInt(), buf.readInt(),
                NUMBER.decode(buf), NUMBER.decode(buf), Status.values()[buf.readUnsignedByte()],
                buf.readBoolean(), buf.readBoolean()));
    }

    public record Round(long day, List<Match> matches) {
        private static final StreamCodec<ByteBuf, Round> CODEC = StreamCodec.composite(ByteBufCodecs.LONG, Round::day,
                Match.CODEC.apply(ByteBufCodecs.list(32)), Round::matches, Round::new);
    }

    public record Calendar(String division, int season, long today, String club, boolean canRenew,
                           int preferredRound, List<Round> rounds, String group) implements CustomPacketPayload {
        public Calendar(String division, int season, long today, String club, boolean canRenew, int preferredRound, List<Round> rounds) {
            this(division, season, today, club, canRenew, preferredRound, rounds, "");
        }

        Calendar withGroup(String id) {
            return new Calendar(division, season, today, club, canRenew, preferredRound, rounds, id);
        }

        public static final Type<Calendar> TYPE = new Type<>(Napuli.id("football_calendar"));
        private static final StreamCodec<ByteBuf, Calendar> CODEC = StreamCodec.composite(
                TEXT, Calendar::division, NUMBER, Calendar::season, ByteBufCodecs.LONG, Calendar::today,
                TEXT, Calendar::club, ByteBufCodecs.BOOL, Calendar::canRenew, NUMBER, Calendar::preferredRound,
                Round.CODEC.apply(ByteBufCodecs.list(128)), Calendar::rounds, TEXT, Calendar::group, Calendar::new);

        @Override public Type<Calendar> type() { return TYPE; }
    }

    public record Exercise(String id, String attribute, int rating, int progress, int award, int seasonGain) {
        private static final StreamCodec<ByteBuf, Exercise> CODEC = StreamCodec.composite(
                TEXT, Exercise::id, TEXT, Exercise::attribute, NUMBER, Exercise::rating, NUMBER, Exercise::progress,
                NUMBER, Exercise::award, NUMBER, Exercise::seasonGain, Exercise::new);
    }

    public record Training(int season, String club, int investment, int coach, int fitnessCoach, int facilities,
                           int pointXp, int seasonLimit, List<Exercise> exercises) implements CustomPacketPayload {
        public static final Type<Training> TYPE = new Type<>(Napuli.id("football_training"));
        private static final StreamCodec<ByteBuf, Training> CODEC = StreamCodec.of((buf, menu) -> {
            TEXT.encode(buf, menu.club);
            for (int value : new int[]{menu.season, menu.investment, menu.coach, menu.fitnessCoach,
                    menu.facilities, menu.pointXp, menu.seasonLimit}) NUMBER.encode(buf, value);
            EXERCISES.encode(buf, menu.exercises);
        }, buf -> {
            String club = TEXT.decode(buf);
            return new Training(NUMBER.decode(buf), club, NUMBER.decode(buf), NUMBER.decode(buf), NUMBER.decode(buf),
                    NUMBER.decode(buf), NUMBER.decode(buf), NUMBER.decode(buf), EXERCISES.decode(buf));
        });

        @Override public Type<Training> type() { return TYPE; }
    }

    private static final StreamCodec<ByteBuf, List<Exercise>> EXERCISES = Exercise.CODEC.apply(ByteBufCodecs.list(32));

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Calendar.TYPE, Calendar.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Training.TYPE, Training.CODEC);
    }

    private FootballBoards() {}
}
