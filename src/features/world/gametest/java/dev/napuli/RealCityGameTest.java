package dev.napuli;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/** The 1:1 city: table of places, homes, streets and stops. */
public final class RealCityGameTest {
    @GameTest public void allHomesHaveDirectAccessAndWallBackedAppliances(GameTestHelper h) {
        int count=0;
        for (var unit : RealPlaces.units()) {
            if (!RealRooms.home(unit)) continue;
            count++;
            var plan=ApartmentPlan.of(unit);
            var entry=unit.door().relative(RealRooms.out(unit).getOpposite());
            var todo=new java.util.ArrayDeque<BlockPos>();
            var reached=new HashSet<BlockPos>();
            todo.add(entry);
            while (!todo.isEmpty()) {
                var at=todo.removeFirst();
                if (!unit.contains(at) || reached.contains(at)) continue;
                var cell=plan.cell(at.getX()-unit.x(),at.getZ()-unit.z());
                if (". |uR".indexOf(cell.piece())<0) continue;
                reached.add(at);
                for (var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) todo.add(at.relative(dir));
            }
            String label=unit.id()+" at "+entry;
            h.assertTrue(reached.contains(plan.bathroomDoor()) && plan.cell(entry.getX()-unit.x(),entry.getZ()-unit.z()).room()==CityLivingHomes.Room.LIVING,label);
            for (var point:plan.points()) h.assertTrue(reached.contains(point.stand()),label+" "+point);
            for (int i=0;i<4;i++) h.assertTrue(reached.contains(plan.meal(i)) && reached.contains(plan.hall(i)),label+" dining");
            for (var seat:plan.seats(false)) h.assertTrue(reached.contains(seat.stand()),label+" "+seat);
            h.assertTrue(reached.contains(plan.worktop().stand()) && reached.contains(plan.table().stand()),label+" kitchen");
            int doors=0;
            for (int x=0;x<unit.width();x++) for(int z=0;z<unit.depth();z++) {
                var cell=plan.cell(x,z);
                if (cell.piece()=='|') doors++;
                if ("FkKoOSM?Wi".indexOf(cell.piece())<0) continue;
                var block=unit.at(x,z);
                var rear=block.relative(cell.front().getOpposite());
                h.assertTrue(!unit.contains(rear) && !rear.equals(unit.door()) && reached.contains(block.relative(cell.front())),
                        label+" appliance "+block+" "+cell.piece());
            }
            h.assertTrue(doors==3,label+" one door per private room");
        }
        h.assertTrue(count>=150,"Complete housing catalogue");
        Napuli.LOGGER.info("Verified entire floor plan, access and working positions of {} apartments",count);
        h.succeed();
    }

