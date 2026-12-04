package dev.napuli;

import java.util.*;
import com.mojang.blaze3d.platform.InputConstants;
import dev.napuli.client.VehicleDrivingClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;

/** Real held W, horn and headlight key events verify the server-validated vehicle controls. */
public final class VehicleDrivingClientTest {
    private static int titles,phase,age,kind,frames;
    private static volatile boolean done,drive,reverse,horn,repair,heard;
    private static volatile int lightPresses;
    private static volatile UUID target;
    private static volatile String picture;
    private static Mob vehicle;
    private static Set<BlockPos> lit=Set.of();
    private static long hornStarted;
    private static float damaged;
    public static void register(){
        if(!Boolean.getBoolean("napuli.vehicledrivingtest"))return;
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(done){mc.options.keyUp.setDown(false);mc.options.keyDown.setDown(false);VehicleDrivingClient.HORN.setDown(false);mc.options.keyShift.setDown(false);mc.stop();return;}
            if(mc.player==null){if(mc.gui.screen() instanceof TitleScreen&&++titles==60){var settings=new LevelSettings("Guida, fari e incidenti",GameType.CREATIVE,new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT);mc.createWorldOpenFlows().createFreshLevel("vehicle-driving-"+System.currentTimeMillis(),settings,SelectWorldScreen.TEST_OPTIONS,WorldPresets::createTestWorldDimensions,new TitleScreen());}return;}
            mc.options.pauseOnLostFocus=false;mc.options.keyUp.setDown(drive);mc.options.keyDown.setDown(reverse);mc.options.keyShift.setDown(repair);VehicleDrivingClient.HORN.setDown(horn);
            if(mc.player.getVehicle()!=null){mc.player.setYRot(0);mc.player.setXRot(10);heard=VehicleDrivingClient.audible(mc.player.getVehicle().getId());}
            if(lightPresses>0){lightPresses--;KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_X));}
            if(target!=null&&++frames%8==0){var id=target;mc.level.getEntitiesOfClass(Mob.class,mc.player.getBoundingBox().inflate(6),e->e.getUUID().equals(id)).stream().findFirst().ifPresent(e->mc.gameMode.interact(mc.player,e,new EntityHitResult(e),InteractionHand.MAIN_HAND));}
            if(picture!=null){var name=picture;picture=null;Screenshot.grab(mc.gameDirectory,name+".png",mc.gameRenderer.mainRenderTarget(),1,message->{});}
        });ServerTickEvents.END_SERVER_TICK.register(VehicleDrivingClientTest::tick);
    }
    private static void tick(net.minecraft.server.MinecraftServer server){
        var city=server.getLevel(NapoliMap.LEVEL);if(city==null||done)return;var p=server.getPlayerList().getPlayers().stream().filter(a->a.level()==city).findFirst().orElse(null);if(p==null)return;
        try{
            if(++age>900)throw new IllegalStateException("Deadline phase="+phase+" kind="+kind+" vehicle="+vehicle+" condition="+(vehicle==null?"none":VehicleMechanics.of(vehicle).condition()));
            if(age%100==0)Napuli.LOGGER.info("[VEHICLEDRIVING] kind={} phase={} condition={} at={} forward={} reverse={} input={}",kind,phase,vehicle==null?0:VehicleMechanics.of(vehicle).condition(),vehicle==null?"":vehicle.position(),drive,reverse,p.getLastClientInput());
            switch(phase){
                case 0->{if(age<35)return;CityLifeConfig.settings.policePatrolLimit=0;CityLifeConfig.settings.nightThieves=0;DistrictLife.seed(city);var npcs=new ArrayList<NapoliResident>();for(var e:city.getAllEntities())if(e instanceof NapoliResident n)npcs.add(n);npcs.forEach(NapoliResident::discard);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(NapoliBroadcast.day(city),List.of()));
                    for(int x=-343;x<=-327;x++)for(int z=85;z<=121;z++){city.setBlock(new BlockPos(x,73,z),Blocks.STONE.defaultBlockState(),18);for(int y=74;y<=79;y++)city.setBlock(new BlockPos(x,y,z),z==115&&y<=77?Blocks.STONE_BRICKS.defaultBlockState():Blocks.AIR.defaultBlockState(),18);}
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set 18000");p.setGameMode(GameType.SURVIVAL);p.setPermanentlyInvulnerable(true);p.teleportTo(city,-332.5,74,100,Set.of(),0,10,true);next(1);
                }
                case 1->{if(age<35)return;vehicle=kind==0?Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT):Napuli.MOTORINO.create(city,EntitySpawnReason.EVENT);check(vehicle!=null,"The physical vehicle exists");vehicle.snapTo(-335,74,100,0,0);vehicle.setNoAi(false);city.addFreshEntity(vehicle);target=vehicle.getUUID();heard=false;next(2);}
                case 2->{if(p.getVehicle()!=vehicle||!heard||age<25)return;target=null;var m=VehicleMechanics.of(vehicle);check(m.engineRunning()&&m.headlights(),"An occupied healthy vehicle runs its own audible engine and night headlights");lit=Set.copyOf(VehicleHeadlights.active(city));check(!lit.isEmpty()&&lit.stream().anyMatch(at->city.getBrightness(LightLayer.BLOCK,at)>=12),"The headlights actually illuminate Minecraft's world");picture=(kind==0?"auto":"motorino")+"-fari-accesi";lightPresses++;next(3);}
                case 3->{if(age<20)return;check(!VehicleMechanics.of(vehicle).headlights()&&lit.stream().noneMatch(at->city.getBlockState(at).is(Blocks.LIGHT)),"The actual X key switches the beam off and cleans up its light cells");lightPresses++;hornStarted=city.getGameTime();horn=true;next(4);}
                case 4->{if(age<25)return;horn=false;check(VehicleMechanics.of(vehicle).headlights()&&VehicleMechanics.of(vehicle).lastHornTick()>=hornStarted,"The actual X and C keys reach the authoritative server controls");drive=true;next(5);}
                case 5->{if(VehicleMechanics.of(vehicle).condition()>.99f)return;check(vehicle.getZ()<115&&p.getVehicle()==vehicle,"The real driven vehicle collides with the wall without passing through it or deleting its rider");picture=(kind==0?"auto":"motorino")+"-incidente";damaged=VehicleMechanics.of(vehicle).condition();drive=false;reverse=true;next(6);}
                case 6->{var mechanics=VehicleMechanics.of(vehicle);if(!mechanics.disabled()){if(reverse&&vehicle.getZ()<108){reverse=false;drive=true;}else if(drive&&(mechanics.condition()<damaged-.0001f||age%40==0&&vehicle.getZ()>112&&vehicle.position().subtract(vehicle.getPosition(0)).horizontalDistanceSqr()<.00001)){damaged=mechanics.condition();drive=false;reverse=true;}return;}drive=reverse=false;damaged=mechanics.condition();check(damaged>0&&vehicle.isAlive(),"Repeated actual wall crashes stop the engine while preserving the vehicle");next(7);}
                case 7->{if(age<25)return;check(!VehicleMechanics.of(vehicle).engineRunning()&&!heard,"An immobilized engine stops its actual looping sound");p.stopRiding();p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_INGOT,4));repair=true;next(8);}
                case 8->{if(age<15)return;target=vehicle.getUUID();if(VehicleMechanics.of(vehicle).condition()<=damaged+.1)return;target=null;repair=false;check(p.getMainHandItem().getCount()==3&&!VehicleMechanics.of(vehicle).disabled(),"Real shift-right-click repair consumes one ingot and makes the engine usable again");
                    if(kind==1){var bike=(Motorino)vehicle;float condition=bike.mechanics().condition();check(ScooterGarage.pickup(p,bike),"The real damaged owned scooter goes into storage");var saved=ScooterGarage.get(city,bike.getUUID());var restored=Napuli.MOTORINO.create(city,EntitySpawnReason.EVENT);check(ScooterGarage.prepare(p,ScooterGarage.token(saved),restored)&&Math.abs(restored.mechanics().condition()-condition)<.001,"Putting away and redeploying the scooter cannot reset its damage");}
                    vehicle.discard();if(++kind<2){p.teleportTo(city,-332.5,74,100,Set.of(),0,10,true);next(1);}else{Napuli.LOGGER.info("[VEHICLEDRIVING] ALL PASSED: audible car and scooter engines, real X headlights and C horns, world illumination and light cleanup, W-driven wall crashes, broken engines, physical repairs and damage preserved through garage storage");done=true;}
                }
            }
        }catch(Throwable failure){drive=reverse=horn=repair=false;Napuli.LOGGER.error("[VEHICLEDRIVING] FAILED",failure);done=true;}
    }
    private static void next(int value){phase=value;age=0;}
    private static void check(boolean value,String message){if(!value)throw new IllegalStateException(message);}
    private VehicleDrivingClientTest(){}
}
