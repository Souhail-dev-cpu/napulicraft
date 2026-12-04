package dev.napuli;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;

/** Nightlife uses existing venues and cosmetic cues from existing resident roles. */
final class CityMovida {
    private static final String[] THEMES={"Serata elettronica","Concerto in galleria","Pista aperta"};
    private static final float[][] MELODIES={
            {.75f,1f,1.12f,1.33f,1.12f,1f,.89f,1.33f},
            {1f,1.19f,1.33f,1.5f,1.33f,1.19f,1.06f,.89f},
            {.89f,1.06f,1.26f,1.59f,1.26f,1.06f,1.12f,1.41f}
    };
    private record Dance(String venue,long until){}
    private static final AttachmentType<Dance> DANCE=AttachmentRegistry.create(Napuli.id("movida_dance"));

    static boolean open(ServerLevel city,CityPlaces.Place place) {
        if(!CityLifeConfig.settings.nightlifeEnabled)return false;
        long time=Math.floorMod(NapoliBroadcast.time(city),24000);
        return place.type()==CityPlaces.Type.BAR?time>=8000&&time<21000:CityNightlife.night(time);
    }

    private static int theme(ServerLevel city){return Math.floorMod(NapoliBroadcast.day(city),THEMES.length);}

    static String hours(ServerLevel city,CityPlaces.Place place){
        if(!CityLifeConfig.settings.nightlifeEnabled)return "Serate sospese";
        String hours=place.type()==CityPlaces.Type.BAR?"14:00–03:00":"18:30–04:30";
        return (open(city,place)?"Aperto":"Chiuso")+" · "+hours+" · "+THEMES[theme(city)];
    }

    private static CityPlaces.Place nearby(ServerPlayer player,String id){
        if(!CityCompanion.inCity(player)||player.isSpectator()||!player.isAlive()||Carabinieri.isJailed(player))return null;
        var place=CityPlaces.find(player.level(),id);
        return place!=null&&place.type().nightlife()&&place.contains(player.blockPosition())?place:null;
    }

    private static int venue(ServerPlayer player,String id){
        var place=nearby(player,id);
        if(place==null)return CityCompanion.fail(player,"Raggiungi la pista seguendo /luoghi vai "+id+".");
        if(!open(player.level(),place))return CityCompanion.fail(player,hours(player.level(),place));
        var rows=new ArrayList<CompanionBoard.Entry>();
        rows.add(new CompanionBoard.Entry("Balla",THEMES[theme(player.level())],"movida balla "+id));
        rows.add(new CompanionBoard.Entry("Ordinazioni", "Limonata, spuma al cedro, succo di melograno e caffè.","attivita apri "+id));
        var performer=performer(player.level(),place);
        if(performer!=null)rows.add(new CompanionBoard.Entry("DJ · "+performer.getName().getString(),"In consolle per questa serata.",""));
        return CityCompanion.show(player,"serata",place.name(),rows);
    }

    private static int currentVenue(ServerPlayer player){
        var place=CityCompanion.inCity(player)?CityPlaces.nearestInside(player.level(),player.blockPosition(),true):null;
        return place==null?CityPlaces.catalog(player,1,true):venue(player,place.id());
    }

    private static int dance(ServerPlayer player,String id){
        var place=nearby(player,id);
        if(place==null||!open(player.level(),place))return CityCompanion.fail(player,"Entra in un locale aperto per ballare.");
        player.setAttached(DANCE,new Dance(id,player.level().getGameTime()+120));
        danceStep(player,0);
        player.sendOverlayMessage(Component.literal("Stai ballando · "+THEMES[theme(player.level())]));
        return 1;
    }

    private static void danceStep(ServerPlayer player,int beat){
        player.swing(beat%2==0?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND,SwingAnimation.DEFAULT,true);
        var at=player.position();
        CityEffects.particles(player.level(),ParticleTypes.NOTE,at.x,at.y+1,at.z,3,.18,.3,.18,.03);
    }

