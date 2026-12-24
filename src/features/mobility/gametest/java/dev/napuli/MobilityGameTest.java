package dev.napuli;

import com.mojang.serialization.JsonOps;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class MobilityGameTest {
    @GameTest(padding=36)
    public void aNewWallCancelsTheCorridorAndRestoresStreetRouting(GameTestHelper h) {
        isolated(h,city -> {
            var middle=h.absolutePos(new BlockPos(6,16,6));
            floor(city,middle,16);
            var at=Vec3.atBottomCenterOf(middle.east(10));
            var van=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            van.serviceKind(1);
            van.snapTo(at.x,at.y,at.z,90,0);
            var north=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            var south=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            north.snapTo(at.x-12,at.y,at.z-1.5,90,0);
            south.snapTo(at.x-12,at.y,at.z+1.5,-90,0);
            city.addFreshEntity(van);
            city.addFreshEntity(north);
            city.addFreshEntity(south);
            try {
                var now=city.getGameTime();
                RoadTraffic.signal(north,new Vec3(-1,0,0),now);
                RoadTraffic.signal(south,new Vec3(1,0,0),now);
                RoadDriving.advance(van,city,middle.west(12),.63,.5);
                h.assertTrue(EmergencyCorridor.side(city,north,now)!=null && EmergencyCorridor.side(city,south,now)!=null,
                        "A common centre is assigned even to opposing rows");
                for (int z=-2;z<=2;z++) for (int y=0;y<4;y++)
                    city.setBlock(middle.offset(3,y,z),Blocks.STONE.defaultBlockState(),18);
                RoadDriving.advance(van,city,middle.west(12),.63,.5);
                var route=RoadDriving.remainingRoute(van);
                h.assertTrue(EmergencyCorridor.side(city,north,now)==null && EmergencyCorridor.side(city,south,now)==null
                        && !route.isEmpty() && route.getLast().equals(middle.west(12))
                        && route.stream().noneMatch(p->p.getX()==middle.getX()+3 && Math.abs(p.getZ()-middle.getZ())<=2),
                        "The ambulance releases the corridor and avoids a new wall on this tick, route "+route);
            } finally {van.discard();north.discard();south.discard();}
        });
        h.succeed();
    }

    @GameTest(padding=40)
    public void twoRowsOpenACentralCorridorForAnOffsetAmbulance(GameTestHelper h) {
        isolated(h,city -> verifyCorridor(h,city,true));
        h.succeed();
    }

    @GameTest(padding=40)
    public void aSingleQueueSplitsOnBothSidesForAPatrol(GameTestHelper h) {
        isolated(h,city -> verifyCorridor(h,city,false));
        h.succeed();
    }

    private static void verifyCorridor(GameTestHelper h,ServerLevel city,boolean twoRows) {
        var middle=h.absolutePos(new BlockPos(6,16,6));
        floor(city,middle.south(4),23);
        var lane=Vec3.atBottomCenterOf(middle);
        var cars=new ArrayList<CityVehicle>();
        var positions=new ArrayList<Vec3>();
        var responder=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
        if (twoRows) responder.serviceKind(1);
        else responder.configurePolice();
        responder.snapTo(lane.x+(twoRows?1.5:0),lane.y,lane.z-16,0,0);
        city.addFreshEntity(responder);
        try {
            for (int i=0;i<4;i++) {
                var at=twoRows ? lane.add(i%2==0?-1.5:1.5,0,-6+6*(i/2)) : lane.add(0,0,-9+5.5*i);
                var car=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
                car.snapTo(at.x,at.y,at.z,0,0);
                city.addFreshEntity(car);
                RoadTraffic.signal(car,new Vec3(0,0,1),city.getGameTime());
                cars.add(car);
                positions.add(at);
            }
            int left=0,right=0;
            boolean middlePassed=false;
            for (int tick=0;tick<180;tick++) {
                var before=responder.position();
                RoadDriving.advance(responder,city,middle.south(25),.59,.5);
                h.assertTrue(before.distanceToSqr(responder.position())<.6*.6,"The responder drives through the gap");
                int l=0,r=0;
                for (int i=0;i<cars.size();i++) {
                    var car=cars.get(i);
                    var previous=car.position();
                    EmergencyTraffic.giveWay(city,car,.4);
                    double offset=car.getX()-lane.x;
                    if (offset<-2.4) l++;
                    if (offset>2.4) r++;
                    if (twoRows) h.assertTrue(offset*(positions.get(i).x-lane.x)>0,"Rows keep to their own side");
                    h.assertTrue(previous.distanceToSqr(car.position())<.4*.4,"Cars maneuver continuously");
                    h.assertTrue(!car.getBoundingBox().intersects(responder.getBoundingBox()),"The responder clears every car");
                    for (int j=0;j<i;j++) h.assertTrue(!cars.get(j).getBoundingBox().intersects(car.getBoundingBox()),
                            "No contact between queued cars");
                }
                if (l+r>left+right) {left=l;right=r;}
                if (Math.abs(responder.getZ()-lane.z)<.5 && Math.abs(responder.getX()-lane.x)<.2) middlePassed=true;
            }
            h.assertTrue(left==2 && right==2,"Both sides clear the centre, left="+left+" right="+right+" cars="
                    +cars.stream().map(c->c.position().subtract(lane)).toList());
            h.assertTrue(middlePassed && responder.getZ()>lane.z+24,"Responder takes the centre and exits, at "
                    +responder.position().subtract(lane));
            for (int i=0;i<cars.size();i++) h.assertTrue(!EmergencyTraffic.yielding(cars.get(i))
                    && Math.abs(cars.get(i).getX()-positions.get(i).x)<.1,
                    "Each vehicle rejoins its original row, car "+i+", positions "
                            +cars.stream().map(c->c.position().subtract(lane)).toList());
        } finally {responder.discard();cars.forEach(Entity::discard);}
    }

    @GameTest(padding=34)
    public void scooterWaitsForBothThePatrolAndTheFollowingAmbulance(GameTestHelper h) {
        isolated(h,city -> {
            var center=h.absolutePos(new BlockPos(6,15,6));
            floor(city,center,16);
            var at=Vec3.atBottomCenterOf(center.north(6));
            var bike=Napuli.MOTORINO.create(city,EntitySpawnReason.EVENT);
            var patrol=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            var van=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            patrol.configurePolice();
            van.serviceKind(1);
            bike.snapTo(at.x,at.y,at.z,0,0);
            patrol.snapTo(at.x,at.y,at.z-8,0,0);
            van.snapTo(at.x,at.y,at.z-15,0,0);
            city.addFreshEntity(patrol);
            city.addFreshEntity(van);
            try {
                var now=city.getGameTime();
                var forward=new Vec3(0,0,1);
                RoadTraffic.signal(patrol,forward,now);
                h.assertTrue(!EmergencyTraffic.giveWay(city,bike,.4),"Silent patrols do not clear a lane");
                RoadDriving.advance(patrol,city,center.south(12),.59,.5);
                h.assertTrue(patrol.mechanics().siren(),"An active patrol signals its approach");
                for (int i=0;i<32;i++) EmergencyTraffic.giveWay(city,bike,.4);
                var refuge=bike.position();
                h.assertTrue(refuge.x<at.x-1.8 && refuge.z>at.z,"The rider pulls aside for a patrol coming from behind");
                patrol.setPos(at.add(0,0,17));
                van.setPos(at.add(0,0,-6));
                RoadTraffic.respond(city,van,now);
                RoadTraffic.signal(van,forward,now);
                for (int i=0;i<8;i++)
                    h.assertTrue(EmergencyTraffic.giveWay(city,bike,.4) && bike.position().distanceToSqr(refuge)<.001,
                            "No merge in front of the second responder");
                van.setPos(at.add(0,0,19));
                for (int i=0;i<35;i++) EmergencyTraffic.giveWay(city,bike,.4);
                h.assertTrue(!EmergencyTraffic.yielding(bike) && Math.abs(bike.getX()-at.x)<.05
                        && bike.getZ()>refuge.z+4,"The scooter rejoins its original lane when the tail has cleared");
            } finally {patrol.discard();van.discard();}
        });
        h.succeed();
    }

    @GameTest(padding=30)
    public void trafficUsesTheOtherShoulderButNeverCutsThroughAWall(GameTestHelper h) {
        isolated(h,city -> {
            var center=h.absolutePos(new BlockPos(6,15,6));
            floor(city,center,14);
            var at=Vec3.atBottomCenterOf(center.north(6));
            var car=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            var escort=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            escort.serviceKind(2);
            car.snapTo(at.x,at.y,at.z,0,0);
            escort.snapTo(at.x,at.y,at.z-7,0,0);
            city.addFreshEntity(escort);
            try {
                long now=city.getGameTime();
                RoadTraffic.respond(city,escort,now);
                RoadTraffic.signal(escort,new Vec3(0,0,1),now);
                for (int z=-10;z<=8;z++) for (int y=0;y<3;y++)
                    city.setBlock(center.offset(-3,y,z),Blocks.STONE.defaultBlockState(),18);
                for (int i=0;i<32;i++) EmergencyTraffic.giveWay(city,car,.4);
                h.assertTrue(car.getX()>at.x+2.5,"A wall on the right leaves only the opposite side free");
                var bus=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
                bus.configureNetwork("B5/0",1);
                bus.snapTo(at.x,at.y,at.z,0,0);
                for (int z=-10;z<=8;z++) for (int y=0;y<3;y++)
                    city.setBlock(center.offset(3,y,z),Blocks.STONE.defaultBlockState(),18);
                h.assertTrue(!EmergencyTraffic.giveWay(city,bus,.45) && bus.position().distanceToSqr(at)<.001,
                        "A bus cannot pull over through either wall");
            } finally {escort.discard();}
        });
        h.succeed();
    }

    @GameTest(padding=26)
    public void roadVehiclesReplaceBlockedRoutesOnTheFirstTick(GameTestHelper h) {
        isolated(h,city -> {
            var middle=h.absolutePos(new BlockPos(6,15,6));
            floor(city,middle,12);
            var start=Vec3.atBottomCenterOf(middle.north(6));
            var goal=middle.south(6);
            var vehicles=new LinkedHashMap<String,Entity>();
            for (int kind=0;kind<=3;kind++) {
                var car=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
                car.serviceKind(kind);
                vehicles.put(List.of("car","ambulance","patrol","tow truck").get(kind),car);
            }
            var bus=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            bus.configureNetwork("B5/0",1);
            vehicles.put("bus",bus);
            vehicles.put("scooter",Napuli.MOTORINO.create(city,EntitySpawnReason.EVENT));
            vehicles.forEach((name,vehicle) -> {
                vehicle.snapTo(start.x,start.y,start.z,0,0);
                vehicle.setOnGround(true);
                RoadDriving.advance(vehicle,city,goal,.4,.5);
                h.assertTrue(RoadDriving.remainingRoute(vehicle).contains(middle),name+" starts on the direct road");
            });
            for (int x=-2;x<=2;x++) for (int y=0;y<=3;y++)
                city.setBlock(middle.offset(x,y,0),Blocks.STONE.defaultBlockState(),18);
            vehicles.forEach((name,vehicle) -> {
                h.assertTrue(RoadDriving.closedAhead(city,vehicle,new Vec3(0,0,6)),name+" detects the closure");
                RoadDriving.advance(vehicle,city,goal,.4,.5);
                var route=RoadDriving.remainingRoute(vehicle);
                h.assertTrue(!route.isEmpty() && route.getLast().equals(goal)
                        && route.stream().noneMatch(p->p.getZ()==middle.getZ() && Math.abs(p.getX()-middle.getX())<=2),
                        name+" changes lane immediately and retains the destination, route "+route);
            });
        });
        h.succeed();
    }

    @GameTest(padding=24)
    public void ambulanceChangesDetourWhenTheSideRoadClosesToo(GameTestHelper h) {
        isolated(h,city -> {
            var middle=h.absolutePos(new BlockPos(6,15,6));
            floor(city,middle,11);
            var start=Vec3.atBottomCenterOf(middle.north(6));
            var goal=middle.south(6);
            var van=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            van.serviceKind(1);
            van.snapTo(start.x,start.y,start.z,0,0);
            van.setOnGround(true);
            RoadDriving.serviceTrip(van,city,goal,.63,.4);
            var parked=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            parked.snapTo(middle.getX()+.5,middle.getY(),middle.getZ()+.5,0,0);
            city.addFreshEntity(parked);
            try {
                RoadDriving.serviceTrip(van,city,goal,.63,.4);
                var first=RoadDriving.remainingRoute(van);
                int side=first.stream().filter(p->p.getZ()==middle.getZ())
                        .mapToInt(p->Integer.compare(p.getX(),middle.getX())).findFirst().orElse(0);
                h.assertTrue(side!=0,"The new parked car causes an immediate detour");
                for (int x=1;x<=11;x++) for (int y=0;y<=3;y++)
                    city.setBlock(middle.offset(side*x,y,-2),Blocks.STONE.defaultBlockState(),18);
                RoadDriving.serviceTrip(van,city,goal,.63,.4);
                var second=RoadDriving.remainingRoute(van);
                h.assertTrue(!second.isEmpty() && second.getLast().equals(goal)
                        && second.stream().anyMatch(p->p.getZ()==middle.getZ() && (p.getX()-middle.getX())*side<0),
                        "A second closure immediately reroutes the van on the other side, path "+second);
            } finally {parked.discard();}
        });
        h.succeed();
    }

    @GameTest(padding=24)
    public void dispatchRequiresAnOpenRoadAndAcceptsAReopenedLane(GameTestHelper h) {
        isolated(h,city -> {
            var middle=h.absolutePos(new BlockPos(6,15,6));
            floor(city,middle,10);
            var start=Vec3.atBottomCenterOf(middle.north(6));
            var goal=middle.south(6);
            var van=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            van.serviceKind(1);
            van.snapTo(start.x,start.y,start.z,0,0);
            for (int x=-10;x<=10;x++) for (int y=0;y<=3;y++)
                city.setBlock(middle.offset(x,y,0),Blocks.STONE.defaultBlockState(),18);
            h.assertTrue(!RoadDriving.canServe(city,van,goal),"A partial route to a wall cannot claim another call");
            for (int x=3;x<=8;x++) for (int y=0;y<=3;y++)
                city.setBlock(middle.offset(x,y,0),Blocks.AIR.defaultBlockState(),18);
            h.assertTrue(RoadDriving.canServe(city,van,goal),"The ambulance can accept the call via the side road");
        });
        h.succeed();
    }

    @GameTest(padding=20)
    public void walkingResidentReplansBeforeTheNormalCooldown(GameTestHelper h) {
        isolated(h,city -> {
            var middle=h.absolutePos(new BlockPos(6,15,6));
            floor(city,middle,7);
            var npc=actor(city,UUID.randomUUID(),middle.north(2));
            try {
                npc.setOnGround(true);
                var nav=(ResidentNavigation)npc.getNavigation();
                var goal=middle.south(4);
                nav.moveSmart(goal,1);
                var before=nav.getPath();
                h.assertTrue(before!=null && before.canReach(),"The initial sidewalk is usable");
                city.setBlock(middle,Blocks.STONE.defaultBlockState(),18);
                city.setBlock(middle.above(),Blocks.STONE.defaultBlockState(),18);
                nav.tick();
                var after=nav.getPath();
                h.assertTrue(after!=null && after!=before && after.canReach() && after.getTarget().equals(goal),
                        "A resident keeps the destination when the sidewalk closes");
                for (int i=0;i<after.getNodeCount();i++)
                    h.assertTrue(!after.getNodePos(i).equals(middle),"The new path avoids the closure");
            } finally {npc.discard();}
        });
        h.succeed();
    }

    @GameTest public void busDetoursCannotSkipTheNextScheduledStop(GameTestHelper h) {
        for (var line:CityNetwork.lines()) {
            if (line.mode()!=CityNetwork.Mode.BUS) continue;
            var plan=CityNetwork.plan(line);
            for (var frame:plan.frames()) {
                if (frame.stop().isEmpty() || frame.start()==0) continue;
                var approach=CityNetwork.sample(line,0,frame.start()-1);
                var diversion=CityNetwork.rejoin(line,approach,0);
                var stop=CityNetwork.sample(line,0,frame.start());
                h.assertTrue(diversion.ticksAhead()==1 && diversion.rejoin().equals(BlockPos.containing(stop.point())),
                        "Bus "+line.id()+" keeps the stop at "+frame.stop());
            }
        }
        h.succeed();
    }

    @GameTest public void passengersWaitForAStopAndNeverBoardThroughAWall(GameTestHelper h) {
        isolated(h,city -> {
            var at = h.absolutePos(new BlockPos(5,15,5));
            floor(city,at,6);
            for (Entity vehicle : List.of(Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT),
                    Napuli.MOTORINO.create(city,EntitySpawnReason.EVENT))) {
                vehicle.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
                city.addFreshEntity(vehicle);
                var rider = actor(city,UUID.randomUUID(),at.east(2));
                try {
                    vehicle.setDeltaMovement(new Vec3(0,0,.25));
                    h.assertTrue(!VehicleAccess.board(rider,vehicle),"A moving vehicle cannot collect an NPC");
                    vehicle.setDeltaMovement(Vec3.ZERO);
                    for (int dy=0;dy<2;dy++) city.setBlock(at.east().above(dy),Blocks.STONE.defaultBlockState(),18);
                    h.assertTrue(!VehicleAccess.board(rider,vehicle),"A solid wall blocks the path to the seat");
                    for (int dy=0;dy<2;dy++) city.setBlock(at.east().above(dy),Blocks.AIR.defaultBlockState(),18);
                    h.assertTrue(VehicleAccess.board(rider,vehicle) && VehicleAccess.board(rider,vehicle)
                            && vehicle.getPassengers().size()==1,"A repeated request keeps the existing seat");
                    vehicle.setDeltaMovement(new Vec3(.4,0,0));
                    h.assertTrue(!VehicleAccess.leave(rider,vehicle,null) && rider.getVehicle()==vehicle,
                            "No dismount until the vehicle stops");
                    vehicle.setDeltaMovement(Vec3.ZERO);
                    h.assertTrue(VehicleAccess.leave(rider,vehicle,null) && !rider.isPassenger()
                            && !vehicle.getBoundingBox().intersects(rider.getBoundingBox()),"Clear of the vehicle after dismount");
                } finally {
                    rider.discard();
                    vehicle.discard();
                }
            }
        });
        h.succeed();
    }

    @GameTest public void passengersWaitInsideAndUseDifferentSpacesWhenOneSideReopens(GameTestHelper h) {
        isolated(h,city -> {
            var at = h.absolutePos(new BlockPos(5,15,5));
            floor(city,at,6);
            var van = Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            van.snapTo(at.getX()+.5,at.getY(),at.getZ()+.5,90,0);
            city.addFreshEntity(van);
            var a=actor(city,UUID.randomUUID(),at.north(2));
            var b=actor(city,UUID.randomUUID(),at.south(2));
            try {
                h.assertTrue(VehicleAccess.board(a,van) && VehicleAccess.board(b,van),"Both passengers sit down");
                var seat=van.passengerLocation(b);
                for(int side:new int[]{-2,2}) for(int x=-3;x<=3;x++) for(int y=0;y<3;y++)
                    city.setBlock(at.offset(x,y,side),Blocks.STONE.defaultBlockState(),18);
                h.assertTrue(!VehicleAccess.leave(a,van,null) && a.getVehicle()==van,"No exit through a wall");
                for(int x=-3;x<=3;x++) for(int y=0;y<3;y++)
                    city.setBlock(at.offset(x,y,2),Blocks.AIR.defaultBlockState(),18);
                h.assertTrue(VehicleAccess.leave(a,van,at.north(5)) && a.getZ()>van.getZ()
                        && van.passengerLocation(b).equals(seat),"Opposite door works without moving the other passenger");
                h.assertTrue(VehicleAccess.leave(b,van,null) && b.getZ()>van.getZ()
                        && !a.getBoundingBox().intersects(b.getBoundingBox()),"Passengers occupy separate spaces");
            } finally {
                a.discard();
                b.discard();
                van.discard();
            }
        });
        h.succeed();
    }

    @GameTest public void streetMapConnectsMergellinaAndPoggiorealeAndAvoidsAClosedAvenue(GameTestHelper h) {
        var coast = NapoliAtlas.find("mergellina").arrival();
        var prison = Carabinieri.RELEASE;
        var route = CityRoutes.streets(coast,prison,null);
        h.assertTrue(route.size()>20 && route.getLast().distSqr(prison)<96*96
                && route.stream().allMatch(CityStreets::open),"One drive along real streets joins the waterfront and the prison. Blocked at "
                + route.stream().filter(p -> !CityStreets.open(p)).limit(4).toList());
        var closed = new HashSet<>(route.subList(route.size()/2-2,route.size()/2+2));
        var bypass = CityRoutes.streets(coast,prison,(a,b) -> closed.contains(a) && closed.contains(b) ? 100_000 : 0);
        h.assertTrue(!bypass.isEmpty() && bypass.getLast().equals(route.getLast()) && !bypass.containsAll(closed),
                "The same street graph can reroute around a closed street and still reach the destination");
        h.succeed();
    }

    @GameTest public void ambulanceAndPatrolUseTheStreetsToTheHospital(GameTestHelper h) {
        var city=h.getLevel();
        var van=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
        var clinic=PhoneServices.clinicEntrance();
        for (boolean inbound:List.of(true,false)) {
            var start=inbound ? Carabinieri.RELEASE : clinic;
            var goal=inbound ? clinic : Carabinieri.RELEASE;
            van.serviceKind(inbound ? 1 : 2);
            van.setPos(Vec3.atBottomCenterOf(start));
            var route=RoadDriving.serviceStreets(city,van,goal,RoadDriving.AMBULANCE_SPEED,null);
            h.assertTrue(route.size()>2 && route.getFirst().distSqr(start)<96*96 && route.getLast().distSqr(goal)<96*96
                    && route.stream().allMatch(CityStreets::open),
                    "The clinic has a real route in both directions");
        }
        h.succeed();
    }

    @GameTest(structure="napuli:police_arena",maxTicks=320)
    public void policeAndPrivateCarsCanRejoinBeyondABlockedWaypoint(GameTestHelper h) {
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            h.setBlock(x,0,z,Blocks.POLISHED_DEEPSLATE);
            for (int y=1;y<=4;y++) h.setBlock(x,y,z,z==7 && x>=5 && x<=10 ? Blocks.STONE : Blocks.AIR);
        }
        var start=h.absolutePos(new BlockPos(7,1,2));
        var goal=start.south(11);
        var points=List.of(start,start.south(5),goal);
        var actors=new ArrayList<CityVehicle>();
        for (int i=0;i<2;i++) {
            var car=Napuli.CITY_VEHICLE.create(h.getLevel(),EntitySpawnReason.EVENT);
            if (i==0) car.configureResident(); else car.configurePolice();
            car.setPos(Vec3.atBottomCenterOf(start));
            car.setOnGround(true);
            actors.add(car);
            h.runBeforeTestEnd(car::discard);
        }
        int[] next={1,1};
        h.onEachTick(() -> {
            for (int i=0;i<actors.size();i++) {
                var car=actors.get(i);
                if (next[i]==points.size()) continue;
                var before=car.position();
                next[i]=RoadDriving.followRoute(car,h.getLevel(),points,next[i],.35,.55).next();
                h.assertTrue(car.position().distanceToSqr(before)<.25,"No jump over the obstruction");
                h.assertTrue(!h.getLevel().getBlockCollisions(car,car.getBoundingBox()).iterator().hasNext(),"The car clears the wall");
                if (next[i]==points.size()) h.assertTrue(goal.distToCenterSqr(car.position())<1,"The destination cannot be skipped");
            }
            if (next[0]==3 && next[1]==3) h.succeed();
        });
    }
    @GameTest public void drivingChoicesAreStableAndChildrenDoNotDrive(GameTestHelper h){
        var city=h.getLevel();var modes=new HashSet<String>();for(int i=0;i<100;i++){var c=person(city,new UUID(0,i),30);modes.add(CityMobility.preference(c,NapoliBroadcast.day(city)));h.assertTrue(CityMobility.preference(c,0).equals(CityMobility.preference(c,20)),"Personal transport preference survives days and reloads");}
        h.assertTrue(modes.equals(Set.of("car","scooter","public")),"The city uses all three transport choices");h.assertTrue(CityMobility.preference(person(city,UUID.randomUUID(),12),0).equals("public"),"Children use public transport instead of driving");h.succeed();
    }
    @GameTest public void vehicleAndJourneyIdentitySurviveSaving(GameTestHelper h){
        var at=new BlockPos(-343,64,90);var owned=new CityMobility.Owned("scooter",at);var road=new CityJourneys.Journey(List.of(at,at.north(80)),100,420,at.north(80),100);var ride=new CityMobility.Ride("scooter",road,1,at.north(90));
        h.assertTrue(CityMobility.Owned.CODEC.parse(JsonOps.INSTANCE,CityMobility.Owned.CODEC.encodeStart(JsonOps.INSTANCE,owned).getOrThrow()).getOrThrow().equals(owned),"The actual parking spot survives saving");
        h.assertTrue(CityMobility.Ride.CODEC.parse(JsonOps.INSTANCE,CityMobility.Ride.CODEC.encodeStart(JsonOps.INSTANCE,ride).getOrThrow()).getOrThrow().equals(ride),"Route, mode, progress and final destination survive saving");
        UUID id=UUID.randomUUID();h.assertTrue(CityMobility.identity(id).equals(CityMobility.identity(id))&&!CityMobility.identity(id).equals(id),"A resident has one stable vehicle identity, distinct from the resident");h.succeed();
    }
    @GameTest public void privateRoutesFollowRealStreetsAndDoNotCutThroughTheOldCenter(GameTestHelper h){
        var from=NapoliAtlas.find("garibaldi").arrival();var to=NapoliAtlas.find("municipio").arrival();
        var road=CityMobility.streets(from,to);h.assertTrue(road.size()>=3&&road.stream().allMatch(p->CityStreets.open(p.getX(),p.getZ())),"A drive follows streets that exist, never a straight line through buildings");
        var straight=List.of(new BlockPos(0,64,100),new BlockPos(0,64,0));
        var boundNorth = CityMobility.route(straight, straight.getFirst()).get(1);
        var boundSouth = CityMobility.route(straight.reversed(), straight.getLast()).get(1);
        h.assertTrue(boundNorth.getX() - boundSouth.getX() == 4, "Opposing lanes leave enough room for both cars and a bus");
        h.assertTrue(CityMobility.streets(new BlockPos(1500,62,3500),to).isEmpty(),"Nobody drives out of the sea");h.succeed();
    }
    @GameTest(maxTicks = 200) public void driverWaitsForClearanceAtCurbWithoutPayingTwice(GameTestHelper h) {
        var destination=NapoliAtlas.find("municipio").arrival();
        var at=curbside(h.getLevel(),destination);
        RealCityFixture.keep(h,h.getLevel(),at.offset(-16,0,-16),at.offset(16,0,16));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(h.getLevel().areEntitiesActuallyLoadedAndTicking(net.minecraft.world.level.ChunkPos.containing(at)),
                "The street is loaded for entities")).thenExecute(() -> isolated(h,city -> {
            var npc=actor(city,new UUID(0,3),at);
            var resident=person(city,npc.getUUID(),30);
            city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(NapoliBroadcast.day(city),List.of(resident)));
            var bay=CityMobility.parking(city,CityMobility.streets(at,destination),"car");
            npc.snapTo(Vec3.atBottomCenterOf(bay));
            var other=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            other.setPos(Vec3.atBottomCenterOf(bay));
            city.addFreshEntity(other);
            try {
                h.assertTrue(CityMobility.commute(npc,city,resident,destination) && !npc.isPassenger()
                        && city.getEntity(CityMobility.identity(npc.getUUID()))==null
                        && NapoliCivicLife.profile(city,npc.getUUID()).balance()==100,
                        "A busy parking bay delays departure and consumes no fuel");
                other.discard();
                h.assertTrue(CityMobility.commute(npc,city,resident,destination) && npc.getVehicle() instanceof CityVehicle
                        && NapoliCivicLife.profile(city,npc.getUUID()).balance()==98,
                        "The owner can board as soon as the bay clears");
            } finally {
                if (!other.isRemoved()) other.discard();
                var vehicle=npc.getVehicle();
                npc.discard();
                if (vehicle!=null) vehicle.discard();
            }
        })).thenSucceed();
    }

    @GameTest public void mountingChargesOnceAndTheDriverCannotCloneAVehicle(GameTestHelper h){
        isolated(h,city->{var goal=NapoliAtlas.find("municipio").arrival();var at=curbside(city,goal);var npc=actor(city,new UUID(0,3),at);var c=person(city,npc.getUUID(),30);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(NapoliBroadcast.day(city),List.of(c)));
            try{CityMobility.commute(npc,city,c,goal);var parked=city.getAttachedOrElse(CityMobility.OWNED,Map.of()).get(c.id().toString());h.assertTrue(parked!=null,"The resident has a car parked by the street");npc.snapTo(Vec3.atBottomCenterOf(parked.parked()));
                h.assertTrue(CityMobility.commute(npc,city,NapoliCivicLife.profile(city,c.id()),goal)&&npc.getVehicle() instanceof CityVehicle,"A car owner walks to the curb and mounts its own car");
                h.assertTrue(NapoliCivicLife.profile(city,c.id()).balance()==98,"Fuel is charged only after mounting succeeds");var vehicle=npc.getVehicle();CityMobility.commute(npc,city,NapoliCivicLife.profile(city,c.id()),goal);
                h.assertTrue(npc.getVehicle()==vehicle&&NapoliCivicLife.profile(city,c.id()).balance()==98,"Repeated AI updates neither create another vehicle nor charge again");
                npc.stopRiding();h.assertTrue(!CityMobility.commute(npc,city,NapoliCivicLife.profile(city,c.id()),goal)&&!CityMobility.inTransit(city,c.id()),"An interrupted ride releases the resident instead of freezing its routine");vehicle.discard();
            }finally{var v=npc.getVehicle();npc.stopRiding();npc.discard();if(v!=null)v.discard();}
        });h.succeed();
    }
    @GameTest public void changedPlansKeepDriversInTheirOwnCarOrScooter(GameTestHelper h) {
        isolated(h, city -> {
            var goal = NapoliAtlas.find("municipio").arrival();
            var here = curbside(city, goal);
            var previous = here.north(120);
            for (var kind : List.of("car", "scooter")) {
                var npc = actor(city, UUID.randomUUID(), here);
                var c = person(city, npc.getUUID(), 30);
                city.setAttached(NapoliCivicLife.CENSUS, new NapoliCivicLife.Census(NapoliBroadcast.day(city), List.of(c)));
                var vehicle = CityMobility.create(city, c, kind, here);
                try {
                    h.assertTrue(vehicle != null && npc.startRiding(vehicle), "The resident starts in their own vehicle");
                    var road = new CityJourneys.Journey(List.of(here.south(20), previous), 0, 500, previous, 0);
                    city.setAttached(CityMobility.RIDES, Map.of(c.id().toString(), new CityMobility.Ride(kind, road, 1, previous)));
                    CityMobility.commute(npc, city, c, goal);
                    var ride = CityMobility.ride(city, c.id());
                    h.assertTrue(npc.getVehicle() == vehicle && ride != null && ride.goal().equals(goal)
                            && ride.road().route().getFirst().equals(here) && ride.road().destination().closerThan(goal, 96),
                            "A change of plan reroutes from the driver, without parking or returning to the origin");
                    CityMobility.commute(npc, city, c, goal.east(3));
                    h.assertTrue(ride == CityMobility.ride(city, c.id()) && NapoliCivicLife.profile(city, c.id()).balance() == 100,
                            "Small changes keep the current route and there is no second fuel charge");
                } finally {
                    npc.stopRiding();
                    npc.discard();
                    if (vehicle != null) vehicle.discard();
                }
            }
        });
        h.succeed();
    }

    @GameTest public void carsYieldToPedestriansThenParkAndDismount(GameTestHelper h){
        isolated(h,city->HousingCapacityGameTest.withPlayers(h,1,players->{var at=h.absolutePos(new BlockPos(5,3,5));floor(city,at,18);players.getFirst().setPos(at.getX(),at.getY(),at.getZ()-10);var npc=actor(city,UUID.randomUUID(),at);var c=person(city,npc.getUUID(),30);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(NapoliBroadcast.day(city),List.of(c)));var vehicle=CityMobility.create(city,c,"car",at);h.assertTrue(vehicle!=null&&npc.startRiding(vehicle),"Fixture creates a real resident-driven car");
            var end=at.east(12);city.setAttached(CityMobility.RIDES,Map.of(c.id().toString(),new CityMobility.Ride("car",new CityJourneys.Journey(List.of(at,end),0,100,end,0),1,end.east(5))));var pedestrian=NapoliResident.spawn(city,NapoliResident.Role.PASSERBY,at.east(2),0);pedestrian.setNoAi(true);
            try{var before=vehicle.position();CityMobility.drive(vehicle,city);h.assertTrue(vehicle.position().distanceToSqr(before)<.0001,"A pedestrian ahead stops the car");pedestrian.discard();
                for(int i=0;i<65;i++)CityMobility.drive(vehicle,city);
                h.assertTrue(vehicle.position().distanceToSqr(before)>25&&npc.getVehicle()==null&&!CityMobility.inTransit(city,c.id()),"The real car moves, parks, and releases its passenger");h.assertTrue(city.getAttached(CityMobility.OWNED).get(c.id().toString()).parked().distSqr(end)<4,"The registry records where the vehicle was actually parked");
                h.assertTrue(vehicle.isRemoved() ? ResidentArrival.unobserved(city,vehicle.blockPosition()) : !vehicle.isVehicle() && vehicle.blockPosition().distSqr(end)<4, "An observed car remains parked where its driver got out");
            }finally{pedestrian.discard();npc.stopRiding();npc.discard();vehicle.discard();}
        }));h.succeed();
    }

    @GameTest(structure = "napuli:police_arena")
    public void trafficKeepsAMergeGapAndCapsLocalDepartures(GameTestHelper h) {
        var city = h.getLevel();
        var point = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(7, 1, 7)));
        var carLayout = VehicleCabin.layout(0);
        var traffic = new ArrayList<CityVehicle>();
        h.runBeforeTestEnd(() -> traffic.forEach(Entity::discard));
        for (var offset : List.of(new Vec3(0, 0, 6), new Vec3(5, 0, -6), new Vec3(-5, 0, 0), new Vec3(5, 0, 6))) {
            var car = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT);
            car.configurePersonal(UUID.randomUUID());
            car.setPos(point.add(offset));
            traffic.add(car);
            h.assertTrue(city.addFreshEntity(car), "A physical vehicle occupies the nearby street");
            if (traffic.size() == 1) {
                h.assertTrue(!RoadTraffic.canJoin(city, point, Direction.SOUTH, carLayout), "A new driver waits for space ahead");
                h.assertTrue(RoadTraffic.canJoin(city, point.add(4, 0, 0), Direction.NORTH, carLayout),
                        "A clear adjacent lane can still admit traffic");
            }
        }
        h.assertTrue(!RoadTraffic.canJoin(city, point.add(3, 0, 0), Direction.NORTH, carLayout),
                "The local limit prevents more cars joining an already crowded street");
        h.succeed();
    }

    @GameTest(structure = "napuli:police_arena", maxTicks = 650, padding = 12)
    public void aBlockedQueueReleasesItsDriversAndClearsTheStreet(GameTestHelper h) {
        var city = h.getLevel();
        var firstChunk = ChunkPos.containing(h.absolutePos(new BlockPos(1, 0, 0)));
        var lastChunk = ChunkPos.containing(h.absolutePos(new BlockPos(14, 0, 23)));
        var forced = ChunkPos.rangeClosed(firstChunk, lastChunk)
                .filter(chunk -> city.setChunkForced(chunk.x(), chunk.z(), true)).toList();
        h.runBeforeTestEnd(() -> forced.forEach(chunk -> city.setChunkForced(chunk.x(), chunk.z(), false)));
        for (int x = 1; x <= 14; x++) for (int z = 0; z <= 23; z++) {
            h.setBlock(x, 0, z, x >= 6 && x <= 8 ? Blocks.POLISHED_DEEPSLATE : Blocks.GRASS_BLOCK);
            for (int y = 1; y <= 3; y++)
                h.setBlock(x, y, z, x >= 6 && x <= 8 && z == 17 ? Blocks.BRICKS : Blocks.AIR);
        }
        var personal = Napuli.CITY_VEHICLE.create(city, EntitySpawnReason.EVENT);
        personal.configurePersonal(UUID.randomUUID());
        personal.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(7, 1, 14))));
        h.assertTrue(city.addFreshEntity(personal), "The player's vehicle is part of the blockage");
        var drivers = new ArrayList<NapoliResident>();
        var vehicles = new ArrayList<Entity>();
        var keys = new HashSet<String>();
        var rides = new HashMap<>(city.getAttachedOrElse(CityMobility.RIDES, Map.of()));
        h.runBeforeTestEnd(() -> {
            personal.discard();
            drivers.forEach(Entity::discard);
            vehicles.forEach(Entity::discard);
            var remainingRides = new HashMap<>(city.getAttachedOrElse(CityMobility.RIDES, Map.of()));
            keys.forEach(remainingRides::remove);
            city.setAttached(CityMobility.RIDES, Map.copyOf(remainingRides));
            var remainingOwned = new HashMap<>(city.getAttachedOrElse(CityMobility.OWNED, Map.of()));
            keys.forEach(remainingOwned::remove);
            city.setAttached(CityMobility.OWNED, Map.copyOf(remainingOwned));
        });
        var goal = h.absolutePos(new BlockPos(7, 1, 21));
        for (var kind : List.of("car", "scooter")) {
            var at = h.absolutePos(new BlockPos(7, 1, kind.equals("car") ? 8 : 2));
            var npc = actor(city, UUID.randomUUID(), at);
            drivers.add(npc);
            var vehicle = CityMobility.create(city, person(city, npc.getUUID(), 30), kind, at);
            h.assertTrue(vehicle != null, "The " + kind + " has room to spawn in the lane");
            vehicles.add(vehicle);
            h.assertTrue(npc.startRiding(vehicle), "The resident boards the " + kind);
            var key = npc.getStringUUID();
            keys.add(key);
            long now = city.getGameTime();
            var journey = new CityJourneys.Journey(List.of(at, goal), now, now + 300, goal, now);
            rides.put(key, new CityMobility.Ride(kind, journey, 1, goal));
        }
        city.setAttached(CityMobility.RIDES, Map.copyOf(rides));
        h.runAtTickTime(600, () -> h.assertTrue(vehicles.stream().allMatch(Entity::isRemoved),
                "The blocked drivers clear before test cleanup: " + vehicles.stream()
                        .map(vehicle -> vehicle.blockPosition() + " ticks=" + vehicle.tickCount
                                + " rider=" + vehicle.getFirstPassenger() + " reason=" + vehicle.getRemovalReason()).toList()));
        h.succeedWhen(() -> {
            h.assertTrue(vehicles.stream().allMatch(vehicle -> vehicle.getRemovalReason() == Entity.RemovalReason.DISCARDED),
                    "The queue drains after both resident vehicles stop making progress: " + vehicles.stream().map(Entity::blockPosition).toList());
            h.assertTrue(personal.isAlive(), "The player's car remains in the world: " + personal.getRemovalReason());
            for (var npc : drivers) {
                h.assertTrue(npc.isAlive() && !npc.isPassenger() && !CityMobility.inTransit(city, npc.getUUID())
                        && city.getAttachedOrElse(CityMobility.OWNED, Map.of()).containsKey(npc.getStringUUID()),
                        "Each resident can continue on foot and keeps their vehicle in the parking registry");
            }
        });
    }

    @GameTest(structure="napuli:police_arena")
    public void aTurningTramGivesPedestriansRoomToClearItsCorner(GameTestHelper h) {
        isolated(h,city->{
            var center=h.absolutePos(new BlockPos(7,3,7));
            floor(city,center,8);
            var pedestrian=NapoliResident.spawn(city,NapoliResident.Role.PASSERBY,center.offset(2,0,-2),0);
            pedestrian.setOnGround(true);
            var tram=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);
            tram.configureNetwork("T1/0",2);
            var at=Vec3.atBottomCenterOf(center);
            tram.setPos(at);
            var starting=CityVehicle.roadBox(at,0,2);
            var turned=CityVehicle.roadBox(at.add(-.15,0,.15),45,2);
            try {
                h.assertTrue(!starting.intersects(pedestrian.getBoundingBox())&&turned.intersects(pedestrian.getBoundingBox()),
                        "An actor beside the tram blocks only the turned envelope");
                h.assertTrue(!RoadTraffic.clearStep(city,tram,starting,turned,.07),"The tram waits rather than entering the pedestrian's space");
                var path=pedestrian.getNavigation().getPath();
                h.assertTrue(path!=null&&path.canReach()&&!turned.intersects(pedestrian.getDimensions(net.minecraft.world.entity.Pose.STANDING)
                        .makeBoundingBox(Vec3.atBottomCenterOf(path.getTarget()))),"The pedestrian has a reachable refuge outside the turning envelope");
            } finally {
                pedestrian.discard();
                tram.discard();
            }
        });
        h.succeed();
    }

    @GameTest(structure = "napuli:police_arena")
    public void parkedVehiclesFromOlderSavesStopBlockingTheRoad(GameTestHelper h) {
        var city = h.getLevel();
        var at = h.absolutePos(new BlockPos(7, 1, 7));
        var owner = person(city, UUID.randomUUID(), 30);
        var parked = CityMobility.create(city, owner, "scooter", at);
        h.assertTrue(parked != null && parked.shouldBeSaved(), "The fixture has a parked resident vehicle from a previous save");
        h.runBeforeTestEnd(parked::discard);
        parked.tickCount = 40;
        h.assertTrue(CityMobility.drive(parked, city) && parked.isRemoved(), "A loaded vehicle without a trip clears the lane after a short grace period");
        h.succeed();
    }
    @GameTest public void distantDriversKeepTheirRealVehicleAndDestination(GameTestHelper h){
        // Other tests in the same batch can have nearby mock players. Keep this explicitly unseen fixture above them.
        isolated(h,city->{var origin=h.absolutePos(new BlockPos(5,3,5));var at=new BlockPos(origin.getX(),300,origin.getZ());floor(city,at,10);var npc=actor(city,UUID.randomUUID(),at);var c=person(city,npc.getUUID(),30);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(0,List.of(c)));var vehicle=CityMobility.create(city,c,"scooter",at);h.assertTrue(vehicle!=null&&npc.startRiding(vehicle),"Fixture mounts a real scooter");h.assertTrue(city.players().stream().noneMatch(p->p.distanceToSqr(vehicle)<112*112),"The virtual travel fixture really has no observers");var goal=at.east(160);city.setAttached(CityMobility.RIDES,Map.of(c.id().toString(),new CityMobility.Ride("scooter",new CityJourneys.Journey(List.of(at,goal),city.getGameTime(),city.getGameTime()+640,goal,0),1,goal.south(4))));
            try{
                CityMobility.drive(vehicle,city);
                h.assertTrue(!vehicle.isRemoved()&&!npc.isRemoved()&&npc.getVehicle()==vehicle&&CityMobility.inTransit(city,c.id()),
                        "A resident stays aboard the same vehicle outside a player's view");
                h.assertTrue(vehicle.shouldBeSaved()&&npc.getUUID().equals(CityMobility.owner(vehicle))
                                &&CityMobility.ride(city,c.id()).goal().equals(goal.south(4)),
                        "The physical vehicle retains its owner and the trip retains its goal");
            }
            finally{npc.stopRiding();npc.discard();vehicle.discard();}
        });h.succeed();
    }
    @GameTest public void residentScootersNeverEnterThePlayersGarage(GameTestHelper h){
        isolated(h,city->HousingCapacityGameTest.withPlayers(h,1,players->{var at=h.absolutePos(new BlockPos(5,3,5));floor(city,at,10);var npc=actor(city,UUID.randomUUID(),at);var c=person(city,npc.getUUID(),30);var bike=(Motorino)CityMobility.create(city,c,"scooter",at);
            try{h.assertTrue(bike!=null&&bike.shouldBeSaved()&&c.id().equals(CityMobility.owner(bike)),"A resident scooter keeps its entity and its registered owner");h.assertTrue(!players.getFirst().startRiding(bike)&&ScooterGarage.get(city,bike.getUUID())==null,"A player cannot claim the resident's scooter or register a recovery token for it");}
            finally{npc.discard();if(bike!=null)bike.discard();}
        }));h.succeed();
    }
    @GameTest public void npcPassengersBoardBusTramAndMetroAndPayOnlyOnce(GameTestHelper h){
        for(String id:List.of("B5","T1","M6"))isolated(h,city->{var line=CityNetwork.line(id);String from=line.stops().getFirst(),to=line.stops().get(1);int phase=CityNetwork.plan(line).frames().stream().filter(f->f.stop().equals(from)&&CityNetwork.towards(line,f.start()+1,from,to)).findFirst().orElseThrow().start()+1;city.setAttached(CityNetwork.EPOCH,city.getGameTime()-phase);long clock=city.getOverworldClockTime();setClock(city,6000);
            var at=CityNetwork.stop(from).boarding(line);floor(city,at,12);var npc=actor(city,UUID.randomUUID(),at);var c=person(city,npc.getUUID(),30);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(0,List.of(c)));var ticket=new CityNetwork.Ticket(List.of(new CityNetwork.Leg(id,from,to)),"waiting","",city.getGameTime(),0,0,false);
            try{
                var boarded=CityNetwork.process(city,npc,ticket,false);
                h.assertTrue(boarded!=null&&boarded.state().equals("riding")&&npc.getVehicle() instanceof CityVehicle,"The resident physically boards "+id);
                var vehicle=(CityVehicle)npc.getVehicle();
                var driver=vehicle.serviceDriver();
                h.assertTrue(driver!=null&&driver.getVehicle()==vehicle&&!driver.shouldBeSaved(),"The public vehicle has a dedicated NPC driver: "+id);
                h.assertTrue(vehicle.passengerCount()==1&&!vehicle.passengerLocation(driver).equals(vehicle.passengerLocation(npc)),
                        "The driver has a separate cockpit and does not use a passenger seat: "+id);
                h.assertTrue(vehicle.ensureRouteDriver(city)&&vehicle.serviceDriver()==driver,"Repeated requests keep the same driver: "+id);
                h.assertTrue(NapoliCivicLife.profile(city,c.id()).balance()==98,"The actual urban fare is paid on boarding: "+id);
                CityNetwork.process(city,npc,boarded,false);
                h.assertTrue(NapoliCivicLife.profile(city,c.id()).balance()==98,"Remaining onboard does not charge another fare: "+id);
            }finally{
                var v=npc.getVehicle();npc.stopRiding();npc.discard();
                if(v instanceof CityVehicle vehicle){vehicle.discardServiceDrivers();vehicle.discard();}
                setClock(city,clock);
            }
        });h.succeed();
    }
    @GameTest public void virtualPassengersReserveCapacityWithoutChargingWaitingResidents(GameTestHelper h){
        isolated(h,city->{var line=CityNetwork.line("B5");String from=line.stops().getFirst(),to=line.stops().get(1);int phase=CityNetwork.plan(line).frames().stream().filter(f->f.stop().equals(from)&&CityNetwork.towards(line,f.start()+1,from,to)).findFirst().orElseThrow().start()+1;city.setAttached(CityNetwork.EPOCH,city.getGameTime()-phase-CityNetwork.delay(city,"B5/0"));long clock=city.getOverworldClockTime();setClock(city,6000);
            var at=CityNetwork.stop(from).boarding(line);floor(city,at,12);var npc=actor(city,UUID.randomUUID(),at);var c=person(city,npc.getUUID(),30);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(0,List.of(c)));var legs=List.of(new CityNetwork.Leg(line.id(),from,to));var all=new HashMap<String,CityNetwork.Ticket>();for(int i=0;i<line.capacity();i++)all.put(UUID.randomUUID().toString(),new CityNetwork.Ticket(legs,"riding","B5/0",0,city.getGameTime()+500,0,true));city.setAttached(CityNetwork.NPC,Map.copyOf(all));
            try{var waiting=CityNetwork.process(city,npc,new CityNetwork.Ticket(legs,"waiting","",city.getGameTime(),0,0,false),false);h.assertTrue(waiting!=null&&waiting.state().equals("waiting")&&!npc.isPassenger(),"Virtual passengers still occupy the bus seats");h.assertTrue(NapoliCivicLife.profile(city,c.id()).balance()==100,"Waiting for a full bus costs nothing");}
            finally{npc.discard();setClock(city,clock);}
        });h.succeed();
    }
    @GameTest public void shortTripsAndUnaffordableTransitRemainOnFoot(GameTestHelper h){
        isolated(h,city->{var at=h.absolutePos(new BlockPos(3,3,3));floor(city,at,8);var npc=actor(city,new UUID(0,5),at);var c=person(city,npc.getUUID(),30).withMoney(1,-1);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(0,List.of(c)));
            try{h.assertTrue(!CityMobility.commute(npc,city,c,at.east(10))&&!CityNetwork.commute(npc,city,at.east(300)),"Short trips and trips without the fare do not create tickets or debts");h.assertTrue(npc.getVehicle()==null&&city.getAttachedOrElse(CityNetwork.NPC,Map.of()).isEmpty(),"The resident remains on foot");}finally{npc.discard();}
        });h.succeed();
    }
    @GameTest public void virtualTransitUsesTheVehiclePositionAndCannotWorkAtHome(GameTestHelper h){
        isolated(h,city->{var c=person(city,UUID.randomUUID(),30);var home=NapoliCivicLife.home(c);long now=city.getGameTime();city.setAttached(CityJourneys.JOURNEYS,Map.of(c.id().toString(),new CityJourneys.Journey(List.of(home,home),now,now+1,home,now)));var line=CityNetwork.line("M6");var leg=new CityNetwork.Leg(line.id(),line.stops().getFirst(),line.stops().get(1));city.setAttached(CityNetwork.NPC,Map.of(c.id().toString(),new CityNetwork.Ticket(List.of(leg),"riding","M6/0",now,now+1000,0,true)));
            var actual=BlockPos.containing(CityNetwork.position(city,line,0).point());h.assertTrue(CityJourneys.position(city,c,home).equals(actual),"An unmaterialized passenger is located on the actual train");h.assertTrue(!CityJourneys.at(city,c,home,12),"A passenger cannot use furniture, shop or work through an old walking journey");
            city.removeAttached(CityNetwork.NPC);city.setAttached(CityMobility.RIDES,Map.of(c.id().toString(),new CityMobility.Ride("car",new CityJourneys.Journey(List.of(home,home.east(100)),now,now+400,home.east(100),now),1,home.east(104))));h.assertTrue(!CityJourneys.at(city,c,home,12),"A virtual driver also waits until dismounting to use the destination");
        });h.succeed();
    }

    @GameTest(structure="napuli:police_arena", maxTicks=260)
    public void roadVehiclesFollowAPavedBendAndLeaveTheGrassClear(GameTestHelper h) {
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            boolean road = x >= 1 && x <= 14 && (z >= 1 && z <= 4 || z >= 11 && z <= 14 || x >= 10 && z >= 1 && z <= 14);
            h.setBlock(x, 0, z, road ? Blocks.POLISHED_DEEPSLATE : Blocks.GRASS_BLOCK);
            for (int y = 1; y <= 4; y++) h.setBlock(x, y, z, Blocks.AIR);
        }
        var city = h.getLevel();
        var start = h.absolutePos(new BlockPos(3, 1, 2));
        var goal = h.absolutePos(new BlockPos(3, 1, 12));
        var car = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        car.configureResident();
        car.setPos(Vec3.atBottomCenterOf(start));
        car.setOnGround(true);
        h.runBeforeTestEnd(car::discard);
        h.onEachTick(() -> {
            var result = RoadDriving.advance(car, city, goal, .3, .45);
            h.assertTrue(RoadDriving.paved(city, car.blockPosition()), "The car never cuts across the grass between the streets");
            if (result == RoadDriving.Result.ARRIVED) h.succeed();
        });
    }

    @GameTest(structure="napuli:police_arena", maxTicks=220)
    public void aDriverWaitsAndThenPassesAStationaryPedestrianWithClearance(GameTestHelper h) {
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            h.setBlock(x, 0, z, Blocks.POLISHED_DEEPSLATE);
            for (int y = 1; y <= 4; y++) h.setBlock(x, y, z, Blocks.AIR);
        }
        var city = h.getLevel();
        var start = h.absolutePos(new BlockPos(7, 1, 3));
        var goal = h.absolutePos(new BlockPos(7, 1, 12));
        var pedestrian = NapoliResident.spawn(city, NapoliResident.Role.PASSERBY, start.south(3), 0);
        pedestrian.setNoAi(true);
        var car = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        car.configureResident();
        car.setPos(Vec3.atBottomCenterOf(start));
        car.setOnGround(true);
        h.runBeforeTestEnd(() -> { car.discard(); pedestrian.discard(); });
        h.onEachTick(() -> {
            var result = RoadDriving.advance(car, city, goal, .3, .45);
            h.assertTrue(!car.getBoundingBox().intersects(pedestrian.getBoundingBox()), "The car gives the pedestrian space");
            if (h.getTick() <= 10) h.assertTrue(car.blockPosition().equals(start), "The car yields before attempting a deviation");
            if (result == RoadDriving.Result.ARRIVED) h.succeed();
        });
    }

    @GameTest(structure="napuli:police_arena", maxTicks=160)
    public void aHonkingDriverWaitsForAPedestrianToWalkOntoTheSidewalk(GameTestHelper h) {
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            h.setBlock(x, 0, z, x >= 5 && x <= 9 ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_STONE);
            for (int y = 1; y <= 4; y++) h.setBlock(x, y, z, x < 5 ? Blocks.BRICKS : Blocks.AIR);
        }
        var city = h.getLevel();
        var start = h.absolutePos(new BlockPos(7, 1, 3));
        var goal = h.absolutePos(new BlockPos(7, 1, 13));
        var pedestrian = NapoliResident.spawn(city, NapoliResident.Role.PASSERBY, h.absolutePos(new BlockPos(7, 1, 8)), 0);
        var car = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        car.configurePersonal(UUID.randomUUID());
        car.setPos(Vec3.atBottomCenterOf(start));
        car.setOnGround(true);
        h.assertTrue(city.addFreshEntity(car), "The car is present as the pedestrian walks away from it");
        long began = city.getGameTime();
        var steppedAside = new boolean[1];
        h.runBeforeTestEnd(() -> { car.discard(); pedestrian.discard(); });
        h.onEachTick(() -> {
            var result = RoadDriving.advance(car, city, goal, .3, .45);
            steppedAside[0] |= city.getBlockState(pedestrian.blockPosition().below()).is(Blocks.SMOOTH_STONE);
            h.assertTrue(!car.getBoundingBox().intersects(pedestrian.getBoundingBox()), "The driver keeps clear of the pedestrian");
            if (h.getTick() >= 18)
                h.assertTrue(car.mechanics().lastHornTick() >= began, "A pedestrian who stays ahead triggers the courtesy horn");
            if (result == RoadDriving.Result.ARRIVED) {
                h.assertTrue(steppedAside[0], "The pedestrian reached the open sidewalk across from the wall");
                h.succeed();
            }
        });
    }

    @GameTest(structure="napuli:police_arena")
    public void vehiclesAtACrossingRespectPriorityAndLetAnOccupiedCrossingClear(GameTestHelper h) {
        var city = h.getLevel();
        var crossing = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(7, 1, 7)));
        var car = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        var ambulance = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        var east = new Vec3(1, 0, 0);
        var south = new Vec3(0, 0, 1);
        car.setPos(crossing.add(-6, 0, 0));
        car.setYRot(-90);
        ambulance.setPos(crossing.add(0, 0, -6));
        ambulance.serviceKind(1);
        h.assertTrue(city.addFreshEntity(car) && city.addFreshEntity(ambulance), "Both drivers are on the crossing approaches");
        try {
            RoadTraffic.signal(car, east, city.getGameTime());
            RoadTraffic.signal(ambulance, south, city.getGameTime());
            h.assertTrue(RoadTraffic.crossing(city, car, east) == RoadTraffic.Crossing.YIELD
                            && RoadTraffic.crossing(city, ambulance, south) == RoadTraffic.Crossing.CLEAR,
                    "The ambulance passes first when both are still approaching");
            car.setPos(crossing);
            h.assertTrue(RoadTraffic.crossing(city, car, east) == RoadTraffic.Crossing.CLEAR
                            && RoadTraffic.crossing(city, ambulance, south) == RoadTraffic.Crossing.YIELD,
                    "The ambulance allows a driver who has already entered to finish clearing the crossing");
        } finally {
            car.discard();
            ambulance.discard();
        }
        h.succeed();
    }

    @GameTest(structure="napuli:police_arena", padding=8)
    public void aQueueBeyondAnEmptyCrossingKeepsTheJunctionClear(GameTestHelper h) {
        for (int x = 0; x < 19; x++) for (int z = 0; z < 16; z++) {
            boolean road = x >= 6 && x <= 8 || z >= 6 && z <= 8;
            h.setBlock(x, 0, z, road ? Blocks.POLISHED_DEEPSLATE : Blocks.GRASS_BLOCK);
            for (int y = 1; y <= 4; y++) h.setBlock(x, y, z, Blocks.AIR);
        }
        var city = h.getLevel();
        var car = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        var waiting = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        var east = new Vec3(1, 0, 0);
        car.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1, 1, 7))));
        waiting.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(12, 1, 7))));
        car.setYRot(-90);
        waiting.setYRot(-90);
        h.assertTrue(city.addFreshEntity(waiting), "The queue is loaded in the street after the crossing");
        try {
            h.assertTrue(RoadTraffic.crossing(city, car, east) == RoadTraffic.Crossing.EXIT_OCCUPIED,
                    "The driver reserves room for the entire car even without cross traffic");
            waiting.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(17, 1, 7))));
            h.assertTrue(RoadTraffic.crossing(city, car, east) == RoadTraffic.Crossing.CLEAR,
                    "The driver can enter when the queue leaves enough space beyond the crossing");
        } finally {
            car.discard();
            waiting.discard();
        }
        h.succeed();
    }

    @GameTest(structure="napuli:police_arena", maxTicks=75)
    public void aDriverAnticipatesACrossingAndOnlyEscalatesForAStoppedPedestrian(GameTestHelper h) {
        var city = h.getLevel();
        var start = h.absolutePos(new BlockPos(7, 1, 3));
        var car = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        car.setPos(Vec3.atBottomCenterOf(start));
        var crossing = Vec3.atBottomCenterOf(start.south(4));
        var pedestrian = NapoliResident.spawn(city, NapoliResident.Role.PASSERBY, start.south(4), 0);
        pedestrian.setNoAi(true);
        var south = new Vec3(0, 0, 1);
        long quiet = car.mechanics().lastHornTick();
        var beeps = new ArrayList<Long>();
        h.runBeforeTestEnd(() -> {car.discard();pedestrian.discard();});
        h.onEachTick(() -> {
            int tick = (int)h.getTick();
            boolean approaching = tick < 8, leaving = tick >= 8 && tick < 20;
            pedestrian.setPos(approaching ? crossing.add(2.2, 0, 0) : leaving ? crossing.add(.8, 0, 0) : crossing);
            pedestrian.xo = pedestrian.getX();
            pedestrian.zo = pedestrian.getZ();
            pedestrian.setDeltaMovement(approaching ? new Vec3(-.16, 0, 0) : leaving ? new Vec3(.06, 0, 0) : Vec3.ZERO);
            var risk = RoadTraffic.watchPedestrians(city, car, south, 6, .3);
            if (approaching || leaving) {
                h.assertTrue(risk.gap() < 2 && risk.clearing(), "Drivers anticipate pedestrians entering or leaving the lane");
                h.assertTrue(car.mechanics().lastHornTick() == quiet, "A pedestrian in motion gets time to cross");
            }
            long beep = car.mechanics().lastHornTick();
            if (beep != quiet && (beeps.isEmpty() || beeps.getLast() != beep)) beeps.add(beep);
            if (beeps.size() == 3) {
                h.assertTrue(beeps.get(1) - beeps.getFirst() >= 18 && beeps.getLast() - beeps.get(1) == 4,
                        "A persistent blockage gets a courtesy beep followed by the two short warning blasts");
                h.succeed();
            }
        });
    }

    @GameTest(structure="napuli:police_arena", maxTicks=290, padding=16)
    public void aLoadedTruckChoosesTheWideStreetAtAFork(GameTestHelper h) {
        for (int x = 2; x <= 18; x++) for (int z = 0; z <= 28; z++) {
            boolean road = z <= 8 || z >= 19 || x >= 4 && x <= 6 || x >= 12 && x <= 16;
            h.setBlock(x, 0, z, road ? Blocks.POLISHED_DEEPSLATE : Blocks.GRASS_BLOCK);
            for (int y = 1; y <= 4; y++) h.setBlock(x, y, z, Blocks.AIR);
        }
        var city = h.getLevel();
        var start = h.absolutePos(new BlockPos(9, 1, 4));
        var goal = h.absolutePos(new BlockPos(9, 1, 23));
        var wide = h.absolutePos(new BlockPos(12, 1, 10));
        var truck = Napuli.CITY_VEHICLE.create(city, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        truck.serviceKind(3);
        truck.winchProgress(1);
        truck.setPos(Vec3.atBottomCenterOf(start));
        truck.setOnGround(true);
        var wideStreet = new boolean[1];
        h.runBeforeTestEnd(truck::discard);
        h.onEachTick(() -> {
            var result = RoadDriving.advance(truck, city, goal, .48, .4);
            wideStreet[0] |= truck.getZ() >= wide.getZ() && truck.getZ() < wide.getZ() + 8 && truck.getX() >= wide.getX();
            h.assertTrue(RoadDriving.paved(city, truck.blockPosition()), "The loaded truck remains on the road");
            if (result == RoadDriving.Result.ARRIVED) {
                h.assertTrue(wideStreet[0], "Extra room for the loaded truck takes precedence over a tight lane");
                h.succeed();
            }
        });
    }
    private static final List<AttachmentType<?>> TYPES=List.of(NapoliCivicLife.CENSUS,CityJourneys.JOURNEYS,CityMobility.OWNED,CityMobility.RIDES,CityNetwork.NPC,CityNetwork.NPC_PASSES,CityNetwork.EPOCH,WorkEconomy.FUND);
    private record FixtureBlock(net.minecraft.world.level.block.state.BlockState state,net.minecraft.nbt.CompoundTag data){}
    private static final Map<BlockPos,FixtureBlock> FLOOR=new LinkedHashMap<>();
    private static void isolated(GameTestHelper h,java.util.function.Consumer<ServerLevel> body){var city=h.getLevel();var saved=new HashMap<AttachmentType<?>,Object>();for(var t:TYPES)saved.put(t,city.removeAttached(t));try{body.accept(city);}finally{
        for(var e:FLOOR.entrySet())city.setBlock(e.getKey(),e.getValue().state(),18);
        for(var e:FLOOR.entrySet())if(e.getValue().data()!=null&&city.getBlockEntity(e.getKey()) instanceof net.minecraft.world.level.block.entity.BlockEntity be)be.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING,city.registryAccess(),e.getValue().data()));FLOOR.clear();
        for(var t:TYPES)restore(city,t,saved.get(t));}}
    private static NapoliResident actor(ServerLevel city,UUID id,BlockPos at){var npc=NapoliResident.create(city,NapoliResident.Role.CIVIC_MAN,at,0);npc.setUUID(id);npc.setNoAi(true);city.addFreshEntity(npc);return npc;}
    static NapoliCivicLife.Citizen person(ServerLevel city,UUID id,int age){return new NapoliCivicLife.Citizen(id,"Residente in viaggio",false,NapoliBroadcast.day(city)-(long)age*CityLifeConfig.settings.daysPerYear,100,-1,"","public_0","",true);}
    /** a place by a real street from which a car can leave */
    private static BlockPos curbside(ServerLevel city,BlockPos goal){
        for(var name:List.of("garibaldi","medaglie","tecchio","vittoria","dante","cavour")){
            var roads=CityMobility.streets(NapoliAtlas.find(name).arrival(),goal);if(roads.isEmpty())continue;
            var at=roads.getFirst();RealCityFixture.draw(city,at,24);
            for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++){int x=at.getX()+dx,z=at.getZ()+dz;var feet=new BlockPos(x,CityStreets.walkingHeight(x,z)+1,z);if(RoadDriving.departure(city,feet,roads.getLast())!=null)return at;}
        }throw new IllegalStateException("No street where a car can leave");
    }
    private static void floor(ServerLevel city,BlockPos at,int radius){for(var p:BlockPos.betweenClosed(at.offset(-radius,-1,-radius),at.offset(radius,3,radius))){var be=city.getBlockEntity(p);FLOOR.putIfAbsent(p.immutable(),new FixtureBlock(city.getBlockState(p),be==null?null:be.saveWithFullMetadata(city.registryAccess())));city.setBlock(p,p.getY()==at.getY()-1?Blocks.POLISHED_DEEPSLATE.defaultBlockState():Blocks.AIR.defaultBlockState(),18);}}
    private static void setClock(ServerLevel city,long time){city.getServer().getCommands().performPrefixedCommand(city.getServer().createCommandSourceStack(),"time set "+time);}
    @SuppressWarnings({"rawtypes","unchecked"}) private static void restore(ServerLevel city,AttachmentType type,Object value){if(value==null)city.removeAttached(type);else city.setAttached(type,value);}
}
