package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.server.level.ServerPlayer;

public final class VehicleMechanicsGameTest {
    @GameTest(structure="napuli:police_arena") public void aRoadSlabClimbsWithTheCarButARealWallStopsIt(GameTestHelper h) {
        floor(h);
        var city=h.getLevel();
        var base=h.absolutePos(new BlockPos(7,20,7));
        for (int x=-2;x<=5;x++) for (int z=-2;z<=2;z++) {
            var p=base.offset(x,0,z);
            city.setBlockAndUpdate(p,RealGround.ASPHALT);
            if (x>=2) {
                city.setBlockAndUpdate(p.above(),RealGround.BASOLI);
                city.setBlockAndUpdate(p.above(2),RealGround.half(RealGround.BASOLI));
            }
        }
        var car=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
        car.configurePersonal(car.getUUID());
        var start=Vec3.atBottomCenterOf(base.above());
        car.setPos(start);
        car.setOnGround(true);
        for (int i=0;i<6;i++) car.move(MoverType.SELF,new Vec3(.25,-.08,0));
        h.assertTrue(car.position().distanceTo(start.add(1.5,1.5,0))<.001,"Tyres climb the slab " + car.position());
        for (int i=0;i<6;i++) car.move(MoverType.SELF,new Vec3(-.25,-.08,0));
        h.assertTrue(car.position().distanceTo(start)<.001,"No airborne tick on the descent " + car.position());
        for (int y=1;y<=3;y++) city.setBlockAndUpdate(base.offset(2,y,0),Blocks.STONE.defaultBlockState());
        for (int i=0;i<6;i++) car.move(MoverType.SELF,new Vec3(.25,-.08,0));
        h.assertTrue(car.getX()<start.x+.5 && car.getY()==start.y,"Assistance must respect solid walls");
        car.discard();
        h.succeed();
    }

    @GameTest(structure="napuli:police_arena") public void aPersonalCarCanBePlacedDrivenPackedAndPlacedAgain(GameTestHelper h) {
        floor(h);
        var city = h.getLevel();
        var owner = PhoneServicesGameTest.player(h, "CarOwner");
        var other = PhoneServicesGameTest.player(h, "CarVisitor");
        placePlayer(h, owner, 4, 8, -90);
        placePlayer(h, other, 11, 12, 0);
        var item = new ItemStack(Napuli.CAR_ITEM);
        owner.setItemInHand(InteractionHand.MAIN_HAND, item);
        var ground = h.absolutePos(new BlockPos(8, 20, 8));
        city.setBlockAndUpdate(ground.above(2), Blocks.STONE.defaultBlockState());
        h.assertTrue(!useCar(owner, ground).consumesAction() && item.getCount() == 1, "A ceiling that hits the car keeps the item intact");
        city.setBlockAndUpdate(ground.above(2), Blocks.AIR.defaultBlockState());
        h.assertTrue(useCar(owner, ground).consumesAction() && item.isEmpty(), "A clear street deploys the car and consumes one item");
        var car = city.getEntitiesOfClass(CityVehicle.class, new net.minecraft.world.phys.AABB(ground).inflate(4),
                candidate -> candidate.isOwner(owner)).getFirst();
        h.runBeforeTestEnd(car::discard);
        h.assertTrue(!VehicleTheft.eligible(car) && !other.startRiding(car) && owner.startRiding(car)
                && car.getControllingPassenger() == owner, "The owner drives the personal car without stealing it");
        owner.stopRiding();
        car.setHealth(car.getMaxHealth() * .41f);
        placePlayer(h, owner, 4, 8, -90);
        placePlayer(h, other, 10, 10, 0);
        h.assertTrue(!CarItem.pack(other, car) && CarItem.pack(owner, car) && car.isRemoved(), "Only the owner can pack the parked car");
        var inventory = owner.getInventory();
        var recovered = inventory.getNonEquipmentItems().stream().filter(stack -> stack.is(Napuli.CAR_ITEM)).findFirst().orElseThrow();
        if (owner.getMainHandItem() != recovered) {
            int slot = inventory.findSlotMatchingItem(recovered);
            inventory.setItem(slot, ItemStack.EMPTY);
            owner.setItemInHand(InteractionHand.MAIN_HAND, recovered);
        }
        h.assertTrue(useCar(owner, ground).consumesAction(), "The packed car can be placed again");
        var unpacked = city.getEntitiesOfClass(CityVehicle.class, new net.minecraft.world.phys.AABB(ground).inflate(4),
                candidate -> candidate.isOwner(owner)).getFirst();
        h.runBeforeTestEnd(unpacked::discard);
        h.assertTrue(Math.abs(unpacked.mechanics().condition()-.41f)<.001f, "Redeployment retains the actual damage");
        other.push(unpacked);
        h.assertTrue(unpacked.getDeltaMovement().horizontalDistanceSqr()==0, "A pedestrian cannot shove a parked car out of its bay");
        h.succeed();
    }

