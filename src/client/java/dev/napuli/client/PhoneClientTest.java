package dev.napuli.client;

import static dev.napuli.CityText.t;
import com.mojang.blaze3d.platform.InputConstants;
import dev.napuli.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Native GUI, real C2S messages, accepted calls, navigation, charging and world photo capture. */
final class PhoneClientTest {
    private static int titles,total,phase,age,last=-1,model;
    private static boolean preparing;
    private static volatile boolean done,failed;
    private static String destination;
    private static String destinationName;
    private static long photos;
    private static CameraType originalPerspective;
    static void register(){if(!Boolean.getBoolean("napuli.phonetest"))return;
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(done||failed){mc.stop();return;}
            try{
                if(++total>7000)throw new AssertionError("Phone client timed out at phase "+phase);
                if(mc.player==null){if(mc.gui.screen() instanceof TitleScreen&&++titles==40){var settings=new LevelSettings("Telefoni a Napoli",GameType.CREATIVE,new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT);mc.createWorldOpenFlows().createFreshLevel("napoli-phones-"+System.currentTimeMillis(),settings,SelectWorldScreen.TEST_OPTIONS,WorldPresets::createTestWorldDimensions,new TitleScreen());}return;}
                mc.options.pauseOnLostFocus=false;
                if(mc.gui.screen() instanceof PauseScreen)mc.gui.setScreen(null);
                if(!preparing){if(mc.player.level().dimension()!=NapoliMap.LEVEL)return;preparing=true;PhoneClient.dark=false;server(mc,PhoneClientFixture::prepare);}
                if(!PhoneClientFixture.ready)return;
                if(last!=phase){last=phase;age=0;Napuli.LOGGER.info("[PHONETEST] phase {}",phase);}age++;
                var screen=mc.gui.screen() instanceof PhoneScreen phone?phone:null;
                switch(phase){
                    case 0->{if(age>30&&Phones.model(mc.player.getMainHandItem())==PhoneModel.ONEPLUS_16){mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);phase=1;}}
                    case 1->{if(screen!=null&&age>10){layouts(screen);press(screen,"phone.tor");layouts(screen);pressLabel(screen,"‹");shot(mc,"telefono-"+PhoneModel.values()[model].id+"-home");press(screen,"phone.about");phase=2;}}
                    case 2->{if(screen!=null&&screen.app().equals("about")&&age>8){layouts(screen);shot(mc,"telefono-"+PhoneModel.values()[model].id+"-hardware");press(screen,"phone.home");if(++model<5){int next=model;server(mc,p->PhoneClientFixture.model(p,next));phase=3;}else{press(screen,"phone.contacts");layouts(screen);press(screen,"phone.mycard");phase=34;}}}
                    case 34->{if(screen!=null&&screen.app().equals("mycard")&&age>10){
                        layouts(screen);shot(mc,"telefono-numero");
                        check(!PhoneNumbers.normalize(screen.snapshot().number()).isEmpty()&&hasButton(screen,"phone.copy_number"),"The personal card shows a valid number and offers a copy action");
                        press(screen,"phone.home");press(screen,"phone.messages");phase=4;
                    }}
                    case 3->{if(screen!=null&&screen.snapshot().model()==model&&age>10){shot(mc,"telefono-"+PhoneModel.values()[model].id+"-home");press(screen,"phone.about");phase=2;}}
                    case 4->{if(screen!=null&&age>8){pressLabel(screen,"+");phase=32;}}
                    case 32->{if(screen!=null&&screen.app().equals("compose")&&age>6){edit(screen).setValue(PhoneClientFixture.peerNumber);press(screen,"phone.save_write");phase=5;}}
                    case 5->{if(screen!=null&&screen.app().equals("thread")&&age>6){edit(screen).setValue("Ciao da Napoli!");press(screen,"phone.send");phase=6;}}
                    case 6->{if(screen!=null&&screen.snapshot().messages().size()==1){server(mc,PhoneClientFixture::reply);phase=7;}}
                    case 7->{if(screen!=null&&screen.snapshot().messages().size()==2&&age>8){layouts(screen);shot(mc,"telefono-chat");press(screen,"phone.call");phase=8;}}
                    case 8->{if(screen!=null&&screen.snapshot().call()!=null&&!screen.snapshot().call().active()){server(mc,PhoneClientFixture::answer);phase=9;}}
                    case 9->{if(screen!=null&&screen.snapshot().call()!=null&&screen.snapshot().call().active()&&age>10){check(PhoneAudio.muted(),"The microphone starts muted and never opens during the automatic test");layouts(screen);shot(mc,"telefono-chiamata");press(screen,"phone.end");phase=10;}}
                    case 10->{if(screen!=null&&screen.snapshot().call()==null&&age>8){server(mc,PhoneClientFixture::callBack);phase=11;}}
                    case 11->{if(screen!=null&&screen.snapshot().call()!=null&&screen.snapshot().call().incoming()&&!screen.snapshot().call().active()&&age>8){press(screen,"phone.answer");phase=12;}}
                    case 12->{if(screen!=null&&screen.snapshot().call()!=null&&screen.snapshot().call().active()&&age>8){press(screen,"phone.end");phase=13;}}
                    case 13->{if(screen!=null&&screen.snapshot().call()==null&&age>8){press(screen,"phone.home");press(screen,"phone.gps");var target=screen.snapshot().places().stream().filter(p->p.id().startsWith("luogo/")&&p.position().distSqr(mc.player.blockPosition())>40*40).findFirst().orElseThrow();destination=target.id();destinationName=target.name().getString();edit(screen).setValue(destinationName);phase=21;}}
                    case 21->{if(screen!=null&&age>8){check(edit(screen).getValue().equals(destinationName),"Search preserves its text across asynchronous filtering");pressLabel(screen,destinationName);phase=14;}}
                    case 14->{if(screen!=null&&!screen.snapshot().goal().isEmpty()&&age>10){check(hasButton(screen,"phone.stop_gps"),"Starting GPS immediately updates its stop button without resizing");layouts(screen);shot(mc,"telefono-gps");server(mc,p->PhoneClientFixture.pin(p,destination));press(screen,"phone.home");press(screen,"phone.settings");server(mc,PhoneClientFixture::emptyBattery);phase=15;}}
                    case 15->{if(screen!=null&&screen.snapshot().charge()<30&&age>10){press(screen,"phone.battery");press(screen,"phone.recharge");phase=16;}}
                    case 16->{if(screen!=null&&screen.snapshot().charge()>35&&age>10){server(mc,PhoneClientFixture::charged);pressLabel(screen,"‹");press(screen,"phone.dark_off");press(screen,"phone.airplane_off");phase=17;}}
                    case 17->{if(screen!=null&&screen.snapshot().airplane()&&age>8){check(hasButton(screen,"phone.airplane_on"),"Airplane mode immediately updates its button without resizing");layouts(screen);shot(mc,"telefono-impostazioni");server(mc,PhoneClientFixture::airplane);press(screen,"phone.airplane_on");press(screen,"phone.home");originalPerspective=mc.options.getCameraType();mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);press(screen,"phone.camera");phase=33;}}
                    case 33->{if(screen!=null&&screen.app().equals("camera")&&age>10){
                        var lens=mc.gameRenderer.mainCamera();
                        double offset=lens.position().distanceTo(mc.player.getEyePosition());
                        check(!lens.isDetached()&&offset>0.1&&offset<0.7,"The phone lens is offset from the eye, even in third person");
                        check(mc.options.getCameraType()==CameraType.THIRD_PERSON_BACK,"The preview leaves the normal camera preference intact");
                        var click=new MouseButtonEvent(screen.width/2.0,screen.height/2.0,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
                        float yaw=mc.player.getYRot();
                        check(screen.mouseClicked(click,false)&&screen.mouseDragged(click,12,0)&&mc.player.getYRot()!=yaw,"Dragging inside the live viewfinder changes the aim");
                        screen.mouseDragged(click,-12,0);screen.mouseReleased(click);
                        layouts(screen);photos=photoCount(mc);shot(mc,"telefono-fotocamera");press(screen,"phone.capture");
                        check(mc.gui.screen()==screen,"The shutter keeps the camera app open");phase=18;
                    }}
                    case 18->{if(screen!=null&&screen.app().equals("camera")&&age>10&&photoCount(mc)>photos){
                        verifyPhoto(mc);press(screen,"phone.home");press(screen,"phone.photos");layouts(screen);phase=35;
                    }}
                    case 35->{if(screen!=null&&screen.app().equals("photos")&&age>12){
                        check(mc.gameRenderer.mainCamera().isDetached(),"Leaving the viewfinder restores the third-person camera");
                        mc.options.setCameraType(originalPerspective);shot(mc,"telefono-foto");server(mc,PhoneClientFixture::prepareServices);phase=22;
                    }}
                    case 22->{if(screen!=null&&PhoneClientFixture.servicesReady&&age>30){press(screen,"phone.home");press(screen,"phone.calls");press(screen,"phone.services");layouts(screen);shot(mc,"telefono-servizi");press(screen,"phone.service.pizza_button");phase=23;}}
                    case 23->{if(age%20==0&&age>20)server(mc,PhoneClientFixture::awaitPizza);if(PhoneClientFixture.pizzaReady&&screen!=null){screen.onClose();phase=24;}}
                    case 24->{var npc=mc.level.getEntity(PhoneClientFixture.pizzaActor);if(npc!=null&&age>10){shot(mc,"telefono-fattorino");mc.gameMode.interact(mc.player,npc,new net.minecraft.world.phys.EntityHitResult(npc),InteractionHand.MAIN_HAND);phase=25;}}
                    case 25->{if(age==20)server(mc,PhoneClientFixture::pizzaPaid);if(PhoneClientFixture.pizzaPaid){mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);phase=26;}}
                    case 26->{if(screen!=null&&age>10){press(screen,"phone.home");press(screen,"phone.calls");press(screen,"phone.services");press(screen,"phone.service.police_button");phase=27;}}
                    case 27->{if(age==20)server(mc,PhoneClientFixture::policeCalled);if(screen!=null&&PhoneClientFixture.policeCalled){press(screen,"phone.service.taxi_button");edit(screen).setValue(screen.snapshot().places().stream().filter(p->p.id().equals("lavoro")).findFirst().orElseThrow().name().getString());phase=28;}}
                    case 28->{if(screen!=null&&age>12){layouts(screen);shot(mc,"telefono-taxi");pressLabel(screen,screen.snapshot().places().stream().filter(p->p.id().equals("lavoro")).findFirst().orElseThrow().name().getString());phase=29;}}
                    case 29->{if(age%20==0&&age>20)server(mc,PhoneClientFixture::taxiBooked);if(screen!=null&&PhoneClientFixture.taxiBooked){screen.onClose();phase=30;}}
                    case 30->{var taxi=mc.level.getEntity(PhoneClientFixture.taxiActor);if(taxi!=null&&age>12){mc.gameMode.interact(mc.player,taxi,new net.minecraft.world.phys.EntityHitResult(taxi),InteractionHand.MAIN_HAND);phase=31;}}
                    case 31->{if(age==20)server(mc,PhoneClientFixture::taxiPaid);if(PhoneClientFixture.taxiPaid){mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));phase=19;}}
                    case 19->{if(age>20){Screenshot.grab(mc.gameDirectory,"telefoni-modelli-3d.png",mc.gameRenderer.mainRenderTarget(),1,m->{});server(mc,PhoneClientFixture::prepareVicoli);phase=36;}}
                    case 36->{if(age>10&&mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen inventory
                            &&VicoliItems.profile(mc.player.getInventory().getItem(PhoneClientFixture.VICOLI_SLOT))==VicoliItems.Profile.TOBACCO){
                        pressLabel(inventory,t("vicoli.title").getString());phase=37;
                    }}
                    case 37->{if(mc.gui.screen() instanceof VicoliInventoryScreen supplies&&age>10){
                        int w=supplies.width,h=supplies.height;InterfaceClientChecks.layouts(supplies);supplies.init(w,h);
                        shot(mc,"vicoli-scorte");pressLabel(supplies,t("vicoli.use").getString());phase=38;
                    }}
                    case 38->{if(mc.player.isUsingItem()&&VicoliInventoryScreen.holdMenuUse(mc.player)){
                        check(mc.gui.screen()==null&&mc.player.getUseItem().getUseAnimation()==net.minecraft.world.item.ItemUseAnimation.TOOT_HORN,
                                "An inventory selection plays the native animation without holding right click");
                        phase=39;
                    }}
                    case 39->{if(!mc.player.isUsingItem()&&mc.player.getMainHandItem().getCount()==1){
                        mc.options.setCameraType(CameraType.FIRST_PERSON);
                        mc.options.screenEffectScale().set(1.0);
                        server(mc,p->{PhoneClientFixture.verifyVicoli(p);PhoneClientFixture.prepareVision(p);});phase=40;
                    }}
                    case 40->{if(age>12&&mc.player.getY()>121&&VicoliItems.profile(mc.player.getInventory().getItem(PhoneClientFixture.VICOLI_SLOT))==VicoliItems.Profile.HALLUCINOGEN){
                        mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                        pressLabel(mc.gui.screen(),t("vicoli.title").getString());phase=41;
                    }}
                    case 41->{if(age>10&&mc.gui.screen() instanceof VicoliInventoryScreen supplies){
                        shot(mc,"vicoli-effetti-lsd");pressLabel(supplies,t("vicoli.use").getString());phase=42;
                    }}
                    case 42->{if(VicoliEffects.Vision.DRAGONS.active(mc.player)!=null){
                        check(!mc.player.isUsingItem()&&mc.gui.screen()==null,"Completing use synchronizes the dragon vision to the owner");phase=43;
                    }}
                    case 43->{if(age==42){shot(mc,"vicoli-visione-draghi");}if(age==62){server(mc,PhoneClientFixture::clearVision);phase=44;}}
                    case 44->{if(age>8&&VicoliEffects.Vision.DRAGONS.active(mc.player)==null){
                        shot(mc,"vicoli-visione-fine");
                        server(mc,p->{PhoneClientFixture.cleanup(p);Napuli.LOGGER.info("[PHONETEST] ALL PASSED: phone services, timed inventory use and client-only dragon vision");done=true;});phase=20;
                    }}
                }
            }catch(Throwable error){failed=true;Napuli.LOGGER.error("[PHONETEST] FAILED in phase "+phase,error);}
        });
    }
    private static long photoCount(Minecraft mc)throws Exception{var dir=mc.gameDirectory.toPath().resolve("screenshots");if(!Files.isDirectory(dir))return 0;try(var files=Files.list(dir)){return files.filter(p->p.getFileName().toString().matches("telefono-[0-9]+\\.png")).count();}}
    private static void verifyPhoto(Minecraft mc)throws Exception{
        Path newest;
        try(var files=Files.list(mc.gameDirectory.toPath().resolve("screenshots"))){
            newest=files.filter(p->p.getFileName().toString().matches("telefono-[0-9]+\\.png")).max(Comparator.naturalOrder()).orElseThrow();
        }
        var image=ImageIO.read(newest.toFile());
        int width=image.getWidth(),height=image.getHeight();
        check(width*4==height*3&&height>100,"The saved PNG uses the portrait sensor dimensions");
        var colors=new HashSet<Integer>();
        for(int y=1;y<8;y++)for(int x=1;x<8;x++)colors.add(image.getRGB(x*width/8,y*height/8));
        check(colors.size()>8,"The PNG contains a rendered scene");
    }
    private static void layouts(PhoneScreen screen){int w=screen.width,h=screen.height;InterfaceClientChecks.layouts(screen);screen.init(w,h);}
    private static EditBox edit(PhoneScreen screen){return screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();}
    private static void press(PhoneScreen screen,String key){pressLabel(screen,t(key).getString());}
    private static boolean hasButton(PhoneScreen screen,String key){return screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast).anyMatch(b->b.getMessage().equals(t(key)));}
    private static void pressLabel(Screen screen,String label){screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast).filter(b->b.active&&b.getMessage().getString().equals(label)).findFirst().orElseThrow(()->new AssertionError("Missing button: "+label+" in "+screen.getTitle().getString())).onPress(new KeyEvent(257,0,0));}
    private static void shot(Minecraft mc,String name){mc.gui.toastManager().clear();if(mc.gui.screen()!=null)InterfaceClientChecks.bounds(mc.gui.screen());Screenshot.grab(mc.gameDirectory,name+".png",mc.gameRenderer.mainRenderTarget(),1,m->{});}
    private static void server(Minecraft mc,java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action){mc.getSingleplayerServer().execute(()->{try{action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));}catch(Throwable error){failed=true;Napuli.LOGGER.error("[PHONETEST] FAILED on server",error);}});}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private PhoneClientTest(){}
}
