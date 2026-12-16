package dev.napuli;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The sloping streets: what is drawn is what feet and wheels stand on, without steps, hops or holes. */
public final class RealSlopeGameTest {
    private record Climb(int x, int z, int length, double metres) {}

    /** the steepest straight stretches eastwards around a square, with nothing standing on them */
    private static List<Climb> climbs(ServerLevel city, BlockPos centre, int radius, int length) {
        var all = new ArrayList<Climb>();
        for (int z = centre.getZ() - radius; z <= centre.getZ() + radius; z += 2) for (int x = centre.getX() - radius; x <= centre.getX() + radius - length; x += 3) {
            boolean free = true;
            for (int i = -1; i <= length && free; i++) for (int k = -2; k <= 2 && free; k++) {
                if (Float.isNaN(RealSlope.corner(x + i, z + k, 0))) { free = false; break; }
                int top = RealSlope.top(RealMap.get(), x + i, z + k);
                for (int up = 1; up <= 3 && free; up++) free = city.getBlockState(new BlockPos(x + i, top + up, z + k)).isAir();
                // one continuous surface: no retaining wall in between
                free &= i == length || Math.abs(RealSlope.corner(x + i, z + k, 1) - RealSlope.corner(x + i + 1, z + k, 0)) < .02;
                free &= k == 2 || Math.abs(RealSlope.corner(x + i, z + k, 2) - RealSlope.corner(x + i, z + k + 1, 0)) < .02;
            }
            if (free) all.add(new Climb(x, z, length, Math.abs(RealSlope.height(x + length - .5, z + .5) - RealSlope.height(x + .5, z + .5))));
        }
        all.sort(java.util.Comparator.comparingDouble(c -> -c.metres()));
        return all;
    }

    @GameTest(maxTicks = 300)
    public void feetAndWheelsFollowTheSlopeOfTheStreet(GameTestHelper h) {
        var city = h.getLevel().getServer().getLevel(Level.END);
        RealSlope.LEVELS.add(Level.END);
        h.runBeforeTestEnd(() -> RealSlope.LEVELS.remove(Level.END));
        var centre = NapoliAtlas.find("municipio").arrival();
        BlockPos low = centre.offset(-52, 0, -52), high = centre.offset(52, 0, 52);
        RealCityFixture.draw(city, low, high);
        RealCityFixture.keep(h, city, low, high);
        var climbs = climbs(city, centre, 46, 22);
        h.assertTrue(!climbs.isEmpty() && climbs.getFirst().metres() > 1, "Piazza Municipio has slopes to climb: " + climbs.stream().limit(1).toList());
        var road = climbs.getFirst();
        Napuli.LOGGER.info("[SLOPE] {} stretches, the steepest climbs {} m in {}", climbs.size(), road.metres(), road.length());
        var walker = NapoliResident.create(city, NapoliResident.Role.GENNARO, BlockPos.containing(road.x() + 2, 80, road.z()), 0);
        // the step of a player is lower than that of everybody else
        var tourist = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        var scooter = Napuli.MOTORINO.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        var car = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        car.setYRot(-90);
        scooter.setYRot(-90);
        for (Entity e : new Entity[] {walker, tourist, scooter, car}) for (double speed : new double[] {.11, .45}) for (int way : new int[] {1, -1}) follow(h, road, e, speed, way);

        // who falls on the slope stops on it, at its exact height
        double x = road.x() + road.length() / 2.0 + .3, z = road.z() + .7, ground = RealSlope.height(x, z);
        walker.setPos(x, ground + 2, z);
        walker.setOnGround(false);
        for (int i = 0; i < 40 && !walker.onGround(); i++) walker.move(MoverType.SELF, new Vec3(0, -.2, 0));
        h.assertTrue(walker.onGround() && Math.abs(walker.getY() - ground) < .02, "A fall ends on the surface that is drawn: " + (walker.getY() - ground));

        // and the mind of a resident leads him up without hopping
        var from = new Vec3(road.x() + 1.5, RealSlope.height(road.x() + 1.5, road.z() + .5), road.z() + .5);
        walker.setPos(from);
        h.assertTrue(city.addFreshEntity(walker), "The resident is on the street");
        h.runBeforeTestEnd(walker::discard);
        int goal = road.x() + road.length() - 3;
        double[] worst = {0};
        h.onEachTick(() -> {
            if (walker.isRemoved()) return;
            if (h.getTick() % 10 == 2 && !walker.getNavigation().isInProgress() && walker.getX() < goal - 1)
                walker.getNavigation().moveTo(goal + .5, CityStreets.walkingHeight(goal, road.z()) + 1, road.z() + .5, 1);
            double g = RealSlope.height(walker.getX(), walker.getZ());
            if (!Double.isNaN(g)) worst[0] = Math.max(worst[0], Math.abs(walker.getY() - g));
        });
        h.succeedWhen(() -> {
            h.assertTrue(walker.getX() > goal - 2, "The resident climbs the street, now at " + walker.position() + " towards " + goal + " path " + walker.getNavigation().getPath());
            h.assertTrue(worst[0] < .12, "He never leaves the ground: " + worst[0]);
        });
    }

