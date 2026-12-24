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

/** Block streets by default, continuous slopes in the optional smooth city. */
public final class RealSlopeGameTest {
    @GameTest(maxTicks = 400) public void carsCanFollowTheChiaiaHairpinInBothDirections(GameTestHelper h) {
        var city = h.getLevel();
        var a = new BlockPos(-2444,66,686);
        var b = new BlockPos(-2455,71,688);
        RealCityFixture.draw(city, new BlockPos(-2478,0,649), new BlockPos(-2441,0,691));
        var route = CityRoutes.drive(a,b);
        h.assertTrue(route.stream().anyMatch(p -> p.getZ()<=653), "The two arms connect at the bend " + route);
        h.assertTrue(RealMap.get().items(-2460>>4,674>>4).stream().noneMatch(i -> i.x()==-2460 && i.z()==674),
                "Lamp post in the lane in front of Alimentari");
        drive(h,route);
        drive(h,route.reversed());
        h.succeed();
    }

    @GameTest(maxTicks = 400) public void carUsesTheDeckAndBoreInsteadOfTheGroundAboveOrBelow(GameTestHelper h) {
        for (var ends : List.of(List.of(new BlockPos(-15,134,-2634),new BlockPos(-16,134,-2610)),
                List.of(new BlockPos(-120,72,225),new BlockPos(-168,72,259)))) {
            var a=ends.getFirst();
            var b=ends.getLast();
            var route=CityRoutes.drive(a,b);
            h.assertTrue(route.size()>=2 && route.stream().allMatch(p -> Math.abs(p.getY()-a.getY())<=1),
                    "Wrong traffic level " + route);
            RealCityFixture.draw(h.getLevel(),new BlockPos(Math.min(a.getX(),b.getX())-3,0,a.getZ()-3),
                    new BlockPos(Math.max(a.getX(),b.getX())+3,0,b.getZ()+3));
            drive(h,route);
        }
        h.succeed();
    }

    private static void drive(GameTestHelper h, List<BlockPos> route) {
        var city=h.getLevel();
        var car=Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        car.configurePersonal(car.getUUID());
        car.setPos(Vec3.atBottomCenterOf(route.getFirst()));
        double start = RoadContact.support(city,car.getBoundingBox());
        h.assertTrue(Double.isFinite(start), "Missing start " + route.getFirst());
        car.setPos(car.getX(), start, car.getZ());
        car.setOnGround(true);
        h.assertTrue(city.noCollision(car,car.getBoundingBox()), "Blocked starting position " + car.position());
        int ticks=0;
        for (int i=1;i<route.size();i++) {
            var from=Vec3.atBottomCenterOf(route.get(i-1));
            var to=Vec3.atBottomCenterOf(route.get(i));
            var delta=to.subtract(from);
            int n=(int)Math.ceil(delta.horizontalDistance()/.39);
            car.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
            for (int k=1;k<=n;k++) {
                var want=from.lerp(to,(double)k/n);
                var previous=car.position();
                car.move(MoverType.SELF,new Vec3(delta.x/n,-.08,delta.z/n));
                if (car.position().subtract(want).horizontalDistance()>=.001 || Math.abs(car.getY()-want.y)>=3) {
                    var box=car.getBoundingBox().move(want.x-car.getX(),0,want.z-car.getZ());
                    var hits=new ArrayList<String>();
                    for (var hit:city.getBlockCollisions(car,box)) {
                        var p=BlockPos.containing(hit.bounds().getCenter());
                        hits.add(p.toShortString()+" "+city.getBlockState(p));
                    }
                    h.assertTrue(false,"Car blocked from "+previous+" at "+car.position()+" toward "+want
                            +" pavement "+RoadContact.support(city,box)+" obstacles "+hits+" on "+route);
                }
                ticks++;
            }
        }
        Napuli.LOGGER.info("[DRIVE] {} -> {} in {} moves", route.getFirst(),route.getLast(),ticks);
        car.discard();
    }

    @GameTest(maxTicks = 400) public void bridgesAndTunnelsKeepTheirSecondLevel(GameTestHelper h) {
        var city = h.getLevel();
        var map = RealMap.get();
        for (var p : List.of(new BlockPos(-15,71,-2626), new BlockPos(-930,155,-3063),
                new BlockPos(-139,9,239), new BlockPos(-2930,20,917), new BlockPos(-2972,29,738))) {
            var deck = p.above(RealNaplesGenerator.SEA);
            RealCityFixture.draw(city, deck, 0);
            var floor = city.getBlockState(deck);
            h.assertTrue(floor.is(RealGround.ASPHALT.getBlock()) || floor.is(RealGround.STRIPE.getBlock())
                    || floor.is(RealGround.BASOLI.getBlock()), "Missing second street level at " + deck);
            for (int i=2; i<=4; i++) h.assertTrue(city.getBlockState(deck.above(i)).isAir(), "Blocked at " + deck.above(i));
            int ground = map.ground(p.getX(),p.getZ());
            if (ground > p.getY()) {
                h.assertTrue(!city.getBlockState(deck.above(6)).isAir(), "Missing tunnel lining at " + deck);
                h.assertTrue(!city.getBlockState(deck.above(7)).isAir(), "Missing hill over " + deck);
            } else {
                h.assertTrue(ground+10 < p.getY() && map.outline(p.getX(),p.getZ()) >= p.getY(), "Missing raised span " + deck);
                h.assertTrue(!city.getBlockState(deck.below()).isAir(), "Missing soffit at " + deck);
            }
        }
        h.assertTrue(city.getBlockState(new BlockPos(-15,120,-2626)).isAir(), "The arch must have room underneath");
        h.succeed();
    }

