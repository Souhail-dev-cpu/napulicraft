package dev.napuli;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

public final class PrisonGameTest {
    @GameTest(maxTicks = 2400)
    public void prisonChecksAccessAndServesTwoConcurrentSentences(GameTestHelper h) {
        // Keep the prison coordinates separate from the legacy overworld escort fixtures.
        var city = h.getLevel().getServer().getLevel(Level.END);
        h.assertTrue(city != null, "The isolated test dimension is loaded");
        var firstChunk = ChunkPos.containing(new BlockPos(NapoliPrison.WEST, 0, NapoliPrison.NORTH));
        var lastChunk = ChunkPos.containing(new BlockPos(NapoliPrison.EAST, 0, NapoliPrison.SOUTH));
        var forced = ChunkPos.rangeClosed(firstChunk, lastChunk)
                .filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false)));
        city.removeAttached(NapoliPrison.BUILT);
        city.removeAttached(NapoliPrison.DOOR_FRAMES);
        NapoliPrison.upgrade(city);
        h.assertTrue(NapoliPrison.CELLS.size() == 20 && NapoliPrison.CELLS.containsAll(NapoliDistrict.CELLS),
                "Both floors are present and old cell addresses still exist");
        for (var cell : NapoliPrison.CELLS) {
            city.getChunkAt(cell);
            h.assertTrue(PlayerNavigator.free(city, cell), "The cell has a clear spawn: " + cell);
            assertDoorFrame(h, city, NapoliPrison.cellDoor(cell));
            h.assertTrue(PlayerNavigator.search(city, NapoliPrison.WING, PrisonEscort.front(cell), 4096).reached(),
                    "The escort can reach the cell door from the wing entrance: " + cell);
        }
        for (var gate : List.of(NapoliPrison.OUTER_GATE, NapoliPrison.INNER_GATE, NapoliPrison.YARD_GATE,
                NapoliPrison.CANTEEN_DOOR, NapoliPrison.INFIRMARY_DOOR)) assertDoorFrame(h, city, gate);
        repairLegacyFrame(h, city);
        h.assertTrue(PlayerNavigator.free(city, NapoliPrison.YARD), "The exercise yard has a safe arrival point");
        var visitor = PhoneServicesGameTest.player(h, "PrisonVisitor");
        visitor.setGameMode(GameType.SURVIVAL);
        move(city, visitor, NapoliPrison.LOBBY);
        PrisonSecurity.tick(city);
        h.assertTrue(visitor.blockPosition().equals(NapoliPrison.LOBBY), "Visitors may enter the public lobby");
        h.assertTrue(PrisonSecurity.blocksConstruction(city, visitor, NapoliPrison.OUTER_GATE), "Visitors cannot modify the checkpoint");
        move(city, visitor, NapoliPrison.WING);
        PrisonSecurity.tick(city);
        h.assertTrue(visitor.blockPosition().equals(Carabinieri.RELEASE), "Unauthorized entry returns the visitor to the public gate");
        h.assertTrue(city.getBlockState(NapoliPrison.ALARM).getValue(BlockStateProperties.LIT), "Unauthorized entry lights the alarm");

        var prisoners = List.of(PhoneServicesGameTest.player(h, "PrisonFirst"), PhoneServicesGameTest.player(h, "PrisonSecond"));
        for (var p : prisoners) {
            p.setGameMode(GameType.SURVIVAL);
            move(city, p, Carabinieri.RELEASE);
            Carabinieri.beginCustody(p, 60);
            Carabinieri.arriveAtPrison(city, p);
        }
        var assigned = new HashMap<ServerPlayer, BlockPos>();
        var exercise = new HashSet<ServerPlayer>();
        var rollCall = new HashSet<ServerPlayer>();
        var reachedDoor = new HashSet<ServerPlayer>();
        var opened = new HashSet<BlockPos>();
        var chamber = new HashSet<ServerPlayer>();
        var returnedAfterEscape = new HashSet<ServerPlayer>();
        var detainee = new AtomicReference<NapoliResident>();
        var servingEnded = new AtomicBoolean();
        var lastPosition = new AtomicReference<Vec3>();
        var npcCell = NapoliPrison.CELLS.getFirst();
        h.onEachTick(() -> {
            for (var p : prisoners) Carabinieri.tickPrisoner(city, p, city.getGameTime());
            PrisonSecurity.tick(city);
            var outer = NapoliPrison.OUTER_GATE;
            var inner = NapoliPrison.INNER_GATE;
            boolean outerOpen = isOpen(city, outer), innerOpen = isOpen(city, inner);
            h.assertTrue(!(outerOpen && innerOpen), "The two gates never open together");
            if (outerOpen) opened.add(outer);
            if (innerOpen) opened.add(inner);
            if (detainee.get()!=null) {
                var actor=detainee.get();
                var current=actor.position();
                h.assertTrue(lastPosition.getAndSet(current).distanceToSqr(current)<1,
                        "A resident in custody never skips an intermediate position");
            }
            for (var p : prisoners) {
                if (Carabinieri.restrained(p) && p.blockPosition().equals(NapoliPrison.VESTIBULE)) chamber.add(p);
                var cell = PrisonEscort.assignedCell(p);
                if (cell != null && p.blockPosition().equals(PrisonEscort.front(cell))) reachedDoor.add(p);
                if (!Carabinieri.isJailed(p)) continue;
                h.assertTrue(p.gameMode() == GameType.ADVENTURE, "Custody enforces Adventure mode");
                if (assigned.putIfAbsent(p, p.blockPosition()) == null) {
                    move(city, p, Carabinieri.RELEASE);
                    continue;
                }
                if (NapoliPrison.inCell(assigned.get(p), p.blockPosition())) returnedAfterEscape.add(p);
                if (NapoliPrison.inYard(p.blockPosition())) exercise.add(p);
                if (exercise.contains(p) && NapoliPrison.inCell(assigned.get(p), p.blockPosition())) rollCall.add(p);
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(opened.size() == 2, "Both interlocked gates operate during the transfer");
            h.assertTrue(chamber.containsAll(prisoners), "Both escorted players pass through the chamber");
            h.assertTrue(reachedDoor.containsAll(prisoners), "Both escorts reach their assigned cell doors");
            h.assertTrue(assigned.size() == 2 && new HashSet<>(assigned.values()).size() == 2,
                    "Concurrent transfers receive distinct cells");
            h.assertTrue(returnedAfterEscape.containsAll(prisoners), "Escaping to the public gate returns inmates to their own cells");
            h.assertTrue(rollCall.containsAll(prisoners), "Both prisoners visit the yard and return to their cells");
            for (var p : prisoners)
                h.assertTrue(!Carabinieri.isJailed(p) && p.gameMode() == GameType.SURVIVAL
                        && p.blockPosition().distSqr(Carabinieri.RELEASE) <= 2, "Time served restores the old game mode at the public gate");

            if(detainee.get()==null){
                var actor=NapoliResident.spawn(city,NapoliResident.Role.PASSERBY,NapoliPrison.LOBBY,0);
                detainee.set(actor);
                lastPosition.set(actor.position());
                h.runBeforeTestEnd(actor::discard);
                CityPublicOrder.detain(city,actor,"THEFT",npcCell);
            }
            var actor=detainee.get();
            if(!servingEnded.get()){
                h.assertTrue(NapoliPrison.inCell(npcCell,actor.blockPosition()),
                        "A resident physically reaches their cell from the lobby. Position " + actor.blockPosition());
                var cases=new HashMap<>(city.getAttachedOrElse(CityPublicOrder.INCIDENTS,Map.of()));
                var key=actor.getUUID().toString();
                cases.put(key,new CityPublicOrder.Incident("THEFT",city.getGameTime(),city.getGameTime(),npcCell));
                city.setAttached(CityPublicOrder.INCIDENTS,Map.copyOf(cases));
                servingEnded.set(true);
            }
            h.assertTrue(!CityPublicOrder.jailed(city,actor.getUUID()) && actor.blockPosition().distSqr(Carabinieri.RELEASE)<=2,
                    "The resident walks out through both gates when released. Position " + actor.blockPosition());
            h.assertTrue(!isOpen(city, NapoliPrison.OUTER_GATE) && !isOpen(city, NapoliPrison.INNER_GATE),
                    "Both gates close once the transfers finish");
        });
    }

    private static void assertDoorFrame(GameTestHelper h, ServerLevel city, BlockPos door) {
        var lower = city.getBlockState(door);
        var upper = city.getBlockState(door.above());
        h.assertTrue(lower.is(Blocks.IRON_DOOR) && upper.is(Blocks.IRON_DOOR), "The entrance has both iron door halves: " + door);
        var across = lower.getValue(DoorBlock.FACING).getClockWise();
        h.assertTrue(city.getBlockState(door.above(2)).is(Blocks.POLISHED_DEEPSLATE), "The entrance has a solid lintel: " + door);
        for (var side : List.of(across, across.getOpposite())) {
            for (int height = 0; height <= 2; height++) {
                var jamb = door.above(height).relative(side);
                h.assertTrue(city.getBlockState(jamb).is(Blocks.POLISHED_DEEPSLATE), "The jamb closes the space next to the door: " + jamb);
            }
        }
    }

    private static void repairLegacyFrame(GameTestHelper h, ServerLevel city) {
        var door = NapoliPrison.cellDoor(NapoliPrison.CELLS.getFirst());
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        var lower = city.getBlockState(door);
        var upper = city.getBlockState(door.above());
        var openLower = lower.setValue(DoorBlock.OPEN, true);
        var openUpper = upper.setValue(DoorBlock.OPEN, true);
        city.setBlock(door, openLower, flags);
        city.setBlock(door.above(), openUpper, flags);
        city.setBlock(door.north(), Blocks.IRON_BARS.defaultBlockState(), flags);
        city.setBlock(door.south().above(), Blocks.AIR.defaultBlockState(), flags);
        city.setBlock(door.above(2), Blocks.IRON_BARS.defaultBlockState(), flags);
        var customJamb = door.south();
        city.setBlock(customJamb, Blocks.POLISHED_BLACKSTONE.defaultBlockState(), flags);
        var sign = city.getBlockState(door.relative(Direction.EAST).above(3));
        city.removeAttached(NapoliPrison.DOOR_FRAMES);
        NapoliPrison.upgradeDoorFrames(city);
        h.assertTrue(city.getBlockState(door.north()).is(Blocks.POLISHED_DEEPSLATE)
                        && city.getBlockState(door.south().above()).is(Blocks.POLISHED_DEEPSLATE)
                        && city.getBlockState(door.above(2)).is(Blocks.POLISHED_DEEPSLATE),
                "The old frame update replaces bars and closes empty gaps");
        h.assertTrue(city.getBlockState(door).equals(openLower) && city.getBlockState(door.above()).equals(openUpper),
                "The old frame update preserves the door and its open state");
        h.assertTrue(city.getBlockState(customJamb).is(Blocks.POLISHED_BLACKSTONE)
                        && city.getBlockState(door.relative(Direction.EAST).above(3)).equals(sign),
                "The old frame update preserves customized blocks and the cell sign");
        city.setBlock(door, lower, flags);
        city.setBlock(door.above(), upper, flags);
    }

    private static boolean isOpen(ServerLevel city, BlockPos at) {
        return city.getBlockState(at).getValue(DoorBlock.OPEN);
    }

    private static void move(ServerLevel city, ServerPlayer player, BlockPos at) {
        player.teleportTo(city, at.getX() + .5, at.getY(), at.getZ() + .5, Set.of(), 0, 0, true);
    }
}
