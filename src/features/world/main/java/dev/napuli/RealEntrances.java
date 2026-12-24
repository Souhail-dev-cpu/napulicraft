package dev.napuli;

import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Passages from enclosed stairwells to the public side of the block. Floor positions, inside first. */
final class RealEntrances {
    private RealEntrances() {}
    private record Step(BlockPos at, Direction up, int clearance, boolean mouth) {}
    private static final Long2ObjectOpenHashMap<List<Step>> CHUNKS = new Long2ObjectOpenHashMap<>();
    static final List<List<BlockPos>> PATHS = new ArrayList<>();
    static {
        try (var in = new InputStreamReader(Objects.requireNonNull(RealEntrances.class.getResourceAsStream(
                "/data/napuli/real_map/accessi.json")), StandardCharsets.UTF_8)) {
            for (var entry : JsonParser.parseReader(in).getAsJsonArray()) {
                var path = new ArrayList<BlockPos>();
                for (var point : entry.getAsJsonArray()) {
                    var p = point.getAsJsonArray();
                    path.add(new BlockPos(p.get(0).getAsInt(), RealNaplesGenerator.SEA + p.get(2).getAsInt(), p.get(1).getAsInt()));
                }
                PATHS.add(List.copyOf(path));
                var rises = new Direction[path.size()];
                for (int i = 1; i < path.size(); i++) {
                    var at = path.get(i);
                    for (int j : new int[]{i-1,i+1}) if (j < path.size() && path.get(j).getY() > at.getY()) {
                        var next = path.get(j);
                        rises[i] = Direction.getNearest(next.getX()-at.getX(), 0, next.getZ()-at.getZ(), Direction.NORTH);
                    }
                }
                for (int i = 1; i < path.size(); i++) {
                    var at = path.get(i);
                    // A player's head passes above the higher step before the
                    // feet leave the lower one, including on successive stairs.
                    int clearance = 2;
                    for (int j = i-1; j <= i+1 && j < path.size(); j++)
                        clearance = Math.max(clearance, path.get(j).getY() - at.getY() + (rises[j] == null ? 2 : 3));
                    CHUNKS.computeIfAbsent(ChunkPos.pack(at.getX() >> 4, at.getZ() >> 4), k -> new ArrayList<>())
                            .add(new Step(at, rises[i], clearance, i == path.size()-1));
                }
            }
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    static void build(RealNaplesGenerator.Canvas c, RealMap map) {
        var steps = CHUNKS.get(ChunkPos.pack(c.x1 >> 4, c.z1 >> 4));
        if (steps == null) return;
        for (var step : steps) {
            var p = step.at();
            int x = p.getX(), y = p.getY(), z = p.getZ();
            var b = map.building(x, z);
            if (b != null) {
                c.fill(x, RealNaplesGenerator.SEA + b.base(), y-1, z, RealGround.PIETRA);
                c.set(x, y, z, RealGround.MARMO);
            }
            boolean front = map.wall(x, z) != 0;
            int clearance = Math.max(step.clearance(), front || step.mouth() ? 3 : 2);
            c.fill(x, y+1, y+clearance, z, front ? RealFacadeBlock.WAY : Blocks.AIR.defaultBlockState());
            if (step.up() != null) c.set(x, y+1, z, RealDecor.get("scala_di_marmo")
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, step.up()));
            else if (!front && !step.mouth() && (x+z & 7) == 0) c.set(x, y+2, z, RealNaplesGenerator.s("light"));
        }
    }
}
