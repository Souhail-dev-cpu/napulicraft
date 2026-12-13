package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;

public final class CityQualityGameTest {
    @GameTest(structure="napuli:police_arena") public void aWalkerRequestsOnlyTheNearestDoorOnItsRoute(GameTestHelper h){
        var city=h.getLevel();var at=h.absolutePos(new BlockPos(8,1,8));var first=at.north();var second=first.east();
        for(var p:List.of(at,first,second))city.setBlock(p.below(),Blocks.STONE.defaultBlockState(),2);
        for(var p:List.of(first,second)){var state=Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING,Direction.NORTH);city.setBlock(p,state.setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER),2);city.setBlock(p.above(),state.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER),2);}
        var a=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_MAN,at,0);var b=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_MAN,at.east(4),0);a.setNoAi(true);b.setNoAi(true);
        try{h.assertTrue(CityMovement.beforeMove(a,at.north(6)),"The route through the nearest door is available");
            h.assertTrue(city.getBlockState(first).getValue(DoorBlock.OPEN)&&!city.getBlockState(second).getValue(DoorBlock.OPEN),"Walking through one doorway does not open its neighbour");
            h.assertTrue(CityMovement.acquire(city,second,b.getUUID(),60),"An adjacent doorway remains available to another resident");
        }finally{CityMovement.release(city,a.getUUID());CityMovement.release(city,b.getUUID());a.discard();b.discard();}h.succeed();
    }
    @GameTest public void carpetedRoomsRemainAvailableToResidentsAndAccessChecks(GameTestHelper h){
        var city=h.getLevel();var from=h.absolutePos(new BlockPos(1,2,1));var to=from.east();
        for(var p:List.of(from,to)){city.setBlock(p.below(),Blocks.STONE.defaultBlockState(),2);city.setBlock(p,CityBlocks.vanilla("blue_carpet").defaultBlockState(),2);city.setBlock(p.above(),Blocks.AIR.defaultBlockState(),2);}
        h.assertTrue(NapoliResidentHomes.walkable(city,to)&&CityAccessibility.connected(city,from,to),"A thin carpet is a usable floor, not an obstruction");
        city.setBlock(to.above(),Blocks.STONE.defaultBlockState(),2);h.assertTrue(!NapoliResidentHomes.walkable(city,to)&&!CityAccessibility.walkable(city,to),"The same room still needs head clearance");h.succeed();
    }
    @GameTest public void authoredVanillaMaterialsResolveToRealBlocks(GameTestHelper h)throws Exception{
        try(var input=Objects.requireNonNull(getClass().getResourceAsStream("/city-block-ids.txt"))){
            for(var id:new String(input.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).lines().filter(s->!s.isBlank()).toList())
                h.assertTrue(CityBlocks.vanilla(id)!=Blocks.AIR,"Authored material must exist: "+id);
        }
        boolean rejected=false;try{CityBlocks.vanilla("napuli_missing_material");}catch(IllegalArgumentException expected){rejected=true;}
        h.assertTrue(rejected,"A typo must fail explicitly instead of silently creating air");h.succeed();
    }
    @GameTest public void addressLookupIncludesEveryHomeBoundaryAndRejectsOutsidePositions(GameTestHelper h){
        for(var home:CityLivingHomes.all()){
            h.assertTrue(CityLivingHomes.find(home.id())==home,"Address lookup preserves the canonical home");
            for(var p:List.of(new BlockPos(home.x(),home.ground(),home.z()),new BlockPos(home.x()+home.width()-1,home.ground()+5,home.z()+home.depth()-1),home.inside(),home.entrance(),home.inside().above(50))){
                var expected=CityLivingHomes.all().stream().filter(a->a.contains(p)).findFirst().orElse(null);
                h.assertTrue(Objects.equals(CityLivingHomes.at(p),expected),"Spatial lookup agrees at boundary "+home.id()+" / "+p);
            }
        }h.succeed();
    }
    @GameTest public void residentsCannotAttendWorkBeforeTheirFirstJourney(GameTestHelper h){
        var city=h.getLevel();var c=new NapoliCivicLife.Citizen(UUID.randomUUID(),"Ciro",false,-200,100,0,"","public_0","",false);
        var home=NapoliCivicLife.home(c);
        h.assertTrue(CityJourneys.at(city,c,home,3),"A resident without a journey starts at home");
        h.assertTrue(!CityJourneys.at(city,c,home.east(100),3),"An unobserved resident cannot already be at a distant workplace");h.succeed();
    }
    @GameTest public void journeyBatchReadsItsChangesAndCommitsNestedUpdatesTogether(GameTestHelper h){
        var city=h.getLevel();var previous=city.removeAttached(CityJourneys.JOURNEYS);var a=UUID.randomUUID();var b=UUID.randomUUID();
        var journey=CityJourneys.plan(new BlockPos(-530,64,80),new BlockPos(-500,64,94),city.getGameTime(),80);
        try{
            CityJourneys.batch(city,()->{CityJourneys.put(city,a,journey);h.assertTrue(CityJourneys.get(city,a).equals(journey),"The next simulated decision sees the pending movement");
                h.assertTrue(city.getAttachedOrElse(CityJourneys.JOURNEYS,Map.of()).isEmpty(),"The persistent census is copied once per batch");
                CityJourneys.batch(city,()->CityJourneys.put(city,b,journey));});
            h.assertTrue(CityJourneys.get(city,a).equals(journey)&&CityJourneys.get(city,b).equals(journey),"Both nested updates survive the commit");
        }finally{if(previous==null)city.removeAttached(CityJourneys.JOURNEYS);else city.setAttached(CityJourneys.JOURNEYS,previous);}h.succeed();
    }
    @GameTest(structure="napuli:police_arena") public void siblingsChooseSeparateRealBedsBeforeUsingTheParentsRoom(GameTestHelper h){
        var city=h.getLevel();var p=h.absolutePos(new BlockPos(1,1,1));var home=new NapoliMergellina.House("quality_beds","Letti",p.getX(),p.getZ(),0,Blocks.BRICKS,17,18,2,0);
        var child=CityLivingHomes.points(home).stream().filter(a->a.room()==CityLivingHomes.Room.CHILD_BEDROOM&&a.furniture()==CityLivingHomes.Furniture.BED).findFirst().orElseThrow().block();
        for(var point:CityLivingHomes.points(home))if(point.furniture()==CityLivingHomes.Furniture.BED)for(var foot:List.of(point.block(),point.block().east())){
            city.setBlock(foot.below(),Blocks.STONE.defaultBlockState(),2);city.setBlock(foot.north().below(),Blocks.STONE.defaultBlockState(),2);
            var state=Blocks.BED.blue().defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH);
            city.setBlock(foot,state.setValue(BedBlock.PART,BedPart.FOOT),2);city.setBlock(foot.north(),state.setValue(BedBlock.PART,BedPart.HEAD),2);
        }
        var a=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_MAN,child,0);var b=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_MAN,child.east(),0);a.setNoAi(true);b.setNoAi(true);
        try{a.startSleeping(child);h.assertTrue(a.isSleeping(),"The first sibling occupies a real bed");
            h.assertTrue(child.east().equals(CityBeds.choose(b,city,home,child)),"The other child uses the second bed in the same room");
            b.startSleeping(child.east());h.assertTrue(!Objects.equals(CityBeds.choose(a,city,home,child),CityBeds.choose(b,city,home,child)),"Existing sleepers retain distinct beds");
        }finally{a.stopSleeping();b.stopSleeping();a.discard();b.discard();}h.succeed();
    }
    @GameTest public void releasingADoorDoesNotReleaseTheSameResidentsKitchenStation(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,2,players->{var city=h.getLevel();var a=players.get(0).getUUID();var b=players.get(1).getUUID();var door=h.absolutePos(new BlockPos(1,1,1));var fridge=door.east();
            try{h.assertTrue(CityMovement.acquire(city,door,a,60)&&CityMovement.acquire(city,fridge,a,60),"A resident may use a door while holding a kitchen station");
                h.assertTrue(!CityMovement.acquire(city,door,b,60),"The second actor waits its turn");CityMovement.release(city,door,a);
                h.assertTrue(CityMovement.acquire(city,door,b,60)&&!CityMovement.acquire(city,fridge,b,60),"Only the released doorway becomes available");
            }finally{CityMovement.release(city,a);CityMovement.release(city,b);}});h.succeed();
    }
    @GameTest public void parkedAndDepartingVehiclesDoNotBlockPedestrians(GameTestHelper h){
        var from=new Vec3(0,64,0);var crossing=new Vec3(5,64,0);
        h.assertTrue(!CityMovement.approaching(from,Vec3.ZERO,crossing),"A parked taxi does not stop pedestrians indefinitely");
        h.assertTrue(!CityMovement.approaching(from,new Vec3(-.2,0,0),crossing),"A departing vehicle does not block a crossing behind it");
        h.assertTrue(CityMovement.approaching(from,new Vec3(.2,0,0),crossing),"A car approaching the crossing still has priority");h.succeed();
    }
    @GameTest public void renovationLeavesStoredItemsAndTheOriginalFloorPlanIntact(GameTestHelper h) {
        var city=h.getLevel();
        var home=new NapoliMergellina.House("public_fixture","Test",3200,3200,0,Blocks.BRICKS,17,18,2,100);
        var base=new BlockPos(home.x(),home.ground(),home.z());
        var table=base.offset(4,0,7);
        var barrel=base.offset(1,0,5);
        city.setBlock(table,Blocks.OAK_FENCE.defaultBlockState(),2);
        city.setBlock(base.offset(4,0,5),NapoliFurniture.WORKTOP.defaultBlockState(),2);
        city.setBlock(base.offset(3,0,2),Blocks.SMOKER.defaultBlockState(),2);
        city.setBlock(base.offset(2,0,2),NapoliFurniture.FRIGORIFERO.defaultBlockState(),2);
        city.setBlock(barrel,Blocks.BARREL.defaultBlockState(),2);
        var inventory=(net.minecraft.world.Container)city.getBlockEntity(barrel);
        inventory.setItem(0,net.minecraft.world.item.Items.APPLE.getDefaultInstance());
        h.assertTrue(!new ApartmentRooms(city,home).upgrade() && city.getBlockState(table).is(Blocks.OAK_FENCE)
                && inventory.getItem(0).is(net.minecraft.world.item.Items.APPLE),"An occupied cabinet prevents any writes");
        h.succeed();
    }

    @GameTest public void modularHomesHaveStairsAndAccessibleAttics(GameTestHelper h) {
        var city = h.getLevel();
        var homes = new ArrayList<>(NapoliMergellina.PROPERTIES);
        homes.addAll(CityLivingHomes.PUBLIC_HOMES);
        for (var home : homes) {
            if (home.style() < 0) continue;
            CityLivingHomes.buildHouse(city,home);
            var base = new BlockPos(home.x(),home.ground(),home.z());
            var hall = base.offset(4,0,12);
            for (var point : CityLivingHomes.points(home)) {
                var start = point.stand().getY()==home.ground() ? hall : base.offset(2,5,1);
                h.assertTrue(CityAccessibility.connected(city,start,point.stand()),
                        "Reach "+point.furniture()+" in "+home.id());
            }
            for (var door : List.of(base.offset(3,0,6),base.offset(4,0,11),base.offset(8,0,11),
                    base.offset(3,5,6),base.offset(7,5,6))) {
                var state = city.getBlockState(door);
                h.assertTrue(state.getBlock() instanceof DoorBlock && !state.getValue(DoorBlock.OPEN),
                        "Private room has closed door "+door);
                var block = (DoorBlock)state.getBlock();
                block.setOpen(null,city,state,door,true);
                h.assertTrue(city.getBlockState(door.above()).getValue(DoorBlock.OPEN),"Door opens both halves");
                block.setOpen(null,city,city.getBlockState(door),door,false);
            }
            for (int level = 0; level < home.floors()-1; level++) {
                for (int step = 0; step < 5; step++) {
                    var tread = new BlockPos(home.x()+home.width()-4+level, home.ground()+5*level+step,
                            home.z()+home.depth()-(level == 0 ? 8-step : 4+step));
                    h.assertTrue(city.getBlockState(tread).is(Blocks.SPRUCE_STAIRS)
                            && city.isEmptyBlock(tread.above()) && city.isEmptyBlock(tread.above(2)),
                            "Clear stairs "+home.id()+" at "+tread);
                }
            }
            if (home.floors() != 3) continue;
            var origin = new BlockPos(home.x(),home.ground()+10,home.z());
            var washer = origin.offset(home.width()-5,0,1);
            var sofa = origin.offset(5,0,3);
            var landing = origin.offset(home.width()-3,0,home.depth()-9);
            h.assertTrue(city.getBlockState(washer).is(NapoliFurniture.LAVATRICE)
                    && city.getBlockState(washer.east()).is(NapoliFurniture.ASCIUGATRICE), "Laundry pair "+home.id());
            h.assertTrue(city.getBlockState(sofa).is(NapoliFurniture.DIVANO), "Reading room "+home.id());
            for (var target : List.of(washer.south(), sofa.south(), origin.offset(2,0,1)))
                h.assertTrue(CityAccessibility.connected(city,landing,target), "Attic passage "+home.id()+" to "+target);
        }
        h.succeed();
    }
    @GameTest public void improvedHomesKeepFurnitureClearAndBalconiesAccessible(GameTestHelper h){
        var city=h.getLevel();for(var home:CityLivingHomes.PUBLIC_HOMES.subList(0,4)){
            CityLivingHomes.buildHouse(city,home);
            for(var point:CityLivingHomes.points(home))h.assertTrue(NapoliResidentHomes.walkable(city,point.stand()),"Usable furniture after renovation: "+home.id()+" "+point.furniture()+" "+point.stand());
            for (int dz : new int[]{4,7}) {
                var door = new BlockPos(home.x()+6,home.ground(),home.z()+dz);
                h.assertTrue(city.getBlockState(door).is(Blocks.SPRUCE_DOOR)
                        && city.getBlockState(door.above()).is(Blocks.SPRUCE_DOOR)
                        && city.getBlockState(door.above(2)).is(Blocks.STRIPPED_SPRUCE_WOOD),
                        "Bathroom door and lintel survive wainscoting "+home.id());
            }
            var balcony=new BlockPos(home.x()+home.width()/2,home.ground()+5,home.z()+home.depth()-1);
            h.assertTrue(city.getBlockState(balcony).getBlock() instanceof DoorBlock,"An upper-floor door leads to the balcony");
            var planter = new BlockPos(home.x()+3, balcony.getY(), balcony.getZ()+1);
            h.assertTrue(city.getBlockState(planter).is(Blocks.POTTED_FERN)
                    && city.getBlockState(planter).canSurvive(city,planter),"Balcony plants rest on the deck");
            if (home.style()%3 != 0 && home.width() >= 12) {
                var shade = balcony.above(3).south();
                h.assertTrue(city.getBlockState(shade).is(Blocks.SMOOTH_SANDSTONE_SLAB)
                        && city.getBlockState(shade.south()).is(Blocks.SMOOTH_SANDSTONE_SLAB),"Shade reaches the facade");
            }
            h.assertTrue(CityAccessibility.connected(city,balcony.north(),balcony.south()),"Balcony floor and doorway connect physically");
            h.assertTrue(city.getBlockState(new BlockPos(home.x()+1,CityArchitecture.roof(home),home.z()+1)).getBlock() instanceof TrapDoorBlock,"The roof ladder has a usable hatch");
            h.assertTrue(city.getBlockState(new BlockPos(home.x()+3,home.ground()-1,home.z()+3)).is(CityMaterials.MAJOLICA),"Kitchen ceramic flooring exists");
        }h.succeed();
    }
    @GameTest public void renovationPreservesStoredItemsAndPlayerChanges(GameTestHelper h){
        var city=h.getLevel();var home=CityLivingHomes.PUBLIC_HOMES.get(5);CityLivingHomes.buildHouse(city,home);var fridge=CityLivingHomes.use(home,CityLivingHomes.Furniture.FRIDGE).block();
        var storage=(net.minecraft.world.Container)city.getBlockEntity(fridge);storage.setItem(0,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,3));
        var custom=new BlockPos(home.x(),home.ground()+2,home.z()+4);city.setBlock(custom,Blocks.EMERALD_BLOCK.defaultBlockState(),2);CityProperty.placed(city,custom);
        try{CityArchitecture.finishNew(city,home);h.assertTrue(storage.getItem(0).getCount()==3,"Renovation retains the exact container and contents");
            h.assertTrue(city.getBlockState(custom).is(Blocks.EMERALD_BLOCK),"A player wall replacement remains intact");
        }finally{CityProperty.forget(city,custom);storage.clearContent();}h.succeed();
    }
}
