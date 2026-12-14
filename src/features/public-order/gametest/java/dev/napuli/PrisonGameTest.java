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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

public final class PrisonGameTest {
    @GameTest(maxTicks = 2300)
    public void theThreeScooterRidersAreDrivenTogetherAndBookedIntoSeparateCells(GameTestHelper h) {
        var city = h.getLevel().getServer().getLevel(Level.NETHER);
        city.removeAttached(ParadeCustody.TRANSFER);
        city.removeAttached(CityPublicOrder.INCIDENTS);
        var scene = new BlockPos(3, 64, -15);
        for (int x = -6; x <= 145; x++) for (int z = -32; z <= 7; z++) {
            boolean street = Math.abs(z) <= 4 || x >= -5 && x <= 8 && z <= 4;
            boolean entrance = x >= 131 && x <= 141 && z >= 5;
            if (!street && !entrance) continue;
            city.setBlock(new BlockPos(x, 63, z), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 18);
            for (int y = 64; y < 69; y++) city.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 18);
        }
        NapoliPrison.upgrade(city);
        var forced = ChunkPos.rangeClosed(ChunkPos.containing(scene.offset(-27, 0, -18)),
                ChunkPos.containing(scene.offset(27, 0, 25)))
                .filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false)));

        var bike = Napuli.MOTORINO.create(city, EntitySpawnReason.EVENT);
        var start = Vec3.atBottomCenterOf(scene);
        bike.snapTo(start.x, start.y, start.z, 0, 0);
        bike.startParade();
        var roles = List.of(NapoliResident.Role.GENNARO, NapoliResident.Role.CIRO, NapoliResident.Role.ENZO);
        var riders = roles.stream().map(role -> NapoliResident.create(city, role, scene, 0)).toList();
        for (var rider : riders) {
            rider.setNoAi(true);
            h.assertTrue(rider.startRiding(bike, true, false), "The original trio rides the scooter");
        }
        h.assertTrue(city.tryAddFreshEntityWithPassengers(bike), "The scooter and all three riders spawn together");
        h.assertTrue(ParadeCustody.request(city, bike) && !ParadeCustody.request(city, bike),
                "The traffic stop calls one patrol for the original trio");
        h.runBeforeTestEnd(() -> {
            bike.discard();
            riders.forEach(Entity::discard);
            city.removeAttached(ParadeCustody.TRANSFER);
            city.removeAttached(CityPublicOrder.INCIDENTS);
        });

        var seenPatrol = new AtomicReference<CityVehicle>();
        var startedDriving = new AtomicReference<Vec3>();
        var movedTogether = new AtomicBoolean();
        var reachedStation = new AtomicBoolean();
        var released = new AtomicBoolean();
        var walkedThroughIntake = new HashSet<java.util.UUID>();
        var walkingPositions = new HashMap<NapoliResident, Vec3>();
        h.onEachTick(() -> {
            PrisonSecurity.tick(city);
            for (var rider : riders) {
                if (rider.blockPosition().equals(NapoliPrison.VESTIBULE)) walkedThroughIntake.add(rider.getUUID());
                if (reachedStation.get() && !rider.isRemoved()) {
                    var previous = walkingPositions.put(rider, rider.position());
                    h.assertTrue(previous == null || previous.distanceToSqr(rider.position()) < 1,
                            "Each detainee walks the intermediate positions from the patrol to the cell and back out: "
                                    + rider.getName().getString() + " moved from " + previous + " to " + rider.position());
                }
            }
            var patrol = seenPatrol.get();
            if (patrol == null) {
                for (var entity : city.getAllEntities()) if (entity instanceof CityVehicle car && ParadeCustody.patrol(car)) {
                    seenPatrol.set(car);
                    break;
                }
                return;
            }
            if (riders.stream().allMatch(rider -> rider.getVehicle() == patrol)) {
                h.assertTrue(bike.isRemoved() && patrol.serviceDriver() != null && patrol.getPassengers().size() == 4,
                        "The seized scooter is gone and the patrol is carrying the driver plus all three detainees");
                h.assertTrue(patrol.getPassengers().stream().map(patrol::passengerLocation).distinct().count() == 4,
                        "No detainee shares the driver's seat or sits on another detainee");
                var previous = startedDriving.get();
                if (previous == null) startedDriving.set(patrol.position());
                else if (patrol.distanceToSqr(previous) > 70 * 70) movedTogether.set(true);
            }
            if (movedTogether.get() && patrol.isRemoved() && patrol.blockPosition().distSqr(Carabinieri.RELEASE) <= 10 * 10)
                reachedStation.set(true);
            h.assertTrue(!isOpen(h, city, NapoliPrison.OUTER_GATE) || !isOpen(h, city, NapoliPrison.INNER_GATE),
                    "The group uses the same interlocked gates as players");
        });
        h.succeedWhen(() -> {
            h.assertTrue(movedTogether.get() && reachedStation.get(), "The same patrol drives the trio to the prison entrance. Patrol "
                    + (seenPatrol.get() == null ? "missing" : seenPatrol.get().blockPosition()) + ", departure "
                    + startedDriving.get() + ", passengers " + riders.stream().map(Entity::blockPosition).toList());
            var incidents = new HashMap<>(city.getAttachedOrElse(CityPublicOrder.INCIDENTS, Map.of()));
            if (!released.get()) {
                var cells = new HashSet<BlockPos>();
                for (var rider : riders) {
                    var state = incidents.get(rider.getStringUUID());
                    h.assertTrue(state != null && state.release() > city.getGameTime() && NapoliPrison.inCell(state.cell(), rider.blockPosition()),
                            "Each detainee enters a cell before the sentence starts: " + rider.getName().getString() + " at " + rider.blockPosition());
                    cells.add(state.cell());
                }
                h.assertTrue(walkedThroughIntake.size() == 3, "All three detainees walk through the entrance chamber");
                h.assertTrue(cells.size() == 3 && ParadeCustody.busy(city), "The three occupants use distinct cells and block duplicate trios");
                for (var rider : riders) {
                    var state = incidents.get(rider.getStringUUID());
                    incidents.put(rider.getStringUUID(), new CityPublicOrder.Incident(
                            state.offence(), state.wantedUntil(), city.getGameTime(), state.cell()));
                }
                city.setAttached(CityPublicOrder.INCIDENTS, Map.copyOf(incidents));
                released.set(true);
            }
            h.assertTrue(!ParadeCustody.busy(city) && riders.stream().allMatch(NapoliResident::isRemoved),
                    "The scripted detainees walk out and clear after serving their sentences");
        });
    }

    @GameTest(maxTicks = 3600)
    public void prisonChecksAccessAndServesTwoConcurrentSentences(GameTestHelper h) {
        // Keep the prison coordinates separate from the legacy overworld escort fixtures.
        var city = h.getLevel().getServer().getLevel(Level.END);
        h.assertTrue(city != null, "The isolated test dimension is loaded");
        // The End boss can break the test building while the simulated players are inside.
        var dragonFight = city.getDragonFight();
        city.setDragonFight(null);
        h.runBeforeTestEnd(() -> city.setDragonFight(dragonFight));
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
        for (var pos : BlockPos.betweenClosed(NapoliPrison.WEST,64,NapoliPrison.NORTH,NapoliPrison.EAST,74,NapoliPrison.SOUTH))
            if (city.getBlockState(pos).is(Blocks.LADDER)) h.fail("Unexpected prison ladder at "+pos);
        var oldShaft = new BlockPos(135,69,40);
        city.setBlock(oldShaft,Blocks.LADDER.defaultBlockState(),18);
        city.removeAttached(NapoliPrison.GALLERIES);
        NapoliPrison.upgradeGalleries(city);
        h.assertTrue(city.getBlockState(oldShaft).is(Blocks.SMOOTH_STONE),"Old saves have a solid floor over the former ladder");
        for (var cell : NapoliPrison.CELLS) {
            city.getChunkAt(cell);
            h.assertTrue(PlayerNavigator.free(city, cell), "The cell has a clear spawn: " + cell);
            assertDoorFrame(h, city, NapoliPrison.cellDoor(cell));
            h.assertTrue(PlayerNavigator.walking(city, NapoliPrison.WING, PrisonEscort.front(cell), 4096).reached(),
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
        prisoners.getFirst().setAttached(PrisonEscort.CELL, NapoliPrison.CELLS.get(10));
        prisoners.getLast().setAttached(PrisonEscort.CELL, NapoliPrison.CELLS.get(9));
        var previousSteps = new HashMap<ServerPlayer, Vec3>();
        var climbed = new AtomicBoolean();
        var assigned = new HashMap<ServerPlayer, BlockPos>();
        var exercise = new HashSet<ServerPlayer>();
        var rollCall = new HashSet<ServerPlayer>();
        var releasedThroughGates = new HashSet<ServerPlayer>();
        var leaving = new HashMap<ServerPlayer,Vec3>();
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
            boolean outerOpen = isOpen(h, city, outer), innerOpen = isOpen(h, city, inner);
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
                if (PrisonRelease.active(p)) {
                    var previous=leaving.put(p,p.position());
                    h.assertTrue(previous==null || previous.distanceToSqr(p.position())<1,"Release is a continuous walk");
                    if (p.blockPosition().equals(NapoliPrison.VESTIBULE)) releasedThroughGates.add(p);
                }
                if (Carabinieri.restrained(p)) {
                    var previous=previousSteps.put(p,p.position());
                    h.assertTrue(previous==null || previous.distanceToSqr(p.position())<1,"No warp during intake or on the stairs");
                    if (p.getY()>65 && p.getY()<69) climbed.set(true);
                }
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
            h.assertTrue(climbed.get(),"The upper-floor prisoner walks up the staircase");
            h.assertTrue(assigned.size() == 2 && new HashSet<>(assigned.values()).size() == 2,
                    "Concurrent transfers receive distinct cells");
            h.assertTrue(returnedAfterEscape.containsAll(prisoners), "Escaping to the public gate returns inmates to their own cells");
            h.assertTrue(rollCall.containsAll(prisoners), "Both prisoners visit the yard and return to their cells");
            h.assertTrue(releasedThroughGates.containsAll(prisoners),"Each released player walks back through the double gate");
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
            h.assertTrue(!isOpen(h, city, NapoliPrison.OUTER_GATE) && !isOpen(h, city, NapoliPrison.INNER_GATE),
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

    private static boolean isOpen(GameTestHelper h, ServerLevel city, BlockPos at) {
        var state = city.getBlockState(at);
        if (!state.is(Blocks.IRON_DOOR))
            h.fail("Expected iron door at " + at + ", found " + state + " above " + city.getBlockState(at.below())
                    + " with chunk loaded=" + city.hasChunkAt(at));
        return state.getValue(DoorBlock.OPEN);
    }

    private static void move(ServerLevel city, ServerPlayer player, BlockPos at) {
        player.teleportTo(city, at.getX() + .5, at.getY(), at.getZ() + .5, Set.of(), 0, 0, true);
    }
}
