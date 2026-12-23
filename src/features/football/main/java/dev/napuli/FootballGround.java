package dev.napuli;

import net.minecraft.core.BlockPos;

/** The pitch, the running lane and the parking of the sports centre, wherever its plot lies in the city. */
final class FootballGround {
    private static final RealGrounds.Ground PLOT = RealGrounds.Ground.CENTRO_SPORTIVO;
    static final int MID_X = 411 + PLOT.dx(), MID_Z = 33 + PLOT.dz();
    static final int MIN_X = 363 + PLOT.dx(), MAX_X = 459 + PLOT.dx(), MIN_Z = 9 + PLOT.dz(), MAX_Z = 57 + PLOT.dz(), Y = 64 + PLOT.dy();
    static final BlockPos STAND = at(411, 70, -1), CENTRE = at(411, 64, 33);
    static final BlockPos START_RUN = at(354, 64, 19), FINISH_RUN = at(354, 64, 35);
    static final BlockPos PARKING = at(445, 64, 58);

    private FootballGround() {}

    static BlockPos at(int x, int y, int z) { return PLOT.at(x, y, z); }
}
