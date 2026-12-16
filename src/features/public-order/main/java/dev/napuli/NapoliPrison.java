package dev.napuli;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Poggioreale: the coordinates shared by the building (drawn in {@link RealGrounds}) and by custody. */
final class NapoliPrison {
    private static final RealGrounds.Ground MAP = RealGrounds.Ground.CARCERE;
    private static final int DX = MAP.dx(), DY = MAP.dy(), DZ = MAP.dz();
    static final int CENTER = 136 + DX, WEST = 121 + DX, EAST = 153 + DX, NORTH = 8 + DZ, SOUTH = 77 + DZ;
    static final int GROUND = 64 + DY, UPPER = 70 + DY;
    /** outside, in front of the gate */
    static final BlockPos GATE = MAP.at(136, 64, 7);
    static final BlockPos LOBBY = MAP.at(136, 64, 12);
    static final BlockPos OUTER_GATE = LOBBY.south();
    static final BlockPos VESTIBULE = OUTER_GATE.south();
    static final BlockPos INNER_GATE = VESTIBULE.south(2);
    static final BlockPos WING = INNER_GATE.south();
    static final BlockPos YARD = MAP.at(136, 64, 57);
    static final BlockPos YARD_GATE = MAP.at(136, 64, 49);
    static final BlockPos CANTEEN_DOOR = MAP.at(134, 64, 66);
    static final BlockPos INFIRMARY_DOOR = MAP.at(140, 64, 66);
    static final BlockPos ALARM = MAP.at(145, 67, 12);
    static final List<BlockPos> POSTS = List.of(MAP.at(142, 64, 12), MAP.at(148, 64, 61));
    static final List<BlockPos> CELLS = cells();

    private NapoliPrison() {}

    private static List<BlockPos> cells() {
        var cells = new ArrayList<BlockPos>();
        for (int y : new int[] {64, 70}) for (int i = 0; i < 5; i++) {
            cells.add(MAP.at(131, y, 17 + i * 5));   // west row, bars at x = 134
            cells.add(MAP.at(141, y, 17 + i * 5));   // east row, bars at x = 138
        }
        return List.copyOf(cells);
    }

    static BlockPos cellDoor(BlockPos cell) {
        return cell.offset(cell.getX() < CENTER ? 3 : -3, 0, 0);
    }

    static boolean inCell(BlockPos cell, BlockPos pos) {
        int side = cell.getX() < CENTER ? 1 : -1;
        int across = (pos.getX() - cell.getX()) * side;
        return across >= -4 && across <= 2 && Math.abs(pos.getZ() - cell.getZ()) <= 1
                && pos.getY() >= cell.getY() && pos.getY() <= cell.getY() + 3;
    }

    static boolean inYard(BlockPos pos) {
        return pos.getX() >= 125 + DX && pos.getX() <= 149 + DX && pos.getZ() >= 50 + DZ && pos.getZ() <= 62 + DZ
                && pos.getY() >= GROUND && pos.getY() <= GROUND + 4;
    }

    static boolean grounds(BlockPos pos) {
        return pos.getX() >= WEST && pos.getX() <= EAST && pos.getZ() >= NORTH && pos.getZ() <= SOUTH
                && pos.getY() >= GROUND - 4 && pos.getY() <= GROUND + 18;
    }

    static boolean restricted(BlockPos pos) {
        return grounds(pos) && (pos.getZ() >= OUTER_GATE.getZ() || pos.getY() < GROUND || pos.getY() > GROUND + 4
                || pos.getX() <= 124 + DX || pos.getX() >= 148 + DX);
    }

    static boolean inWing(BlockPos pos) {
        return pos.getX() >= 126 + DX && pos.getX() <= 146 + DX && pos.getZ() >= WING.getZ() && pos.getZ() < YARD_GATE.getZ()
                && pos.getY() >= GROUND && pos.getY() <= UPPER + 4;
    }
}
