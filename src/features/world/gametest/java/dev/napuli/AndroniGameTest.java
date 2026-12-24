package dev.napuli;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.TreeSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;

/** Nobody may be shut in: every home, workplace and shop can be left on foot, block by block. */
public final class AndroniGameTest {
    /** open ground that goes on and on, by the map alone */
    private static boolean open(BlockPos from) {
        var map = RealMap.get();
        var seen = new HashSet<Long>(List.of(BlockPos.asLong(from.getX(), 0, from.getZ())));
        var queue = new ArrayList<BlockPos>(List.of(from));
        for (int i = 0; i < queue.size() && i < 12000; i++) for (var d : Direction.Plane.HORIZONTAL) {
            var at = queue.get(i);
            int x = at.getX() + d.getStepX(), z = at.getZ() + d.getStepZ();
            if (!map.inside(x, z) || map.buildingId(x, z) != 0 || map.surface(x, z) == RealMap.SEA || map.surface(x, z) == RealMap.POOL || Math.abs(map.ground(x, z) - map.ground(at.getX(), at.getZ())) > 1) continue;
            if (seen.add(BlockPos.asLong(x, 0, z))) queue.add(new BlockPos(x, at.getY(), z));
        }
        return queue.size() >= 12000;
    }
    /** what stands around a way that fails, for the log */
    private static void plan(ServerLevel city, RealPlaces.Unit unit, List<BlockPos> way) {
        var box = net.minecraft.world.level.levelgen.structure.BoundingBox.encapsulatingPositions(unit.path()).orElseThrow().inflatedBy(3);
        for (int y = box.minY(); y <= box.minY() + 1 + 3; y++) for (int z = box.minZ(); z <= box.maxZ(); z++) {
            var row = new StringBuilder("[ANDRONI] " + unit.id() + " y " + y + " z " + z + " from x " + box.minX() + " ");
            for (int x = box.minX(); x <= box.maxX(); x++) { var p = new BlockPos(x, y, z); row.append(!city.hasChunkAt(p) ? '?' : way.contains(p) ? PlayerNavigator.clear(city, p) ? 'o' : 'X' : city.getBlockState(p).isAir() ? '.' : PlayerNavigator.clear(city, p) ? ',' : '#'); }
            Napuli.LOGGER.info(row.toString());
        }
        for (var p : way) Napuli.LOGGER.info("[ANDRONI] {} {} {} on {}", unit.id(), p.toShortString(), city.getBlockState(p), city.getBlockState(p.below()));
    }
    private static BlockPos free(BlockPos from) { var way = Androni.out(from); return way.isEmpty() ? from : way.getLast(); }

    @GameTest(maxTicks = 400) public void everyPlaceOfTheGameLooksOnTheOpenCity(GameTestHelper h) {
        var shut = new TreeSet<String>();
        for (var unit : RealPlaces.units()) if (!open(free(unit.street()))) shut.add(unit.id());
        for (var home : NapoliMergellina.FAMILY) if (!open(free(home.unit().street()))) shut.add("family " + home.id());
        // the café beside San Ferdinando has its own test: its alley opens through the church
        for (var id : List.of("pizzeria", "totonno", "megaride", "partenope", "puteca", "sartoria", "mercato", "armeria")) if (!open(free(RealPlaces.shop(id).street()))) shut.add("shop " + id);
        h.assertTrue(shut.isEmpty(), "Places one cannot leave: " + shut);
        h.succeed();
    }

