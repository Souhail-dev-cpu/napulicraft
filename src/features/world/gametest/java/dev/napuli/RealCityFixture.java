package dev.napuli;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/** The test server has no Naples dimension: this draws pieces of the real city, at their true coordinates, in an ordinary test level. */
final class RealCityFixture {
    private RealCityFixture() {}
    private static final Set<String> DRAWN = new HashSet<>();

    static void draw(ServerLevel city, BlockPos at, int radius) { draw(city, at.offset(-radius, 0, -radius), at.offset(radius, 0, radius)); }
    static void draw(ServerLevel city, BlockPos from, BlockPos to) {
        for (int x = Math.min(from.getX(), to.getX()) >> 4; x <= Math.max(from.getX(), to.getX()) >> 4; x++) for (int z = Math.min(from.getZ(), to.getZ()) >> 4; z <= Math.max(from.getZ(), to.getZ()) >> 4; z++) {
            var chunk = city.getChunk(x, z);
            if (DRAWN.add(city.dimension() + " " + x + " " + z)) RealNaplesGenerator.build(new RealNaplesGenerator.Canvas(chunk));
        }
    }
    /** a home or a workplace with its stairs and the street in front */
    static void draw(ServerLevel city, RealPlaces.Unit unit) {
        draw(city, unit.at(0, 0), unit.at(unit.width(), unit.depth()));
        for (var p : unit.path()) draw(city, p, 2);
        draw(city, unit.street(), 2);
    }
    static void keep(GameTestHelper h, ServerLevel city, BlockPos from, BlockPos to) {
        var forced = ChunkPos.rangeClosed(ChunkPos.containing(from), ChunkPos.containing(to)).filter(c -> city.setChunkForced(c.x(), c.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(c -> city.setChunkForced(c.x(), c.z(), false)));
    }
}
