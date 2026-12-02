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

/** Inspect six synchronized looks in the same frame at normal viewing distance. */
public final class RosterLooksClientTest {
    private static int titleTicks, frames;
    private static boolean placed;
    private static volatile boolean captured;
    public static void register(){
        if(!Boolean.getBoolean("napuli.rosterLooks"))return;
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
                    var origin=player.blockPosition().above(45);
                    for(int x=-7;x<=7;x++)for(int z=-2;z<=9;z++)
                        city.setBlockAndUpdate(origin.offset(x,-1,z),net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
                    player.teleportTo(city,origin.getX()+.5,origin.getY(),origin.getZ()+7.5,Set.of(),180,4,true);
                    for(int i=0;i<6;i++){
                        var role=i<2?NapoliResident.Role.PASSERBY:i<4?NapoliResident.Role.SHIFT_WORKER:NapoliResident.Role.CARABINIERE;
                        var npc=NapoliResident.spawn(city,role,origin.offset(-5+i*2,0,0),0);
                        npc.setNoAi(true);
                        npc.setRosterLook(RosterAppearance.look(i/2,12017+(i%2)*17000));
                    }
                });
            }
            int count=0;
            for(var entity:mc.level.entitiesForRendering())
                if(entity instanceof NapoliResident n && n.rosterLook()>=0 && n.distanceToSqr(mc.player)<110)count++;
            if(count>=6 && ++frames==35){
                Screenshot.grab(mc.gameDirectory,"roster.png",mc.gameRenderer.mainRenderTarget(),1,message->captured=true);
            }
        });
    }
}
