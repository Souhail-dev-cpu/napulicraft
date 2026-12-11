package dev.napuli;

import io.netty.buffer.ByteBuf;

public record FootballKeeperRatings(int diving, int handling, int kicking, int reflexes, int speed, int positioning) {
    public static final String ROLE = "napuli.football.stats.keeper";

    static FootballKeeperRatings forClub(String club, int overall) {
        int style = Math.floorMod(club.hashCode(), 9) - 4;
        return new FootballKeeperRatings(clamp(overall + 2 + style), clamp(overall + 1 - style),
                clamp(overall - 10 + style), clamp(overall + 5), clamp(overall - 21 + style),
                clamp(overall + 2 - style));
    }

    private static int clamp(int rating) { return Math.clamp(rating, 1, FootballRatings.MAX); }

    public FootballKeeperRatings withBoost(int bonus) {
        return new FootballKeeperRatings(clamp(diving + bonus), clamp(handling + bonus), clamp(kicking + bonus),
                clamp(reflexes + bonus), clamp(speed + bonus), clamp(positioning + bonus));
    }

    public int overall() { return (diving + handling + kicking + reflexes + positioning + 2) / 5; }

    public int[] values() { return new int[]{diving, handling, kicking, reflexes, speed, positioning}; }

    void write(ByteBuf buffer) {
        for (int rating : values()) buffer.writeByte(rating);
    }

    static FootballKeeperRatings read(ByteBuf buffer) {
        return new FootballKeeperRatings(buffer.readUnsignedByte(), buffer.readUnsignedByte(), buffer.readUnsignedByte(),
                buffer.readUnsignedByte(), buffer.readUnsignedByte(), buffer.readUnsignedByte());
    }

    double reachHeight() { return 1.7 + (diving - 75) * .008; }
    double reachRadius() { return .90 + (handling - 75) * .007; }
    double laneTracking() { return .23 + (positioning - 75) * .002; }
    double passPower() { return 1 + (kicking - 70) * .005; }
}
