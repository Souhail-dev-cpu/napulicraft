package dev.napuli;

import com.mojang.serialization.*;
import java.util.*;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class CityExpansionGameTest {
    @GameTest public void personalCarWaitsForInvitedPassengerAndReleasesThemAtTheCurb(GameTestHelper h) {
        scene(h,(p,s)->{
            var at=p.blockPosition();
            var npc=s.citizen(at.east(4));
            CitySocial.put(s.city,npc.getUUID(),p.getUUID(),new CitySocial.Bond(75,3,0,2,0,-1,-1,-1));
            var car=Napuli.CITY_VEHICLE.create(s.city,EntitySpawnReason.EVENT);
            car.configurePersonal(p.getUUID());
            car.setPos(p.position());
            s.city.addFreshEntity(car);
            s.actors.add(car);
            h.assertTrue(p.startRiding(car) && CityPassengers.invite(p,npc) && !npc.isPassenger(),
                    "A distant invited passenger first approaches the owner's car");
            car.setDeltaMovement(new net.minecraft.world.phys.Vec3(0,0,.3));
            CityPassengers.tick(s.city);
            h.assertTrue(!CityPassengers.hold(npc) && !npc.isPassenger(),"Driving away cancels the invitation");
            car.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            h.assertTrue(CityPassengers.invite(p,npc),"The owner can invite the friend again");
            npc.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(at.east(2)));
            CityPassengers.tick(s.city);
            h.assertTrue(npc.getVehicle()==car && car.getControllingPassenger()==p,"The invited friend boards as a passenger");
            p.stopRiding();
            h.assertTrue(npc.getVehicle()==car && car.getControllingPassenger()==null,"The departing driver cannot transfer control to the friend");
            CityPassengers.tick(s.city);
            h.assertTrue(!npc.isPassenger() && !CityPassengers.hold(npc)
                    && !p.getBoundingBox().intersects(npc.getBoundingBox()),"Both leave at separate points");
        });
        h.succeed();
    }

    @GameTest(maxTicks=400) public void friendsBoardActualCarsAndBikesWithoutBecomingDrivers(GameTestHelper h){scene(h,(p,s)->{
        var start=p.position();for(boolean bike:List.of(false,true)){p.setPos(start);var npc=s.citizen(p.blockPosition().east(2));CitySocial.put(s.city,npc.getUUID(),p.getUUID(),new CitySocial.Bond(75,3,0,2,0,-1,-1,-1));var vehicle=bike?Napuli.MOTORINO.create(s.city,EntitySpawnReason.EVENT):Napuli.CITY_VEHICLE.create(s.city,EntitySpawnReason.EVENT);vehicle.setPos(p.position());vehicle.setNoGravity(true);if(vehicle instanceof CityVehicle car)car.setStolenVehicle(true);s.city.addFreshEntity(vehicle);s.actors.add(vehicle);
            h.assertTrue(p.startRiding(vehicle,true,false)&&CityPassengers.invite(p,npc),"A trusted nearby citizen boards a real "+(bike?"scooter":"car"));h.assertTrue(CityPassengers.hold(npc)&&vehicle.getControllingPassenger()==p,"The player remains the only driver and the NPC schedule cannot unboard a friend");npc.stopRiding();npc.removeAttached(CityPassengers.RIDER);p.stopRiding();vehicle.discard();npc.discard();}
    });}

    @GameTest(maxTicks=400) public void dangerousDrivingProducesPersistentFearAndOnlyOneTrustPenalty(GameTestHelper h){scene(h,(p,s)->{
        int stress=0;for(int i=0;i<5;i++)stress=CityPassengers.stress(stress,.7,.7,80,false);h.assertTrue(stress>=55&&CityPassengers.stress(stress,.7,.7,0,true)>stress,"Repeated unsafe turns and impacts cause a stop request");
        var npc=s.citizen(p.blockPosition().east(2));var car=Napuli.CITY_VEHICLE.create(s.city,EntitySpawnReason.EVENT);car.setStolenVehicle(true);car.setPos(p.position());s.city.addFreshEntity(car);s.actors.add(car);CitySocial.put(s.city,npc.getUUID(),p.getUUID(),new CitySocial.Bond(75,3,0,0,0,-1,-1,-1));p.startRiding(car);h.assertTrue(CityPassengers.invite(p,npc),"The passenger accepts the ride");
        var ride=npc.getAttached(CityPassengers.RIDER);npc.setAttached(CityPassengers.RIDER,new CityPassengers.Ride(ride.driver(),ride.vehicle(),ride.joined(),60,-600,false,false));CityPassengers.tick(s.city);int after=CitySocial.bond(s.city,npc.getUUID(),p.getUUID()).trust();CityPassengers.tick(s.city);h.assertTrue(npc.getAttached(CityPassengers.RIDER).stop()&&after==69&&CitySocial.bond(s.city,npc.getUUID(),p.getUUID()).trust()==after,"A stop request survives updates and cannot repeatedly remove trust");p.stopRiding();npc.stopRiding();
    });}

    @GameTest(maxTicks=400) public void promisesConsumeRealBreadAndCannotBeFulfilledTwice(GameTestHelper h){scene(h,(p,s)->{
        var npc=s.citizen(p.blockPosition().east(2));h.assertTrue(CityCompanionship.promise(p,npc.getUUID()),"One concrete promise is accepted");h.assertTrue(!CityCompanionship.fulfill(p,npc.getUUID()),"An empty inventory cannot keep a promise");p.getInventory().add(new ItemStack(Items.BREAD,2));h.assertTrue(CityCompanionship.fulfill(p,npc.getUUID())&&!CityCompanionship.fulfill(p,npc.getUUID()),"Exactly one delivery settles the promise");h.assertTrue(WorkResources.count(p,Items.BREAD)==0&&CityCompanionship.memory(p,npc.getUUID()).contains("mantenuto"),"Two actual loaves are consumed and the citizen remembers");
        var old=CityCompanionship.get(s.city,npc.getUUID(),p.getUUID());CityCompanionship.put(s.city,npc.getUUID(),p.getUUID(),new CityCompanionship.Contact("pane",-122,-121,0,"",0,"",0,-1));CityCompanionship.tick(s.city);int trust=CitySocial.bond(s.city,npc.getUUID(),p.getUUID()).trust();CityCompanionship.tick(s.city);h.assertTrue(CityCompanionship.get(s.city,npc.getUUID(),p.getUUID()).outcome()==2&&CitySocial.bond(s.city,npc.getUUID(),p.getUUID()).trust()==trust,"An overdue promise is penalized once, even after many game days");
    });}

    @GameTest(maxTicks=400) public void friendshipInvitationsExpireWithoutGivingOwnershipOrStorage(GameTestHelper h){scene(h,(p,s)->{
        var npc=s.citizen(p.blockPosition().east(2));CitySocial.put(s.city,npc.getUUID(),p.getUUID(),new CitySocial.Bond(75,3,0,1,0,-1,-1,-1));h.assertTrue(CityCompanionship.visit(p,NapoliCivicLife.profile(s.city,npc.getUUID())),"A resident can invite a trusted visitor into their own unowned home");h.assertTrue(HouseGuests.invited(s.city,s.home.id(),p.getUUID())&&NapoliProperties.owner(s.city,s.home)==null,"An invitation grants hospitality without changing the deed");
        var c=CityCompanionship.get(s.city,npc.getUUID(),p.getUUID());CityCompanionship.put(s.city,npc.getUUID(),p.getUUID(),new CityCompanionship.Contact(c.promise(),c.opened(),c.due(),c.outcome(),c.memory(),c.at(),c.home(),0,c.rewarded()));CityCompanionship.tick(s.city);h.assertTrue(!HouseGuests.invited(s.city,s.home.id(),p.getUUID()),"An expired visit revokes the matching temporary permission");
    });}

    @GameTest(maxTicks=400) public void requestsReserveNpcMoneyAndResolveActualShortagesExactlyOnce(GameTestHelper h){scene(h,(p,s)->{
        var npc=s.citizen(p.blockPosition().east(2));var c=NapoliCivicLife.profile(s.city,npc.getUUID());var stock=CityEconomy.stock(s.city,CityEconomy.business(c));CityEconomy.put(s.city,CityEconomy.business(c),new CityEconomy.Stock(0,stock.flour(),stock.bread(),stock.processed(),stock.delivered()));
        h.assertTrue(CityRequests.post(s.city,c,"stock",npc.blockPosition(),""),"A real shortage creates a request");String key=CityRequests.id(c.id(),"stock",NapoliBroadcast.day(s.city));h.assertTrue(CityRequests.acceptAt(p,key)&&NapoliCivicLife.profile(s.city,c.id()).balance()==80,"Accepting reserves twenty euros from the citizen's finite balance");p.getInventory().add(new ItemStack(Items.WHEAT,12));int wallet=NapoliStreet.cash(p);h.assertTrue(CityRequests.fulfillAt(p,key)&&!CityRequests.fulfillAt(p,key),"An accepted request can only settle once");h.assertTrue(WorkResources.count(p,Items.WHEAT)==0&&NapoliStreet.cash(p)==wallet+20&&CityEconomy.stock(s.city,CityEconomy.business(c)).grain()==12,"Payment and actual shop replenishment match the delivered wheat");
    });}

    @GameTest(maxTicks=400) public void overdueRequestEscrowReturnsToItsPayerOnce(GameTestHelper h){scene(h,(p,s)->{
        var npc=s.citizen(p.blockPosition().east(2));var c=NapoliCivicLife.profile(s.city,npc.getUUID());CityRequests.post(s.city,c,"care",npc.blockPosition(),"");String key=CityRequests.id(c.id(),"care",NapoliBroadcast.day(s.city));h.assertTrue(CityRequests.acceptAt(p,key),"An ill neighbor reserves the reward");var r=s.city.getAttached(CityRequests.REQUESTS).get(key);CityRequests.put(s.city,key,new CityRequests.Request(r.citizen(),r.kind(),r.place(),-120L*24000,-1,r.helper(),r.reward(),r.state(),r.object()));CityRequests.expire(s.city);CityRequests.expire(s.city);h.assertTrue(NapoliCivicLife.profile(s.city,c.id()).balance()==100,"Even an ancient accepted request refunds its payer exactly once");
    });}

    @GameTest(maxTicks=400) public void closedRequestsCannotClogFutureDaysOrEraseActiveRewards(GameTestHelper h){scene(h,(p,s)->{
        var npc=s.citizen(p.blockPosition().east(2));var c=NapoliCivicLife.profile(s.city,npc.getUUID());long day=NapoliBroadcast.day(s.city);var all=new HashMap<String,CityRequests.Request>();String active="";
        for(int i=0;i<128;i++){UUID citizen=UUID.randomUUID();String key=CityRequests.id(citizen,"meal",day-1);all.put(key,new CityRequests.Request(citizen,"meal",p.blockPosition(),-24000,24000,i==0?p.getUUID().toString():"",8,i==0?1:2,""));if(i==0)active=key;}
        s.city.setAttached(CityRequests.REQUESTS,Map.copyOf(all));h.assertTrue(CityRequests.post(s.city,c,"meal",npc.blockPosition(),""),"Yesterday's closed entries make room for today's genuine problems");h.assertTrue(s.city.getAttached(CityRequests.REQUESTS).size()==128&&s.city.getAttached(CityRequests.REQUESTS).get(active).state()==1,"Capacity cleanup preserves every active escrow");String today=CityRequests.id(c.id(),"meal",day);var request=s.city.getAttached(CityRequests.REQUESTS).get(today);CityRequests.put(s.city,today,request.assigned(p.getUUID().toString(),2));h.assertTrue(!CityRequests.post(s.city,c,"meal",npc.blockPosition(),""),"Keeping current-day receipts prevents repeat rewards");
    });}

    @GameTest(maxTicks=400) public void lostObjectsComeFromPocketsAndOnlyTheirActualTokenCanCompleteTheRequest(GameTestHelper h){scene(h,(p,s)->{
        var npc=s.citizen(p.blockPosition().east(2));var slots=Pickpocket.inventory(npc);for(int i=0;i<9;i++)slots.get(i).set(ItemStack.EMPTY);slots.getFirst().set(new ItemStack(Items.EMERALD,2));var c=NapoliCivicLife.profile(s.city,npc.getUUID());h.assertTrue(CityRequests.lose(s.city,npc,c)&&slots.getFirst().get().getCount()==1,"Losing one object removes it from the actual pocket");String key=CityRequests.id(c.id(),"lost",NapoliBroadcast.day(s.city));var r=s.city.getAttached(CityRequests.REQUESTS).get(key);var dropped=s.city.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,npc.getBoundingBox().inflate(4),e->CityCrimeEvidence.token(e.getItem()).equals(r.object())).getFirst();h.assertTrue(CityRequests.acceptAt(p,key),"The owner accepts help");p.getInventory().add(new ItemStack(Items.EMERALD));h.assertTrue(!CityRequests.fulfillAt(p,key),"An unrelated identical item cannot masquerade as the lost one");p.getInventory().add(dropped.getItem().copy());dropped.discard();h.assertTrue(CityRequests.fulfillAt(p,key)&&slots.getFirst().get().getCount()==2,"Returning the specific object restores the original finite inventory");
    });}

    @GameTest(maxTicks=400) public void provenancePreservesOtherItemDataAndConfiscationLeavesLegitimateItems(GameTestHelper h){scene(h,(p,s)->{
        var npc=s.citizen(p.blockPosition().east(2));var original=new ItemStack(Items.EMERALD);var data=new CompoundTag();data.putString("other_system","keep me");original.set(DataComponents.CUSTOM_DATA,CustomData.of(data));var marked=CityCrimeEvidence.mark(original,npc,p.getUUID());h.assertTrue(CityCrimeEvidence.stolen(marked)&&ItemStack.isSameItemSameComponents(CityCrimeEvidence.clean(marked),original),"Restitution removes only provenance, preserving unrelated components");p.getInventory().add(marked);p.getInventory().add(new ItemStack(Items.DIAMOND));h.assertTrue(CityCrimeEvidence.confiscate(p)==1&&WorkResources.count(p,Items.DIAMOND)==1,"An arrest only seizes recognizable stolen property");
    });}

    @GameTest(maxTicks=400) public void purchasedAndMovedFurnitureBecomesAnActualNpcStation(GameTestHelper h){scene(h,(p,s)->{
        s.own(p);var source=p.blockPosition().east(2);var destination=source.south(2);s.block(source,NapoliFurniture.POLTRONA.defaultBlockState());HomeCustomization.index(s.city,s.home.id(),null,source);int money=NapoliStreet.cash(p);h.assertTrue(HomeCustomization.buyAt(p,"sedia")&&NapoliStreet.cash(p)==money-45,"Purchasing transfers a real chair for its listed price");h.assertTrue(HomeCustomization.selectAt(p,source)&&HomeCustomization.moveAt(p,destination),"An unoccupied owned armchair moves physically");h.assertTrue(s.city.getBlockState(source).isAir()&&s.city.getBlockState(destination).is(NapoliFurniture.POLTRONA),"Moving neither copies nor drops the original furniture");h.assertTrue(CityHomeStations.seats(s.city,s.home,false).stream().anyMatch(v->v.block().equals(destination)),"Guests can discover the new seat through the normal furniture system");s.block(destination,Blocks.AIR.defaultBlockState());
    });}

    @GameTest(maxTicks=400) public void furnitureTransactionsRejectContainersForeignHomesAndFullInventories(GameTestHelper h){scene(h,(p,s)->{
        var source=p.blockPosition().east(2);s.block(source,NapoliFurniture.FRIGORIFERO.defaultBlockState());h.assertTrue(!HomeCustomization.selectAt(p,source),"An unowned home never permits moving its contents");s.own(p);h.assertTrue(!HomeCustomization.selectAt(p,source),"A refrigerator cannot be copied together with its inventory");for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.STONE,64));int money=NapoliStreet.cash(p);h.assertTrue(!HomeCustomization.buyAt(p,"divano")&&NapoliStreet.cash(p)==money,"A full inventory cannot be charged for furniture that would not fit");
    });}

    @GameTest(maxTicks=400) public void renovationChangesOnlyEligibleFloorAndKeepsFurniture(GameTestHelper h){scene(h,(p,s)->{
        s.own(p);var below=p.blockPosition().below();var obstacle=below.east();s.block(obstacle,Blocks.CHEST.defaultBlockState());int money=NapoliStreet.cash(p);h.assertTrue(HomeCustomization.renovateAt(p,true),"An owner can pay for a local floor renovation");h.assertTrue(s.city.getBlockState(below).is(Blocks.SPRUCE_PLANKS)&&s.city.getBlockState(obstacle).is(Blocks.CHEST)&&NapoliStreet.cash(p)<money,"Renovation changes floor tiles while protecting containers");
    });}

    @GameTest(maxTicks=400) public void anAuthoredChairRemainsUsableFromAnotherSideWhenItsOldApproachIsBlocked(GameTestHelper h){scene(h,(p,s)->{
        var authored=CityHomeStations.fixture(s.home,CityLivingHomes.Furniture.SOFA);var at=authored.block();for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)for(int y=-1;y<=2;y++)s.block(at.offset(dx,y,dz),(y<0?Blocks.STONE:Blocks.AIR).defaultBlockState());s.block(at,NapoliFurniture.POLTRONA.defaultBlockState());s.block(authored.stand(),Blocks.STONE.defaultBlockState());s.block(authored.stand().above(),Blocks.STONE.defaultBlockState());var alternative=CityHomeStations.seats(s.city,s.home,false).stream().filter(v->v.block().equals(at)&&!v.stand().equals(authored.stand())).findFirst().orElseThrow();var npc=s.citizen(alternative.stand());CityHomeUse.tick(npc,s.city,NapoliCivicLife.profile(s.city,npc.getUUID()),s.home,NapoliHouseholds.Activity.REST);h.assertTrue(CityMovement.isSeat(npc.getVehicle())&&npc.getVehicle().blockPosition().equals(at),"An NPC physically uses the chair from a free side instead of waiting at its obstructed authored approach");
    });}

    @GameTest(maxTicks=400) public void aSealedNearbyDeskDoesNotReserveAnUnreachableRoomForever(GameTestHelper h){scene(h,(p,s)->{
        s.block(CityLivingHomes.use(s.home,CityLivingHomes.Furniture.DESK).block(),Blocks.AIR.defaultBlockState());var sealed=p.blockPosition().east(2);var reachable=p.blockPosition().west(3).south(3);for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)if(Math.abs(dx)==2||Math.abs(dz)==2)for(int y=0;y<=2;y++)s.block(sealed.offset(dx,y,dz),Blocks.STONE.defaultBlockState());s.block(sealed,NapoliFurniture.WORKTOP.defaultBlockState());s.block(reachable,NapoliFurniture.WORKTOP.defaultBlockState());HomeCustomization.index(s.city,s.home.id(),null,sealed);HomeCustomization.index(s.city,s.home.id(),null,reachable);var npc=s.citizen(sealed.south(3));npc.setOnGround(true);for(int i=0;i<3;i++)CityHomeUse.tick(npc,s.city,NapoliCivicLife.profile(s.city,npc.getUUID()),s.home,NapoliHouseholds.Activity.STUDY);var goal=npc.getNavigation().getTargetPos();h.assertTrue(goal!=null&&goal.distSqr(reachable)<=2,"Bounded route checks skip the closed room and plan toward the usable desk");
    });}

    @GameTest(maxTicks=400) public void apprenticeshipRequiresTimedStepsAssignedToolsAndRealMaterials(GameTestHelper h){scene(h,(p,s)->{
        var c=s.trade(p);int wage=WorkCareer.hourly(p,c);h.assertTrue(WorkApprenticeship.practiceAt(p)&&!WorkApprenticeship.practiceAt(p),"The first technique succeeds but rapid repeated clicks do not advance");var progress=WorkApprenticeship.skill(p,c);WorkApprenticeship.put(p,c,new WorkApprenticeship.Skill(progress.practice(),progress.day(),progress.daily(),progress.step(),0));h.assertTrue(WorkApprenticeship.practiceAt(p),"The second ordered technique advances after its wait");progress=WorkApprenticeship.skill(p,c);WorkApprenticeship.put(p,c,new WorkApprenticeship.Skill(progress.practice(),progress.day(),progress.daily(),progress.step(),0));h.assertTrue(!WorkApprenticeship.practiceAt(p),"Finishing without the required material is rejected");p.getInventory().add(new ItemStack(Items.OAK_LOG));h.assertTrue(WorkApprenticeship.practiceAt(p)&&WorkResources.count(p,Items.OAK_LOG)==0,"Completing the exercise consumes one real log");WorkApprenticeship.put(p,c,new WorkApprenticeship.Skill(4,NapoliBroadcast.day(s.city),1,0,0));h.assertTrue(WorkCareer.hourly(p,c)==wage+2&&!WorkApprenticeship.acceptAt(p,2),"A learned skill improves wages, while expert commissions still require more skill and better equipment");
    });}

    @GameTest(maxTicks=400) public void commissionsReserveFiniteFundsAndDoNotPayTwice(GameTestHelper h){scene(h,(p,s)->{
        var c=s.trade(p);s.city.setAttached(WorkEconomy.FUND,100);h.assertTrue(WorkApprenticeship.acceptAt(p,0),"An easy commission is available to an apprentice");var o=WorkApprenticeship.order(s.city,p.getUUID());h.assertTrue(WorkEconomy.fund(s.city)==100-o.reward(),"Accepting removes the reserved reward from available public funds");p.getInventory().add(new ItemStack(Items.OAK_PLANKS,o.units()));int cash=NapoliStreet.cash(p);h.assertTrue(WorkApprenticeship.deliverAt(p)&&!WorkApprenticeship.deliverAt(p)&&NapoliStreet.cash(p)==cash+o.reward(),"Delivering settles the reserved reward once");h.assertTrue(!WorkApprenticeship.acceptAt(p,0),"A completed commission cannot be farmed again on the same day");
    });}

    @GameTest(maxTicks=400) public void abandonedCommissionsRefundOnceAfterLongSaveIntervals(GameTestHelper h){scene(h,(p,s)->{
        s.trade(p);s.city.setAttached(WorkEconomy.FUND,100);WorkApprenticeship.acceptAt(p,0);var o=WorkApprenticeship.order(s.city,p.getUUID());WorkApprenticeship.put(s.city,new WorkApprenticeship.Order(o.player(),o.contract(),o.difficulty(),o.units(),o.reward(),-120L*24000,-1,0));WorkApprenticeship.expire(s.city);WorkApprenticeship.expire(s.city);h.assertTrue(WorkEconomy.fund(s.city)==100&&WorkApprenticeship.order(s.city,p.getUUID())==null,"Ancient commission escrow is returned once and its closed entry is pruned");
    });}

    @GameTest(maxTicks=400) public void policeRadioDoesNotFollowAnUnobservedVehicleAcrossTheCity(GameTestHelper h){scene(h,(p,s)->{
        var car=Napuli.CITY_VEHICLE.create(s.city,EntitySpawnReason.EVENT);car.setStolenVehicle(true);car.setPos(p.position());s.city.addFreshEntity(car);s.actors.add(car);p.startRiding(car);PoliceManhunt.observe(p);var sight=PoliceManhunt.last(s.city,p.getUUID());var cop=NapoliResident.spawn(s.city,NapoliResident.Role.CARABINIERE,p.blockPosition().west(3),0);s.actors.add(cop);cop.setNoAi(true);p.stopRiding();car.setPos(car.getX()+200,car.getY(),car.getZ());p.setPos(car.getX()+100,car.getY(),car.getZ());h.assertTrue(sight.vehicle().equals(car.getUUID().toString())&&PoliceManhunt.goal(cop,p,sight.place(),1).equals(sight.place()),"An unseen departure does not update the radio or reveal the car's new position");PoliceManhunt.observe(p);h.assertTrue(PoliceManhunt.last(s.city,p.getUUID()).vehicle().isEmpty(),"A later actual sighting on foot replaces the old vehicle description");
    });}

    @GameTest(maxTicks=400) public void localMarketsCleanUpTheirOwnSceneryAndPreservePlayerChanges(GameTestHelper h){scene(h,(p,s)->{
        var d=DistrictLife.districts().getFirst();var at=p.blockPosition().east(14);for(int dx=-1;dx<=1;dx++)for(int y=-1;y<=3;y++)s.block(at.offset(dx,y,0),(y<0?Blocks.STONE:Blocks.AIR).defaultBlockState());h.assertTrue(DistrictCulture.install(s.city,d,at),"A temporary market is installed only in empty supported public space");var changed=at.above(3);s.block(changed,Blocks.DIAMOND_BLOCK.defaultBlockState());CityProperty.placed(s.city,changed);h.assertTrue(DistrictCulture.retire(s.city,d.id())&&s.city.getBlockState(changed).is(Blocks.DIAMOND_BLOCK)&&s.city.getBlockState(at).isAir(),"Market cleanup removes only its own unchanged scenery");CityProperty.forget(s.city,changed);h.assertTrue(DistrictLife.districts().stream().map(DistrictCulture::marketDay).distinct().count()>2,"Local schedules differ between neighborhoods");
    });}

    @GameTest(maxTicks=400) public void allExpansionRecordsRoundTripWithoutLosingIdentityDeadlinesOrSettlement(GameTestHelper h){
        UUID a=UUID.randomUUID(),b=UUID.randomUUID();var pos=new BlockPos(-339,64,100);long old=-120L*24000;
        round(h,CityCompanionship.Contact.CODEC,new CityCompanionship.Contact("pane",119,120,2,"promessa mancata",old,"guest:public_0",12345,120));
        round(h,CityPassengers.Ride.CODEC,new CityPassengers.Ride(a,b,old,80,11,true,true));
        round(h,CityRequests.Request.CODEC,new CityRequests.Request(a,"lost",pos,old,14000,b.toString(),8,2,"original token"));
        round(h,CityCrimeEvidence.Testimony.CODEC,new CityCrimeEvidence.Testimony(a,b,"Ciro","THEFT",pos,"Auto ABC",old));
        round(h,PoliceManhunt.Sighting.CODEC,new PoliceManhunt.Sighting(b.toString(),"Motorino",pos,old,new Vec3(.2,0,.3)));
        round(h,WorkApprenticeship.Skill.CODEC,new WorkApprenticeship.Skill(8,120,3,2,12345));
        round(h,WorkApprenticeship.Order.CODEC,new WorkApprenticeship.Order(a,"carpenter",2,12,32,old,12000,1));
        round(h,DistrictCulture.Stall.CODEC,new DistrictCulture.Stall(pos,120,List.of(new DistrictCulture.Part(pos,Blocks.OAK_SLAB.defaultBlockState()))));h.succeed();
    }
    private static <T> void round(GameTestHelper h,Codec<T> codec,T value){h.assertTrue(codec.parse(JsonOps.INSTANCE,codec.encodeStart(JsonOps.INSTANCE,value).getOrThrow()).getOrThrow().equals(value),"Persistent expansion record round-trips: "+value);}
    private static void scene(GameTestHelper h,BiConsumer<ServerPlayer,Scene> body){
        var city=h.getLevel();var home=CityLivingHomes.find("public_0");var from=home.unit().at(0,0);var to=home.unit().at(home.width(),home.depth());RealCityFixture.draw(city,home.unit());RealCityFixture.keep(h,city,from,to);
        h.startSequence().thenWaitUntil(()->h.assertTrue(city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(from))&&city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(to)),"The home is loaded"))
                .thenExecute(()->HousingCapacityGameTest.withPlayers(h,1,ps->{var p=ps.getFirst();if(p.level().dimension()!=NapoliMap.LEVEL)NapoliMap.visit(p);try(var s=new Scene(p)){body.accept(p,s);}})).thenSucceed();
    }
    private static final class Scene implements AutoCloseable {
        final ServerLevel city;final NapoliMergellina.House home=CityLivingHomes.find("public_0");final Map<AttachmentType<?>,Object> saved=new LinkedHashMap<>();final Map<BlockPos,BlockState> blocks=new LinkedHashMap<>();final List<Entity> actors=new ArrayList<>();
        Scene(ServerPlayer p){city=p.level();for(var type:List.of(NapoliCivicLife.CENSUS,NapoliProperties.OWNERS,CitySocial.BONDS,CityCompanionship.CONTACTS,CityRequests.REQUESTS,CitySimulation.LIFE,CityReputation.STORIES,CityCrimeEvidence.TESTIMONIES,CityEconomy.STOCKS,WorkCareer.STATIONS,WorkEconomy.FUND,WorkApprenticeship.ORDERS,CityOccupations.SUPPLIES,HomeCustomization.FURNITURE,HouseGuests.INVITATIONS,HomePermissions.GRANTS,PoliceManhunt.SIGHTINGS,DistrictCulture.STALLS))saved.put(type,city.getAttached(type));var owners=new HashMap<>(city.getAttachedOrElse(NapoliProperties.OWNERS,Map.of()));owners.remove(home.id());city.setAttached(NapoliProperties.OWNERS,Map.copyOf(owners));city.removeAttached(DistrictCulture.STALLS);var at=new BlockPos(home.x()+7,home.ground(),home.z()+7);for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++)for(int y=-1;y<=3;y++)block(at.offset(dx,y,dz),(y<0?Blocks.STONE:Blocks.AIR).defaultBlockState());p.teleportTo(city,at.getX()+.5,at.getY(),at.getZ()+.5,Set.of(),0,0,true);p.getInventory().clearContent();NapoliStreet.credit(p,300-NapoliStreet.cash(p));}
        void block(BlockPos pos,BlockState state){city.getChunkAt(pos);blocks.putIfAbsent(pos.immutable(),city.getBlockState(pos));city.setBlock(pos,state,3);}
        void own(ServerPlayer p){var all=new HashMap<>(city.getAttachedOrElse(NapoliProperties.OWNERS,Map.of()));all.put(home.id(),p.getUUID());city.setAttached(NapoliProperties.OWNERS,Map.copyOf(all));}
        NapoliResident citizen(BlockPos at){var npc=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_MAN,at,0);npc.setNoAi(true);actors.add(npc);var person=new NapoliCivicLife.Citizen(npc.getUUID(),"Vicino di prova",false,NapoliBroadcast.day(city)-30L*CityLifeConfig.settings.daysPerYear,100,-1,"",home.id(),"",true);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(NapoliBroadcast.day(city),List.of(person)));return npc;}
        NapoliEmployment.Contract trade(ServerPlayer p){var c=NapoliEmployment.Contract.CARPENTER;var at=p.blockPosition().west(2);block(at,Blocks.SMITHING_TABLE.defaultBlockState());city.setAttached(WorkCareer.STATIONS,Map.of(c.id(),at));p.setAttached(NapoliEmployment.WORK,new NapoliEmployment.Work(c.id(),NapoliBroadcast.day(city),0,-1));WorkCareer.begin(p,c);return c;}
        @SuppressWarnings({"rawtypes","unchecked"}) public void close(){for(var actor:actors){actor.stopRiding();actor.discard();}for(var e:blocks.entrySet()){city.setBlock(e.getKey(),e.getValue(),3);CityProperty.forget(city,e.getKey());}for(var e:saved.entrySet())if(e.getValue()==null)city.removeAttached(e.getKey());else city.setAttached((AttachmentType)e.getKey(),e.getValue());}
    }
}
