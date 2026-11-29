package dev.napuli;

import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

record FootballTrainingProgram(String club, int investment, int coach, int fitnessCoach, int facilities) {
    private static final Map<String, FootballTrainingProgram> CLUBS = Map.ofEntries(
            club("partenope", 1, 2, 1, 2), club("mergellina", 1, 1, 2, 2),
            club("centro", 1, 2, 2, 1), club("fuorigrotta", 1, 1, 2, 3),
            club("sorrento", 2, 3, 2, 2), club("avellino", 2, 2, 3, 3),
            club("benevento", 2, 3, 3, 3), club("casertana", 2, 3, 2, 3),
            club("bari", 3, 4, 3, 3), club("palermo", 3, 4, 3, 4),
            club("spezia", 3, 3, 4, 4), club("venezia", 3, 4, 3, 3),
            club("napoli", 4, 5, 5, 5), club("juventus", 4, 4, 5, 5),
            club("inter", 4, 5, 5, 4), club("milan", 4, 4, 4, 5),
            club("roma", 4, 5, 4, 4), club("lazio", 4, 4, 5, 4));
    private static final FootballTrainingProgram INDEPENDENT = new FootballTrainingProgram("", 0, 1, 1, 1);

    private static Map.Entry<String, FootballTrainingProgram> club(String id, int support, int coach, int fitness, int facilities) {
        return Map.entry(id, new FootballTrainingProgram(id, support, coach, fitness, facilities));
    }

    static FootballTrainingProgram forPlayer(ServerPlayer player) {
        var member = player.getAttached(CityLeague.MEMBER);
        return member == null ? INDEPENDENT : forClub(member.team());
    }

    static FootballTrainingProgram forClub(String id) { return CLUBS.getOrDefault(id, INDEPENDENT); }

    int xpPercent(String attribute, boolean coached) {
        int support = investment * 5;
        if (!coached) return 100 + support;
        boolean physical = attribute.equals("stamina") || attribute.equals("pace") || attribute.equals("strength");
        int staff = physical ? fitnessCoach : coach;
        return 100 + support + (staff - 1) * 7 + (facilities - 1) * 5;
    }

    Component description() {
        Component team = club.isBlank() ? Component.translatable("napuli.football.cards.unsigned") : Component.literal(CityLeague.name(club));
        return Component.translatable("napuli.gym.program", team, investment, coach, fitnessCoach, facilities);
    }
}
