package dev.napuli;

import java.util.HashSet;
import java.util.Set;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.phys.AABB;
import static net.minecraft.commands.Commands.literal;

/** Existing venues become dance floors at night, without placing any blocks. */
final class CityDanceFloor {
    private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Long> DANCING =
            net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.create(Napuli.id("dance_until"));
    static final String DJ="napuli_dance_dj";
    static BlockPos venue(ServerLevel city,BlockPos origin,int range){
        var marked=CityVenues.nearest(city,origin,"discoteca",range);
        if(marked!=null)return marked;
        var cafe=CityNeighborhood.cafe(origin);
        return origin.distSqr(cafe)<=range*range?cafe:null;
    }
    static void commands(LiteralArgumentBuilder<CommandSourceStack> root){
        root.then(literal("locale")
                .then(literal("balla").executes(c->use(c.getSource().getPlayerOrException(),false)))
                .then(literal("bibita").executes(c->use(c.getSource().getPlayerOrException(),true))));
    }
    private static int use(ServerPlayer p,boolean drink){
        var city=p.level();
        if(!CityLifeConfig.settings.nightclubsEnabled||city.dimension()!=NapoliMap.LEVEL||!p.isAlive()||p.isSpectator()||venue(city,p.blockPosition(),8)==null
                ||!CityNightlife.night(NapoliBroadcast.time(city))){
            NapoliNotice.show(p,Component.literal("La pista apre la sera. Raggiungi il DJ nel locale."));return 0;
        }
        if(drink){
            if(NapoliStreet.cash(p)<2){NapoliNotice.show(p,Component.literal("La bibita costa €2."));return 0;}
            if(CityOccupations.supply(city,"coffee")<1){NapoliNotice.show(p,Component.literal("Il banco ha esaurito le bevande."));return 0;}
            CityOccupations.supply(city,"coffee",CityOccupations.supply(city,"coffee")-1);
            NapoliStreet.credit(p,-2,"nightclub_drink","Banco del locale");
            p.getFoodData().eat(2,.2f);
            CityEffects.sound(city,null,p.blockPosition(),SoundEvents.GENERIC_DRINK.value(),SoundSource.PLAYERS,.6f,1);
        }else{
            p.setAttached(DANCING,city.getGameTime()+120L);
            CityEffects.particles(city,ParticleTypes.NOTE,p.getX(),p.getY()+2,p.getZ(),4,.5,.1,.5,0);
            Music.play(p,Music.Situation.NOTTE);
        }
        NapoliNotice.show(p,Component.literal(drink?"Bibita servita · €2":"Sei in pista!"));return 1;
    }
    static void register(){
        UseEntityCallback.EVENT.register((player,world,hand,entity,hit)->{
            if(!entity.entityTags().contains(DJ))return InteractionResult.PASS;
            if(hand==InteractionHand.MAIN_HAND && player instanceof ServerPlayer p){
                NapoliNotice.show(p,Component.literal("Stasera in pista · /napuli locale balla · Bibita €2 con /napuli locale bibita"));
            }
            return InteractionResult.SUCCESS;
        });
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if(server.getTickCount()%10!=0)return;
            var city=server.getLevel(NapoliMap.LEVEL);
            if(city==null)return;
            for(var p:city.players())if(p.hasAttached(DANCING)){
                if(city.getGameTime()>=p.getAttached(DANCING)||!CityLifeConfig.settings.nightclubsEnabled||
                        venue(city,p.blockPosition(),8)==null||!CityNightlife.night(NapoliBroadcast.time(city))){
                    p.removeAttached(DANCING);continue;
                }
                var hand=(server.getTickCount()/10)%2==0?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND;
                p.swing(hand,net.minecraft.world.item.component.SwingAnimation.DEFAULT,true);
            }
            if(server.getTickCount()%40!=0)return;
            Set<BlockPos> visited=new HashSet<>();
            for(var p:city.players()){
                var at=venue(city,p.blockPosition(),24);
                if(at==null||!visited.add(at)||!city.hasChunkAt(at))continue;
                var residents=city.getEntitiesOfClass(NapoliResident.class,new AABB(at).inflate(9));
                var dj=residents.stream().filter(n->n.entityTags().contains(DJ)).findFirst().orElse(null);
                if(!CityLifeConfig.settings.nightclubsEnabled||!CityNightlife.night(NapoliBroadcast.time(city))){
                    if(dj!=null)dj.discard();
                    continue;
                }
                if(dj==null){
                    for(int dx:new int[]{0,1,-1,2,-2}){
                        var spot=at.offset(dx,0,0);
                        if(!city.hasChunkAt(spot)||!NapoliResidentHomes.walkable(city,spot)
                                ||!city.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(spot)).isEmpty())continue;
                        dj=NapoliResident.spawn(city,NapoliResident.Role.BUSKER,spot,0);
                        dj.addTag(DJ);dj.setNoAi(true);dj.setCustomName(Component.literal("DJ del quartiere"));break;
                    }
                }
                if(dj==null)continue;
                dj.animate(CityGestures.Gesture.HAPPY,42);
                for(var n:residents)if(n.activity()==NapoliHouseholds.Activity.SOCIAL)n.animate(CityGestures.Gesture.HAPPY,42);
                int beat=Math.floorMod(server.getTickCount()/40 + NapoliBroadcast.day(city),4);
                CityEffects.sound(city,null,at,SoundEvents.NOTE_BLOCK_BASS.value(),SoundSource.AMBIENT,.55f,new float[]{.75f,.89f,1f,1.12f}[beat]);
                CityEffects.particles(city,ParticleTypes.NOTE,at.getX()+.5,at.getY()+2,at.getZ()+.5,3,.8,.2,.8,0);
            }
        });
    }
    private CityDanceFloor(){}
}