    @GameTest(maxTicks = 400) public void everyAndroneHasItsTwoArches(GameTestHelper h) {
        var map = RealMap.get();
        var bare = new ArrayList<String>();
        for (var p : Androni.all()) for (int end = 0; end < 2; end++) {
            int i = end == 0 ? 0 : p.length() - 1;
            boolean found = false;
            for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) {
                var lines = map.lines(p.x()[i] + a, p.z()[i] + b);
                if (lines == null) continue;
                for (int q = lines.first(RealMap.at(p.x()[i] + a, p.z()[i] + b)); q != 0; q = lines.next(q)) for (int k : lines.front(q).kind) if (k == (end == 0 ? RealFacades.CORTILE : RealFacades.ANDRONE)) found = true;
            }
            if (!found) bare.add(p.at(i).toShortString());
        }
        h.assertTrue(bare.isEmpty(), bare.size() + " walls without their arch: " + bare.subList(0, Math.min(8, bare.size())));
        h.succeed();
    }

    /** walks from point to point through the blocks; null when it works, else where it stops */
    private static String walk(ServerLevel city, List<BlockPos> way) {
        for (int i = 1; i < way.size(); i++) {
            BlockPos from = stand(city, way.get(i - 1)), to = stand(city, way.get(i));
            if (!PlayerNavigator.search(city, from, to, 30000).reached())
                return from.toShortString() + " -> " + to.toShortString() + " (" + city.getBlockState(to.below()).getBlock() + " / " + city.getBlockState(to).getBlock() + ")";
        }
        return null;
    }
    /** on the half step of a slope one stands higher */
    private static BlockPos stand(ServerLevel city, BlockPos p) { return PlayerNavigator.clear(city, p) || !city.getBlockState(p).getBlock().getDescriptionId().endsWith("_mezzo") ? p : p.above(); }
    private static void draw(ServerLevel city, List<BlockPos> way) { for (var p : way) RealCityFixture.draw(city, p, 6); }

    /** pieces of the city drawn on paper, without a world around them: thousands are checked in a minute */
    private static final class Paper {
        private final ServerLevel level;
        private final java.util.LinkedHashMap<Long, net.minecraft.world.level.chunk.ProtoChunk> sheets = new java.util.LinkedHashMap<>() {
            @Override protected boolean removeEldestEntry(java.util.Map.Entry<Long, net.minecraft.world.level.chunk.ProtoChunk> e) { return size() > 40; }
        };
        Paper(ServerLevel level) { this.level = level; }
        private net.minecraft.world.level.block.state.BlockState at(int x, int y, int z) {
            var chunk = sheets.computeIfAbsent(net.minecraft.world.level.ChunkPos.pack(x >> 4, z >> 4), k -> {
                var c = new net.minecraft.world.level.chunk.ProtoChunk(new net.minecraft.world.level.ChunkPos(x >> 4, z >> 4), net.minecraft.world.level.chunk.UpgradeData.EMPTY, net.minecraft.world.level.LevelHeightAccessor.create(-64, 640), level.palettedContainerFactory(), null);
                RealNaplesGenerator.build(new RealNaplesGenerator.Canvas(c));
                return c;
            });
            return chunk.getBlockState(new BlockPos(x, y, z));
        }
        private double top(int x, int y, int z) { var s = at(x, y, z).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO); return s.isEmpty() ? 0 : s.max(Direction.Axis.Y); }
        /** the height one stands at in this cell, NaN when one cannot */
        private double stand(int x, int y, int z) {
            double low = top(x, y, z);
            if (low > .5 || top(x, y + 1, z) > 0 || low > 0 && top(x, y + 2, z) > 0 || low == 0 && top(x, y - 1, z) == 0) return Double.NaN;
            return y + low;
        }
        /** how close one gets on foot, steps and jumps of a metre included */
        private int walk(BlockPos from, BlockPos to) {
            var seen = new HashSet<Long>();
            var queue = new java.util.ArrayDeque<BlockPos>();
            for (int y = 0; y < 2; y++) if (!Double.isNaN(stand(from.getX(), from.getY() + y, from.getZ()))) { queue.add(from.above(y)); seen.add(from.above(y).asLong()); break; }
            int best = 999;
            while (!queue.isEmpty()) {
                var p = queue.remove();
                int far = Math.abs(p.getX() - to.getX()) + Math.abs(p.getZ() - to.getZ());
                if (Math.abs(p.getY() - to.getY()) < 2) best = Math.min(best, far);
                if (best == 0) return 0;
                double h = stand(p.getX(), p.getY(), p.getZ());
                for (var d : Direction.Plane.HORIZONTAL) for (int e = 1; e >= -1; e--) {
                    var q = p.relative(d).above(e);
                    if (seen.contains(q.asLong()) || !Androni.near(q.getX(), q.getZ()) && RealMap.get().buildingId(q.getX(), q.getZ()) != 0) continue;
                    double k = stand(q.getX(), q.getY(), q.getZ());
                    if (Double.isNaN(k) || Math.abs(k - h) > 1.01 || k - h > .6 && top(p.getX(), p.getY() + 2, p.getZ()) > 0 || h - k > .6 && top(q.getX(), q.getY() + 2, q.getZ()) > 0) continue;
                    if (Math.abs(q.getX() - from.getX()) > 90 || Math.abs(q.getZ() - from.getZ()) > 90) continue;
                    seen.add(q.asLong());
                    queue.add(q);
                }
            }
            return best;
        }
    }

    @GameTest(maxTicks = 2000) public void theAndroniCanBeWalked(GameTestHelper h) {
        var paper = new Paper(h.getLevel());
        var all = Androni.all();
        var shut = new ArrayList<String>();
        int step = System.getenv("NAPULI_ANDRONI") != null ? 1 : 12, tried = 0;
        for (int i = 0; i < all.size(); i += step) {
            var p = all.get(i);
            tried++;
            int left = paper.walk(p.at(-1), p.at(p.length()));
            if (left > 0) shut.add(paper.at(p.at(-1).getX(), p.at(-1).getY(), p.at(-1).getZ()).getBlock() + " " + paper.at(p.at(p.length()).getX(), p.at(p.length()).getY(), p.at(p.length()).getZ()).getBlock() + " " + i + ": " + p.at(-1).toShortString() + " -> " + p.at(p.length()).toShortString() + " left " + left);
        }
        Napuli.LOGGER.info("[ANDRONI] shut {} of {}: {}", shut.size(), tried, shut);
        h.assertTrue(shut.isEmpty(), shut.size() + " of " + tried + " androni are blocked: " + shut.subList(0, Math.min(6, shut.size())));
        h.succeed();
    }

    /** the complaint this exists for: from the bed of a home on a courtyard, down the stairs and out into the street */
    @GameTest(maxTicks = 2000) public void fromEveryHomeOnACourtyardOneReachesTheStreet(GameTestHelper h) {
        var city = h.getLevel();
        var shut = new ArrayList<String>();
        int courtyards = 0;
        for (var unit : RealPlaces.units()) {
            var out = Androni.out(unit.street());
            if (out.isEmpty()) continue;
            courtyards++;
            RealCityFixture.draw(city, unit);
            draw(city, out);
            var way = new ArrayList<BlockPos>();
            way.add(unit.door().relative(RealRooms.out(unit).getOpposite()));
            way.addAll(unit.path().reversed());
            way.addAll(out);
            // a table on a corner of the way is walked around
            way.removeIf(q -> !way.getFirst().equals(q) && !PlayerNavigator.free(city, stand(city, q)));
            h.assertTrue(way.contains(out.getLast()), "The street in front of the androne is free: " + unit.id());
            var stop = walk(city, way);
            if (stop != null) { shut.add(unit.id() + ": " + stop); plan(city, unit, way); }
        }
        Napuli.LOGGER.info("[ANDRONI] {} homes and workplaces on a courtyard", courtyards);
        h.assertTrue(courtyards > 5 && shut.isEmpty(), "Cannot leave " + shut);
        h.succeed();
    }

    @GameTest(maxTicks = 400) public void aCityMadeBeforeOpensItsAndroniOnce(GameTestHelper h) {
        var city = h.getLevel();
        var p = Androni.all().get(RealPlaces.unit("corte") == null ? 0 : passage("corte"));
        var way = new ArrayList<BlockPos>();
        for (int k = -1; k <= p.length(); k++) way.add(p.at(k));
        draw(city, way);
        for (int k = 0; k < p.length(); k++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int y = 0; y < 4; y++) if (Androni.inside(p.x()[k] + a, p.z()[k] + b) && RealMap.get().buildingId(p.x()[k] + a, p.z()[k] + b) != 0) city.setBlock(p.at(k).offset(a, y, b), RealGround.PARETE, 2);
        // the passage itself: with more of the city drawn by other tests there may be another way round
        var middle = p.at(p.length() / 2);
        h.assertFalse(PlayerNavigator.free(city, stand(city, middle)), "The passage was closed for the test");
        var chunks = new HashSet<net.minecraft.world.level.chunk.LevelChunk>();
        for (var at : way) for (int a = -4; a <= 4; a += 8) for (int b = -4; b <= 4; b += 8) chunks.add(city.getChunkAt(at.offset(a, 0, b)));
        for (var chunk : chunks) h.assertFalse(Androni.renew(chunk), "A new city is not touched again");
        for (var chunk : chunks) { chunk.setAttached(Androni.BUILT, null); h.assertTrue(Androni.renew(chunk), "An old city is opened"); }
        var stop = walk(city, List.of(way.getFirst(), way.getLast()));
        h.assertTrue(stop == null && PlayerNavigator.free(city, stand(city, middle)), "Open again: " + stop);
        h.succeed();
    }
    private static int passage(String unit) {
        var last = Androni.out(RealPlaces.unit(unit).street()).getLast();
        for (int i = 0; i < Androni.all().size(); i++) { var p = Androni.all().get(i); if (p.at(p.length()).equals(last)) return i; }
        throw new IllegalStateException(unit);
    }

    @GameTest(maxTicks = 400) public void theCafeBesideTheChurchIsReached(GameTestHelper h) {
        var city = h.getLevel(); var from = RealPlaces.shop("caffe").street(); RealCityFixture.draw(city, from, 40);
        var to = CityRoutes.street(42, -178); var way = PlayerNavigator.search(city, stand(city, from), stand(city, to), 60000);
        h.assertTrue(way.reached(), "From the café to Via Chiaia");
        h.succeed();
    }

    /** ground floors: whoever opens an outer door finds two free steps behind it */
    @GameTest(maxTicks = 1200) public void nothingStandsBehindTheFrontDoors(GameTestHelper h) {
        var city = h.getLevel();
        var map = RealMap.get();
        var blocked = new ArrayList<String>();
        int doors = 0;
        for (var centre : List.of(new BlockPos(70, 84, -530), new BlockPos(-200, 100, -430), new BlockPos(1335, 90, -900), new BlockPos(-2690, 120, -100))) {
            RealCityFixture.draw(city, centre, 48);
            for (int x = centre.getX() - 44; x < centre.getX() + 44; x++) for (int z = centre.getZ() - 44; z < centre.getZ() + 44; z++) {
                if (map.wall(x, z) != RealMap.DOOR) continue;
                var b = map.building(x, z);
                var d = RealNaplesGenerator.dir(map.facing(x, z));
                if (b.kind() != 0 || !b.style().isEmpty() || map.buildingId(x + d.getStepX(), z + d.getStepZ()) != 0) continue;
                doors++;
                for (int e = 1; e <= 2; e++) {
                    var at = new BlockPos(x - d.getStepX() * e, RealNaplesGenerator.SEA + b.base() + 1, z - d.getStepZ() * e);
                    if (map.wall(at.getX(), at.getZ()) == 0 && map.buildingId(at.getX(), at.getZ()) == map.buildingId(x, z) && RealDecor.furniture(city.getBlockState(at))) blocked.add(at.toShortString() + " " + city.getBlockState(at).getBlock());
                }
            }
        }
        h.assertTrue(doors > 40 && blocked.isEmpty(), blocked.size() + " of " + doors + " doors are blocked: " + blocked.subList(0, Math.min(6, blocked.size())));
        h.succeed();
    }

    /** the screen and the phone ask for two places in turn: neither may throw away the way of the other */
    @GameTest public void theScreenAndThePhoneKeepTheirOwnWay(GameTestHelper h) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) { h.setBlock(x, 1, z, net.minecraft.world.level.block.Blocks.STONE); h.setBlock(x, 2, z, net.minecraft.world.level.block.Blocks.AIR); h.setBlock(x, 3, z, net.minecraft.world.level.block.Blocks.AIR); }
        var p = PhoneServicesGameTest.player(h, "navigatore");
        var start = h.absolutePos(new BlockPos(1, 2, 1));
        p.teleportTo(start.getX() + .5, start.getY(), start.getZ() + .5);
        BlockPos one = h.absolutePos(new BlockPos(6, 2, 1)), two = h.absolutePos(new BlockPos(1, 2, 6));
        h.assertTrue(PlayerNavigator.guide(p, one).target() != null && PlayerNavigator.guide(p, two).target() != null, "Both places can be reached");
        var way = PlayerNavigator.way(p, one);
        PlayerNavigator.guide(p, two);
        PlayerNavigator.guide(p, one);
        h.assertTrue(way == PlayerNavigator.way(p, one), "The way to the first place was forgotten");
        h.assertTrue(PlayerNavigator.step(p, one).getX() > start.getX() && PlayerNavigator.step(p, two).getZ() > start.getZ(), "Each way leads to its own place");
        h.succeed();
    }
}
