package dev.napuli;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

final class HousingTestChunks {
    private HousingTestChunks() {}

    static void loadNeighborhood(ServerLevel level, ChunkPos house) {
        // Entity ticking requires full chunks two chunks beyond the house.
        // Prepare that neighborhood before the GameTest starts polling entity visibility.
        for (int x = house.x() - 2; x <= house.x() + 2; x++) {
            for (int z = house.z() - 2; z <= house.z() + 2; z++) {
                level.getChunk(x, z);
            }
        }
    }
}
