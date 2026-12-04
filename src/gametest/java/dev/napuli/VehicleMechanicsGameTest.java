package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.Vec3;

public final class VehicleMechanicsGameTest {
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
            try{VehicleMechanics.control(ps.getFirst(),1);VehicleHeadlights.update(city);var nodes=Set.copyOf(VehicleHeadlights.active(city));h.assertTrue(!nodes.isEmpty()&&nodes.stream().allMatch(p->city.getBlockState(p).is(Blocks.LIGHT)&&city.getBlockState(p).getValue(LightBlock.LEVEL)==14),"Headlights create actual Minecraft light sources along the beam");
                var custom=nodes.iterator().next();var chunk=city.getChunkAt(custom);VehicleHeadlights.cleanChunk(city,chunk);h.assertTrue(!city.getBlockState(custom).is(Blocks.LIGHT),"Reload recovery clears a saved light source before its old vehicle is restored");VehicleHeadlights.update(city);h.assertTrue(city.getBlockState(custom).is(Blocks.LIGHT),"Active vehicles can relight a recovered chunk");city.setBlock(custom,Blocks.OAK_PLANKS.defaultBlockState(),2);CityProperty.placed(city,custom);car.discard();VehicleHeadlights.update(city);
                h.assertTrue(city.getBlockState(custom).is(Blocks.OAK_PLANKS),"Cleanup cannot erase a block placed by the player");h.assertTrue(nodes.stream().filter(p->!p.equals(custom)).noneMatch(p->city.getBlockState(p).is(Blocks.LIGHT)),"Switching off or removing the vehicle restores all temporary air cells");CityProperty.forget(city,custom);
            }finally{ps.getFirst().stopRiding();car.discard();VehicleHeadlights.update(city);}
        });h.succeed();
    }
    @GameTest public void destroyedVehiclesDoNotPassTheirOldDamageToAReplacement(GameTestHelper h){
        var city=h.getLevel();var car=h.spawn(Napuli.CITY_VEHICLE,1,2,1);car.tickCount=30;car.mechanics().impact(.5);var id=car.getUUID();car.hurtServer(city,city.damageSources().generic(),1000);car.mechanics().tick();var replacement=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);replacement.setUUID(id);VehicleMechanics.restore(replacement);
        h.assertTrue(!car.isAlive()&&replacement.mechanics().condition()==1,"A truly destroyed vehicle cannot leave ghost damage on its later replacement");car.discard();h.succeed();
    }
    @GameTest public void everyPlayerKeepsWorkingHeadlightsBeyondTheNpcLightingBudget(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,9,ps->{var city=h.getLevel();var cars=new ArrayList<CityVehicle>();var sources=new ArrayList<BlockPos>();var base=h.absolutePos(new BlockPos(0,100,0));
            try{for(int i=0;i<9;i++){var car=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);car.setStolenVehicle(true);car.setPos(base.getX()+i*5,base.getY(),base.getZ());car.setYRot(0);city.getChunkAt(car.blockPosition());city.getChunkAt(car.blockPosition().south(12));city.addFreshEntity(car);cars.add(car);var p=ps.get(i);p.setPos(car.position());h.assertTrue(p.startRiding(car),"Each test driver boards their own car");h.assertTrue(VehicleMechanics.control(p,1),"Each driver can operate their own lights");sources.add(BlockPos.containing(VehicleCabin.world(car.position(),car.getYRot(),new Vec3(0,.8,VehicleCabin.layout(0).length()/2+.7))));}
                VehicleHeadlights.update(city);h.assertTrue(sources.stream().allMatch(at->city.getBlockState(at).is(Blocks.LIGHT)),"A ninth player cannot lose real headlights because nearby NPCs use the lighting budget; missing="+sources.stream().filter(at->!city.getBlockState(at).is(Blocks.LIGHT)).toList());
            }finally{ps.forEach(p->p.stopRiding());cars.forEach(CityVehicle::discard);VehicleHeadlights.update(city);}
        });h.succeed();
    }
    @GameTest(structure="napuli:police_arena") public void collidingVehiclesCannotPassThroughEachOtherAndBothTakeDamage(GameTestHelper h){
        HousingCapacityGameTest.withPlayers(h,1,ps->{var first=h.spawn(Napuli.CITY_VEHICLE,7,2,3);var second=h.spawn(Napuli.MOTORINO,7,2,7);first.setStolenVehicle(true);first.tickCount=second.tickCount=30;ps.getFirst().startRiding(first);
            try{first.move(MoverType.SELF,new Vec3(0,0,1.5));h.assertTrue(first.getZ()<second.getZ()-2&&first.mechanics().condition()<1&&second.mechanics().condition()<1,"Actual swept collision stops the car and damages both physical vehicles");}
            finally{ps.getFirst().stopRiding();first.discard();second.discard();}
        });h.succeed();
    }
}
