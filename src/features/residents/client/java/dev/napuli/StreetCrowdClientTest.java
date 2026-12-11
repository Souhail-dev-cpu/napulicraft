package dev.napuli;

import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Observe natural materialization and movement in the original city. */
public final class StreetCrowdClientTest {
    private static int titleTicks, frames;
    private static boolean placed,photo;
    private static int photoFrames;
    private static NapoliResident tracked;
    private static final java.util.Map<java.util.UUID,net.minecraft.world.phys.Vec3> seen=new java.util.HashMap<>();
    private static volatile boolean captured;
    public static void register(){
        if(!Boolean.getBoolean("napuli.streetCrowd"))return;
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(captured){mc.stop();return;}
            if(mc.player==null){
                if(mc.gui.screen() instanceof TitleScreen && ++titleTicks==30){
                    var settings=new LevelSettings("Modelli dei residenti",GameType.CREATIVE,
                            new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel("looks-"+System.currentTimeMillis(),settings,
                            SelectWorldScreen.TEST_OPTIONS,WorldPresets::createTestWorldDimensions,new TitleScreen());
                }
                return;
            }
            mc.options.pauseOnLostFocus=false;
            if(mc.gui.screen()!=null)mc.gui.setScreen(null);
            var server=mc.getSingleplayerServer();
            if(server==null || mc.level.dimension()!=NapoliMap.LEVEL)return;
            if(!placed){
                placed=true;
                var id=mc.player.getUUID();
                server.execute(()->{
                    var player=server.getPlayerList().getPlayer(id);
                    var city=player.level();
                    var pos=Carabinieri.PIAZZA;
                    player.teleportTo(city,pos.getX()+.5,64,pos.getZ()+.5,Set.of(),0,0,true);
                });
            }
            int moving=0;
            for(var entity:mc.level.entitiesForRendering()){
                if(!(entity instanceof NapoliResident n) || n.rosterLook()<0 || n.role()==NapoliResident.Role.CARABINIERE)continue;
                var origin=seen.computeIfAbsent(n.getUUID(),id->n.position());
                if(origin.distanceToSqr(n.position())>4){moving++;tracked=n;}
            }
            if(moving>=2 && frames>100 && !photo){
                photo=true;
                var at=tracked.position();
                var playerId=mc.player.getUUID();
                server.execute(()->{
                    var player=server.getPlayerList().getPlayer(playerId);
                    player.teleportTo(player.level(),at.x+.5,at.y+2,at.z+6,Set.of(),180,15,true);
                });
            }
            if(photo && ++photoFrames==15){
                Napuli.LOGGER.info("[STREETCROWD] Observed {} roster NPCs. Multiple pedestrians walked over two blocks",seen.size());
                Screenshot.grab(mc.gameDirectory,"street-crowd.png",mc.gameRenderer.mainRenderTarget(),1,message->captured=true);
            }
            if(++frames>2400 && !photo)throw new IllegalStateException("No walking street crowd; observed "+seen.size());
        });
    }
}