    private static void follow(GameTestHelper h, Climb road, Entity e, double speed, int way) {
        double x = way > 0 ? road.x() + 2.5 : road.x() + road.length() - 2.5, z = road.z() + .5, end = way > 0 ? road.x() + road.length() - 2.5 : road.x() + 2.5;
        e.setPos(x, RealSlope.height(x, z), z);
        e.move(MoverType.SELF, new Vec3(0, -.08, 0));
        int steps = (int) (Math.abs(end - x) / speed);
        String who = e.getType().toShortString() + " at " + speed + (way > 0 ? " east" : " west");
        for (int i = 0; i < steps; i++) {
            double before = e.getX();
            e.move(MoverType.SELF, new Vec3(speed * way, -.08, 0));
            double off = e.getY() - RealSlope.height(e.getX(), e.getZ());
            h.assertTrue(Math.abs(e.getX() - before - speed * way) < 1e-4, who + " is stopped by the slope at " + e.position() + " off " + off);
            h.assertTrue(Math.abs(off) < .02, who + " leaves the ground by " + off + " at " + e.position());
            h.assertTrue(e.onGround(), who + " flies at " + e.position());
        }
    }

    @GameTest
    public void theSlopesStayCloseToTheBlocksAndVehiclesLeanWithThem(GameTestHelper h) {
        var map = RealMap.get();
        int cells = 0, joined = 0, seams = 0;
        double far = 0;
        var centre = NapoliAtlas.find("municipio").arrival();
        for (int x = centre.getX() - 400; x < centre.getX() + 400; x += 3) for (int z = centre.getZ() - 400; z < centre.getZ() + 400; z++) {
            if (Float.isNaN(RealSlope.corner(x, z, 0))) continue;
            cells++;
            int top = RealSlope.top(map, x, z);
            for (int i = 0; i < 4; i++) far = Math.max(far, Math.abs(RealSlope.corner(x, z, i) - top - 1));
            if (Float.isNaN(RealSlope.corner(x + 1, z, 0))) continue;
            joined++;
            if (Math.abs(RealSlope.corner(x, z, 1) - RealSlope.corner(x + 1, z, 0)) > .05) seams++;
        }
        Napuli.LOGGER.info("[SLOPE] {} cells, {} pairs, {} seams, farthest corner {}", cells, joined, seams, far);
        h.assertTrue(cells > 20000 && seams < joined * .06, "The streets are one surface: " + seams + " seams in " + joined);
        h.assertTrue(far < 1.5, "The surface stays near the blocks: " + far);
        var flat = new Vec3(0, .4, 1);
        var up = new RealSlope.Lean(.3f, 0, 0).apply(flat);
        h.assertTrue(up.y > flat.y + .2 && RealSlope.Lean.LEVEL.apply(flat) == flat, "The nose goes up with the street");
        h.succeed();
    }
}
