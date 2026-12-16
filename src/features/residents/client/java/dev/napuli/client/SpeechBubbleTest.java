package dev.napuli.client;

import dev.napuli.*;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Opt-in real packet/render test in a disposable world, including queues and dimension cleanup. */
final class SpeechBubbleTest {
    private static int titles,tick;private static boolean starting;private static volatile boolean ready,failed,done;
    private static volatile UUID first,second;private static NapoliResident left,right;
    private static volatile StreetConversationFixture street;
    private static int shout, loading;
    private static volatile boolean pending;
    private static final Component REPLY=Component.translatable("napuli.street.meme_nuttata");
    static void register(){if(!Boolean.getBoolean("napuli.speechtest"))return;ClientTickEvents.END_CLIENT_TICK.register(mc->{
        if(failed||done){mc.stop();return;}
        if(mc.player==null){if(mc.gui.screen() instanceof TitleScreen&&++titles==90){mc.getLanguageManager().setSelected("it_it");mc.reloadResourcePacks();var settings=new LevelSettings("Nuvolette NPC test",GameType.CREATIVE,new LevelSettings.DifficultySettings(Difficulty.PEACEFUL,false,false),true,WorldDataConfiguration.DEFAULT);mc.createWorldOpenFlows().createFreshLevel("napoli-speech-"+System.currentTimeMillis(),settings,SelectWorldScreen.TEST_OPTIONS,WorldPresets::createTestWorldDimensions,new TitleScreen());}return;}
        if(mc.getSingleplayerServer()==null)return;
        if (pending || !starting && (mc.gui.screen() != null || mc.player.tickCount < 100)) return;
        if(!starting){if(mc.player.level().dimension()!=NapoliMap.LEVEL)return;starting=true;mc.options.pauseOnLostFocus=false;mc.options.renderDistance().set(4);mc.gui.toastManager().clear();if(!mc.gui.hud.isHidden())mc.gui.hud.toggle();server(mc,p->{
            var city=p.level();for(var pos:BlockPos.betweenClosed(new BlockPos(90,139,-90),new BlockPos(115,139,-65)))city.setBlock(pos,Blocks.STONE_BRICKS.defaultBlockState(),2);
            // The test platform sits above the city and may not have skylight yet.
            for(int x=92;x<=111;x+=2) for(int z=-87;z<=-73;z+=2)
                city.setBlock(new BlockPos(x,142,z),Blocks.LIGHT.defaultBlockState(),2);
            p.setGameMode(GameType.CREATIVE);p.getAbilities().flying=true;p.onUpdateAbilities();p.teleportTo(city,100.5,140,-74.5,Set.of(),180,-10,true);
            city.getServer().getCommands().performPrefixedCommand(city.getServer().createCommandSourceStack(),"time set 6000");ready=true;
        });}if(!ready)return;
        try{
            if (first == null) {
                check(++loading < 600, "The speech test street never became active");
                if (loading % 10 == 0 && mc.gui.screen()==null) server(mc,p->{
                    var city = p.level();
                    for (int x=5; x<=7; x++) for (int z=-6; z<=-5; z++)
                        if (!city.areEntitiesActuallyLoadedAndTicking(new ChunkPos(x,z))) return;
                    left=NapoliResident.spawn(city,NapoliResident.Role.PASSERBY,new BlockPos(98,140,-81),0);
                    left.setNoAi(true);left.setCustomName(Component.literal("Luca"));left.setCustomNameVisible(true);
                    right=NapoliResident.spawn(city,NapoliResident.Role.PASSERBY,new BlockPos(103,140,-81),0);
                    right.setNoAi(true);right.setCustomName(Component.literal("Maria"));right.setCustomNameVisible(true);
                    second=right.getUUID();first=left.getUUID();
                });
                return;
            }
            if (tick == 0 && (mc.gui.screen() != null || mc.level.getEntity(first) == null || mc.level.getEntity(second) == null || mc.player.getY()<139)) {
                check(++loading < 600, "The speech test world did not finish loading: " + mc.gui.screen());
                return;
            }
            if (tick == 20 && (!NpcSpeechBubbles.hasBubble(first) || !NpcSpeechBubbles.hasBubble(second))) {
                check(++loading < 750, "Missing speech packets for nearby actors");
                return;
            }
            tick++;
            if(tick==20)server(mc,p->{
                left=(NapoliResident)p.level().getEntity(first);
                right=(NapoliResident)p.level().getEntity(second);
                check(left!=null && right!=null,"The city is tracking both speakers");
                check(NpcSpeech.say(p,left,Component.literal("Buongiorno, Maria!")) && NpcSpeech.say(p,right,REPLY),
                        "Unreachable speakers " + left + " and " + right + " for viewer at " + p.position());
            });
            if(tick==50){check(NpcSpeechBubbles.hasBubble(first)&&NpcSpeechBubbles.hasBubble(second),"Two actual server packets attach to distinct speakers");check(mc.gui.toastManager().getToast(NapoliNoticeToast.class,REPLY)==null,"Spoken lines do not create a toast");shot(mc,"speech-two-npcs");}
            if(tick==70)server(mc,p->left.teleportTo(96.5,140,-80.5));
            if(tick==100){var npc=find(mc,first);check(Math.abs(npc.getX()-96.5)<.2&&NpcSpeechBubbles.extract(npc,0)!=null,"The speech follows its moving NPC at "+npc.position()+" bubble "+NpcSpeechBubbles.hasBubble(first)+" viewer "+mc.player.position());shot(mc,"speech-following-npc");}
            if(tick==110)server(mc,p->NpcSpeech.say(p,left,Component.literal("Oggi apro la bottega, preparo il pane e porto le provviste a casa. Dopo il lavoro ci vediamo in piazza per un caffè e due chiacchiere con i vicini. Domani accompagno i bambini a scuola, poi torno al forno.")));
            if(tick==125)server(mc,p->p.teleportTo(p.level(),140.5,140,-74.5,Set.of(),180,-10,true));
            if(tick==140){check(NpcSpeechBubbles.hasBubble(first),"The timed speech still exists while out of hearing range");check(NpcSpeechBubbles.extract(find(mc,first),0)==null,"A distant speech is not rendered");server(mc,p->p.teleportTo(p.level(),100.5,140,-74.5,Set.of(),180,-10,true));}
            if(tick==230){var bubble=NpcSpeechBubbles.extract(find(mc,first),0);check(bubble!=null&&bubble.lines().size()>=3&&bubble.lines().size()<=6,"Long speech wraps into bounded pages");shot(mc,"speech-long-line");}
            if(tick==740){check(!NpcSpeechBubbles.hasBubble(first)&&!NpcSpeechBubbles.hasBubble(second),"Bubbles expire automatically");server(mc,p->NpcSpeech.say(p,left,Component.literal("Ci vediamo domani!")));}
            if(tick==760){check(NpcSpeechBubbles.hasBubble(first),"A new reply can be shown after expiry");server(mc,p->{
                left.discard();right.discard();street=StreetConversationFixture.start(p.level());
            });}
            if(tick==820){
                check(street!=null && NpcSpeechBubbles.hasBubble(street.first()) && find(mc,street.first()).gesture()==CityGestures.Gesture.SHOW_PHONE,"The opening line and phone gesture coincide");
                shot(mc,"speech-phone");
            }
            if(tick==865)server(mc,p->((NapoliResident)p.level().getEntity(street.guest())).setNoAi(false));
            if(tick==930)check(NpcSpeechBubbles.hasBubble(street.second()),"The other girl replies");
            if(tick==1030){check(NpcSpeechBubbles.hasBubble(street.guest()),"The visitor joins the conversation");shot(mc,"speech-guest");}
            if(tick==1165)server(mc,p->((NapoliResident)p.level().getEntity(street.runner())).setNoAi(false));
            if(tick>1170 && shout==0 && NpcSpeechBubbles.hasBubble(street.runner(),Component.literal("IPHONE MERDA!!!")))shout=tick;
            if(shout>0 && tick==shout+10)shot(mc,"speech-shout");
            if(tick==1270){check(shout>0,"The runner delivers the interruption");server(mc,p->p.teleportTo(p.level().getServer().overworld(),100.5,140,-74.5,Set.of(),180,-10,true));}
            if(tick==1300){check(mc.player.level().dimension()!=NapoliMap.LEVEL&&!NpcSpeechBubbles.hasBubble(street.runner()),"Changing dimension clears speech from the previous world");Napuli.LOGGER.info("[SPEECHTEST] ALL PASSED: real packets, distinct speakers, moving bubbles, group conversation, wrapping, range, expiry and dimension cleanup");done=true;}
        }catch(Throwable e){failed=true;Napuli.LOGGER.error("[SPEECHTEST] FAILED",e);}
    });}
    private static NapoliResident find(Minecraft mc,UUID id){return mc.level.getEntitiesOfClass(NapoliResident.class,mc.player.getBoundingBox().inflate(160)).stream().filter(n->n.getUUID().equals(id)).findFirst().orElseThrow();}
    private static void server(Minecraft mc,Consumer<ServerPlayer> action){
        var s=mc.getSingleplayerServer();
        pending=true;
        s.execute(()->{
            try { action.accept(s.getPlayerList().getPlayers().getFirst()); }
            catch(Throwable e){failed=true;Napuli.LOGGER.error("[SPEECHTEST] FAILED on server",e);}
            finally { pending=false; }
        });
    }
    private static void shot(Minecraft mc,String name){Screenshot.grab(mc.gameDirectory,name+".png",mc.gameRenderer.mainRenderTarget(),1,m->Napuli.LOGGER.info("[SPEECHTEST] screenshot {}",name));}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    private SpeechBubbleTest(){}
}
