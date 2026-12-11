package dev.napuli;

import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.WallSide;

public final class RoofRepairClientTest {
    private static volatile int frame;
    private static volatile boolean ready;
    private static int shot,settled;
    public static void register(){
        if(!Boolean.getBoolean("napuli.roofRepairTest"))return;
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(mc.player==null || mc.level.dimension()!=NapoliMap.LEVEL)return;
            mc.options.pauseOnLostFocus=false;
            if(mc.gui.screen()!=null)mc.gui.setScreen(null);
            if(shot==3){mc.stop();return;}
            if(++frame==1){
                var id=mc.player.getUUID();
                var server=mc.getSingleplayerServer();
                server.execute(()->{
                    var player=server.getPlayerList().getPlayer(id);var city=player.level();
                    NapoliMap.upgradeIfBuilt(city);
                    var rim=city.getBlockState(new BlockPos(-30,90,-122));
                    if(!rim.is(Blocks.BRICK_WALL)||rim.getValue(BlockStateProperties.WEST_WALL)!=WallSide.LOW)
                        throw new AssertionError("Laundry parapet disconnected");
                    if(!city.getBlockState(new BlockPos(-31,93,-119)).is(CityBlocks.vanilla("light_blue_wall_banner")))
                        throw new AssertionError("Missing supported cloth");
                    int[] x={-36,-22,-19},y={93,96,77},z={-34,-111,62};
                    player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                    player.teleportTo(city,x[shot],y[shot],z[shot],Set.of(),shot==0?180:140,shot==2?30:24,true);
                    ready=true;
                });
            }
            if(ready && Math.abs(mc.player.getZ()-new int[]{-34,-111,62}[shot])<2 && ++settled>=60){
                ready=false;
                int index=shot;
                Screenshot.grab(mc.gameDirectory,"roof-"+index+".png",mc.gameRenderer.mainRenderTarget(),1,message->{shot++;settled=0;frame=0;});
            }
        });
    }
}
