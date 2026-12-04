package dev.napuli.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.napuli.*;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.*;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;

public final class VehicleDrivingClient {
    private static final KeyMapping.Category CATEGORY=KeyMapping.Category.register(Napuli.id("vehicles"));
    public static final KeyMapping HORN=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.napuli.vehicle.horn",InputConstants.KEY_C,CATEGORY));
    public static final KeyMapping LIGHTS=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.napuli.vehicle.lights",InputConstants.KEY_X,CATEGORY));
    private static final Map<Integer,Engine> ENGINES=new HashMap<>();
    private static int ticks;
    public static void register(){
        ClientTickEvents.END_CLIENT_TICK.register(VehicleDrivingClient::tick);
        HudElementRegistry.addLast(Napuli.id("vehicle_dashboard"),(g,delta)->{
            var mc=Minecraft.getInstance();if(mc.player==null||!(mc.player.getVehicle() instanceof Mob vehicle)||!VehicleMechanics.supported(vehicle))return;
            var m=VehicleMechanics.of(vehicle);int x=g.guiWidth()/2-108,y=8,percent=Math.round(m.condition()*100);double speed=vehicle.position().subtract(vehicle.getPosition(0)).horizontalDistance()*72;
            g.fill(x,y,x+216,y+37,0xd91a2530);g.text(mc.font,String.format(java.util.Locale.ROOT,"%02.0f km/h   %s   %d%%",Math.min(199,speed),m.disabled()?"MOTORE GUASTO":m.headlights()?"FARI ACCESI":"FARI SPENTI",percent),x+7,y+5,0xffeeeeee,true);
            g.fill(x+7,y+18,x+209,y+21,0xff454e55);g.fill(x+7,y+18,x+7+202*percent/100,y+21,percent>35?0xff75c796:0xffe99c5f);
            g.text(mc.font,HORN.getTranslatedKeyMessage().getString()+": clacson   "+LIGHTS.getTranslatedKeyMessage().getString()+": fari",x+7,y+25,0xffbecbd3,false);
        });
    }
    private static void tick(Minecraft mc){
        if(mc.level==null||mc.player==null){for(var engine:ENGINES.values())mc.getSoundManager().stop(engine);ENGINES.clear();return;}
        boolean pressed=false;while(HORN.consumeClick())pressed=true;
        boolean driver=mc.gui.screen()==null&&mc.player.getVehicle() instanceof Mob m&&VehicleMechanics.supported(m)&&m.getControllingPassenger()==mc.player;
        if(driver&&(pressed||HORN.isDown()&&ticks%12==0))ClientPlayNetworking.send(new VehicleMechanics.Control(0));
        while(LIGHTS.consumeClick())if(driver)ClientPlayNetworking.send(new VehicleMechanics.Control(1));
        ticks++;
        ENGINES.entrySet().removeIf(e->{if(!e.getValue().isStopped())return false;mc.getSoundManager().stop(e.getValue());return true;});
        if(ticks%8!=0)return;
        var near=mc.level.getEntitiesOfClass(Mob.class,mc.player.getBoundingBox().inflate(40),e->VehicleMechanics.supported(e)&&VehicleMechanics.of(e).engineRunning()).stream().sorted(Comparator.comparingDouble(e->e.distanceToSqr(mc.player))).limit(12).toList();
        var ids=new HashSet<Integer>();for(var vehicle:near){ids.add(vehicle.getId());if(!ENGINES.containsKey(vehicle.getId())){var engine=new Engine(vehicle);ENGINES.put(vehicle.getId(),engine);mc.getSoundManager().play(engine);}}
        ENGINES.entrySet().removeIf(e->{if(ids.contains(e.getKey()))return false;mc.getSoundManager().stop(e.getValue());return true;});
    }
    public static boolean audible(int id){var engine=ENGINES.get(id);return engine!=null&&Minecraft.getInstance().getSoundManager().isActive(engine);}
    private static final class Engine extends AbstractTickableSoundInstance {
        private final Mob vehicle;
        Engine(Mob vehicle){super(vehicle instanceof Motorino?VehicleMechanics.BIKE_ENGINE:VehicleMechanics.CAR_ENGINE,SoundSource.NEUTRAL,RandomSource.create());this.vehicle=vehicle;looping=true;delay=0;volume=.01f;tick();}
        @Override public void tick(){
            var mc=Minecraft.getInstance();if(vehicle.isRemoved()||!vehicle.isAlive()||vehicle.level()!=mc.level||!VehicleMechanics.of(vehicle).engineRunning()){stop();return;}
            x=vehicle.getX();y=vehicle.getY()+.6;z=vehicle.getZ();double speed=Math.min(.9,vehicle.position().subtract(vehicle.getPosition(0)).horizontalDistance());
            float rpm=(float)Math.clamp(speed/.65,0,1);float target=.78f+rpm*.85f;pitch+=(target-pitch)*.16f;volume+=(.16f+rpm*.4f-volume)*.15f;
        }
    }
    private VehicleDrivingClient(){}
}
