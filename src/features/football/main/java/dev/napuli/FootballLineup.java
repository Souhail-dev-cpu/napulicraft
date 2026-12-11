package dev.napuli;

import java.util.List;
import java.util.function.IntPredicate;

public final class FootballLineup {
    public static final int SIZE = 11;
    static final int TOTAL = 2 * SIZE;
    public enum Line { KEEPER, DEFENSE, MIDFIELD, ATTACK }
    public record Position(String code, String name, Line line, double depth, double lane) {}
    // The original five shirt slots keep their identities for existing cards.
    static final List<Position> POSITIONS = List.of(
            new Position("POR", "Portiere", Line.KEEPER, .03, 0),
            new Position("DC", "Centrale destro", Line.DEFENSE, .25, .26),
            new Position("CC", "Mezzala sinistra", Line.MIDFIELD, .41, -.39),
            new Position("CC", "Mezzala destra", Line.MIDFIELD, .41, .39),
            new Position("ATT", "Centravanti", Line.ATTACK, .48, 0),
            new Position("TS", "Terzino sinistro", Line.DEFENSE, .27, -.77),
            new Position("DC", "Centrale sinistro", Line.DEFENSE, .25, -.26),
            new Position("TD", "Terzino destro", Line.DEFENSE, .27, .77),
            new Position("CDC", "Mediano", Line.MIDFIELD, .34, 0),
            new Position("AS", "Ala sinistra", Line.ATTACK, .47, -.75),
            new Position("AD", "Ala destra", Line.ATTACK, .47, .75));

    static final List<Position> RESERVES = List.of(POSITIONS.get(0), POSITIONS.get(5), POSITIONS.get(1),
            POSITIONS.get(8), POSITIONS.get(2), POSITIONS.get(9), POSITIONS.get(4));
    static final int ROSTER_SIZE = SIZE + RESERVES.size();

    static Position rosterPosition(int slot) {
        return slot < SIZE ? POSITIONS.get(slot) : RESERVES.get(slot - SIZE);
    }

    private FootballLineup() {}

    public static Position position(int slot) { return POSITIONS.get(slot % SIZE); }
    static boolean home(int slot) { return slot < SIZE; }
    static int available(int preferred, int side, IntPredicate occupied) {
        if (side >= 0) return onSide(preferred, side, occupied);
        int home = onSide(preferred, 0, occupied);
        return home >= 0 ? home : onSide(preferred, SIZE, occupied);
    }

    private static int onSide(int preferred, int side, IntPredicate occupied) {
        if (!occupied.test(side + preferred)) return side + preferred;
        for (int slot = 1; slot < SIZE; slot++)
            if (position(slot).line == position(preferred).line && !occupied.test(side + slot)) return side + slot;
        for (int slot = 1; slot < SIZE; slot++)
            if (!occupied.test(side + slot)) return side + slot;
        return occupied.test(side) ? -1 : side;
    }

    static boolean accepts(int slot, FootballCards.Card card) {
        if (slot < 0 || slot >= SIZE) return false;
        return position(slot).line == cardLine(card.role());
    }

    static Line cardLine(String role) {
        if (role.equals(FootballKeeperRatings.ROLE)) return Line.KEEPER;
        if (role.endsWith(".attack") || role.endsWith(".attaccante")) return Line.ATTACK;
        if (role.endsWith(".defense") || role.endsWith(".difensore")) return Line.DEFENSE;
        return Line.MIDFIELD;
    }
}
