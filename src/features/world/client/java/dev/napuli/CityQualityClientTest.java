package dev.napuli;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Native rendering verification in a disposable save, including real generated hill houses. */
public final class CityQualityClientTest {
    private static int titles,step;
    private static boolean acceptedCopy;
    private static final String ROOM_COPY = System.getenv("NAPULI_ROOM_FIXTURE");
    private static volatile boolean finished,ready;
    private static NapoliMergellina.House atlas;
    public static void register(){
        if(!Boolean.getBoolean("napuli.cityqualitytest"))return;
        ClientTickEvents.END_CLIENT_TICK.register(mc->{
            if(finished){mc.stop();return;}
            if(mc.player==null){
                if (ROOM_COPY != null && !acceptedCopy && mc.gui.screen() instanceof net.minecraft.client.gui.screens.BackupConfirmScreen screen) {
                    var skip = net.minecraft.network.chat.Component.translatable("selectWorld.backupJoinSkipButton");
                    screen.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                            .map(net.minecraft.client.gui.components.Button.class::cast)
                            .filter(b -> b.getMessage().equals(skip)).findFirst().ifPresent(b -> { acceptedCopy = true; b.onPress(null); });
                    return;
                }
                if(mc.gui.screen() instanceof TitleScreen&&++titles==80){
                    if (ROOM_COPY != null) {
                        if (!ROOM_COPY.matches("room-copy-[0-9]+")) throw new IllegalArgumentException("Expected disposable room copy");
                        mc.createWorldOpenFlows().openWorld(ROOM_COPY,()->{Napuli.LOGGER.error("[CITYQUALITY] FAILED to reopen room fixture");finished=true;});
                        return;
                    }
                    var settings=new LevelSettings("Verifica qualità città",GameType.SPECTATOR,new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel("city-quality-"+System.currentTimeMillis(),settings,SelectWorldScreen.TEST_OPTIONS,WorldPresets::createTestWorldDimensions,new TitleScreen());
                }return;
            }
            mc.options.pauseOnLostFocus=false;
            if(mc.getSingleplayerServer()==null||mc.player.level().dimension()!=NapoliMap.LEVEL)return;
            step++;
            try{
                if(step==40)server(mc,p->{
                    var city=p.level();check(NapoliInteriors.upgradedWorkplaces(city),"City interiors have finished generating");
                    if (ROOM_COPY != null) {
                        int converted=0;
                        for(var home:CityLivingHomes.all()) {
                            if(!ApartmentRooms.applies(home)) continue;
                            var pos=new net.minecraft.core.BlockPos(home.x()+3,home.ground(),home.z()+6);
                            if(city.getBlockState(pos).getBlock() instanceof DoorBlock) {
                                converted++;
                                for(int z=2;z<=3;z++) {
                                    var path=pos.offset(-2,0,z-6);
                                    check(NapoliResidentHomes.walkable(city,path),"Ladder approach "+home.id()+" "+city.getBlockState(path));
                                }
                            }
                            else check(NapoliProperties.owner(city,home)!=null,"Missing room conversion "+home.id());
                        }
                        Napuli.LOGGER.info("[CITYQUALITY] Converted {} existing apartments",converted);
                    }
                    for(var home:NapoliMergellina.PROPERTIES){
                        for(var point:CityLivingHomes.points(home))city.getChunkAt(point.stand());
                        CityArchitecture.finishNew(city,home);
                        for(var point:CityLivingHomes.points(home))check(NapoliResidentHomes.walkable(city,point.stand()),"Furniture access "+home.id()+" / "+point.furniture()+" / "+city.getBlockState(point.stand())+" / "+city.getBlockState(point.stand().above()));
                    }
                    p.setGameMode(GameType.SPECTATOR);p.teleportTo(city,-513.5,77,-162,Set.of(),180,15,true);ready=true;
                });
                if(step==70&&!mc.gui.hud.isHidden())mc.gui.hud.toggle();
                if(step==180&&ready)shot(mc,"quality-facciate");
                if(step==200)server(mc,p->{var home=NapoliMergellina.PROPERTIES.get(ROOM_COPY == null ? 7 : 9);p.teleportTo(p.level(),home.x()+3.55,64.7,home.z()+5.85,Set.of(),180,18,true);});
                if(step==280)shot(mc,"quality-cucina");
                if(step==285) server(mc,p -> {
                    var home = NapoliMergellina.PROPERTIES.get(ROOM_COPY == null ? 7 : 9);
                    p.teleportTo(p.level(),home.x()+4.45,64.2,home.z()+9.35,Set.of(),170,8,true);
                });
                if(step==330) shot(mc,"quality-porte");
                if(step==335) server(mc,p -> {
                    var h=NapoliMergellina.PROPERTIES.get(ROOM_COPY == null ? 7 : 9);
                    var pos=new net.minecraft.core.BlockPos(h.x()+3,h.ground(),h.z()+6);
                    var door=p.level().getBlockState(pos);
                    check(door.getBlock() instanceof DoorBlock,"Kitchen door is missing");
                    ((DoorBlock)door.getBlock()).setOpen(p,p.level(),door,pos,true);
                    p.teleportTo(p.level(),h.x()+3.5,64,h.z()+8.3,Set.of(),180,5,true);
                });
                if(step==375) shot(mc,"quality-passaggio");
                if(step==380) server(mc,p -> {
                    var h=NapoliMergellina.PROPERTIES.get(ROOM_COPY == null ? 7 : 9);
                    p.teleportTo(p.level(),h.x()+8.5,64.65,h.z()+7.7,Set.of(),180,18,true);
                });
                if(step==420) shot(mc,"quality-bagno");
                if(step==425) server(mc,p -> {
                    var h=NapoliMergellina.PROPERTIES.get(ROOM_COPY == null ? 7 : 9);
                    p.teleportTo(p.level(),h.x()+2.1,69.3,h.z()+5.9,Set.of(),205,14,true);
                });
                if(step==465) shot(mc,"quality-camera");
                if(step==470) server(mc,p -> {
                    var home = NapoliMergellina.PROPERTIES.get(ROOM_COPY == null ? 7 : 9);
                    p.teleportTo(p.level(),home.x()+12.8,home.ground()+.15,home.z()+6.5,Set.of(),18,-10,true);
                });
                if(step==505) shot(mc,"quality-scala");
                if(step==510) server(mc,p -> {
                    var home = NapoliMergellina.PROPERTIES.get(9);
                    p.teleportTo(p.level(),home.x()+5.5,home.ground()+10.45,home.z()+9,Set.of(),180,12,true);
                });
                if(step==560) shot(mc,"quality-salotto");
                if(step==565) server(mc,p -> {
                    var home = NapoliMergellina.PROPERTIES.get(9);
                    p.teleportTo(p.level(),home.x()+home.width()-3,home.ground()+10.45,home.z()+5.8,Set.of(),180,16,true);
                });
                if(step==605) shot(mc,"quality-lavanderia");
                if(step==615)server(mc,p->{
                    var city=p.level();atlas=DistrictLife.homes().stream().filter(a->a.ground()>68&&a.floors()>=2).findFirst().orElseThrow();
                    var chunks=new ArrayList<net.minecraft.world.level.chunk.LevelChunk>();
                    for(int x=(atlas.x()-1)>>4;x<=(atlas.x()+atlas.width())>>4;x++)for(int z=(atlas.z()-1)>>4;z<=(atlas.z()+atlas.depth()+1)>>4;z++){
                        var chunk=city.getChunk(x,z);NapoliExpansion.generate(city,chunk);chunks.add(chunk);
                    }
                    for(var chunk:chunks){DistrictLife.fit(city,chunk);NapoliFurniture.fit(city,chunk);}
                    CityArchitecture.finishNew(city,atlas);
                    for(var point:CityLivingHomes.points(atlas))check(NapoliResidentHomes.walkable(city,point.stand()),"Hill house furniture access "+point.furniture()+" "+point.stand());
                    var upstairs=new net.minecraft.core.BlockPos(atlas.x()+13,atlas.ground()+5,atlas.z()+5);
                    check(city.getBlockState(upstairs).getBlock() instanceof BedBlock,"Furnished upper-floor bedroom");
                    check(CityAccessibility.connected(city,new net.minecraft.core.BlockPos(atlas.x()+12,atlas.ground()+5,atlas.z()+12),upstairs.south()),"The new bedroom connects to the upstairs hall");
                    p.teleportTo(city,atlas.x()+32,atlas.ground()+15,atlas.z()+38,Set.of(),140,15,true);
                    Napuli.LOGGER.info("[CITYQUALITY] Hill home {} y={}",atlas.id(),atlas.ground());
                });
                if(step==725)shot(mc,"quality-palazzo");
                if(step==745)server(mc,p->p.teleportTo(p.level(),atlas.x()+13.5,atlas.ground()+6.2,atlas.z()+11.5,Set.of(),180,12,true));
                if(step==845)shot(mc,"quality-stanze");
                if(step==865)server(mc,p->{p.level().getServer().getCommands().performPrefixedCommand(p.level().getServer().createCommandSourceStack(),"time set 13800");p.teleportTo(p.level(),atlas.x()+32,atlas.ground()+15,atlas.z()+38,Set.of(),140,15,true);});
                if(step==985)shot(mc,"quality-sera");
                if(step==1005) server(mc,p -> showroom(p, NapoliFurniture.POLTRONA, NapoliFurniture.DIVANO,
                        NapoliFurniture.SEDIA_IMBOTTITA, NapoliFurniture.SEDIA_SCRIVANIA, NapoliFurniture.VACUUM));
                if(step==1075) shot(mc,"quality-sedie");
                if(step==1085) server(mc,p -> showroom(p, NapoliFurniture.WC, NapoliFurniture.BIDET,
                        NapoliFurniture.SINK, NapoliFurniture.LAVATRICE, NapoliFurniture.LAUNDRY_BASKET));
                if(step==1145) shot(mc,"quality-servizi");
                if(step==1155) server(mc,p -> showroom(p, NapoliFurniture.BARBECUE, NapoliFurniture.FRIGORIFERO,
                        NapoliFurniture.LAVASTOVIGLIE, NapoliFurniture.MICROONDE, NapoliFurniture.TOSTAPANE));
                if(step==1215) shot(mc,"quality-elettrodomestici");
                if(step==1225) mc.gui.setScreen(new HouseholdItems());
                if(step==1295) shot(mc,"quality-accessori");
                if(step==1325){Napuli.LOGGER.info("[CITYQUALITY] ALL PASSED: original furniture, hill homes, upper rooms, material rendering and sixteen native screenshots");finished=true;}
            }catch(Throwable failure){Napuli.LOGGER.error("[CITYQUALITY] FAILED at step "+step,failure);finished=true;}
        });
    }
    /** Use the inventory renderer. Item displays in the world show the back of GUI models. */
    private static final class HouseholdItems extends net.minecraft.client.gui.screens.Screen {
        private final List<net.minecraft.world.item.ItemStack> items = List.of(
                NapoliFurniture.CLEAN_DISH, NapoliFurniture.DIRTY_DISH, NapoliFurniture.HOT_WATER,
                NapoliFurniture.CLEAN_CLOTH, NapoliFurniture.DIRTY_CLOTH, NapoliFurniture.WET_CLOTH)
                .stream().map(net.minecraft.world.item.Item::getDefaultInstance).toList();
        HouseholdItems() { super(net.minecraft.network.chat.Component.literal("Arredi")); }

        @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g) {
            g.fill(0,0,width,height,0xff1a2934);
            int size = Math.min(width/3, height/2);
            for (int i = 0; i < items.size(); i++) {
                int x = (width-3*size)/2 + i%3*size, y = (height-2*size)/2 + i/3*size;
                g.pose().pushMatrix();
                g.pose().translate(x+size/8f,y+size/8f);
                g.pose().scale(size*0.75f/16f);
                g.item(items.get(i),0,0);
                g.pose().popMatrix();
                g.item(items.get(i),x+size/2-8,y+size-18);
            }
        }
    }
    private static void showroom(ServerPlayer player, Block... models) {
        var city = player.level();
        city.getServer().getCommands().performPrefixedCommand(city.getServer().createCommandSourceStack(), "time set noon");
        var origin = new net.minecraft.core.BlockPos(atlas.x(), 200, atlas.z());
        for (int x = -8; x <= 8; x++) {
            for (int z = -2; z <= 6; z++)
                city.setBlock(origin.offset(x,-1,z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
            for (int y = 0; y <= 5; y++)
                city.setBlock(origin.offset(x,y,-2), Blocks.CALCITE.defaultBlockState(), 2);
        }
        for (int i = 0; i < models.length; i++) {
            var state = NapoliFurniture.facing(models[i].defaultBlockState(), net.minecraft.core.Direction.SOUTH);
            if (models[i] == NapoliFurniture.FRIGORIFERO)
                state = state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN, true);
            city.setBlock(origin.offset((i - models.length / 2) * 2,0,0), state, 2);
        }
        player.teleportTo(city, origin.getX()+.5, 200.6, origin.getZ()+5.3, Set.of(),180,18,true);
    }
    private static void server(Minecraft mc,java.util.function.Consumer<ServerPlayer> work){mc.getSingleplayerServer().execute(()->{try{var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());if(p==null)throw new IllegalStateException("Missing test player");work.accept(p);}catch(Throwable failure){Napuli.LOGGER.error("[CITYQUALITY] FAILED server step "+step,failure);finished=true;}});}
    private static void check(boolean value,String description){if(!value)throw new IllegalStateException(description);}
    private static void shot(Minecraft mc,String name){Screenshot.grab(mc.gameDirectory,name+".png",mc.gameRenderer.mainRenderTarget(),1,m->Napuli.LOGGER.info("[CITYQUALITY] screenshot {}",name));}
}