    @GameTest public void oldDiningTableGainsTwoIndependentCovers(GameTestHelper h) {
        var world=h.getLevel();
        var top=h.absolutePos(new BlockPos(1,1,1));
        var origin=top.offset(-3,0,-7);
        var east=net.minecraft.core.Direction.EAST;
        var west=east.getOpposite();
        world.setBlock(top,RealDecor.get("tavolo"),2);
        world.setBlock(top.above(),RealInteriors.own("kit_tavola",net.minecraft.core.Direction.NORTH),2);
        world.setBlock(top.west(),RealInteriors.own("sedia_imbottita",east),2);
        world.setBlock(top.east(),RealInteriors.own("sedia_imbottita",west),2);
        world.setBlock(top.east(2),net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState(),2);
        DiningTables.layout(origin,world,false);
        h.assertTrue(world.getBlockState(top.east(2)).is(net.minecraft.world.level.block.Blocks.GOLD_BLOCK), "Custom furniture overwritten");
        world.setBlock(top.east(2),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),2);
        var seats=DiningTables.layout(origin,world,false);
        h.assertTrue(world.getBlockState(top.east()).is(RealDecor.get("tavolo").getBlock()), "Missing second half");
        for (var seat:seats.subList(0,2)) {
            h.assertTrue(world.getBlockState(seat.chair())==seat.chairState(), "Missing chair");
            h.assertTrue(world.getBlockState(seat.cover())==seat.setting(), "Cover facing away");
        }
        world.setBlock(top.above(),RealDecor.get("espresso_servito"),2);
        DiningTables.clear(world,seats.get(1));
        h.assertTrue(world.getBlockState(top.above())==RealInteriors.own("kit_tavola",west)
                && world.getBlockState(top.east().above())==RealInteriors.own("kit_tavola",east), "Incorrect reset");
        h.succeed();
    }

    @GameTest public void accessoriesFollowTheirSupport(GameTestHelper h) {
        var world = h.getLevel();
        var base = h.absolutePos(new BlockPos(1, 1, 1));
        var pos = base.above();
        record Pair(String base, String prop, double height) {}
        for (var pair : List.of(new Pair("tavolo", "kit_tavola", 12.6),
                new Pair("bancone", "kit_tavola", 15.4), new Pair("bancone", "fiori_in_vaso", 15.4),
                new Pair("bancone_vetrina", "kit_scrivania", 15.4), new Pair("scrivania", "computer_scrivania", 12),
                new Pair("banco_scuola", "kit_scrivania", 11.8), new Pair("comodino", "lampada_da_tavolo", 10),
                new Pair("altare", "candelabro", 15.2), new Pair("altare", "tabernacolo", 15.2))) {
            var prop = RealInteriors.own(pair.prop(), net.minecraft.core.Direction.NORTH);
            world.setBlock(base, RealDecor.get(pair.base()), 2);
            world.setBlock(pos, prop, 2);
            var axis = net.minecraft.core.Direction.Axis.Y;
            double bottom = world.getBlockState(pos).getShape(world, pos).min(axis);
            h.assertTrue(Math.abs(16 + bottom * 16 - pair.height()) < 0.001, "Gap at " + pair);
            world.setBlock(base, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
            h.assertTrue(world.getBlockState(pos).getShape(world, pos).min(axis) == 0, "Sunk into stone: " + pair);
        }
        h.succeed();
    }

    @GameTest public void everyHomeAndWorkplaceOfTheGameHasItsOwnRooms(GameTestHelper h) {
        var cells = new HashSet<Long>();
        for (var unit : RealPlaces.units()) for (int x = 0; x < unit.width(); x++) for (int z = 0; z < unit.depth(); z++)
            h.assertTrue(cells.add(unit.at(x, z).asLong()), "Two places share a room: " + unit.id());
        for (var home : CityLivingHomes.all()) h.assertTrue(CityLivingHomes.at(home.inside()) == home && CityLivingHomes.find(home.id()) == home, "The address leads home: " + home.id());
        for (var category : CityProfessions.Category.values()) h.assertTrue(category.unit() != null, "Each trade has its premises: " + category);
        h.succeed();
    }

    @GameTest(maxTicks = 400) public void homesHaveADoorASignAndFurnitureWithinReach(GameTestHelper h) {
        var city = h.getLevel();
        for (var home : List.of(CityLivingHomes.find("leone"), CityLivingHomes.PUBLIC_HOMES.getFirst(), DistrictLife.homes().getFirst())) {
            RealCityFixture.draw(city, home.unit());
            h.assertTrue(city.getBlockState(home.door()).getBlock() instanceof DoorBlock, "Front door of " + home.id());
            h.assertTrue(city.getBlockEntity(home.sign()) instanceof SignBlockEntity, "Name plate of " + home.id());
            h.assertTrue(CityAccessibility.connected(city, home.entrance(), home.inside()), "One walks in from the landing: " + home.id());
            int beds = 0;
            for (var p : CityLivingHomes.points(home)) {
                h.assertTrue(CityAccessibility.connected(city, home.inside(), p.stand()), p.furniture() + " can be reached in " + home.id() + " at " + p.stand());
                if (p.furniture() == CityLivingHomes.Furniture.BED) {
                    var state = city.getBlockState(p.block());
                    h.assertTrue(state.getBlock() instanceof net.minecraft.world.level.block.BedBlock
                            && city.getBlockState(p.block().relative(state.getValue(net.minecraft.world.level.block.BedBlock.FACING))).is(state.getBlock()), "A complete bed at " + p.block());
                    beds++;
                }
            }
            h.assertTrue(beds >= HousingCapacity.MAX_OCCUPANTS, "Enough beds for a full household in " + home.id());
        }
        h.succeed();
    }

    @GameTest(maxTicks = 400) public void workplacesCanBeUsed(GameTestHelper h) {
        var city = h.getLevel();
        for (var category : CityProfessions.Category.values()) {
            var unit = category.unit();
            RealCityFixture.draw(city, unit);
            var inside = unit.door().relative(RealRooms.out(unit).getOpposite());
            h.assertTrue(CityAccessibility.walkable(city, inside), "Inside of " + category);
            for (int room = 0; room < unit.cols() * unit.rows(); room++) {
                var at = unit.at(room % unit.cols() * 7 + 3, room / unit.cols() * 7 + 2);
                h.assertTrue(CityAccessibility.connected(city, inside, at), "Room " + room + " of " + category);
            }
        }
        h.succeed();
    }

    @GameTest public void theNearestStreetMatchesAnExhaustiveSearch(GameTestHelper h) {
        // A tunnel under the square belongs only to the driving network.
        checkNearest(h, true);
        checkNearest(h, false);
        h.succeed();
    }

    private static void checkNearest(GameTestHelper h, boolean car) {
        var start = car ? CityRoutes.nearestRoad(BlockPos.ZERO) : CityRoutes.nearest(BlockPos.ZERO);
        var seen = new HashSet<Integer>(List.of(start.id()));
        var near = new ArrayList<CityRoutes.Node>(List.of(start));
        for (int i = 0; i < near.size(); i++) {
            var next = car ? CityRoutes.neighbours(near.get(i)) : CityRoutes.onFoot(near.get(i));
            for (var n : next) if (Math.abs(n.x()) < 400 && Math.abs(n.z()) < 400 && seen.add(n.id())) near.add(n);
        }
        h.assertTrue(near.size() > 300, "The streets around the Plebiscito are connected: " + near.size());
        for (int x = -200; x <= 200; x += 37) for (int z = -200; z <= 200; z += 41) {
            var point = new BlockPos(x, 64, z);
            var found = car ? CityRoutes.nearestRoad(point) : CityRoutes.nearest(point);
            long best = Long.MAX_VALUE;
            for (var n : near) best = Math.min(best, distance(point,n,car));
            h.assertTrue(distance(point,found,car)==best, "Nearest street at " + point + " driving=" + car);
        }
    }

    private static long distance(BlockPos p, CityRoutes.Node n, boolean car) {
        long x=n.x()-p.getX(), z=n.z()-p.getZ();
        long y=car ? Math.max(0,Math.abs(n.position().getY()-p.getY())-2) : 0;
        return x*x + y*y + z*z;
    }

    @GameTest public void landmarksFollowTheRealMap(GameTestHelper h) {
        var ids = new HashSet<String>();
        for (var p : NapoliAtlas.PLACES) {
            h.assertTrue(ids.add(p.id()), "Stable place identifiers: " + p.id());
            var roof = RealMap.get().building(p.arrival().getX(), p.arrival().getZ());
            h.assertTrue(CityStreets.open(p.arrival().getX(), p.arrival().getZ()) || roof != null && roof.style().equals("galleria"), "One arrives in the open at " + p.id() + " " + p.arrival());
            h.assertTrue(!CityRoutes.between(NapoliMap.ENTRANCE, p.arrival()).isEmpty(), "Reachable from the centre: " + p.id());
        }
        h.assertTrue(CityStreets.walkingHeight(-1250, -600) > CityStreets.walkingHeight(0, 0) + 60, "The Vomero is a hill");
        h.assertTrue(CityStreets.water(400, 1500), "The gulf is south of the centre");
        h.succeed();
    }

    @GameTest(maxTicks = 400) public void metroStationsGoDownToTheirPlatforms(GameTestHelper h) {
        var city = h.getLevel();
        for (var id : List.of("municipio", "dante", "garibaldi")) {
            var stop = CityNetwork.stop(id);
            for (var p : List.of(stop.curb(), stop.lift(), stop.centre())) RealCityFixture.draw(city, p, 24);
            h.assertTrue(CityAccessibility.walkable(city, stop.entrance()), "Street entrance of " + id + ": " + city.getBlockState(stop.entrance()) + " on " + city.getBlockState(stop.entrance().below()));
            h.assertTrue(!city.getBlockState(stop.sign()).isAir(), "The stop has its clickable sign: " + id + " " + stop.sign());
            for (var line : CityNetwork.lines()) if (line.mode() == CityNetwork.Mode.METRO && line.stops().contains(id))
                h.assertTrue(CityAccessibility.connected(city, stop.entrance().atY(line.level() + 1), stop.boarding(line)), "From the lift to the platform of " + line.id() + " in " + id);
        }
        h.succeed();
    }

    @GameTest(maxTicks = 400) public void trainsHaveRoomInTheTunnel(GameTestHelper h) {
        var city = h.getLevel();
        var line = CityNetwork.line("M1");
        for (int tick = 0; tick < 400; tick += 4) {
            var at = CityNetwork.sample(line, 0, tick).point();
            RealCityFixture.draw(city, BlockPos.containing(at), 4);
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 0; y <= 2; y++) {
                var p = BlockPos.containing(at.x + x, at.y + .5 + y, at.z + z);
                h.assertTrue(city.getBlockState(p).getCollisionShape(city, p).isEmpty(), "Train clearance after " + tick + " ticks at " + p + ": " + city.getBlockState(p));
            }
        }
        h.succeed();
    }

    @GameTest public void anOldWorldMovesToTheNewCityOnce(GameTestHelper h) {
        testMove(h,false);
    }

    @GameTest public void aPreviewVisitDoesNotPreventTheMove(GameTestHelper h) {
        testMove(h,true);
    }

    @GameTest public void livePropertyTitlesSurviveAnOldWorldImport(GameTestHelper h) {
        try {
            var world = java.nio.file.Files.createTempDirectory("napuli-live");
            var dimensions = world.resolve("dimensions/napuli");
            for (var name : List.of("napoli", "napoli_reale")) {
                var dir = java.nio.file.Files.createDirectories(dimensions.resolve(name).resolve("data/fabric"));
                var root = new net.minecraft.nbt.CompoundTag();
                var data = new net.minecraft.nbt.CompoundTag();
                var attachments = new net.minecraft.nbt.CompoundTag();
                var titles = new net.minecraft.nbt.CompoundTag();
                titles.putIntArray("leone", new int[]{1, 2, 3, name.equals("napoli") ? 4 : 5});
                attachments.put("napuli:property_owners", titles);
                data.put("fabric:attachments", attachments);
                root.put("data", data);
                net.minecraft.nbt.NbtIo.writeCompressed(root, dir.resolve("attachments.dat"));
            }
            var file = dimensions.resolve("napoli_reale/data/fabric/attachments.dat");
            var before = java.nio.file.Files.readAllBytes(file);
            h.assertTrue(OldCityMove.move(world).isEmpty(), "Keep the live registry");
            h.assertTrue(java.util.Arrays.equals(before, java.nio.file.Files.readAllBytes(file)), "No overwrite");
            h.assertTrue(OldCityMove.move(world) == null, "No repeat import");
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        h.succeed();
    }

    @GameTest public void travelAvoidsFloodedBlockedAndUnsupportedReturns(GameTestHelper h) {
        var city = h.getLevel();
        var at = h.absolutePos(new BlockPos(2, 2, 2));
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        city.setBlock(at.below(), stone, 2);
        city.setBlock(at, air, 2);
        city.setBlock(at.above(), air, 2);
        h.assertTrue(at.equals(NapoliMap.safeNearby(city, at)), "An intact origin is preferred");
        city.setBlock(at.above(), stone, 2);
        h.assertTrue(!NapoliMap.safeStanding(city, at), "Head blocked");
        city.setBlock(at.above(), air, 2);
        city.setBlock(at, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 2);
        city.setBlock(at.east().below(), stone, 2);
        var alternate = NapoliMap.safeNearby(city, at);
        h.assertTrue(alternate != null && !at.equals(alternate) && NapoliMap.safeStanding(city, alternate), "Dry alternative");
        city.setBlock(at, air, 2);
        city.setBlock(at.below(), air, 2);
        h.assertTrue(!NapoliMap.safeStanding(city, at), "No floor");
        h.succeed();
    }

    private void testMove(GameTestHelper h, boolean preview) {
        try {
            var world = java.nio.file.Files.createTempDirectory("napuli-move");
            var old = world.resolve("dimensions/napuli/napoli/data/fabric");
            java.nio.file.Files.createDirectories(old);
            java.nio.file.Files.createDirectories(world.resolve("players/data"));
            var id = java.util.UUID.randomUUID();
            var ids = net.minecraft.core.UUIDUtil.uuidToIntArray(id);
            var records = new net.minecraft.nbt.CompoundTag();
            var owners = new net.minecraft.nbt.CompoundTag(); owners.putIntArray("leone", ids); records.put("napuli:property_owners", owners);
            var resident = new NapoliCivicLife.Citizen(java.util.UUID.randomUUID(), "Rosa", true, -220, 73,
                    NapoliCivicLife.Job.BAKER.ordinal(), "", "leone", "", true);
            var census = new NapoliCivicLife.Census(12, List.of(resident));
            var ops = net.minecraft.nbt.NbtOps.INSTANCE;
            records.put("napuli:civic_census", NapoliCivicLife.Census.CODEC.encodeStart(ops, census).getOrThrow());
            records.putIntArray("napuli:demographic_arrivals", new int[]{8, 24});
            records.putIntArray("napuli:demographic_settled", new int[]{17});
            records.put("napuli:citizen_transport_tickets", new net.minecraft.nbt.CompoundTag());
            var journey = new net.minecraft.nbt.CompoundTag(); journey.putIntArray("position", new int[] {-310, 64, 57}); records.put("napuli:citizen_journeys", journey);
            records.putInt("napuli:napoli_version", 74);
            var data = new net.minecraft.nbt.CompoundTag(); data.put("fabric:attachments", records);
            var root = new net.minecraft.nbt.CompoundTag(); root.put("data", data);
            net.minecraft.nbt.NbtIo.writeCompressed(root, old.resolve("attachments.dat"));
            var dest=world.resolve("dimensions/napuli/napoli_reale/data/fabric/attachments.dat");
            if (preview) {
                java.nio.file.Files.createDirectories(dest.getParent());
                var existing = root.copy();
                var extras = new net.minecraft.nbt.CompoundTag();
                extras.putInt("other:preview",123);
                existing.getCompoundOrEmpty("data").put("fabric:attachments",extras);
                net.minecraft.nbt.NbtIo.writeCompressed(existing,dest);
            }
            var player = new net.minecraft.nbt.CompoundTag(); player.putString("Dimension", "napuli:napoli"); player.putIntArray("UUID", ids);
            var file = world.resolve("players/data/" + id + ".dat");
            net.minecraft.nbt.NbtIo.writeCompressed(player, file);
            h.assertTrue(java.util.Set.of("napuli:property_owners", "napuli:civic_census", "napuli:demographic_settled")
                    .equals(java.util.Set.copyOf(OldCityMove.move(world))), "Keep identities and homes, release old visitors and journeys");
            h.assertTrue(OldCityMove.move(world) == null, "The move happens once");
            var saved = net.minecraft.nbt.NbtIo.readCompressed(dest, net.minecraft.nbt.NbtAccounter.unlimitedHeap())
                    .getCompoundOrEmpty("data").getCompoundOrEmpty("fabric:attachments");
            if (preview) {
                h.assertTrue(saved.getIntOr("other:preview",0)==123 && saved.contains("napuli:property_owners"),"Keep both preview data and old property titles");
            }
            var restored = NapoliCivicLife.Census.CODEC.parse(ops, saved.get("napuli:civic_census")).getOrThrow();
            var person = restored.people().getFirst();
            h.assertTrue(!person.spawned() && person.materialized().equals(resident) && restored.day() == census.day(),
                    "The same resident can appear again without losing age, address, job or savings");
            var original = net.minecraft.nbt.NbtIo.readCompressed(old.resolve("attachments.dat"), net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            h.assertTrue(NapoliCivicLife.Census.CODEC.parse(ops, original.getCompoundOrEmpty("data").getCompoundOrEmpty("fabric:attachments")
                    .get("napuli:civic_census")).getOrThrow().equals(census), "The old census remains untouched");
            var moved = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            h.assertTrue(moved.getStringOr("Dimension", "").equals("napuli:napoli_reale"), "The player wakes up in the new city");
            h.assertTrue(CityLivingHomes.find("leone").contains(BlockPos.containing(moved.getListOrEmpty("Pos").getDoubleOr(0, 0), moved.getListOrEmpty("Pos").getDoubleOr(1, 0), moved.getListOrEmpty("Pos").getDoubleOr(2, 0))), "A home owner is at home");
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        h.succeed();
    }

    @GameTest public void theAqueductLeadsToTheCrypt(GameTestHelper h) {
        var city = h.getLevel();
        RealCityFixture.draw(city, NapoliMap.CRYPT, 40);
        h.assertTrue(CityAccessibility.connected(city, NapoliCast.TUNNEL_START, NapoliMap.CRYPT), "A passage connects the aqueduct and the crypt");
        h.succeed();
    }
}