    @GameTest public void neighbouringDoorwaysKeepTheirOwnLandings(GameTestHelper h) {
        var map = RealMap.get();
        h.assertTrue(map.ground(364,-2854)==86 && map.ground(361,-2863)==86 && map.ground(359,-2847)==75, "The landings meet the slopes");
        h.assertTrue(map.ground(-127,-1775)==75, "The courtyard meets the passage");
        h.assertTrue(!RealNaplesGenerator.halfStep(map,-3239,1527,map.surface(-3239,1527)), "The Donn'Anna arrival stays clear");
        var city = h.getLevel();
        for (var outside : List.of(new BlockPos(364,148,-2854),new BlockPos(361,148,-2863))) {
            RealCityFixture.draw(city,outside,outside.east(6));
            for (int i=1;i<=5;i++) {
                var at = outside.east(i+1).above(i);
                h.assertTrue(city.getBlockState(at).is(RealDecor.get("scala_di_marmo").getBlock()), "Missing landing step " + at);
            }
        }
        h.succeed();
    }

    @GameTest public void hillsidesKeepTheRoadAndItsMarkings(GameTestHelper h) {
        var map = RealMap.get();
        // Two adjacent asphalt cells on the hillside used to be eight metres apart.
        int high = map.ground(-4392, -3988), low = map.ground(-4392, -3989);
        h.assertTrue(high > 280 && Math.abs(high - low) <= 1, "The road stays on the hill without an eight-block jump");
        for (int x=-4401;x<=-4385;x++) for (int z=-3995;z<=-3983;z++) {
            int y = map.ground(x,z);
            h.assertTrue(Math.abs(y-map.ground(x+1,z))<=1 && Math.abs(y-map.ground(x,z+1))<=1, "Steep bank at "+x+","+z);
        }
        h.assertTrue(RealMap.roadHeight(-4392, -3988, 306) == high && RealMap.roadHeight(-4392, -3989, 298) == low,
                "The route table and the terrain agree above 255 metres");
        var city = h.getLevel();
        for (var point : List.of(new BlockPos(4, 0, -82), new BlockPos(129, 0, 54),
                new BlockPos(190, 0, 64), new BlockPos(586, 0, -459), new BlockPos(-483, 0, 501))) {
            int x = point.getX(), z = point.getZ();
            var at = point.atY(RealNaplesGenerator.SEA + map.ground(x, z));
            RealCityFixture.draw(city, at, 0);
            var paving = RealNaplesGenerator.paving(map.surface(x, z), x, z);
            h.assertTrue(city.getBlockState(at).is(paving.getBlock()) &&
                    city.getBlockState(at.above()).is(RealGround.half(paving).getBlock()), "Matching slab at " + at);
        }
        h.succeed();
    }

    @GameTest public void blockStreetsKeepSlabsWindowsAndDoorways(GameTestHelper h) {
        var city = h.getLevel();
        h.assertTrue(RealSlope.LEVELS.contains(RealNaples.LEVEL) == RealNaples.SMOOTH, "Rendering and collision modes agree");
        var start = h.absolutePos(new BlockPos(1, 2, 1));
        var step = start.east();
        var end = step.east().above();
        city.setBlock(start.below(), RealGround.ASPHALT, 2);
        city.setBlock(step.below(), RealGround.SIDEWALK, 2);
        city.setBlock(step, RealGround.half(RealGround.SIDEWALK), 2);
        city.setBlock(end.below(), RealGround.SIDEWALK, 2);
        for (var p : List.of(start, step.above(), end)) {
            city.setBlock(p, RealFacadeBlock.WAY, 2);
            city.setBlock(p.above(), RealFacadeBlock.WAY, 2);
        }
        var walker = NapoliResident.create(city, NapoliResident.Role.GENNARO, start, 0);
        walker.setPos(Vec3.atBottomCenterOf(step).add(0, 1, 0));
        walker.move(MoverType.SELF, new Vec3(0, -2, 0));
        h.assertTrue(Math.abs(walker.getY() - step.getY() - .5) < 1e-5, "Feet land on the flat slab");
        h.assertTrue(RealSlope.stand(city, walker.blockPosition()).equals(step.above()), "Routes start above the slab");
        h.assertTrue(PlayerNavigator.walking(city, start, end, 16).reached()
                && PlayerNavigator.walking(city, end, start, 16).reached(), "Both half steps are walkable through open entrances");
        city.setBlock(step, RealGround.SIDEWALK, 2);
        h.assertTrue(!RealSlope.joined(city, start, step.above()), "A full block is not a half step");
        h.assertTrue(RealFacadeBlock.WALL.isCollisionShapeFullBlock(city, start)
                && RealFacadeBlock.WINDOW.isCollisionShapeFullBlock(city, start)
                && RealFacadeBlock.WAY.getCollisionShape(city, start).isEmpty(), "Solid walls, glass and clear passages");
        h.succeed();
    }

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