    @GameTest(structure="napuli:police_arena", maxTicks=700, padding=28)
    public void aTowTruckLeavesTheWorkshopAndRepairsAModeratelyDamagedCarOnSite(GameTestHelper h) {
        towVisit(h, Napuli.CITY_VEHICLE, .40f, false);
    }

    @GameTest(structure="napuli:police_arena", maxTicks=1100, padding=28)
    public void aTowTruckDeliversASeverelyDamagedScooterToTheWorkshop(GameTestHelper h) {
        towVisit(h, Napuli.MOTORINO, .08f, true);
    }

    @GameTest(structure="napuli:police_arena", maxTicks=1100, padding=28)
    public void aTowTruckDeliversASeverelyDamagedCarToTheWorkshop(GameTestHelper h) {
        towVisit(h, Napuli.CITY_VEHICLE, .08f, true);
    }

    @GameTest(structure = "napuli:police_arena", maxTicks = 900, padding = 28)
    public void aMechanicRepairsOnFootWhenNoRampCanReachTheWreck(GameTestHelper h) {
        towVisit(h, Napuli.CITY_VEHICLE, .08f, false, true);
    }

    @GameTest(structure="napuli:police_arena", maxTicks=1200, padding=32)
    public void impoundedCarMustTravelOnTheFlatbedBeforeIntake(GameTestHelper h) {
        towVisit(h, Napuli.CITY_VEHICLE, .85f, true, false, true);
    }

    @GameTest(structure="napuli:police_arena", maxTicks=1400, padding=32)
    public void nextCallAfterRoadsideRepairSkipsTheWorkshop(GameTestHelper h) {
        consecutiveCalls(h, false, false);
    }

    @GameTest(structure="napuli:police_arena", maxTicks=1400, padding=32)
    public void nextCallDivertsAnEmptyTruckAlreadyDrivingHome(GameTestHelper h) {
        consecutiveCalls(h, false, true);
    }

    @GameTest(structure="napuli:police_arena", maxTicks=1700, padding=32)
    public void nextCallWaitsForUnloadingAndWorkshopRepair(GameTestHelper h) {
        consecutiveCalls(h, true, false);
    }

