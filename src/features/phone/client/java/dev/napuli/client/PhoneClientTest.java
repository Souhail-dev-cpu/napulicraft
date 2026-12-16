package dev.napuli.client;

import static dev.napuli.CityText.t;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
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
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Native GUI, real C2S messages, accepted calls, navigation, charging and world photo capture. */
final class PhoneClientTest {
    private static int titles,total,phase,age,last=-1,model,towPhotoTick;
    private static boolean preparing,towPhotoHudHidden,servicePickupChecked;
    private static volatile boolean done,failed;
    private static final boolean SUPPLIES_ONLY = Boolean.getBoolean("napuli.phonetest.suppliesOnly");
    private static final boolean MECHANIC_ONLY = Boolean.getBoolean("napuli.phonetest.mechanicOnly");
    private static final boolean PARTENOPE_DELIVERY = Boolean.getBoolean("napuli.phonetest.partenopeDelivery");
    private static final boolean TAXI_ONLY=Boolean.getBoolean("napuli.phonetest.taxiOnly");
    private static net.minecraft.network.chat.Component lastNotice=net.minecraft.network.chat.Component.empty();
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
                if(phase==0&&(mc.gui.screen()!=null||!mc.getConnection().hasClientLoaded()))return;
                if(!preparing){if(mc.player.level().dimension()!=NapoliMap.LEVEL)return;preparing=true;PhoneClient.dark=false;server(mc,PhoneClientFixture::prepare);}
                if(!PhoneClientFixture.ready)return;
                if(TAXI_ONLY&&phase==0){
                    server(mc,PhoneClientFixture::prepareTaxiOnly);
                    phase=61;
                }
                if(PARTENOPE_DELIVERY&&phase==0){
                    server(mc,PhoneClientFixture::preparePartenopeDelivery);
                    phase=22;
                }
                if(MECHANIC_ONLY&&phase==0){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    verifyTowTruckModel();
                    server(mc,PhoneClientFixture::prepareMechanic);
                    phase=53;
                }
                if(SUPPLIES_ONLY&&phase==0){
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                    server(mc,PhoneClientFixture::prepareSupplyTest);
                    phase=36;
                }
                if(last!=phase){last=phase;age=0;Napuli.LOGGER.info("[PHONETEST] phase {}",phase);}age++;
                var screen=mc.gui.screen() instanceof PhoneScreen phone?phone:null;
                if(screen!=null&&!screen.snapshot().status().getString().isBlank()&&!lastNotice.equals(screen.snapshot().status())){
                    lastNotice=screen.snapshot().status();
                    Napuli.LOGGER.info("[PHONETEST] {}",lastNotice.getString());
                }
                switch(phase){
                    case 61->{if(screen!=null&&PhoneClientFixture.servicesReady&&age>12){
                        press(screen,"phone.services");press(screen,"phone.service.taxi_button");
                        edit(screen).setValue(screen.snapshot().places().stream().filter(p->p.id().equals("lavoro")).findFirst().orElseThrow().name().getString());
                        phase=28;
                    }}
                    case 0->{if(age>30&&Phones.model(mc.player.getMainHandItem())==PhoneModel.ONEPLUS_16){mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);phase=1;}}
                    case 1->{
                        if(screen!=null&&age>10){layouts(screen);press(screen,"phone.tor");phase=45;}
                        else if(mc.gui.screen()==null&&age%40==0)mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);
                    }
                    case 45->{if(screen!=null&&age>4){
                        layouts(screen);shot(mc,"telefono-tor-startpage");
                        var address=OnionBrowser.SITES.getFirst().host();
                        check(address.matches("[a-z2-7]{56}\\.onion"),"Local addresses use the onion v3 format");
                        edit(screen).setValue("Cocaina");press(screen,"phone.tor_go");check(hasButtonLabel(screen,"Doraemon"),"Startpage finds a local catalog by product");
                        edit(screen).setValue(address);press(screen,"phone.tor_go");phase=46;
                    }}
                    case 46->{if(screen!=null&&age>4){
                        layouts(screen);shot(mc,"telefono-tor-catalogo");
                        check(hasButtonLabel(screen,"Cocaina"),"Typing its full onion address opens the catalog");
                        pressLabel(screen,"Cocaina");phase=47;
                    }}
                    case 47->{if(screen!=null&&age>4){
                        shot(mc,"telefono-tor-prodotto");
                        pressLabel(screen,"‹");pressLabel(screen,"‹");press(screen,"phone.tor_forward");
                        check(edit(screen).getValue().equals(OnionBrowser.SITES.getFirst().host()),"Forward restores the onion address");
                        press(screen,"phone.home");shot(mc,"telefono-"+PhoneModel.values()[model].id+"-home");press(screen,"phone.about");phase=2;
                    }}
                    case 2->{if(screen!=null&&screen.app().equals("about")&&age>8){
                        layouts(screen);
                        shot(mc,"telefono-"+PhoneModel.values()[model].id+"-hardware");
                        press(screen,"phone.home");
                        if (screen.iphone()) phase=81;
                        else if(++model<PhoneModel.values().length){
                            int next=model;
                            server(mc,p->PhoneClientFixture.model(p,next));
                            phase=3;
                        }
                    }}
                    case 81->{if(screen!=null&&screen.app().equals("home")&&age>10){
                        layouts(screen);
                        press(screen,"phone.camera");
                        press(screen,"phone.contacts");
                        check(screen.app().equals("home"),"The iPhone must not instantly respond to taps");
                        phase=82;
                    }}
                    case 82->{if(screen!=null){
                        if(age==10){
                            check(screen.app().equals("home"),"iPhone stalls without blocking client ticks");
                            shot(mc,"iphone-attesa");
                        }
                        if(screen.app().equals("camera"))phase=83;
                    }}
                    case 83->{if(screen!=null&&age>15){
                        check(screen.app().equals("camera"),"No stale second tap after the page changes");
                        shot(mc,"iphone-fotocamera");
                        photos=photoCount(mc);
                        press(screen,"phone.capture");
                        phase=84;
                    }}
                    case 84->{if(screen!=null&&photoCount(mc)>photos){
                        verifyPhoto(mc,true);
                        phase=85;
                    }}
                    case 85->{if(screen!=null&&screen.app().equals("discharged")&&age>8){
                        check(screen.snapshot().charge()==0 && !hasButton(screen,"phone.capture"),"Empty iPhone powers off");
                        phase=86;
                    }}
                    case 86->{if(screen!=null&&age>8){
                        shot(mc,"iphone-scarico");
                        press(screen,"phone.recharge");
                        phase=87;
                    }}
                    case 87->{if(screen!=null&&screen.snapshot().charge()>0&&screen.app().equals("home")){
                        Napuli.LOGGER.info("[PHONETEST] iPhone PASS: touch, camera, shutdown and USB-C recovery");
                        server(mc,p->PhoneClientFixture.model(p,PhoneModel.ONEPLUS_15.ordinal()));
                        phase=88;
                    }}
                    case 88->{if(screen!=null&&!screen.iphone()&&age>10){
                        press(screen,"phone.contacts");layouts(screen);press(screen,"phone.mycard");phase=34;
                    }}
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
                        verifyPhoto(mc,false);press(screen,"phone.home");press(screen,"phone.photos");layouts(screen);phase=35;
                    }}
                    case 35->{if(screen!=null&&screen.app().equals("photos")&&age>12){
                        check(mc.gameRenderer.mainCamera().isDetached(),"Leaving the viewfinder restores the third-person camera");
                        mc.options.setCameraType(originalPerspective);shot(mc,"telefono-foto");server(mc,PhoneClientFixture::prepareServices);phase=22;
                    }}
                    case 22->{if(screen!=null&&PhoneClientFixture.servicesReady&&age>30){
                        press(screen,"phone.home");press(screen,"phone.services");layouts(screen);phase=64;
                    }}
                    case 64->{if(screen!=null&&age>6){
                        shot(mc,"telefono-servizi");
                        pressLabel(screen,t("phone.service.pizza_button",PhoneServices.PIZZA_PRICE).getString());phase=23;
                    }}
                    case 23->{
                        if(age%20==0&&age>20)server(mc,PhoneClientFixture::awaitPizza);
                        if(screen!=null&&screen.app().equals("services")&&hasButtonLabel(screen,t("phone.service.activity_count",1).getString())){
                            pressLabel(screen,t("phone.service.activity_count",1).getString());
                            phase=65;
                            return;
                        }
                        if(PhoneClientFixture.pizzaReady&&screen!=null){
                            check(screen.app().equals("service_activity"),"The active pizza request was shown in the services tracker");
                            screen.onClose();phase=24;
                        }
                    }
                    case 65->{
                        if (screen!=null && screen.app().equals("service_activity") && age>6) {
                            check(hasButton(screen,"phone.service.cancel_request"),"An active delivery exposes its cancellation action");
                            layouts(screen);
                            shot(mc,"telefono-servizi-in-corso");
                            phase=23;
                        } else check(age<80,"Delivery tracker did not open after the tap");
                    }
                    case 24->{var npc=mc.level.getEntity(PhoneClientFixture.pizzaActor);if(npc!=null&&age>10){shot(mc,"telefono-fattorino");mc.gameMode.interact(mc.player,npc,new net.minecraft.world.phys.EntityHitResult(npc),InteractionHand.MAIN_HAND);phase=25;}}
                    case 25->{if(age==20)server(mc,PhoneClientFixture::pizzaPaid);if(PhoneClientFixture.pizzaPaid){
                        if(PARTENOPE_DELIVERY){
                            server(mc,PhoneClientFixture::cleanup);
                            Napuli.LOGGER.info("[PHONETEST] ALL PASSED: scooter delivery at Rione Partenope");
                            done=true;
                        }else{mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);phase=26;}
                    }}
                    case 26->{if(screen!=null&&age>10){press(screen,"phone.home");press(screen,"phone.calls");press(screen,"phone.services");press(screen,"phone.service.police_button");phase=27;}}
                    case 27->{if(age==20)server(mc,PhoneClientFixture::policeCalled);if(screen!=null&&PhoneClientFixture.policeCalled){press(screen,"phone.service.taxi_button");edit(screen).setValue(screen.snapshot().places().stream().filter(p->p.id().equals("lavoro")).findFirst().orElseThrow().name().getString());phase=28;}}
                    case 28->{if(screen!=null&&age>12){layouts(screen);shot(mc,"telefono-taxi");pressLabel(screen,screen.snapshot().places().stream().filter(p->p.id().equals("lavoro")).findFirst().orElseThrow().name().getString());phase=29;}}
                    case 29->{
                        if(age%20==0&&age>20)server(mc,PhoneClientFixture::taxiBooked);
                        if(screen!=null&&!servicePickupChecked&&screen.serviceRequests().stream().anyMatch(s->"taxi".equals(s.id())&&s.pickup()!=null)){
                            press(screen,"phone.home");press(screen,"phone.services");
                            pressLabel(screen,t("phone.service.activity_count",screen.serviceRequests().size()).getString());
                            phase=66;
                        }else if(screen!=null&&servicePickupChecked&&PhoneClientFixture.taxiBooked){
                            screen.onClose();phase=30;
                        }
                    }
                    case 66->{if(screen!=null&&age>6){shot(mc,"telefono-taxi-in-arrivo");press(screen,"phone.service.pickup_gps");phase=60;}}
                    case 60->{if(screen!=null&&screen.app().equals("gps")&&age>8){
                        server(mc,PhoneClientFixture::pinTaxiPickup);
                        servicePickupChecked=true;
                        phase=29;
                    }}
                    case 30->{var taxi=mc.level.getEntity(PhoneClientFixture.taxiActor);if(taxi!=null&&age>12){mc.gameMode.interact(mc.player,taxi,new net.minecraft.world.phys.EntityHitResult(taxi),InteractionHand.MAIN_HAND);phase=31;}}
                    case 31->{
                        if(TAXI_ONLY&&age==40){server(mc,PhoneClientFixture::leavePaidTaxi);phase=62;}
                        else if(!TAXI_ONLY&&age==20)server(mc,PhoneClientFixture::taxiPaid);
                        if(PhoneClientFixture.taxiPaid){
                            mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));phase=19;
                        }
                    }
                    case 62->{
                        if(age==12)server(mc,PhoneClientFixture::verifyPaidTaxiWaits);
                        if(age>18&&!mc.player.isPassenger()){
                            var taxi=mc.level.getEntity(PhoneClientFixture.taxiActor);
                            if(taxi!=null){mc.gameMode.interact(mc.player,taxi,new net.minecraft.world.phys.EntityHitResult(taxi),InteractionHand.MAIN_HAND);phase=63;}
                        }
                    }
                    case 63->{
                        if(age==18)server(mc,PhoneClientFixture::taxiPaid);
                        if(PhoneClientFixture.taxiPaid){
                            server(mc,PhoneClientFixture::cleanup);
                            Napuli.LOGGER.info("[PHONETEST] ALL PASSED: booking, route to pickup, dismount and free reboarding");
                            done=true;
                        }
                    }
                    case 19->{if(age>20){Screenshot.grab(mc.gameDirectory,"telefoni-modelli-3d.png",mc.gameRenderer.mainRenderTarget(),1,m->{});server(mc,PhoneClientFixture::prepareVicoli);phase=36;}}
                    case 36->{if(age>(SUPPLIES_ONLY?50:10)&&mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen inventory
                            &&VicoliItems.profile(mc.player.getInventory().getItem(PhoneClientFixture.VICOLI_SLOT))==VicoliItems.Profile.TOBACCO){
                        pressLabel(inventory,t("vicoli.title").getString());phase=37;
                    }}
                    case 37->{if(mc.gui.screen() instanceof VicoliInventoryScreen supplies&&age>10){
                        int w=supplies.width,h=supplies.height;InterfaceClientChecks.layouts(supplies);supplies.init(w,h);
                        shot(mc,"vicoli-scorte");pressLabel(supplies,t("vicoli.use").getString());phase=38;
                    }}
                    case 38->{if(mc.player.isUsingItem()&&VicoliInventoryScreen.holdMenuUse(mc.player)){
                        check(mc.gui.screen()==null&&VicoliItems.form(mc.player.getUseItem())==VicoliItems.Form.SMOKE
                                        &&mc.player.getUseItem().getUseAnimation()==net.minecraft.world.item.ItemUseAnimation.NONE,
                                "An inventory selection starts the custom smoking gesture without holding right click");
                        phase=39;
                    }}
                    case 39->{
                        if(age==8)mc.options.setCameraType(CameraType.FIRST_PERSON);
                        if(age==21)shot(mc,"vicoli-sigaretta-prima-persona");
                        if(age==36)shot(mc,"vicoli-sigaretta-fumo");
                        if(age==38)mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                        if(age==52)shot(mc,"vicoli-sigaretta-terza-persona");
                        if(!mc.player.isUsingItem()&&mc.player.getMainHandItem().getCount()==1){
                        mc.options.setCameraType(CameraType.FIRST_PERSON);
                        mc.options.screenEffectScale().set(1.0);
                        server(mc,p->{PhoneClientFixture.verifyVicoli(p);PhoneClientFixture.prepareVision(p);});phase=40;
                        }
                        if(age==160&&phase==39){
                            Napuli.LOGGER.info("[PHONETEST] Client supply state: stack={}, using={}, ticks={}",
                                    mc.player.getMainHandItem(),mc.player.isUsingItem(),mc.player.getTicksUsingItem());
                            server(mc,PhoneClientFixture::verifyVicoli);
                            throw new AssertionError("Cigarette use did not complete on the client");
                        }
                    }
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
                        server(mc,PhoneClientFixture::prepareSyringe);phase=48;
                    }}
                    case 48->{if(age>8&&VicoliItems.form(mc.player.getInventory().getItem(PhoneClientFixture.VICOLI_SLOT))==VicoliItems.Form.INJECTION){
                        mc.player.setXRot(17);
                        mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                        pressLabel(mc.gui.screen(),t("vicoli.title").getString());phase=49;
                    }}
                    case 49->{if(age>8&&mc.gui.screen() instanceof VicoliInventoryScreen supplies){
                        pressLabel(supplies,t("vicoli.use").getString());phase=50;
                    }}
                    case 50->{
                        if(mc.player.isUsingItem()&&mc.player.getTicksUsingItem()==23)shot(mc,"vicoli-siringa-prima-persona");
                        if(mc.player.isUsingItem()&&mc.player.getTicksUsingItem()==27)mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                        if(mc.player.isUsingItem()&&mc.player.getTicksUsingItem()==35)shot(mc,"vicoli-siringa-terza-persona");
                        if(!mc.player.isUsingItem()&&VicoliItems.form(mc.player.getMainHandItem())==VicoliItems.Form.INJECTION&&mc.player.getMainHandItem().getCount()==1){
                            mc.options.setCameraType(CameraType.FIRST_PERSON);
                            server(mc,PhoneClientFixture::verifySyringeAndOpenPharmacy);phase=51;
                        }
                    }
                    case 51->{if(age>10&&mc.gui.screen() instanceof net.minecraft.client.gui.screens.dialog.MultiButtonDialogScreen dialog){
                        String label=t("pharmacy.product",net.minecraft.network.chat.Component.translatable("item.napuli.medicine_tachipirina"),3).getString();
                        var button=dialogButton(dialog,label).orElseThrow(()->new AssertionError("Missing pharmacy purchase "+label));
                        shot(mc,"farmacia-medicinali");
                        button.onPress(new KeyEvent(257,0,0, false));
                        phase=52;
                    }}
                    case 52->{if(age>12){
                        server(mc,p->{PhoneClientFixture.verifyPharmacy(p);PhoneClientFixture.cleanup(p);
                            Napuli.LOGGER.info("[PHONETEST] ALL PASSED: {}",SUPPLIES_ONLY?"supply gestures, pharmacy and client-only dragon vision":"phone services, supply gestures, pharmacy and client-only dragon vision");
                            done=true;});phase=20;
                    }}
                    case 53->{if(age>30&&mc.player.getMainHandItem().is(Napuli.CAR_ITEM)){
                        var at=PhoneClientFixture.CAR_PLACEMENT;
                        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atBottomCenterOf(at.above()),
                                net.minecraft.core.Direction.UP,at,false);
                        mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit);
                        phase=54;
                    }}
                    case 54->{if(age>5&&mc.player.getMainHandItem().isEmpty()){
                        server(mc,PhoneClientFixture::damageCar);phase=55;
                    }}
                    case 55->{if(age>5&&Phones.model(mc.player.getMainHandItem())==PhoneModel.ONEPLUS_16){
                        mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);phase=56;
                    }}
                    case 56->{if(screen!=null&&age>8){
                        press(screen,"phone.calls");press(screen,"phone.services");layouts(screen);
                        phase=58;
                    }}
                    case 58->{if(screen!=null&&screen.app().equals("services")&&age>4){
                        shot(mc,"telefono-soccorso-meccanico");
                        pressLabel(screen,t("phone.mechanic.button",PhoneServices.MECHANIC_PRICE).getString());
                        phase=57;
                    }}
                    case 57->{
                        if(age==10)server(mc,PhoneClientFixture::verifyMechanicOrder);
                        if(age>10&&mc.level.getEntity(PhoneClientFixture.mechanicCar) instanceof CityVehicle car){
                            captureTowTruck(mc,car);
                            if(car.mechanics().condition()>=1){
                                server(mc,p->{PhoneClientFixture.verifyMechanicCompleted(p);
                                    Napuli.LOGGER.info("[PHONETEST] ALL PASSED: tow truck wheel and ramp geometry, booking and workshop delivery");
                                    done=true;});phase=20;
                            }
                        }
                    }
                }
            }catch(Throwable error){failed=true;Napuli.LOGGER.error("[PHONETEST] FAILED in phase "+phase,error);}
        });
    }

    private static void verifyTowTruckModel(){
        var truck=CityVehicleRenderer.layer().bakeRoot().getChild("tow_truck");
        var state=new CityVehicleRenderer.State();
        state.winch=.3f;
        state.steering=.4f;
        for(float travel:new float[]{0,.35f,1.10f,2.4f,5.25f}){
            state.walkAnimationPos=travel;
            TowTruckModel.pose(truck,state);
            for(int side:new int[]{-1,1})for(int axle=0;axle<2;axle++){
                var wheel=truck.getChild("wheel"+side+"_"+axle);
                float[] heights=verticalExtents(wheel);
                check(Math.abs(heights[1]-1.5f)<.035f,"All four tires stay on the road throughout a turn");
                check(Math.abs((heights[0]+heights[1])/2-wheel.y/16)<.02f,"Each tire spins around its own axle");
                check(wheel.yRot==(axle==0?state.steering:0),"Only the front axle steers");
            }
        }
        var ramp=truck.getChild("ramps");
        float[] heights=verticalExtents(ramp);
        check(ramp.visible&&Math.abs(heights[0]-.62f)<.04f&&Math.abs(heights[1]-1.5f)<.09f,
                "Both loading rails extend from the bed down to the road");
        state.winch=1;
        TowTruckModel.pose(truck,state);
        check(!ramp.visible,"The loading rails are stowed during travel");
    }

    private static float[] verticalExtents(ModelPart part){
        float[] heights={Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY};
        part.getExtentsForGui(new PoseStack(),vertex->{
            heights[0]=Math.min(heights[0],vertex.y());
            heights[1]=Math.max(heights[1],vertex.y());
        });
        return heights;
    }

    private static void captureTowTruck(Minecraft mc,CityVehicle car){
        if(towPhotoTick==0&&car.getVehicle() instanceof CityVehicle truck&&truck.towTruck()&&truck.winchProgress()>.1f&&truck.winchProgress()<.7f){
            mc.gui.setScreen(null);
            var look=truck.position().lerp(car.position(),.29).add(0,1.05,0).subtract(mc.player.getEyePosition());
            mc.player.setYRot((float)Math.toDegrees(Math.atan2(-look.x,look.z)));
            mc.player.setXRot((float)Math.toDegrees(Math.atan2(-look.y,look.horizontalDistance())));
            towPhotoHudHidden=mc.gui.hud.isHidden();
            if(!towPhotoHudHidden)mc.gui.hud.toggle();
            towPhotoTick=age+4;
        }
        if(towPhotoTick==age){
            shot(mc,"carro-attrezzi-ruote-e-rampa");
            if(!towPhotoHudHidden)mc.gui.hud.toggle();
        }
    }

    private static long photoCount(Minecraft mc)throws Exception{var dir=mc.gameDirectory.toPath().resolve("screenshots");if(!Files.isDirectory(dir))return 0;try(var files=Files.list(dir)){return files.filter(p->p.getFileName().toString().matches("telefono-[0-9]+\\.png")).count();}}
    private static void verifyPhoto(Minecraft mc,boolean iphone)throws Exception{
        Path newest;
        try(var files=Files.list(mc.gameDirectory.toPath().resolve("screenshots"))){
            newest=files.filter(p->p.getFileName().toString().matches("telefono-[0-9]+\\.png")).max(Comparator.naturalOrder()).orElseThrow();
        }
        var image=ImageIO.read(newest.toFile());
        int width=image.getWidth(),height=image.getHeight();
        check(width*4==height*3&&height>100,"The saved PNG uses the portrait sensor dimensions");
        if (iphone) check(width==1500 && height==2000,"Unexpected iPhone photo dimensions");
        var colors=new HashSet<Integer>();
        for(int y=1;y<8;y++)for(int x=1;x<8;x++)colors.add(image.getRGB(x*width/8,y*height/8));
        check(colors.size()>8,"The PNG contains a rendered scene");
    }
    private static void layouts(PhoneScreen screen){int w=screen.width,h=screen.height;InterfaceClientChecks.layouts(screen);screen.init(w,h);}
    private static EditBox edit(PhoneScreen screen){return screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();}
    private static void press(PhoneScreen screen,String key){pressLabel(screen,t(key).getString());}
    private static Optional<AbstractButton> dialogButton(net.minecraft.client.gui.components.events.GuiEventListener entry,String label){
        if(entry instanceof AbstractButton button&&button.active&&button.getMessage().getString().equals(label))return Optional.of(button);
        if(entry instanceof net.minecraft.client.gui.components.events.ContainerEventHandler container){
            for(var child:container.children()){
                var match=dialogButton(child,label);
                if(match.isPresent())return match;
            }
        }
        return Optional.empty();
    }
    private static boolean hasButtonLabel(Screen screen,String label){return screen.children().stream().filter(AbstractButton.class::isInstance)
            .map(AbstractButton.class::cast).anyMatch(b->b.active&&b.getMessage().getString().equals(label));}
    private static boolean hasButton(PhoneScreen screen,String key){return screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast).anyMatch(b->b.getMessage().equals(t(key)));}
    private static void pressLabel(Screen screen,String label){screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast).filter(b->b.active&&b.getMessage().getString().equals(label)).findFirst().orElseThrow(()->new AssertionError("Missing button: "+label+" in "+screen.getTitle().getString())).onPress(new KeyEvent(257,0,0, false));}
    private static void shot(Minecraft mc,String name){mc.gui.toastManager().clear();if(mc.gui.screen()!=null)InterfaceClientChecks.bounds(mc.gui.screen());Screenshot.grab(mc.gameDirectory,name+".png",mc.gameRenderer.mainRenderTarget(),1,m->{});}
    private static void server(Minecraft mc,java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action){mc.getSingleplayerServer().execute(()->{try{action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));}catch(Throwable error){failed=true;Napuli.LOGGER.error("[PHONETEST] FAILED on server",error);}});}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private PhoneClientTest(){}
}