    private static NapoliResident performer(ServerLevel city,CityPlaces.Place place){
        UUID assigned=city.getAttachedOrElse(CityPlaces.STAFF,java.util.Map.of()).get(place.id());
        if(assigned!=null&&city.getEntity(assigned) instanceof NapoliResident npc&&npc.isAlive()
                &&!npc.isSleeping()&&place.contains(npc.blockPosition()))return npc;
        return city.getEntitiesOfClass(NapoliResident.class,place.bounds(),npc->!npc.isSleeping()&&npc.isAlive()
                &&(npc.role()==NapoliResident.Role.BUSKER||npc.role()==NapoliResident.Role.MUSICISTA)).stream().findFirst().orElse(null);
    }

    private static void tick(ServerLevel city,int tick){
        if(!CityLifeConfig.settings.nightlifeEnabled||city.players().isEmpty())return;
        List<CityPlaces.Place> venues=CityPlaces.list(city).stream().filter(p->p.type().nightlife()&&open(city,p)).toList();
        if(venues.isEmpty())return;
        var audiences=new HashSet<String>();
        for(var player:city.players()){
            if(player.isSpectator())continue;
            for(var venue:venues)if(venue.contains(player.blockPosition()))audiences.add(venue.id());
            var dance=player.getAttached(DANCE);
            if(dance==null)continue;
            if(city.getGameTime()>=dance.until()||!audiences.contains(dance.venue())||nearby(player,dance.venue())==null)player.removeAttached(DANCE);
            else if(tick%20==0)danceStep(player,tick/20);
        }
        for(var venue:venues){
            if(!audiences.contains(venue.id())||!city.hasChunkAt(venue.entrance()))continue;
            var at=venue.entrance();int beat=tick/10;
            float volume=CityLifeConfig.settings.nightlifeVolume/100f;
            if(volume>0){
                float[] notes=MELODIES[theme(city)];
                CityEffects.sound(city,null,at,SoundEvents.NOTE_BLOCK_HARP.value(),SoundSource.RECORDS,volume,notes[beat%notes.length]);
                if(beat%2==0)CityEffects.sound(city,null,at,SoundEvents.NOTE_BLOCK_BASS.value(),SoundSource.RECORDS,volume*.8f,.75f);
            }
            if(tick%40!=0)continue;
            var dj=performer(city,venue);
            if(dj!=null)dj.animate(CityGestures.Gesture.WAVE,35);
            int guests=0;
            for(var npc:city.getEntitiesOfClass(NapoliResident.class,venue.bounds(),n->!n.isSleeping()
                    &&n.activity()==NapoliHouseholds.Activity.SOCIAL)){
                var citizen=NapoliCivicLife.profile(city,npc.getUUID());
                if(npc!=dj&&citizen!=null&&citizen.age(NapoliBroadcast.day(city))>=18){npc.animate(CityGestures.Gesture.HAPPY,35);if(++guests==6)break;}
            }
            if(CityLifeConfig.settings.nightlifeLights){
                int color=beat%3==0?0x8b66d8:0x42c8d1;
                CityEffects.particles(city,new DustParticleOptions(color,0.9f),at.getX()+.5,at.getY()+2,at.getZ()+.5,8,2,.4,2,.01);
            }
        }
    }

    static void registerTick(){
        ServerTickEvents.END_SERVER_TICK.register(server->{
            int tick=server.getTickCount();if(tick%10!=0)return;
            var city=server.getLevel(NapoliMap.LEVEL);if(city!=null)tick(city,tick);
        });
    }

    static void commands(CommandDispatcher<CommandSourceStack> dispatcher){
        dispatcher.register(Commands.literal("movida").executes(c->CityPlaces.catalog(c.getSource().getPlayerOrException(),1,true))
                .then(Commands.literal("elenco").then(Commands.argument("pagina",IntegerArgumentType.integer(1))
                        .executes(c->CityPlaces.catalog(c.getSource().getPlayerOrException(),IntegerArgumentType.getInteger(c,"pagina"),true))))
                .then(Commands.literal("entra").executes(c->currentVenue(c.getSource().getPlayerOrException())).then(Commands.argument("locale",StringArgumentType.word())
                        .executes(c->venue(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"locale")))))
                .then(Commands.literal("balla").then(Commands.argument("locale",StringArgumentType.word())
                        .executes(c->dance(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"locale"))))));
    }
    private CityMovida(){}
}
