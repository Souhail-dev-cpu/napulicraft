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
            for (var p : CityLivingHomes.points(home)) h.assertTrue(CityAccessibility.connected(city, home.inside(), p.stand()), p.furniture() + " can be reached in " + home.id() + " at " + p.stand());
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
        var start = CityRoutes.nearestRoad(BlockPos.ZERO);
        var seen = new HashSet<Integer>(List.of(start.id()));
        var near = new ArrayList<CityRoutes.Node>(List.of(start));
        for (int i = 0; i < near.size(); i++) for (var n : CityRoutes.neighbours(near.get(i))) if (Math.abs(n.x()) < 400 && Math.abs(n.z()) < 400 && seen.add(n.id())) near.add(n);
        h.assertTrue(near.size() > 300, "The streets around the Plebiscito are connected: " + near.size());
        for (int x = -200; x <= 200; x += 37) for (int z = -200; z <= 200; z += 41) {
            var found = CityRoutes.nearest(new BlockPos(x, 64, z));
            long best = Long.MAX_VALUE;
            for (var n : near) best = Math.min(best, (long) (n.x() - x) * (n.x() - x) + (long) (n.z() - z) * (n.z() - z));
            h.assertTrue((long) (found.x() - x) * (found.x() - x) + (long) (found.z() - z) * (found.z() - z) <= best, "Nearest street at " + x + "," + z);
        }
        h.succeed();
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
        try {
            var world = java.nio.file.Files.createTempDirectory("napuli-move");
            var old = world.resolve("dimensions/napuli/napoli/data/fabric");
            java.nio.file.Files.createDirectories(old);
            java.nio.file.Files.createDirectories(world.resolve("players/data"));
            var id = java.util.UUID.randomUUID();
            var ids = net.minecraft.core.UUIDUtil.uuidToIntArray(id);
            var records = new net.minecraft.nbt.CompoundTag();
            var owners = new net.minecraft.nbt.CompoundTag(); owners.putIntArray("leone", ids); records.put("napuli:property_owners", owners);
            var journey = new net.minecraft.nbt.CompoundTag(); journey.putIntArray("position", new int[] {-310, 64, 57}); records.put("napuli:citizen_journeys", journey);
            records.putInt("napuli:napoli_version", 74);
            var data = new net.minecraft.nbt.CompoundTag(); data.put("fabric:attachments", records);
            var root = new net.minecraft.nbt.CompoundTag(); root.put("data", data);
            net.minecraft.nbt.NbtIo.writeCompressed(root, old.resolve("attachments.dat"));
            var player = new net.minecraft.nbt.CompoundTag(); player.putString("Dimension", "napuli:napoli"); player.putIntArray("UUID", ids);
            var file = world.resolve("players/data/" + id + ".dat");
            net.minecraft.nbt.NbtIo.writeCompressed(player, file);
            h.assertTrue(List.of("napuli:property_owners").equals(OldCityMove.move(world)), "Families and homes move, old coordinates do not");
            h.assertTrue(OldCityMove.move(world) == null, "The move happens once");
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