    private static void consecutiveCalls(GameTestHelper h, boolean tow, boolean late) {
        var city = h.getLevel();
        var bay = h.absolutePos(new BlockPos(10, 106, 5));
        var firstStop = bay.south(28);
        var secondStop = firstStop.east(16);
        var min = bay.offset(-9, -1, -5);
        var max = secondStop.offset(8, -1, 8);
        for (var at : BlockPos.betweenClosed(min, max)) city.setBlockAndUpdate(at, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        var forced = ChunkPos.rangeClosed(ChunkPos.containing(min), ChunkPos.containing(max))
                .filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false)));
        var first = PhoneServicesGameTest.player(h, "FirstDriver");
        var next = PhoneServicesGameTest.player(h, "NextRider");
        var car = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT);
        var bike = Napuli.MOTORINO.create(city, EntitySpawnReason.EVENT);
        car.configurePersonal(first.getUUID());
        bike.setAttached(ScooterGarage.OWNER, next.getUUID());
        for (var p : List.of(first, next)) {
            var feet = Vec3.atBottomCenterOf(p == first ? firstStop.west(4) : secondStop.east(4));
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(city, feet.x, feet.y, feet.z, Set.of(), 0, 0, true);
            NapoliStreet.credit(p, 100 - NapoliStreet.cash(p));
        }
        for (var vehicle : List.<Mob>of(car, bike)) {
            var at = Vec3.atBottomCenterOf(vehicle == car ? firstStop : secondStop);
            vehicle.snapTo(at.x, at.y, at.z, 0, 0);
            vehicle.setHealth(vehicle.getMaxHealth() * (tow && vehicle == car ? .08f : .45f));
            city.addFreshEntity(vehicle);
        }
        var truckId = RoadsideMechanic.identity(bay);
        var crew = new NapoliResident[1];
        var original = new CityVehicle[1];
        var queued = new boolean[1];
        var repairedAt = new Vec3[1];
        h.runBeforeTestEnd(() -> {
            if (crew[0] != null) crew[0].discard();
            if (original[0] != null) original[0].discard();
            car.discard();
            bike.discard();
        });
        h.assertTrue(RoadsideMechanic.request(first), "First customer books a repair");
        h.onEachTick(() -> {
            if (city.getGameTime() % 10 == 0) RoadsideMechanic.dispatch(city, bay, List.of(next, first));
            if (!(city.getEntity(truckId) instanceof CityVehicle truck)) return;
            if (original[0] == null) {
                original[0] = truck;
                crew[0] = (NapoliResident)truck.getFirstPassenger();
            }
            h.assertTrue(truck == original[0] && crew[0].isAlive(), "The same crew keeps working");
            if (repairedAt[0] == null && car.mechanics().condition() >= 1) repairedAt[0] = truck.position();
            boolean returning = repairedAt[0] != null && truck.position().distanceToSqr(repairedAt[0]) > 4 * 4;
            if (!queued[0] && (late ? returning : tow ? car.getVehicle() == truck : !crew[0].isPassenger())) {
                h.assertTrue(RoadsideMechanic.request(next), "Second customer calls during the first job or empty return");
                queued[0] = true;
            }
            if (queued[0] && repairedAt[0] == null) {
                h.assertTrue(RoadsideMechanic.pending(next) && NapoliStreet.cash(next) == 100
                        && VehicleMechanics.of(bike).condition() < 1, "The next call cannot interrupt the current job");
            }
            if (!tow && repairedAt[0] != null && RoadsideMechanic.pending(next))
                h.assertTrue(truck.getZ() > bay.getZ() + 10, "The empty truck goes directly to the second customer");
        });
        h.succeedWhen(() -> {
            h.assertTrue(queued[0] && repairedAt[0] != null && VehicleMechanics.of(bike).condition() >= 1,
                    "Both jobs finish with the same truck, last position " + (original[0] == null ? null : original[0].blockPosition()));
            h.assertTrue(crew[0].distanceToSqr(bike) < 5 * 5 && !car.isPassenger()
                    && (tow ? bay.distToCenterSqr(car.position()) < 10 * 10 : firstStop.distToCenterSqr(car.position()) < 2),
                    "The original mechanic repairs the scooter after completing the first repair in the right place");
            for (var p : List.of(first, next)) h.assertTrue(!RoadsideMechanic.pending(p)
                    && NapoliStreet.cash(p) == 100 - RoadsideMechanic.PRICE, "Each customer pays once");
        });
    }

    private static void towVisit(GameTestHelper h, EntityType<? extends Mob> type, float initialCondition, boolean tow) {
        towVisit(h, type, initialCondition, tow, false);
    }

    private static void towVisit(GameTestHelper h, EntityType<? extends Mob> type, float initialCondition, boolean tow,
                                 boolean blockedRamp) {
        towVisit(h, type, initialCondition, tow, blockedRamp, false);
    }

    private static void towVisit(GameTestHelper h, EntityType<? extends Mob> type, float initialCondition, boolean tow,
                                 boolean blockedRamp, boolean impound) {
        var city = h.getLevel();
        var bay = h.absolutePos(new BlockPos(9, 131, 4));
        var parked = h.absolutePos(new BlockPos(9, 131, 30));
        for (int x=0; x<=18; x++) for (int z=0; z<=38; z++) {
            var ground = h.absolutePos(new BlockPos(x, 130, z));
            city.setBlockAndUpdate(ground, Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        }
        for (int z=0; z<=8; z++) for (int x=5; x<=13; x++) {
            h.setBlock(x,135,z,Blocks.STONE_BRICKS);
            if (x==5 || x==13 || z==0) for (int y=131; y<135; y++) h.setBlock(x,y,z,Blocks.STONE_BRICKS);
        }
        if (blockedRamp) for (var direction : Direction.Plane.HORIZONTAL) {
            for (int distance = 5; distance <= 7; distance++) {
                var column = new BlockPos(9, 131, 30).relative(direction, distance);
                for (int rise = 0; rise < 4; rise++) h.setBlock(column.above(rise), Blocks.STONE);
            }
        }
        var forced = ChunkPos.rangeClosed(ChunkPos.containing(h.absolutePos(new BlockPos(0,130,0))),
                ChunkPos.containing(h.absolutePos(new BlockPos(18,130,38))))
                .filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false)));
        var owner = PhoneServicesGameTest.player(h, impound ? "PoundDriver" : !tow ? "RoadsideDriver" : type == Napuli.MOTORINO ? "WorkshopRider" : "WorkshopDriver");
        var stand = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(13, 131, 34)));
        owner.setGameMode(GameType.SURVIVAL);
        owner.teleportTo(city, stand.x, stand.y, stand.z, Set.of(), 0, 0, true);
        NapoliStreet.credit(owner, 100-NapoliStreet.cash(owner));
        var cargo = type.create(city, EntitySpawnReason.EVENT);
        var at = Vec3.atBottomCenterOf(parked);
        cargo.snapTo(at.x, at.y, at.z, 0, 0);
        if (cargo instanceof CityVehicle car) car.configurePersonal(owner.getUUID());
        else cargo.setAttached(ScooterGarage.OWNER, owner.getUUID());
        cargo.setHealth(cargo.getMaxHealth() * initialCondition);
        city.addFreshEntity(cargo);
        var id = cargo.getUUID();
        var truckId = RoadsideMechanic.identity(bay);
        h.runBeforeTestEnd(() -> {
            if (city.getEntity(truckId) instanceof CityVehicle truck) {
                for (var passenger : List.copyOf(truck.getPassengers())) if (passenger instanceof NapoliResident) passenger.discard();
                for (var worker : city.getEntitiesOfClass(NapoliResident.class, truck.getBoundingBox().inflate(12), RoadsideMechanic::assigned)) worker.discard();
                truck.discard();
            }
            cargo.discard();
        });
        if (!impound) h.assertTrue(RoadsideMechanic.request(owner) && !RoadsideMechanic.request(owner), "The player books exactly one visit");
        h.runAtTickTime(35, () -> {
            h.assertTrue(RoadDriving.fits(city, bay, VehicleCabin.TOW_TRUCK.width(), VehicleCabin.TOW_TRUCK.height()), "The workshop bay fits the truck");
            h.assertTrue(city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(bay)), "The workshop bay ticks before dispatch");
            h.assertTrue(city.getEntity(truckId) != null || ResidentArrival.unobserved(city, bay), "The workshop bay is out of the player's view before dispatch");
        });
        var firstTruckPosition = new Vec3[1];
        var previousTruckPosition = new Vec3[1];
        var fastestTruckStep = new double[1];
        var movedWithCargo = new boolean[1];
        var enteredWorkshop = new boolean[1];
        h.onEachTick(() -> {
            if (city.getGameTime() % 10 == 0) {
                if (!impound) RoadsideMechanic.dispatch(city, bay, List.of(owner));
                else if (firstTruckPosition[0]==null) RoadsideMechanic.impound(city,(CityVehicle)cargo,owner,bay);
            }
            if (!(city.getEntity(truckId) instanceof CityVehicle truck)) return;
            if (firstTruckPosition[0] == null) {
                firstTruckPosition[0] = truck.position();
                h.assertTrue(bay.distToCenterSqr(truck.position()) < 2 && owner.distanceToSqr(truck) > 16 * 16,
                        "The truck and driver first appear at their workshop");
                h.assertTrue(truck.getFirstPassenger() instanceof NapoliResident, "A mechanic drives the truck");
            }
            if (previousTruckPosition[0] != null && !movedWithCargo[0]) {
                double step = truck.position().subtract(previousTruckPosition[0]).horizontalDistance();
                fastestTruckStep[0] = Math.max(fastestTruckStep[0], step / (city.isRaining() ? .76 : 1));
            }
            previousTruckPosition[0] = truck.position();
            if (cargo.getVehicle() == truck && truck.winchProgress() >= 1 && cargo.distanceToSqr(at) > 12 * 12) movedWithCargo[0] = true;
            if (tow && !cargo.isPassenger() && bay.distToCenterSqr(cargo.position()) < 8 * 8 && cargo.distanceToSqr(at) > 12 * 12) enteredWorkshop[0] = true;
            if (impound && !enteredWorkshop[0])
                h.assertTrue(Patente.pound(owner).isEmpty() && cargo.isAlive(),"No remote impound before unloading");
            if (!impound && tow && !enteredWorkshop[0]) h.assertTrue(VehicleMechanics.of(cargo).condition() < .20f && NapoliStreet.cash(owner)==100,
                    "A severe wreck retains its damage and the player pays nothing during transport");
        });
        h.succeedWhen(() -> {
            var truck = city.getEntity(truckId);
            if (impound) {
                h.assertTrue(movedWithCargo[0] && enteredWorkshop[0] && city.getEntity(id)==null && Patente.pound(owner).size()==1,
                        "The same car rides the truck all the way to intake, truck="+truck+" car="+cargo);
                h.assertTrue(NapoliStreet.cash(owner)==100,"No repair charged for an impound");
                return;
            }
            h.assertTrue(VehicleMechanics.of(cargo).condition() >= 1,
                    "The original vehicle is repaired, condition=" + VehicleMechanics.of(cargo).condition() + ", cargo=" + cargo.blockPosition()
                            + ", bay=" + bay + ", wanted=" + RoadsideMechanic.pending(owner) + ", truck=" + (truck == null ? "absent" : truck.blockPosition()));
            h.assertTrue(firstTruckPosition[0] != null && id.equals(cargo.getUUID()) && city.getEntity(id) == cargo,
                    "The workshop dispatched its truck and kept the original vehicle");
            h.assertTrue(fastestTruckStep[0] > .50, "The empty truck exceeds its previous speed on a clear approach");
            h.assertTrue(tow ? movedWithCargo[0] && enteredWorkshop[0] : cargo.distanceToSqr(at) < 1,
                    "The original vehicle is repaired at the workshop or in place according to ramp access");
            h.assertTrue(!RoadsideMechanic.pending(owner) && NapoliStreet.cash(owner)==100-RoadsideMechanic.PRICE,
                    "A completed visit charges exactly once");
        });
    }
    private static void placePlayer(GameTestHelper h, ServerPlayer player, int x, int z, float yaw) {
        var at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(x, 21, z)));
        player.setGameMode(GameType.SURVIVAL);
        player.teleportTo(h.getLevel(), at.x, at.y, at.z, Set.of(), yaw, 0, true);
    }

    private static InteractionResult useCar(ServerPlayer player, BlockPos ground) {
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(ground.above()), Direction.UP, ground, false);
        return player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    private static void floor(GameTestHelper h) {
        for (int x=0; x<16; x++) for (int z=0; z<16; z++) {
            h.setBlock(x,20,z,Blocks.POLISHED_DEEPSLATE);
            for (int y=21; y<=24; y++) h.setBlock(x,y,z,Blocks.AIR);
        }
    }

    @GameTest public void roadVehiclesRejectCombatAndKeepTheirInteractions(GameTestHelper h) {
        HousingCapacityGameTest.withPlayers(h, 1, players -> {
            var city = h.getLevel();
            var source = city.damageSources().playerAttack(players.getFirst());
            var car = h.spawn(Napuli.CITY_VEHICLE, 1, 2, 1);
            var scooter = h.spawn(Napuli.MOTORINO, 3, 2, 1);
            try {
                for (int service = 0; service <= 3; service++) {
                    car.serviceKind(service);
                    h.assertTrue(!car.isAttackable() && !car.canBeHitByProjectile() && car.isPickable()
                            && !car.hurtServer(city, source, 8), "Each service vehicle can be interacted with but ignores attacks");
                }
                h.assertTrue(!scooter.isAttackable() && !scooter.canBeHitByProjectile() && scooter.isPickable()
                        && !scooter.hurtServer(city, source, 8), "The scooter keeps its interaction hitbox");
            } finally {
                car.discard();
                scooter.discard();
            }
        });
        h.succeed();
    }

    @GameTest(structure="napuli:police_arena") public void realWallImpactsDamageCarsButGentleContactDoesNot(GameTestHelper h){
        var city=h.getLevel();var car=h.spawn(Napuli.CITY_VEHICLE,7,2,6);car.tickCount=30;car.setNoGravity(true);
        for(int x=4;x<=10;x++)for(int y=1;y<=5;y++)h.setBlock(x,y,10,Blocks.STONE);
        try{float healthy=car.getHealth();car.move(MoverType.SELF,new Vec3(0,0,.12));h.assertTrue(car.getHealth()==healthy,"A gentle manoeuvre does not count as a collision");
            car.setPos(car.getX(),car.getY(),h.absolutePos(new BlockPos(7,2,7)).getZ()+.55);car.move(MoverType.SELF,new Vec3(0,0,.75));h.assertTrue(car.getHealth()<healthy&&car.mechanics().speedFactor()<1,"The actual solid wall impact reduces condition and performance");
            float damaged=car.getHealth();car.move(MoverType.SELF,new Vec3(0,0,.75));h.assertTrue(car.getHealth()==damaged,"One impact cannot be charged twice in the same collision window");
        }finally{car.discard();}h.succeed();
    }
    @GameTest(structure="napuli:police_arena") public void heavyScooterCrashesStopTheEngineAndRepairsConsumeAnIngot(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,1,ps->{var p=ps.getFirst();p.getAbilities().instabuild=false;var bike=h.spawn(Napuli.MOTORINO,6,2,6);bike.tickCount=30;p.setPos(bike.getX()+2,bike.getY(),bike.getZ());
            try{h.assertTrue(bike.mechanics().impact(1)&&bike.getHealth()>0,"A severe accident damages rather than deleting the original scooter");bike.setHealth(bike.getMaxHealth()*.05f);h.assertTrue(bike.mechanics().disabled()&&bike.getRiddenSpeed(p)==0,"A wrecked engine cannot propel the scooter");
                p.setShiftKeyDown(true);p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_INGOT,2));h.assertTrue(VehicleMechanics.repair(p,bike,InteractionHand.MAIN_HAND).consumesAction(),"A stopped scooter can be repaired physically");h.assertTrue(p.getMainHandItem().getCount()==1&&!bike.mechanics().disabled(),"Repair costs one ingot and restores usable condition");
            }finally{p.setShiftKeyDown(false);bike.discard();}
        });h.succeed();
    }
    @GameTest(structure="napuli:police_arena") public void onlyDriversCanUseHornAndLightsAndSpamIsRejected(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,3,ps->{var car=h.spawn(Napuli.CITY_VEHICLE,7,2,6);car.setStolenVehicle(true);var driver=ps.getFirst();var passenger=ps.get(1);
            try{driver.startRiding(car);passenger.startRiding(car);h.assertTrue(VehicleMechanics.control(driver,0)&&!VehicleMechanics.control(driver,0),"The driver's horn works with a server-enforced cooldown");
                h.assertTrue(!VehicleMechanics.control(passenger,0)&&!VehicleMechanics.control(ps.get(2),1),"Passengers and forged remote requests cannot control the car");h.assertTrue(!VehicleMechanics.control(driver,99),"Unknown control actions cannot change the vehicle");
                h.assertTrue(VehicleMechanics.control(driver,1)&&car.mechanics().headlights()&&!VehicleMechanics.control(driver,1),"Lights toggle immediately and reject repeated requests");
            }finally{driver.stopRiding();passenger.stopRiding();car.discard();}
        });h.succeed();
    }
    @GameTest(structure="napuli:police_arena") public void garagePickupAndRedeploymentPreserveActualDamage(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,1,ps->{var city=h.getLevel();var p=ps.getFirst();var bike=h.spawn(Napuli.MOTORINO,6,2,6);bike.tickCount=30;p.setPos(bike.getX()+2,bike.getY(),bike.getZ());var id=bike.getUUID();
            try{h.assertTrue(ScooterGarage.observe(bike,p)&&bike.mechanics().impact(.55),"The owned scooter has real crash damage");float ratio=bike.mechanics().condition();h.assertTrue(ScooterGarage.pickup(p,bike),"The damaged scooter can be put away");var record=ScooterGarage.get(city,id);var restored=Napuli.MOTORINO.create(city,EntitySpawnReason.EVENT);
                h.assertTrue(ScooterGarage.prepare(p,ScooterGarage.token(record),restored)&&Math.abs(restored.mechanics().condition()-ratio)<.001,"Storage, recovery tokens and deployment cannot heal the vehicle for free");
            }finally{bike.discard();}
        });h.succeed();
    }
    @GameTest public void healthAndManualLightsSurviveActualEntitySaving(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,1,ps->{var city=h.getLevel();var car=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);car.setStolenVehicle(true);var p=ps.getFirst();p.startRiding(car);VehicleMechanics.control(p,1);car.tickCount=30;car.mechanics().impact(.5);
            var out=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,city.registryAccess());car.saveWithoutId(out);p.stopRiding();var restored=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);restored.load(TagValueInput.create(ProblemReporter.DISCARDING,city.registryAccess(),out.buildResult()));restored.mechanics().tick();
            h.assertTrue(Math.abs(restored.mechanics().condition()-car.mechanics().condition())<.001&&restored.mechanics().headlights(),"Condition and the selected light mode survive actual serialization");car.discard();
        });h.succeed();
    }
    @GameTest(structure="napuli:police_arena") public void headlightsIlluminateOnlyAirAndRestoreItWithoutErasingPlayerBlocks(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,1,ps->{var city=h.getLevel();var car=h.spawn(Napuli.CITY_VEHICLE,7,2,6);car.setStolenVehicle(true);car.setYRot(0);ps.getFirst().startRiding(car);
            try{
                VehicleMechanics.control(ps.getFirst(),1);VehicleHeadlights.update(city);
                var active = VehicleHeadlights.active(city);
                var front = VehicleCabin.world(car.position(), car.getYRot(), new Vec3(0, .8, car.cabin().length() / 2));
                var nodes = new HashSet<BlockPos>();
                for (double distance : new double[]{.7, 3, 7}) {
                    var at = BlockPos.containing(front.add(Vec3.directionFromRotation(0, car.getYRot()).scale(distance)));
                    if (active.contains(at)) nodes.add(at);
                }
                h.assertTrue(!nodes.isEmpty()&&nodes.stream().allMatch(p->city.getBlockState(p).is(Blocks.LIGHT)&&city.getBlockState(p).getValue(LightBlock.LEVEL)==14),"Headlights create actual Minecraft light sources along the beam");
                var custom=nodes.iterator().next();var chunk=city.getChunkAt(custom);VehicleHeadlights.cleanChunk(city,chunk);h.assertTrue(!city.getBlockState(custom).is(Blocks.LIGHT),"Reload recovery clears a saved light source before its old vehicle is restored");VehicleHeadlights.update(city);h.assertTrue(city.getBlockState(custom).is(Blocks.LIGHT),"Active vehicles can relight a recovered chunk");city.setBlock(custom,Blocks.OAK_PLANKS.defaultBlockState(),2);CityProperty.placed(city,custom);car.discard();VehicleHeadlights.update(city);
                h.assertTrue(city.getBlockState(custom).is(Blocks.OAK_PLANKS),"Cleanup cannot erase a block placed by the player");h.assertTrue(nodes.stream().filter(p->!p.equals(custom)).noneMatch(p->city.getBlockState(p).is(Blocks.LIGHT)),"Switching off or removing the vehicle restores all temporary air cells");CityProperty.forget(city,custom);
            }finally{ps.getFirst().stopRiding();car.discard();VehicleHeadlights.update(city);}
        });h.succeed();
    }
    @GameTest public void destroyedVehiclesDoNotPassTheirOldDamageToAReplacement(GameTestHelper h){
        var city=h.getLevel();var car=h.spawn(Napuli.CITY_VEHICLE,1,2,1);car.tickCount=30;car.mechanics().impact(.5);var id=car.getUUID();car.hurtServer(city,city.damageSources().generic(),1000);car.mechanics().tick();var replacement=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);replacement.setUUID(id);VehicleMechanics.restore(replacement);
        h.assertTrue(!car.isAlive()&&replacement.mechanics().condition()==1,"A truly destroyed vehicle cannot leave ghost damage on its later replacement");car.discard();h.succeed();
    }
    @GameTest(maxTicks=200) public void everyPlayerKeepsWorkingHeadlightsBeyondTheNpcLightingBudget(GameTestHelper h){
        var city=h.getLevel();var base=h.absolutePos(new BlockPos(0,100,0));
        // The row of cars can cross into a chunk whose entities are not visible yet: wait for it, as in the streets around a player.
        var chunks=new LinkedHashSet<ChunkPos>();for(int i=0;i<9;i++)for(int south:new int[]{0,12})chunks.add(ChunkPos.containing(base.offset(i*5,0,south)));
        var forced=chunks.stream().filter(c->city.setChunkForced(c.x(),c.z(),true)).toList();
        h.runBeforeTestEnd(()->forced.forEach(c->city.setChunkForced(c.x(),c.z(),false)));
        h.startSequence().thenWaitUntil(()->h.assertTrue(chunks.stream().allMatch(city::areEntitiesActuallyLoadedAndTicking),"The cars' chunks are active"))
                .thenExecute(()->HousingCapacityGameTest.withPlayers(h,9,ps->{var cars=new ArrayList<CityVehicle>();var sources=new ArrayList<BlockPos>();
            try{for(int i=0;i<9;i++){var car=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);car.setStolenVehicle(true);car.setPos(base.getX()+i*5,base.getY(),base.getZ());car.setYRot(0);city.addFreshEntity(car);cars.add(car);var p=ps.get(i);p.setPos(car.position());h.assertTrue(p.startRiding(car),"Each test driver boards their own car");h.assertTrue(VehicleMechanics.control(p,1),"Each driver can operate their own lights");sources.add(BlockPos.containing(VehicleCabin.world(car.position(),car.getYRot(),new Vec3(0,.8,VehicleCabin.layout(0).length()/2+.7))));}
                VehicleHeadlights.update(city);h.assertTrue(sources.stream().allMatch(at->city.getBlockState(at).is(Blocks.LIGHT)),"A ninth player cannot lose real headlights because nearby NPCs use the lighting budget; missing="+sources.stream().filter(at->!city.getBlockState(at).is(Blocks.LIGHT)).toList());
            }finally{ps.forEach(p->p.stopRiding());cars.forEach(CityVehicle::discard);VehicleHeadlights.update(city);}
        })).thenSucceed();
    }
    @GameTest(structure="napuli:police_arena") public void collidingVehiclesCannotPassThroughEachOtherAndBothTakeDamage(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,1,ps->{var first=h.spawn(Napuli.CITY_VEHICLE,7,2,3);var second=h.spawn(Napuli.MOTORINO,7,2,7);first.setStolenVehicle(true);first.tickCount=second.tickCount=30;ps.getFirst().startRiding(first);
            try{first.move(MoverType.SELF,new Vec3(0,0,1.5));h.assertTrue(first.getZ()<second.getZ()-2&&first.mechanics().condition()<1&&second.mechanics().condition()<1,"Actual swept collision stops the car and damages both physical vehicles");}
            finally{ps.getFirst().stopRiding();first.discard();second.discard();}
        });h.succeed();
    }
}
