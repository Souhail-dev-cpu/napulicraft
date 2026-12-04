package dev.napuli;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;

/** Requests reserve a real payer's reward, affect the underlying problem and cannot settle twice. */
final class CityRequests {
    record Request(UUID citizen,String kind,BlockPos place,long opened,long due,String helper,int reward,int state,String object){
        static final Codec<Request> CODEC=RecordCodecBuilder.create(i->i.group(UUIDUtil.CODEC.fieldOf("citizen").forGetter(Request::citizen),Codec.STRING.fieldOf("kind").forGetter(Request::kind),BlockPos.CODEC.fieldOf("place").forGetter(Request::place),Codec.LONG.fieldOf("opened").forGetter(Request::opened),Codec.LONG.fieldOf("due").forGetter(Request::due),Codec.STRING.fieldOf("helper").forGetter(Request::helper),Codec.INT.fieldOf("reward").forGetter(Request::reward),Codec.INT.fieldOf("state").forGetter(Request::state),Codec.STRING.fieldOf("object").forGetter(Request::object)).apply(i,Request::new));
        Request assigned(String who,int status){return new Request(citizen,kind,place,opened,due,who,reward,status,object);}
    }
    static final AttachmentType<Map<String,Request>> REQUESTS=AttachmentRegistry.<Map<String,Request>>builder().persistent(Codec.unboundedMap(Codec.STRING,Request.CODEC)).buildAndRegister(Napuli.id("neighborhood_requests"));
    private static final Map<ServerLevel,Integer> CURSOR=new WeakHashMap<>();
    static String id(UUID npc,String kind,long day){return UUID.nameUUIDFromBytes((npc+"/"+kind+"/"+day).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();}
    static void put(ServerLevel city,String id,Request request){var all=new HashMap<>(city.getAttachedOrElse(REQUESTS,Map.of()));all.put(id,request);city.setAttached(REQUESTS,Map.copyOf(all));}
    static String detail(Request r){return switch(r.kind()){case "stock"->"La bottega ha poche materie prime: porta 12 unità di grano.";case "care"->"Un vicino non sta bene: porta una bottiglia di miele.";case "meal"->"Il vicino ha finito le provviste: porta due pani.";default->"Cerca l'oggetto smarrito "+CityDialogue.place(r.place())+" e riportalo al proprietario.";};}
    static boolean post(ServerLevel city,NapoliCivicLife.Citizen c,String kind,BlockPos at,String object){
        long now=city.getGameTime(),day=NapoliBroadcast.day(city);String key=id(c.id(),kind,day);var all=new HashMap<>(city.getAttachedOrElse(REQUESTS,Map.of()));if(all.containsKey(key)||c.balance()<(kind.equals("care")?10:8))return false;
        while(all.size()>=128){var closed=all.entrySet().stream().filter(e->e.getValue().state()>=2&&!e.getKey().equals(id(e.getValue().citizen(),e.getValue().kind(),day))).min(Comparator.comparingLong(e->e.getValue().opened())).orElse(null);if(closed==null)return false;all.remove(closed.getKey());}
        all.put(key,new Request(c.id(),kind,at.immutable(),now,now+(kind.equals("lost")?4800:24000),"",kind.equals("care")?10:8,0,object));city.setAttached(REQUESTS,Map.copyOf(all));return true;
    }
    static boolean accept(ServerPlayer p,String key){return p.level().dimension()==NapoliMap.LEVEL&&acceptAt(p,key);}
    static boolean acceptAt(ServerPlayer p,String key){var city=p.level();var r=city.getAttachedOrElse(REQUESTS,Map.of()).get(key);if(r==null||r.state()!=0||r.due()<city.getGameTime()||CitySocial.withinReach(p,r.citizen())==null)return false;
        var c=NapoliCivicLife.profile(city,r.citizen());if(c==null||c.balance()<r.reward()||city.getAttachedOrElse(REQUESTS,Map.of()).values().stream().filter(q->q.state()==1&&q.helper().equals(p.getUUID().toString())).count()>=3)return false;
        CityOccupations.money(city,c.id(),-r.reward());put(city,key,r.assigned(p.getUUID().toString(),1));return true;
    }
    static boolean fulfill(ServerPlayer p,String key){return p.level().dimension()==NapoliMap.LEVEL&&fulfillAt(p,key);}
    static boolean fulfillAt(ServerPlayer p,String key){var city=p.level();var r=city.getAttachedOrElse(REQUESTS,Map.of()).get(key);if(r==null||r.state()!=1||!r.helper().equals(p.getUUID().toString())||city.getGameTime()>r.due()||!NapoliStreet.canCredit(p,r.reward()))return false;
        var c=CitySocial.withinReach(p,r.citizen());if(c==null)return false;boolean supplied=switch(r.kind()){case "stock"->CityEconomy.take(p,Items.WHEAT,12);case "care"->CityEconomy.take(p,Items.HONEY_BOTTLE,1);case "meal"->CityEconomy.take(p,Items.BREAD,2);default->city.getEntity(c.id()) instanceof NapoliResident npc&&CityCrimeEvidence.returnItem(p,npc,r.object());};if(!supplied)return false;
        put(city,key,r.assigned(r.helper(),2));if(r.kind().equals("stock"))CityEconomy.supply(city,CityEconomy.business(c),12);
        else if(r.kind().equals("care")){var l=CitySimulation.life(city,c.id());CitySimulation.put(city,c.id(),l.career(Math.min(100,l.health()+20),l.reputation(),l.experience(),l.rank(),l.absences(),CitySimulation.memory(l,"Un vicino mi ha aiutato a riprendermi.")));}
        else if(r.kind().equals("meal")){var l=CitySimulation.life(city,c.id());CitySimulation.put(city,c.id(),l.withNeeds(l.needs(),l.food()+2,l.last(),l.water(),l.energy()));}
        NapoliStreet.credit(p,r.reward(),"neighbor_request",c.name());CitySocial.helped(city,c.id(),p.getUUID(),NapoliBroadcast.day(city));CityCompanionship.change(city,c.id(),p.getUUID(),2,"Hai risolto un mio problema: "+detail(r));return true;
    }
    static void expire(ServerLevel city){long now=city.getGameTime();var all=new HashMap<>(city.getAttachedOrElse(REQUESTS,Map.of()));boolean changed=false;
        for(var entry:List.copyOf(all.entrySet())){var r=entry.getValue();if(r.state()<=1&&now>r.due()){if(r.state()==1){var c=NapoliCivicLife.profile(city,r.citizen());if(c!=null)CityOccupations.money(city,c.id(),r.reward());else WorkEconomy.revenue(city,r.reward());CityCompanionship.change(city,r.citizen(),UUID.fromString(r.helper()),-4,"Avevi accettato la mia richiesta, ma non l'hai conclusa in tempo.");}all.put(entry.getKey(),r.assigned(r.helper(),3));changed=true;}else if(r.state()>=2&&now-r.opened()>7L*24000){all.remove(entry.getKey());changed=true;}}
        if(changed)city.setAttached(REQUESTS,Map.copyOf(all));
    }
    static boolean lose(ServerLevel city,NapoliResident npc,NapoliCivicLife.Citizen c){
        String key=id(c.id(),"lost",NapoliBroadcast.day(city));if(city.getAttachedOrElse(REQUESTS,Map.of()).containsKey(key)||c.balance()<8)return false;
        for(var slot:Pickpocket.inventory(npc).subList(0,9)){var item=slot.get();if(item.isEmpty())continue;var lost=CityCrimeEvidence.mark(item.copyWithCount(1),npc,null);var entity=new ItemEntity(city,npc.getX(),npc.getY()+.2,npc.getZ(),lost);entity.setPickUpDelay(20);if(!post(city,c,"lost",npc.blockPosition(),CityCrimeEvidence.token(lost)))return false;if(!city.addFreshEntity(entity)){var all=new HashMap<>(city.getAttachedOrElse(REQUESTS,Map.of()));all.remove(key);city.setAttached(REQUESTS,Map.copyOf(all));return false;}var rest=item.copy();rest.shrink(1);slot.set(rest);return true;}return false;
    }
    static void tick(ServerLevel city){
        expire(city);if(city.players().isEmpty())return;var actors=new ArrayList<NapoliResident>();for(var e:city.getAllEntities())if(e instanceof NapoliResident n&&n.isAlive()&&!n.isSleeping()&&!n.isPassenger()&&city.players().stream().anyMatch(p->p.distanceToSqr(n)<40*40))actors.add(n);
        actors.sort(Comparator.comparing(NapoliResident::getUUID));if(actors.isEmpty())return;int start=Math.floorMod(CURSOR.getOrDefault(city,0),actors.size());
        for(int i=0;i<Math.min(12,actors.size());i++){var n=actors.get((start+i)%actors.size());var c=NapoliCivicLife.profile(city,n.getUUID());if(c==null||c.age(NapoliBroadcast.day(city))<18)continue;var l=CitySimulation.life(city,c.id());
            if(CityEconomy.merchant(c)&&CityEconomy.stock(city,CityEconomy.business(c)).grain()<8)post(city,c,"stock",n.blockPosition(),"");
            else if(l.health()<45)post(city,c,"care",n.blockPosition(),"");else if(l.food()==0||l.needs().hunger()<25)post(city,c,"meal",n.blockPosition(),"");
            else if(Math.floorMod(c.id().hashCode()+NapoliBroadcast.day(city),13)==0&&CityLivingHomes.at(n.blockPosition())==null&&n.activity()==NapoliHouseholds.Activity.SOCIAL)lose(city,n,c);
        }CURSOR.put(city,start+12);
    }
    static int menu(ServerPlayer p){if(!CityCompanion.inCity(p))return 0;var rows=new ArrayList<CompanionBoard.Entry>();for(var e:p.level().getAttachedOrElse(REQUESTS,Map.of()).entrySet()){var r=e.getValue();if(r.state()>1||r.due()<p.level().getGameTime())continue;var c=NapoliCivicLife.profile(p.level(),r.citizen());if(c==null)continue;rows.add(CityCompanionship.row(c.name()+" · "+r.reward()+" €",detail(r)+(r.state()==1?" · accettato":" · da accettare vicino al richiedente"),"incarichi "+e.getKey()+" "+(r.state()==1?"consegna":"accetta")));rows.add(CityCompanionship.row("Raggiungi "+c.name(),CityDialogue.place(r.place()),"incarichi "+e.getKey()+" vai"));}if(rows.isEmpty())rows.add(CityCompanionship.row("Nessuna richiesta aperta","Le richieste nascono da scorte esaurite, salute, provviste e oggetti realmente smarriti.",""));return CityCompanion.show(p,"incarichi_vicini","Richieste del quartiere",rows);}
    static int act(ServerPlayer p,String id,String action){var r=p.level().getAttachedOrElse(REQUESTS,Map.of()).get(id);if(r==null)return 0;if(action.equals("vai")){CityCompanion.pin(p,new CityCompanion.Goal("richiesta",r.place(),Component.literal("Richiesta del vicino")));return 1;}boolean ok=action.equals("accetta")?accept(p,id):action.equals("consegna")&&fulfill(p,id);p.sendOverlayMessage(Component.literal(ok?"Richiesta aggiornata.":"Avvicinati al richiedente e controlla materiali, scadenza e portafoglio."));return ok?1:0;}
    static void register(){CommandRegistrationCallback.EVENT.register((d,a,e)->d.register(Commands.literal("incarichi").executes(c->menu(c.getSource().getPlayerOrException())).then(Commands.argument("richiesta",StringArgumentType.word()).then(Commands.argument("azione",StringArgumentType.word()).executes(c->act(c.getSource().getPlayerOrException(),StringArgumentType.getString(c,"richiesta"),StringArgumentType.getString(c,"azione")))))));ServerTickEvents.END_SERVER_TICK.register(s->{if(s.getTickCount()%400==0){var city=s.getLevel(NapoliMap.LEVEL);if(city!=null)tick(city);}});}
    private CityRequests(){}
}
