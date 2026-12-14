package dev.napuli;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Run with runPrisonWalkTest -PprisonVisits in a disposable integrated world. */
final class PrisonVisitClientTest {
    private static ServerPlayer guest;
    private static EmbeddedChannel channel;
    private static int stage,after;
    private static Vec3 previous;
    private static UUID oldToken;
    private static final PrisonWalk entrance=new PrisonWalk();

    static boolean tick(MinecraftServer server,ServerPlayer p,int tick) {
        var prison=server.getLevel(PrisonCampus.LEVEL);
        var city=server.getLevel(NapoliMap.LEVEL);
        if (tick<50 || tick<after) return false;
        if (tick==50) {
            var door=PrisonCampus.THRESHOLD.south(4);
            for (var half:java.util.List.of(door,door.above())) {
                check(city.getBlockState(half).is(Blocks.IRON_DOOR),"Both halves of the iron door are installed");
                check(city.getBlockState(half.south()).is(CityBlocks.vanilla("black_concrete")),"Opaque black backing");
            }
            p.teleportTo(city,136.5,64,8.5,java.util.Set.of(),0,1,true);
            after=tick+50;
            return false;
        }
        if (tick==100) {
            var mc=Minecraft.getInstance();
            mc.execute(()->Screenshot.grab(mc.gameDirectory,"prison-entrance.png",mc.gameRenderer.mainRenderTarget(),1,m->{}));
            after=tick+10;
            return false;
        }
        if (tick%100==0) Napuli.LOGGER.info("[VISITS] phase={} at={} guest={} left={}",stage,p.position(),
                guest==null ? "-" : guest.position(),Carabinieri.jailSecondsLeft(p));
        if (tick>3500) throw new AssertionError("Visit timeout at "+p.position()+" phase "+stage);
        switch (stage) {
            case 0 -> {
                if (p.level()==city) {
                    entrance.step(city,p,PrisonCampus.THRESHOLD);
                    return false;
                }
                check(p.level()==prison && p.blockPosition().equals(PrisonCampus.THRESHOLD),"Visitor crosses before the door");
                command(p,"");
                check(p.level()==prison && p.blockPosition().equals(PrisonVisitorDesk.VIEW),"The command enters the panoramic gallery");
                stage++; after=tick+40;
            }
            case 1 -> {
                check(p.gameMode()==GameType.SURVIVAL && PrisonVisitorDesk.publicArea(p) && p.level()==prison,"Survival visitor can explore");
                command(p,"visita NPC_Gino");
                check(PrisonVisitorDesk.inBooths(p.blockPosition()),"NPC meeting on public side");
                stage++;
            }
            case 2 -> {
                var visit=PrisonVisits.find(prison,p.getUUID());
                check(visit!=null,"NPC booking");
                if (tick%100==0) Napuli.LOGGER.info("[VISITS] incoming NPC {}",prison.getEntity(visit.inmate));
                if (!visit.met()) return false;
                var npc=prison.getEntity(visit.inmate);
                check(npc!=null && npc.getBlockZ()==39 && npc.distanceToSqr(p)<=25,"Roster actor meets the visitor across the glass");
                command(p,"parla");
                command(p,"fine");
                check(p.blockPosition().equals(PrisonCampus.THRESHOLD),"Return to reception");
                stage++; after=tick+20;
            }
            case 3 -> {
                command(p,"esci");
                check(p.level()==city && p.blockPosition().equals(Carabinieri.RELEASE),"Visitor exits to Napoli");
                var profile=new GameProfile(UUID.randomUUID(),"Visitatore");
                guest=new ServerPlayer(server,city,profile,ClientInformation.createDefault());
                var connection=new Connection(PacketFlow.SERVERBOUND);
                channel=new EmbeddedChannel(connection);
                server.getPlayerList().placeNewPlayer(connection,guest,CommonListenerCookie.createInitial(profile,false));
                guest.setGameMode(GameType.SURVIVAL);
                Carabinieri.beginCustody(p,75);
                Carabinieri.arriveAtPrison(city,p);
                p.setAttached(PrisonEscort.CELL,NapoliPrison.CELLS.get(8));
                stage++;
            }
            case 4 -> {
                if (!Carabinieri.isJailed(p)) return false;
                var before=p.position();
                command(p,"");
                command(p,"esci");
                check(p.position().equals(before) && p.level()==prison,"The public commands cannot bypass a sentence");
                command(guest,"visita "+p.getGameProfile().name());
                var v=PrisonVisits.find(prison,p.getUUID());
                check(v!=null && v.pending() && guest.blockPosition().equals(PrisonCampus.THRESHOLD),"Wait for consent");
                oldToken=v.token;
                command(p,"rifiuta");
                check(PrisonVisits.find(prison,p.getUUID())==null,"Refused invitation cleared");
                stage++; after=tick+110;
            }
            case 5 -> {
                command(guest,"visita "+p.getGameProfile().name());
                command(p,"accetta "+oldToken);
                var v=PrisonVisits.find(prison,p.getUUID());
                check(v!=null && v.pending(),"Stale link does not accept a later invitation");
                command(p,"accetta");
                check(!v.pending() && PrisonVisitorDesk.inBooths(guest.blockPosition()),"Visitor goes to the public side");
                previous=p.position();
                stage++;
            }
            case 6 -> {
                check(previous.distanceToSqr(p.position())<2.25,"No warp to the appointment");
                previous=p.position();
                var v=PrisonVisits.find(prison,p.getUUID());
                check(v!=null,"Player appointment still active");
                if (!v.met()) return false;
                check(p.getBlockZ()==39 && guest.getBlockZ()==35 && p.distanceToSqr(guest)<=25
                        && ProximityChat.shouldReceive(p,guest),"Both players can talk across the glass");
                stage++; after=tick+40;
            }
            case 7 -> {
                command(guest,"esci");
                check(guest.level()==city && PrisonVisits.find(prison,p.getUUID())==null,"Leaving closes the appointment");
                check(Carabinieri.isJailed(p) && p.level()==prison,"Visit does not free the inmate");
                server.getPlayerList().remove(guest);
                channel.finishAndReleaseAll();
                guest=null;
                stage++;
            }
            case 8 -> {
                if (Carabinieri.isJailed(p)) return false;
                check(p.level()==city && p.blockPosition().equals(Carabinieri.RELEASE),"Normal release still works");
                Napuli.LOGGER.info("[ESCORT] PASS: gallery, NPC visit, refusal, consent, real escort, proximity chat, exit and sentence");
                return true;
            }
        }
        return false;
    }

    private static void command(ServerPlayer p,String args) {
        var s=p.level().getServer();
        s.getCommands().performPrefixedCommand(p.createCommandSourceStack(),("napoli prigione "+args).trim());
    }

    private static void check(boolean ok,String message) { if (!ok) throw new AssertionError(message); }
    private PrisonVisitClientTest() {}
}
