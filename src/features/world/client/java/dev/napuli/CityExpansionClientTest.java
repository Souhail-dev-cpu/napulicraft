package dev.napuli;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;

/** Two separate Minecraft processes verify physical behavior and real disk continuity in a day-120 save. */
public final class CityExpansionClientTest {
    private static final UUID FRIEND=UUID.nameUUIDFromBytes("city-expansion-friend".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    private static final String HOME="public_0";
    private static int titles,phase,age,loading;
    private static volatile boolean done,forward,closeMenu,openMenu,menuSeen;
    private static boolean backupAccepted;
    private static volatile float yaw;
    private static volatile String picture;
    private static NapoliResident friend,officer;
    private static CityVehicle car;
    private static Vec3 origin;
    private static BlockPos furniture;
    private static Properties checkpoint=new Properties();
    private static boolean read(){return Boolean.getBoolean("napuli.cityexpansionread");}
    public static void register(){if(!Boolean.getBoolean("napuli.cityexpansiontest"))return;
        ClientTickEvents.END_CLIENT_TICK.register(mc->{try{
            if(done){mc.options.keyUp.setDown(false);mc.stop();return;}
            if(mc.player==null){if(++loading%200==0)Napuli.LOGGER.info("[CITYEXPANSION] loading screen={}",mc.gui.screen());if(loading>7200)throw new IllegalStateException("World load deadline: "+mc.gui.screen());if(read()&&!backupAccepted&&mc.gui.screen() instanceof BackupConfirmScreen confirmation){var skip=Component.translatable("selectWorld.backupJoinSkipButton");confirmation.children().stream().filter(Button.class::isInstance).map(Button.class::cast).filter(b->b.getMessage().equals(skip)).findFirst().ifPresent(b->{backupAccepted=true;b.onPress(null);});return;}if(mc.gui.screen() instanceof TitleScreen&&++titles==60){if(read()){try(var input=Files.newInputStream(mc.gameDirectory.toPath().resolve("city-expansion.properties"))){checkpoint.load(input);}mc.createWorldOpenFlows().openWorld(checkpoint.getProperty("world"),()->{Napuli.LOGGER.error("[CITYEXPANSION] FAILED to reopen saved world");done=true;});}else{String world="city-expansion-"+System.currentTimeMillis();checkpoint.setProperty("world",world);var settings=new LevelSettings("Vita cittadina · giorno 120",GameType.CREATIVE,new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT);mc.createWorldOpenFlows().createFreshLevel(world,settings,SelectWorldScreen.TEST_OPTIONS,WorldPresets::createTestWorldDimensions,new TitleScreen());}}return;}
            mc.options.pauseOnLostFocus=false;mc.options.keyUp.setDown(forward);if(forward){mc.player.setYRot(yaw);mc.player.setXRot(8);}
            if(picture!=null){String name=picture;picture=null;Screenshot.grab(mc.gameDirectory,name+".png",mc.gameRenderer.mainRenderTarget(),1,message->{});}
            if(closeMenu){mc.gui.setScreen(null);closeMenu=false;}
            if (openMenu && dev.napuli.client.CompanionScreen.handleOpenKey(mc,
                    InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_O))) openMenu = false;
            if (!menuSeen && mc.gui.screen() instanceof dev.napuli.client.CompanionScreen screen) {
                // Services can occupy different pages. Verify each through the actual menu search.
                var search = screen.children().stream().filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                        .map(net.minecraft.client.gui.components.EditBox.class::cast).findFirst().orElseThrow();
                for (String label : List.of("Richieste dei vicini", "Vita dei quartieri", "Arreda casa")) {
                    search.setValue(label);
                    check(screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                            .anyMatch(b -> b.active && b.getMessage().getString().equals(label)), "Missing service " + label);
                }
                menuSeen = true;
            }
        }catch(Throwable failure){fail(failure);}});ServerTickEvents.END_SERVER_TICK.register(CityExpansionClientTest::tick);
    }
    private static void tick(net.minecraft.server.MinecraftServer server){var city=server.getLevel(NapoliMap.LEVEL);if(city==null||done)return;var p=server.getPlayerList().getPlayers().stream().filter(v->v.level()==city).findFirst().orElse(null);if(p==null)return;
        try{if(++age>1200)throw new IllegalStateException("Deadline phase="+phase+" read="+read());if(age%100==0)Napuli.LOGGER.info("[CITYEXPANSION] read={} phase={} age={}",read(),phase,age);if(read()){reload(city,p);return;}
            switch(phase){
                case 0->{server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set 2893000");p.teleportTo(city,-339.5,64,100.5,Set.of(),0,8,true);NapoliStreet.credit(p,500-NapoliStreet.cash(p));p.getInventory().clearContent();next(1);}
                case 1->{if(age<40||!city.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(p.blockPosition())))return;friend=NapoliResident.spawn(city,NapoliResident.Role.CIVIC_MAN,p.blockPosition().east(3),0);friend.setNoAi(true);var people=new ArrayList<>(NapoliCivicLife.census(city).people());var profile=new NapoliCivicLife.Citizen(FRIEND,"Ciro del quartiere",false,NapoliBroadcast.day(city)-30L*CityLifeConfig.settings.daysPerYear,100,-1,"","public_1","",true);friend.discard();friend=NapoliResident.create(city,NapoliResident.Role.CIVIC_MAN,p.blockPosition().east(3),0);friend.setUUID(FRIEND);friend.setNoAi(true);friend.setCustomName(net.minecraft.network.chat.Component.literal(profile.name()));city.addFreshEntity(friend);people.removeIf(c->c.id().equals(FRIEND));people.add(profile);city.setAttached(NapoliCivicLife.CENSUS,new NapoliCivicLife.Census(NapoliBroadcast.day(city),List.copyOf(people)));CitySocial.put(city,FRIEND,p.getUUID(),new CitySocial.Bond(80,4,0,2,0,-1,-1,-1));openMenu=true;next(2);}
                case 2->{if(!menuSeen||age<30)return;picture="city-expansion-menu";closeMenu=true;car=Napuli.CITY_VEHICLE.create(city,EntitySpawnReason.EVENT);car.setStolenVehicle(true);car.setPos(-339.5,64,100.5);city.addFreshEntity(car);check(p.startRiding(car)&&CityPassengers.invite(p,friend),"Trusted NPC boards the player-driven car");origin=car.position();forward=true;yaw=0;next(3);}
                case 3->{if(age<35)return;check(car.position().distanceToSqr(origin)>4&&friend.getVehicle()==car,"Real held W moves both the driver and the passenger");next(4);}
                case 4->{if(age%10==0)yaw+=80;var ride=friend.getAttached(CityPassengers.RIDER);if(ride!=null&&ride.stop()){forward=false;next(5);}else if(age>300)throw new IllegalStateException("Passenger never reacted to unsafe driving, fear="+(ride==null?"missing":ride.stress()));}
                case 5->{if(friend.isPassenger())return;check(CityCompanionship.memory(p,FRIEND).contains("spaventato"),"Passenger asks to stop and leaves only after a safe stop");p.teleportTo(city,-339.5,64,100.5,Set.of(),0,0,true);car.discard();next(6);}
                case 6->{if(age<30)return;officer=NapoliResident.spawn(city,NapoliResident.Role.CARABINIERE,new BlockPos(-339,64,150),0);officer.setNoAi(true);var block=PoliceVehicles.create(city,officer,"car");check(block!=null&&officer.startRiding(block),"An officer boards the coordinated roadblock car");Carabinieri.report(p,Carabinieri.Crime.THEFT);var goal=new BlockPos(-339,64,165);PoliceVehicles.course(block,p,goal,city.getGameTime(),List.of(officer.blockPosition(),goal));PoliceVehicles.pursue(officer,p,goal,city.getGameTime(),2);block.setPos(-339.5,64,162.5);check(PoliceVehicles.drive(block,city)&&PoliceVehicles.roadblock(block)&&!officer.isPassenger(),"The supporting patrol parks a real roadblock and dismounts");Carabinieri.endPursuit(p);check(block.isRemoved(),"Clearing the search removes the temporary roadblock");officer.discard();next(7);}
                case 7->{var home=CityLivingHomes.find(HOME);p.teleportTo(city,home.x()+8.5,home.ground(),home.z()+10.5,Set.of(),0,0,true);check(friend.teleportTo(city,home.entrance().getX()+.5,home.ground(),home.entrance().getZ()+2.5,Set.of(),0,0,true),"The real guest follows the fixture relocation before its old chunk unloads");var owners=new HashMap<>(city.getAttachedOrElse(NapoliProperties.OWNERS,Map.of()));owners.put(HOME,p.getUUID());city.setAttached(NapoliProperties.OWNERS,Map.copyOf(owners));next(8);}
                case 8->{if(age<40)return;var home=CityLivingHomes.find(HOME);var source=new BlockPos(home.x()+8,home.ground(),home.z()+12);furniture=source.east(2);for(int dx=-2;dx<=4;dx++)for(int dz=-2;dz<=2;dz++)for(int y=0;y<=2;y++)city.setBlock(source.offset(dx,y,dz),Blocks.AIR.defaultBlockState(),3);check(HomeCustomization.buy(p,"poltrona"),"A real armchair is purchased");check(CityEconomy.take(p,NapoliFurniture.POLTRONA.asItem(),1),"Placing consumes the purchased armchair");city.setBlock(source,NapoliFurniture.POLTRONA.defaultBlockState(),3);HomeCustomization.index(city,HOME,null,source);check(HomeCustomization.select(p,source)&&HomeCustomization.move(p,furniture),"The armchair moves to its new physical position");check(HomeCustomization.renovate(p,false),"The owner pays for a physical floor renovation");friend.stopRiding();friend.snapTo(furniture.getX()+.5,furniture.getY(),furniture.getZ()+1.5,180,0);check(CityCompanionship.invite(p,NapoliCivicLife.profile(city,FRIEND)),"A trusted guest is invited to the player's house");CityHomeUse.tick(friend,city,NapoliCivicLife.profile(city,FRIEND),home,NapoliHouseholds.Activity.REST);check(city.getEntity(FRIEND)==friend&&!friend.isRemoved()&&CityMovement.isSeat(friend.getVehicle())&&friend.getVehicle().blockPosition().equals(furniture),"The guest uses the nearest newly prepared armchair");picture="city-expansion-guest";next(9);}
                case 9->{if(age<25)return;CityHomeUse.cancel(friend,city);friend.snapTo(p.getX()+2,p.getY(),p.getZ(),0,0);check(CityCompanionship.promise(p,FRIEND),"A personal promise is recorded");p.getInventory().add(new ItemStack(Items.BREAD,2));check(CityCompanionship.fulfill(p,FRIEND),"The kept promise consumes bread and updates memory");var c=NapoliCivicLife.profile(city,FRIEND);check(CityRequests.post(city,c,"meal",friend.blockPosition(),""),"A neighborhood favor becomes available");String key=CityRequests.id(FRIEND,"meal",NapoliBroadcast.day(city));check(CityRequests.accept(p,key),"The request reserves its own payer's reward: reach="+CitySocial.nearby(p,FRIEND)+" jailed="+Carabinieri.isJailed(p)+" wanted="+Carabinieri.isWanted(p)+" distance="+friend.distanceToSqr(p)+" los="+friend.hasLineOfSight(p)+" player="+p.position()+" friend="+friend.position()+" balance="+NapoliCivicLife.profile(city,FRIEND).balance()+" request="+city.getAttached(CityRequests.REQUESTS).get(key));checkpoint.setProperty("request",key);
                    var contract=NapoliEmployment.Contract.CARPENTER;var station=p.blockPosition().west(2);city.setBlock(station,Blocks.SMITHING_TABLE.defaultBlockState(),3);city.setAttached(WorkCareer.STATIONS,Map.of(contract.id(),station));p.setAttached(NapoliEmployment.WORK,new NapoliEmployment.Work(contract.id(),NapoliBroadcast.day(city),0,-1));WorkCareer.begin(p,contract);WorkApprenticeship.put(p,contract,new WorkApprenticeship.Skill(4,NapoliBroadcast.day(city),1,0,0));check(WorkApprenticeship.accept(p,0),"A commission reserves municipal funds");CityCrimeEvidence.witness(friend,p,Carabinieri.Crime.THEFT,friend.blockPosition());p.getInventory().add(CityCrimeEvidence.mark(new ItemStack(Items.EMERALD),friend,p.getUUID()));
                    checkpoint.setProperty("player",p.getUUID().toString());checkpoint.setProperty("trust",Integer.toString(CitySocial.bond(city,FRIEND,p.getUUID()).trust()));checkpoint.setProperty("furniture",Long.toString(furniture.asLong()));checkpoint.setProperty("promise",CityCompanionship.memory(p,FRIEND));try(var out=Files.newOutputStream(Minecraft.getInstance().gameDirectory.toPath().resolve("city-expansion.properties"))){checkpoint.store(out,"Separate-process save checkpoint");}server.saveEverything(true,true,true);Napuli.LOGGER.info("[CITYEXPANSION] WRITE ALL PASSED: real W passenger travel, unsafe-driving stop, coordinated physical roadblock and cleanup, O menu, furniture purchase/move/renovation, actual guest seating, promises, request escrow and commission saved at day 120");done=true;}
            }
        }catch(Throwable failure){fail(failure);}
    }
    private static void reload(ServerLevel city,ServerPlayer p){if(age<60)return;UUID player=UUID.fromString(checkpoint.getProperty("player"));check(p.getUUID().equals(player),"The same real player save was loaded");check(NapoliBroadcast.day(city)>=120,"The save retains its day-120 world calendar");check(CitySocial.bond(city,FRIEND,player).trust()==Integer.parseInt(checkpoint.getProperty("trust")),"Personal trust survives a complete Minecraft restart");check(CityCompanionship.memory(p,FRIEND).equals(checkpoint.getProperty("promise")),"A kept promise survives disk serialization");var request=city.getAttached(CityRequests.REQUESTS).get(checkpoint.getProperty("request"));check(request!=null&&request.state()==1&&request.helper().equals(player.toString()),"Accepted favor and its reserved reward survive restart");var order=WorkApprenticeship.order(city,player);check(order!=null&&order.state()==0,"The active funded commission survives restart");check(WorkApprenticeship.level(p,NapoliEmployment.Contract.CARPENTER)==1,"Learned job skills survive in the player's disk data");var at=BlockPos.of(Long.parseLong(checkpoint.getProperty("furniture")));check(city.getBlockState(at).is(NapoliFurniture.POLTRONA)&&HomeCustomization.stations(city,CityLivingHomes.find(HOME),CityLivingHomes.Furniture.SOFA).stream().anyMatch(s->s.block().equals(at)),"Moved furniture and NPC station index survive restart");check(city.getAttached(CityCrimeEvidence.TESTIMONIES).values().stream().anyMatch(t->t.witness().equals(FRIEND)),"Named eyewitness evidence survives restart");boolean property=false;for(int i=0;i<p.getInventory().getContainerSize();i++)property|=CityCrimeEvidence.owner(p.getInventory().getItem(i)).equals(FRIEND.toString());check(property,"Identifiable stolen property survives the actual player save");
        int fund=WorkEconomy.fund(city);WorkApprenticeship.put(city,new WorkApprenticeship.Order(order.player(),order.contract(),order.difficulty(),order.units(),order.reward(),-120L*24000,-1,0));WorkApprenticeship.expire(city);WorkApprenticeship.expire(city);check(WorkEconomy.fund(city)==fund+order.reward(),"An old commission refunds exactly once after reload");Napuli.LOGGER.info("[CITYEXPANSION] READ ALL PASSED: actual day-120 world and player save reopened in a separate Minecraft process; friendships, promises, funded requests/commissions, learned skills, moved furniture, NPC stations and evidence preserved; expired escrow refunded once");done=true;
    }
    private static void next(int next){phase=next;age=0;}
    private static void check(boolean value,String message){if(!value)throw new IllegalStateException(message);}
    private static void fail(Throwable failure){forward=false;Napuli.LOGGER.error("[CITYEXPANSION] FAILED",failure);done=true;}
    private CityExpansionClientTest(){}
}
